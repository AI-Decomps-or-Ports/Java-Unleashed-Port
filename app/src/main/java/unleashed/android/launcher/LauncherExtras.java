package unleashed.android.launcher;

import static unleashed.android.ExtrasSettings.*;
import static unleashed.android.launcher.Ui.*;

import android.content.SharedPreferences;

/**
 * The launcher's EXTRAS screen and its SOUND TEST (docs/EXTRAS.md), drawn with the launcher's own
 * pieces (LauncherView) so they look like the other screens. Settings go to the "extras" file
 * ({@link unleashed.android.ExtrasSettings}), written with commit() because the game screen runs in
 * its own process.
 */
final class LauncherExtras {
    /** Sound test: stop the test track and play nothing. */
    static final int TRACK_SILENCE = -2;
    /** Sound test: back to the launcher's own music. */
    static final int TRACK_LAUNCHER = -1;

    private final LauncherView v;
    private final SharedPreferences prefs;
    /** The sound test's last chosen track (for its description). */
    private int lastTrack = -1;

    LauncherExtras(LauncherView v, SharedPreferences prefs) {
        this.v = v;
        this.prefs = prefs;
    }

    /** Back from an extras screen. */
    void back() {
        if (v.screen == LauncherView.S_SOUND_TEST) {
            v.screen = LauncherView.S_EXTRAS;
            v.actions.playTrack(TRACK_LAUNCHER);
        } else {
            v.screen = LauncherView.S_HOME;
        }
    }

    /** An on/off row; pressing flips it, commits, and shows {@code hint} when switched on. */
    private void toggle(float x, float y, float w, String label, String key, String on, String off, String hint) {
        boolean value = prefs.getBoolean(key, false);
        if (v.choice(x, y, w, label, value ? on : off)) {
            prefs.edit().putBoolean(key, !value).commit();
            if (!value && hint != null) v.toast(hint);
        }
    }

    /** A volume row (0 to 100 in steps of 10). */
    private boolean volume(float x, float y, float w, String label, String key, int def) {
        int value = prefs.getInt(key, def);
        if (v.choice(x, y, w, label, value + "%")) {
            prefs.edit().putInt(key, nextVolume(value)).commit();
            return true;
        }
        return false;
    }

