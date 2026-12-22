package unleashed.menus;

import java.util.HashMap;
import java.util.Map;
import unleashed.hdart.HdArt;
import unleashed.hdart.MobileHud;
import unleashed.port.Extras;
import unleashed.port.GameOptions;
import unleashed.port.Gameplay;
import unleashed.port.InGameSettings;
import unleashed.port.MenuLook;

/**
 * PORT (SETTINGS IN GAME): the port's settings as the game's OPTIONS page and QUICK OPTIONS show
 * and change them. They are the launcher's own settings (read and written through
 * {@link InGameSettings#platform}, same files, keys and values), so a change here shows in the
 * launcher and the other way round. Read when a page opens.
 *
 * <p>What a change does now:
 * <ul>
 *   <li>MUSIC, EFFECTS: the volume changes at once (music that is playing too).</li>
 *   <li>HUD, ART: drawn the new way at once, unless the 240x320 art would then need the sharper
 *       5/4 screen and the game was started without it: then {@link #NEXT_START} (the setting is
 *       saved and applies when the game starts again, as the launcher applies it).</li>
 *   <li>SCREEN: the width is fixed when the game starts: {@link #NEXT_START} (unless it goes back to
 *       the width the game runs at).</li>
 *   <li>PIXELS: FILL or WHOLE, at once where the platform can redraw the picture so
 *       ({@link InGameSettings.Platform#pixelsChanged}), else {@link #NEXT_START}. Only for a sharp
 *       picture (greyed out with SCALING SMOOTH or SOFT and the 176x220 art).</li>
 *   <li>STYLE: Classic or Advance from the next stage on.</li>
 *   <li>RINGS (RING LOSS), DROWN (DROWN WARNING), BG SCROLL (BACKGROUND SCROLL): at once (unleashed.port.GameOptions).</li>
 *   <li>MENU BG, BG STAGE, BG TIME, BG LINE, MENU FX: at once (unleashed.port.MenuLook; the OPTIONS page
 *       itself is drawn over the menu background).</li>
 * </ul>
 * SOUND (the game's own sound choice, kept in its save), TOUCH and RESET GAME are the game's to do.
 */
public final class PortSettings {
    /** What {@link #change} did: shown now, shown after the game starts again, nothing. */
    public static final int LIVE = 0, NEXT_START = 1, NOTHING = 2;

    private final InGameSettings.Platform store;
    private final int runningWidth;
    private final boolean hasJar;
    private final boolean canEditTouch;

    private PortSettings(InGameSettings.Platform store, int runningWidth) {
        this.store = store;
        this.runningWidth = runningWidth;
        this.hasJar = store.hasHdJar();
        this.canEditTouch = store.canEditTouch();
    }

    /**
     * The settings as stored now. {@code runningWidth}: the width the game runs at (SCREEN shows
     * the stored choice, which applies at the next start).
     */
    public static PortSettings load(int runningWidth) {
        InGameSettings.Platform p = InGameSettings.platform;
        return new PortSettings(p != null ? p : memory(runningWidth), runningWidth);
    }

    /** For tests: the settings in {@code store}. */
    public static PortSettings load(InGameSettings.Platform store, int runningWidth) {
        return new PortSettings(store, runningWidth);
    }

    // ---- the values ----

    /** Music volume, 0 to 10 (stored as percent). */
    public int music() {
        return steps(store.getInt(InGameSettings.FILE_EXTRAS, InGameSettings.KEY_MUSIC_VOLUME, InGameSettings.DEFAULT_MUSIC_VOLUME));
    }

    /** Effects volume, 0 to 10 (stored as percent). */
    public int effects() {
        return steps(store.getInt(InGameSettings.FILE_EXTRAS, InGameSettings.KEY_SFX_VOLUME, InGameSettings.DEFAULT_SFX_VOLUME));
    }

