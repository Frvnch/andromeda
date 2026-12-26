<#
.SYNOPSIS
  Builds the native Andromeda Windows Desktop app (.exe NSIS installer using Concept 1 .ico)
  and signs it with the free local Ed25519 updater keypair (zero paid Windows code-signing cert required).
#>
$ErrorActionPreference = "Stop"

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$DistDir = Join-Path $RootDir "dist"
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

# Read single-source-of-truth version from gradle.properties
$GradleProps = Get-Content (Join-Path $RootDir "gradle.properties") -Raw
$VerMatch = [regex]::Match($GradleProps, '(?m)^andromeda\.versionName\s*=\s*([^\r\n#]+)')
$CodeMatch = [regex]::Match($GradleProps, '(?m)^andromeda\.versionCode\s*=\s*(\d+)')
$PubMatch = [regex]::Match($GradleProps, '(?m)^andromeda\.updatePublicKey\s*=\s*([^\r\n#]+)')

if (-not $VerMatch.Success -or -not $CodeMatch.Success) {
  throw "Could not read andromeda.versionName / andromeda.versionCode from gradle.properties"
}
$VersionName = $VerMatch.Groups[1].Value.Trim()
$VersionCode = $CodeMatch.Groups[1].Value.Trim()
$ConfiguredPubKey = if ($PubMatch.Success) { $PubMatch.Groups[1].Value.Trim() } else { "" }

