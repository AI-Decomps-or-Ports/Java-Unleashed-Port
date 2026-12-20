# Changes to the game's code

Every change the port makes to the decomp's `src/` (copied into `game/src/main/java/`), with the
reason. Code changed for the port is marked `PORT (...)` in the source.

## Platform (data files)

| File | Method | What | Why |
| --- | --- | --- | --- |
| `GameLib.java` | `openResource(String)` | `"".getClass().getResourceAsStream(path)` became `unleashed.port.Port.host().openResource(path)` | The game's data files are not in the port's jar/APK (no game data is shipped); the platform reads them from the player's own copy of the game. |

## Frame rate

**What it does.** Smooth 60 or 120 fps (any rate from 20 to 240) during level play, while the game
plays exactly as the original. The original's 16 fps behavior stays the default.

**How.** The original updates and draws the game in the same call, once every 62 ms (about 16 times
a second), and nearly everything in it counts those updates: speeds, accelerations and gravity are
8.8 fixed-point amounts per update, many timers and blinks count updates, animations and the level
timer add the update's time. In smooth mode the game still updates every 62 ms of game time with
the original's code and a frame time of exactly 62 ms. Between updates, the level is drawn again
with the camera, the layer scroll and every drawn actor placed part of the way (linearly) from
where they were after the previous update to where they are after the latest one. Anything that
moved more than 64 pixels in one update (a respawn, a reused actor, a camera cut) is drawn at its
new place without interpolation. Everything those drawings change is put back before the next
update, so the game never sees them.

Why not run the game itself at 60 or 120 updates a second with every per-update amount scaled:
there are hundreds of such amounts and counters across Actor and Player (7,000+ lines of enemy,
boss and gimmick code), and in 8.8 fixed point most of them cannot be divided by 3.75 or 7.5
without rounding (the run acceleration of 168/256 px per update becomes 44.8 or 22.4), collision
steps and the order of events would change, and nothing could be checked against the original.
Keeping the original update means nothing about how it plays can change.

**The cost.** What is on screen trails the game by 0 to 62 ms (31 ms on average): after an update
the picture moves from the previous state toward the new one instead of jumping to it. Input is
still read once per update, as in the original.

**Only level play is drawn in between.** Menus, loading, results, the pause menu, yes/no dialogs
and the cutscene dialog boxes (which change the game while they draw) only change on updates, as
in the original; the loop then sleeps until the next update and does not redraw them.

**Choosing the rate (for the platform).**

- `FrameRate.setTargetFps(int fps)`: `FrameRate.ORIGINAL` (0, the default) for the original pacing,
  or 20 to 240 frames per second (clamped). Safe from any thread, before the game starts or while
  it runs; the game loop applies it before its next frame. `FrameRate.getTargetFps()` reads it.
  The game classes are in the default package, so the app calls it by reflection:
  `Class.forName("FrameRate").getMethod("setTargetFps", int.class).invoke(null, 60)`.
- Or the system property `unleashed.fps` (`original`, `60`, `120`, ...), read once when the game
  loop starts (used by the FreeJ2ME and desktop test runs: `java -Dunleashed.fps=120 ...`).

Use the display's refresh rate (60, 90, 120). The loop paces itself with `Thread.sleep` on a
fixed grid of 1000/fps ms; if the platform's `present` waits for the display, the sleep just
becomes shorter.

**Changes.**

