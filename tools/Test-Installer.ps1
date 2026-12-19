$ErrorActionPreference='Stop'
. "$PSScriptRoot\Astralume.ps1" -Mode Test
function Assert-Truth([bool]$Value,[string]$Label){if(!$Value){throw "Failed: $Label"}}
function Assert-Refused([scriptblock]$Code,[string]$Expected='.') {
    try {& $Code|Out-Null} catch {if($_.Exception.Message -match $Expected){return};throw}
    throw 'Expected an error'
}
Assert-Truth ((Get-TvEndpoint ' 192.168.0.25 ') -eq '192.168.0.25:5555') 'address'
Assert-Truth ((Get-TvEndpoint '172.31.0.2:65535') -eq '172.31.0.2:65535') 'port'
Assert-Truth ((Get-TvEndpoint '10.0.0.8:1') -eq '10.0.0.8:1') 'minimum'
foreach($bad in @('0.0.0.0','127.0.0.1','172.32.0.2','192.168.0.256','10.1.00.2','10.1.0.2:0','10.1.0.2:65536','10.1.0.2 & dir','example.org','')) {
    Assert-Refused {Get-TvEndpoint $bad}
}
$script:calls=@()
$script:reply='added'
function Invoke-Device([string[]]$Command) {
    $line=$Command -join ' '
    $script:calls+=$line
    switch -Regex ($line) {
        '^install -r demo.apk$' {return 'Success'}
        '^shell pm path app\.astralume\.tv$' {return 'package:/data/app/base.apk'}
        '^shell am start .* -n app\.astralume\.tv/com\.gathin\.tvhome\.MainActivity$' {return 'Status: ok'}
        '^shell content call --uri content://app\.astralume\.tv\.theme --method astralumeImport --arg [a-f0-9]{32}$' {return "Bundle[{result=$script:reply}]"}
        '^push .* /data/local/tmp/astra-[a-f0-9]{32}\.bin$' {return ''}
        '^shell (content (delete|write) --uri content://app\.astralume\.tv\.theme/wallpapers/astra-[a-f0-9]{32}\.png|rm -f /data/local/tmp/astra-[a-f0-9]{32}\.bin)' {return ''}
        default {throw "Unexpected command $line"}
    }
}
Install-Astralume 'demo.apk' 6>$null
Assert-Truth ($script:calls.Count -eq 3) 'install and launch'
$tempFile=Join-Path ([IO.Path]::GetTempPath()) ('тест пробел '+[guid]::NewGuid().ToString('N')+'.jpg')
try {
    [IO.File]::WriteAllBytes($tempFile,[byte[]](0xff,0xd8))
    Send-Picture $tempFile
    $script:reply='full'
    Assert-Refused {Send-Picture $tempFile} 'заполнена'
    $script:reply='invalid'
    Assert-Refused {Send-Picture $tempFile} 'не принял'
    Assert-Truth ($script:calls.Count -eq 18) 'cleanup on success and rejection'
    Assert-Truth ($script:calls[-1] -match 'content delete') 'remove staging file'
    Assert-Refused {Send-Picture "$PSScriptRoot\Astralume.ps1"} 'JPG'
} finally {if(Test-Path -LiteralPath $tempFile){Remove-Item -LiteralPath $tempFile}}
Write-Host 'Installer tests passed.'