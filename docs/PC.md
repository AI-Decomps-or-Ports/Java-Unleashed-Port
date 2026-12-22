# The PC version: plan

The PC release of the port: Windows, macOS and Linux, **one system at a time, Windows first**. Like
the Android app it runs the game's own code (the decompilation) on the shim, and loads the
graphics, music and levels from **the player's own game file** at runtime. Nothing from the game is
in the repository, the download or any CI artifact.

Status: **Windows, from 0.3.0** (phase 3): one launcher for Android and PC, the PC one in a desktop
style of its own (side menu, settings in tabs, key and button binding, news); the Windows zip is built
by hand on GitHub Actions. macOS and Linux are still to come.

## Rules the PC version keeps

- No game files anywhere: not in git, not in builds or CI artifacts (no jar contents, graphics,
  sounds, extracted data, screenshots or clips). The app asks for the player's copy, checks it
  (SHA-1, as on Android) and unpacks its data into the per-user data folder.
- No blur unless the player asks for it: the launcher is scaled with nearest neighbour only, and so
  is the game by default (SCALING: SHARP PIXELS). SMOOTH and SOFT (SETTINGS > DISPLAY > SCALING, as
  on Android) are the player's choice, off by default, and never apply to the MOBILE art or HUD
  (always sharp). The launcher's pixel font is made for a picture 270 pixels
  high, scaled by the largest whole number that fits the window's height; a window between two sizes
  (a maximized window 1009 high: 3x is 810) gets more launcher rows instead of bars: the sky fills
  the whole window, the header sits at its top edge and the bottom bar at its bottom edge, and the
  screens stay in the middle (`PcLauncher.layout`, `Ui.top`). It is as wide as the window too, so
  the whole launcher is always inside the window, with no bars. SETTINGS' KEYBOARD and CONTROLLER
  tabs draw the port's own button art in the launcher picture, one art pixel to one launcher pixel
  (whole screen pixels at every size); a row that doesn't fit ends in "+N".
- The game stays the vanilla game, with the same options as Android (all off by default, Classic
  gameplay by default). The Classic regression test (`gradle :desktop:test`) is unchanged.
- Icons are original pixel art (the window icon is the launcher's night sky and light, drawn in
  code); no SEGA characters are drawn or traced.
- Every new dependency's licence is checked (see [Dependencies](#dependencies)).

## Shape of the app

One program, two processes, the same way Android runs the game screen in a process of its own:

```
UnleashedJava(.exe)             the launcher window (shared launcher screens, Java2D)
  └─ UnleashedJava --play       the game window (one game per process: the game keeps
                                its state in static fields and starts once)
```

PLAY starts the same program again with `--play` and hides the launcher; when the game ends (its own
QUIT, or closing the window) the process ends and the launcher comes back. A crash in the game
leaves the launcher running: it shows "THE GAME STOPPED" and where the log is. In a packaged app the
program finds itself through jpackage's `jpackage.app-path` property; run from source it starts
`java -cp <its class path>`. `--play` is internal; there are no other command-line options (the
developer test runner with its flags stays the separate `desktop` module).

Modules:

| Module | What it is |
| --- | --- |
| `launcher` (new) | The launcher's screens and logic, plain Java 8 with no Android or AWT classes: `Launcher` (the screens), `Ui` (the immediate-mode widgets), `Gfx` (what it draws with), `Prefs` (settings files), `Platform` (file picker, PLAY, sound), `PrefKeys` (the settings' names and defaults, the same as Android's), `GameFile`, `Texts`, `SoundPack`. |
| `pc` (new) | The PC app: `PcMain` (entry), `PcLauncher` (window, mouse/keys/controller, file dialogs, starts the game), `Java2dGfx`, `PcPrefs` (properties files), `PcPaths` (per-user folders), `PcGame` + `GameWindow` + `PcHost` (the game process), `MidiPlayer`/`PcAudio`/`PcSfx`/`PcMusic` (sound), `PcKeyMap`/`HeldKeys`/`Gamepads` (input), `HdJar` (MOBILE art), `PixelFit`. Java 17. |

