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
