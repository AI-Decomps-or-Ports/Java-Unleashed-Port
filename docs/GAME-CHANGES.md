# Changes to the game code (game/)

Each change the port makes to the decomp's code, with the reason.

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
| `Actor.updateScrollingBoss` (arena edges `params[21]`, `[22]`), the boss's `params[16]` (state 17), `params[24]` (state 27) | Worked out from `Game.logicCameraX` and the 176-pixel view width. | These are boss logic positions relative to the screen; they stay the same as the original's. |
| `Game.updateLevelFrame` (`nearRect`) | The margin around the view in which actors are updated is the original's 123 pixels (`BASE_WIDTH * 70 / 100`) instead of 70% of the view width. | Actors start moving at the same distance from the screen edge as in the original, also vertically. |
| `Game.updateFollowCamera` (linked actor) | The "far from the linked actor" distance is `BASE_WIDTH / 5`, not the screen width / 5. | Part of the original camera logic. |
| `Game.parseLevelActorData`, the reset after a level (`activeActors`, `actorDrawList`), `addLevelActor`, `addActiveActor`, `insertActorInDrawOrder` | The level actor list (50), actor pool (40), active list (30) and draw list (25) are scaled by width / 176; the limits checks use the array lengths. | More actors are on a wider screen at once; with the original sizes some would not be spawned, updated or drawn. (At 528 the pool is 120, within the `byte` slot numbers.) |
| `Game.drawLevelAndHud`, new `blankOutsideMap` | Blacks out view columns left and right of the map. | For a map narrower than the screen (no retail level is: the narrowest is 992 pixels). |

Already following the view width in the original, so not changed: the tile layer buffers (`Entity.loadLayer`,
`drawLayer`), the spawn and cull distances (`scanLevelActors`, `cullDistantActors`, `Actor.updateVisibility`),
camera regions and their player bounds, the parallax sprites, letterbox bars and the screen overlay.

### HUD

| File, method | What | Why |
| --- | --- | --- |
| `Game.paintHud` (new), `paintSpread`, `paintClippedPiece`, `paintRepeatedColumns` (new); `drawLevelAndHud` | The HUD is painted in three bands. Top bar: the lives stay at the left, the timer frame goes to the middle, the end cap to the right; the gaps repeat layout columns 32-39 and 128-135. Bottom bar: the ring counter stays left, the right end (and the boss label) goes right, the meters get longer from column 64 (boss HUD: from columns 64 and 112, so both short meters grow by half); the gaps repeat columns 48-63 and 96-111. The middle band (the countdown gauge) stays at the left. | HUD pinned to the edges of the wide screen, without stretching pixels. The cut columns are ones that are the same in every HUD animation drawn there (checked on renders of every HUD animation on a plain background). |
| `Game.drawLevelAndHud` (timer, meters) | Timer text and its background move by half the extra width. The speed meter (125 px, boss 80), boost meter (122), the boss fight's player meter (37) and boss meter (37) fill lengths and clips grow with the meters' new length. | The values and the meters line up with the spread HUD. Only the drawing changes; the values the meters show are the same. |
| `Actor.drawScoreboardOverlay` | The scoreboard's x positions (`params[8]`, `params[12]`, for the 176 screen) are centered. | Centered on the wide screen. |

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
