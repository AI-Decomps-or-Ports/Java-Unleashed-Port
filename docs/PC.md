# The PC version: plan

The PC release of the port: Windows, macOS and Linux, **one system at a time, Windows first**. Like
the Android app it runs the game's own code (the decompilation) on the shim, and loads the
graphics, music and levels from **the player's own game file** at runtime. Nothing from the game is
in the repository, the download or any CI artifact.

Status: **phase 1** (this plan and a prototype on the `pc` branch). Nothing is released.

## Rules the PC version keeps

- No game files anywhere: not in git, not in builds or CI artifacts (no jar contents, graphics,
  sounds, extracted data, screenshots or clips). The app asks for the player's copy, checks it
  (SHA-1, as on Android) and unpacks its data into the per-user data folder.
- No blur, ever: the game and the launcher are scaled with nearest neighbour only, by whole numbers
  by default. There is no smooth or soft scaling option on PC.
- The game stays the vanilla game, with the same options as Android (all off by default, Classic
  gameplay by default). The Classic regression test (`gradle :desktop:test`) is unchanged.
- Icons are original pixel art (the window icon is the launcher's night sky and light, drawn in
  code); no SEGA characters are drawn or traced.
- Every new dependency's licence is checked (see [Dependencies](#dependencies)).

## Shape of the app

One program, two processes, the same way Android runs the game screen in a process of its own:

