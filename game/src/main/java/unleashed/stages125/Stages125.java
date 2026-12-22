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
 * have, played from the player's own 240x320 jar: Mazuri act 1 as level 8, Chun-Nan act 3 as level 9.
 *
 * <p>Each is off unless its own option is on ({@code unleashed.port.Extras.stages125} for Mazuri,
 * {@code unleashed.port.Extras.chunnan3} for Chun-Nan act 3) AND MOBILE JAVA art is on with the
 * player's 240x320 jar installed ({@link #available(int)}); then, and only while such a stage is
 * played ({@link #current}), the game's hooks change anything. With them off every hook returns the
 * game's own value, so the game is the original.
 *
 * <p>How: levels 8 and 9 have no pack in the 176x220 jar. While one is played, the game's pack reader
 * (GameLib.openPack / readPackEntry) gets "virtual" packs from here: the level pack ("/20" for level 8,
 * "/21" for level 9) converted from the 240x320 jar's level pack ({@link LevelConvert}), and the
 * tileset pack its tileset value selects ("/10", "/8") as that 240x320 tileset. Mazuri's music is the
 * 240x320 build's Mazuri day theme (sound pack 3 entry 7, in place of the slot its tileset value 2
 * selects); Chun-Nan act 3 plays the game's own Chun-Nan day music (tileset 0's). The ground is drawn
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
    /** Chun-Nan act 3: the game's level index while it is played. */
    public static final int CHUNNAN_3 = 9;
    /** The 240x320 level pack of each extra level (index = level - 8): Mazuri act 1, Chun-Nan act 3. */
    private static final int[] HD_LEVEL_PACK = {20, 14};
    /** The 240x320 tileset pack of each extra level: Mazuri (8 + 2), Chun-Nan (8 + 0). */
    private static final int[] HD_TILESET_PACK = {10, 8};
    /**
     * The 240x320 sound pack entry of each extra level's music: the Mazuri day theme (its build's music
     * selection: tileset 2 -> 7); -1: the game's own music for the tileset (Chun-Nan day, tileset 0).
     */
    private static final int[] HD_MUSIC = {7, -1};
    /**
     * The game's stageTypeFlags value of each extra level: tileset 2 (pack "/10", which is served
     * from the 240x320 jar while the level is played; the music slot it selects too), day, no boss;
     * tileset 0 (pack "/8", likewise), day, no boss.
     */
    private static final int[] STAGE_FLAGS = {2, 0};
    /** The game's sound slot the level's music is loaded into (Game.MUSIC_TILESET2: tileset value 2). */
    private static final int MUSIC_SLOT = 5;

    /** Desktop testing: print the player each update of a 240x320 stage (-Dunleashed.stages125.trace). */
    public static final boolean TRACE = Boolean.getBoolean("unleashed.stages125.trace");
    /** With {@link #TRACE}: also the enemies (type, id, position, state) each update (-Dunleashed.stages125.traceEnemies). */
    public static final boolean TRACE_ENEMIES = Boolean.getBoolean("unleashed.stages125.traceEnemies");

    /** Game.onFrame, only with {@link #TRACE}: one line per update (level ms, position in game px, speeds, state, anim, path, segment, path speed, slope, position in 8.8, rings, draw flags). */
    public static void trace(long levelMs, int xFixed, int yFixed, int velX, int velY, int state, int anim, int path, int segment, int pathSpeed, int slope, int rings, int drawFlags) {
        System.out.println("s125trace t=" + levelMs + " c=" + (unleashed.port.Clock.millis() - 1230768000000L) + " x=" + (xFixed >> 8) + " y=" + (yFixed >> 8) + " vx=" + velX + " vy=" + velY + " st=" + state + " anim=" + anim
                + " path=" + path + "/" + segment + " ps=" + pathSpeed + " sl=" + slope + " fx=" + xFixed + " fy=" + yFixed + " r=" + rings + " df=" + drawFlags + " xf=" + xFixed + " yf=" + yFixed);
    }

    /**
     * Desktop testing (-Dunleashed.stages125.keys=file): keys pressed by update count instead of by
     * time, as a test harness can press them in another build: Right is held from the clock time
     * -Dunleashed.stages125.keysFrom (ms of the fixed clock), and lines {@code u keycode down|up} fire {@code u} updates after the player first moved.
     */
    public static final String TEST_KEYS = System.getProperty("unleashed.stages125.keys");
    private static java.util.List<int[]> testKeys;
    private static int testKeyIndex, testLastX = Integer.MIN_VALUE, testStart = -1, testUpdates;
    private static boolean testRight, testRightHeld;

    /**
     * Desktop testing: the script holds Right now (Game presses it again if the game forgot it); a release
     * the game makes itself on purpose (a side launcher, {@link #testRightCleared}) stays, as in the other
     * build's harness.
     */
    public static boolean testHoldsRight() {
        return TEST_KEYS != null && testRightHeld;
    }

    /** Desktop testing: the game let go of Right itself (a side launcher): it stays released until pressed again. */
    public static void testRightCleared() {
        testRightHeld = false;
    }

    /** Game.onFrame, only with {@link #TEST_KEYS}: the key events due now, as (key code, 1 down / 0 up) pairs. */
    public static int[] testKeys(int playerX) {
        if (testKeys == null) {
            testKeys = new java.util.ArrayList<int[]>();
            try {
                for (String line : java.nio.file.Files.readAllLines(java.nio.file.Paths.get(TEST_KEYS))) {
                    String[] t = line.split("#")[0].trim().split("\\s+");
                    if (t.length == 3) {
                        testKeys.add(new int[] {Integer.parseInt(t[0]), Integer.parseInt(t[1]), t[2].equals("down") ? 1 : 0});
                    }
                }
            } catch (Exception e) {
                System.out.println("stages125: test keys: " + e);
            }
        }
        java.util.List<Integer> out = new java.util.ArrayList<Integer>();
        testUpdates++;
        if (!testRight && unleashed.port.Clock.millis() - 1230768000000L >= Long.getLong("unleashed.stages125.keysFrom", 0L)) {
            testRight = true;
            testRightHeld = true;
            out.add(54);
            out.add(1);
        }
        if (testStart < 0 && testRight && testLastX != Integer.MIN_VALUE && playerX != testLastX) {
            testStart = testUpdates - 1;
            System.out.println("stages125: test keys from update " + testStart);
        }
        testLastX = playerX;
        if (testStart >= 0) {
            int u = testUpdates - testStart;
            while (testKeyIndex < testKeys.size() && testKeys.get(testKeyIndex)[0] <= u) {
                int[] e = testKeys.get(testKeyIndex++);
                out.add(e[1]);
                out.add(e[2]);
                if (e[1] == 54) {
                    testRightHeld = e[2] == 1;
                }
            }
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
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

    /** True when a 240x320 stage can be played: Mazuri's option on, MOBILE JAVA art on and the 240x320 jar installed. */
    public static boolean available() {
        return available(MAZURI_1);
    }

    /** True when extra level {@code level} can be played: its own option on, MOBILE JAVA art on and the 240x320 jar installed. */
    public static boolean available(int level) {
        return isExtraLevel(level) && enabled(level) && HdArt.active();
    }

    /** The option of extra level {@code level}: Mazuri act 1 {@code Extras.stages125}, Chun-Nan act 3 {@code Extras.chunnan3}. */
    private static boolean enabled(int level) {
        // PORT (stage editor): a stage file set for the level (test-play) plays it without its extra's switch
        return (level == CHUNNAN_3 ? unleashed.port.Extras.chunnan3 : unleashed.port.Extras.stages125)
                || unleashed.stages.pack.StageOverride.active(level);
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

    /**
     * Game.stages125BuildJarPath: path vertex {@code id} of the 240x320 stage played in that build's own
     * pixels ({x, y}), or null. The player follows the paths on a table of these (Actor.stages125JarPaths).
     */
    public static int[] jarPathPoint(int id) {
        return current >= 0 ? pathPoints.get(Integer.valueOf(id)) : null;
    }

    /** A distance in the 240x320 build's pixels (8.8) in game pixels: x 4/5. */
    public static int toGame(int v) {
        return v * 4 / 5;
    }

    /** Back: x 5/4. */
    public static int fromGame(int v) {
        return v * 5 / 4;
    }

    /**
     * A position in game pixels (8.8) back in the 240x320 build's pixels (8.8): the smallest value whose
     * {@link #toGame} is {@code v} (x 5/4 rounded up), so a position taken there and back stays where it was
     * (rounded down it lost 1/256 a time and dropped a standing player off the tile edge).
     */
    public static int jarPosition(int v) {
        return Math.floorDiv(v * 5 + 3, 4);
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
        if (!isExtraLevel(level) || !available(level)) {
            System.out.println("stages125: level " + level + " not available (needs " + (level == CHUNNAN_3 ? "the chunnan3" : "the stages125")
                    + " extra, MOBILE JAVA art and the 240x320 jar)");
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
        if (!isExtraLevel(level) || !available(level)) {
            return false;
        }
        try {
            // PORT (stage editor, docs/STAGE-FORMAT.md): the player's stage file for this level, when one is set
            byte[][] own = unleashed.stages.pack.StageOverride.mobileEntries(level);
            levelEntries = own != null ? convertEntries(own, report = new LevelConvert.Report())
                    : convertLevel(HdArt.packs(), HD_LEVEL_PACK[level - MAZURI_1], report = new LevelConvert.Report());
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

    /**
     * Game.loadLevelStep: the sprites the level's tasks need besides those its records need (only
     * while an extra level is played; 0 otherwise).
     */
    public static long taskSprites(byte[] tasks) {
        return current < 0 ? 0 : LevelConvert.taskSpriteMask(tasks);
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
     * Each extra level's title, a text of the 176x220 jar's own text pack: 149 "LV 9 - Mazuri", 143
     * "LV 3 - Chun-Nan" (the 176x220 jar still has the 240x320 build's titles, unused by its code).
     */
    private static final int[] TITLE_TEXT = {149, 143};
    /** Each extra level's story, a text of the 240x320 jar's text pack "EN" (181: Mazuri act 1's, 175: Chun-Nan act 3's). */
    private static final int[] STORY_TEXT = {181, 175};
    /** Where Mazuri comes in story mode: after this level's results (Spagonia act 2)... */
    public static final int STORY_AFTER = 6;
    /** ...and before this one (the final boss), which is also the level the save keeps meanwhile. */
    public static final int STORY_BEFORE = 7;
    /**
     * Each extra level's place in the story, as the 240x320 build orders its stages: after this level's
     * results (Mazuri: Spagonia act 2; Chun-Nan act 3: Chun-Nan act 2)...
     */
    private static final int[] AFTER = {STORY_AFTER, 1};
    /** ...and before this one (the final boss; Apotos act 1), which is also the level the save keeps meanwhile. */
    private static final int[] BEFORE = {STORY_BEFORE, 2};
    /** Each extra level's zone (stage selection tab): Mazuri the added fourth (ZONE4), Chun-Nan act 3 Chun-Nan's (ZONE1). */
    private static final int[] ZONE = {3, 0};

    /** The level after whose results extra level {@code level} comes in story mode. */
    public static int storyAfter(int level) {
        return AFTER[level - MAZURI_1];
    }

    /** The level that comes after extra level {@code level} in story mode (and that the save keeps while it is played). */
    public static int storyBefore(int level) {
        return BEFORE[level - MAZURI_1];
    }

    /** The zone (stage selection tab) of extra level {@code level}. */
    public static int zone(int level) {
        return ZONE[level - MAZURI_1];
    }

    /** The extra level whose story place is after level {@code level}'s results, if it is available; else -1. */
    public static int extraLevelAfter(int level) {
        for (int i = 0; i < AFTER.length; i++) {
            if (AFTER[i] == level && available(MAZURI_1 + i)) {
                return MAZURI_1 + i;
            }
        }
        return -1;
    }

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
     * same save with it off. Record 1: a version byte (1), then each extra level's rank (one byte, level
     * 8 first); the record is only as long as the last rank written needs (a save with Mazuri's rank
     * only keeps its 2 bytes), and a shorter record reads as no rank for the levels it doesn't reach.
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
            byte[] old = readRecords();
            int at = 1 + level - MAZURI_1;
            boolean keep = old != null && old.length > 1 && old[0] == 1;
            byte[] r = new byte[Math.max(at + 1, keep ? old.length : 0)];
            if (keep) {
                System.arraycopy(old, 0, r, 0, old.length);
            }
            r[0] = 1;
            r[at] = (byte) rank;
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

    /**
     * The game's stageTypeFlags with the extra levels' entries added (a copy), or {@code flags} itself
     * when it has them: Mazuri's always, Chun-Nan act 3's when it is available.
     */
    public static int[] stageTypeFlags(int[] flags) {
        int need = MAZURI_1 + (available(CHUNNAN_3) || current == CHUNNAN_3 ? 2 : 1);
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
     * stage is played, per extra level. Mazuri: the 176x220 sprite lacks what the stage needs (empty
     * slots 18 and 23: scenery; 7/1 anim 54: the jet pillar launcher; 7/12 anims 15-17, 26: the
     * spiked-ball chain bridge; 7/28: the flame jets' timing and boxes; 7/4: the 240x320 enemy sheet,
     * every robot and the bird). Chun-Nan act 3: 7/1 (its launchers, as Mazuri's), 7/4 (the enemy
     * sheet: the caterpillar robot and the leaping fish), 7/5 (scenery: 3 animations in the 176x220
     * jar, 151 in the 240x320 one), 7/8 (the water's surface, splashes and weeds), 7/9 (pagoda
     * lanterns, banners: empty in the 176x220 jar), 7/37 (the red drum launchers: no picture in the
     * 176x220 sprite for anims 1 and 3), 7/20 (Eggman in his Egg Mobile, anim 3, flying over at the start:
     * a level task sprite). On both: 7/0 Sonic and 7/6 the rings and items, for their collision boxes and
     * frame times (docs/STAGES125.md "Checked against the 240x320 jar"). The game's actor code for these
     * kinds is the same in both builds; the sprite is scaled to game pixels and drawn at its own pixels
     * (Sprite.hdUseAsGameSprite).
     */
    static final int[] OWN_SPRITES = {0, 1, 4, 6, 12, 18, 23, 26, 28};
    private static final int[][] OWN_SPRITES_OF = {OWN_SPRITES, {0, 1, 4, 5, 6, 8, 9, 20, 26, 37}};
    /** The 240x320 payloads handed out for OWN_SPRITES while the stage is played -> their slot. */
    private static final Map<byte[], Integer> served = new java.util.IdentityHashMap<byte[], Integer>();
    private static final Map<Integer, unleashed.hdart.Binding> ownBindings = new HashMap<Integer, unleashed.hdart.Binding>();

    static boolean ownSprite(int slot) {
        if (current < 0) {
            return false;
        }
        for (int s : OWN_SPRITES_OF[current - MAZURI_1]) {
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
            b = unleashed.hdart.Binding.to("7", slot.intValue()).noAutoOwnTime().turnedExact().note("stages125: the game's own 240x320 sprite");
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
        if (current < 0 || entry != MUSIC_SLOT || !"/3".equals(pack) || HD_MUSIC[current - MAZURI_1] < 0) {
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
        byte[][] in = new byte[9][];
        for (int i = 0; i < 9; i++) {
            in[i] = hd.entry(p, i);
        }
        return convertEntries(in, report);
    }

    /** The 176x220 layout (10 entries) of a 240x320 level pack's 9 entries (unpacked). */
    static byte[][] convertEntries(byte[][] in, LevelConvert.Report report) throws IOException {
        if (in.length < 9) {
            throw new IOException(in.length + " entries, not a 240x320 level");
        }
        byte[][] out = new byte[10][];
        for (int i = 0; i < 6; i++) {
            out[i] = in[i];
        }
        byte[] header = out[3];
        if (header.length < 4) {
            throw new IOException("no layer header");
        }
        int cols = (header[0] & 0xFF) | (header[1] & 0xFF) << 8, rows = (header[2] & 0xFF) | (header[3] & 0xFF) << 8;
        out[6] = new byte[0];
        out[7] = LevelConvert.packCollision(in[6], cols * rows, report);
        byte[] records = in[7];
        out[8] = LevelConvert.convertRecords(records, report);
        pathPoints.clear();
        actorPoints.clear();
        actorRecords.clear();
        for (short[] r : LevelConvert.parseRecords(records)) {
            if (r.length > 3 && (r[0] == 100 || r[0] == 101)) {
                pathPoints.put(Integer.valueOf(r[1]), new int[] {r[2], r[3]});
            } else if (r.length > 3) {
                actorPoints.put(Integer.valueOf(r[1]), new int[] {r[2], r[3]});
                actorRecords.put(Integer.valueOf(r[1]), r);
            }
        }
        out[9] = LevelConvert.convertTasks(in[8]);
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
        return toGame(v[y ? 1 : 0] << 8);
    }

    /**
     * Game.instantiateLevelActor: record {@code id}'s 240x320 position itself (8.8, whole pixels) where its game
     * position is {@code px} (as {@link #actorPointFixed}), or Integer.MIN_VALUE. Kept as the actor's exact place
     * there (Actor.s125JarX): its game position (the 4/5, truncated) taken back up by {@link #jarPosition} is the
     * smallest value with that 4/5, 1/256 short of the whole pixel for one place in five, so a piece drawn from it
     * landed a pixel left of (or above) the 240x320 build's.
     */
    public static int actorJarPoint(int id, int px, boolean y) {
        int[] v = current >= 0 ? actorPoints.get(Integer.valueOf(id)) : null;
        if (v == null || LevelConvert.pos(v[y ? 1 : 0]) != px) {
            return Integer.MIN_VALUE;
        }
        return v[y ? 1 : 0] << 8;
    }

    /** The 240x320 records other than paths (record id -> record) of the stage being played. */
    private static final Map<Integer, short[]> actorRecords = new HashMap<Integer, short[]>();

    /**
     * Game.instantiateLevelActor: an enemy's (record kind 4) patrol rectangle (its parameters 2-5: offset
     * and size) as the 240x320 build has it, in game 8.8 without rounding ({left, top, right, bottom}), for
     * record {@code id} placed at its exact 4/5; null when there is none. Rounded to game pixels it turned
     * an update early (Chun-Nan act 3's caterpillar).
     */
    public static int[] enemyRectFixed(int id) {
        short[] r = current >= 0 ? actorRecords.get(Integer.valueOf(id)) : null;
        if (r == null || r[0] != 4 || r.length < 11) {
            return null;
        }
        int x0 = r[2] + r[7], y0 = r[3] + r[8];
        return new int[] {toGame(x0 << 8), toGame(y0 << 8), toGame(x0 + r[9] << 8), toGame(y0 + r[10] << 8)};
    }

    /**
     * Actor.updateCameraBoundsTrigger: camera region record {@code id}'s place and size in the 240x320 build's
     * pixels {x, y, w, h}, or null. That build sets its camera bounds from them in its own pixels (left x, right
     * x + w less its 240, top y, bottom y + h less its 320); the game's bounds are their 4/5, truncated, and
     * back at 5/4 they were a pixel off (Chun-Nan act 3's first loop: its camera a pixel left of and above the
     * build's, and its background a pixel off the ground).
     */
    public static int[] cameraRegionJar(int id) {
        short[] r = current >= 0 ? actorRecords.get(Integer.valueOf(id)) : null;
        if (r == null || r[0] != 106 || r.length < 7) {
            return null;
        }
        return new int[] {r[2], r[3], r[5], r[6]};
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
