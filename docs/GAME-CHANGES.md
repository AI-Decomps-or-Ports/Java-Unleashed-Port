# Changes to the game's code

Every change the port makes to the decomp's `src/` (copied into `game/src/main/java/`), with the
reason. Code changed for the port is marked `PORT (...)` in the source.

## Array slot names (no change to how it plays)

The game keeps much of its state in numbered arrays (`params[20]` is the player's air, `bbox[2]` an actor's
right edge, `record[2]` a level record's kind). The decomp names those slots (its
[CONTRIBUTING.md, "Naming array slots"](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp/blob/main/CONTRIBUTING.md#naming-array-slots)):
`params[Player.P_AIR_LEFT]`, `bbox[BOX_RIGHT]`, `record[REC_KIND]`. `game/` uses the same names, with the
same values, in the same classes, and so does the port's own code where a slot means the same thing (its
hooks, extras, 240x320 stages, stage editor test-play, drown warning, ring loss; the desktop runner's test
commands read them by name). The port's two slot layouts of its own have names next to their code in
`Actor.java`: the dragon pillar's (`PILLAR_*`) and the 240x320 bird's swoop target (`S125_ENEMY_SWOOP_X/Y`).
Slots whose meaning is not known stay numbers marked `TODO-SLOT`, as in the decomp.

A name is a compile-time constant, so the compiled game is the same instruction for instruction (checked
with `javap -c` of every method before and after; only the constants' own fields are new).
`game/src/test/java/SlotLintTest.java` is the decomp's slot-lint for the game's classes here: it fails on
a numbered index into one of the slot arrays (`game/src/test/resources/slot-lint/slot-arrays.txt`) unless
the line is marked `TODO-SLOT` and listed in `slot-todo.txt` (both copied from the decomp's `mappings/`).

## Platform (data files)

| File | Method | What | Why |
| --- | --- | --- | --- |
| `GameLib.java` | `openResource(String)` | `"".getClass().getResourceAsStream(path)` became `unleashed.port.Port.host().openResource(path)` | The game's data files are not in the port's jar/APK (no game data is shipped); the platform reads them from the player's own copy of the game. |

## Clock

**What it does.** Nothing on Android: every time the game reads the clock or sleeps, it now asks the
shim's `unleashed.port.Clock`, which is exactly `System.currentTimeMillis()` and `Thread.sleep(ms)`
unless a test runner installs another source. The desktop runner's `--fixed-clock` installs a virtual
clock that only moves when the game sleeps (`desktop/.../FixedClock`), so a script gives the same
frames, byte for byte, every run (the regression test relies on it).

**Every time source the game uses** (found with `grep currentTimeMillis|nanoTime|Thread.sleep|Random`;
each line is marked `// PORT (clock)`):

| File | Where | What it is |
| --- | --- | --- |
| `GameLib.java` | constructor (`lastUpdateTime`), `resume` (frame timers), `paintFrame` (the 4 s stall check, the frame time `frameDeltaMs`, the smooth-mode tick test) | the frame clock |
| `GameLib.java` | `run` (the 62 ms sleep, the 1 ms sleep while paused, `FrameRate.applyRequested`), `runSmoothFrame`, `drawInBetweenNow` | the loop's pacing |
| `GameLib.java` | `startGameLoop` | the seed of the game's only `Random` (`GameLib.random`, read through `getRandomInt`): seeded with the time, so a fixed clock also fixes it |
| `Game.java` | music start (`musicLoopStartMs`), the music loop restart (and its 10 ms sleep, which runs inside a paint) | the music loop |
| `Game.java` | two `(time & 512) != 0` blinks (the "press 5" prompts), one unused call after `drawLevelAndHud` | blinking |
| `ExtrasHooks.java` | the event detection's timestamp, the ghost's interpolation alpha | extras |
| `AdvanceHooks.java` | the time handed to the Advance stage's `frame` | Advance mode |

`FrameRate.java` takes its time as arguments (from the calls above) and reads no clock itself. The
advance module reads no clock (its stage gets the time from `AdvanceHooks`) and has no random numbers.
The shim's own time uses go through `Clock` too: the age of an unserviced repaint request (`Canvas`)
and RecordStore's last-modified time.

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

## Widescreen

The original screen is 176 x 220. The port runs at a width the platform picks, kept between 176 and
528 (`GameLib.MAX_SCREEN_WIDTH`), with the height fixed at 220. On a 176-pixel screen every change below
does nothing, and the picture is the same as the original's (checked pixel by pixel against the retail jar
in FreeJ2ME on the menu screens). Tested at 176, 300, 391, 489 and 528 wide.

The idea: the level view gets wider and shows more of the level. The game's camera logic and the boss logic
still work on the original 176-pixel view, which sits inside the wider picture, so the game plays the same.
The HUD and the menu bars are spread to the screen edges by repeating columns that are the same all the
way down (no pixel is stretched). Menus and dialogs are centered.

### Screen size

| File, method | What | Why |
| --- | --- | --- |
| `GameLib.startGameLoop`, new `chooseScreenWidth`, `BASE_SCREEN_WIDTH`, `MAX_SCREEN_WIDTH` | The screen width comes from `Canvas.getWidth()`, kept within 176 to 528 (176 if the canvas reports 0 or less). The height stays 220. | The original fixed the size at 176 x 220. The platform picks the width (the shim reports it from `getWidth()`). |
| `GameLib.sizeChanged` | Does nothing (the original recorded the new size). | The level view, the tile buffers and the actor lists are sized from the width when they are made. A size change while the game runs would leave them out of step. |
| `Game`, new helpers at the end of the class (`wideExtra`, `wideCenter`, `scaleToWidth`, `BASE_WIDTH`) | How much wider the screen is than 176, the x offset that centers a 176-pixel layout, and a size scaled by width / 176. | Used by all the changes below. All of them give the original values on a 176-pixel screen. |

### Camera and level view

| File, method | What | Why |
| --- | --- | --- |
| `Game.logicCameraX` (new), `updateLevelFrame`, `updateFollowCamera`, the checkpoint save and restore (`savedCameraState`), task start (`taskCameraXFixed8`) | The camera code now computes `logicCameraX`: the camera the original would have, for its 176-pixel view (`BASE_WIDTH` in place of `viewWidth`, upper bound `cameraMaxX + wideExtra()`). Checkpoints and cutscene cameras store this camera too. | It keeps the camera logic the same as the original's: look-ahead, smoothing, bounds and cutscene camera moves. |
| `Game.updateWideCamera` (new), called from `updateLevelFrame` and `updateFollowCamera` | Makes `cameraX`, the camera of the picture: centered on the original view and moved further in the running direction (`cameraLeadX * extra / 176`), so the player stays at the same part of the screen as in the original. It is kept within the camera bounds and the map. A camera region narrower than the screen (`cameraMaxX < cameraMinX`) is centered. It also fills `logicViewRect`. | The wider picture shows more of the level with more look-ahead in a speed game, and never past the level's edges. |
| `Game.logicViewRect` (new); `Actor.updateBossFlyBy`, `updateScrollingBoss`, `updateScrollingBossEncounterStates`; `Player.keepInsideUpdateRect` | These use `logicViewRect` (the original 176-pixel view) in place of `updateRect`. | Boss movement and the "keep the player on screen" rule in boss fights stay as in the original. `updateRect` is now the whole wider view, and the rest of the game uses it, so actors become visible, are updated and leave the screen where the wider picture shows them. |
| `Actor.updateScrollingBoss` (arena edges `params[SCROLL_BOSS_ARENA_LEFT]`, `[SCROLL_BOSS_ARENA_RIGHT]`), the boss's `params[SCROLL_BOSS_GRAB_MARKER_X]` (state 17), `params[SCROLL_BOSS_DROP_X]` (state 27) | Worked out from `Game.logicCameraX` and the 176-pixel view width. | These are boss logic positions relative to the screen; they stay the same as the original's. |
| `Actor.drawActor` (player, while the final boss is in state 17: the target marker, `sprites[35]` anim 0) | Clipped to where the original 176-pixel view is in the picture (x from `logicCameraX - cameraX`, 176 wide). | The boss stores the marker's x as `params[SCROLL_BOSS_GRAB_MARKER_X]`, relative to the camera, and the original then subtracts the camera again when drawing it, so it lands at the player's x minus twice the camera: usually left of the original screen, so the original never showed it. In widescreen that place is inside the picture (at 489 wide: x 88, left of the original view at 142-318; on 176 it is at -54). Clipped, it shows exactly as much as on the original's screen. Checked with a test-only build that forced the grab attack (desktop runner, 176 and 489). |
| `Game.updateLevelFrame` (`nearRect`) | The margin around the view in which actors are updated is the original's 123 pixels (`BASE_WIDTH * 70 / 100`) instead of 70% of the view width. | Actors start moving at the same distance from the screen edge as in the original, also vertically. |
| `Game.updateFollowCamera` (linked actor) | The "far from the linked actor" distance is `BASE_WIDTH / 5`, not the screen width / 5. | Part of the original camera logic. |
| `Game.parseLevelActorData`, the reset after a level (`activeActors`, `actorDrawList`), `addLevelActor`, `addActiveActor`, `insertActorInDrawOrder` | The level actor list (50), actor pool (40), active list (30) and draw list (25) are scaled by width / 176; the limits checks use the array lengths. | More actors are on a wider screen at once; with the original sizes some would not be spawned, updated or drawn. (At 528 the pool is 120, within the `byte` slot numbers.) |
| `Game.drawLevelAndHud`, new `blankOutsideMap` | Blacks out view columns left and right of the map. | For a map narrower than the screen (no retail level is: the narrowest is 992 pixels). |
| `Game.drawLevelAndHud`, new `drawArenaWalls` (with `findWallBlock`, `groundFill`, `drawWallBlock`, `drawBlockOnce`); `Entity.hasTile`, `drawTileAt` (new) | While a camera region holds the player (`activeCameraRegionActor` in state 1: the boss arenas and other locked areas) and the wider picture shows past its limited edges (`cameraMinX`, `cameraMaxX + viewWidth`), that part is drawn as a wall: the arena's ground fill (layer 1's tiles under the floor's top row, 4 columns inside the region) repeated from the floor up and from the edge out, and on it, once and at its own height, the bigger of the level's own wall blocks near the region (solid, drawn tiles above the floor within 40 columns past either edge: the lion pillar in the Apotos boss, the tower in the final boss). With no ground fill the block is repeated; with neither, the part is blacked out. From the top of the view to its bottom (with the MOBILE HUD, the whole height). | In the original the region is never narrower than the screen, so its edges were the screen's. In a wider picture the level beyond them (in the Apotos boss: open floor up to the lion pillar; in the final boss: the road) showed, while `Actor.enforceHorizontalCameraBounds` stops the player 24 pixels inside them: an invisible wall. Only the picture changes: the region, the camera, the player's bounds and the boss logic are the original's (checked on the desktop runner at 484 wide: the same player and boss positions frame by frame as before the change). |

Already following the view width in the original, so not changed: the tile layer buffers (`Entity.loadLayer`,
`drawLayer`), the spawn and cull distances (`scanLevelActors`, `cullDistantActors`, `Actor.updateVisibility`),
camera regions and their player bounds, the parallax sprites, letterbox bars and the screen overlay.

### HUD

| File, method | What | Why |
| --- | --- | --- |
| `Game.paintHud` (new), `paintSpread`, `paintClippedPiece`, `paintRepeatedColumns` (new); `drawLevelAndHud` | The HUD is painted in three bands. Top bar: the lives stay at the left, the timer frame goes to the middle, the end cap to the right; the gaps repeat layout columns 32-39 and 128-135. Bottom bar: the ring counter stays left, the right end (and the boss label) goes right, the meters get longer from column 64 (boss HUD: from columns 64 and 112, so both short meters grow by half); the gaps repeat columns 48-63 and 96-111. The middle band (the countdown gauge) stays at the left. | HUD pinned to the edges of the wide screen, without stretching pixels. The cut columns are ones that are the same in every HUD animation drawn there (checked on renders of every HUD animation on a plain background). |
| `Game.drawLevelAndHud` (timer, meters) | Timer text and its background move by half the extra width. The speed meter (125 px, boss 80), boost meter (122), the boss fight's player meter (37) and boss meter (37) fill lengths and clips grow with the meters' new length. | The values and the meters line up with the spread HUD. Only the drawing changes; the values the meters show are the same. |
| `Actor.drawScoreboardOverlay` | The scoreboard's x positions (`params[ZONE_SCOREBOARD_X]`, `params[ZONE_BANNER_X]`, for the 176 screen) are centered. | Centered on the wide screen. |

### Menus, dialogs, story, results, loading

| File, method | What | Why |
| --- | --- | --- |
| `Game.drawTitleArt` (new), `paintFlippedPiece`, `dimWideSides`; title, `drawMenuBackground`, ending | The title picture is centered. The sides show the picture without the logo (anim 1) mirrored, so it carries on from the picture's edges, under a black layer that gets darker further out (alpha 0x90 next to the picture, up to 0xF0). | Backgrounds fill the wide screen without stretched pixels or garbage. The dark fade keeps the mirrored copies from competing with the picture. |
| `Game.paintMenuBar` (new); all title bars, bottom bars and panel bars (menuSprites anims 0-3) | Spread across the screen: columns from 100 on go to the right edge, the gap repeats columns 84-99 (these bars are the same from column 28 to 146). | Menu bars span the whole width. |
| `Game.runStatePhase` dialogs (`fillClippedRect`/`drawRect` of the panel), level results panel (`fillClippedRect(0, 62, ...)`) | The panel is the screen width instead of 176. | Panels span the width like the bars around them. |
| Dialog bars (`paintMenuBar(g, 2/3, ...)` in the dialog code) | Drawn at y 94, written as `BASE_WIDTH + 12 >> 1`. | The original computed this y from the screen width (`getScreenWidth() + 12 >> 1`); on a wider screen the bars would move down. |
| Loading screen (`runLoadingPhase`): bar outline, bar fill clip, percentage background; results labels (`TEXT_TIME_BONUS` ...); stage select tabs (`drawStageGroupTab` calls); emerald slots (`slotX`, `rewardSlotX`) | Fixed x positions get `wideCenter()` added. | Centered with the rest of the screen. |
| `Game.drawLevelAndHud` (task dialog), `showTaskDialog` | The cutscene dialog box grows to the screen width (step `(width - 48) / 7`, 18 on the original) and opens left of the speaker past the screen's middle (`> width / 2`, was `> 88`). | The text is already wrapped to the screen width, so the box has to be as wide. |

Text that the original wraps to the screen width (story, loading tips, ending, cutscene dialogs, credits) now
wraps to the wider screen; the yes/no dialogs keep their 156-pixel wrap.

### For the platform

- The shim must implement `Canvas.getWidth()` (`Displayable.getWidth`), and `Graphics.drawRegion` with
  `TRANS_MIRROR` and `Image.createRGBImage` with real alpha blending (partial alpha, used for the dimmed
  sides). The first is new to the game's API list; the other two were already used.
- Pick the width so the screen fills the display at 220 lines: `round(220 * displayWidth / displayHeight)`,
  e.g. 391 for 16:9, 489 for 20:9; anything from 176 to 528 works (wider is cut to 528). The height must be 220.
- The width is fixed when the game starts (`startGameLoop`); changing it needs a restart.

## Enhancements

Optional changes to how the game plays, chosen in the launcher's Options ("Enhancements"), all off by
default. With an option off, the game does exactly what the original does: each hook below either
returns the original's value or only changes the hook class's own counters, which the game never reads.

The options live in `Enhancements.java` (new). The app sets them by reflection before the game starts
(`Class.forName("Enhancements").getMethod("setFasterSpinDash", boolean.class).invoke(null, true)`);
desktop and FreeJ2ME runs can use the system property `unleashed.fastspindash=true`.

### Faster spin dash

**The original.** Crouching from standing (`ANIM_CROUCH`, then `ANIM_SPIN_DASH_CHARGE` while down is
held) and letting go launches a spin dash at `SPIN_DASH_SPEED` (4076/256 px per update, about 16 px),
through `applyMeteredSpeedBoost` (one unit of boost energy), however long it was charged. Crouching while
already moving rolls instead, with no launch speed.

**With the option.** Each update the charge is held adds 292 to the launch speed, up to 5824
(`MAX_SPEED_BOOST`, the boost's top running speed, about 23 px per update; reached after 6 updates of
charge, about 0.4 s after the charge pose shows). A quick release still launches at the original 4076.
The cap keeps the speed where the game's own friction and top-speed rules apply as usual (above
`maxMoveSpeedFixed` the ground friction does nothing), and it stays below `BOOST_SPEED` (7168), which
`applyMeteredSpeedBoost` treats specially at zero energy.

| File, method | What | Why |
| --- | --- | --- |
| `Enhancements.java` (new) | The options, the charge counter and the launch speed. | Keeps the new code out of the decomp's files. |
| `Player.java`, ground state update (crouch finished, `setAnim(ANIM_SPIN_DASH_CHARGE)`) | Calls `Enhancements.spinDashChargeStarted()` (resets the counter). | Start of the charge. |
| `Player.java`, ground state update, `case ANIM_SPIN_DASH_CHARGE` | Release: `applyMeteredSpeedBoost(Enhancements.spinDashSpeed(SPIN_DASH_SPEED))` (the argument itself when off). Still held: `Enhancements.spinDashCharging()` (counts only when on). | The launch speed. |

**Checked (desktop runner, first stage, temporary logging since removed).** Off: launch 4076, then
3908, 3740, ... per update while rolling, the same as before the change. On, with down held 1.5 s:
launch 5824, then 5656, 5488, ... (the same friction of 168 per update). On, held 0.5 s (one update
of charge): 4368.

## Status for the second screen

The Android app's second screen (Retroid Pocket Duo) shows the stage's map, the player's place, time,
rings and lives. The game reports them through the shim's `unleashed.port.StageStatus` (not MIDP; see
docs/SHIM.md) after each update. The hook only reads the game's state, and does nothing unless the
platform has set `StageStatus.listener` (the app sets it only while a second screen is shown).

