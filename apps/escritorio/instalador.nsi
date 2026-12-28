; El instalador de Windows. Se instala solo para la cuenta que lo abre: no pide permisos de administrador.   makensis -DVERSION=… -DDE=<carpeta> -DSALE=<archivo.exe> -DICONO=<ico>
!ifdef SESENTA
Target amd64-unicode ; igual, pero de 64 bits: solo para probarlo con wine
!else
Unicode true
!endif
!ifdef RAPIDO
SetCompressor zlib ; para probar
!else
SetCompressor /SOLID lzma
SetCompressorDictSize 64
!endif
Name "ORIGEN"
OutFile "${SALE}"
Icon "${ICONO}"
UninstallIcon "${ICONO}"
RequestExecutionLevel user
InstallDir "$LOCALAPPDATA\Programs\ORIGEN"
BrandingText "ORIGEN ${VERSION}"
ShowInstDetails nevershow
ShowUninstDetails nevershow
!include "MUI2.nsh"
!include "x64.nsh"
!include "WinVer.nsh"
!define MUI_ICON "${ICONO}"
!define MUI_UNICON "${ICONO}"
!define MUI_WELCOMEPAGE_TITLE "Instalar ORIGEN"
!define MUI_WELCOMEPAGE_TEXT "El agente en tu computadora. Se conecta con el mismo servidor que ya usas en tu celular.$\r$\n$\r$\nOcupa unos 500 MB, y casi la mitad es el oído: así lo que le dices se convierte en texto en tu computadora. Tus archivos quedan en Documentos, en la carpeta ORIGEN."
!define MUI_FINISHPAGE_TITLE "Listo"
!define MUI_FINISHPAGE_TEXT "ORIGEN ya está instalado. Al abrirlo te enseña un código: escríbelo en tu celular, en Ajustes, Mi laptop."
!define MUI_FINISHPAGE_RUN "$INSTDIR\ORIGEN.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Abrir ORIGEN"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "Spanish"
VIProductVersion "${VERSION}.0"
VIAddVersionKey "ProductName" "ORIGEN"
VIAddVersionKey "FileDescription" "Instalador de ORIGEN"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"
VIAddVersionKey "LegalCopyright" ""
!define REG "Software\Microsoft\Windows\CurrentVersion\Uninstall\ORIGEN"

Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "ORIGEN necesita Windows de 64 bits." /SD IDOK
    Abort
  ${EndIf}
  ${IfNot} ${AtLeastWin10}
    MessageBox MB_ICONSTOP "ORIGEN necesita Windows 10 o más reciente." /SD IDOK
    Abort
  ${EndIf}
FunctionEnd

; Si está abierto, Windows no deja cambiar el programa: se pide cerrarlo, nunca se cierra a la fuerza.
!macro CERRADO
  IfFileExists "$INSTDIR\ORIGEN.exe" 0 +5
    ClearErrors
    FileOpen $0 "$INSTDIR\ORIGEN.exe" a
    IfErrors 0 +2
      Goto abierto
  FileClose $0
  Goto cerrado
  abierto:
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "Cierra ORIGEN para continuar." /SD IDCANCEL IDRETRY otra
    Abort
  otra:
    ClearErrors
    FileOpen $0 "$INSTDIR\ORIGEN.exe" a
    IfErrors abierto
    FileClose $0
  cerrado:
!macroend

Section
  !insertmacro CERRADO
  RMDir /r "$INSTDIR\resources" ; solo lo del programa: pláticas, ajustes y archivos viven en otras carpetas
  SetOutPath "$INSTDIR"
  File /r "${DE}\*"
  WriteUninstaller "$INSTDIR\Desinstalar.exe"
  CreateShortCut "$SMPROGRAMS\ORIGEN.lnk" "$INSTDIR\ORIGEN.exe"
  CreateShortCut "$DESKTOP\ORIGEN.lnk" "$INSTDIR\ORIGEN.exe"
  WriteRegStr HKCU "${REG}" "DisplayName" "ORIGEN"
  WriteRegStr HKCU "${REG}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${REG}" "DisplayIcon" "$INSTDIR\ORIGEN.exe"
  WriteRegStr HKCU "${REG}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${REG}" "UninstallString" '"$INSTDIR\Desinstalar.exe"'
  WriteRegDWORD HKCU "${REG}" "NoModify" 1
  WriteRegDWORD HKCU "${REG}" "NoRepair" 1
SectionEnd

Section "Uninstall"
  !insertmacro CERRADO
  !include "borrar.nsh"
  Delete "$INSTDIR\Desinstalar.exe"
  RMDir "$INSTDIR"
  Delete "$SMPROGRAMS\ORIGEN.lnk"
  Delete "$DESKTOP\ORIGEN.lnk"
  DeleteRegKey HKCU "${REG}"
  MessageBox MB_ICONINFORMATION "Se quitó el programa. Tus archivos siguen en Documentos, en la carpeta ORIGEN." /SD IDOK
SectionEnd