    /** VERSION (row ART): MOBILE (only with the 240x320 jar). */
    public boolean mobileArt() {
        return hasJar && InGameSettings.MOBILE.equals(store.getString(InGameSettings.FILE_ART, InGameSettings.KEY_ART, InGameSettings.CLASSIC));
    }

    /** HUD: MOBILE (only with the jar; follows the art until chosen, as the launcher reads it). */
    public boolean mobileHud() {
        if (!hasJar) {
            return false;
        }
        String hud = store.getString(InGameSettings.FILE_ART, InGameSettings.KEY_HUD, null);
        return hud == null ? mobileArt() : InGameSettings.MOBILE.equals(hud);
    }

    /** SCREEN: WIDE (a stored width above 176). */
    public boolean wide() {
        return store.getInt(InGameSettings.FILE_DISPLAY, InGameSettings.KEY_WIDTH, InGameSettings.ORIGINAL_WIDTH) > InGameSettings.ORIGINAL_WIDTH;
    }

    /** PIXELS: WHOLE (else FILL, the default). */
    public boolean wholePixels() {
        return store.getBoolean(InGameSettings.FILE_DISPLAY, InGameSettings.KEY_INTEGER_SCALE, false);
    }

    /**
     * True if the picture is drawn sharp, so PIXELS applies: SCALING (Android and PC) not SMOOTH or
     * SOFT, or the MOBILE art or HUD, which are never blurred (as the launcher's
     * unleashed.launcher.PrefKeys.sharpPicture).
     */
    public boolean sharpPicture() {
        String scaling = store.getString(InGameSettings.FILE_DISPLAY, InGameSettings.KEY_SCALING, "sharp");
        boolean filtered = InGameSettings.SCALING_UPSCALE.equals(scaling) || InGameSettings.SCALING_SOFT.equals(scaling);
        return !filtered || mobileArt() || mobileHud();
    }

    /** STYLE: ADVANCE (else CLASSIC, the original). */
    public boolean advance() {
        return InGameSettings.ADVANCE.equals(store.getString(InGameSettings.FILE_GAMEPLAY, InGameSettings.KEY_MODE, InGameSettings.CLASSIC));
    }

    /** RINGS: SCATTER (RING LOSS; else ONE, the original's one ring). */
    public boolean ringScatter() {
        return store.getInt(InGameSettings.FILE_ENHANCE, InGameSettings.KEY_RING_SCATTER, 0) != 0;
    }

    /** DROWN: WARN (DROWN WARNING on; else OFF, the original). */
    public boolean drownWarning() {
        return store.getInt(InGameSettings.FILE_ENHANCE, InGameSettings.KEY_DROWN_WARNING, 0) != 0;
    }

    /** BG SCROLL: PARALLAX (BACKGROUND SCROLL; else ORIGINAL, v1.2.5's). */
    public boolean backgroundParallax() {
        return store.getInt(InGameSettings.FILE_ART, InGameSettings.KEY_BG_SCROLL, 0) != 0;
    }

    // ---- the menus' look (unleashed.port.MenuLook; strings in "display", as the launcher's MENUS tab) ----

    private int menuIndex(String key, String[] names, int def) {
        return MenuLook.index(names, store.getString(MenuLook.FILE, key, null), def);
    }

    /** MENU BACKGROUND (MenuLook.ORIGINAL ...). */
    public int menuBackground() {
        return menuIndex(MenuLook.KEY_BACKGROUND, MenuLook.BACKGROUND_NAMES, MenuLook.ORIGINAL);
    }

    /** MENU STAGE (MenuLook.CYCLE or a zone; MAZURI only with MOBILE art, else CYCLE). */
    public int menuStage() {
        int st = menuIndex(MenuLook.KEY_STAGE, MenuLook.STAGE_NAMES, MenuLook.CYCLE);
        return st == MenuLook.MAZURI && !HdArt.active() ? MenuLook.CYCLE : st;
    }

