# Extras

Optional additions to the game, chosen from what players say they want from Sonic Unleashed and from
fan ports of other Java/mobile Sonic games. They live on the launcher's **EXTRAS** screen (main menu:
PLAY, OPTIONS, EXTRAS, CONTROLS, CREDITS), in the tabs STAGES (NIGHT STAGES, ALL STAGES), PLAY (BOOST
AURA, QUICK RESTART, BEST TIME, GHOST RUN) and SOUND TEST; the extras' sound settings are with the
other sound settings, on OPTIONS > SOUND (PC: SETTINGS > SOUND). **Every extra is off by default**, and with all of them off
the game plays exactly as without them. The game's hooks are listed in `docs/GAME-CHANGES.md` ("Extras").

## Why these

- **Pocket Gamer's review** of this Java game praises the speed, the Time Attack mode with its
  fastest-time leaderboard, and the secret areas and alternate routes. It criticizes the Werehog
  stages: lumbering, mashing 5 for combos, and arenas that lock the screen until a number of spawning
  enemies are beaten; the reviewer felt the Werehog sections weren't needed.
- Across Sonic Unleashed in general, the most common fan wish is to play the day stages without the
  Werehog.
- Players expect **sound effects** and a **boost sprite**. The original has
  only music and jingles (10 MIDI files) and draws a lightning streak while boosting. Its code still
  has empty sound calls (`playGameSound(1, -1, false)`) at the jump, the spring, hits and deaths,
  probably where another version played effects.
- Fan ports of similar games (for example "Sonic Jump Anniversary") add a soundtrack/sound test menu,
  more settings and modern Android support.

So: skip the night stages, make every stage reachable, add sounds and a better boost look, and build
on Time Attack (best time, ghost).

## The extras

The screen is the shared launcher's (`unleashed.launcher.Launcher.screenExtras`), the same on Android and
PC; the keys are in `unleashed.launcher.PrefKeys`. Android: SharedPreferences file `extras`
(`unleashed.android.ExtrasSettings`), handed to the game in `unleashed.port.Extras` by `AndroidHost`
before the game starts (the game screen is its own process and reads the file when it opens, so the
launcher writes with `commit()`). PC: the settings files, handed over by `unleashed.pc.PcGame` (docs/PC.md).
Desktop runner: the system property `unleashed.extras`
(`skipNight,unlockAll,sfx,aura,quickRestart,bestTime,ghost,logSfx,stages125,chunnan3`) or the script
command `<t> extras <names>`.

