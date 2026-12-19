# Đóng gói Studio Tool thành app desktop Windows (kèm sẵn Java, không cần cài gì thêm):
#   1. build giao diện (frontend\dist)  2. build backend jar (có giao diện bên trong)
#   3. jlink → Java thu gọn kèm app: build-desktop\Studio Tool\{runtime, app, ark.ico}
#   4. (mặc định) cài vào %LOCALAPPDATA%\Programs\Studio Tool + lối tắt "Studio Tool" trên Desktop / Start Menu
# Lối tắt chạy runtime\bin\javaw.exe (có chữ ký số Oracle) thay vì một file .exe tự build chưa ký – loại exe đó hay bị
# phần mềm diệt virus (Avast…) chặn / cách ly.
# Chạy: packaging\build-desktop.bat   (thêm -NoInstall để chỉ đóng gói)
param([switch]$NoInstall)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$appName = 'Studio Tool'
$version = '2.1.13'   # tăng khi phát hành bản mới (tên file Setup + mục gỡ cài đặt)

function Step($msg) { Write-Host "`n==> $msg" -ForegroundColor Cyan }

# ---- tìm JDK có jlink ----
$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path (Join-Path $javaHome 'bin\jlink.exe'))) {
    $line = (cmd /c 'java -XshowSettings:properties -version 2>&1') | Where-Object { $_ -match 'java\.home' } | Select-Object -First 1
    if ($line) { $javaHome = ($line -split '=', 2)[1].Trim() }
}
$jlink = Join-Path $javaHome 'bin\jlink.exe'
if (-not (Test-Path $jlink)) { throw "Không tìm thấy jlink.exe (cần JDK 17+). Đặt JAVA_HOME trỏ tới JDK." }
Write-Host "JDK: $javaHome"

Step 'Build giao diện (Vue)'
Push-Location (Join-Path $root 'frontend')
try {
    if (-not (Test-Path node_modules)) { npm install; if ($LASTEXITCODE) { throw 'npm install lỗi' } }
    npm run build; if ($LASTEXITCODE) { throw 'npm run build lỗi' }
} finally { Pop-Location }

Step 'Build backend (Spring Boot jar kèm giao diện)'
Push-Location (Join-Path $root 'backend')
try {
    & .\mvnw.cmd -q -DskipTests package; if ($LASTEXITCODE) { throw 'mvnw package lỗi' }
} finally { Pop-Location }

