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

  Write-Host "1/4 Building Andromeda Windows self-contained app image (v$VersionName build $VersionCode)..."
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

  Write-Host "2/4 Locating NSIS (makensis.exe)..."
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

  Write-Host "3/4 Packaging NSIS Windows installer (Andromeda-Windows-Setup.exe) with Concept 1 .ico..."
  $NsiScript = Join-Path $RootDir "desktopApp\windows\installer.nsi"
  $IconFile = Join-Path $RootDir "desktopApp\icons\Andromeda.ico"
  $OutExe = Join-Path $DistDir "Andromeda-Windows-Setup.exe"
  $OutSig = Join-Path $DistDir "Andromeda-Windows-Setup.exe.sig"
  if (Test-Path $OutExe) { Remove-Item -Force $OutExe }
  if (Test-Path $OutSig) { Remove-Item -Force $OutSig }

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

  Write-Host "4/4 Signing Andromeda-Windows-Setup.exe with free Ed25519 updater key..."
  if (-not [string]::IsNullOrWhiteSpace($PrivKeyPath) -and (Test-Path $PrivKeyPath)) {
    $SigVal = (node (Join-Path $RootDir "scripts/sign-update.mjs") sign $OutExe $PrivKeyPath --out $OutSig).Trim()
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $OutSig)) {
      throw "Failed to sign Andromeda-Windows-Setup.exe!"
    }
    $VerifyOut = (node (Join-Path $RootDir "scripts/sign-update.mjs") verify $OutExe $OutSig $ExpectedPubKey).Trim()
    if ($LASTEXITCODE -ne 0 -or $VerifyOut -ne "VALID") {
      throw "Ed25519 signature verification failed for Andromeda-Windows-Setup.exe!"
    }
    Write-Host "=== Andromeda Windows Build Complete ==="
    Write-Host "Installer:  $OutExe ($ExeSize bytes)"
    Write-Host "SHA256:     $ExeSha"
    Write-Host "Ed25519:    $OutSig (VERIFIED VALID)"
    Write-Host "Signature:  $SigVal"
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
