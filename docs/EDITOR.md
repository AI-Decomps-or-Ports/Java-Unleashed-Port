# Stage editor

An editor for the Unleashed day stages, made so they can be made longer than the short originals
and played in Sonic Advance 2 Redux. The PC editor and the phone editor share one Java core, the
`editor` module. First version: **paint tiles, place objects, join sections, test-play.**

Nothing has to be drawn: the editor only uses the tiles and objects that already exist. It reads
their pictures from the player's own game file every time it runs.

## Rules
- **No game data in git or in stage files.** Tiles, sprites and the original stages are decoded at
  run time from the player's jar (PC: `--jar`; phone: the unpacked `files/game`). A saved stage
  holds only ids, positions, params and names. `EditorFileTest` checks every value of a saved file,
  using all four original stages with joined sections.
- Screenshots contain game art, so they go under `/tmp` only (`/tmp/editor`).
- The `game` module is not changed. The `advance` module gained `StageBuilder` (build a `Stage` from
  parts a tool made, with the loader's own rules). `StageLoader.build` was split into reusable parts
  without changing what it makes: every advance test passes, the route proofs too.

## The pieces (module `editor`, pure Java)
| Class | What it does |
| --- | --- |
| `StageDoc` | The document: name, source level (music, palette, dialogs), tileset, the repeating background grid, and a list of sections. `fromOriginal(level)` turns an original day stage into section 1. `blank(...)` makes an empty one. |
| `Section` | A grid of 16 px cells (tile id, flip bits, collision shape) with its own objects and paths, placed at (x, y) tiles in the stage. Contents are section-relative, so a section moves and copies as one piece. |
| `DocObject`, `DocPath` | A `StageObject` and an original-style path (polyline, path flags, segment flags), section-relative. |
| `Editor` | Every edit, each one undoable: paint, erase, fill, pick, place / move / flip / delete objects, set params, select, copy, cut, paste, move and delete rectangles (tiles, objects and the path pieces inside), add / remove / nudge / rename sections. |
| `History` | Undo and redo, with steps (one brush stroke, one paste, one new section = one step), 200 steps. |
| `Sections` | Joining: a RUNWAY (empty, with the neighbour's floor carried on), a BLANK, or a COPY of the neighbour, put before or after it. The sections beyond move over to make room, and the new section is lined up so its floor meets the neighbour's floor at the seam. |
| `Palettes` | Every tile of a tileset with the ground it brings, and every object kind the day stages use, with its default params and its original sprite. |
| `TileShapes` | The ground each tile has in the original stages (see "Painting a tile paints its ground"). |
| `Shapes` | The collision shapes a cell can have. |
| `DocBuilder` | Document to Advance `Stage` (through `StageBuilder`), optionally with the player starting at a given point. |
| `Validator` | The checks (see "Limits"). |
| `TestPlay` | An `AdvanceSession` on the document from a point: the real runner, physics, objects, camera, HUD and pause menu. |
| `ChunkRenderer` | Draws the document in 128 px pieces (picture, collision overlay, layer overlay) for both editors. A piece is redrawn only when the cells and objects it covers change. |
| `Art` | Tilesets and object sprites from the game files. |
| `DocFormat` | Reading and writing files (`DocFormat.V1`). |

An original stage opened as a document and built back with `DocBuilder` is **the same stage**
`StageLoader` makes: pixel for pixel on both collision layers, object for object, with the same
scripted and ground paths (`EditorTest.originalStagesRoundTrip`, all four stages, also through a
saved file).

### Painting a tile paints its ground
The original's ground comes from two places: a 2-bit code per cell (solid or deadly) and the path
polylines (slopes, loops, thin floors). That way a slope tile on its own carries no ground. So for
every tile id the editor learns, at run time, the 16 x 16 collision pixels (on both layers) found
under that tile most often in the original stages of its tileset. A painted tile takes the shape
the palette shows for it:

| Palette mark | Shape | When |
| --- | --- | --- |
| red | SOLID | the tile is fully solid under it |
| magenta | DEADLY | the tile mostly carries the original's deadly code (spike pits) |
| cyan | TILE | anything else with ground: slopes, loop pieces, thin floors, ledges. These use the learned pixels. |
| none | EMPTY | decoration |

Learned shapes ignore the rotate flip. X and Y flips mirror the shape.

### Collision shapes (cell values in a file)
| Code | Name | Pixels |
| --- | --- | --- |
| 0 | EMPTY | nothing |
| 1 | SOLID | solid on both layers (original code 1) |
| 2 | DEADLY | solid, with a deadly floor on top (original code 2: the player dies on touch) |
| 3 | TILE | the cell's tile's learned ground (above) |
| 4 | PLATFORM | one-way floor, the whole cell |
| 5, 6 | SLOPE UP, SLOPE DOWN | 45 degrees, rising / falling to the right |
| 7, 8 | SLOPE UP LOW / HIGH | 22.5 degrees rising to the right, two cells: 0-8 px, then 8-16 px |
| 9, 10 | SLOPE DOWN HIGH / LOW | 22.5 degrees falling to the right |
| 11, 12 | SOLID L0, SOLID L1 | solid on one collision layer only (to build your own loop sides) |

Codes 0 to 2 go into the stage's tile codes as in the original. The builder draws the others pixel
by pixel after the paths (`StageBuilder.ExtraCollision`). Then pits and attach points are found as
for an original stage.

### What the builder adds by itself
As `StageLoader` does: a HAZARD on top of each run of DEADLY cells, a pit HAZARD where the
stage's bottom row is open, the ground bands, loops (layer splits plus their three LAYER_SWITCH
objects) and scripted rides (rails, corkscrews, water runs) from the paths, and BEHAVIOR_ATTACH
points. These are never stored in the file. The LAYERS view shows them. LAYER_SWITCH objects you
place yourself are stored.

## PC editor
```
desktop editor --jar game.jar [--level 0|2|3|5 | --open file.stage.json]
desktop editor --jar game.jar --level 0 --shots /tmp/editor      # scripted tour: screenshots, a check, a test-play, then quits
```
**Layout.** Toolbar on top, sections on the left, the stage in the middle, palettes (TILES, BG,
SHAPES, OBJECTS, CHECK) and the object inspector on the right, a status line at the bottom.
It uses the launcher's colours and the Silkscreen font (taken from `app/src/main/assets`).

| Input | What it does |
| --- | --- |
| left mouse | uses the tool |
| right mouse | picks the tile (or the shape, on the collision layer) under the pointer; with SELECT or OBJECT it selects the object |
| middle drag, or Space + left drag | pans |
| wheel, `+` / `-` | zooms around the pointer (25% to 800%) |
| arrows | pan |
| `B` `E` `G` `S` `O` | tools: brush, erase, fill, select, object |
| `F` | flips the selected object (for the start: which way it faces), or the brush |
| Delete / Backspace | deletes the selected object, or the selection's tiles, objects and path pieces |
| Ctrl+C, Ctrl+X, Ctrl+V | copies / cuts the selection, pastes it with its top-left at the pointer |
| Ctrl+Z, Ctrl+Y (Ctrl+Shift+Z) | undo, redo |
| Ctrl+S, Ctrl+Shift+S, Ctrl+O | save, save as, open |
| `P` | test-play from the pointer (PLAY on the toolbar: from the stage's start) |
| Esc | clears the selection; in test-play: back to the editor |

- **Layer box:** STAGE TILES (paints tiles with their ground), BACKGROUND (the repeating far layer,
  which repeats in x and y), COLLISION ONLY (paints a shape and keeps the tile).
- **SHOW:** BG, TILES, OBJECTS (with region boxes and enemy patrol boxes), COLLISION (cell shapes
  plus the paths: white ground, yellow rails, orange corkscrews, cyan water runs), LAYERS (the built
  stage's two collision layers: orange is layer 0 only, green is layer 1 only, red is both, plus every
  layer switch with its layers), GRID.
- **Select:** drag a rectangle. Drag inside it to move it (tiles, objects and path pieces). Click an
  object to select it; drag it to move it (it snaps to 8 px, SA2's entity grid, and changes section
  when dropped in another one).
- **Inspector:** the selected object's position and params by name (docs/ADVANCE.md, "Objects").
  Edit a value and press Enter. Also FLIP / FACE LEFT, DELETE, and PLAY HERE (test-play from the object).
- **Sections:** + BEFORE / + AFTER the chosen section (or the one in the middle of the view), as
  RUNWAY, BLANK or COPY, with the width for RUNWAY and BLANK. UP / DOWN move it a tile, plus RENAME and REMOVE.
  Choosing a section in the list scrolls to it.
- **CHECK** runs the deep check in the background and lists the results in the CHECK tab.
- **Test-play** opens in the stage's place, at the game's 220 lines (as wide as the window shape
  allows, 176 to 528), scaled up with sharp pixels. Arrows run, Space / X / Up jump, Shift / C /
  Enter boost, Down crouch / roll, P pauses. Esc, or the end of the stage, returns to the editor.
  Nothing is lost: the session plays a copy built from the document.
- **Files:** `.stage.json`, format below. `sa2-export --doc file.stage.json --out dir` exports an edited
  stage in the same neutral form as the originals (fg.png, bg.png, coll0/1.bin, stage.txt) for the
  Redux converter `tools/unleashed/sa2convert.py`.

## Phone editor
**STAGE EDITOR** on the launcher's main menu (between EXTRAS and CONTROLS) opens it. It opens the last
stage worked on, or the original Chun-Nan ACT 1. It is drawn like the launcher: Ui's palette, Silkscreen,
half-resolution chrome with sharp pixels, over the stage drawn at the screen's own resolution.

| Touch | What it does |
| --- | --- |
| one finger | uses the tool: PAINT and ERASE paint where you tap or drag, FILL fills where you tap, SELECT drags a rectangle, OBJECT places the tray's object (or selects the one you tap; drag it to move it). With FILL and OBJECT, a drag on empty space pans. |
| two fingers | pan and pinch-zoom (a stroke that had just started is taken back) |
| long press | on an object: selects it and opens the inspector (keep the finger down and drag to move it); on empty space: starts a rectangle selection |
| Back | leaves test-play, closes a dialog / the inspector / the selection, then leaves the editor |

- **Top bar:** BACK, FILE, the stage name (`*` = unsaved), UNDO, REDO, SAVE, CHECK, PLAY.
- **Tools** on the left: PAINT, ERASE, FILL, SELECT, OBJECT, then the COLL and LAYER views.
- **Tray** at the bottom (drag it sideways to scroll): TILES (stage tiles with their ground mark),
  BG (background tiles), SHAPES (collision shapes; choosing one turns on the collision view),
  OBJECTS (sprite and name), SECTIONS (choose a section with < >, UP / DOWN / REMOVE it, + BEFORE / +
  AFTER, the mode RUNWAY / BLANK / COPY and the WIDTH 20 / 40 / 80 / 160).
- **Inspector sheet:** the object's X, Y and params with - / + (STEP 1, 8 or 64), FLIP, DELETE, PLAY
  HERE, CLOSE.
- **Selection bar:** COPY, CUT, PASTE (into the middle of the view), DEL, move by one tile (< ^ v >), DONE.
- **PLAY** test-plays from the middle of the view. It shows on-screen buttons (< > UP DOWN on the left,
  JUMP and BOOST on the right, pause, X EDITOR). Controllers and keyboards work too, through the game's own key map.
- **FILE:** SAVE, SAVE AS NEW, OPEN (saved stages, newest first), NEW FROM ORIGINAL (the four day
  stages), SHARE / EXPORT (the Android share sheet: send the file to Drive, mail or a PC for the Redux
  build), IMPORT A FILE (a `.stage.json` from anywhere). Stages are kept in the app's storage,
  `files/stages/*.stage.json`. Leaving the screen with unsaved changes autosaves (into the open file, or
  `autosave.stage.json`). `unleashed.android.StageFileProvider` gives a shared file to the chosen app
  only (read-only, not exported).
- Test-play runs in the editor's own screen (main process), with the sound effects of the SOUND
  EFFECTS extra.

## File format: "unleashed-stage" version 1
JSON (UTF-8), written by `DocFormat.V1`. Readers must refuse a newer `version`. Grids are
row-major arrays of rows.
```
{
  "format": "unleashed-stage", "version": 1,
  "name": "Chun-Nan ACT 1",                 // free text
  "sourceLevel": 0,                          // original level: music, palette, dialogs (0, 2, 3, 5)
  "tileset": 0,                              // tile ids refer to this tileset (0 Chun-Nan, 1 Apotos, 2 Spagonia)
  "background": {"cols": 20, "rows": 35,     // original layer 0: repeats in x and y
                 "tiles": [[...], ...],      // tile id per cell, -1 empty
                 "flips": [[...], ...]},     // bit 0 x, bit 1 y, bit 2 rotate
  "sections": [
   {"name": "CHUN-NAN ACT 1", "x": 0, "y": 0, // placement in the stage, in 16 px tiles
    "cols": 250, "rows": 35,
    "tiles": [[...]], "flips": [[...]],       // stage layer (original layer 1)
    "collision": [[...]],                     // shape code per cell (table above)
    "objects": [ {"kind": "SPRING", "x": 1431, "y": 238,  // section-relative px, the base (feet) centre
                  "type": 65537,                // original runtime type (StageObject.originalType)
                  "sprite": 37, "anim": 2,      // original sprite (pack /7 entry) and animation, -1 none
                  "flip": 0, "id": 57,          // mirrored; original id (checkpoints are ordered by it), -1 none
                  "params": [0, -23, 2, 0, 0, 0]} ],   // StageObject params (docs/ADVANCE.md, "Objects")
    "paths": [ {"id": 12, "flags": 32768,      // path header flags
                "points": [[x, y, segmentFlags], ..., [x, y]]} ]   // section-relative px; flags of the segment starting there
   }
  ]
}
```
Params that are positions (an enemy's patrol box, a goal region, a crusher's rectangle, a layer
switch's loop start) are section-relative like x and y. Objects and paths belong to the section
they were placed in. Their points may reach past its edges.

## Limits and checks
**Quick** (before saving or playing): one PLAYER START and one GOAL (more are allowed, and the first
one counts), sections must not overlap, objects must be inside the stage, and the size limits below.
**Deep** (CHECK): the quick checks, then on the built stage:
- `ReachabilityWalker` from the start: does it reach the goal, and does it get into every section?
  The walker is a rough, optimistic check (docs/ADVANCE.md). Test-play is the real one.
- An estimate of the SA2 act's budgets: different 8 x 8 tiles of the stage layer (with the decorations
  and checkpoint posts the converter bakes in; flips count as one) against **1024 tiles** (the 10-bit
  tile index), and different 8 x 8 collision cells against the converter's **1024 collision shapes**.
  The converter may count differently (palettes, merged colours), so treat these as a warning, not a promise.
- Size: SA2 stages are at most **65535 px** each way (u16), and that is an error. Beyond **19776 x 3072 px**
  (Leaf Forest 1, the largest act that is known to work) is only a warning.

From docs/UNLEASHED-STAGES.md (Unleashed-Advance-2-Redux): entities sit on SA2's 8 px grid, so objects
snap to 8 px. Not converted to SA2 yet: lifts (air bubbles), crushers, water regions and water runs,
camera regions, task triggers and the big ring. They work in test-play here.

## Compatibility with the Advance 2 Redux stage format
The stage description format from "SA2 helper H" (docs/STAGE-FORMAT.md in Unleashed-Advance-2-Redux)
**was not published yet** when this was written. Its repository only has docs/UNLEASHED-STAGES.md, and
the converter reads the `sa2-export` neutral form. So:
- the editor saves its own versioned format (`unleashed-stage` v1, above) behind `DocFormat`. A
  reader / writer for H's format is one more `DocFormat` implementation once the spec lands;
- **today's path into Redux** is `desktop sa2-export --jar game.jar --doc stage.stage.json --out dir`,
  which writes the same files the converter already reads for the originals. `build_stages.sh` would
  need a way to pass `--doc` instead of `--level`.

Open questions for H (relayed by the lead):
1. Sections: should the Redux format keep sections (and their offsets) or only a flat stage? The editor
   can flatten on export.
2. Collision: does it want our cell shapes plus paths (the source form), or only baked per-pixel
   collision like coll0/1.bin? Are learned TILE shapes acceptable as "collision shapes", or does it
   want them listed by id?
3. Tile ids: Unleashed 16 x 16 tile ids with flips (as here), or SA2 metatile / 8 x 8 ids after its
   own conversion?
4. Objects: are Unleashed object kinds and params the interchange (as now), or SA2 entity ids? How
   should unconverted kinds (lifts, crushers, water) be marked?
5. Limits: is 1024 tiles / 1024 collision shapes per act final, and is there a hard limit on width
   (time, camera or memory) below 65535 px?
6. A second (background) map: is the 320 px repeat a requirement, or may a longer stage have its own wider far layer?

## Tests
- `gradle :editor:test` (jar needed, else skipped). `EditorTest`: the round trip of all four originals,
  palettes, painting brings ground, undo / redo of every kind of edit, joining sections (floors meet), the
  checks, test-play from a point. `EditorFileTest`: files hold only ids, positions and params.
- `gradle :app:testAdvanceDebugUnitTest --tests '*EditorShotTest*'`: the phone editor's screens (main
  menu, tiles, objects, inspector, shapes, sections, selection, file, test-play) to `/tmp/editor/phone-*.png`,
  and touch (tap and drag painting, placing, long press, undo).
- `desktop editor --jar game.jar --shots /tmp/editor` under Xvfb: the PC tour, `/tmp/editor/pc-*.png`.
