<div align="center">

# Sonic Unleashed (Java Edition) for Android and PC

### Gameloft's 2009 Java phone game, running from its own code on modern Android and Windows PCs.
> **AI-assisted development:** this port was made with heavy AI assistance. See [AI disclosure](#ai-disclosure).

<a href="https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/latest"><img src="https://img.shields.io/github/v/release/AI-Decomps-or-Ports/Java-Unleashed-Port?style=for-the-badge&color=F8EA04&label=version" alt="Latest version"></a>
<a href="https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases"><img src="https://img.shields.io/github/downloads/AI-Decomps-or-Ports/Java-Unleashed-Port/total?style=for-the-badge&color=03A1FB" alt="Downloads"></a>
<a href="https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/stargazers"><img src="https://img.shields.io/github/stars/AI-Decomps-or-Ports/Java-Unleashed-Port?style=for-the-badge&logo=github&label=Give%20it%20a%20star&color=1878D8" alt="Give it a star"></a>
<a href="https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/issues/new/choose"><img src="https://img.shields.io/github/issues/AI-Decomps-or-Ports/Java-Unleashed-Port?style=for-the-badge&logo=github&label=Report%20an%20issue&color=FF7A1A" alt="Report an issue"></a>
<a href="https://ai-decomps-or-ports.github.io/Java-Unleashed-Port/"><img src="https://img.shields.io/badge/Website-open-301088?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website"></a>
<a href="https://discord.gg/H9gEXphVtw"><img src="https://img.shields.io/badge/Discord-join%20the%20server-5865F2?style=for-the-badge" alt="Join the Discord server"></a>

**[Download](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/latest)** ·
**[Website](https://ai-decomps-or-ports.github.io/Java-Unleashed-Port/)** ·
**[Discord](https://discord.gg/H9gEXphVtw)** ·
**[Features](#features)** ·
**[Install](#install)** ·
**[Options](#options)** ·
**[Build](#building-from-source)**

<img src="https://ai-decomps-or-ports.github.io/Java-Unleashed-Port/img/home.png" alt="The port's launcher, main menu" width="720">

</div>

---

> **🚧 Work in progress.** The port has been played on real devices (see
> [Verified and works](#verified-and-works)), but it is still young: expect bugs, and please
> [report them](#contributing-and-bug-reports).
>
> **No game files are included.** You need your own copy of the original game.

An unofficial Android and Windows PC port, with a desktop test runner, of **Sonic Unleashed for J2ME mobile
phones** (Gameloft, 2009, version 1.2.9): the 2D version of Sonic Unleashed. It runs the game's
own code, rebuilt by the public decompilation
**[Java-Unleashed-Decomp](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp)**, on a
reimplementation of the phone APIs the game used, and loads the graphics, music and levels from
**your own** game file.

The port runs on **Android** and on **Windows PCs** (a portable zip, from 0.3.0). macOS and Linux
are still to come. The desktop test runner in this repository is a developer tool, not the PC
version.

**This port was made with heavy AI assistance.** See [AI disclosure](#ai-disclosure).

## Status

| | Part | Status |
| --- | --- | --- |
| ✅ | Game code | The decomp's verified code, changed only where a port must (every change listed in [docs/GAME-CHANGES.md](docs/GAME-CHANGES.md)) |
| ✅ | Desktop test runner | Runs the game with no phone, headless and with scripted keys, so its frames can be compared with the original's in the FreeJ2ME emulator |
| ✅ | Automated tests | Unit and launcher screenshot tests on every push; frame-hash regression runs (need your game file) locally |
| ✅ | Real devices | Played on a Samsung phone, the Retroid Pocket Duo, a vivo V25 and the ROG Xbox Ally X (see [Verified and works](#verified-and-works)) |
| 🧪 | Advance gameplay | Experimental, off by default (see [Options](#options)) |
| ✅ | Releases | Android and Windows: [0.3.5](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/latest) on the Releases page |
| ✅ | PC version | Windows: `UnleashedJava-PC-Windows-x64-<number>.zip` (from 0.3.0); macOS and Linux still to come (see [docs/PC.md](docs/PC.md)) |
| ✅ | Stage editor | On phone and PC, from the launcher's ▲ EDITOR tab (see [docs/EDITOR.md](docs/EDITOR.md)) |

What's next: [docs/ROADMAP.md](docs/ROADMAP.md).

## Verified and works

Played on real hardware:

| Device | Played by | Version | Result |
| --- | --- | --- | --- |
| Samsung Android phone | the project owner | 0.2.3 | Works |
| Retroid Pocket Duo | the project owner | 0.2.3 | Works |
| vivo V25 | a player | 0.2.4 | Works, widescreen; reported the boss arenas' invisible walls in widescreen, fixed in 0.2.5 |
| ROG Xbox Ally X (Windows handheld) | the project owner | 0.3.0 (PC) | Works |

Checked in the owner's runs: the game starts from your own game file and plays; the touch controls
(numbered buttons, the Werehog's 1 and 3, OK by the thumb); MOBILE art; the MOBILE HUD in
Advance gameplay. Other phones, Android versions and settings have not been
checked one by one yet; if something doesn't work on yours, please report it.

## Features

- **Touch and controller.** On-screen controls (classic or round style, movable, adjustable
  opacity and vibration) that, by default, show only when no controller or keyboard is
  connected; gamepad and D-pad support. On a controller A boosts and B, X and Y jump. In Werehog
  stages two more touch buttons appear for his jumps to the left and right.
- **Button prompts.** The game's texts were written for a phone's keypad ("PRESS 5", the HELP pages,
  the loading tips, the stages' arrow signs). By default they show the key, button or touch button
  you are using instead (keyboard keys, controller buttons in Xbox or PlayStation style, the touch
  buttons' pictures), following the last thing you pressed and your own bindings. BUTTON PROMPTS:
  ORIGINAL brings back the phone's numbers.
- **Widescreen.** Turn it on in OPTIONS to widen the game's 176x220 view to fill your screen (up
  to 528 wide), with the HUD and menus placed for it. Off by default (the original 176 wide).
- **60 fps** (or 120 fps), with smooth in-between frames. The original frame rate is still an
  option.
- **Sharp pixels.** No blur by default. PIXELS: FILL (the default: fills the screen, so pixel
  sizes can vary slightly) or WHOLE (every pixel the same size, black borders), on Android and PC.
  Smooth and soft scaling are options too (the MOBILE art always stays sharp).
- **A launcher styled after the game's own menus**, which plays the game's title music (from your
  game file) and its own menu sounds, and works with touch or a controller. Its main menu has a pixel-art
  coast that follows the time of day.
- **PC version (Windows).** The same launcher in a desktop style, keyboard and mouse first, with
  controller support, key rebinding and a resizable window (windowed, borderless or fullscreen).
  A portable zip with its own Java runtime; needs your own game file too. See
  [docs/PC.md](docs/PC.md).
- **MENUS: ORIGINAL / NEW.** With NEW, the game's own OPTIONS and pause menus hold the port's
  settings (volume, HUD, VERSION, widescreen, touch layout and more), with QUICK OPTIONS in the pause
  menu. ORIGINAL (the default) keeps the original menus.
- **MENU BACKGROUND and MENU EFFECTS** (OPTIONS > MENUS; off by default). Behind the game's menus: the
  original art (default), our own pixel-art NIGHT CITY or DAY & NIGHT (sunset and night city, with a
  straight or diagonal seam), or a STAGE: a stage's own background from your game file, slowly scrolling,
  by day, by night or split. With the original art on a wide screen, MENU EFFECTS fill the sides: darkened
  art, a pixel pattern, or pixel mosaics.
- **VERSION: CLASSIC or MOBILE** (called ART before 0.3.0). Play with the 176x220 game's art (v1.2.9), or switch to the
  bigger, more detailed art of the 240x320 build (v1.2.5), taken from **your own** 240x320 game
  file. Only the pictures change; the game itself stays version 1.2.9. A HUD setting picks the
  240x320 build's own HUD or the original bars, with either art.
- **Classic / Advance gameplay switch.** *Classic* is the original game. *Advance* (experimental)
  replays the day stages on a Sonic Advance-style physics engine: momentum, slopes, loops,
  rolling and spin dash. See [docs/ADVANCE.md](docs/ADVANCE.md).
- **Mazuri act 1 and Chun-Nan act 3**, optional (OPTIONS > VERSION, 240x320 STAGES; PC:
  SETTINGS > VERSION): the two day stages only the 240x320
  build has, played from **your own** 240x320 game file with that build's rules and its speed
  effect; they need VERSION: MOBILE. See [docs/STAGES125.md](docs/STAGES125.md).
- **EXTRAS**, all off by default: skip the night (Werehog) stages, open every stage, sound
  effects (the port's own synthesized ones), music and effects volume, a sound test, a boost aura,
  quick restart, and Time Attack best time and ghost run. See
  [docs/EXTRAS.md](docs/EXTRAS.md).
- **Dual-screen handhelds:** a second screen (such as a bottom screen) can show the stage map,
  time, rings and lives.
- Your saves and the game's own records are kept, as in the original.

Everything the port changes in the game's code, and why, is listed in
**[docs/GAME-CHANGES.md](docs/GAME-CHANGES.md)**. With every option off and Classic gameplay,
the game plays as the original, apart from one level fix: in Chun-Nan act 1 a hidden floor under
the bridge to the dragon loop now leads up the ramp instead of into a dead end (see
[docs/GAME-CHANGES.md](docs/GAME-CHANGES.md#level-fixes-always-on-the-only-change-to-the-original-levels)). See [CHANGELOG.md](CHANGELOG.md).

## Requirements

- An Android phone or handheld running **Android 7.0 (API 24) or newer** (ARM or x86), or a 64-bit Windows 10 / 11 PC.
- **Your own legally obtained copy of the game**, this exact file:

  | | |
  | --- | --- |
  | Game | Sonic Unleashed 1.2.9 (English), Gameloft |
  | Screen | 176x220 |
  | File | the game's `.jar` |
  | SHA-1 | `0e42b102ca01b7796f9c4185e11b29e49d17d0cd` |

  The launcher checks the file and tells you if it's a different version.
- Optional, for the **MOBILE** art and the extra stages Mazuri 1 and Chun-Nan 3: your own copy
  of the **240x320** build (v1.2.5, `.jar`).
- For the PC version: a 64-bit (x64) Windows PC; Java comes inside the zip (see [docs/PC.md](docs/PC.md)).

We can't tell you where to get the game and won't link to downloads. Please use a copy you own.

## Install

1. Download the APK from the
   [latest release](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/latest)
   (`SonicUnleashed-<number>.apk`).
2. Open it on your device. Android may ask you to allow installing apps from your browser or file
   manager.
3. Start **Sonic Unleashed**. The launcher asks for your game file: tap **CHOOSE FILE** and pick
   your `.jar`.
4. If it's the right version, tap **INSTALL**. The game's data is unpacked once, in a few
   seconds (about 2 MB), into the app's private storage. Your `.jar` itself is not changed or
   copied anywhere else.
5. Tap **PLAY**.

To remove the unpacked game data, use **FORGET MY GAME DATA** on the launcher's main menu. Your
saves are kept.

### PC (Windows)

1. Download `UnleashedJava-PC-Windows-x64-<number>.zip` from the
   [latest release](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/latest)
   and unzip it anywhere.
2. Run `UnleashedJava.exe` (Java is included; nothing to install). The download is not
   code-signed, so Windows SmartScreen may ask the first time: **More info**, then **Run anyway**.
   Each release lists the zip's SHA-256 to compare.
3. Choose **CHOOSE FILE**, pick your game's `.jar`, then **INSTALL** and **PLAY**.

More in `README-PC.txt` inside the zip and in [docs/PC.md](docs/PC.md).

## Options

On the launcher's **OPTIONS** screen, in the tabs DISPLAY, SOUND, CONTROLS, CONTROLLER, TOUCH, GAME, MENUS
and VERSION (tap a tab, or L1 / R1 on a controller; the PC's SETTINGS has the same tabs with KEYBOARD
instead of TOUCH, and FILES at the end):

| Option | Choices |
| --- | --- |
| Scaling | Sharp pixels (default), Smooth, Soft (the MOBILE art and HUD always stay sharp) |
| Pixels | Fill (default: fills the screen), Whole (sharpest: every pixel the same size, black borders; with sharp pixels) |
| Widescreen | Off (default, the original 176 wide), On |
| Frame rate | 60 fps (default), 120 fps, Original |
| Button prompts | YOUR CONTROLS (default: texts name your keys, buttons and touch buttons), ORIGINAL (the phone's key numbers) |
| Button style | AUTO (default: from the controller you use), XBOX, PLAYSTATION |
| Keyboard (PC: KEYBOARD) | What each key does, shown as key caps; choose an action and press a key |
| Controller (CONTROLLER) | What each button does, on a picture of a controller; choose an action and press a button |
| Touch controls (TOUCH) | Show (Auto, Always, Never), Style (Classic, Round), Opacity, Vibrate; a DAY and a WEREHOG layout, each with a preview, Edit and Reset |
| Gameplay | Classic (default), Advance (experimental) |
| Faster spin dash | Off (default), On |
| Ring loss | One ring (default, as the 176x220 game), Scatter (every ring flies out, as the 240x320 game) |
| Drown warning | Off (default), On (a 5..0 countdown above Sonic in the last seconds of air) |
| Menus | ORIGINAL (default), NEW (the port's settings in the game's own menus) |
| Menu background | ORIGINAL (default, the game's menu art), NIGHT CITY, DAY & NIGHT, STAGE (our own pixel art, or a stage's background from your game file) |
| Menu stage | CYCLE (default: a new stage each time the game starts), CHUN-NAN, APOTOS, SPAGONIA, MAZURI (with Version MOBILE and your 240x320 file); STAGE only |
| Style | DAY (default), NIGHT (recoloured), SPLIT (day on the left, night on the right); STAGE only |
| Split line | DIAGONAL (default), STRAIGHT; DAY & NIGHT and a SPLIT stage |
| Menu effects | OFF (default), DARKENED ART, PIXEL PATTERN, PIXEL MOSAIC, BLUE MOSAIC: the sides of the original menu art (widescreen, Menu background ORIGINAL) |
| Version | CLASSIC (default, the 176x220 v1.2.9 look), MOBILE (the 240x320 v1.2.5 look; needs your 240x320 file) |
| HUD | CLASSIC, MOBILE (needs your 240x320 file; follows Version until you choose) |
| 240x320 stages | Mazuri, Chun-Nan 3: Off (default), On. VERSION MOBILE only (and your 240x320 file): with CLASSIC they show NEEDS MOBILE, and pressing one offers to switch |
| Background scroll | ORIGINAL (default: the 240x320 backgrounds stay still up and down, as in the 240x320 game), PARALLAX (they also move up and down with the camera); Mazuri, Chun-Nan 3 and every stage with Version MOBILE (needs your 240x320 file) |

SOUND holds music volume, MUSIC SOUND, LAUNCHER SOUND (the launcher's music and menu sounds) and MENU
MUSIC, and the extra sound effects and their volume. **MUSIC SOUND** picks the synthesizer that plays the game's MIDI music: PHONE (the
default: Android's own, Sonivox EAS, closest to the phones of 2009) or PC (Gervill, the PC version's
sound). On the PC the same choice is SETTINGS > SOUND > MUSIC SOUND, where PHONE plays the music with
Sonivox EAS's instruments.
The **EXTRAS** screen holds the optional additions listed under [Features](#features), in the tabs
STAGES, PLAY and SOUND TEST.
The **CONTROLS** screen shows each action with your own buttons (on the PC it opens the KEYBOARD or
CONTROLLER tab). The touch buttons have two layouts, one for the day stages and
one for the Werehog's, and the game switches between them by itself; see [docs/KEYS.md](docs/KEYS.md).

## FAQ

**Why do some pixels look uneven?** By default the picture fills the screen, which is rarely a
whole number of times the game's size, so some pixel rows come out one screen pixel bigger than
others. Set PIXELS to WHOLE (OPTIONS > DISPLAY on Android, SETTINGS > DISPLAY on PC) for perfectly
even pixels, with black borders around the picture.

**Where's Mazuri?** It isn't in the version of the game this port runs. The 176x220 build
(v1.2.9) has 8 stages: Chun-Nan 1 and 2 (night), Apotos 1 and 2, the Apotos boss, Spagonia 1
and 2 (night), and the final boss. Mazuri 1 and 2 (night), and a third Chun-Nan act, are only in
the 240x320 build (v1.2.5). The 176x220 game still lists "LV 9 - Mazuri" in its text, a leftover
from the bigger build, but has no Mazuri stage data. From 0.3.0, Mazuri act 1 and Chun-Nan act 3
can be played as optional extras: add your own 240x320 file, choose VERSION: MOBILE, and turn on
MAZURI or CHUN-NAN 3 next to it (OPTIONS > VERSION, 240x320 STAGES; PC: SETTINGS > VERSION) (see [docs/STAGES125.md](docs/STAGES125.md)). Mazuri 2 is a
night stage, which the port doesn't add. They are in CONTINUE's stage selection (Mazuri as ZONE4, Chun-Nan
act 3 as ZONE1's ACT 3) and in the story, not in TIME ATTACK. If you switch VERSION in the game's own options,
start the game again for them to appear.

## Building from source

You need:

- **JDK 17 or newer** (CI uses 21).
- **Gradle 8** (CI uses 8.14.3). The repository has no Gradle wrapper.
- The **Android SDK** with platform 35. Point to it with `ANDROID_HOME` or a `local.properties`
  file (`sdk.dir=/path/to/sdk`; ignored by git).

```sh
gradle :app:assembleDebug          # the APK: app/build/outputs/apk/debug/app-debug.apk
gradle :app:testDebugUnitTest      # the app's unit and screenshot tests
gradle :shim:test :game:test :advance:test :desktop:test
```

No game file is needed to build. Tests that need one (stage loading, the frame-hash regression)
skip themselves unless you point to your own copy with `UNLEASHED_GAME_JAR=/path/to/game.jar` (or put
it at `game-files/game.jar`, which git ignores).

**Signing:** no key is included. Without one, debug builds use Android's debug key. To sign every
build with your own fixed key (so updates install over each other), see
[app/signing/README.md](app/signing/README.md).

**Desktop runner** (for testing without a phone):

```sh
gradle :desktop:installDist
desktop/build/install/desktop/bin/desktop --jar /path/to/your/game.jar --window
```

**Code:** `game/` is the decomp's code with the port's changes, all listed in
[docs/GAME-CHANGES.md](docs/GAME-CHANGES.md). It uses the decomp's names for the numbered slots of the game's
state arrays (`params[Player.P_AIR_LEFT]`, not `params[20]`; see
[Naming array slots](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp/blob/main/CONTRIBUTING.md#naming-array-slots));
`gradle :game:test --tests SlotLintTest` checks them.

How the port fits together: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The phone APIs:
[docs/SHIM.md](docs/SHIM.md). Keys: [docs/KEYS.md](docs/KEYS.md).

## AI disclosure

**This port was made with heavy AI assistance.** Please read this before using, sharing or
contributing to it.

### Why AI was used

No port of this game existed, so this one was built with AI tools. The
[decompilation](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp) it runs on is
public too, so anyone can port the game themselves.

### What the AI did

- Claude (Anthropic) wrote most of the code: the phone API layer, the Android app and launcher,
  touch and controller input, widescreen, the frame rate work, the extras, the Advance engine and
  the tests.
- ChatGPT (OpenAI) helped with reviews and some documentation.

Commits containing AI-made changes end with an `AI-assisted:` line naming the model.

### How the game code is checked

The port's game code comes from the decompilation, which checks every method against the
original game: 447 of 451 match, and the 4 that don't are listed with the reason. The numbered
slots Gameloft used for the game's state (for example `params[20]`, the player's air) have names
in the decompilation (`params[P_AIR_LEFT]`), and a check proves the names leave the compiled code
unchanged. Answers to common questions about AI-made decompilations (matching, faked matches,
where names come from, magic numbers, openness) are in the decompilation's
[README](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp#common-questions-about-ai-made-decompilations).
Every place the port changes the game code is listed in [docs/GAME-CHANGES.md](docs/GAME-CHANGES.md),
and the original game's behaviour is guarded by regression tests that replay fixed inputs and
compare the result.
How every change is tested and approved before a release, and why updates can come out quickly,
is explained in [docs/HOW-TESTING-WORKS.md](docs/HOW-TESTING-WORKS.md).

### Showing this port in a video or stream?

You're welcome to. **Please mention that it was made with AI**, and link back to this page and to
the decompilation. Please don't share or show where to get the game file.

### Where AI-made projects live

AI-made work is published under the **AI-Decomps-or-Ports** organization.

## Credits

- **Gameloft**: original developer of Sonic Unleashed for mobile phones.
- **SEGA**: owner of Sonic the Hedgehog and Sonic Unleashed.
- **[Java-Unleashed-Decomp](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp)**: the
  decompilation this port is built on.
- **Silkscreen** font by Jason Kottke, SIL Open Font License 1.1
  ([app/src/main/assets/licenses/OFL-Silkscreen.txt](app/src/main/assets/licenses/OFL-Silkscreen.txt)).
- **Sonivox EAS** (Sonic Network, Inc.; in Android, AOSP `platform/external/sonivox`): its instruments,
  converted to a SoundFont, are the PC version's MUSIC SOUND: PHONE (Apache License 2.0,
  [third_party/sonivox-eas](third_party/sonivox-eas)).
- **Gervill** (Karl Helgason; Java's MIDI synthesizer, OpenJDK): the Android app's MUSIC SOUND: PC
  (GPL 2.0 with the Classpath exception, [gervill](gervill)).
- **LZMA**, the compression algorithm by Igor Pavlov: the port's own decoder, written from the
  published algorithm, reads the 240x320 build's files.
- Behaviour references only, no code copied: the **Sonic Advance 2 decompilation** (SAT-R/sa2)
  and the **Sonic Physics Guide** (Sonic Retro), for the Advance engine.
- Built and tested with **Gradle**, the **Android Gradle Plugin** and **Android SDK**, **JUnit 4**
  and **Robolectric**. The **FreeJ2ME** emulator was used to compare the port with the original.

## License

- The port's own code (`shim/`, `app/`, `advance/`, `desktop/`, `launcher/`, `pc/` and the build
  files) is MIT-licensed: see [LICENSE](LICENSE).
- The documentation (`README.md`, `CONTRIBUTING.md`, `SECURITY.md` and `docs/`) is licensed
  CC BY 4.0: see [LICENSE-docs](LICENSE-docs).
- **No license is claimed over the game code in `game/`**, the decomp's reconstruction of
  Gameloft's code, changed only as listed in docs/GAME-CHANGES.md.
- **These licenses cover only this project's own work, not the game.** Sonic Unleashed, its code,
  graphics, music, levels and text belong to their owners and are not included here.
- The Silkscreen font keeps its own license (SIL OFL 1.1).
- MUSIC SOUND's synthesizers keep theirs: `gervill/` (Gervill from OpenJDK, Android's PC sound) is
  GNU GPL version 2 with the Classpath exception ([gervill/LICENSE](gervill/LICENSE)), and
  `third_party/sonivox-eas/` (the Sonivox EAS instruments, the PC's PHONE sound) is Apache License
  2.0 ([NOTICE](third_party/sonivox-eas/NOTICE)). Neither holds any game data.

## Disclaimer

This is an unofficial fan project. It is **not affiliated with, endorsed by or connected to SEGA
or Gameloft**. Sonic the Hedgehog and Sonic Unleashed are trademarks and copyrights of SEGA; the
mobile game is by Gameloft. No game files, graphics, sounds or other game data are included in
this repository or in the app; you need your own legally obtained copy. This project is free and
is not for sale, and never will be.

## For copyright holders

If you hold rights to Sonic Unleashed or anything here and have a concern, please
[open an issue](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/issues) or contact the
organization's owners through GitHub.

## Contributing and bug reports

- Found a bug? [Report it](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/issues/new/choose)
  with the bug report form. **Never attach game files.**
- Want to help? Read [CONTRIBUTING.md](CONTRIBUTING.md).
- Security problem? See [SECURITY.md](SECURITY.md).
