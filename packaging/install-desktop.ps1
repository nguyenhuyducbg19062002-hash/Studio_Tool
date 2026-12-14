# Cài bản app đã đóng gói vào %LOCALAPPDATA%\Programs\Studio Tool – hoặc vào thư mục đã cài trước đó (không cần quyền admin)
# và tạo lối tắt "Studio Tool" trên Desktop + Start Menu. -Launch: mở app sau khi cài.
# Dữ liệu (DB, log, cấu hình) ở %USERPROFILE%\.studio-tool – cài lại / cập nhật không mất.
# Dùng được cả từ repo (build-desktop.ps1 gọi) lẫn từ thư mục giải nén của file zip gửi đi ("Cai dat Studio Tool.bat").
param([Parameter(Mandatory = $true)][string]$Source, [switch]$Launch)
$ErrorActionPreference = 'Stop'
$appName = 'Studio Tool'
$regKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\{08F58D08-5DB7-463C-B73D-B965950AC1CC}_is1'
$target = Join-Path $env:LOCALAPPDATA "Programs\$appName"
# Đã cài trước đó (bằng Setup.exe có thể chọn thư mục khác, vd D:\...) → cập nhật đúng chỗ đó, không đẻ thêm bản thứ hai.
# Trước đây luôn cài vào %LOCALAPPDATA% nên lối tắt / app cũ ở thư mục kia vẫn chạy bản cũ sau khi "cập nhật".
$prev = Get-ItemProperty $regKey -ErrorAction SilentlyContinue
foreach ($p in @($prev.'Inno Setup: App Path', $prev.InstallLocation)) {
    if ($p -and (Test-Path (Join-Path $p 'app\studio-tool-backend.jar'))) { $target = $p; break }
}
$target = [IO.Path]::GetFullPath($target).TrimEnd('\')
$Source = [IO.Path]::GetFullPath($Source).TrimEnd('\')

if (-not (Test-Path (Join-Path $Source 'runtime\bin\javaw.exe')) -or -not (Test-Path (Join-Path $Source 'app\studio-tool-backend.jar'))) {
    throw "Thiếu file app trong $Source – hãy giải nén toàn bộ file zip rồi chạy lại (đừng chạy thẳng trong file zip)."
}

if ($Source -ne $target) {
    # App đang chạy (bản nào cũng vậy) → tự tắt trước khi ghi đè
    $cleanup = Join-Path $Source 'cleanup-old-installs.ps1'
    if (-not (Test-Path $cleanup)) { $cleanup = Join-Path $PSScriptRoot 'cleanup-old-installs.ps1' }
    if (Test-Path $cleanup) { & $cleanup -Stop }
    # Chỉ thay đúng các mục của Studio Tool (runtime, app, ark.ico… – những gì có trong bản mới), KHÔNG xoá cả thư mục:
    # thư mục cài lấy từ registry có thể là thư mục chung người dùng tự chọn (vd D:\Tools) còn chứa chương trình khác.
    New-Item -ItemType Directory -Force $target | Out-Null
    foreach ($item in Get-ChildItem -LiteralPath $Source -Force) {
        $old = Join-Path $target $item.Name
        for ($i = 0; $i -lt 5 -and (Test-Path -LiteralPath $old); $i++) {
            Remove-Item -LiteralPath $old -Recurse -Force -ErrorAction SilentlyContinue
            if (Test-Path -LiteralPath $old) { Start-Sleep -Seconds 2 }
        }
        if (Test-Path -LiteralPath $old) { throw "Không xoá được bản cũ ở $old (file đang bị giữ) – khởi động lại máy rồi cài lại." }
        Copy-Item -LiteralPath $item.FullName -Destination $old -Recurse
    }
}

$javaw = Join-Path $target 'runtime\bin\javaw.exe'
$javaArgs = '-Dark.desktop=true -Dfile.encoding=UTF-8 -Xmx2g -jar "' + (Join-Path $target 'app\studio-tool-backend.jar') + '"'
$shell = New-Object -ComObject WScript.Shell
$startMenu = Join-Path ([Environment]::GetFolderPath('Programs')) "$appName.lnk"
$desktop = Join-Path ([Environment]::GetFolderPath('Desktop')) "$appName.lnk"
foreach ($lnk in $startMenu, $desktop) {
    $s = $shell.CreateShortcut($lnk)
    $s.TargetPath = $javaw
    $s.Arguments = $javaArgs
    $s.WorkingDirectory = $target
    $s.IconLocation = (Join-Path $target 'ark.ico') + ',0'
    $s.Description = 'Studio Tool – tạo ảnh / video BytePlus'
    $s.Save()
}
# Lối tắt cũ (ghim taskbar, Desktop khác…) còn trỏ tới bản Studio Tool ở thư mục khác → trỏ về bản vừa cài, xoá bản cũ đó
$cleanup = Join-Path $target 'cleanup-old-installs.ps1'
if (Test-Path $cleanup) { & $cleanup -NewDir $target }

# Mục "Studio Tool" trong Cài đặt › Ứng dụng → Gỡ cài đặt chạy uninstall-desktop.ps1 (xoá cả lối tắt).
# Cùng khoá với trình cài Inno Setup để không hiện hai mục; cài bằng script đã xoá bộ gỡ cũ của Inno (unins000.exe) nếu có.
$uninstall = Join-Path $target 'uninstall-desktop.ps1'
if (Test-Path $uninstall) {
    if (Test-Path $regKey) { Remove-Item $regKey -Recurse -Force }
    New-Item $regKey -Force | Out-Null
    $cmd = 'powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "' + $uninstall + '"'
    $values = @{
        DisplayName          = $appName
        DisplayIcon          = (Join-Path $target 'ark.ico')
        Publisher            = $appName
        InstallLocation      = $target
        # Setup.exe (Inno) đọc giá trị này để cập nhật vào đúng thư mục đang cài, thay vì hỏi / cài sang chỗ khác
        'Inno Setup: App Path' = $target
        UninstallString      = $cmd
        QuietUninstallString = $cmd + ' -Quiet'
    }
    foreach ($k in $values.Keys) { New-ItemProperty $regKey -Name $k -Value $values[$k] -PropertyType String -Force | Out-Null }
    New-ItemProperty $regKey -Name NoModify -Value 1 -PropertyType DWord -Force | Out-Null
    New-ItemProperty $regKey -Name NoRepair -Value 1 -PropertyType DWord -Force | Out-Null
    New-ItemProperty $regKey -Name EstimatedSize -PropertyType DWord -Force -Value ([int]((Get-ChildItem $target -Recurse -File | Measure-Object Length -Sum).Sum / 1KB)) | Out-Null
}
Write-Host "Đã cài: $target" -ForegroundColor Green
Write-Host "Lối tắt: Desktop + Start Menu ($appName)"

if ($Launch) {
    Start-Process -FilePath $desktop
    Write-Host 'Đang mở Studio Tool…'
}
