[CmdletBinding()]
param([Parameter(Mandatory=$true)][string]$Apk,[Parameter(Mandatory=$true)][string]$Destination)
$ErrorActionPreference='Stop'
. "$PSScriptRoot\Astralume.ps1" -Mode Test
$source=(Get-Item -LiteralPath $Apk).FullName
$dir=(New-Item -ItemType Directory -Path $Destination -Force).FullName
$target=Join-Path $dir $ApkName
$archive=Join-Path $dir 'Astralume-Windows-8.2.zip'
$sourceZip=Join-Path $dir 'Astralume-Source-8.2.zip'
function Get-SumLine([string]$Path) {
    (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant()+'  '+[IO.Path]::GetFileName($Path)
}
if($target -ne $source){Copy-Item -LiteralPath $source -Destination $target -Force}
$tempDir=Join-Path ([IO.Path]::GetTempPath()) ('astralume-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $tempDir | Out-Null
$names=@('Install.cmd','Upload.cmd','Astralume.ps1','Start.txt')
try {
    foreach($name in $names){Copy-Item -LiteralPath (Join-Path $PSScriptRoot $name) -Destination $tempDir}
    Copy-Item -LiteralPath $target -Destination $tempDir
    Get-SumLine $target | Set-Content -LiteralPath (Join-Path $tempDir 'SHA256SUMS.txt') -Encoding ASCII
    Compress-Archive -Path (Join-Path $tempDir '*') -DestinationPath $archive -Force
    $sums=@(Get-SumLine $target;Get-SumLine $archive)
    if(Test-Path -LiteralPath $sourceZip){$sums+=Get-SumLine $sourceZip}
    $sums | Set-Content -LiteralPath (Join-Path $dir 'SHA256SUMS.txt') -Encoding ASCII
    Write-Host "Created $archive"
} finally {
    foreach($name in ($names+@($ApkName,'SHA256SUMS.txt'))){
        $item=Join-Path $tempDir $name
        if(Test-Path -LiteralPath $item -PathType Leaf){Remove-Item -LiteralPath $item -Force}
    }
    if(!(Get-ChildItem -LiteralPath $tempDir -Force)){Remove-Item -LiteralPath $tempDir}
}