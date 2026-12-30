; Instalator Ciastka dla Windowsa. Buduje go GitHub Actions.
[Setup]
AppId={{6C1F6C0B-5D0B-4B0E-9C53-C1A57EC0F00D}
AppName=Ciastek
AppVersion={#Wersja}
AppPublisher=Ciat3k
DefaultDirName={localappdata}\Programs\Ciastek
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputBaseFilename=Ciastek-instalator
OutputDir=..\wynik
Compression=lzma2/fast
SolidCompression=yes
WizardStyle=modern
SetupIconFile=ciastek.ico
UninstallDisplayIcon={app}\ciastek.ico
CloseApplications=no

[Languages]
Name: "pl"; MessagesFile: "compiler:Languages\Polish.isl"

[Files]
Source: "paczka\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{autoprograms}\Ciastek"; Filename: "{app}\python\pythonw.exe"; Parameters: """{app}\jarvis.py"""; WorkingDir: "{app}"; IconFilename: "{app}\ciastek.ico"
Name: "{autodesktop}\Ciastek"; Filename: "{app}\python\pythonw.exe"; Parameters: """{app}\jarvis.py"""; WorkingDir: "{app}"; IconFilename: "{app}\ciastek.ico"

[Run]
Filename: "{app}\python\pythonw.exe"; Parameters: """{app}\jarvis.py"""; WorkingDir: "{app}"; Description: "Uruchom Ciastka"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "{app}\python\python.exe"; Parameters: """{app}\jarvis.py"" --odinstaluj"; Flags: runhidden waituntilterminated; RunOnceId: "Autostart"

[Code]
// Dzialajacy Ciastek trzyma pliki, wiec przed instalacja i usunieciem trzeba go zamknac
procedure Zamknij();
var
  Kod: Integer;
begin
  Exec('powershell.exe', '-NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.ExecutablePath -like ''' + ExpandConstant('{localappdata}') + '\Programs\Ciastek\python\*'' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }"', '', SW_HIDE, ewWaitUntilTerminated, Kod);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Zamknij();
  Result := '';
end;

function InitializeUninstall(): Boolean;
begin
  Zamknij();
  Result := True;
end;