    /** The stage's STYLE (DAY, NIGHT, SPLIT). */
    public int menuTime() {
        return menuIndex(MenuLook.KEY_STAGE_STYLE, MenuLook.STYLE_NAMES, MenuLook.DAY);
    }

    /** SPLIT LINE (STRAIGHT, DIAGONAL). */
    public int menuLine() {
        return menuIndex(MenuLook.KEY_SPLIT_LINE, MenuLook.SPLIT_LINE_NAMES, MenuLook.DIAGONAL);
    }

    /** MENU EFFECTS (OFF ...). */
    public int menuEffects() {
        return menuIndex(MenuLook.KEY_EFFECTS, MenuLook.EFFECT_NAMES, MenuLook.OFF);
    }

    /** The short values the game's narrow rows show. */
    static final String[] BG_VALUES = {"ORIGINAL", "NIGHT", "DAY/NIGHT", "STAGE"};
    static final String[] STAGE_VALUES = {"CYCLE", "CHUN-NAN", "APOTOS", "SPAGONIA", "MAZURI"};
    static final String[] TIME_VALUES = {"DAY", "NIGHT", "SPLIT"};
    static final String[] LINE_VALUES = {"STRAIGHT", "DIAGONAL"};
    static final String[] FX_VALUES = {"OFF", "DARKEN", "PATTERN", "MOSAIC", "BLUE"};

    /**
     * True if row {@code id} can be changed here (HUD, ART and BG SCROLL need the 240x320 jar, TOUCH the
     * platform, PIXELS a sharp picture, the MENUS rows the background or effects they go with).
     */
    public boolean available(int id) {
        switch (id) {
            case OptionsPage.HUD:
            case OptionsPage.ART:
            case OptionsPage.BG_SCROLL:
                return hasJar;
            case OptionsPage.PIXELS:
                return sharpPicture();
            case OptionsPage.TOUCH:
                return canEditTouch;
            case OptionsPage.MENU_STAGE:
            case OptionsPage.MENU_TIME:
                return menuBackground() == MenuLook.STAGE;
            case OptionsPage.MENU_LINE:
                return menuBackground() == MenuLook.DAY_NIGHT || menuBackground() == MenuLook.STAGE && menuTime() == MenuLook.SPLIT;
            case OptionsPage.MENU_FX:
                // the sides of the menu art: widescreen (as the game runs now) with the ORIGINAL background
                return menuBackground() == MenuLook.ORIGINAL && runningWidth > InGameSettings.ORIGINAL_WIDTH;
            default:
                return true;
        }
    }

    /** True if the platform can open the touch layout editor. */
    public boolean canEditTouch() {
        return canEditTouch;
    }

    /** The value row {@code id} shows ({@code soundOn}: the game's own sound choice). */
    public String value(int id, boolean soundOn) {
        switch (id) {
            case OptionsPage.SOUND:
                return soundOn ? "ON" : "OFF";
            case OptionsPage.MUSIC:
                return String.valueOf(music());
            case OptionsPage.EFFECTS:
                return String.valueOf(effects());
            case OptionsPage.HUD:
                return mobileHud() ? "MOBILE" : "CLASSIC";
            case OptionsPage.ART:
                return mobileArt() ? "MOBILE" : "CLASSIC";
            case OptionsPage.SCREEN:
                return wide() ? "WIDE" : "ORIGINAL";
            case OptionsPage.PIXELS:
                return wholePixels() ? "WHOLE" : "FILL";
            case OptionsPage.STYLE:
                return advance() ? "ADVANCE" : "CLASSIC";
            case OptionsPage.RINGS:
                return ringScatter() ? "SCATTER" : "ONE";
            case OptionsPage.DROWN:
                return drownWarning() ? "WARN" : "OFF";
            case OptionsPage.BG_SCROLL:
                return backgroundParallax() ? "PARALLAX" : "ORIGINAL";
            case OptionsPage.TOUCH:
                return "EDIT";
            case OptionsPage.MENU_BG:
                return BG_VALUES[menuBackground()];
            case OptionsPage.MENU_STAGE:
                return STAGE_VALUES[menuStage()];
            case OptionsPage.MENU_TIME:
                return TIME_VALUES[menuTime()];
            case OptionsPage.MENU_LINE:
                return LINE_VALUES[menuLine()];
            case OptionsPage.MENU_FX:
                return FX_VALUES[menuEffects()];
            default:
                return "";
        }
    }

