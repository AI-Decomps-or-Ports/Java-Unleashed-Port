# How testing works (QA)

Updates to this port come out quickly. This page explains why that is possible, and how each change
is checked before it reaches a release. In short: most of the checking is automatic and runs on
every change, AI helpers do the building, AI testers play test builds and write reports, the project
owner confirms every report and every fix, and plays every release on real devices before it is
published.

None of this makes the port bug-free. It is still young, and bugs do get through; please
[report them](BUG-REPORT.md). What the checks below do is catch most mistakes early, and make sure a
bug that was fixed once stays fixed.

## Who does what

| Role | Who | What they do |
|---|---|---|
| **Builders** | AI helpers | Build new features and changes, then run the full test suite once the work is done |
| **Testers** | AI helpers (the picky fan and the fan who loves the game) | Play test builds and write bug reports |
| **Bug fixers** | AI helpers | Fix one problem each and send back screenshots and videos as proof |
| **Lead** | Claude | Hands out the work, checks every report, fix and video against the project's rules, sends failing work back, and merges what passes |
| **Project owner** | A person | Confirms every report and fix, decides what gets fixed, plays every test build and release on real devices, and approves everything that goes public |

## Why releases can come out fast

- **The game's own code is already checked.** The port runs the code of the
  [decompilation](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp), which is compared
  with the original game method by method. Most port work happens around that code (the launcher,
  controls, widescreen, options), not inside it.
- **Checks are automatic.** Hundreds of tests run on their own, so a change doesn't wait for a
  full manual play-through before problems show up.
- **Work happens in parallel.** Several AI helpers can work on separate fixes at once, each in its
  own copy of the code, and their work is merged only after it is checked.
- **Testing runs in parallel too.** AI testers play test builds while fixes are being made, and every
  report and fix is confirmed by the project owner (see below).
- **Players' devices are part of the loop.** Bug reports from players feed straight into the next
  fix, usually together with a test for that bug.

## 1. The decompilation's checks

These run on every push to the decompilation (see its README, "How correctness is checked"):

- **Matching:** every rebuilt method is compared with the original game's instructions and exception
  handlers. 447 of 451 methods match. The 4 that don't, and the 15 that match only with a labelled
  matching aid, are all listed in the decompilation's `docs/NONMATCHING.md`.
- **Smoke test:** the rebuilt game is started in a Java phone emulator and must show the same
  screen as the original.
- **Readability checks:** the numbered slots in the game's state arrays have names; a check fails
  the build on a new unnamed slot, and a hash check proves a rename left every method's compiled
  code unchanged.

The game file used for these checks is kept private and is never stored in either repository.

## 2. The port's automatic tests

The port has more than 600 automatic tests across its parts (the phone API layer, the game code,
Advance mode, the stage editor, the launcher, the PC version and the Android app). The Android tests
run on every push; the Windows build runs its tests before it packages the app.

Some of them deserve a mention:

- **Classic regression tests.** The game is run with a fixed clock and fixed inputs, and the result
  is compared with saved fingerprints. If a change alters how the original game plays, even
  slightly, these tests fail. They need the game file, so they run locally before every release.
- **Run tests for the port's additions:** the 240x320 stages, the stage editor's test-play and its
  trail, the drown warning, ring loss and timed protection. Each starts a real game, sets up the
  situation and checks the outcome.
- **Slot check:** the same check as the decompilation's, so the port's game code keeps the
  decompilation's names.
- **Launcher and touch-control tests,** which check the menus, settings and button layouts.
- **Release safety:** the Windows build refuses to package anything that looks like game data, and
  every release is signed with the project's release key and comes with a checksum file.

Every change the port makes to the game's code is listed in [GAME-CHANGES.md](GAME-CHANGES.md), and
new options that change gameplay are off by default, so the original game is what you get unless
you choose otherwise.

## 3. How AI helpers work

