# Сборка Astralume

Проект использует JDK 17, Android SDK 34 и Gradle Wrapper 8.9. Укажите путь к SDK через ANDROID_HOME или local.properties. При первом запуске нужен доступ к репозиториям зависимостей.

## Локальная проверка

В корне проекта на Windows выполните

```powershell
.\gradlew.bat testReleaseUnitTest lintRelease assembleDebug
powershell.exe -NoProfile -File .\tools\Test-Installer.ps1
```

На Linux и macOS используйте `./gradlew testReleaseUnitTest lintRelease assembleDebug`. Если распаковщик снял флаг исполнения, используйте `sh gradlew`. APK отладки имеет идентификатор `app.astralume.tv.debug`. Скрипты в tools рассчитаны на релизный пакет `app.astralume.tv`. Тест установщика использует имитацию ADB, обращения к ТВ отсутствуют.

## Подписанный релиз

1. Храните PKCS12 вне каталога проекта. Для своей сборки задайте переменные окружения ASTRALUME_KEYSTORE с абсолютным путём и ASTRALUME_PASSWORD через менеджер секретов. Псевдоним ключа — `astralume`, пароль ключа совпадает с паролем хранилища. Сохраните защищённую резервную копию. Без переменных release остаётся неподписанным.
2. Увеличьте versionCode при обновлении. Сверьте имя и версию в app/build.gradle, tools и README. Для обновления используйте первоначальный ключ.
3. Соберите и проверьте APK. Для примера ниже apksigner из Android Build Tools должен быть доступен через PATH.

```powershell
.\gradlew.bat testReleaseUnitTest lintRelease assembleRelease
$apk = '.\app\build\outputs\apk\release\app-release.apk'
apksigner.bat verify --verbose --print-certs $apk
powershell.exe -NoProfile -File .\tools\Package.ps1 -Apk $apk -Destination ..\release
```

Прикрепите APK, Windows ZIP и SHA256SUMS.txt из соседнего каталога release к выпуску. Если до упаковки положить туда Astralume-Source-8.2.zip, скрипт учтёт и его контрольную сумму. В репозиторий добавляйте только исходники. Проверяйте отпечаток подписи отдельно от контрольной суммы файла.

## Что проверить на ТВ

- Чистая установка, старт без выбранного города и без заранее заданных приложений. Возврат в штатный интерфейс.
- Навигация вправо и влево с быстрыми разворотами. Плавность линии, видимость плиток и кнопка «Назад».
- Импорт через системный выбор и Upload.cmd, отклонение повреждённого файла, восстановление галереи после перезапуска. Удаление активного фото и возврат к встроенному фону.
- Сравнение кадров и PSS на одной прошивке в одинаковых условиях. Отдельно проверьте режим «Интерьер» и сон устройства.
