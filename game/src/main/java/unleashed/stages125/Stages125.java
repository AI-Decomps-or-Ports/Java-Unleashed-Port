package unleashed.stages125;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;
import unleashed.hdart.Resample;
import unleashed.hdart.SpriteView;

/**
 * PORT (stages125, docs/STAGES125.md): the 240x320 build's stages that the 176x220 game doesn't
 * have, played from the player's own 240x320 jar. First stage: Mazuri act 1 as level 8.
 *
 * <p>Off unless {@code unleashed.port.Extras.stages125} is on AND MOBILE JAVA art is on with the
 * player's 240x320 jar installed ({@link #available}); then, and only while such a stage is played
 * ({@link #current}), the game's hooks change anything. With it off every hook returns the game's
 * own value, so the game is the original.
 *
 * <p>How: level 8 has no pack in the 176x220 jar. While it is played, the game's pack reader
 * (GameLib.openPack / readPackEntry) gets "virtual" packs from here: the level pack "/20" converted
 * from the 240x320 jar's pack 20 ({@link LevelConvert}), and the tileset pack "/10" as the 240x320
 * Mazuri tileset (pack 10 of that jar). Its music is the 240x320 build's Mazuri day theme (sound
 * pack 3 entry 7, in place of the slot the stage's tileset value 2 selects). The ground is drawn
 * from the 240x320 tileset at its own pixels ({@link #drawGround}); the painted background by
 * MapObjects as for the other stages. The game's save keeps the real level ({@link #savedLevel}); the
 * extra levels' best ranks have their own record store ({@link #saveRank}).
 */
public final class Stages125 {
    private Stages125() {}

    /** The flower swings' angle step and the swing animation's frame count in the 240x320 build (its Sonic's anim 81). */
    public static final int SWING_STEP = 1661, SWING_FRAMES = 17;

    /** Mazuri act 1: the game's level index while it is played. */
    public static final int MAZURI_1 = 8;
    /** The 240x320 level pack of each extra level (index = level - 8). */
    private static final int[] HD_LEVEL_PACK = {20};
    /** The 240x320 tileset pack of each extra level: Mazuri (8 + 2). */
    private static final int[] HD_TILESET_PACK = {10};
    /** The 240x320 sound pack entry of each extra level's music: the Mazuri day theme (its build's music selection: tileset 2 -> 7). */
    private static final int[] HD_MUSIC = {7};
    /**
     * The game's stageTypeFlags value of each extra level: tileset 2 (pack "/10", which is served
     * from the 240x320 jar while the level is played; the music slot it selects too), day, no boss.
     */
    private static final int[] STAGE_FLAGS = {2};
    /** The game's sound slot the level's music is loaded into (Game.MUSIC_TILESET2: tileset value 2). */
    private static final int MUSIC_SLOT = 5;

    /** Desktop testing: print the player each update of a 240x320 stage (-Dunleashed.stages125.trace). */
    public static final boolean TRACE = Boolean.getBoolean("unleashed.stages125.trace");

    /** Game.onFrame, only with {@link #TRACE}: one line per update (level ms, position in game px, speeds, state, anim). */
    public static void trace(long levelMs, int xFixed, int yFixed, int velX, int velY, int state, int anim) {
        System.out.println("s125trace t=" + levelMs + " x=" + (xFixed >> 8) + " y=" + (yFixed >> 8) + " vx=" + velX + " vy=" + velY + " st=" + state + " anim=" + anim
                + " c=" + unleashed.port.Clock.millis() + " xf=" + xFixed + " yf=" + yFixed);
    }

    /** Desktop testing: also print these actor types near the player (-Dunleashed.stages125.traceTypes=65542,44). */
    public static final int[] TRACE_TYPES = parseTypes(System.getProperty("unleashed.stages125.traceTypes"));

