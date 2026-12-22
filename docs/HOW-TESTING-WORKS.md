# How testing works (QA)

Updates come out quickly because most checking is automatic, the work is split between AI helpers,
and a person confirms everything and plays every build before it goes public. The port is still
young and bugs can get through, so please [report them](BUG-REPORT.md).

## Who does what

| Role | Who | What they do |
|---|---|---|
| **Builders** | AI helpers | Build features and changes, then run the full test suite once the work is done |
| **Testers** | AI helpers | Play test builds and write bug reports (see below) |
| **Bug fixers** | AI helpers | Fix one problem each and send back screenshots and videos as proof |
| **Lead** | Claude | Hands out the work, checks every report, fix and video against the project's rules, sends failing work back and merges what passes |
| **Project owner** | A person | Confirms every report and fix, decides what gets fixed, plays every build on real devices and approves everything that goes public |

There are two kinds of tester, because they notice different things: **a picky Sonic fan** who
points out everything, and **a Sonic fan who loves the game** and writes clear, well-organized bug
reports.

## The loop

1. **Testers play a build and report.** Every report goes to the project owner first. Things the
   owner has already approved (for example, how the original game works) aren't changed, but
   testers still report them, just in case.
2. **The owner confirms the reports** and sees a fix plan before any fixing starts.
3. **Bug fixers fix separate problems** and send screenshots and videos made by the project's rules
   (no blurred art, the original look unless an option changes it, no game data).
4. **The lead checks the proof** and sends back anything that doesn't meet the rules.
5. **The owner confirms each fix.**
6. **The fixes are merged,** all tests run again, and a test build is made.
7. **Final check:** the owner plays it as a player would, on Android and PC, with touch and a
   controller, and either approves it or points out bugs. Anything pointed out goes back to step 3,
   and the final check repeats until it's right. Only then is it approved for release.

Even a careful final check can miss things, which is why bug reports matter. Player reports from the
launcher's **REPORT BUG** button or Discord go through the same loop.

## Automatic checks

- **The game code is checked against the original.** It comes from the
  [decompilation](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp), where every method
  is compared with the original game: 447 of 451 match, and the rest are listed with the reason.
- **More than 600 tests** cover the port's parts: the game code, the launcher, the stage editor, the
  Android app and the PC version.
- **Classic regression tests** replay the game with fixed inputs and compare the result, so a change
  that alters how the original game plays is caught.
- **When it's unclear how the original behaves,** it's checked against the original game, not
  guessed. For example, a hit drops one ring, so that stays the default and scattering is an
  option.
- **No game data** goes into the repositories, releases or builds, and every release is signed and
  comes with a checksum file.

Every change the port makes to the game code is listed in [GAME-CHANGES.md](GAME-CHANGES.md), and
options that change gameplay are off by default. Devices tested so far are listed in the README
under [Verified and works](../README.md#verified-and-works).
