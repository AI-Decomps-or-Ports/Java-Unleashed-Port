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

    /**
     * The objects that actor records become, exactly as {@link StageLoader} maps a level's records
     * (for tools that convert single records, such as the Redux edit mode's object palette).
     */
    static List<StageObject> mapRecords(List<short[]> records) {
        List<StageObject> out = new java.util.ArrayList<StageObject>();
        addRecords(records, out);
        return out;
    }

    static void addRecords(LevelData d, List<StageObject> out) {
        addRecords(d.records, out);
    }

    /**
     * The 240x320 build's breaking windows (kind 31, runtime type 56): touched by a dashing or rolling player
     * they play their break and hide their linked actor (the record's p3 = that actor's id, a kind-18 window
     * pane), which shows again once the window has left the view. Window record -> its pane record, and each
     * pane record -> itself (identity maps). Ids repeat across a stage description's sections, so among the
     * records with the id the nearest kind 18 is taken (the original's panes sit on their window).
     */
    static java.util.Map<short[], short[]> windowLinks(List<short[]> records) {
        java.util.Map<short[], short[]> out = new java.util.IdentityHashMap<short[], short[]>();
        for (short[] w : records) {
            if (w[0] != 31 || p(w, 3, -1) < 0) continue;
            short[] best = null;
            long bestD = Long.MAX_VALUE;
            for (short[] r : records) {
                if (r[0] != 18 || r.length < 4 || r[1] != p(w, 3, -1)) continue;
                long dx = r[2] - w[2], dy = r[3] - w[3], d = dx * dx + dy * dy;
                if (d < bestD) {
                    bestD = d;
                    best = r;
                }
            }
            if (best != null) {
                out.put(w, best);
                out.put(best, best);
            }
        }
        return out;
    }

    /** The current level's window links (240x320 build only; set by addRecords). */
    static java.util.Map<short[], short[]> sWindowLinks = new java.util.IdentityHashMap<short[], short[]>();

    private static void addRecords(List<short[]> records, List<StageObject> out) {
        sWindowLinks = GameVariant.current() == GameVariant.MOBILE ? windowLinks(records)
                : new java.util.IdentityHashMap<short[], short[]>();
        java.util.Map<Integer, OriginalSprite> sprites = new java.util.HashMap<Integer, OriginalSprite>();
        Pack spritePack = null;
        try {
            spritePack = Pack.open("/7");
        } catch (java.io.IOException e) {
            // no boxes then
        }
        for (short[] r : records) {
            int kind = r[0];
            if (kind == LevelData.KIND_PATH_HEADER || kind == LevelData.KIND_PATH_POINT) {
                continue;
            }
            if (kind == LevelData.KIND_LAYER_SWITCH) {
                // a stage description's own layer switch: {kind, id, x, y, 0, w, h, right, left, grounded}
                StageObject o = new StageObject(StageObject.Kind.LAYER_SWITCH, r[2], r[3], -1,
                        new int[] {r[5], r[6], r[7], r[8], r[9], -1, -1});
                o.originalId = r[1];
                out.add(o);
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
                    // enemies: the 176x220 build's have one sprite per kind (animation 0 first); the 240x320
                    // build's kind 4 holds all of them, the record's p1 being the enemy's first animation
                    boolean mobile = GameVariant.current() == GameVariant.MOBILE;
                    o.originalAnim = !sprite ? -1 : kind == 12 ? p(r, 0, -1)
                            : (kind == 4 && !mobile) || kind == 38 && !mobile || kind == 39 ? 0 : p(r, 1, -1);
                    o.originalFlip = sprite && kind != 12 && p(r, 0, 0) != 0;
                    setBox(o, kind, spritePack, sprites);
                    out.add(o);
                }
            }
        }
    }

    /**
     * Whether the original takes this actor's box from its frame's collision rect 0 (moved by the frame's offset)
     * rather than from the frame's drawn bounds: Actor.updateBoundingBox (the 240x320 build's e.java box()) uses
     * the rect for the player, platforms (44), lifts (45), collectibles (65543), breakables (65538), 65539,
     * crushers (53), touch hazards (54), enemies (65542, 67), 55, 60, 49 and anything with FLAG_HURTS_ON_CONTACT
     * (0x80000: kind 36, kind 5 p1 69); every other type (launchers, kinds 9, 31, big rings, scenery, the leaping
     * enemy 65545, ...) uses the drawn bounds.
     */
    static boolean boxFromRect(StageObject o, int kind) {
        switch (kind) {
            case 0: case 19: case 6: case 11: case 12: case 13: case 14: case 27: case 28: case 36: case 39:
                return true;
            case 4:
                return o.originalType != TYPE_LEAPING_ENEMY && o.originalType != 0;
            case 30:
                return o.originalAnim != 25;
            case 5:
                return o.originalAnim == 69;
            default:
                return false;
        }
    }

    /**
     * Fills the touch box from the kind's sprite (pack "/7" entry = kind), if it has one: in the 240x320 build as
     * the original's actor box (boxFromRect: rect 0 plus the frame's offset, or the drawn bounds, frame 0); in the
     * 176x220 build as before (rect 0, else the drawn bounds).
     */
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
            if (GameVariant.current() == GameVariant.MOBILE) {
                if (boxFromRect(o, kind)) {
                    if (s.aframeRectCount(o.originalAnim, 0) > 0) {
                        int[] off = new int[2];
                        s.aframeRect(o.originalAnim, 0, 0, 0, b);
                        s.aframeOffset(o.originalAnim, 0, off);
                        int x0 = b[0] + off[0];
                        o.boxX = flip != 0 ? -x0 - b[2] : x0;
                        o.boxY = b[1] + off[1];
                        o.boxW = b[2];
                        o.boxH = b[3];
                    }
                } else {
                    s.aframeBounds(o.originalAnim, 0, flip, b);
                    if (b[2] > b[0] && b[0] != Integer.MAX_VALUE) {
                        o.boxX = b[0];
                        o.boxY = b[1];
                        o.boxW = b[2] - b[0];
                        o.boxH = b[3] - b[1];
                    }
                }
                return;
            }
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

    /**
     * The 240x320 build's (v1.2.5) loader differs from the 176x220 one's for a few kinds (its
     * Game.instantiateLevelActor; docs/ADVANCE.md "The 240x320 build"): kind 4 is the leaping enemy when
     * p1 = 0 and a patrolling one for its robot variants, kind 38 is scenery, kind 11 is always a
     * breakable, launchers 73-77 (plant creatures on vines) do nothing, and some records make nothing at
     * all (kind 5 p1 140-150, kind 32 p1 50-56, kind 12 with p0 = 27). Returns null for those, the
     * object for the others, or {@code NOT_DIFFERENT} to use the common mapping.
     */
    static final StageObject NOT_DIFFERENT = new StageObject(Kind.OTHER, 0, 0, 0, null);

    static StageObject mapMobile(short[] r, int kind, int x, int y) {
        int v = p(r, 1, 0);
        switch (kind) {
            case 1:
            case 37:
                if (v >= 73 && v <= 77) {
                    // the plant creatures on vines: the launcher type, but its update skips them (no throw) and
                    // never sets their animation, so what (if anything) they show is not known from the code:
                    // kept as an OTHER (not baked, not drawn) until a run of the original settles it
                    return new StageObject(Kind.OTHER, x, y, TYPE_LAUNCHER, new int[] {0, kind, v});
                }
                if (v >= 40 && v <= 47) {
                    // dash panels: this build's launcher update fires them in any state (in the air too, where
                    // it sets the ground state and drops the player onto the ground below): params[3] = 1
                    return new StageObject(Kind.DASH_PANEL, x, y, TYPE_LAUNCHER,
                            new int[] {p(r, 2, 0) * 95 / 100, p(r, 3, 0) * 95 / 100, v, 1});
                }
                return NOT_DIFFERENT;
            case 4: {
                int x0 = x + p(r, 2, 0), y0 = y + p(r, 3, 0);
                int[] box = {x0, y0, x0 + p(r, 4, 0), y0 + p(r, 5, 0)};
                if (v == 0) {
                    // the leaping enemy (the 176x220 build's kind 38): params[0] = 38 names its behaviour
                    return new StageObject(Kind.ENEMY, x, y, TYPE_LEAPING_ENEMY,
                            new int[] {38, v, box[0], box[1], box[2], box[3], p(r, 9, 1)});
                }
                if (v == 5 || v == 13 || v == 19 || v == 33 || v == 62 || v == 80 || v == 105 || v == 119) {
                    // the patrolling robots (variant = the robot's first animation): params[0] = 4
                    return new StageObject(Kind.ENEMY, x, y, TYPE_ENEMY,
                            new int[] {4, v, box[0], box[1], box[2], box[3], p(r, 9, 1)});
                }
                // 116 (the Werehog part of Apotos 1, runtime type 66) and others: kept, not converted
                return new StageObject(Kind.OTHER, x, y, 0, new int[] {0, kind, v});
            }
            case 38:
                return new StageObject(Kind.DECORATION, x, y, TYPE_GENERIC, new int[] {v});
            case 9:
                // contact-animated (runtime type 41, Actor.updateProximityAnimation): animation p1, on touch p1 + 1
                // once, then p1 + 2; a live decoration (drawn by the game, not baked)
                return new StageObject(Kind.DECORATION, x, y, 41, new int[] {v, StageObject.DECORATION_LIVE});
            case 11:
                // breakable (type 65538, flags 0x1EF: solid on every side; breaks when touched rolling, dashing
                // or at 22 px per tick and more): params[3] = 1 marks it (the 176x220 build's kind 11 has three)
                return new StageObject(Kind.OTHER, x, y, TYPE_BREAKABLE, new int[] {0, kind, v, 1});
            case 31: {
                // breaking window (type 56): params {v, LIVE, linked pane's x, y, anim, flip} (x -1: no link)
                short[] l = sWindowLinks.get(r);
                return new StageObject(Kind.DECORATION, x, y, 56, l == null
                        ? new int[] {v, StageObject.DECORATION_LIVE, -1, -1, -1, 0}
                        : new int[] {v, StageObject.DECORATION_LIVE, l[2], l[3], p(l, 1, 0), p(l, 0, 0) != 0 ? 1 : 0});
            }
            case 18:
                if (sWindowLinks.get(r) == r) {
                    // a pane that a window hides while broken: a live decoration (the window draws it)
                    return new StageObject(Kind.DECORATION, x, y, TYPE_GENERIC, new int[] {v, StageObject.DECORATION_LIVE});
                }
                return NOT_DIFFERENT;
            case 107:
            case 109:
                // the 3D pillars (107: ZhuZi.m3g, runtime type 43; 109: the clock tower zhonglou.m3g, type 57): turned by
                // the player running round them inside the region x..x + p0, y..y + p1; p3 = 1 the mirrored model.
                // params {0, kind, w, h, p2, mirrored}
                return new StageObject(Kind.OTHER, x, y, kind == 107 ? 43 : 57,
                        new int[] {0, kind, p(r, 0, 0), p(r, 1, 0), p(r, 2, 0), p(r, 3, 0) == 1 ? 1 : 0});
            case 108:
                // the toppling Roman column (rome.m3g, type 47): a p0 x p1 box standing at (x, y); hit, it falls over to
                // the right (p4 = 1) or the left and lies as ground. params {0, 108, w, h, sinks (p2), sink seconds (p3),
                // falls right (p4), hits (p6)}
                return new StageObject(Kind.OTHER, x, y, 47, new int[] {0, kind, p(r, 0, 0), p(r, 1, 0), p(r, 2, 0),
                        p(r, 3, 0), p(r, 4, 0), p(r, 6, 1)});
            case 39:
                // runtime type 67 (an enemy of Apotos 1's Werehog part): kept, not converted
                return new StageObject(Kind.OTHER, x, y, 0, new int[] {0, kind, v});
            case 5:
                if (v == 69) {
                    // a spike strip (flags 0x801A0: hurts on contact, solid on top and both sides)
                    return new StageObject(Kind.DECORATION, x, y, TYPE_GENERIC, new int[] {v, StageObject.DECORATION_HURTS});
                }
                return v >= 140 && v <= 150 ? null : NOT_DIFFERENT;
            case 36:
                // spike strips (flags 0x801A0, as kind 5 p1 69); the actor loops its animation (p1 1: the spikes rise and
                // sink, the box with them), so drawn by the game, not baked
                return new StageObject(Kind.DECORATION, x, y, TYPE_GENERIC, new int[] {v, StageObject.DECORATION_HURTS_LIVE});
            case 32:
                return v >= 50 && v <= 56 ? null : NOT_DIFFERENT;
            case 12:
                return p(r, 0, 0) == 27 ? null : NOT_DIFFERENT;
            default:
                return NOT_DIFFERENT;
        }
    }

    private static StageObject map(short[] r, int kind, int x, int y) {
        if (GameVariant.current() == GameVariant.MOBILE) {
            StageObject o = mapMobile(r, kind, x, y);
            if (o != NOT_DIFFERENT) {
                return o;
            }
        }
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
            case 9:
                // contact-animated object (runtime type 41, Actor.updateProximityAnimation); the 240x320
                // build's Chun-Nan stages use it (176x220: no day stage does)
                return new StageObject(Kind.DECORATION, x, y, 41, new int[] {v});
            case 31:
                // static sprite (runtime type 56, no update of its own); the 240x320 build's Spagonia
                return new StageObject(Kind.DECORATION, x, y, 56, new int[] {v});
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
                // the loader snaps a region's corners to the nearest tile corner (Game.instantiateLevelActor:
                // (x + 8) / 16 * 16 in the 176x220 build, (x + 10) / 20 * 20 in the 240x320 one); applied to the
                // 240x320 build only, so the 176x220 stages (and the main port's Advance runner) stay as they were
                int t = GameVariant.current() == GameVariant.MOBILE ? GameVariant.MOBILE.tile : 1;
                int x0 = (x + t / 2) / t * t, y0 = (y + t / 2) / t * t;
                int x1 = (x + p(r, 0, 0) + t / 2) / t * t, y1 = (y + p(r, 1, 0) + t / 2) / t * t;
                int w = x1 - x0, h = y1 - y0;
                return new StageObject(Kind.OTHER, x0 + w / 2, y0 + h, -1, new int[] {StageObject.BEHAVIOR_WATER, w, h});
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
