param(
    [string]$CompilerPath,
    [string]$TelemetryPath
)

$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot

if (-not $CompilerPath) {
    $vswherePath = Join-Path ${env:ProgramFiles(x86)} 'Microsoft Visual Studio/Installer/vswhere.exe'
    if (-not (Test-Path -LiteralPath $vswherePath)) {
        throw 'Visual Studio locator is unavailable. Pass -CompilerPath with the Roslyn csc.exe path.'
    }
    $visualStudioPath = & $vswherePath -latest -products '*' -property installationPath
    if ($LASTEXITCODE -ne 0 -or -not $visualStudioPath) {
        throw 'Visual Studio was not found. Pass -CompilerPath explicitly.'
    }
    $CompilerPath = Join-Path $visualStudioPath 'MSBuild/Current/Bin/Roslyn/csc.exe'
}

if (-not (Test-Path -LiteralPath $CompilerPath -PathType Leaf)) {
    throw "Compiler does not exist: $CompilerPath"
}
if (-not $TelemetryPath) {
    $TelemetryPath = Join-Path $taskRoot 'data/demo_telemetry.csv'
}
if (-not (Test-Path -LiteralPath $TelemetryPath -PathType Leaf)) {
    throw "Telemetry file does not exist: $TelemetryPath"
}

$buildPath = Join-Path $taskRoot 'build'
New-Item -ItemType Directory -Path $buildPath -Force | Out-Null
$executablePath = Join-Path $buildPath 'digital-twin-demo.exe'
$sourcePaths = @(Get-ChildItem -LiteralPath (Join-Path $taskRoot 'src/DigitalTwin.Core') -Filter '*.cs' -File | ForEach-Object FullName)
$sourcePaths += Join-Path $taskRoot 'tools/ConveyorDemo.cs'
$compilerArguments = @('/nologo', '/langversion:9.0', '/target:exe', '/warnaserror+', "/out:$executablePath") + $sourcePaths
& $CompilerPath @compilerArguments
if ($LASTEXITCODE -ne 0) {
    throw "Compilation failed with exit code $LASTEXITCODE."
}

& $executablePath $TelemetryPath
if ($LASTEXITCODE -ne 0) {
    throw "Demo failed with exit code $LASTEXITCODE."
}
