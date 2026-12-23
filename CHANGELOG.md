# Changelog

## 0.3.5

### Launcher

- **Menu sounds**: moving, choosing, changing a setting, going back and PLAY each have a short sound, made by the
  port itself (nothing from the game). OPTIONS / SETTINGS > SOUND > **LAUNCHER SOUND** (was LAUNCHER MUSIC): MUSIC +
  SOUNDS, SOUNDS ONLY, MUSIC ONLY or OFF; whoever had the launcher's music off keeps a silent launcher.
- **Main menu**: a new pixel-art picture, a coast with a windmill, a lighthouse and a boat, that follows the clock
  (day, sunset, night). On Android it is on the panel, which now shows what the game starts with (version, gameplay,
  widescreen); on the PC it is behind the title.
- **CONTROLS (Android)** shows each action with the controller buttons as you set them and its touch control, and
  CHANGE opens their settings. Its text no longer runs off the screen.
- SCALING, PIXELS, WIDESCREEN, FRAME RATE and FAST SPIN DASH say in a few words what the new value does.
- With a controller or keyboard: right on a settings row changes it, and the main menu keeps your place when you come
  back to it. Long notices wrap on narrow screens instead of running off them.

### Options

- **PIXELS on Android**: OPTIONS > DISPLAY has the PC's PIXELS row, right under SCALING: FILL (the
  default, unchanged: the picture fills the screen, so some pixel rows can be one screen pixel bigger)
  or WHOLE (SHARPEST): the largest whole-number scale that fits, every pixel the same size, centred on
  black. It is for sharp pixels: with SCALING SMOOTH or SOFT it is greyed out (SHARP ONLY). With MENUS:
  NEW, the game's own OPTIONS page has PIXELS too (DISPLAY, on Android and PC), and a change there shows
  at once. The README explains FILL and WHOLE and has an FAQ entry on uneven pixels.

- **SCALING on PC**: SETTINGS > DISPLAY has Android's SCALING row, right above PIXELS, with the same
  choices: SHARP PIXELS (the default, unchanged), SMOOTH (the pixel-art upscaler, then smoothed to the
  window) and SOFT (smoothed). The settings files are shared with Android's names, so nothing changes for
  anyone who doesn't pick it. With SMOOTH or SOFT, PIXELS is greyed out (SHARP ONLY), as on Android, and
  the MOBILE art and HUD always stay sharp. The bug report lists the scaling.

- **240x320 stages say which version they are for**: OPTIONS > VERSION (PC: SETTINGS > VERSION) heads them
  "240x320 STAGES (VERSION MOBILE ONLY)". With VERSION: CLASSIC, MAZURI and CHUN-NAN 3 are greyed out and say
  NEEDS MOBILE (your ON / OFF is kept for MOBILE); pressing one asks "SWITCH VERSION TO MOBILE?" and YES
  switches VERSION and turns that stage on. Without the 240x320 file they still say NO JAR.
- **Controller and keys on OPTIONS' tabs**: down from the last tab (VERSION) goes to its page, not to BACK on
  the bottom bar; after a YES / NO question on a page, the selection goes back to where it was instead of
  opening the first tab.
- Checked on the PC: with VERSION: MOBILE the stage selection has every original act plus Chun-Nan act 3
  (ZONE1, ACT 3) and Mazuri (ZONE4), for either HUD and ALL STAGES on or off; with CLASSIC the original
  three zones. A greyed ACT 2 there is NIGHT STAGES: SKIP, not a lock. New tests: desktop `StageSelectTest`,
  PC `PcStagesTest`.
- **One kind of option per tab**: Android OPTIONS has the tabs DISPLAY, SOUND, CONTROLS, CONTROLLER, TOUCH,
  GAME, MENUS and VERSION; the PC's SETTINGS DISPLAY, SOUND, CONTROLS, KEYBOARD, CONTROLLER, GAME, MENUS,
  VERSION and FILES. GAME holds only what changes how the game plays: on the PC, WINDOW NOT ACTIVE moved
  to FILES, and the EXTRAS row left SETTINGS (EXTRAS is on the main menu, as on Android).

### Fixes

- **HUD MOBILE: the floor reached the bottom edge short**: at the bottom of a stage (Spagonia act 1's
  start, for one) the ground stopped about 16 game rows above the screen's bottom edge and the background
  showed under it, with VERSION CLASSIC or MOBILE, on PC and Android. The original game's map ends there,
  hidden by its bottom HUD bar; the MOBILE HUD shows that strip, so the ground's last row now carries on
  down to the edge. HUD CLASSIC is unchanged.

