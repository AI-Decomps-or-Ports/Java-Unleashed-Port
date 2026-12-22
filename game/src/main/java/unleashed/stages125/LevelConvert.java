package unleashed.stages125;

import java.util.ArrayList;
import java.util.List;

/**
 * PORT (stages125, docs/STAGES125.md): turns a level of the player's 240x320 jar (Sonic Unleashed
 * v1.2.5) into the layout the 176x220 game (v1.2.9) reads, at load time. Pure functions on byte
 * arrays: nothing here is game data, and the result is never stored.
 *
 * <p>Both builds run the same engine on differently laid-out data. The 240x320 world is the
 * 176x220 one at 5/4 (20 px tiles against 16), so a 240x320 tile is one game tile and a 240x320
 * position times 4/5 is a game position ({@link #pos}). Layouts (unpacked pack entries):
 * <pre>
 * entry   240x320 (9 entries)                        176x220 (10 entries)
 * 0-5     layer 0 / 1: header (s16 cols, rows), tile ids, flip flags   the same
 * 6       collision, one byte per layer-1 tile:      (not read)
 *         255 nothing, 0 solid, 1 deadly, 2
 * 7       actor records                              collision, 2 bits per tile (the 240x320 byte + 1),
 *                                                    4 tiles per byte, low bits first
 * 8       level tasks                                actor records
 * 9       -                                          level tasks
 * </pre>
 * Records are {@code u8 n, n x s16 {kind, id, x, y, activation, p0, p1, ...}} in both; the kinds
 * the 176x220 code knows and that Mazuri act 1 uses are converted ({@link #convertRecord}), the
 * others are left out and listed ({@link Report}).
 */
public final class LevelConvert {
    private LevelConvert() {}

    /** Record word index of the first parameter (p0). */
    static final int P = 5;

    /** A 240x320 position or length in game pixels: v * 4 / 5, rounded to nearest (halves away from minus infinity). */
    public static int pos(int v) {
        return floorDiv(4 * v + 2, 5);
    }

    /**
     * A launch speed (px per update) in game pixels. Both builds use the same gravity constants
     * (512, 1024, 1280 in 8.8, found in both builds' player classes), so a launch that keeps its
     * arc in a world 4/5 the size needs sqrt(4/5) of the speed (height v^2 / 2g and range
     * 2 vx vy / g both scale by 4/5): v * 894 / 1000, rounded.
     */
    public static int launchSpeed(int v) {
        return floorDiv(894 * v + 500, 1000);
    }

    /** A speed in px per update of something that moves at a constant speed (platforms): 4/5, at least 1 if it was. */
    public static int moveSpeed(int v) {
        if (v == 0) {
            return 0;
        }
        int s = pos(v);
        return s == 0 ? (v > 0 ? 1 : -1) : s;
    }

    /**
     * A 240x320 sprite's animation frame time (units its build plays in 62 ms) in the game's units of
     * 40 ms (Entity.frameTimeUnitMs): t * 62 / 40, rounded, at most 255; 0 stays 0.
     */
    public static int animTime(int t) {
        return t <= 0 ? 0 : Math.min(255, (t * 62 + 20) / 40);
    }

    private static int floorDiv(int a, int b) {
        int q = a / b;
        if ((a % b != 0) && ((a < 0) != (b < 0))) {
            q--;
        }
        return q;
    }

    // ---------------------------------------------------------------- collision

    /**
     * The 240x320 collision (one byte per tile: 255 nothing, 0 solid, 1 deadly, 2 the 176x220
     * code 3) as the 176x220 game's 2-bit codes, 4 tiles per byte, least significant pair first.
     * A byte that is no code (3..254) becomes 0 (nothing) and is counted in {@code report}.
     */
    public static byte[] packCollision(byte[] bytes, int tiles, Report report) {
        byte[] packed = new byte[(tiles + 3) / 4];
        for (int i = 0; i < tiles && i < bytes.length; i++) {
            int code = ((bytes[i] & 0xFF) + 1) & 0xFF;
            if (code > 3) {
                if (report != null) {
                    report.badCollision++;
                }
                code = 0;
            }
            packed[i / 4] |= (byte) (code << ((i % 4) * 2));
        }
        return packed;
    }

    // ---------------------------------------------------------------- records

