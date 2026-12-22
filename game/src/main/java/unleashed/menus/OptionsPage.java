package unleashed.menus;

import java.util.ArrayList;
import java.util.List;

/**
 * PORT (SETTINGS IN GAME): the entries of an options page (section headers, label | value rows,
 * buttons), which one is selected and which part of the list is on screen. Logic only: the game
 * draws it (game/InGameMenus) and decides what a row does (game/Game, the menus' methods).
 *
 * <p>Up and Down move between the rows and buttons that can be chosen, skipping headers and
 * greyed entries, and wrap around at the ends, as the game's own menus do. The list scrolls so the
 * selected entry is on screen, with its section header when the header is just above it.
 */
public final class OptionsPage {
    public static final int HEADER = 0, ROW = 1, BUTTON = 2;
    /** The rows and buttons. */
    public static final int NONE = -1, SOUND = 0, MUSIC = 1, EFFECTS = 2, HUD = 3, ART = 4, SCREEN = 5, STYLE = 6,
            TOUCH = 7, RESET = 8, RINGS = 9, DROWN = 10, PIXELS = 11, BG_SCROLL = 12,
            MENU_BG = 13, MENU_STAGE = 14, MENU_TIME = 15, MENU_LINE = 16, MENU_FX = 17;

    private final List<int[]> entries = new ArrayList<int[]>(); // {kind, id}
    private final List<String> labels = new ArrayList<String>();
    private final List<Boolean> enabled = new ArrayList<Boolean>();
    private final int viewHeight;
    private int selected = -1;
    private int top;

    private OptionsPage(int viewHeight) {
        this.viewHeight = viewHeight;
    }

    /**
     * The main menu's OPTIONS: SOUND (sound, music, effects), DISPLAY (HUD, art, background scroll, screen,
     * pixels), PLAY (style, ring loss, drown warning, touch or not), MENUS (menu background, its stage, time
     * of day and split line, menu effects: unleashed.port.MenuLook), SAVE (reset). {@code touchLabel}: the
     * touch row's label, or null for none.
     */
    public static OptionsPage main(String touchLabel) {
        OptionsPage p = new OptionsPage(MenuStyle.OPTIONS_BOTTOM - MenuStyle.OPTIONS_TOP);
        p.add(HEADER, NONE, "SOUND");
        p.add(ROW, SOUND, "SOUND");
        p.add(ROW, MUSIC, "MUSIC");
        p.add(ROW, EFFECTS, "EFFECTS");
        p.add(HEADER, NONE, "DISPLAY");
        p.add(ROW, HUD, "HUD");
        p.add(ROW, ART, "VERSION"); // ART: the VERSION setting (CLASSIC / MOBILE)
        p.add(ROW, BG_SCROLL, "BG SCROLL"); // BACKGROUND SCROLL: ORIGINAL / PARALLAX (the 240x320 art's backgrounds)
        p.add(ROW, SCREEN, "SCREEN");
        p.add(ROW, PIXELS, "PIXELS"); // PIXELS: FILL / WHOLE (the launcher's DISPLAY > PIXELS)
        p.add(HEADER, NONE, "PLAY");
        p.add(ROW, STYLE, "STYLE");
        p.add(ROW, RINGS, "RINGS"); // RING LOSS: ONE / SCATTER (unleashed.port.GameOptions)
        p.add(ROW, DROWN, "DROWN"); // DROWN WARNING: OFF / WARN
        if (touchLabel != null) {
            p.add(ROW, TOUCH, touchLabel);
        }
        p.add(HEADER, NONE, "MENUS");
        p.add(ROW, MENU_BG, "MENU BG"); // MENU BACKGROUND: ORIGINAL / NIGHT CITY / DAY & NIGHT / STAGE
        p.add(ROW, MENU_STAGE, "BG STAGE"); // MENU STAGE (STAGE only)
        p.add(ROW, MENU_TIME, "BG TIME"); // its STYLE: DAY / NIGHT / SPLIT (STAGE only)
        p.add(ROW, MENU_LINE, "BG LINE"); // SPLIT LINE (DAY & NIGHT, a split STAGE)
        p.add(ROW, MENU_FX, "MENU FX"); // MENU EFFECTS (widescreen, MENU BACKGROUND ORIGINAL)
        p.add(HEADER, NONE, "SAVE");
        p.add(BUTTON, RESET, "RESET GAME");
        p.selectFirst();
        return p;
    }

