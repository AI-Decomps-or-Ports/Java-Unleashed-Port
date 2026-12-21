Sonic Unleashed (Java Edition) for PC - Windows, version @VERSION@ (build @VERSIONCODE@)
=====================================================================================

An unofficial port of Gameloft's 2009 Java phone game Sonic Unleashed (version 1.2.9,
176x220). It runs the game's own code, rebuilt by the public decompilation
(AI-Decomps-or-Ports/Java-Unleashed-Decomp), and loads the graphics, music and levels
from YOUR OWN copy of the game.

AI disclosure: this port was made with heavy AI assistance (Claude by Anthropic wrote most
of the code; ChatGPT by OpenAI helped with reviews). If you show it in a video or stream,
please mention that it was made with AI.

NO GAME FILES ARE INCLUDED. You need your own legally obtained copy of the game:
  Sonic Unleashed 1.2.9 (English), 176x220, the game's .jar file,
  SHA-1 0e42b102ca01b7796f9c4185e11b29e49d17d0cd
Optional, for the MOBILE JAVA art: your own copy of the 240x320 build (v1.2.5, .jar).

Starting
--------
1. Unzip this folder anywhere you like (for example Documents or the desktop).
2. Run SonicUnleashed.exe. No Java installation is needed; it is included.
3. The first time, choose CHOOSE FILE and pick your game's .jar, then INSTALL. Its data is
   unpacked once (about 2 MB). Your .jar is not changed.
4. PLAY.

"Windows protected your PC"
---------------------------
This program is not code-signed, so Windows SmartScreen may show "Windows protected your
PC" the first time. Choose "More info", then "Run anyway". Only do this with a copy you
downloaded from the project's GitHub Releases page:
  https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases
Each release lists the SHA-256 of this zip; you can compare it (PowerShell:
Get-FileHash SonicUnleashed-PC-Windows-x64-@VERSIONCODE@.zip).

Controls
--------
Arrows or WASD move, Z / Space jump, X / Enter boost and confirm, 1 / 3 diagonal jumps,
Q select, Esc pause and back, F11 or Alt+Enter fullscreen. Game controllers (Xbox,
PlayStation, Switch Pro and others) work too. The launcher's CONTROLS screen lists them.

Where your files go
-------------------
Settings and saves:   %APPDATA%\SonicUnleashedJava\settings and \saves
Game data, 240x320 art and logs:   %LOCALAPPDATA%\SonicUnleashedJava
Nothing is written into this program's folder.

Updating
--------
UPDATES in the launcher checks the project's GitHub Releases (AUTO CHECK AT START can be
turned off there). To update, download the new zip from the release page, unzip it, and
run the new SonicUnleashed.exe; you can delete the old folder. Your saves and settings are
kept, because they are in the folders above.

Removing
--------
Delete this folder. To remove your saves, settings and the unpacked game data too, delete
the two SonicUnleashedJava folders above (or use FORGET MY GAME DATA in the launcher first).

Bugs
----
REPORT BUG in the launcher shows a short report first (version, Windows version, settings,
the last crash); nothing is sent unless you copy it or open the pre-filled GitHub issue.
Never attach game files.

Not affiliated with, endorsed by or connected to SEGA or Gameloft. Sonic the Hedgehog and
Sonic Unleashed are trademarks and copyrights of SEGA; the mobile game is by Gameloft.
This project is free and not for sale.

Licences: the port's own code is MIT (LICENSE); its documentation is CC BY 4.0
(LICENSE-docs); third-party parts are listed in THIRD-PARTY.txt and the bundled Java
runtime's notices are in runtime\legal.