```
SonicUnleashed(.exe)            the launcher window (shared launcher screens, Java2D)
  └─ SonicUnleashed --play      the game window (one game per process: the game keeps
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
| `pc` (new) | The PC app: `PcMain` (entry), `PcLauncher` (window, mouse/keys/controller, file dialogs, starts the game), `Java2dGfx`, `PcPrefs` (properties files), `PcPaths` (per-user folders), `PcGame` + `GameWindow` + `PcHost` (the game process), `MidiPlayer`/`PcAudio`/`PcSfx`/`PcMusic` (sound), `PcKeyMap`/`HeldKeys`/`Gamepads` (input), `HdJar` (MOBILE JAVA art), `PixelFit`. Java 17. |

## (a) The launcher, shared with Android

The PC launcher looks and works like the Android launcher: the same night sky with the column of
light, azure bars, pale panels, yellow selection frame, Silkscreen lettering, and the same screens:
first-run AI notice, SET UP (CHOOSE FILE and the game-file check, INSTALL, unpacking progress), MAIN
MENU (PLAY, OPTIONS, EXTRAS, CONTROLS, CREDITS, REPORT BUG; ADD / FORGET MY 240x320 JAR, FORGET MY
GAME DATA), OPTIONS (display, controls, ENHANCEMENTS, ART and HUD, LAUNCHER music, the GAMEPLAY
switch on the left soft key), EXTRAS and SOUND TEST, CONTROLS, CREDITS (with the AI note and AI INFO),
and UPDATES.

**How the code is shared.** The Android launcher (`unleashed.android.launcher.LauncherView` and
`Ui`) draws straight onto an Android `Canvas`. The shared version separates the drawing from
`android.view`:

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

**Now (prototype):** the PC uses the shared module; the Android app is unchanged and still has its
own `LauncherView`, `Ui`, `GameFile`, `Credits`, `AiDisclosure` and the constants in
`ExtrasSettings`. For now these exist twice.

**Next (needs a yes before it is done, as it touches the Android app):** move Android onto the
shared module, so there is one copy:

1. `app` depends on `:launcher`; `AndroidGfx` implements `Gfx` with the same `Paint` settings
   `Ui` uses today; `SharedPrefs` implements `Prefs` over `SharedPreferences` (commit()).
2. `LauncherView` becomes a thin `View`: it keeps the half-resolution bitmap and the
   `postInvalidateOnAnimation` loop, turns `MotionEvent`/`KeyEvent` into `Ui.pointer`/`Ui.nav`, and
   calls `Launcher.frame`. `LauncherActivity` implements `Platform`.
3. What is Android-only stays in `app` behind `Platform`: the SAF file picker, the touch layout
   editor, the dual-screen view, the APK updater, the background picture.
4. The Android REPORT BUG and UPDATES screens (`LauncherBugReport`, `LauncherUpdates`,
   `ReleaseUpdate`, `BugReport`) move to `launcher` with their data collection behind `Platform`.
5. Check: the Android launcher screenshot tests (`app/src/test/.../ShotTest`, `ExtrasShotTest`,
   `BugReportViewTest`) must give the same pictures before and after; the behaviour must not change.

## (b) The game window

- **Window or fullscreen**: borderless fullscreen on the window's screen, or a window (default).
  OPTIONS > SCREEN, or F11 / Alt+Enter in the game or the launcher; the choice is kept.
- **Sharp pixels**: the frame is drawn with nearest neighbour, centred on black. OPTIONS > PIXELS:
  WHOLE (default; the largest whole-number scale, every pixel the same size, may leave borders) or
  FILL (the largest size that fits, still nearest neighbour, so a few pixel rows are one screen pixel
  bigger). There is no filtered mode. High-DPI screens: the program runs with
  `sun.java2d.uiScale=1` so Windows' 125 % / 150 % display scaling can't resize the picture by a
  fraction.
- **Widescreen**: OPTIONS > WIDESCREEN uses the screen's shape (1920x1080 gives 390 wide), as Android
  does with the phone's, between 176 and 528.
- **60 / 120 fps** and ORIGINAL: the game's `FrameRate` (in-between frames), as on Android. Frames are
  shown as they come; Java2D can't wait for the screen's refresh, so 120 fps on a 60 Hz monitor
  shows every other frame. A later step can try a `BufferStrategy` page-flip for steadier pacing.
- **MOBILE JAVA art** from the player's own 240x320 jar (picked from the launcher, checked as on
  Android, kept unchanged in the data folder) and the MOBILE HUD; the screen is drawn at 5/4 so that
  art keeps its own pixels.
- Minimizing pauses the game (`Port.pause`); when the window loses the keyboard, held keys are
  released. Closing the window asks the game to quit.

## (c) Input

**Keyboard** (`PcKeyMap`, the Android keyboard table's PC twin): arrows / WASD move (2 8 4 6),
Z / Space / J / Up jump (2), X / Enter / K / Shift boost and confirm (5), the digit row and numpad
are the phone's keypad (1 and 3 diagonal jumps), Q / F1 the left soft key (select), Esc / E / F2 the
right soft key (pause, back). The table is saved in `input.properties` (`keymap`), so it can be
changed; a remapping screen (CONTROLS > choose an action, press a key) is a later step. In the
launcher: arrows / WASD move, Enter / Space / X / K choose, Esc / Backspace go back. Linux X11 key
repeat (which sends release + press pairs) is filtered so held keys stay held.

**Controllers**: [Jamepad](https://github.com/libgdx/jamepad) 2.30.0.0
(`com.badlogicgames.jamepad:jamepad`), the libGDX build of SDL2's GameController API (SDL 2.30). Its
jar carries the native library for Windows (x86, x64), macOS (x64, arm64) and Linux (x64, arm, arm64),
and SDL's controller database (Xbox, PlayStation, Switch Pro, 8BitDo and many more, with hot-plugging).
Gradle fetched it from Maven Central here without trouble (it is in the local cache, so offline builds
work). Buttons follow the Android defaults: D-pad / left stick 2 8 4 6, A 5, B 2, X / Y 1 / 3,
LB / RB 7 / 9, LT 8, RT 5, Start left soft key, Back right soft key; in the launcher A / Start choose
and B / Back go back. OPTIONS > CONTROLLER turns it off. Still to check on real hardware: the sign of
the stick's Y axis, Windows on ARM (no native library in this version), and on macOS whether SDL's
controller code is happy off the main thread next to AWT and whether SDL's signal handlers get in the
JVM's way (to be checked in the macOS step).

Jamepad looks for an external mapping file (`gamecontrollerdb.txt`) first and logs a stack trace
when there is none, then uses SDL's built-in database; shipping the community SDL_GameControllerDB
(zlib) or quieting that message is a small later step.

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
different from Android's MIDI synth; a small free SoundFont could be offered later (licence to check).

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

## (f) Packaging

`jpackage` can't build for another system, so each system is built on its own GitHub Actions runner.

**Windows (first):** `.github/workflows/pc-windows.yml` (on the `pc` branch, run by hand) builds on
`windows-latest`: tests, `gradle :pc:installDist`, then `jpackage --type app-image` with a jlink'd
Java runtime holding only the modules the app uses (`jdeps`), and zips it:

```
SonicUnleashed-PC-Windows-x64-<version>.zip      (about 30 MB; no game files)
  SonicUnleashed/
    SonicUnleashed.exe        the launcher (also starts the game with --play)
    app/                      the port's jars (+ Jamepad), the font
    runtime/                  the bundled Java runtime