| File | Method / field | What | Why |
| --- | --- | --- | --- |
| `FrameRate.java` (new) | whole class | The setting, the update schedule (62 ms grid, restarted after a stall or resume), the display frame schedule, the capture of positions before each update, interpolation, and saving / restoring what an in-between drawing changes (actor positions, screen positions and params, the boss effect table, the rope actor's screen position, the layer scroll). | Keeps the new code out of the decomp's files. |
| `GameLib.java` | `run` | Applies the requested rate before each pass; in smooth mode calls `runSmoothFrame` instead of the original repaint-and-sleep (which is unchanged for `ORIGINAL`). | The original sleeps 62 ms per frame. |
| `GameLib.java` | `runSmoothFrame` (new) | Repaints when an update is due or the game draws in between, then sleeps to the next display frame (or the next update when nothing is drawn in between). | Display pacing. |
| `GameLib.java` | `drawsInBetween`, `drawInBetween`, `drawInBetweenNow` (new) | Hooks Game overrides; a failure in an in-between frame only loses that frame. | |
| `GameLib.java` | `paintFrame` | Smooth mode: if no update is due, only draws an in-between frame (no key aging, no frame count, no `onFrame`). An update gets a frame time of 62 ms (`FrameRate.beginTick`; after falling more than an update behind, the measured time, as the original). After the update, the frame is redrawn interpolated, so the update's own frame matches the ones around it. | Updates stay at the original rate; positions on screen move continuously. |
| `Game.java` | `onFrame` | Smooth mode: captures the drawn actors' and the camera's positions before the update (only in level play with no dialog). | Start point of the interpolation. |
| `Game.java` | `drawsInBetween`, `drawInBetween` (new) | Draws `drawLevelAndHud` and the soft keys with interpolated actors, camera and scroll, and a frame time of 0 (the HUD timer, camera shake and meters stay put), then restores the camera, the level timer, the camera shake and the letterbox bars. Skipped when not in level play, during state changes, dialogs, cutscene dialog boxes and the first frames of a level. | `drawLevelAndHud` and `Actor.drawActor` change some state while they draw (screen positions, the timer, shake, letterbox, a few actors' params); all of it is put back. |
| `Entity.java` | `saveLayerScroll`, `restoreLayerScroll` (new) | Read and write layers 0 and 1's stored scroll. | Interpolate the tile layers and put the scroll back. |
| `Actor.java` | `bossEffectData` | `private` to package access. | FrameRate saves and restores it (the scrolling boss's drawing counts its markers down). |

**Checked (FreeJ2ME, first stage, scripted keys; temporary logging since removed).** Per update:
Sonic's position, speed and state, the frame time and the level timer; and a hash of the game's
state (every level actor's position, speed, state, animation, timers, params and bounds, the
camera, timers, keys, layer scroll, boss table) before and after every in-between frame.

| | original | 60 fps | 120 fps |
| --- | --- | --- | --- |
| Updates per second | 16.09 | 16.15 | 16.13 |
| Frame time per update (mean) | 62.2 ms (measured) | 62 ms | 62 ms |
| Level timer after 210 updates of play (real time) | 13.074 s (13.083 s) | 13.020 s (13.023 s) | 13.020 s (13.038 s) |
| Run from standing, speed per update | 0, 1064, 1232, 1400, ... | same | same |
| Top running speed | 5824/256 px per update | same | same |
| Distance holding Right ~2.5 s | 686 px in 42 updates | 686 px in 42 updates | 663 px in 41 updates (key held one update less) |
| Distance per second | 272.8 px/s | 270.0 px/s | 268.0 px/s |
| Jump, Up held 4 updates | peak 50.47 px | — | — |
| Jump, Up held 5 updates | — | peak 52.06 px, 12 updates in the air | peak 52.06 px, 12 updates in the air |
| Frames drawn per second in play | 16 | 59 (16.9 ms apart) | 119 (8.4 ms apart) |
| State changed by an in-between frame | — | 0 of 2,283 (two runs) | 0 of 4,251 (two runs) |

The heights differ only by how many updates the 0.25 s key press covered: the y positions per
update are identical while the key is held, in all three. The distance per second differs by how
many updates the key covered and the emulator's timing (under 2%); per update it is identical.
Pause and resume, and the level timer across a pause, were checked at 120 fps.

**Still to check on a phone.** Frame pacing against the display's refresh (a 62 ms update does not
divide 16.7 or 8.3 ms frames; the interpolation hides that, but uneven `present` timing would
show), drawing cost at 120 fps on slow phones, the Werehog, boss and special stages (the code
that changes state while drawing was read and covered, but only the first stage was played),
and whether the 0-62 ms display lag is noticeable with touch controls.