Step 'Tạo Java thu gọn (jlink) + gói app'
$out = Join-Path $root 'build-desktop'
$stage = Join-Path $out $appName
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force (Join-Path $stage 'app') | Out-Null
# jlink ra thư mục tạm MỚI rồi mới chuyển vào runtime: ngay sau khi xoá bản build cũ, ucrtbase.dll cũ còn bị phần mềm
# diệt virus giữ (đang chờ xoá) → jlink ghi đúng chỗ đó bị AccessDenied. Thử lại vài lần cho chắc.
# Từ lần 2: jlink ra thư mục TEMP của Windows rồi chép sang (16/12/2026: Avast khoá ucrtbase.dll ở các thư mục mới trong
# build-desktop nhiều lần liền; ra TEMP thì được).
$rt = Join-Path $stage 'runtime'
for ($try = 1; ; $try++) {
    $base = if ($try -le 1) { $out } else { [IO.Path]::GetTempPath() }
    $tmp = Join-Path $base ('studio-runtime-' + [guid]::NewGuid().ToString('N').Substring(0, 8))
    & $jlink --add-modules 'java.se,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.unsupported,jdk.zipfs,jdk.charsets,jdk.localedata,jdk.management,jdk.naming.dns,jdk.net,jdk.accessibility' `
        --output $tmp --strip-debug --no-header-files --no-man-pages --compress=2
    if (-not $LASTEXITCODE) {
        try {
            if ($base -eq $out) { Move-Item $tmp $rt -ErrorAction Stop }
            else { Copy-Item $tmp $rt -Recurse -ErrorAction Stop; Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue }
            break
        } catch {
            Write-Host "Chưa chuyển được runtime: $_" -ForegroundColor Yellow
            Remove-Item $rt -Recurse -Force -ErrorAction SilentlyContinue
        }
    }
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    if ($try -ge 4) { throw 'jlink lỗi' }
    Write-Host "jlink lỗi (lần $try) – chờ 5 giây rồi thử lại…" -ForegroundColor Yellow
    Start-Sleep -Seconds 5
}
Copy-Item (Join-Path $root 'backend\target\studio-tool-backend.jar') (Join-Path $stage 'app')
Copy-Item (Join-Path $PSScriptRoot 'ark.ico') $stage
# File cho người nhận bản zip: cài đặt / chạy thử / hướng dẫn
Copy-Item (Join-Path $PSScriptRoot 'install-desktop.ps1') $stage
Copy-Item (Join-Path $PSScriptRoot 'uninstall-desktop.ps1') $stage
Copy-Item (Join-Path $PSScriptRoot 'cleanup-old-installs.ps1') $stage
Copy-Item (Join-Path $PSScriptRoot 'dist\*') $stage
Write-Host "Đã tạo: $stage" -ForegroundColor Green

Step 'Nén file zip để gửi đi'
$zip = Join-Path $out ('StudioTool-' + $version + '-win64.zip')
$tar = Join-Path $env:SystemRoot 'System32\tar.exe'
if (Test-Path $tar) {
    & $tar -a -c -f $zip -C $out $appName
    if ($LASTEXITCODE) { throw 'Nén zip lỗi' }
} else {
    Compress-Archive -Path $stage -DestinationPath $zip -Force
}
Write-Host ("Đã nén: $zip ({0:N0} MB)" -f ((Get-Item $zip).Length / 1MB)) -ForegroundColor Green

Step 'Tạo file cài đặt .exe (Inno Setup)'
$iscc = @("${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe",
    "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe") | Where-Object { Test-Path $_ } | Select-Object -First 1
if ($iscc) {
    & $iscc /Q "/DAppVersion=$version" (Join-Path $PSScriptRoot 'studio-tool.iss')
    if ($LASTEXITCODE) { throw 'Inno Setup lỗi' }
    $setup = Join-Path $out "StudioTool-Setup-$version.exe"
    Write-Host ("Đã tạo: $setup ({0:N0} MB)" -f ((Get-Item $setup).Length / 1MB)) -ForegroundColor Green
    # Bộ gửi cho người dùng: chỉ cần file Setup + hướng dẫn PDF + hướng dẫn ngắn, kèm 1 file zip của thư mục này
    Step 'Tạo thư mục gửi cho người dùng'
    $send = Join-Path $out 'Gui-cho-nguoi-dung'
    New-Item -ItemType Directory -Force $send | Out-Null
    Copy-Item $setup $send
    Copy-Item (Join-Path $root 'docs\HuongDan-StudioTool.pdf') (Join-Path $send 'Huong dan su dung Studio Tool.pdf')
    Copy-Item (Join-Path $PSScriptRoot 'HUONG-DAN-GUI.txt') (Join-Path $send 'DOC TRUOC - HUONG DAN.txt')
    $sendZip = Join-Path $out "StudioTool-$version-gui-nguoi-dung.zip"
    if (Test-Path $sendZip) { Remove-Item $sendZip -Force }
    Compress-Archive -Path (Join-Path $send '*') -DestinationPath $sendZip
    Write-Host "Đã tạo: $send" -ForegroundColor Green
    Get-ChildItem $send | ForEach-Object { Write-Host ("   {0} ({1:N1} MB)" -f $_.Name, ($_.Length / 1MB)) }
    Write-Host ("Đã nén: $sendZip ({0:N0} MB) – gửi file này (hoặc cả thư mục) cho người dùng" -f ((Get-Item $sendZip).Length / 1MB)) -ForegroundColor Green
} else {
    Write-Host 'Bỏ qua: chưa cài Inno Setup 6 (winget install JRSoftware.InnoSetup) – vẫn có file zip ở trên.' -ForegroundColor Yellow
}

if ($NoInstall) { return }

Step 'Cài vào máy'
& (Join-Path $PSScriptRoot 'install-desktop.ps1') -Source $stage
