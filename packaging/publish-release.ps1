# (Bình thường không cần chạy: đẩy main thì .github/workflows/windows.yml tự đóng gói + đăng. File này để đăng tay khi cần.)
# Phát hành bản mới lên GitHub Releases → các máy đang dùng Studio Tool tự thấy "Có bản mới" và cập nhật.
#   1. packaging\bump-version.ps1 2.1.5           (tăng số phiên bản)
#   2. packaging\publish-release.ps1 -Notes "Sửa lỗi …; thêm …"   (đóng gói + đăng; hoặc -NotesFile ghi-chu.txt)
# Cần GitHub CLI đã đăng nhập: gh auth login (một lần trên máy này).
# Repo phải để public thì máy người dùng mới tải được file Setup mà không cần đăng nhập.
param([string]$Notes, [string]$NotesFile, [switch]$NoBuild, [string]$Repo = 'nguyenhuyducbg19062002-hash/Studio_Tool')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

# Chạy lệnh ngoài (gh, git) mà KHÔNG để stderr làm dừng script: Windows PowerShell 5.1 với ErrorActionPreference=Stop
# biến mỗi dòng stderr của lệnh ngoài thành lỗi dừng script, kể cả khi đã chuyển hướng (*> $null). "gh release view" báo
# "release not found" ra stderr – đúng là trường hợp bình thường khi phát hành bản mới. Trả về stdout; mã thoát ở $LASTEXITCODE.
function Invoke-Native([scriptblock]$Command) {
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $Command 2>$null } finally { $ErrorActionPreference = $old }
}

$version = ([regex]::Match((Get-Content -Raw -Encoding UTF8 (Join-Path $PSScriptRoot 'build-desktop.ps1')), "\`$version = '([^']+)'")).Groups[1].Value
if (-not $version) { throw 'Không đọc được số phiên bản trong build-desktop.ps1' }
$tag = "v$version"
Write-Host "Phát hành Studio Tool $version ($tag) lên $Repo" -ForegroundColor Cyan

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw 'Chưa cài GitHub CLI: winget install GitHub.cli' }
Invoke-Native { gh auth status } | Out-Null
if ($LASTEXITCODE) { throw 'GitHub CLI chưa đăng nhập – chạy: gh auth login' }
if (-not $Notes -and -not $NotesFile) { throw 'Thiếu ghi chú phát hành: -Notes "..." hoặc -NotesFile file.txt (người dùng thấy trong hộp thoại cập nhật)' }

# Số phiên bản phải lớn hơn bản đã phát hành, nếu không các máy sẽ không thấy bản mới
Invoke-Native { gh release view $tag --repo $Repo } | Out-Null
if (-not $LASTEXITCODE) { throw "Đã có bản phát hành $tag – tăng số phiên bản trước: packaging\bump-version.ps1 <số mới>" }
$latestTag = (Invoke-Native { gh release list --repo $Repo --exclude-drafts --exclude-pre-releases --limit 1 --json tagName --jq '.[0].tagName' })
if ($latestTag) {
    $a = [version]($version); $b = [version]($latestTag.TrimStart('v'))
    if ($a -le $b) { throw "Bản $version không lớn hơn bản đã phát hành gần nhất ($latestTag) – tăng số phiên bản trước." }
}

$dirty = Invoke-Native { git -C $root status --porcelain }
if ($dirty) { Write-Host 'Lưu ý: còn thay đổi chưa commit – bản phát hành vẫn đóng gói từ mã hiện tại.' -ForegroundColor Yellow }

if (-not $NoBuild) {
    & (Join-Path $PSScriptRoot 'build-desktop.ps1') -NoInstall
}
$setup = Join-Path $root "build-desktop\StudioTool-Setup-$version.exe"
if (-not (Test-Path $setup)) { throw "Không thấy $setup – chạy lại không có -NoBuild" }

$ghArgs = @('release', 'create', $tag, $setup, '--repo', $Repo, '--title', "Studio Tool $version", '--latest')
if ($NotesFile) { $ghArgs += @('--notes-file', $NotesFile) } else { $ghArgs += @('--notes', $Notes) }
# tag gắn vào commit hiện tại trên GitHub (nhánh mặc định nếu commit chưa được push)
$head = Invoke-Native { git -C $root rev-parse HEAD }
if (Invoke-Native { git -C $root branch -r --contains $head }) { $ghArgs += @('--target', $head) }
# không giấu stderr ở bước đăng: gh in lỗi / tiến trình tải lên ra stderr
$ErrorActionPreference = 'Continue'
gh @ghArgs
$ErrorActionPreference = 'Stop'
if ($LASTEXITCODE) { throw 'Đăng bản phát hành lỗi' }
Write-Host "Đã phát hành $tag. Các máy đang mở Studio Tool sẽ thấy 'Có bản mới $version' trong vòng 30 phút (hoặc bấm Kiểm tra cập nhật)." -ForegroundColor Green
