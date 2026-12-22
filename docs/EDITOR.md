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
Errors and warnings, then the TIPS (below). A start and a goal, overlapping sections, parts outside the stage, the walker from the start, spring and
boost arcs, gaps no jump crosses, and the Java game's own limits on the level as it will be saved
(`unleashed.stages.pack.Stage.check`): positions in 16 bits (32767 px), links to ids no record has, and
the 176x220 game's tables (360 records with ring copies, 600 path records, 100 paths, 10 camera and 10
level regions; over one of them the level can't load, so it is an error).

## Limits meter
Small bars for the Java game's tables, live while you edit: PARTS (records, ring copies included) of 360, PATH PTS
(path records) of 600, PATHS of 100, CAM (camera regions) of 10 and AREAS (level regions) of 10. A bar turns yellow
at 90% and red past the limit; a 176x220 stage over a limit can't load. The counts come from the level as it will
be saved, by the same counting as the check (`unleashed.stages.pack.Stage.tableCounts`); the editor counts again
only after a change, never in the middle of a brush stroke (`unleashed.editor.Budget`). The 240x320 stages
aren't held to these limits by the level check (their originals have far more parts), so for them the meter
shows the counts only, with no bars.

## Tips
Under CHECK's TIPS heading: advice, never an error, and never in the way of PLAY. Each has GO TO and a FIX hint.
- rings that lead into a pit with nothing to land on
- springs and boost rings that hand Sonic on to each other 4 or more times (a stretch with nothing to do)
- a ground spring hanging in the air (touch hazards are left out: the originals hang some on purpose)
- an enemy inside solid ground
- 384 px or more with no floor (or only a deadly one)
- more than two 1-ups
- a loop with no flat (or downhill) run-up of about 96 px

They reuse the arc prediction (`Trajectory`), the gap checks and the collision of the built stage (`unleashed.editor.Tips`).

## History list
Every step in plain words ("PAINT 12 TILES", "PLACE SPRING UP"), oldest first, with the current one marked and
the steps you undid after it. Choosing one goes back (or forward) to it in one go, and TOCK winds the dial that
many steps ("UNDO 5 STEPS (3 LEFT)"). The last undo reads "(LAST ONE)". `History.labels()`, `current()`,
`undoTo(n)`; `UndoFlash.jumpTo`.

## Parts: pinned and recent
Pin a part (right-click on PC, long press on the phone and the Duo panel) and it stays first in the parts tray,
before the recent ones. At most 12 pins, kept by name in the editor's folder (`pinned-parts.txt`). The phone
screen and the Duo panel share the file, and each picks up the other's pins as soon as the file changes (`unleashed.editor.Pins`).

## Tiles by what they do
Chips over the tile palette: ALL, SOLID (solid tiles and flat floor lines), SLOPES (tiles whose own ground line
slopes or curves), DEADLY, DECOR (no ground). The corner marks have a legend under the palette: red solid, cyan
a shaped ground (slope, line), magenta deadly, none no ground. A held tile's line names its ground and how often
the originals use it (`Palettes.TileGroup`, `Palettes.groundLine`).

## Starter stages
NEW offers, besides an original stage of the game:
- BLANK RUNWAY: a start, a goal, flat ground and one checkpoint in the zone's tiles.
- SHORT COURSE: the runway with a slope, a loop and a spring gap (the gap is as wide as the spring's arc clears).

Both are built when you choose them from your own game files: the floor is the original's floor at its start,
carried along. The slope is a hill or dip cut from the zone's original stages, or, where they have none
(Apotos), a low bump of the editor's own slope shapes. The loop is cut from the originals like the built-in
LOOP stamps; one that comes out higher or lower than it goes in moves the floor after it to that height, and
a zone whose loops are all entered up a wall (Apotos) gets none. Nothing of them is stored in this repository.
Every table stays well under its limit. Making one takes up to about a second (`unleashed.editor.Starters`).

## First-run tour
Five cards with TOCK the first time the editor opens: paint ground, place a part, draw a slope or a loop, PLAY,
SAVE (where your files go, and why a `.level` stays with you). Each card points at its real button. Skip it
any time; it shows once (`tour-seen.txt` in the editor's folder) and again from HELP (`unleashed.editor.Tour`).

## Flow strip
A strip under the map, along the stage's width: where Sonic runs fast (light), runs (teal), slows down
(yellow), stops (red), or never gets (clear). Before a test-play it comes from a run of the physics holding
right from the start; after one, from the test-play's trail. It helps to mix speed with platforming
(`unleashed.editor.Flow`).

## Icons
The tool buttons carry our own 12x12 pixel icons (brush, eraser, bucket, box, part, ring, line, curve, loop,
points, stamp, play, check, and a few more), drawn in TOCK's colours and scaled by whole pixels only
(`unleashed.editor.Icons`). They are not taken from any other editor.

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
(`Editor`, `History`), palettes, stamps, checks and tips (`Validator`, `Tips`), the limits meter (`Budget`),
starters (`Starters`), the tour (`Tour`), pins (`Pins`), icons (`Icons`), the flow strip (`Flow`), drawing in pieces (`ChunkRenderer`); `JavaStages` and
`JavaStageSource` (load an original, save / read your file; `JarStageSource` is the reader / writer),
`LevelEntries` (a level's entries as the game reads them). The PC window: `pc/unleashed.pc.editor`
(`EditorApp`, `EditorCanvas`, `EditorPalettes`), started by `unleashed.pc.PcEditor`.
