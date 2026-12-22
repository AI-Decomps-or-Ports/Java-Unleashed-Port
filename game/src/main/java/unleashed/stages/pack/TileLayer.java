package unleashed.stages.pack;

/**
 * One tile layer of a stage (docs/STAGE-FORMAT.md, "Layers"): a grid of tile numbers into the
 * stage's tileset, each with flip flags. Layer 0 is the background (drawn wrapping, scrolled by the
 * game slower than the ground), layer 1 the ground the collision grid belongs to. Row-major: tile
 * (col, row) is at {@code col + row * cols}.
 */
public final class TileLayer {
    /** Tile number of an empty cell (nothing drawn). */
    public static final int EMPTY = 255;
    /** Flip flag bits (Entity.TILE_FLIP_X / _Y). */
    public static final int FLIP_X = 1, FLIP_Y = 2;

    private int cols, rows;
    private byte[] tiles, flags;
    /** Bytes of the header entry after cols and rows (none in either jar), kept as they were. */
    byte[] headerExtra = new byte[0];

    /** A layer of {@code cols} x {@code rows} empty tiles. */
    public TileLayer(int cols, int rows) {
        checkSize(cols, rows);
        this.cols = cols;
        this.rows = rows;
        this.tiles = new byte[cols * rows];
        this.flags = new byte[cols * rows];
        java.util.Arrays.fill(tiles, (byte) EMPTY);
    }

    /** A layer over copies of {@code tiles} and {@code flags} (each cols x rows). */
    public TileLayer(int cols, int rows, byte[] tiles, byte[] flags) {
        checkSize(cols, rows);
        if (tiles.length != cols * rows || flags.length != cols * rows) {
            throw new IllegalArgumentException("layer " + cols + " x " + rows + " needs " + cols * rows + " tiles and flags, got "
                    + tiles.length + " and " + flags.length);
        }
        this.cols = cols;
        this.rows = rows;
        this.tiles = tiles.clone();
        this.flags = flags.clone();
    }

    private static void checkSize(int cols, int rows) {
        if (cols < 0 || rows < 0 || cols > 0xFFFF || rows > 0xFFFF) {
            throw new IllegalArgumentException("layer size " + cols + " x " + rows);
        }
    }

    public int cols() {
        return cols;
    }

    public int rows() {
        return rows;
    }

    /** The tile number at (col, row): 0-254, or {@link #EMPTY}. */
    public int tile(int col, int row) {
        return tiles[index(col, row)] & 0xFF;
    }

    /** The flip flags at (col, row) ({@link #FLIP_X}, {@link #FLIP_Y}; other bits kept as read). */
    public int flags(int col, int row) {
        return flags[index(col, row)] & 0xFF;
    }

    public void setTile(int col, int row, int tile) {
        tiles[index(col, row)] = (byte) checkByte(tile);
    }

    public void setFlags(int col, int row, int flip) {
        flags[index(col, row)] = (byte) checkByte(flip);
    }

    /** A copy of the tile numbers (row-major). */
    public byte[] tiles() {
        return tiles.clone();
    }

    /** A copy of the flip flags (row-major). */
    public byte[] flagBytes() {
        return flags.clone();
    }

    /** The same layer at a new size: the old tiles kept from the top left, new cells empty. */
    public void resize(int newCols, int newRows) {
        checkSize(newCols, newRows);
        byte[] t = new byte[newCols * newRows];
        byte[] f = new byte[newCols * newRows];
        java.util.Arrays.fill(t, (byte) EMPTY);
        for (int r = 0; r < Math.min(rows, newRows); r++) {
            System.arraycopy(tiles, r * cols, t, r * newCols, Math.min(cols, newCols));
            System.arraycopy(flags, r * cols, f, r * newCols, Math.min(cols, newCols));
        }
        cols = newCols;
        rows = newRows;
        tiles = t;
        flags = f;
    }

    /** A deep copy. */
    public TileLayer copy() {
        TileLayer c = new TileLayer(cols, rows, tiles, flags);
        c.headerExtra = headerExtra.clone();
        return c;
    }

    private int index(int col, int row) {
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            throw new IndexOutOfBoundsException("tile " + col + "," + row + " outside " + cols + " x " + rows);
        }
        return col + row * cols;
    }

    private static int checkByte(int v) {
        if (v < 0 || v > 255) {
            throw new IllegalArgumentException("not a byte: " + v);
        }
        return v;
    }

    // ---------------------------------------------------------------- bytes (StageCodec)

    byte[] headerBytes() {
        byte[] h = new byte[4 + headerExtra.length];
        h[0] = (byte) cols;
        h[1] = (byte) (cols >> 8);
        h[2] = (byte) rows;
        h[3] = (byte) (rows >> 8);
        System.arraycopy(headerExtra, 0, h, 4, headerExtra.length);
        return h;
    }

    byte[] rawTiles() {
        return tiles;
    }

    byte[] rawFlags() {
        return flags;
    }
}