$TempKeyFile = $null
$PrivKeyPath = $env:ANDROMEDA_UPDATE_PRIVATE_KEY_PATH
try {
  if ([string]::IsNullOrWhiteSpace($PrivKeyPath) -and -not [string]::IsNullOrWhiteSpace($env:ANDROMEDA_UPDATE_PRIVATE_KEY)) {
    $TempKeyFile = [System.IO.Path]::GetTempFileName()
    [System.IO.File]::WriteAllText($TempKeyFile, ($env:ANDROMEDA_UPDATE_PRIVATE_KEY.Trim() + "`n"))
    $PrivKeyPath = $TempKeyFile
  }

  $ExpectedPubKey = ""
  $GradleArgs = @(":desktopApp:createDistributable", "--console=plain")
  if (-not [string]::IsNullOrWhiteSpace($PrivKeyPath) -and (Test-Path $PrivKeyPath)) {
    $ExpectedPubKey = (node (Join-Path $RootDir "scripts/sign-update.mjs") pubkey $PrivKeyPath).Trim()
    if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($ExpectedPubKey)) {
      throw "Failed to derive Ed25519 public key from signing private key."
    }
    if (-not [string]::IsNullOrWhiteSpace($ConfiguredPubKey) -and $ConfiguredPubKey -ne $ExpectedPubKey) {
      throw "andromeda.updatePublicKey in gradle.properties does not match ANDROMEDA_UPDATE_PRIVATE_KEY!"
    }
    $GradleArgs += "-Pandromeda.updatePublicKey=$ExpectedPubKey"
  } elseif ($env:ANDROMEDA_REQUIRE_UPDATER_SIG -eq "true") {
    throw "ANDROMEDA_REQUIRE_UPDATER_SIG=true, but no free Ed25519 private key was provided (set ANDROMEDA_UPDATE_PRIVATE_KEY)."
  }

  Write-Host "1/5 Building Andromeda Windows self-contained app image (v$VersionName build $VersionCode)..."
  Push-Location $RootDir
  try {
    & .\gradlew.bat @GradleArgs
    if ($LASTEXITCODE -ne 0) { throw "Gradle :desktopApp:createDistributable failed with exit code $LASTEXITCODE" }
  } finally {
    Pop-Location
  }

  $AppImageDir = Join-Path $RootDir "desktopApp\build\compose\binaries\main\app\Andromeda"
  $AppExe = Join-Path $AppImageDir "Andromeda.exe"
  if (-not (Test-Path $AppExe)) {
    throw "Expected compiled Andromeda.exe not found at $AppExe"
  }

  $LiveHelper = $env:ANDROMEDA_LIVE_HELPER
  if (!$LiveHelper) { $LiveHelper = Join-Path $RootDir "build\live-helper\windows" }
  if (!(Test-Path (Join-Path $LiveHelper "Andromeda Live Creators.exe"))) {
    throw "Missing LIVE helper. Run bash scripts/build-live-helper.sh win32 before packaging."
  }
  $LiveTarget = Join-Path $AppImageDir "Helpers\Live"
  New-Item -ItemType Directory -Path $LiveTarget -Force | Out-Null
  Copy-Item -Path (Join-Path $LiveHelper "*") -Destination $LiveTarget -Force -Recurse

  Write-Host "2/5 Bundling native Windows video engine (libmpv-2.dll)..."
  $BundledLibMpv = Join-Path $AppImageDir "libmpv-2.dll"
  $LocalCachedDll = Join-Path $RootDir "desktopApp\windows\libmpv-2.dll"
  $OverrideDll = $env:ANDROMEDA_LIBMPV_DLL

  if (-not [string]::IsNullOrWhiteSpace($OverrideDll) -and (Test-Path $OverrideDll)) {
    Copy-Item -Force $OverrideDll $BundledLibMpv
    Write-Host "    Copied libmpv-2.dll from ANDROMEDA_LIBMPV_DLL ($OverrideDll)"
  } elseif (Test-Path $LocalCachedDll) {
    Copy-Item -Force $LocalCachedDll $BundledLibMpv
    Write-Host "    Copied cached libmpv-2.dll from $LocalCachedDll"
  } else {
    $SevenZip = Get-Command 7z.exe -ErrorAction SilentlyContinue
    if (-not $SevenZip) {
      $Default7z = "C:\Program Files\7-Zip\7z.exe"
      if (Test-Path $Default7z) {
        $SevenZip = Get-Item $Default7z
      } else {
        Write-Host "    7-Zip not found — installing via Chocolatey..."
        choco install 7zip -y --no-progress
        if ($LASTEXITCODE -ne 0) { throw "Failed to install 7-Zip via Chocolatey." }
        $SevenZip = Get-Item $Default7z
      }
    }
    $SevenZipExe = if ($SevenZip.Source) { $SevenZip.Source } else { $SevenZip.FullName }

    $ApiHeaders = @{
      "User-Agent" = "Andromeda-Windows-Builder"
      "Accept"     = "application/vnd.github+json"
    }
    if (-not [string]::IsNullOrWhiteSpace($env:GITHUB_TOKEN)) {
      $ApiHeaders["Authorization"] = "Bearer $($env:GITHUB_TOKEN)"
    }

    $ReleaseInfo = Invoke-RestMethod -Uri "https://api.github.com/repos/shinchiro/mpv-winbuild-cmake/releases/latest" -Headers $ApiHeaders
    # Prefer universal x86_64 (non-v3, non-debug) build so it works on all 64-bit Windows CPUs
    $Asset = $ReleaseInfo.assets | Where-Object {
      $_.name -match '^mpv-dev-x86_64-\d{8}-.*\.7z$' -and $_.name -notmatch '-v3-' -and $_.name -notmatch 'debug'
    } | Select-Object -First 1
    if (-not $Asset) {
      $Asset = $ReleaseInfo.assets | Where-Object {
        $_.name -match '^mpv-dev-x86_64-.*\.7z$' -and $_.name -notmatch 'debug'
      } | Select-Object -First 1
    }
    if (-not $Asset) {
      throw "Could not find mpv-dev-x86_64 .7z asset in shinchiro/mpv-winbuild-cmake latest release."
    }

    $MpvStageDir = Join-Path $RootDir "desktopApp\build\tmp\libmpv-stage"
    if (Test-Path $MpvStageDir) { Remove-Item -Recurse -Force $MpvStageDir }
    New-Item -ItemType Directory -Force -Path $MpvStageDir | Out-Null
    $MpvArchive = Join-Path $MpvStageDir $Asset.name
    Write-Host "    Downloading $($Asset.name)..."
    Invoke-WebRequest -Uri $Asset.browser_download_url -OutFile $MpvArchive -Headers $ApiHeaders

    & $SevenZipExe x $MpvArchive "-o$MpvStageDir" -y | Out-Null
    if ($LASTEXITCODE -ne 0) {
      throw "Failed to extract $($Asset.name) with 7-Zip."
    }

    $ExtractedDlls = Get-ChildItem -Path $MpvStageDir -Recurse -Filter "*.dll" | Where-Object {
      $_.Name -ieq "libmpv-2.dll" -or $_.Name -ieq "d3dcompiler_43.dll"
    }
    if (-not ($ExtractedDlls | Where-Object { $_.Name -ieq "libmpv-2.dll" })) {
      throw "libmpv-2.dll was not found inside extracted archive $($Asset.name)!"
    }
    foreach ($dll in $ExtractedDlls) {
      Copy-Item -Force $dll.FullName (Join-Path $AppImageDir $dll.Name)
      Write-Host "    Bundled $($dll.Name) ($($dll.Length) bytes)"
    }
  }

  if (-not (Test-Path $BundledLibMpv) -or (Get-Item $BundledLibMpv).Length -le 0) {
    throw "Bundled libmpv-2.dll is missing or empty at $BundledLibMpv!"
  }

  Write-Host "3/5 Locating NSIS (makensis.exe)..."
  $MakeNsis = Get-Command makensis.exe -ErrorAction SilentlyContinue
  if (-not $MakeNsis) {
    $DefaultNsis = "C:\Program Files (x86)\NSIS\makensis.exe"
    if (Test-Path $DefaultNsis) {
      $MakeNsis = Get-Item $DefaultNsis
    } else {
      Write-Host "    NSIS not found in PATH — installing via Chocolatey..."
      choco install nsis -y --no-progress
      if ($LASTEXITCODE -ne 0) { throw "Failed to install NSIS via Chocolatey." }
      $MakeNsis = Get-Item $DefaultNsis
    }
  }
  $MakeNsisExe = if ($MakeNsis.Source) { $MakeNsis.Source } else { $MakeNsis.FullName }

  Write-Host "4/5 Packaging NSIS Windows installer (Andromeda-Windows-Setup.exe) with Concept 1 .ico..."
  $NsiScript = Join-Path $RootDir "desktopApp\windows\installer.nsi"
  $IconFile = Join-Path $RootDir "desktopApp\icons\Andromeda.ico"
  $OutExe = Join-Path $DistDir "Andromeda-Windows-Setup.exe"
  $OutSig = Join-Path $DistDir "Andromeda-Windows-Setup.exe.sig"
  $OutShaSig = Join-Path $DistDir "Andromeda-Windows-Setup.exe.sha256.sig"
  if (Test-Path $OutExe) { Remove-Item -Force $OutExe }
  if (Test-Path $OutSig) { Remove-Item -Force $OutSig }
  if (Test-Path $OutShaSig) { Remove-Item -Force $OutShaSig }

  & $MakeNsisExe `
    "/DAPP_VERSION=$VersionName" `
    "/DAPP_BUILD=$VersionCode" `
    "/DSOURCE_DIR=$AppImageDir" `
    "/DICON_FILE=$IconFile" `
    "/DOUT_FILE=$OutExe" `
    $NsiScript
  if ($LASTEXITCODE -ne 0 -or -not (Test-Path $OutExe)) {
    throw "NSIS installer build failed!"
  }

  $ExeSha = (node (Join-Path $RootDir "scripts/sign-update.mjs") sha256 $OutExe).Trim()
  $ExeSize = (Get-Item $OutExe).Length

  Write-Host "5/5 Signing Andromeda-Windows-Setup.exe with free Ed25519 updater key..."
  if (-not [string]::IsNullOrWhiteSpace($PrivKeyPath) -and (Test-Path $PrivKeyPath)) {
    $SigVal = (node (Join-Path $RootDir "scripts/sign-update.mjs") sign $OutExe $PrivKeyPath --out $OutSig).Trim()
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $OutSig)) {
      throw "Failed to sign Andromeda-Windows-Setup.exe!"
    }
    $VerifyOut = (node (Join-Path $RootDir "scripts/sign-update.mjs") verify $OutExe $OutSig $ExpectedPubKey).Trim()
    if ($LASTEXITCODE -ne 0 -or $VerifyOut -ne "VALID") {
      throw "Ed25519 signature verification failed for Andromeda-Windows-Setup.exe!"
    }
    $ShaSigVal = (node (Join-Path $RootDir "scripts/sign-update.mjs") sign-sha256 $OutExe $PrivKeyPath --out $OutShaSig).Trim()
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $OutShaSig)) {
      throw "Failed to sign SHA-256 digest for Andromeda-Windows-Setup.exe!"
    }
    $VerifyShaOut = (node (Join-Path $RootDir "scripts/sign-update.mjs") verify-sha256 $OutExe $OutShaSig $ExpectedPubKey).Trim()
    if ($LASTEXITCODE -ne 0 -or $VerifyShaOut -ne "VALID") {
      throw "Ed25519 SHA-256 signature verification failed for Andromeda-Windows-Setup.exe!"
    }
    Write-Host "=== Andromeda Windows Build Complete ==="
    Write-Host "Installer:  $OutExe ($ExeSize bytes)"
    Write-Host "SHA256:     $ExeSha"
    Write-Host "Ed25519:    $OutSig (VERIFIED VALID)"
    Write-Host "Signature:  $SigVal"
    Write-Host "SHA256 Sig: $ShaSigVal"
  } else {
    Write-Host "=== Andromeda Windows Build Complete (unsigned local dev build) ==="
    Write-Host "Installer:  $OutExe ($ExeSize bytes)"
    Write-Host "SHA256:     $ExeSha"
  }
} finally {
  if ($TempKeyFile -and (Test-Path $TempKeyFile)) {
    Remove-Item -Force $TempKeyFile -ErrorAction SilentlyContinue
  }
}
