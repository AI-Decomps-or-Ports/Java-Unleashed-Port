package unleashed.advance.physics;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import unleashed.advance.stage.CollisionMap;

/**
 * Debug tool: renders a synthetic map and a player's path to a PNG in /tmp, so trajectories can be
 * looked at. Layer-0-only solid is grey-blue, layer-1-only is grey-red, both layers dark grey,
 * TOP_ONLY green. Trail: red = on the ground, blue = in the air, yellow = homing, magenta = boost.
 * Every 30th frame gets a white tick.
 */
public final class TrailPng {
    public static final class Point {
        final int x, y; final int color;
        Point(int x, int y, int color) { this.x = x; this.y = y; this.color = color; }
    }

    private final List<Point> points = new ArrayList<>();
    private int frame;

    /** Records the player's centre this frame. */
    public void record(Player p) {
        int c;
        switch (p.state()) {
            case HOMING: c = 0xffff00; break;
            case BOOST: c = 0xff00ff; break;
            default: c = p.isOnGround() ? 0xff2020 : 0x3070ff; break;
        }
        if (frame++ % 30 == 0) c = 0xffffff;
        points.add(new Point(p.centerX(), p.centerY(), c));
    }

    /** Writes /tmp/&lt;name&gt;.png cropped to the box around the trail plus a margin, scaled 2x. */
    public File write(CollisionMap map, String name) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (Point p : points) {
            minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
            minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y);
        }
        int m = 48;
        minX = Math.max(0, minX - m); minY = Math.max(0, minY - m);
        maxX = Math.min(map.width() - 1, maxX + m); maxY = Math.min(map.height() - 1, maxY + m);
        int w = maxX - minX + 1, h = maxY - minY + 1, s = 2;
        BufferedImage img = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = map.solid(minX + x, minY + y, 0), b = map.solid(minX + x, minY + y, 1);
                int c = 0x101820;
                if (a == CollisionMap.TOP_ONLY || b == CollisionMap.TOP_ONLY) c = 0x30a040;
                else if (a == CollisionMap.SOLID && b == CollisionMap.SOLID) c = 0x606060;
                else if (a == CollisionMap.SOLID) c = 0x506080;
                else if (b == CollisionMap.SOLID) c = 0x805050;
                fill(img, x * s, y * s, s, c);
            }
        }
        for (Point p : points) {
            int x = (p.x - minX) * s, y = (p.y - minY) * s;
            if (x >= 0 && y >= 0 && x < w * s - 1 && y < h * s - 1) fill(img, x, y, 2, p.color);
        }
        File f = new File(System.getProperty("java.io.tmpdir"), name + ".png"); // /tmp on Linux, the temp folder on Windows
        try {
            ImageIO.write(img, "png", f);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return f;
    }

    private static void fill(BufferedImage img, int x, int y, int s, int c) {
        for (int j = 0; j < s; j++) for (int i = 0; i < s; i++) img.setRGB(x + i, y + j, c);
    }
}
