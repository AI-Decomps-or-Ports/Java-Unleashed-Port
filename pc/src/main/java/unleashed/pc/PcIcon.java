package unleashed.pc;

import java.awt.Image;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The window icon: original pixel art drawn here (no game or SEGA art): the launcher's night sky
 * with its column of light, in an azure frame with a navy outline.
 */
final class PcIcon {
    private PcIcon() {}

    /** The icon at 16 x 16 "pixels" scaled by whole numbers to {@code size}. */
    static BufferedImage image(int size) {
        String[] art = {
            "NNNNNNNNNNNNNNNN",
            "NAAAAAAAAAAAAAAN",
            "NAkkkkkLLkkkkkAN",
            "NAkkkkLWWLkkkkAN",
            "NAvvkkLWWLkkyvAN",
            "NAvvvvLWWLvvvvAN",
            "NAvvvLWWWWLvvvAN",
            "NAVVVLWWWWLVVVAN",
            "NAVVVLWWWWLVVVAN",
            "NAvvvLWWWWLvvvAN",
            "NAvpvvLWWLvvvvAN",
            "NAvvvvLWWLvvpvAN",
            "NAkkkkLWWLkkkkAN",
            "NAkkkkkLLkkkkkAN",
            "NAAAAAAAAAAAAAAN",
            "NNNNNNNNNNNNNNNN",
        };
        int k = Math.max(1, size / 16);
        BufferedImage img = new BufferedImage(16 * k, 16 * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c;
                switch (art[y].charAt(x)) {
                    case 'N': c = 0xFF020662; break;
                    case 'A': c = 0xFF03A1FB; break;
                    case 'k': c = 0xFF0A0C5A; break;
                    case 'v': c = 0xFF301088; break;
                    case 'V': c = 0xFF4830B0; break;
                    case 'L': c = 0xFFA898F8; break;
                    case 'W': c = 0xFFF4F0FF; break;
                    case 'y': c = 0xFFFDF24C; break;
                    case 'p': c = 0xFFB4EDFF; break;
                    default: c = 0; break;
                }
                for (int dy = 0; dy < k; dy++)
                    for (int dx = 0; dx < k; dx++) img.setRGB(x * k + dx, y * k + dy, c);
            }
        }
        return img;
    }

    static void apply(Window w) {
        List<Image> icons = new ArrayList<>();
        for (int s : new int[] {16, 32, 48, 64, 128, 256}) icons.add(image(s));
        w.setIconImages(icons);
    }
}
