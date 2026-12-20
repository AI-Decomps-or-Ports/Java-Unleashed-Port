# Advance mode

**Goal:** the day stages of Gameloft's Sonic Unleashed (2009, J2ME), rebuilt on a Sonic Advance–style
engine. That means momentum physics, real slopes and loops, rolling, spin dash and Advance-style
boost, all using the original game's graphics and stage layouts. The player can switch between
**Advance** (the default) and **Classic** (the verified original code, unchanged) in the launcher.

The design spec (docs/superpowers/specs/2026-12-19-sonic-unleashed-java-design.md, section 3) says:
"Physics tuned toward the Sonic Advance / Rush feel, with a toggle for Gameloft's original feel.
The SA2 decomp (SAT-R/sa2) is a behavior reference only."

## Rules (all helpers)
- **No game data in git, APKs or CI artifacts.** Stages are converted at run time from the player's
  own unpacked files (`files/game` on Android, or `--jar` on desktop). Screenshots and stage dumps go
  to /tmp only.
- Hand-written collision fixes (for example "tile shape 37 is a 45° slope") are our own metadata and
  may live in code. Never copy tile pixels or level bytes into source.
- **Clean room for SA2:** read the SAT-R/sa2 decomp and the Sonic Physics Guide
  (info.sonicretro.org) only to learn behavior and numbers. Write the code yourself. Copy no code from
  SAT-R/sa2, because it has no license that allows copying.
- Day stages only (Sonic). Night (Werehog) stages and bosses keep running on the Classic engine.
- The `game` module (the verified decomp) is never changed for Advance mode, except for hook points
  listed in docs/GAME-CHANGES.md.
- Commits end with `AI-assisted: Claude`.

## Layout
`advance/` is a pure Java module that depends on `:game` (and through it `:shim`):
- `unleashed.advance.stage`: StageLoader turns an original level into a `Stage`. A `Stage` has a
  `CollisionMap` (per-pixel, 2 layers), a list of `StageObject`s and a tile renderer.
- `unleashed.advance.physics`: the player engine (sensors, ground/air/roll states, moves). It depends
  only on `CollisionMap` and `Buttons`, and is unit-tested on synthetic maps.
- `unleashed.advance.game`: the stage runner (objects, camera, HUD, rendering, results). It joins
  the two packages above and hands control back to the original game's menus and story.

## Feel targets (Advance 2 / Rush)
Acceleration, top speed, friction, slope gravity, jump arc and variable jump height, rolling,
spin dash, the Advance 2 boost mode at top speed, and Unleashed's own ring-energy boost and homing
attack. All of these are tunable constants in one class (`physics.Tuning`). The owner signs off by
play-testing on a device.

## Optional sprite pack (for the runner helper)
The original game has no rolling, spin-dash charge, skid or look-up frames for Sonic, so the
runner draws those moves with the nearest original frames. The owner found a fan sprite set:
"JAVA UNLEASHED SONIC IN S3A.I.R." (GameBanana mod 666301, by MC SONIC; sprites by Ichika Modding,
extra sprites by SuperPuckMan64). It extends Java Unleashed Sonic with full Sonic 3 A.I.R.-style
animations. Its license is CC BY-NC-ND 4.0, and "using parts in another mod" needs the author's
permission. So:
- never commit it, never bundle it in the APK;
- support it only as an optional pack that the player adds themselves (like the game jar), loaded at
  run time, with a clean fallback to the original frames;
- credit the authors in the launcher credits whenever it is loaded.
The owner will ask the authors for permission. Until then this stays a design note.
