; Trình cài đặt Studio Tool (Inno Setup 6) → build-desktop\StudioTool-Setup-<version>.exe
; Được build-desktop.ps1 gọi sau khi đã tạo build-desktop\Studio Tool\ (runtime + app + ark.ico).
; Cài cho người dùng hiện tại, không cần admin: %LOCALAPPDATA%\Programs\Studio Tool.
; Lối tắt chạy runtime\bin\javaw.exe (chữ ký Oracle) – không có exe tự build nào để diệt virus chặn.
; Dữ liệu (DB, log, key) ở %USERPROFILE%\.studio-tool – gỡ cài đặt không xoá.

#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#define AppName "Studio Tool"
#ifndef Stage
  #define Stage "..\build-desktop\Studio Tool"
#endif
; Dấu bộ Java kèm app (build-desktop.ps1 tính); trống = luôn chép Java
#ifndef RuntimeStamp
  #define RuntimeStamp ""
#endif
; Cổng + thư mục dữ liệu + tham số Java thêm: chỉ đổi khi thử nghiệm (TestBuild)
#ifndef Port
  #define Port "18090"
#endif
#ifndef DataDir
  #define DataDir "{%USERPROFILE}\.studio-tool"
#endif
#ifndef TestJavaArgs
  #define TestJavaArgs ""
#endif
; Giá trị chèn vào Parameters: "..." nên dấu " quanh đường dẫn jar phải là "" (và nhân đôi lần nữa trong chuỗi #define)
#define JavaArgs "-Dark.desktop=true -Dfile.encoding=UTF-8 -XX:MaxRAMPercentage=30 -XX:+UseStringDeduplication -jar """"{app}\app\studio-tool-backend.jar"""""

