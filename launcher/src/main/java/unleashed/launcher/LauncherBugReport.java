package unleashed.launcher;

import static unleashed.launcher.Ui.*;

import java.util.ArrayList;
import java.util.List;

/** REPORT BUG: a local preview of the exact body copied or placed in the GitHub issue URL. */
public final class LauncherBugReport {
    private static final float FONT_SIZE = 16, LINE_HEIGHT = 20;
    private int linesPerPage = 9;
    private final Launcher view;
    private BugReport report;
    private int from, page;
    private float wrapWidth;
    private List<String> lines;

    LauncherBugReport(Launcher view) {
        this.view = view;
    }

    /** Opens the screen (from screen {@code from}, where BACK returns) with a freshly collected report. */
    public void enter(int from) {
        this.from = from;
        report = view.platform.bugReport();
        page = 0;
        lines = null;
        view.ui.focus = 0;
        view.screen = Launcher.S_BUG_REPORT;
    }

    void back() {
        view.screen = from;
        view.ui.focus = 0;
        report = null;
        lines = null;
    }

    /**
     * Hard-wrap measured text, including long class names with no spaces. The underlying report
     * never changes when viewing pages; no clipping or silent omission of whole report lines.
     */
    private void wrap(float width) {
        if (lines != null && width == wrapWidth) return;
        wrapWidth = width;
        lines = new ArrayList<>();
        for (String line : report.body.split("\n", -1)) {
            String part = "";
            for (int i = 0; i < line.length(); i++) {
                String next = part + line.charAt(i);
                if (!part.isEmpty() && view.ui.textW(F_REG, FONT_SIZE, next, 0) > width) {
                    lines.add(part);
                    part = String.valueOf(line.charAt(i));
                } else {
                    part = next;
                }
            }
            lines.add(part);
        }
        page = Math.min(page, pages() - 1);
    }

    private int pages() {
        return Math.max(1, (lines.size() + linesPerPage - 1) / linesPerPage);
    }

    void draw() {
        // A View recreated while this screen was selected gets a fresh report, not a blank screen.
        if (report == null) {
            report = view.platform.bugReport();
            from = Launcher.S_HOME;
        }
        Ui ui = view.ui;
        view.background();
        view.header("REPORT BUG");
        float w = Math.min(1020, ui.vw - 60), x = (ui.vw - w) / 2, textX = x + 28;
        view.panel(x, 76, w, 400);
        view.heading(textX, 106, "REVIEW BEFORE SHARING");
        float noteH = ui.textWrap(F_REG, 14, textX, 130, w - 56, 17, rgb(K_INK),
                "No game files or saves. Open GitHub sends the text in a URL (may be saved in browser history). "
                        + "No issue is posted until you submit. Copy to edit first or if you lack access.", 0);
        float previewY = Math.max(192, 130 + noteH + 6);
        linesPerPage = Math.max(1, (int) ((372 - previewY) / LINE_HEIGHT));
        wrap(w - 56);
        page = Math.min(page, pages() - 1);
        int start = page * linesPerPage;
        for (int i = start; i < Math.min(lines.size(), start + linesPerPage); i++)
            ui.text(F_REG, FONT_SIZE, textX, previewY + (i - start) * LINE_HEIGHT, rgb(K_INK), lines.get(i), 0);

        float navY = 378, small = Math.min(130, (w - 100) / 3);
        // Keep both navigation buttons focusable on every page for stable D-pad positions.
        if (view.button(textX, navY, small, 34, "PREV") && page > 0) page--;
        if (view.button(x + w - 28 - small, navY, small, 34, "NEXT") && page + 1 < pages()) page++;
        String marker = "PAGE " + (page + 1) + "/" + pages();
        ui.text(F_BOLD, 16, ui.vw / 2 - ui.textW(F_BOLD, 16, marker, 1) / 2,
                navY + 7, rgb(K_INK), marker, 1);

        float actionW = Math.min(240, (w - 90) / 2);
        if (view.button(ui.vw / 2 - actionW - 12, 426, actionW, 40, "COPY")) {
            view.toast(view.platform.copyText(report.body) ? "REPORT COPIED" : "COPY FAILED");
        }
        if (view.button(ui.vw / 2 + 12, 426, actionW, 40, "OPEN GITHUB", report.url != null, false)) {
            if (!view.platform.openUrl(report.url)) view.toast("NO BROWSER: COPY THE REPORT INSTEAD");
        }
        // OR ASK ON OUR DISCORD and its button at the heading row's right (shorter where the row is short);
        // drawn after the screen's own buttons, so the selection still starts on PREV
        float cw = view.communityButtonW(), cx = x + w - 28 - cw, headEnd = textX + ui.textW(F_BOLD, 16, "REVIEW BEFORE SHARING", 0.5f) + 20;
        if (cx >= headEnd) {
            String ask = "OR ASK ON OUR DISCORD";
            if (cx - 12 - ui.textW(F_BOLD, 16, ask, 1) < headEnd) ask = "OR ASK US";
            if (cx - 12 - ui.textW(F_BOLD, 16, ask, 1) >= headEnd) {
                ui.text(F_BOLD, 16, cx - 12 - ui.textW(F_BOLD, 16, ask, 1), 106, rgb(K_INK), ask, 1);
            }
            view.communityButton(cx, 96, 32);
        }
        if (view.softKeys(null, "BACK") == 2) back();
    }
}
