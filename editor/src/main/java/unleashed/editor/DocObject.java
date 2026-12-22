package unleashed.editor;

import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.StageObject.Kind;

/**
 * A placed object: one original actor record {@code {kind, id, x, y, activation, params...}}, as
 * the stage description format stores it (docs/STAGE-FORMAT.md, "Objects"), with positions
 * relative to its section. Extra layer switches are kept as the format's pseudo record kind
 * {@link #SWITCH} with params {w, h, right, left, grounded}. The helpers here read a record the
 * way the Advance loader maps it (docs/ADVANCE.md, "Objects"): what kind of object it is, the
 * sprite and animation it is drawn with, its region.
 */
public final class DocObject {
    /** A layer switch (the format's "layerSwitches"): (x, y) bottom centre, params {w, h, right, left, grounded}. */
    public static final int SWITCH = LevelData.KIND_LAYER_SWITCH;

    public int kind, id, x, y, activation;
    public int[] params;

    public DocObject(int kind, int x, int y, int[] params) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.params = params == null ? new int[0] : params;
    }

    public DocObject copy() {
        DocObject o = new DocObject(kind, x, y, params.clone());
        o.id = id;
        o.activation = activation;
        return o;
    }

    public int param(int i, int otherwise) {
        return i >= 0 && i < params.length ? params[i] : otherwise;
    }

    public boolean sameAs(DocObject o) {
        return o != null && kind == o.kind && id == o.id && x == o.x && y == o.y && activation == o.activation
                && java.util.Arrays.equals(params, o.params);
    }

    public boolean isStart() {
        return kind == 0 || kind == 19;
    }

    public boolean isGoal() {
        return kind == 102 && param(2, -1) == 3;
    }

    /** What the Advance loader makes of the record. */
    public Kind type() {
        int v = param(1, 0);
        switch (kind) {
            case SWITCH: return Kind.LAYER_SWITCH;
            case 0: case 19: return Kind.PLAYER_START;
            case 1: case 37: return v >= 32 && v <= 39 ? Kind.BOOST_RING : v >= 40 && v <= 47 ? Kind.DASH_PANEL : Kind.SPRING;
            case 4: case 38: case 39: return Kind.ENEMY;
            case 6: return v == 8 ? Kind.RING : v == 0 || v == 3 || v == 6 || v == 10 || v == 13 ? Kind.ITEM_BOX : Kind.DECORATION;
            case 7: return v == 3 ? Kind.OTHER : Kind.DECORATION;
            // 9 (touch-animated) and 31 (static sprite) only in the 240x320 build's stages
            case 5: case 8: case 9: case 15: case 16: case 18: case 22: case 23: case 24: case 31: case 32: case 33: case 36: case 41: return Kind.DECORATION;
            case 12: case 13: case 27: return Kind.PLATFORM;
            case 26: return Kind.CHECKPOINT;
            case 28: return Kind.HAZARD;
            case 102: return isGoal() ? Kind.GOAL : Kind.OTHER;
            default: return Kind.OTHER;
        }
    }

    /** Sprite pack "/7" entry it is drawn with (Sonic, 0, for the start), or -1. */
    public int sprite() {
        if (isStart()) return 0;
        return kind > 0 && kind < 42 ? kind : -1;
    }

    /** Animation of the sprite (the loader's originalAnim rules; the runner's for enemies and swings). */
    public int anim() {
        switch (kind) {
            case 0: case 19: case 4: case 38: case 39: case 10: return 0;
            case 12: return param(0, 0);
            case 7: return param(1, 0) == 3 ? 3 : param(1, 0);
            default: return param(1, 0);
        }
    }

    /** Drawn mirrored (record p0 != 0; for the start: facing left). */
    public boolean flipped() {
        if (kind == 12 || kind == SWITCH || kind >= 100) return false;
        return param(0, 0) != 0;
    }

    /** Whether the record has a mirror / facing flag in p0. */
    public boolean canFlip() {
        return kind != 12 && kind != 13 && kind != SWITCH && kind < 100 && kind >= 0;
    }

    /** Extra copies (rings in a row: kind 6, p3 copies, p4 / p5 step), or 0. */
    public int copies() {
        return kind == 6 && param(3, 0) > 0 ? param(3, 0) : 0;
    }

    /** A region's rectangle {left, top, right, bottom} (section-relative), or null if it is not a region. */
    public int[] region() {
        switch (kind) {
            case 102: case 103: case 105: case 106:
                return new int[] {x, y, x + param(0, 0), y + param(1, 0)};
            case SWITCH: {
                int w = param(0, 16), h = param(1, 80);
                return new int[] {x - w / 2, y - h, x + w / 2, y};
            }
            default: return null;
        }
    }

    /** The record (positions moved by (dx, dy)) with a new id. */
    short[] toRecord(int newId, int dx, int dy) {
        short[] r = new short[5 + params.length];
        r[0] = (short) kind;
        r[1] = (short) newId;
        r[2] = (short) (x + dx);
        r[3] = (short) (y + dy);
        r[4] = (short) activation;
        for (int i = 0; i < params.length; i++) r[5 + i] = (short) params[i];
        return r;
    }

    static DocObject fromRecord(short[] r) {
        int[] p = new int[Math.max(0, r.length - 5)];
        for (int i = 0; i < p.length; i++) p[i] = r[5 + i];
        DocObject o = new DocObject(r[0], r.length > 2 ? r[2] : 0, r.length > 3 ? r[3] : 0, p);
        o.id = r.length > 1 ? r[1] : 0;
        o.activation = r.length > 4 ? r[4] & 0xFFFF : 0;
        return o;
    }

    @Override
    public String toString() {
        return "kind " + kind + "@" + x + "," + y;
    }
}