    /** True for rows whose value Left and Right step through (the others: SELECT does it). */
    public static boolean hasValue(int id) {
        return id != OptionsPage.TOUCH && id != OptionsPage.RESET && id != OptionsPage.NONE;
    }

    // ---- changes ----

    /**
     * Changes row {@code id} one step ({@code dir} -1 Left, +1 Right; on/off rows flip either way),
     * saves it in the launcher's settings and applies it as far as it can now: {@link #LIVE},
     * {@link #NEXT_START} or {@link #NOTHING} (an unknown row, a volume already at its end, a
     * setting that needs the 240x320 jar, or PIXELS with a blurred picture).
     */
    public int change(int id, int dir) {
        switch (id) {
            case OptionsPage.MUSIC: {
                int v = clampSteps(music() + dir);
                if (v == music()) {
                    return NOTHING;
                }
                store.putInt(InGameSettings.FILE_EXTRAS, InGameSettings.KEY_MUSIC_VOLUME, v * 10);
                Extras.musicVolume = v * 10;
                store.musicVolumeChanged();
                return LIVE;
            }
            case OptionsPage.EFFECTS: {
                int v = clampSteps(effects() + dir);
                if (v == effects()) {
                    return NOTHING;
                }
                store.putInt(InGameSettings.FILE_EXTRAS, InGameSettings.KEY_SFX_VOLUME, v * 10);
                store.effectsVolumeChanged(v * 10);
                return LIVE;
            }
            case OptionsPage.HUD:
                if (!hasJar) {
                    return NOTHING;
                }
                store.putString(InGameSettings.FILE_ART, InGameSettings.KEY_HUD, mobileHud() ? InGameSettings.CLASSIC : InGameSettings.MOBILE);
                return applyArt();
            case OptionsPage.ART:
                if (!hasJar) {
                    return NOTHING;
                }
                store.putString(InGameSettings.FILE_ART, InGameSettings.KEY_ART, mobileArt() ? InGameSettings.CLASSIC : InGameSettings.MOBILE);
                return applyArt();
            case OptionsPage.SCREEN: {
                boolean wide = !wide();
                int width = wide ? Math.max(InGameSettings.ORIGINAL_WIDTH, store.wideWidth()) : InGameSettings.ORIGINAL_WIDTH;
                store.putInt(InGameSettings.FILE_DISPLAY, InGameSettings.KEY_WIDTH, width);
                return width == runningWidth || wide == runningWidth > InGameSettings.ORIGINAL_WIDTH ? LIVE : NEXT_START;
            }
            case OptionsPage.PIXELS: {
                if (!sharpPicture()) {
                    return NOTHING;
                }
                store.putBoolean(InGameSettings.FILE_DISPLAY, InGameSettings.KEY_INTEGER_SCALE, !wholePixels());
                return store.pixelsChanged() ? LIVE : NEXT_START;
            }
            case OptionsPage.STYLE: {
                boolean advance = !advance();
                store.putString(InGameSettings.FILE_GAMEPLAY, InGameSettings.KEY_MODE, advance ? InGameSettings.ADVANCE : InGameSettings.CLASSIC);
                Gameplay.advance = advance;
                return LIVE;
            }
            case OptionsPage.RINGS: {
                boolean scatter = !ringScatter();
                store.putInt(InGameSettings.FILE_ENHANCE, InGameSettings.KEY_RING_SCATTER, scatter ? 1 : 0);
                GameOptions.ringScatter = scatter;
                return LIVE;
            }
            case OptionsPage.DROWN: {
                boolean warn = !drownWarning();
                store.putInt(InGameSettings.FILE_ENHANCE, InGameSettings.KEY_DROWN_WARNING, warn ? 1 : 0);
                GameOptions.drownWarning = warn;
                return LIVE;
            }
            case OptionsPage.BG_SCROLL: {
                if (!hasJar) {
                    return NOTHING;
                }
                boolean parallax = !backgroundParallax();
                store.putInt(InGameSettings.FILE_ART, InGameSettings.KEY_BG_SCROLL, parallax ? 1 : 0);
                GameOptions.backgroundParallax = parallax;
                return LIVE;
            }
            case OptionsPage.MENU_BG: {
                int bg = step(menuBackground(), dir, MenuLook.BACKGROUND_NAMES.length);
                store.putString(MenuLook.FILE, MenuLook.KEY_BACKGROUND, MenuLook.BACKGROUND_NAMES[bg]);
                MenuLook.background = bg;
                return LIVE;
            }
            case OptionsPage.MENU_STAGE: {
                if (!available(id)) {
                    return NOTHING;
                }
                int n = HdArt.active() ? MenuLook.STAGE_NAMES.length : MenuLook.STAGE_NAMES.length - 1;
                int st = step(menuStage(), dir, n);
                store.putString(MenuLook.FILE, MenuLook.KEY_STAGE, MenuLook.STAGE_NAMES[st]);
                MenuLook.stage = st;
                return LIVE;
            }
            case OptionsPage.MENU_TIME: {
                if (!available(id)) {
                    return NOTHING;
                }
                int t = step(menuTime(), dir, MenuLook.STYLE_NAMES.length);
                store.putString(MenuLook.FILE, MenuLook.KEY_STAGE_STYLE, MenuLook.STYLE_NAMES[t]);
                MenuLook.stageStyle = t;
                return LIVE;
            }
            case OptionsPage.MENU_LINE: {
                if (!available(id)) {
                    return NOTHING;
                }
                int l = 1 - menuLine();
                store.putString(MenuLook.FILE, MenuLook.KEY_SPLIT_LINE, MenuLook.SPLIT_LINE_NAMES[l]);
                MenuLook.splitLine = l;
                return LIVE;
            }
            case OptionsPage.MENU_FX: {
                if (!available(id)) {
                    return NOTHING;
                }
                int e = step(menuEffects(), dir, MenuLook.EFFECT_NAMES.length);
                store.putString(MenuLook.FILE, MenuLook.KEY_EFFECTS, MenuLook.EFFECT_NAMES[e]);
                MenuLook.effects = e;
                return LIVE;
            }
            default:
                return NOTHING;
        }
    }

