package unleashed.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The launcher's fixed words: the AI notice (first run, and AI INFO from the credits) and the credits
 * rows. The same as the Android launcher's AiDisclosure and Credits, with the platform's name
 * ("Android", "PC") where they differ.
 */
public final class Texts {
    private Texts() {}

    public static final String AI_TITLE = "A NOTE ABOUT AI";

    public static String aiDevelopment(String platform) {
        return "The decompilation and this " + platform + " port were made with the help of AI: "
                + "Claude (Anthropic) and ChatGPT (OpenAI).";
    }

    public static final String AI_SHOWCASE = "If you stream, make a YouTube video or otherwise showcase this port, "
            + "please mention that it was made with AI assistance. Thank you!";
    public static final String AI_YOUR_COPY = "This is an unofficial fan project, not affiliated with Gameloft or SEGA. "
            + "You need your own copy of the original Java game.";
    public static final String AI_CREDITS_NOTE = "AI-assisted decompilation and port: Claude (Anthropic) wrote most "
            + "of the code; ChatGPT (OpenAI) helped with tools, reviews and docs. See AI INFO.";

    /**
     * Whether an optional sprite pack is loaded (docs/ADVANCE.md, "Optional sprite pack"). There is no
     * pack loader yet, so this stays false; the loader will set it, and the credits then name the
     * pack's authors.
     */
    public static volatile boolean spritePackLoaded = false;

    /** The credits rows, {heading, text}. {@code device}: "phone", "computer". */
    public static String[][] credits(String device) {
        return credits(device, spritePackLoaded);
    }

    /** The credits rows; the sprite pack's row only when one is loaded. */
    public static String[][] credits(String device, boolean spritePack) {
        List<String[]> r = new ArrayList<String[]>();
        r.add(new String[] {"ORIGINAL GAME",
                "Sonic Unleashed (Java, 2009) by Gameloft. Sonic the Hedgehog and Sonic Unleashed (c) SEGA."});
        r.add(new String[] {"DECOMPILATION",
                "AI-Decomps-or-Ports/Java-Unleashed-Decomp: the game's code rebuilt and checked against the original."});
        r.add(new String[] {"AI DISCLOSURE", AI_CREDITS_NOTE});
        r.add(new String[] {"REFERENCES",
                "Advance engine behaviour: the Sonic Advance 2 decompilation team (SAT-R/sa2) and the Sonic "
                        + "Physics Guide (Sonic Retro). No code copied."});
        if (spritePack) {
            r.add(new String[] {"SPRITE PACK",
                    "Java Unleashed Sonic in S3A.I.R. by MC SONIC; sprites by Ichika Modding, extra sprites by "
                            + "SuperPuckMan64. Your own copy, not part of this app."});
        }
        r.add(new String[] {"FONT", "Silkscreen by Jason Kottke, SIL Open Font License 1.1."});
        // MUSIC SOUND's other synthesizer: Gervill on Android (PC), Sonivox EAS's instruments on the PC (PHONE)
        r.add(new String[] {"MUSIC SOUND", "phone".equals(device)
                ? "PC: Gervill, Java's MIDI synthesizer (OpenJDK), GNU GPL 2.0 with the Classpath Exception; its source is with the app's."
                : "PHONE: the Sonivox EAS instruments, (c) 2004-2009 Sonic Network Inc., Apache License 2.0."});
        r.add(new String[] {"YOUR DATA",
                "The game's graphics, music and levels stay on this " + device + ". Not affiliated with Gameloft or SEGA."});
        return r.toArray(new String[0][]);
    }

    /**
     * The version line: app name, version, an optional build kind and the git commit it was built from,
     * e.g. "SONIC UNLEASHED 0.1 - COMMIT 1EDA588" or "SONIC UNLEASHED 0.3 - PC BUILD - COMMIT 1EDA588".
     * A missing commit (built without git) shows as "UNKNOWN".
     */
    public static String versionLine(String appName, String version, String kind, String commit) {
        String c = commit == null || commit.trim().isEmpty() ? "unknown" : commit.trim();
        String f = kind == null || kind.isEmpty() ? "" : " - " + kind + " build";
        return (appName + " " + (version == null ? "?" : version) + f + " - commit " + c).toUpperCase(Locale.ROOT);
    }
}
