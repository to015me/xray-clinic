; تحديد معمارية البناء: مرّر -DArch=x64 أو -DArch=x86 عند استدعاء ISCC
#ifndef Arch
  #define Arch "x64"
#endif

[Setup]
AppName=XrayClinic Server
AppVersion=1.1
AppPublisher=XrayClinic
AppPublisherURL=https://xrayclinic.com
AppSupportURL=https://xrayclinic.com/support
AppUpdatesURL=https://xrayclinic.com/updates
DefaultDirName={autopf}\XrayClinicServer
DefaultGroupName=XrayClinic
OutputBaseFilename=XrayClinicServer-Setup-{#Arch}
OutputDir=dist
Compression=lzma2/ultra64
SolidCompression=yes
LZMANumBlockThreads=4
PrivilegesRequired=admin
PrivilegesRequiredOverridesAllowed=dialog
UninstallDisplayIcon={app}\XrayClinicServer\XrayClinicServer.exe
WizardStyle=modern
WizardSizePercent=120
DisableWelcomePage=no
DisableProgramGroupPage=no
DisableReadyPage=no
DisableFinishedPage=no
CloseApplications=yes
RestartApplications=no
AllowNoIcons=yes
UninstallDisplayName=XrayClinic Server
VersionInfoVersion=1.1.0.0
VersionInfoCompany=XrayClinic
VersionInfoDescription=XrayClinic Server Setup
VersionInfoCopyright=Copyright 2026 XrayClinic
VersionInfoProductName=XrayClinic Server
VersionInfoProductVersion=1.1.0.0
LanguageDetectionMethod=uilanguage
ShowLanguageDialog=yes

[Languages]
Name: "arabic"; MessagesFile: "compiler:Languages\Arabic.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create desktop shortcut"; GroupDescription: "Additional options:"; Flags: checkedonce
Name: "startmenuicon"; Description: "Create Start Menu shortcut"; GroupDescription: "Additional options:"; Flags: checkedonce
Name: "runapp"; Description: "Run server after install"; GroupDescription: "Additional options:"; Flags: checkedonce
Name: "firewall"; Description: "Add firewall rule for port 9999"; GroupDescription: "Network options:"; Flags: checkedonce

[Files]
; حزمة jpackage المستقلة: الـ EXE + الـ JAR المدمج + JRE الكامل (لا يعتمد على أي ملف خارجي)
Source: "dist\jpackage-{#Arch}\XrayClinicServer\*"; DestDir: "{app}\XrayClinicServer"; Flags: ignoreversion recursesubdirs createallsubdirs
; قاعدة بيانات للهجرة في أول تشغيل (يُخزَّن النسخ الفعلي في %APPDATA%\XrayClinic)
Source: "clinic.db"; DestDir: "{app}"; Flags: ignoreversion onlyifdoesntexist uninsrestartdelete
Source: "clinic.log"; DestDir: "{app}"; Flags: ignoreversion skipifsourcedoesntexist

[Dirs]
Name: "{app}\logs"; Flags: uninsalwaysuninstall
Name: "{app}\data"; Flags: uninsalwaysuninstall
Name: "{app}\backups"; Flags: uninsalwaysuninstall

[Icons]
Name: "{group}\XrayClinic Server"; Filename: "{app}\XrayClinicServer\XrayClinicServer.exe"; Comment: "Xray Clinic Server Application"
Name: "{group}\Uninstall XrayClinic Server"; Filename: "{uninstallexe}"
Name: "{userdesktop}\XrayClinic Server"; Filename: "{app}\XrayClinicServer\XrayClinicServer.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\XrayClinicServer\XrayClinicServer.exe"; Description: "Run server now"; Flags: nowait postinstall skipifsilent skipifnotsilent; Tasks: runapp
Filename: "netsh"; Parameters: "advfirewall firewall add rule name=""XrayClinic Server"" dir=in action=allow protocol=TCP localport=9999"; Flags: runhidden skipifsilent; Tasks: firewall
Filename: "netsh"; Parameters: "advfirewall firewall add rule name=""XrayClinic Server Out"" dir=out action=allow protocol=TCP localport=9999"; Flags: runhidden skipifsilent; Tasks: firewall

[Registry]
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Server"; ValueType: string; ValueName: "InstallPath"; ValueData: "{app}"; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Server"; ValueType: string; ValueName: "Version"; ValueData: "1.1.0"; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Server"; ValueType: string; ValueName: "Arch"; ValueData: "{#Arch}"; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Server"; ValueType: dword; ValueName: "Installed"; ValueData: 1; Flags: uninsdeletekey
Root: HKLM; Subkey: "SOFTWARE\XrayClinic\Server"; ValueType: string; ValueName: "Port"; ValueData: "9999"; Flags: uninsdeletekey

[UninstallDelete]
Type: files; Name: "{app}\clinic.log"
Type: filesandordirs; Name: "{app}\logs"
Type: filesandordirs; Name: "{app}\data"
Type: filesandordirs; Name: "{app}\backups"

[UninstallRun]
Filename: "netsh"; Parameters: "advfirewall firewall delete rule name=""XrayClinic Server"" protocol=TCP localport=9999"; Flags: runhidden; RunOnceId: "DelFirewallIn"
Filename: "netsh"; Parameters: "advfirewall firewall delete rule name=""XrayClinic Server Out"" protocol=TCP localport=9999"; Flags: runhidden; RunOnceId: "DelFirewallOut"
