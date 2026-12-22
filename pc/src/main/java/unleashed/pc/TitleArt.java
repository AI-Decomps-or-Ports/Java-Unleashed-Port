package unleashed.pc;

import java.awt.image.BufferedImage;
import java.io.File;
import unleashed.hdart.TitleLogo;

/** The main menu's title picture as a PC image: {@link TitleLogo}, from the player's own 240x320 jar, never shipped. */
final class TitleArt {
    private TitleArt() {}

    /** Null without that jar or if it can't be read; the menu then shows its own lettering. */
    static BufferedImage load(File jar) {
        TitleLogo l = TitleLogo.load(jar);
        if (l == null) return null;
        BufferedImage img = new BufferedImage(l.width, l.height, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, l.width, l.height, l.argb, 0, l.width);
        return img;
    }
}