AI helpers write most of the code (see the README's AI disclosure). They follow a fixed routine:

- **Build first, test once the work is done.** A helper finishes the change, then runs the full
  test suite.
- **Proof, not promises.** Each helper reports what it changed, the test results and, for anything
  visible, stills or short clips from the test runner.
- **A second check.** Every report is checked against the project's rules before it is accepted:
  the tests are re-run, the stills and clips are looked at, and work that fails is sent back
  instead of being passed on.
- **Behaviour from the real game.** When it isn't clear how the original game behaves (for
  example, how many rings a hit drops), it is checked against the original game file, not guessed.
  Those checks run privately and nothing from them is committed.
- **No game data anywhere.** No game file, graphics, sounds or recordings go into the repositories,
  the releases or the automatic builds.

## 4. Tester helpers

Besides the helpers that build things, AI tester helpers play test builds and write reports, the
way a group of players would. Two kinds are used on purpose, because they notice different things:

- **The picky fan:** a Sonic fan who is very particular and points out everything: a sprite a pixel
  off, a sound that starts late, a menu that differs from the original, a word out of place.
- **The fan who loves the game:** a Sonic fan who plays it as a fan would, enjoys it, and writes
  clear, well-organized bug reports about what actually gets in the way of playing.

Their reports go through the project owner first:

- **Every report is read and confirmed** by the owner before anything is fixed.
- **Things the owner has already approved are not changed** (for example, something that looks odd
  but is how the original game works, or a choice made on purpose). Testers still report them
  anyway, just in case something has changed, so nothing is skipped by assumption.
- **A fix plan is shown before fixing starts,** and the owner decides what gets fixed and in what
  order.

## 5. The fix-and-confirm loop

1. **Fixes are split up.** Separate helpers fix separate problems, each in its own copy of the code.
2. **Each fix comes back with proof:** screenshots and short videos from the test runner, made
   following the project's rules (for example, no blurred art, the original look unless an option
   changes it, and no game data in anything shared).
3. **The proof is checked** against those rules before it is shown to the owner; work that doesn't
   meet them is sent back.
4. **The owner confirms** each fix from the screenshots and videos.
5. **The fixes are merged,** the full test suite runs again, and a test build is made.
6. **The owner plays the test build as a player would,** on Android and on PC, with touch and with a
   controller, to make sure everything looks and feels right.
7. **Anything still wrong goes back to step 1.** Only when the owner is happy is it released.

Some examples of what this loop has caught: the background not following the camera on some
stages, parts of the picture cut off at the top and bottom in PC full screen, a swing showing the
wrong sprite, and the controller's Back button closing the wrong screen. When a still looked wrong
but wasn't a game bug (once, a test setup had placed Sonic inside the floor), the cause was found
and the test setup fixed instead of the game.

## 6. Testing on real devices

Before a release is published, the project owner installs it and plays it on real devices. The
devices tested so far are listed in the README under
[Verified and works](../README.md#verified-and-works), including Android phones, the Retroid Pocket
Duo (both screens) and the ROG Xbox Ally X for the PC version. Touch, controllers and the second
screen are tested by hand, because automatic tests can't judge how a game feels.

## 7. Approval and release

Nothing reaches the public repositories or the Releases page without the project owner's approval.
Larger fixes are shown to the owner before they are made, and every release is a deliberate step,
not an automatic one.

## 8. After a release

- Players report bugs with the launcher's **REPORT BUG** button ([BUG-REPORT.md](BUG-REPORT.md)) or
  on the project's Discord.
- Player reports go through the same loop as the tester helpers' reports: confirmed by the owner,
  fixed with proof, checked, then played again before the next release.
- A confirmed bug gets a fix and, where possible, a test that reproduces it, so it can't quietly
  come back.
- When it's unclear whether something is a bug or how the original game behaved, the original is
  checked first, and the answer is written down. For example, when testing raised whether a hit
  should scatter all rings, the original was checked (it drops one ring), so the original stays
  the default and scattering became an option.
