#ifndef AppVersion
  #define AppVersion "0.4.0"
#endif

[Setup]
AppId={{D922F86A-390A-4E31-A948-EA7D4A0279F1}}
AppName=Deadman Switch
AppVersion={#AppVersion}
DefaultDirName={autopf}\Deadman Switch
DisableDirPage=yes
DefaultGroupName=Deadman Switch
OutputDir=..\target\installer
OutputBaseFilename=deadman-switch-setup-v{#AppVersion}-windows-x86_64
PrivilegesRequired=admin
ArchitecturesInstallIn64BitMode=x64
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
UninstallDisplayIcon={app}\deadman-switch.exe

[Files]
Source: "..\target\release\deadman-switch.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "windows.ps1"; DestDir: "{app}"; Flags: ignoreversion

[Run]
Filename: "powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -File ""{app}\windows.ps1"" -BinaryPath ""{app}\deadman-switch.exe"" -Version ""{#AppVersion}"""; Description: "Configure and start Deadman Switch"; Flags: postinstall skipifsilent waituntilterminated

[UninstallRun]
Filename: "{sys}\schtasks.exe"; Parameters: "/Delete /TN ""Deadman Switch"" /F"; Flags: runhidden waituntilterminated
