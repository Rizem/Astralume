[Русский](README.md) · [English guides](https://rizem.github.io/Astralume/en/) · [Interactive demo in Russian](https://rizem.github.io/Astralume/)

# Astralume TV — Android TV launcher for Sber TV and SaluteTV

Choose up to five favourite apps with your remote. Wallpaper lighting follows the selected tile. Switch between six themes, use your own photos or open an ambient clock with an OLED scene.

**Android 8.0+** · Russian interface · Version 8.2 · MIT

![Astralume home screen with LumeGlass enabled](docs/screens/home.jpg)

## Install

Download the [TV APK](https://github.com/Rizem/Astralume/releases/download/v8.2.0/Astralume-TV-8.2.apk) for USB installation or extract the [Windows installer](https://github.com/Rizem/Astralume/releases/download/v8.2.0/Astralume-Windows-8.2.zip) and run `Install.cmd` on Windows 10 or 11. Check the [release checksums](https://github.com/Rizem/Astralume/releases/tag/v8.2.0). The public package ID is `app.astralume.tv`.

[Step-by-step setup and pairing](https://rizem.github.io/Astralume/en/installation/) · [Set and restore Home](https://rizem.github.io/Astralume/en/staros/)

## Remote controls

- Hold OK on an app in the catalogue to pin it. The last tile opens all apps.
- Choose Full or Balanced for optional LumeGlass reflections. Lite turns off glass and background animation.
- For personal wallpapers, use the TV file picker or `Upload.cmd`. Keep panel protection enabled on OLED displays.
- Hold OK on the VPN tile to open a separately installed AmneziaVPN client. One-press switching requires the optional accessibility service, which can read window contents.

[Features](https://rizem.github.io/Astralume/en/features/) · [Troubleshooting and privacy](https://rizem.github.io/Astralume/en/faq/) · [Launcher comparison](https://rizem.github.io/Astralume/en/comparison/)

## Tested hardware

On a Sber TV SDX-50U4123B with StarOS and Android 9, a configured 8.2 test build returned to Astralume on Home after one ADB assignment. The stock launcher remained enabled. In one 120-step navigation run, 2 of 336 frames were delayed and process memory was 83 MiB PSS. Results are specific to this setup.

[Compatibility](https://rizem.github.io/Astralume/en/compatibility/) · [8.1 vs 8.2](https://rizem.github.io/Astralume/en/changelog/) · [Report a device](https://github.com/Rizem/Astralume/issues/new?template=compatibility.md)

## Development

Based on [CleanYourTV](https://github.com/Gathin23/cleanyourtv) by Gathin. [MIT license](LICENSE) · [Build instructions in Russian](docs/BUILD.md) · [Font](FONT-LICENSE-OFL.txt) · [Fluent Emoji](ICONS-LICENSE-FLUENT-EMOJI.txt) · [Weather by Open-Meteo](https://open-meteo.com/).