| Extra (tab, row) | Key, default | `Extras` field |
| --- | --- | --- |
| STAGES: NIGHT STAGES: PLAY / SKIP | `skip_night` false | `skipNightStages` |
| STAGES: ALL STAGES: OFF / OPEN | `unlock_all` false | `unlockAllStages` |
| SOUND EFFECTS (EXTRA): OFF / ON (on OPTIONS > SOUND) | `sfx` false | `soundEffects` |
| EFFECTS VOLUME (on OPTIONS > SOUND) | `sfx_volume` 70 (0-100, steps of 10) | (SfxPlayer) |
| MUSIC VOLUME (on OPTIONS > SOUND) | `music_volume` 100 | `musicVolume` |
| MUSIC SOUND: PHONE / PC (on OPTIONS > SOUND) | `music_sound` "phone" ("phone" / "pc") | (the platform's sound player) |
| MENU MUSIC (on OPTIONS > SOUND) | `launcher_track` 0 (0, 7, 6, 5, 8, 4, 9) | (launcher) |
| LAUNCHER SOUND: MUSIC + SOUNDS / SOUNDS ONLY / MUSIC ONLY / OFF (on OPTIONS > SOUND; up to 0.3.0 LAUNCHER MUSIC: ON / OFF) | file `launcher`, `music` true, `ui_sounds` (as `music` until it is set) | (launcher) |
| PLAY: BOOST AURA | `aura` false | `boostAura` |
| PLAY: QUICK RESTART | `quick_restart` false | `quickRestart` |
| PLAY: BEST TIME | `best_time` false | `bestTimeBanner` |
| PLAY: GHOST RUN | `ghost` false | `ghostRun` |
| SOUND TEST (the third tab; it stops the launcher's music, which comes back when you leave it) | | |
| MAZURI: OFF / ON (on OPTIONS > VERSION, 240x320 STAGES; greyed out without the 240x320 jar) | `stages125` false | `stages125` |
| CHUN-NAN 3: OFF / ON (on OPTIONS > VERSION, 240x320 STAGES; greyed out without the 240x320 jar) | `chunnan3` false | `chunnan3` |

### Night stages: skip

Story mode jumps over the two Werehog stages (Chun-Nan act 2 and Spagonia act 2, `stageTypeFlags` bit
256). When a night stage's intro is about to open, the stage counts as cleared: its emerald is given
(stage 1's emerald also opens Time Attack), the next stage is unlocked, and the next day stage's intro
opens instead. This covers every way into a stage: New Game, the route after the results or the
emerald screen, and Continue. In the stage lists (Continue and Time Attack) the Werehog stages are
greyed out with the game's own disabled look and the cursor skips them.

**Save compatibility:** the save only ever holds what clearing the night stage would have written
(`levelIndex`, `highestUnlockedLevel`, emerald bits), so with the option off again the save is an
ordinary one in which the night stages were cleared; they can be replayed from Continue.

Order with the option on (unit-tested): 0 Chun-Nan 1, 2 Apotos 1, 3 Apotos 2, 4 Apotos boss,
5 Spagonia 1, 7 Spagonia boss.

### All stages

The effect of debug code 77# (every stage and emerald), without writing it into the save: the menus
read the last stage and all emeralds instead of the real progress, so Continue lists every stage and
Time Attack is open with every stage. Playing a stage past the real progress doesn't record it.
Switching the option off gives the real progress back. On a profile that never started a game, Continue
appears at once (pointing at the first stage, as New Game would).

### Sound effects

The port's own chip-style effects, synthesized when the game screen opens (`unleashed.port.ChipSfx`:
square, triangle and noise oscillators with pitch sweeps, vibrato and fades, 22,050 Hz 16-bit mono). No
audio file from any game. They are written as small WAVs to the cache and played with `SoundPool`
(`SfxPlayer`), at 80% of the effects volume so they sit under the music. Silent when the player answered
no to the game's "do you want sound?".

| Effect | When (ExtrasHooks.detectEvents, after each update) |
| --- | --- |
| jump | the player becomes airborne with the jump-held bit (a jump, not a fall) |
| ring | the ring count goes up |
| ring loss | hurt while holding rings (the rings scatter) |
| hurt | hurt with no rings (shield used) |
| death | the death state starts |
| boost | the boost starts (the same test as the original's lightning streak) |
| spring | a launcher fires (spring, dash panel...): hook next to the original's empty sound call |
| homing | a homing attack starts |
| homing hit | a homing attack ends in a bounce up |
| enemy | the stage's enemy counter goes up |
| item | the stage's item counter goes up (item boxes, shield, 1-up...) |
| spin dash | the spin dash charge is released |

### Music sound: PHONE / PC

The game's music is MIDI (its sound pack holds MIDI files), and each platform plays MIDI with its own
synthesizer, so the same music sounded different on Android and on the PC. MUSIC SOUND picks the
synthesizer, on both:

| | PHONE (the default) | PC |
| --- | --- | --- |
| What it is | Sonivox EAS, Android's MIDI synthesizer (and many phones' of 2009): 22 kHz wavetable | Gervill, Java's software synthesizer, with its generated instruments |
| Android | `MediaPlayer` (the system's Sonivox), as before | Gervill from OpenJDK, in the app (`gervill/`, `unleashed.android.pcsound`): one synthesizer for every sound, played with `AudioTrack`; its instruments are generated the first time (a few seconds) and kept in the app's cache |
| PC | Gervill run as Android's synthesizer runs (22050 Hz, linear interpolation, no reverb or chorus) with Sonivox EAS's own instruments, converted to a SoundFont (`third_party/sonivox-eas`, made by `tools/eas-soundfont/Eas2Sf2.java`) | Gervill with its own instruments at 44100 Hz, as before |

Both follow MUSIC VOLUME and the game's own volume the same way (channel volume), and the launcher's
music and SOUND TEST play with the chosen sound at once. The game reads the setting when it starts,
so a change made in the launcher applies to the next game; it is not in the game's own OPTIONS (the
synthesizer can't change while the music plays without restarting it).

How close they are (measured on 10 s of the Chun-Nan music, docs only, no audio in the repository):
the PC's PHONE against Sonivox itself (AOSP's synthesizer built for 22050 Hz, as Android builds it)
plays at the same loudness (within 0.1 dB), with the same balance from the bass up to 8 kHz, nothing
above 11 kHz (as on the phone), and its notes within about 10 ms of Sonivox's; it lacks some of the
fizz Sonivox adds between 8 and 11 kHz to its brightest leads (single-cycle waves through its filter
at the top of its range). Android's PC is the PC's own code; Gervill
makes its instruments with random phases, so every computer's (and phone's) copy differs a little
(about 1 to 2 dB in loudness between two generated copies).

Licences: Gervill is GNU GPL version 2 with the Classpath exception (`gervill/LICENSE`), which allows
it in the MIT-licensed app as a library; its source, as changed, is `gervill/`. The Sonivox EAS
instruments are Apache License 2.0 (`third_party/sonivox-eas/NOTICE`, `LICENSE-2.0.txt`), shipped in
the PC jar with the NOTICE and listed in the PC download's THIRD-PARTY.txt. Both are credited on
CREDITS (MUSIC SOUND).

### Music volume and the sound test

MUSIC VOLUME scales the game's music on top of the game's own volume (`MidiSoundPlayer`) and the
launcher music. SOUND TEST plays the game's 10 sounds from the player's own game file with the
launcher's MIDI playback (`LauncherMusic`); MENU MUSIC picks which one plays in the launcher.

| # | Name | What plays it in the game code |
| --- | --- | --- |
| 01 | TITLE | title screen and menus (`SOUND_TITLE_MUSIC`) |
| 02 | MENU OK | menu confirmation (`SOUND_MENU_CONFIRM`) |
| 03 | LEVEL CLEAR | stage results (`SOUND_LEVEL_CLEAR`) |
| 04 | LEVEL FAILED | stage failed (`SOUND_LEVEL_FAILED`) |
| 05 | BOSS | Apotos boss (`MUSIC_BOSS_TILESET1`), and big enemies (Actor, patrolling enemy with `params[ENEMY_BIG]`) |
| 06 | SPAGONIA | Spagonia act 1 (`MUSIC_TILESET2`) |
| 07 | APOTOS | Apotos acts 1 and 2 (`MUSIC_TILESET1`) |
| 08 | CHUN-NAN | Chun-Nan act 1 (`MUSIC_TILESET0`) |
| 09 | NIGHT STAGES | the Werehog stages (`MUSIC_WEREHOG`) |
| 10 | FINAL BOSS | Spagonia boss, the last stage (`MUSIC_BOSS_TILESET2`) |

Zone names are the stage selection's (zone 1 Chun-Nan, 2 Apotos, 3 Spagonia).

### Boost aura

While the original draws its lightning streak (boosting), Sonic gets a light blue glow around him and
three blue after-images where he was 45, 90 and 135 ms before (fading out). Drawn behind him from his
current sprite frame: the frame is drawn into a scratch image over two key colors to get its shape,
then tinted and made translucent; each frame is made once and cached. The positions are the ones the
frame is drawn with, so at 60/120 fps they are interpolated like everything else. No new art.

### Quick restart

Pause, Restart: the stage restarts at once instead of asking "try again?" (the same restart as
answering yes).

### Time Attack: best time and ghost run

BEST TIME shows the stage's best time (the game's own records) for the first 4 seconds of a Time
Attack run. GHOST RUN records Sonic's position and frame at every update of a Time Attack run (keyed by
the level timer); when a run finishes faster than the stage's ghost (or there is none yet), it becomes
the ghost, kept in the record store `xghost<stage>` (the game's own save `sn` is untouched). The next
run shows the ghost as a pale, see-through Sonic with a thin dark edge, interpolated at 60/120 fps.

### In Advance stages

The day stages on the Advance engine have both too (`AdvanceStage.setTimeAttack`, `AdvanceGhost`): the
banner reads the same records (the game passes them through `Gameplay.timeAttackBestMs`), drawn the same way;
the ghost keeps its own record store `xaghost<stage>` (Advance positions and frames differ from Classic ones),
one entry per update of the stage clock (so a respawn rewinds it), saved when a run reaches the goal faster than
the stored one (or there is none), and drawn as the same pale silhouette with a dark edge. Unit-tested
(`AdvanceStageTest.timeAttackGhostIsKeptAndRaced`); not yet seen on a phone.

### 240x320 stages (MAZURI, CHUN-NAN 3)

Since 0.3.0's VERSION setting these two rows are not on the EXTRAS screen any more: they are the
**240x320 STAGES** rows under VERSION and HUD (Android: OPTIONS > VERSION; PC: SETTINGS > VERSION), where a
later 240x320 BOSS switch can join them (both pages have room for it). Their keys and values are unchanged.

`stages125`: stages of the player's own 240x320 jar that this game doesn't have, played with this game's
code (first: Mazuri act 1, the stage selection's ZONE4 and in story mode after Spagonia act 2). Only with
MOBILE art and that jar: the row is greyed out ("NO JAR") without the jar, like VERSION, and pressing it
then opens the jar picker. `chunnan3` is its own switch for the 240x320 build's Chun-Nan act 3 (ZONE1's
third act, and in story mode after Chun-Nan act 2), with the same needs. Details, what is converted and
what is still missing: `docs/STAGES125.md`.

### Not here: the stage editor

The stage editor used to be an EXTRAS > STAGES row (EDITOR: OFF / ON, then a STAGE EDITOR button). It is now
the main menu's **▲ EDITOR** drawer, shown whenever the game file is installed (docs/EDITOR.md); the old
`stageEditor` key is no longer read.

## Community: Discord

The project's Discord server, `unleashed.launcher.Links.DISCORD` (https://discord.gg/H9gEXphVtw, a
permanent invite; the website and README use the same address). Only in the launcher, never in the game:
- **Main menu**: a small **DISCORD** button with our own chat-bubble icon (a blurple "typing" bubble with three white dots, the website's icon,
  whole pixels; not Discord's logo). Phone: at the top right of the READY TO PLAY panel (under its heading
  where that row is short; on its own where the panel doesn't fit). PC: at the foot of the NEWS panel, with
  JOIN THE COMMUNITY beside it.
- **REPORT BUG**: "OR ASK ON OUR DISCORD" and the same button at the heading row's right (OR ASK US, or the
  button alone, where the row is short). The selection still starts on PREV.
