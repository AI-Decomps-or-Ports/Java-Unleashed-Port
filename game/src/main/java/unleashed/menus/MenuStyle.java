package unleashed.menus;

/**
 * PORT (SETTINGS IN GAME): how the new OPTIONS page, the restyled pause menu and QUICK OPTIONS look,
 * in one place, so the look can be adjusted without touching the menus' logic. Positions are for
 * the original 176 x 220 screen; on a wider screen everything is centred (x is relative to the
 * screen's centre). The game's own sprites draw the bars, buttons, rows and arrows
 * (game/InGameMenus); this class only says where and in which colours and font palettes.
 */
public final class MenuStyle {
    private MenuStyle() {
    }

    // ---- the game's sprites (menuSprites / hudSprites animations, font palettes) ----

    /** Buttons: selected, normal, disabled (menuSprites anims 6, 7, 8, as the main menu). */
    public static final int BUTTON_SELECTED = 6, BUTTON_NORMAL = 7, BUTTON_DISABLED = 8;
    /** Two-part rows, label | value: selected, normal, disabled (anims 19, 20, 21, as Time Attack). */
    public static final int ROW_SELECTED = 19, ROW_NORMAL = 20, ROW_DISABLED = 21;
    /** Scroll arrows (hudSprites): up, up held, down, down held. */
    public static final int ARROW_UP = 17, ARROW_UP_HELD = 18, ARROW_DOWN = 15, ARROW_DOWN_HELD = 16;
    /** Font palettes of fontSprites[0]: white, selected, grey, yellow. */
    public static final int PAL_NORMAL = 0, PAL_SELECTED = 1, PAL_GREY = 2, PAL_YELLOW = 4;

    // ---- OPTIONS (main menu) ----

    /** The frames' anchor is their top; a row's or button's frame is drawn this far above its text line. */
    public static final int FRAME_TOP = 10;
    /** Row label x and value x, from the centre (the Time Attack row's label and time). */
    public static final int ROW_LABEL_X = -38, ROW_VALUE_X = 15;
    /** Entry heights: section header, two-part row, button. */
    public static final int HEADER_H = 13, ROW_H = 21, BUTTON_H = 24;
    /** The list's area (the text line of an entry is half its height below its top). */
    public static final int OPTIONS_TOP = 30, OPTIONS_BOTTOM = 182;
    /** When the list is scrolled, it starts this much lower (room for the up arrow). */
    public static final int SCROLLED_GAP = 6;
    /** Scroll arrows (as the game's menus): y of the up and the down arrow. */
    public static final int ARROW_UP_Y = 30, ARROW_DOWN_Y = 188;
    /** The title art behind OPTIONS is dimmed: this colour at this alpha (0-255) over it. */
    public static final int BACKGROUND_DIM = 0x000818, BACKGROUND_DIM_ALPHA = 0x70;

    // ---- pause menu and QUICK OPTIONS ----

    /** The stage behind the pause menu is dimmed: this colour at this alpha. */
    public static final int STAGE_DIM = 0x000820, STAGE_DIM_ALPHA = 0xA0;
    /** The dark panel: width, top, bottom (centred), fill and border colours, border width. */
    public static final int PANEL_W = 136, PANEL_TOP = 26, PANEL_BOTTOM = 200;
    public static final int PANEL_FILL = 0x0A1446, PANEL_BORDER = 0x5A9CF8, PANEL_BORDER_W = 1;
    /** Text lines in the panel: the stage name (yellow) and TIME / RINGS (white). */
    public static final int PAUSE_TITLE_Y = 38, PAUSE_STATS_Y = 51;
    /** Pause buttons: the first button's text line, the distance between buttons, how many show. */
    public static final int PAUSE_FIRST_Y = 76, PAUSE_PITCH = 24, PAUSE_ROWS = 5;
    /** Pause scroll arrows (only when there is more that way). */
    public static final int PAUSE_ARROW_UP_Y = 59, PAUSE_ARROW_DOWN_Y = 190;
    /** QUICK OPTIONS: title line, first row's text line, row pitch, the grey "MORE IN MAIN MENU" line. */
    public static final int QUICK_TITLE_Y = 38, QUICK_FIRST_Y = 60, QUICK_PITCH = 22, QUICK_MORE_GAP = 6;

    // ---- short notices (a change that shows only after the game starts again) ----

    /** The notice box: text line, height, fill, border, and how long it stays (ms). */
    public static final int NOTICE_Y = 194, NOTICE_H = 15, NOTICE_FILL = 0x0A1446, NOTICE_BORDER = 0xF8E000, NOTICE_MS = 2500;

    // ---- words ----

    public static final String TITLE_QUICK = "QUICK OPTIONS", MORE_IN_MAIN_MENU = "MORE IN MAIN MENU";
    public static final String NOTICE_NEXT_START = "APPLIES ON NEXT START";
    public static final String TIME = "TIME ", RINGS = "  RINGS ";
}
