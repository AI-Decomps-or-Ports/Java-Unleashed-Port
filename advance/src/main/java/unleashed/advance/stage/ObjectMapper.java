package unleashed.advance.stage;

import java.util.List;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Maps the original level records (pack entry 8) to StageObjects. The record layout is
 * {kind, id, x, y, activation, p0, p1, ...}; the table of kinds is in docs/ADVANCE.md.
 */
final class ObjectMapper {
    /** Actor.type of each runtime type the loader creates (Game.instantiateLevelActor). */
    static final int TYPE_GENERIC = Integer.MIN_VALUE;
    static final int TYPE_PLAYER = 196608;
    static final int TYPE_LAUNCHER = 65537;
    static final int TYPE_BREAKABLE = 65538;
    static final int TYPE_ENEMY = 65542;
    static final int TYPE_COLLECTIBLE = 65543;
    static final int TYPE_LEAPING_ENEMY = 65545;
    static final int TYPE_ENEMY_ALT = 65548;

    private ObjectMapper() {}

    static void addRecords(LevelData d, List<StageObject> out) {
        java.util.Map<Integer, OriginalSprite> sprites = new java.util.HashMap<Integer, OriginalSprite>();
        Pack spritePack = null;
        try {
            spritePack = Pack.open("/7");
        } catch (java.io.IOException e) {
            // no boxes then
        }
        for (short[] r : d.records) {
            int kind = r[0];
            if (kind == LevelData.KIND_PATH_HEADER || kind == LevelData.KIND_PATH_POINT) {
                continue;
            }
            int x = r[2], y = r[3];
            int copies = 0, stepX = 0, stepY = 0;
            if (kind == 6 && r.length > 10 && r[8] > 0) {
                copies = r[8];
                stepX = r[9];
                stepY = r[10];
            }
            for (int c = 0; c <= copies; c++) {
                StageObject o = map(r, kind, x + c * stepX, y + c * stepY);
                if (o != null) {
                    o.originalKind = kind;
                    o.originalId = r[1];
                    boolean sprite = kind > 0 && kind < 42;
                    o.originalAnim = !sprite ? -1 : kind == 12 ? p(r, 0, -1) : kind == 4 || kind == 38 || kind == 39 ? 0 : p(r, 1, -1);
                    o.originalFlip = sprite && kind != 12 && p(r, 0, 0) != 0;
                    setBox(o, kind, spritePack, sprites);
                    out.add(o);
                }
            }
        }
    }

    private static Pack spritePack;
    private static final java.util.Map<Integer, OriginalSprite> BOX_SPRITES = new java.util.HashMap<Integer, OriginalSprite>();

    /** {@link #setBox} for one object (StageBuilder.measureBox), with a shared sprite cache. */
    static synchronized void measureBox(StageObject o) {
        if (spritePack == null) {
            try {
                spritePack = Pack.open("/7");
            } catch (java.io.IOException e) {
                return;
            }
        }
        o.boxX = o.boxY = o.boxW = o.boxH = 0;
        setBox(o, o.originalKind, spritePack, BOX_SPRITES);
    }

    /** Fills the touch box from the kind's sprite (pack "/7" entry = kind), if it has one. */
    private static void setBox(StageObject o, int kind, Pack pack, java.util.Map<Integer, OriginalSprite> cache) {
        if (pack == null || kind < 0 || kind >= pack.size() || kind >= 42 || o.originalAnim < 0) {
            return;
        }
        try {
            OriginalSprite s = cache.get(kind);
            if (s == null) {
                byte[] data = pack.entry(kind);
                if (data.length == 0) {
                    return;
                }
                s = OriginalSprite.load(data, 0);
                cache.put(kind, s);
            }
            if (o.originalAnim >= s.animCount()) {
                return;
            }
            int flip = o.originalFlip ? 1 : 0;
            int[] b = new int[4];
            if (s.aframeRectCount(o.originalAnim, 0) > 0) {
                s.aframeRect(o.originalAnim, 0, 0, flip, b);
                o.boxX = b[0];
                o.boxY = b[1];
                o.boxW = b[2];
                o.boxH = b[3];
            } else {
                s.aframeBounds(o.originalAnim, 0, flip, b);
                if (b[2] >= b[0] && b[0] != Integer.MAX_VALUE) {
                    o.boxX = b[0];
                    o.boxY = b[1];
                    o.boxW = b[2] - b[0] + 1;
                    o.boxH = b[3] - b[1] + 1;
                }
            }
        } catch (RuntimeException e) {
            // a sprite we cannot measure: no box
        }
    }

    /** Authored parameter p[i] of a record, or {@code otherwise}. */
    static int p(short[] r, int i, int otherwise) {
        return 5 + i < r.length ? r[5 + i] : otherwise;
    }

