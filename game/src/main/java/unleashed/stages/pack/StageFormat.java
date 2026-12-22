package unleashed.stages.pack;

/**
 * Which build's level layout a {@link Stage} is in (docs/STAGE-FORMAT.md). Both builds run the same
 * engine on differently laid-out level packs; a stage is always kept in its own build's layout and
 * units, never converted by this library (the port converts 240x320 stages when they are played:
 * unleashed.stages125.LevelConvert).
 */
public enum StageFormat {
    /**
     * The player's 176x220 jar (Sonic Unleashed v1.2.9, the game this port runs): 16 px tiles, a level
     * pack of 10 entries, collision as 2-bit codes packed 4 tiles a byte, entries stored uncompressed.
     */
    CLASSIC_176(16, 10, 2, "176x220 v1.2.9"),
    /**
     * The player's 240x320 jar (Sonic Unleashed v1.2.5, "Mobile Java"): 20 px tiles (its world is the
     * 176x220 one at 5/4), a level pack of 9 entries, collision one byte per tile, entries
     * LZMA-compressed in the jar.
     */
    MOBILE_240(20, 9, 1, "240x320 v1.2.5");

    /** Size of a tile in this build's pixels (positions in records are in this build's pixels). */
    public final int tileSize;
    /** Number of entries of a level pack. */
    public final int entryCount;
    /** The flag byte (without the compression bit 0x80) the build's level entries carry. */
    public final int defaultEntryFlag;
    /** For people: "176x220 v1.2.9" or "240x320 v1.2.5". */
    public final String label;

    StageFormat(int tileSize, int entryCount, int defaultEntryFlag, String label) {
        this.tileSize = tileSize;
        this.entryCount = entryCount;
        this.defaultEntryFlag = defaultEntryFlag;
        this.label = label;
    }

    /** Entry of the actor records. */
    public int recordsEntry() {
        return this == CLASSIC_176 ? 8 : 7;
    }

    /** Entry of the level tasks (cutscene scripts). */
    public int tasksEntry() {
        return this == CLASSIC_176 ? 9 : 8;
    }

    /** Entry of the collision data. */
    public int collisionEntry() {
        return this == CLASSIC_176 ? 7 : 6;
    }

    /** The format whose level pack has {@code entries} entries, or null. */
    public static StageFormat forEntryCount(int entries) {
        for (StageFormat f : values()) {
            if (f.entryCount == entries) {
                return f;
            }
        }
        return null;
    }
}
