package unleashed.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * A playtest script: lines "t key name", "t hold name secs", "t shot name" (play.sh's format),
 * plus "t pause", "t resume" and "t stop" (Port.pause / resume / stop, for testing the
 * lifecycle), and "t extras names" (switch on the port's extras, see unleashed.port.Extras);
 * '#' starts a comment.
 */
final class Script {
    static final class Step {
        final double time;
        final String command;
        final String arg;
        final double seconds;

        Step(double time, String command, String arg, double seconds) {
            this.time = time;
            this.command = command;
            this.arg = arg;
            this.seconds = seconds;
        }
    }

    private Script() {
    }

    static List<Step> parse(File file) throws IOException {
        List<Step> steps = new ArrayList<>();
        int lineNo = 0;
        for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
            lineNo++;
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] p = line.split("\\s+");
            try {
                double t = Double.parseDouble(p[0]);
                String cmd = p[1];
                switch (cmd) {
                    case "key":
                    case "down":
                    case "up":
                    case "shot":
                    case "extras":
                        steps.add(new Step(t, cmd, p[2], 0));
                        break;
                    case "hold":
                        steps.add(new Step(t, cmd, p[2], Double.parseDouble(p[3])));
                        break;
                    case "teleport": // put the Classic player at x,y (desktop testing)
                    case "hurt": // hurt the player holding this many rings, as by an enemy (desktop testing)
                    case "stage125": // start a 240x320 stage (level number) from the main menu (docs/STAGES125.md)
                    case "options": // switch on GameOptions (ringScatter, drownWarning)
                    case "progress": // a save that reached level n (desktop testing)
                        steps.add(new Step(t, cmd, p[2], 0));
                        break;
                    case "water": // drop the Classic player into level region n (default 0; desktop testing)
                        steps.add(new Step(t, cmd, p.length > 2 ? p[2] : "0", 0));
                        break;
                    case "air": // print the Classic player's air and the drown warning's number
                    case "stage-select": // print the stage selection: zone tabs, the open zone's rows and levels
                    case "pause":
                    case "resume":
                    case "stop":
                        steps.add(new Step(t, cmd, null, 0));
                        break;
                    default:
                        throw new IllegalArgumentException("unknown command " + cmd);
                }
                if (cmd.equals("key") || cmd.equals("hold") || cmd.equals("down") || cmd.equals("up")) {
                    Keys.code(p[2]); // check the name now
                }
            } catch (RuntimeException e) {
                throw new IOException(file + ":" + lineNo + ": " + e.getMessage(), e);
            }
        }
        return steps;
    }
}
