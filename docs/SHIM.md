# The shim: MIDP 2.0 on plain Java

`shim/` reimplements the phone APIs the game uses (`docs/J2ME-APIS.txt`) and everything its classes
inherit (`GameLib extends Canvas`, `GloftSOUN extends MIDlet`), written from the MIDP 2.0 / CLDC 1.0
specifications. Java 8 language and class library (compiled with `--release 8`), no dependencies,
no AWT or Android classes.

| Package | What is there |
| --- | --- |
| `javax.microedition.lcdui` | `Display`, `Displayable`, `Canvas`, `Graphics`, `Image`, `Font` (+ the shim's `DefaultFontData`, `EventQueue`, `DisplayAccess`) |
| `javax.microedition.midlet` | `MIDlet`, `MIDletStateChangeException` (+ `MIDletAccess`) |
| `javax.microedition.media` | `Manager`, `Player`, `PlayerListener`, `Control`, `Controllable`, `MediaException` (+ `ShimPlayer`, `MediaAccess`) |
| `javax.microedition.media.control` | `VolumeControl`, `ToneControl` (constants) |
| `javax.microedition.rms` | `RecordStore`, its exceptions, `RecordEnumeration`, `RecordFilter`, `RecordComparator`, `RecordListener` |
| `javax.microedition.io` | `ConnectionNotFoundException` (for `MIDlet.platformRequest`) |
| `unleashed.port` | `Port` (what platforms call), `Host`, `SoundPlayer`, `Shim` (internal); `Extras` (the port's optional extras' switches and sound effect events) and `ChipSfx` (their synthesized sounds), see docs/EXTRAS.md; `StageStatus` (what the game reports for a second screen; not MIDP, filled by game/StatusReport); `TouchHints` (whether the Werehog is being played, for the touch controls' 1 and 3; set by Game.onFrame); `Clock` (the time the game and the shim see: the system clock, or a test runner's virtual clock, see docs/GAME-CHANGES.md "Clock"); `InGameSettings` (SETTINGS IN GAME: the switch and the platform's settings store for the game's own OPTIONS and pause menus, see docs/GAME-CHANGES.md "Settings in game") |

The `*Access` classes are the shim's own glue (Port reaching package-private parts); platforms
and the game don't use them.

Not implemented, because the game uses none of it: Forms, Lists, Alerts, TextBox and other
high-level UI, Commands, Tickers, `javax.microedition.lcdui.game`, PNG decoding
(`Image.createImage(String / byte[] / InputStream)` throw), tone playback, `Player.setMediaTime`,
pointer events (`hasPointerEvents()` is false; touch controls send keys).

## Drawing

Every frame is drawn in software into `int[]` ARGB arrays: the screen's framebuffer (kept from frame
to frame; white at start) and each mutable `Image`. Both are opaque, as MIDP says, so all written
pixels have alpha 0xFF; immutable images from `createRGBImage(..., true)` keep their alpha and are
blended source-over (`a·src + (1−a)·dst`, rounded the way Java2D rounds, so semi-transparent pixels
match FreeJ2ME too).

- Clip: kept as set (`getClipX` etc. return it, relative to the translated origin), intersected
  with the destination only when pixels are written. Each paint gets a new Graphics: origin 0,0,
  clip = the repaint area, black, default font, solid stroke.
- Anchors: 0 means TOP|LEFT; images take one of LEFT/HCENTER/RIGHT and one of TOP/VCENTER/BOTTOM;
  text one of TOP/BASELINE/BOTTOM. Anything else throws IllegalArgumentException. HCENTER/VCENTER
  subtract `size / 2`.
- `drawRegion`: MIDP's 8 transforms (MIRROR reflects about the vertical center line, ROTn rotates
  clockwise, MIRROR_ROTn mirrors first); the anchor applies to the transformed size. A region
  outside the source, a bad transform, or drawing an image onto itself throws.
- `drawRect` covers width+1 × height+1; `fillRect` width × height.
- Lines and triangles: MIDP doesn't say which pixels they cover, so the shim uses Java2D's rules
  (what FreeJ2ME draws): lines are Bresenham with both ends, starting the error at minus half the
  major length; `fillTriangle` fills the pixels whose center is inside after moving the vertices
  by a quarter pixel, with Java2D's float/fixed-point edge stepping. Checked against Java2D on
  20000 random lines, triangles and rectangles each (with clips and translations): no pixel differs.
