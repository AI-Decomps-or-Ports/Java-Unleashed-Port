package unleashed.android.launcher;

import java.util.ArrayList;
import java.util.List;

/** What the CREDITS (about) screen says: the rows and the version line. Plain Java, unit-tested. */
final class Credits {
    private Credits() {
    }

    /**
     * Whether an optional sprite pack is loaded (docs/ADVANCE.md, "Optional sprite pack"). There is no
     * pack loader yet, so this stays false; the loader will set it, and the credits then name the
     * pack's authors.
     */
    static volatile boolean spritePackLoaded = false;

    /** The credits rows, {heading, text}; the sprite pack's row only when one is loaded. */
    static String[][] rows(boolean spritePack) {
        List<String[]> r = new ArrayList<>();
        r.add(new String[] {"ORIGINAL GAME",
                "Sonic Unleashed (Java, 2009) by Gameloft. Sonic the Hedgehog and Sonic Unleashed (c) SEGA."});
        r.add(new String[] {"DECOMPILATION",
                "AI-Decomps-or-Ports/Java-Unleashed-Decomp: the game's code rebuilt and checked against the original."});
        r.add(new String[] {"THIS PORT",
                "Made for personal use with the help of AI: Claude (Anthropic) wrote most of the code; "
                        + "ChatGPT (OpenAI) helped with reviews and docs."});
        r.add(new String[] {"REFERENCES",
                "Advance engine behaviour: the Sonic Advance 2 decompilation team (SAT-R/sa2) and the Sonic "
                        + "Physics Guide (Sonic Retro). No code copied."});
        if (spritePack) {
            r.add(new String[] {"SPRITE PACK",
                    "Java Unleashed Sonic in S3A.I.R. by MC SONIC; sprites by Ichika Modding, extra sprites by "
                            + "SuperPuckMan64. Your own copy, not part of this app."});
        }
        r.add(new String[] {"FONT", "Silkscreen by Jason Kottke, SIL Open Font License 1.1."});
        r.add(new String[] {"YOUR DATA",
                "The game's graphics, music and levels stay on this phone. Not affiliated with Gameloft or SEGA."});
        return r.toArray(new String[0][]);
    }

    /**
     * The version line: app name, version, flavor and the git commit it was built from, e.g.
     * "UNLEASHED ADVANCE 0.1 - ADVANCE BUILD - COMMIT 1EDA588". A missing commit (built without git) shows
     * as "UNKNOWN".
     */
    static String versionLine(String appName, String versionName, String flavor, String commit) {
        String c = commit == null || commit.trim().isEmpty() ? "unknown" : commit.trim();
        String f = flavor == null || flavor.isEmpty() ? "" : " - " + flavor + " build";
        return (appName + " " + (versionName == null ? "?" : versionName) + f + " - commit " + c)
                .toUpperCase(java.util.Locale.ROOT);
    }
}