| File, method | What | Why |
| --- | --- | --- |
| `StatusReport.java` (new) | Fills a `StageStatus` from the values Game passes and from `Actor.player` (`params[Player.P_RINGS]`, `params[Player.P_LIVES]`, `xFixed`/`yFixed` position), the stage size from the map size in tiles, the stage title from `GameLib.getText` (only when the title changes); active in `STATE_LEVEL` and `STATE_PAUSE_MENU`. Passes the game's collision array itself (read only, never copied or changed). | Keeps the new code out of the decomp's files. |
| `Game.onFrame` | After `runFrame`, if `StageStatus.listener != null`: `StatusReport.report(gameState, levelIndex, levelTitleTextIds[levelIndex] or -1, levelElapsedMs, collisionTileData, mapWidthTiles, layerHeightTiles)`. | Game's private fields are passed in, so no field's access changes. |

Only on updates (16 a second, also in smooth mode, where the in-between frames do not call `onFrame`).

## Werehog touch buttons

The Android touch controls show 1 and 3 (the Werehog's jumps up-left and up-right, as his help
text names them) only while he is played. The game tells them through the shim's
`unleashed.port.TouchHints` (not MIDP). Read only: nothing in the game changes.

| File, method | What | Why |
| --- | --- | --- |
| `Game.onFrame` | After `runFrame`: `TouchHints.werehogInPlay = gameState == STATE_LEVEL && !AdvanceHooks.active() && Actor.player != null && Player.hasAbilityFlag(4)` (ABILITY_GRAB, which only the Werehog has). | The platform can't see which character a stage uses. |