- Arcs: `fillArc` fills pixels whose center is inside the ellipse and the angle range, `drawArc`
  draws a one-pixel outline in width+1 × height+1; angles are measured against the bounding box,
  counterclockwise from 3 o'clock. These do **not** reproduce Java2D's curve flattening, so they
  can differ from FreeJ2ME by some edge pixels. The game only draws arcs through sprite shape
  modules; none were drawn in the menus or stage 1 (probed).
- Text (`drawString` etc.): a built-in 5×7 bitmap font with descenders in a 6×10 cell
  (`DefaultFontData`, drawn for this project). The game only uses it for its debug overlays
  (fps / memory, debug codes); its real text is drawn with its own sprite fonts.

## Threads

- The game's own loop thread calls `repaint()` + `serviceRepaints()` every frame;
  `serviceRepaints` paints into the framebuffer on that thread and then calls `Host.present`.
- The shim's event thread (`j2me-events`, daemon) runs `startApp` / `pauseApp` / `destroyApp`, and
  delivers keys queued by `Port.keyPressed` / `keyReleased`.
- Paint, key events, showNotify / hideNotify / sizeChanged and the lifecycle calls all hold one
  lock (`Display.LOCK`), so they never overlap, as MIDP promises. This matters here: `Game.keyPressed`
  does a read-modify-write of `rawKeyMask`, which the frame also changes.
- `Host.present` is called with that lock held. All `Port` methods only queue work and return, so a
  platform may call them from anywhere, even from inside `present`; `present` itself should not
  wait for a thread that is waiting for the game.
- A repaint request that no `serviceRepaints` takes within 100 ms is painted by the event thread
  (MIDP requires requests to be served eventually). The game's loop serves its own requests within
  a frame, so this practically never happens.

## Lifecycle (what `Port` does)

| Port call | What the MIDlet / canvas sees |
| --- | --- |
| `start(host)` | the MIDlet named in `MIDlet-1` (GloftSOUN) is created, `startApp()`; the game's `setCurrent(canvas)` calls `showNotify()` at once (and `sizeChanged` only if the size differs from when the canvas was made) |
| `pause()` | started sounds are stopped (they still report STARTED), `hideNotify()`, `pauseApp()`; frames stop, keys are dropped |
| `resume()` | `startApp()`, then `showNotify()` (`sizeChanged` first if the size changed meanwhile), sounds restart |
| `sizeChanged()` | new framebuffer at `host.screenWidth() × screenHeight()`, `sizeChanged(w, h)` on the shown canvas |
| `stop()` | `destroyApp(true)`; the game loop ends and calls `notifyDestroyed()` → `Host.exit()` |
| (game quits from its menu) | `notifyDestroyed()` → `Host.exit()` |

The game keeps its state in static fields: start it once per process.

The MIDlet is created by name (`Class.forName`), so a shrinker (R8 / ProGuard) must keep it:
`-keep class GloftSOUN { <init>(); }` (and keep the game's classes unrenamed if anything else is
looked up by name; the shim itself uses no other reflection).

The game decides its own drawing size: `GameLib.startGameLoop` sets 176 × 220 after the canvas was
shown, so a wider host framebuffer only gets used once `game/` is changed for widescreen.

## Sound