    void screenExtras() {
        Ui ui = v.ui;
        v.background();
        v.header("EXTRAS");
        float w = Math.min(820, ui.vw - 80), x = (ui.vw - w) / 2, y = 76;
        v.panel(x, y, w, 410);
        // (rows 46 apart, sections 48, headings 26: room for the STAGES section's second row)
        float rx = x + 30, rw = w - 60, ry = y + 30, half = (rw - 20) / 2, rx2 = rx + half + 20;

        v.heading(rx, ry, "STAGES");
        ry += 26;
        toggle(rx, ry, half, "NIGHT STAGES", KEY_SKIP_NIGHT, "SKIP", "PLAY", "STORY MODE SKIPS THE WEREHOG STAGES");
        toggle(rx2, ry, half, "ALL STAGES", KEY_UNLOCK_ALL, "OPEN", "OFF", "EVERY STAGE IN CONTINUE AND TIME ATTACK");
        ry += 46;
        // MAZURI: the 240x320 build's Mazuri act 1 (docs/STAGES125.md); greyed out without that jar, like ART
        boolean hasHd = unleashed.android.ArtSettings.hasJar(v.getContext());
        boolean mazuri = prefs.getBoolean(KEY_STAGES125, false);
        if (v.jarChoice(rx, ry, half, "MAZURI", hasHd, mazuri ? "ON" : "OFF")) {
            if (hasHd) {
                prefs.edit().putBoolean(KEY_STAGES125, !mazuri).commit();
                if (!mazuri) {
                    v.toast(unleashed.android.ArtSettings.load(v.getContext()).mobile
                            ? "ZONE 4 AND IN THE STORY AFTER SPAGONIA ACT 2"
                            : "ZONE 4 AFTER SPAGONIA: NEEDS ART: MOBILE JAVA");
                }
            } else {
                v.toast("CHOOSE YOUR 240x320 JAR");
                v.actions.chooseHdArtJar();
            }
        }
        // CHUN-NAN 3: the 240x320 build's Chun-Nan act 3 (docs/STAGES125.md); same needs as MAZURI
        boolean chunnan3 = prefs.getBoolean(KEY_CHUNNAN3, false);
        if (v.jarChoice(rx2, ry, half, "CHUN-NAN 3", hasHd, chunnan3 ? "ON" : "OFF")) {
            if (hasHd) {
                prefs.edit().putBoolean(KEY_CHUNNAN3, !chunnan3).commit();
                if (!chunnan3) {
                    v.toast(unleashed.android.ArtSettings.load(v.getContext()).mobile
                            ? "ZONE 1 ACT 3 AND IN THE STORY AFTER CHUN-NAN ACT 2"
                            : "ZONE 1 ACT 3: NEEDS ART: MOBILE JAVA");
                }
            } else {
                v.toast("CHOOSE YOUR 240x320 JAR");
                v.actions.chooseHdArtJar();
            }
        }
        ry += 48;

        v.heading(rx, ry, "SOUND");
        ry += 26;
        toggle(rx, ry, half, "SOUND EFFECTS", KEY_SFX, "ON", "OFF", "NEW CHIP SOUNDS FOR JUMPS, RINGS AND MORE");
        volume(rx2, ry, half, "EFFECTS VOLUME", KEY_SFX_VOLUME, DEFAULT_SFX_VOLUME);
        ry += 46;
        if (volume(rx, ry, half, "MUSIC VOLUME", KEY_MUSIC_VOLUME, DEFAULT_MUSIC_VOLUME)) v.actions.musicChanged();
        int track = validLauncherTrack(prefs.getInt(KEY_LAUNCHER_TRACK, 0));
        if (v.choice(rx2, ry, half, "MENU MUSIC", TRACKS[track])) {
            prefs.edit().putInt(KEY_LAUNCHER_TRACK, nextLauncherTrack(track)).commit();
            v.actions.playTrack(TRACK_LAUNCHER); // the new choice starts now
        }
        ry += 48;

        v.heading(rx, ry, "PLAY");
        ry += 26;
        toggle(rx, ry, half, "BOOST AURA", KEY_AURA, "ON", "OFF", "A GLOW AND AFTER-IMAGES WHILE BOOSTING");
        toggle(rx2, ry, half, "QUICK RESTART", KEY_QUICK_RESTART, "ON", "OFF", "PAUSE, RESTART: NO QUESTION ASKED");
        ry += 46;
        toggle(rx, ry, half, "BEST TIME", KEY_BEST_TIME, "SHOW", "OFF", "TIME ATTACK SHOWS YOUR BEST TIME AT THE START");
        toggle(rx2, ry, half, "GHOST RUN", KEY_GHOST, "ON", "OFF", "TIME ATTACK: RACE YOUR BEST RUN");

        int sk = v.softKeys("SOUND TEST", "BACK");
        if (sk == 1) {
            v.screen = LauncherView.S_SOUND_TEST;
            v.actions.playTrack(TRACK_SILENCE);
        }
        if (sk == 2) back();
    }

    void screenSoundTest() {
        Ui ui = v.ui;
        v.background();
        v.header("SOUND TEST");
        float w = Math.min(900, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        v.panel(x, y, w, 404);
        float rx = x + 30, rw = w - 60, colW = (rw - 20) / 2;
        v.heading(rx, y + 40, "THE GAME'S OWN MUSIC, FROM YOUR GAME FILE");
        int playing = v.actions.playingTrack();
        for (int i = 0; i < TRACKS.length; i++) {
            float cx = rx + (i / 5) * (colW + 20), cy = y + 70 + (i % 5) * 46;
            String label = (i + 1 < 10 ? "0" : "") + (i + 1) + " " + TRACKS[i];
            if (v.choice(cx, cy, colW, label, playing == i ? "PLAYING" : "PLAY")) {
                lastTrack = i;
                v.actions.playTrack(playing == i ? TRACK_SILENCE : i);
            }
        }
        int shown = playing >= 0 ? playing : lastTrack;
        if (shown >= 0) {
            String what = (playing >= 0 ? "NOW PLAYING: " : "") + TRACK_INFO[shown]
                    + (isMusic(shown) ? "" : " (a short jingle)");
            v.body(rx, y + 70 + 5 * 46 + 6, rw, what);
        }
        int sk = v.softKeys("STOP", "BACK");
        if (sk == 1) v.actions.playTrack(TRACK_SILENCE);
        if (sk == 2) back();
    }
}
