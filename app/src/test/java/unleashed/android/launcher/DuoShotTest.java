package unleashed.android.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import unleashed.android.duo.GameStatus;

/** Renders the second screen (Retroid Pocket Duo bottom screen, 1080x1240) to PNG. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class DuoShotTest {
    void shot(DuoView v, String name, int w, int h) throws Exception {
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        String dir = System.getProperty("shots.dir", "build/launcher-shots");
        new File(dir).mkdirs();
        try (FileOutputStream o = new FileOutputStream(dir + "/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    @Test
    public void screens() throws Exception {
        DuoView v = new DuoView(RuntimeEnvironment.getApplication());
        GameStatus.clear();
        shot(v, "duo-waiting", 1080, 1240);
        // a made-up stage map (not game data): a few platforms
        int mw = 160, mh = 40;
        int[] map = new int[mw * mh];
        for (int x = 0; x < mw; x++) for (int y = 30 + (x / 20) % 3; y < mh; y++) map[y * mw + x] = 0xFF2A6AD0;
        GameStatus.map = map;
        GameStatus.mapWidth = mw;
        GameStatus.mapHeight = mh;
        GameStatus.stageWidth = 6400;
        GameStatus.stageHeight = 1600;
        GameStatus.playerX = 1800;
        GameStatus.playerY = 1100;
        GameStatus.stageName = "Lv1 - Chun-nan";
        GameStatus.timeMs = 24850;
        GameStatus.rings = 42;
        GameStatus.lives = 3;
        GameStatus.active = true;
        shot(v, "duo-stage", 1080, 1240);
        GameStatus.clear();
    }
}
