; Vidora Studio - Windows installer (Inno Setup 6).
; Built by: node package-win.js  (needs the portable build in dist\VidoraStudio-win32-x64)
; Installs per user (no admin) into %LOCALAPPDATA%\Programs\Vidora Studio, because the app
; writes its data (accounts, cookies, Chrome profiles, logs) next to its own files.
; Reinstalling / upgrading keeps resources\app\data; uninstall asks before deleting it.

#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#ifndef SrcDir
  #define SrcDir "dist\VidoraStudio-win32-x64"
#endif

[Setup]
AppId={{D189A402-5BFE-4147-A0CE-BAEE1D04E332}
AppName=Vidora Studio
AppVersion={#AppVersion}
AppVerName=Vidora Studio {#AppVersion}
AppPublisher=Vidora Studio
DefaultDirName={localappdata}\Programs\Vidora Studio
DefaultGroupName=Vidora Studio
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=dist
OutputBaseFilename=VidoraStudio-Setup-{#AppVersion}
SetupIconFile=icon.ico
UninstallDisplayIcon={app}\VidoraStudio.exe
UninstallDisplayName=Vidora Studio
WizardStyle=modern
Compression=lzma2/max
SolidCompression=yes
CloseApplications=yes
RestartApplications=no

[Messages]
; Giao diện bộ cài bằng tiếng Việt (Inno Setup không kèm sẵn tiếng Việt).
SetupAppTitle=Cài đặt
SetupWindowTitle=Cài đặt %1
UninstallAppTitle=Gỡ cài đặt
UninstallAppFullTitle=Gỡ cài đặt %1
ButtonBack=< &Quay lại
ButtonNext=&Tiếp >
ButtonInstall=&Cài đặt
ButtonOK=OK
ButtonCancel=Hủy
ButtonYes=&Có
ButtonNo=&Không
ButtonFinish=&Hoàn tất
ButtonBrowse=&Chọn...
ButtonWizardBrowse=C&họn...
ExitSetupTitle=Thoát cài đặt
ExitSetupMessage=Chưa cài xong. Nếu thoát bây giờ, Vidora Studio sẽ chưa được cài.%n%nBạn có thể chạy lại bộ cài sau.%n%nThoát cài đặt?
WelcomeLabel1=Chào mừng đến với bộ cài [name]
WelcomeLabel2=Bộ cài sẽ cài [name/ver] vào máy của bạn.%n%nNên đóng các ứng dụng khác trước khi tiếp tục.
WizardSelectDir=Chọn thư mục cài đặt
SelectDirDesc=Cài [name] vào đâu?
SelectDirLabel3=Bộ cài sẽ cài [name] vào thư mục sau. Nên giữ nguyên thư mục mặc định (app cần quyền ghi dữ liệu vào thư mục này).
SelectDirBrowseLabel=Bấm Tiếp để tiếp tục. Muốn chọn thư mục khác, bấm Chọn.
DiskSpaceMBLabel=Cần ít nhất [mb] MB dung lượng trống.
DirExistsTitle=Thư mục đã tồn tại
DirExists=Thư mục:%n%n%1%n%nđã tồn tại. Vẫn cài vào thư mục này?
WizardSelectTasks=Tùy chọn thêm
SelectTasksDesc=Chọn các việc bộ cài sẽ làm thêm.
SelectTasksLabel2=Chọn các mục bạn muốn khi cài [name], rồi bấm Tiếp.
WizardReady=Sẵn sàng cài đặt
ReadyLabel1=Bộ cài đã sẵn sàng cài [name] vào máy.
ReadyLabel2a=Bấm Cài đặt để bắt đầu, hoặc Quay lại để xem / đổi thiết lập.
ReadyMemoDir=Thư mục cài đặt:
ReadyMemoTasks=Tùy chọn thêm:
WizardPreparing=Đang chuẩn bị
PreparingDesc=Bộ cài đang chuẩn bị cài [name].
ApplicationsFound=Các ứng dụng sau đang dùng file cần cập nhật. Nên để bộ cài tự đóng chúng.
ApplicationsFound2=Các ứng dụng sau đang dùng file cần cập nhật. Nên để bộ cài tự đóng chúng. Cài xong, bộ cài sẽ thử mở lại.
CloseApplications=&Tự đóng các ứng dụng
DontCloseApplications=&Không đóng
WizardInstalling=Đang cài đặt
InstallingLabel=Vui lòng chờ trong lúc cài [name]...
FinishedHeadingLabel=Đã cài xong [name]
FinishedLabelNoIcons=Đã cài [name] vào máy.
FinishedLabel=Đã cài [name] vào máy. Mở app bằng biểu tượng trên Desktop hoặc trong Start Menu.
ClickFinish=Bấm Hoàn tất để thoát bộ cài.
ConfirmUninstall=Gỡ hoàn toàn %1 khỏi máy?
UninstallStatusLabel=Vui lòng chờ trong lúc gỡ %1.
UninstalledAll=Đã gỡ %1 khỏi máy.
UninstalledMost=Đã gỡ xong %1.%n%nMột số mục không xóa được, bạn có thể xóa tay.
AdditionalIcons=Biểu tượng:

[CustomMessages]
CreateDesktopIcon=Tạo biểu tượng trên Desktop
LaunchProgram=Mở Vidora Studio
DeleteData=Xóa luôn dữ liệu của Vidora Studio (tài khoản, cookie, profile Chrome, log và file đã tải trong thư mục cài đặt)?%n%nChọn Không để giữ lại, cài lại sau sẽ dùng tiếp được.

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[InstallDelete]
; Replace old code on upgrade, but never touch resources\app\data (accounts, cookies, profiles).
Type: filesandordirs; Name: "{app}\resources\app\node_modules"
Type: filesandordirs; Name: "{app}\resources\app\public"
Type: files; Name: "{app}\resources\app\*.js"

[Files]
Source: "{#SrcDir}\*"; DestDir: "{app}"; Excludes: "\resources\app\data,\resources\app\debug_log.txt,\resources\app\__DOWNLOADS__,\resources\app\__TEMP__,\TAO_SHORTCUT.bat"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\Vidora Studio"; Filename: "{app}\VidoraStudio.exe"; WorkingDir: "{app}"; AppUserModelID: "com.vidora.studio"
Name: "{autodesktop}\Vidora Studio"; Filename: "{app}\VidoraStudio.exe"; WorkingDir: "{app}"; AppUserModelID: "com.vidora.studio"; Tasks: desktopicon

[Run]
Filename: "{app}\VidoraStudio.exe"; Description: "{cm:LaunchProgram}"; Flags: nowait postinstall skipifsilent

[UninstallRun]
; The app must be closed before its files can be removed.
Filename: "{sys}\taskkill.exe"; Parameters: "/f /t /im VidoraStudio.exe"; Flags: runhidden; RunOnceId: "CloseVidora"
; Captcha Chrome / chromedriver started by the app keep data\captcha_profiles locked; close only those using this install.
Filename: "{sys}\WindowsPowerShell\v1.0\powershell.exe"; Parameters: "-NoProfile -ExecutionPolicy Bypass -Command ""Get-CimInstance Win32_Process | Where-Object {{ $_.Name -in 'chrome.exe','chromedriver.exe' -and $_.CommandLine -like '*{app}*' } | ForEach-Object {{ Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"""; Flags: runhidden; RunOnceId: "CloseVidoraChrome"

[Code]
procedure CurStepChanged(CurStep: TSetupStep);
begin
  // Tells the app it was installed by this setup, so it leaves desktop icons to the installer.
  if CurStep = ssPostInstall then
    SaveStringToFile(ExpandConstant('{app}\installed-by-setup'), 'Vidora Studio {#AppVersion}', False);
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Answer: Integer;
begin
  if CurUninstallStep = usPostUninstall then
  begin
    // Data is only deleted when a person explicitly answers Yes. A silent uninstall
    // (/SILENT, /VERYSILENT, /SUPPRESSMSGBOXES) always keeps it.
    Answer := IDNO;
    if not UninstallSilent() then
      Answer := SuppressibleMsgBox(CustomMessage('DeleteData'), mbConfirmation, MB_YESNO or MB_DEFBUTTON2, IDNO);
    if Answer = IDYES then
      DelTree(ExpandConstant('{app}'), True, True, True)
    else
      DeleteFile(ExpandConstant('{app}\installed-by-setup'));
  end;
end;
