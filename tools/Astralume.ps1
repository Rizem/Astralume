[CmdletBinding()]
param([ValidateSet('Install','Upload','Test')][string]$Mode='Install')
$ErrorActionPreference='Stop'
$AppId='app.astralume.tv'
$Activity='com.gathin.tvhome.MainActivity'
$ApkName='Astralume-TV-8.2.apk'

function Get-TvEndpoint([string]$InputText) {
    $value=$InputText.Trim()
    if ($value -notmatch '^([0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3})(?::([0-9]{1,5}))?$') {throw 'Введите IPv4 телевизора. Порт можно указать после двоеточия.'}
    $addr=$Matches[1]
    $port=if($Matches[2]){[int]$Matches[2]}else{5555}
    $octets=$addr.Split('.')
    foreach ($n in $octets) { if ([int]$n -gt 255 -or "$([int]$n)" -ne $n) {throw 'Неверный IP.'} }
    if (![bool]($octets[0] -eq '10' -or ($octets[0] -eq '192' -and $octets[1] -eq '168') -or ($octets[0] -eq '172' -and [int]$octets[1] -ge 16 -and [int]$octets[1] -le 31))) {
        throw 'Используйте локальный IP телевизора в домашней сети.'
    }
    if ($port -lt 1 -or $port -gt 65535) {throw 'Неверный порт.'}
    return "$addr$([char]58)$port"
}