`Manager.createPlayer(stream, type)` reads the bytes and calls `Host.createSoundPlayer(bytes, type)`
on `realize()`. The Player follows MIDP's states; the end of a sound is noticed when the game asks
`getState()` (the game does this every frame): a STARTED player whose `SoundPlayer.isPlaying()` is
false goes back to PREFETCHED. So `isPlaying()` must be true from the moment `start()` returns
until the sound ends or is stopped (Android: don't report false while MediaPlayer is still starting).
The game uses "audio/midi".

## Saves

`RecordStore` keeps one file per store in `Host.storageDir()` (`rms-<name>.rs`; the game uses one
store, "sn", with one 203-byte record). Every change is written at once (temporary file + rename),
because the game never closes the store after saving.

## How FreeJ2ME differs from MIDP (the shim follows MIDP)

- FreeJ2ME paints inside `repaint()`; MIDP only queues a request. The game always calls
  `serviceRepaints()` right after, so it makes no difference here.
- FreeJ2ME delivers keys on the AWT thread while the game may be painting; MIDP serializes them.
- FreeJ2ME calls `showNotify()` on every `setCurrent`, even of the current displayable, and never
  calls `sizeChanged`; the shim calls them only on real changes.

## Checking against the original

`desktop/` runs the game headless on the shim:

```
gradle :shim:test :desktop:installDist
desktop/build/install/desktop/bin/desktop --jar /path/to/game.jar --script s3.txt --out /tmp/shots [--frames /tmp/frames]
```

Scripts are play.sh's (`<t> key <name>`, `<t> hold <name> <secs>`, `<t> shot <name>`; plus
`pause` / `resume` / `stop`; for desktop testing `teleport x,y` (the Classic player) and `hurt n` (the Classic
player holds n rings and is hurt as by an enemy; prints how many rings were thrown), `water [n]` (the Classic
player dropped in at the top of level region n, the water, and falling onto its ground), `air` (prints the Classic player's air and the drown warning's
number) and `options names` (switches on unleashed.port.GameOptions: `ringScatter`, `drownWarning`)). `--frames` saves every presented frame;
`desktop/tools/match_frames.py <play.sh out> <shots> <frames>` then finds, for each FreeJ2ME
screenshot, the closest frame the shim drew. `--window` opens a window to play with the keyboard
(FreeJ2ME's keys). Keep screenshots out of the repository (they are game data).

### Fixed clock (frame-exact runs)

The normal runner is wall-clock based, so two runs differ a little (timer digits, blinks, animation
frames). `--fixed-clock` runs on a virtual clock (`unleashed.port.Clock` → `desktop/.../FixedClock`):
time starts at 2009-01-01 00:00 UTC and only moves when the game sleeps, by exactly what it asked for
(62 ms per frame in the original pacing, the display period in smooth mode). The script runs on the
game's thread inside those sleeps, and each action waits until the shim has delivered it
(`Port.awaitEvents`), so keys land on the same frame every run, and the game's random seed (the time
its loop starts) is the same. The run goes as fast as the machine allows (sb.txt: 57 s of game time in
about 3 s) and the frames, shots and `--hashes` files are identical, byte for byte, every run.
Script timing is the same as the real-time runner's: a step starts when the previous one is done
("key" 0.25 s, "hold" its seconds), time 0 is `--offset` (3.5 s) after the start, and the run ends
0.5 s after the last step or at `--end`. Not with `--window`.

```
desktop/build/install/desktop/bin/desktop --jar game.jar --script sb.txt --fixed-clock \
    --out /tmp/a/shots --frames /tmp/a/frames --hashes /tmp/a/hashes.txt
```

`--hashes file` writes "frame seconds sha1" per presented frame (SHA-1 of the size and the RGB
pixels): hashes only, so they may be committed; frames may not. The Classic regression test
(`gradle :desktop:test`, `desktop/src/test`) is built on this.

**Classic regression test.** `gradle :desktop:test` runs the scripts in
`desktop/src/test/resources/regression/` (`lv1.txt`: boot, menu, New Game, story, Chun-Nan act 1 and about
21 s of play, at 176 and at 489 wide; `menus.txt`: options, help, about, with sound on) with
`--fixed-clock --gameplay classic`, no extras, no enhancements and the original 16 fps, each in its own
JVM, and compares the frame count, a hash over all frame hashes and the frame on screen at every second
with `expected-hashes.txt`. A failure says from which second on the frames differ and how to reproduce
the run. It skips without the game jar (`-Dunleashed.gameJar=`, or `UNLEASHED_GAME_JAR`), as on CI. After an intended change to what Classic draws, regenerate
the hashes with `gradle :desktop:test -PregenHashes` and commit the file. The same test class also runs lv1.txt twice in
Advance mode and checks the two runs give the same frames (no stored hashes, as Advance changes often).

Checked against the retail jar in FreeJ2ME (play.sh with lv1.txt, frames matched with
`match_frames.py`): the title, main menu, story and controls screens are pixel-identical to frames of
the fixed-clock run; in play, the closest frames differ only in the HUD timer's digits (FreeJ2ME's
timer runs on its wall clock) for the first ~10 s, after which FreeJ2ME's key timing (±1 update)
sends the two runs along slightly different paths. The loading tip differs: the game picks it with
its `Random`, seeded with the time when its loop starts, which the fixed clock pins.

### Port alpha (stages125)

`Graphics.setPortAlpha(a)` (port only, not MIDP): below 255, every image pixel that is not fully
transparent is drawn with alpha `a` instead of its own (the 240x320 build's way of drawing a sprite with a
palette alpha); 255 (the default, and after each new paint) changes nothing. Used for Mazuri's after-images
and boost aura only.