    /** What a conversion left out, for the docs and the log. */
    public static final class Report {
        /** One line per left-out record: kind, variant, position (240x320 px) and why. */
        public final List<String> skipped = new ArrayList<String>();
        /** One line per record kept with a different behaviour or look than in the 240x320 build. */
        public final List<String> changed = new ArrayList<String>();
        public int kept;
        public int badCollision;

        void change(short[] r, String why) {
            changed.add("kind " + r[0] + (r.length > P + 1 ? " p1 " + r[P + 1] : "") + " at " + r[2] + "," + r[3] + ": " + why);
        }

        void skip(short[] r, String why) {
            skipped.add("kind " + r[0] + (r.length > P + 1 ? " p1 " + r[P + 1] : "") + " at " + (r.length > 3 ? r[2] + "," + r[3] : "?") + ": " + why);
        }
    }

    /** Parses records ({@code u8 n, n x s16}). */
    public static List<short[]> parseRecords(byte[] data) {
        List<short[]> out = new ArrayList<short[]>();
        int pos = 0;
        while (pos < data.length) {
            int n = data[pos++] & 0xFF;
            if (pos + 2 * n > data.length) {
                break;
            }
            short[] r = new short[n];
            for (int j = 0; j < n; j++) {
                r[j] = (short) ((data[pos] & 0xFF) | (data[pos + 1] & 0xFF) << 8);
                pos += 2;
            }
            out.add(r);
        }
        return out;
    }

    /** Writes records back ({@code u8 n, n x s16}). */
    public static byte[] writeRecords(List<short[]> records) {
        int size = 0;
        for (short[] r : records) {
            size += 1 + 2 * r.length;
        }
        byte[] out = new byte[size];
        int pos = 0;
        for (short[] r : records) {
            out[pos++] = (byte) r.length;
            for (short w : r) {
                out[pos++] = (byte) w;
                out[pos++] = (byte) (w >> 8);
            }
        }
        return out;
    }

    /** Converts every record of a 240x320 level (entry 7) into the 176x220 layout (entry 8). */
    public static byte[] convertRecords(byte[] data, Report report) {
        List<short[]> out = new ArrayList<short[]>();
        boolean chip = false;
        short[] start = null;
        int maxId = 0;
        for (short[] r : parseRecords(data)) {
            short[] c = convertRecord(r, report);
            if (c != null) {
                out.add(c);
                chip |= c[0] == 41;
                if (c[0] == 0 && start == null) {
                    start = c;
                }
                maxId = Math.max(maxId, c[1]);
                if (report != null) {
                    report.kept++;
                }
            }
        }
        if (!chip && start != null) {
            // The 176x220 game loads Chip's sprite (7/41, the cutscene dialogs) only for a level with a
            // kind-41 record (every 176x220 level has one next to the start; the loader makes nothing
            // of it). The 240x320 levels have none, so one is added at the start: {41, id, x, y, 0, 0, 0, 10}.
            out.add(new short[] {41, (short) (maxId + 1), start[2], start[3], 0, 0, 0, 10});
        }
        return writeRecords(out);
    }

    /** Where the records of a 240x320 level are: record id -> {x, y}, that build's pixels. */
    public static java.util.Map<Integer, int[]> recordPositions(byte[] data) {
        java.util.Map<Integer, int[]> out = new java.util.HashMap<Integer, int[]>();
        for (short[] r : parseRecords(data)) {
            if (r.length >= 4) {
                out.put((int) r[1], new int[] {r[2], r[3]});
            }
        }
        return out;
    }

    /** The 240x320 build's patrolling robots of kind 4 (p1 = the robot's first animation in its enemy sheet 7/4). */
    static boolean isRobotVariant(int v) {
        return v == 5 || v == 13 || v == 19 || v == 33 || v == 62 || v == 80 || v == 105 || v == 119;
    }

