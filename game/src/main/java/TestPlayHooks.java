import javax.microedition.lcdui.Graphics;
import unleashed.menus.MenuStyle;
import unleashed.menus.TestPlayMenu;

/**
 * PORT (stage editor, docs/EDITOR.md "Test-play"): what a test-play draws over the game. Game calls
 * these only while unleashed.stages.pack.StageOverride.testing(): outside a test-play nothing here runs.
 */
final class TestPlayHooks {
    private TestPlayHooks() {
    }

    /**
     * At the end of the level drawing (after ExtrasHooks.drawLevelOverlay): for the first seconds of the
     * test-play, once, a small notice at the bottom of the view saying how to get back to the editor
     * (unleashed.menus.TestPlayMenu.HINT), in the game's font with the NEW menus' notice colours.
     */
    static void drawHint() {
        if (!TestPlayMenu.hintShown(true, Game.extrasLevelTimeMs())) {
            return;
        }
        Sprite font = Game.fontSprites == null ? null : Game.fontSprites[0];
        if (font == null) {
            return;
        }
        Graphics g = GameLib.graphics;
        int width = GameLib.getScreenWidth();
        int w = Math.min(width - 4, 164);
        int h = MenuStyle.NOTICE_H;
        int x = (width - w) / 2;
        int y = Game.viewOffsetY + Game.viewHeight - h - 4;
        int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
        g.setClip(0, 0, width, GameLib.getScreenHeight());
        g.setColor(MenuStyle.NOTICE_BORDER);
        g.fillRect(x, y, w, h);
        g.setColor(MenuStyle.NOTICE_FILL);
        g.fillRect(x + 1, y + 1, w - 2, h - 2);
        font.setPalette(MenuStyle.PAL_NORMAL);
        font.drawString(g, TestPlayMenu.HINT, width >> 1, y + h / 2 + 1, 3);
        font.setPalette(0);
        g.setClip(cx, cy, cw, ch);
    }
}