[Setup]
#ifdef TestBuild
; bản thử: mã app + thư mục riêng → không đụng bản đang cài thật
AppId=StudioToolTest
UsePreviousAppDir=no
#else
AppId={{08F58D08-5DB7-463C-B73D-B965950AC1CC}
#endif
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} {#AppVersion}
AppPublisher=Studio Tool
#ifdef TestBuild
DefaultDirName={#TestDir}
#else
DefaultDirName={localappdata}\Programs\{#AppName}
#endif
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
; Sổ gỡ của bản cũ có lệnh xoá cả thư mục cài: ghi sổ mới, không ghi nối vào sổ đó
UninstallLogMode=overwrite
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
en.AutoClose=Studio Tool (bản cũ) đang chạy.%n%nBấm OK để trình cài tự đóng app rồi cập nhật lên bản mới. Clip / ảnh đang tạo dở không mất: mở lại app rồi bấm Chạy để tiếp tục.
en.Cleaning=Đang tắt bản cũ / dọn bản cũ…
en.InstallingJar=Đang chép Studio Tool (phần mềm diệt virus có thể quét khoảng 1 phút)…
en.JarFailed=Không chép được file app (studio-tool-backend.jar) – phần mềm diệt virus đang giữ / chặn file.%n%nHãy tạm tắt Avast (hoặc thêm thư mục cài vào ngoại lệ) rồi chạy lại file cài đặt.
en.JarKeptOld=%n%nBản cũ vẫn được giữ lại và dùng được – app sẽ báo lại "Có bản mới" để cập nhật lần sau.

#ifndef TestBuild
[Tasks]
Name: "desktopicon"; Description: "{cm:DesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"
#endif

[Files]
Source: "{#Stage}\runtime\*"; DestDir: "{app}\runtime"; Excludes: "studio-runtime.txt"; Flags: ignoreversion recursesubdirs createallsubdirs; Check: NeedRuntime
; dấu bộ Java chép SAU CÙNG: chép dở thì không có dấu → lần sau chép lại đủ
Source: "{#Stage}\runtime\studio-runtime.txt"; DestDir: "{app}\runtime"; Flags: ignoreversion; Check: NeedRuntime
; jar (~90 MB) KHÔNG chép kiểu thường: Inno ghi file tạm rồi đổi tên, mà Avast quét jar mới ghi tới ~30-40 giây và giữ file
; → đổi tên lỗi "file in use" sau 4 lần thử → Setup tự huỷ. Code bên dưới tự chép và chờ tới khi xong (InstallJar).
Source: "{#Stage}\app\studio-tool-backend.jar"; Flags: dontcopy nocompression
; (nocompression: jar vốn đã nén, nén lại chỉ nhỏ thêm chút mà giải nén mất nhiều giây)
Source: "{#Stage}\ark.ico"; DestDir: "{app}"; Flags: ignoreversion
Source: "dist\HUONG DAN.txt"; DestDir: "{app}"; Flags: ignoreversion
; hướng dẫn PDF đi trong bộ cài (23/12/2026: chỉ gửi 1 file Setup, không còn thư mục Gui-cho-nguoi-dung)
Source: "..\docs\HuongDan-StudioTool.pdf"; DestDir: "{app}"; DestName: "Huong dan su dung Studio Tool.pdf"; Flags: ignoreversion
; tắt app cũ trước khi cài (giải nén ra {tmp} lúc bắt đầu) + dọn bản cũ ở thư mục khác sau khi cài
Source: "cleanup-old-installs.ps1"; Flags: dontcopy
Source: "cleanup-old-installs.ps1"; DestDir: "{app}"; Flags: ignoreversion

; 25/12/2026: KHÔNG xoá {app}\runtime trước khi cài nữa. Trước đây Java cũ bị xoá ngay đầu bước cài; nếu Setup bị huỷ / diệt
; virus chặn lúc chép runtime mới thì không còn javaw.exe → bấm icon không mở được app. Giờ chép đè từng file (ignoreversion):
; lỗi giữa chừng thì vẫn còn Java cũ chạy được. File thừa của Java cũ (nếu có) không ảnh hưởng.

#ifndef TestBuild
[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\runtime\bin\javaw.exe"; Parameters: "{#JavaArgs}"; WorkingDir: "{app}"; IconFilename: "{app}\ark.ico"; Comment: "Tạo ảnh / video BytePlus"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\runtime\bin\javaw.exe"; Parameters: "{#JavaArgs}"; WorkingDir: "{app}"; IconFilename: "{app}\ark.ico"; Comment: "Tạo ảnh / video BytePlus"; Tasks: desktopicon
Name: "{autoprograms}\Hướng dẫn sử dụng {#AppName}"; Filename: "{app}\Huong dan su dung Studio Tool.pdf"
#endif

#ifndef TestBuild
[UninstallDelete]
; Lối tắt có thể do install-desktop.ps1 tạo (build-desktop.bat / bản zip) – Inno không ghi nhận nên phải xoá rõ ràng,
; kể cả khi lúc cài bỏ tick "Tạo biểu tượng trên Desktop".
; Trong {app} chỉ xoá đúng phần của app: người dùng có thể đặt thư mục dự án ở đó. Java / jar không nằm đủ trong sổ gỡ (bỏ qua
; khi cập nhật, hoặc do [Code] chép) nên phải khai ở đây.
Type: files; Name: "{autodesktop}\{#AppName}.lnk"
Type: files; Name: "{userdesktop}\{#AppName}.lnk"
Type: files; Name: "{autoprograms}\{#AppName}.lnk"
Type: files; Name: "{userprograms}\{#AppName}.lnk"
Type: filesandordirs; Name: "{app}\runtime"
Type: files; Name: "{app}\app\studio-tool-backend.jar*"
Type: dirifempty; Name: "{app}\app"
Type: dirifempty; Name: "{app}"
#endif

[Run]
Filename: "{app}\runtime\bin\javaw.exe"; Parameters: "{#JavaArgs}"; WorkingDir: "{app}"; Description: "{cm:LaunchApp}"; Flags: nowait postinstall skipifsilent; Check: JarInstalled
; app tự cập nhật (Setup /SILENT /RESTARTAPP=1): mở lại app ở cuối CurStepChanged(ssPostInstall) – KHÔNG để ở đây vì
; mục [Run] không có postinstall chạy TRƯỚC ssPostInstall, lúc đó jar chưa được chép (InstallJar) → app không mở được

[Code]
var
  RuntimeChecked, RuntimeNeeded, FastStopped: Boolean;

function RelaunchRequested(): Boolean;
begin
  Result := ExpandConstant('{param:RESTARTAPP|0}') = '1';
end;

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
    Http.Open('GET', 'http://127.0.0.1:{#Port}/api/v1/app/ping', False);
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

{ App tự cập nhật từ bản biết tự tải lại trang (UpdateService truyền /FASTUPDATE=1) }
function FastUpdate(): Boolean;
begin
  Result := WizardSilent() and RelaunchRequested() and (ExpandConstant('{param:FASTUPDATE|0}') = '1');
end;

{ Tiến trình app giữ file app.lock mở suốt đời nó: mở độc quyền được = app đã thoát hẳn }
function AppLockFree(): Boolean;
var
  F: TFileStream;
  Name: String;
begin
  Result := True;
  Name := ExpandConstant('{#DataDir}\app.lock');
  if not FileExists(Name) then Exit;
  try
    F := TFileStream.Create(Name, fmOpenReadWrite or fmShareExclusive);
    F.Free;
  except
    Result := False;
  end;
end;

{ Xin app thoát gọn thẳng qua API rồi chờ thoát hẳn (tối đa 60 giây) – không qua PowerShell (có máy hơn 20 giây mới chạy) }
function StopFast(): Boolean;
var
  Http: Variant;
  I: Integer;
begin
  try
    Http := CreateOleObject('WinHttp.WinHttpRequest.5.1');
    Http.SetTimeouts(1000, 1000, 3000, 3000);
    Http.Open('POST', 'http://127.0.0.1:{#Port}/api/v1/app/quit', False);
    Http.SetRequestHeader('X-Studio-Installer', '1');
    Http.Send('');
  except
    Log('StopFast: ' + GetExceptionMessage);
  end;
  for I := 1 to 300 do
  begin
    if AppLockFree() then Break;
    Sleep(200);
  end;
  Result := AppLockFree() and not AppRunning();
  Log('StopFast: stopped = ' + IntToStr(Ord(Result)));
end;

{ Bộ Java đang cài đúng là bộ trong Setup này → khỏi chép lại. Chỉ xét một lần, trước khi chép file. }
function NeedRuntime(): Boolean;
var
  Stamp: AnsiString;
  Dir: String;
begin
  if not RuntimeChecked then
  begin
    RuntimeChecked := True;
    RuntimeNeeded := True;
    Dir := ExpandConstant('{app}\runtime');
    if ('{#RuntimeStamp}' <> '') and FileExists(Dir + '\bin\javaw.exe') and FileExists(Dir + '\bin\server\jvm.dll')
      and FileExists(Dir + '\lib\modules') and LoadStringFromFile(Dir + '\studio-runtime.txt', Stamp) then
      RuntimeNeeded := Trim(String(Stamp)) <> '{#RuntimeStamp}';
    Log('NeedRuntime = ' + IntToStr(Ord(RuntimeNeeded)));
  end;
  Result := RuntimeNeeded;
end;

{ Chạy cleanup-old-installs.ps1 (ẩn cửa sổ) }
procedure RunCleanup(Script, Params: String; Wait: TExecWait);
var
  Code: Integer;
begin
#ifdef TestBuild
  Log('TestBuild: skip cleanup ' + Params);
  Exit;
#endif
  Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'),
    '-NoProfile -ExecutionPolicy Bypass -File "' + Script + '" ' + Params, '', SW_HIDE, Wait, Code);
end;

{ Bản cũ đang chạy → hỏi 1 lần rồi tự tắt (không bắt người dùng tìm biểu tượng khay hệ thống). Chạy im lặng → tắt luôn. }
function InitializeSetup(): Boolean;
begin
  Result := True;
  ExtractTemporaryFile('cleanup-old-installs.ps1');
  if AppRunning() and not WizardSilent() then
    if MsgBox(CustomMessage('AutoClose'), mbInformation, MB_OKCANCEL) = IDCANCEL then
    begin
      Result := False;
      Exit;
    end;
  if FastUpdate() then FastStopped := StopFast();
  if not FastStopped then RunCleanup(ExpandConstant('{tmp}\cleanup-old-installs.ps1'), '-Stop', ewWaitUntilTerminated);
end;

function JarInstalled(): Boolean;
begin
  Result := FileExists(ExpandConstant('{app}\app\studio-tool-backend.jar'));
end;

{ Chép jar vào thư mục cài \app (đè jar cũ), thử lại tới ~3 phút trong lúc phần mềm diệt virus còn đang quét / giữ file.
  Không chép được: jar cũ (nếu có) vẫn còn nguyên → app vẫn mở được bản cũ. Báo lỗi bằng SuppressibleMsgBox: tự cập nhật
  chạy /SUPPRESSMSGBOXES nên không có hộp thoại chặn Setup chờ người bấm (MsgBox thường không bị tham số này tắt). }
function MoveFileEx(OldName, NewName: String; Flags: Cardinal): Boolean;
  external 'MoveFileExW@kernel32.dll stdcall';

{ Chép jar qua file tạm cùng thư mục rồi đổi tên đè lên (REPLACE_EXISTING + WRITE_THROUGH): mất điện / bị huỷ giữa chừng thì
  jar cũ còn nguyên, không bao giờ có jar chép dở. }
function FlushFileBuffers(Handle: THandle): Boolean;
  external 'FlushFileBuffers@kernel32.dll stdcall';

{ Ép nội dung xuống đĩa: WRITE_THROUGH chỉ bảo đảm việc đổi tên, mất điện ngay sau đó có thể còn jar rỗng }
function FlushFile(Name: String): Boolean;
var
  F: TFileStream;
begin
  Result := False;
  try
    F := TFileStream.Create(Name, fmOpenReadWrite or fmShareDenyWrite);
    try
      Result := FlushFileBuffers(F.Handle);
    finally
      F.Free;
    end;
  except
    Log('FlushFile: ' + GetExceptionMessage);
  end;
end;

function ReplaceJar(Src, Dst: String): Boolean;
begin
  Result := FileCopy(Src, Dst + '.new', False) and FlushFile(Dst + '.new') and MoveFileEx(Dst + '.new', Dst, 9);
  if not Result then DeleteFile(Dst + '.new');
end;

procedure InstallJar();
var
  Src, Dst, Msg: String;
  I, Code: Integer;
  Ok, HadOld: Boolean;
begin
  WizardForm.StatusLabel.Caption := ExpandConstant('{cm:InstallingJar}');
  ExtractTemporaryFile('studio-tool-backend.jar');
  Src := ExpandConstant('{tmp}\studio-tool-backend.jar');
  Dst := ExpandConstant('{app}\app\studio-tool-backend.jar');
  ForceDirectories(ExpandConstant('{app}\app'));
  HadOld := FileExists(Dst);
  Ok := False;
  for I := 1 to 90 do
  begin
    if ReplaceJar(Src, Dst) then
    begin
      Ok := True;
      Break;
    end;
    Sleep(2000);
  end;
  if not Ok then
  begin
    Msg := ExpandConstant('{cm:JarFailed}');
    if HadOld then Msg := Msg + ExpandConstant('{cm:JarKeptOld}');
    Log('InstallJar: copy failed after 90 tries, old jar kept = ' + IntToStr(Ord(HadOld)));
    SuppressibleMsgBox(Msg, mbError, MB_OK, IDOK);
  end;
  { javaw.exe vừa cài cũng bị quét: mở ngay thì "Access is denied" → chạy thử "javaw -version" tới khi được (tối đa ~1 phút)
    để nút "Mở Studio Tool" ở cuối không lỗi }
  for I := 1 to 30 do
  begin
    if Exec(ExpandConstant('{app}\runtime\bin\javaw.exe'), '-version', '', SW_HIDE, ewWaitUntilTerminated, Code) then Break;
    Sleep(2000);
  end;
end;

{ Ngay trước khi chép file: tắt lần nữa phòng khi người dùng mở lại app trong lúc bấm Next.
  Sau khi cài: xoá bản Studio Tool ở thư mục khác + trỏ lối tắt / ghim taskbar cũ về bản này. }
procedure CurStepChanged(CurStep: TSetupStep);
var
  Code: Integer;
  Extra: String;
begin
  if CurStep = ssInstall then
  begin
    WizardForm.StatusLabel.Caption := CustomMessage('Cleaning');
    if not (FastStopped and AppLockFree()) then
      RunCleanup(ExpandConstant('{tmp}\cleanup-old-installs.ps1'), '-Stop', ewWaitUntilTerminated);
    { sắp chép đè Java: bỏ dấu cũ, lỡ dừng giữa chừng thì lần sau vẫn chép đủ }
    if NeedRuntime() then DeleteFile(ExpandConstant('{app}\runtime\studio-runtime.txt'));
  end
  else if CurStep = ssPostInstall then
  begin
    InstallJar();
    if FastUpdate() then Extra := '-Dark.updated=true ' else Extra := '';
    { cập nhật nhanh: mở app trước, dọn bản ở thư mục khác chạy nền sau }
    if not FastUpdate() then
      RunCleanup(ExpandConstant('{app}\cleanup-old-installs.ps1'), '-NewDir "' + ExpandConstant('{app}') + '"', ewWaitUntilTerminated);
    if RelaunchRequested() and JarInstalled() then
      Exec(ExpandConstant('{app}\runtime\bin\javaw.exe'),
        '{#TestJavaArgs}' + Extra + '-Dark.desktop=true -Dfile.encoding=UTF-8 -XX:MaxRAMPercentage=30 -XX:+UseStringDeduplication -jar "' + ExpandConstant('{app}\app\studio-tool-backend.jar') + '"',
        ExpandConstant('{app}'), SW_SHOWNORMAL, ewNoWait, Code);
    if FastUpdate() then
      RunCleanup(ExpandConstant('{app}\cleanup-old-installs.ps1'), '-NewDir "' + ExpandConstant('{app}') + '"', ewNoWait);
  end;
end;

function InitializeUninstall(): Boolean;
begin
  Result := WaitAppClosed(UninstallSilent());
end;
