package unleashed.port;

import java.util.ArrayList;
import java.util.List;

/**
 * PORT: BUTTON PROMPTS for runs without a platform (the desktop runner with {@code -Dunleashed.prompts=...},
 * tests): the port's default bindings (the PC's PcKeyMap and PadMap defaults, the Android touch controls,
 * CLASSIC style). The apps give {@link KeyPrompts#source} their own live bindings instead.
 */
public final class DefaultControls {
    private DefaultControls() {
    }

    /** Default keyboard: canonical key name, MIDP code. */
    static final Object[][] KEYS = {
        {"UP", 50}, {"DOWN", 56}, {"LEFT", 52}, {"RIGHT", 54},
        {"NUMUP", 50}, {"NUMDOWN", 56}, {"NUMLEFT", 52}, {"NUMRIGHT", 54},
        {"W", 50}, {"A", 52}, {"S", 56}, {"D", 54}, {"SPACE", 50}, {"Z", 50}, {"J", 50},
        {"X", 53}, {"K", 53}, {"ENTER", 53}, {"SHIFT", 53},
        {"Q", -6}, {"F1", -6}, {"E", -7}, {"F2", -7}, {"ESC", -7}, {"NUM*", 42},
    };

    /** Default controller (the new defaults: X and Y jump). */
    static final Object[][] PAD = {
        {"A", 53}, {"B", 50}, {"X", 50}, {"Y", 50}, {"LB", 55}, {"RB", 57}, {"LT", 56}, {"RT", 53},
        {"START", -6}, {"BACK", -7}, {"UP", 50}, {"DOWN", 56}, {"LEFT", 52}, {"RIGHT", 54},
    };

    public static final KeyPrompts.Source SOURCE = new KeyPrompts.Source() {
        @Override
        public String[] bound(int device, int midp, boolean werehog) {
            if (device == KeyPrompts.TOUCH) return PromptNames.touch("classic", midp, werehog);
            List<String> names = new ArrayList<String>();
            if (device == KeyPrompts.CONTROLLER) {
                for (Object[] e : PAD) if ((Integer) e[1] == midp) names.add((String) e[0]);
                return PromptNames.pad(names, midp);
            }
            for (Object[] e : KEYS) if ((Integer) e[1] == midp) names.add((String) e[0]);
            if (midp >= 48 && midp <= 57) {
                names.add(String.valueOf((char) midp));
                names.add("NUM" + (char) midp);
            }
            return PromptNames.keys(names, midp);
        }
    };
}
