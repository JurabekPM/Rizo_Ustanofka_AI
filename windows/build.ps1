param([string] $QrPackage, [switch] $Bundled)

$ErrorActionPreference = 'Stop'

$compiler = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
if (-not (Test-Path -LiteralPath $compiler)) {
    throw 'The Windows .NET Framework C# compiler was not found.'
}

$source = Join-Path $PSScriptRoot 'RizoServer.cs'
$application = Join-Path $PSScriptRoot 'RizoServer.exe'
$style = Join-Path $PSScriptRoot 'RizoServerStyle.cs'
$manifest = Join-Path $PSScriptRoot 'RizoServer.manifest'
$appConfig = Join-Path $PSScriptRoot 'RizoServer.App.config'
$notice = Join-Path $PSScriptRoot 'QRCoder.LICENSE.txt'
$node = Get-Command node -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
$scratch = Join-Path ([IO.Path]::GetTempPath()) ('rizo-windows-' + [Guid]::NewGuid().ToString('N'))
[IO.Directory]::CreateDirectory($scratch) | Out-Null
$runtimeHint = Join-Path $scratch 'node-path.txt'
$download = Join-Path $scratch 'qrcoder.1.7.0.nupkg'
$qrLibrary = Join-Path $scratch 'QRCoder.dll'

try {
    if ($QrPackage) {
        $package = (Resolve-Path -LiteralPath $QrPackage).Path
    } else {
        $package = $download
        Invoke-WebRequest -UseBasicParsing -Uri 'https://api.nuget.org/v3-flatcontainer/qrcoder/1.7.0/qrcoder.1.7.0.nupkg' -OutFile $package -TimeoutSec 45
    }
    if ((Get-FileHash -LiteralPath $package -Algorithm SHA256).Hash -ne 'B2CB124014C77F571458D418144109F0F44BB38F3A7220EC5EDAF02FEA336485') {
        throw 'QRCoder package checksum does not match the pinned version.'
    }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [IO.Compression.ZipFile]::OpenRead($package)
    try {
        $entry = $archive.GetEntry('lib/net40/QRCoder.dll')
        if (-not $entry) { throw 'The QRCoder .NET Framework assembly was not found.' }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $qrLibrary, $false)
    } finally {
        $archive.Dispose()
    }

    $nodePath = if (!$Bundled -and $node) { $node.Source } else { '' }
    [IO.File]::WriteAllText($runtimeHint, $nodePath)
    $options = @(
        '/nologo', '/target:winexe', '/optimize+', '/codepage:65001',
        '/reference:System.Windows.Forms.dll', '/reference:System.Drawing.dll',
        '/reference:System.Net.Http.dll', '/reference:System.Web.Extensions.dll',
        "/reference:$qrLibrary", "/resource:$qrLibrary,RizoQRCoder",
        "/resource:$notice,RizoQRCoderLicense", "/resource:$runtimeHint,RizoNodePath",
        "/win32manifest:$manifest", "/out:$application", $source, $style
    )
    & $compiler @options
    if ($LASTEXITCODE -ne 0) { throw "Rizo Server build failed with exit code $LASTEXITCODE." }
    Copy-Item -LiteralPath $appConfig -Destination "$application.config" -Force
    Write-Output $application
} finally {
    foreach ($file in @($qrLibrary, $runtimeHint, $download)) {
        if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file }
    }
    Remove-Item -LiteralPath $scratch
}
