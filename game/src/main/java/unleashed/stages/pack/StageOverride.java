package unleashed.stages.pack;

import java.io.File;
import java.io.IOException;

/**
 * PORT (stage editor, docs/STAGE-FORMAT.md "The override hook"): the game plays a level from a
 * player's own stage file instead of the jar, for the editor's test-play. Keyed by game level: 0-7 the
 * 176x220 jar's levels (pack "/" + (12 + level)), 8 Mazuri act 1 and 9 Chun-Nan act 3 (the 240x320
 * stages, docs/STAGES125.md: their entries are that build's raw level pack, converted by Stages125 as
 * the jar's are).
 *
 * <p>With nothing set (the normal case) every method the game calls answers "no" and the game reads
 * its jar exactly as before.
 *
 * <ul>
 * <li>{@link #testPlay}: install the file, start the level as soon as the main menu shows, and keep
 * every save write in memory for the rest of the process (the player's saves are never touched).</li>
 * <li>{@link #set} / {@link #load}: only install (the level is played from the file whenever it is
 * started); {@link #startWhenReady}: only start; {@link #clear}: forget.</li>
 * </ul>
 */
public final class StageOverride {
    private StageOverride() {}

    /** Game levels: 0-7 (176x220), 8 Mazuri act 1 and 9 Chun-Nan act 3 (240x320). */
    public static final int LEVELS = 10;
    /** First game level whose stage is the 240x320 build's (Stages125.MAZURI_1). */
    public static final int FIRST_MOBILE_LEVEL = 8;

    private static final byte[][][] entries = new byte[LEVELS][][];
    private static volatile boolean any;
    private static volatile int startRequest = -1;
    private static volatile boolean testing;
    private static volatile int testLevel = -1;

    /** The jar's level pack of a game level: "12".."19" (176x220 jar), "20" and "14" (240x320 jar). */
    public static String jarPack(int level) {
        checkLevel(level);
        return String.valueOf(level >= FIRST_MOBILE_LEVEL ? MOBILE_PACK[level - FIRST_MOBILE_LEVEL] : 12 + level);
    }

    /** The 240x320 build's own level number of game levels 8, 9 (its level pack - 12). */
    public static int mobileBuildLevel(int level) {
        checkLevel(level);
        return level >= FIRST_MOBILE_LEVEL ? MOBILE_PACK[level - FIRST_MOBILE_LEVEL] - 12 : -1;
    }

    /** The 240x320 level packs of game levels 8 and 9 (Stages125.HD_LEVEL_PACK). */
    private static final int[] MOBILE_PACK = {20, 14};

    /** The build a game level's stage is in. */
    public static StageFormat formatOf(int level) {
        checkLevel(level);
        return level >= FIRST_MOBILE_LEVEL ? StageFormat.MOBILE_240 : StageFormat.CLASSIC_176;
    }

    // ---------------------------------------------------------------- for the editor and the hosts

    /**
     * Test-plays a stage: {@link #set} it for {@code level}, {@link #startWhenReady} that level, and from
     * now on keep every save write of this process in memory (RecordStore.keepChangesInMemory). For a
     * process of its own (PC --test-stage, the phone's test-play activity, the desktop runner's
     * --test-stage).
     */
    public static void testPlay(int level, byte[] stageFile) throws IOException {
        set(level, stageFile);
        testing = true;
        testLevel = level;
        javax.microedition.rms.RecordStore.keepChangesInMemory();
        startWhenReady(level);
    }

    /**
     * {@link #testPlay(int, byte[])} from the stage file in the test-play folder, with the run's trail
     * ({@link TestPlayTrail}) written beside it ({@link #trailTo}): the PC editor's {@code test/test.level},
     * the phone's {@code files/editor/testplay/testplay.level}. Never into the player's saves.
     */
    public static void testPlay(int level, File stageFile) throws IOException {
        testPlay(level, PackFile.readFile(stageFile));
        File dir = stageFile.getAbsoluteFile().getParentFile();
        if (dir != null) {
            trailTo(new File(dir, TestPlayTrail.FILE));
        }
    }

    /**
     * Test-play only: the run's trail (where Sonic went, where he died, the goal) goes to this file,
     * written afresh (an old one is deleted now); null, no trail. For a host that passes the stage as bytes.
     */
    public static void trailTo(File trailFile) {
        TestPlayTrail.to(trailFile);
    }

    /**
     * The test-play's game is ending (the hosts' exit: RETURN TO EDITOR, EXIT, closing the window, leaving
     * with Back): the trail is flushed and closed so the editor reads all of it. Does nothing outside a
     * test-play; any thread (it waits at most for a trail line being written).
     */
    public static void finishTestPlay() {
        if (testing) {
            TestPlayTrail.end();
        }
    }

    /** The game level {@link #testPlay} started, or -1. */
    public static int testLevel() {
        return testLevel;
    }

