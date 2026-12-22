# 240x320 STAGES (stages125): Mazuri act 1 and Chun-Nan act 3 from the player's 240x320 jar

**Status: Mazuri act 1, steps 1-4 done.** Mazuri act 1 is the stage selection's fourth zone (MAZURI)
and comes in story mode between Spagonia act 2 and the final boss, with its intro, results, rank and the
240x320 build's pace (Classic gameplay, MOBILE art). Still to do: the toppling columns (step 5),
Mazuri act 2 (step 6).

The 240x320 build of Sonic Unleashed (v1.2.5, the player's own jar, docs/ART.md) has stages the 176x220
game doesn't: Chun-Nan act 3, Mazuri act 1 (day) and act 2 (night), a different final boss. This extra
plays them with the 176x220 game's own code, from the player's jar, converted when the stage loads.
Nothing from either jar is in the repository, the APK or any test output.

## Switch and gating

- `unleashed.port.Extras.stages125` (off by default). Desktop: script line `<t> extras stages125` or
  `-Dunleashed.extras=stages125`. Android: OPTIONS > VERSION, 240x320 STAGES (under VERSION and HUD), MAZURI: OFF / ON;
  PC: SETTINGS, VERSION, MAZURI (key `stages125`; until 0.3.0's test builds the rows were on EXTRAS). Greyed out
  ("NO JAR", pressing it opens the jar picker) without the 240x320 jar, like VERSION. Their heading says it:
  "240x320 STAGES (VERSION MOBILE ONLY)". With VERSION: CLASSIC both rows are greyed out "NEEDS MOBILE" (their own
  ON / OFF is kept, and comes back with MOBILE); pressing one asks "SWITCH VERSION TO MOBILE?": YES sets VERSION:
  MOBILE and that stage ON, NO changes nothing.
- The stages exist only when the option is on **and** MOBILE art is on with the player's 240x320 jar
  installed (`Stages125.available()`: `Extras.stages125 && HdArt.active()`). Decision: the 176x220 jar has
  no Mazuri tileset, so these stages are drawn with the 240x320 art only; without it they aren't offered.
- With the option off, or on but no 240x320 stage started, every hook returns the game's own value: the
  Classic regression hashes are unchanged, and a Chun-Nan act 1 run with MOBILE art is frame-identical
  with the option on and off (`Stages125RunTest.theOptionAloneChangesNoFrame`).

## Getting there

- **Where to look**: Continue's stage selection and the story only, never TIME ATTACK (see Not done). The
  game reads VERSION when it starts: switched in the game's own OPTIONS (MENUS: NEW) on a game started with
  CLASSIC it says APPLIES ON NEXT START, and the stages come with the next start. With NIGHT STAGES: SKIP the
  Werehog acts (Chun-Nan and Spagonia act 2) are greyed out in the stage selection; that is the extra, not a
  lock. Checked zone by zone for both versions and HUDs, ALL STAGES on and off (desktop
  `StageSelectTest`, the runner's `stage-select` script command; PC `PcStagesTest`).
- **Stage selection** (Continue): a fourth tab, ZONE4, MAZURI (the 176x220 jar's own zone name, text
  169), one row, ACT 1, with its rank. It opens once the final boss is unlocked (or with ALL STAGES), as the
  zones' rows do. With the option off (or no jar / VERSION: CLASSIC) the game's three zones.
- **Story**: after Spagonia act 2's results (and its emerald screen) comes Mazuri's intro, then after
  Mazuri's results the final boss's intro, as the 240x320 build orders its stages (Mazuri before the final
  boss). With NIGHT STAGES: SKIP, Spagonia act 2 is skipped and Mazuri still comes before the final boss.
- **Intro**: title "LV 9 - MAZURI" (text 149 of the 176x220 jar: it still has the 240x320 build's titles
  149 and 150, unused by its code) and the story text from the player's 240x320 jar (its text pack "EN",
  text 181, read when the intro opens; the 176x220 jar has only placeholders there).
- **Results, game over**: the game's own screens (results, rank, "Sonic lost! Restart?"); Next goes on to
  the final boss.
- Desktop testing: `<t> stage125 8` in a script starts it straight from the main menu
  (`Game.stages125StartIfRequested`).

```
desktop --jar game.jar --hd-jar game_240x320.jar --art mobile --hud mobile --gameplay classic --fixed-clock --script s.txt
1 extras stages125,unlockAll
13 key Down
14 key q
18 key Return
22 key Return    (Continue: stage selection)
24 key Right
25 key Right
26 key Right     (ZONE4: MAZURI)
28 key Return    (ACT 1: intro)
32 key Return
```

**Save.** While it is played the game's `levelIndex` is 8 and its stage table has a 9th entry; both are put
back when it is left (Next after its results, or the main menu). The game's record "sn" never sees level 8:
it keeps its 203 bytes and its 8 ranks, `saveProgressRecord` writes the final boss (7) as the current level
meanwhile, and playing Mazuri doesn't raise the highest unlocked level. Story mode reaching Mazuri unlocks
the final boss, as finishing Spagonia act 2 does without it (same conditions as the game's own raise, so
not with ALL STAGES). Mazuri's best rank is in its own record store, `x125` (record 1: version 1, then one
rank byte per extra stage), written only when it changes and deleted by New Game's reset. A save made with
the option on is a normal save with it off (the `x125` store is just not read for anything shown); turning
the option on again brings the rank back.

## How it loads

Level 8's packs don't exist in the 176x220 jar. While it is played, `GameLib.openPack` / `readPackEntry` get
them from `unleashed.stages125.Stages125` ("virtual" packs; never otherwise):

| Game reads | Served from the 240x320 jar |
| --- | --- |
| level pack `/20` (12 + 8) | its pack 20, converted (`LevelConvert`, below) |
| tileset pack `/10` (8 + tileset 2) | its pack 10, the Mazuri tileset (entries 0 background, 1 ground), unchanged: the game's Sprite class reads 240x320 sprites |
| sound pack `/3` entry 5 (the music slot tileset 2 selects) | its sound pack 3 entry 7, the Mazuri day theme |

The music entry comes from the 240x320 build's own music choice (read in its classes: day stages by tileset,
0 -> 4, 1 -> 6, 2 (Mazuri) -> 7, 3 -> 5; night 8; bosses 3 / 9). `GameVariant.dayMusic`'s guess of 9 on the
archived branch was the boss theme.

### Level conversion (`LevelConvert`)

Both builds run the same engine on differently laid-out data. The 240x320 world is the 176x220 one at 5/4
(20 px tiles against 16), so one 240x320 tile is one game tile and a 240x320 position x 4/5 is a game
position. Mazuri act 1: 600 x 90 tiles (9600 x 1440 game px; the longest 176x220 stage is 4000 px).

| 176x220 entry | Made from |
| --- | --- |
| 0-5 layers (header, tiles, flips) | 240x320 entries 0-5, copied tile for tile |
| 6 | empty (not read) |
| 7 collision, 2 bits per tile | 240x320 entry 6, one byte per tile: code = byte + 1 (255 nothing, 0 solid, 1 deadly, 2 -> 3), packed 4 per byte |
| 8 records | 240x320 entry 7, per kind (table below) |
| 9 level tasks | 240x320 entry 8; camera moves (op 11), task sprites (op 21), their positions (op 30) and moves (op 31) x 4/5; everything else copied |

