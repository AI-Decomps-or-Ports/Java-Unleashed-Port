# Stage editor (Java port)

An editor for the Java port's own stages: open a day stage of the game, change it, save it as your own
stage file and play it in the Java port. It is optional and hidden: nothing of it shows until it is
turned on (EXTRAS > STAGES > EDITOR: ON, then STAGE EDITOR on that tab's bottom bar: PC, a button by
FULLSCREEN (EDITOR where the bar is short; in a window too narrow for it, OPEN THE STAGE EDITOR on the page);
phone, the soft key in the middle of the bottom bar).

Nothing of the game is in the editor or in this repository: tiles, sprites and stages are read at run
time from your own game file (and your 240x320 jar for its stages). The editor never writes into a jar.

## What it opens
- The 176x220 game's day stages: Chun-Nan 1, Apotos 1, Apotos 2, Spagonia 1 (16 px tiles).
- The 240x320 stages the port plays (docs/STAGES125.md): Mazuri 1 and Chun-Nan 3 (20 px tiles, in that
  build's own layout; the game converts them when they load, as it does for the jar's). They need the
  240x320 jar (VERSION, under the launcher's OPTIONS / SETTINGS).
- Your own stages (`.stage.json` or `.level`).

## Your files
SAVE writes two files side by side:
- `name.level`: the stage as the game plays it (the level's entries as a one-file pack, docs/STAGE-FORMAT.md).
  It holds the whole level, tiles and collision from your own jar included, so it is yours only: keep it
  on your device and don't share it. The editor has no share feature; one that comes later must export
  only ids, positions and params (like the `.stage.json`), never the jar's data.
- `name.stage.json`: the editor's document: the edits on top of the original (sections, painted ground,
  the editor's own fields). It holds only ids, positions and params.

Where they go:
- PC: the `stages` folder beside the saves (Windows `%APPDATA%\SonicUnleashedJava\stages`, macOS
  `~/Library/Application Support/SonicUnleashedJava/stages`, Linux `~/.local/share/sonic-unleashed-java/stages`,
  portable `UNLEASHED_PC_HOME/stages`). The editor's versions (autosaves), stamps and recent files are in
  the `editor` folder of the program's data.
- Android: the app's own files, `files/stages` (a `.level` copied there alone opens too); versions and stamps
  in `files/editor`.

## Test-play
PLAY (P from the pointer, Shift+P from the next checkpoint, Ctrl+P from the start) starts the Java port
itself with your stage as that level, in a window of its own: Classic gameplay (the Advance runner reads
the jar's levels, not your stage), your art settings, the stage started from the main menu, and no save
written (`unleashed.stages.pack.StageOverride.testPlay`). A 240x320 stage plays with MOBILE JAVA art. Close the game window to come back; the editor stays open.

## The PC editor
| Input | What it does |
| --- | --- |
| left mouse | the tool: paint, place, draw (a part dragged in from the parts bar takes the OBJECT tool) |
| right mouse | erase: drag over tiles, or click a part to delete it |
| Alt + click | pick the tile / shape under the pointer (part tools: select the part) |
| middle drag, Space + drag, arrows | pan |
| wheel, + / - | zoom around the pointer (whole pixels, nearest only) |
| B E G S O R L C K V T | brush, erase, fill, select, object, rings, slope line, curve, loop, edit points, stamp |
| J | tidy the picked parts (or those in view) onto the ground |
| F, H, Delete | flip, mirror the selection, delete |
| Ctrl+Z / Ctrl+Y | undo / redo (what changed flashes) |
| Ctrl+C / X / V, Ctrl+Shift+T | copy, cut, paste at the pointer, save the selection as a stamp |
| Z, Home, End, N, F8 | fit, start, goal, next checkpoint, next problem |
| F2, F4 / F5 | BUILD / PRO view, ground angles on collision A / B |
| Ctrl+N / O / S / Shift+S, Ctrl+D | open a stage of the game, open yours, save, save as, duplicate |
| Ctrl+K, F1 | check, every key |
| controller | d-pad moves the cursor, A tool, B erase, LB / RB tools, X undo, Y play, START check, BACK view |

The mouse and main keys are always shown under the stage. The window fits the screen and can be
resized; tool bars wrap and the tile palette takes as many columns as fit. Text is the launcher's
Silkscreen at whole-pixel sizes; nothing is ever smoothed.

## The phone editor
Touch: one finger uses the tool (tap or drag: paint, erase, fill, select, place), two fingers pan and pinch
zoom (nearest only), a long press on a part opens it (drag to move it; it then takes the OBJECT tool, so the
next tap opens it and never paints over it), on empty space it starts a box. BUILD / PRO in VIEW; the tray
holds tiles, background tiles, shapes, parts by group, stamps and sections; shaking the phone (BUILD) tidies
the parts in view. PLAY starts the game screen on the stage (its own process, Classic gameplay, the stage
started from the main menu, saves kept in memory and a throwaway saves folder in `files/editor/testplay`):
from the start, the middle of the view, a checkpoint or the controller's cursor; leave the game to come
back. Controller: d-pad cursor (a tile a press), A tool, B cancel, L1 / R1 tools, L2 / R2 the tray's items,
X undo, Y play from the cursor, SELECT between the cursor and the buttons.
Retroid Pocket Duo: the bottom screen is a map and parts panel (tap the map to go there, tap a part to take
it); it never takes the keys and Back never closes it.
The background is drawn once behind the view as the game scrolls it (`unleashed.editor.Backdrop`), not
repeated per piece (F-ED5).

## Checks (Ctrl+K)
A start and a goal, overlapping sections, parts outside the stage, the walker from the start, spring and
boost arcs, gaps no jump crosses, and the Java game's own limits on the level as it will be saved
(`unleashed.stages.pack.Stage.check`): positions in 16 bits (32767 px), links to ids no record has, and
the 176x220 game's tables (360 records with ring copies, 600 path records, 100 paths, 10 camera and 10
level regions; over one of them the level can't load, so it is an error).

## Ids
An original edited in place (one section, as opened) keeps the original's records: their ids and order
(the level tasks name records by id), every line not changed, only the edits applied; new parts and
changed lines get ids above the original's. Saved unchanged, a stage is the jar's level byte for byte
(plus the port's own level fixes). A stage of several sections is built from its description, its
records renumbered.

## The Advance side (hidden)
The editor began for Unleashed Advance 2 too. That side is kept in the code and hidden by one switch,
`unleashed.editor.EditorFeatures.ADVANCE` (false; `-Dunleashed.editor.advance=true` for developers):
`.uastage` files (`UaStageFile`), the Redux / SA2 wording and budget checks (tiles, colours, largest act),
the LAYER SWITCH part (the Java game has no such record; any left in a document are dropped from the
`.level`), the GATES mode, and the quick test-play on the Advance gameplay runner (trail, numbers, RUNNING /
FULL BOOST starts). Deferred with it: F-ED1-4, F-ED6, F-ED7 (docs: EDITOR-PICKUP.md, private).

## Code
Module `editor` (pure Java): the document (`StageDoc`, `Section`, `DocObject`, `DocPath`), every edit
(`Editor`, `History`), palettes, stamps, checks, drawing in pieces (`ChunkRenderer`); `JavaStages` and
`JavaStageSource` (load an original, save / read your file; `JarStageSource` is the reader / writer),
`LevelEntries` (a level's entries as the game reads them). The PC window: `pc/unleashed.pc.editor`
(`EditorApp`, `EditorCanvas`, `EditorPalettes`), started by `unleashed.pc.PcEditor`.
