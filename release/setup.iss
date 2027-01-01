[Setup]
AppId=woozam.HyewonRemote
AppName=혜원리모컨
AppVersion=2.11.0
AppPublisher=woozam
AppPublisherURL=https://woozam.github.io/hyewon-remote/
DefaultDirName={localappdata}\HyewonRemote
PrivilegesRequired=lowest
DisableDirPage=yes
DisableProgramGroupPage=yes
UninstallDisplayIcon={app}\Glide.exe
SetupIconFile=remote.ico
OutputDir=..\dist\public
OutputBaseFilename=HyewonSetup
WizardStyle=modern
Compression=lzma2
SolidCompression=yes
CloseApplications=no
RestartApplications=no
DisableWelcomePage=no
VersionInfoVersion=2.11.0.0
[Languages]
Name: "ko"; MessagesFile: "compiler:Languages\Korean.isl"
[Files]
Source: "..\obj\Glide.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\obj\Glide.exe"; DestDir: "{app}"; DestName: "ChromeHost.exe"; Flags: onlyifdoesntexist
Source: "host.json"; DestDir: "{app}"; Flags: ignoreversion
Source: "installed.flag"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\dist\Chrome\manifest.json"; DestDir: "{app}\Chrome"; Flags: ignoreversion
Source: "..\dist\Chrome\worker.js"; DestDir: "{app}\Chrome"; Flags: ignoreversion
[Icons]
Name: "{userdesktop}\혜원리모컨"; Filename: "{app}\Glide.exe"
Name: "{userprograms}\혜원리모컨"; Filename: "{app}\Glide.exe"
[Registry]
Root: HKCU; Subkey: "Software\Google\Chrome\NativeMessagingHosts\com.woozam.glide"; ValueType: string; ValueData: "{app}\host.json"; Flags: uninsdeletekey
[Run]
Filename: "{app}\Glide.exe"; Flags: nowait skipifsilent
Filename: "{app}\Glide.exe"; Parameters: "--startup"; Flags: nowait skipifnotsilent
Filename: "{sys}\netsh.exe"; Parameters: "advfirewall firewall add rule name=""Hyewon Remote UDP"" dir=in action=allow protocol=UDP localport=41782 remoteip=LocalSubnet profile=private program=""{app}\Glide.exe"""; Verb: "runas"; Description: "개인 네트워크에서 같은 서브넷의 연결 허용 (관리자 승인 필요)"; Flags: postinstall shellexec skipifsilent unchecked
Filename: "{app}\Chrome"; Description: "OTT 제어용 Chrome 확장 폴더 열기"; Flags: postinstall shellexec skipifsilent unchecked
Filename: "chrome.exe"; Parameters: "chrome://extensions/"; Description: "Chrome 확장 관리 열기 (개발자 모드에서 Chrome 폴더 선택)"; Flags: postinstall shellexec skipifsilent unchecked
[UninstallRun]
Filename: "{app}\Glide.exe"; Parameters: "--quit"; Flags: waituntilterminated skipifdoesntexist
[Code]
function PrepareToInstall(var NeedsRestart: Boolean): String;
var Exe: String; Code: Integer;
begin
  Result := '';
  Exe := ExpandConstant('{app}\Glide.exe');
  if FileExists(Exe) then begin
    Exec(Exe, '--quit', '', SW_HIDE, ewWaitUntilTerminated, Code);
    Sleep(1000);
  end;
end;
procedure CurUninstallStepChanged(Step: TUninstallStep);
var Cmd: String;
begin
  if Step=usUninstall then
    if RegQueryStringValue(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Run','GlideUDP', Cmd) then
      if Pos(ExpandConstant('{app}\Glide.exe'), Cmd)>0 then
        RegDeleteValue(HKCU,'Software\Microsoft\Windows\CurrentVersion\Run','GlideUDP');
end;
