; Andromeda Native Windows Installer (NSIS MUI2)
; - Uses Concept 1 Andromeda.ico for installer, uninstaller, Start Menu, and Desktop shortcuts.
; - Installs per-user into %LOCALAPPDATA%\Programs\Andromeda (zero UAC elevation required).
; - Supports silent in-place cloud auto-updates via `/S /D=<installDir>`.

Unicode True
!include "MUI2.nsh"
!include "FileFunc.nsh"

!ifndef APP_VERSION
  !define APP_VERSION "1.0.0"
!endif
!ifndef APP_BUILD
  !define APP_BUILD "1"
!endif
!ifndef SOURCE_DIR
  !define SOURCE_DIR "..\build\compose\binaries\main\app\Andromeda"
!endif
!ifndef ICON_FILE
  !define ICON_FILE "..\icons\Andromeda.ico"
!endif
!ifndef OUT_FILE
  !define OUT_FILE "..\..\dist\Andromeda-Windows-Setup.exe"
!endif

!define APP_NAME "Andromeda"
!define APP_PUBLISHER "Andromeda"
!define APP_EXE "Andromeda.exe"
!define UNINSTALL_REG_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\Andromeda"

Name "${APP_NAME} ${APP_VERSION}"
OutFile "${OUT_FILE}"
InstallDir "$LOCALAPPDATA\Programs\Andromeda"
InstallDirRegKey HKCU "${UNINSTALL_REG_KEY}" "InstallLocation"
RequestExecutionLevel user
; Independent compression keeps unchanged files reusable in installer deltas.
SetCompressor lzma
ShowInstDetails nevershow
ShowUnInstDetails nevershow

VIProductVersion "${APP_VERSION}.${APP_BUILD}"
VIAddVersionKey "ProductName" "${APP_NAME}"
VIAddVersionKey "CompanyName" "${APP_PUBLISHER}"
VIAddVersionKey "FileDescription" "Andromeda Personal Cinema Setup"
VIAddVersionKey "FileVersion" "${APP_VERSION}"
VIAddVersionKey "ProductVersion" "${APP_VERSION}"

!define MUI_ICON "${ICON_FILE}"
!define MUI_UNICON "${ICON_FILE}"
!define MUI_ABORTWARNING
!define MUI_FINISHPAGE_RUN "$INSTDIR\${APP_EXE}"
!define MUI_FINISHPAGE_RUN_TEXT "Launch Andromeda"

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH

!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "French"

Section "Andromeda" SecMain
  SectionIn RO

  ; Gracefully close any running Andromeda or LIVE helper instance before upgrading files
  nsExec::ExecToStack 'taskkill /IM "${APP_EXE}" /F'
  Pop $0
  Pop $1
  nsExec::ExecToStack 'taskkill /IM "Andromeda Live Creators.exe" /F'
  Pop $0
  Pop $1
  Sleep 400

  SetOutPath "$INSTDIR"
  File /r "${SOURCE_DIR}\*.*"

  ; Start Menu & Desktop shortcuts
  CreateDirectory "$SMPROGRAMS\${APP_NAME}"
  CreateShortCut "$SMPROGRAMS\${APP_NAME}\${APP_NAME}.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
  CreateShortCut "$SMPROGRAMS\${APP_NAME}\Uninstall ${APP_NAME}.lnk" "$INSTDIR\Uninstall.exe" "" "$INSTDIR\Uninstall.exe" 0
  CreateShortCut "$DESKTOP\${APP_NAME}.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0

  ; Write uninstaller & Windows Add/Remove Programs registration
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "DisplayName" "${APP_NAME}"
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "DisplayVersion" "${APP_VERSION}"
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "Publisher" "${APP_PUBLISHER}"
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "DisplayIcon" "$INSTDIR\${APP_EXE},0"
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr HKCU "${UNINSTALL_REG_KEY}" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
  WriteRegDWORD HKCU "${UNINSTALL_REG_KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINSTALL_REG_KEY}" "NoRepair" 1

  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  IntFmt $0 "0x%08X" $0
  WriteRegDWORD HKCU "${UNINSTALL_REG_KEY}" "EstimatedSize" "$0"
SectionEnd

Section "Uninstall"
  nsExec::ExecToStack 'taskkill /IM "${APP_EXE}" /F'
  Pop $0
  Pop $1
  nsExec::ExecToStack 'taskkill /IM "Andromeda Live Creators.exe" /F'
  Pop $0
  Pop $1
  Sleep 400

  Delete "$DESKTOP\${APP_NAME}.lnk"
  RMDir /r "$SMPROGRAMS\${APP_NAME}"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir /r "$INSTDIR"
  DeleteRegKey HKCU "${UNINSTALL_REG_KEY}"
SectionEnd
