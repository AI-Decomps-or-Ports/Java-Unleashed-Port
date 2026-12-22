package unleashed.advance.stage;

/**
 * Which build of the original the installed game files are: the 176x220 build (v1.2.9, the one the
 * decomp is of) or the 240x320 build (v1.2.5). Both run the same engine on differently laid-out data;
 * this class holds every difference the stage readers need (docs/ADVANCE.md, "The 240x320 build").
 * Nothing here is game data: only the layout of the player's own files.
 */
public enum GameVariant {
    /** The 176x220 build, v1.2.9: 16 px tiles, 8 levels, 2-bit collision codes (entry 7). */
    CLASSIC(16, 8, new int[] {0, 256, 1, 1, 512 | 1, 2, 256 | 2, 512 | 2}, 7, 8, 9, new int[] {7, 6, 5}),
    /**
     * The 240x320 build, v1.2.5: 20 px tiles, 11 levels (Chun-Nan 1-3, Apotos 1-2 + boss, Spagonia 1-2,
     * Mazuri 1-2, final boss), level packs of 9 entries: no entry-6 header, collision one byte per tile
     * in entry 6 (the 176x220 code minus 1: 255 nothing, 0 solid, 1 deadly), records in 7, tasks in 8;
     * pack entries are LZMA streams (Pack unpacks them). Tilesets (pack 8 + n): 0 Chun-Nan, 1 Apotos,
     * 2 Mazuri, 3 Spagonia. Flag 1024 marks Apotos 1, the act that goes on as the Werehog after its goal.
     */
    MOBILE(20, 11, new int[] {0, 256, 0, 1024 | 1, 1, 512 | 1, 3, 256 | 3, 2, 256 | 2, 512 | 2}, 6, 7, 8,
            // Day stage themes in sound pack /3, per tileset (Chun-Nan, Apotos, Mazuri, Spagonia).
            new int[] {7, 6, 9, 5});

    /** Tile size in pixels (both layers). */
    public final int tile;
    public final int levelCount;
    /** Game.stageTypeFlags of this build: low byte tileset, 256 Werehog (night), 512 boss. */
    final int[] stageTypeFlags;
    /** Level pack entries: collision, actor records, level tasks. */
    final int collisionEntry, recordsEntry, tasksEntry;
    /** Sound pack /3 entry of the day stage theme per tileset. */
    final int[] dayMusic;

    GameVariant(int tile, int levelCount, int[] stageTypeFlags, int collisionEntry, int recordsEntry, int tasksEntry, int[] dayMusic) {
        this.tile = tile;
        this.levelCount = levelCount;
        this.stageTypeFlags = stageTypeFlags;
        this.collisionEntry = collisionEntry;
        this.recordsEntry = recordsEntry;
        this.tasksEntry = tasksEntry;
        this.dayMusic = dayMusic;
    }

    /** The variant of the installed game files: MOBILE when the 11th level pack ("/22") is there. */
    public static GameVariant current() {
        return GameData.variant();
    }

    /** Level pack entry of the level tasks (176x220: 9, 240x320: 8). */
    public int tasksEntry() {
        return tasksEntry;
    }

    /** The name a stage description uses for this variant ("game" field, docs/STAGE-FORMAT.md version 3). */
    public String descriptionName() {
        return this == MOBILE ? "240x320" : "176x220";
    }

    public static GameVariant fromDescriptionName(String name) {
        if (name == null || name.equals("176x220")) return CLASSIC;
        if (name.equals("240x320")) return MOBILE;
        throw new IllegalArgumentException("unknown game build \"" + name + "\" (176x220 or 240x320)");
    }

    public boolean isWerehog(int level) {
        return level >= 0 && level < levelCount && (stageTypeFlags[level] & 256) != 0;
    }

    public boolean isBoss(int level) {
        return level >= 0 && level < levelCount && (stageTypeFlags[level] & 512) != 0;
    }

    public boolean isDayStage(int level) {
        return level >= 0 && level < levelCount && !isWerehog(level) && !isBoss(level);
    }

    public int tileset(int level) {
        return stageTypeFlags[level] & 0xFF;
    }

    /** The day stages (Sonic) of this build, in level order. */
    public int[] dayStages() {
        int n = 0;
        for (int l = 0; l < levelCount; l++) if (isDayStage(l)) n++;
        int[] out = new int[n];
        n = 0;
        for (int l = 0; l < levelCount; l++) if (isDayStage(l)) out[n++] = l;
        return out;
    }
}