## Extras

Optional extras players asked for (what each does and why: `docs/EXTRAS.md`). Every one is off by
default; its switch is a field of `unleashed.port.Extras` (shim), which the platform sets before the game
starts (Android: the launcher's EXTRAS screen; desktop: `-Dunleashed.extras=...` or the script command
`extras`). Each hook below does nothing unless its switch is on, so with every extra off the game runs as
before. The code behind the hooks is in `ExtrasHooks.java` (new) and in new `extras...` methods at the end
of `Game`. The hooks only read the game's state, draw over the picture or play sounds; the exceptions,
which change progress the way playing would, are listed as such.

| File | Method | What | Switch |
| --- | --- | --- | --- |
| `Game.java` | `runStageIntroPhase` (enter), new `extrasSkipNightStages` | In story mode, a Werehog stage about to start counts as cleared: its emeralds are given (as the reward screen would), the next stage is unlocked (as the results would), `selectedStageGroup` follows, and the next day stage's intro opens instead. The save then holds exactly what clearing the night stage writes. **Changes progress** (the way playing the stage would). | `skipNightStages` |
| `Game.java` | `initializeStageSelectionMenu`, new `extrasGreyNightStageRows` | Story and Time Attack stage lists: Werehog stage rows get the game's own disabled flag (greyed, the cursor skips them; rows keep their places). The cursor is moved off a greyed row. | `skipNightStages` |
| `Game.java` | `initializeStageSelectionMenu`, `runStageSelectPhase` (enter), `runTimeTrialSelectionPhase` (enter), `runMainMenuPhase` (enter), new `extrasHighestUnlockedLevel`, `extrasUnlockedRewardBits` | The menus read the last stage and every emerald instead of `highestUnlockedLevel` and `unlockedRewardBits` (the effect of debug code 77#: every stage in Continue and Time Attack, the Time Attack entry). Progress itself is not changed. | `unlockAllStages` |
| `Game.java` | `runMainMenuPhase` (enter), new `extrasUnlockAllOnMainMenu` | On a profile that never started a game (`levelIndex` -1), sets `levelIndex` to 0, so Continue (the stage selection) shows, as New Game would. | `unlockAllStages` |
| `Game.java` | `loadLevelStep` (step 1) | Playing a stage beyond the real progress doesn't raise `highestUnlockedLevel`, so switching the extra off gives the old progress back. | `unlockAllStages` |
| `Game.java` | `runPauseMenuPhase` (update) | Restart restarts at once: the same code as answering yes to "try again?". | `quickRestart` |
| `Game.java` | `runLevelPhase` (update) | Calls `ExtrasHooks.afterLevelUpdate` after each update: compares the player's rings, state, state bits and animation, the stage's enemy and item counters and the boost test with the previous update, and reports sound effects (`Extras.sfx`; only if the player chose sound); records the Time Attack ghost. | `soundEffects`, `ghostRun` |
| `Actor.java` | launcher contact (next to the original's empty `playGameSound(1, -1, false)`) | `ExtrasHooks.onLaunched()`: the spring sound. | `soundEffects` |
| `Player.java` | `drawActor` | `ExtrasHooks.beforePlayerDrawn(this)` just before Sonic is drawn: the boost aura (glow and after-images, while the original's lightning streak is drawn) and the Time Attack ghost, both behind him, at the interpolated positions of the frame. | `boostAura`, `ghostRun` |
| `Game.java` | `drawLevelAndHud` | `ExtrasHooks.drawLevelOverlay()` in level play, before the cutscene dialog box: the best time for the first 4 seconds of a Time Attack run. | `bestTimeBanner` |
| `Game.java` | `onLevelCompleted` | Time Attack: `ExtrasHooks.onTimeAttackFinished` keeps the run as the stage's ghost if it beat the ghost's time (own record stores `xghost0` to `xghost7`; the game's `sn` store is not touched). | `ghostRun` |
| `Game.java` | new `extrasSoundEnabled`, `extrasTimeAttack`, `extrasBestTime`, `extrasFormatTime`, `extrasLevelTimeMs` | Read-only accessors for ExtrasHooks (the fields are private). | |
| `ExtrasHooks.java` (new) | whole class | The extras' code: stage order, event detection, silhouettes (Sonic's frame drawn into a scratch image over two key colors, tinted, cached per frame), the ghost's recording, store and playback. | |
| `game/build.gradle` | | JUnit for `game/src/test` (the stage order and the event detection). | |

## Advance mode

The day stages (levels 0, 2, 3 and 5) can run on the Advance engine (module `advance`, docs/ADVANCE.md)
instead of the original code. The switch is `unleashed.port.Gameplay.advance` (shim; default on), which the
platform sets before the game starts (Android: the launcher's OPTIONS > GAME > GAMEPLAY row, prefs
file `gameplay` key `mode`; desktop: `--gameplay advance|classic|debug` or `-Dunleashed.gameplay=...`). With
it off, and always for night stages and bosses, every hook below does nothing and the game is unchanged.

The original still loads the level as usual, so its music, HUD sprites, results, saves, emerald rewards, story
order and Time Attack records stay in charge. Only level play is replaced: while an Advance stage runs, the
original's level update is skipped, the frames are drawn by the Advance stage, and its time, rings, lives and
position are copied into the original's player after each update (results, second screen, saves). The code
behind the hooks is `AdvanceHooks.java` (new) and new `advance...` methods at the end of `Game`; the game only
knows the shim interface `Gameplay.DayStage`, found by name (`unleashed.advance.game.AdvanceFactory`), so a
build without the advance module plays Classic.

| File | Method | What |
| --- | --- | --- |
| `Game.java` | `runLevelPhase` (enter) | `AdvanceHooks.onLevelEnter`: a day stage in Advance mode starts the Advance stage (with the player's lives and the sound choice). In the original pacing (16 fps) the loop is put in smooth mode at 60 fps while it runs (the Advance engine updates 60 times a second); put back when the level is left. |
| `Game.java` | `runLevelPhase` (update) | `AdvanceHooks.levelUpdate`: when it handles level play, `updateLevelFrame` and `ExtrasHooks.afterLevelUpdate` are skipped (the music keeps playing through `ensureLevelMusic`). It copies the Advance numbers into the game (`advanceMirror`), opens the Advance pause overlay after a resume (`GameLib.justResumed`), or, with MENUS: NEW, the game's pause menu when the frozen stage asks for it (`takePauseRequest`, `Game.advanceOpenPauseMenu`, docs/ADVANCE.md "Pause with MENUS: NEW"), and on the Advance result calls the original's `onLevelCompleted` (after `advanceScore`: enemies and item boxes for the trick bonus), `onLevelFailed`, or the main menu (`advanceQuitToMenu`, as the pause menu's quit). |
| `Game.java` | `drawLevelAndHud` (start) | `AdvanceHooks.drawLevel`: the Advance stage is drawn instead of the level (behind the results and the failed dialog too); in level play in smooth mode nothing, as the in-between frame follows at once. |
| `Game.java` | `drawsInBetween`, `drawInBetween` | While the Advance stage plays, every display frame is one of its frames (`AdvanceHooks.drawInBetween`, then the soft key labels), timed by the display rate. |
| `Game.java` | `keyPressed`, `keyReleased` | `AdvanceHooks.key`: the Advance stage reads the MIDP key codes itself (docs/ADVANCE.md, "Runner", keys). |
| `Game.java` | `unloadLevelStep` | `AdvanceHooks.release`: the level is left; the Advance stage ends and the frame rate is put back. |
| `Game.java` | `runPauseMenuPhase` (RESTART: "try again?" yes, and quick restart) | `AdvanceHooks.restartFromPauseMenu()` after the original's `restartLevelState`: an Advance stage starts again too (only reached with MENUS: NEW; nothing without an Advance stage). |
| `Game.java` | new `advanceOpenPauseMenu` | Opens the pause menu as `updateLevelFrame`'s pause check does (`hasAutoPaused`, keys cleared, STATE_PAUSE_MENU). |
| `Game.java` | new `advanceInLevelPlay`, `advanceMirror`, `advanceScore`, `advanceQuitToMenu` | Accessors for AdvanceHooks (the fields are private). |
| `AdvanceHooks.java` (new) | whole class | The hooks' code. |

Not used while an Advance stage plays (they read the original's level update): the original's task dialogs, the
Classic Time Attack ghost and best-time banner, and the extras' sound detection. The Advance stage has its own:
it shows the level tasks' dialogs itself, reports its sound effects to `Extras.sfx`, and draws the best-time
banner and its own ghost (docs/EXTRAS.md). For the banner `AdvanceHooks.onLevelEnter` puts the stage's best Time
Attack time (`Game.extrasBestTime`, `extrasFormatTime`) into `Gameplay.timeAttackBestMs` / `timeAttackBestText`
before it starts the stage.

## Level fixes (always on; the only change to the original levels)

`unleashed.levelfix.LevelPatches` adds a few records to an original level when its data is read: in the Classic
game (`GameLib.readPackEntry`), the Advance engine (`unleashed.advance.stage.Pack`). Each fix is
our own data and only applies to the exact original entry (checked by size and CRC32), so another version or an
edited stage is never touched. Appended records keep every original record's index (saves are unaffected).

| Fix | Level | What and why |
| --- | --- | --- |
| F-ART8 (owner, 2026-12-21: "he's supposed to go up not under it") | Chun-Nan act 1 (pack 12, actor entry 8) | Under the vine that ends on the bridge to the ramp and the dragon loop, the level has a collision floor that isn't drawn (tile row 17, y 272, x 2548-3104), 13 px under the vine. A player who comes off the vine lands on it, runs under the bridge and the ramp and is stuck in the pocket under the ramp (x 3013, a wall at 3024): in the original code too (Classic) and in Advance. The fix adds one ground path, an incline from that floor up onto the bridge: (2812, 272) - (2840, 258) - (2856, 256), kind 0, no segment flags, ids 900-903. Running right on the hidden floor, Classic attaches to it (the move crosses it) and Advance walks up its one-way band; both then go up the ramp to the loop. Nothing is drawn for it. Riding the vine (the normal route) never touches it: frame hashes of the whole Chun-Nan 1 regression run (4687 frames Advance, 1654 Classic) are identical with and without the fix. Tests: `LevelPatchesTest` (game), `RampFixTest` (advance). `-Dunleashed.levelfix=off` turns the fixes off for comparisons. |

## VERSION: CLASSIC / MOBILE (docs/ART.md)

The player can draw the game with the art of their own 240x320 jar (Sonic Unleashed v1.2.5). Off by default
(CLASSIC) and always off without that jar; then every hook below does nothing and the game is unchanged.
Only drawing changes, except the rings lost to a hit (below): levels, timing, frame counts, bounds and hitboxes
stay v1.2.9's (the Classic sprite is still loaded and used for all of them).

| File | Method | What |
| --- | --- | --- |
| `Sprite.java` | `load` | After parsing, `HdArt.bindClassic(data)` finds the 240x320 art for this sprite (by payload CRC32, `unleashed.hdart.ClassicIds`); null without a jar. |
| `Sprite.java` | `paintAFrame`, `paintFrame` | When MOBILE is on and the sprite has a binding, the binding draws the v1.2.5 frame (scaled to the Classic size) and the Classic drawing is skipped; when the binding has nothing for that animation or frame it returns false and the Classic art is drawn. Measuring (bounds, `g == null`) always uses the Classic sprite. |
| `Sprite.java` | `decodePixels` | The 3000-pixel decode buffer grows when a module is bigger (v1.2.5 modules are; v1.2.9's never are, so Classic is unchanged). |
| `Sprite.java` | new `hd...` methods and fields at the end | Read-only accessors for `HdArtBridge` (the fields are private). |
| `HdArtBridge.java` (new) | whole class | Loads v1.2.5 sprites with this Sprite class and draws their frames for the art switch and the extractor. |
| `Entity.java` | `drawLayer`, new `drawHdLayer`, `hdBackgroundDrawn` | MOBILE: layer 0 is v1.2.5's painted background (`unleashed.hdart.MapObjects.drawBackground`); layer 1 is then drawn straight to the screen (the original's unbuffered path), because layers 0 and 1 share one opaque buffer; the buffer is marked out of date so CLASSIC redraws it whole. Without MOBILE nothing changes. |
| `Player.java` | `drawActor` | MOBILE: while boosting, v1.2.5's boost aura is drawn behind Sonic in place of the lightning streak (`HdArt.boostAura`); CLASSIC draws the streak as before. |
| `Game.java` | `runLevelPhase` (enter) | `HdArt.enterLevel`: starts MOBILE's animation clock for the level. It only feeds that clock (own-clock animations run on level time, so they stop when the level does); nothing changes in CLASSIC. |
| `Game.java` | `runLevelPhase` (update) | `HdArt.levelUpdate`: moves that clock on by the time since the last level update. Only feeds MOBILE's animation clock; nothing changes in CLASSIC. |
| `Game.java` | `drawLevelAndHud` (HUD step), new `paintMobileHud` | HUD = MOBILE (docs/ART.md): `paintMobileHud` replaces the Classic HUD step. It advances the level clock (and its 9:59 cap) and caps the rings at 999 exactly as that step does, skips both during a cutscene dialog as that step does, and hands the values the Classic HUD would show to `unleashed.hdart.MobileHud`, which draws the 240x320 HUD. With HUD = CLASSIC (default without the jar) the Classic step runs unchanged. |
| `Game.java`, `Entity.java` | `drawLevelAndHud` (level drawing), `fillViewOverlay`; new `Entity.bandTop` / `bandBottom`, `drawLayerDirect`, `drawReachableRows`, `rowReachable`; `drawHdLayer`; `MapObjects.drawBackground` (band overload) | HUD = MOBILE only: the stage is also drawn in the 16-row bands above and below the level view, so the 240x320 HUD hangs over the picture as on that build, and fades cover the bands too. Where the ground's map ends inside the bottom band, `drawReachableRows` carries its last row on down to the screen's edge (the original's bottom bar covered the rows past the map). Drawing only: the camera, the view size and the updated area are unchanged. With HUD = CLASSIC every path is the original's (the bands are 0). |
| `Sprite.java` | `hdCharFrame`, `hdCharAdvance`, `hdSpaceWidth` (new, at the end) | Read-only font accessors for `HdArtBridge.loadFont` (the 240x320 fonts for the MOBILE HUD). |
| `Game.java` | `unloadLevelStep` | `HdArt.leaveLevel`: the level is left; menus go back to the wall clock. Only feeds MOBILE's animation clock; nothing changes in CLASSIC. |
| `Player.java` | `scatterRingsOrUseProtection`, `stages125ScatterRings` | **Rings lost** (the one change to play, not drawing): with MOBILE a hit loses the rings as the 240x320 build does, every ring on its own, each worth one back (`stages125ScatterRings`: rings of up to 18, 20 degrees apart, at most three; its speeds x 4/5 in this game's pixels). The 176x220 build throws one ring that gives all of them back, which players of the 240x320 art took for a bug (it is not: see "Ring loss and drown warning"). CLASSIC keeps that single ring unless RING LOSS: SCATTER is chosen, which uses the same 240x320 pattern; ring rewards (`rewardRings` > 0) are unchanged in all cases. Test: `RingLossRunTest` (desktop). |

## Ring loss and drown warning (GAME tab options)

Two rows in the launcher's GAME tab (Android OPTIONS, PC SETTINGS), under FAST SPIN DASH, and in the game's
own OPTIONS page with MENUS: NEW (PLAY: RINGS, DROWN). Both are off by default, so the game is the original's;
they live in shim `unleashed.port.GameOptions` (set by the platform before the game starts, stored as ints
0 / 1 in `enhance` / `ring_scatter` and `drown_warning`; desktop runs: `-Dunleashed.options=ringScatter,drownWarning`
or the script command `options`).

**RING LOSS: ONE RING / SCATTER.** The 176x220 original (v1.2.9) really does lose the rings of a hit as one
ring: checked on the player's own jar (its own classes run on the shim, a hit holding 20 rings on Chun-Nan
act 1) and in its bytecode. The jar's ring-loss method (our `Player.scatterRingsOrUseProtection`) works out
`rings / 5` ring actors (one to three) and then sets the count to 1 whenever it is called for a hit
(`rewardRings == 0`), throws that one ring (unique id 29999) and keeps the ring count in a static
(`scatteredRingRecoveryCount`); collecting it adds that whole count back (`Actor`'s collectible update, id 29999).
The run showed one thrown ring, no other ring actor, and 20 rings back when it was collected. Every hit goes
through that method (its only other caller is the ring-reward object, which throws up to three rings worth 5
each), so it is not an emulator error. The 240x320 build (v1.2.5) throws every ring on its own instead.
SCATTER (Classic gameplay, VERSION: CLASSIC) uses the 240x320 build's pattern, as MOBILE always does
(`stages125ScatterRings`: up to 18 rings a circle, 20 degrees apart, each worth one; with 20 rings: 18 thrown).
Advance gameplay scatters its own way (up to 32, SA2-style) whatever this row says.

**DROWN WARNING: OFF / ON.** The original shows only the small cyan air bar under TIME (`params[Player.P_AIR_LEFT]`, 20000 =
30 s, drained by two thirds of the frame time in `Player.updateTimedRegionCountdown`) and drowns Sonic with no
other warning. ON: in the last 12 s of air a countdown 5, 4, 3, 2, 1, 0 (a number every 2 s, as the classic
games count down) above Sonic, in the game's own font (fontSprites[0], palette 0) inside a small dark bubble
(menu colours; the border turns yellow on 0), whole pixels. No sound: the 176x220 game has no sound effects
(its effect calls all pass "no sound"), and its only short sound (the menu confirm) plays on the music
channel and would stop the stage music; the port's own chip effects have nothing that reads as a warning.

| File, method | What |
| --- | --- |
| shim `unleashed/port/GameOptions.java` (new) | The two switches, `drownDigit(air, full)` (the number for an air level, or -1), the bubble. |
| `Player.java`, `scatterRingsOrUseProtection` | `HdArt.active() || GameOptions.ringScatter` -> `stages125ScatterRings` (a hit only). |
| `ExtrasHooks.java`, new `drawDrownWarning` (from `drawLevelOverlay`, end of the level drawing) | The Classic warning (the 240x320 stages too); `lastDrownDigit` for desktop tests. |
| advance `AdvanceStage.java`, new `drawDrownWarning` (from `draw`) | The Advance warning, from the engine's own air (same 20000 scale). |
| `unleashed/menus/OptionsPage.java`, `PortSettings.java` | PLAY rows RINGS (ONE / SCATTER), DROWN (OFF / WARN), applied at once. |
| launcher `Launcher.gameOptionRows`, `PrefKeys`; PC `PcScreens.game`, `PcGame`; Android `Settings`, `GameActivity` | The launcher rows and applying them at start; the bug reports list them. |

Tests: `GameOptionsTest` (shim: the numbers for each air level), `RingLossRunTest` (desktop, Apotos 1: SCATTER
throws 18 rings, ONE RING the original's one), `DrownWarningRunTest` (desktop, Apotos 1's water: off draws
nothing, on draws 5 with about 11 s of air left, then 4, 2, 1, 0 as it runs out), advance
`AdvanceStageTest` (the warning under water on the Advance engine), `OptionsPageTest` / `PortSettingsTest`
(the rows). With both off the Classic regression hashes are unchanged (`ClassicRegressionTest`).

## Button prompts (docs/KEYS.md)

Off (BUTTON PROMPTS: ORIGINAL, and every desktop or regression run unless `-Dunleashed.prompts` is given) the
game draws exactly what it did. On, these PORT lines change what is shown, never what is pressed:

- `GameLib.getText` passes each text through `unleashed.port.KeyPrompts.text(id, text)`: only the texts
  that name keys (63, 98, 185-196) change, their key numbers replaced by prompt characters.
- `Sprite` (font): a prompt character (private-use range U+E000-U+E0FF) is measured, wrapped and drawn as
  its glyph picture (`unleashed.port.PromptArt`), centred in the text line.
- `Game.drawSoftKeyLabels`: the soft-key labels get the bound control in front (`KeyPrompts.softKey`).
- The stage dialogue's "5 >>" goes through `KeyPrompts.keyText`.
- The trick signs (sprite 7/22, marked `keyHintDigits` when loaded): their key-number modules (the first 12,
  "134567890#*2") are drawn as the player's control (`KeyPrompts.drawSignKey`). VERSION: MOBILE draws the
  240x320 build's own signs through its art binding, which this hook does not reach: they keep their numbers.

## Settings in game

The launcher row **MENUS: ORIGINAL / NEW** ("settings in game"; Android: OPTIONS, MENUS; PC: SETTINGS,
MENUS; ORIGINAL by default, stored as `enhance` / `settings_in_game`) puts the port's settings in the game's own menus (NEW). With
ORIGINAL (off) every hook below does nothing (or returns false, so the original code runs) and the menus are the
original's: the Classic regression runs `menus-176` and `pause-176` (the pause menu: every row, SOUND
off and on, HELP, a question, resume) give the same frames with the switch off, and `lv1-176` (main menu,
New Game, a stage) gives the same frames with it on (`ClassicRegressionTest`). The switch is
`unleashed.port.InGameSettings.enabled` (shim), set by the platform before the game starts; desktop runs
use `-Dunleashed.ingame=on` (and `-Dunleashed.ingame.touch=on` to show Android's TOUCH row).

NEW (on):

- **OPTIONS** (main menu) is a new page over the dimmed title art: the menu bar titled OPTIONS, yellow
  section headers (font palette 4) and two-part rows drawn with the game's Time Attack row frames
  (menuSprites anims 19 / 20 / 21: label in the blue part, value in the white part; the selected row is
  drawn over a normal one, because the 240x320 build's selected frame has a see-through right part (the
  title art showed through the value) and the 176x220 one a 1-px see-through column there; the selected row shows
  `<value>`, Left and Right change it, SELECT flips an on/off row). SOUND: SOUND (the game's own sound
  choice, as the original line), MUSIC 0-10, EFFECTS 0-10. DISPLAY: HUD (CLASSIC / MOBILE), VERSION (CLASSIC /
  MOBILE, the launcher's VERSION, row id `OptionsPage.ART`; HUD and VERSION are greyed without the 240x320 jar), BG SCROLL (ORIGINAL /
  PARALLAX, the VERSION tab's BACKGROUND SCROLL, row id `OptionsPage.BG_SCROLL`, greyed without the jar), SCREEN (ORIGINAL / WIDE),
  PIXELS (FILL / WHOLE, the launcher's DISPLAY > PIXELS; greyed when SCALING is SMOOTH or SOFT and
  the art and HUD are CLASSIC, as the launcher's row). PLAY: STYLE (CLASSIC /
  ADVANCE), RINGS (ONE / SCATTER) and DROWN (OFF / WARN), the GAME tab's RING LOSS and DROWN WARNING, TOUCH
  (Android: opens the touch controls' layout editor). MENUS: MENU BG, BG STAGE, BG TIME, BG LINE and MENU FX,
  the MENUS tab's MENU BACKGROUND, MENU STAGE, STYLE, SPLIT LINE and MENU EFFECTS (see "Menu backgrounds";
  greyed where they don't apply; they change the menus at once). SAVE: RESET GAME (the original reset
  and its question; greyed when nothing is saved). The list scrolls with the game's arrows (hudSprites).
- **Pause menu**: the stage as it was when the game paused stays behind, dimmed; a dark panel in the
  middle with the stage name (yellow), TIME and RINGS, and the original list with OPTIONS in place of SOUND:
  ON/OFF (the same scrolling, questions, SELECT / BACK soft keys). The arrows show only when there is more
  that way.
- **QUICK OPTIONS** (pause, OPTIONS): SOUND, MUSIC, EFFECTS, HUD, TOUCH in the panel, "MORE IN MAIN MENU" in
  grey; BACK goes back to the pause list.
- The settings are the launcher's own (same files, keys and values through `InGameSettings.Platform`), so a
  change in one shows in the other. MUSIC and EFFECTS change the volume at once (music that is playing too;
  EFFECTS plays a ring as a sample when the port's sound effects are on). STYLE applies from the next stage.
  HUD and VERSION are drawn the new way at once, unless the 240x320 art would need the 5/4 screen (HIRES) and
  the game was started without it; SCREEN always needs the width chosen at start. PIXELS redraws the picture
  at once (Android's game view, the PC's game window; `InGameSettings.Platform.pixelsChanged`). Those are saved and a
  short notice says "APPLIES ON NEXT START".

The look (positions, colours, palettes, words) is in one class, `unleashed.menus.MenuStyle`.

| File | Method | What |
| --- | --- | --- |
| `Game.java` | `runSettingsPhase` (enter) | `menusOptionsEnter()`: reads the settings and opens the new page. |
| `Game.java` | `runSettingsPhase` (update, no dialog) | `else if (!menusOptionsUpdate())` before the original's key handling: the new page's keys (Up / Down, BACK as the original's, SOUND as the original's line, RESET GAME opens the original's question, whose answer the original code handles). |
| `Game.java` | `runSettingsPhase` (draw) | `if (!menusDrawOptions()) drawSettingsMenu();`: the new page over the dimmed title art. |
| `Game.java` | `runPauseMenuPhase` (enter) | `menusPauseEnter()`: OPTIONS in place of SOUND (`menuTextIds[2] = TEXT_OPTIONS`); keeps the screen as it was when the game paused (dimmed pixels, `DisplayAccess.copyScreen`), once per pause. |
| `Game.java` | `runPauseMenuPhase` (exit to the level or loading) | Forgets that picture (`menusStageBehind = null`). |
| `Game.java` | `runPauseMenuPhase` (update, no dialog) | `else if (!menusPauseUpdate())` before the original's: SELECT on OPTIONS opens QUICK OPTIONS, which then takes the keys. |
| `Game.java` | `runPauseMenuPhase` (draw) | `if (screenDirty && !menusDrawStageBehind()) drawLevelAndHud();`: the kept picture in place of the stage drawn again (the original's redraw has no actors or HUD, hidden by its big panel). When only the menu changed (`pauseMenuDirty`), the kept picture is put back too, so the QUICK OPTIONS selection frame, which reaches past the panel, leaves nothing behind when it moves. `if (menusDrawPause()) {} else if (!dialogVisible) {...}`: the dark panel. With a question open the original drawing runs. |
| `Game.java` | new `menus...` methods and fields at the end | The new pages' flow (they need Game's private state). `menusRefreshEnabled` greys PIXELS for a blurred picture and runs again after a HUD or VERSION change. |
| `InGameMenus.java` (new) | whole class | Drawing with the game's sprites and plain shapes. |
| `Game.java` | `menusPauseEnter`, `menusDrawStageBehind`, new `menusHudBehind` | With the MOBILE HUD on its own layer (docs/ART.md "HUD layer"), the kept stage picture keeps the HUD: the layer is copied and dimmed with it and put back over it when it is drawn. |
| `unleashed/menus/OptionsPage.java` (new) | whole class | The entries, selection (skips headers and greyed rows, wraps) and scrolling. |
| `unleashed/menus/PortSettings.java` (new) | whole class | Reading, changing and applying the settings. |
| `unleashed/menus/MenuStyle.java` (new) | whole class | The look. |
| shim `unleashed/port/InGameSettings.java` (new) | whole class | The switch, the keys, the platform interface. |
| shim `javax/microedition/lcdui/DisplayAccess.java` | new `copyScreen`, `restoreScreen` | The pause menu's kept stage picture (device pixels, no scaling). |

Platforms: Android (`InGameSettingsStore`: SharedPreferences with commit(), live music volume through
`AudioEngine.volumeChanged`, effects through `SfxPlayer.setVolume`, TOUCH through `TouchControls.openEditor`;
the launcher reads the files again when it comes back, `SharedPrefs.reload`), PC (`PcInGameSettings`: the
settings files, `MidiPlayer.volumeChanged`, `PcSfx.setVolume`; the launcher already reads the files again
after a game). The PC has no TOUCH row and no KEYS row: the launcher's KEYBOARD and CONTROLLER tabs are in the
launcher's process and can't be opened from the game. Advance day stages use this pause menu too (they
freeze and hand over to it, docs/ADVANCE.md "Pause with MENUS: NEW"); with ORIGINAL they keep their own
overlay.

## Menu backgrounds

Launcher tab **MENUS** (Android OPTIONS, PC SETTINGS; the game's OPTIONS page with MENUS: NEW has the same
rows, see "Settings in game"): **MENU BACKGROUND** ORIGINAL / NIGHT CITY / DAY & NIGHT / STAGE, with **MENU
STAGE** (CYCLE / CHUN-NAN / APOTOS / SPAGONIA / MAZURI) and **STYLE** (DAY / NIGHT / SPLIT) for STAGE, **SPLIT
LINE** (DIAGONAL / STRAIGHT) for DAY & NIGHT and a split stage, and **MENU EFFECTS** OFF / DARKENED ART / PIXEL
PATTERN / PIXEL MOSAIC / BLUE MOSAIC (widescreen, with ORIGINAL). Stored as strings in `display`
(`menu_background`, `menu_stage`, `menu_stage_style`, `menu_split_line`, `menu_effects`); the switches are
`unleashed.port.MenuLook` (shim), set by the platform each time it starts the game (MENU STAGE CYCLE picks its
stage then, `MenuLook.cyclePick`, so it stays the same for one play session); desktop runs use
`-Dunleashed.menulook=background=stage,stage=apotos,style=split,split=straight,effects=mosaic`.

With **ORIGINAL and OFF (the defaults) nothing changes**: `MenuBackgrounds.drawBackdrop` returns false before
drawing anything, `sideEffect` is OFF so `drawTitleArt` runs its old code, and `changed` is false so no state
is drawn more often than before (the Classic regression hashes are the same).

- Every menu screen draws its background through `Game.drawMenuBackground` / `drawTitleArt(1)` (main menu,
  OPTIONS, HELP, ABOUT, stage select, Time Attack lists and records, results, rewards, the stage intro, the
  loading screen, the ending's story and the title screen's sound question), so all of them show the chosen
  background; the title screen itself (anim 0, the logo) stays the game's. The game's bars, header, buttons,
  arrows and texts are drawn over it exactly as before.
- **NIGHT CITY** and **DAY & NIGHT** are the port's own pixel art, made in code (`unleashed.menus.MenuScenes`:
  sky bands, stepped moon and striped sun, ridges, skyline with lit windows, the seam's four lines), in game
  pixels for the screen's width (176 to 528) and drawn as one picture, then the stars (1 pixel, a small cross
  at their brightest), which twinkle in 250 ms steps.
- **STAGE** reads, from the player's own game file and only into memory (`unleashed.menus.MenuPack`, which
  never touches the pack GameLib has open), the day level's background layer (level packs 12, 14, 17: entries
  0-2) and its tileset (packs 8-10, entry 0), and draws the layer's tiles as `Entity.drawLayerTiles` does,
  repeating both ways, moving 1:1 with a camera that pretends to move right at 20 px a second (the background
  layer scrolls with the camera in the game) and showing the layer's bottom (Chun-Nan: its sea horizon). With
  VERSION MOBILE it draws the 240x320 build's painted background instead (`MapObjects.drawBackground`, its own
  rate: camera x times the picture's width over the stage's). NIGHT and SPLIT recolour the drawn screen pixels
  (`DisplayAccess.copyScreen` / `restoreScreen`) one colour to one colour (`MenuScenes.night`; SPLIT: from the
  seam on), and SPLIT draws the seam over it. Mazuri needs the 240x320 art (CYCLE skips it without).
- **MENU EFFECTS**: PIXEL PATTERN tiles an 8x8 picture over the sides; the others draw the mirrored art as
  OFF does (without the black layer) and rework the drawn side pixels (`MenuScenes.darkenSides`,
  `mosaicSides`) on the game's pixel grid: DARKENED ART dims them and dithers (4x4 ordered) to dark over the
  outer 60%, the mosaics make 8 (6 for BLUE) game-pixel blocks of their average. A 1-pixel dark line edges
  the art. Only when the whole screen is drawn (the clip covers it); otherwise OFF.

| File | Method | What |
| --- | --- | --- |
| `Game.java` | `drawTitleArt` | Anim 1: `MenuBackgrounds.drawBackdrop` first (false: the art as before). Widescreen: `MenuBackgrounds.sideEffect`; PIXEL PATTERN in place of the mirrored sides, the other effects after them in place of `dimWideSides`. |
| `Game.java` | `runFrame` (no dialog) | `if (MenuBackgrounds.changed(gameState)) screenDirty = true;` before the state draws: an animated background (stars, a scrolling stage) shown in this state looks different now. |
| `Game.java` | `menusRefreshEnabled` | Greys the MENUS rows that don't apply. |
| `MenuBackgrounds.java` (new) | whole class | Puts the backgrounds and effects on screen. |
| `unleashed/menus/MenuScenes.java`, `MenuPack.java` (new) | whole classes | The pictures and pixel work; reading packs from the game file. |
| `unleashed/menus/OptionsPage.java`, `PortSettings.java` | MENUS section | The game's OPTIONS page rows. |
| shim `unleashed/port/MenuLook.java` (new) | whole class | The switches and their stored names. |

## 240x320 stages (stages125, docs/STAGES125.md)

The extra `unleashed.port.Extras.stages125` plays stages of the player's 240x320 jar that the 176x220 game
doesn't have (first: Mazuri act 1 as level 8), with the game's own code. Off by default; also off without
MOBILE art and the 240x320 jar. Every hook below returns the game's own value unless such a stage was
started (`Stages125.current() >= 0`), so with the option off, or on with no such stage played, the game is
unchanged (Classic regression hashes unchanged; Chun-Nan act 1 frame-identical with the option on and off).
The code is in `unleashed.stages125` (`Stages125`: switch, packs, drawing; `LevelConvert`: the data).

| File | Method | What | Why |
| --- | --- | --- | --- |
| `GameLib.java` | `openPack`, new field `packVirtual` | While a 240x320 stage is played, its level pack ("/20") and tileset pack ("/10") are selected as packs `Stages125` serves (`servesPack`); any other pack clears that. | Level 8 has no pack in the 176x220 jar; its tileset is the 240x320 Mazuri one. |
| `GameLib.java` | `readPackEntry` | Entries of a served pack come from `Stages125.packEntry` (converted level, or the 240x320 tileset sprites). After a real read, `Stages125.replaceEntry`: sound pack "/3" entry 5 is the 240x320 Mazuri theme while the stage is played. | Data and music of the stage. |
| `Game.java` | `runMainMenuPhase` (update), new `stages125StartIfRequested`, `stages125Enter` | A start requested by the desktop runner (`stage125 <level>`) starts the level as Continue's stage intro would (`MENU_ACTION_LOAD`, `STATE_LEVEL`). `stages125Enter` (also used by the intro below): `Stages125.begin` converts its data, the stage table gets the level's entry (a copy), the player the 240x320 physics. | Desktop testing. |
| `Game.java` | `runMainMenuPhase` (enter), new `stages125Leave` | The real `levelIndex` and the game's own stage table come back. | The stage is left. |
| `Game.java` | `runStageSelectPhase` (enter), `initializeStageSelectionMenu`, `updateStageSelectionMenu`, `drawStageSelectionMenu`; new `stages125StageSelect`, `stages125StageGroups`, `stages125HighestLevel`, field `stages125ZoneTextIds` | With the stage available (`Stages125.available()`): a fourth zone (`stageGroupTextIds` gets a 4th group, {ACT 1}), its tab shown once the final boss is unlocked (or ALL STAGES), its row then open; the stage table gets Mazuri's entry (a copy, the night-stage greying asks every row). The last tab is `stageGroupTextIds.length - 1` instead of the literal 2 (the same 2 without the zone). Otherwise the game's three zones. | MAZURI in the stage selection. |
| `Game.java` | field `bestLevelRanks` | 9 entries instead of 8; entry 8 (Mazuri) is never in "sn" (`saveProgressRecord` / the load still write and read 8). | Mazuri's rank on the results screen and in the stage selection with the game's own code. |
| `Game.java` | the progress load (`loadProgressRecord`), `saveProgressRecord` | Entry 8 read from / written to its own record store, `Stages125.loadRank` / `saveRank` ("x125": written only when it changed, deleted when 0). | The game's save stays a 176x220 save. |
| `Game.java` | `runStageIntroPhase` (enter, draw), new `stages125IntroEnter`, `stages125StoryProgress`, `stages125TitleTextId` | Level 8 (from the stage selection or the story) starts here (`stages125Enter`; if it can't, the final boss instead). With NIGHT STAGES: SKIP, the skip from Spagonia act 2 to the final boss goes to Mazuri first. Title: text 149 of the 176x220 jar; story: the 240x320 jar's text 181 (`Stages125.storyText`, the game's text if unreadable). | Mazuri's intro. |
| `Game.java` | `advanceStageRoute`; new `stages125RouteToExtraStage`, `stages125RouteFromExtraStage` | Story: after Spagonia act 2 (6, and its emerald screen) Mazuri's intro, raising the highest unlocked level to the final boss as the game's own load would; after Mazuri's results the stage is left and the final boss's intro comes. Only with the stage available; otherwise the game's route. | Mazuri's place in the story (as in the 240x320 build: before the final boss). |
| `Game.java` | `onFrame` (StatusReport) | Mazuri's title for the status listener (the game's title table otherwise). | |
| `Game.java` | `saveProgressRecord` | Writes `Stages125.savedLevel(levelIndex)`: the real level while a 240x320 stage is played. | The save never holds level 8 (with the option off it would be a level the game doesn't have). |
| `Game.java` | `loadLevelStep` (step 1) | Playing a 240x320 stage doesn't raise `highestUnlockedLevel`. | Same. |
| `Game.java` | `parseLevelActorData` | The record table is `Stages125.recordCapacity(data, 360)` long (360 unless a 240x320 stage is played); `savedActorRemovedFlags` the same length. | Mazuri act 1 has about 1060 records. |
| `Game.java` | `saveCheckpointState`, the checkpoint restore | Loop over `levelActorParams.length` instead of 360 (the same when it is 360). | All records of a longer table are saved and restored at checkpoints. |
| `Entity.java` | `drawHdLayer` (layer 1) | `Stages125.drawGround` draws a 240x320 stage's ground from its 240x320 tileset at its own pixels (false otherwise: the usual drawing). | The 176x220 jar has no Mazuri ground tiles; never blurred. |
| `unleashed/hdart/MapObjects.java` | `BG_LEVEL` | Level 8 -> 240x320 pack 20 (only reached while it is played). | Mazuri's painted background, as for the other stages. |
| `Sprite.java` | `load`, new `hdUseAsGameSprite`, `hdScaleBounds`, field `hdGameScale` | A 240x320 sprite handed out for one of `Stages125.OWN_SPRITES` becomes the game's own: geometry x 4/5, animation times x 62/40, drawn by a binding to itself (`Stages125.gameSpriteBinding`; null for any other payload). `load` resets the flag (sprite objects are reused). | Slots the 176x220 jar has empty or without the stage's pieces (scenery, chain bridge, jet pillar, flame jets). |
| `Sprite.java` | `getAFrameBounds`, `getFrameBounds` | For such a sprite: measured at its own size, then scaled to game pixels. No change for any other sprite. | Bounds in game pixels like the rectangles. |
| `Actor.java` | `updateMovingPlatform` (states 0, 3, new 4), new `stages125Crumble` | On a 240x320 stage the crumbling pieces behave as that build's (read from its classes): 32 px from the view's side, empty animation 26 instead of removal, back when out of the area around the view; state 0 clears `DRAW_ALWAYS_UPDATE` as it does. Otherwise the original code. | The chain bridges come back like on the 240x320 build. |
| `Game.java` | `onFrame` | `-Dunleashed.stages125.trace`: prints the player each update of a 240x320 stage (desktop testing; off by default, read only). | Route and timing checks. |
| `Actor.java` | `updatePatrollingEnemy`, `initTypeParams` (TYPE_ENEMY); new `stages125UpdateEnemy`, `stages125EnemyAnims`, `stages125VariantAnims` | **Port code**, only on a 240x320 stage: the robots' and the bird's update made after the 240x320 build's (docs/STAGES125.md, "Enemies"), and their animations per variant in its enemy sheet. The 176x220 enemies are untouched. | The 176x220 code only knows the Egg Fighter (variant 0). |
| `Player.java` | new `stages125FastSpeed` | The top boost speed, read by the port enemy code. | |
| `Player.java` | 41 speed / acceleration constants (JUMP_SPEED, MAX_SPEED, ..., docs/STAGES125.md "Pace"); new `stages125Physics` | `static final` -> plain `static` with the same initial values; `stages125Physics(true)` sets the 240x320 build's values while a 240x320 stage is played, `(false)` puts this game's back (Game.stages125StartIfRequested / stages125Leave). | The 240x320 build's player physics. Same values otherwise: Classic unchanged. |
| `Actor.java` | `moveWithCollisionChecks` (split: `moveWithCollisionChecksAsOriginal`), `isPlayerAboveSpeedThreshold` | On a 240x320 stage the player moves 4/5 of its speed (scaled back when the move changes it); the fast threshold reads `Player.stages125FastSpeed()` (5824 otherwise, as the literal was). | Its speeds are in the 240x320 build's pixels. |
| `Player.java` | `advanceAlongPath()` | On a 240x320 stage: 4/5 of the path speed. | Same. |
| `Player.java` | `drawActor`, `applyStateMovement` (top speed), the airborne fall cap, the homing start, `applyMeteredSpeedBoost`; new `stages125EndOfUpdate`, `stages125DrawAfterImages`, fields `stages125BoostTimer`, `stages125On`, the after-image history | On a 240x320 stage, as that build (docs/STAGES125.md, "Checked against the 240x320 jar", "Speed effect"): the boost's top speed for 30 updates after a boost or homing start, and in the ball; no falling-speed cap; Sonic's after-images; the boost aura over Sonic at alpha 179. | Measured against the 240x320 jar. |
| `Player.java`, `Actor.java` | the swing release, `updateSwingingActor`, `updateAttachedPlayerFrame` | On a 240x320 stage the swing's angle step 1661 and 17 frames (its Sonic's), shown on this Sonic's 12. | Same. |
| `Actor.java` | `advanceAlongPath` (leftover at a segment change), `updateMovingPlatform` (animation reset) | On a 240x320 stage: the slope's part of the leftover in game pixels for the player; a crumbled piece keeps its empty animation. | Same. |
| `Game.java` | `buildPathSegments`, the actor update loop, `onFrame` (trace), `stages125Enter` | On a 240x320 stage the path points at their exact 4/5 (8.8) and the 240x320 lengths x 4/5 (`Stages125.pathPointFixed`, `pathLengthFixed`); the player's end-of-update hook; `-Dunleashed.stages125.traceTypes` prints chosen actors (desktop testing). | Same. |
| `Sprite.java`, `Entity.java` | new `getAFrameDurationMs`; `getAFrameDurationMs` | A 240x320 sprite used as the game's own plays each frame its own time x 62 ms (as many updates as there; 40 ms units could not say it). Every other sprite: time x 40 ms as before. | Enemy wind-ups were 4 updates too long. |
| `Actor.java` | `sampleTileCollisions`, `resolveTileCollisions`, `moveWithCollisionChecksAsOriginal` (step); new `setStages125Tiles`, fields `TILE_PX`, `TILE_ROW_START`, `TILE_ROW_END`, `TILE_MOVE_STEP`, `stages125Tiles` | On a 240x320 stage that build's tile tests in game pixels: its pixel (205) around the box, ground rows half a tile right, its 19 px move steps, wall and floor snaps without pull-back (a player stopped by a wall drops to idle), no standing ground reach. Otherwise the same values as the literals they replace. | Wall stops 5 px apart, standing height. |
| `Player.java` | `resolveGroundContact`, `resolveMovementStep`, the air and hurt landing snaps; path friction and acceleration constants (`PATH_*`, `OVERSPEED_DECEL`, `SPIN_UNCURL_SPEED`, `HURT_COOLDOWN_FRAMES`, `TARGET_ROW_TOLERANCE`), spin dash timer | On a 240x320 stage: no hold on the tile top each step, a player on an actor stays grounded, its pixel in the snaps; its values for the constants (`stages125Physics`). Same values otherwise. | Roll slowing 448 vs 307, spin dash, landings. |
| `Sprite.java`, `Actor.java` | new `getAFrameBox125`, `stages125ExactBox`; `updateBoundingBox`, `updateBoundingBoxFromRect`, `loadLastFrameRectBounds` | A 240x320 sprite used as the game's own gives its collision boxes exactly (4/5 in 8.8) instead of rounded to whole game pixels. Other sprites unchanged. | Catches half a pixel off. |
| `Actor.java` | `movingActorsOverlap`, the launcher catch, the platform top contact, ring attraction; new `moveX`, `moveY` | On a 240x320 stage boxes are tested where they are (that build adds no speed), the launcher and platform tests use the player's move in game pixels, the ring pull is 4/5. | Rings and launchers caught an update early. |
| `Actor.java` | `advanceAlongPath` (steps), `getGrabbedLinkIndex`, `positionActorAtAngle`, `drawChain`, `updateVisibility` | On a 240x320 stage: 10 path steps over 16 game px; chain links of 9 of its pixels; no player-distance test before the rectangles. | Path exits, swing grabs 70 px away, actors woken late. |
| `Game.java` | `updateFollowCamera`, `updateLevelFrame` (rectangles), `scanLevelActors`, `cullDistantActors`, `instantiateLevelActor`, `parseLevelActorData` (list sizes); new `stages125CameraX/Y`, `stages125LeadX`, `spawnReachX/Y`, `stages125Capacity`, `stages125KeepActor`, `stages125RestoreActor`, `stages125ForgetActors` | On a 240x320 stage: that build's camera (its screen centred, 46 px look-ahead, the catch-up point) decides which actors move, with its screen and margin; the picture is the middle of its screen; actors are made farther out, up to 127, and a dropped actor is kept and put back. Otherwise the game's own. | Enemies, rings and gadgets woke and reset at other times. |
| `Entity.java`, `Actor.java` | new `stages125CopyEntity`, `stages125CopyState` | Copies an actor's state (for the kept actors above). | |
| `desktop/.../DesktopMain.java` | `teleportClassic` | The test teleport also stops the player and puts it in the air (state 16, off any path); x,y may have fractions. | Drops lined up with the jar harness. |
| `Player.java` | `selectPathAnimation`, `updateActor` (layer), `initPlayer` (tile flags) | On any 240x320 stage: the slope step from the 240x320 path table; the player's layer -10 on flag-512 segments; the player keeps "stop at walls". | Upside-down Sonic on loops and walls, draw order, wall-stop animation. |
| `Game.java` | level drawing loop, `paintMobileHud`, `updateFollowCamera` (catch-up, camera in its pixels, easing), new `stages125CameraJX/JY` | On a 240x320 stage: layer 0 before every actor; the clock starts an update earlier; the catch-up as that build; its camera in its own pixels; no easing while a ball. | Draw order, timer, camera shake and loops. |
| `Actor.java` | `resetCameraBounds`/camera-region bounds, `updatePatrollingEnemy`, `stages125UpdateEnemy`, `updateCollectibleState`, `collideWithActor`; new `stages125TurnPlayerToMe`, `stages125DrawnBounds` | On a 240x320 stage: 12 updates of camera easing on new bounds; an enemy turns the player to face it before hurting; items are solid and open to a ball or a fast player. | Knock-back, items. |
| `Entity.java`, `unleashed/hdart/MapObjects.java`, `FrameRate.java` | `drawHdLayer` (layer 0), new `stages125BackgroundAt`; new `drawBackgroundAt`; new `FrameRate.updateScroll` | On a 240x320 stage the background picture is placed as that build scrolls its background layer, from its camera; in frames drawn between two updates from that camera moved with the frame's ground (it jumped back on every update before). Other stages unchanged. | Background parallax. |
| `Entity.java`, `unleashed/hdart/MapObjects.java`, `Game.java` | `stages125BackgroundAt`, `drawHdLayer`; `drawBackground`, `drawBackgroundAt` (`repeatRows`), new `coverScroll`, `parallaxAnchor`, `resetParallaxAnchor`, `repeatEdgeRows`; `restartLevelState` (full), the level load | BACKGROUND SCROLL (VERSION tab, `GameOptions.backgroundParallax`, default ORIGINAL: everything as before). PARALLAX: the 240x320 art's backgrounds (MOBILE JAVA's pictures on the 176x220 stages, Mazuri and Chun-Nan act 3) also move down at the rate they move across (layer / stage width: the same depth both ways), from where ORIGINAL has them with the camera the stage starts with; past the picture its top and bottom rows go on (whole rows). Frames between updates the same rule from the drawn camera. | An option: the 240x320 game keeps its background still up and down. |
| `Sprite.java` | new `getAFrameBoundsFixed125` | Exact 8.8 frame bounds of a 240x320 own sprite. | Items. |
| `Game.java`, `Actor.java` | `instantiateLevelActor`; `movingActorsOverlap`, `actorOriginInside` | On a 240x320 stage an actor starts at the exact 4/5 of its 240x320 place (`Stages125.actorPointFixed`), and edges within 8/256 px count as meeting. Otherwise unchanged. | Springs caught an update late. |
| `Actor.java`, `Player.java`, `Game.java` | `advanceAlongPath` (player), `updatePathSlopeAcceleration`, `projectVelocityOntoPath`, `findMovementSegmentIntersection`, `resolveMovementStep`; new `stages125JarPaths`, `stages125JarPath`, `s125JarX/Y`, `s125SetJarPosition`, `Game.stages125BuildJarPath` | On a 240x320 stage (either) the player follows paths in the 240x320 build's pixels on its own path table and keeps its exact position there; tiles are tested in game pixels. | Both stages' same-keys replays against the jar (docs/STAGES125.md, "Both 240x320 stages"). |
| `Actor.java`, `Game.java` | the enemy patrol (`stages125UpdateEnemy`), `instantiateLevelActor` (patrol rectangle), `moveWithCollisionChecks` (player), new `stages125ItemTests`, `stages125UpdateLauncher`, `stages125UpdatePillar` / `stages125DrawPillar` (type 43), fish leap | On a 240x320 stage: an enemy's patrol rectangle and walk in that build's pixels; the move ends at its exact place; items opened after the updates (ball bounce); its launchers; Chun-Nan act 3's dragon pillars. | Same. |
| `Player.java` | `scatterRingsOrUseProtection`; new `stages125ScatterRings`, `stages125DropUntilGroundContact` | On a 240x320 stage the rings lost to a hit fly out one by one, each worth one (the 176x220 game: one ring for all). | Same. |
| `Game.java` | `updateFollowCamera` (240x320 camera from the player's exact place), the level clock (cutscene bars), stage selection (ZONE1 ACT 3), story, actor lists | On a 240x320 stage, or with Chun-Nan act 3's option on (its stage row): as that build. | Same. |
| `Actor.java` | `isPlayerAboveSpeedThreshold` | On a 240x320 stage "more than" its top speed on paths too, as that build tests. | Same. |

## Stage editor test-play (docs/STAGE-FORMAT.md, "The override hook")

The stage editor plays a level from a player's own stage file (`unleashed.stages.pack.StageOverride`).
With no stage file set (always, outside test-play) every hook below answers "no" and the game reads its
jar as before; the Classic regression hashes are unchanged.

| File | Method | What | Why |
| --- | --- | --- | --- |
| `GameLib.java` | `openPack`, `readPackEntry` | Level pack `/12+n` (n 0-7) with a stage file set for level n is a virtual pack (as the 240x320 stages' packs are): its entries come from the file, with the level fixes the jar's entry would get (`LevelPatches.apply`, which matches only the original bytes). | Test-play of an edited 176x220 level. |
| `Game.java` | `runMainMenuPhase` (update), new `stageOverrideStartIfRequested` | A test-play start (`StageOverride.startWhenReady`) starts the level from the main menu, as `stages125StartIfRequested` does (levels 8, 9 through `stages125Enter`). | The editor's PLAY goes straight into the level. |
| `unleashed/stages125/Stages125.java` | `enabled`, `begin`, `convertLevel` (new `convertEntries`) | A stage file set for level 8 or 9 is converted in place of the 240x320 jar's pack (same conversion); a set file counts as the extra's switch. | Test-play of an edited 240x320 stage. |
| `shim: javax/microedition/rms/RecordStore.java` | new `keepChangesInMemory` (not MIDP) | After `StageOverride.testPlay`, no record store file is written or deleted for the rest of the process; changes live in memory. | Test-play never touches the player's saves. |