    /**
     * One record, or null when it is left out. Positions (x, y) always become game pixels; the
     * parameters that are lengths, offsets or speeds too, per kind (the kind's parameter roles as
     * the 176x220 game's Actor.initTypeParams reads them, docs/STAGES125.md).
     */
    public static short[] convertRecord(short[] src, Report report) {
        if (src.length < 5) {
            if (report != null) {
                report.skip(src, "too short");
            }
            return null;
        }
        short[] r = src.clone();
        int kind = r[0];
        r[2] = (short) pos(r[2]);
        r[3] = (short) pos(r[3]);
        switch (kind) {
            case 0: // player start {facing}
            case 19:
            case 100: // path header (activation = path flags, p0 = first vertex id)
            case 101: // path vertex (activation = segment flags, p0 = next vertex id)
            case 7: // generic sprite: goal sign (p1 0), ring reward (p1 3)
            case 10: // swinging pole {anim, -, layer, segments, palette, direction}
            case 22: // generic sprite (signs, hint icons)
            case 26: // checkpoint
            case 28: // touch hazard {orientation, anim, layer}
            case 104: // actor-state trigger: ids only
                return r;
            case 1: // launcher {orientation, variant, vx, vy, layer, p5, p6}
            case 37: {
                int v = p(r, 1);
                if (v >= 73 && v <= 77) {
                    // the plants on vines: the 240x320 build's launcher update skips these variants and never
                    // sets their animation, so they are neither drawn nor touched there (the walkthrough shows
                    // nothing at their places): leaving them out is the same
                    if (report != null) {
                        report.skip(src, "inert and undrawn in the 240x320 build (plant launcher variant)");
                    }
                    return null;
                }
                // 54-56 (the jet pillars): the 176x220 code has their launch (Actor.initTypeParams); their
                // picture and boxes come from the 240x320 sprite 7/1 (Stages125.OWN_SPRITES)
                // launch speeds stay the 240x320 build's: the player's movement is scaled on these stages
                return r;
            }
            case 4: { // enemy {orientation, variant, box x, y, w, h, layer, group, order, hits}
                int v = p(r, 1);
                if (v == 0) {
                    r[0] = 38; // the 240x320 build's kind 4 variant 0 is the leaping enemy (176x220 kind 38)
                } else if (isRobotVariant(v)) {
                    // kept: the variant's animations and behaviour (Actor.stages125UpdateEnemy, port code)
                } else {
                    if (report != null) {
                        report.skip(src, "enemy variant the 176x220 code has no animations for");
                    }
                    return null;
                }
                for (int i = 2; i <= 5; i++) {
                    scale(r, i, LENGTH);
                }
                return r;
            }
            case 6: // collectible {orientation, variant, layer, copies, step x, step y}
                if (r.length < P + 6) {
                    // the 240x320 build's collectibles have no copy fields (p3-p5); the 176x220 loader
                    // reads them without a length check (Game.parseLevelActorData), so they are added as 0
                    short[] padded = new short[P + 6];
                    System.arraycopy(r, 0, padded, 0, r.length);
                    r = padded;
                }
                scale(r, 4, LENGTH);
                scale(r, 5, LENGTH);
                return r;
            case 12: // platform {anim, -, -, axis, speed, wait, travel}
                if (p(r, 0) == 27) {
                    if (report != null) {
                        report.skip(src, "makes nothing in the 240x320 build (platform anim 27)");
                    }
                    return null;
                }
                // anims 15 and 21, the crumbling spiked-ball chain-bridge pieces: picture and box from the
                // 240x320 sprite 7/12 (Stages125.OWN_SPRITES), crumbling as that build does (Actor hook)
                scale(r, 4, SPEED_MOVE);
                scale(r, 6, LENGTH);
                return r;
            case 27: // crusher {-, x0, y0, w, h, axis, direction, speed, layer}
                for (int i = 1; i <= 4; i++) {
                    scale(r, i, LENGTH);
                }
                scale(r, 7, SPEED_MOVE);
                return r;
            case 102: // region triggers {w, h, action, layer, ids...}
            case 103:
            case 105: // level region {w, h}
                scale(r, 0, LENGTH);
                scale(r, 1, LENGTH);
                return r;
            case 106: // camera region {w, h, flags, trigger x, y, w, h}
                scale(r, 0, LENGTH);
                scale(r, 1, LENGTH);
                for (int i = 3; i <= 6; i++) {
                    scale(r, i, LENGTH);
                }
                return r;
            case 18:
            case 23:
                // scenery {orientation, anim, layer}: the generic sprite actor, as in the 240x320 build; the
                // sprite (empty in 176x220) is the 240x320 one (Stages125.OWN_SPRITES)
                return r;
            case 5: // Chun-Nan scenery {orientation, anim, layer}: the generic sprite actor in both builds
                if (p(r, 1) >= 140 && p(r, 1) <= 150) {
                    // the 240x320 loader creates nothing for kind 5 anims 140-150 (read in its level loader)
                    if (report != null) {
                        report.skip(src, "makes nothing in the 240x320 build (scenery anims 140-150)");
                    }
                    return null;
                }
                return r;
            case 8: // water surface, splashes, weeds {orientation, anim, layer}: the generic sprite actor in both builds
            case 9: // lanterns, banners {orientation, anim, layer}: the proximity-animated actor (type 41) in both builds
            case 11: // breakable {orientation, anim}: type 65538 in both builds
                return r;
            case 107:
                // the 3D dragon pillar {w, h, -, mirror, layer}: a box the player runs through while the model
                // turns; no 176x220 code: port code (Actor.stages125UpdatePillar, docs/STAGES125.md)
                scale(r, 0, LENGTH);
                scale(r, 1, LENGTH);
                return r;
            case 108:
                if (report != null) {
                    report.skip(src, "toppling 3D column (rome.m3g): no 176x220 code");
                }
                return null;
            default:
                if (report != null) {
                    report.skip(src, "kind not checked against the 176x220 code yet");
                }
                return null;
        }
    }

