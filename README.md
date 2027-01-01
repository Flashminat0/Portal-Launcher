# Portal Launcher

**English** · [Tiếng Việt](README.vi.md)

A light home screen for a PlayStation Portal that runs Android. It is made for the big buttons and the wide screen of the Portal, and it is free.

![Home screen](docs/portal-home.jpg)

> [!IMPORTANT]
> This launcher is made for a Portal that already runs Android through **[Q-HEN by Andy Nguyen (TheOfficialFloW)](https://github.com/TheOfficialFloW/Q-HEN)**. It does not unlock the Portal and does not install Android. Do that first, by following the Q-HEN guide.

## What it does

- **For you** comes first: the game you played last, how much you played this week and what the most, your favorites and what you keep for later. Then **Games**, all of them or one console's, and **Apps**.
- **Your games as tiles**, each with its cover. A press opens the game itself in RetroArch or PPSSPP. See [Games](#games).
- **Pin** an app and it stays in front.
- **Nothing but the games on the screen.** The name, what others think of it and the covers; everything else is in the Options menu, filters, order and sync too.
- **A look at a game** before you play: stay on it for two seconds and its title and a scene, or a clip of yours, play where its cover is.
- **Welcome screen** with the time, the date and the game you were playing. Cross goes on with it, any other button goes home. It is also there when the Portal went to sleep in a game.
- **Hold PS for home**, from any app and any game.
- **Quick controls**: volume, brightness, Bluetooth, Wi-Fi, button sounds, controller rumble and light, keyboard, background, updates.
- **Controller keyboard**: type in any app without touching the screen. Every key has its button, you can also point by tilting the Portal, and it comes in three sizes for typing by touch. English and Vietnamese (Telex), signs, accents and emoji.
- **Backgrounds**: the colour of the app, five scenes, or a picture of your own.
- **Your picture** in the corner: choose one of the cats or your own.
- **Battery notices** at 20% and when fully charged, while you are on the home screen.
- **Updates inside the app**: a red dot shows when a new version is out. Quick controls > Updates & about > Update. Nothing is downloaded before you press it, and Android asks before it installs.
- **English and Vietnamese**, following the language of the device.

It is about 130 KB, asks for no account, has no ads and collects nothing. It goes online only to ask GitHub for a newer version, once a day at most and only while the home screen is open, and to fetch the covers of your games. You can turn the first off in **Updates & about**; the second only happens once you let it see your games. What you type is never sent anywhere; the microphone key opens Google's own voice keyboard.

## Demo

### Controller keyboard

![Controller keyboard](docs/portal-keyboard.jpg)

| Emoji | Largest size, for touch |
| :---: | :---: |
| ![Emoji](docs/emoji.jpg) | ![Largest size](docs/keyboard-large.jpg) |
| **Keyboard menu** | **Quick controls** |
| ![Keyboard menu](docs/keyboard-menu.jpg) | ![Quick controls](docs/quick.jpg) |

### Home screen

| Library | Welcome screen |
| :---: | :---: |
| ![Library](docs/portal-library.jpg) | ![Welcome screen](docs/portal-welcome.jpg) |

| App menu | Updates & about |
| :---: | :---: |
| ![App menu](docs/app-menu.jpg) | ![Updates and about](docs/about.jpg) |

### Backgrounds

![Choose a background](docs/backgrounds.jpg)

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

### Turn on the controller keyboard

1. Open Quick controls and press **Controller keyboard**.
2. Android opens its list of keyboards: turn on **Portal Keyboard**. Android shows the same warning for every keyboard.
3. Go back and choose **Portal Keyboard**.

To use the old one again, press Options on the keyboard and choose **Use another keyboard**.

### Games

1. Install [RetroArch](https://www.retroarch.com) for the Nintendo consoles, and [PPSSPP](https://www.ppsspp.org) for PSP. In RetroArch, download the core of each console you have games for: **Gambatte** (Game Boy and Color), **mGBA** (Advance), **melonDS DS**, **Azahar** (3DS), **FCEUmm** (NES), **Snes9x** (Super Nintendo), **Mupen64Plus-Next GLES3** (Nintendo 64), **Beetle VB** (Virtual Boy) and **PokeMini** (Pokémon Mini).
2. Put your own games in these folders on the Portal:

   | Folder | Files |
   | :--- | :--- |
   | `ROMs/gb`, `ROMs/gbc` | .gb .gbc .zip .7z |
   | `ROMs/gba` | .gba .zip .7z |
   | `ROMs/nds` | .nds .zip .7z |
   | `ROMs/n3ds` | .3ds .cci .cxi .3dsx |
   | `ROMs/nes` | .nes .fds .zip .7z |
   | `ROMs/snes` | .sfc .smc .zip .7z |
   | `ROMs/n64` | .z64 .n64 .v64 .zip .7z |
   | `ROMs/virtualboy` | .vb .zip .7z |
   | `ROMs/pokemini` | .min .zip .7z |
   | `ROMs/psp` | .iso .cso .chd .pbp |

3. On the home screen, press **Show my games** and allow access to files.

Covers come from the free collection of [libretro](https://thumbnails.libretro.com). For a game without one, press Options and **Choose a picture**. Opening the game you played last goes on where it was, as long as RetroArch is still open.

### Your play time

Press the strip **Your play time** at the end of For you. It opens a page with every game you played, the longest first, and for the one you are at: how long, on how many days, when last, and what its save says. That is that nothing is saved in it yet, when it was written, or for the Pokémon games of the Game Boy Advance whose it is and how long the game has counted.

The page can also have a few words for you and a tip for each game, written by whoever you like. With the saves' script set up, the launcher keeps a sheet of what you played next to the saves in your Google Drive; [tools/play-notes.py](tools/play-notes.py) fetches it on a computer and sends the words back. Without them the page is just the numbers.

### Ratings

With a free key from [RAWG](https://rawg.io/apidocs) a game shows its Metacritic score in a ring, the players' stars, its kind, its year and a few words about it. Put `rawg=` and your key on a line of its own in `ROMs/drive.txt`. All of it is by [RAWG](https://rawg.io); only a game's name and console go there.

It knows little of old consoles. You can add lists of your own: a folder `ratings` in your Google Drive folder with `gb.tsv`, `gba.tsv` and so on, each line with a name, the stars of 5, the number of votes, the year and the kind, with a tab between them. Only what they say of your games is kept on the Portal. [tools/launchbox-ratings.py](tools/launchbox-ratings.py) makes them from the `Metadata.zip` of the [LaunchBox Games Database](https://gamesdb.launchbox-app.com).

### Games in Google Drive

The Portal has little room, so your games can stay in a Google Drive folder and come when you play them.

1. In Google Drive, make a folder with the folders of the table above inside (`gb`, `gbc`, `gba` and so on) and put your games there.
2. Share it: **Anyone with the link**, as **Viewer**. Keep the link to yourself.
3. Make a text file `ROMs/drive.txt` on the Portal with that link in it.

The launcher looks for new games when you come back to it and when you open the library. To look at once, press Square or **Sync Google Drive** in Quick controls.

A game that is only in Google Drive has a cloud on it. Press it and it downloads, then opens. 500 MB always stay free: when there is less, the games that came from Google Drive and were not played for the longest time leave the Portal again. Pinned games and games you copied yourself stay, and so do all saves.

**More room.** The Portal has a part of its storage that nothing uses, and [Q-HEN can turn it into a folder](https://github.com/TheOfficialFloW/Q-HEN#extra-storage-partition-sdcardextra) `Extra` of about 2.3 GB. Once that is done, make a folder `ROMs` in it: games are looked for there too, and downloads go there first. Saves stay where they are.

**Your own clips.** Put short videos in a folder `video` (`video/gba/Name of the game.mp4`). They are streamed when you stay on a game and never kept on the Portal. Without one, the title and a scene from the free collection are shown.

**Your own covers.** Put pictures in a folder `art` beside the others, named like the games (`art/gba/Name of the game.png`), or right beside a game. Each is fetched when its game comes on the screen. A game without one gets its cover from the free collection. Only the covers of the games on your home screen, and the ones you chose on the Portal, stay there; the others go again after three days, or sooner when room is short.

**ROM hacks.** No collection knows the games players make out of others, so you can keep a list of them yourself: `ratings/hacks.tsv` in the shared folder. Each line has, with a tab between: the hack's names with `;` between them, its console (`gba`, `gbc`, `nds`), who made it, the year, `Beginner`, `Normal` or `Hard`, the number of the pack its pictures are in, where in it the cover begins and how long it is, the same for its scenes, how many scenes there are, and a few words about it. A pack is any large file with the pictures one after the other, named once at the top as `#pack`, its number and its id in Google Drive; the scenes of a hack are one picture, one under the other. A hack you add later is found by its name and filled in by itself.

**Fetched once.** A cover, a scene or a rating that has come stays and is not asked for again. What failed is tried again after half an hour, what was nowhere to be found after a week, and both at once when you press Square. **Refresh artwork** in a game's Options gets everything of that game anew.

**Saves, both ways.** A link cannot write, so this needs a small script in your own Google account: [docs/drive-saves.gs](docs/drive-saves.gs) says how. Saves go up after you play and come down when they are newer there. What gives way is kept: in your Google Drive's bin, or on the Portal.

### Optional

- **Hide Android's three buttons under the keyboard:** they belong to the system. Choose gesture navigation in Android's settings and they are gone.
- **Hold PS for home:** Android goes home with the PS button only when the app in front has no use for it, and RetroArch takes it for its own menu. Open Quick controls, press **Hold PS for home** and turn it on in Android's accessibility settings. Only the PS button is looked at, nothing on the screen is read, and a single press still does what it did. In Sony's own app a hold stays the PS5's.
- **Turn screen off:** press the power sign beside your picture and allow it once. Android calls this a "device admin app"; the only right asked for is locking the screen. Turn it off again in Android's device admin settings before you uninstall the launcher.
- **Brightness:** open Quick controls, press Brightness and allow it once.
- **No lock screen after sleeping in another app:** Android shows its own lock screen there, except in a game opened from here. To turn it off, set **Settings > Security > Screen lock** to **None**. The Portal then opens at once when the power button is pressed, also by accident.
- **A Remote Play app opens by itself at every wake:** the Portal's controller reconnects over USB at each wake, and some apps open on that signal. Portal Launcher takes that signal instead. The first time, Android asks which app to use for the USB device: choose **Portal Launcher** (Do not open an app) and **Always**. If you installed `Quiet-Pad.apk` from 1.0, uninstall it, it is now built in.

## Buttons

| Button | Action |
| :--- | :--- |
| Cross | Open |
| Circle | Back |
| Triangle, or PS on the home screen | Quick controls |
| PS, held | The home screen, from anywhere (see Optional) |
| Square | Look in Google Drive for new games, and sync the saves |
| Options, or hold an app | App menu: where it shows, info, uninstall |
| L1 / R1 | For you / Games / Apps |
| L2 / R2 | In Games, the next console |
| Up | Top bar: quick controls, settings, your picture, screen off |

Touch works everywhere too.

### On the keyboard

| Button | Action |
| :--- | :--- |
| Directions or left stick | Move, hold to run |
| Cross / Circle | Type / close |
| Square / Triangle | Delete / space |
| L1 / R1 | Move the cursor |
| L2 | Capital letter, twice for all capitals |
| R2 | Send, Search or Done |
| L3 / R3 | Emoji (in a chat) / letters, signs, accents |
| L3 + R3 | Point by tilting, from the middle of the keyboard |
| Options | Language, size, sounds, vibration, tilt direction |

## Good to know

- Tested on an original PlayStation Portal with Q-HEN and Android 15.
- The colour of the controller light can only be changed by the Light Bar tile of Q-HEN. Quick controls show the colour and open the tiles.
- Android 11 or later is needed. Pointing by tilting needs Android 12.
- **Google Play says the device is not certified?** That comes from Android on the Portal, not from this launcher. See [Play Protect Certification](https://github.com/TheOfficialFloW/Q-HEN#play-protect-certification-gms) in the Q-HEN guide.

## Build

You need a JDK (11 or later), Android build-tools 36.0.0 and platform `android-35`. There is no Gradle and no library.

```bash
export ANDROID_HOME=/path/to/android-sdk JAVA_HOME=/path/to/jdk
./build.sh            # out/portal-home.apk
APP_ID=my.own.name APP_NAME="My launcher" ./build.sh   # one that installs beside the original, with updates off
```

## Credits

- [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN) by Andy Nguyen (TheOfficialFloW), which makes Android on the Portal possible. Portal Launcher is a separate project and contains no code from it.
- Portal Launcher is made by [Kyozx](https://github.com/kyozxx).

## License

[GPL-3.0](LICENSE). You may use, change and share it. If you share a changed version, share its source too.

This is a personal project. It is not affiliated with or endorsed by Sony. PlayStation is a trademark of Sony Interactive Entertainment. Other names and icons belong to their owners. Use it at your own risk.
