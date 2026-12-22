# Roadmap

What's planned for the port, roughly in order. Nothing here has a date.

## Done: the first public release (0.2.4)
- [x] Bug fixes from play-testing.
- [x] Testing on real devices: a Samsung phone and the Retroid Pocket Duo (see the README's
      "Verified and works").
- [x] An AI notice in the launcher: the port is made with AI, and anyone showing it in a video or
      stream is asked to say so too.
- [x] Update check in the launcher (UPDATES, from this repository's GitHub Releases).
- [x] A bug report button in the launcher (REPORT BUG; nothing is sent without you choosing to).
- [x] The first release on the GitHub Releases page.

## Now
- [ ] Bug fixes from your reports.

## Later: PC release
- [ ] PC release (Windows, macOS, Linux), one system at a time, Windows first: the launcher,
      controller support, and a download for each system. Like the Android app, it will need your
      own game file. The plan and the order of work: [PC.md](PC.md). A first prototype is on the
      `pc` branch; nothing is released yet.

## Later: the stage editor
A stage editor (make and change the day stages, test-play them) is being worked on separately. It
is **not** in this release. When it is finished, it will be merged back into the port.

## Later: mod support
Mods that players make and share themselves; the port never ships or hosts any.
- [ ] Art packs: replacement sprites, tiles, backgrounds and HUD as PNG files (drawn at whole
      pixels, never blurred); anything a pack doesn't cover keeps the original art.
- [ ] Music and sound packs: replacement songs and sound effects.
- [ ] Level mods: stages made with the stage editor (after the editor is merged back).
- [ ] Gameplay tweaks as settings files (speeds, jump height and the like), no code.
- [ ] A MODS screen in the launcher (Android and PC): import a mod, turn mods on and off, set their order.

Mods that run their own code are not planned for now (running other people's code on players'
devices is a security risk, and game updates would break them).

## Maybe later: the 240x320 build's own stages
The 240x320 build (v1.2.5) has longer stages, a third Chun-Nan act, and Mazuri 1 and 2 (night),
which the 176x220 build this port runs (v1.2.9) never had. MOBILE JAVA already uses that build's
art. Playing its stages would first need a decompilation of that version.

## Not planned
- Bundling any game files. The port always needs your own copy of the game.
- Changes to the original game's logic beyond what [GAME-CHANGES.md](GAME-CHANGES.md) lists.
