import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.menus.MenuStyle;
import unleashed.menus.OptionsPage;
import unleashed.menus.PortSettings;

/**
 * PORT (SETTINGS IN GAME, docs/GAME-CHANGES.md "Settings in game"): not original code. Draws the
 * new OPTIONS page, the restyled pause menu and QUICK OPTIONS with the game's own sprites (menu
 * buttons and Time Attack rows of menuSprites, the scroll arrows of hudSprites, the game's font)
 * and plain shapes. Where things go and their colours: unleashed.menus.MenuStyle. What the rows
 * do: Game's menus... methods; the page itself: unleashed.menus.OptionsPage.
 *
 * <p>Only used while {@link unleashed.port.InGameSettings#enabled} is on.
 */
final class InGameMenus {
    private InGameMenus() {
    }

    private static Sprite menu;
    private static Sprite hud;
    private static Sprite font;
    /** Translucent strips for the dims, made once (colour and alpha from MenuStyle). */
    private static Image backgroundDim;

    /** The sprites to draw with (Game's menuSprites, hudSprites, fontSprites[0]). */
    static void use(Sprite menuSprites, Sprite hudSprites, Sprite fontSprite) {
        menu = menuSprites;
        hud = hudSprites;
        font = fontSprite;
    }

    /** Text centred on (x, y) in font palette {@code palette}. */
    static void text(Graphics g, String s, int x, int y, int palette) {
        font.setPalette(palette);
        font.drawString(g, s, x, y, 3);
    }

    /** A menu button (the main menu's) with its label, text line at {@code y}. */
    static void button(Graphics g, String label, int cx, int y, boolean selected, boolean disabled, boolean pressed) {
        int frame = disabled ? MenuStyle.BUTTON_DISABLED : selected ? MenuStyle.BUTTON_SELECTED : MenuStyle.BUTTON_NORMAL;
        menu.paintAFrame(g, frame, pressed ? 1 : 0, cx, y - MenuStyle.FRAME_TOP, 0, 0, 0);
        text(g, label, cx, y, disabled ? MenuStyle.PAL_GREY : selected ? MenuStyle.PAL_SELECTED : MenuStyle.PAL_NORMAL);
    }

    /**
     * A two-part row: label in the blue part, value in the white part ("< value >" when selected). The
     * selected row is drawn over a normal one, so its value part is solid in both art versions.
     */
    static void row(Graphics g, String label, String value, int cx, int y, boolean selected, boolean disabled, boolean stepper) {
        int frame = disabled ? MenuStyle.ROW_DISABLED : selected ? MenuStyle.ROW_SELECTED : MenuStyle.ROW_NORMAL;
        if (frame == MenuStyle.ROW_SELECTED) {
            // the 240x320 build's selected row has no value box (its right part is see-through, the
            // title art showed through it): the normal row under it gives the solid white part. With
            // the 176x220 art the selected frame covers it whole (same picture).
            menu.paintAFrame(g, MenuStyle.ROW_NORMAL, 0, cx, y - MenuStyle.FRAME_TOP, 0, 0, 0);
        }
        menu.paintAFrame(g, frame, 0, cx, y - MenuStyle.FRAME_TOP, 0, 0, 0);
        text(g, label, cx + MenuStyle.ROW_LABEL_X, y, disabled ? MenuStyle.PAL_GREY : selected ? MenuStyle.PAL_SELECTED : MenuStyle.PAL_NORMAL);
        String shown = selected && stepper ? "<" + value + ">" : value;
        text(g, shown, cx + MenuStyle.ROW_VALUE_X, y, disabled ? MenuStyle.PAL_GREY : MenuStyle.PAL_NORMAL);
    }

    /** The game's scroll arrows at {@code upY} and {@code downY} (held: the pressed look). */
    static void arrows(Graphics g, int cx, int upY, int downY, boolean up, boolean down, boolean upHeld, boolean downHeld) {
        if (up) {
            hud.paintAFrame(g, upHeld ? MenuStyle.ARROW_UP_HELD : MenuStyle.ARROW_UP, 0, cx, upY, 0, 0, 0);
        }
        if (down) {
            hud.paintAFrame(g, downHeld ? MenuStyle.ARROW_DOWN_HELD : MenuStyle.ARROW_DOWN, 0, cx, downY, 0, 0, 0);
        }
    }

    /** Darkens the title art behind OPTIONS. */
    static void dimBackground(Graphics g, int width, int height) {
        if (backgroundDim == null) {
            backgroundDim = strip(MenuStyle.BACKGROUND_DIM, MenuStyle.BACKGROUND_DIM_ALPHA);
        }
        tile(g, backgroundDim, width, height);
    }

    /**
     * Darkens screen pixels (the stage as it was when the game paused) in place: each pixel mixed
     * with MenuStyle.STAGE_DIM at STAGE_DIM_ALPHA. A colour change per pixel, no blur.
     */
    static void dimPixels(int[] px) {
        int a = MenuStyle.STAGE_DIM_ALPHA;
        int keep = 255 - a;
        int r0 = (MenuStyle.STAGE_DIM >> 16 & 0xFF) * a, g0 = (MenuStyle.STAGE_DIM >> 8 & 0xFF) * a, b0 = (MenuStyle.STAGE_DIM & 0xFF) * a;
        for (int i = 0; i < px.length; i++) {
            int v = px[i];
            int r = ((v >> 16 & 0xFF) * keep + r0) / 255;
            int g = ((v >> 8 & 0xFF) * keep + g0) / 255;
            int b = ((v & 0xFF) * keep + b0) / 255;
            px[i] = 0xFF000000 | r << 16 | g << 8 | b;
        }
    }

