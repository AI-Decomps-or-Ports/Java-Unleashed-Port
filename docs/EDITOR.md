# Stage editor (Java port)

An editor for the Java port's own stages: open a day stage of the game, change it, save it as your own
stage file and play it in the Java port.

## Where it opens: the launcher's EDITOR drawer
The editor lives in the launcher, never in the game: the game's pause menu, its own OPTIONS and the
port's in-game settings (Classic or Advance) have no way into it, so the game's levels can't be edited
while it runs. On the launcher's main menu (phone and PC, once your game file is installed) a small
**▲ EDITOR** tab sits in the middle of the bottom bar. Choosing it slides up the **STAGE EDITOR** drawer:
the Java port's card ("MAKE YOUR OWN STAGES") and **OPEN EDITOR**; the tab turns to ▼ EDITOR while it is open.

| To | Touch / mouse | Controller | Keyboard (PC) |
| --- | --- | --- | --- |
| open the drawer | tap or click the tab; swipe up from the bottom bar | Y; or down to the bottom bar, the tab, A | E (or Tab); or the arrows to the tab, Enter |
| open the editor | OPEN EDITOR | A (OPEN EDITOR is selected first) | Enter |
| close the drawer | BACK, the tab, a tap above the panel, a swipe down | B or Y | Esc or E |

The tab shows its key (E, or Y with a controller) when keys are in use, and the drawer's footer says what
Enter / A does. The bottom bar's hints never cover the tab: on the PC the key hints come first, the tab
after them (centred where there is room), and FULLSCREEN shortens or goes if it would touch it. While the
drawer is open the main menu behind it takes no input; OPEN EDITOR closes it at once, so coming back from
the editor finds the main menu with the tab selected. The drawer slides in 200 ms in whole launcher
pixels (`unleashed.launcher.EditorDrawer`; the card's phone and night are our own pixel drawing).

The game's own stages are presets: NEW FROM AN ORIGINAL (and the starter courses) opens a copy of one, and
SAVE always writes your own files (below), never the game's levels or the installed game data (the PC's
SAVE AS refuses the game data's folder). The drawer says so in one line.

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

Getting back to the editor: pause the game (PC: Esc, E or F2; phone: Back, the touch PAUSE, a controller's
SELECT) and choose RETURN TO EDITOR. In a test-play (and only then) the pause menu has it in place of MAIN MENU,
in both MENUS styles (ORIGINAL and NEW), in the game's own buttons and font (`unleashed.menus.TestPlayMenu`):
the game's main menu would only lead to the game's own stages. It ends the game at once; EXIT (with its
question) still does the same. For the first seconds of a test-play a small notice at the bottom of the view
says PAUSE: RETURN TO EDITOR (once; `game/TestPlayHooks`). Back or Esc opens the pause menu rather than leaving
at once, as in the game, so a stray press never throws the run away; the phone's other ways out stay: Back held
or pressed twice, and the system back.

Every way out ends the test-play's game in bounded time, and the editor takes the test-play back with the
stage as it was. PC: the game's process ends without using the Swing thread (`unleashed.pc.PcExit`: the
render thread and the controllers stop first, then System.exit, and Runtime.halt if the process is still there
4 s later); closing the window asks the game to quit and ends the process after 3 s if it hasn't, on a plain
thread. Phone: the game screen closes at once and its ":game" process ends 1.5 s later at the latest
(`unleashed.android.TestPlayLeave`). The trail is flushed and closed as the game ends
(`StageOverride.finishTestPlay`).

Coming back on the phone never holds up the screen. While the game runs the system may let the editor's
process go (the game needs the memory); the editor is then made again on the way back. Everything that takes
seconds on a phone (reading the game's files, opening the stage, decoding its tiles and sprites, building what
the parts do) runs on a thread of its own while a small LOADING THE EDITOR screen shows (`EditorLoadingView`),
then the editor comes up where you were. The trail is read off the UI thread too. The stage is drawn over a few
frames when needed (at most about 12 ms of new pieces a frame, `EditorView.PIECE_BUDGET_MS`), and the piece
caches always hold what the view shows (a zoomed-out view used to draw every piece again on every frame).
`EditorReturnTest` times it.

Coming back keeps the view, zoom, tool and selection as they were, and PLAY AGAIN starts from the same place
as the last test-play (PC: Enter, or R just after coming back, or PLAY > PLAY AGAIN; phone: hold PLAY, or
AGAIN in the PLAY dialog).

