package unleashed.hdart;

import java.io.File;

/**
 * The game's logo for the launcher's main menu, taken at run time from the player's own 240x320 jar (the widest
 * frame of its title sprite), never shipped. Used by the PC and the Android launcher.
 */
public final class TitleLogo {
    public final int[] argb;
    public final int width, height;

    private TitleLogo(int[] argb, int width, int height) {
        this.argb = argb;
        this.width = width;
        this.height = height;
    }

    /** The logo from {@code jar}, or null without it or if it can't be read. */
    public static TitleLogo load(File jar) {
        if (jar == null || !jar.isFile()) return null;
        try {
            HdPacks p = new HdPacks(HdPacks.fileSource(jar));
            SpriteView title = HdArt.decode(p.entry(HdPacks.UI, 1));
            if (title == null) return null;
            // the widest frame (the others are whole title screens, too tall for the menu's picture)
            int best = -1;
            float bestAspect = 0;
            for (int f = 0; f < title.frameCount(); f++) {
                int[] b = title.frameBounds(f, 0, 0, 0);
                if (b == null) continue;
                int w = b[2] - b[0], h = b[3] - b[1];
                if (w <= 0 || h <= 0) continue;
                float aspect = w / (float) h;
                if (aspect > bestAspect) {
                    best = f;
                    bestAspect = aspect;
                }
            }
            if (best < 0) return null;
            int[] box = title.frameBounds(best, 0, 0, 0);
            int[] argb = title.renderFrame(best, 0, 0, 0, 0, box);
            int w = box[2] - box[0], h = box[3] - box[1];
            if (argb == null || argb.length < w * h) return null;
            return new TitleLogo(argb, w, h);
        } catch (Exception | LinkageError e) {
            System.err.println("title picture: not available (" + e + ")");
            return null;
        }
    }
}