- **VERSION CLASSIC + HUD MOBILE: no more uneven ("smeared") pixels**: the menus' text, the title and
  the stages had some pixel columns and rows doubled, because the whole game was drawn 1.25 times bigger
  so the 240x320 HUD could keep its own pixels. Now the game keeps its own size, so every pixel is the
  same size again, and the 240x320 HUD is drawn over it as its own layer at whole pixels (PC and
  Android). What is drawn over the HUD (dialog boxes, soft keys, fades, the pause and result panels)
  still covers it; the pause menu's dimmed picture keeps the HUD. VERSION MOBILE is unchanged.

### Game

- **BACKGROUND SCROLL: ORIGINAL / PARALLAX** (Android OPTIONS and PC SETTINGS, VERSION tab; in the game
  OPTIONS > DISPLAY > BG SCROLL with MENUS: NEW; needs the 240x320 jar). ORIGINAL, the default, keeps the
  240x320 backgrounds still up and down as the 240x320 game does. PARALLAX moves them up and down with the
  camera too, at the speed they move across, starting where the original puts them at the stage's start; past
  the picture its top and bottom rows carry on. For Mazuri, Chun-Nan act 3 and every stage with VERSION:
  MOBILE; the stage editor's background follows it. See [docs/ART.md](docs/ART.md).
- **240x320 stages' background up and down** (Mazuri act 1, Chun-Nan act 3; 60 and 120 fps, PC and phone):
  in the frames drawn between two updates the background moved with the ground and jumped back on every
  update, so it followed the camera up and down whenever it moved. Every frame is now placed by that build's
  own rule; at the original frame rate nothing changes. Like the 240x320 game itself, the background stays
  put on the screen as Sonic climbs or falls (its picture is only 20 px taller than its screen). See
  [docs/STAGES125.md](docs/STAGES125.md).

### Stage editor

- **Sonic whole in the MOBILE style**: switching the style to MOBILE cut off the top of Sonic (and of other
  parts) where it crossed into the 128 px piece above: which pieces show a part was worked out from the
  stage's own, smaller 176x220 sprite. Now from the picture as drawn in the chosen style, on the PC and the
  phone, and in the parts' icons, the ghost before placing and the selection box too.
- **No duplicated background**: in the MOBILE style the background started again every 240 x 320 screen.
  The editor now draws it once behind the view by the game's own rules (as fixed in the game for
  widescreen): a 240x320 layer at its rate from that build's camera, going on past its end; a 176x220
  layer 1:1 and repeated; MOBILE JAVA's painted picture at its share of the stage. The same in either
  style, on Mazuri and Chun-Nan act 3 too. See [docs/EDITOR.md](docs/EDITOR.md).
- **RETURN TO EDITOR** in the game's pause menu during a test-play (both MENUS styles, in the game's own
  buttons and font), in place of MAIN MENU, which only led to the game's own stages. A small notice at the
  start of the test-play says PAUSE: RETURN TO EDITOR. Esc / Back opens the pause menu, as in the game.
  Outside a test-play the game's menus are the original's.
- **No more "not responding" when leaving a test-play.** On the PC the game's end ran on the Swing thread
  (closing the window, then exiting), and the "end anyway after 3 seconds" when the window was closed was a
  timer on that same thread, so a stuck window teardown left the game hanging with the editor waiting for
  it. The end is now bounded and off that thread: drawing and the controllers stop first, then the process
  ends, forced after 4 seconds at most. On the phone the game screen closes at once and its process ends
  within 1.5 seconds, whichever way you leave (RETURN TO EDITOR, EXIT, Back held or twice, the system back).
  The test-play's trail is always written in full before the editor reads it. See
  [docs/EDITOR.md](docs/EDITOR.md), "Test-play".
- **Phone: no more "isn't responding" coming back to the editor.** When the phone had let the editor go
  during the test-play, the editor was made again on the way back and read the game's files, opened the
  stage, decoded its art and built the whole stage all at once on the screen's own thread: seconds on a
  phone. Now that runs behind a small LOADING THE EDITOR screen, the trail is read in the background, and
  the stage is drawn over a few frames. A zoomed-out view also no longer draws every piece again each frame.
