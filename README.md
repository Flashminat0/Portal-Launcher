# Portal Launcher

**English** · [Tiếng Việt](README.vi.md)

A light home screen for a PlayStation Portal that runs Android. It is made for the big buttons and the wide screen of the Portal, and it is free.

![Home screen](docs/portal-home.jpg)

> [!IMPORTANT]
> This launcher is made for a Portal that already runs Android through **[Q-HEN by Andy Nguyen (TheOfficialFloW)](https://github.com/TheOfficialFloW/Q-HEN)**. It does not unlock the Portal and does not install Android. Do that first, by following the Q-HEN guide.

## What it does

- **One row of apps**, the last one opened comes first. Two tabs: Games and Media.
- **Pin** an app and it stays in front.
- **Library** with every app. You choose which ones the home screen shows.
- **Welcome screen** with the time and date when the Portal wakes on the home screen.
- **Quick controls**: volume, brightness, Bluetooth, Wi-Fi, button sounds, controller rumble.
- **Backgrounds**: the colour of the app, five scenes, or a picture of your own.
- **Your picture** in the corner: choose one of the cats or your own.
- **Battery notices** at 20% and when fully charged, while you are on the home screen.
- **Updates inside the app**: Quick controls > About > Check for updates. Android asks before it installs.
- **English and Vietnamese**, following the language of the device.

It is about 100 KB, asks for no account and has no ads. It goes online only when you press **Check for updates**, never by itself. Nothing moves in the background, so it uses almost no power while idle.

## Demo

| Library | Welcome screen |
| :---: | :---: |
| ![Library](docs/portal-library.jpg) | ![Welcome screen](docs/portal-welcome.jpg) |

| Quick controls | Backgrounds |
| :---: | :---: |
| ![Quick controls](docs/quick.jpg) | ![Backgrounds](docs/backgrounds.jpg) |

### Backgrounds

| Sunset | Night mountains |
| :---: | :---: |
| ![Sunset](docs/portal-sunset.jpg) | ![Night mountains](docs/portal-mountains.jpg) |
| **Northern lights** | **Nebula** |
| ![Northern lights](docs/portal-aurora.jpg) | ![Nebula](docs/portal-nebula.jpg) |

The apps in the pictures only show how the row looks. They are not included: install the ones you use.

## Install

You do not need ADB or a computer.

1. On the Portal, open the [latest release](https://github.com/kyozxx/Portal-Launcher/releases/latest) and download `Portal-Launcher.apk`.
2. Open the file and install it. Android may ask you to allow installs from your browser.
3. Go to **Settings > Apps > Default apps > Home app** and choose **Portal Launcher**.

The welcome screen needs no setting: it appears by itself once Portal Launcher is the home app.

To go back, choose the old home app in the same place, or uninstall Portal Launcher.

### Optional

- **Turn screen off:** press the power sign beside your picture and allow it once. Android calls this a "device admin app"; the only right asked for is locking the screen. Turn it off again in Android's device admin settings before you uninstall the launcher.
- **Brightness:** open Quick controls, press Brightness and allow it once.
- **No lock screen after sleeping in another app:** Android shows its own lock screen there. To turn it off, set **Settings > Security > Screen lock** to **None**. The Portal then opens at once when the power button is pressed, also by accident.
- **A Remote Play app opens by itself at every wake:** the Portal's controller reconnects over USB at each wake, and some apps open on that signal. Portal Launcher takes that signal instead. The first time, Android asks which app to use for the USB device: choose **Portal Launcher** (Do not open an app) and **Always**. If you installed `Quiet-Pad.apk` from 1.0, uninstall it, it is now built in.

## Buttons

| Button | Action |
| :--- | :--- |
| Cross | Open |
| Circle | Back |
| Triangle, or Home on the home screen | Quick controls |
| Options, or hold an app | App menu: where it shows, info, uninstall |
| L1 / R1 | Games / Media |
| Up | Top bar: quick controls, settings, your picture |

Touch works everywhere too.

## Good to know

- Tested on an original PlayStation Portal with Q-HEN and Android 15.
- The colour of the controller light can only be changed by the Light Bar tile of Q-HEN. Quick controls show the colour and open the tiles.
- Android 11 or later is needed.

## Build

You need a JDK (11 or later), Android build-tools 36.0.0 and platform `android-35`. There is no Gradle and no library.

```bash
export ANDROID_HOME=/path/to/android-sdk JAVA_HOME=/path/to/jdk
./build.sh            # out/portal-home.apk
```

## Credits

- [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN) by Andy Nguyen (TheOfficialFloW), which makes Android on the Portal possible. Portal Launcher is a separate project and contains no code from it.
- Portal Launcher is made by [Kyozx](https://github.com/kyozxx).

## License

[GPL-3.0](LICENSE). You may use, change and share it. If you share a changed version, share its source too.

This is a personal project. It is not affiliated with or endorsed by Sony. PlayStation is a trademark of Sony Interactive Entertainment. Other names and icons belong to their owners. Use it at your own risk.