```

Unzip anywhere and run `SonicUnleashed.exe`; no Java to install. Measured with the same jpackage
command on Linux: 87 MB unpacked, 32 MB zipped, runtime modules `java.base,java.desktop` (the update
check will add the HTTPS modules); Windows is expected to be about the same. A guard step fails the build if
anything but the port's own jars is in `app/`. Later: an installer (`jpackage --type msi`, which
needs WiX on the runner) with a Start-menu entry and uninstaller, and a proper `.ico` made from the
pixel-art icon.

**Signing / SmartScreen:** an unsigned `.exe` gets Windows' "Windows protected your PC" screen
(More info > Run anyway) until it has a reputation. Options: release unsigned with a note on the
Releases page; SignPath Foundation (free code signing for open-source projects, by application);
Azure Trusted Signing (paid, needs identity verification). A decision for the owner.

**macOS (later):** a `macos-14` runner (arm64; x64 separately or a universal build), `.app` in a
`.dmg`. Without an Apple Developer ID (paid) and notarization, Gatekeeper asks players to allow it in
System Settings. **Linux (later):** a `.tar.gz` app image first; `.deb`/`.rpm` from jpackage, or an
AppImage / Flatpak, after that.

## (g) Updates and bug reports

Like Android, and only when the player asks: UPDATES reads this repository's latest GitHub Release
(the same `ReleaseUpdate` code, moved into `launcher`), finds the asset for this system
(`SonicUnleashed-PC-Windows-x64-<n>.zip`), and offers to open the Releases page or download it with
its SHA-256 checked; it does not replace itself while running (a later step may). REPORT BUG shows
the same fixed list of diagnostics first (version, commit, OS, Java version, settings that matter,
the last crash from `last-crash.txt`) and opens a pre-filled GitHub issue in the browser
(`Desktop.browse`) or copies it; nothing is sent without the player choosing to. In the prototype
both screens say what is coming.

## (h) Tests

- `launcher`: the screen flow with a fake platform (first-run notice, set up, file check, art and
  gameplay settings), focus movement, settings helpers.
- `pc`: per-OS folders, settings files, key table, held keys from several sources, whole-pixel
  fitting, game-data path checks, and "no anti-aliasing" (the launcher's drawing has no in-between
  colours).
- Later: launcher screenshot tests on PC (the launcher has no game graphics, so its pictures can be
  hashed like Android's ShotTest), a game smoke test with the player's jar (skipped without it, like
  the regression test), and the Windows workflow running the tests on Windows.
- The Classic regression test (`:desktop:test`) is not touched by any of this.

## What the prototype was checked with

One test pass on a virtual X display (Linux, 1920x1080, no window manager), driven by keys and the
mouse: first-run notice, SET UP with CHOOSE FILE (the system file dialog) and the check of the 1.2.9
file, INSTALL, main menu (mouse hover and clicks), OPTIONS (widescreen on, 120 fps, ART: MOBILE JAVA
with the 240x320 jar), EXTRAS, CONTROLS, CREDITS; then two games: Classic art, widescreen 390 wide at a
whole 4x, played with the keyboard into Chun-Nan act 1 (run, boost, jump), F11 fullscreen and back,
pause; and MOBILE JAVA art and HUD at a whole 3x. The save file and the settings files were written in
the per-user folders, and the launcher came back after the game process ended. Not checked yet: sound
(no sound device there), a real controller, Windows itself.

## Order of work

1. **W1 (this phase):** plan; prototype: PC entry point, shared launcher (setup, main menu, options,
   extras, controls, credits), choose and unpack the game file, game window with keyboard, sharp
   scaling, settings saved; Windows workflow file written (not pushed).
2. **W2:** play-testing on Windows by the owner (keyboard, a controller, windowed/fullscreen,
   high-DPI laptop, 60/120 fps, MOBILE JAVA); fixes. Key remapping screen.
3. **W3:** Android onto the shared launcher (after a yes; see (a)), REPORT BUG and UPDATES on PC.
4. **W4:** Windows packaging for real: the workflow run, zip on a test release, `.ico`, MSI, the
   signing decision.
5. **W5:** first Windows release.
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

## Open questions

- Signing on Windows: unsigned at first, or apply to SignPath Foundation (or pay for signing)?
- Download shape: the portable zip only at first, or an MSI installer too?
- The folder name in the user's profile (`SonicUnleashedJava`) and the app's name in the window title.
- Should 120 fps be offered on PC only when the monitor is 120 Hz or more (Android checks the
  display)? The PC can't always tell reliably.
