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
$version = '2.1.74'   # tăng khi phát hành bản mới (tên file Setup + mục gỡ cài đặt)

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
# 25/12/2026: mỗi lần đóng gói một thư mục dựng mới – đường dẫn cũ (Studio Tool/runtime/bin/ucrtbase.dll) có lúc bị Windows /
# diệt virus giữ ở trạng thái "đang chờ xoá" rất lâu, ghi lại đúng chỗ đó luôn AccessDenied.
$stage = Join-Path (Join-Path $out ('dung-' + [guid]::NewGuid().ToString('N').Substring(0, 6))) $appName
if (Test-Path $out) { Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue } # thư mục cũ còn kẹt thì để đó, không chặn đóng gói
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
            # 25/12/2026: bản chép dở còn ucrtbase.dll bị diệt virus khoá → xoá không được, lần sau chép lại đụng đúng file đó.
            # Dời thư mục dở ra build-desktop (cùng ổ = đổi tên, được dù file bên trong đang bị quét; nằm ngoài thư mục gói nên
            # không lọt vào bản cài) để lần sau chép vào runtime trống.
            if (Test-Path $rt) {
                Move-Item $rt (Join-Path $out ('runtime-hong-' + [guid]::NewGuid().ToString('N').Substring(0, 6))) -ErrorAction SilentlyContinue
            }
        }
    }
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    if ($try -ge 6) { throw 'jlink lỗi' }
    Write-Host "jlink lỗi (lần $try) – chờ 10 giây rồi thử lại…" -ForegroundColor Yellow
    Start-Sleep -Seconds 10
}
# Dấu nhận biết bộ Java kèm app: bản đang cài có cùng dấu thì Setup khỏi chép lại ~200 file Java (cập nhật nhanh hơn)
$sig = (Get-FileHash (Join-Path $rt 'release') -Algorithm SHA256).Hash + (Get-FileHash (Join-Path $rt 'bin\server\jvm.dll') -Algorithm SHA256).Hash + 'v1'
$sha = [Security.Cryptography.SHA256]::Create()
$runtimeStamp = -join ($sha.ComputeHash([Text.Encoding]::ASCII.GetBytes($sig)) | ForEach-Object { $_.ToString('x2') })
[IO.File]::WriteAllText((Join-Path $rt 'studio-runtime.txt'), $runtimeStamp)
Copy-Item (Join-Path $root 'backend\target\studio-tool-backend.jar') (Join-Path $stage 'app')
Copy-Item (Join-Path $PSScriptRoot 'ark.ico') $stage
# File cho người nhận bản zip: cài đặt / chạy thử / hướng dẫn
Copy-Item (Join-Path $PSScriptRoot 'install-desktop.ps1') $stage
Copy-Item (Join-Path $PSScriptRoot 'uninstall-desktop.ps1') $stage
Copy-Item (Join-Path $PSScriptRoot 'cleanup-old-installs.ps1') $stage
Copy-Item (Join-Path $PSScriptRoot 'dist\*') $stage
Write-Host "Đã tạo: $stage" -ForegroundColor Green

# 23/12/2026 (người dùng: "Studio Tool nữa, dọn dẹp chỉ làm 1 file thôi"): build-desktop\ chỉ còn ĐÚNG 1 file để gửi —
# StudioTool-Setup-<bản>.exe (đã kèm hướng dẫn PDF; publish-release.ps1 cũng chỉ đăng file này). Máy không có Inno Setup
# thì file duy nhất là StudioTool-<bản>-win64.zip. Thư mục dựng "Studio Tool" chỉ là nguyên liệu: cài xong thì xoá.
Step 'Tạo file cài đặt .exe (Inno Setup)'
$iscc = @("${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe",
    "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe") | Where-Object { Test-Path $_ } | Select-Object -First 1
if ($iscc) {
    & $iscc /Q "/DAppVersion=$version" "/DStage=$stage" "/DRuntimeStamp=$runtimeStamp" (Join-Path $PSScriptRoot 'studio-tool.iss')
    if ($LASTEXITCODE) { throw 'Inno Setup lỗi' }
    $result = Join-Path $out "StudioTool-Setup-$version.exe"
} else {
    Write-Host 'Chưa cài Inno Setup 6 (winget install JRSoftware.InnoSetup) – làm file zip giải nén chạy ngay.' -ForegroundColor Yellow
    $result = Join-Path $out ('StudioTool-' + $version + '-win64.zip')
    $tar = Join-Path $env:SystemRoot 'System32\tar.exe'
    if (Test-Path $tar) {
        & $tar -a -c -f $result -C $out $appName
        if ($LASTEXITCODE) { throw 'Nén zip lỗi' }
    } else {
        Compress-Archive -Path $stage -DestinationPath $result -Force
    }
}

if (-not $NoInstall) {
    Step 'Cài vào máy'
    & (Join-Path $PSScriptRoot 'install-desktop.ps1') -Source $stage
}
Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
Write-Host ("Xong — gửi người dùng đúng 1 file: $result ({0:N0} MB)" -f ((Get-Item $result).Length / 1MB)) -ForegroundColor Green
