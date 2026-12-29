[CmdletBinding()]
param(
    [string]$Version = '0.1.2',
    [string]$Runtime = 'win-x64',
    [string]$Configuration = 'Release',
    [string]$OutputDir = ''
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($OutputDir)) {
    $OutputDir = Join-Path $root 'build\setup'
}

function Resolve-Dotnet {
    $candidates = @()
    $cmd = Get-Command dotnet -ErrorAction SilentlyContinue
    if ($cmd) { $candidates += $cmd.Source }
    $candidates += @(
        (Join-Path $env:USERPROFILE '.dotnet\dotnet.exe'),
        (Join-Path $env:LOCALAPPDATA 'Microsoft\dotnet\dotnet.exe')
    )
    foreach ($candidate in ($candidates | Select-Object -Unique)) {
        if (-not (Test-Path -LiteralPath $candidate)) { continue }
        $sdks = & $candidate --list-sdks 2>$null
        if ($LASTEXITCODE -eq 0 -and $sdks) {
            return $candidate
        }
    }
    throw '未找到可用的 .NET SDK（需要 .NET 10 SDK）来构建 HelloMind Setup。'
}

$dotnet = Resolve-Dotnet
$project = Join-Path $root 'setup\HelloMind.Setup\HelloMind.Setup.csproj'
$appDir = Join-Path $root 'composeApp\build\compose\binaries\main\app\HelloMind'
if (-not (Test-Path -LiteralPath (Join-Path $appDir 'HelloMind.exe'))) {
    throw "未找到桌面应用目录：$appDir。请先运行 gradle :composeApp:createDistributable。"
}

$assetsDir = Join-Path $root 'setup\HelloMind.Setup\Assets'
New-Item -ItemType Directory -Force -Path $assetsDir | Out-Null
Copy-Item -LiteralPath (Join-Path $root 'composeApp\src\desktopMain\resources\icon.ico') -Destination (Join-Path $assetsDir 'app.ico') -Force
Copy-Item -LiteralPath (Join-Path $root 'composeApp\src\desktopMain\resources\icon.png') -Destination (Join-Path $assetsDir 'app.png') -Force

$work = Join-Path $root 'build\setup-work'
if (Test-Path -LiteralPath $work) { Remove-Item -LiteralPath $work -Recurse -Force }
New-Item -ItemType Directory -Force -Path $work, $OutputDir | Out-Null

Write-Host '[1/3] 打包 HelloMind 应用载荷…' -ForegroundColor Cyan
$payloadZip = Join-Path $work 'HelloMind-Windows-x64.zip'
Compress-Archive -Path (Join-Path $appDir '*') -DestinationPath $payloadZip -CompressionLevel Optimal -Force

Write-Host '[2/3] 发布轻量卸载程序（自包含单文件）…' -ForegroundColor Cyan
$uninstOut = Join-Path $work 'uninstall-out'
& $dotnet publish $project -c $Configuration -r $Runtime --self-contained true --nologo -v:q `
    "-p:Version=$Version" "-p:UninstallOnly=true" `
    "-p:PublishSingleFile=true" "-p:EnableCompressionInSingleFile=true" "-p:IncludeNativeLibrariesForSelfExtract=true" `
    "-p:DebugType=none" "-p:DebugSymbols=false" -o $uninstOut
if ($LASTEXITCODE -ne 0) { throw '发布 HelloMind-Uninstall 失败。' }
$builtUninst = Join-Path $uninstOut 'HelloMind-Uninstall.exe'
if (-not (Test-Path -LiteralPath $builtUninst)) { throw "未找到卸载程序输出：$builtUninst" }
Write-Host ("      卸载程序 {0:N1} MB" -f ((Get-Item -LiteralPath $builtUninst).Length / 1MB)) -ForegroundColor DarkGray

Write-Host '[3/3] 发布 HelloMind-Setup（内嵌载荷 + 卸载程序）…' -ForegroundColor Cyan
$setupOut = Join-Path $work 'setup-out'
& $dotnet publish $project -c $Configuration -r $Runtime --self-contained true --nologo -v:q `
    "-p:Version=$Version" "-p:PayloadZip=$payloadZip" "-p:UninstallerExe=$builtUninst" `
    "-p:PublishSingleFile=true" "-p:EnableCompressionInSingleFile=true" "-p:IncludeNativeLibrariesForSelfExtract=true" `
    "-p:DebugType=none" "-p:DebugSymbols=false" -o $setupOut
if ($LASTEXITCODE -ne 0) { throw '发布 HelloMind-Setup 失败。' }
$builtSetup = Join-Path $setupOut 'HelloMind-Setup.exe'
if (-not (Test-Path -LiteralPath $builtSetup)) { throw "未找到安装程序输出：$builtSetup" }

$finalSetup = Join-Path $OutputDir "HelloMind-Setup-$Version-$Runtime.exe"
Copy-Item -LiteralPath $builtSetup -Destination $finalSetup -Force
$hash = (Get-FileHash -LiteralPath $finalSetup -Algorithm SHA256).Hash
$size = (Get-Item -LiteralPath $finalSetup).Length

Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
Write-Host ''
Write-Host ("构建完成：{0}  {1:N1} MB  SHA256 {2}" -f (Split-Path $finalSetup -Leaf), ($size / 1MB), $hash) -ForegroundColor Green