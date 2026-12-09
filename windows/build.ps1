$ErrorActionPreference = 'Stop'

$compiler = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
if (-not (Test-Path -LiteralPath $compiler)) {
    throw 'The Windows .NET Framework C# compiler was not found.'
}

$source = Join-Path $PSScriptRoot 'RizoServer.cs'
$application = Join-Path $PSScriptRoot 'RizoServer.exe'
$node = Get-Command node -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
$runtimeHint = [IO.Path]::GetTempFileName()

try {
    if ($node) { [IO.File]::WriteAllText($runtimeHint, $node.Source) }
    $options = @(
        '/nologo', '/target:winexe', '/optimize+', '/codepage:65001',
        '/reference:System.Windows.Forms.dll', '/reference:System.Drawing.dll',
        '/reference:System.Net.Http.dll', '/reference:System.Web.Extensions.dll',
        "/resource:$runtimeHint,RizoNodePath", "/out:$application", $source
    )
    & $compiler @options
    if ($LASTEXITCODE -ne 0) { throw "Rizo Server build failed with exit code $LASTEXITCODE." }
    Write-Output $application
} finally {
    Remove-Item -LiteralPath $runtimeHint
}
