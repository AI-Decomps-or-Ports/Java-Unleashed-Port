package unleashed.launcher;

import static unleashed.launcher.Ui.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller-friendly UPDATES screen (docs/UPDATES.md), using the launcher's palette and widgets. The
 * platform does the work ({@link Platform#checkForUpdates} ...) and reports through {@link #set}. Where
 * the platform installs in the app (Android) an available update can be downloaded and installed; on
 * the PC the screen shows the new version and opens its release page.
 */
public final class LauncherUpdates {
    public static final String AUTO_KEY = "automatic_update_checks";
    public enum State { IDLE, CHECKING, AVAILABLE, DOWNLOADING, READY, VERIFYING, INSTALLER }

    private final Launcher view;
    public State state = State.IDLE;
    public ReleaseUpdate.Release release;
    public String status = "Check for the latest public release.";
    public int progress;
    private int returnScreen;
    private int page;
    private ReleaseUpdate.Release laidOutRelease;
    private float laidOutWidth;
    private List<String> lines = new ArrayList<>();

    LauncherUpdates(Launcher view) {
        this.view = view;
    }

    /** AUTO CHECK AT START (on by default). */
    public boolean automatic() { return view.prefs.getBoolean(PrefKeys.LAUNCHER, AUTO_KEY, true); }

    public void open() {
        returnScreen = view.screen;
        view.screen = Launcher.S_UPDATES;
        view.ui.focus = -1;
    }

    void back() {
        if (state == State.CHECKING || state == State.DOWNLOADING || state == State.READY || state == State.VERIFYING) {
            view.platform.cancelUpdate();
        }
        view.screen = returnScreen;
        view.ui.focus = -1;
    }

    /** The platform reports a new state (UI thread). */
    public void set(State newState, ReleaseUpdate.Release selected, String message) {
        state = newState;
        status = message;
        if (release != selected) page = 0;
        release = selected;
        if (newState != State.DOWNLOADING) progress = 0;
    }

    /** Wrap even long unspaced words; no HTML/Markdown parsing or clickable remote content. */
    private void layoutNotes(float width) {
        if (release == laidOutRelease && width == laidOutWidth) return;
        laidOutRelease = release;
        laidOutWidth = width;
        lines = new ArrayList<>();
        page = 0;
        if (release == null) return;
        Ui ui = view.ui;
        for (String para : release.notes.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ", -1)) {
                String next = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && ui.textW(F_REG, 16, next, 0) > width) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (ui.textW(F_REG, 16, (line.length() == 0 ? "" : line + " ") + word, 0) <= width) {
                    if (line.length() > 0) line.append(' ');
                    line.append(word);
                    continue;
                }
                // A URL or long unbroken string must not overflow the note panel.
                if (line.length() > 0) line.append(' ');
                for (int i = 0; i < word.length();) {
                    int cp = word.codePointAt(i);
                    String nextChar = new String(Character.toChars(cp));
                    if (line.length() > 0 && ui.textW(F_REG, 16, line + nextChar, 0) > width) {
                        lines.add(line.toString());
                        line.setLength(0);
                    }
                    line.appendCodePoint(cp);
                    i += Character.charCount(cp);
                }
            }
            lines.add(line.toString());
        }
    }

    void draw() {
        Ui ui = view.ui;
        view.background();
        view.header("UPDATES");
        float w = Math.min(820, ui.vw - 72), x = (ui.vw - w) / 2;
        float rx = x + 30, rw = w - 60, y = 80;
        view.panel(x, y, w, 404);

        if (view.choice(rx, 114, rw, "AUTO CHECK AT START", automatic() ? "ON" : "OFF")) {
            boolean enabled = !automatic();
            view.prefs.putBoolean(PrefKeys.LAUNCHER, AUTO_KEY, enabled);
            view.platform.automaticUpdatesChanged(enabled);
        }

        boolean canCheck = state == State.IDLE || state == State.AVAILABLE || state == State.CHECKING;
        if (view.button(rx, 164, rw, 42, state == State.CHECKING ? "CHECKING..." : "CHECK FOR UPDATES",
                canCheck, false)) view.platform.checkForUpdates();
        float top = 220;
        if (release != null && (state == State.AVAILABLE || state == State.READY)) {
            // Remote tag cannot create a widget or action; clip only its display.
            ui.clip(rx, top, rw, 25);
            ui.text(F_BOLD, 16, rx, top, rgb(K_INK), "VERSION " + release.versionCode + "  /  " + release.tag, 0);
            ui.noclip();
            layoutNotes(rw - 4);
            final int perPage = 6;
            int pages = Math.max(1, (lines.size() + perPage - 1) / perPage);
            page = Math.min(page, pages - 1);
            ui.clip(rx, top + 25, rw, 120);
            for (int i = 0; i < perPage && page * perPage + i < lines.size(); i++) {
                ui.text(F_REG, 16, rx, top + 25 + i * 20, rgb(K_INK), lines.get(page * perPage + i), 0);
            }
            ui.noclip();
            if (pages > 1) {
                if (view.button(rx, 371, 100, 34, "< PREV", page > 0, false)) page--;
                String count = (page + 1) + " / " + pages;
                ui.text(F_REG, 16, ui.vw / 2 - ui.textW(F_REG, 16, count, 0) / 2, 378, rgb(K_INK), count, 0);
                if (view.button(rx + rw - 100, 371, 100, 34, "NEXT >", page + 1 < pages, false)) page++;
            }
            if (state == State.AVAILABLE && !view.platform.updatesInstallInApp()) {
                // the PC: the player downloads the new version from its release page
                if (view.button(rx, 414, rw, 42, "OPEN THE RELEASE PAGE")
                        && !view.platform.openUrl(ReleaseUpdate.releasePage(release))) {
                    view.toast("NO BROWSER: SEE THE RELEASES PAGE");
                }
            } else if (state == State.AVAILABLE) {
                String size = String.format(java.util.Locale.ROOT, "DOWNLOAD UPDATE (%.1f MB)", release.size / 1048576.0);
                if (view.button(rx, 414, rw, 42, size)) view.platform.downloadUpdate();
            } else {
                if (view.button(rx, 414, rw, 42, "INSTALL VERIFIED UPDATE")) view.platform.installUpdate();
            }
        } else {
            float statusHeight = view.body(rx, top, rw, status);
            if (state == State.IDLE) {
                view.body(rx, top + statusHeight + 20, rw, "Checks contact GitHub's public releases API. "
                        + "Turn automatic checks off to check only when you choose.");
            }
            if (state == State.DOWNLOADING) {
                float by = 340;
                ui.rect(rx - 2, by - 2, rw + 4, 24, rgb(K_NAVY));
                ui.rect(rx, by, rw, 20, rgb(K_AZURE_DK2));
                ui.rect(rx, by, rw * progress / 100f, 20, rgb(K_PINK));
                ui.text(F_BOLD, 16, rx, by + 26, rgb(K_INK), progress + "%", 0);
            }
        }
        if (view.softKeys(null, state == State.CHECKING || state == State.DOWNLOADING || state == State.VERIFYING
                ? "CANCEL" : "BACK") == 2) back();
    }
}
