package unleashed.pc;

import static unleashed.launcher.Ui.*;

import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import unleashed.launcher.BindTabs;
import unleashed.launcher.Launcher;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.launcher.Screens;
import unleashed.launcher.Ui;

/**
 * The PC's own launcher screens, in the launcher's look (palette, pixel font, bevels) but laid out
 * for a monitor and a mouse: the main menu (a menu down the side, a title area with the title picture
 * from the player's own 240x320 jar when there is one, and a news and version panel) and SETTINGS in
 * tabs, KEYBOARD and CONTROLLER among them (rebinding, the shared launcher's {@link BindTabs} pages).
 * The other screens are the shared ones in the desktop style (a key-hint bar instead of soft keys).
 */
final class PcScreens implements Screens {
    static final int TAB_DISPLAY = 0, TAB_SOUND = 1, TAB_CONTROLS = 2, TAB_KEYBOARD = 3, TAB_CONTROLLER = 4, TAB_GAME = 5,
            TAB_MENUS = 6, TAB_VERSION = 7, TAB_FILES = 8;
    static final String[] TABS = {"DISPLAY", "SOUND", "CONTROLS", "KEYBOARD", "CONTROLLER", "GAME", "MENUS", "VERSION", "FILES"};

    private final Launcher l;
    private final PcLauncher pc;
    private final Prefs prefs;
    private final Ui ui;
    int tab = TAB_DISPLAY;

