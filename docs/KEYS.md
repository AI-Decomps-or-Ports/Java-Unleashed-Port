# Keys: what to send to `Port.keyPressed` / `Port.keyReleased`

The game reads keys in `Game.keyPressed` / `Game.keyReleased` (they override GameLib's; GameLib's own
key tables are not used). `Game.mapKeyCodeToMask` drops the sign of the code, so `-5` and `5` are the
same key. Send every press with a matching release, from any thread; the shim delivers them in order
on its event thread, never during a frame.

## Codes the game understands

| Code | MIDP name | Game key |
| --- | --- | --- |
| 48..57 | `Canvas.KEY_NUM0`..`KEY_NUM9` | the number keys 0..9 |
| 42 | `Canvas.KEY_STAR` | * |
| 35 | `Canvas.KEY_POUND` | # |
| -1 | (phone code) | up |
| -2 | (phone code) | down |
| -3 | (phone code) | left |
| -4 | (phone code) | right |
| -5 | (phone code) | fire / select |
| -6 | (phone code) | left soft key |
| -7 | (phone code) | right soft key |

Any other code is ignored. (The positive codes 1..7 mean the same as -1..-7, but send the negative
ones.)

## What they do

The game treats a direction and its number key the same (`KEYS_UP` = up or 2, and so on).

| Action | Keys |
| --- | --- |
| Menus: move | up / 2, down / 8 (left / 4, right / 6 on some screens) |
| Menus: choose | fire / 5, or left soft (-6) |
| Menus: back | right soft (-7) |
| Cutscene: next page | fire / 5 |
| Cutscene: skip | left soft (-6) ("SKIP" in the bottom left) |
| Run | left / 4, right / 6 |
| Jump | up / 2; 1 and 3 jump up-left / up-right |
| Boost | fire / 5 |
| Crouch, spin dash | down / 8 (or 7, 9); hold to roll into a ball, release to launch |
| Pause menu (in a stage) | right soft (-7) |

The game's own help screens (main menu, Help) are the reference for the controls.

Things to know for touch or controller mappings:

- 7, 8 and 9 all count as down in a stage, 1/4/7 as left and 3/6/9 as right (`KEYS_LEFT_ANY` etc.
  in Player), so diagonals can be sent as single keys (1, 3, 7, 9).
- **Debug codes:** on every key *release* the game records `keyCode - 48`; releasing # (35) submits
  the last digits as a debug code: "00" free movement, "11" collision overlay, "33" ignore enemy
  hits, "77" unlock every stage, "98" memory use, "99" frames per second (`Game.java`, DEBUG_ flags). A controller or touch layout should not send # right after digits unless that is wanted, and
  should not map # by default.
- **Resume:** after `Port.resume()` the game opens its pause menu by itself when you were in a stage
  (`GameLib.justResumed`), as it did on phones.

## Desktop runner names (FreeJ2ME's default mapping)

`unleashed.desktop.Keys` uses FreeJ2ME's mapping so that the same scripts drive both: arrows → 2/8/4/6
(50/56/52/54), Return → 5 (53), q / w → soft keys -6 / -7, e / r → * / #, a / z → -1 / -2, the digit
keys → 48..57.

## Controller defaults

Android (`unleashed.android.input.KeyMap`) and PC (`unleashed.pc.PadMap`) share them: D-pad / left stick
2 8 4 6; A → 5 (boost, attack, confirm); B, X and Y → 2 (jump); LB / RB → 7 / 9; LT → 8; RT → 5; START → left
soft key; BACK (Android: SELECT) → right soft key. Up to 0.3.0 X and Y were 1 and 3 (the diagonal jumps); a
saved map that is exactly those old defaults (never changed by the player) reads as the new defaults, any
other saved map is kept as it is. 1 and 3 can still be bound on KEYS & BUTTONS. The keyboard's digit row and
numpad stay the phone's keypad.

## Button prompts

BUTTON PROMPTS (launcher CONTROLS tab; settings file `input`, key `prompts`, default true = YOUR CONTROLS) makes
the game name the player's controls where it names the phone's keys. Off (ORIGINAL) every text and picture is
the game's own. The shim's `unleashed.port.KeyPrompts` holds the switch, the device used last (keyboard,
controller, touch; set by the platform on every press) and the platform's `Source` of what is bound, read
each time something is shown, so a changed binding or device shows at once.

Where the game names keys, and what changes (game changes: docs/GAME-CHANGES.md, "Button prompts"):

| Where | Original | With YOUR CONTROLS |
| --- | --- | --- |
| Title screen, story pages | PRESS 5 (text 63) | the boost / confirm control |
| HELP pages 1-4 (texts 185-188) | "4 or D-pad left", "5 or OK", "Jump left: 1" | one prompt per action |
| Loading tips (texts 189-196) | "Press 2 ...", "Press 7/8/9 ..." | the same with prompts |
| Soft-key labels (screen corners) | SELECT, NEXT, SKIP, BACK ... | the bound control in front |
| Stage dialogue | "5 >>" | the confirm control |
| Stages' arrow signs (sprite 7/22) | a key number in the arrow | the control's picture in its place (VERSION: CLASSIC; MOBILE's signs keep their numbers) |

A number stands for its game action: 2 jump (and up), 4 / 6 run, 8 crouch (7/8/9 together read as crouch), 5
boost / attack / confirm, 1 / 3 the diagonal jumps (with nothing bound to them, the two directions together,
e.g. LEFT+B), 7 / 9 crouch left / right. Which binding shows first: keyboard Space, Enter, Esc, then arrows,
letters, other keys, the digit row, the numpad (for moving, the arrows first); controller A B X Y LB RB LT RT
START BACK, the D-pad first for moving; touch the JUMP / BOOST buttons, the D-pad's arms, SELECT and PAUSE,
and in the Werehog's texts and stages his own layout's buttons.

BUTTON STYLE (`input` / `button_style`: `auto`, `xbox`, `playstation`; default auto) picks the controller
pictures: PlayStation style shows CROSS CIRCLE SQUARE TRIANGLE L1 R1 L2 R2 OPTIONS SHARE for the same places as
A B X Y LB RB LT RT START BACK. AUTO follows the controller used last (PC: SDL's controller type; Android: Sony's
vendor id or the device name).

Touch buttons: with YOUR CONTROLS JUMP, BOOST and the Werehog's diagonal jumps show pictures instead of 2, 5,
1, 3 (`app/.../touch/TouchFaces`), the Werehog's own while he is played.

The pictures are the port's own pixel art (`shim/src/main/resources/unleashed/port/prompts/`: PNG sheets with a
manifest of `id size x y w h`: L (11 px tall) on VERSION: CLASSIC's 176x220 screen, XL (14 px) on VERSION: MOBILE's
1.25x screen at its own pixels, S (9 px) where neither is there; and the touch faces' C1-C3 and R9), drawn at whole
pixels. Every size fits the game's line pitch, so lines with prompts keep the game's spacing. A glyph the sheets lack is drawn in code (`PromptArt.Placeholder`).
Keyboard keys without a cap of their own are built from the sheet's cap pieces and small letters.

Live changes: the PC game watches its `input` settings file, so new bindings, BUTTON PROMPTS and BUTTON STYLE
take effect while it runs (keys, controller map and prompts); Android follows changes made in the game's own
process (the game's OPTIONS page) at once and the launcher's when the game starts.

Desktop runs and the regression test are ORIGINAL; `-Dunleashed.prompts=keyboard|controller|touch` turns
prompts on with the port's default bindings (for screenshots).
