Unicode true
!include "MUI2.nsh"
!include "LogicLib.nsh"

!define NAME "English++"
!define VERSION "0.3.0"
!define UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\EnglishPlusPlus"

Name "${NAME} ${VERSION}"
OutFile "${OUTFILE}"
InstallDir "C:\EnglishPlusPlus"
RequestExecutionLevel user
SetCompressor /SOLID lzma

!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

Section "Install"
  SetOutPath "$INSTDIR"
  ; nuke the old java first or upgrades get weird
  RMDir /r "$INSTDIR\runtime"
  File /r "${STAGE}\*.*"
  WriteUninstaller "$INSTDIR\uninstall.exe"

  nsExec::ExecToLog '"$INSTDIR\runtime\bin\java.exe" -Xshare:dump'
  Pop $0

  nsExec::ExecToLog 'powershell -NoProfile -ExecutionPolicy Bypass -File "$INSTDIR\path.ps1" -Action add -Dir "$INSTDIR"'
  Pop $0
  ${If} $0 != 0
    DetailPrint "Could not update PATH. Add $INSTDIR to your PATH by hand."
  ${EndIf}

  StrCpy $1 "$LOCALAPPDATA\Programs\Microsoft VS Code"
  ${IfNot} ${FileExists} "$1\Code.exe"
    StrCpy $1 "$PROGRAMFILES64\Microsoft VS Code"
  ${EndIf}
  ${If} ${FileExists} "$1\Code.exe"
    nsExec::ExecToLog 'cmd /c ""$1\bin\code.cmd" --install-extension "$INSTDIR\vscode\epp-language.vsix" --force"'
    Pop $0
    WriteRegStr HKCU "Software\Classes\.epp" "" "eppfile"
    WriteRegStr HKCU "Software\Classes\eppfile\DefaultIcon" "" "$INSTDIR\icons\epp.ico,0"
    WriteRegStr HKCU "Software\Classes\eppfile\shell\open\command" "" '"$1\Code.exe" --reuse-window "%1"'
  ${EndIf}

  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayName" "${NAME}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "Publisher" "Fishy Business"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayIcon" "$INSTDIR\icons\epp.ico"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "UninstallString" '"$INSTDIR\uninstall.exe"'
  WriteRegStr HKCU "${UNINSTALL_KEY}" "QuietUninstallString" '"$INSTDIR\uninstall.exe" /S'
SectionEnd

; goodbye. your libraries stay, we are not monsters
Section "Uninstall"
  nsExec::ExecToLog 'powershell -NoProfile -ExecutionPolicy Bypass -File "$INSTDIR\path.ps1" -Action remove -Dir "$INSTDIR"'
  Pop $0

  RMDir /r "$INSTDIR\runtime"
  RMDir /r "$INSTDIR\vscode"
  RMDir /r "$INSTDIR\icons"
  RMDir /r "$INSTDIR\examples"
  RMDir /r "$INSTDIR\docs"
  Delete "$INSTDIR\english.jar"
  Delete "$INSTDIR\english.bat"
  Delete "$INSTDIR\path.ps1"
  Delete "$INSTDIR\LICENSE.md"
  Delete "$INSTDIR\uninstall.exe"
  RMDir "$INSTDIR\libs"
  RMDir "$INSTDIR\modules"
  RMDir "$INSTDIR\dialects"
  RMDir "$INSTDIR"

  ReadRegStr $0 HKCU "Software\Classes\.epp" ""
  ${If} $0 == "eppfile"
    DeleteRegKey HKCU "Software\Classes\.epp"
    DeleteRegKey HKCU "Software\Classes\eppfile"
  ${EndIf}
  DeleteRegKey HKCU "${UNINSTALL_KEY}"
SectionEnd
