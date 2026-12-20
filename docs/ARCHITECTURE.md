# Sonic Unleashed (Java) Android port: how it fits together

Private. Built on the verified decomp (AI-Decomps-or-Ports/Java-Unleashed-Decomp, v1.0).

## Modules

| Module | What it is | Owner |
| --- | --- | --- |
| `shim` | The 46 phone APIs the game uses (`javax.microedition.lcdui/midlet/media/rms`), reimplemented in plain Java. Drawing is done in software into an ARGB framebuffer. `unleashed.port.Host` is what each platform provides; `unleashed.port.Port` starts and drives the game. | helper 1 |
| `game` | A copy of the decomp's `src/`, changed only where the port needs it (each change listed in `docs/GAME-CHANGES.md`). | helpers 1 and 3 (widescreen) |
| `desktop` | Test runner: runs the game on the shim with no phone, headless, with scripted keys, and saves frames as PNG so they can be compared with the original in FreeJ2ME. | helper 1 |
| `app` | The Android app: the launcher (choose the game file, build, play, options, credits), the game screen, controller and touch input, sound, saves. | launcher: Claude; game screen and Android host: helper 2; touch controls: helper 4 |

## Rules

- **No game data in the repository, the APK, or CI output.** The app reads the player's own jar once
  (checked by SHA-1 `0e42b102ca01b7796f9c4185e11b29e49d17d0cd`) and keeps its data files in private storage.
- Game logic stays the original's; ports changes (widescreen, 60 fps, physics option) are listed in
  `docs/GAME-CHANGES.md` with the reason.
- Java 8 language level for `shim` and `game` (Android-friendly); the decomp code itself is Java 1.3 style.
- Optional extras (skip night stages, sound effects, boost aura, Time Attack ghost, ...) are off by default
  and described in `docs/EXTRAS.md`; their switches are `unleashed.port.Extras`.
- Commits end with `AI-assisted: Claude` (or ChatGPT).

## Frame flow

The game's own thread (`GameLib.run`) runs the loop. `Canvas.repaint()` + `serviceRepaints()` paint
into the shim's framebuffer on that thread, then `Host.present(argb, w, h)` hands the frame to the
platform, which scales it to the screen (sharp or smooth). Keys go in through
`Port.keyPressed(code)` / `Port.keyReleased(code)` with MIDP key codes (`Canvas.KEY_NUM5`, ...).
