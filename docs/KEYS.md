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

## Changing the bindings: KEYBOARD and CONTROLLER

The launcher's settings give the bindings their own tabs (`unleashed.launcher.BindTabs`, shared by the
PC and Android):

- **KEYBOARD** (PC: SETTINGS > KEYBOARD): every game action (UP / JUMP, DOWN / CROUCH, LEFT, RIGHT,
  BOOST / ATTACK / OK, JUMP UP-LEFT, JUMP UP-RIGHT, CROUCH LEFT, CROUCH RIGHT, SELECT, PAUSE / BACK) with
  its keys drawn as key caps from the port's own keyboard art. Choose a row (click, Enter or A), then
  press a key: **PRESS A KEY...** shows in the row and a panel says which action is waiting (Esc or
  CANCEL stops, Backspace or CLEAR empties the action). A key already used by another action moves to
  the new one and a notice says from where ("Z MOVED FROM UP / JUMP"); F11, F12, Alt and the Windows key
  stay the program's. Backspace / Delete on a row clears it. **RESET TO DEFAULTS** asks first.
- **CONTROLLER** (PC: SETTINGS > CONTROLLER; Android: OPTIONS > CONTROLLER): a pixel-art gamepad (an
  original, generic design drawn in code: a wide body with two grips, bumpers on raised shoulders and
  the triggers above them, the D-pad on the left, the face buttons in a diamond on the right, the two
  sticks in wells below, BACK and START in the middle) with the port's button art on it and each
  button's action written beside it, joined by a line that never crosses another; the left stick says
  MOVE (it follows the D-pad's bindings). Below, the actions in three or four columns with their
  buttons' art. Choose an action, then press a controller
  button (**PRESS A BUTTON...**); or choose a button's label on the picture, then the action it should
  do. A button pressed while the page is open lights up on the picture. A button used by another action
  moves, with a notice. RESET TO DEFAULTS asks first (Android: only the controller's buttons).
- The art: `shim/src/main/resources/unleashed/port/prompts/` (keyboard, controller = Xbox-style names, ps =
  PlayStation-style names; PNG sheets with a manifest of `id size x y w h`), read by
  `unleashed.launcher.PromptSheet` and drawn at the L size, one art pixel to one launcher pixel, so it
  is never blurred. A key with no cap of its own is built from the cap pieces and the art's pixel font
  (cap-left, cap-mid per pixel of lettering, cap-right; the letters at x + 3, y + 2; numpad keys with the
  NUM mark). The pages draw the Xbox-style names until the BUTTON STYLE setting chooses (to come with
  the button prompts).
- Where they are saved: the PC's `input.properties` (`keymap`, `padmap`); Android's "input"
  SharedPreferences, `keymap` (the controller's Android key codes: A B X Y, L1 R1 = LB RB, L2 R2 = LT
  RT, Start, Select = BACK, the D-pad, which Android also uses for a keyboard's arrows). The game reads
  them when it starts.
- Android has no keyboard page: its keyboard keys are the defaults only (nothing to rebind them yet).

## Touch layouts (Android)

OPTIONS > **TOUCH** holds the touch controls: SHOW (AUTO, ALWAYS, NEVER), STYLE (CLASSIC, ROUND),
OPACITY, VIBRATE, and two layouts, chosen with **DAY** / **WEREHOG** above a preview:

- **DAY** (the day stages, Sonic): D-pad, JUMP (2), BOOST (5), PAUSE, OK (left soft key).
- **WEREHOG** (the Werehog's stages): D-pad, JUMP (2), attack (5), his up-left and up-right jumps (1, 3),
  PAUSE, OK.

Each layout keeps its own places and sizes (`unleashed.android.touch.TouchLayouts`; "input" `touch_layout`
for the day one, `touch_layout_werehog` for his). The game switches by itself when the Werehog is played
(`unleashed.port.TouchHints.werehogInPlay`), and holding PAUSE in the game edits the layout in use. A
player's layout from before the split becomes the DAY layout and the WEREHOG layout starts from it (the
same places, his 1 and 3 where they were); after that each changes alone. The preview is a screen of
this device's shape (on the Retroid Pocket Duo, the top screen, where the game is), as large as the
page allows and drawn at the screen's own resolution, with the buttons where that layout keeps them at
their true size, in the chosen style and opacity; a change shows at once. In the game picture's place
it shows a still of a stage drawn at runtime from the player's own game files with the stage editor's
renderer (`unleashed.editor.StageStill`: Chun-Nan act 1 for DAY, Chun-Nan act 2 for WEREHOG; nothing
of the game is stored or shipped), or plain sky and ground bands without the files. **LAYOUT: EDIT** opens the layout editor for the chosen layout; **LAYOUT: RESET**
puts it back to its first places (it asks first). CONTROLS keeps rows that open CONTROLLER and TOUCH.

## Settings tabs: room for more

One kind of option per tab: Android's OPTIONS has DISPLAY, SOUND, CONTROLS, CONTROLLER, TOUCH, GAME,
MENUS and VERSION; the PC's SETTINGS DISPLAY, SOUND, CONTROLS, KEYBOARD, CONTROLLER, GAME, MENUS, VERSION
and FILES. The tab strips make room for more tabs by themselves: Android's OPTIONS row (`Launcher.tabs`) uses equal tabs while the names fit, then tabs as wide
as their names (bold, then the regular lettering), then two shorter rows in the same room above the
panel, so the pages never move (a 4:3 screen with eight tabs). The PC's SETTINGS column
(`PcScreens.tabPitch`) brings its tabs closer once there are more than eight (nine with MENUS). A new tab is one more name
in `Launcher.OPTIONS_TABS` / `PcScreens.TABS` (and its `OT_` / `TAB_` number).

## Desktop runner names (FreeJ2ME's default mapping)

`unleashed.desktop.Keys` uses FreeJ2ME's mapping so that the same scripts drive both: arrows → 2/8/4/6
(50/56/52/54), Return → 5 (53), q / w → soft keys -6 / -7, e / r → * / #, a / z → -1 / -2, the digit
keys → 48..57.