    /**
     * ART and HUD as stored now: drawn that way at once, unless the 240x320 art would need the 5/4
     * screen (HdArt HIRES) and the game runs without it (it is set when the game starts).
     */
    private int applyArt() {
        boolean art = mobileArt(), hud = mobileHud();
        // the MOBILE HUD alone needs the 5/4 screen only where the platform can't draw it as its own layer
        boolean hudNeedsHires = hud && !javax.microedition.lcdui.DisplayAccess.hudLayerSupported();
        boolean needsHires = (art || hudNeedsHires) && HdArt.drawMode() == HdArt.HIRES;
        boolean screenHires = javax.microedition.lcdui.DisplayAccess.renderScaleNum() != javax.microedition.lcdui.DisplayAccess.renderScaleDen();
        if (needsHires && !screenHires) {
            return NEXT_START;
        }
        HdArt.setMobile(art);
        MobileHud.setMobile(hud);
        return LIVE;
    }

    /** {@code v} one step left ({@code dir} &lt; 0) or right through {@code n} values, round. */
    private static int step(int v, int dir, int n) {
        return ((v + (dir < 0 ? -1 : 1)) % n + n) % n;
    }

    private static int steps(int percent) {
        return clampSteps((Math.max(0, Math.min(100, percent)) + 5) / 10);
    }

