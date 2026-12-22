# VERSION: CLASSIC / MOBILE

The player's own 240x320 jar of Sonic Unleashed (v1.2.5, "Mobile Java") has bigger, richer
art than the 176x220 build the port runs (v1.2.9, "Java Classic"): a Sonic with 215 frames instead of 38, a
boost aura, painted backgrounds, new title art. OPTIONS > VERSION switches the drawing to that art (the
setting was called ART before 0.3.0; its prefs file and key are still `art`, so saved choices carry over). Only images
are taken from it: game logic, levels, physics, sounds and hitboxes stay v1.2.9's. Nothing from either jar
is in the repository or the APK; the player picks their own 240x320 jar like the main game file.

## The 240x320 jar's format

Same Gameloft pack and sprite formats as v1.2.9 (`docs/formats` in the decomp), with one difference:
every pack entry is LZMA-compressed. The entry's flag byte has bit 0x80 set and the payload is an
"LZMA alone" stream (5-byte properties `5D 00 00 80 00`, 8-byte unpacked size, data). `unleashed.hdart.Lzma`
decodes it (pure Java, also on Android), `unleashed.hdart.HdPacks` reads the packs. After unpacking, the
game's own `Sprite` class reads v1.2.5 sprites unchanged.

| Pack | v1.2.5 contents |
| --- | --- |
| 2 | two fonts (v1.2.9: one) and the charmap (entry 2) |
| 5 | splash logos, title (7 frames: new painted art), HUD, menus |
| 7 | 42 gameplay sprites, same slot numbers as v1.2.9 for most; 10 slots that are empty in v1.2.9 hold art only this build has (boost aura 7/2, leaves and birds 7/9, ...) |
| 8-11 | tilesets, 20x20 tiles (v1.2.9: 16x16), new art; entry 0 is a whole painted background |
| 12-22 | 11 levels: Chun-Nan 1, 2 (night), 3; Apotos 1, 2; Apotos boss; Spagonia 1, 2 (night); Mazuri 1, 2 (night); final boss |
| loose | icon, and three textures of 3D models (clock tower, pillars); the .m3g models are not images |

The levels are different maps (2-3 times longer, other objects), not v1.2.9's with bigger tiles, so the
ground tiles can't be drawn on our levels; MOBILE keeps the Classic ground. Using that build's own
levels is for later (likely through a decomp of that version). First test: the stages this game doesn't
have, played with this game's code (Mazuri act 1, `docs/STAGES125.md`).

## Extractor (developer tool)

```
gradle -q --offline :desktop:installDist
desktop/build/install/desktop/bin/desktop hd-art --jar game_240x320.jar [--classic game.jar] [--out DIR] [--sheets DIR]
```

Writes a cache of the player's own art (default `hd-art-cache/v125` under the user's home folder; refused inside any git checkout):
`sprites/p<pack>_e<n>/` (`sprite.json`: frames with position and size, animations as
`[frame, time, x, y, flags]`; `payload.bin`: the unpacked sprite; `frames/fNNN.png`), `levels/p12..p22/`
(`bg.png`, `fg.png`, `layers.json`, the unpacked entries), `loose/`, `index.tsv` and, with `--classic`,
`mapping.tsv` (each v1.2.5 sprite against the v1.2.9 one in the same slot: counts, size ratio, status,
"ONLY IN 240x320"). Contact sheets go to the system temp folder (`hd-art/sheets`) by default. Never commit or share any of it.

## How the switch works

- `unleashed.hdart.HdArt`: the setting (`setMobile`), the installed jar (`install(HdPacks)`), and the
  lookup. Every `Sprite.load` asks `HdArt.bindClassic(payload)`; the payload's CRC32 and size identify the
  v1.2.9 sprite (`ClassicIds`), so the Classic game and Advance mode both get the art.
- `Binding`: how one Classic sprite is drawn with v1.2.5 art. `Sprite.paintAFrame` / `paintFrame` ask it
  first; it returns false (Classic art drawn) for anything unmapped, so a gap never breaks the game.
  Default rules: same animation number, animation frames matched by time (the middle of the Classic frame,
  as a share of the animation), plain frames by number only when the counts are equal, scale 4/5.
