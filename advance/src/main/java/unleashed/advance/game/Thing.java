package unleashed.advance.game;

import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.StageObject;

/** The live state of one stage object while a stage runs. Positions are Q8 stage pixels. */
final class Thing {
    final StageObject o;
    final int index;
    final OriginalSprite sprite;
    int x, y, prevX, prevY;
    int vx, vy;
    boolean alive = true, hidden;
    /** Kind-specific state and timers. */
    int state, timer, cooldown, dir;
    int anim, aframe, animTimer;
    boolean flip, holdLast;
    /** Platforms: the player stood on it last update (the original's attachedActor). */
    boolean contact;
    /** Touch box relative to (x, y) in px: x, y, w, h. */
    int bx, by, bw, bh;
    /** Platforms and crushers: the solid box in stage px this update (left, top, right, bottom), and how it moved. */
    int sl, st, sr, sb, moveX, moveY;
    /** Platforms: CollisionMap value of the box (TOP_ONLY or SOLID); 0 when not solid. */
    int solid;

    Thing(StageObject o, int index, OriginalSprite sprite) {
        this.o = o;
        this.index = index;
        this.sprite = sprite;
        x = prevX = o.x << 8;
        y = prevY = o.y << 8;
        flip = o.originalFlip;
        anim = Math.max(0, o.originalAnim);
        bx = o.boxX; by = o.boxY; bw = o.boxW; bh = o.boxH;
    }

    int px() { return x >> 8; }
    int py() { return y >> 8; }

    void setAnim(int a, boolean once) {
        if (a != anim) {
            anim = a;
            aframe = 0;
            animTimer = 0;
        }
        holdLast = once;
    }

    /** True once a play-once animation has shown its last frame for its whole time. */
    boolean animDone() {
        return sprite == null || (holdLast && aframe >= frames() - 1 && animTimer >= sprite.aframeTimeMs(anim, aframe) * 3);
    }

    int frames() {
        return sprite == null || anim < 0 ? 1 : Math.max(1, sprite.aframeCount(anim));
    }

    /** Advances the animation by one 60 Hz update (the original's frame times). */
    void animate() {
        if (sprite == null || anim < 0) return;
        int n = frames();
        animTimer += 50; // thirds of a ms: 1000/60 ms
        int dur = Math.max(1, sprite.aframeTimeMs(anim, aframe)) * 3;
        if (n <= 1 && !holdLast) {
            if (animTimer > dur) animTimer = dur;
            return;
        }
        while (animTimer >= dur) {
            if (aframe + 1 >= n) {
                if (holdLast) {
                    animTimer = dur;
                    return;
                }
                aframe = 0;
            } else {
                aframe++;
            }
            animTimer -= dur;
            dur = Math.max(1, sprite.aframeTimeMs(anim, aframe)) * 3;
        }
    }

    /** Whether box (l, t, w, h) in stage px touches this thing's touch box (grown by {@code grow}). */
    boolean touches(int l, int t, int w, int h, int grow) {
        int ox = px() + bx - grow, oy = py() + by - grow;
        int ow = bw + 2 * grow, oh = bh + 2 * grow;
        return l < ox + ow && l + w > ox && t < oy + oh && t + h > oy;
    }

    /** Sets the touch box from the sprite frame now shown (first collision rect, else its bounds). */
    void boxFromFrame(int[] tmp) {
        if (sprite == null || anim < 0) return;
        int f = Math.min(aframe, frames() - 1);
        int fl = flip ? 1 : 0;
        if (sprite.aframeRectCount(anim, f) > 0) {
            sprite.aframeRect(anim, f, 0, fl, tmp);
            bx = tmp[0]; by = tmp[1]; bw = tmp[2]; bh = tmp[3];
        } else {
            sprite.aframeBounds(anim, f, fl, tmp);
            if (tmp[2] >= tmp[0] && tmp[0] != Integer.MAX_VALUE) {
                bx = tmp[0]; by = tmp[1]; bw = tmp[2] - tmp[0] + 1; bh = tmp[3] - tmp[1] + 1;
            }
        }
    }
}
