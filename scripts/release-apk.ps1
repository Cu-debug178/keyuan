<#
.SYNOPSIS
  科小喵原生 Android 一键发版脚本：
  自动递增 versionCode -> 运行静态检查与单元测试 -> 构建固定签名 Release APK -> 计算 SHA256 -> 生成 update-manifest.json（可选推送 GitHub Release）。
.EXAMPLE
  .\scripts\release-apk.ps1 -Channel beta -VersionName 0.3.6-beta.1 -Notes "体验优化与问题修复" -SkipPush
#>
[CmdletBinding()]
param(
    [ValidateSet("stable", "beta")]
    [string]$Channel = "stable",
    [Parameter(Mandatory = $true)]
    [string]$VersionName,
    [string]$Notes = "体验优化与问题修复",
    [string]$Repo = "asweopqvcbmbko-cmyk/kexiaomiao",
    [string]$Branch = "main",
    [string]$JdkHome = "",
    [switch]$SkipPush
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

$repoRoot = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $repoRoot "app\build.gradle.kts"
$keystoreProps = Join-Path $repoRoot "keystore.properties"

if (-not (Test-Path $keystoreProps)) {
    throw "未找到 $keystoreProps。请先运行 .\scripts\init-release-keystore.ps1 生成固定 Release 签名。"
}

# 1. 递增 versionCode 并写入 versionName
$gradleText = Get-Content -Raw -Encoding UTF8 $gradleFile
if ($gradleText -notmatch "versionCode\s*=\s*(\d+)") {
    throw "无法在 $gradleFile 中找到 versionCode"
}
$oldCode = [int]$Matches[1]
$newCode = $oldCode + 1
$gradleText = [regex]::Replace($gradleText, "versionCode\s*=\s*\d+", "versionCode = $newCode", 1)
$gradleText = [regex]::Replace($gradleText, 'versionName\s*=\s*"[^"]+"', "versionName = `"$VersionName`"", 1)
[System.IO.File]::WriteAllText($gradleFile, $gradleText, [System.Text.UTF8Encoding]::new($false))
Write-Host "版本号已更新：versionCode $oldCode -> $newCode, versionName = $VersionName ($Channel)" -ForegroundColor Cyan

# 2. 静态检查、单测与 Release APK 构建
if (-not $JdkHome -and $env:JAVA_HOME) { $JdkHome = $env:JAVA_HOME }
if ($JdkHome -and (Test-Path $JdkHome)) {
    $env:JAVA_HOME = $JdkHome
    $env:Path = "$env:JAVA_HOME\bin;$env:Path"
}
Push-Location $repoRoot
try {
    & python scripts/check_no_version_check.py
    if ($LASTEXITCODE -ne 0) { throw "check_no_version_check.py 失败" }
    & .\gradlew.bat testDebugUnitTest assembleRelease --console=plain --max-workers=2
    if ($LASTEXITCODE -ne 0) { throw "gradlew testDebugUnitTest assembleRelease 失败" }
} finally {
    Pop-Location
}

$builtApk = Join-Path $repoRoot "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $builtApk)) {
    throw "未找到已签名 Release APK：$builtApk"
}

$outDir = Join-Path $repoRoot "out\releases"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$tag = "v$VersionName"
$apkName = "kexiaomiao-$tag.apk"
$outApk = Join-Path $outDir $apkName
Copy-Item -Force $builtApk $outApk

$sha256 = (Get-FileHash $outApk -Algorithm SHA256).Hash.ToLowerInvariant()
$size = (Get-Item $outApk).Length
$nowIso = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
$apkUrl = "https://github.com/$Repo/releases/download/$tag/$apkName"

$manifestPath = Join-Path $outDir "update-manifest.json"
$manifest = @{
    schemaVersion = 1
    updatedAt     = $nowIso
    stable        = $null
    beta          = $null
}
if (Test-Path $manifestPath) {
    try {
        $prev = Get-Content -Raw -Encoding UTF8 $manifestPath | ConvertFrom-Json
        if ($prev.stable) { $manifest.stable = $prev.stable }
        if ($prev.beta) { $manifest.beta = $prev.beta }
    } catch {}
}

$manifest[$Channel] = @{
    versionCode = $newCode
    versionName = $VersionName
    channel     = $Channel
    apkUrl      = $apkUrl
    mirrors     = @(
        "https://edgeone.gh-proxy.com/$apkUrl",
        "https://gh-proxy.com/$apkUrl",
        "https://ghfast.top/$apkUrl"
    )
    sha256      = $sha256
    size        = $size
    notes       = $Notes
    publishedAt = $nowIso
}

$manifestJson = $manifest | ConvertTo-Json -Depth 6
[System.IO.File]::WriteAllText($manifestPath, $manifestJson, [System.Text.UTF8Encoding]::new($false))
Write-Host "Release 产物已就绪：$outApk (SHA256=$sha256)" -ForegroundColor Green

if ($SkipPush) { exit 0 }

$gh = (Get-Command gh -ErrorAction SilentlyContinue).Source
if (-not $gh) {
    Write-Host "未检测到 gh CLI，请手动上传 $outApk 并提交 $manifestPath。" -ForegroundColor Yellow
    exit 0
}
$ghArgs = @("release", "create", $tag, $outApk, "--repo", $Repo, "--title", "科小喵 $tag", "--notes", $Notes)
if ($Channel -eq "beta") { $ghArgs += "--prerelease" }
& $gh @ghArgs
if ($LASTEXITCODE -ne 0) { throw "gh release create 失败" }
