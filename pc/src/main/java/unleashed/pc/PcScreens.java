package unleashed.pc;

import static unleashed.launcher.Ui.*;

import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import unleashed.launcher.Launcher;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.launcher.Screens;
import unleashed.launcher.Ui;

/**
 * The PC's own launcher screens, in the launcher's look (palette, pixel font, bevels) but laid out
 * for a monitor and a mouse: the main menu (a menu down the side, a title area with the title picture
 * from the player's own 240x320 jar when there is one, and a news and version panel), SETTINGS in
 * tabs, and KEYS & BUTTONS (rebinding the keyboard and controller). The other screens are the shared
 * ones in the desktop style (a key-hint bar instead of soft keys).
 */
final class PcScreens implements Screens {
    static final int TAB_DISPLAY = 0, TAB_SOUND = 1, TAB_CONTROLS = 2, TAB_GAME = 3, TAB_VERSION = 4, TAB_FILES = 5;
    static final String[] TABS = {"DISPLAY", "SOUND", "CONTROLS", "GAME", "VERSION", "FILES"};

    private final Launcher l;
    private final PcLauncher pc;
    private final Prefs prefs;
    private final Ui ui;
    int tab = TAB_DISPLAY;
    private int keysFrom = Launcher.S_HOME;

    // KEYS & BUTTONS
    private PcKeyMap keyMap;
    private PadMap padMap;
    /** The action (index in Bindings.ACTIONS) waiting for a key (or button), or -1. */
    private int captureKey = -1, captureButton = -1;
    /** Which cell has the focus after the last frame: action * 2 (+1 for the controller), or -1. */
    private int focusedCell = -1;

    PcScreens(Launcher l, PcLauncher pc) {
        this.l = l;
        this.pc = pc;
        this.prefs = l.prefs;
        this.ui = l.ui;
        reloadBindings();
    }

    void reloadBindings() {
        keyMap = PcKeyMap.parse(prefs.getString(PrefKeys.INPUT, PrefKeys.KEYMAP, null));
        padMap = PadMap.parse(prefs.getString(PrefKeys.INPUT, PadMap.PREF_KEY, null));
    }

    @Override
    public boolean draw(int screen) {
        switch (screen) {
            case Launcher.S_HOME: home(); return true;
            case Launcher.S_OPTIONS: settings(); return true;
            case Launcher.S_CONTROLS: keys(); return true;
            default: return false;
        }
    }

    @Override
    public boolean back(int screen) {
        if (screen == Launcher.S_OPTIONS) {
            l.screen = Launcher.S_HOME;
            return true;
        }
        if (screen == Launcher.S_CONTROLS) {
            if (capturing()) {
                captureKey = captureButton = -1;
            } else {
                l.screen = keysFrom;
            }
            return true;
        }
        return false;
    }

    // ---------------- main menu ----------------

    private void home() {
        l.background();
        l.header("MAIN MENU");
        float mx = 24, mw = Math.min(300, ui.vw * 0.34f), y = 80;
        String update = l.updates.release == null ? "UPDATES" : "UPDATE AVAILABLE";
        String[] items = {"PLAY", "SETTINGS", "EXTRAS", "CONTROLS", "CREDITS", update, "REPORT BUG", "QUIT"};
        for (int i = 0; i < items.length; i++) {
            float bh = i == 0 ? 52 : 38;
            if (l.button(mx, y, mw, bh, items[i], true, i == 0)) menu(i);
            y += bh + 8;
        }
        float ax = mx + mw + 28, aw = ui.vw - ax - 24;
        if (aw >= 220) {
            titleArea(ax, 80, aw, 176);
            newsPanel(ax, 272, aw, 216);
        }
        if (l.hints(null, "QUIT") == 2) l.requestQuit();
    }

