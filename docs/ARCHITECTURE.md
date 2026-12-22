# Sonic Unleashed (Java) Android port: how it fits together

Built on the decomp [AI-Decomps-or-Ports/Java-Unleashed-Decomp](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp) (v1.0).

## Modules

| Module | What it is |
| --- | --- |
| `shim` | The 46 phone APIs the game uses (`javax.microedition.lcdui/midlet/media/rms`), reimplemented in plain Java. Drawing is done in software into an ARGB framebuffer. `unleashed.port.Host` is what each platform provides; `unleashed.port.Port` starts and drives the game. |
| `game` | A copy of the decomp's `src/`, changed only where the port needs it (each change listed in `docs/GAME-CHANGES.md`). |
| `advance` | The optional Advance gameplay for the day stages (`docs/ADVANCE.md`): physics, stage loader and runner. Off by default. |
| `desktop` | Test runner: runs the game on the shim with no phone, headless, with scripted keys, and saves frames as PNG so they can be compared with the original in FreeJ2ME. |
| `launcher` | The launcher's screens and logic, shared by the Android app and the PC version (plain Java 8, drawing through `Gfx`, settings through `Prefs`): setup and the game-file check, menus, options, extras, credits, REPORT BUG, UPDATES and the release protocol (docs/PC.md, docs/UPDATES.md). |
| `pc` | The PC version (in progress, Windows first; docs/PC.md): the launcher in a window, the game in a window of its own process, keyboard and controllers, MIDI sound, per-user folders. |
| `gervill` | Gervill, Java's MIDI synthesizer, from OpenJDK 21 (GPL-2.0 with the Classpath exception, unlike the rest: `gervill/LICENSE`), moved to `unleashed.gervill`: the Android app's MUSIC SOUND: PC (`unleashed.android.pcsound`). What was changed is in `gervill/README.md`. |
| `app` | The Android app: the launcher (choose the game file, build, play, options, extras, credits), the game screen, controller and touch input, sound, saves. |

## Rules

- **No game data in the repository, the APK, or CI output.** The app reads the player's own jar once
  (checked by SHA-1 `0e42b102ca01b7796f9c4185e11b29e49d17d0cd`) and keeps its data files in private storage.
- Game logic stays the original's; port changes (widescreen, 60 fps, physics option) are listed in
  `docs/GAME-CHANGES.md` with the reason.
- Java 8 language level for `shim` and `game` (Android-friendly); the decomp code itself is Java 1.3 style.
- Optional extras (skip night stages, sound effects, boost aura, Time Attack ghost, ...) are off by default
  and described in `docs/EXTRAS.md`; their switches are `unleashed.port.Extras`.
- Commits made with AI end with an `AI-assisted: <model>` line (for example `AI-assisted: Claude`).

## Frame flow

The game's own thread (`GameLib.run`) runs the loop. `Canvas.repaint()` + `serviceRepaints()` paint
into the shim's framebuffer on that thread, then `Host.present(argb, w, h)` hands the frame to the
platform, which scales it to the screen (sharp or smooth). Keys go in through
`Port.keyPressed(code)` / `Port.keyReleased(code)` with MIDP key codes (`Canvas.KEY_NUM5`, ...).
