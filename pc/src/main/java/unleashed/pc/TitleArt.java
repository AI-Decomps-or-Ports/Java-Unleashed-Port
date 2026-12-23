package unleashed.pc;

import java.awt.image.BufferedImage;
import java.io.File;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;
import unleashed.hdart.SpriteView;

/**
 * The main menu's title picture: the game's logo, taken at runtime from the player's own 240x320 jar
 * (the widest frame of its title sprite), never shipped. Null without that jar or if it can't be read; the menu then shows its
 * own picture alone.
 */
final class TitleArt {
    private TitleArt() {}

    static BufferedImage load(File jar) {
        if (jar == null || !jar.isFile()) return null;
        try {
            HdPacks p = new HdPacks(HdPacks.fileSource(jar));
            SpriteView title = HdArt.decode(p.entry(HdPacks.UI, 1));
            if (title == null) return null;
            // the logo: the widest frame (the others are whole title screens, too tall for the menu's title area)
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
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, w, h, argb, 0, w);
            return img;
        } catch (Exception | LinkageError e) {
            System.err.println("title picture: not available (" + e + ")");
            return null;
        }
    }
}