- Pressing it asks first, in the launcher's style: OPEN DISCORD IN YOUR BROWSER? NO / YES (NO selected; BACK,
  B and Esc answer NO). YES opens the browser (Android `ACTION_VIEW`, PC `Desktop.browse`; the PC opens only
  the project's GitHub pages and exactly this invite). With no browser, the launcher shows the address instead and copies it (the pixel font has capitals only, and the invite is case-sensitive).

Tests: `launcher/src/test/.../CommunityTest` (the question, YES / NO, no browser, REPORT BUG);
`pc/src/test/.../PcTest` (the addresses the PC opens).

## Tests

- Unit tests: `game/src/test` (stage order with night stages skipped; which events make which sound),
  `shim/src/test/.../ChipSfxTest` (every effect is audible, as long as declared, starts and ends quietly,
  repeatable; WAV header), `app/src/test/.../ExtrasSettingsTest` (defaults off, apply, ranges, cycles).
- Launcher shots: `app/src/test/.../ExtrasShotTest` (home with EXTRAS, the EXTRAS screen off and on,
  16:9, the sound test) and `DrawerShotTest` (the main menu's EDITOR drawer and DISCORD) into
  `app/build/launcher-shots/`.
- Desktop runner (screenshots in /tmp, never committed): all stages open with the night rows greyed;
  choosing a night stage with skipping on opened stage 2's intro and the save held level 2, progress 2,
  emerald bit 0; the same save without extras showed Continue and Time Attack with the night stage
  playable; quick restart; boost aura at 60 fps; best time banner; a recorded ghost replayed in the
  next run; sound events (ring, jump, boost, spring, item, enemy, spin dash) logged with `logSfx`.

## Not done / to check on a phone

- The effects' latency and mix on real hardware (SoundPool; only checked to load and play in code).
- Hurt, ring loss, death and homing sounds were checked by unit tests of the detection, not heard in a
  played stage.
- The ghost was tested with a run saved from the test driver (no scripted run finishes a stage).
