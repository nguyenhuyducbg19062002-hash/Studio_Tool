; Trình cài đặt Studio Tool (Inno Setup 6) → build-desktop\StudioTool-Setup-<version>.exe
; Được build-desktop.ps1 gọi sau khi đã tạo build-desktop\Studio Tool\ (runtime + app + ark.ico).
; Cài cho người dùng hiện tại, không cần admin: %LOCALAPPDATA%\Programs\Studio Tool.
; Lối tắt chạy runtime\bin\javaw.exe (chữ ký Oracle) – không có exe tự build nào để diệt virus chặn.
; Dữ liệu (DB, log, key) ở %USERPROFILE%\.studio-tool – gỡ cài đặt không xoá.

#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#define AppName "Studio Tool"
#define Stage "..\build-desktop\Studio Tool"
; Giá trị chèn vào Parameters: "..." nên dấu " quanh đường dẫn jar phải là "" (và nhân đôi lần nữa trong chuỗi #define)
#define JavaArgs "-Dark.desktop=true -Dfile.encoding=UTF-8 -Xmx2g -jar """"{app}\app\studio-tool-backend.jar"""""

[Setup]
AppId={{08F58D08-5DB7-463C-B73D-B965950AC1CC}
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} {#AppVersion}
AppPublisher=Studio Tool
DefaultDirName={localappdata}\Programs\{#AppName}
DisableProgramGroupPage=yes
DisableDirPage=auto
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\build-desktop
OutputBaseFilename=StudioTool-Setup-{#AppVersion}
SetupIconFile=ark.ico
UninstallDisplayIcon={app}\ark.ico
UninstallDisplayName={#AppName}
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
CloseApplications=no
#ifdef TestBuild
; bản thử nghiệm (build-desktop.ps1 không dùng): không ghi mục gỡ cài đặt, không tạo icon
Uninstallable=no
CreateUninstallRegKey=no
#endif

[Languages]
Name: "en"; MessagesFile: "compiler:Default.isl"

[CustomMessages]
en.DesktopIcon=Tạo biểu tượng Studio Tool trên Desktop
en.LaunchApp=Mở Studio Tool
en.AppRunning=Studio Tool đang chạy.%n%nHãy thoát app (chuột phải biểu tượng Studio Tool ở khay hệ thống, góc phải thanh taskbar › Thoát) rồi bấm OK để tiếp tục.

#ifndef TestBuild
[Tasks]
Name: "desktopicon"; Description: "{cm:DesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"
#endif

[Files]
Source: "{#Stage}\runtime\*"; DestDir: "{app}\runtime"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#Stage}\app\*"; DestDir: "{app}\app"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#Stage}\ark.ico"; DestDir: "{app}"; Flags: ignoreversion
Source: "dist\HUONG DAN.txt"; DestDir: "{app}"; Flags: ignoreversion

[InstallDelete]
; cập nhật: xoá Java / jar cũ để không lẫn file của bản trước
Type: filesandordirs; Name: "{app}\runtime"
Type: filesandordirs; Name: "{app}\app"

#ifndef TestBuild
[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\runtime\bin\javaw.exe"; Parameters: "{#JavaArgs}"; WorkingDir: "{app}"; IconFilename: "{app}\ark.ico"; Comment: "Tạo ảnh / video BytePlus"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\runtime\bin\javaw.exe"; Parameters: "{#JavaArgs}"; WorkingDir: "{app}"; IconFilename: "{app}\ark.ico"; Comment: "Tạo ảnh / video BytePlus"; Tasks: desktopicon
#endif

#ifndef TestBuild
[UninstallDelete]
; Lối tắt có thể do install-desktop.ps1 tạo (build-desktop.bat / bản zip) – Inno không ghi nhận nên phải xoá rõ ràng,
; kể cả khi lúc cài bỏ tick "Tạo biểu tượng trên Desktop". Xoá cả file còn sót trong thư mục cài (dữ liệu ở .studio-tool không bị đụng).
Type: files; Name: "{autodesktop}\{#AppName}.lnk"
Type: files; Name: "{userdesktop}\{#AppName}.lnk"
Type: files; Name: "{autoprograms}\{#AppName}.lnk"
Type: files; Name: "{userprograms}\{#AppName}.lnk"
Type: filesandordirs; Name: "{app}"
#endif

[Run]
Filename: "{app}\runtime\bin\javaw.exe"; Parameters: "{#JavaArgs}"; WorkingDir: "{app}"; Description: "{cm:LaunchApp}"; Flags: nowait postinstall skipifsilent

[Code]
{ Studio Tool đang chạy = có trả lời ở http://127.0.0.1:18090/api/v1/app/ping }
function AppRunning(): Boolean;
var
  Http: Variant;
  Status: Integer;
  Body: String;
begin
  Result := False;
  try
    Http := CreateOleObject('WinHttp.WinHttpRequest.5.1');
    Http.SetTimeouts(1000, 1000, 1000, 1000);
    Http.Open('GET', 'http://127.0.0.1:18090/api/v1/app/ping', False);
    Http.Send('');
    Status := Http.Status;
    Body := Http.ResponseText;
    Result := (Status = 200) and (Pos('studio-tool', Body) > 0);
  except
    Result := False;
  end;
end;

function WaitAppClosed(Silent: Boolean): Boolean;
begin
  Result := True;
  while AppRunning() do
  begin
    { chạy im lặng: hộp thoại tự trả OK → sẽ lặp mãi, nên dừng luôn }
    if Silent or (MsgBox(CustomMessage('AppRunning'), mbInformation, MB_OKCANCEL) = IDCANCEL) then
    begin
      Result := False;
      Exit;
    end;
  end;
end;

function InitializeSetup(): Boolean;
begin
  Result := WaitAppClosed(WizardSilent());
end;

function InitializeUninstall(): Boolean;
begin
  Result := WaitAppClosed(UninstallSilent());
end;