- No blur: nothing is ever smoothed. The v1.2.5 art is 1.25x the Classic world (20 px tiles),
  so in MOBILE the screen is drawn at 5/4 (`DisplayAccess.setRenderScale(5, 4)`: 220x275 for
  176x220; the game keeps its own coordinates, `Graphics` scales them). On that screen the v1.2.5 art is
  drawn at its own pixel size (`Graphics.drawNative`) and the Classic art that stays (ground tiles,
  font, HUD bars) nearest-neighbour x1.25. Anchors are the Classic sprite's, so hitboxes and level
  geometry stay right. Where a screen isn't 5/4 (tools) the art is nearest-neighbour
  4/5. `HdArt.drawMode`: HIRES (default), BIG (176x220 screen, the art at its own size, 25% bigger),
  NEAREST (176x220, 4/5 nearest); desktop `--art-mode hires|big|nearest`. CLASSIC keeps the
  1/1 screen and the old drawing code. Results are cached per frame, offset, flip, palette and scale.
- Screen art laid out for 240x320 is lined up with the Classic piece it stands for (`Binding.align`:
  an edge or the centre of the v1.2.5 frame meets the same edge of the Classic frame), so it can be
  drawn at its own pixels on the v1.2.9 layout.
- Area tables, one file each so they can be worked on apart: `MapCharacters` (Sonic, boost, homing,
  effects), `MapObjects` (objects, enemies, bosses, items; backgrounds), `MapUi` (HUD, menus, title,
  splash, fonts, trick buttons). Builder: `Binding.to("7", 0).anims(...).aframes(anim, ...).frames(...)
  .scale(num, den).offset(dx, dy).animOffset(anim, dx, dy).align(anim, rule).alignAll(rule)
  .alignFrames(rule).palettes(...)`.

## Objects, enemies, bosses and backgrounds (MapObjects)

Every pack-7 object sprite has a full table: each Classic animation names its v1.2.5 animation or stays
Classic. Matched by role and look on side-by-side sheets, then checked by bounding box at world scale
(the bottom, i.e. the feet and contact points, within 1-2 Classic pixels; the rest within a few pixels
unless noted). Two rules hold everywhere: a Classic animation or animation frame that draws nothing
never gets v1.2.5 art (v1.2.5 fills many of those slots with art of its own), and the plain-frame
path is never used for objects (they are all drawn through animations).

| v1.2.9 | v1.2.5 | Notes |
| --- | --- | --- |
| 7/1 springs, rainbow hoops, dash pads | 7/1 | by number (16-40, 44, 57-72); 54-56 and 73-77 are empty in v1.2.9 (v1.2.5: Chun-Nan pillars, vines) |
| 7/4 Egg Fighter | 7/4 13-18, 32, 49-57 | v1.2.5's enemy sheet holds all enemies; at its own pixels (no-blur rule), about 5 px taller than Classic, feet on the ground line |
| 7/5 vines (swing arcs) | 7/5 14, 15 | v1.2.5 7/5 is mostly scenery |
| 7/6 rings, monitors, emeralds | 7/6 | 0-16 by number; emeralds reordered (v1.2.5: dull, shining, still per colour); the still emeralds and the ring sparkle sit lower in v1.2.5, offset to the Classic anchor |
| 7/7 goal | 7/7 | big ring (3, 4) moved up 21 px to the Classic centre |
| 7/8 bubbles, seaweed | 7/8 | the still bubbles 2-4 use the bubble's first frame (v1.2.5 2-4 are water lines) |
| 7/10, 7/11, 7/12, 7/20, 7/21, 7/26, 7/27, 7/34, 7/37 | same slot | by number; Classic-empty animations stay empty (v1.2.5 adds spiked balls to 7/12, diagonal platforms to 7/37) |
| 7/14 fish robot boss | 7/14 | by number; the white flash (14) is v1.2.5's flash frame; v1.2.5 is wider (side pods) |
| 7/15 Spagonia scenery | 7/15 18, 31, 34 | the two curved pieces have a little extra rubble at their foot in v1.2.5 |
| 7/24 small fx | 7/24 | 5, 6 only |
| 7/28 flame jets | 7/28 | the turret (7, 8) is v1.2.5's turret 1 frame 0 (v1.2.5 7, 8 are fireballs) |
| 7/30 Eggman boss | 7/30 | by number; the empty slots stay empty (v1.2.5 has Eggman on foot there) |
| 7/36 spikes | 7/36 0 | 1 is the same static spike in v1.2.9 (v1.2.5 1 retracts) |
| 7/38 piranha | 7/4 0-4, 59 | v1.2.5 moved it into the enemy sheet |
| 7/39 caterpillar | 7/4 5-12, 27, 30, 59 | the smoke's empty first frames stay empty |
| 7/40 curls | 7/38 | v1.2.5's slots 38-41 shifted |