    private static int[] parseTypes(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        String[] p = s.split(",");
        int[] t = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            t[i] = Integer.parseInt(p[i].trim());
        }
        return t;
    }

    public static boolean tracesType(int type) {
        for (int t : TRACE_TYPES) {
            if (t == type) {
                return true;
            }
        }
        return false;
    }

    /** Game.onFrame, only with TRACE_TYPES: one line per traced actor (identity, type, 8.8 position, state, anim, frame, flags, params). */
    public static void traceActor(int id, int type, int x, int y, int state, int anim, int frame, int flags, int[] params) {
        StringBuilder b = new StringBuilder("s125actor c=").append(unleashed.port.Clock.millis()).append(" id=").append(id).append(" type=").append(type)
                .append(" xf=").append(x).append(" yf=").append(y).append(" st=").append(state).append(" anim=").append(anim).append(" fr=").append(frame)
                .append(" fl=").append(flags).append(" p=");
        if (params != null) {
            for (int i = 0; i < Math.min(16, params.length); i++) {
                b.append(i == 0 ? "" : ",").append(params[i]);
            }
        }
        System.out.println(b);
    }

    private static volatile int startRequest = -1;
    private static int current = -1;
    private static int realLevel = -1;
    private static byte[][] levelEntries;
    private static LevelConvert.Report report;

    // ---------------------------------------------------------------- availability and entry

    /** True when the 240x320 stages can be played: the option on, MOBILE JAVA art on and the 240x320 jar installed. */
    public static boolean available() {
        return unleashed.port.Extras.stages125 && HdArt.active();
    }

    /** True for a level index that is one of these stages. */
    public static boolean isExtraLevel(int level) {
        return level >= MAZURI_1 && level < MAZURI_1 + HD_LEVEL_PACK.length;
    }

    /** The extra level being played, or -1. */
    public static int current() {
        return current;
    }

    /** True while {@code level} is the extra level being played. */
    public static boolean playing(int level) {
        return current >= 0 && level == current;
    }

    /** True while a 240x320 stage is played: the player's movement is scaled to game pixels (Actor.moveWithCollisionChecks). */
    public static boolean scalesPlayer() {
        return current >= 0;
    }

    /** A distance in the 240x320 build's pixels (8.8) in game pixels: x 4/5. */
    public static int toGame(int v) {
        return v * 4 / 5;
    }

    /** Back: x 5/4. */
    public static int fromGame(int v) {
        return v * 5 / 4;
    }

    /** Asks the game to start extra level {@code level} from the main menu (desktop runner; debug entry). */
    public static void requestStart(int level) {
        startRequest = level;
    }

    /**
     * Game.runMainMenuPhase: the requested level if it can start now (and the request is taken),
     * else -1. A request that can't be honoured (option off, no jar) is dropped with a message.
     */
    public static int takeStartRequest() {
        int level = startRequest;
        if (level < 0) {
            return -1;
        }
        startRequest = -1;
        if (!isExtraLevel(level) || !available()) {
            System.out.println("stages125: level " + level + " not available (needs the stages125 extra, MOBILE JAVA art and the 240x320 jar)");
            return -1;
        }
        return level;
    }

    /**
     * Starts playing extra level {@code level}: converts its data from the 240x320 jar. Returns
     * false (nothing changed) if that fails. {@code levelIndex} is the game's level to keep in the
     * save and to go back to.
     */
    public static boolean begin(int level, int levelIndex) {
        if (!isExtraLevel(level) || !available()) {
            return false;
        }
        try {
            levelEntries = convertLevel(HdArt.packs(), HD_LEVEL_PACK[level - MAZURI_1], report = new LevelConvert.Report());
        } catch (IOException e) {
            System.out.println("stages125: level " + level + ": " + e);
            levelEntries = null;
            return false;
        } catch (RuntimeException e) {
            e.printStackTrace();
            levelEntries = null;
            return false;
        }
        System.out.println("stages125: level " + level + " from 240x320 pack " + HD_LEVEL_PACK[level - MAZURI_1] + ": "
                + report.kept + " records kept (" + report.changed.size() + " changed), " + report.skipped.size() + " left out");
        if (Boolean.getBoolean("unleashed.stages125.log")) {
            for (String line : report.changed) {
                System.out.println("stages125: changed " + line);
            }
            for (String line : report.skipped) {
                System.out.println("stages125: left out " + line);
            }
        }
        realLevel = levelIndex;
        current = level;
        groundCache.clear();
        return true;
    }

    /** What the last conversion left out (for tools and tests), or null. */
    public static LevelConvert.Report lastReport() {
        return report;
    }

    /** The extra level is left (main menu): returns the game's real level index, or {@code levelIndex} if none was played. */
    public static int end(int levelIndex) {
        if (current < 0) {
            return levelIndex;
        }
        current = -1;
        levelEntries = null;
        groundCache.clear();
        synchronized (Stages125.class) {
            served.clear();
            ownBindings.clear();
        }
        return realLevel;
    }

    // ---------------------------------------------------------------- menus, story and records

    /**
     * Each extra level's title, a text of the 176x220 jar's own text pack: 149 "LV 9 - Mazuri" (the
     * 176x220 jar still has the 240x320 build's titles 149 and 150, unused by its code).
     */
    private static final int[] TITLE_TEXT = {149};
    /** Each extra level's story, a text of the 240x320 jar's text pack "EN" (181: Mazuri act 1's story). */
    private static final int[] STORY_TEXT = {181};
    /** Where the stage comes in story mode: after this level's results (Spagonia act 2)... */
    public static final int STORY_AFTER = 6;
    /** ...and before this one (the final boss), which is also the level the save keeps meanwhile. */
    public static final int STORY_BEFORE = 7;

    /** Game.runStageIntroPhase: the extra level's title text id. */
    public static int titleTextId(int level) {
        return TITLE_TEXT[level - MAZURI_1];
    }

    /**
     * Game.runStageIntroPhase: the extra level's story from the 240x320 jar's text pack, or
     * {@code fallback} if it can't be read.
     */
    public static String storyText(int level, String fallback) {
        try {
            byte[] b = HdArt.packs().entry("EN", 0);
            String s = text(b, STORY_TEXT[level - MAZURI_1]);
            return s != null && s.length() > 0 ? s : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Text {@code id} of a text pack (GameLib.readTextPack's format), or null. */
    static String text(byte[] b, int id) throws java.io.UnsupportedEncodingException {
        int n = readInt(b, 0);
        if (id < 0 || id >= n || 4 * (n + 1) > b.length) {
            return null;
        }
        int start = id == 0 ? 0 : readInt(b, 4 * id);
        int end = readInt(b, 4 * (id + 1));
        int base = 4 * (n + 1);
        if (start < 0 || end < start || base + end > b.length) {
            return null;
        }
        return new String(b, base + start, end - start, "UTF-8");
    }

    private static int readInt(byte[] b, int p) {
        return (b[p] & 255) | (b[p + 1] & 255) << 8 | (b[p + 2] & 255) << 16 | (b[p + 3] & 255) << 24;
    }

    /**
     * The extra levels' best ranks live in their own record store, never in the game's "sn" record
     * (its 203 bytes and its 8 ranks stay as they are), so a save made with the option on is the
     * same save with it off. Record 1: a version byte (1), then each extra level's rank (one byte).
     */
    static final String RECORDS = "x125";

    /** Game.loadProgressRecord: the best rank of extra level {@code level} (0: none). */
    public static int loadRank(int level) {
        byte[] r = readRecords();
        int i = 1 + level - MAZURI_1;
        return r != null && r.length > i && r[0] == 1 ? r[i] & 255 : 0;
    }

    /**
     * Game.saveProgressRecord: keeps the best rank of extra level {@code level}. Writes only when it
     * changed; 0 (a reset) deletes the store, so nothing is created before a rank was won.
     */
    public static void saveRank(int level, int rank) {
        if (loadRank(level) == rank) {
            return;
        }
        try {
            if (rank == 0) {
                javax.microedition.rms.RecordStore.deleteRecordStore(RECORDS);
                return;
            }
            byte[] r = new byte[1 + HD_LEVEL_PACK.length];
            byte[] old = readRecords();
            if (old != null && old.length == r.length && old[0] == 1) {
                System.arraycopy(old, 0, r, 0, r.length);
            }
            r[0] = 1;
            r[1 + level - MAZURI_1] = (byte) rank;
            javax.microedition.rms.RecordStore store = javax.microedition.rms.RecordStore.openRecordStore(RECORDS, true);
            try {
                if (store.getNumRecords() > 0) {
                    store.setRecord(1, r, 0, r.length);
                } else {
                    store.addRecord(r, 0, r.length);
                }
            } finally {
                store.closeRecordStore();
            }
        } catch (Exception e) {
            System.out.println("stages125: records: " + e);
        }
    }

    private static byte[] readRecords() {
        try {
            javax.microedition.rms.RecordStore store = javax.microedition.rms.RecordStore.openRecordStore(RECORDS, false);
            try {
                return store.getNumRecords() > 0 ? store.getRecord(1) : null;
            } finally {
                store.closeRecordStore();
            }
        } catch (Exception e) {
            return null; // no store yet
        }
    }

    /** The level index the save gets: the real one while an extra level is played. */
    public static int savedLevel(int levelIndex) {
        return playing(levelIndex) ? realLevel : levelIndex;
    }

    /** The game's stageTypeFlags with the extra levels' entries added (a copy), or {@code flags} itself when it has them. */
    public static int[] stageTypeFlags(int[] flags) {
        int need = MAZURI_1 + STAGE_FLAGS.length;
        if (flags.length >= need) {
            return flags;
        }
        int[] out = new int[need];
        System.arraycopy(flags, 0, out, 0, flags.length);
        for (int i = flags.length; i < need; i++) {
            out[i] = i >= MAZURI_1 ? STAGE_FLAGS[i - MAZURI_1] : 0;
        }
        return out;
    }

    /**
     * Game.parseLevelActorData: room for the level's records. {@code original} (360) unless an extra
     * level is played, whose records (with the ring rows' copies) may need more.
     */
    public static int recordCapacity(byte[] data, int original) {
        if (current < 0 || data == null) {
            return original;
        }
        int n = 0;
        for (short[] r : LevelConvert.parseRecords(data)) {
            n++;
            if (r.length > 8 && r[0] == 6 && r[8] > 0) {
                n += r[8]; // a ring row's copies (Game.parseLevelActorData)
            }
        }
        return Math.max(original, n + 16);
    }

    // ---------------------------------------------------------------- packs

    /** GameLib.openPack: true if pack {@code name} is served from here (only while an extra level is played). */
    public static boolean servesPack(String name) {
        if (current < 0 || name == null) {
            return false;
        }
        return name.equals("/" + (12 + current)) || name.equals("/" + HD_TILESET_PACK[current - MAZURI_1]);
    }

    /** GameLib.readPackEntry of a pack {@link #servesPack} serves. */
    public static byte[] packEntry(String name, int entry) {
        try {
            if (name.equals("/" + (12 + current))) {
                return entry >= 0 && entry < levelEntries.length ? levelEntries[entry] : new byte[0];
            }
            return HdArt.packs().entry(String.valueOf(HD_TILESET_PACK[current - MAZURI_1]), entry);
        } catch (IOException e) {
            throw new IllegalStateException("stages125: " + name + " entry " + entry, e);
        }
    }

    /**
     * Sprite slots (pack "/7" entries) for which the game uses the 240x320 sprite itself while a 240x320
     * stage is played: the 176x220 sprite lacks what the stage needs (empty slots 18 and 23: scenery;
     * 7/1 anim 54: the jet pillar launcher; 7/12 anims 15-17, 26: the spiked-ball chain bridge; 7/28: the
     * flame jets' timing and boxes; 7/4: the 240x320 enemy sheet, every robot and the bird; 7/0 Sonic and
     * 7/6 the rings and items: their boxes and frame times, docs/STAGES125.md "Checked against the 240x320
     * jar"). The game's actor code for these kinds is the same in both builds;
     * the sprite is scaled to game pixels and drawn at its own pixels (Sprite.hdUseAsGameSprite).
     */
    static final int[] OWN_SPRITES = {0, 1, 4, 6, 12, 18, 23, 28};
    /** The 240x320 payloads handed out for OWN_SPRITES while the stage is played -> their slot. */
    private static final Map<byte[], Integer> served = new java.util.IdentityHashMap<byte[], Integer>();
    private static final Map<Integer, unleashed.hdart.Binding> ownBindings = new HashMap<Integer, unleashed.hdart.Binding>();

    static boolean ownSprite(int slot) {
        for (int s : OWN_SPRITES) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    /**
     * Sprite.load: the binding that draws a 240x320 sprite handed out by {@link #replaceEntry} for one of
     * {@link #OWN_SPRITES} (the same sprite: every animation by number), or null for any other payload.
     */
    public static synchronized unleashed.hdart.Binding gameSpriteBinding(byte[] data) {
        Integer slot = data == null || current < 0 ? null : served.get(data);
        if (slot == null) {
            return null;
        }
        unleashed.hdart.Binding b = ownBindings.get(slot);
        if (b == null) {
            b = unleashed.hdart.Binding.to("7", slot.intValue()).noAutoOwnTime().note("stages125: the game's own 240x320 sprite");
            ownBindings.put(slot, b);
        }
        return b;
    }

    /** GameLib.readPackEntry of a real pack: the extra level's music in place of its tileset's (sound pack "/3"). */
    public static byte[] replaceEntry(String pack, int entry, byte[] data) {
        if (current >= 0 && "/7".equals(pack) && ownSprite(entry)) {
            try {
                byte[] own = HdArt.packs().entry("7", entry).clone();
                synchronized (Stages125.class) {
                    served.put(own, Integer.valueOf(entry));
                }
                return own;
            } catch (IOException e) {
                return data;
            }
        }
        if (current < 0 || entry != MUSIC_SLOT || !"/3".equals(pack)) {
            return data;
        }
        try {
            byte[] music = HdArt.packs().entry("3", HD_MUSIC[current - MAZURI_1]);
            return music.length > 0 ? music : data;
        } catch (IOException e) {
            return data;
        }
    }

    /** The 176x220 layout (10 entries) of 240x320 level pack {@code pack}. */
    static byte[][] convertLevel(HdPacks hd, int pack, LevelConvert.Report report) throws IOException {
        if (hd == null) {
            throw new IOException("no 240x320 jar");
        }
        String p = String.valueOf(pack);
        if (hd.size(p) < 9) {
            throw new IOException("pack " + p + " has " + hd.size(p) + " entries, not a 240x320 level");
        }
        byte[][] out = new byte[10][];
        for (int i = 0; i < 6; i++) {
            out[i] = hd.entry(p, i);
        }
        byte[] header = out[3];
        if (header.length < 4) {
            throw new IOException("pack " + p + ": no layer header");
        }
        int cols = (header[0] & 0xFF) | (header[1] & 0xFF) << 8, rows = (header[2] & 0xFF) | (header[3] & 0xFF) << 8;
        out[6] = new byte[0];
        out[7] = LevelConvert.packCollision(hd.entry(p, 6), cols * rows, report);
        byte[] records = hd.entry(p, 7);
        out[8] = LevelConvert.convertRecords(records, report);
        pathPoints.clear();
        actorPoints.clear();
        for (short[] r : LevelConvert.parseRecords(records)) {
            if (r.length > 3 && (r[0] == 100 || r[0] == 101)) {
                pathPoints.put(Integer.valueOf(r[1]), new int[] {r[2], r[3]});
            } else if (r.length > 3) {
                actorPoints.put(Integer.valueOf(r[1]), new int[] {r[2], r[3]});
            }
        }
        out[9] = LevelConvert.convertTasks(hd.entry(p, 8));
        return out;
    }

    /** The 240x320 position of every other record (record id -> {x, y}) of the stage being played. */
    private static final Map<Integer, int[]> actorPoints = new HashMap<Integer, int[]>();

    /**
     * Game.instantiateLevelActor: the exact 4/5 (8.8) of the 240x320 position of record {@code id} whose
     * game position (whole pixels, rounded) is {@code px}; {@code px << 8} when there is none.
     */
    public static int actorPointFixed(int id, int px, boolean y) {
        int[] v = current >= 0 ? actorPoints.get(Integer.valueOf(id)) : null;
        if (v == null || LevelConvert.pos(v[y ? 1 : 0]) != px) {
            return px << 8;
        }
        return Math.round(v[y ? 1 : 0] * 1024f / 5f);
    }

    /** The 240x320 position of each path point (record id -> {x, y}) of the stage being played. */
    private static final Map<Integer, int[]> pathPoints = new HashMap<Integer, int[]>();

    /**
     * Game.buildPathSegments: a path point's coordinate (8.8) for record {@code id}: on a 240x320 stage
     * its exact 4/5 (the 240x320 value x 1024 / 5), so loops and slopes keep their angles; else
     * {@code px << 8} (the game's own).
     */
    public static int pathPointFixed(int id, int px, boolean y) {
        int[] v = current >= 0 ? pathPoints.get(Integer.valueOf(id)) : null;
        return v == null ? px << 8 : Math.round(v[y ? 1 : 0] * 1024f / 5f);
    }

    /**
     * Game.buildPathSegments: a segment's length (8.8) between points {@code id1} and {@code id2}: on a
     * 240x320 stage the 240x320 build's length (its approximate distance) x 4/5; else {@code fallback}.
     */
    public static int pathLengthFixed(int id1, int id2, int fallback) {
        int[] a = current >= 0 ? pathPoints.get(Integer.valueOf(id1)) : null;
        int[] b = current >= 0 ? pathPoints.get(Integer.valueOf(id2)) : null;
        if (a == null || b == null) {
            return fallback;
        }
        return Math.round((approxDistance(a[0] - b[0], a[1] - b[1]) << 8) * 4f / 5f);
    }

    /** Game.buildPathSegments: a path point's 240x320 coordinate (8.8), or {@code px << 8} if unknown. */
    public static int pathPoint125(int id, int px, boolean y) {
        int[] v = pathPoints.get(Integer.valueOf(id));
        return v == null ? px << 8 : v[y ? 1 : 0] << 8;
    }

    /** Game.buildPathSegments: a segment's 240x320 length (8.8), or {@code fallback}. */
    public static int pathLength125(int id1, int id2, int fallback) {
        int[] a = pathPoints.get(Integer.valueOf(id1));
        int[] b = pathPoints.get(Integer.valueOf(id2));
        return a == null || b == null ? fallback : approxDistance(a[0] - b[0], a[1] - b[1]) << 8;
    }

    /** Each path of the stage in 240x320 pixels (the game's path table layout), by path index; null otherwise. */
    private static int[][] paths125 = new int[0][];

    public static void setPath125(int index, int[] path) {
        if (index == 0) {
            paths125 = new int[0][];
        }
        if (path == null) {
            return;
        }
        if (index >= paths125.length) {
            paths125 = java.util.Arrays.copyOf(paths125, Math.max(index + 1, paths125.length * 2));
        }
        paths125[index] = path;
    }

    /**
     * Actor: path {@code index} in 240x320 pixels while such a stage is played (the speed changes at
     * segment ends and the slope pull are worked out in whole pixels there, as that build does), else null.
     */
    public static int[] path125(int index) {
        return current >= 0 && index >= 0 && index < paths125.length ? paths125[index] : null;
    }

    /** The game's approximate distance (Actor.approxDistance), here for the 240x320 lengths. */
    private static int approxDistance(int dx, int dy) {
        return approxDistanceImpl.applyAsInt(dx, dy);
    }

    /** Set by the game (Actor.approxDistance), so the same approximation is used. */
    public static java.util.function.IntBinaryOperator approxDistanceImpl = (dx, dy) -> (int) Math.round(Math.hypot(dx, dy));

    // ---------------------------------------------------------------- drawing the ground

    /** Ground tiles as drawn: key (scale, id, flip) -> {image, x, y} (offset in the cell, in the pixels drawn). */
    private static final Map<Integer, Object[]> groundCache = new HashMap<Integer, Object[]>();
    private static final Object[] NONE = new Object[0];

    /**
     * Entity.drawHdLayer, layer 1 of an extra level: draws the tiles of columns {@code firstCol} to
     * {@code firstCol + colCount} and rows {@code firstRow} to {@code firstRow + rowCount} from the
     * 240x320 tileset. On the 5/4 screen (MOBILE JAVA, HIRES) at the art's own pixels, a 20 px tile
     * per 16 px game tile; elsewhere nearest-neighbour 4/5. Never blurred. Returns false (draw as
     * usual) when no extra level is played or its tileset can't be read.
     */
    public static boolean drawGround(Graphics g, byte[] tiles, byte[] flags, int cols, int rows, int firstCol, int firstRow, int colCount,
            int rowCount, int scrollX, int scrollY, int offsetY) {
        if (current < 0 || g == null || tiles == null) {
            return false;
        }
        SpriteView ts = HdArt.hdSprite(String.valueOf(HD_TILESET_PACK[current - MAZURI_1]), 1);
        if (ts == null) {
            return false;
        }
        boolean hires = g.renderScaleNum() == 5 && g.renderScaleDen() == 4;
        int cell = hires ? 20 : 16;
        for (int r = Math.max(0, firstRow); r <= firstRow + rowCount && r < rows; r++) {
            for (int c = Math.max(0, firstCol); c <= firstCol + colCount && c < cols; c++) {
                int i = c + r * cols;
                if (i >= tiles.length) {
                    continue;
                }
                int id = tiles[i] & 0xFF;
                if (id == 255) {
                    continue;
                }
                int fl = flags != null && i < flags.length ? flags[i] & 3 : 0;
                Object[] t = tile(ts, id, fl, hires);
                if (t.length == 0) {
                    continue;
                }
                Image img = (Image) t[0];
                int ox = c * cell + ((Integer) t[1]).intValue();
                int oy = r * cell + ((Integer) t[2]).intValue();
                // the layer's origin in game pixels; the tile's place from it in the pixels drawn
                g.drawNative(img, -scrollX, offsetY - scrollY, ox, oy, 0);
            }
        }
        return true;
    }

    private static Object[] tile(SpriteView ts, int id, int fl, boolean hires) {
        Integer key = Integer.valueOf((hires ? 0x10000 : 0) | id << 2 | fl);
        Object[] t = groundCache.get(key);
        if (t != null) {
            return t;
        }
        t = NONE;
        if (id < ts.frameCount()) {
            int dx = (fl & 1) != 0 ? 20 : 0, dy = (fl & 2) != 0 ? 20 : 0; // flipped frames have their origin at the far edge
            int[] box = ts.frameBounds(id, dx, dy, fl);
            if (box != null && box[2] > box[0] && box[3] > box[1]) {
                int[] px = ts.renderFrame(id, 0, dx, dy, fl, box);
                int w = box[2] - box[0], h = box[3] - box[1];
                if (hires) {
                    t = new Object[] {Image.createRGBImage(px, w, h, true), Integer.valueOf(box[0]), Integer.valueOf(box[1])};
                } else {
                    Resample.Out o = Resample.scale(px, w, h, box[0], box[1], 4, 5);
                    if (o.w > 0 && o.h > 0) {
                        t = new Object[] {Image.createRGBImage(o.argb, o.w, o.h, true), Integer.valueOf(o.x), Integer.valueOf(o.y)};
                    }
                }
            }
        }
        groundCache.put(key, t);
        return t;
    }
}