    private static final int LENGTH = 0, SPEED_LAUNCH = 1, SPEED_MOVE = 2;

    private static int p(short[] r, int i) {
        return P + i < r.length ? r[P + i] : 0;
    }

    private static void set(short[] r, int i, int v) {
        if (P + i < r.length) {
            r[P + i] = (short) v;
        }
    }

    private static void scale(short[] r, int i, int how) {
        if (P + i >= r.length) {
            return;
        }
        int v = r[P + i];
        r[P + i] = (short) (how == LENGTH ? pos(v) : how == SPEED_LAUNCH ? launchSpeed(v) : moveSpeed(v));
    }

    // ---------------------------------------------------------------- level tasks

    /**
     * The level tasks (240x320 entry 8) with their world positions in game pixels: camera moves
     * (op 11 x, y), task sprites (op 21 x, y), their positions (op 30) and per-update moves (op 31
     * params, px per update). Everything else is
     * copied unchanged (same instruction set and sizes as the 176x220 build's Game.stepLevelTask).
     * Layout: one byte, then per task an s16 length and that many bytes of instructions.
     */
    public static byte[] convertTasks(byte[] src) {
        byte[] b = src.clone();
        int at = 1;
        while (at + 2 <= b.length) {
            int len = (short) ((b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8);
            at += 2;
            if (len < 0 || at + len > b.length) {
                break;
            }
            int end = at + len;
            int p = at;
            while (p < end) {
                int op = b[p++];
                int n = operandBytes(op);
                if (n < 0) {
                    continue; // the original reads on from the next byte
                }
                if (p + n > end) {
                    break;
                }
                if (op == 11) {
                    scaleS16(b, p);
                    scaleS16(b, p + 2);
                } else if (op == 21) {
                    scaleS16(b, p + 3);
                    scaleS16(b, p + 5);
                } else if (op == 30 || op == 31) {
                    scaleS16(b, p + 1);
                    scaleS16(b, p + 3);
                }
                p += n;
            }
            at = end;
        }
        return b;
    }

    /**
     * The sprite slots the level tasks create task sprites from (op 21's sprite), as a mask of bits
     * (bit n: pack "/7" entry n): the game loads only the sprites its records need, and a 240x320
     * level's tasks may use one no record does (Chun-Nan act 3's Eggman, 7/20).
     */
    public static long taskSpriteMask(byte[] tasks) {
        long mask = 0;
        if (tasks == null) {
            return 0;
        }
        int at = 1;
        while (at + 2 <= tasks.length) {
            int len = (short) ((tasks[at] & 0xFF) | (tasks[at + 1] & 0xFF) << 8);
            at += 2;
            if (len < 0 || at + len > tasks.length) {
                break;
            }
            int end = at + len;
            int p = at;
            while (p < end) {
                int op = tasks[p++];
                int n = operandBytes(op);
                if (n < 0) {
                    continue;
                }
                if (p + n > end) {
                    break;
                }
                if (op == 21) {
                    int sprite = tasks[p + 2] & 0xFF;
                    if (sprite < 64) {
                        mask |= 1L << sprite;
                    }
                }
                p += n;
            }
            at = end;
        }
        return mask;
    }

    private static void scaleS16(byte[] b, int at) {
        int v = pos((short) ((b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8));
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }

    /** Operand bytes of each task opcode (Game.stepLevelTask); -1 for the others. */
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
