package unleashed.android.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * The stage editor's LOADING screen (EditorActivity), shown while a thread of its own reads the game's files,
 * opens the stage and decodes its art: the editor's dark blue, "LOADING THE EDITOR" in the launcher's pixel
 * font at a whole-number size (never smoothed), and three blocks that fill in turn so it's plainly alive.
 * It draws nothing heavy: the UI thread stays free (no "isn't responding" while the editor loads).
 */
final class EditorLoadingView extends View {
    static final String TEXT = "LOADING THE EDITOR";
    private final Paint text = new Paint(), box = new Paint();

    EditorLoadingView(Context c) {
        super(c);
        Typeface f;
        try {
            f = Typeface.createFromAsset(c.getAssets(), "fonts/Silkscreen-Regular.ttf");
        } catch (RuntimeException e) {
            f = Typeface.DEFAULT_BOLD;
        }
        text.setTypeface(f);
        text.setAntiAlias(false);
        text.setFilterBitmap(false);
        text.setColor(0xFFF8E000);
        text.setTextAlign(Paint.Align.CENTER);
        box.setAntiAlias(false);
    }

    /** The pixel size: the screen's height in 270-line units, whole. */
    int scale() {
        return Math.max(1, getHeight() / 270);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(0xFF10101A);
        int k = scale();
        text.setTextSize(8 * k);
        int cy = h / 2;
        c.drawText(TEXT, w / 2f, cy, text);
        int step = (int) (SystemClock.uptimeMillis() / 300 % 4);
        int size = 4 * k, gap = 4 * k, x0 = w / 2 - (3 * size + 2 * gap) / 2, y0 = cy + 8 * k;
        for (int i = 0; i < 3; i++) {
            box.setColor(i < step ? 0xFFF8E000 : 0xFF2A3A7A);
            c.drawRect(x0 + i * (size + gap), y0, x0 + i * (size + gap) + size, y0 + size, box);
        }
        postInvalidateDelayed(150);
    }
}
