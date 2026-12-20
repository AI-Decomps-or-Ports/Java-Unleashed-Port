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
| `Editor` | Every edit, each one undoable: paint, erase, fill, pick, place / move / flip / delete objects, set params, select, copy, cut, paste, move and delete rectangles (tiles, objects and the path pieces inside), add / remove / nudge / rename sections. |
| `History` | Undo and redo, with steps (one brush stroke, one paste, one new section = one step), 200 steps. |
| `Sections` | Joining: a RUNWAY (empty, with the neighbour's floor carried on), a BLANK, or a COPY of the neighbour (a copy of an imported section is the same import again), put before or after it. The sections beyond move over to make room, and the new section is lined up so its floor meets the neighbour's floor at the seam. |
| `Palettes` | Every tile of a tileset with the ground it brings, and every object record kind the day stages use, with its first use's params and its original sprite. |
| `TileShapes` | The ground each tile has in the original stages (see "Painting a tile paints its ground"). |
| `Shapes`, `Ground` | The collision shapes of a cell, and how painted ground becomes format paths. |
| `DocFormat` | Reading and writing: the document to and from a stage description, through `StageDescription` and `Json`. |
| `DocBuilder` | Builds the stage the way the Redux build does: `DocFormat.toMap` (full), then `StageDescription.toLevel`, then `StageLoader.load(LevelData)`. It can put the player's start anywhere. |
| `Validator` | The checks (see "Limits"). |
| `TestPlay` | An `AdvanceSession` on the built stage from a point: the real runner, physics, objects, camera, HUD and pause menu. Test-play inside Redux has to wait until Redux can load a `.uastage` at run time. |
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

## PC editor
```
desktop editor --jar game.jar [--level 0|2|3|5 | --open file.stage.json]   # any stage description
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
  layer switch with its layers), GRID, SNAP 8 (objects snap to 8 px, the SA2 build's entity grid; on by default).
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
- **Files:** stage descriptions (`.stage.json`). A saved file goes straight into the Redux build:
  `desktop sa2-export --jar game.jar --stage file.stage.json --out dir`, then `sa2convert.py`. The
  tour's saved file was exported this way.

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
- **Tools** on the left: PAINT, ERASE, FILL, SELECT, OBJECT, then the COLL and LAYER views and SNAP
  (objects snap to 8 px, on by default).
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

`EditorFileTest` checks that a file holds only ids, positions, params and names. It also checks that
an unchanged original is only its import.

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
- **Colours:** the stage layer and the background against the Redux build's **255** (stage + background +
  sprites in the PC per-pixel path).
- **Size:** at most **32767 px** each way (SA2 interactables keep positions in s16), and that is an error.
  Beyond **19776 x 3072 px** (Leaf Forest 1, the largest SA2 act) is only a warning. Also note SA2's
  10:00 time limit (it can be switched off in the options).
- The tile estimate is 553 for Chun-Nan 1, the same as the converter's count. With a joined runway the other
  stages measured 622 / 701 / 440, against the converter's 622 / 702 / 436 for the originals. The collision shape estimate reads lower than the converter's count (373 against
  665 for Chun-Nan 1): treat it as a lower bound.

From docs/UNLEASHED-STAGES.md (Unleashed-Advance-2-Redux): entities sit on SA2's 8 px grid, so objects
snap to 8 px. Not converted to SA2 yet: lifts (air bubbles), crushers, water regions and water runs,
camera regions, task triggers and the big ring. They work in test-play here.

## Compatibility with the Advance 2 Redux stage format
The editor reads and writes stage description v1 through H's reference code. The build path is the same
as for the four original stages (`StageDescription.toLevel`, `StageLoader.load(LevelData)`, `sa2-export
--stage`). For now the editors only use the stage's own Java tiles: our own new art needs the
custom-tileset field planned for format v2.

Open questions for H (relayed by the lead):
1. **Adding to an import:** the format can remove imported objects and paths but not add any, so a section that
   imports an original level and gets one new ring writes all its objects out (the level's records: the player's data, git-ignored).
   Could v1.x add optional `addObjects` / `addPaths` lists (or `objects` / `paths` merge with `removeObjects`)?
2. **Painted ground:** is "code 0 plus generated paths, ids from 28672, note 'painted ground (editor)'" all
   right for the build? Is a v2 cell shape code (slopes / one-way per cell) wanted instead?
3. **`editorShapes`** and the section `name` are extra fields. May they stay, or should they go under a `note`?
4. **The collision shape count:** what does sa2convert count exactly (per layer, flips)? The editor's estimate
   is about 0.55x of it today.
5. **Section seams:** do separate paths that meet at a section seam need joining for the SA2 build (the
   Advance loader rounds corners only inside a path)?

## Tests
- `gradle :editor:test` (jar needed, else skipped). `EditorTest`: the round trip of all four originals (also: an unchanged original saves as its import only),
  palettes, painting brings ground, undo / redo of every kind of edit, joining sections (floors meet), the
  checks, test-play from a point, painted ground saved as paths plus `editorShapes` and read back. `EditorFileTest`: files hold only ids, positions and params.
- `gradle :app:testAdvanceDebugUnitTest --tests '*EditorShotTest*'`: the phone editor's screens (main
  menu, tiles, objects, inspector, shapes, sections, selection, file, test-play) to `/tmp/editor/phone-*.png`,
  and touch (tap and drag painting, placing, long press, undo).
- `desktop editor --jar game.jar --shots /tmp/editor` under Xvfb: the PC tour, `/tmp/editor/pc-*.png`.
