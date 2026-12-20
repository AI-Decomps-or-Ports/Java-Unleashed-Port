package unleashed.advance.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.microedition.lcdui.Graphics;
import unleashed.advance.stage.LevelTasks;
import unleashed.advance.stage.OriginalSprite;

/**
 * The level tasks' dialogs (Sonic and Chip talking), drawn like the original's task dialog
 * (Game.showTaskDialog, drawTaskDialogPanel): a rounded white box over the top of the screen,
 * 41 px high, the speaker's name and the text in capitals, two lines a page. Unlike the original
 * the play goes on underneath (the original stops the player and waits for 5 on each page, up to
 * 220 updates = 13.6 s): each page stays up for a reading time (1.5 s plus 50 ms a letter, at
 * most the original's wait) and the next one follows.
 */
final class TaskDialog {
    private final OriginalSprite font;
    private final List<String> pages = new ArrayList<String>();
    private final List<Integer> pageFrames = new ArrayList<Integer>();
    private final List<LevelTasks.Line> queue = new ArrayList<LevelTasks.Line>();
    private int page = -1, timer, width = 176;
    private LevelTasks.Line current;

    TaskDialog(OriginalSprite font) {
        this.font = font;
    }

    void add(List<LevelTasks.Line> lines) {
        queue.addAll(lines);
    }

    boolean showing() {
        return page >= 0 || !queue.isEmpty();
    }

    void clear() {
        queue.clear();
        pages.clear();
        pageFrames.clear();
        page = -1;
    }

    /** One update. */
    void step() {
        if (page < 0) {
            if (queue.isEmpty()) return;
            open(queue.remove(0));
            return;
        }
        if (++timer >= pageFrames.get(page)) {
            timer = 0;
            if (++page >= pages.size()) {
                page = -1;
                pages.clear();
                pageFrames.clear();
            }
        }
    }

    private void open(LevelTasks.Line l) {
        current = l;
        pages.clear();
        pageFrames.clear();
        String body = LevelTasks.text(l.textId), who = LevelTasks.text(l.speaker == LevelTasks.CHIP ? LevelTasks.TEXT_SPEAKER_CHIP
                : l.speaker == LevelTasks.EGGMAN ? LevelTasks.TEXT_SPEAKER_EGGMAN : LevelTasks.TEXT_SPEAKER_SONIC);
        if (body == null) return;
        // the original's colour codes: \4 speaker, \1 text
        String text = "\\4" + (who == null ? "" : who.toUpperCase(Locale.ROOT)) + " \\1" + body.toUpperCase(Locale.ROOT);
        String wrapped = font != null ? font.wrapText(text, width - 10) : text;
        String[] lines = wrapped.split("\n");
        int maxFrames = Math.max(1, l.waitTicks > 0 ? AdvanceStage.ticksToFrames(l.waitTicks) : 13 * 60);
        for (int i = 0; i < lines.length; i += 2) {
            String p = lines[i] + (i + 1 < lines.length ? "\n" + lines[i + 1] : "");
            // the speaker's colour carries over to a page that does not start with a code
            if (i > 0 && !p.startsWith("\\")) p = "\\1" + p;
            pages.add(p);
            int letters = p.replace("\\1", "").replace("\\4", "").length();
            pageFrames.add(Math.min(maxFrames, 90 + letters * 3));
        }
        page = pages.isEmpty() ? -1 : 0;
        timer = 0;
    }

    void draw(Graphics g, int w) {
        if (w != width) { // wrap again for the new width, at the same page
            width = w;
            if (page >= 0 && current != null) {
                int at = page, t = timer;
                open(current);
                page = Math.min(at, pages.size() - 1);
                timer = t;
            }
        }
        if (page < 0 || font == null) return;
        int x = 0, y = 3, h = 41;
        g.setClip(x, y, w, h);
        panel(g, x, y, w, h, 0x0000FF);
        panel(g, x + 1, y + 1, w - 3, h - 3, 0x000000);
        panel(g, x + 2, y + 2, w - 5, h - 5, 0xFFFFFF);
        int spacing = font.lineSpacing();
        font.setLineSpacing(spacing + 2);
        font.setPalette(1);
        font.drawString(g, pages.get(page), x + 6, y + 8, 20); // the original's anchor
        font.setLineSpacing(spacing);
        font.setPalette(0);
        g.setClip(0, 0, w, 220);
    }

    /** A filled box with rounded corners (Game.drawRoundedPanel's corner insets 5, 3, 2, 1, 1). */
    private static void panel(Graphics g, int x, int y, int w, int h, int color) {
        g.setColor(color);
        for (int row = 0; row < h; row++) {
            int r = Math.min(row, h - 1 - row);
            int inset = r == 0 ? 5 : r == 1 ? 3 : r == 2 ? 2 : r <= 4 ? 1 : 0;
            g.drawLine(x + inset, y + row, x + w - inset, y + row);
        }
    }
}
