; تحديد معمارية البناء: مرّر -DArch=x64 أو -DArch=x86 عند استدعاء ISCC
#ifndef Arch
  #define Arch "x64"
#endif

[Setup]
AppName=XrayClinic Client
AppVersion=1.1
AppPublisher=XrayClinic
AppPublisherURL=https://xrayclinic.com
AppSupportURL=https://xrayclinic.com/support
AppUpdatesURL=https://xrayclinic.com/updates
DefaultDirName={autopf}\XrayClinicClient
DefaultGroupName=XrayClinic
OutputBaseFilename=XrayClinicClient-Setup-{#Arch}
OutputDir=dist
Compression=lzma2/ultra64
SolidCompression=yes
LZMANumBlockThreads=4
PrivilegesRequired=admin
PrivilegesRequiredOverridesAllowed=dialog
UninstallDisplayIcon={app}\XrayClinicClient\XrayClinicClient.exe
WizardStyle=modern
WizardSizePercent=120
DisableWelcomePage=no
DisableProgramGroupPage=no
DisableReadyPage=no
DisableFinishedPage=no
CloseApplications=yes
RestartApplications=no
AllowNoIcons=yes
UninstallDisplayName=XrayClinic Client
VersionInfoVersion=1.1.0.0
VersionInfoCompany=XrayClinic
VersionInfoDescription=XrayClinic Client Setup
VersionInfoCopyright=Copyright 2026 XrayClinic
VersionInfoProductName=XrayClinic Client
VersionInfoProductVersion=1.1.0.0
LanguageDetectionMethod=uilanguage
ShowLanguageDialog=yes

[Languages]
Name: "arabic"; MessagesFile: "compiler:Languages\Arabic.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create desktop shortcut"; GroupDescription: "Additional options:"; Flags: checkedonce
Name: "startmenuicon"; Description: "Create Start Menu shortcut"; GroupDescription: "Additional options:"; Flags: checkedonce
Name: "runapp"; Description: "Run client after install"; GroupDescription: "Additional options:"; Flags: checkedonce

[Files]
; حزمة jpackage المستقلة: الـ EXE + الـ JAR المدمج + JRE الكامل (لا يعتمد على أي ملف خارجي)
Source: "dist\jpackage-{#Arch}\XrayClinicClient\*"; DestDir: "{app}\XrayClinicClient"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "clinic.log"; DestDir: "{app}"; Flags: ignoreversion skipifsourcedoesntexist

[Dirs]
Name: "{app}\logs"; Flags: uninsalwaysuninstall
Name: "{app}\data"; Flags: uninsalwaysuninstall

[Icons]
Name: "{group}\XrayClinic Client"; Filename: "{app}\XrayClinicClient\XrayClinicClient.exe"; Comment: "Xray Clinic Client Application"
Name: "{group}\Uninstall XrayClinic Client"; Filename: "{uninstallexe}"
Name: "{userdesktop}\XrayClinic Client"; Filename: "{app}\XrayClinicClient\XrayClinicClient.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\XrayClinicClient\XrayClinicClient.exe"; Description: "Run client now"; Flags: nowait postinstall skipifsilent skipifnotsilent; Tasks: runapp

[Registry]
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Client"; ValueType: string; ValueName: "InstallPath"; ValueData: "{app}"; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Client"; ValueType: string; ValueName: "Version"; ValueData: "1.1.0"; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Client"; ValueType: dword; ValueName: "Installed"; ValueData: 1; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Client"; ValueType: string; ValueName: "Arch"; ValueData: "{#Arch}"; Flags: uninsdeletekey

[UninstallDelete]
Type: files; Name: "{app}\clinic.log"
Type: filesandordirs; Name: "{app}\logs"
Type: filesandordirs; Name: "{app}\data"