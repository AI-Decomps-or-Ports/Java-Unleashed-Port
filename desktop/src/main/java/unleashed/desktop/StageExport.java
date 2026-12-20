package unleashed.desktop;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.Json;
import unleashed.advance.stage.StageDescription;

/**
 * Writes an original day stage as a stage description (docs/STAGE-FORMAT.md in
 * Unleashed-Advance-2-Redux).
 *
 * <pre>
 * desktop stage-export --jar game.jar --level n --out stage.json [--import-only]
 * </pre>
 * The full description holds the stage's data (the player's own game data: write it to a
 * git-ignored folder). With --import-only it only references the level ({"import": {"level": n}}),
 * which can be committed.
 */
public final class StageExport {
    private StageExport() {}

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null, out = null;
        int level = 0;
        boolean full = true;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar":
                case "--data": jar = args[++i]; break;
                case "--level": level = Integer.parseInt(args[++i]); break;
                case "--out": out = args[++i]; break;
                case "--import-only": full = false; break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (jar == null || out == null) {
            throw new IllegalArgumentException("usage: stage-export --jar game.jar --level n --out stage.json [--import-only]");
        }
        GameData.installPath(new File(jar));
        String text = Json.write(StageDescription.describe(level, full));
        File f = new File(out);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
        System.out.println("wrote " + f + " (" + text.length() + " bytes)");
    }
}
