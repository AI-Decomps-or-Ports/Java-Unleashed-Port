package unleashed.desktop;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import unleashed.port.StageStatus;

/**
 * {@code --status}: listens to {@link StageStatus} like the Android second screen does, prints a
 * line when it changes from active to not or the other way and about twice a second while
 * active, and saves each new stage's collision map as a solid / empty picture
 * ({@code <out>/status-map-<serial>.png}; made from game data, so keep it out of the repository).
 * It also prints a "status event" line on every update where the stage, the lives or the level clock
 * changes in a way a test checks for (lives up or down, the clock going back: the stage started
 * again), not tied to the real time, so on the fixed clock the same script gives the same lines.
 */
final class StatusLog implements StageStatus.Listener {
    private final File outDir;
    private long lastPrintNanos;
    private boolean wasActive;
    private int savedSerial = -1;
    private long updates;
    private int lastStage = Integer.MIN_VALUE;
    private int lastLives = -1;
    private long lastTimeMs = -1;

    StatusLog(File outDir) {
        this.outDir = outDir;
    }

    @Override
    public void onStageStatus(StageStatus s) {
        updates++;
        if (s.active) {
            String why = (s.stageIndex != lastStage ? " stage" : "") + (s.lives != lastLives ? " lives" : "")
                    + (s.stageIndex == lastStage && s.timeMs < lastTimeMs ? " clock-back" : "");
            if (!why.isEmpty()) {
                System.out.printf(Locale.ROOT, "status event%s #%d stage=%d time=%d rings=%d lives=%d player=%d,%d%n",
                        why, updates, s.stageIndex, s.timeMs, s.rings, s.lives, s.playerX, s.playerY);
            }
            lastStage = s.stageIndex;
            lastLives = s.lives;
            lastTimeMs = s.timeMs;
        }
        long now = System.nanoTime();
        if (s.active != wasActive || (s.active && now - lastPrintNanos > 500_000_000L)) {
            lastPrintNanos = now;
            wasActive = s.active;
            System.out.printf(Locale.ROOT, "status #%d active=%s stage=%d \"%s\" time=%d rings=%d lives=%d player=%d,%d stage=%dx%d map=%dx%d#%d%n",
                    updates, s.active, s.stageIndex, s.stageName, s.timeMs, s.rings, s.lives, s.playerX, s.playerY,
                    s.stageWidth, s.stageHeight, s.collisionWidth, s.collisionHeight, s.collisionSerial);
        }
        if (s.active && s.collisionSerial != savedSerial) {
            savedSerial = s.collisionSerial;
            BufferedImage img = new BufferedImage(s.collisionWidth, s.collisionHeight, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < s.collisionHeight; y++) {
                for (int x = 0; x < s.collisionWidth; x++) {
                    int c = s.tile(x, y);
                    img.setRGB(x, y, c == 0 ? 0x0A0C5A : c == 1 ? 0x2A6AD0 : 0x8FD3FF);
                }
            }
            try {
                ImageIO.write(img, "png", new File(outDir, "status-map-" + s.collisionSerial + ".png"));
            } catch (IOException e) {
                System.err.println("status map: " + e);
            }
        }
    }
}