**Stays CLASSIC** (no clean match): 7/4 anim 4 (the Egg Fighter's blink-out: no such sequence in v1.2.5),
7/14 anim 32 (boss with the four blue orbs), 7/24 anims 2-4 (orange fireballs: empty in v1.2.5's slot).
7/22 (trick buttons) is MapUi's; 7/25 and 7/29 have no Classic art. The v1.2.5-only sprites (7/2, 7/9,
7/16, 7/18, 7/23, 7/29, 7/31-33, 7/39 Egg mech, 7/40 sparkles) have nothing in v1.2.9 to stand in for.
The ground tilesets stay Classic. Not seen in play: the bosses (7/14, 7/30) and the boss stages, which the
desktop Advance runner doesn't load; their tables rest on the sheet and bounding-box checks only.

**Backgrounds.** MOBILE draws v1.2.5's painted background in place of layer 0: Chun-Nan 1 (lv0) p12,
Chun-Nan 2 night (lv1) p13, Apotos 1 / 2 / boss (lv2-4) p15 / p16 / p17, Spagonia 1 (lv5) p18, Spagonia 2
night (lv6) p19, Spagonia boss (lv7) p18 (v1.2.5's p22 is drawn with the Mazuri tileset, a desert town).
The picture is built at run time from the player's jar (level entries 0-2 and the tileset given by
v1.2.5's stage table, palette 1 for its night stages) at its own pixel size and kept per level (drawn
1:1 on the 5/4 screen, a nearest-neighbour copy elsewhere).
Scroll: across, v1.2.5's own rule, camera x * bgCols / levelCols (repeating; the picture moves at the
share of the stage its width is); down, proportional over the stage's height so the picture always
covers the view (our levels are 2-3 times shorter than v1.2.5's, so its own vertical factor would scroll
past the picture's bottom). A single layer: the Advance-style bands were not needed, the picture reads
well as one slow layer. Hooks: `Entity.drawLayer` (Classic; layers 0 and 1 share one opaque buffer, so
in MOBILE layer 1's tiles are drawn straight over the picture, the original's unbuffered path, and
the buffer is marked out of date for CLASSIC), `LoadedStage.drawLayer` (Advance).

## Platforms

- Android: OPTIONS > VERSION tab > VERSION (CLASSIC / MOBILE; greyed out "NO JAR" until the 240x320 jar
  is added, pressing it then opens the file picker), with HUD under it and the 240x320 STAGES rows
  (MAZURI, CHUN-NAN 3, docs/STAGES125.md) under them, then BACKGROUND SCROLL: ORIGINAL / PARALLAX (prefs file
  `art`, key `bg_scroll`, int; `GameOptions.backgroundParallax`): ORIGINAL keeps the 240x320 backgrounds still
  up and down as v1.2.5 does (its 340 px layer on its 320 px screen); PARALLAX moves them down too, at the rate
  they move across, from their place at the stage's start, with their top and bottom rows going on past
  them (in the game: OPTIONS > DISPLAY > BG SCROLL; the stage editor's backdrop follows it). Main menu: ADD MY 240x320 JAR (MOBILE) / FORGET MY
  240x320 JAR. PC: SETTINGS > VERSION (the same rows; FILES: 240x320 JAR (MOBILE) ADD / FORGET). In the
  game (MENUS: NEW): OPTIONS > DISPLAY > VERSION. Bug reports: `Version: classic|mobile`.
  The jar is checked (Sonic Unleashed, not 1.2.9, its sprite packs unpack and decode) and kept unchanged in
  the app's private files (`files/hdart/game_240x320.jar`); prefs file `art`, key `art`. The game screen
  applies it before drawing (`ArtSettings.apply`). The check also wants the 240x320 build
  (Sonic with 170+ animations, a 240 px wide title, level packs up to 22). In MOBILE (VERSION or HUD) the
  game screen is always scaled sharp (nearest), whatever DISPLAY > SCALING says (no blur), so DISPLAY >
  PIXELS (FILL / WHOLE) applies then too. The PC's game window does the same (`PrefKeys.pictureScaling`).
- Desktop: `--hd-jar FILE [--art mobile|classic]` on every command (or `UNLEASHED_HD_JAR`).

## UI area (MapUi: packs 5 and 2, trick buttons 7/22)

Screen art is drawn at its own pixels too (no blur; it was 11/15 before that rule). The v1.2.9 code still
places every piece, its text, clips and meters, so each anim is lined up with the Classic box
(`Binding.align`): top bars by their top edge, bottom bars by their bottom edge, soft-key tabs by their
outer and bottom edges, everything else by its centre. Bars and the title picture wider than the screen are
centred and lose their sides. Checked at 176x220 and 391x220 (the spread bars and the mirrored
title sides work with the new art).

| Classic sprite | MOBILE | Notes |
| --- | --- | --- |
| 5/0 splash logos | 5/0, same frames | 137x37 against 141x38, centred by the game |
| 5/1 title | 5/1 anims 0-2 (frames 4, 5, 6) | New painted 240x320 picture at its own pixels, centred and moved down 4 px so the logo's top stays on the 220x275 screen; the sides and the bottom edge go off screen. The menu and story backgrounds (anim 1) are v1.2.5's lighter version of the picture, with its own copyright line at the bottom. |
| 5/3 menus | 5/3, all 23 anims by number | Title, bottom and panel bars, soft-key tabs, buttons (selected, normal, disabled: v1.2.5's disabled button is grey), slider, panel lines, yes/no buttons, wide stage-list buttons. Buttons at their own pixels (153x26 on the 220x275 screen, Classic 115x22 = 144x27 there). |
| 5/2 HUD anims 3, 4 | 5/2 anims 6, 7 | Countdown gauge frame and fill (same size; the fill is v1.2.5's animated one) |
| 7/22 trick buttons | 7/22, 41 anims by number | World art, own pixels |

Stays CLASSIC:

- **Font (2/0)**. v1.2.5's main font (2/0) has the same 255 glyph frames, charmap and 7 palettes, but its
  advances are wider (capitals 10 px against 6): 7.3 px at 11/15, so every v1.2.9 layout, which keeps
  v1.2.9's advances, would overlap. Scaled to fit (3/5) it is unreadable. The second font (2/1) fits
  (capitals 7 px, 5.6 at 4/5), but it has only 5 palettes (no yellow, red or outlined grey) and its 1-pixel
  strokes break when scaled down (O and N lose columns). Tried in game: story and controls text and the
  speaker labels became unreadable, so all text keeps the Classic font.
- **HUD bars (5/2 anims 0-2, 5-14)** with HUD = CLASSIC. The v1.2.9 HUD is two full-width bars whose
  numbers, erase rectangles and meter clips the game places at fixed pixels, so v1.2.5's HUD (a different
  layout) can't be swapped in piece by piece. It has its own setting instead: HUD = MOBILE, below.
- **Scroll arrows (5/2 anims 15-18)**. v1.2.5 has no separate arrows.
- **Chip portraits**. Neither build has dialogue portraits in packs 5 or 2: the cutscene dialog box is
  drawn by the game code with the font, and Chip himself is a level actor (pack 7, the objects area).
- **Unused v1.2.5 art**: title frames 0-3 (two 240x180 pictures, with and without the logo; the logo
  alone, anim 2, is mapped but v1.2.9's code never draws it).

## HUD: CLASSIC / MOBILE (MobileHud)

OPTIONS > VERSION > HUD. MOBILE draws the 240x320 build's own in-stage HUD in place of the v1.2.9
bars; CLASSIC keeps the bars. Like VERSION it needs the player's 240x320 jar (greyed "NO JAR" without it).
Until the player picks one, the HUD follows VERSION (MOBILE with MOBILE, CLASSIC with CLASSIC);
after that either HUD goes with either version. Saved with the VERSION setting (prefs "art", key "hud"; absent =
follow the version; FORGET MY 240x320 JAR clears it). Desktop: `--hud mobile|classic` (default: as `--art`).

- **Drawing only.** `Game.paintMobileHud` runs the Classic HUD step's game work unchanged (the level
  clock, its 9:59 cap, the 999-ring cap, all skipped during a cutscene dialog as before), works out the
  same values the Classic HUD shows (the timer text, the 3-digit ring count, lives, speed = speed² / 484,
  boost = energy / 100, boss = boss health / 8, or / 6 for the last boss, the countdown gauge) and hands
  them to `unleashed.hdart.MobileHud`, which only draws. Checked: Chun-Nan 1 (Classic gameplay, 1654 frames)
  with HUD = CLASSIC and HUD = MOBILE shows the same level picture in every frame (rows 60-229, outside
  both HUDs), so the game runs the same and the numbers are the same.
- **Layout as on the 240x320 screen.** v1.2.5 draws its whole HUD as one picture centred on the 240x320
  screen (5/2 frame 3; 9 with the ring icon red, flashing at 0 rings; 23 / 25 in boss fights). It is cut at
  the screen's middle line: the lives icon and the TIME panel hang from the screen's top left, the SPEED /
  RINGS panel with the boost meter from its bottom left, at the same distance from those edges as on
  240x320 (on the 220x275 screen and on widescreen). The meters are v1.2.5's fills (5/2 frames 12, 13,
  27, drawn 15 rows below their frame offsets, as anims 1 and 2 do), cut to the value: speed 59 px,
  boost 121 px (49 in the boss HUD's player slot), boss 53 px emptying from its left end as in Classic.
  The countdown gauge is v1.2.5's (frames 4-8) under the TIME panel. The boss panel is 230 px wide; on
  the 220 px wide screen it moves 10 px left so that its BOSS label stays on screen.
- **Numbers** in v1.2.5's fonts and palettes, as on the original: lives and time in the main font (2/0,
  palette 0: white on navy), the ring count in the small font (2/1, palette 1: white on black), with the
  jar's own character map (pack 2 entry 2). The timer is written as the 240x320 HUD writes it, with a
  full stop before the hundredths ("1:02.7"; checked on a recording of the original: the hundredths
  are not padded, as in Classic); it is the same clock as the Classic timer ("1 : 02 : 7"). Positions measured on a recording of the 240x320 original: digit
  tops at rows 8 (lives), 31 (time) and 306 (rings).
- **Bands.** The game's level view stays 176x188 between two 16-row bands (camera and view are game
  logic). With the MOBILE HUD the stage is also drawn in the bands, so the 240x320 pieces hang over the
  picture as on 240x320. Drawing only: the camera, the view and what the game updates stay the
  original's (Entity.bandTop / bandBottom; layers 0 and 1 are drawn straight to the screen over the view
  and the bands, actors as usual with the clip widened). Tile rows the original camera can never show
  stay undrawn. Where the ground's map ends inside the bottom band (the camera at the stage's bottom: the
  original's bottom bar hid what is past the map, e.g. Spagonia act 1's start), its last row carries on
  down to the screen's edge, so the floor isn't cut off (`MobileHudFloorRunTest`); a Classic background layer that ends inside a band carries on with the first / last
  whole row the view shows; the painted MOBILE background keeps its place and its top / bottom colour
  fills past its edges. Objects the game hasn't brought in yet appear as they reach the bands.
