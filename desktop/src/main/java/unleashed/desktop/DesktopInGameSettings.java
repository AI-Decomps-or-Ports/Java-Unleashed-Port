package unleashed.desktop;

import unleashed.port.InGameSettings;

/**
 * SETTINGS IN GAME for desktop runs ({@code -Dunleashed.ingame=on}): the settings are kept in memory,
 * starting from what the run uses (--art / --hud / --size / --gameplay, music volume 100, effects 70).
 * {@code -Dunleashed.ingame.touch=on} shows the TOUCH row as on Android (selecting it only prints a
 * line), for pictures of the Android pages.
 */
final class DesktopInGameSettings implements InGameSettings.Platform {
    private final InGameSettings.Platform store;
    private final boolean touch;

    private DesktopInGameSettings(InGameSettings.Platform store, boolean touch) {
        this.store = store;
        this.touch = touch;
    }

    /** Sets the platform when the switch is on (after the art, size and gameplay options are known). */
    static void installIfOn(int width) {
        if (InGameSettings.enabled) {
            InGameSettings.platform = new DesktopInGameSettings(unleashed.menus.PortSettings.memory(width),
                    "on".equals(System.getProperty("unleashed.ingame.touch")));
        }
    }

    @Override public String getString(String file, String key, String def) { return store.getString(file, key, def); }
    @Override public int getInt(String file, String key, int def) { return store.getInt(file, key, def); }
    @Override public void putString(String file, String key, String value) { store.putString(file, key, value); }
    @Override public void putInt(String file, String key, int value) { store.putInt(file, key, value); }
    @Override public boolean getBoolean(String file, String key, boolean def) { return store.getBoolean(file, key, def); }
    @Override public void putBoolean(String file, String key, boolean value) { store.putBoolean(file, key, value); }
    @Override public boolean hasHdJar() { return store.hasHdJar(); }
    @Override public int wideWidth() { return store.wideWidth(); }
    @Override public boolean canEditTouch() { return touch; }

    @Override
    public void editTouch() {
        System.out.println("ingame: TOUCH (the layout editor opens on Android)");
    }
}
