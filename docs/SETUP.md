# Setting up Portal Games

Steps 1 to 3 give you a working launcher with your games in Google Drive. Everything after that is optional, and you can add it in any order.

1. [Install the launcher](#1-install-the-launcher)
2. [Set up RetroArch](#2-set-up-retroarch)
3. [Connect Google Drive](#3-connect-google-drive)
4. [Keep your saves in Google Drive](#4-keep-your-saves-in-google-drive)
5. [Ratings and descriptions](#5-ratings-and-descriptions)
6. [Your own covers and clips](#6-your-own-covers-and-clips)
7. [Covers for ROM hacks](#7-covers-for-rom-hacks)
8. [Notes and tips on the play time page](#8-notes-and-tips-on-the-play-time-page)
9. [More room for games](#9-more-room-for-games)
10. [Controller light](#10-controller-light)
11. [PS button, keyboard and screen](#11-ps-button-keyboard-and-screen)
12. [If something does not work](#12-if-something-does-not-work)

**Before you start** you need a PlayStation Portal that already runs Android, through [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN). For the steps with a text file, a computer with [adb](https://developer.android.com/tools/releases/platform-tools) is the easiest way. Connect it once like this:

1. On the Portal, open **Settings > About** and press **Build number** seven times. That shows the developer options.
2. Open **Developer options > Wireless debugging**, turn it on, and choose **Pair device with pairing code**.
3. On the computer, run `adb pair <address shown there>` and type the code. Then run `adb connect <address on the page before>`.

## 1. Install the launcher

1. On the Portal, open the [releases page](https://github.com/Flashminat0/Portal-Launcher/releases) and download `Portal-Games.apk`.
2. Open the file and install it. Android may ask you to allow installs from your browser.
3. Go to **Settings > Apps > Default apps > Home app** and choose **Portal Games**.
4. Press **Show my games** on the home screen and allow access to all files. Without it the launcher cannot see games or saves.

To go back, choose the old home app in the same place.

**To update later,** press **Triangle**, then **Updates & about > Check for updates**, and press it again when it offers a new version. The first time, Android opens a page where you turn on **Allow from this source**. The update then installs, and you go back with the Home button. Games, saves and settings stay.

## 2. Set up RetroArch

RetroArch plays everything except PSP. For PSP, install [PPSSPP](https://www.ppsspp.org).

1. Install [RetroArch](https://www.retroarch.com) and open it once, so that it can unpack its files. Allow it to use your files when it asks.
2. Download the cores you need: **Load Core > Download a Core**.

   | Console | Core |
   | :--- | :--- |
   | Game Boy, Game Boy Color | Gambatte |
   | Game Boy Advance | mGBA |
   | Nintendo DS | melonDS DS |
   | Nintendo 3DS | Azahar |
   | NES | FCEUmm |
   | Super Nintendo | Snes9x |
   | Nintendo 64 | Mupen64Plus-Next GLES3 |
   | Virtual Boy | Beetle VB |
   | Pokémon Mini | PokeMini |

3. Change these settings. They make a game feel like it is part of the console.

   | Where | Set to | Why |
   | :--- | :--- | :--- |
   | **Settings > Input > Hotkeys > Menu Toggle (Controller Combo)** | Start + Select | Create and Options together open RetroArch's menu. Do this one first: the next one hides the menu button |
   | **Settings > On-Screen Display > On-Screen Overlay > Display Overlay** | Off | No touch buttons over your games |
   | **Settings > User Interface > Quit on Close Content** | On | Closing a game brings you straight back home |

4. Leave RetroArch with **Main Menu > Quit**. It writes its settings down only when it closes.

For DS games there is one more. Start a DS game, open the menu, and under **Core Options > On-Screen Display & Notifications** turn **Show Screen Layout** off. That removes the "Layout 1/2" text from every DS game.

**Save inside the game before you close it.** Neither RetroArch nor this launcher keeps your place for you.

## 3. Connect Google Drive

Your games stay in a Google Drive folder and come down when you play them.

### Make the folder

1. In Google Drive, make a new folder. Any name will do.
2. Inside it, make a folder for each console you have games for, with exactly these names:

   | Folder | Console | Files |
   | :--- | :--- | :--- |
   | `gb` | Game Boy | .gb .zip .7z |
   | `gbc` | Game Boy Color | .gbc .gb .zip .7z |
   | `gba` | Game Boy Advance | .gba .zip .7z |
   | `nds` | Nintendo DS | .nds .zip .7z |
   | `n3ds` | Nintendo 3DS | .3ds .cci .cxi .3dsx |
   | `nes` | NES | .nes .fds .zip .7z |
   | `snes` | Super Nintendo | .sfc .smc .zip .7z |
   | `n64` | Nintendo 64 | .z64 .n64 .v64 .zip .7z |
   | `virtualboy` | Virtual Boy | .vb .zip .7z |
   | `pokemini` | Pokémon Mini | .min .zip .7z |
   | `psp` | PSP | .iso .cso .chd .pbp |

3. Put your own games in them.

### Share it with a link

1. Right-click the folder from step 1 and choose **Share**.
2. Under **General access**, choose **Anyone with the link**, and leave it on **Viewer**.
3. Press **Copy link**. It looks like `https://drive.google.com/drive/folders/…`.

Keep this link to yourself. Whoever has it can see and download everything in the folder.

### Tell the launcher

1. On your computer, make a plain text file called `drive.txt` with the link on the **first line**:

   ```
   https://drive.google.com/drive/folders/YOUR_FOLDER
   ```

2. Copy it into the folder `ROMs` on the Portal:

   ```bash
   adb shell mkdir -p /sdcard/ROMs
   adb push drive.txt /sdcard/ROMs/drive.txt
   ```

   Any other way to get the file there works too, such as a file manager on the Portal.
3. Go to the home screen and press **Square**. After a few seconds a note says how many games it found.

A small cloud on a cover means the game is only in Google Drive. Press it: it downloads and then opens.

### How it uses the Portal's storage

- 500 MB always stay free. When a new game needs more, the downloaded games you have not played for the longest time are removed from the Portal. They stay in Google Drive, and so do your saves on the Portal.
- Favorites, and games you copied onto the Portal yourself, are never removed.
- New games in the folder show up when you come back to the launcher, when you open **Games**, and every ten minutes. **Square** looks at once.

## 4. Keep your saves in Google Drive

A shared link can only be read, so saving needs a small script of your own. It runs in your Google account, costs nothing, and can only touch a folder called `saves` inside your games folder.

### Make the script

1. Open [script.google.com](https://script.google.com) with the same Google account and press **New project**.
2. Delete what is there and paste all of [drive-saves.gs](drive-saves.gs).
3. Fill in the two values at the top:

   ```js
   const ROMS = 'FOLDER_ID';      // the part of your folder's link after /folders/, up to a ? if there is one
   const SECRET = 'SECRET_WORD';  // a long password you make up, letters and digits only
   ```

4. Press the save button.

### Put it online

1. Press **Deploy > New deployment**.
2. Press the gear next to **Select type** and choose **Web app**.
3. Set **Execute as** to **Me** and **Who has access** to **Anyone**.
4. Press **Deploy**, then **Authorize access**, and choose your account.
5. Google warns that it has not checked this app. That is expected, because the app is yours. Choose **Advanced > Go to … (unsafe)**, then **Allow**.
6. Copy the **Web app** address. It ends in `/exec`.

"Anyone" is needed because the Portal does not sign in to Google. The secret is what keeps others out, so never share the full address.

### Tell the launcher

Add a line to `drive.txt`: the address, then `?k=`, then your secret. The folder's link stays on the first line.

```
https://drive.google.com/drive/folders/YOUR_FOLDER
https://script.google.com/macros/s/YOUR_SCRIPT/exec?k=YOUR_SECRET
```

Copy the file to the Portal again as in step 3.

**To test it,** open the second line in a browser with `&do=list` at its end. The page should say `ok`. If it says `wrong secret`, the word after `?k=` is not the one in the script.

### What happens with your saves

- They go up after you play, and come down when the ones in Google Drive are newer.
- If a save changed in both places, the newer one wins. The other is kept: in your Google Drive bin for 30 days, or put away on the Portal.
- It covers RetroArch, 3DS and PSP saves of up to 20 MB each. RetroArch's save states are not included.

If you change the script later, use **Deploy > Manage deployments > Edit > New version**. The address then stays the same.

## 5. Ratings and descriptions

There are two sources, and they work well together.

**RAWG** gives critics' scores, stars, the kind of game and a description.

1. Make a free account at [rawg.io](https://rawg.io/apidocs) and get an API key.
2. Add it to `drive.txt` on a line of its own, and copy the file to the Portal again:

   ```
   rawg=YOUR_KEY
   ```

**LaunchBox** knows the old consoles much better. You make its lists once, on a computer with Python 3.

1. Download [Metadata.zip](https://gamesdb.launchbox-app.com/Metadata.zip) from the LaunchBox Games Database.
2. Run [launchbox-ratings.py](../tools/launchbox-ratings.py):

   ```bash
   python3 launchbox-ratings.py Metadata.zip ratings
   ```

3. Put the folder `ratings` it makes into your Google Drive folder, next to `gba` and the others.

You can also write such a list yourself. It is a text file such as `ratings/gba.tsv`, with one game on each line and a tab between the parts: name, stars out of 5, number of votes, year, kind.

## 6. Your own covers and clips

Covers and scenes come from the free [libretro](https://thumbnails.libretro.com) collection by themselves. For anything it does not have, or to use your own, add these folders to your Google Drive folder. Each file has the same name as its game.

| File | What it does |
| :--- | :--- |
| `art/gba/Name of the game.png` | Its cover. JPG works too |
| `video/gba/Name of the game.mp4` | A clip that plays behind the page. It is streamed and never kept on the Portal |

A picture next to a game in its own folder works as well. To use a picture that is on the Portal, press **Options** on a game and then **Choose a picture**.

What has been fetched once stays and is not asked for again. **Refresh artwork** in a game's Options gets everything for that game anew.

## 7. Covers for ROM hacks

No collection knows ROM hacks, so you can keep your own list. For one or two hacks, a cover in `art` is easier. The list is worth it for many: a hack you add later is then found by its name and filled in by itself.

The list is `ratings/hacks.tsv` in your Google Drive folder. The pictures lie together in one or more large files, called packs, anywhere in the same shared folder. A pack is simply the pictures one after the other, with nothing between them.

First, one line for each pack, with a tab between the parts:

```
#pack	1	GOOGLE_DRIVE_ID_OF_THE_PACK
```

Then one line for each hack, with these twelve parts and a tab between them:

| | Part | Example |
| :--- | :--- | :--- |
| 1 | Its names, with `;` between them | `Pokemon Example;Pokemon Example Version` |
| 2 | Its console: `gb`, `gbc`, `gba` or `nds` | `gba` |
| 3 | Who made it | `A Maker` |
| 4 | Year | `2024` |
| 5 | `Beginner`, `Normal` or `Hard` | `Normal` |
| 6 | Number of its pack | `1` |
| 7 | Where its cover begins in the pack, in bytes | `0` |
| 8 | How many bytes the cover has | `92615` |
| 9 | Where its scenes begin | `92615` |
| 10 | How many bytes the scenes have | `37224` |
| 11 | How many scenes there are | `6` |
| 12 | A few words about it | `A new story in a new region.` |

The scenes of a hack are one single picture, with the scenes one under the other and all of the same height.

## 8. Notes and tips on the play time page

Open **Your week** on For you to see how long you played each game and what its save says. This works by itself.

The page can also show a few words for you and a tip for each game, written by you or someone you like. It needs the script from step 4. On a computer with Python 3, put a copy of your `drive.txt` next to [play-notes.py](../tools/play-notes.py), then:

```bash
python3 play-notes.py sheet
```

That prints what you played, with a key for each game. Write a file `notes.json` with those keys:

```json
{"by": "Your name", "hello": "Good start this week.", "games": {"KEY_FROM_THE_SHEET": "Save before the second boss."}}
```

Then send it:

```bash
python3 play-notes.py send notes.json
```

The words can have up to 260 letters and each tip up to 330.

## 9. More room for games

The Portal has a part of its storage that nothing uses. Q-HEN can turn it into a folder `Extra` of about 2.3 GB: follow [its guide](https://github.com/TheOfficialFloW/Q-HEN#extra-storage-partition-sdcardextra).

Then make a folder `ROMs` inside `Extra`. The launcher looks for games there too, and puts downloads there first. Saves stay where they were.

After a restart of the Portal, apps sometimes cannot see `Extra`. The launcher repairs that by itself once you have done step 10.

## 10. Controller light

Press **Triangle** for the quick controls, then **Light**.

| Choice | What it does |
| :--- | :--- |
| Automatic | Takes the color of the game you are on, and glides from one to the next |
| RGB | Goes through all colors, as slowly or as fast as you like |
| One color | A palette, and a slider for any other color |

Android lets no app change this light, so it needs your permission once:

1. With the Portal connected to adb, run these on your computer. They open a debugging port that is still there after a restart.

   ```bash
   adb root
   adb connect <the Portal's address>
   adb shell setprop persist.adb.tcp.port 5555
   ```

   The second line is there because `adb root` ends the connection. Over a cable you can leave it out.

2. Restart the Portal.
3. Open **Light** again and choose one of the three. Android asks whether to allow debugging. Tick **Always allow** and accept.

This step is new and has been tried on one Portal only, so it may not work on yours.

What happens then: the launcher connects to the Portal's own debugging port and uses administrator rights for a moment to start one small helper. The helper can only set the light. It is gone after a restart, and the launcher starts it again.

An open debugging port is a risk on a network you do not trust, although a computer still needs your OK on the Portal before it can connect. To undo all of it, run the same commands with `0` in place of `5555`, restart, and choose **Revoke USB debugging authorizations** in the developer options. Everything else works without it.

## 11. PS button, keyboard and screen

Each of these is in the quick controls (**Triangle**), and Android asks you once.

- **Hold PS for home.** RetroArch uses the PS button for its own menu. Turn this on and a long press brings you home from any game. Only the PS button is looked at, and nothing on the screen is read.
- **Controller keyboard.** Turn on **Portal Keyboard** in Android's list, go back, and choose it. Press **Options** on the keyboard for its width, size, sounds and vibration.
- **Brightness.** Press it once and allow the launcher to change system settings.
- **Turn screen off.** Android calls this a device admin app. Locking the screen is the only right it asks for. Turn it off again in Android's settings before you uninstall the launcher.

## 12. If something does not work

| What you see | What to do |
| :--- | :--- |
| No games at all | Press **Show my games** and allow access to all files. Check that the folders have exactly the names from step 3 |
| "Could not reach it, check the Wi-Fi" | Open your folder's link in a private browser window. If Google asks you to sign in, the folder is not shared with **Anyone with the link** |
| "No longer in Google Drive, or not shared" | The game was moved or deleted there, or sharing was turned off |
| "Google allows no more downloads of it today" | Google limits how often a shared file can be fetched. Try again tomorrow |
| "Not enough space" | Remove a favorite or something else from the Portal, or add the room from step 9 |
| "Saves not synced" | Do the test from step 4. After a change to the script, deploy a **new version** |
| "Anyone" is missing when you deploy the script | Some work and school accounts do not allow it. Use a personal Google account |
| A game opens RetroArch but does not start | Its core is missing. Download it as in step 2 |
| A game has no cover or the wrong one | Name the file like the official release, or press **Options > Choose a picture** |
| The touch buttons or other settings come back | RetroArch keeps its settings only when it closes properly. Change them, then choose **Main Menu > Quit** |
| The light does not change after a restart | Check that the debugging port from step 10 is still on, then open **Light** and choose once more |
