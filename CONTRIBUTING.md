# Contributing

These rules apply to everyone, including AI assistants.

## No game data, ever

- **Never** commit game files: the `.jar`, sprites, tiles, levels, sounds, music, text, saves,
  or anything extracted or converted from them (PNG, JSON, TSV, WAV, MIDI, dumps). Not in the
  repository, not in the APK, not in CI output.
- Screenshots and recordings of the game are game data too: keep them out of the repository,
  issues and pull requests.
- The app reads everything from the player's own game file at run time. Tests that need a game
  file must skip themselves when `UNLEASHED_GAME_JAR` isn't set.
- Keep your game files outside the checkout (or in the ignored `game-files/` folder) and check
  `git status` before you commit.

## Clean room

- Work only from your own copy of the retail game and from the public
  [decompilation](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp).
- **Never** use, open or reference leaked Gameloft source code: no names, comments, build
  scripts or file layouts from it.
- Other projects (such as the Sonic Advance 2 decompilation or the Sonic Physics Guide) may be
  read to learn **behaviour**. Don't copy their code unless its license allows it, and credit
  them in the README.
- No art, logos or characters from SEGA or Gameloft in the repository, the launcher or the
  website. The launcher's look is drawn in code.

## Keep the game the game

- `game/` is the decomp's code. Change it only where a port must, and list every change, with the
  reason, in [docs/GAME-CHANGES.md](docs/GAME-CHANGES.md).
- Index the game's state arrays by the decomp's slot names (`params[Player.P_RINGS]`, `bbox[BOX_TOP]`),
  never by number ([docs/GAME-CHANGES.md](docs/GAME-CHANGES.md), "Array slot names"); `SlotLintTest`
  in `:game:test` checks it.
- New behaviour (extras, enhancements, Advance gameplay) is optional and off by default. With
  every option off and Classic gameplay, the game must play as the original.
- Pixel art stays sharp: no blur or smoothing unless the player chooses it.

## Building and testing

See [README.md](README.md#building-from-source). Before a pull request, run:

```sh
gradle :app:assembleDebug :app:testDebugUnitTest
gradle :shim:test :game:test :advance:test :desktop:test
```

With your own game file (`UNLEASHED_GAME_JAR=/path/to/game.jar`), the stage and frame-hash
regression tests run too. If you change what Classic draws on purpose, regenerate the hashes
(`gradle :desktop:test -PregenHashes`) and say why in the pull request. If you couldn't run a
check, say which one and why; don't report it as passed.

## Signing keys and secrets

Never commit a keystore, a password, a token or a `signing.properties` file. See
[app/signing/README.md](app/signing/README.md).

## Commits

Small commits, one logical change each. Commits with AI-made changes end with an
`AI-assisted: <model>` line (for example `AI-assisted: Claude`).

## License of contributions

By contributing you agree that your code is released under the MIT license ([LICENSE](LICENSE))
and your documentation under CC BY 4.0 ([LICENSE-docs](LICENSE-docs)). No license is claimed over
`game/`.
