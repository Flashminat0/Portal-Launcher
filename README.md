# Portal Games

A home screen for the PlayStation Portal that puts your games first. Your retro library lives in Google Drive, comes down when you press play, and looks like it belongs on the console.

It runs on a Portal with Android, through [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN) by Andy Nguyen (TheOfficialFloW). This launcher does not unlock the Portal and does not install Android: do that first, with the Q-HEN guide.

> Portal Games began as a fork of [Portal Launcher](https://github.com/kyozxx/Portal-Launcher) by [Kyozx](https://github.com/kyozxx). The home screen has since been rewritten around games. The controller keyboard, the welcome screen's idea and the backgrounds are still Kyozx's work. If you want a general launcher with many languages, use the original.

## What you get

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

The whole app is about 240 KB. It has no ads, no account and no tracking.

## Install

There is no ready-made package here yet, so you build it. You need a JDK (11 or later), the Android build-tools 36.0.0 and the platform `android-35`. There is no Gradle and no library.

```bash
export ANDROID_HOME=/path/to/android-sdk JAVA_HOME=/path/to/jdk
APP_ID=my.own.launcher APP_NAME="Portal Games" ./build.sh
```

Copy `out/portal-home.apk` to the Portal and open it, or give `build.sh` the serial of a connected Portal. Then choose it under **Settings > Apps > Default apps > Home app**. To go back, choose the old one in the same place.

Set `KEYSTORE` and `KEYSTORE_PASS` to sign with a key of your own. Keep that key: an update only installs over a version signed with the same one.

## Your games

1. Install [RetroArch](https://www.retroarch.com), and [PPSSPP](https://www.ppsspp.org) for PSP.
2. In RetroArch, download the core for each console you have games for.
3. Put your own games in these folders, on the Portal or in Google Drive.
4. On the home screen, press **Show my games** and allow access to files.

| Console | Folder | Files | Core |
| :--- | :--- | :--- | :--- |
| Game Boy | `gb` | .gb .zip .7z | Gambatte |
| Game Boy Color | `gbc` | .gbc .gb .zip .7z | Gambatte |
| Game Boy Advance | `gba` | .gba .zip .7z | mGBA |
| Nintendo DS | `nds` | .nds .zip .7z | melonDS DS |
| Nintendo 3DS | `n3ds` | .3ds .cci .cxi .3dsx | Azahar |
| NES | `nes` | .nes .fds .zip .7z | FCEUmm |
| Super Nintendo | `snes` | .sfc .smc .zip .7z | Snes9x |
| Nintendo 64 | `n64` | .z64 .n64 .v64 .zip .7z | Mupen64Plus-Next GLES3 |
| Virtual Boy | `virtualboy` | .vb .zip .7z | Beetle VB |
| Pokémon Mini | `pokemini` | .min .zip .7z | PokeMini |
| PSP | `psp` | .iso .cso .chd .pbp | PPSSPP, no core |

On the Portal the folders go in `ROMs`. No games come with this app, and it does not help you find any.

## Google Drive

1. Make a folder in Google Drive with the folders from the table inside, and put your games there.
2. Share it as **Anyone with the link**, **Viewer**. Keep the link to yourself: whoever has it can see everything in the folder.
3. On the Portal, make a text file `ROMs/drive.txt` with the link in it.

A cloud on a cover means the game is only in Drive. Press it and it downloads, then opens. 500 MB always stay free. Favorites and games you copied over yourself never leave.

The launcher looks for new games when you come back to it, when you open **Games**, and every ten minutes. Press Square to look at once.

**Saves.** A shared link cannot write, so saves need a small script in your own Google account. [docs/drive-saves.gs](docs/drive-saves.gs) explains it in a few steps.

**More room.** Q-HEN can turn an unused part of the Portal's storage into a folder [`Extra`](https://github.com/TheOfficialFloW/Q-HEN#extra-storage-partition-sdcardextra) of about 2.3 GB. Make a folder `ROMs` in it and downloads go there first.

### Extras you can add to the same folder

| Folder | What it does |
| :--- | :--- |
| `art/gba/Name of the game.png` | Your own cover for a game |
| `video/gba/Name of the game.mp4` | A clip that plays behind the page. It is streamed and never kept |
| `ratings/gba.tsv` | Ratings for a console: name, stars out of 5, votes, year and kind, with a tab between them |
| `ratings/hacks.tsv` | Your list of ROM hacks, see below |

**Ratings.** With a free key from [RAWG](https://rawg.io/apidocs), games show critics' scores, stars and a description. Put `rawg=` and the key on a line of its own in `drive.txt`. RAWG knows little about old consoles, so [tools/launchbox-ratings.py](tools/launchbox-ratings.py) makes the lists for `ratings` from the [LaunchBox Games Database](https://gamesdb.launchbox-app.com).

<details>
<summary><b>The list of ROM hacks</b></summary>

One line for each hack in `ratings/hacks.tsv`, with a tab between:

1. its names, with `;` between them
2. its console: `gba`, `gbc` or `nds`
3. who made it
4. the year
5. `Beginner`, `Normal` or `Hard`
6. the number of the pack with its pictures
7. where its cover begins in the pack, and how many bytes it has
8. the same for its scenes, and how many scenes there are
9. a few words about it

A pack is one large file with the pictures one after the other. Name each pack once at the top: `#pack`, its number, and its id in Google Drive. The scenes of a hack are one picture, one scene under the other. A hack you add later is found by its name.

</details>

Covers and scenes come from the free collection of [libretro](https://thumbnails.libretro.com). What has been fetched once stays and is not asked for again. **Refresh artwork** in a game's Options gets it anew.

## Controller light

Open the quick controls and press **Light**.

- **Automatic** takes the color of the game you are on and glides from one to the next.
- **RGB** goes through all colors, as slowly or as fast as you like.
- **One color** has a palette and a slider for any color.

Android lets no app change this light, so it needs your permission once. Here is exactly what happens:

1. Turn on USB or wireless debugging over TCP (`adb tcpip 5555`) in Android.
2. Choose one of the three. The launcher connects to the Portal's own debugging port, and Android asks you whether to allow it.
3. For a moment it uses administrator rights to start one small helper, then gives them back.

The helper listens only to this app and can only set the light. In the same moment the launcher makes the `Extra` storage visible again if a restart hid it. The helper is gone after a restart, and the launcher starts it again. To take the permission back, choose **Revoke USB debugging authorizations** in Android's developer options.

An open debugging port is a risk on a network you do not trust. Without the permission everything else still works.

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
| Device admin | To turn the screen off. Locking is the only right it asks for | When you press it |
| Debugging port | The controller's light | When you choose a light |

It talks to Google Drive (your folder and your script), libretro (covers), and RAWG (a game's name and console, with your key). Your play time and the names in your saves stay on the Portal, unless you set up the saves' script: then a list of what you played is kept next to your saves in Drive.

## Good to know

- Tested on one PlayStation Portal with Q-HEN and Android 15. It needs Android 11 or later.
- RetroArch uses the PS button for its own menu. Turn on **Hold PS for home** and a long press always brings you back.
- Nothing is saved for you inside a game. Save in the game itself before you leave it for good.
- Consoles that have been tried: Game Boy, Game Boy Advance and DS. The others should work the same way.

## How it is built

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