    // KEYBOARD and CONTROLLER
    private PcKeyMap keyMap;
    private PadMap padMap;
    private BindTabs.KeyBinds keyBinds;
    private BindTabs.PadBinds padBinds;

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
        keyBinds = Bindings.keys(keyMap, this::saveBindings);
        padBinds = Bindings.pad(padMap, this::saveBindings);
    }

    /** The maps the pages show (tests). */
    PcKeyMap keyMap() {
        return keyMap;
    }

    PadMap padMap() {
        return padMap;
    }

    @Override
    public boolean draw(int screen) {
        switch (screen) {
            case Launcher.S_HOME: home(); return true;
            case Launcher.S_OPTIONS: settings(); return true;
            case Launcher.S_CONTROLS:
                // the old KEYS & BUTTONS screen: its pages are SETTINGS' KEYBOARD and CONTROLLER tabs now
                openTab(pc.padInUse() ? TAB_CONTROLLER : TAB_KEYBOARD);
                settings();
                return true;
            default: return false;
        }
    }

    @Override
    public boolean back(int screen) {
        if (screen == Launcher.S_OPTIONS || screen == Launcher.S_CONTROLS) {
            if (!l.binds.back()) l.screen = Launcher.S_HOME;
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
            case 3: openTab(pc.padInUse() ? TAB_CONTROLLER : TAB_KEYBOARD); break;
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

    /** Opens SETTINGS on tab {@code t}, the selection on it. */
    void openTab(int t) {
        l.binds.cancel();
        tab = t;
        l.screen = Launcher.S_OPTIONS;
        ui.focus = t;
    }

    private void settings() {
        l.binds.beginScreen();
        l.background();
        l.header("SETTINGS");
        float tx = 24, tw = 220, y = 80;
        int was = tab;
        // LB / RB, Page Up / Page Down: the previous / next tab, the selection on it (the tabs are the first widgets)
        if (ui.prevTab || ui.nextTab) {
            tab = (tab + (ui.nextTab ? 1 : TABS.length - 1)) % TABS.length;
            ui.prevTab = ui.nextTab = false;
            ui.focus = tab;
        }
        // the tabs down the side, 48 apart while they fit (eight do); more (a MENUS tab) come closer
        float pitch = tabPitch(TABS.length);
        for (int i = 0; i < TABS.length; i++) {
            boolean on = tab == i;
            if (tabButton(tx, y, tw, pitch - 8, TABS[i], on, tx + tw + 28)) tab = i;
            y += pitch;
        }
        boolean binds = tab == TAB_KEYBOARD || tab == TAB_CONTROLLER;
        float px = tx + tw + 28, pw = binds ? ui.vw - px - 24 : Math.min(700, ui.vw - px - 24);
        l.panel(px, 80, pw, 408);
        float rx = px + 30, rw = pw - 60, ry = 80 + 36;
        l.heading(rx, ry, TABS[tab]);
        ry += 30;
        if (tab != was) l.binds.cancel();
        switch (tab) {
            case TAB_DISPLAY: display(rx, ry, rw); break;
            case TAB_SOUND: sound(rx, ry, rw); break;
            case TAB_CONTROLS: controls(rx, ry, rw); break;
            case TAB_KEYBOARD: l.binds.keyboardPage(px + 20, ry - 2, pw - 40, 488 - 12 - (ry - 2), keyBinds); break;
            // (its help line ends above the panel's foot bar)
            case TAB_CONTROLLER: l.applyButtonStyle(); l.binds.controllerPage(px + 20, ry - 2, pw - 40, 488 - 22 - (ry - 2), padBinds); break;
            case TAB_GAME: game(rx, ry, rw); break;
            case TAB_MENUS: l.menuRows(rx, ry, rw, ROW); break; // MENUS, MENU BACKGROUND, MENU EFFECTS (the shared launcher's rows)
            case TAB_VERSION: version(rx, ry, rw); break;
            default: files(rx, ry, rw); break;
        }
        boolean waiting = l.binds.capturing();
        int sk = l.hints(waiting ? null : "NEXT TAB", waiting ? "CANCEL" : "BACK");
        if (sk == 1) {
            tab = (tab + 1) % TABS.length;
            l.binds.cancel();
        }
        if (sk == 2) back(Launcher.S_OPTIONS);
    }

    /** The tab column's pitch for {@code n} tabs: 48, or less so they end above the panel's foot (488). */
    static float tabPitch(int n) {
        return Math.min(48, (float) Math.floor((488 - 80 + 8) / (float) n));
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
        l.scalingChoice(x, y, w); // SHARP PIXELS (default) / SMOOTH / SOFT, as Android's
        y += ROW;
        l.pixelsChoice(x, y, w); // FILL (default) / WHOLE; greyed "SHARP ONLY" with SMOOTH or SOFT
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
        if (l.choice(x, y, w, "KEYBOARD KEYS", "CHANGE")) openTab(TAB_KEYBOARD);
        y += ROW;
        if (l.choice(x, y, w, "CONTROLLER BUTTONS", "CHANGE")) openTab(TAB_CONTROLLER);
        y += ROW;
        y = l.promptRows(x, y, w, ROW); // BUTTON PROMPTS, BUTTON STYLE (the shared launcher's rows)
        y += 10;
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
        // GAME holds only gameplay rows (as Android's): EXTRAS is on the main menu, WINDOW NOT ACTIVE on FILES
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
        l.stagesHeading(x, y, w);
        y += 30;
        l.stageToggles(x, y, w, ROW);
        y += 2 * ROW;
        l.backgroundScrollChoice(x, y, w); // BACKGROUND SCROLL: ORIGINAL / PARALLAX (the 240x320 art's backgrounds)
        y += ROW + 6;
        l.body(x, y, w, pc.hasHdJar()
                ? "CLASSIC is the 176x220 game (v1.2.9). MOBILE draws it with your 240x320 file's art (v1.2.5), and only MOBILE has these two stages."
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
        y += ROW;
        // the program's own behaviour (from GAME, which holds only gameplay rows; before that on SOUND)
        String L = PrefKeys.LAUNCHER;
        boolean pause = prefs.getBoolean(L, PcLauncher.PAUSE_INACTIVE, true), mute = prefs.getBoolean(L, PcLauncher.MUTE_INACTIVE, true);
        String bg = pause ? "PAUSE THE GAME" : mute ? "MUTE" : "KEEP PLAYING";
        if (l.choice(x, y, w, "WINDOW NOT ACTIVE", bg)) {
            // PAUSE (and mute the launcher) -> MUTE -> KEEP PLAYING -> PAUSE
            prefs.putBoolean(L, PcLauncher.PAUSE_INACTIVE, !pause && !mute);
            prefs.putBoolean(L, PcLauncher.MUTE_INACTIVE, pause || !mute);
        }
    }

    // ---------------- KEYBOARD and CONTROLLER ----------------

    boolean capturing() {
        return l.binds.capturing();
    }

    /**
     * A key from the keyboard, before the launcher's own keys. True if it was used here: while KEYBOARD
     * waits for a key it binds it (Esc cancels, Backspace / Delete clears the action); on KEYBOARD and
     * CONTROLLER Backspace / Delete clears the selected row (or the selected button on the picture).
     */
    boolean rawKey(int vk) {
        if (l.screen != Launcher.S_OPTIONS || l.modal != Launcher.M_NONE) return false;
        boolean clear = vk == KeyEvent.VK_BACK_SPACE || vk == KeyEvent.VK_DELETE;
        if (l.binds.capturingKey()) return l.binds.keyPressed(keyBinds, vk, vk == KeyEvent.VK_ESCAPE, clear);
        if (l.binds.capturingButton()) {
            if (vk == KeyEvent.VK_ESCAPE) l.binds.cancel();
            return true; // waiting for a controller button: the keyboard only cancels
        }
        if (clear && tab == TAB_KEYBOARD) return l.binds.clearSelected(keyBinds, null);
        if (clear && tab == TAB_CONTROLLER) return l.binds.clearSelected(null, padBinds);
        return false;
    }

    /** A controller button went down (Swing thread). True if it was used (binding). */
    boolean rawButton(String name) {
        if (l.screen != Launcher.S_OPTIONS || tab != TAB_CONTROLLER || l.modal != Launcher.M_NONE) return false;
        return l.binds.buttonPressed(padBinds, name);
    }

    private void saveBindings() {
        prefs.putString(PrefKeys.INPUT, PrefKeys.KEYMAP, keyMap.serialize());
        prefs.putString(PrefKeys.INPUT, PadMap.PREF_KEY, padMap.serialize());
    }
}
