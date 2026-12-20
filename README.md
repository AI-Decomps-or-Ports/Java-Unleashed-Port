# Sonic Unleashed (Java) — Android port

This is a **private, unofficial fan project** bringing the Java mobile edition
to Android, based on the [Java-Unleashed-Decomp](https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Decomp)
decompilation. It is not affiliated with or endorsed by Gameloft or SEGA.
The owner decides if and when to publish it.

## AI disclosure

Both the decompilation and this Android port were developed with substantial
AI assistance from **Claude (Anthropic)** and **ChatGPT (OpenAI)**. The
launcher shows this disclosure on first launch; it remains available under
**Credits → AI Info**.

**If you stream, make a YouTube video, or otherwise showcase the port, please
mention that it was made with AI assistance.** Thank you for being transparent
with your audience.

## Your own copy of the game

No original game data is distributed with the port. Bring your own copy of
Sonic Unleashed for Java phones, version 1.2.9 (English, 176×220). The launcher
checks the file and unpacks its data locally. Never commit or redistribute
game assets, original JARs, or extracted data.

## Development

- [Architecture](docs/ARCHITECTURE.md) — how the modules fit together and
  repository rules.
- [Game changes](docs/GAME-CHANGES.md) — changes from the decompilation and why.
- [Extras](docs/EXTRAS.md) — optional features.
- [Stage editor](docs/EDITOR.md) — editor design, formats and workflows.
- [Roadmap](docs/ROADMAP.md) — the owner's release plan and prerequisites.

Build the Android debug app and run its local unit tests from the repository
root with Gradle and the configured Android SDK:

```sh
gradle :app:assembleDebug :app:testDebugUnitTest
```

Keep builds and test output local; do not upload game data, keys or private
paths.