    private static int clampSteps(int v) {
        return Math.max(0, Math.min(10, v));
    }

    // ---- no platform: kept in memory (desktop runs without a settings store) ----

    /** A settings store in memory, filled from what the game runs with now. */
    public static InGameSettings.Platform memory(final int runningWidth) {
        final boolean jar = HdArt.packs() != null;
        final Map<String, Object> values = new HashMap<String, Object>();
        values.put(InGameSettings.FILE_EXTRAS + "/" + InGameSettings.KEY_MUSIC_VOLUME, Extras.musicVolume);
        values.put(InGameSettings.FILE_ART + "/" + InGameSettings.KEY_ART, HdArt.mobileChosen() ? InGameSettings.MOBILE : InGameSettings.CLASSIC);
        values.put(InGameSettings.FILE_ART + "/" + InGameSettings.KEY_HUD, MobileHud.mobileChosen() ? InGameSettings.MOBILE : InGameSettings.CLASSIC);
        values.put(InGameSettings.FILE_DISPLAY + "/" + InGameSettings.KEY_WIDTH, runningWidth);
        values.put(InGameSettings.FILE_GAMEPLAY + "/" + InGameSettings.KEY_MODE, Gameplay.advance ? InGameSettings.ADVANCE : InGameSettings.CLASSIC);
        values.put(InGameSettings.FILE_ENHANCE + "/" + InGameSettings.KEY_RING_SCATTER, GameOptions.ringScatter ? 1 : 0);
        values.put(InGameSettings.FILE_ENHANCE + "/" + InGameSettings.KEY_DROWN_WARNING, GameOptions.drownWarning ? 1 : 0);
        values.put(InGameSettings.FILE_ART + "/" + InGameSettings.KEY_BG_SCROLL, GameOptions.backgroundParallax ? 1 : 0);
        values.put(MenuLook.FILE + "/" + MenuLook.KEY_BACKGROUND, MenuLook.BACKGROUND_NAMES[MenuLook.background]);
        values.put(MenuLook.FILE + "/" + MenuLook.KEY_STAGE, MenuLook.STAGE_NAMES[MenuLook.stage]);
        values.put(MenuLook.FILE + "/" + MenuLook.KEY_STAGE_STYLE, MenuLook.STYLE_NAMES[MenuLook.stageStyle]);
        values.put(MenuLook.FILE + "/" + MenuLook.KEY_SPLIT_LINE, MenuLook.SPLIT_LINE_NAMES[MenuLook.splitLine]);
        values.put(MenuLook.FILE + "/" + MenuLook.KEY_EFFECTS, MenuLook.EFFECT_NAMES[MenuLook.effects]);
        return new InGameSettings.Platform() {
            @Override
            public String getString(String file, String key, String def) {
                Object v = values.get(file + "/" + key);
                return v instanceof String ? (String) v : def;
            }

            @Override
            public int getInt(String file, String key, int def) {
                Object v = values.get(file + "/" + key);
                return v instanceof Integer ? (Integer) v : def;
            }

            @Override
            public void putString(String file, String key, String value) {
                values.put(file + "/" + key, value);
            }

            @Override
            public void putInt(String file, String key, int value) {
                values.put(file + "/" + key, value);
            }

            @Override
            public boolean getBoolean(String file, String key, boolean def) {
                Object v = values.get(file + "/" + key);
                return v instanceof Boolean ? (Boolean) v : def;
            }

            @Override
            public void putBoolean(String file, String key, boolean value) {
                values.put(file + "/" + key, value);
            }

            @Override
            public boolean hasHdJar() {
                return jar;
            }

            @Override
            public int wideWidth() {
                return runningWidth > InGameSettings.ORIGINAL_WIDTH ? runningWidth : 391;
            }
        };
    }
}