## (a) The launcher, shared with Android

The PC launcher looks and works like the Android launcher: the same night sky with the column of
light, azure bars, pale panels, yellow selection frame, Silkscreen lettering, and the same screens:
first-run AI notice, SET UP (CHOOSE FILE and the game-file check, INSTALL, unpacking progress), MAIN
MENU (PLAY, OPTIONS, EXTRAS, CONTROLS, CREDITS, REPORT BUG; ADD / FORGET MY 240x320 JAR, FORGET MY
GAME DATA), OPTIONS (Android: the tabs DISPLAY, SOUND, CONTROLS, CONTROLLER, TOUCH, GAME, MENUS, VERSION; the
PC: SETTINGS, the same tabs with KEYBOARD instead of TOUCH, and FILES), EXTRAS (the tabs STAGES, PLAY, SOUND TEST),
CONTROLS, CREDITS (with the AI note and AI INFO),
and UPDATES.

**How the code is shared.** The Android launcher used to draw straight onto an Android `Canvas`. The
shared version separates the drawing from `android.view`:

- `Gfx`: the few primitives the launcher uses (filled rectangles and polygons, text in the two fonts
  with letter spacing, clipping, and round-capped lines/circles/arcs for the icons), always without
  anti-aliasing. Android implements it with `Canvas` + `Paint`, the PC with `Graphics2D`.
- `Ui`: the same immediate-mode widgets, focus movement and text wrapping, taking pointer events
  (touch or mouse; a mouse also highlights what it is over) and navigation keys (`NAV_UP` ... `NAV_BACK`).
- `Launcher`: the screens, with the same layout numbers, words and behaviour as `LauncherView`,
  reading and writing settings through `Prefs` and asking the `Platform` for everything else.
  Platform differences are a few switches (`Platform.touchScreen()` for the touch-control rows,
  `name()`/`device()` for "this PC port" / "this computer").
- The same settings files and keys on both platforms (`PrefKeys`): `display`, `input`, `enhance`,
  `launcher`, `art`, `gameplay`, `extras`.

**Done: one copy for both platforms.** The Android app uses the shared module:

1. `app` depends on `:launcher`. `AndroidGfx` implements `Gfx` with the same `Paint` settings and
   Canvas calls the Android launcher used; `SharedPrefs` implements `Prefs` over `SharedPreferences`
   (commit()).
2. `LauncherView` is a thin `View`: it keeps the half-resolution bitmap and the
   `postInvalidateOnAnimation` loop, turns `MotionEvent`/`KeyEvent` into `Ui.pointer`/`Ui.nav`, calls
   `Launcher.frame`, and is the Android `Platform` (forwarding to `LauncherActivity` through its
   `Actions`, as before).
3. Android-only things stay in `app`: the file picker, the touch layout editor, the second-screen
   view (now drawing with the shared `Ui`), the APK updater (`UpdateController`, `UpdatePackage`,
   `UpdateFileProvider`), the bug report's Android fields (`AndroidBugReport`).
4. Moved to `launcher`: `Ui`, the screens (`Launcher`, `LauncherUpdates`, `LauncherBugReport`, the
   extras), `GameFile`, `ReleaseUpdate`, `BugReport` (the report's form and URL), `LastCrash`, the AI
   notice and credits (`Texts`), the extras' tables (`PrefKeys`; `ExtrasSettings` points at them).
   Their tests moved with them (`ReleaseUpdateChecks`, `LastCrashTest`, `CreditsTest`).
5. Checked: the app's unit tests pass (110, plus the 10 that moved), and the 28 pictures the
   launcher and second-screen screenshot tests render (`ShotTest`, `ExtrasShotTest`, `DuoShotTest`)
   are identical, pixel for pixel, to the ones rendered before the move.

**The desktop style (PC only).** `Platform.desktop()` (false on Android, which never takes these
paths; its 28 launcher pictures stay identical) switches the shared screens to a desktop look:

- A key-hint bar at the bottom instead of the phone's soft-key bar: `[ENTER] SELECT`, `[ESC] BACK`
  (or EXIT / CANCEL), `[TAB]` the screen's second action (the old left soft key: INSTALL, NEXT TAB,
  AI INFO, ...), `[PAGE UP]` / `[PAGE DOWN]` the previous / next tab (a controller: LB / RB), `[F11] FULLSCREEN`; every hint can be clicked. With a controller in use the hints show
  its buttons: (A) select, (B) back, (Y) second action.