- **STYLE changes over like Mario Maker's style change**: switching between CLASSIC and MOBILE no longer
  swaps the stage's art at once. The new style sweeps across the view in about half a second, tile column by
  tile column, with a bright edge, a few sparkles and a short chime of our own (at the launcher's effects
  volume). Editing isn't held up: the style is set at once, any tap, key, click or button ends the sweep, and
  switching again mid-sweep goes straight to the new target. The new pictures are made before the sweep
  starts, so it doesn't stutter. Phone, Retroid Pocket Duo (both screens) and PC. See
  [docs/EDITOR.md](docs/EDITOR.md), "Style: CLASSIC / MOBILE".
- **No freeze on the first STYLE switch**: the other jar is read and its counterparts worked out in the
  background from when the editor opens, so the first switch is as quick as the rest. Pressed before that is
  done, the STYLE button says LOADING... and the editor keeps working; the switch comes by itself once ready.

### Menus

- **MENU BACKGROUND** (new MENUS tab on Android OPTIONS and PC SETTINGS, and a MENUS section on the game's
  own OPTIONS page with MENUS: NEW): what the game's menus show behind their buttons. ORIGINAL (the default)
  is the game's own art, as before. **NIGHT CITY**: our own pixel art across the whole screen, a banded night
  sky with twinkling stars, a stepped moon and a city skyline. **DAY & NIGHT**: a sunset on the left and the
  night city on the right, joined by a glowing seam, straight down the middle or diagonal (**SPLIT LINE**).
  **STAGE**: a stage's own background read from your game file (never stored), slowly scrolling: **MENU
  STAGE** CYCLE (a new one each time the game starts) or Chun-Nan, Apotos, Spagonia (Mazuri with VERSION
  MOBILE and your 240x320 file), and **STYLE** DAY, NIGHT (a recolour, colour by colour, hard pixels) or
  SPLIT. VERSION CLASSIC shows the 176x220 game's backgrounds, MOBILE the 240x320 build's painted ones.
- **MENU EFFECTS** (widescreen, with MENU BACKGROUND ORIGINAL): what fills the screen at the sides of the
  menu art. OFF (the default) is the dimmed mirrored art as before; DARKENED ART (the art carried out,
  darker, dithering to dark at the screen's edges), PIXEL PATTERN (navy diagonal stripes), PIXEL MOSAIC
  and BLUE MOSAIC (the art as big square blocks). The art in the middle and the buttons are untouched.
- **MENUS: ORIGINAL / NEW** moved from GAME to the new MENUS tab (GAME holds only what changes how the game
  plays). See [docs/GAME-CHANGES.md](docs/GAME-CHANGES.md), "Menu backgrounds".

### Launcher: KEYBOARD, CONTROLLER and TOUCH tabs

- **KEYBOARD** (PC SETTINGS): every action with its keys drawn as key caps from the port's own button
  art. Choose an action, press a key (PRESS A KEY... until you do; Esc cancels); a key used elsewhere
  moves and you're told from where; RESET TO DEFAULTS. It replaces the KEYS & BUTTONS screen.
- **CONTROLLER** (PC SETTINGS and Android OPTIONS): a pixel-art gamepad (grips, shoulders, D-pad, face
  buttons, two sticks) with each button's action labelled beside it, and the actions with their buttons in the port's button art. Choose an action and
  press a button, or choose a button on the picture and then its action; RESET TO DEFAULTS. On Android
  this is new: the controller's buttons could not be changed before.
- **TOUCH** (Android OPTIONS): the touch settings (Show, Style, Opacity, Vibrate) and two touch layouts,
  **DAY** and **WEREHOG**, each with a live preview on a screen of your device's shape (your buttons at
  their real places and sizes, over a still of Chun-Nan drawn from your own game file), EDIT LAYOUT and
  RESET LAYOUT. The game uses the Werehog's layout while he is played and the day one otherwise. Your
  layout so far becomes the DAY layout and the WEREHOG layout starts from it.
- The tab rows still fit every screen (crowded rows use narrower lettering). See
  [docs/KEYS.md](docs/KEYS.md).

### Controls: button prompts

