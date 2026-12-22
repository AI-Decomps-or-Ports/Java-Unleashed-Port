# STAGE FORMAT: the game's level packs, the stage model and the test-play hook

This document describes the level data of both builds the port reads, as this port's code reads it. It
was worked out from this repository's own code (`Game.loadLevelStep`, `parseLevelActorData`,
`instantiateLevelActor`, `buildPathSegments`, `startLevelTask` / `stepLevelTask`, `GameLib.openPack` /
`readPackEntry`, `Entity.loadLayer`, `Actor.initTypeParams` and the actors' updates,
`unleashed.stages125.LevelConvert`, `unleashed.hdart.HdPacks`) and checked against the player's own
jars by reading every level and writing it back byte for byte (below). Nothing from the jars is in the
repository: the tests read the jars at run time and are skipped without them.

The code is in `game/src/main/java/unleashed/stages/pack/` (reader, writer, model, hook) and
`editor/src/main/java/unleashed/editor/JarStageSource.java` (the editor's `JavaStageSource`).

- [The pack](#the-pack)
- [A level pack](#a-level-pack)
- [The model](#the-model)
- [Stage files](#stage-files)
- [The override hook](#the-override-hook)
- [Round trips](#round-trips)

## The pack

Both builds keep their data in **packs**: numbered files at the jar's root (`12`). A big pack is split
into several files: `14` holds entries 0-7 of 176x220 level pack 14 and `14.1` holds entries 8-9. Each
split file is called a **segment**. All numbers are little-endian.

The first file of a pack:

| Bytes | What |
| --- | --- |
| u16 | the pack's entry count |
| u16 | the segment count (`n`) |
| n x u16 | the first entry of each segment (0 for the first) |
| (k + 1) x s32 | the offset table of this file's `k` entries: where each entry starts, in this file, plus where the last one ends |
| ... | the entries, back to back |

Every other segment file is only an offset table, which starts at byte 0, followed by its entries.

An **entry** is one flag byte and then its payload. An entry of size 0 or 1 is empty. `GameLib.readPackEntry` drops the flag byte. The game hands it to its readers only for sounds (`packEntryFlags`).

| | 176x220 jar (v1.2.9) | 240x320 jar (v1.2.5) |
| --- | --- | --- |
| level entries' flag | 2 | 0x81: bit 0x80 means compressed, 1 is the base flag |
| payload | stored as is | an LZMA-alone stream: property byte 0x5D, 4-byte dictionary size, 8-byte unpacked size, the data |

`PackFile` reads a pack and keeps each entry's stored bytes, so writing it back gives the jar's files
byte for byte, compressed streams included. When an entry's payload is replaced, that entry is stored
uncompressed with its base flag. Both of this port's readers accept that: GameLib for the game, and
`HdPacks`, which reads the 240x320 data. The port has no LZMA encoder and needs none.

## A level pack

Game level `n` (0-7) is pack `"/" + (12 + n)` of the 176x220 jar. The game's stage table
(`Game.stageTypeFlags`) gives its tileset and music. Neither is in the pack. The 240x320 jar's level
packs are 12-22. The port plays two of them: Mazuri act 1 (pack 20, port level 8) and Chun-Nan act 3
(pack 14, port level 9). `Stages125` converts them when they load (docs/STAGES125.md).

| Entry | 176x220 (10 entries) | 240x320 (9 entries) |
| --- | --- | --- |
| 0 | background layer header | the same |
| 1 | background tiles | the same |
| 2 | background tile flags | the same |
| 3 | ground layer header | the same |
| 4 | ground tiles | the same |
| 5 | ground tile flags | the same |
| 6 | not read by the game. In every stage of the jar it repeats entry 3 | collision, one byte a tile |
| 7 | collision, 2 bits a tile | records |
| 8 | records | level tasks |
| 9 | level tasks | - |

### Layers (entries 0-5)

- **Header**: u16 columns, u16 rows. Every header in both jars has exactly 4 bytes. `Entity.loadLayer` reads them as shorts.
- **Tiles**: columns x rows bytes, row by row. Each byte is a tile number in the stage's tileset (pack
  `"/" + (8 + tileset)`, entry 0 for the background and entry 1 for the ground). 255 is an empty cell.
- **Flags**: one byte a tile. Bit 1 flips the tile left to right, bit 2 top to bottom.

Tiles are 16 px in the 176x220 build and 20 px in the 240x320 build. The 240x320 world is the 176x220 one at 5/4.

The ground layer (layer 1) is the stage. Its size is the stage's size and the camera's limits.

The background layer (layer 0) is smaller. It is drawn wrapping, and the game scrolls it slower than the ground: no
parallax value is stored, the game works the speed out from the two layers' sizes. With MOBILE JAVA art the background is painted from the 240x320 jar's own level (docs/ART.md), so an edited
background layer only shows with JAVA CLASSIC art.

### Collision

There is one code per ground tile, numbered as in `Game.getCollisionTileCode`:

| Code | Meaning |
| --- | --- |
| 0 | nothing |
| 1 | solid |
| 2 | deadly |
| 3 | a fourth code no stage of either jar uses |

Outside the map the game counts every tile as solid.

There are no per-tile angles or height masks in either build. Slopes, loops and rails are paths (below).

- **176x220**: 4 tiles a byte, the first tile in the lowest 2 bits. The size is (tiles + 3) / 4 bytes. If the tile count is
  not a multiple of 4, the last byte's unused high bits are 0 in every stage.
- **240x320**: one byte a tile, holding the code - 1 (255 nothing, 0 solid, 1 deadly). Only those three
  occur in the jar.

### Records

Every object, enemy, ring, player start, path point, trigger and region is a **record**: one byte for the word
count `n`, then `n` s16 words:

```
kind, id, x, y, activation, p0, p1, ...
```

- `x`, `y`: the position in the build's pixels.
- `id`: how other records name this one. Ids are neither in order nor dense; the game numbers records in
  load order for itself.
- `activation`: the record's activation word. For paths, the flags (below).
- `p0...`: the kind's parameters. The same kind can have a different length in the two builds: a 240x320
  ring has no copy fields, for example.

The game reads records until the entry ends. No record is cut off and no bytes are left over in either jar.

**Record kinds** (`RecordKinds`, which lists names and parameter names for an editor):

| Kind | What | Parameters |
| --- | --- | --- |
| 0 / 19 | player start (Sonic / Werehog) | facing |
| 1 / 37 | launcher: spring, dash panel, boost ring | facing, variant, speed x, speed y, layer, p5, p6 |
| 4 / 39 | enemy | facing, variant, box x, y, w, h, layer, group, order, hits |
| 38 | leaping enemy | |
| 6 | ring or item box | facing, variant, layer, **copies, step x, step y**. The loader makes `copies` more of it, each a step further on |
| 5, 7, 8, 15, 16, 18, 22-24, 32, 33, 36, 40 | sprites, scenery and signs; 7 with variant 3 is the ring reward | mostly facing, anim, layer |
| 9 | proximity-animated sprite | |
| 10 | swinging pole or chain | anim, -, layer, segments, palette, direction |
| 11 | breakable | facing, anim |
| 12 | platform | anim, -, -, axis, speed, wait, travel |
| 13 | lift | |
| 14, 30 | bosses | |
| 17 | player link | |
| 20 | encounter zone. The loader moves it to the middle of its box | |
| 25 | region hazard | |
| 26 | checkpoint | |
| 27 | crusher | -, box x, y, w, h, axis, direction, speed, layer |
| 28 | touch hazard (flame jet) | facing, anim, layer |
| 31 | inert sprite | |
| 34 | encounter switch | |
| 41 | Chip: makes nothing, but its presence makes the game load Chip's sprite for the dialogs | |
| 100 | path start; activation = the path flags | first point's id |
| 101 | path point; activation = the flags of the segment from it | next point's id (-1 ends the path) |
| 102 | region trigger (actors) | w, h, action, 3 watched ids, 3 target ids |
| 103 | region trigger (level tasks) | w, h, action, 3 watched ids, 3 task numbers |
| 104 | state trigger | condition, 3 watched ids, 3 targets (ids for conditions 0-2, task numbers for 3-5) |
| 105 | level region | w, h |
| 106 | camera region | w, h, limits (1 left, 2 top, 4 right, 8 bottom), trigger x, y, w, h |
| 107, 108, 109 | 240x320 only: the 3D dragon pillar, the toppling column, and kind 109 | |

The trigger action is 0 activate / start, 1 deactivate / stop, 2 save a checkpoint, 3 finish the level.

A watched id of -1 is unused. Kinds missing from the table make nothing in the 176x220 game.

The 176x220 game's tables limit a stage: 360 records with ring copies (camera regions do not count), 600 path records, 100 paths, 10 camera regions and 10 level regions. `Stage.check` warns past them.

### Paths

Paths are how the player runs on anything that is not a flat tile: slopes, loops, corkscrews and
rails. A path start (100) names its first point in p0. Each point (101) names the next one in p0, and -1 ends the path.

`Game.buildPathSegments` links by id, to the first path record with that id. The start's own x and y are not used.

If the start's flags have bit 0x8000 set, each segment's flags are its first point's activation word.

### Level tasks

The level tasks are the cutscene scripts that triggers start by number:

```
u8 task count (the game does not read it; it always matches)
per task: s16 length, then that many bytes of instructions
```

An instruction is an opcode byte and its operands:

| Op | Operands | What |
| --- | --- | --- |
| 11 | x, y (s16), frames (u8) | move the camera |
| 21 | slot, (unused), sprite, x, y (s16), layer | make a task sprite |
| 22 | slot | remove it |
| 23 / 24 | slot, mask (s32) | add / remove flags |
| 25 | slot, anim, frame | set the animation frame |
| 26 | slot, anim | set the animation |
| 27 | slot, offset, base index | set the animation from a base |
| 29 | slot | apply the animation's offset |
| 30 | slot, x, y (s16) | set the position |
| 31 | slot, x, y (s16) | set the move per update |
| 33 | slot, palette | set the palette |
| 41 | slot | wait for the animation's end |
| 42 | frames | wait |
| 43 | group, argument | an event: player control, letterbox, dialogs ... |
| 46 | index, value | set an animation base |

The game reads any other opcode as a one-byte instruction that does nothing. Every task of both jars ends exactly on an instruction's end.

## The model

`unleashed.stages.pack.Stage` holds the plain data of one level pack, in its own build's layout and
units:

| Field / method | What |
| --- | --- |
| `format` | `StageFormat.CLASSIC_176` (16 px tiles, 10 entries) or `MOBILE_240` (20 px, 9 entries) |
| `level` | the port level (0-9) it was read for, or -1 |
| `background`, `ground` | `TileLayer`: `cols()`, `rows()`, `tile(c, r)` / `setTile`, `flags(c, r)` / `setFlags`, `resize` |
| `collision` | `CollisionGrid`: `code(c, r)` / `setCode`; always the ground's size (`resizeGround` does both) |
| `records` | `List<StageRecord>` in file order: `kind, id, x, y, activation, params[]`, `param(i)` / `setParam` |
| `tasks` | `LevelTasks`: `tasks` → `Task.ops` → `Op(opcode, operands)` with `u8` / `s16` / `setS16` |
| `paths()` | `StagePath` views: `start`, `points` (the records themselves), `flags()`, `broken` |
| `cameraRegions()`, `triggers()`, `objects()`, `ofKind(k)`, `playerStart()`, `byId(id)` | views of `records` |
| `nextFreeId()`, `add(r)`, `addPath(flags, xs, ys, segmentFlags)`, `removePath(p)` | editing helpers |
| `check()` | what keeps the stage from saving (`error:`) or from playing as meant (`warning:`) |
| `copy()` | a deep copy |

What the game does not use but a byte-exact writer needs is kept out of sight, and written back as read:

- the 176x220 entry 6 (normally the ground header again)
- bytes after the records or the tasks
- an instruction cut short by its task's end
- a task count that does not match
- a record shorter than 5 words
- the collision's unused bits
- for a stage read from a jar, its pack (segments, flags, stored bytes)

None of these occur in either jar except entry 6 and the stored packs.

`StageCodec`: `read(format, pack, jar)`, `fromPayloads(format, entries)` / `toPayloads(stage)`,
`toJarFiles(stage, pack)` (the jar's files), `toStageFile(stage)` / `fromStageFile(bytes)` /
`parseStageFile(bytes)` and `stageFile(entries, format, level, buildLevel, name)`.

**The editor** works on `unleashed.advance.stage.LevelData` (with `rawEntries`) through
`unleashed.editor.JavaStageSource`. `JarStageSource`, the default `JavaStages.source()`, implements it:

- `load(level)` gives `LevelData.fromEntries(build, its own level number, the jar's entries)`: no level fixes, no conversion.
- `save(data)` writes `LevelEntries.of(data)` as a stage file.
- `read(bytes)` reads one back.

Port level 8 is the 240x320 build's level 8, and port level 9 is its level 2 (`JavaStages.buildLevel`).

## Stage files

A player's stage file is the level pack in one file, in the game's own layout: one segment, every entry uncompressed with its build's flag (2 or 1).

One extra entry follows the level's own entries:

| Bytes | What |
| --- | --- |
| 4 | `"USTG"` |
| u8 | version (1) |
| s16 | the port level (0-9), or -1 |
| s16 | the build's own level number, or -1 |
| rest | the stage's name, UTF-8 (may be empty) |

The game never reads past a level's own entries. The build is told by the entry count: 10 is 176x220, 9 is 240x320. A bare one-file level pack, without the extra entry, reads too.

A stage file holds the whole level, including tiles and collision taken from the player's own jar. It is the player's own file, and it is never part of the repository, the APK or a release.

## The override hook

`unleashed.stages.pack.StageOverride` lets the game play a level from a stage file. It is keyed by port level.

```java
StageOverride.testPlay(int level, byte[] stageFile) throws IOException // set + startWhenReady + no save writes
StageOverride.set(int level, byte[] stageFile) throws IOException      // refuses another build's or another level's file
StageOverride.set(int level, byte[][] entries)                         // 10 entries for 0-7, the raw 9 for 8 and 9
StageOverride.load(int level, File stageFile) throws IOException
StageOverride.startWhenReady(int level)   // the main menu starts the level at once
StageOverride.clear()
StageOverride.active(int level), testing(), formatOf(level), jarPack(level), mobileBuildLevel(level)
```

The game side:

- **Levels 0-7**: `GameLib.openPack` treats the level's pack as a virtual pack, as it does for the
  240x320 stages, and `readPackEntry` returns the file's entries. They get the level fixes the jar's entry would get (`LevelPatches` matches only the original bytes), so a file holding the jar's own level plays exactly like the jar.
- **Levels 8 and 9**: `Stages125.begin` converts the file's 240x320 entries in place of the jar's pack. A set file counts as that extra stage's switch. Its tileset, sprites and background still come from the 240x320 jar, so MOBILE JAVA art and that jar are needed, as for the stage itself.
- **Start**: `Game.stageOverrideStartIfRequested` runs on the main menu and starts the requested level, as the desktop runner's `stage125` command does.
- **Saves**: after `testPlay`, `javax.microedition.rms.RecordStore.keepChangesInMemory()` is in force for the rest of the process. Stores still read what is on disk, but no store file is written or deleted again. The player's saves are never touched, even without the hosts' throwaway save folders.
- **No stage file set**: every check answers "no" first thing, and the game is unchanged. The Classic regression hashes are the same.
- **Advance gameplay** reads levels through its own `unleashed.advance.stage.Pack` and does not see the hook.

How each host uses it:

- **Desktop runner**: `--test-stage <level> <file>` (test-play) and `--start-level <level>` (start only).
- **PC**: `PcMain --test-stage <file> --test-level n` calls `testPlay` (editor).
- **Phone**: the test-play activity reads the intent extras and calls `testPlay` (editor).

### The test-play trail
`testPlay(level, File)` also has the run's trail written beside the stage file, as `trail.txt` in the
test-play folder (PC: the editor folder's `test`; phone: `files/editor/testplay`). It never goes into the
player's saves. `Game.runLevelPhase` calls `unleashed.stages.pack.TestPlayTrail.frame` after each level
update, but only while `StageOverride.testing()`. Without a test-play that call never runs, so the
Classic regression hashes don't change. The file is plain text, one item a line:

| Line | Meaning |
| --- | --- |
| `L level tile` | the game level (0-9) and the tile size of the stage's build (16 or 20) |
| `P x y` | Sonic's feet, every 4th update (skipped while he stands still), at most 20 000 |
| `B` | a break: he went on from somewhere else (after a death) |
| `D x y` | he died here |
| `G` | he reached the goal |

Positions are the stage's own pixels, the same ones as the editor's document. A 240x320 stage plays at 4/5
size in 176x220 pixels, so the game writes its positions back at 5/4 (`Stages125.jarPosition`). The
editor reads the file with `unleashed.editor.TestPlayTrailFile`.

## Round trips

`StageJarRoundTripTest` (game) checks every level pack of both jars: 176x220 packs 12-19, and 240x320
packs 12-22, which include the port's Mazuri act 1 (20) and Chun-Nan act 3 (14). For each pack:

1. The payloads written from the model alone equal the jar's entries, byte for byte.
2. The pack files written equal the jar's files, byte for byte: both segments of 176x220 pack 14, the flags, and the 240x320 LZMA streams.
3. Saving through a stage file and reading it back gives the same payloads.
4. An edit changes only its own entry, and HdPacks reads an edited 240x320 pack.

`JarStageSourceTest` (editor) does the same for port levels 0-9 through `LevelData`.

`StageOverrideRunTest` (desktop) plays level 0 and Mazuri act 1 from stage files on the fixed clock:

- A file holding the jar's level gives the same frames as the level started from the jar.
- An edited file gives other frames.
- No save file is written.
