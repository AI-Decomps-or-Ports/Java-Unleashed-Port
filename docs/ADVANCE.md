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

## Physics API
Package `unleashed.advance.physics` (pure Java, depends only on `CollisionMap` and `Buttons`).
Sonic Advance 2 numbers come from reading the behaviour of the SAT-R/sa2 decompilation
(`src/game/shared/stage/player.c`, `include/game/shared/parameters/characters.h`); the code is our own.

**Units.** Pixels, y grows downward. Internally Q8 fixed point (256 = 1 px; speeds in Q8 px/frame),
integer math only (the sine table and atan2 use StrictMath), so a run replays the same from the same
inputs. One `update` per frame at 60 Hz. Angles 0..255: 0 floor, 64 right wall (running up it),
128 ceiling, 192 left wall; positive ground speed moves along (cos a, -sin a).

**Position.** `x()`/`y()` is the *feet* point: the centre of the bottom of the body, on the surface.
Standing on flat ground whose top solid row is Y, `y() == Y`. On walls and ceilings "bottom" follows
the angle. `centerX()`/`centerY()` is the body centre, the pivot for drawing a rotated sprite.

```java
Player p = new Player(Tuning.advance());     // or Tuning.rush(); null = advance()
p.spawn(int x, int y);                        // feet position; lands on the first update
p.update(int buttons, CollisionMap map);      // Buttons bits

// getters
int x(), y(), xSub(), ySub();                 // feet, px / Q8
int centerX(), centerY(), centerXSub(), centerYSub();
int velX(), velY();                           // world velocity, Q8/frame (on ground: along the surface)
int groundSpeed();                            // Q8, signed, 0 in the air
int angle();                                  // 0..255, 0 in the air
Player.State state();                         // RUN AIR ROLL SPINDASH CROUCH LOOKUP BOOST HOMING HURT DEAD
Player.AnimHint animHint();                   // IDLE WALK RUN DASH ROLL JUMP SPRING FALL SKID CROUCH LOOKUP SPINDASH BOOST HOMING HURT DEAD
boolean facingLeft(), isOnGround(), isCurled(), isAttacking(), isBoostMode(), isBoosting(),
        isInvulnerable(), isDead();
int layer(), getLayer(), invulnerableFrames(), spinDashCharge(), boostEnergy(), boostEnergyMax();
void getHitbox(int[] out4);                   // left, top, width, height in px (rotated on walls)
int hitLeft(), hitTop(), hitWidth(), hitHeight();
int events(); boolean hasEvent(int bit);      // PlayerEvent bits of the last update (+ hooks since)
int lastHomingTarget(), homingTarget();       // ids from HomingTargets
Tuning tuning();

// hooks
void bounce(int vx, int vy);                  // enemy bounce: keeps the pose (curled stays curled)
void bounce(int vx, int vy, boolean springPose); // springs: springPose = true (uncurl, SPRING anim)
void launch(int vx, int vy);                  // dash panel (on ground, vy == 0: sets ground speed) / boost ring (air, DASH anim)
boolean hurt(boolean fromLeft);               // knockback; false while invulnerable/hurt/dead
void kill();                                  // death hop, falls through everything
void setLayer(int layer);                     // 0 or 1, for LAYER_SWITCH objects
void setHomingTargets(HomingTargets t);
void setRings(int rings);                     // SA2 acceleration / boost-mode tier
void addBoostEnergy(int amount); void setBoostEnergy(int energy); // ring-energy gauge, 0..boostEnergyMax
```
Speeds passed to `bounce`/`launch` are Q8 px/frame (`Tuning.q(10.0)` = 2560). `bounce`/`launch` with
`vy == 0` on the ground set the ground speed (horizontal springs also lock left/right 16 frames).
All of them re-arm the air actions (homing, air dash, air boost).

**HomingTargets** (the game implements it): `int find(int x, int y, boolean facingLeft, int range,
int[] out)` picks the target for an attack started at the player's centre and writes its centre;
returns an id or -1. `boolean position(int id, int[] out)` gives its current centre, or false when
gone. `HomingTargets.inCone(...)` is the standard cone (in front, at most 45 degrees above level,
within range). On `HOMING_HIT` the player has already bounced up (4.5 px/frame) and can home again;
the game only has to destroy or damage `lastHomingTarget()`.

**PlayerEvent bits:** JUMPED, LANDED, ROLL_START, SKID_START, SPINDASH_CHARGE, SPINDASH_RELEASE,
BOOST_START, BOOST_END, BOOST_MODE_START, HOMING_START, HOMING_HIT, AIR_DASH, HURT, DIED, BOUNCED,
LAUNCHED, HIT_WALL, SLIPPED, HIT_CEILING.

**Collision.** Floor sensors A/B at +/- width radius below the centre, a wall ray at the centre (6 px
above the feet on flat ground, so low steps block and steps up to 6 px are walked up), ceiling
sensors when rising, all in four angle modes (the map is rotated in 90 degree steps). The angle
comes from three height probes (centre and +/- 8 px); a reading that isn't a straight line within
4 px (a ledge or step) keeps the previous angle. TOP_ONLY pixels count only in floor mode, landing
from above or walking on them. Movement is split into substeps of at most 4 px. Outside the map is
solid, so the runner must `kill()` the player in bottomless pits itself. Steep ceilings (the upper
quarters of a loop) can be landed on from a jump; flatter ones bump your head.

**Moves.** Run (accel 8/256 up to top speed 6, more with rings), skid/turn (64/256), roll (DOWN
at 0.5 or more), crouch/look up, spin dash (DOWN + JUMP to charge, each press +2.0, release DOWN:
6.0 + 0.375 per level up to 9.0), variable jump (release early: rise capped at 3.0), Advance 2 boost
mode (after holding top speed for counter 8.0 at the acceleration rate, ~4.3 s at 0 rings and ~1 s at 150,
top speed becomes 12; ends below 4.5), Unleashed ring boost (BOOST press: 10 px/frame on the ground,
9 px/frame in the air with 20 frames of floating, drains 5 of 1000 per frame), homing attack (JUMP in
the air with a target, 9 px/frame) or air dash (no target, 6 px/frame), once per airtime.
Slipping: below 1.875 on a slope steeper than 50 degrees, left/right lock for 30 frames; on vertical
walls and ceilings you drop off.

**Debug.** `ShapeMap` builds synthetic maps (rects, ramps, rings, ASCII art). The test helper
`TrailPng` (advance/src/test) renders a map plus a path to `/tmp/<name>.png`;
`gradle -q :advance:test` writes `/tmp/adv-physics-*.png` for every scenario.

**Feel notes for the play-test.** All speeds are SA2's, in GBA pixels (240x160). If the original
Gameloft art is drawn at a different scale, scale speeds, gravity and radii together. Sonic's body is
12x28 px standing and 12x18 curled. The Rush preset is a guess, not sourced.