Rounding: `pos(v) = round(v * 4 / 5)` (to nearest), for every position, offset and length, so a tile
boundary stays a tile boundary (1620 -> 1296) and a path vertex keeps its place on the ground. Platform,
crusher and enemy speeds x 4/5. Launch speeds (springs, dash panels, boost rings) stay the 240x320 build's
(see "Pace" below). Record capacity: the game's record table (360) grows for this stage only
(`Stages125.recordCapacity`).

### Pace: the 240x320 build's player physics

Measured in the code, not guessed: the player class of each build was disassembled (the owner's own jars;
nothing of it is in the repository) and its methods aligned with this game's `Player` by their constants.
The update loop is the same (62 ms a tick in both, `m.h = 62` in the 240x320 classes); gravity (512, 1024),
air acceleration and drag and the slope gravities are the same numbers; the speeds and accelerations differ:

| Constant (Player.java) | 176x220 | 240x320 | | Constant | 176x220 | 240x320 |
| --- | --- | --- | --- | --- | --- | --- |
| JUMP_SPEED | 5152 | 6400 | | MAX_SPEED (run) | 2482 | 3242 |
| JUMP_SPEED_ALT_STAGE | 5600 | 6400 | | MAX_SPEED_BOOST | 5824 | 6656 |
| MAX_JUMP_HOLD_RISE_SPEED | 5376 | 7680 | | BOOST_SPEED, HOMING_SPEED | 7168 | 7680 |
| JUMP_HOLD_LIFT (water) | 280 (196) | 320 (224) | | SPIN_DASH_SPEED | 4076 | 7680 |
| HANG_JUMP_SPEED | 6720 | 7680 | | DASH_SPEED | 4928 | 5632 |
| DIAGONAL_JUMP_SPEED_X | 1120 | 1280 | | GROUND_ACCEL, GROUND_FRICTION | 168 | 192 |
| PATH_JUMP_SPEED | 3584 | 4096 | | RUN_FRICTION | 294 | 336 |
| SWING_JUMP_SPEED / PUSH_X / FLING_X | 5600 / 672 / 1792 | 6400 / 768 / 2048 | | BRAKE_DECEL (boost) | 140 (588) | 160 (672) |
| KNOCKBACK_SPEED | 2688 | 3072 | | PATH_ACCEL | 336 | 384 |
| GRAVITY_HURT | 672 | 768 | | MIN_PATH_SPEED, MAX_SPEED_HANGING | 1344 | 1536 |
| GRAVITY_HEAVY (water) | 1280 (1024) | 1536 (1228) | | MIN_FLAG4096_PATH_SPEED | 3449 | 4505 |
| MAX_AIR_SPEED_X | 1792 | 1536 | | MIN_LOOP_ATTACH_SPEED | 3017 | 3942 |
| RUN_SPEED | 1792 | 2048 | | PATH_FALL_OFF_SPEED | 2240 | 2560 |
| START_WALK_SPEED, MIN_RISING_ATTACH_X | 896 | 1024 | | AUTO_SPIN_PATH_SPEED | 4480 | 5120 |
| WALK_SELECTION_SPEED | 448 | 512 | | WATER_SLOW_SPEED_LIMIT | 3360 | 3840 |
| GRAB_LAUNCH_SPEED, GROUND_POUND_FALL (Werehog) | 1792, 4032 | 3072, 4608 | | | | |

These are in each build's own pixels per tick, and the 240x320 world is 5/4 of this game's. So, while a
240x320 stage is played (and only then):
- the player uses the 240x320 values (`Player.stages125Physics`: the constants above are plain static fields
  instead of finals, set at the stage's start, put back at the main menu);
- the player's movement is 4/5 of its speed in game pixels (`Actor.moveWithCollisionChecks` and the path
  advance: a speed the move changes, at a wall, is scaled back);
- the "fast player" threshold (enemies, breakables) is the 240x320 build's top boost speed (6656).
Everything the player does then happens at the 240x320 build's pace and size, in this game's world. Why
this and not a single speed factor: the jump is x 1.24 while gravity is unchanged, so a single factor can't
give both the walkthrough's speed and its jump heights (a single 4/5 or sqrt(4/5) factor on this game's
player makes the jumps too low, which the first spike had). Launch speeds therefore stay the 240x320
numbers (the movement scale converts them). Distances in the player code (tile probes, ranges: 4096,
12288, 32768 against 5120, 15360, 40960) are 5/4 in that build because its world is; they stay this game's.
Also ported since (see "Checked against the 240x320 jar"): the swing's angle step and frames, OVERSPEED_DECEL
(25), no fall-speed cap, the path friction and acceleration values, the 50-update hurt cooldown, its tile
tests and camera.

### Objects of Mazuri act 1

Every record kind in the stage, against the 176x220 code (`Game.instantiateLevelActor`, `Actor.initTypeParams`):

| Kind | Count | What | Done |
| --- | --- | --- | --- |
| 0 | 1 | player start | position |
| 23, 18 | 240, 4 | scenery | position (below) |
| 100, 101 | 45, 441 | paths (ground, rails, loops, corkscrews) | positions |
| 6 | 318 | rings (301), item boxes | position; the copy fields the 176x220 loader reads without a length check are added as 0 |
| 1 | 59 | springs, boost rings, dash panels, a jet pillar (54) | position, launch speed; variant 74 left out (below) |
| 12 | 123 | platforms | 110 chain-bridge pieces (anim 15, below); 13 others (anims 3 and 6, three of them moving), speed and travel x 4/5 |
| 4 | 22 | robots, variants 13 (9), 19 (11), 119 (2) | position, box x 4/5; port code (below) |
| 28 | 18 | flame jets (touch hazards) | position |
| 26 | 11 | checkpoints | position |
| 10 | 8 | flower swings | position |
| 7 | 2 | goal sign, ring reward | position |
| 22 | 2 | hint signs (anims 26, 30) | position |
| 27 | 1 | crusher | rectangle and speed |
| 102, 103 | 5, 5 | region triggers (goal region, task triggers) | position, size |
| 106 | 2 | camera regions | position, extent, trigger box |
| (41) | +1 | added: Chip's sprite (7/41) is loaded only for a level with a kind-41 record; every 176x220 level has one at the start, the 240x320 levels don't | |