- **BUTTON PROMPTS: YOUR CONTROLS / ORIGINAL** (CONTROLS tab on Android and in the PC's SETTINGS; YOUR
  CONTROLS by default). The game's texts that name the phone's keys (PRESS 5 on the title and story pages,
  the HELP pages, the loading tips, the soft-key labels in the corners, the stage dialogue's "5 >>" and the
  numbers on the stages' arrow signs) show what you actually press: keyboard keys on the PC, controller
  buttons, or the touch buttons. They follow the last thing you used (keyboard, controller or touch) and
  your own bindings, at once. ORIGINAL keeps the game's own texts. The pictures are the port's own pixel art.
  See [docs/KEYS.md](docs/KEYS.md), "Button prompts".
- **BUTTON STYLE: AUTO / XBOX / PLAYSTATION** next to it: controller prompts in A B X Y or CROSS CIRCLE SQUARE
  TRIANGLE style; AUTO picks from the controller you use.
- **Touch buttons with pictures**: with YOUR CONTROLS the touch buttons show pictures instead of 2, 5, 1, 3
  (both styles; the Werehog's buttons have his own, his 5 shows his attack). ORIGINAL keeps the numbers.
- **Controller: X and Y jump** (Android and PC), like B; before they were the diagonal jumps 1 and 3, which
  can still be bound. A button map you changed yourself is kept; a map still on the old defaults moves to
  the new ones. The keyboard's digit row and numpad stay the phone's keypad.

### Code

- **Named array slots**: the game's code uses the decomp's new names for the numbered slots of its state
  arrays (`params[Player.P_AIR_LEFT]` instead of `params[20]`, `bbox[BOX_RIGHT]`, `record[REC_KIND]`), and
  its corrected comments; the port's own code uses them too. Nothing plays differently: the compiled game is
  the same instruction for instruction. A new test (`SlotLintTest`, the decomp's slot-lint) keeps new code
  from adding numbered slots. See [docs/GAME-CHANGES.md](docs/GAME-CHANGES.md), "Array slot names".

## 0.3.0

### Launcher: the EDITOR drawer and DISCORD

- **▲ EDITOR** on the main menu (phone and PC, once your game file is installed): a tab in the middle of the
  bottom bar slides up the STAGE EDITOR drawer with the Java port's card and OPEN EDITOR. Tap or click it,
  swipe up, Y on a controller or E on a keyboard; BACK closes it. It replaces EXTRAS > STAGES > EDITOR:
  ON / OFF and its STAGE EDITOR button. The editor opens only from the launcher, never from the game; the
  game's stages are presets in it and your edits are always saved as your own files. See
  [docs/EDITOR.md](docs/EDITOR.md).
- **DISCORD**: a button with our own chat-bubble icon on the main menu (phone: by READY TO PLAY; PC: under
  NEWS) and on REPORT BUG ("OR ASK ON OUR DISCORD"). It asks before opening the project's server in your
  browser, and shows the address if there is no browser. See [docs/EXTRAS.md](docs/EXTRAS.md).

### Stage editor

Opened from the launcher's EDITOR drawer (above). See [docs/EDITOR.md](docs/EDITOR.md). This round's polish,
on the PC, the phone and the Retroid Pocket Duo:

- **Limits meter**: the Java game's tables (parts, path points, paths, camera and level regions) counted live
  while you edit, yellow near a limit and red past it. A 240x320 stage shows the counts only.
- **Test-play trail**: back from a test-play, a line shows where Sonic went and an X where he died (on the
  stage and the map); the flow strip follows it. CLEAR THE TRAIL removes it. The game writes it only during a
  test-play; Classic play is unchanged.
- **Back where you were**, with PLAY AGAIN from the same place (PC: Enter; phone: hold PLAY).
- **Starter stages** in NEW: BLANK RUNWAY and SHORT COURSE, built from your own game file.
- **Tips** in CHECK (advice, never errors), a **history list** to go back several steps at once, **pinned
  parts** first in the parts list, **tile groups** (SOLID, SLOPES, DEADLY, DECOR) with the corner marks'
  legend, our own **pixel tool icons**, a **flow strip** under the map, and a short **tour with TOCK**.
- **PC**: a placed part's options on right-click (Shift+right-click still deletes), arrow-key nudge,
  `++16` / `--8` / `*2` / `/2` in the PARAM table, copy and paste params, handles on the last line drawn,
  ROUND THIS CORNER, a ghost before placing, the stage summary when nothing is selected, pixel text everywhere.
- **Phone**: the hint slides away, a wider map row, two- and three-finger taps for undo and redo, holds for
  the history, PLAY AGAIN and pins, VIEW > TICKS, part options with COPY and SAME KIND, line handles and ROUND.
- **Duo**: the bottom panel gets group chips and FIND, hold to pin, the limits meter, tile chips with the
  legend, and the trail on its map; the top tray folds down to its tabs while the panel is up.
- **Launcher (PC)**: the F11 hint shortens so it never covers the key hints in a narrow window.

- **PC version (Windows):** a portable zip, `UnleashedJava-PC-Windows-x64-<number>.zip`, with its
  own Java runtime inside: unzip it anywhere and run `UnleashedJava.exe` (nothing to install). Like
  the Android app it needs your own game file. It has the same launcher, in a desktop style (side
  menu, settings in tabs), keyboard and mouse first, controller support, key rebinding, a resizable
  window with windowed, borderless and fullscreen modes, V-Sync, F12 screenshots, and save backups.
  The download is not code-signed, so Windows SmartScreen asks the first time (**More info**, then
  **Run anyway**). macOS and Linux are still to come. See [docs/PC.md](docs/PC.md).
- **PC: fullscreen fills the screen.** The game picture now fills the screen's height (and, with
  WIDESCREEN, its width) in fullscreen and in a maximized window, still with sharp pixels
  (SETTINGS > DISPLAY > PIXELS: FILL, the new default; WHOLE is still there and kept if you chose
  it). The launcher fills its window too: no dark bands above and below. WIDESCREEN takes the shape
  of the monitor the game opens on, and the game opens on the launcher's monitor.
- **One launcher for Android and PC:** the launcher's screens are now shared by both, so EXTRAS,
  REPORT BUG and UPDATES work the same on each.
- **MENUS: ORIGINAL / NEW** (Android: OPTIONS > GAME; PC: SETTINGS, GAME): with NEW, the
  game's own OPTIONS page holds the port's settings (sound, music and effects volume, HUD, VERSION,
  SCREEN, gameplay style, touch layout, reset game), and the pause menu shows the stage behind a
  panel with its name, time and rings, with QUICK OPTIONS (in Advance gameplay's day stages too).
  ORIGINAL (the default) keeps the original menus. Changes made in the game show in the launcher,
  and the other way round.
- **RING LOSS and DROWN WARNING** (Android: OPTIONS > GAME; PC: SETTINGS, GAME; and the game's own
  OPTIONS with MENUS: NEW), both off by default. RING LOSS: ONE RING is the 176x220 game's own (a hit
  throws one ring that gives all of them back; checked on the original, it is not an emulator bug);
  SCATTER throws every ring on its own, as the 240x320 game (VERSION: MOBILE always does). DROWN
  WARNING: ON counts 5 to 0 above Sonic in the last 12 seconds of air under water, in Classic and
  Advance gameplay.
- **ART is now VERSION: CLASSIC / MOBILE** (CLASSIC: the 176x220 v1.2.9 look, the default; MOBILE:
  the 240x320 v1.2.5 look from your own 240x320 file). Your choice carries over. Android: OPTIONS >
  VERSION (VERSION, HUD, and the 240x320 STAGES under them). PC: SETTINGS has a VERSION tab (VERSION, HUD,
  240x320 STAGES).
- **MUSIC SOUND: PHONE / PC** (Android: OPTIONS > SOUND; PC: SETTINGS > SOUND): the game's music is
  MIDI, and each platform plays it with its own synthesizer, so it sounded different on Android and
  on PC. PHONE (the default) is Android's synthesizer, Sonivox EAS, the closest to the phones of 2009;
  PC is Java's, Gervill. Android plays PC with Gervill from OpenJDK built into the app; the PC plays
  PHONE with Sonivox EAS's own instruments, made into a SoundFont. Both are in the launcher (its
  music and the game's); the game takes a change the next time it starts. See docs/EXTRAS.md.
- **OPTIONS and EXTRAS in tabs (Android)**, one roomy page each instead of one crowded panel:
  OPTIONS has DISPLAY, SOUND, CONTROLS, GAME and VERSION (the PC's SETTINGS tabs, in the same order);
  EXTRAS has STAGES, PLAY and SOUND TEST. Tap a tab, or move along the tab row, or press L1 / R1 on a
  controller (PC: Page Up / Page Down, LB / RB). All sound settings are together on SOUND (music
  volume, LAUNCHER MUSIC, MENU MUSIC, the extra sound effects and their volume; on the PC too, where
  WINDOW NOT ACTIVE moved to GAME). GAMEPLAY (Classic / Advance) is a row on GAME instead of OPTIONS'
  left soft key. Every setting keeps its saved value.
- **Mazuri act 1 and Chun-Nan act 3** (OPTIONS > VERSION, 240x320 STAGES; PC: SETTINGS > VERSION; off by default): the
  two day stages only the 240x320 build (v1.2.5) has, played from **your own** 240x320 game file
  with this game's code and that build's rules (physics, enemies, items, camera). Mazuri is the
  stage selection's fourth zone and comes after Spagonia act 2 in the story; Chun-Nan act 3 is
  zone 1's third act, after Chun-Nan act 2. Both need the 240x320 file and VERSION: MOBILE;
  without the file the rows are greyed out. On these stages Sonic shows that build's speed effect
  (after-images) when running fast. On Android and PC. See [docs/STAGES125.md](docs/STAGES125.md).
- **Swings in Advance gameplay:** the flower swings of Apotos act 2 and Spagonia act 1 no longer
  have a blue hoop hanging at the end of the chain (it is another object of the game, and looked
  like an enemy on every swing), and Sonic now hangs from the chain itself instead of below it. The
  chain is drawn as the original draws it. Classic gameplay was not affected.

## 0.2.5

- **Widescreen boss fights:** the arena's edges now show as walls. Before, the wider picture showed
  open ground past them (in the Apotos boss up to the lion pillar, in the final boss along the road),
  but Sonic stopped at an invisible wall there. The walls are built from the level's own tiles (its
  ground, with the lion pillar or the tower on it); only widescreen draws them, and the fights
  themselves are unchanged.

## 0.2.4

- **REPORT BUG** (main menu and setup screen): shows a report of the app version, device and
  settings first; then copy it, or open a GitHub issue draft with it filled in. Nothing is sent
  on its own, and it never includes game files, saves or file paths. See
  [docs/BUG-REPORT.md](docs/BUG-REPORT.md).
- **UPDATES** (OPTIONS and the setup screen): checks the latest public release, shows its
  changes, downloads and verifies the APK, and installs it only when you choose. The start-up
  check can be turned off. See [docs/UPDATES.md](docs/UPDATES.md).
- **A note about AI** on first launch, and again from CREDITS (AI INFO).
- CONTROLS lists the touch buttons by their numbers (2, 5, and 1 / 3 for the Werehog).

## 0.2.3

- **HUD = MOBILE in Advance gameplay:** the day stages on the Advance engine now show the 240x320
  HUD as well (they kept the original bars before), with the stage filling the strips behind it.

## 0.2.2

- **Touch controls:** the buttons now show the keypad numbers the game's own help names: 2 (jump)
  and 5 (boost, homing attack, Werehog attack). In Werehog stages two more buttons, 1 and 3, appear
  above them for his jumps to the left and right; they hide again outside his stages (they can be
  moved in the layout editor like the others).
- **OK** is bigger and sits low on the right, by your thumb (it was small in the top left corner).
  A layout saved before this keeps everything else and takes the new OK place.

## 0.2.1

- **MOBILE HUD:** the stage now also fills the strips above and below the game view, so the
  240x320 HUD floats over the picture as on that build (drawing only: camera and gameplay unchanged).
- **MOBILE JAVA boost aura:** drawn round Sonic again in Classic gameplay (it sat above him).
- The MOBILE HUD's timer reads as on the 240x320 build (minutes : seconds . hundredths).

## 0.2.0

- **ART: JAVA CLASSIC / MOBILE JAVA** (OPTIONS > ART). Draw the game with the art of your own
  240x320 game file (Sonic Unleashed v1.2.5): Sonic and the Werehog, the boost aura, enemies,
  objects, bosses, the painted backgrounds, the title and the menus. Only the pictures change: the
  game, its levels, timing and hitboxes stay version 1.2.9. Add the 240x320 file from the main
  menu (ADD MY 240x320 JAR); without it the option is greyed out. The art is drawn at its own pixel
  size, never smoothed. Details: [docs/ART.md](docs/ART.md).
- **HUD: CLASSIC / MOBILE** (OPTIONS > ART column > HUD): the 240x320 build's own HUD (lives and
  TIME at the top left, SPEED / RINGS and the meters at the bottom left, its boss HUD) or the
  original bars, with either art. Follows ART until you choose; needs the 240x320 file too. The
  numbers are the game's own, the same as on the original bars.
- **Level fix, Chun-Nan act 1:** under the vine that ends on the bridge to the dragon loop there is
  a floor the original never draws; landing on it led under the ramp into a dead end. It now leads
  up onto the bridge and the ramp (Classic and Advance gameplay).
- The stage editor is not part of this release.
- The repository no longer holds a signing key; see app/signing/README.md.

## 0.1

- First build: the game on Android with touch and controller, widescreen, 60/120 fps, the
  launcher, EXTRAS and the experimental Advance gameplay.