    /**
     * Plays {@code level} from {@code stageFile} (StageCodec.toStageFile, or any one-file level pack of
     * the level's build) whenever it is started. Throws for a file that is no stage, or is the other
     * build's, or names another level.
     */
    public static void set(int level, byte[] stageFile) throws IOException {
        StageCodec.StageFile f = StageCodec.parseStageFile(stageFile);
        if (f.format != formatOf(level)) {
            throw new IOException("level " + level + " is a " + formatOf(level).label + " stage; this file is " + f.format.label);
        }
        if (f.level >= 0 && f.level != level) {
            throw new IOException("this stage file is for level " + f.level + ", not " + level);
        }
        StageCodec.fromPayloads(f.format, f.entries); // checks the layout, so the game never sees a broken one
        put(level, f.entries);
    }

    /**
     * Plays {@code level} from these entry payloads (10 for levels 0-7, the 240x320 build's 9 for 8 and
     * 9) whenever it is started.
     */
    public static void set(int level, byte[][] levelEntries) {
        StageFormat f = formatOf(level);
        if (levelEntries == null || levelEntries.length != f.entryCount) {
            throw new IllegalArgumentException("level " + level + " needs " + f.entryCount + " entries (" + f.label + ")");
        }
        byte[][] copy = new byte[levelEntries.length][];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = levelEntries[i] == null ? new byte[0] : levelEntries[i].clone();
        }
        put(level, copy);
    }

    /** {@link #set(int, byte[])} from a file. */
    public static void load(int level, File stageFile) throws IOException {
        set(level, PackFile.readFile(stageFile));
    }

    /** Starts {@code level} as soon as the main menu is shown (from the file set for it, if any). */
    public static void startWhenReady(int level) {
        checkLevel(level);
        startRequest = level;
    }

    /** Forgets every stage set and any start not yet taken (test-play's in-memory saves stay so). */
    public static void clear() {
        synchronized (entries) {
            for (int i = 0; i < LEVELS; i++) {
                entries[i] = null;
            }
            any = false;
        }
        startRequest = -1;
    }

    /** True while a stage is set for {@code level}. */
    public static boolean active(int level) {
        if (!any || level < 0 || level >= LEVELS) {
            return false;
        }
        synchronized (entries) {
            return entries[level] != null;
        }
    }

    /** True after {@link #testPlay}: the process keeps its save writes in memory. */
    public static boolean testing() {
        return testing;
    }

    private static void put(int level, byte[][] e) {
        synchronized (entries) {
            entries[level] = e;
            any = true;
        }
        System.out.println("stage override: level " + level + " is played from a stage file (" + formatOf(level).label + ")");
    }

    private static void checkLevel(int level) {
        if (level < 0 || level >= LEVELS) {
            throw new IllegalArgumentException("no game level " + level + " (0-9)");
        }
    }

    // ---------------------------------------------------------------- for the game

    /**
     * GameLib.openPack: true if pack {@code name} ("/12".."/19") is a 176x220 level with a stage set.
     * Never true for the 240x320 levels: those reach the game through Stages125 ({@link #mobileEntries}).
     */
    public static boolean servesPack(String name) {
        if (!any || name == null || name.length() < 3 || name.charAt(0) != '/') {
            return false;
        }
        int level;
        try {
            level = Integer.parseInt(name.substring(1)) - 12;
        } catch (NumberFormatException e) {
            return false;
        }
        return level >= 0 && level < FIRST_MOBILE_LEVEL && active(level);
    }

    /**
     * GameLib.readPackEntry of a pack {@link #servesPack} serves: the entry's payload, with the level
     * fixes the jar's entry would get (they apply only to the exact original bytes,
     * unleashed.levelfix.LevelPatches), or an empty entry.
     */
    public static byte[] packEntry(String name, int entry) {
        int level = Integer.parseInt(name.substring(1)) - 12;
        byte[][] e;
        synchronized (entries) {
            e = entries[level];
        }
        if (e == null || entry < 0 || entry >= e.length) {
            return new byte[0];
        }
        return unleashed.levelfix.LevelPatches.apply(name, entry, e[entry].clone());
    }

    /** Stages125.begin: the 240x320 level pack's entries set for extra level {@code level}, or null (the jar's). */
    public static byte[][] mobileEntries(int level) {
        if (!any || level < FIRST_MOBILE_LEVEL || level >= LEVELS) {
            return null;
        }
        synchronized (entries) {
            byte[][] e = entries[level];
            if (e == null) {
                return null;
            }
            byte[][] copy = new byte[e.length][];
            for (int i = 0; i < e.length; i++) {
                copy[i] = e[i].clone();
            }
            return copy;
        }
    }

    /** Game's main menu: the level to start now (the request is taken), or -1. */
    public static int takeStartRequest() {
        int level = startRequest;
        if (level >= 0) {
            startRequest = -1;
        }
        return level;
    }
}
