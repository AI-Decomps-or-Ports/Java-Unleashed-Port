# Stage editor

An editor for the Unleashed day stages, made so they can be made longer than the short originals
and played in Sonic Advance 2 Redux. The PC editor and the phone editor share one Java core, the
`editor` module. It paints tiles, places objects (every enemy and object of the day stages, by
name and group, with what they do drawn on the stage), lays rings, draws ground lines, slopes and
loops, drops stamps cut from the original stages, joins and stretches sections, checks the stage
and test-plays it.

## How to make a stage longer
1. **Open an original** (PC: FILE > NEW FROM AN ORIGINAL; phone: FILE > NEW FROM ORIGINAL). It becomes section 1.
2. **Add room after it.** SECTIONS: choose the section, mode RUNWAY, a width (PC: the spinner; phone:
   WIDTH 20 / 40 / 80 / 160), then **+ AFTER** (or LONGER >). A runway carries the floor on, so Sonic keeps running.
   An original keeps its own size (the format can't crop an import), so LONGER on it adds a runway.
3. **Fill it.** STAMPS: a loop (with its art and ground line: the game makes its layer switches), a
   spring chain, a boost ring run, a checkpoint area. RINGS: drag a line, an arc or a circle.
   OBJECTS > ENEMIES: the Egg Fighter, the Red Crawler, the Piranha; their boxes show where they
   see Sonic. LINE: slopes and curves of ground; LOOP for a loop of any size (path only).
4. **Move the goal** to the new end: placing a GOAL moves the old one.
5. **CHECK**: every problem has a place (click / tap it to go there) and a fix. Then **PLAY** from the
   pointer, a checkpoint or the start. The cyan line drawn afterwards is where Sonic went (a red X where he died).
6. **SAVE.** The file holds only ids, positions and params; an original with additions is saved as
   the import plus `addObjects` / `addPaths`. Versions are kept as you work (FILE > VERSIONS).

Nothing has to be drawn: the editor only uses the tiles and objects that already exist. It reads
their pictures from the player's own game file every time it runs.

## Rules
- **No game data in git or in stage files.** Tiles, sprites and the original stages are decoded at
  run time from the player's jar (PC: `--jar`; phone: the unpacked `files/game`). A saved stage
  holds only ids, positions, params and names. `EditorFileTest` checks every value of a saved file,
  using all four original stages with joined sections.
- Screenshots contain game art, so they go under `/tmp` only (`/tmp/editor2`).
- The save format **is the stage description format v1** (docs/STAGE-FORMAT.md in
  Unleashed-Advance-2-Redux). The reference code is in `unleashed.advance.stage` (`StageDescription`,
  `Json`, `StageLoader.load(LevelData)`). The editor builds on it and doesn't keep a second model of the
  stage. The only change to it: `StageDescription.sections(root)` gives each section resolved on its own
  (imports read, edits applied) for the editor. `toLevel` is unchanged. The `game` module is not changed.

## The pieces (module `editor`, pure Java)
| Class | What it does |
| --- | --- |
| `StageDoc` | The document, shaped like a stage description: name, music, tileset, the repeating background, and sections. `fromOriginal(level)` makes one section that **imports** the original level. `blank(...)` makes an empty stage. |
| `Section` | A format section: id, `at`, a grid of 16 px cells (tile id, flips, collision shape), objects, paths and extra layer switches, section-relative. An importing section remembers what the import gave, so it is saved as the import plus the edits. |
| `DocObject` | One actor record `{kind, id, x, y, activation, params}` (the format's objects), plus helpers that read it the way the loader maps it (type, sprite, animation, mirroring, region, rows of rings). An extra layer switch is the format's pseudo kind -2. |
| `DocPath` | One format path (polyline, path flags, segment flags). |
| `Editor` | Every edit, each one undoable: paint, erase, fill, pick, place / move / flip / delete objects, set params, select, copy, cut, paste, move and delete rectangles (tiles, objects and the path pieces inside), add / remove / nudge / rename / **extend** sections, **place many** (ring shapes), **pick several objects, align and spread them**, **mirror a selection** (tiles and their flips, painted slopes, objects with their facing, spring and boost directions, enemy and crusher boxes, regions, switch layers, lines reversed so their solid side stays below), **stamps**, **ground lines** (add, delete, move / insert / delete points). |
| `History` | Undo and redo, with steps (one brush stroke, one paste, one new section = one step), 200 steps. |
| `Sections` | Joining: a RUNWAY (empty, with the neighbour's floor carried on), a BLANK, or a COPY of the neighbour (a copy of an imported section is the same import again), put before or after it. The sections beyond move over to make room, and the new section is lined up so its floor meets the neighbour's floor at the seam. |
| `Palettes` | Every tile of a tileset with the ground it brings, and every object the day stages use (plus the shield and invincible boxes), with its first use's params, its original sprite, a **name**, a **group** and a one-line help; `filter(query)` searches names, groups and help. |
| `Trajectory` | Where a spring, dash panel or boost ring sends Sonic: the runner's launch (converted speeds, no air drag, straight boost rings) played with the real `Player` on the built stage, until he lands, reaches another launcher (a chain), leaves the stage or 3 s pass. |
| `Overlays` | What the editors draw over the stage: enemy boxes ("sees Sonic"), the patrol line (48 px in from each side) and the 80 px charge, the piranha's 110 px leap, platform travel, crusher boxes, regions, placed and loop layer switches (`R>1 L>0 G`), the launch arcs (red if Sonic leaves the stage or falls into a pit). |
| `RingTool` | Rings in a line, an arc (bowed) or a circle, evenly spaced (default 24 px). |
| `PathTools` | Ground lines: a slope, a curve (points about every 16 px), a loop of any radius (40 to 128) with the original loops' segment flags, so the loader splits its layers and makes its three switches. |
| `Stamp`, `Stamps` | Stamps: the built-in ones cut at run time from a tileset's originals (up to three loops with art, line and the objects on them; a spring chain; a boost ring run; a checkpoint area) and the player's own (`.stamp.json`: ids, positions, params, shapes). |
| `Navigator` | Places to go: start, checkpoints, goal, sections, problems. |
| `Minimap` | The whole stage one pixel per tile (each tile's average colour) plus dots for the start, goal, checkpoints, enemies and launchers. |
| `Versions` | The last 20 versions of each stage, restore, the recent files list, duplicate. |
| `TileShapes` | The ground each tile has in the original stages (see "Painting a tile paints its ground"). |
| `Shapes`, `Ground` | The collision shapes of a cell, and how painted ground becomes format paths. |
| `DocFormat` | Reading and writing: the document to and from a stage description, through `StageDescription` and `Json`. |
| `DocBuilder` | Builds the stage the way the Redux build does: `DocFormat.toMap` (full), then `StageDescription.toLevel`, then `StageLoader.load(LevelData)`. It can put the player's start anywhere. |
| `Validator` | The checks (see "Limits and checks"); every problem has a place and a fix hint. |
| `TestPlay` | An `AdvanceSession` on the built stage from a point: the real runner, physics, objects, camera, HUD and pause menu. `TestPlay.Run`: 99 lives (dying sends Sonic back to the last checkpoint; if they run out the run starts again), instant restart, the trail and the deaths, the numbers overlay (speed, x / y speed, state, ground or air, layer, angle, boost, position, rings, time). Test-play inside Redux has to wait until Redux can load a `.uastage` at run time. |
| `ChunkRenderer` | Draws the document in 128 px pieces (picture, collision overlay, layer overlay) for both editors. A piece is redrawn only when the cells and objects it covers change. |
| `Art` | Tilesets and object sprites from the game files. |

An original stage opened as a document and built back with `DocBuilder` is **the same stage**
`StageLoader` makes: pixel for pixel on both collision layers, object for object, with the same
scripted and ground paths (`EditorTest.originalStagesRoundTrip`, all four stages, also through a
saved file). Saved unchanged, an original is only `{"import": {"level": n}}` and empty edit lists.

### Painting a tile paints its ground
The original's ground comes from two places: a code per cell (solid or deadly) and the path lines
(slopes, loops, thin floors). That way a slope tile on its own carries no ground. So for every tile id
the editor learns, at run time, the pieces of ground path that cross that tile most often in the
original stages of its tileset (and the code it carries most often). A painted tile takes the
shape the palette shows for it:

| Palette mark | Shape | When |
| --- | --- | --- |
| red | SOLID | the tile mostly carries code 1 |
| magenta | DEADLY | the tile mostly carries code 2 (spike pits) |
| cyan | TILE | the tile mostly has ground path through it: slopes, loop pieces, thin floors |
| none | EMPTY | decoration |

### Collision shapes and how they are saved
| Shape | Saved as |
| --- | --- |
| EMPTY, SOLID, DEADLY | collision code 0, 1, 2 |
| TILE | code 0 plus the tile's learned path pieces |
| PLATFORM | code 0 plus a flat path along the cell's top (a one-way floor) |
| SLOPE UP / DOWN (45 degrees), SLOPE UP LOW / HIGH and SLOPE DOWN HIGH / LOW (22.5 degrees, two cells) | code 0 plus a sloping path |

The pieces of painted cells that meet end to start (within 2 px) are joined into one path, with
the solid side below (pieces are kept "solid side right of travel"). Then the loader rounds the corners,
makes the ground bands (one-way up to 45 degrees), and finds loops, exactly as for the original's
paths. These paths get ids from 28672 (`DocPath.GENERATED_ID`) up and the note "painted ground
(editor)". The painted shapes are saved beside them in the editor's own section field
`"editorShapes": [[col, row, shape], ...]` (TILE 16, PLATFORM 17, SLOPE UP 18, SLOPE DOWN 19,
UP LOW 20, UP HIGH 21, DOWN HIGH 22, DOWN LOW 23). The format's readers ignore unknown fields.
When the editor reads the file back it drops those paths and paints the shapes again.

### What the loader adds by itself
As for an original stage: a HAZARD on top of each run of code-2 cells, a pit HAZARD where the
stage's bottom row is open, the ground bands, loops (layer splits plus their three layer switches),
rides (rails, corkscrews, water runs) and attach points. The LAYERS view shows them. Layer switches
you place are saved in `layerSwitches`.

## Objects
Named after their sprites in pack `/7` and the decomp's docs/objects.md (no names are in the game
files; the decomp leaves enemy species unverified):

| Group | Objects |
| --- | --- |
| PLAYER | PLAYER START (FLIP: faces left) |
| RINGS & ITEMS | RING, ITEM BOX: RINGS / BOOST / SHIELD / INVINCIBLE / 1-UP, BIG RING |
| SPRINGS & BOOSTERS | SPRING by direction (UP, UP-RIGHT, RIGHT (GROUND), ...; MIRRORED: the art's mirror flag), BOUNCE DRUM, DASH PANEL LEFT / RIGHT, BOOST RING by direction (ARC: the ones without the no-gravity flags) |
| ENEMIES | EGG FIGHTER (kind 4, the blue robot: patrols, charges), RED CRAWLER (kind 39, the red crab-like crawler: patrols, charges), PIRANHA (kind 38: leaps from its box); FACING LEFT variants |
| HAZARDS | TOUCH HAZARD, CRUSHER BLOCK |
| PLATFORMS & MOVING THINGS | WOOD / STONE / CRUMBLING PLATFORM (SIDEWAYS, UP-DOWN when it travels), BUBBLE LIFT (by its time), SWING POLE |
| TRIGGERS & LAYERS | LAYER SWITCH, WATER AREA, CAMERA AREA |
| CHECKPOINTS & GOAL | CHECKPOINT, GOAL, END SIGN |
| DECORATION | VINE, PILLAR MARK, ARROW SIGN, START MARKER |

Inspector param names follow docs/objects.md: enemies {facing left, variant, box left / top /
width / height (relative), layer, group, order, hits}; launchers {mirrored, variant, speed x / y,
layer, no gravity, no control}; platforms {variant, axis, speed, wait, travel}.

## PC editor
```
desktop editor --jar game.jar [--level 0|2|3|5 | --open file.stage.json]   # any stage description
desktop editor --jar game.jar --level 0 --shots /tmp/editor2     # scripted tour: screenshots, a check, a test-play, then quits
```
It uses the launcher's colours and the Silkscreen font (taken from `app/src/main/assets`). The
tour keeps its versions and stamps under the shots folder, not in `~/.unleashed-editor`.

Menus: FILE (new from an original, open, **open recent**, save, save as, **duplicate stage**,
**versions**), EDIT, VIEW (zoom to fit, go to start / goal / next checkpoint / next problem, GO TO),
PLAY (from the pointer / the next checkpoint / the start, clear the trail, check), HELP (**keys**, how
to make a stage longer). The tool bar holds every tool with its key, the SHOW toggles (BG, TILES,
OBJECTS, WHAT THEY DO, COLLISION, LAYERS with an **opacity** slider, GRID, RULER, TRAIL, SNAP 8), FIT,
CHECK, PLAY, KEYS; under it the tool options (ring shape and spacing, the arc / curve bow, the loop
radius) and what the tool does. Left: sections (with < LONGER, LONGER >, < SHORTER, SHORTER >) and
the **map** (click or drag to go there). Right: TILES, BG, SHAPES, OBJECTS (FIND box and group list;
drag an object onto the stage), STAMPS (SAVE SELECTION AS STAMP, DELETE MY STAMP), PROBLEMS (click to
go there; the fix under each), GO TO; the inspector below (ALIGN / SPREAD / MIRROR / AS STAMP for
several objects or a box). The status line shows the pointer's pixel and tile, the section and the zoom.

| Input | What it does |
| --- | --- |
| left mouse | uses the tool |
| right mouse | picks the tile (or the shape, on the collision layer) under the pointer; with SELECT, OBJECT or RINGS it selects the object |
| middle drag, or Space + left drag | pans |
| wheel, `+` / `-` | zooms around the pointer (12% to 800%) |
| arrows | pan |
| `B` `E` `G` `S` `O` | brush, erase, fill, select (Shift+click picks several objects), object |
| `R` | rings: drag a line, an arc or a circle |
| `L` `C` | slope line / curve: drag from one end to the other |
| `K` | loop: click above flat ground |
| `V` | edit points: drag a point; Ctrl+click or double-click a line adds one; Delete removes it |
| `T` | stamp: click where its bottom middle goes |
| `Z`, Home, End, `N`, F8 | zoom to fit; go to the start, the goal, the next checkpoint, the next problem |
| `F` | flips the selected object (for the start: which way it faces), or the brush |
| `H` | mirrors the selection |
| Delete / Backspace | deletes the selection, the picked objects or the point |
| Ctrl+C, Ctrl+X, Ctrl+V | copies / cuts the selection, pastes it with its top-left at the pointer |
| Ctrl+Shift+T | saves the selection as a stamp |
| Ctrl+Z, Ctrl+Y | undo, redo |
| Ctrl+N, Ctrl+O, Ctrl+S, Ctrl+Shift+S, Ctrl+D | new from an original, open, save, save as, duplicate |
| `P`, Shift+`P`, Ctrl+`P` | test-play from the pointer / the next checkpoint / the start |
| Ctrl+K | check |
| F1 | the keys list |
| Esc | clears the selection; in test-play: back to the editor |

- **Test-play** opens in the stage's place, at the game's 220 lines, scaled up with sharp pixels.
  Arrows run, Space / X / Up jump, Shift / C / Enter boost, Down crouch / roll, P pauses, **R restarts**,
  **F1 shows / hides the numbers**. Esc, or clearing the stage, returns to the editor, which draws the trail.
- **Safety:** a version every minute while something changed, and when you discard changes
  (`~/.unleashed-editor/versions/<stage>/`, the newest 20); FILE > VERSIONS restores one (as unsaved
  changes). Opening, new and quitting ask about unsaved changes. Stamps are in `~/.unleashed-editor/stamps`.
- **Files:** stage descriptions (`.stage.json`). A saved file goes straight into the Redux build:
  `desktop sa2-export --jar game.jar --stage file.stage.json --out dir`, then `sa2convert.py`.

## Phone editor
**STAGE EDITOR** on the launcher's main menu opens it. It opens the last stage worked on, or the
original Chun-Nan ACT 1. It is drawn like the launcher: Ui's palette, Silkscreen, half-resolution
chrome with sharp pixels, over the stage drawn at the screen's own resolution. Checked at the S24
FE's 2340 x 1080 and the Retroid Pocket Duo's 1920 x 1080 (`EditorShotTest.polishScreens`). The
first time, a help card explains the gestures (the ? button shows it again).

| Touch | What it does |
| --- | --- |
| one finger | uses the tool: PAINT / ERASE tap or drag, FILL taps, SELECT drags a box and taps objects to pick several, OBJECT places (or selects the one you tap, drag it to move it), RINGS drags a line / arc / circle (a tap: one ring), LINE drags a slope or a curve (LOOP mode: tap above flat ground), POINTS taps a point and drags it, STAMP taps where it goes. With FILL, OBJECT and POINTS a drag on empty space pans. |
| two fingers | pan and pinch-zoom (a stroke that had just started is taken back) |
| long press | on an object: selects it and opens the inspector (keep the finger down and drag to move it); on empty space: starts a box |
| the map strip | tap or drag to go there |
| Back | leaves test-play, closes a dialog / the inspector / the selection, then leaves (asking about unsaved changes) |

- **Top bar:** BACK, FILE, the stage name (`*` = unsaved), UNDO, REDO, SAVE, VIEW (collision, layers,
  what they do, grid, trail, map, snap, BG / tiles / objects, overlay opacity, FIT ALL), GO (start,
  checkpoints, goal, sections, problems), CHECK, PLAY, ?.
- **Tools** on the left (big, the chosen one yellow); the strip at the top of the stage says what the
  tool does and holds its options (RINGS: LINE / ARC / CIRCLE, APART 16-48, BOW; LINE: SLOPE / CURVE / LOOP,
  BOW, RADIUS; POINTS: ADD POINT, DELETE, DONE).
- **Tray** (drag it sideways): TILES, BG, SHAPES, OBJECTS (< GROUP > opens a dialog of big group buttons;
  FIND types a search), STAMPS (tap again on one of yours to delete it), SECTIONS (choose with < >,
  UP / DOWN / REMOVE, + BEFORE / + AFTER, RUNWAY / BLANK / COPY, WIDTH, LONGER >, SHORTER).
- **Selection bar:** for a box COPY, CUT, PASTE, DEL, move by a tile, MIRROR, STAMP (name it); for
  picked objects DEL; LINE UP: LEFT, TOP, BOTTOM, SPACE X, SPACE Y; DONE.
- **Inspector sheet:** X, Y and params with - / + (STEP 1, 8 or 64), FLIP, DELETE, PLAY HERE, CLOSE.
- **CHECK** lists the problems: tap one to go there and see its fix.
- **PLAY** asks from where: HERE, THE START, CHECKPOINT n (NEXT CHECKPOINT cycles), THE CURSOR. In
  test-play: the on-screen pad, X EDITOR, RESTART, 123 (the numbers). Back in the editor the trail is drawn.
- **Controller** (Retroid): the d-pad moves a cursor on the stage (a tile a press, the view follows),
  A uses the tool (held: paints along; RINGS / LINE: A at the start, A at the end), B cancels, L1 / R1
  cycle the tools, L2 / R2 the tray's items, X undoes, Y test-plays from the cursor, SELECT switches to
  the buttons (d-pad focus, A presses) and back.
- **Duo second screen:** the map (whole stage, the view's box, Sonic in test-play, the tool and
  brush); tap it to go there. The map strip on the main screen goes away while it is shown.
- **FILE:** SAVE, SAVE AS NEW, OPEN (newest first: the recent files), NEW FROM ORIGINAL, DUPLICATE
  STAGE, VERSIONS (restore one of the last 20), SHARE / EXPORT, IMPORT A FILE. Stages are in
  `files/stages/*.stage.json`; versions and stamps in `files/editor/`. A version is kept every three
  minutes while something changed, after each test-play and on leaving; leaving the screen with unsaved
  changes also autosaves into the open file (or `autosave.stage.json`).

## File format
The editors read and write the **stage description format, version 1** (docs/STAGE-FORMAT.md in
Unleashed-Advance-2-Redux). There is no format of the editor's own. What the editor writes:
- `format`, `version` 1, `name`, `music` (only if set), `tileset`; `background` only when it is not
  the first import's unchanged one.
- per section: `id`, `at`, and the editor's `name` (an extra field).
  - **A section importing an original level** is written as `import` plus `tileEdits`,
    `collisionEdits`, `removeObjects` and `removePaths`. Its `objects` / `paths` are written out in full only
    when objects / paths were changed or added (the format has no "add" lists). Painted ground also
    needs its paths, so it writes the full `paths`.
  - **A new section** is written as `cols`, `rows`, `tiles` (`id | flips << 8`, -1 empty), `collision`,
    `paths` and `objects`.
  - always `layerSwitches`, and `editorShapes` when cells have painted ground.
- Objects are the original's actor records (`{kind, id, x, y, activation, params}`); ids are unique per
  section (the build renumbers them).
- **Version 2** (Redux's STAGE-FORMAT, `StageDescription` from branch `sa2-export-fixes`, merged here): an
  imported section whose objects / paths were only added to (or removed from) is written as
  `removeObjects` / `removePaths` plus `addObjects` / `addPaths`; a moved original object is removed by id
  and added back. Painted ground goes in `addPaths`. The file says `"version": 2` only then; otherwise 1.
  A change of order among the original's records (rare) still writes the full list.

`EditorFileTest` checks that a file holds only ids, positions, params and names. It also checks that
an unchanged original is only its import.

## Limits and checks
**Quick** (before saving or playing): one PLAYER START and one GOAL (more are allowed, and the first
one counts), sections must not overlap, objects must be inside the stage, two objects of the same
kind on one spot, and the size limits below.
**Deep** (CHECK): the quick checks, then on the built stage:
- `ReachabilityWalker` from the start: does it reach the goal, and does it get into every section?
  The walker is a rough, optimistic check (docs/ADVANCE.md). Test-play is the real one.
- **Launchers:** a spring or boost ring whose predicted flight leaves the stage at a side or drops into
  a pit (dash panels are left out: the player steers after them).
- **Gaps:** a pit (nothing, or only deadly ground, below) with ground on the far side that neither a
  running jump nor a boosted one gets over with the real physics, and with no spring, platform,
  swing, lift or rail over it. None of these fire on the four originals (tested).
- An estimate of the SA2 act's budgets: different 8 x 8 tiles of the stage layer (with the decorations
  and checkpoint posts the converter bakes in; flips count as one) against **1024 tiles** (the 10-bit
  tile index), and different 8 x 8 collision cells against the converter's **1024 collision shapes**.
  The converter may count differently (palettes, merged colours), so treat these as a warning, not a promise.
- **Colours:** the stage layer and the background against the Redux build's **255** (stage + background +
  sprites in the PC per-pixel path).
- **Size:** at most **32767 px** each way (SA2 interactables keep positions in s16), and that is an error.
  Beyond **19776 x 3072 px** (Leaf Forest 1, the largest SA2 act) is only a warning. Also note SA2's
  10:00 time limit (it can be switched off in the options).
- The tile estimate is 553 for Chun-Nan 1, the same as the converter's count. With a joined runway the other
  stages measured 622 / 701 / 440, against the converter's 622 / 702 / 436 for the originals. The collision
  shape estimate no longer merges flipped cells (sa2convert doesn't): 483 / 388 / 428 / 362 for the four
  originals, against 665 for Chun-Nan 1; the converter also keys on each cell's angle, so this is still a lower bound.

From docs/UNLEASHED-STAGES.md (Unleashed-Advance-2-Redux): entities sit on SA2's 8 px grid, so objects
snap to 8 px. Not converted to SA2 yet: lifts (air bubbles), crushers, water regions and water runs,
camera regions, task triggers and the big ring. They work in test-play here.

## Compatibility with the Advance 2 Redux stage format
The editor reads and writes stage description v1 through H's reference code. The build path is the same
as for the four original stages (`StageDescription.toLevel`, `StageLoader.load(LevelData)`, `sa2-export
--stage`). For now the editors only use the stage's own Java tiles: our own new art needs the
custom-tileset field planned for format v2.

Answered by STAGE-FORMAT version 2: additions to an import (`addObjects` / `addPaths`, used now),
painted ground as paths (kept), extra fields such as `editorShapes` and a section's `name` (readers ignore
them), how the converter counts collision shapes (both layers, no flips, angles), seam joins.

Open questions for J (relayed by the lead):
1. **Cropping an import:** "make a section shorter" can't shorten a section that imports an original
   without writing the whole level out. Could a later version add an optional `crop: [col, row, cols, rows]`
   to `import`? (Today the editor refuses and suggests deleting the part instead.)
2. **Stamps:** the editor's `.stamp.json` (ids, positions, params, cell shapes) is its own small format.
   Should it live in STAGE-FORMAT (for example as a stage description with one section), so Redux's
   edit mode can share stamps?

## Tests
- `gradle :editor:test` (jar needed, else skipped). `EditorTest`: the round trip of all four originals (also: an unchanged original saves as its import only),
  palettes, painting brings ground, undo / redo of every kind of edit, joining sections (floors meet), the
  checks, test-play from a point, painted ground saved as paths plus `editorShapes` and read back. `EditorFileTest`: files hold only ids, positions and params.
  `EditorToolsTest`: names and groups for every object, search; ring line / arc / circle spacing and one undo step;
  the loop tool's three layer switches and the real Player running the loop; built-in stamps for every
  tileset (the loop stamp makes its switches); stamp save / load and drop; vertex add / move / delete / undo;
  mirroring twice gives the same file; align and spread; extend (and an import grows by a runway, doesn't
  shrink); spring arcs (up and back, right, out of the stage); problems with places and hints; gaps a
  jump can't cross (and not when a spring helps; none on the originals); versions keep 20 and restore,
  recent files, duplicate; navigator and minimap; test-play runs (death and respawn, restart, the trail,
  the numbers); additions to an original saved as `addObjects` / `addPaths` and read back as the same stage.
- `gradle :app:testDebugUnitTest --tests '*EditorShotTest*'`: the phone editor's screens to `/tmp/editor2/phone-*.png`
  (`screens`, `touchEditing`, and `polishScreens` at 2340 x 1080 and 1920 x 1080: first-run help, enemies, spring arcs
  and FIND, a ring arc drag, a slope and its points, stamps, picked objects, VIEW, GO, CHECK, PLAY, test-play with
  the numbers and RESTART, the trail, the controller cursor painting and R1, the unsaved prompt, versions, the Duo map).
- `desktop editor --jar game.jar --shots /tmp/editor2` under Xvfb: the PC tour, `/tmp/editor2/pc-*.png` (overview, enemies
  and what they do, spring arcs and search, loop switches, a runway with stamps / rings / a line, point editing, picked
  objects, a mirrored selection, the problem list, go to / fit / map, test-play with the numbers, the trail).
