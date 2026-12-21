package unleashed.android.launcher;

import static unleashed.launcher.Ui.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import unleashed.android.duo.GameStatus;
import unleashed.launcher.Ui;

/**
 * The second screen's picture (Retroid Pocket Duo bottom screen), in the same game-menu style as
 * the launcher: the stage's name, a live map with the player's position, and time, rings and lives.
 * Drawn with the shared launcher's Ui (unleashed.launcher) and this package's AndroidGfx; shown by unleashed.android.duo.DuoScreen.
 */
public final class DuoView extends View {
    private final Ui ui = new Ui();
    private final AndroidGfx gfx;
    private Bitmap frame, mapBitmap;
    private Canvas frameCanvas;
    private int[] mapSource;
    private final Paint sharp = new Paint();

    public DuoView(Context ctx) {
        super(ctx);
        gfx = new AndroidGfx(ctx.getAssets());
        sharp.setFilterBitmap(false);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int fh = 270, fw = Math.max(1, Math.round(270f * w / h));
        if (frame == null || frame.getWidth() != fw || frame.getHeight() != fh) {
            frame = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
            frameCanvas = new Canvas(frame);
        }
        float scale = fh / 540f;
        gfx.begin(frameCanvas, scale);
        ui.begin(gfx, fw / scale, h / 540f);
        draw();
        ui.end();
        gfx.end();
        canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, w, h), sharp);
        postInvalidateOnAnimation();
    }

    private void draw() {
        float W = ui.vw;
        ui.rect(0, 0, W, 540, rgb(K_NIGHT));
        // a few drifting sparks, like the launcher's sky
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < 24; i++) {
            float sx = (i * 97 % 100) / 100f * W;
            float sy = 540 - ((now / 1000f * (16 + i % 5 * 6) + i * 53) % 580);
            ui.rect(sx, sy, 4, 4, rgba(i % 3 == 0 ? K_TEXT_Y : K_PALE, 160));
        }
        boolean active = GameStatus.active;
        // header bar with the stage's name
        String name = active && GameStatus.stageName != null ? GameStatus.stageName.toUpperCase() : "SONIC UNLEASHED";
        bar(-10, 10, W + 20, 46);
        ui.outlined(F_BOLD, 16, (W - ui.textW(F_BOLD, 16, name, 1)) / 2, 24, rgb(K_TEXT_Y), name, 1, 2, 0x000000);

        // the map, framed like the game's panels
        float mx = 24, my = 76, mw = W - 48, mh = 540 - 76 - 120;
        ui.rect(mx - 4, my - 4, mw + 8, mh + 8, rgb(K_NAVY));
        ui.rect(mx, my, mw, mh, rgb(0x0A0C5A));
        if (active) drawMap(mx, my, mw, mh, now);
        else {
            String a = "THE MAP SHOWS UP", b = "WHEN A STAGE STARTS";
            ui.outlined(F_BOLD, 16, (W - ui.textW(F_BOLD, 16, a, 1)) / 2, my + mh / 2 - 26, rgb(0xFFFFFF), a, 1, 2, K_NAVY);
            ui.outlined(F_BOLD, 16, (W - ui.textW(F_BOLD, 16, b, 1)) / 2, my + mh / 2 + 4, rgb(0xFFFFFF), b, 1, 2, K_NAVY);
        }

        // time, rings, lives in azure bars along the bottom
        float by = 540 - 100, bw = (W - 48 - 32) / 3;
        String[] k = {"TIME", "RINGS", "LIVES"};
        long t = GameStatus.timeMs;
        String[] v = {
            active ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", t / 60000, t / 1000 % 60, t / 10 % 100) : "-",
            active ? String.valueOf(GameStatus.rings) : "-",
            active ? String.valueOf(GameStatus.lives) : "-",
        };
        for (int i = 0; i < 3; i++) {
            float x = 24 + i * (bw + 16);
            bar(x, by, bw, 76);
            ui.outlined(F_BOLD, 16, x + 14, by + 10, rgb(K_TEXT_Y), k[i], 1, 2, 0x000000);
            float fs = ui.textW(F_BOLD, 32, v[i], 1) <= bw - 28 ? 32 : 16; // the time may need the small size
            ui.outlined(F_BOLD, fs, x + 14, by + (fs == 32 ? 34 : 44), rgb(0xFFFFFF), v[i], 1, 2, K_NAVY);
        }
    }

    /** Least size of one stage tile on the map, in frame pixels (thinner would drop platforms). */
    static final float MIN_TILE = 4;

    private void drawMap(float x, float y, float w, float h, long now) {
        int[] src = GameStatus.map;
        int sw = GameStatus.mapWidth, sh = GameStatus.mapHeight;
        int stW = GameStatus.stageWidth, stH = GameStatus.stageHeight;
        float sx = x, sy = y, dw = w, dh = h;
        boolean scrolls = false;
        if (src != null && sw > 0 && sh > 0 && src.length >= sw * sh) {
            if (src != mapSource) {
                mapBitmap = Bitmap.createBitmap(src, sw, sh, Bitmap.Config.ARGB_8888);
                mapSource = src;
            }
            // The whole stage if a tile stays big enough; otherwise the whole height (if it fits)
            // with the map scrolling sideways to keep the player in the middle.
            float sc = Math.min(h / sh, Math.max(Math.min(w / sw, h / sh), MIN_TILE));
            dw = sw * sc;
            dh = sh * sc;
            sy = y + (h - dh) / 2;
            if (dw <= w) {
                sx = x + (w - dw) / 2;
            } else {
                scrolls = true;
                float px = stW > 0 ? dw * GameStatus.playerX / stW : 0;
                sx = x - Math.max(0, Math.min(dw - w, px - w / 2));
            }
            ui.clip(x, y, w, h);
            gfx.canvas().drawBitmap(mapBitmap, new Rect(0, 0, sw, sh),
                    new Rect(Math.round(sx), Math.round(sy), Math.round(sx + dw), Math.round(sy + dh)), sharp);
            ui.noclip();
        }
        if (stW > 0 && stH > 0) {
            float px = sx + dw * GameStatus.playerX / stW, py = sy + dh * GameStatus.playerY / stH;
            boolean blink = (now / 250) % 2 == 0;
            ui.rect(px - 8, py - 8, 16, 16, rgb(K_NAVY));
            ui.rect(px - 6, py - 6, 12, 12, rgb(blink ? K_TEXT_Y : K_AZURE));
            if (scrolls) {
                // How far along the stage: a bar under the map.
                float f = Math.max(0, Math.min(1, GameStatus.playerX / (float) stW));
                ui.rect(x, y + h - 8, w, 8, rgba(K_NAVY, 200));
                ui.rect(x, y + h - 6, w * f, 4, rgb(K_TEXT_Y));
            }
        }
    }

    /** An azure bar like the game's (navy outline, light top edge, darker lower band). */
    private void bar(float x, float y, float w, float h) {
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(K_AZURE));
        ui.rect(x, y + h * 0.62f, w, h * 0.38f, rgb(K_AZURE_DK));
        ui.rect(x, y, w, 2, rgb(0xA9D6FD));
    }
}