    private void menu(int i) {
        switch (i) {
            case 0: pc.play(); break;
            case 1: l.screen = Launcher.S_OPTIONS; break;
            case 2: l.screen = Launcher.S_EXTRAS; break;
            case 3: openKeys(Launcher.S_HOME); break;
            case 4: l.screen = Launcher.S_CREDITS; break;
            case 5: l.updates.open(); break;
            case 6: l.bugReport.enter(Launcher.S_HOME); break;
            default: l.requestQuit(); break;
        }
    }

    /**
     * The title picture from the player's own 240x320 jar, scaled by a whole number of launcher pixels
     * (nearest neighbour), in a navy frame; without that jar, the name in the launcher's lettering.
     */
    private void titleArea(float x, float y, float w, float h) {
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgba(K_NIGHT, 150));
        BufferedImage img = pc.titleImage();
        if (img != null) {
            float unit = pc.unit(); // launcher pixels per virtual unit
            int s = (int) Math.floor(Math.min((w - 16) * unit / img.getWidth(), (h - 16) * unit / img.getHeight()));
            if (s >= 1) {
                float dw = img.getWidth() * s / unit, dh = img.getHeight() * s / unit;
                pc.gfx().drawImage(img, snap(x + (w - dw) / 2, unit), snap(y + (h - dh) / 2, unit), dw, dh);
                return;
            }
        }
        float tw = ui.textW(F_BOLD, 32, "SONIC UNLEASHED", 2);
        float size = tw <= w - 40 ? 32 : 16;
        tw = ui.textW(F_BOLD, size, "SONIC UNLEASHED", size == 32 ? 2 : 1);
        ui.outlined(F_BOLD, size, x + (w - tw) / 2, y + h / 2 - 40, rgb(K_TEXT_Y), "SONIC UNLEASHED", size == 32 ? 2 : 1, 2, 0x000000);
        String sub = "JAVA EDITION - PC";
        ui.outlined(F_BOLD, 16, x + (w - ui.textW(F_BOLD, 16, sub, 1)) / 2, y + h / 2 + 4, rgb(0xFFFFFF), sub, 1, 2, K_NAVY);
        String hint = "ADD YOUR 240x320 JAR IN SETTINGS > FILES FOR THE TITLE PICTURE";
        if (ui.textW(F_REG, 16, hint, 0) <= w - 24) {
            ui.text(F_REG, 16, x + (w - ui.textW(F_REG, 16, hint, 0)) / 2, y + h - 30, rgb(K_PALE), hint, 0);
        }
    }

    /** A position on a whole launcher pixel. */
    private static float snap(float v, float unit) {
        return Math.round(v * unit) / unit;
    }

    /**
     * NEWS: this build's version, and the latest release's tag and notes (plain text) as the update
     * check at start fetched them, kept for when the computer is offline; at its foot, the community's
     * DISCORD button (Links.DISCORD; it asks before opening the browser).
     */
    private void newsPanel(float x, float y, float w, float h) {
        l.panel(x, y, w, h);
        l.heading(x + 20, y + 34, "NEWS");
        String mine = "YOU HAVE " + PcMain.version().toUpperCase(Locale.ROOT);
        ui.text(F_BOLD, 16, x + w - 20 - ui.textW(F_BOLD, 16, mine, 0.5f), y + 34, rgb(K_NAVY), mine, 0.5f);
        float cw = l.communityButtonW(), cx = x + w - 20 - cw, cy = y + h - 74;
        l.communityButton(cx, cy, 32);
        for (String join : new String[] {"JOIN THE COMMUNITY", "COMMUNITY"}) {
            float jw = ui.textW(F_BOLD, 16, join, 1);
            if (x + 20 + jw + 12 > cx) continue;
            ui.text(F_BOLD, 16, x + 20, cy + 8, rgb(K_INK), join, 1);
            break;
        }
        PcNews n = pc.news();
        float ty = y + 60, tw = w - 40, bottom = cy - 6;
        String status;
        if (n.notes == null) {
            status = n.message;
            // whole lines only, never under the DISCORD row
            List<String> said = wrap(status, tw);
            int room = Math.max(1, (int) ((bottom - ty) / 20));
            for (int i = 0; i < Math.min(room, said.size()); i++) ui.text(F_REG, 16, x + 20, ty + i * 20, rgb(K_INK), said.get(i), 0);
            return;
        }
        String head = "LATEST: " + n.tag.toUpperCase(Locale.ROOT) + (n.checked == null ? "" : "  (" + n.checked + ")");
        ui.clip(x + 20, ty, tw, 22);
        ui.text(F_BOLD, 16, x + 20, ty, rgb(K_AZURE_DK2), head, 0.5f);
        ui.noclip();
        ty += 26;
        int lines = Math.max(1, (int) ((bottom - ty) / 20));
        List<String> wrapped = wrap(n.notes, tw);
        for (int i = 0; i < Math.min(lines, wrapped.size()); i++) {
            String line = wrapped.get(i);
            if (i == lines - 1 && wrapped.size() > lines) line = "... MORE ON UPDATES";
            ui.text(F_REG, 16, x + 20, ty + i * 20, rgb(K_INK), line, 0);
        }
    }

    private List<String> wrap(String notes, float width) {
        List<String> out = new java.util.ArrayList<>();
        for (String para : notes.split("\n")) {
            if (para.trim().isEmpty()) continue;
            String line = "";
            for (String word : para.trim().split(" +")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && ui.textW(F_REG, 16, next, 0) > width) {
                    out.add(line);
                    line = word;
                } else {
                    line = next;
                }
                while (ui.textW(F_REG, 16, line, 0) > width && line.length() > 1) {
                    int cut = line.length() - 1;
                    while (cut > 1 && ui.textW(F_REG, 16, line.substring(0, cut), 0) > width) cut--;
                    out.add(line.substring(0, cut));
                    line = line.substring(cut);
                }
            }
            if (!line.isEmpty()) out.add(line);
        }
        return out;
    }

    // ---------------- settings ----------------

    private void settings() {
        l.background();
        l.header("SETTINGS");
        float tx = 24, tw = 220, y = 80;
        // LB / RB, Page Up / Page Down: the previous / next tab, the selection on it (the tabs are the first widgets)
        if (ui.prevTab || ui.nextTab) {
            tab = (tab + (ui.nextTab ? 1 : TABS.length - 1)) % TABS.length;
            ui.prevTab = ui.nextTab = false;
            ui.focus = tab;
        }
        for (int i = 0; i < TABS.length; i++) {
            boolean on = tab == i;
            if (tabButton(tx, y, tw, 40, TABS[i], on, tx + tw + 28)) tab = i;
            y += 48;
        }
        float px = tx + tw + 28, pw = Math.min(700, ui.vw - px - 24);
        l.panel(px, 80, pw, 408);
        float rx = px + 30, rw = pw - 60, ry = 80 + 36;
        l.heading(rx, ry, TABS[tab]);
        ry += 30;
        switch (tab) {
            case TAB_DISPLAY: display(rx, ry, rw); break;
            case TAB_SOUND: sound(rx, ry, rw); break;
            case TAB_CONTROLS: controls(rx, ry, rw); break;
            case TAB_GAME: game(rx, ry, rw); break;
            case TAB_VERSION: version(rx, ry, rw); break;
            default: files(rx, ry, rw); break;
        }
        int sk = l.hints("NEXT TAB", "BACK");
        if (sk == 1) tab = (tab + 1) % TABS.length;
        if (sk == 2) l.screen = Launcher.S_HOME;
    }

    /**
     * A tab: a menu button. The open one is drawn pressed in (dark, yellow lettering, joined to the
     * panel by a strip); the yellow frame stays the keyboard and mouse focus only, so there is one on
     * screen.
     */
    private boolean tabButton(float x, float y, float w, float h, String label, boolean open, float panelX) {
        if (!open) return l.button(x, y, w, h, label);
        int s = ui.widget(x, y, w, h);
        if ((s & 1) != 0) {
            ui.rect(x - 8, y - 8, w + 16, h + 16, rgb(K_YELLOW));
            ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(K_NAVY));
        } else {
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        }
        float sx = x + w + ((s & 1) != 0 ? 8 : 2);
        ui.rect(sx, y + 8, panelX - sx, h - 16, rgb(K_NAVY));
        ui.rect(sx, y + 12, panelX - sx, h - 24, rgb(K_AZURE_DK2));
        ui.rect(x, y, w, h, rgb(K_NAVY));
        ui.rect(x + 4, y + 6, w - 4, h - 10, rgb(K_AZURE_DK2));
        float tw = ui.textW(F_BOLD, 16, label, 1);
        ui.outlined(F_BOLD, 16, x + (w - tw) / 2, y + (h - 16 * 1.1f) / 2 + 2, rgb(K_TEXT_Y), label, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    private static final float ROW = 46;

    private void display(float x, float y, float w) {
        String D = PrefKeys.DISPLAY;
        String mode = PcWindows.mode(prefs);
        if (l.choice(x, y, w, "SCREEN", PcWindows.label(mode))) {
            PcWindows.saveMode(prefs, PcWindows.nextMode(mode));
            pc.displayChanged();
        }
        y += ROW;
        String size = PcWindows.size(prefs);
        if (l.choice(x, y, w, "WINDOW SIZE", size.toUpperCase(Locale.ROOT))) {
            prefs.putString(D, PcWindows.SIZE, PcWindows.nextSize(size));
            pc.windowSizeChanged();
        }
        y += ROW;
        boolean vsync = prefs.getBoolean(D, PcWindows.VSYNC, true);
        if (l.choice(x, y, w, "V-SYNC (GAME)", vsync ? "ON" : "OFF")) prefs.putBoolean(D, PcWindows.VSYNC, !vsync);
        y += ROW;
        boolean whole = GameWindow.wholePixels(prefs); // FILL unless WHOLE was chosen
        if (l.choice(x, y, w, "PIXELS", whole ? "WHOLE (SHARPEST)" : "FILL")) prefs.putBoolean(D, PrefKeys.INTEGER_SCALE, !whole);
        y += ROW;
        boolean wide = prefs.getInt(D, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH) > PrefKeys.DEFAULT_WIDTH;
        if (l.choice(x, y, w, "WIDESCREEN", wide ? "ON" : "OFF")) {
            prefs.putInt(D, PrefKeys.WIDTH, wide ? PrefKeys.DEFAULT_WIDTH : pc.widescreenWidth());
        }
        y += ROW;
        int fps = prefs.getInt(D, PrefKeys.FPS, 60);
        if (l.choice(x, y, w, "FRAME RATE", fps <= 0 ? "ORIGINAL" : fps >= 100 ? "120 FPS" : "60 FPS")) {
            prefs.putInt(D, PrefKeys.FPS, fps <= 0 ? 60 : fps < 100 ? 120 : 0);
        }
    }

    /**
     * SOUND: the shared sound rows (MUSIC VOLUME, MUSIC SOUND, LAUNCHER MUSIC, MENU MUSIC, the extra
     * SOUND EFFECTS and their volume, as Android's OPTIONS > SOUND), then the output. Rows 44 apart, so
     * seven fit the panel.
     */
    private void sound(float x, float y, float w) {
        y = l.soundRows(x, y, w, 44);
        String L = PrefKeys.LAUNCHER;
        String out = prefs.getString(L, PcLauncher.OUTPUT, "");
        String shown = out.isEmpty() ? "SYSTEM DEFAULT" : out.toUpperCase(Locale.ROOT);
        if (shown.length() > 26) shown = shown.substring(0, 25) + "...";
        if (l.choice(x, y, w, "OUTPUT", shown)) {
            List<String> outs = PcAudio.outputs();
            if (outs.isEmpty()) {
                l.toast("NO OTHER SOUND OUTPUTS FOUND");
            } else {
                int i = outs.indexOf(out);
                String next = i + 1 >= outs.size() ? "" : outs.get(i + 1);
                prefs.putString(L, PcLauncher.OUTPUT, next);
                pc.outputChanged();
            }
        }
    }

    private void controls(float x, float y, float w) {
        boolean pad = prefs.getBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, true);
        if (l.choice(x, y, w, "CONTROLLER", pad ? "ON" : "OFF")) prefs.putBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, !pad);
        y += ROW;
        if (l.choice(x, y, w, "KEYS & BUTTONS", "CHANGE")) openKeys(Launcher.S_OPTIONS);
        y += ROW + 10;
        l.body(x, y, w, "The keyboard and controller work in the menus and in the game. In the game: Esc pauses, "
                + "F11 or Alt+Enter switches fullscreen, F12 saves a screenshot.");
    }

    private void game(float x, float y, float w) {
        boolean advance = PrefKeys.advance(prefs);
        if (l.choice(x, y, w, "GAMEPLAY", advance ? "ADVANCE (EXPERIMENTAL)" : "CLASSIC")) {
            prefs.putString(PrefKeys.GAMEPLAY, PrefKeys.MODE, advance ? PrefKeys.CLASSIC : PrefKeys.ADVANCE);
            l.toast(!advance ? "DAY STAGES: ADVANCE ENGINE" : "CLASSIC: THE ORIGINAL GAME");
        }
        y += ROW;
        boolean fastDash = prefs.getBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, false);
        if (l.choice(x, y, w, "FAST SPIN DASH", fastDash ? "ON" : "OFF")) {
            prefs.putBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, !fastDash);
        }
        y += ROW;
        l.gameOptionRows(x, y, w, ROW); // RING LOSS, DROWN WARNING (the shared launcher's rows)
        y += 2 * ROW;
        if (l.choice(x, y, w, "EXTRAS", "OPEN")) l.screen = Launcher.S_EXTRAS;
        y += ROW;
        boolean inGame = PrefKeys.settingsInGame(prefs);
        if (l.choice(x, y, w, "MENUS", inGame ? "NEW" : "ORIGINAL")) {
            prefs.putBoolean(PrefKeys.ENHANCE, PrefKeys.SETTINGS_IN_GAME, !inGame);
            l.toast(!inGame ? PrefKeys.MENUS_NEW_TOAST : PrefKeys.MENUS_ORIGINAL_TOAST);
        }
        y += ROW;
        // (it was on SOUND, which now has the sound rows Android has)
        String L = PrefKeys.LAUNCHER;
        boolean pause = prefs.getBoolean(L, PcLauncher.PAUSE_INACTIVE, true), mute = prefs.getBoolean(L, PcLauncher.MUTE_INACTIVE, true);
        String bg = pause ? "PAUSE THE GAME" : mute ? "MUTE" : "KEEP PLAYING";
        if (l.choice(x, y, w, "WINDOW NOT ACTIVE", bg)) {
            // PAUSE (and mute the launcher) -> MUTE -> KEEP PLAYING -> PAUSE
            prefs.putBoolean(L, PcLauncher.PAUSE_INACTIVE, !pause && !mute);
            prefs.putBoolean(L, PcLauncher.MUTE_INACTIVE, pause || !mute);
        }
    }

    /**
     * VERSION: CLASSIC (176x220, v1.2.9) / MOBILE (240x320, v1.2.5), the HUD, the 240x320 build's stages under
     * them and BACKGROUND SCROLL. The rows are the shared launcher's.
     */
    private void version(float x, float y, float w) {
        l.versionChoice(x, y, w);
        y += ROW;
        l.hudChoice(x, y, w);
        y += ROW + 4;
        l.heading(x, y, "240x320 STAGES");
        y += 30;
        l.stageToggles(x, y, w, ROW);
        y += 2 * ROW;
        l.backgroundScrollChoice(x, y, w); // BACKGROUND SCROLL: ORIGINAL / PARALLAX (the 240x320 art's backgrounds)
        y += ROW + 6;
        l.body(x, y, w, pc.hasHdJar()
                ? "CLASSIC is the 176x220 game (v1.2.9). MOBILE draws it with your 240x320 file's art (v1.2.5); its stages need MOBILE."
                : "MOBILE and the 240x320 stages need your own 240x320 game file: add it in FILES, or choose one of these rows.");
    }

    private void files(float x, float y, float w) {
        boolean hasHd = pc.hasHdJar();
        if (l.choice(x, y, w, "240x320 JAR (MOBILE)", hasHd ? "FORGET" : "ADD")) {
            if (hasHd) l.modal = Launcher.M_FORGET_ART;
            else pc.chooseHdJar();
        }
        y += ROW;
        if (l.choice(x, y, w, "GAME DATA", "FORGET")) l.modal = Launcher.M_FORGET;
        y += ROW;
        if (l.choice(x, y, w, "SAVES AND SETTINGS", "BACK UP")) pc.exportSaves();
        y += ROW;
        if (l.choice(x, y, w, "SAVES AND SETTINGS", "RESTORE")) pc.importSaves();
        y += ROW;
        int scale = Math.max(1, Math.min(4, prefs.getInt(PrefKeys.LAUNCHER, PcLauncher.SCREENSHOT_SCALE, 2)));
        if (l.choice(x, y, w, "F12 SCREENSHOT SIZE", scale + "X")) {
            prefs.putInt(PrefKeys.LAUNCHER, PcLauncher.SCREENSHOT_SCALE, scale % 4 + 1);
        }
        y += ROW;
        if (l.choice(x, y, w, "SCREENSHOTS FOLDER", "OPEN")) pc.openScreenshots();
    }

    // ---------------- KEYS & BUTTONS ----------------

    private void openKeys(int from) {
        keysFrom = from;
        note = null;
        reloadBindings();
        captureKey = captureButton = -1;
        l.screen = Launcher.S_CONTROLS;
        ui.focus = 0;
    }

    private static final float CAPTURE_W = 560, CAPTURE_H = 150, CAPTURE_Y = 190;
    private String note;
    private long noteUntil;

    boolean capturing() {
        return captureKey >= 0 || captureButton >= 0;
    }

    private void keys() {
        l.background();
        l.header("KEYS & BUTTONS");
        float w = Math.min(980, ui.vw - 48), x = (ui.vw - w) / 2, y = 76;
        l.panel(x, y, w, 416);
        float ax = x + 24, kx = x + w * 0.34f, cx = x + w * 0.72f, kw = cx - kx - 12, cw = x + w - 24 - cx;
        float ry = y + 30;
        l.heading(ax, ry, "ACTION");
        l.heading(kx, ry, "KEYBOARD");
        l.heading(cx, ry, "CONTROLLER");
        ry += 26;
        int focused = -1;
        boolean inert = capturing();
        for (int i = 0; i < Bindings.ACTIONS.length; i++) {
            float rowY = ry + i * 28;
            ui.rect(ax - 6, rowY - 3, w - 36, 27, rgb(i % 2 == 0 ? 0xC8F4FF : K_PALE));
            pc.fine().text(F_BOLD, ax, rowY - 3, 27, Bindings.NAMES[i], K_INK, -1, null);
            int midp = Bindings.ACTIONS[i];
            int k = cell(kx, rowY - 2, kw, 24, Bindings.keysText(keyMap, midp), captureKey == i);
            int c = cell(cx, rowY - 2, cw, 24, Bindings.buttonsText(padMap, midp), captureButton == i);
            if (inert) continue; // waiting for a key: the cells don't react
            if ((k & 1) != 0) focused = i * 2;
            if ((c & 1) != 0) focused = i * 2 + 1;
            if ((k & 2) != 0) startCapture(i, false);
            if ((c & 2) != 0) startCapture(i, true);
        }
        focusedCell = focused;
        String alt = capturing() ? null : "RESTORE DEFAULTS";
        int sk = l.hints(alt, capturing() ? "CANCEL" : "BACK");
        if (sk == 1) {
            l.confirm("RESTORE THE DEFAULTS?", "Every key and controller button goes back to how it was at first.",
                    "RESTORE", "NO", this::restoreDefaults);
        }
        if (sk == 2) back(Launcher.S_CONTROLS);
        float helpY = ry + Bindings.ACTIONS.length * 28 + 6;
        // the small list lettering is drawn over the picture: a dialog on top hides and dims it
        if (capturing()) pc.fine().cover((ui.vw - CAPTURE_W) / 2, CAPTURE_Y, CAPTURE_W, CAPTURE_H, 140);
        else if (l.modal != Launcher.M_NONE) pc.fine().cover((ui.vw - 620) / 2, (540 - 300) / 2, 620, 300, 170);
        String n = note();
        if (capturing()) captureOverlay();
        else if (n != null) ui.outlined(F_BOLD, 16, x + 24, helpY - 1, rgb(K_TEXT_Y), n, 0.5f, 2, K_NAVY);
        else ui.text(F_REG, 16, x + 24, helpY, rgb(K_INK), "CLICK OR ENTER: ADD A KEY OR BUTTON. BACKSPACE: CLEAR.", 0);
    }

    /**
     * A short notice on the keys screen ("Z MOVED FROM UP / JUMP"). It takes the place of the help
     * line for a few seconds, so it never covers a row.
     */
    private void note(String text) {
        note = text;
        noteUntil = System.currentTimeMillis() + 3000;
    }

    private String note() {
        return note != null && System.currentTimeMillis() < noteUntil ? note : null;
    }

    /** One binding cell; returns the widget state (bit 1 selected, bit 2 chosen). */
    private int cell(float x, float y, float w, float h, String text, boolean waiting) {
        int s = ui.widget(x, y, w, h);
        boolean sel = (s & 1) != 0 || waiting;
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(sel ? K_YELLOW : K_NAVY));
        ui.rect(x, y, w, h, rgb(K_AZURE));
        ui.rect(x, y + h - 6, w, 6, rgb(K_AZURE_DK));
        String shown = waiting ? "..." : fit(text, w - 16);
        pc.fine().text(F_BOLD, x + 8, y, h - 6, shown, waiting ? K_TEXT_Y : 0xFFFFFF, K_NAVY,
                new java.awt.geom.Rectangle2D.Float(x + 4, y, w - 8, h));
        return s;
    }

    /** A list "A, B, C" that fits in width w: whole names only, then "+N" for the rest. */
    private String fit(String list, float w) {
        FineText fine = pc.fine();
        if (fine.width(F_BOLD, list) <= w) return list;
        String[] parts = list.split(", ");
        for (int keep = parts.length - 1; keep > 0; keep--) {
            String t = String.join(", ", java.util.Arrays.copyOf(parts, keep)) + " +" + (parts.length - keep);
            if (fine.width(F_BOLD, t) <= w) return t;
        }
        String count = parts.length + (parts.length == 1 ? " KEY" : " KEYS");
        return fine.width(F_BOLD, parts[0]) <= w ? parts[0] : count;
    }

    private void startCapture(int action, boolean button) {
        captureKey = button ? -1 : action;
        captureButton = button ? action : -1;
    }

    private void captureOverlay() {
        ui.rect(0, -ui.top, ui.vw, 500 + 2 * ui.top, rgba(K_NIGHT, 140)); // all but the bottom bar
        float w = CAPTURE_W, h = CAPTURE_H, x = (ui.vw - w) / 2, y = CAPTURE_Y;
        l.panel(x, y, w, h);
        int a = captureKey >= 0 ? captureKey : captureButton;
        l.headingC(ui.vw / 2, y + 40, (captureKey >= 0 ? "PRESS A KEY FOR " : "PRESS A CONTROLLER BUTTON FOR ") + Bindings.NAMES[a]);
        String t = "ESC: CANCEL   BACKSPACE: CLEAR THIS ACTION";
        ui.text(F_REG, 16, (ui.vw - ui.textW(F_REG, 16, t, 0)) / 2, y + 80, rgb(K_INK), t, 0);
        String n = note();
        if (n != null) ui.outlined(F_BOLD, 16, (ui.vw - ui.textW(F_BOLD, 16, n, 0.5f)) / 2, y + 106, rgb(K_TEXT_Y), n, 0.5f, 2, K_NAVY);
    }

    /**
     * A key from the keyboard, before the launcher's own keys. True if it was used here: while waiting
     * for a key (or button) it binds, clears or cancels; on this screen Backspace / Delete clears the
     * selected cell.
     */
    boolean rawKey(int vk) {
        if (l.screen != Launcher.S_CONTROLS || l.modal != Launcher.M_NONE) return false;
        boolean clear = vk == KeyEvent.VK_BACK_SPACE || vk == KeyEvent.VK_DELETE;
        if (captureKey >= 0) {
            int midp = Bindings.ACTIONS[captureKey];
            if (vk == KeyEvent.VK_ESCAPE) {
                captureKey = -1;
            } else if (clear) {
                Bindings.clearKeys(keyMap, midp);
                saveBindings();
                captureKey = -1;
            } else {
                String from = Bindings.bindKey(keyMap, vk, midp);
                if (from == null) {
                    note(Bindings.keyName(vk) + " IS KEPT FOR THE PROGRAM");
                    return true;
                }
                saveBindings();
                if (!from.isEmpty()) note(Bindings.keyName(vk) + " MOVED FROM " + from);
                captureKey = -1;
            }
            return true;
        }
        if (captureButton >= 0) {
            if (vk == KeyEvent.VK_ESCAPE) captureButton = -1;
            else if (clear) {
                Bindings.clearButtons(padMap, Bindings.ACTIONS[captureButton]);
                saveBindings();
                captureButton = -1;
            }
            return true;
        }
        if (clear && focusedCell >= 0) {
            int midp = Bindings.ACTIONS[focusedCell / 2];
            if (focusedCell % 2 == 0) Bindings.clearKeys(keyMap, midp);
            else Bindings.clearButtons(padMap, midp);
            saveBindings();
            note("CLEARED");
            return true;
        }
        return false;
    }

    /** A controller button went down (Swing thread). True if it was used (binding). */
    boolean rawButton(String name) {
        if (captureButton < 0 || l.screen != Launcher.S_CONTROLS) return false;
        String from = Bindings.bindButton(padMap, name, Bindings.ACTIONS[captureButton]);
        saveBindings();
        if (!from.isEmpty()) note(name + " MOVED FROM " + from);
        captureButton = -1;
        return true;
    }

    private void saveBindings() {
        prefs.putString(PrefKeys.INPUT, PrefKeys.KEYMAP, keyMap.serialize());
        prefs.putString(PrefKeys.INPUT, PadMap.PREF_KEY, padMap.serialize());
    }

    private void restoreDefaults() {
        prefs.remove(PrefKeys.INPUT, PrefKeys.KEYMAP);
        prefs.remove(PrefKeys.INPUT, PadMap.PREF_KEY);
        reloadBindings();
        note("DEFAULT KEYS AND BUTTONS");
    }

}
