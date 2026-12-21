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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import unleashed.android.duo.GameStatus;
import unleashed.android.duo.StatusBridge;
import unleashed.port.StageStatus;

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

    /**
     * The live path: a made-up stage status (hills, a slope, floating platforms; not game data) goes
     * through the bridge the game reports to, and the second screen draws what it filled in.
     */
    @Test
    public void liveStatus() throws Exception {
        GameStatus.clear();
        int tw = 400, th = 40;
        byte[] col = new byte[(tw * th + 3) / 4];
        for (int x = 0; x < tw; x++) {
            int ground = 30 - (int) Math.round(4 * Math.sin(x / 25.0));
            for (int y = 0; y < th; y++) {
                int code = y >= ground ? 1 : (y == 18 && x % 60 < 20 && x > 40) ? 2 : 0;
                int i = x + y * tw;
                col[i / 4] |= (byte) (code << ((i % 4) * 2));
            }
        }
        StageStatus st = new StageStatus();
        st.active = true;
        st.stageIndex = 0;
        st.stageName = "Stage name";
        st.timeMs = 83450;
        st.rings = 17;
        st.lives = 4;
        st.collision = col;
        st.collisionWidth = tw;
        st.collisionHeight = th;
        st.collisionSerial = 1;
        st.stageWidth = tw * 16;
        st.stageHeight = th * 16;
        st.playerX = 120 * 16;
        st.playerY = 26 * 16;
        new StatusBridge().onStageStatus(st);
        assertTrue(GameStatus.active);
        assertEquals(400, GameStatus.mapWidth);
        assertEquals(40, GameStatus.mapHeight);
        assertEquals(17, GameStatus.rings);
        assertEquals(0, GameStatus.map[0]); // sky is clear
        assertEquals(StatusBridge.SOLID, GameStatus.map[39 * 400 + 5]);
        shot(new DuoView(RuntimeEnvironment.getApplication()), "duo-live", 1080, 1240);
        GameStatus.clear();
    }
}