    /** QUICK OPTIONS (pause menu): only what is safe to change in the middle of a stage. */
    public static OptionsPage quick(String touchLabel) {
        OptionsPage p = new OptionsPage(1000);
        p.add(ROW, SOUND, "SOUND");
        p.add(ROW, MUSIC, "MUSIC");
        p.add(ROW, EFFECTS, "EFFECTS");
        p.add(ROW, HUD, "HUD");
        if (touchLabel != null) {
            p.add(ROW, TOUCH, touchLabel);
        }
        p.selectFirst();
        return p;
    }

    private void add(int kind, int id, String label) {
        entries.add(new int[] {kind, id});
        labels.add(label);
        enabled.add(Boolean.TRUE);
    }

    public int count() {
        return entries.size();
    }

    public int kind(int i) {
        return entries.get(i)[0];
    }

    public int id(int i) {
        return entries.get(i)[1];
    }

    public String label(int i) {
        return labels.get(i);
    }

    public boolean enabled(int i) {
        return enabled.get(i);
    }

    /** True if the page has a row or button {@code id}. */
    public boolean has(int id) {
        return indexOf(id) >= 0;
    }

    private int indexOf(int id) {
        for (int i = 0; i < count(); i++) {
            if (kind(i) != HEADER && id(i) == id) {
                return i;
            }
        }
        return -1;
    }

    /** Greys out (false) or enables row or button {@code id}; the selection leaves a greyed entry. */
    public void setEnabled(int id, boolean on) {
        int i = indexOf(id);
        if (i < 0 || enabled(i) == on) {
            return;
        }
        enabled.set(i, on);
        if (!on && i == selected) {
            if (!move(1)) {
                selected = -1;
            }
        } else if (on && selected < 0) {
            selectFirst();
        }
    }

    private boolean selectable(int i) {
        return kind(i) != HEADER && enabled(i);
    }

    /** The selected entry's index, or -1 when nothing can be chosen. */
    public int selected() {
        return selected;
    }

    /** The selected row's or button's id, or NONE. */
    public int selectedId() {
        return selected < 0 ? NONE : id(selected);
    }

    /** Selects row or button {@code id} if it can be chosen; true if it did. */
    public boolean select(int id) {
        int i = indexOf(id);
        if (i < 0 || !selectable(i)) {
            return false;
        }
        selected = i;
        scrollToSelected();
        return true;
    }

    private void selectFirst() {
        selected = -1;
        top = 0;
        for (int i = 0; i < count(); i++) {
            if (selectable(i)) {
                selected = i;
                break;
            }
        }
        scrollToSelected();
    }

    /**
     * Moves the selection to the next entry that can be chosen, down ({@code dir} > 0) or up, wrapping
     * around; true if the selection changed.
     */
    public boolean move(int dir) {
        int n = count();
        int start = selected < 0 ? (dir > 0 ? n - 1 : 0) : selected;
        for (int step = 1; step <= n; step++) {
            int i = ((start + (dir > 0 ? step : -step)) % n + n) % n;
            if (selectable(i)) {
                boolean changed = i != selected;
                selected = i;
                scrollToSelected();
                return changed;
            }
        }
        return false;
    }

    /** Height of entry {@code i} on screen. */
    public int height(int i) {
        int k = kind(i);
        return k == HEADER ? MenuStyle.HEADER_H : k == BUTTON ? MenuStyle.BUTTON_H : MenuStyle.ROW_H;
    }

    /** The first entry on screen. */
    public int top() {
        return top;
    }

    /** The entry after the last one that fits on screen from {@link #top()}. */
    public int end() {
        int h = 0;
        int i = top;
        int room = viewHeight - (top > 0 ? MenuStyle.SCROLLED_GAP : 0);
        while (i < count() && h + height(i) <= room) {
            h += height(i);
            i++;
        }
        return Math.max(i, Math.min(top + 1, count()));
    }

    public boolean moreAbove() {
        return top > 0;
    }

    public boolean moreBelow() {
        return end() < count();
    }

    /** Scrolls so the selected entry (and its section header just above it) is on screen. */
    private void scrollToSelected() {
        if (selected < 0) {
            return;
        }
        int first = selected > 0 && kind(selected - 1) == HEADER ? selected - 1 : selected;
        if (first < top) {
            top = first;
        }
        while (selected >= end() && top < selected) {
            top++;
        }
        // the first selectable entry: show the list from its start (the headers above it)
        boolean firstChoice = true;
        for (int i = 0; i < selected; i++) {
            if (selectable(i)) {
                firstChoice = false;
                break;
            }
        }
        if (firstChoice) {
            top = 0;
            while (selected >= end() && top < selected) {
                top++;
            }
        }
    }
}
