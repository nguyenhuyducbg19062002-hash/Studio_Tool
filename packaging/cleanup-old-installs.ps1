# Dọn bản Studio Tool cũ khi cài bản mới – Setup.exe (Inno) và install-desktop.ps1 đều gọi.
#   -Stop            : tắt Studio Tool đang chạy (mọi bản, mọi thư mục): xin thoát gọn qua API, quá 20 giây thì buộc tắt
#   -NewDir <thư mục>: xoá các bản Studio Tool cài ở thư mục KHÁC + trỏ mọi lối tắt (Desktop, Start Menu, ghim taskbar) về bản mới
# Dữ liệu (DB, log, key) ở %USERPROFILE%\.studio-tool – không đụng tới.
param([switch]$Stop, [string]$NewDir)
$ErrorActionPreference = 'Continue'

function Get-AppProcesses {
    Get-CimInstance Win32_Process -Filter "Name='javaw.exe' or Name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -and $_.CommandLine -match 'studio-tool-backend\.jar' -and $_.CommandLine -match 'ark\.desktop' }
}

# Thư mục cài của một bản Studio Tool: có runtime\bin\javaw.exe + app\studio-tool-backend.jar, không phải repo mã nguồn
function Test-InstallDir([string]$dir) {
    if (-not $dir -or -not (Test-Path -LiteralPath $dir -PathType Container)) { return $false }
    if (-not (Test-Path -LiteralPath (Join-Path $dir 'runtime\bin\javaw.exe'))) { return $false }
    if (-not (Test-Path -LiteralPath (Join-Path $dir 'app\studio-tool-backend.jar'))) { return $false }
    foreach ($bad in '.git', 'pom.xml', 'backend', 'frontend', 'packaging') {
        if (Test-Path -LiteralPath (Join-Path $dir $bad)) { return $false }
    }
    $full = [IO.Path]::GetFullPath($dir).TrimEnd('\')
    if ($full.Length -le 3) { return $false }   # không bao giờ xoá gốc ổ đĩa
    if ($full -match '\\build-desktop\\') { return $false }   # bản đóng gói trong repo
    return $true
}

function Norm([string]$p) { if ($p) { [IO.Path]::GetFullPath($p).TrimEnd('\') } }

if ($Stop) {
    $procs = @(Get-AppProcesses)
    if ($procs.Count) {
        Write-Host "Đang tắt Studio Tool đang chạy ($($procs.Count))…"
        # bản mới có API thoát gọn (đóng DB); bản cũ không có → chờ hết hạn rồi buộc tắt
        try {
            Invoke-WebRequest 'http://127.0.0.1:18090/api/v1/app/quit' -Method Post -Headers @{ 'X-Studio-Installer' = '1' } `
                -UseBasicParsing -TimeoutSec 3 | Out-Null
        } catch { }
        # chờ tới 60s cho app tự thoát gọn (đóng DB, Chrome) – 20s cũ hay phải tắt cứng giữa lúc đang ghi DB (25/12/2026)
        for ($i = 0; $i -lt 60 -and @(Get-AppProcesses).Count; $i++) { Start-Sleep -Seconds 1 }
        foreach ($p in @(Get-AppProcesses)) { Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue }
        Start-Sleep -Seconds 1
    }
    # cửa sổ app (Edge chế độ app, hồ sơ .studio-tool\webview) của bản cũ
    Get-CimInstance Win32_Process -Filter "Name='msedge.exe' or Name='chrome.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -and $_.CommandLine -match '\.studio-tool\\webview' } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}

if (-not $NewDir) { return }
$NewDir = Norm $NewDir
$shell = New-Object -ComObject WScript.Shell
$javaw = Join-Path $NewDir 'runtime\bin\javaw.exe'
$javaArgs = '-Dark.desktop=true -Dfile.encoding=UTF-8 -XX:MaxRAMPercentage=30 -XX:+UseStringDeduplication -jar "' + (Join-Path $NewDir 'app\studio-tool-backend.jar') + '"'

# 1. Tìm các bản cũ: theo lối tắt đang trỏ tới + thư mục mặc định
$folders = @([Environment]::GetFolderPath('Desktop'), [Environment]::GetFolderPath('CommonDesktopDirectory'),
    [Environment]::GetFolderPath('Programs'), (Join-Path $env:APPDATA 'Microsoft\Internet Explorer\Quick Launch')) |
    Where-Object { $_ -and (Test-Path -LiteralPath $_) }
$links = @(Get-ChildItem -LiteralPath $folders -Filter *.lnk -Recurse -ErrorAction SilentlyContinue)
$oldDirs = New-Object System.Collections.Generic.HashSet[string]([StringComparer]::OrdinalIgnoreCase)
$appLinks = @()
foreach ($f in $links) {
    try { $s = $shell.CreateShortcut($f.FullName) } catch { continue }
    if ($s.Arguments -notmatch 'studio-tool-backend\.jar') { continue }
    $appLinks += $f
    if ($s.TargetPath -match '^(.*)\\runtime\\bin\\javaw?\.exe$') { [void]$oldDirs.Add((Norm $Matches[1])) }
}
[void]$oldDirs.Add((Norm (Join-Path $env:LOCALAPPDATA 'Programs\Studio Tool')))

# 2. Trỏ lại lối tắt cũ về bản mới
foreach ($f in $appLinks) {
    try {
        $s = $shell.CreateShortcut($f.FullName)
        if (-not $s.Arguments.Contains($NewDir)) {
            $s.TargetPath = $javaw; $s.Arguments = $javaArgs; $s.WorkingDirectory = $NewDir
            $s.IconLocation = (Join-Path $NewDir 'ark.ico') + ',0'
            $s.Save()
            Write-Host "Đã trỏ lại lối tắt: $($f.FullName)"
        }
    } catch { }
}

# Các mục do Studio Tool đặt trong thư mục cài (Setup.exe, bản zip, install-desktop.ps1). Chỉ xoá đúng các mục này: thư mục
# lối tắt trỏ tới có thể là thư mục chung (giải nén zip thẳng vào D:\Tools…) còn chứa file khác của người dùng.
$appItems = @('runtime', 'app', 'ark.ico', 'HUONG DAN.txt', 'cleanup-old-installs.ps1', 'install-desktop.ps1',
    'uninstall-desktop.ps1', 'Cai dat Studio Tool.bat', 'Chay thu (khong cai).bat')

# Bộ gỡ cài đặt Inno (uninsNNN.dat + .exe) của CHÍNH Studio Tool: file .dat có AppId của app. Chương trình khác cài bằng Inno
# trong cùng thư mục chung cũng có unins000.* – không được xoá.
$appId = '08F58D08-5DB7-463C-B73D-B965950AC1CC'
function Get-OwnUninstaller([string]$dir) {
    foreach ($dat in @(Get-ChildItem -LiteralPath $dir -Filter 'unins*.dat' -File -ErrorAction SilentlyContinue)) {
        try { $text = [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($dat.FullName)) } catch { continue }
        if ($text.IndexOf($appId, [StringComparison]::OrdinalIgnoreCase) -lt 0) { continue }
        $dat.FullName
        $exe = [IO.Path]::ChangeExtension($dat.FullName, '.exe')
        if (Test-Path -LiteralPath $exe) { $exe }
    }
}

# 3. Xoá bản cũ ở thư mục khác (có thử lại – file vừa tắt có thể còn bị giữ vài giây)
foreach ($d in $oldDirs) {
    if ($d -ieq $NewDir -or -not (Test-InstallDir $d)) { continue }
    $targets = @($appItems | ForEach-Object { Join-Path $d $_ }) + @(Get-OwnUninstaller $d)
    for ($i = 0; $i -lt 5; $i++) {
        $left = @($targets | Where-Object { Test-Path -LiteralPath $_ })
        if (-not $left.Count) { break }
        foreach ($t in $left) { Remove-Item -LiteralPath $t -Recurse -Force -ErrorAction SilentlyContinue }
        if (@($targets | Where-Object { Test-Path -LiteralPath $_ }).Count) { Start-Sleep -Seconds 2 }
    }
    if (@($targets | Where-Object { Test-Path -LiteralPath $_ }).Count) { Write-Host "Chưa xoá hết bản cũ: $d"; continue }
    # thư mục chỉ có Studio Tool → giờ trống, xoá luôn; còn file khác của người dùng → để nguyên
    if (-not @(Get-ChildItem -LiteralPath $d -Force -ErrorAction SilentlyContinue).Count) {
        Remove-Item -LiteralPath $d -Force -ErrorAction SilentlyContinue
    }
    Write-Host "Đã xoá bản cũ: $d"
}
