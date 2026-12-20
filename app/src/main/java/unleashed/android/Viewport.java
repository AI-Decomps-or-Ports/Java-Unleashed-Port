package unleashed.android;

/**
 * Where the game's frame goes on the screen (plain Java, unit-tested): as tall as the screen
 * (or as wide, if a wide frame would not fit), keeping the pixels square, centred.
 */
public final class Viewport {
    public final int left;
    public final int top;
    public final int width;
    public final int height;

    public Viewport(int left, int top, int width, int height) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
    }

    /**
     * @param integerScale use the largest whole-number scale that fits (sharpest pixels, may leave
     *     borders); falls back to the plain fit when even 1x does not fit
     */
    public static Viewport fit(int viewWidth, int viewHeight, int gameWidth, int gameHeight, boolean integerScale) {
        if (viewWidth <= 0 || viewHeight <= 0 || gameWidth <= 0 || gameHeight <= 0) {
            return new Viewport(0, 0, 0, 0);
        }
        double scale = Math.min((double) viewHeight / gameHeight, (double) viewWidth / gameWidth);
        int w;
        int h;
        if (integerScale && scale >= 1.0) {
            int s = (int) Math.floor(scale);
            w = gameWidth * s;
            h = gameHeight * s;
        } else {
            w = (int) Math.round(gameWidth * scale);
            h = (int) Math.round(gameHeight * scale);
            w = Math.min(w, viewWidth);
            h = Math.min(h, viewHeight);
        }
        return new Viewport((viewWidth - w) / 2, (viewHeight - h) / 2, w, h);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Viewport)) {
            return false;
        }
        Viewport v = (Viewport) o;
        return v.left == left && v.top == top && v.width == width && v.height == height;
    }

    @Override
    public int hashCode() {
        return ((left * 31 + top) * 31 + width) * 31 + height;
    }

    @Override
    public String toString() {
        return "Viewport[" + left + "," + top + " " + width + "x" + height + "]";
    }
}