    /**
     * PORT (HUD layer): {@link #dimPixels} for the HUD layer's pixels (see-through ones stay see-through);
     * nothing if null.
     */
    static void dimLayerPixels(int[] px) {
        if (px == null) {
            return;
        }
        for (int i = 0; i < px.length; i++) {
            int v = px[i];
            if ((v >>> 24) != 0) {
                int[] one = {v};
                dimPixels(one);
                px[i] = (v & 0xFF000000) | (one[0] & 0xFFFFFF);
            }
        }
    }

    private static Image strip(int rgb, int alpha) {
        int[] px = new int[64 * 20];
        for (int i = 0; i < px.length; i++) {
            px[i] = alpha << 24 | rgb & 0xFFFFFF;
        }
        return Image.createRGBImage(px, 64, 20, true);
    }

    private static void tile(Graphics g, Image img, int width, int height) {
        g.setClip(0, 0, width, height);
        for (int y = 0; y < height; y += 20) {
            for (int x = 0; x < width; x += 64) {
                g.drawImage(img, x, y, 20);
            }
        }
    }

    /** The dark pause panel, centred, from MenuStyle.PANEL_TOP to PANEL_BOTTOM. */
    static void panel(Graphics g, int screenWidth) {
        int x = (screenWidth - MenuStyle.PANEL_W) / 2;
        int h = MenuStyle.PANEL_BOTTOM - MenuStyle.PANEL_TOP;
        g.setClip(0, 0, screenWidth, GameLib.getScreenHeight());
        g.setColor(MenuStyle.PANEL_BORDER);
        g.fillRect(x, MenuStyle.PANEL_TOP, MenuStyle.PANEL_W, h);
        int b = MenuStyle.PANEL_BORDER_W;
        g.setColor(MenuStyle.PANEL_FILL);
        g.fillRect(x + b, MenuStyle.PANEL_TOP + b, MenuStyle.PANEL_W - 2 * b, h - 2 * b);
    }

    /**
     * An options page: the entries from its top that fit between {@code top} and {@code bottom},
     * yellow section headers, label | value rows, buttons, and the arrows when there is more
     * ({@code downArrow} false: none at the bottom, where a notice is shown).
     */
    static void page(Graphics g, OptionsPage page, PortSettings values, boolean soundOn, int cx, int top,
            boolean downArrow, boolean upHeld, boolean downHeld) {
        int y = top + (page.moreAbove() ? MenuStyle.SCROLLED_GAP : 0);
        int end = page.end();
        for (int i = page.top(); i < end; i++) {
            int h = page.height(i);
            int line = y + h / 2 + 1;
            boolean selected = i == page.selected();
            boolean disabled = !page.enabled(i);
            switch (page.kind(i)) {
                case OptionsPage.HEADER:
                    text(g, page.label(i), cx, line, MenuStyle.PAL_YELLOW);
                    break;
                case OptionsPage.BUTTON:
                    button(g, page.label(i), cx, line, selected, disabled, false);
                    break;
                default:
                    int id = page.id(i);
                    row(g, page.label(i), values.value(id, soundOn), cx, line, selected, disabled, PortSettings.hasValue(id));
                    break;
            }
            y += h;
        }
        arrows(g, cx, MenuStyle.ARROW_UP_Y, MenuStyle.ARROW_DOWN_Y, page.moreAbove(), downArrow && page.moreBelow(), upHeld, downHeld);
    }

    /** QUICK OPTIONS in the pause panel: title, the rows, and "MORE IN MAIN MENU" in grey. */
    static void quick(Graphics g, OptionsPage page, PortSettings values, boolean soundOn, int cx) {
        text(g, MenuStyle.TITLE_QUICK, cx, MenuStyle.QUICK_TITLE_Y, MenuStyle.PAL_YELLOW);
        int y = MenuStyle.QUICK_FIRST_Y;
        for (int i = 0; i < page.count(); i++) {
            int id = page.id(i);
            row(g, page.label(i), values.value(id, soundOn), cx, y, i == page.selected(), !page.enabled(i), PortSettings.hasValue(id));
            y += MenuStyle.QUICK_PITCH;
        }
        text(g, MenuStyle.MORE_IN_MAIN_MENU, cx, y - MenuStyle.QUICK_PITCH / 2 + MenuStyle.QUICK_MORE_GAP + 8, MenuStyle.PAL_GREY);
    }

    /** A short notice in a small box near the bottom of the screen. */
    static void notice(Graphics g, String text, int screenWidth) {
        int w = Math.min(screenWidth - 4, 164);
        int x = (screenWidth - w) / 2;
        int y = MenuStyle.NOTICE_Y - MenuStyle.NOTICE_H / 2;
        g.setClip(0, 0, screenWidth, GameLib.getScreenHeight());
        g.setColor(MenuStyle.NOTICE_BORDER);
        g.fillRect(x, y, w, MenuStyle.NOTICE_H);
        g.setColor(MenuStyle.NOTICE_FILL);
        g.fillRect(x + 1, y + 1, w - 2, MenuStyle.NOTICE_H - 2);
        text(g, text, screenWidth >> 1, MenuStyle.NOTICE_Y + 1, MenuStyle.PAL_NORMAL);
    }
}