- **Advance gameplay** (day stages on the Advance engine) draws the MOBILE HUD too, from the Advance
  stage's own values (lives, timer, rings, speed = (speed % of boost speed)² / 10000, boost energy, air),
  and fills the bands the same way (`AdvanceStage.draw`: layers 0 and 1 drawn over the whole screen;
  camera and view unchanged). HUD = CLASSIC keeps the Advance stage's Classic-style HUD.
- **No blur.** With VERSION MOBILE the screen is drawn at 5/4 (`HdArt.hiresScreen`), so the 240x320
  art and the HUD are at their own pixels and the Classic art that stays (font, ground) is
  nearest-neighbour x1.25. CLASSIC with HUD = CLASSIC keeps the 1/1 screen and is frame-identical
  to the game without a jar. CLASSIC with HUD = MOBILE: the HUD layer, below (in 0.3.0 it used the
  5/4 screen too, so all the Classic art, the menus' text included, came out x1.25: some pixel columns
  and rows doubled, "smeared").

### HUD layer (VERSION CLASSIC, HUD MOBILE)

The game screen stays the plain 176x220 (or widescreen) one, so every Classic pixel stays whole, and
the MOBILE HUD is drawn on a layer of its own, 5/4 the screen (220x275; 489x275 at 391 wide), at the
240x320 build's own pixels. The platform draws the frame as before and the layer over it at a whole
scale of its own, the nearest to the frame's (`unleashed.port.HudLayerFit`: 1920x1080 FILL, the frame
4.9x, the HUD 4x), from the frame's left edge, its top half from the frame's top and its bottom half up
from its bottom, nearest neighbour only. So the two can't drift apart by more than the rounding (a few
screen pixels at the HUD's far edge).

