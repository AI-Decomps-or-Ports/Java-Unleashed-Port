# Changes to the game's code (game/)

`game/` is the decomp's `src/` (v1.0). Every change the port makes to it is listed here, with the
reason. Anything not listed is the original game's code.

| File | Method | What | Why |
| --- | --- | --- | --- |
| `GameLib.java` | `openResource(String)` | `"".getClass().getResourceAsStream(path)` became `unleashed.port.Port.host().openResource(path)` | The game's data files are not in the port's jar/APK (no game data is shipped); the platform reads them from the player's own copy of the game. |
