[Setup]
AppId={{820DAF7D-B026-4CCC-88D2-7675AE80ECE3}
AppName=Rizo Server
AppVersion={#RizoVersion}
AppPublisher=Rizo
DefaultDirName={localappdata}\Programs\Rizo Server
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
AppMutex=RizoServer.Installed
UninstallDisplayIcon={app}\RizoServer.exe
OutputBaseFilename=RizoServer-Setup
Compression=lzma2
SolidCompression=yes
WizardStyle=modern

[Files]
Source: "RizoServer.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "RizoServer.exe.config"; DestDir: "{app}"; Flags: ignoreversion
Source: "QRCoder.LICENSE.txt"; DestDir: "{app}\licenses"; Flags: ignoreversion
Source: "{#NodeRuntime}\node.exe"; DestDir: "{app}\runtime"; Flags: ignoreversion
Source: "{#NodeRuntime}\LICENSE"; DestDir: "{app}\licenses"; DestName: "Node.js.LICENSE.txt"; Flags: ignoreversion
Source: "..\server\server.mjs"; DestDir: "{app}\server"; Flags: ignoreversion
Source: "..\server\data\*.mjs"; DestDir: "{app}\server\data"; Flags: ignoreversion
Source: "..\server\domain\*.mjs"; DestDir: "{app}\server\domain"; Flags: ignoreversion
Source: "..\server\presentation\*.mjs"; DestDir: "{app}\server\presentation"; Flags: ignoreversion
Source: "..\server\.env.example"; DestDir: "{app}\server"; Flags: ignoreversion
Source: "..\server\.env.example"; DestDir: "{app}\server"; DestName: ".env"; Flags: onlyifdoesntexist uninsneveruninstall

[Icons]
Name: "{userprograms}\Rizo Server"; Filename: "{app}\RizoServer.exe"; WorkingDir: "{app}"

[Run]
Filename: "{app}\RizoServer.exe"; Description: "Rizo Server’ni ochish"; Flags: nowait postinstall skipifsilent