**The game's own 240x320 sprites.** For these sprite slots the 176x220 sprite lacks what Mazuri needs (and
Sonic, 7/0, and the rings and items, 7/6, are taken from the 240x320 build too, for their collision boxes
and frame times):
18 and 23 are empty (scenery), 7/1 has no picture for anim 54 (the jet pillar launcher), 7/12 has an empty
frame for anims 15-17 and 21-23 (the spiked-ball chain bridge: no picture and no collision box) and 26, and
7/28's flame jets differ in timing and boxes. While a 240x320 stage is played the game loads the 240x320
sprite itself for these slots (`Stages125.OWN_SPRITES`, served through the pack reader), and
`Sprite.hdUseAsGameSprite` makes it the game's own: its geometry (animation offsets, collision rectangles,
measured bounds) is scaled to game pixels (x 4/5, rounded; the collision boxes are also kept exact in
8.8 for the game's tests), its animation times to the game's 40 ms units
(the 240x320 build plays a unit in 62 ms: x 62/40), and its pictures are drawn by a binding to the same
sprite at their own pixels. The actor code for these kinds is the same in both builds (kind dispatch
read in the 240x320 classes: 18 and 23 are the plain sprite actor, 1 the launcher, 12 the platform, 28 the
touch hazard), so the 176x220 code runs them with the 240x320 sprite.

- **Scenery (kinds 23, 18)**: 244 records, drawn: acacia trees, fences, urns, rail posts and chains...
  (the plain sprite actor: animation p1, flip p0, draw layer p2, as in both builds).
- **Chain bridges (kind 12 anims 15, 21)**: the real pieces (picture and box from 7/12). They crumble as
  the 240x320 build's do (read in its platform update, `Actor.stages125Crumble`): when the crumble
  animation ends or the piece nears the view's side (40 px of that build, 32 game px; 176x220: 65 px) the
  player is let go, the burst is shown and the piece turns into its empty animation 26 until it is out of
  the area around the view, then it is back (the 176x220 build removes it for good).
- **Jet pillar (kind 1 variant 54)**: the 176x220 launcher code already has this variant; with the
  240x320 picture and boxes it rises and launches.
- **Plant (kind 1 variant 74)**: left out: the 240x320 launcher update skips variants 73-77 and never sets
  their animation, so there it is neither drawn nor touched (the walkthrough shows nothing there).

**Left out**, 6 records, listed when the stage loads with `-Dunleashed.stages125.log=true`:

| Kind | Count | Where (240x320 px) | Why | 240x320 sprite |
| --- | --- | --- | --- | --- |
| 108 | 5 | (1397,1400) (7776,600) (8340,1300) (10160,1401) (10460,1140) | the toppling column (3D model rome.m3g + rome.png): no 176x220 code (step 5) | m3g model |
| 1 p1 74 | 1 | (1956,1151) | inert and undrawn in the 240x320 build | 7/1 anim 74 |

**Enemies (kind 4: robots 13, bird 19, shielded robot 119) — PORT CODE.** The 240x320 enemy sheet (7/4)
is the game's own sprite (above), each variant gets its animations (walk, turn, wind-up, attack, defeated by
a ball, exploding, defeated fast: 13 -> 13-18, 28; 19 -> 19-25; 119 -> 119, 120, 123, 124, 140-142), and
their update is **new port-made code** (`Actor.stages125UpdateEnemy`, not the 176x220 game's), made after
the 240x320 build's behaviour (read in its classes and in the owner's UA2 port of it, docs/OBJECTS-V125.md
there), in game pixels (its pixels x 4/5):
- walk 2 of its px a tick (410 in 8.8 game units), turn at the patrol range (the rectangle p2-p5, 60 of its
  px in from each side), attack when the player is in the rectangle, in front, within 100 of its px, not
  just hurt and the enemy on screen;
- robots charge 10 of its px a tick (the shielded one 5) to the rectangle's edge, giving up at the view's
  edge; the bird swoops to where the player was (an eighth of the way a tick), plays its wind-up there,
  turns and flies home (a sixteenth of the way a tick);
- contact: a ball (the player's spin) or a fast player (above that build's top boost speed) defeats it, any
  other touch hurts; the shielded robot: a ball defeats it, a fast player too unless it is charging;
