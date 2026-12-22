package unleashed.menus;

/**
 * PORT (stage editor, docs/EDITOR.md "Test-play"): the way back to the editor during a test-play
 * (unleashed.stages.pack.StageOverride.testing). Nothing here is used outside a test-play: the game's
 * own menus stay the original's.
 *
 * <ul>
 * <li>The pause menu (both MENUS styles, ORIGINAL and NEW) gets RETURN TO EDITOR in place of MAIN MENU
 * ({@link #pauseItems}): in a test-play the game's main menu is a dead end (it only leads to the game's
 * own stages, never back to the editor). Choosing it ends the game at once, as EXIT does without the
 * question, and the editor takes the test-play back. EXIT stays as it is.</li>
 * <li>At the start of a test-play a small notice says how to get back ({@link #HINT}), drawn by the
 * game in its own font for the first {@link #HINT_MS} of level time, once per test-play
 * ({@link #hintShown}).</li>
 * </ul>
 */
public final class TestPlayMenu {
    private TestPlayMenu() {
    }

    /**
     * The menu row's text id for RETURN TO EDITOR: no text of the game's has it (the game's texts are
     * numbered from 0 to a few hundred; Game's MENU_TEXT_ID_MASK keeps it whole).
     */
    public static final int RETURN_TO_EDITOR = 0x0E0000ED;
    /** Its label, in the game's font. */
    public static final String RETURN_TO_EDITOR_TEXT = "RETURN TO EDITOR";
    /** The notice at the start of a test-play. */
    public static final String HINT = "PAUSE: RETURN TO EDITOR";
    /** How long the notice shows (level time, ms; it blinks in its last 800 ms). */
    public static final int HINT_MS = 4000;

    /**
     * The notice on or off (on in the apps). The desktop runner's {@code --no-test-hint} turns it off, so a
     * test-play of the jar's own level can be checked frame for frame against the level started from the jar.
     */
    public static volatile boolean hintEnabled = true;

    private static int[] lastOriginal;
    private static int[] lastTestItems;
    private static boolean hintDone;

    /**
     * The pause menu's rows: {@code original} itself outside a test-play; in a test-play a copy with
     * {@code mainMenuTextId} replaced by {@link #RETURN_TO_EDITOR} (same length and order, so the
     * rows the game finds by position, such as SOUND, stay where they are).
     */
    public static synchronized int[] pauseItems(int[] original, int mainMenuTextId, boolean testing) {
        if (!testing || original == null) {
            return original;
        }
        if (original != lastOriginal || lastTestItems == null) {
            int[] items = original.clone();
            for (int i = 0; i < items.length; i++) {
                if (items[i] == mainMenuTextId) {
                    items[i] = RETURN_TO_EDITOR;
                }
            }
            lastOriginal = original;
            lastTestItems = items;
        }
        return lastTestItems;
    }

    /** The port's own text of a menu row ({@link #RETURN_TO_EDITOR}), or null for the game's texts. */
    public static String text(int textId) {
        return textId == RETURN_TO_EDITOR ? RETURN_TO_EDITOR_TEXT : null;
    }

    /**
     * Whether the notice is drawn now, at {@code levelMs} of level time: only in a test-play, for the
     * first {@link #HINT_MS} (not in the blink-off moments of its last 800 ms), and only the first time
     * (once the time has passed, a restart or a death doesn't bring it back).
     */
    public static synchronized boolean hintShown(boolean testing, long levelMs) {
        if (!testing || hintDone || !hintEnabled) {
            return false;
        }
        if (levelMs >= HINT_MS) {
            hintDone = true;
            return false;
        }
        return !(levelMs > HINT_MS - 800 && (levelMs / 100) % 2 == 1);
    }

    /** Tests: as at the start of a process. */
    static synchronized void reset() {
        hintDone = false;
        hintEnabled = true;
        lastOriginal = null;
        lastTestItems = null;
    }
}
