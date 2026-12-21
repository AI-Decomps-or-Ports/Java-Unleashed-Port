package unleashed.desktop;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;

/**
 * Draws every animation frame of one of the original sprites onto a sheet, one animation per
 * row, for finding animation numbers. The sheet shows game art, so it goes under /tmp only.
 *
 * <pre>
 * desktop sprite-sheet --jar game.jar --pack /7 --entry 0 [--palette 0] [--from 0] [--to 999] [--out /tmp/sheet.png]
 * </pre>
 */
final class SpriteSheet {
    private SpriteSheet() {}

    static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null, pack = "/7", out = "/tmp/sprite-sheet.png";
        int entry = 0, palette = 0, from = 0, to = 999, cell = 64;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar": case "--data": jar = args[++i]; break;
                case "--pack": pack = args[++i]; break;
                case "--entry": entry = Integer.parseInt(args[++i]); break;
                case "--palette": palette = Integer.parseInt(args[++i]); break;
                case "--from": from = Integer.parseInt(args[++i]); break;
                case "--to": to = Integer.parseInt(args[++i]); break;
                case "--cell": cell = Integer.parseInt(args[++i]); break;
                case "--out": out = args[++i]; break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        File f = new File(out).getCanonicalFile();
        if (!f.getPath().startsWith("/tmp/")) {
            throw new IllegalArgumentException("sprite sheets contain game art: --out must be under /tmp");
        }
        f.getParentFile().mkdirs();
        GameData.installPath(new File(jar));
        OriginalSprite s = OriginalSprite.load(Pack.open(pack).entry(entry), 1 << palette);
        s.setPalette(palette);
        int anims = Math.min(s.animCount() - 1, to);
        int maxFrames = 1;
        for (int a = from; a <= anims; a++) {
            maxFrames = Math.max(maxFrames, s.aframeCount(a));
        }
        int rows = anims - from + 1, cols = Math.min(maxFrames, 16);
        int w = 40 + cols * cell, h = rows * cell;
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(0x506070);
        g.fillRect(0, 0, w, h);
        for (int a = from; a <= anims; a++) {
            int row = a - from;
            g.setColor((row & 1) == 0 ? 0x506070 : 0x5A6A7A);
            g.fillRect(0, row * cell, w, cell);
            for (int fr = 0; fr < Math.min(cols, s.aframeCount(a)); fr++) {
                g.setClip(40 + fr * cell, row * cell, cell, cell);
                s.paintAFrame(g, a, fr, 40 + fr * cell + cell / 2, row * cell + cell * 3 / 4, 0);
                g.setClip(0, 0, w, h);
            }
        }
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        bi.setRGB(0, 0, w, h, px, 0, w);
        Graphics2D g2 = bi.createGraphics();
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        for (int a = from; a <= anims; a++) {
            int row = a - from;
            g2.setColor(Color.WHITE);
            g2.drawString(a + " (" + s.aframeCount(a) + ")", 2, row * cell + 12);
            g2.setColor(new Color(255, 255, 255, 60));
            g2.drawLine(40, row * cell + cell * 3 / 4, w, row * cell + cell * 3 / 4);
        }
        ImageIO.write(bi, "png", f);
        System.out.println("wrote " + f + " (" + (anims + 1) + " animations)");
    }
}
