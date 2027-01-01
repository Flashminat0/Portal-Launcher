# Portal Games

A home screen for the PlayStation Portal that puts your games first. Your retro library lives in Google Drive, comes down when you press play, and looks like it belongs on the console.

![Portal Games: the home screen, the library and the controller light](docs/preview.webp)

**[Download](https://github.com/Flashminat0/Portal-Launcher/releases/latest)** · **[Setup guide](docs/SETUP.md)**

It runs on a Portal with Android, through [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN) by Andy Nguyen (TheOfficialFloW). This launcher does not unlock the Portal and does not install Android: do that first, with the Q-HEN guide.

> Portal Games began as a fork of [Portal Launcher](https://github.com/kyozxx/Portal-Launcher) by [Kyozx](https://github.com/kyozxx). The home screen has since been rewritten around games. The controller keyboard, the welcome screen's idea and the backgrounds are still Kyozx's work. If you want a general launcher with many languages, use the original.

## What you get

| | |
| :---: | :---: |
| ![For you, with the last game, the week and a game for tonight](docs/for-you.jpg) | ![A shelf of games played before, in the colors of the one in front](docs/shelf.jpg) |
| For you | The screen takes each game's colors |
| ![The library with covers, stars and a description](docs/games.jpg) | ![The controller light with all colors](docs/light.jpg) |
| Your library | Controller light |

**For you**
- A large card for the game you were playing, with a moment of it moving in the card, and Continue.
- Your week at a glance, and one game for tonight that you have not tried yet.
- Shelves put together for you: what players love and you have not played, more of the kind you play most, games for a short break, games made by fans.

**Your library**
- Every game with its cover, stars, critics' score, year and a few words. Stay on one and its scenes play behind the page.
- One tab for each console, and a side panel that shows every filter with how many games it holds.
- ROM hacks get their own covers, scenes and descriptions from a list you keep.

**Google Drive**
- Games stay in your Drive until you play them. When the Portal is short of room, the ones you have not played for the longest time go back to being in Drive only.
- Saves are kept the same in both places, and nothing is deleted without a copy.

**The feel of it**
- Everything glides, at 60 pictures a second.
- Quiet music that never repeats, made while it plays. It stops for games and other apps, and has a switch of its own.
- The controller's light follows the game you are on, flows through all colors, or keeps the one you choose.
- Hold the PS button to come home from any game.

**And** a keyboard for the controller, play time for every game with what its save says, a welcome screen that takes you back into your game, and quick controls.

The whole app is about 240 KB, in English. It has no ads, no account and no tracking.

## Install

You need a PlayStation Portal that already runs Android.

1. On the Portal, open the [releases page](https://github.com/Flashminat0/Portal-Launcher/releases) and download `Portal-Games.apk`.
2. Open it and install. Android may ask you to allow installs from your browser.
3. Go to **Settings > Apps > Default apps > Home app** and choose **Portal Games**.
4. On the home screen, press **Show my games** and allow access to files.

To go back, choose the old home app in the same place.

## Set it up

**[The setup guide](docs/SETUP.md)** goes through everything step by step:

| | What you get | Needed? |
| :--- | :--- | :--- |
| [RetroArch](docs/SETUP.md#2-set-up-retroarch) | The cores to download, and the settings that hide its touch buttons | Yes |
| [Google Drive](docs/SETUP.md#3-connect-google-drive) | Games that come down when you play them | For games in Drive |
| [Saves in Google Drive](docs/SETUP.md#4-keep-your-saves-in-google-drive) | Your progress kept in both places | Optional |
| [Ratings](docs/SETUP.md#5-ratings-and-descriptions) | Stars, critics' scores and descriptions | Optional |
| [Covers and clips](docs/SETUP.md#6-your-own-covers-and-clips) | Your own pictures and videos | Optional |
| [ROM hacks](docs/SETUP.md#7-covers-for-rom-hacks) | Covers and descriptions for hacks | Optional |
| [More room](docs/SETUP.md#9-more-room-for-games) | About 2.3 GB more on the Portal | Optional |
| [Controller light](docs/SETUP.md#10-controller-light) | A light that follows your games | Optional |
| [Something does not work](docs/SETUP.md#12-if-something-does-not-work) | What each message means | |

**Google Drive in short:** make a folder with a folder for each console inside (`gb`, `gbc`, `gba`, `nds` and so on), put your games there, share it as **Anyone with the link**, and put that link in a text file `ROMs/drive.txt` on the Portal. Then press Square.

It plays Game Boy, Game Boy Color, Game Boy Advance, DS, 3DS, NES, Super Nintendo, Nintendo 64, Virtual Boy and Pokémon Mini through [RetroArch](https://www.retroarch.com), and PSP through [PPSSPP](https://www.ppsspp.org). No games come with this app, and it does not help you find any.

## Controller light

Open the quick controls and press **Light**.

- **Automatic** takes the color of the game you are on and glides from one to the next.
- **RGB** goes through all colors, as slowly or as fast as you like.
- **One color** has a palette and a slider for any color.

Android lets no app change this light, so it needs your permission once, and it uses administrator rights for a moment to start a small helper that can only set the light. [The guide](docs/SETUP.md#10-controller-light) says exactly what happens and how to undo it. Without it everything else still works.

## Buttons

| Button | Home screen |
| :--- | :--- |
| Cross | Open |
| Circle | Back |
| Options, or hold a game | What you can do with it |
| Triangle, or PS | Quick controls |
| PS, held | Home, from anywhere |
| Square | Look in Google Drive now |
| L1 / R1 | For you, Games, Apps |
| L2 / R2 | The next console |
| L3 or R3 | Filter and sort |

Touch works everywhere too.

<details>
<summary><b>On the keyboard</b></summary>

Turn it on once: quick controls, **Controller keyboard**, switch on **Portal Keyboard**, go back and choose it.

| Button | Keyboard |
| :--- | :--- |
| Directions or left stick | Move, hold to run |
| Cross / Circle | Type / close |
| Square / Triangle | Delete / space |
| L1 / R1 | Move the cursor |
| L2 | Capital letter, twice for all capitals |
| R2 | Send, Search or Done |
| L3 / R3 | Emoji / letters, signs, accents |
| L3 + R3 | Point by tilting the Portal |
| Options | Width, size, sounds, vibration, tilt direction |

![The controller keyboard](docs/portal-keyboard.jpg)

</details>

## What it asks for, and what goes online

| Permission | Why | When |
| :--- | :--- | :--- |
| All files | To see your games and saves | When you press **Show my games** |
| Accessibility | To notice the PS button being held. Nothing on the screen is read | When you turn on **Hold PS for home** |
| Change system settings | Brightness | When you press it |
| Install apps | To update itself. Android asks again each time | When you press **Update** |
| Device admin | To turn the screen off. Locking is the only right it asks for | When you press it |
| Debugging port | The controller's light | When you choose a light |

It talks to Google Drive (your folder and your script), libretro (covers), and RAWG (a game's name and console, with your key). Once a day it asks GitHub whether there is a newer version, which you can turn off in **Updates & about**. Nothing is downloaded before you press it. Your play time and the names in your saves stay on the Portal, unless you set up the saves' script: then a list of what you played is kept next to your saves in Drive.

## Good to know

- Tested on one PlayStation Portal with Q-HEN and Android 15. It needs Android 11 or later.
- RetroArch uses the PS button for its own menu. Turn on **Hold PS for home** and a long press always brings you back.
- Nothing is saved for you inside a game. Save in the game itself before you leave it for good.
- Consoles that have been tried: Game Boy, Game Boy Color, Game Boy Advance and DS. The others should work the same way.

## Build it yourself

You need a Mac, a JDK (11 or later), the Android build-tools 36.0.0 and the platform `android-35`. There is no Gradle and no library.

```bash
export ANDROID_HOME=/path/to/android-sdk JAVA_HOME=/path/to/jdk
APP_ID=my.own.launcher ./build.sh
```

That makes `out/portal-home.apk`, which installs beside the one from the releases page. The first build makes a key, `debug.keystore`, or set `KEYSTORE` and `KEYSTORE_PASS` to use your own. Keep that key: an update only installs over a version signed with the same one.

## How it is made

Plain Java and Android's own drawing, in one view. If you want to change something, start here:

| File | What is in it |
| :--- | :--- |
| `Home` | The activity: what there is and what happens when you press it |
| `Shelf` | The screen: background, bar, pages, what lies over them, all input |
| `Motion` | One clock and springs for everything that moves |
| `You`, `Library`, `Past` | The pages |
| `Menu`, `Panel`, `Filters`, `Glow`, `Chooser`, `About` | What lies over a page |
| `Drive`, `Cloud`, `Saves` | Google Drive and the saves |
| `Covers`, `Ratings`, `Hacks`, `Match` | What is known about a game, and how files are matched to it |
| `Air`, `Tune`, `Feel` | The music, and the sounds and touches |
| `Lamp`, `Admin` | The controller's light |
| `Keys` | The controller keyboard |

## Credits

- [Kyozx](https://github.com/kyozxx) for [Portal Launcher](https://github.com/kyozxx/Portal-Launcher), where this comes from.
- [Andy Nguyen (TheOfficialFloW)](https://github.com/TheOfficialFloW) for [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN), which makes Android on the Portal possible. This project contains no code from it.
- [libretro](https://www.libretro.com), [RAWG](https://rawg.io) and the [LaunchBox Games Database](https://gamesdb.launchbox-app.com) for covers and ratings.

## License

[GPL-3.0](LICENSE), like the original. You may use, change and share it. If you share a changed version, share its source too.

This is a personal project, not affiliated with or endorsed by Sony or Nintendo. Names, covers and trademarks belong to their owners. Use it at your own risk.
