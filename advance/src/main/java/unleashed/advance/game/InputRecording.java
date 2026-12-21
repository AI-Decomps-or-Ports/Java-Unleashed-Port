package unleashed.advance.game;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import unleashed.advance.physics.Buttons;

/**
 * A button stream for one stage: which {@link Buttons} are held from which update on. Holds no
 * game data (frame numbers and button bits only), so recordings can live in the repository.
 *
 * <p>Text format: {@code #} comments, {@code level n}, then one line per change,
 * {@code <frame> <buttons>} with the letters L R U D J (jump) B (boost) A (action), {@code -} for
 * none; the buttons are held from that update until the next line. {@code end <frame>} ends it.
 */
public final class InputRecording {
    public int level = -1;
    /** Change points: frame, buttons (ascending frames). */
    public final List<int[]> changes = new ArrayList<int[]>();
    public int end;

    public static String letters(int b) {
        if (b == 0) return "-";
        StringBuilder s = new StringBuilder();
        if ((b & Buttons.LEFT) != 0) s.append('L');
        if ((b & Buttons.RIGHT) != 0) s.append('R');
        if ((b & Buttons.UP) != 0) s.append('U');
        if ((b & Buttons.DOWN) != 0) s.append('D');
        if ((b & Buttons.JUMP) != 0) s.append('J');
        if ((b & Buttons.BOOST) != 0) s.append('B');
        if ((b & Buttons.ACTION) != 0) s.append('A');
        return s.toString();
    }

    public static int parseButtons(String s) {
        int b = 0;
        for (char c : s.toUpperCase(Locale.ROOT).toCharArray()) {
            switch (c) {
                case 'L': b |= Buttons.LEFT; break;
                case 'R': b |= Buttons.RIGHT; break;
                case 'U': b |= Buttons.UP; break;
                case 'D': b |= Buttons.DOWN; break;
                case 'J': b |= Buttons.JUMP; break;
                case 'B': b |= Buttons.BOOST; break;
                case 'A': b |= Buttons.ACTION; break;
                case '-': break;
                default: throw new IllegalArgumentException("unknown button " + c);
            }
        }
        return b;
    }

    /** From a per-update button array (consecutive equal values are merged). */
    public static InputRecording of(int level, int[] perFrame, int length) {
        InputRecording r = new InputRecording();
        r.level = level;
        int last = -1;
        for (int f = 0; f < length; f++) {
            if (perFrame[f] != last) {
                r.changes.add(new int[] {f, perFrame[f]});
                last = perFrame[f];
            }
        }
        r.end = length;
        return r;
    }

    /** The buttons held at update {@code frame} (0-based). */
    public int buttonsAt(int frame) {
        int b = 0;
        for (int[] c : changes) {
            if (c[0] > frame) break;
            b = c[1];
        }
        return b;
    }

    /** Per-update buttons, {@code end} long. */
    public int[] perFrame() {
        int[] out = new int[end];
        int k = 0, b = 0;
        for (int f = 0; f < end; f++) {
            while (k < changes.size() && changes.get(k)[0] <= f) b = changes.get(k++)[1];
            out[f] = b;
        }
        return out;
    }

    public static InputRecording read(InputStream in) throws IOException {
        InputRecording r = new InputRecording();
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String line;
        while ((line = br.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\\s+");
            if (p[0].equals("level")) r.level = Integer.parseInt(p[1]);
            else if (p[0].equals("end")) r.end = Integer.parseInt(p[1]);
            else r.changes.add(new int[] {Integer.parseInt(p[0]), parseButtons(p.length > 1 ? p[1] : "-")});
        }
        if (r.end == 0 && !r.changes.isEmpty()) r.end = r.changes.get(r.changes.size() - 1)[0] + 1;
        return r;
    }

    public String write(String comment) {
        StringBuilder s = new StringBuilder();
        if (comment != null) for (String l : comment.split("\n")) s.append("# ").append(l).append('\n');
        s.append("level ").append(level).append('\n');
        for (int[] c : changes) s.append(c[0]).append(' ').append(letters(c[1])).append('\n');
        s.append("end ").append(end).append('\n');
        return s.toString();
    }

    /** Plays the recording on {@code stage} (fresh from its start); returns the stage's status at the end (up to {@code extra} updates more for the goal run). */
    public int play(AdvanceStage stage, int extra) {
        int[] b = perFrame();
        for (int f = 0; f < b.length && stage.status() == AdvanceStage.RUNNING; f++) stage.step(b[f]);
        for (int f = 0; f < extra && stage.status() == AdvanceStage.RUNNING; f++) stage.step(0);
        return stage.status();
    }
}