The trail: during a test-play (and only then: the Classic game is unchanged otherwise) the game writes where
Sonic went (every 4th frame), where he died and whether he reached the goal, into the throwaway test-play
folder (`unleashed.stages.pack.TestPlayTrail`; the file's lines in docs/STAGE-FORMAT.md). The editor reads it
when you come back (on the PC once the game's process has ended: clicking the editor while the game still runs does nothing) (`unleashed.editor.TestPlayTrailFile`) and draws a cyan line with a dark edge (so it reads on a light sky) and an X for each death, on the
stage and on the map, and the flow strip then follows the trail's speed. It is never saved with the stage.
CLEAR THE TRAIL removes it (PC: PLAY > CLEAR THE TRAIL, the TRAIL toggle hides it; phone: in the PLAY dialog).

## The PC editor
| Input | What it does |
| --- | --- |
| left mouse | the tool: paint, place, draw (a part dragged in from the parts bar takes the OBJECT tool) |
| right mouse | erase: drag over tiles; on a placed part: its options (PLAY FROM HERE, COPY, FLIP, DELETE, SAME KIND, PARAMS, COPY / PASTE ITS PARAMS) |
| Shift + right click | delete the part under the pointer at once |
| right click in the parts list | pin the part (again: unpin it) |
| Alt + click | pick the tile / shape under the pointer (part tools: select the part) |
| middle drag, Space + drag | pan |
| arrows | pan; with parts picked or one selected, nudge them 1 px (Shift 8 px, Ctrl a tile), one undo step |
| wheel, + / - | zoom around the pointer (whole pixels, nearest only) |
| B E G S O R L C K V T | brush, erase, fill, select, object, rings, slope line, curve, loop, edit points, stamp |
| J | tidy the picked parts (or those in view) onto the ground |
| F, H, Delete | flip, mirror the selection, delete |
| Ctrl+Z / Ctrl+Y | undo / redo (what changed flashes; the status line says the step in words) |
| Ctrl+Shift+H | the HISTORY tab: go back (or forward) several steps at once |
| Ctrl+C / X / V, Ctrl+Shift+T | copy, cut, paste at the pointer, save the selection as a stamp |
| Ctrl+Shift+C / V | copy a part's params, paste them on the picked parts of the same kind |
| `++16`, `--8`, `*2`, `/2` | in the PARAM table: change that value of every picked part of the kind by that much |
| Z, Home, End, N, F8 | fit, start, goal, next checkpoint, next problem |
| F2, F4 / F5 | BUILD / PRO view, ground angles on collision A / B |
| Ctrl+N / O / S / Shift+S, Ctrl+D | NEW STAGE (a starter or a stage of the game), open yours, save, save as, duplicate |
| P / Shift+P / Ctrl+P | play from the pointer / the next checkpoint / the start |
| Enter (R just after coming back) | play again from the same place |
| Ctrl+K, F1 | check, every key (the ? button's help menu: TOUR, KEYS AND MOUSE, HOW TO MAKE A STAGE LONGER) |
| Esc | clear the selection (and the last line's handles) |
| controller | d-pad moves the cursor, A tool, B erase, LB / RB tools, X undo, Y play, START check, BACK view |

The mouse and main keys are always shown under the stage (the hints fit the window). The window fits the
screen and can be resized; tool bars wrap, the tool buttons carry their icons, and the tile palette takes as
many columns as fit (at 1366 px wide the stage view gets about two thirds). Text is the launcher's Silkscreen
at whole-pixel sizes everywhere, lists and the inspector included, wrapped by whole words; nothing is ever
smoothed.

With nothing selected the inspector shows the stage at a glance, the limits meter and
the tool's help (FLIP, DELETE and PLAY HERE show only for a part; DELETE alone for several or a box); the meter's short form is on the status line too. The last slope, curve or loop drawn keeps
handles: drag its ends, a curve's bow, a loop's size and place (Esc lets go of them); with edit points (V), a
right-click on a point gives ROUND THIS CORNER. Before placing, the part under the pointer shows as a
checkered ghost. The parts bar lists the PINNED parts first, then the recent ones. The flow strip sits right
under the map, the tile palette's corner marks have their legend under it, and the TRAIL toggle shows or hides
the last test-play's trail.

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

The polish round on the phone:
- The hint banner slides away after a few seconds or at the first touch, never covers the stage while you draw,
  and comes back from the "?" chip. Names and hints shorten to whole words, ending where a clause ends.
- The map row is wider on wide screens and carries the limits meter (tap it, or LIMITS in CHECK, for the full table);
  the flow strip runs under the map.
- Holds: hold UNDO or REDO for the history list (tap a step to go there), hold PLAY to play again from the
  same place, hold a part in the tray to pin it (pinned parts come first), hold a tile to make it the brush
  and read what its ground does. A tab change clears these notes.
- Two-finger tap undoes, three-finger tap redoes. VIEW > TICKS turns the light haptic tick on place, paint,
  erase and the finger taps on or off (the system's touch feedback setting rules too).
- The inspector of a placed part has PLAY HERE, COPY, FLIP, DELETE and SAME KIND (pick every part of its kind).
  A drawn line keeps handles (its ends, a curve's bow, a loop's size), and POINTS has ROUND for a corner.
  A part shows as a ghost before you place it.
- Tile chips (ALL, SOLID, SLOPES, DEADLY, DECOR) over the tile tray, and the corner marks' legend where it fits.
- NEW offers the starters (BLANK RUNWAY, SHORT COURSE) besides an original; TOCK's tour shows on the first
  run and again from HELP.
- Coming back from a test-play keeps where you were and shows the trail; CLEAR THE TRAIL is in the PLAY dialog.

Retroid Pocket Duo: the bottom screen is a map and parts panel; it never takes the keys and Back never closes
it. The map shows the stage, the view's box and the last test-play's trail (tap or drag on it to go there). Under
it, the limits meter (bars for a 176x220 stage, the counts only for a 240x320 one). The parts panel has the
tray's tabs, group chips and FIND for the parts (3 x 4 cells, pinned and recent first), the tile filter chips
with the corner marks' legend, and the stamps. Tap a cell to take it; hold a part to pin it (the top screen's
tray shares the pins). The top screen's tray folds down to its tab row while the panel is up, so the stage
gets the room.
The background is drawn once behind the view as the game scrolls it (`unleashed.editor.Backdrop`), not
repeated per piece (F-ED5), with the part of the view over the stage as the game's picture: a 176x220 stage's
layer 1:1 and repeated; with MOBILE JAVA art its painted picture at its share of the stage; a 240x320 stage's
layer (Mazuri and Chun-Nan act 3 too) at its rate from that build's camera centred on the view, going on past
its end in a view wider than that build's screen, as the game draws widescreen. The style switch's
background is a backdrop as well, with the other build's rule (it was drawn one 240 x 320 screen at a time,
so the picture started again every screen). In either style a part is drawn whole: in every piece its picture
reaches as drawn (the 240x320 sprites are bigger than the 176x220 ones). With BACKGROUND SCROLL: PARALLAX (launcher VERSION tab) the
240x320 backgrounds move down with the view too, as in the game, from their place with the camera at the
PLAYER START (a test-play started elsewhere anchors where it starts), their top and bottom rows going on.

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

## Style: CLASSIC / MOBILE
STYLE (Mario Maker's game-style button; PC: the STYLE button in the tool bar, phone: CLASSIC / MOBILE in the
top bar) draws the stage with the 176x220 game's art (CLASSIC) or the 240x320 game's (MOBILE); the stage
itself, its tile size and its file don't change (`unleashed.editor.StyleSwitch`). What the other style lacks
is greyed.

The switch isn't instant: like Mario Maker's style change, the new style sweeps across the stage in about
half a second (520 ms), tile column by tile column from the left, the new style left of the front and the old
one right of it, with a bright edge and a few twinkling sparkles on the front and a short three-note chime.
The edge, the sparkles and the chime are our own (plain pixel shapes in the launcher's colours, a
synthesized square-wave chime); the stage pictures are the game's own, read from your jars. Everything moves
in whole tiles and whole pixels, nothing fades or blurs.
- The style is set at once: editing goes on in the new style; only the picture is still changing over.
- Any input ends it at once (a tap or touch, a key, a click, the wheel, a controller button), on either of
  the Duo's screens too; the input then does what it always does.
- STYLE again while it runs goes straight to the new target: one sweep from the style as it then is.
- The new style's pictures of the view are made before the front moves, so it never stutters.
- The other jar is read and its counterparts worked out in the background, on a low-priority thread started
  once the editor is shown (and again for a stage of another zone), so even the first switch doesn't freeze
  the editor. Pressed before that is done, STYLE says LOADING... (PC: STYLE: LOADING...) and the editor goes on
  working; the switch and its sweep come by themselves once it is ready, and STYLE again meanwhile keeps the
  style as it was (`unleashed.editor.StyleWarm`, `StyleSwitch.prepare`; each picture is made whole before
  drawing can find it).
- The chime plays at the launcher's effects volume (EXTRAS: SFX VOLUME; 0 % is silent). There is no
  animation setting in the launcher, so the sweep always plays.
- Same on the phone, on the Duo (the bottom panel's parts sweep along with the top screen) and on the PC.

Code: `unleashed.editor.StyleSweep` (timing, the front, the edge and sparkle shapes, the chime), `StyleWarm`
(the background loading); the hosts keep
the old picture and draw it right of the front (`EditorView`, `EditorDuoScreen`, `EditorCanvas`).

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
starters (`Starters`), the tour (`Tour`), pins (`Pins`), icons (`Icons`), the flow strip (`Flow`), drawing in pieces (`ChunkRenderer`), the
style switch, its change-over and its background loading (`StyleSwitch`, `StyleSweep`, `StyleWarm`); `JavaStages` and
`JavaStageSource` (load an original, save / read your file; `JarStageSource` is the reader / writer),
`LevelEntries` (a level's entries as the game reads them). The PC window: `pc/unleashed.pc.editor`
(`EditorApp`, `EditorCanvas`, `EditorPalettes`), started by `unleashed.pc.PcEditor`. The way in: the
launcher's `unleashed.launcher.EditorDrawer` (tests: `launcher/src/test/.../EditorDrawerTest`, shots:
`app/src/test/.../DrawerShotTest`), which calls `Platform.openEditor` (Android `EditorActivity`, not
exported; PC `PcMain --editor`).