- defeat (the game's own hit reaction): by a ball it stays (the bird hit from below goes up 5 of its px a
  tick), the player bounces; fast: thrown with 6/5 of the player's speed and 5 of its px a tick up; the
  explosion; at the defeat animation's end the enemy count (trick bonus) goes up and it explodes, then it
  is removed. Hits to destroy: 1 (the records' p9).
Checked against the walkthrough stills (bird among the urns, shielded robot): the same look and moves.
Not checked: exact timings of the swoop against the video frame by frame.

**Changed (work still needed):**
- The level tasks' dialog lines use the 176x220 text pack: Chip's opening line happens to be the same, the
  others may show other texts.

## Drawing

- Ground (layer 1): `Stages125.drawGround`, from `Entity.drawHdLayer`: each tile from the 240x320 Mazuri
  tileset (pack 10 entry 1, palette 0) at its own pixels on the 5/4 screen (a 20 px tile per 16 px game tile;
  the layer's origin is placed once and the tiles at whole 20 px steps from it, so no seams). Elsewhere
  (art mode BIG / NEAREST) nearest-neighbour 4/5. Never blurred. Images cached per tile and flip.
- Background: the painted background as for the other stages (`MapObjects.drawBackground`, docs/ART.md):
  level 8 -> 240x320 pack 20 (its layer 0 with the Mazuri tileset's entry 0).
- Objects: the 176x220 sprites with their MOBILE bindings (docs/ART.md), as on every stage.

## Compared with the walkthrough (owner's 240x320 video)

Same stage, objects and look: Chip's opening line, loops, rainbow rings, grind rails, the red diagonal
spring, flame jets, robots, the bird among the urns, the shielded robot, chain bridges with spiked balls,
flower swings, scenery, the jet slabs (they drop about 1.2 s after being stood on, as that build's do:
the sprite's own animation), the moving slabs started by their trigger regions, the last swings, the END
ring on the last tower. A scripted run (desktop runner, fixed clock, Classic gameplay) plays it from the
start to the goal without teleports. Its timer against the walkthrough's at landmarks:

| Landmark | Walkthrough | Port |
| --- | --- | --- |
| first loop | 0:01.7 | 0:01.7 |
| grind rail | 0:05.8 | 0:05.2 |
| diagonal spring | 0:07.8 | 0:08.1 |
| tower spring (robot) | 0:12.9 | 0:12.8 |
| second loop | 0:15.7 | 0:17.5 |
| first chain bridge | 0:17.8 | 0:19.4 |
| first flower swing | 0:22.3 | 0:24.9 |
| third loop | 0:31.3 | 0:32.5 |
| fourth loop | 1:30 | 1:17.0 |
| jet slabs (first landing) | 1:35 | 1:19.9 |
| last flower swings | 1:47 | 1:32.1 |
| goal (END) | 1:53.5 | 1:37.4 |

Up to the third loop the run follows the walkthrough's route within a second or two (the script is hurt
by a robot once there; the rest of the gap is not explained yet). After the third loop the
script holds right and takes a lower route to the tower before the fourth loop (about 13 s shorter; the
walkthrough's item monitor, bubble shield, corkscrews and toppling columns are on its upper route); from
the fourth loop to the goal both take about 20 s. The script collects far fewer rings (24 against 124).

## Checked against the 240x320 jar

Besides the walkthrough, the stage is now compared with the 240x320 game itself: the player's own jar, run
headless on this port's shim with the same fixed clock (62 ms updates) and fed the same keys, update by
update. The harness (time from the shim's clock, the jar's own classes read by reflection for positions,
speeds and states, small stand-ins for the jar's 3D and softkey classes) is private and loads the jar at run
time; nothing of the jar or the harness is in the repository. Scale used throughout: the 240x320 world is
this game's x 5/4 (20 px tiles against 16), so a 240x320 position or distance is this game's x 4/5, and the
player's speeds stay in 240x320 units (its movement is scaled by 4/5, "Pace" above). Numbers below are in
240x320 pixels and its 8.8 speed units, per update.

**Full-route replay.** The walkthrough's route is replayed with the same keys in both builds from the stage
start (35 s on the fixed clock) and compared every update. Tolerance: 2 px (240x320 pixels) and 1 update.
Result (after the merge with Chun-Nan act 3, "Both 240x320 stages" below): from the start to the end of the
jar's run (134.2 s, 1542 updates from 38.3 s: the run, the first three loops, the boosts, springs, dash rings,
slopes, enemies, a robot's hit, the stop on a near-vertical slope at 108.6 s, a fall to Sonic's death at
112.5 s and the restart, where both wait in the opening dialog to the end) the two are at the same place on
every update (0.00 px), show the same sprite, frame and flips on every update from 38.3 s (before it,
standing, the idle animation runs a phase apart), and the camera is the same on every update from 35.6 s,
the boost's shake included. The walkthrough's keys do not reach the goal from there (they were made for a
route without that death); later parts of the stage are compared with still drops (below). Short replays from standing (run, roll, boost) agree within 1 px to their
ends; still drops next to every gadget and enemy (both builds drop Sonic on the same update, at rest in the
air) agree within 2 px except where the table says.

| Checked (same keys, or the same still drop) | 240x320 jar | Port | Status |
| --- | --- | --- | --- |
| Standing jump (2 held), peak | 91 px, 17 updates | same | same |
| Running jump | the same arc to the pixel | same | same |
| Acceleration on the ground | +384 a update from 1216 | same (the 2nd update was +139: the path speed came from the scaled move) | fixed |
| Top running speed | 6656 | 6656 | same |
| Boost | 7680, held 30 updates after the boost | same | same |
| Fall speed | no cap | same | same |
| Roll on flat ground, slowing | 307 a update | same (was 448) | fixed (its path friction values) |
| Spin dash | 7679, its speed kept 22 updates (no slow-down on segment ends) | same | fixed |
| Loops | exact | within 1.62 px (was up to 12 px) | fixed (its slope table, segment-end rules, 10 path steps) |
| Standing height | 1 of its px above the tile | same (was a game px, 1.25 of its) | fixed (its tile tests) |
| Wall and ledge stops | at the tile, no pull-back, its 19 px move steps | same (was 5 px apart) | fixed |
| Spring (launch, gravity) | -6400, then +512 a update | same | same |
| Spring caught while falling onto it (still drop) | caught | same update | fixed (actors at their exact 4/5 place; edges that meet there meet here within 8/256 px) |
| Rail dash (launcher 40) above a spring (still drop at 493,660) | caught while rising, onto the rail at 8704 | same updates and places (0.00 px) | fixed (the shared launcher rules of the merge) |
| Dash rings (launchers 32-39) | caught, centred, launched | same update and place | fixed (plain box tests) |
| Chain bridge piece | crumbles 10 updates after landing, then empty until off screen | same | same |
| Crumbling slabs over spikes (still drop) | fall, spikes, death, restart | same updates | same |
| Jet slab | stays 20 updates, then drops (15 frames) | same | same |
| Flower swing | step 1661, 17 frames, 32-update swing, 9 px links | same (links were 11 of its px: grabbed 70 px away) | fixed |
| Robot (13) | walk 2 px, wind-up 6 updates, charge 10 px a update | same | same |
| Turning round on the spot (still drop at 300,990: Left tapped, then Right) | | same places, frames and flips (0.00 px) | fixed (re-checked after the merge) |
| Shielded robot (119) | the same with a 5 px charge | same | same |
| Bird (19) | patrol, wind-up, swoop an 1/8 of the way a update, back | same | same |
| Sonic hurt by a robot or bird | rings lost, 50-update cooldown, knock-back 3072 | same (cooldown was 25) | fixed |
| Death to restart (no checkpoint) | | same update in every drop test (was 4 updates apart) | fixed |
| Rings lost to a hit | every ring flies out on its own (rings of 18, 20 degrees apart), each worth 1 back | the 176x220 game's single ring that gives all back | fixed (both stages): Chun-Nan act 3 gets 21 of 25 back as the jar, within 1-3 updates |
| Ring pull (attraction) | 30 of its px | same (was 30 game px) | fixed |
| Camera | centres its 240x320 screen, 46 px look-ahead, catch-up point while boosting | its camera the same within 1-2 px; the game's smaller screen shows the middle of it | fixed |
| Which actors move | everything in its screen + 70% margin; actors never dropped, they stop out of reach and go on later | same rectangles; dropped actors are kept and put back | fixed |
| Hurt by a patrolling enemy while facing away | the enemy turns Sonic to face it first (unless in his hurt cooldown); the knock-back goes by that facing | same | fixed (the replay now stays in step to 108.4 s) |
| Level timer | starts on the update the opening dialog closes | was 1 update later | fixed |
| Sonic's sprite on loops and walls (boosting or not) | the slope step from its own segment: a wall 1 px off vertical is a steep slope (frames 41..) | took it as vertical (4/5 rounds the 1 px away) and showed the mirrored frame: upside down | fixed, on any 240x320 stage; after-images and aura follow (they copy Sonic's frame) |
| Sonic behind rails and pillars | on a flag-512 segment Sonic is drawn under the ground layer (layer -10); layer 0 is drawn first | drawn over them (after-images over a pillar, rail under his feet) | fixed |
| Camera while boosting (catch-up and shake) | follows the catch-up point (3 updates still, then its 6656 a tick), shakes 3 px | same | fixed: computed in its own pixels from the player's exact place there; equal on all 1131 updates of the replay |
| Camera easing | 12 updates after new camera bounds; none while Sonic is a ball | none | fixed |
| Wall stop animation | idle on the stopping update (its player stops at walls) | idle one update later | fixed |
| Sonic's sprite frame and facing over the route | | the same on all but 2 of 1126 updates (and the idle phase in the first 3 s) | |
| Item boxes (rings, boost, life, shield, protection; still drops) | solid: Sonic lands and stands on them; a touch does not open them | opened on touch | fixed (same updates in all five drops) |
| Item opened by jumping onto it | tested after every actor's update, before the moves: the ball's drawn frame swept by its move meets the item's; it opens and a falling ball bounces (speed after gravity turned round) | same update, same bounce | fixed (Chun-Nan act 3 replay at update 415) |
| Checkpoints (walk through after a still drop) | | same, the path's end included (0.00 px) | fixed (paths on its own path table) |
| Checkpoint touched, then a death (still drop at 4006,875) | saved where Sonic was on the update after the touch by the 176x220 box | saved an update earlier (7.75 px back): the checkpoint's box was the 176x220 sprite's | fixed: the checkpoint sprite (7/26) is the 240x320 one on both stages (its box and picture) |
| Background (layer 0) | its background layer (the picture built from its level's layer 0), x = its camera x the layer's columns / the ground's, y = its camera x rows / rows, at most the layer's height less its 320 (here 20) | the same picture, placed by that rule from its camera and shown as the middle of its screen | fixed (read from the jar's layer table at run time; same picture in the loop and rail stills) |
| Camera right after the first loop | | same | fixed (paths followed on its own path table, both stages) |
| Corkscrews | | | come from the stage's own path records (read from the jar as every other path); not compared separately (not identified among the path records; the same-keys route never reaches them) |
| Ground layer, big block at 57.7 s (the replay's view) | drawn whole | a 1-px light row across the block: the scenery piece on it was drawn from its whole game pixel x 5/4, a pixel off its 240x320 pixel | fixed: on a 240x320 stage every actor is drawn at its exact 240x320 pixel from the ground layer's origin (`Game.stages125DrawExact`, `Graphics.nativeShiftX/Y`) |
| Big multi-piece objects (Chun-Nan act 3's first dragon loop, updates 105-125) | every piece whose drawn frame is on its screen is drawn | a piece was left out while its collision box was off the screen: the loop cut off at a straight edge | fixed (`Actor.stages125DrawnInView`, `Game.shouldDrawActor`) |
| The loop's two top pieces (update 117) | meet without a gap | a 1-px gap: the unflipped piece, at 240x320 x 1936, was drawn at 1935 (its game place, the 4/5 truncated, taken back up at 5/4 gives the smallest place with that 4/5, 1/256 short of the whole pixel for one place in five) | fixed: an actor placed at its record keeps that record's 240x320 place as its exact place there (`Actor.s125JarX`), and is drawn from it; the frame is now the jar's pixel for pixel outside the HUD |
| Camera bounds of a camera region (Chun-Nan act 3's first loop) | its own pixels: left x, right x + width less 240, top y, bottom y + height less 320 | the game bounds (4/5) x 5/4: a pixel off (camera 1 px left and above the build's at the loop, 30 updates) | fixed (`Game.stages125BoundJar`): the replay's camera differs from the jar's on 144 of 1505 updates instead of 216 (left: 1 px, the player's own place 1/256 off, see below) |
| Background against the ground (layer 0) | | a pixel off the ground and the actors where the game camera x 5/4 is not whole (rounded down; they are drawn from it rounded up) | fixed (`Entity.drawHdLayer`) |
| Background towards the end of Chun-Nan act 3 | its scroll kept within the layer less its 240 x 320 screen, x as y (it stops) | x went on (the picture wrapped round) | fixed |
| Idle animation before the first move (35-38.3 s) | its level starts updating 10 updates after its player appears (its loading) | starts at once | harness timing only: with the port's level started on the jar's first update the idle frames are equal (0 mismatches) |
| Stopped on a near-vertical slope (path speed 0, Left held against the travel) | turns round and stays (no slide back, whatever is pressed); a pull the other way starts at 1024 | turned on the key, then slid back (the 176x220 rule) | fixed (`Player`, label793: the 240x320 rule) |
| Restart after a death | the restart's actor pass tests against the camera at the restart place: the start region starts its task on the restart's update | one update later (the camera was still at the death place), Sonic ran one boosted update first | fixed (`Game.restartLevelState`, `stages125UpdateRects`) |
| Widescreen: pieces at the sides of the wider picture (both stages) | (its screen is 240 wide) | a piece was drawn only while its frame met the 240x320 screen in the middle of the picture: loops, ledges, trees, towers and enemies appeared just ahead of Sonic, vanished just behind him and ended at straight edges | fixed: in widescreen a piece is drawn when its drawn frame meets the whole wider picture (its height and the MOBILE HUD's bands too, 32 px margin for the frames between updates; `Game.stages125DrawRect`), and actors are made out to the picture's width plus 64 (`Game.spawnReachX`). Which actors move is still that build's rectangles: the same-keys routes give the same player on every update at 176, 292, 390, 488 and 528 wide |
| Widescreen: background (both stages) | its layer at its rate from its camera (Mazuri: 44 of 600 columns, the layer moves 0.073 px a camera px; measured the same in the jar's frames and in a 240x320 walkthrough video) | placed from that build's camera, which is centred on Sonic while the wider picture's camera leads ahead: the layer moved with Sonic whenever the lead changed (starting a run, turning back), so it looked fixed to him; at the layer's end it stopped | fixed: in widescreen the same rule from the picture's own camera (that build's camera centred where the picture is), repeating on past the layer's end instead of stopping. The original screen size keeps that build's rule exactly (its frames are pixel-equal to the jar's) |
| Background in frames drawn between updates (60 / 120 fps; both stages) | (no such frames: one picture an update) | placed from that build's camera of the update while the ground of such a frame is part of the way between two updates: the picture moved with the ground in those frames and jumped back on each update, so it followed the camera up and down whenever it moved (and across at the original screen size) | fixed: every frame is placed by its rule from that build's camera moved with the frame's ground (`Entity.stages125BackgroundAt`, `FrameRate.updateScroll`); an update's own frame is as before. In the jar the 340 px layer moves at most 20 px down the stage, so it stays put on the screen while Sonic climbs or falls (checked on the jar's own frames, Chun-Nan act 3 climbing 1256 px) |

### What the port does like the jar now (both 240x320 stages)

Each of these was found by running both builds and reading the 240x320 classes where they part; written in
our own words, in game pixels (its pixel is 4/5 of one, 205 in 8.8):
- **Tile tests** (`Actor.setStages125Tiles`): one of its pixels around the box; ground rows that start half a
  tile right of the box and end a tile (less a pixel) right of it; moves in steps of its 19 px; walls and
  floors snapped against with no pull-back; no extra ground reach for a standing player; the player is not
  held on the tile top every step. Landing snaps use its pixel.
- **Boxes**: its own sprites' collision rectangles are kept exact (4/5 in 8.8, `Sprite.getAFrameBox125`), and
  Sonic and the rings use their 240x320 sprites too. Two boxes touch where they are (no sweep by speed).
- **Paths**: 10 steps over 20 of its px; the slope and segment-end speeds on its own point table.
- **Camera and reach** (`Game.updateFollowCamera`, `updateLevelFrame`): its camera (centred 192 x 256, 46 px
  look-ahead moving 4 px a update, the catch-up point while boosting) decides which actors move (its screen
  and 70% margin); no player-distance test. Actors are made farther out (up to 127 at once) and a dropped
  actor is kept and put back as it was (`Game.stages125KeepActor`).
- **Chains**: 9 of its px a link, its reach and hand sizes.
- **Positions**: actors start at the exact 4/5 of their 240x320 place (the records hold whole game pixels);
  box tests let edges that meet in that build meet here within 8/256 px (4/5 of its 8.8 values rounds).
- **Desktop teleport** (testing): drops the player at rest in the air (fractions allowed), like the harness
  does in the jar.

- **Draw order**: layer 0 first, under every actor; the ground layer before the first actor above -10; the
  player at -10 on flag-512 segments (under the ground layer: rails, pillars), 20 otherwise.
- **Sprite by slope**: the slope step that picks Sonic's sloped frames is read from the 240x320 path table on
  any 240x320 stage (no stage constants), so loops, walls and the after-images and aura that copy his frame
  are the right way up.
- **Enemies**: before hurting Sonic a patrolling enemy turns him to face it (unless he is in his cooldown).
- **Items**: solid boxes (stood on), opened by a ball or a fast Sonic, not by a touch.
- **Background**: its background layer placed by its own rule (columns and rows against the ground's,
  clamped to the layer's height less its screen), from its camera, through `MapObjects.drawBackgroundAt`.
  In widescreen the same rule from the wider picture's own camera, not clamped at the layer's end (the
  picture repeats), so it scrolls past at its rate whatever the camera's lead.
  Frames drawn between updates (60 / 120 fps) are placed by the same rule from that build's camera moved
  with the frame's ground, so the picture never jumps back on an update.
  BACKGROUND SCROLL: PARALLAX (VERSION tab, off by default) moves it down as well, at the rate it moves
  across (Mazuri 44 / 600 columns, Chun-Nan act 3 48 / 720: about 1 px for 14 of the camera's, the same depth
  as across), from the jar's place with the camera the stage started with; past the layer its top and bottom
  rows go on (`Entity.stages125BackgroundAt`, `MapObjects.drawBackgroundAt`).
- **Widescreen drawing**: every piece whose drawn frame meets the wider picture is drawn and actors are made
  out to its width; which actors move stays that build's (its screen and margin), so play is the same at
  every width.
- **Camera**: computed in its own pixels: its 240 x 320 screen, look-ahead, catch-up point and easing
  (12 updates on new bounds, not while a ball); the shake is part of it.

### Enemies and gadgets: what the jar does (plain-language notes)

These notes are what the port's code follows. They come from watching the 240x320 jar run, update by update,
and from reading the parts of its classes that decide each case; written in our own words, no code copied.

- **Robot (kind 4, variant 13).** Patrols its range (the record's rectangle) at 2 px a update and turns at
  the ends (turn animation). When Sonic is in the rectangle, in front of it, within 100 px and not just hurt,
  it winds up (animation 15: 6 frames of one update) and then charges at 10 px a update to the range's end,
  stops (its charge pose stays to the animation's end), turns and patrols again. Touching it hurts Sonic
  (with no rings he dies). A rolling Sonic (or one faster than the top boost speed) destroys it.
- **Shielded robot (variant 119).** The same, with a wind-up of animation 123 (6 frames) and a 5 px charge;
  while charging a fast Sonic does not get through its shield; a rolling one does.
- **Bird (variant 19).** Flies its range at 2 px a update. When Sonic is below and ahead it stops (animation
  21, about 8 updates), then swoops towards where Sonic was, covering an eighth of the remaining way each
  update (animation 22), hangs there (animation 21) and flies back the same way at a sixteenth.
- **Chain bridge pieces (kind 12, animations 15 and 21).** Stood on: 10 updates of crumbling (animations 16,
  17), then the piece lets go, shows its empty animation 26 and stays empty until it is out of the area
  around the view; then it is back.
- **Jet slabs (kind 12, animation 3).** Stood on: animation 4, which stays still for 20 updates and then
  drops away in 15 frames (its collision box goes with the 8th); the slab does not come back while near.
- **Moving slabs (kind 12, animation 6).** Asleep until Sonic enters their trigger region (kind 102); then
  they wait 16 updates, move their travel at their speed, wait 16, and come back.
- **Flower swings (kind 10).** Swing all the time, an angle step of 1661 a update between -13288 and +13288
  (8 of Sonic's 17 swing frames each side): 32 updates a swing. Sonic grabs the chain when he touches it;
  letting go near the ends throws him off.
- **Springs (kind 1).** Launch at their speed (-6400 for the usual red ones), then normal gravity.

## Speed effect (after-images)

The 240x320 build trails Sonic with after-images while he is fast (found in its player drawing; on both 240x320 stages,
like everything here):
- **When**: for 30 updates after each update with the boost on (and after a homing attack starts); the count
  goes down once an update (not on the hurt blink's odd updates). While it runs the top speed also stays the
  boost's (7680).
- **What**: Sonic's own sprite, in the animation and frame he had, at his positions of the two previous
  updates and half-way between each and the next: four copies, the oldest faintest. Each copy's pixels get
  one alpha (the build sets its palette's alpha): 51, 81, 112 and 142 out of 255 from the oldest (51 + k x
  153 / 5). No blur, no smoothing; whole pixels.
- **Order**: the after-images, then Sonic, then the boost aura over him at alpha 179 (the port drew the aura
  behind him; on Mazuri it is now drawn as the build does).
- **History**: kept after the update's animations (where the player moves), so the newest copy is half-way
  between the last update's place and Sonic's: it sits right behind him, as in the jar (it was one update
  further back, the "missing one behind Sonic").
- **Where in the port**: `Player.stages125EndOfUpdate` (the count and the history), `stages125DrawAfterImages`;
  `Graphics.setPortAlpha` (shim) draws an image with that one alpha. It could be offered on the other stages
  as an option easily (the code does not depend on the stage); not done.

## Not done

- Time Attack (no emerald, no time records for it), the toppling columns (step 5).
- Mazuri act 2, Chun-Nan act 3, the other kinds above.
- Advance gameplay: level 8 always plays Classic (`Gameplay.isDayStage(8)` is false).

## Tests

- `game/src/test/.../stages125/LevelConvertTest` (invented data): rounding, launch speeds, collision codes,
  every converted kind, left-out kinds, Chip's record, tasks.
- `Stages125Test`: every hook passes through with no stage played; a request without the option or the jar
  is dropped; the stage table copy; converting Mazuri act 1 from the player's jar (skipped without it).
- `desktop/src/test/.../Stages125RunTest` (both jars, skipped without them): the option alone changes no
  frame of Chun-Nan act 1; Mazuri act 1 from ZONE4 to its goal, results, rank in `x125`, then the final
  boss, no exception, "sn" holds no level 8 and keeps 203 bytes, and the same save with the option off
  opens the game's menus unchanged; story mode goes from Spagonia act 2's results and emerald to Mazuri.
- `Stages125Test.textsAreReadFromATextPack` (invented data); `app/.../ExtrasSettingsTest` (the key, off by
  default, handed to the game); `ExtrasShotTest` (the EXTRAS screen with the new row).
- `ClassicRegressionTest`: unchanged.

# Both 240x320 stages: one set of 240x320 rules

Mazuri act 1 and Chun-Nan act 3 were first matched with the 240x320 jar separately; they now share every
240x320 rule, on one gate: a 240x320 stage is played (`Stages125.scalesPlayer()`, `current() >= 0`). Nothing
of it runs otherwise (ClassicRegressionTest unchanged). One version of each rule was kept:

- **Paths**: the player follows every path in the 240x320 build's own pixels, on one path table in its
  pixels (`Actor.stages125JarPaths`, made from the stage's own path records, `Stages125.jarPathPoint`), and
  keeps its exact position there next to the game one. The sprite by slope (`Player.selectPathAnimation`),
  the speed changes at segment ends and the slope pull read the same table. The game's own path table holds
  the same points at their exact 4/5. (Chun-Nan act 3's way; it keeps both stages in step: Mazuri's camera
  slip after the first loop came from steps worked out in game pixels.)
- **Positions**: actors and the player's start at the exact 4/5 of their 240x320 place; an enemy's patrol
  rectangle too, and it walks its 2 px a tick in that build's pixels. A position taken back to its pixels
  rounds up (`Stages125.jarPosition`), so a place goes there and back unchanged (rounded down it lost
  1/256 each time and dropped a standing Sonic off the tile edge). The player's move off paths ends where
  that build's does, and the tiles are tested there; a path latch takes the move's own speed.
- **Boxes**: the 240x320 sprites' rectangles exactly at 4/5, the frame offset included in its pixels where
  the game adds it; Sonic (7/0), the rings and items (7/6) and the checkpoints (7/26) are the 240x320 sprites
  on both stages.
- **Tiles, steps, snaps** (Mazuri's: 19 px move steps, read in the jar's move), **launchers** (Chun-Nan
  act 3's contact: drawn box, catch in the middle, per-variant exits, side-launcher drop), the camera,
  update rectangles, kept actors, swings, hurt cooldown, enemy turn, items, after-images and aura: one
  version each, above and in "Behaviour notes" below.
- **Items** are tested after every actor's update and before the moves (as that build does): a ball or a
  fast player whose drawn frame, swept by its move, meets an item box opens it, and a falling ball bounces.
- **Rings lost to a hit** fly out one by one as that build loses them (rings of up to 18, 20 degrees apart,
  at most three, faster each), each worth one back.
- **Camera**: computed from the player's exact place in its pixels.
- **Level clock**: starts as the opening dialog closes, after an opening cutscene's bars (Chun-Nan act 3),
  and stops while bars are up.
- **Desktop test keys** (`-Dunleashed.stages125.keys`): a key the game lets go of itself (a side launcher
  pushing the other way) stays released, as in the jar harness.

**Same keys against the jar (both stages, after the merge)**: Mazuri act 1 in step from the start to the end of
the jar's run, 134.2 s (0.00 px; sprite, frame and both flips equal on every update from 38.3 s; camera equal on
every update from 35.6 s; the slope stop at 108.6 s, the death and the restart included);
Chun-Nan act 3 in step from the stage start through the goal (update 1405) to the dump's end (1444), within
0.5 px, sprite, frame and flips equal on every update (the opening ramp, the wall down after the dragon loop
(anim 41) and the protection item's pose 166 included). Where
each parts: "Checked against the 240x320 jar" (Mazuri) and "Not matched yet" (Chun-Nan act 3).

**Still different, and why**: Mazuri's corkscrews are not compared separately (they come from the stage's path
records like every path; not identified among them, and the same-keys route never reaches them);
lost rings taken back 1-3 updates apart on Chun-Nan act 3; the idle
animation's phase before the first move (the 240x320 build's loading takes 10 more updates: a harness
timing, equal when aligned); the level clock on Chun-Nan act 3 (the headless jar closes its dialogs at once); the protection item's
opening on Chun-Nan act 3 (the jar shows the box's cloud for 10 updates and its icon rises sooner; the
port shows the icon); the leaping fish's mouth frame at updates 1314-1315; the boost's first burst on
Mazuri (38.56-38.75 s, drawn further left); on Chun-Nan act 3 the
camera 1 px off the build's on some updates (144 of 1505), where the player's own 240x320 place is 1/256 off
it (a path's end taken back from game pixels: updates 65-70; in the air: 188-203).
Re-checked with still drops after the merge and now the same: the rail dash above a spring, both
checkpoints (path ends, and the restart place after a death), the turn on the spot.

# Chun-Nan act 3 (level 9) from the player's 240x320 jar

**Status: playable from start to goal, checked against the player's 240x320 jar with the same keys.**
Level 9 is the 240x320 build's Chun-Nan act 3 (pack 14, tileset pack 8), the second extra stage of this
system after Mazuri act 1 (level 8). The main game stays the vanilla 176x220 game: everything below only
happens with its own option on, MOBILE art on and the 240x320 jar installed.

## Switch and gating

- `unleashed.port.Extras.chunnan3` (off by default), separate from `stages125` (Mazuri). Desktop: script
  `<t> extras chunnan3` or `-Dunleashed.extras=chunnan3`. Android: OPTIONS > VERSION, 240x320 STAGES,
  CHUN-NAN 3: OFF / ON; PC: SETTINGS, VERSION (key `chunnan3`), greyed with the jar picker without the 240x320
  jar ("NO JAR"); with
  VERSION: CLASSIC it says "ZONE 1 ACT 3: NEEDS VERSION MOBILE".
- `Stages125.available(9)` = `Extras.chunnan3 && HdArt.active()`. With the option alone (no stage played)
  no frame changes (`Stages125RunTest.theChunNanOptionAloneChangesNoFrame`).

## Getting there

- **Stage selection**: ZONE1 (CHUN-NAN) gets a third row, ACT 3, with its rank, as in the 240x320 build.
  It opens once Apotos act 1 is unlocked (or with ALL STAGES).
- **Story**: after Chun-Nan act 2 (night)'s results and emerald comes act 3, then Apotos act 1, as in the
  240x320 build (`Stages125.storyAfter(9) = 1`, `storyBefore(9) = 2`). With "skip night stages" act 2 is
  skipped and act 3 follows act 1. The save keeps Apotos act 1 meanwhile (the "sn" record keeps its 203
  bytes and 8 ranks).
- **Intro**: title text 143 of the 176x220 jar ("LV 3 - Chun-Nan", still in its text pack), story text 175
  of the 240x320 jar's "EN" pack. Music: the game's own Chun-Nan day music.
- **Results, game over, restart**: the game's own screens. The rank goes into the `x125` record (byte 2,
  after Mazuri's byte 1; the record is only as long as the last rank written).

## How it loads

As Mazuri act 1 (virtual level pack "/21", tileset "/8", `LevelConvert` at 4/5), with these kinds:

| kind | 240x320 | port |
|---|---|---|
| 1, 37 | springs, dash panels, drums, rainbow rings (launcher, type 65537) | the 240x320 contact rules (below); sprites 7/1 and 7/37 are the game's own |
| 4 v5 | caterpillar robot | `stages125UpdateEnemy` (patrol, turn, pause), sprite 7/4 |
| 4 v0 | leaping fish | 176x220 kind 38 (type 65545) with the 240x320 speeds |
| 5 | scenery | generic sprite (7/5 own); anims 140-150 left out: the 240x320 loader makes nothing for them |
| 8, 9 | water surface, weeds; lanterns, banners | generic / proximity-animated actors (7/8, 7/9 own) |
| 11 | breakable | type 65538 |
| 107 | 3D dragon pillar (ZhuZi.m3g / ZhuZI_Mirror.m3g) | type 43, `Pillar3D` (below) |
| 108 | toppling column (rome.m3g) | left out (not in this stage) |

The opening task (Eggman's Egg Mobile flying over, dialogs) needs sprite 7/20, added to the level's sprite
mask from its task code (`Stages125.taskSprites`).

## Behaviour notes (learnt from the 240x320 jar; port code written from these notes)

- **Paths are followed in that build's own pixels**: the player moves along a copy of the path table in
  240x320 pixels (`Actor.stages125JarPaths`) and keeps its exact 240x320 position next to the game one;
  a step along a path is cut in 10 parts above 20 of its pixels (the 176x220 game: 8 above 16).
  Swings are made at load and swing every update from the start.
- **Contacts are in that build's own pixels.** It places actors, path vertices and the start where its
  level says (whole 240x320 pixels): the port keeps them at 4/5 exactly (8.8), not rounded to game pixels
  (`Stages125.actorPointFixed`, `pathPointFixed`, `jarPathPoint`), finds where a move crosses a path in 240x320
  pixels with the move's own speed (`Actor.findMovementSegmentIntersection`), moves in steps of 19 of its pixels, snaps one of its pixels
  away from a tile (no speed term at walls), and uses the 240x320 sprites' boxes unrounded: its player
  sprite 7/0 for the player (the launch pose is 41 of its pixels high, 30 in the 176x220 sprite), 7/6 for
  rings and item boxes, and the game's own 240x320 sprites' boxes and drawn bounds.
- **Player**: keeps stopping at walls (its idle pose when running into one), has no fall-speed cap,
  path constants 332 / 512 / 691 / 1152 / 768, overspeed decel 25, keeps a fast speed (4505 or more) at a
  path vertex, swings with a step of 1661 and its swing frames.
- **Launchers** (springs, dash panels, drums, rainbow rings): the box is where the frame is drawn; a player
  that would pass through a rectangle in one update is caught in its middle; dash panels let a spinning
  player through; variant 78 lets a player in the launch pose through; drums (variant 2) catch a falling
  spinning player on their top; per variant the player leaves from a corner, the middle or the top; dash
  panels and side springs drop the player onto the ground (from 20 of its pixels up, falling at 20480,
  from any state); launch speeds are the record's x 95/100 (its units); the sound is not repeated for a
  row of rainbow rings within 5 updates.
- **Dragon pillar** (kind 107, type 43): a box the player runs through; the model turns with the player's
  speed (radius 110 px); drawn with a parallel camera of the view's height, scale 2.5, unlit, nearest
  texels (`M3g`, `Pillar3D`; the shim has no M3G and no PNG decoder, so both are small readers written from
  the public specifications).
- **Caterpillar robot**: walks 2 of its pixels per update, turns at its patrol limits (inset 1638),
  pauses 2 updates at a turn; touching it knocks the player back (-3072, -1536).
- **Leaping fish**: waits until the player is in its region, leaps at 25 of its pixels per update, 2 less
  each update, lands when its speed reaches -6912 (moved 4/5 in game pixels: 20 px up, 1.6 less each
  update, about 135 px high).
- **Rings**: pulled within 30 of its pixels (24 game pixels). A ring is taken when the frame the player is
  drawn with (where it is drawn) meets the ring's box, not his collision box (`Actor.stages125RingTouched`):
  rings were taken an update late (updates 30 and 170) or missed until later (from update 685).
- **Level clock**: stops while a cutscene's bars are up (task events 4: 1, 2, 4, 5), so it starts after the
  opening flyover and dialogs as in the walkthrough.
- **Item met on a side**: an item box (like a breakable) met on a side opens when the player is running
  (animation 4), a ball (6), in pose 181, or at a speed of 5632 or more either way.
- **Item box opening and its icon**: an item box the player opens bursts in the 240x320 build's cloud (its
  sprite 7/4, animation 10) on the box's whole 240x320 pixel, a layer above the box. The item's icon then flies
  to the HUD as that build moves it: it starts 35 of its pixels above the player on its screen and moves a
  quarter of the way to (10, 55) of that screen each update, kept and drawn in its pixels. The build's own
  sprites' quarter-turned modules are built from a picture of the module's own size, as it builds them.
  (`Actor.s125Icon`, `Actor.stages125PlaceIcon`, `Binding.turnedExact`.) Checked frame by frame on the Chun-Nan 3
  same-keys replay: updates 1132-1162 equal the jar outside the HUD (0 differing pixels), the replay still in step.
- **Protection item (reward 8)**: as it opens, everything but the player stops (no other actor is updated;
  their animations still play), the player takes pose 166 (speeds and path speed cleared) and no longer
  moves with his animation, and the protection time (200 updates) starts. While pose 166 plays, the
  player's whole update is: one of its pixels up, the ground state, the box from the frame; nothing else
  (no controls, timers or contacts). When the pose has played through (20 updates), he moves with his
  animation again, takes the idle pose and the other actors go on; in the air he then falls as usual. No
  boost aura is drawn over pose 166. (`Player.stages125ProtectionPose`, `Actor.stages125PlayerOnly`.)
  What it protects from (the jar's player hurt, n.a(e, int)): while the time lasts, a patrolling enemy
  that meets Sonic (types 65542 and 67, one enemy handler) takes the hit itself and Sonic loses nothing;
  every other hurt goes on as usual: spikes, flames, projectiles, swinging balls, crushers, pits and falls
  still hurt or kill. That is the 176x220 game's own rule too (`Player.onActorInteraction`, unchanged since
  0.2.5, Classic; Advance gameplay the same: `AdvanceStage`), so the port changes nothing there
  (`TimedProtectionTest`).
  While the protection lasts Sonic keeps his own colours (palette 0; the 176x220 game switches to palette 1),
  and the 240x320 build draws its sparkle sprite (its 7/40, one animation per Sonic animation; the jar's
  sprite at run time): first, behind everything of the player's and whatever the after-boost time, at the
  after-image history's places and half-way between them (the same copies as the after-images), each in its
  copy's animation at the frame counter's frame of it (animation 81: the copy's own frame), at alpha 102 + k x
  153 / (2 x length - 1), k = 0..3 from the oldest; then, over Sonic, at his place in his animation and frame
  (taken by its place in the sprite's list of frames: past the sparkle animation's 3 frames it is the next
  animation's), opaque (`Player.stages125DrawSparkleTrail`, `HdArt.sparkle`). Checked frame by frame
  against the jar on Chun-Nan act 3 (updates 1130-1179 and the drum launch 1310-1344): the sparkles are
  the jar's pixel for pixel.
- **Alpha copies, module by module**: with an alpha set the 240x320 build draws a sprite frame's modules one
  after the other, each blended by itself (where they overlap, they blend over each other); the port drew the
  frame as one picture, blended once (sparkle centres and after-image streaks fainter). Now each module is
  drawn by itself whenever an alpha is set (`Binding.drawModulesWithAlpha`): the after-images, the aura and
  the sparkles are the jar's pixel for pixel (Mazuri's boost from 38.8 s, with the level started on the jar's
  update).
- **Lists**: the 240x320 build makes every actor at load; the port's pooled lists are longer on this stage
  (pool 120): with 40 the rainbow rings before the goal were never made.

## Checked against the jar

The player's jar runs headless on the port's shim with the fixed clock (a private harness, not in the
repository); keys are pressed by update count after the first move in both games
(`-Dunleashed.stages125.keys`), and each update's position, speeds, state and path are compared. Results
(game pixels; speeds in the 240x320 build's units, 256 = 1 of its pixels per update):

| measure | 240x320 jar | port |
|---|---|---|
| running acceleration (from standing) | +192 per update | +192 |
| top running speed on flat ground | 6400 (6656 on paths) | 6400 (6656) |
| jump: first speeds | -5376, -4672, -3968, -3264 | same |
| full jump height on flat ground | 65.4 px | 65.4 px |
| dash panel (variant 40) | 7680 | 7680 |
| spring (variant 17) | 4864, -7680 | 4864, -7680 |
| side spring (variant 16) | 8704 | 8704 |
| diagonal springs (variant 1) | +-7680, -7680 | same, same positions every update |
| drum from below (variant 2) | -8192 | -8192 |
| rainbow ring (variant 34) | 0, -5120 | 0, -5120 |
| dash panel before the goal (record 48) | 11520 | 11520 |
| first loop: latch | update 70 at x 1257.6, path speed 7554 | update 70, x 1257.6, 7553 |
| swing release | jump -5376, x speed 768 then 1536 | same |
| caterpillar | 1.6 px/update, turn inset 1638, 2-update pause | same |
| knockback | -3072, -1536 | same |
| fish leap | 20, 18.4, 16.8 ... 0.8 px per update | same (from the trace) |
| same keys from the stage start (first move 59 updates after the level starts in both) | | exact (0.01 px) to update 251, 1.9 px at 252; the runs part at 253 |
| spring at update 186 | caught on update 186 | 186, same position |
| swing grab / release | updates 203 / 233 | 203 / 233, same position |
| item met on a side at 6656 (update 1136) | opens; pose 166, 20 updates, rising 1 px a update, then falls | same updates, places and frames |
| same keys, stage start to the goal (update 1405) and on to 1444 | | in step on every update (within 0.5 px), the same sprite, frame and flips |
| rings, drum pit to goal | +12 | +12 (with the 24 px pull) |
| ring counter, same keys, every update | | equal on all but 9 of 1445 (lost rings taken back 1-3 updates apart); Mazuri's replay: equal on all 1542 |

## Not matched yet

- **Ring counter**: the same on every update but 9 (of 1445): lost rings taken back 1-3 updates apart after
  the hits at updates 267 and 983 (scattered rings); the same totals.
- **Level clock**: the headless jar closes its dialogs at once (no text in the harness), so its clock
  starts about 1.1 s earlier than the port's after the opening.
- **Visual**: the 240x320
  build's cutscene bars are 35 of its pixels high (the game's 16).
- Apotos act 1's card after act 3 reads "LV 3 - Chun-Nan": that is the 176x220 game's own title for
  level 2 (its texts kept the 240x320 build's numbering); left as the vanilla game has it.

## Tests (Chun-Nan act 3)

- `Stages125Test`: its place (zone, story, title), off by default and its own option; 4/5 distances;
  converting it from the player's jar (pillars, drums, robots, fish, task sprites, start).
- `LevelConvertTest`: kinds 5, 8, 9, 11, 107; the task sprite mask; record positions (invented data).
- `M3gTest`: matrices, non-M3G data refused, PNG decoding (invented data).
- `ExtrasSettingsTest`: the `chunnan3` key.
- `Stages125RunTest`: the option alone changes no frame; ZONE1 ACT 3 to the results and rank in `x125`
  (after Mazuri's byte), "sn" keeps 203 bytes and holds no level 9, the save with the option off; story
  after act 2, and after act 1 with night stages skipped.