- Mouse first: whatever the pointer is over is highlighted, everything can be clicked; Esc goes back.
  Leaving from the first screen asks first (QUIT SONIC UNLEASHED?).
- The PC's own screens (`PcScreens`, through `Platform.screens()`):
  - **Main menu** for a monitor: the menu down the side (PLAY, SETTINGS, EXTRAS, CONTROLS, CREDITS,
    UPDATES, REPORT BUG, QUIT), a title area, and a NEWS panel. The title area shows the title picture
    from the player's own 240x320 jar (read at runtime, scaled by whole pixels; never shipped), or the
    name in the launcher's lettering without that jar. NEWS shows this build's version and the latest
    release's tag and notes as plain text; they are read by the same request as the update check at
    start (so AUTO CHECK AT START off means no news), and kept in `news.properties` for offline use.
  - **Settings** in tabs (one kind of option per tab): DISPLAY (screen: window / borderless /
    fullscreen, window size presets 1280x720 to 2560x1440 or auto, V-Sync, scaling, pixels whole /
    fill, widescreen, frame rate), SOUND (music and effects volume, music sound, launcher and menu
    music, the extra sound effects; the sound output), CONTROLS (controller on / off, rows that open
    KEYBOARD and CONTROLLER), KEYBOARD (the keys as key caps), CONTROLLER (a controller picture with each
    button's action, and the actions with their buttons), GAME (gameplay, fast spin dash, ring loss,
    drown warning), MENUS (menus original / new, menu background and its rows, menu effects), VERSION
    (VERSION: CLASSIC / MOBILE, HUD, the 240x320 STAGES MAZURI and CHUN-NAN 3, background scroll), FILES
    (the 240x320 jar, forget game data, back up and restore saves and settings, F12 screenshot size, the
    screenshots folder, and what happens when the window isn't active: pause the game, mute, or keep
    playing).
  - **KEYBOARD and CONTROLLER** (SETTINGS tabs; the main menu's CONTROLS opens one of them, CONTROLLER
    when a controller was used last): every game action with its keys as key caps, or the controller
    with its buttons' actions; choose an action (click, Enter, A) and press a key or button to add it
    (PRESS A KEY... / PRESS A BUTTON..., Esc cancels), Backspace clears; a key or button already used
    elsewhere is moved, and the page says from where; F11 and F12 stay the program's; RESET TO DEFAULTS
    asks first. LB / RB (Page Up / Page Down) switch tabs as on the others. Saved per user
    (`input.properties`: `keymap`, `padmap`), used by the game. See [KEYS.md](KEYS.md).

## (b) The game window

- **Window, borderless or fullscreen**: a resizable window (default), borderless fullscreen on the
  window's screen, or exclusive fullscreen. SETTINGS > DISPLAY > SCREEN, or F11 / Alt+Enter in the
  game or the launcher (between the window and the fullscreen kind last chosen); the choice is kept.
  Each window (launcher, game) remembers its size, place and monitor; a remembered place on a monitor
  that is no longer there is dropped. WINDOW SIZE presets set the window's inside size.
