package unleashed.stages.pack;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * A stage's level tasks (docs/STAGE-FORMAT.md, "Level tasks"): the cutscene scripts that region
 * and state triggers start by number (Game.startLevelTask, stepLevelTask). The entry is
 * <pre>
 * u8 task count (not read by the game), then per task: s16 length, that many instruction bytes
 * </pre>
 * and an instruction is an opcode byte and its operands ({@link #operandBytes}). The game reads an
 * unknown opcode as a one-byte instruction that does nothing.
 */
public final class LevelTasks {
    public static final int OP_CAMERA_MOVE = 11, OP_SPRITE_NEW = 21, OP_SPRITE_DELETE = 22, OP_ADD_FLAGS = 23, OP_REMOVE_FLAGS = 24,
            OP_SET_ANIM_FRAME = 25, OP_SET_ANIM = 26, OP_SET_ANIM_EX = 27, OP_APPLY_ANIM_OFFSET = 29, OP_SET_POS = 30, OP_SET_PARAMS = 31,
            OP_SET_PALETTE = 33, OP_WAIT_END_ANIM = 41, OP_WAIT = 42, OP_EVENT = 43, OP_SET_ANIM_BASE = 46;

    /** Operand bytes of each opcode the game knows (Game.stepLevelTask), -1 for the others. */
    public static int operandBytes(int op) {
        switch (op) {
            case OP_CAMERA_MOVE: return 5;   // x, y (s16), frames (u8)
            case OP_SPRITE_NEW: return 8;    // slot, (unused), sprite, x, y (s16), layer
            case OP_SPRITE_DELETE: return 1; // slot
            case OP_ADD_FLAGS:
            case OP_REMOVE_FLAGS: return 5;  // slot, mask (s32)
            case OP_SET_ANIM_FRAME: return 3; // slot, anim, frame (255: keep)
            case OP_SET_ANIM: return 2;      // slot, anim
            case OP_SET_ANIM_EX: return 3;   // slot, offset, base index
            case OP_APPLY_ANIM_OFFSET: return 1; // slot
            case OP_SET_POS:
            case OP_SET_PARAMS: return 5;    // slot, x, y (s16)
            case OP_SET_PALETTE: return 2;   // slot, palette
            case OP_WAIT_END_ANIM: return 1; // slot
            case OP_WAIT: return 1;          // frames
            case OP_EVENT: return 2;         // group, argument
            case OP_SET_ANIM_BASE: return 2; // index, value
            default: return -1;
        }
    }

    /** The opcode's name, or "op n". */
    public static String opName(int op) {
        switch (op) {
            case OP_CAMERA_MOVE: return "camera move";
            case OP_SPRITE_NEW: return "sprite new";
            case OP_SPRITE_DELETE: return "sprite delete";
            case OP_ADD_FLAGS: return "add flags";
            case OP_REMOVE_FLAGS: return "remove flags";
            case OP_SET_ANIM_FRAME: return "set anim frame";
            case OP_SET_ANIM: return "set anim";
            case OP_SET_ANIM_EX: return "set anim ex";
            case OP_APPLY_ANIM_OFFSET: return "apply anim offset";
            case OP_SET_POS: return "set position";
            case OP_SET_PARAMS: return "set move";
            case OP_SET_PALETTE: return "set palette";
            case OP_WAIT_END_ANIM: return "wait for anim end";
            case OP_WAIT: return "wait";
            case OP_EVENT: return "event";
            case OP_SET_ANIM_BASE: return "set anim base";
            default: return "op " + op;
        }
    }

    /** One instruction: opcode and operand bytes. */
    public static final class Op {
        public int opcode;
        /** The operand bytes (as many as {@link #operandBytes}, none for an unknown opcode). */
        public byte[] operands;

        public Op(int opcode, byte... operands) {
            this.opcode = opcode;
            this.operands = operands == null ? new byte[0] : operands.clone();
        }

        /** Operand byte {@code i} (0-255). */
        public int u8(int i) {
            return operands[i] & 0xFF;
        }

        /** The little-endian s16 at operand byte {@code i}. */
        public int s16(int i) {
            return (short) ((operands[i] & 0xFF) | (operands[i + 1] & 0xFF) << 8);
        }

        public void setU8(int i, int v) {
            operands[i] = (byte) v;
        }

        public void setS16(int i, int v) {
            operands[i] = (byte) v;
            operands[i + 1] = (byte) (v >> 8);
        }

        /**
         * True when the operands are those the game reads for this opcode. False for an instruction
         * cut short by its task's end (kept as read; no stage of either jar has one).
         */
        public boolean complete() {
            int n = operandBytes(opcode);
            return n < 0 ? operands.length == 0 : operands.length == n;
        }

        public Op copy() {
            return new Op(opcode, operands);
        }

        @Override
        public String toString() {
            StringBuilder s = new StringBuilder(opName(opcode));
            for (byte b : operands) {
                s.append(' ').append(b & 0xFF);
            }
            return s.toString();
        }
    }

    /** One task: its instructions in order. */
    public static final class Task {
        public final List<Op> ops = new ArrayList<Op>();

        public Task copy() {
            Task t = new Task();
            for (Op o : ops) {
                t.ops.add(o.copy());
            }
            return t;
        }

        int byteLength() {
            int n = 0;
            for (Op o : ops) {
                n += 1 + o.operands.length;
            }
            return n;
        }
    }

    /** The tasks, task 0 first (triggers name them by this number). */
    public final List<Task> tasks = new ArrayList<Task>();
    /** The count byte when it was not the number of tasks (never in either jar), else -1. */
    int countByte = -1;
    /** Bytes after the last whole task (none in either jar), kept as read. */
    byte[] trailing = new byte[0];

    public LevelTasks copy() {
        LevelTasks c = new LevelTasks();
        for (Task t : tasks) {
            c.tasks.add(t.copy());
        }
        c.countByte = countByte;
        c.trailing = trailing.clone();
        return c;
    }

    // ---------------------------------------------------------------- bytes (StageCodec)

    static LevelTasks parse(byte[] b) {
        LevelTasks lt = new LevelTasks();
        if (b.length == 0) {
            lt.countByte = -2; // an empty entry: no count byte at all
            return lt;
        }
        int at = 1;
        while (at + 2 <= b.length) {
            int len = (short) ((b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8);
            if (len < 0 || at + 2 + len > b.length) {
                break;
            }
            at += 2;
            Task t = new Task();
            int end = at + len;
            int p = at;
            while (p < end) {
                int op = b[p++] & 0xFF;
                int n = operandBytes(op);
                int take = n < 0 ? 0 : Math.min(n, end - p);
                byte[] operands = new byte[take];
                System.arraycopy(b, p, operands, 0, take);
                p += take;
                t.ops.add(new Op(op, operands));
            }
            lt.tasks.add(t);
            at = end;
        }
        lt.trailing = java.util.Arrays.copyOfRange(b, at, b.length);
        int count = b[0] & 0xFF;
        lt.countByte = count == lt.tasks.size() ? -1 : count;
        return lt;
    }

    byte[] toBytes() {
        if (countByte == -2 && tasks.isEmpty() && trailing.length == 0) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(countByte >= 0 ? countByte : tasks.size());
        for (Task t : tasks) {
            int len = t.byteLength();
            if (len > Short.MAX_VALUE) {
                throw new IllegalStateException("a level task of " + len + " bytes (at most 32767)");
            }
            out.write(len & 0xFF);
            out.write((len >> 8) & 0xFF);
            for (Op o : t.ops) {
                out.write(o.opcode);
                out.write(o.operands, 0, o.operands.length);
            }
        }
        out.write(trailing, 0, trailing.length);
        return out.toByteArray();
    }
}
