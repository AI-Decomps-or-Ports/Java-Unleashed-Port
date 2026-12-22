package unleashed.advance.stage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The dialog lines of a level's tasks (level pack entry 9, the original's cutscene scripts, read
 * like Game.startLevelTask / stepLevelTask): which speaker says which text and how long the task
 * waits for it to be read. Everything else in a task (camera moves, task sprites, player control)
 * is skipped: the Advance runner shows the tutorial dialogs without stopping the play.
 *
 * <p>Layout: one byte (not read), then per task an s16 length and that many bytes of
 * instructions. An instruction is an opcode byte and its operands (sizes as stepLevelTask reads
 * them); opcode 43 is an event {group, argument}: groups 24 (Sonic says), 25 (Eggman), 31 (Chip)
 * open a dialog with text id = argument, 26 waits argument updates (62 ms) for it.
 */
public final class LevelTasks {
    /** Speakers, as the original's dialog slots: 1 Sonic, 2 Eggman, 3 Chip. */
    public static final int SONIC = 1, EGGMAN = 2, CHIP = 3;
    /** Text ids of the speaker names (Game.TEXT_SPEAKER_*) in the 176x220 build. */
    public static final int TEXT_SPEAKER_SONIC = 217, TEXT_SPEAKER_CHIP = 219, TEXT_SPEAKER_EGGMAN = 220;
    /** The 240x320 build's: 221 "Sonic:", 222 "Werehog:", 223 "Chip:", 224 "Eggman:". */
    public static final int MOBILE_SPEAKER_SONIC = 221, MOBILE_SPEAKER_CHIP = 223, MOBILE_SPEAKER_EGGMAN = 224;

    /** The text id of a speaker's name label in the installed build. */
    public static int speakerTextId(int speaker) {
        boolean m = GameVariant.current() == GameVariant.MOBILE;
        if (speaker == CHIP) return m ? MOBILE_SPEAKER_CHIP : TEXT_SPEAKER_CHIP;
        if (speaker == EGGMAN) return m ? MOBILE_SPEAKER_EGGMAN : TEXT_SPEAKER_EGGMAN;
        return m ? MOBILE_SPEAKER_SONIC : TEXT_SPEAKER_SONIC;
    }

    /** One dialog: speaker, text id, updates (62 ms ticks) the task waits for it (0 if not given). */
    public static final class Line {
        public final int speaker, textId;
        public int waitTicks;

        Line(int speaker, int textId) {
            this.speaker = speaker;
            this.textId = textId;
        }
    }

    private LevelTasks() {}

    /** Text {@code id} of the game's English text pack, or null. */
    public static String text(int id) {
        return LoadedStage.text(id);
    }

    /** The dialog lines of every task of level {@code levelIndex} (empty lists when a task has none). */
    public static List<List<Line>> load(int levelIndex) throws IOException {
        byte[] b = Pack.open("/" + (LevelData.LEVEL_PACK_BASE + levelIndex)).entry(GameVariant.current().tasksEntry);
        return parse(b);
    }

    static List<List<Line>> parse(byte[] b) {
        List<List<Line>> tasks = new ArrayList<List<Line>>();
        if (b == null || b.length < 3) return tasks;
        int at = 1;
        while (at + 2 <= b.length) {
            int len = Pack.s16(b, at);
            at += 2;
            if (len < 0 || at + len > b.length) break;
            tasks.add(lines(b, at, at + len));
            at += len;
        }
        return tasks;
    }

    private static List<Line> lines(byte[] b, int at, int end) {
        List<Line> out = new ArrayList<Line>();
        Line last = null;
        while (at < end) {
            int op = b[at++];
            int size = operandBytes(op);
            if (size < 0) continue; // the original logs an error and reads on from the next byte
            if (at + size > end) break;
            if (op == 43) {
                int group = b[at] & 255, arg = b[at + 1] & 255;
                if (group == 24 || group == 25 || group == 31) {
                    last = new Line(group == 24 ? SONIC : group == 25 ? EGGMAN : CHIP, arg);
                    out.add(last);
                } else if (group == 26 && last != null) {
                    last.waitTicks += arg;
                }
            }
            at += size;
        }
        return out.isEmpty() ? Collections.<Line>emptyList() : out;
    }

    /** Operand bytes of each opcode stepLevelTask knows; -1 for the others. */
    static int operandBytes(int op) {
        switch (op) {
            case 11: return 5;           // camera move: x, y (s16), frames
            case 21: return 8;           // sprite new: slot, (unused), sprite, x, y (s16), layer
            case 22: return 1;           // sprite delete
            case 23: case 24: return 5;  // add / remove flags: slot, mask (s32)
            case 25: return 3;           // set anim frame: slot, anim, frame
            case 26: return 2;           // set anim: slot, anim
            case 27: return 3;           // set anim ex: slot, offset, base slot
            case 29: return 1;           // apply anim offset: slot
            case 30: case 31: return 5;  // set pos / params: slot, a, b (s16)
            case 33: return 2;           // set palette: slot, palette
            case 41: return 1;           // wait end anim: slot
            case 42: return 1;           // wait: frames
            case 43: return 2;           // event: group, argument
            case 46: return 2;           // set anim base: index, value
            default: return -1;
        }
    }
}