- **V-Sync** (SETTINGS > DISPLAY, on by default): the game is drawn by a render thread on a buffer
  strategy; where Java2D can wait for the screen (its Direct3D pipeline on Windows, through
  `ExtendedBufferCapabilities`, which needs `--add-exports java.desktop/sun.java2d.pipe.hw`, set in the
  program's options) the flip waits for it; elsewhere frames are paced to the monitor's refresh rate.
  Off: frames are shown as they come.
- **In the background**: when the game window loses the focus the game pauses (`Port.pause`, as the
  Android app does) and held keys are released; it resumes when the window is active again. SETTINGS >
  FILES > WINDOW NOT ACTIVE can make it mute instead, or keep playing.
- **F12** saves a PNG of the game picture in `Pictures/SonicUnleashedJava` (the player's own files;
  nothing is uploaded), at a whole-number scale (1x to 4x, SETTINGS > FILES) with nearest neighbour;
  a short notice shows in the corner of the window (not in the picture).
- **Title and icon**: the windows are titled "Sonic Unleashed (Java Edition)"; the icon is the
  launcher's original pixel-art icon, and the workflow turns it into the program's `.ico`.
- **SCALING** (SETTINGS > DISPLAY, the same shared row, values and order as Android's OPTIONS >
  DISPLAY; stored as `display` / `scaling`): SHARP PIXELS (`sharp`, the default: nearest neighbour,
  below), SMOOTH (`upscale`: each frame through the shared pixel-art upscaler `PixelScaler`, Scale2x,
  or Scale3x when the picture is shown 4x or more, then bilinear to the window, as Android's GameView)
  or SOFT (`smooth`: bilinear only). SMOOTH and SOFT fill the window (as big as fits, centred on
  black); PIXELS is greyed out ("SHARP ONLY") with them. With VERSION or HUD MOBILE the picture is
  always sharp, whatever SCALING says (`PrefKeys.pictureScaling`; the MOBILE art is never blurred).
  F12 screenshots are always the game's own pixels at a whole-number scale. The bug report's
  settings say `Scaling: sharp|upscale|smooth` (as drawn).
- **HUD MOBILE with VERSION CLASSIC**: the game frame stays 176x220 (or widescreen) and the 240x320 HUD
  comes as its own layer, drawn over the frame at a whole scale of its own (1920x1080: the frame 4.9x, the
  HUD 4x), nearest neighbour (`GameWindow.drawHud`, `unleashed.port.HudLayerFit`; docs/ART.md "HUD layer").
  F12 then saves the frame 5x with the HUD 4x over it.
- **Sharp pixels**: the frame is drawn with nearest neighbour, centred on black. SETTINGS > DISPLAY > PIXELS
  (also on the game's own OPTIONS page with MENUS: NEW, where a change shows at once):
  FILL (the default; the first 0.3.0 test zip had WHOLE: the largest size that fits, still nearest neighbour, so a few pixel
  rows are one screen pixel bigger; fullscreen fills the screen's height, and with WIDESCREEN its
  width too) or WHOLE (the largest whole-number scale, every pixel the same size, may leave black
  borders: at 1920x1080 4x is 880 lines). A player who chose WHOLE before keeps it; one who never
  chose gets FILL. When the picture is at most 1 % (a game pixel or two) narrower or shorter than
  the screen, because the widescreen width is a whole, even number of game pixels, FILL covers that
  side too (`PixelFit`): 1920x1080 at 390x220 is 1920x1080, not 1915 with two thin bars. High-DPI screens: the program runs with `sun.java2d.uiScale=1` and
  `sun.java2d.dpiaware=true` (also in the launcher's manifest, as for `java.exe`), so it draws at the
  screen's own pixels: Windows' 125 % / 150 % display scaling neither resizes the picture by a
  fraction nor stretches (blurs) the window.
- **Fullscreen and maximized windows**: borderless and exclusive fullscreen have no title bar and
  cover the whole monitor (Windows hides the taskbar while that window is active). A maximized window
  is made normal before going fullscreen (else Windows would bring it back maximized, with the
  title bar's place or the taskbar left over) and maximized again when F11 brings the window back;
  a maximized window remembers that it was. A maximized window still has the title bar and the
  taskbar: F11 or Alt+Enter is fullscreen. The window's AUTO size is the largest whole multiple of
  the picture that fits the screen (without the taskbar, title bar and borders).
- **Widescreen**: OPTIONS > WIDESCREEN uses the screen's shape (1920x1080 gives 390 wide), as Android
  does with the phone's, between 176 and 528. With it on, the game takes the shape of the monitor its
  window opens on when it starts (the window's remembered monitor, else the launcher's), so a setting
  chosen on a 16:10 laptop still fills a 16:9 or 21:9 monitor; the saved setting isn't changed.
- **60 / 120 fps** and ORIGINAL: the game's `FrameRate` (in-between frames), as on Android. Frames are
  shown as they come; Java2D can't wait for the screen's refresh, so 120 fps on a 60 Hz monitor
  shows every other frame. A later step can try a `BufferStrategy` page-flip for steadier pacing.
- **MOBILE art** from the player's own 240x320 jar (picked from the launcher, checked as on
  Android, kept unchanged in the data folder) and the MOBILE HUD; the screen is drawn at 5/4 so that
  art keeps its own pixels.
- Minimizing pauses the game (`Port.pause`); when the window loses the keyboard, held keys are
  released. Closing the window asks the game to quit.

## (c) Input

**Keyboard** (`PcKeyMap`, the Android keyboard table's PC twin): arrows / WASD move (2 8 4 6),
Z / Space / J / Up jump (2), X / Enter / K / Shift boost and confirm (5), the digit row and numpad
are the phone's keypad (1 and 3 diagonal jumps), Q / F1 the left soft key (select), Esc / E / F2 the
right soft key (pause, back). The table is saved in `input.properties` (`keymap`), so it can be
changed on SETTINGS > KEYBOARD (see the desktop style above). In the launcher: arrows / WASD move, Enter /
Space / X / K choose, Esc / Backspace go back, Tab is the screen's second action. Linux X11 key repeat
(which sends release + press pairs) is filtered so held keys stay held.

**Controllers**: [Jamepad](https://github.com/libgdx/jamepad) 2.30.0.0
(`com.badlogicgames.jamepad:jamepad`), the libGDX build of SDL2's GameController API (SDL 2.30). Its
jar carries the native library for Windows (x86, x64), macOS (x64, arm64) and Linux (x64, arm, arm64),
and SDL's controller database (Xbox, PlayStation, Switch Pro, 8BitDo and many more, with hot-plugging).
Gradle fetched it from Maven Central here without trouble (it is in the local cache, so offline builds
work). Buttons follow the Android defaults: D-pad / left stick 2 8 4 6, A 5, B 2, X / Y 1 / 3,
LB / RB 7 / 9, LT 8, RT 5, Start left soft key, Back right soft key (changeable on SETTINGS > CONTROLLER;
the left stick follows the D-pad's bindings); in the launcher A / Start choose, B / Back go back and Y
is the second action. SETTINGS > CONTROLS > CONTROLLER turns it off. Still to check on real hardware: the sign of
the stick's Y axis, Windows on ARM (no native library in this version), and on macOS whether SDL's
controller code is happy off the main thread next to AWT and whether SDL's signal handlers get in the
JVM's way (to be checked in the macOS step).

Jamepad always loads a mapping file, and logs a stack trace when it can't find one. The app gives it
`pad-mappings.txt` (comments only, in the PC module's resources), so SDL's built-in database is used
and nothing is logged. Shipping the community SDL_GameControllerDB (zlib) instead is a possible later
step.

Alternatives looked at: LWJGL 3's SDL3 bindings (BSD-3 + zlib; newer, but per-OS native artifacts and
a bigger dependency), JInput (BSD; no hot-plugging, DirectInput only on Windows, unmaintained),
libsdl4j (Apache-2.0, JNA; brings no SDL natives of its own).

## (d) Sound

The shim's sound goes through `Host.createSoundPlayer`: on PC each of the game's MIDI sounds gets a
Java `Sequencer` playing through one shared software synthesizer (Java's built-in Gervill, nothing
extra to ship). Volumes: the game's VolumeControl times EXTRAS > MUSIC VOLUME, applied to the MIDI
channel volume. MIDP's rules as the shim needs them (`isPlaying` true from start until the end; start
after stop resumes). Without a sound device the game runs silently, with each sound still lasting as
long as it would (this is what happened on the headless test machine, which has no sound device, so
the music itself has not been heard on PC yet: a W2 check). The launcher plays the title music (or the EXTRAS choice) and the SOUND TEST from
the unpacked data, as on Android. The port's own sound effects (EXTRAS) are synthesized by `ChipSfx`
and mixed on one audio line. To compare by ear on Windows: Gervill's default instruments sound
different from Android's MIDI synth: SETTINGS > SOUND > MUSIC SOUND: PHONE (the default) loads Sonivox
EAS's instruments (Android's synthesizer, a SoundFont made from AOSP's wavetable, Apache-2.0, in the jar
under `unleashed/pc/sound/`) and runs Gervill as Android runs EAS: at 22050 Hz, so nothing sounds above
11 kHz, with no reverb or chorus (`PcAudio.openAsPhone`, Gervill's `open(SourceDataLine, Map)`, which
needs `--add-exports java.desktop/com.sun.media.sound`, set in the program's options; without it PHONE
plays at 44100 Hz). PC keeps Gervill's own instruments at 44100 Hz. A change closes the synthesizer
and the launcher restarts its music with the new one; the game reads the setting at its start. Details and licences: docs/EXTRAS.md, "Music sound".

**Sound settings** (SETTINGS > SOUND): the same rows as Android's OPTIONS > SOUND (music volume,
MUSIC SOUND, launcher music and MENU MUSIC, the extra sound effects and their volume), then the output. What
happens when the window isn't active (pause the game and mute the launcher, mute only, or keep
playing) is on SETTINGS > FILES (GAME holds only gameplay options). The output list is Java Sound's
mixers that can play sound; the choice is applied through Java Sound's documented default-line
property (`javax.sound.sampled.SourceDataLine`), which the synthesizer and the effects both use when
they open, so it takes effect when sound opens (the game at its start, the launcher music at once).
Whether every Windows device shows up under a clear name depends on Java Sound's DirectSound list;
to be checked on Windows.

## (e) Saves and settings

Per user, in each system's usual place (`PcPaths`):

| | Settings, saves | Game data, 240x320 jar | Logs |
| --- | --- | --- | --- |
| Windows | `%APPDATA%\SonicUnleashedJava\settings`, `\saves` | `%LOCALAPPDATA%\SonicUnleashedJava\game`, `\hdart` | `%LOCALAPPDATA%\SonicUnleashedJava\logs` |
| macOS | `~/Library/Application Support/SonicUnleashedJava/...` | same folder | `~/Library/Logs/SonicUnleashedJava` |
| Linux | `$XDG_CONFIG_HOME/sonic-unleashed-java`, `$XDG_DATA_HOME/sonic-unleashed-java/saves` | `$XDG_DATA_HOME/sonic-unleashed-java` | `$XDG_STATE_HOME/sonic-unleashed-java` |

Settings are small `.properties` files with the Android keys, written at once (temporary file, then
moved). Saves are the shim's RecordStore files (`rms-sn.rs`), written at once as on Android.
`UNLEASHED_PC_HOME` puts everything in one folder (a portable copy, tests). The program never
writes next to itself (so it works from Program Files).

**Back up and restore** (SETTINGS > FILES): BACK UP writes the saves and settings to one zip the player
chooses (`manifest.properties` with the format, version and date; `saves/rms-*.rs`;
`settings/*.properties`; never the game's data, the 240x320 jar, logs or news). RESTORE reads a zip,
checks all of it first (only those names, size limits, readable settings, the known format), says
what it holds and asks, copies the current saves and settings to `backups/before-restore-<time>.zip`
in the data folder, and only then replaces them.

## (f) Packaging

`jpackage` can't build for another system, so each system is built on its own GitHub Actions runner.

**Windows (first):** `.github/workflows/pc-windows.yml` (started by hand from
the Actions tab) builds on `windows-latest`: the tests, `gradle :pc:installDist`, a guard that fails
the build if anything but the port's own jars is in the app, then `jpackage --type app-image` with a
jlink'd Java runtime holding only the modules the app uses (`jdeps`, plus `jdk.crypto.ec` for the
HTTPS update check), and a zip with its SHA-256, kept as an Actions artifact:

```
UnleashedJava-PC-Windows-x64-<versionCode>.zip   (about 30 MB; no game files; unsigned)
  SonicUnleashed/
    UnleashedJava.exe        the launcher (also starts the game with --play)
    app/                      the port's jars (+ Jamepad), the font
    runtime/                  the bundled Java runtime (its notices in runtime/legal)
    README-PC.txt             what it is, your own game file, SmartScreen, where saves go, updating, AI note
    THIRD-PARTY.txt, LICENSE, LICENSE-docs, OFL-Silkscreen.txt, LICENSE-Apache-2.0.txt
```

Unzip anywhere and run `UnleashedJava.exe`; no Java to install, no administrator rights. Measured
with the same jpackage command on Linux: 87 MB unpacked, 32 MB zipped; Windows is expected to be
about the same. The zip is the only Windows download (no installer). `README-PC.txt` comes from
`pc/dist/` with the version filled in.

**Publishing a Windows build (maintainers):** raise `pcVersionCode` in `pc/build.gradle` (and the
version name), run the workflow, download its artifact, and attach the zip unchanged to the GitHub
release (the Android APK and the PC zip can share a release); then check that the release page shows
the zip's SHA-256 digest (docs/UPDATES.md).

**Unsigned:** the download is not code-signed. Windows SmartScreen shows "Windows protected your PC"
the first time; players choose **More info**, then **Run anyway**. `README-PC.txt` says so, and tells
players to use only copies from the project's Releases page and how to compare the SHA-256. Signing
(SignPath Foundation for open-source projects, or a paid service) can come later.

**macOS (later):** a `macos-14` runner (arm64; x64 separately or a universal build), `.app` in a
`.dmg`. Without an Apple Developer ID (paid) and notarization, Gatekeeper asks players to allow it in
System Settings. **Linux (later):** a `.tar.gz` app image first; `.deb`/`.rpm` from jpackage, or an
AppImage / Flatpak, after that.

## (g) Updates and bug reports

**UPDATES** works as on Android (AUTO CHECK AT START, on by default, and CHECK FOR UPDATES), with
the same release protocol (`ReleaseUpdate`, docs/UPDATES.md): it reads this repository's latest public
release and takes its Windows zip, `UnleashedJava-PC-Windows-x64-<versionCode>.zip`, which must be
the only asset starting with `UnleashedJava-PC-Windows-`, have a canonical positive version code
and a SHA-256 digest. If its version code is larger than this build's (`pcVersionCode`), the screen
shows the version and changelog and **OPEN THE RELEASE PAGE** opens it in the browser; the player
downloads the zip there and unzips it.

The PC version does not replace itself. On Windows a running program's files are locked, the folder
may be one only an administrator can write, and a half-replaced runtime would leave nothing that
starts; doing it safely needs a separate small updater program that swaps folders after the launcher
closes. Since saves and settings live in the user's folders, a new folder from the zip keeps them, so
the release page is enough for now. A verified in-app download (the SHA-256 checked, as Android does)
can come later.

**REPORT BUG** is the shared screen: it shows the report first and opens a pre-filled GitHub issue in
the browser (only github.com addresses of this project are opened) or copies the report to the
clipboard; nothing is sent unless the player chooses to. Same privacy rules as Android
(`PcBugReport`): version, build, commit, OS name, version and architecture, Java version, the
effective settings (never the raw files; the key table only as "default" or "changed"), and the last
crash as `LastCrash` keeps it (exception class and app frames only, no messages or paths). The game
process writes that file when it crashes; its full stack trace goes to `game.log`, which stays on the
computer.

**Crash help**: when the game process crashes, the launcher says so and offers REPORT BUG, which
shows the report with the crash summary (`LastCrash`: exception class and the program's own frames;
no messages, files or paths) before anything is copied or opened. To see this path on screen
without a real crash, start the launcher with the environment variable `UNLEASHED_PC_CRASH_TEST=<seconds>`
(a test switch: the game process throws that many seconds after it starts).

## (h) Tests

- `launcher`: the screen flow with a fake platform (first-run notice, set up, file check, art and
  gameplay settings), focus movement, settings helpers.
- `pc`: per-OS folders, settings files, key table, held keys from several sources, whole-pixel
  fitting, game-data path checks, and "no anti-aliasing" (the launcher's drawing has no in-between
  colours).
- `launcher` also: REPORT BUG (nothing sent by opening it; the URL carries exactly the body), UPDATES
  on the PC (opens the release page), the PC asset rules of the release protocol, the moved Android
  tests (release protocol, crash record, credits).
- `pc` also: the bug report holds only the allowlist (no paths, user names or key tables).
- Android: the app's own tests, and the launcher pictures compared before and after the move.
- Later: launcher screenshot tests on PC (the launcher has no game graphics, so its pictures can be
  hashed like Android's ShotTest), a game smoke test with the player's jar (skipped without it, like
  the regression test), and the Windows workflow running the tests on Windows.
- The Classic regression test (`:desktop:test`) is not touched by any of this.

## What the prototype was checked with

One test pass on a virtual X display (Linux, 1920x1080, no window manager), driven by keys and the
mouse: first-run notice, SET UP with CHOOSE FILE (the system file dialog) and the check of the 1.2.9
file, INSTALL, main menu (mouse hover and clicks), OPTIONS (widescreen on, 120 fps, VERSION: MOBILE
with the 240x320 jar), EXTRAS, CONTROLS, CREDITS; then two games: Classic art, widescreen 390 wide at a
whole 4x, played with the keyboard into Chun-Nan act 1 (run, boost, jump), F11 fullscreen and back,
pause; and MOBILE art and HUD at a whole 3x. The save file and the settings files were written in
the per-user folders, and the launcher came back after the game process ended. Not checked yet: sound
(no sound device there), a real controller, Windows itself.

## Order of work

1. **W1 (done):** plan; prototype: PC entry point, shared launcher, choose and unpack the game file,
   game window with keyboard, sharp scaling, settings saved.
2. **W2 (done):** Android on the shared launcher (pictures identical); REPORT BUG and UPDATES on the
   PC; the Windows zip workflow with README-PC.txt.
3. **W2b (done):** the desktop style: hint bar, side-menu main menu with title art and news, settings
   in tabs, key and button binding, window modes and remembered places, V-Sync, pause in the
   background, F12 screenshots, back up and restore, crash help, sound settings.
4. **W3:** a first workflow run on GitHub and play-testing on Windows by the owner (keyboard, a
   controller, windowed/fullscreen, high-DPI laptop, 60/120 fps, MOBILE, sound); fixes; a key
   remapping screen; a proper `.ico`.
5. **W4:** first Windows release (the zip attached to a GitHub release).
6. **M1-M3:** macOS (controller threading check, .app/.dmg, Gatekeeper notes). **L1-L3:** Linux.

## Dependencies

| Dependency | Used for | Licence | Ships in the app |
| --- | --- | --- | --- |
| Jamepad 2.30.0.0 (libGDX) | controllers | Apache-2.0 | yes |
| SDL 2.30 (inside Jamepad's natives) | controllers | zlib | yes |
| gdx-jnigen-loader 2.2.0 | loads Jamepad's natives | Apache-2.0 | yes |
| Silkscreen (already in the Android app) | launcher font | SIL OFL 1.1 | yes |
| OpenJDK runtime (jlink'd by jpackage) | runs the app | GPLv2 with the Classpath Exception | yes |
| JUnit 4.13.2 (already used) | tests | EPL-1.0 | no |

The release notes and CREDITS will name them, and the licence texts go into the download.

## Decisions

- Windows download: the zip only, unsigned for now (SmartScreen's "More info > Run anyway" is
  explained in README-PC.txt).
- The Android launcher uses the shared module (done, pictures unchanged).
- The user folder is named `SonicUnleashedJava`.

## Open questions

- Should 120 fps be offered on PC only when the monitor is 120 Hz or more (Android checks the
  display)? The PC can't always tell reliably.
