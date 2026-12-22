package unleashed.pc;

import java.io.File;
import java.util.List;
import javax.swing.SwingUtilities;
import unleashed.launcher.GameFile;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.pc.editor.EditorApp;

/**
 * The stage editor's process (PcMain --editor, started from the launcher main menu's EDITOR drawer): the editor window on
 * the game data the launcher installed (and the 240x320 jar, if added), the player's stages folder
 * ({@link PcPaths#stages}), test-play as a game process of its own (PcMain --test-stage f --test-level n)
 * and the controllers. Exit codes as the game's: 3 no game data.
 */
final class PcEditor {
    private PcEditor() {}

    static void main() throws Exception {
        // pixel text: no smoothing of the Silkscreen letters (the launcher's look)
        System.setProperty("awt.useSystemAAFontSettings", "off");
        System.setProperty("swing.aatext", "false");
        PcPaths paths = PcPaths.forThisUser();
        if (!GameFile.installed(paths.game)) {
            System.err.println("no game data in " + paths.game);
            System.exit(PcGame.EXIT_NO_DATA);
        }
        Prefs prefs = new PcPrefs(paths.settings);
        // BACKGROUND SCROLL: the editor's backdrop places the 240x320 backgrounds as the game will
        unleashed.port.GameOptions.backgroundParallax = PrefKeys.backgroundParallax(prefs);
        // the editor's own sounds (STYLE's chime) at the launcher's effects volume
        EditorApp.effectsVolume = () -> PrefKeys.clampPercent(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.SFX_VOLUME, PrefKeys.DEFAULT_SFX_VOLUME));
        paths.logs.mkdirs();
        File testLog = new File(paths.logs, "editor-test.log");
        EditorApp.openForPc(paths.game, paths.hdJar.isFile() ? paths.hdJar : null, paths.editor, paths.stages, (stage, level) -> {
            List<String> cmd = PcLauncher.selfCommand();
            cmd.add("--test-stage");
            cmd.add(stage.getPath());
            cmd.add("--test-level");
            cmd.add(String.valueOf(level));
            return new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(testLog).start();
        });
        if (prefs.getBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, true)) {
            Gamepads.start(new Gamepads.Sink() {
                @Override
                public void game(String source, int code) {
                }

                @Override
                public void nav(int navKey) {
                }

                @Override
                public void button(String name) {
                    SwingUtilities.invokeLater(() -> EditorApp.padButton(name));
                }
            }, PadMap.parse(prefs.getString(PrefKeys.INPUT, PadMap.PREF_KEY, null)));
        }
    }
}
