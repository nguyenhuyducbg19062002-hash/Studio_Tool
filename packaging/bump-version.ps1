# Đổi số phiên bản ở cả 3 chỗ (backend\pom.xml, frontend\package.json, packaging\build-desktop.ps1).
# App chỉ tự cập nhật khi bản trên GitHub có số LỚN HƠN bản đang chạy → mỗi lần phát hành phải tăng số.
#   packaging\bump-version.ps1 2.1.5
param([Parameter(Mandatory = $true)][ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$utf8 = New-Object Text.UTF8Encoding $false
$utf8Bom = New-Object Text.UTF8Encoding $true

function Update([string]$rel, [string]$pattern, [string]$replacement, $enc) {
    $p = Join-Path $root $rel
    $t = [IO.File]::ReadAllText($p)
    $n = [regex]::Replace($t, $pattern, $replacement, 1)
    if ($n -eq $t -and $t -notmatch [regex]::Escape($Version)) { throw "Không tìm thấy chỗ ghi phiên bản trong $rel" }
    [IO.File]::WriteAllText($p, $n, $enc)
    Write-Host "  $rel"
}

Write-Host "Đổi phiên bản thành $Version"
# pom.xml: thẻ <version> đầu tiên sau <artifactId>studio-tool-backend</artifactId>
Update 'backend\pom.xml' '(<artifactId>studio-tool-backend</artifactId>\s*<version>)[^<]+(</version>)' "`${1}$Version`${2}" $utf8
Update 'frontend\package.json' '("version"\s*:\s*")[^"]+(")' "`${1}$Version`${2}" $utf8
Update 'packaging\build-desktop.ps1' "(\`$version = ')[^']+(')" "`${1}$Version`${2}" $utf8Bom
Write-Host 'Xong. Tiếp theo: packaging\publish-release.ps1 -Notes "..."' -ForegroundColor Green
