package unleashed.launcher;

import static unleashed.launcher.Ui.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * The KEYBOARD and CONTROLLER settings pages (docs/KEYS.md): the game's actions with what is bound to
 * them, drawn with the port's own button art ({@link PromptSheet}): key caps for the keyboard, button
 * glyphs for the controller, and on CONTROLLER a pixel-art controller with each button's action
 * labelled around it. Shared by the PC's SETTINGS (both pages) and Android's OPTIONS (CONTROLLER).
 *
 * <p>Binding works as on the PC's old KEYS & BUTTONS screen: choose an action, then press a key (or a
 * controller button); a key or button already in use moves to the new action and a notice says from
 * where. On CONTROLLER a button on the picture can be chosen first, then the action it should do.
 * The platform says what is bound and stores changes through {@link KeyBinds} and {@link PadBinds},
 * and hands raw presses over while a page waits for one ({@link #keyPressed}, {@link #buttonPressed}).
 */
public final class BindTabs {
    /** The game's actions (MIDP key codes) the pages list, and their names. */
    public static final int[] ACTIONS = {50, 56, 52, 54, 53, 49, 51, 55, 57, -6, -7};
    public static final String[] NAMES = {"UP / JUMP", "DOWN / CROUCH", "LEFT", "RIGHT", "BOOST / ATTACK / OK",
        "JUMP UP-LEFT", "JUMP UP-RIGHT", "CROUCH LEFT", "CROUCH RIGHT", "SELECT", "PAUSE / BACK"};
    /** The names in CONTROLLER's list (two columns), and on the labels around the controller. */
    public static final String[] MID = {"JUMP", "CROUCH", "LEFT", "RIGHT", "BOOST / OK", "JUMP LEFT", "JUMP RIGHT",
        "CROUCH LEFT", "CROUCH RIGHT", "SELECT", "PAUSE / BACK"};
    public static final String[] SHORT = {"JUMP", "CROUCH", "LEFT", "RIGHT", "BOOST", "JUMP L", "JUMP R",
        "CROUCH L", "CROUCH R", "SELECT", "PAUSE"};

    /** Controller buttons by name (the PC's PadMap names; Android maps its key codes to them). */
    public static final String[] PAD = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "START", "BACK",
        "UP", "DOWN", "LEFT", "RIGHT"};
    /** The same buttons in the PlayStation-style art. */
    static final String[] PAD_PS = {"CROSS", "CIRCLE", "SQUARE", "TRIANGLE", "L1", "R1", "L2", "R2", "OPTIONS", "SHARE",
        "UP", "DOWN", "LEFT", "RIGHT"};

    public static final int STYLE_XBOX = 0, STYLE_PLAYSTATION = 1;

    /** The keyboard's bindings (the PC). Changes are saved by the implementation. */
    public interface KeyBinds {
        /** The keys (platform key codes) bound to {@code midp}. */
        List<Integer> keys(int midp);

        /** The key's prompt name for its cap: "SPACE", "A", "F5", "UP", "NUM5", ";". */
        String glyphName(int code);

        /** The key's name in words, for notices ("SPACE"). */
        String keyName(int code);

        /** Binds; returns null if the key can't be bound (kept for the program), "" if it was free, else the action it left. */
        String bind(int code, int midp);

        void clear(int midp);

        void reset();
    }

    /** The controller's bindings, by {@link #PAD} name. Changes are saved by the implementation. */
    public interface PadBinds {
        /** The action (MIDP code) of {@code button}, 0 for none. */
        int get(String button);

        /** Sets {@code button}'s action (0: none). */
        void put(String button, int midp);

        void reset();
    }

    private final Launcher l;
    private final Ui ui;
    /** The action (index in ACTIONS) waiting for a key or a button, or -1; which of the two. */
    int capture = -1;
    boolean captureKeys;
    /** CONTROLLER: the button chosen on the picture, waiting for its action; null if none. */
    String pickFor;
    private String lit;
    private long litUntil;
    /** The row (KEYBOARD, CONTROLLER) or picture label (CONTROLLER, "pad:NAME") with the selection. */
    private int focusedRow = -1;
    private String focusedButton;
    private boolean madeInert;
    /** A short notice ("Z MOVED FROM UP / JUMP"), its shorter form, and until when it shows. */
    private String noteText, noteShort;
    private long noteUntil;
    private int style = STYLE_XBOX;

    BindTabs(Launcher l) {
        this.l = l;
        this.ui = l.ui;
    }

    // ---------------- names ----------------

    /** Index of {@code midp} in {@link #ACTIONS}, or -1. */
    public static int index(int midp) {
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i] == midp) return i;
        return -1;
    }

    /** The name of the action a MIDP code belongs to ("KEYPAD 0" for the ones not listed). */
    public static String actionName(int midp) {
        int i = index(midp);
        if (i >= 0) return NAMES[i];
        if (midp >= 48 && midp <= 57) return "KEYPAD " + (midp - 48);
        return midp == 42 ? "KEYPAD *" : midp == 35 ? "KEYPAD #" : "KEY " + midp;
    }

    /** The art's name for controller button {@code b} in {@code style}: "pad:A", "pad-ps:CROSS", "pad:LS". */
    public static String padGlyph(String b, int style) {
        if (style == STYLE_PLAYSTATION) {
            for (int i = 0; i < PAD.length; i++) if (PAD[i].equals(b)) return "pad-ps:" + PAD_PS[i];
            return "pad-ps:" + b;
        }
        return "pad:" + b;
    }

    /**
     * The button style the pages draw (STYLE_XBOX by default). The launcher sets it from BUTTON STYLE
     * before it draws CONTROLLER ({@link Launcher#applyButtonStyle}): XBOX, PLAYSTATION, or with AUTO the
     * controller used last (or connected) as the platform tells.
     */
    public void setStyle(int s) {
        style = s == STYLE_PLAYSTATION ? s : STYLE_XBOX;
    }

    public int style() {
        return style;
    }

    /** The buttons bound to {@code midp}, the D-pad first for moving. */
    static List<String> buttons(PadBinds b, int midp) {
        List<String> r = new ArrayList<String>();
        boolean move = midp == 52 || midp == 54 || midp == 56 || midp == 50;
        if (move) for (int i = 10; i < PAD.length; i++) if (b.get(PAD[i]) == midp) r.add(PAD[i]);
        for (int i = 0; i < PAD.length; i++) if (b.get(PAD[i]) == midp && !(move && i >= 10)) r.add(PAD[i]);
        return r;
    }

    /**
     * The keys of {@code midp} in the order they're shown: arrows first for moving, then Space / Enter /
     * Esc, letters, other named keys, the digit row, the numpad.
     */
    static List<Integer> sortedKeys(final KeyBinds b, final int midp) {
        List<Integer> r = new ArrayList<Integer>(b.keys(midp));
        Collections.sort(r, new Comparator<Integer>() {
            @Override
            public int compare(Integer x, Integer y) {
                String a = b.glyphName(x), c = b.glyphName(y);
                int d = rank(a, midp) - rank(c, midp);
                return d != 0 ? d : a.compareTo(c);
            }
        });
        return r;
    }

    static int rank(String k, int midp) {
        boolean arrow = k.equals("UP") || k.equals("DOWN") || k.equals("LEFT") || k.equals("RIGHT");
        if (arrow) return midp == 52 || midp == 54 || midp == 56 || midp == 50 ? -1 : 1;
        if (k.equals("SPACE") || k.equals("ENTER") || k.equals("ESC")) return 0;
        if (k.length() == 1 && k.charAt(0) >= 'A' && k.charAt(0) <= 'Z') return 2;
        if (k.length() == 1 && k.charAt(0) >= '0' && k.charAt(0) <= '9') return 4;
        if (k.startsWith("NUM")) return 5;
        return 3;
    }

    // ---------------- state ----------------

    /** True while a page waits for a key or a button. */
    public boolean capturing() {
        return capture >= 0;
    }

    /** True while the keyboard page waits for a key. */
    public boolean capturingKey() {
        return capture >= 0 && captureKeys;
    }

    /** True while the controller page waits for a button. */
    public boolean capturingButton() {
        return capture >= 0 && !captureKeys;
    }

    /** The action waiting (index in ACTIONS), or -1. */
    public int captureAction() {
        return capture;
    }

    /** Starts waiting for a key ({@code keys}) or a controller button for action {@code i} (tests, screens). */
    public void startCapture(int i, boolean keys) {
        capture = i;
        captureKeys = keys;
        pickFor = null;
    }

    /** Stops waiting, and forgets a chosen button. */
    public void cancel() {
        capture = -1;
        pickFor = null;
    }

    /** BACK on a page: stops waiting (true), or false when there was nothing to stop. */
    public boolean back() {
        if (capture >= 0 || pickFor != null) {
            cancel();
            return true;
        }
        return false;
    }

    /** CONTROLLER: the button chosen on the picture, waiting for an action; null if none. */
    public String pickedButton() {
        return pickFor;
    }

    /**
     * Call first in a frame that draws a page: while a key or button is awaited, everything but the
     * waiting panel ignores input (the tabs too).
     */
    public void beginScreen() {
        madeInert = capture >= 0 && !ui.inert;
        if (madeInert) ui.inert = true;
    }

    private long now() {
        return l.platform.uptimeMillis();
    }

    /**
     * Shows a notice for a few seconds in the place of the page's help line (and in the waiting panel),
     * so it never covers a row: {@code shorter} is used where {@code text} doesn't fit (null: cut it).
     */
    void note(String text, String shorter) {
        noteText = text;
        noteShort = shorter;
        noteUntil = now() + 3000;
    }

    /** The notice showing now, or null. */
    public String note() {
        return noteText != null && now() < noteUntil ? noteText : null;
    }

    /** An action's short name for its full one ("UP / JUMP" to "JUMP"). */
    static String shortOf(String name) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(name)) return SHORT[i];
        return name;
    }

    /**
     * Draws the notice (if one shows) in yellow on the line at {@code x, y}, {@code w} wide and {@code h}
     * high, the shorter form or a cut one where the full one doesn't fit. True if it drew one.
     */
    private boolean drawNote(float x, float y, float w, float h) {
        String n = note();
        if (n == null) return false;
        if (ui.textW(F_BOLD, 16, n, 0) > w && noteShort != null) n = noteShort;
        while (n.length() > 1 && ui.textW(F_BOLD, 16, n, 0) > w) n = n.substring(0, n.length() - 1);
        ui.outlined(F_BOLD, 16, x, mid(y, h), rgb(K_TEXT_Y), n, 0, 2, K_NAVY);
        return true;
    }

    // ---------------- raw input from the platform ----------------

    /**
     * A key went down while KEYBOARD waits ({@code cancel}: the platform's cancel key, Esc; {@code clear}:
     * Backspace / Delete). True if it was used.
     */
    public boolean keyPressed(KeyBinds b, int code, boolean cancel, boolean clear) {
        if (!capturingKey()) return false;
        int midp = ACTIONS[capture];
        if (cancel) {
            capture = -1;
        } else if (clear) {
            b.clear(midp);
            capture = -1;
            note("CLEARED " + NAMES[index(midp)], "CLEARED " + SHORT[index(midp)]);
        } else {
            String from = b.bind(code, midp);
            if (from == null) {
                note(b.keyName(code) + " IS KEPT FOR THE PROGRAM", b.keyName(code) + " IS THE PROGRAM'S");
                return true;
            }
            capture = -1;
            if (!from.isEmpty()) note(b.keyName(code) + " MOVED FROM " + from, b.keyName(code) + " MOVED FROM " + shortOf(from));
        }
        return true;
    }

    /**
     * A controller button went down. While CONTROLLER waits it is bound (true); otherwise it only lights
     * up on the picture (false: the launcher may use it to move around).
     */
    public boolean buttonPressed(PadBinds b, String name) {
        if (!capturingButton()) {
            lit = name;
            litUntil = now() + 700;
            return false;
        }
        int midp = ACTIONS[capture];
        String from = bindButton(b, name, midp);
        capture = -1;
        if (!from.isEmpty()) note(name + " MOVED FROM " + from, name + " MOVED FROM " + shortOf(from));
        return true;
    }

    /** Binds {@code button} to {@code midp}; returns the action it was taken from, or "". */
    public static String bindButton(PadBinds b, String button, int midp) {
        int old = b.get(button);
        b.put(button, midp);
        return old == 0 || old == midp ? "" : actionName(old);
    }

    /** Clears every button of {@code midp}. */
    public static void clearButtons(PadBinds b, int midp) {
        for (String n : PAD) if (b.get(n) == midp) b.put(n, 0);
    }

    /** CONTROLLER is waiting: clears the waiting action's buttons (the waiting panel's CLEAR). */
    private void clearCapture(KeyBinds kb, PadBinds pb) {
        int midp = ACTIONS[capture];
        if (captureKeys) kb.clear(midp);
        else clearButtons(pb, midp);
        note("CLEARED " + NAMES[capture], "CLEARED " + SHORT[capture]);
        capture = -1;
    }

    /**
     * Backspace / Delete (or a controller's clear) on a page: clears the selected row's keys or buttons,
     * or the selected button on the picture. True if something was selected.
     */
    public boolean clearSelected(KeyBinds kb, PadBinds pb) {
        if (capture >= 0) return false;
        if (pb != null && focusedButton != null) {
            pb.put(focusedButton, 0);
            note("CLEARED " + focusedButton, null);
            return true;
        }
        if (focusedRow < 0) return false;
        int midp = ACTIONS[focusedRow];
        if (kb != null) kb.clear(midp);
        else if (pb != null) clearButtons(pb, midp);
        else return false;
        note("CLEARED " + NAMES[focusedRow], "CLEARED " + SHORT[focusedRow]);
        return true;
    }

    // ---------------- KEYBOARD ----------------

    /** Row pitch on KEYBOARD (a cap is 22 units high). */
    static final float KEY_ROW = 28;
    /** The height of the foot (the help line and RESET TO DEFAULTS). */
    static final float FOOT = 40;

    /**
     * KEYBOARD in {@code x, y, w, h}: a row per action with its keys as key caps; choose a row (click,
     * OK), then press a key. RESET TO DEFAULTS at the foot.
     */
    public void keyboardPage(float x, float y, float w, float h, final KeyBinds b) {
        PromptSheet sheet = PromptSheet.get();
        float pitch = Math.min(KEY_ROW, (float) Math.floor((h - FOOT) / ACTIONS.length / 2) * 2);
        float rowH = pitch - 2;
        float nameW = 0;
        for (String n : NAMES) nameW = Math.max(nameW, ui.textW(F_BOLD, 16, n, 0.5f));
        nameW += 28;
        int focus = -1, sel = -1;
        for (int i = 0; i < ACTIONS.length; i++) {
            float ry = PromptSheet.snap(y + i * pitch);
            int s = ui.widget(x, ry, w, rowH);
            boolean waiting = capture == i && captureKeys;
            if ((s & 1) != 0) focus = i;
            if ((s & 1) != 0 || waiting) sel = i;
            ui.rect(x, ry, w, rowH, rgb(i % 2 == 0 ? 0xC8F4FF : 0xDCF8FF));
            ui.text(F_BOLD, 16, x + 12, mid(ry, rowH), rgb(K_INK), NAMES[i], 0.5f);
            float cx = x + nameW, right = x + w - 10, cy = ry + (rowH - 22) / 2;
            if (waiting) {
                ui.outlined(F_BOLD, 16, cx, mid(ry, rowH), rgb(K_TEXT_Y), "PRESS A KEY...", 0.5f, 2, K_NAVY);
            } else {
                List<Integer> keys = sortedKeys(b, ACTIONS[i]);
                if (keys.isEmpty()) ui.text(F_BOLD, 16, cx, mid(ry, rowH), rgb(0x6080A0), "-", 0);
                for (int k = 0; k < keys.size(); k++) {
                    PromptSheet.Glyph cap = sheet.keyCap(b.glyphName(keys.get(k)));
                    float cw = cap != null ? PromptSheet.width(cap) : ui.textW(F_BOLD, 16, b.glyphName(keys.get(k)), 0) + 12;
                    String more = "+" + (keys.size() - k);
                    boolean last = k == keys.size() - 1;
                    if (cx + cw > right - (last ? 0 : ui.textW(F_BOLD, 16, more, 0) + 8)) {
                        ui.text(F_BOLD, 16, cx, mid(ry, rowH), rgb(K_INK), more, 0);
                        break;
                    }
                    if (cap != null) PromptSheet.draw(ui, cap, cx, cy);
                    else textCap(cx, cy, cw, b.glyphName(keys.get(k)));
                    cx += cw + 6;
                }
            }
            if ((s & 2) != 0 && capture < 0) startCapture(i, true);
        }
        focusedRow = focus;
        focusedButton = null;
        if (sel >= 0) frame(x, PromptSheet.snap(y + sel * pitch), w, rowH);
        foot(x, y + ACTIONS.length * pitch + 6, w, "CHOOSE A ROW, THEN PRESS A KEY", "BACKSPACE CLEARS A ROW", new Runnable() {
            @Override
            public void run() {
                b.reset();
                note("DEFAULT KEYS", null);
            }
        });
        if (capturingKey()) waitingPanel(true, b, null);
        endScreen();
    }

    /** Where to put lettering (16 units, its capitals 10 high) so its capitals sit in the middle of a row. */
    static float mid(float top, float h) {
        return top + (h - 10) / 2 - 5.7f;
    }

    /** A plain cap for a key the art has no letters for: its name on a light box. */
    private void textCap(float x, float y, float w, String name) {
        ui.rect(x, y, w, 22, rgb(0x010333));
        ui.rect(x + 2, y + 2, w - 4, 18, rgb(0xDAE2F0));
        ui.text(F_BOLD, 16, x + 6, mid(y, 22), rgb(0x010333), name, 0);
    }

    /** The selection frame (yellow) around a row. */
    private void frame(float x, float y, float w, float h) {
        int c = rgb(K_YELLOW);
        ui.rect(x - 4, y - 4, w + 8, 4, c);
        ui.rect(x - 4, y + h, w + 8, 4, c);
        ui.rect(x - 4, y, 4, h, c);
        ui.rect(x + w, y, 4, h, c);
    }

    /** A compact button (a list cell): navy outline, azure, white lettering; the yellow frame when selected. */
    private boolean smallButton(float x, float y, float w, float h, String label) {
        int s = ui.widget(x, y, w, h);
        if ((s & 1) != 0) ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(K_YELLOW));
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(K_AZURE));
        ui.rect(x, y + h - 4, w, 4, rgb(K_AZURE_DK));
        if (ui.textW(F_BOLD, 16, label, 0) > w - 12) label = "RESET ALL"; // a narrow cell
        float tw = ui.textW(F_BOLD, 16, label, 0);
        ui.outlined(F_BOLD, 16, x + (w - tw) / 2, mid(y, h), rgb(0xFFFFFF), label, 0, 2, K_NAVY);
        return (s & 2) != 0;
    }

    /** The help line (the longer one if it fits) and RESET TO DEFAULTS, which asks first. */
    private void foot(float x, float y, float w, String help, String help2, final Runnable reset) {
        String label = "RESET TO DEFAULTS";
        float bw = ui.textW(F_BOLD, 16, label, 1) + 36, bh = 32;
        float room = w - bw - 24;
        String both = help + ". " + help2;
        String shown = ui.textW(F_REG, 16, both, 0) <= room ? both : ui.textW(F_REG, 16, help, 0) <= room ? help : null;
        if (!drawNote(x + 4, y, room, bh) && shown != null) ui.text(F_REG, 16, x + 4, mid(y, bh), rgb(K_INK), shown, 0);
        if (l.button(x + w - bw - 4, y, bw, bh, label)) {
            l.confirm("RESET TO DEFAULTS?", "The " + (help.contains("KEY") ? "keys" : "controller buttons")
                    + " go back to how they were at first.", "RESET", "NO", reset);
        }
    }

    /** The panel shown while a key or button is awaited; its CANCEL and CLEAR take the mouse and touch. */
    private void waitingPanel(boolean keys, KeyBinds kb, PadBinds pb) {
        if (madeInert) ui.inert = false;
        ui.rect(0, -ui.top, ui.vw, 480 + ui.top, rgba(K_NIGHT, 140)); // all but the bottom bar
        float w = Math.min(600, ui.vw - 40), h = 150, x = (ui.vw - w) / 2, y = 186;
        l.panel(x, y, w, h);
        String what = NAMES[capture];
        String head = (keys ? "PRESS A KEY FOR " : "PRESS A BUTTON FOR ") + what;
        if (ui.textW(F_BOLD, 16, head, 0.5f) > w - 40) head = (keys ? "PRESS A KEY: " : "PRESS A BUTTON: ") + what;
        l.headingC(ui.vw / 2, y + 40, head);
        float bw = 150, by = y + h - 64;
        if (l.button(ui.vw / 2 - bw - 12, by, bw, 36, "CANCEL")) capture = -1;
        else if (l.button(ui.vw / 2 + 12, by, bw, 36, "CLEAR")) clearCapture(kb, pb);
        String n = note();
        if (n != null) {
            float nw = Math.min(ui.textW(F_BOLD, 16, n, 0), w - 40);
            drawNote((ui.vw - nw) / 2, y + 58, w - 40, 22);
        } else if (l.platform.desktop()) {
            String t = keys ? "ESC: CANCEL   BACKSPACE: CLEAR" : "ESC: CANCEL";
            ui.text(F_REG, 16, (ui.vw - ui.textW(F_REG, 16, t, 0)) / 2, mid(y + 58, 22), rgb(K_INK), t, 0);
        }
    }

    private void endScreen() {
        if (madeInert) ui.inert = false;
        madeInert = false;
    }

    // ---------------- CONTROLLER ----------------

    /** The controller picture: its size in art pixels (about 1.7 : 1 with its grips, the shoulders above). */
    static final int PIC_W = 150, PIC_H = 102;
    /** List row pitch on CONTROLLER (a button glyph is 22 units high). */
    static final float PAD_ROW = 24;

    /**
     * The picture's buttons, in art pixels: name, left column (true) or right, its glyph's centre, its
     * label's centre line, and where the label's line ends (it runs across to x, then up or down to y).
     * The lines are routed so none crosses another or a button: those that can't reach their button
     * straight across come from below it.
     */
    static final Object[][] SPOTS = {
        {"LT", true, 21, 5, 5, 13, 5}, {"LB", true, 21, 16, 16, 13, 16}, {"UP", true, 0, 0, 31, 26, 31},
        {"LEFT", true, 0, 0, 41, 17, 41}, {"DOWN", true, 0, 0, 51, 26, 51}, {"RIGHT", true, 0, 0, 62, 40, 45},
        {"LS", true, 52, 58, 74, 52, 64}, {"BACK", true, 60, 30, 86, 66, 36},
        {"RT", false, 128, 5, 5, 136, 5}, {"RB", false, 128, 16, 16, 136, 16}, {"Y", false, 119, 29, 31, 125, 31},
        {"B", false, 130, 40, 41, 136, 41}, {"A", false, 119, 51, 51, 125, 51}, {"X", false, 108, 40, 62, 108, 46},
        {"RS", false, 88, 58, 74, 88, 64}, {"START", false, 87, 30, 86, 76, 36},
    };
    /** The D-pad's centre. */
    static final int DPAD_X = 31, DPAD_Y = 40;

    private static boolean[][] body;

    private static boolean inRound(int x, int y, int l, int t, int r, int b, int rad) {
        if (x < l || x > r || y < t || y > b) return false;
        int cx = x < l + rad ? l + rad : x > r - rad ? r - rad : x;
        int cy = y < t + rad ? t + rad : y > b - rad ? b - rad : y;
        return (x - cx) * (x - cx) + (y - cy) * (y - cy) <= rad * rad;
    }

    /**
     * The controller's outline, an original generic gamepad: a wide rounded body, a raised shoulder at
     * each top corner for the bumpers, and two rounded grips hanging down.
     */
    static synchronized boolean[][] body() {
        if (body == null) {
            boolean[][] m = new boolean[PIC_H][PIC_W];
            for (int y = 0; y < PIC_H; y++) {
                for (int x = 0; x < PIC_W; x++) {
                    boolean in = inRound(x, y, 0, 14, PIC_W - 1, 72, 14)
                            || inRound(x, y, 8, 9, 37, 22, 4) || inRound(x, y, PIC_W - 38, 9, PIC_W - 9, 22, 4);
                    for (int gx : new int[] {27, PIC_W - 28}) {
                        float dx = (x - gx) / 26f, dy = (y - 76) / 25.5f;
                        if (dx * dx + dy * dy <= 1) in = true;
                    }
                    m[y][x] = in;
                }
            }
            body = m;
        }
        return body;
    }

    private static final int INK = 0x010333, FACE = 0xDAE2F0, HIGH = 0xFFFFFF, SHADE = 0x7482A6, DPAD = 0x303848;

    /**
     * CONTROLLER in {@code x, y, w, h}: the controller with each button's action around it, the actions
     * with their buttons in two columns below, and RESET TO DEFAULTS. Choose an action, then press a
     * button; or choose a button on the picture, then the action it should do.
     */
    public void controllerPage(float x, float y, float w, float h, final PadBinds b) {
        PromptSheet sheet = PromptSheet.get();
        float picW = PIC_W * PromptSheet.PX, picH = PIC_H * PromptSheet.PX;
        float px = PromptSheet.snap(x + (w - picW) / 2), py = PromptSheet.snap(y);
        focusedButton = null;
        focusedRow = -1;
        long t = now();
        boolean showLit = lit != null && t < litUntil;
        String selButton = null;

        // the labels around the picture, each joined to its button by a line
        final float P = PromptSheet.PX;
        float[][] boxes = new float[SPOTS.length][];
        for (int i = 0; i < SPOTS.length; i++) {
            String name = (String) SPOTS[i][0];
            boolean left = (Boolean) SPOTS[i][1];
            String text = label(b, name);
            float tw = ui.textW(F_BOLD, 16, text, 0);
            float cy = py + ((Integer) SPOTS[i][4]) * P;
            float tx = left ? px - 20 - tw : px + picW + 20;
            boxes[i] = new float[] {tx - 4, cy - 9, tw + 8, 18};
            boolean stick = name.equals("LS") || name.equals("RS");
            float ww = Math.max(tw + 8, 96);
            int s = stick ? 0 : ui.widget(left ? px - 16 - ww : px + picW + 16, cy - 9, ww, 18);
            if ((s & 1) != 0) {
                focusedButton = name;
                selButton = name;
            }
            if ((s & 2) != 0 && capture < 0) pickFor = name.equals(pickFor) ? null : name;
            if (name.equals(pickFor)) selButton = name;
        }
        drawBody(px, py);
        for (int i = 0; i < SPOTS.length; i++) {
            boolean left = (Boolean) SPOTS[i][1];
            float[] r = boxes[i];
            float ex = left ? r[0] + r[2] + 2 : r[0] - 2, ey = py + ((Integer) SPOTS[i][4]) * P;
            float ax = px + ((Integer) SPOTS[i][5]) * P, ay = py + ((Integer) SPOTS[i][6]) * P;
            line(ex, ey, ax, ey);
            line(ax, ey, ax, ay);
        }
        drawParts(sheet, px, py, showLit ? lit : null, selButton);
        for (int i = 0; i < SPOTS.length; i++) {
            float[] r = boxes[i];
            String name = (String) SPOTS[i][0];
            boolean on = name.equals(selButton);
            if (on) {
                ui.rect(r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, rgb(K_YELLOW));
                ui.rect(r[0], r[1], r[2], r[3], rgb(K_NAVY));
            }
            String text = label(b, name);
            boolean none = text.equals("-") || name.equals("LS");
            ui.text(F_BOLD, 16, r[0] + 4, mid(r[1], r[3]), rgb(on ? K_TEXT_Y : none ? 0x5070A0 : K_INK), text, 0);
        }

        // the list: actions and their buttons in three or four columns; RESET TO DEFAULTS in the free cell
        int cols = (w - 48) / 4 >= 170 ? 4 : 3;
        int rows = (ACTIONS.length + cols) / cols;
        float ly0 = py + picH + 6, colW = (w - 16 * (cols - 1)) / cols;
        float pitch = Math.min(PAD_ROW, (float) Math.floor((y + h - ly0) / rows / 2) * 2);
        if (y + h - (ly0 + rows * pitch + 2) < 18) {
            // four rows of a narrow screen (4:3) leave no room for the help line: the list comes closer
            ly0 -= 4;
            pitch = Math.min(pitch, 22);
        }
        float midW = 0, shortW = 0;
        for (String n : MID) midW = Math.max(midW, ui.textW(F_REG, 16, n, 0));
        for (String n : SHORT) shortW = Math.max(shortW, ui.textW(F_REG, 16, n, 0));
        boolean longNames = colW - midW - 24 >= 3 * 26; // room for three buttons after the longer names
        String[] names = longNames ? MID : SHORT;
        float nameW = (longNames ? midW : shortW) + 16;
        int sel = -1;
        for (int i = 0; i < ACTIONS.length; i++) {
            int col = i / rows, row = i % rows;
            float rx = x + col * (colW + 16), ry = PromptSheet.snap(ly0 + row * pitch), rh = pitch - 2;
            int s = ui.widget(rx, ry, colW, rh);
            boolean waiting = capture == i && !captureKeys;
            if ((s & 1) != 0) focusedRow = i;
            if ((s & 1) != 0 || waiting) sel = i;
            ui.rect(rx, ry, colW, rh, rgb(row % 2 == 0 ? 0xC8F4FF : 0xDCF8FF));
            ui.text(F_REG, 16, rx + 8, mid(ry, rh), rgb(K_INK), names[i], 0);
            float gx = rx + nameW, gy = ry + (rh - 22) / 2;
            if (waiting) {
                ui.outlined(F_BOLD, 16, gx, mid(ry, rh), rgb(K_TEXT_Y), "PRESS A BUTTON...", 0, 2, K_NAVY);
            } else {
                List<String> bs = buttons(b, ACTIONS[i]);
                if (bs.isEmpty()) ui.text(F_BOLD, 16, gx, mid(ry, rh), rgb(0x6080A0), "-", 0);
                for (int k = 0; k < bs.size(); k++) {
                    PromptSheet.Glyph g = sheet.glyph(padGlyph(bs.get(k), style), "L");
                    float gw = g != null ? PromptSheet.width(g) : ui.textW(F_BOLD, 16, bs.get(k), 0) + 12;
                    String more = "+" + (bs.size() - k);
                    boolean last = k == bs.size() - 1;
                    if (gx + gw > rx + colW - 6 - (last ? 0 : ui.textW(F_BOLD, 16, more, 0) + 6)) {
                        ui.text(F_BOLD, 16, gx, mid(ry, rh), rgb(K_INK), more, 0);
                        break;
                    }
                    if (g != null) PromptSheet.draw(ui, g, gx, gy + (22 - g.h * PromptSheet.PX) / 2);
                    else textCap(gx, gy, gw, bs.get(k));
                    gx += gw + 4;
                }
            }
            if ((s & 2) != 0 && capture < 0) {
                if (pickFor != null) {
                    String from = bindButton(b, pickFor, ACTIONS[i]);
                    note(pickFor + " NOW " + SHORT[i] + (from.isEmpty() ? "" : " (WAS " + shortOf(from) + ")"), pickFor + " NOW " + SHORT[i]);
                    pickFor = null;
                } else {
                    startCapture(i, false);
                }
            }
        }
        if (sel >= 0) {
            int col = sel / rows, row = sel % rows;
            frame(x + col * (colW + 16), PromptSheet.snap(ly0 + row * pitch), colW, pitch - 2);
        }
        int last = ACTIONS.length; // the cell after the last action
        float bx = x + (last / rows) * (colW + 16), by = PromptSheet.snap(ly0 + (last % rows) * pitch);
        if (smallButton(bx, by, colW, pitch - 2, "RESET TO DEFAULTS")) {
            l.confirm("RESET TO DEFAULTS?", "The controller buttons go back to how they were at first.", "RESET", "NO",
                    new Runnable() {
                        @Override
                        public void run() {
                            b.reset();
                            note("DEFAULT CONTROLLER BUTTONS", "DEFAULT BUTTONS");
                        }
                    });
        }
        float hy = ly0 + rows * pitch + 2;
        // the help line, or a notice in its place
        if (y + h - hy >= 10 && !drawNote(x + 4, hy, w - 8, Math.min(22, y + h - hy))) {
            String help = pickFor != null ? "NOW CHOOSE WHAT " + pickFor + " DOES"
                    : "CHOOSE AN ACTION, THEN PRESS A BUTTON. OR CHOOSE A BUTTON ON THE PICTURE";
            if (ui.textW(F_REG, 16, help, 0) > w) help = "CHOOSE AN ACTION, THEN PRESS A BUTTON";
            ui.text(F_REG, 16, x + 4, mid(hy, Math.min(22, y + h - hy)), rgb(pickFor != null ? K_AZURE_DK2 : K_INK), help, 0);
        }
        if (capturingButton()) waitingPanel(false, null, b);
        endScreen();
    }

    /** No button is bound to any of {@code midps}. */
    boolean none(PadBinds b, int[] midps) {
        for (int m : midps) if (!buttons(b, m).isEmpty()) return false;
        return true;
    }

    /** The buttons bound to {@code midps}, as many as fit {@code w} ("+2" for the rest, "-" for none), in a row {@code h} high. */
    void glyphs(PadBinds b, int[] midps, float x, float y, float w, float h) {
        List<String> bs = new ArrayList<String>();
        for (int m : midps) bs.addAll(buttons(b, m));
        if (bs.isEmpty()) {
            ui.text(F_BOLD, 16, x, mid(y, h), rgb(0x6080A0), "-", 0);
            return;
        }
        PromptSheet sheet = PromptSheet.get();
        float gx = x;
        for (int k = 0; k < bs.size(); k++) {
            PromptSheet.Glyph g = sheet.glyph(padGlyph(bs.get(k), style), "L");
            float gw = g != null ? PromptSheet.width(g) : ui.textW(F_BOLD, 16, bs.get(k), 0) + 12;
            String more = "+" + (bs.size() - k);
            boolean last = k == bs.size() - 1;
            if (gx + gw > x + w - (last ? 0 : ui.textW(F_BOLD, 16, more, 0) + 6)) {
                ui.text(F_BOLD, 16, gx, mid(y, h), rgb(K_INK), more, 0);
                return;
            }
            float gy = PromptSheet.snap(y + (h - 22) / 2);
            if (g != null) PromptSheet.draw(ui, g, PromptSheet.snap(gx), gy + (22 - g.h * PromptSheet.PX) / 2);
            else textCap(gx, gy, gw, bs.get(k));
            gx += gw + 4;
        }
    }

    /** A picture label: the button's action, "MOVE" for the left stick (it follows the D-pad), "-" for none. */
    String label(PadBinds b, String button) {
        if (button.equals("LS")) return "MOVE";
        if (button.equals("RS")) return "-";
        int i = index(b.get(button));
        return i < 0 ? (b.get(button) == 0 ? "-" : actionName(b.get(button))) : SHORT[i];
    }

    /** A straight line one launcher pixel thick, across or down, on whole pixels. */
    private void line(float x0, float y0, float x1, float y1) {
        float a = PromptSheet.snap(Math.min(x0, x1)), b = PromptSheet.snap(Math.max(x0, x1));
        float c = PromptSheet.snap(Math.min(y0, y1)), d = PromptSheet.snap(Math.max(y0, y1));
        ui.rect(a, c, Math.max(PromptSheet.PX, b - a + PromptSheet.PX), Math.max(PromptSheet.PX, d - c + PromptSheet.PX), rgb(INK));
    }

    /** The controller's body: outline, fill, a light top edge and a shaded bottom edge. */
    private void drawBody(float px, float py) {
        final float P = PromptSheet.PX;
        boolean[][] m = body();
        // outline, fill, a light top edge and a shaded bottom edge
        for (int y = 0; y < PIC_H; y++) {
            int x = 0;
            while (x < PIC_W) {
                if (!m[y][x]) {
                    x++;
                    continue;
                }
                int e = x;
                while (e < PIC_W && m[y][e]) e++;
                for (int i = x; i < e; i++) {
                    boolean edge = i == x || i == e - 1 || y == 0 || !m[y - 1][i] || y == PIC_H - 1 || !m[y + 1][i];
                    boolean topLit = !edge && y > 0 && (!m[y - 1][i] || y > 1 && !m[y - 2][i]) && y < 30;
                    boolean low = !edge && (y + 2 < PIC_H && !m[y + 2][i]);
                    int c = edge ? INK : topLit ? HIGH : low ? SHADE : FACE;
                    int j = i + 1;
                    // join pixels of the same colour into one rectangle
                    while (j < e) {
                        boolean edge2 = j == e - 1 || y == 0 || !m[y - 1][j] || y == PIC_H - 1 || !m[y + 1][j];
                        boolean top2 = !edge2 && y > 0 && (!m[y - 1][j] || y > 1 && !m[y - 2][j]) && y < 30;
                        boolean low2 = !edge2 && (y + 2 < PIC_H && !m[y + 2][j]);
                        int c2 = edge2 ? INK : top2 ? HIGH : low2 ? SHADE : FACE;
                        if (c2 != c) break;
                        j++;
                    }
                    ui.rect(px + i * P, py + y * P, (j - i) * P, P, rgb(c));
                    i = j - 1;
                }
                x = e;
            }
        }
    }

    /** Shoulder buttons, D-pad, sticks and buttons in the art's glyphs; the lit or chosen one framed in yellow. */
    private void drawParts(PromptSheet sheet, float px, float py, String lit, String sel) {
        final float P = PromptSheet.PX;
        // D-pad: a cross, the lit or chosen arm yellow
        int dx = DPAD_X, dy = DPAD_Y;
        cross(px, py, dx, dy, INK, 4, 13);
        cross(px, py, dx, dy, DPAD, 3, 12);
        for (String arm : new String[] {"UP", "DOWN", "LEFT", "RIGHT"}) {
            boolean on = arm.equals(lit) || arm.equals(sel);
            int ax = arm.equals("LEFT") ? -1 : arm.equals("RIGHT") ? 1 : 0, ay = arm.equals("UP") ? -1 : arm.equals("DOWN") ? 1 : 0;
            int cx = dx + ax * 8, cy = dy + ay * 8;
            ui.rect(px + (cx - 2) * P, py + (cy - 2) * P, 5 * P, 5 * P, rgb(on ? K_YELLOW : 0x4A5468));
            ui.rect(px + (cx - 1) * P, py + (cy - 1) * P, 3 * P, 3 * P, rgb(on ? 0xFFF8B0 : 0x5A6478));
        }
        // the sticks sit in round wells
        for (Object[] s : SPOTS) {
            String name = (String) s[0];
            if (!name.equals("LS") && !name.equals("RS")) continue;
            int cx = (Integer) s[2], cy = (Integer) s[3];
            for (int y = -9; y <= 9; y++) {
                int half = (int) Math.floor(Math.sqrt(81.5 - y * y));
                ui.rect(px + (cx - half) * P, py + (cy + y) * P, (2 * half + 1) * P, P, rgb(Math.abs(y) == 9 || half >= 8 && Math.abs(y) >= 4 ? SHADE : 0xC4CDE0));
            }
        }
        for (Object[] s : SPOTS) {
            String name = (String) s[0];
            if (name.equals("UP") || name.equals("DOWN") || name.equals("LEFT") || name.equals("RIGHT")) continue;
            PromptSheet.Glyph g = sheet.glyph(padGlyph(name, style), "L");
            int cx = (Integer) s[2], cy = (Integer) s[3];
            if (g == null) {
                ui.rect(px + (cx - 4) * P, py + (cy - 4) * P, 9 * P, 9 * P, rgb(INK));
                continue;
            }
            float gx = px + (cx - g.w / 2) * P, gy = py + (cy - g.h / 2) * P;
            if (name.equals(lit) || name.equals(sel)) {
                ui.rect(gx - 2 * P, gy - 2 * P, (g.w + 4) * P, (g.h + 4) * P, rgb(K_YELLOW));
                ui.rect(gx - P, gy - P, (g.w + 2) * P, (g.h + 2) * P, rgb(INK));
            }
            PromptSheet.draw(ui, g, gx, gy);
        }
    }

    /** A plus-shaped cross centred on art pixel (cx, cy): arms {@code half} wide each way, {@code len} long. */
    private void cross(float px, float py, int cx, int cy, int c, int half, int len) {
        final float P = PromptSheet.PX;
        ui.rect(px + (cx - half) * P, py + (cy - len) * P, (2 * half + 1) * P, (2 * len + 1) * P, rgb(c));
        ui.rect(px + (cx - len) * P, py + (cy - half) * P, (2 * len + 1) * P, (2 * half + 1) * P, rgb(c));
    }
}
