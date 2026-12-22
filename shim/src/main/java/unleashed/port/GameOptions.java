package unleashed.port;

import javax.microedition.lcdui.Graphics;

/**
 * Two optional gameplay switches (docs/GAME-CHANGES.md, "Rings lost" and "Drown warning"), both off by
 * default; off, the game does exactly what the original does.
 *
 * <ul>
 *   <li>{@link #ringScatter}, RING LOSS: ONE RING / SCATTER. The 176x220 original (v1.2.9) loses the rings
 *       of a hit as one thrown ring that gives every one of them back (Player.scatterRingsOrUseProtection);
 *       SCATTER throws them one by one, as the 240x320 build (v1.2.5) does. Classic gameplay with VERSION:
 *       CLASSIC; VERSION: MOBILE always scatters, Advance gameplay scatters its own way.</li>
 *   <li>{@link #drownWarning}, DROWN WARNING: OFF / ON. The original only shows the small air bar under
 *       TIME (30 s of air) and drowns Sonic without a warning; ON shows a countdown 5, 4 ... 0 above Sonic
 *       in the game's own font for the last {@link #WARNING_MS} ms of air (a number every 2 s). Classic and
 *       Advance gameplay, the 240x320 stages too.</li>
 * </ul>
 *
 * <p>The platform sets the fields before {@link Port#start} (launcher: Android OPTIONS, PC SETTINGS, tab
 * GAME; files and keys as unleashed.launcher.PrefKeys, ints 0 / 1 in "enhance"), the game's OPTIONS page
 * (MENUS: NEW) changes them while it runs. Desktop runs and tests: the system property
 * {@code unleashed.options}, a comma-separated list of {@code ringScatter, drownWarning, backgroundParallax}.
 */
public final class GameOptions {
    private GameOptions() {
    }

    /** RING LOSS: SCATTER (Classic, VERSION: CLASSIC): a hit throws every ring on its own. Off: the original's one ring. */
    public static volatile boolean ringScatter;
    /** DROWN WARNING: ON: the air countdown above Sonic. */
    public static volatile boolean drownWarning;
    /**
     * BACKGROUND SCROLL: PARALLAX (VERSION tab; launcher file "art", key "bg_scroll", int 1; the game's OPTIONS
     * page row BG SCROLL). The 240x320 art's backgrounds (MOBILE JAVA's painted pictures, Mazuri and Chun-Nan
     * act 3) also move up and down with the camera, at the rate they move across, their horizon where the
     * original has it at the stage's start; past the picture its top and bottom rows go on. Off (ORIGINAL, the
     * default): as v1.2.5, whose 340 px layer on its 320 px screen stays put on the screen up and down.
     * Drawing only; the stage editor's backdrop follows it.
     */
    public static volatile boolean backgroundParallax;

    /** The warning shows while less than this much air (ms) is left: 6 numbers, 2 s each. */
    public static final int WARNING_MS = 12000;
    /** Time one number shows (ms). */
    public static final int STEP_MS = 2000;
    /** The full air meter of the original (Player.AIR_FULL) lasts this long (ms): it drains by two thirds of the frame time. */
    public static final int AIR_FULL_MS = 30000;

    /**
     * The number the warning shows for {@code air} of {@code full} (the original's meter: 20000 = 30 s),
     * 5 down to 0, or -1 for none (more than {@link #WARNING_MS} left, or a full meter).
     */
    public static int drownDigit(int air, int full) {
        if (full <= 0 || air >= full || air < 0) {
            return -1;
        }
        long ms = (long) air * AIR_FULL_MS / full;
        if (ms >= WARNING_MS) {
            return -1;
        }
        return (int) (ms / STEP_MS);
    }

    /** Bubble behind the number: fill and border (the port's menu colours). */
    public static final int BUBBLE_FILL = 0x0A1446, BUBBLE_BORDER = 0x5A9CF8, BUBBLE_BORDER_LAST = 0xF8E000;
    /** Size of the bubble (pixels of the 176x220 picture). */
    public static final int BUBBLE_W = 11, BUBBLE_H = 13;
    /** How far above the player's anchor (his feet) the bubble's centre is. */
    public static final int RISE = 40;

    /**
     * Draws the bubble the number goes in, centred on ({@code cx}, {@code cy}), in whole pixels: a square
     * box with its corners cut, the border yellow for the last number (0). The caller draws the number in
     * the game's font over it, centred at the same point.
     */
    public static void drawBubble(Graphics g, int cx, int cy, int digit) {
        int x = cx - BUBBLE_W / 2, y = cy - BUBBLE_H / 2;
        g.setColor(digit == 0 ? BUBBLE_BORDER_LAST : BUBBLE_BORDER);
        g.fillRect(x + 1, y, BUBBLE_W - 2, BUBBLE_H);
        g.fillRect(x, y + 1, BUBBLE_W, BUBBLE_H - 2);
        g.setColor(BUBBLE_FILL);
        g.fillRect(x + 1, y + 1, BUBBLE_W - 2, BUBBLE_H - 2);
    }

    /** Sets the switches from a comma-separated list of names (see the class comment). */
    public static void configure(String list) {
        if (list == null) {
            return;
        }
        for (String raw : list.split(",")) {
            String name = raw.trim();
            if (name.equals("ringScatter")) ringScatter = true;
            else if (name.equals("drownWarning")) drownWarning = true;
            else if (name.equals("backgroundParallax")) backgroundParallax = true;
        }
    }

    static {
        try {
            configure(System.getProperty("unleashed.options"));
        } catch (SecurityException ignored) {
            // no system properties here
        }
    }
}
