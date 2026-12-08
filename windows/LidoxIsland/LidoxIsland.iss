; Lidox Island for Windows — Inno Setup installer.
; CI builds this with:
;   ISCC.exe /DMyAppVersion=<windows/VERSION> windows\LidoxIsland\LidoxIsland.iss
; The publish output (dotnet publish) must be in windows\dist\publish\.

#ifndef MyAppVersion
  #define MyAppVersion "0.1"
#endif

#define MyAppName "Lidox Island"
#define MyAppPublisher "Lidox"
#define MyAppExeName "LidoxIsland.exe"

[Setup]
AppId={{8F3A2B1C-4D5E-4F6A-9B8C-7D6E5F4A3B2C}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={autopf}\LidoxIsland
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
SetupIconFile=app.ico
OutputDir=..\dist
OutputBaseFilename=LidoxIsland-Setup-win
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
; Per-user install: no admin prompt, updates install over the old version.
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
CloseApplications=yes
RestartApplications=no
UninstallDisplayIcon={app}\{#MyAppExeName}

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"; GroupDescription: "Additional shortcuts:"
Name: "startupicon"; Description: "Start Lidox Island with Windows"; GroupDescription: "Additional shortcuts:"

[Files]
Source: "..\dist\publish\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon
Name: "{autostartup}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: startupicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Launch Lidox Island now"; Flags: nowait postinstall shellexec skipifsilent