    private static StageObject map(short[] r, int kind, int x, int y) {
        int v = p(r, 1, 0);
        switch (kind) {
            case 0:
            case 19:
                return new StageObject(Kind.PLAYER_START, x, y, TYPE_PLAYER, new int[] {p(r, 0, 0) != 0 ? 1 : 0});
            case 1:
            case 37: {
                int vx = p(r, 2, 0) * 95 / 100, vy = p(r, 3, 0) * 95 / 100;
                if (v >= 32 && v <= 39) {
                    return new StageObject(Kind.BOOST_RING, x, y, TYPE_LAUNCHER, new int[] {vx, vy, v, p(r, 5, 0), p(r, 6, 0)});
                }
                if (v >= 40 && v <= 47) {
                    return new StageObject(Kind.DASH_PANEL, x, y, TYPE_LAUNCHER, new int[] {vx, vy, v});
                }
                int grounded = v == 16 || v == 20 ? 1 : 0;
                return new StageObject(Kind.SPRING, x, y, TYPE_LAUNCHER,
                        new int[] {vx, vy, v, grounded, p(r, 5, 0), p(r, 6, 0)});
            }
            case 4:
            case 38:
            case 39: {
                int type = kind == 4 ? TYPE_ENEMY : kind == 38 ? TYPE_LEAPING_ENEMY : TYPE_ENEMY_ALT;
                int x0 = x + p(r, 2, 0), y0 = y + p(r, 3, 0);
                return new StageObject(Kind.ENEMY, x, y, type,
                        new int[] {kind, v, x0, y0, x0 + p(r, 4, 0), y0 + p(r, 5, 0), p(r, 9, 1)});
            }
            case 6:
                switch (v) {
                    case 8:
                        return new StageObject(Kind.RING, x, y, TYPE_COLLECTIBLE, null);
                    case 0:
                        return item(x, y, StageObject.REWARD_RING_BUNDLE);
                    case 3:
                        return item(x, y, StageObject.REWARD_BOOST);
                    case 6:
                        return item(x, y, StageObject.REWARD_SHIELD);
                    case 10:
                        return item(x, y, StageObject.REWARD_INVINCIBLE);
                    case 13:
                        return item(x, y, StageObject.REWARD_EXTRA_LIFE);
                    default:
                        return new StageObject(Kind.DECORATION, x, y, TYPE_COLLECTIBLE, new int[] {v});
                }
            case 7:
                if (v == 3) {
                    return new StageObject(Kind.OTHER, x, y, 52, new int[] {StageObject.BEHAVIOR_RING_REWARD});
                }
                return new StageObject(Kind.DECORATION, x, y, TYPE_GENERIC, new int[] {v});
            case 5:
            case 8:
            case 15:
            case 16:
            case 18:
            case 22:
            case 23:
            case 24:
            case 32:
            case 33:
            case 36:
                return new StageObject(Kind.DECORATION, x, y, TYPE_GENERIC, new int[] {v});
            case 41:
                return new StageObject(Kind.DECORATION, x, y, 41, new int[] {v});
            case 10:
                return new StageObject(Kind.OTHER, x, y, 42,
                        new int[] {StageObject.BEHAVIOR_SWING, p(r, 3, 0), p(r, 4, 0), p(r, 5, 0)});
            case 12:
                return new StageObject(Kind.PLATFORM, x, y, 44,
                        new int[] {StageObject.PLATFORM_MOVING, p(r, 3, 0), p(r, 4, 0), p(r, 5, 0), p(r, 6, 0), p(r, 0, 0)});
            case 13:
                return new StageObject(Kind.PLATFORM, x, y, 45,
                        new int[] {StageObject.PLATFORM_LIFT, p(r, 1, 0), p(r, 0, 0)});
            case 26:
                return new StageObject(Kind.CHECKPOINT, x, y, 51, null);
            case 27: {
                int x0 = x + p(r, 1, 0), y0 = y + p(r, 2, 0);
                return new StageObject(Kind.PLATFORM, x, y, 53,
                        new int[] {StageObject.PLATFORM_CRUSHER, x0, y0, x0 + p(r, 3, 0), y0 + p(r, 4, 0), p(r, 5, 0), p(r, 6, 0), p(r, 7, 0)});
            }
            case 28:
                return new StageObject(Kind.HAZARD, x, y, 54, new int[] {StageObject.HAZARD_TOUCH, v});
            case 102:
            case 103:
            case 104: {
                int w = p(r, 0, 0), h = p(r, 1, 0);
                if (kind == 102 && p(r, 2, -1) == 3) {
                    return new StageObject(Kind.GOAL, x + w / 2, y + h, 37, new int[] {x, y, x + w, y + h});
                }
                int action = kind == 104 ? p(r, 0, 0) : p(r, 2, 0);
                int type = kind == 102 ? 37 : kind == 103 ? 38 : 39;
                if (kind == 104) {
                    return new StageObject(Kind.OTHER, x, y, type, new int[] {StageObject.BEHAVIOR_TRIGGER, kind, action, 0, 0});
                }
                // task triggers (103) start level task p6 (the first of p6..p8 that is set) with action 0
                return new StageObject(Kind.OTHER, x + w / 2, y + h, type, new int[] {StageObject.BEHAVIOR_TRIGGER, kind, action, w, h, kind == 103 ? p(r, 6, -1) : -1});
            }
            case 105: {
                int w = p(r, 0, 0), h = p(r, 1, 0);
                return new StageObject(Kind.OTHER, x + w / 2, y + h, -1, new int[] {StageObject.BEHAVIOR_WATER, w, h});
            }
            case 106: {
                int w = p(r, 0, 0), h = p(r, 1, 0);
                return new StageObject(Kind.OTHER, x + w / 2, y + h, 40, new int[] {StageObject.BEHAVIOR_CAMERA_REGION, w, h, p(r, 2, 0)});
            }
            default:
                // Night and boss kinds (11, 14, 17, 20, 21, 30, 34, ...) and unknown ones: kept so nothing is lost.
                return new StageObject(Kind.OTHER, x, y, 0, new int[] {0, kind, v});
        }
    }

    private static StageObject item(int x, int y, int reward) {
        return new StageObject(Kind.ITEM_BOX, x, y, TYPE_COLLECTIBLE, new int[] {reward});
    }
}
