param(
    [string] $InnoCompiler,
    [string] $NodeArchive,
    [string] $QrPackage,
    [ValidatePattern('^\d+\.\d+\.\d+$')]
    [string] $Version = '1.0.0',
    [string] $OutputDirectory
)

$ErrorActionPreference = 'Stop'

if (!$InnoCompiler) {
    $InnoCompiler = @(
        (Join-Path ${env:ProgramFiles(x86)} 'Inno Setup 6/ISCC.exe')
        (Join-Path $env:LOCALAPPDATA 'Programs/Inno Setup 6/ISCC.exe')
    ) | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
}
if (!$InnoCompiler -or !(Test-Path -LiteralPath $InnoCompiler -PathType Leaf)) {
    throw 'Inno Setup 6.3+ is required. Pass its ISCC.exe path with -InnoCompiler.'
}

$buildDirectory = Join-Path (Split-Path $PSScriptRoot) 'build/windows-installer'
if (!$OutputDirectory) { $OutputDirectory = $buildDirectory }
$runtime = Join-Path $buildDirectory 'runtime'
[IO.Directory]::CreateDirectory($runtime) | Out-Null
[IO.Directory]::CreateDirectory($OutputDirectory) | Out-Null
$OutputDirectory = (Resolve-Path -LiteralPath $OutputDirectory).Path

$nodeRelease = 'node-v24.24.0-win-x64'
if (!$NodeArchive) {
    $NodeArchive = Join-Path $buildDirectory "$nodeRelease.zip"
    if (!(Test-Path -LiteralPath $NodeArchive)) {
        $partialArchive = "$NodeArchive.download"
        Invoke-WebRequest -UseBasicParsing -TimeoutSec 90 -Uri "https://nodejs.org/dist/v24.24.0/$nodeRelease.zip" -OutFile $partialArchive
        Move-Item -LiteralPath $partialArchive -Destination $NodeArchive
    }
}
if ((Get-FileHash -LiteralPath $NodeArchive -Algorithm SHA256).Hash -ne '97CDE0E6F2BFC44422CDB37EA507CA06F257B8BD70852EE532D44684E46561FC') {
    throw 'Node.js archive does not match the published SHA-256.'
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $NodeArchive).Path)
try {
    foreach ($file in @('node.exe', 'LICENSE')) {
        $entry = $archive.GetEntry("$nodeRelease/$file")
        if (!$entry) { throw "Node.js archive is missing $file." }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, (Join-Path $runtime $file), $true)
    }
} finally {
    $archive.Dispose()
}

& (Join-Path $PSScriptRoot 'build.ps1') -QrPackage $QrPackage -Bundled | Out-Host
$arguments = @(
    '/Qp',
    "/DRizoVersion=$Version",
    "/DNodeRuntime=$runtime",
    "/O$OutputDirectory",
    (Join-Path $PSScriptRoot 'installer.iss')
)
& $InnoCompiler @arguments | Out-Host
if ($LASTEXITCODE -ne 0) { throw "Installer build failed with exit code $LASTEXITCODE." }
Join-Path $OutputDirectory 'RizoServer-Setup.exe'
