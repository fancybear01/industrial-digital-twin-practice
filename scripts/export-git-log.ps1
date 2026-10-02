param(
    [string]$OutputPath
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
$taskRoot = Split-Path -Parent $PSScriptRoot
if (-not $OutputPath) {
    $OutputPath = Join-Path $taskRoot 'vcs/git_log.txt'
}
$absoluteOutputPath = [System.IO.Path]::GetFullPath($OutputPath)
$lines = & git -C $taskRoot log --all --date=iso '--pretty=format:%h %ad %an %s'
if ($LASTEXITCODE -ne 0) {
    throw 'Git history export failed. Check that the repository contains commits.'
}
$destinationDirectory = Split-Path -Parent $absoluteOutputPath
New-Item -ItemType Directory -Path $destinationDirectory -Force | Out-Null
[System.IO.File]::WriteAllLines($absoluteOutputPath, [string[]]$lines, (New-Object System.Text.UTF8Encoding $false))
Write-Output "History exported to $absoluteOutputPath"
