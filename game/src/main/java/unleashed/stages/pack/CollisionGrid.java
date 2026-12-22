package unleashed.stages.pack;

/**
 * The collision grid of a stage (docs/STAGE-FORMAT.md, "Collision"): one code per ground-layer tile,
 * in the 176x220 game's numbering (Game.getCollisionTileCode), whichever build the stage is from.
 * The grid holds whole square tiles only: there are no per-tile angles or height masks in either
 * build. Slopes, loops, rails and other non-square ground are paths ({@link StagePath}).
 * <ul>
 * <li>0 {@link #NONE}: nothing</li>
 * <li>1 {@link #SOLID}: solid</li>
 * <li>2 {@link #DEADLY}: deadly (spikes, pits)</li>
 * <li>3 {@link #CODE_3}: the fourth code (byte 2 in the 240x320 build; no tile of either jar's
 * stages uses it)</li>
 * </ul>
 * The 176x220 build stores 4 codes a byte; the 240x320 build one byte a tile, holding code - 1 (255
 * for nothing). A 240x320 stage may hold any byte (code = byte + 1, modulo 256); a 176x220 stage
 * only codes 0-3.
 */
public final class CollisionGrid {
    public static final int NONE = 0, SOLID = 1, DEADLY = 2, CODE_3 = 3;

    private int cols, rows;
    private byte[] codes;
    /**
     * 176x220 only: the unused high bits of the last packed byte, when the tile count is not a
     * multiple of 4 (0 in every stage of the jar), kept as read.
     */
    int padding;

    /** A grid of {@code cols} x {@code rows} empty tiles. */
    public CollisionGrid(int cols, int rows) {
        if (cols < 0 || rows < 0) {
            throw new IllegalArgumentException("grid size " + cols + " x " + rows);
        }
        this.cols = cols;
        this.rows = rows;
        this.codes = new byte[cols * rows];
    }

    CollisionGrid(int cols, int rows, byte[] codes) {
        this.cols = cols;
        this.rows = rows;
        this.codes = codes;
    }

    public int cols() {
        return cols;
    }

    public int rows() {
        return rows;
    }

    /** The code at tile (col, row). */
    public int code(int col, int row) {
        return codes[index(col, row)] & 0xFF;
    }

    /** Sets the code at tile (col, row) (0-255; a 176x220 stage can only be saved with 0-3). */
    public void setCode(int col, int row, int code) {
        if (code < 0 || code > 255) {
            throw new IllegalArgumentException("not a collision code: " + code);
        }
        codes[index(col, row)] = (byte) code;
    }

    /** A copy of the codes (row-major, one byte a tile). */
    public byte[] codes() {
        return codes.clone();
    }

    /** The same grid at a new size: old codes kept from the top left, new tiles {@link #NONE}. */
    public void resize(int newCols, int newRows) {
        byte[] c = new byte[newCols * newRows];
        for (int r = 0; r < Math.min(rows, newRows); r++) {
            System.arraycopy(codes, r * cols, c, r * newCols, Math.min(cols, newCols));
        }
        cols = newCols;
        rows = newRows;
        codes = c;
        padding = 0;
    }

    /** A deep copy. */
    public CollisionGrid copy() {
        CollisionGrid g = new CollisionGrid(cols, rows, codes.clone());
        g.padding = padding;
        return g;
    }

    private int index(int col, int row) {
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            throw new IndexOutOfBoundsException("tile " + col + "," + row + " outside " + cols + " x " + rows);
        }
        return col + row * cols;
    }

    // ---------------------------------------------------------------- bytes (StageCodec)

    /** The 176x220 layout: 2 bits a tile, 4 tiles a byte, the first tile in the lowest bits. */
    static CollisionGrid unpack2Bit(byte[] packed, int cols, int rows) {
        int n = cols * rows;
        if (packed.length != (n + 3) / 4) {
            throw new IllegalArgumentException("collision of " + cols + " x " + rows + " tiles needs " + (n + 3) / 4 + " bytes, has " + packed.length);
        }
        byte[] codes = new byte[n];
        for (int i = 0; i < n; i++) {
            codes[i] = (byte) ((packed[i >> 2] >> ((i & 3) << 1)) & 3);
        }
        CollisionGrid g = new CollisionGrid(cols, rows, codes);
        if ((n & 3) != 0) {
            g.padding = (packed[packed.length - 1] & 0xFF) >> ((n & 3) << 1);
        }
        return g;
    }

    byte[] pack2Bit() {
        int n = codes.length;
        byte[] packed = new byte[(n + 3) / 4];
        for (int i = 0; i < n; i++) {
            int c = codes[i] & 0xFF;
            if (c > 3) {
                throw new IllegalStateException("tile " + (i % Math.max(1, cols)) + "," + (i / Math.max(1, cols)) + " has collision code " + c
                        + ": a 176x220 stage holds only 0-3");
            }
            packed[i >> 2] |= (byte) (c << ((i & 3) << 1));
        }
        if ((n & 3) != 0) {
            packed[packed.length - 1] |= (byte) (padding << ((n & 3) << 1));
        }
        return packed;
    }

    /** The 240x320 layout: one byte a tile, code - 1. */
    static CollisionGrid fromBytes(byte[] bytes, int cols, int rows) {
        if (bytes.length != cols * rows) {
            throw new IllegalArgumentException("collision of " + cols + " x " + rows + " tiles needs " + cols * rows + " bytes, has " + bytes.length);
        }
        byte[] codes = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            codes[i] = (byte) (bytes[i] + 1);
        }
        return new CollisionGrid(cols, rows, codes);
    }

    byte[] toBytes() {
        byte[] b = new byte[codes.length];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) (codes[i] - 1);
        }
        return b;
    }
}