- **Where.** `MobileHud.paint` asks `DisplayAccess.beginHudLayer(g)`: on a 1/1 screen of a platform
  that takes the layer (`DisplayAccess.setHudLayerSupported`, set by Android's GameActivity, the PC's
  `HdJar.apply` and the desktop runner) it draws there; anywhere else on `g` as before (a platform
  without the layer keeps the 5/4 screen: `HdArt.hiresScreen`). Classic and Advance gameplay alike.
- **Order** (shim `HudLayer`). What the game draws on the screen after the HUD covers it, as when the
  HUD was on the screen: while a HUD is on the layer, the screen's Graphics marks every pixel it writes
  on a row the HUD reaches (solid fills, lines, text and opaque images by their rectangle, images with
  transparency by their drawn pixels), and the platform gets the layer less the HUD pixels whose screen
  pixel was drawn over (`Host.presentHud`, right before `present`). So soft keys, dialog boxes, fades,
  the pause and result panels and the next frame's stage cover it; drawing the HUD again clears the
  marks; when nothing of it shows (a menu, a loading screen) the layer is off until the next HUD.
- **Pause menu (MENUS: NEW).** The kept stage picture keeps its HUD: the layer as it showed is copied
  and dimmed with it (`DisplayAccess.copyHudLayer`, `InGameMenus.dimLayerPixels`) and put back over the
  picture each time it is drawn (`restoreHudLayer`).
- **Bands.** The stage is still drawn in the bands above and below the view (as above), under the HUD.
- **In the game's OPTIONS (MENUS: NEW)** HUD MOBILE with VERSION CLASSIC applies at once.
- **Screenshots.** The PC's F12 and the desktop runner's shots and frame dumps of a frame with the layer
  are the frame 5x with the HUD 4x over it (every pixel whole; 880x1100 at 176x220).
- Tests: shim `HudLayerTest` (the layer's size and order), desktop `HudLayerRunTest` (main menu and a
  stage with CLASSIC + HUD MOBILE: the plain screen, every Classic pixel 5x5 in the shot), pc
  `PcScalingTest` (the window draws the layer at whole pixels).
