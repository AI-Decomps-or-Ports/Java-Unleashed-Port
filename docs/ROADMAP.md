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

## Done: 0.3.0
- [x] PC version for Windows: a portable zip with the same launcher in a desktop style, keyboard,
      mouse and controller, key rebinding, window modes. Like the Android app, it needs your own
      game file. See [PC.md](PC.md).
- [x] One launcher shared by Android and PC.
- [x] MENUS: NEW, the port's settings in the game's own OPTIONS and pause menus (optional).
- [x] The 240x320 build's Mazuri act 1 and Chun-Nan act 3 as optional extras, played from your own
      240x320 file (see [STAGES125.md](STAGES125.md)).
- [x] The stage editor on phone and PC, opened from the launcher's EDITOR tab: change the day stages
      or start a new one, save it as your own file and test-play it (see [EDITOR.md](EDITOR.md)).

## Done: 0.3.5
- [x] Bug fixes from your reports, on Android and PC.
- [x] Button prompts that show your own keys, buttons or touch buttons, with tabs to change them, and
      separate touch layouts for the day and Werehog stages.
- [x] Optional backgrounds and effects for the game's menus.
- [x] A new launcher main menu, with menu sounds, and a tab for every kind of setting.

## Now
- [ ] Bug fixes from your reports.

## Next: mod support
The next big feature. Mods are made and shared by players; the port never
ships or hosts anyone's.
- [ ] A MODS screen in the launcher (Android and PC): import a mod, turn mods on and off, set their
      order, remove them.
- [ ] Art packs: replacement sprites, tiles, backgrounds and HUD as PNG files (drawn at whole
      pixels, never blurred); anything a pack doesn't cover keeps the original art.
- [ ] Music and sound packs: replacement songs and sound effects.
- [ ] Gameplay tweaks as settings files (speeds, jump height and the like), no code.
- [ ] Level mods: stages made with the stage editor. A saved stage holds data from your own game
      file, so a level mod will carry only its changes, never the game's own data.
- [ ] Script mods in Lua, kept in a sandbox: a script can change the game, but can't reach your
      files, the network or the rest of your device.
- [ ] A guide for mod makers, with the size and frame layout of the game's sprites, and an example
      mod made only of original material.

## Later: PC release for macOS and Linux
- [ ] macOS, then Linux, one system at a time, each with its own download. The plan and the order
      of work: [PC.md](PC.md).

## Maybe later: more of the 240x320 build
The 240x320 build (v1.2.5) also has longer versions of the other stages and its own final boss.
Mazuri act 1 and Chun-Nan act 3, which the 176x220 build this port runs (v1.2.9) never had, are
already playable as optional extras (0.3.0); its longer stages would first need a decompilation of
that version.

## Not planned
- Bundling any game files. The port always needs your own copy of the game.
- Changes to the original game's logic beyond what [GAME-CHANGES.md](GAME-CHANGES.md) lists.