function Get-PlatformTools {
    $folder=Join-Path $env:LOCALAPPDATA 'Astralume'
    $cached=Join-Path $folder 'platform-tools\adb.exe'
    $sdk=Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
    foreach($file in @($sdk,$cached)) {if(Test-Path -LiteralPath $file -PathType Leaf) {return $file}}
    $existing=Get-Command adb.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($existing) {return $existing.Source}
    Write-Host 'Для связи с ТВ нужны официальные Android SDK Platform-Tools от Google.'
    Write-Host 'Условия Google доступны на https://developer.android.com/tools/releases/platform-tools'
    if((Read-Host 'Принимаете условия и хотите скачать инструменты? [Да / Нет]') -notmatch '^(д|да|y|yes)$'){throw 'Загрузка отменена. Можно установить APK с флешки.'}
    [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12
    New-Item -ItemType Directory -Force -Path $folder | Out-Null
    $archive=Join-Path $folder ([guid]::NewGuid().ToString('N')+'.zip')
    try {
        Write-Host 'Загружаю Platform-Tools с dl.google.com…'
        Invoke-WebRequest -UseBasicParsing -Uri 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $archive -TimeoutSec 150
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory($archive,$folder)
    } finally {if(Test-Path -LiteralPath $archive){Remove-Item -LiteralPath $archive -Force}}
    if(!(Test-Path -LiteralPath $cached -PathType Leaf)){throw 'Не найден adb.exe. Повторите загрузку или установите APK с флешки.'}
    return $cached
}

function Invoke-Device([string[]]$Command) {
    $result = & $script:Adb -s $script:Tv @Command
    if ($LASTEXITCODE -ne 0){throw "ADB не выполнил команду. $result"}
    return ($result -join [Environment]::NewLine).Trim()
}

function Connect-Astralume {
    Write-Host 'Подключите ПК и ТВ к одной домашней сети. Включите на ТВ отладку по сети.'
    Write-Host 'Если на ТВ есть пункт «Связать устройство с помощью кода», введите P.'
    $inputAddress=Read-Host 'IP телевизора или IP:порт'
    if($inputAddress.Trim() -eq 'P'){
        $pair=Get-TvEndpoint (Read-Host 'IP:порт из окна с кодом сопряжения')
        & $script:Adb pair $pair
        if($LASTEXITCODE){throw 'Не удалось выполнить сопряжение.'}
        $inputAddress=Read-Host 'Теперь укажите IP:порт с основного экрана беспроводной отладки'
    }
    $script:Tv=Get-TvEndpoint $inputAddress
    Write-Host 'Подтвердите отладку на экране телевизора.'
    & $script:Adb connect $script:Tv | Out-Host
    for ($i=0;$i -lt 30;$i++) {
        $status=& $script:Adb devices
        if ($status -match ('^'+[regex]::Escape($script:Tv)+'\s+device\s*$')){break}
        if($i -eq 29){throw 'ТВ недоступен. Проверьте порт подключения и запрос на экране ТВ.'}
        Start-Sleep -Seconds 1
    }
    $sdk=Invoke-Device @('shell','getprop','ro.build.version.sdk')
    if($sdk -notmatch '^\d+$' -or [int]$sdk -lt 26){throw 'Для Astralume нужен Android 8 или новее.'}
    $model=Invoke-Device @('shell','getprop','ro.product.model')
    Write-Host "Подключено устройство $model" -ForegroundColor Cyan
}

function Install-Astralume([string]$Apk) {
    $result=Invoke-Device @('install','-r',$Apk)
    if($result -notmatch 'Success'){throw "Android не подтвердил установку. $result"}
    $path=Invoke-Device @('shell','pm','path',$script:AppId)
    if ($path -notmatch 'package:'){throw 'Не удалось подтвердить пакет Astralume.'}
    $started=Invoke-Device @('shell','am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LEANBACK_LAUNCHER','-n',"$script:AppId/$script:Activity")
    if($started -notmatch 'Status:\s*ok'){throw 'APK установлен. Откройте Astralume через список приложений на ТВ.'}
    Write-Host 'Готово. Astralume открыта на ТВ. Для постоянного запуска выберите её в настройках домашнего экрана, если ТВ поддерживает выбор.' -ForegroundColor Green
}

function Send-Picture([string]$File) {
    $item=Get-Item -LiteralPath $File
    if($item.Length -gt 20MB -or !$item.Length -or $item.Extension -notmatch '^\.(jpg|jpeg|png|webp)$'){throw 'Выберите JPG, PNG или WebP до 20 МБ.'}
    $id=[guid]::NewGuid().ToString('N')
    $temp="/data/local/tmp/astra-$id.bin"
    $base="content://$script:AppId.theme"
    $uri="$base/wallpapers/astra-$id.png"
    try {
        Invoke-Device @('push',$item.FullName,$temp) | Out-Null
        Invoke-Device @('shell',"content write --uri $uri < $temp") | Out-Null
        $reply=Invoke-Device @('shell',"content call --uri $base --method astralumeImport --arg $id")
        if($reply -match 'result=full'){throw 'Галерея заполнена. Удалите ненужную копию на телевизоре.'}
        if($reply -notmatch 'result=added'){throw 'ТВ не принял файл. Проверьте формат и версию Astralume (8.2 или новее).'}
    } finally {
        try {Invoke-Device @('shell',"rm -f $temp")|Out-Null} catch {Write-Warning 'Проверьте подключение. Временный файл не удалось удалить.'}
        try {Invoke-Device @('shell',"content delete --uri $uri")|Out-Null} catch {Write-Warning 'Не удалось проверить очистку входящего файла.'}
    }
}

function Test-ReleaseFile([string]$Apk) {
    $checksum=Join-Path $PSScriptRoot 'SHA256SUMS.txt'
    if(!(Test-Path -LiteralPath $Apk -PathType Leaf) -or !(Test-Path -LiteralPath $checksum -PathType Leaf)){throw 'Скачайте и распакуйте полный ZIP для Windows из Releases.'}
    $line=(Get-Content -LiteralPath $checksum | Where-Object {$_ -match ('^[0-9a-f]{64}  '+[regex]::Escape($script:ApkName)+'$')} | Select-Object -First 1)
    $sha=[Security.Cryptography.SHA256]::Create()
    $stream=[IO.File]::OpenRead((Get-Item -LiteralPath $Apk).FullName)
    try {$digest=[BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-','')}
    finally {$stream.Dispose();$sha.Dispose()}
    if (!$line -or $digest -ne $line.Substring(0,64)){throw 'Контрольная сумма APK не совпала. Скачайте архив заново.'}
}

if($Mode -eq 'Test'){return}
$script:Tv=$null
try {
    Write-Host '  A S T R A L U M E     /     TV' -ForegroundColor Cyan
    if($Mode -eq 'Install'){
        $file=Join-Path $PSScriptRoot $ApkName
        Test-ReleaseFile $file
    }else{
        Add-Type -AssemblyName System.Windows.Forms
        $picker=New-Object System.Windows.Forms.OpenFileDialog
        $picker.Title='Astralume — загрузка изображений'
        $picker.Multiselect=$true
        $picker.Filter='Изображения|*.jpg;*.jpeg;*.png;*.webp'
        if($picker.ShowDialog() -ne 'OK'){return}
        $files=$picker.FileNames
        $picker.Dispose()
    }
    $script:Adb=Get-PlatformTools
    Connect-Astralume
    if($Mode -eq 'Install'){Install-Astralume $file}
    else{
        if ((Invoke-Device @('shell','pm','path',$AppId)) -notmatch 'package:'){throw 'Сначала установите Astralume.'}
        foreach($photo in $files){Send-Picture $photo;Write-Host ('Загружено — '+[IO.Path]::GetFileName($photo)) -ForegroundColor Green}
        Write-Host 'Откройте на ТВ «Оформление → Мои изображения» и выберите назначение.'
    }
} catch {Write-Host $_.Exception.Message -ForegroundColor Red;exit 1}
finally {
    if($script:Tv){& $script:Adb disconnect $script:Tv | Out-Null}
    Write-Host 'После работы отключите отладку на ТВ.'
}
