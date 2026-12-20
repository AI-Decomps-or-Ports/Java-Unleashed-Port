package unleashed.advance.game;

/**
 * Sonic Advance / Rush style camera, in stage pixels (top-left of the view). Horizontally it looks
 * ahead in the direction of the speed (up to a quarter of the view, more on wide screens, eased so
 * it never jumps); vertically it lags: on the ground it follows the feet at up to 6 px per frame
 * (faster when the player is fast), in the air only once the player leaves a band around the
 * centre. Looking up or crouching pans after a short hold. The view stays inside the stage and
 * inside the current camera region, at any view width.
 */
final class Camera {
    int x, y;            // view's top-left
    int prevX, prevY;    // after the previous update (for interpolation)
    int viewW, viewH;
    private int lead;    // look-ahead, Q8 px
    private int panY;    // look up / down offset, px
    private int stageW, stageH;
    /** Camera region bounds (min x, min y, max x, max y of the view's area), or null for the whole stage. */
    int[] region;

    Camera(int stageW, int stageH) {
        this.stageW = stageW;
        this.stageH = stageH;
    }

    void setView(int w, int h) {
        viewW = w;
        viewH = h;
    }

    /** Puts the camera on the player at once (start, respawn). */
    void snap(int px, int py, boolean facingLeft) {
        lead = (facingLeft ? -maxLead() : maxLead()) << 7; // half the look-ahead
        panY = 0;
        x = targetX(px);
        y = py - viewH * 3 / 5;
        clamp();
        prevX = x;
        prevY = y;
    }

    /**
     * Largest look-ahead: three eighths of the view (66 px on the original 176-pixel screen, 198 at
     * 528), so at the 10 px per update boost at least about 15 updates (a quarter second) of track
     * are visible ahead on the narrow screen and half a second on the wide one.
     */
    private int maxLead() {
        return Math.max(24, viewW * 3 / 8);
    }

    private int targetX(int px) {
        return px + (lead >> 8) - viewW / 2;
    }

    /**
     * One update. (px, py) the player's feet; vx, vy its velocity Q8; lookUp / crouch held for
     * {@code holdFrames}.
     */
    void update(int px, int py, int vx, int vy, boolean onGround, int look, int lookFrames) {
        prevX = x;
        prevY = y;
        // look-ahead: SA2 eases the offset toward a value proportional to the speed
        int max = maxLead() << 8;
        int want = Math.max(-max, Math.min(max, vx * 16));
        // speeding up (boost, dash panels): reach the new look-ahead twice as fast as when it shrinks
        boolean growing = Math.abs(want) > Math.abs(lead) && (want ^ lead) >= 0 || lead == 0;
        lead += (want - lead) / (growing ? 12 : 24);
        int tx = targetX(px);
        int dx = tx - x;
        int maxStep = Math.max(16, Math.abs(vx >> 8) + 6);
        x += Math.max(-maxStep, Math.min(maxStep, dx));
        // vertical
        int wantPan = 0;
        if (look != 0 && lookFrames > 45) wantPan = look * viewH / 3;
        panY += Integer.signum(wantPan - panY) * Math.min(2, Math.abs(wantPan - panY));
        int center = py - viewH * 3 / 5 + panY; // feet a little below the middle
        int dy = center - y;
        int step;
        if (onGround) {
            step = Math.max(6, Math.abs(vy >> 8) + 2);
        } else {
            int band = 32;
            if (Math.abs(dy) <= band) dy = 0;
            else dy -= Integer.signum(dy) * band;
            step = Math.max(6, Math.abs(vy >> 8) + 2);
        }
        y += Math.max(-step, Math.min(step, dy));
        clamp();
    }

    private void clamp() {
        int minX = 0, minY = 0, maxX = stageW - viewW, maxY = stageH - viewH;
        if (region != null) {
            minX = Math.max(minX, region[0]);
            minY = Math.max(minY, region[1]);
            maxX = Math.min(maxX, region[2] - viewW);
            maxY = Math.min(maxY, region[3] - viewH);
        }
        if (maxX < minX) x = (minX + maxX) / 2; else x = Math.max(minX, Math.min(maxX, x));
        if (maxY < minY) y = (minY + maxY) / 2; else y = Math.max(minY, Math.min(maxY, y));
    }

    /** Camera x/y alpha/256 of the way from the previous update to this one. */
    int ix(int alpha) {
        return prevX + ((x - prevX) * alpha >> 8);
    }

    int iy(int alpha) {
        return prevY + ((y - prevY) * alpha >> 8);
    }
}
