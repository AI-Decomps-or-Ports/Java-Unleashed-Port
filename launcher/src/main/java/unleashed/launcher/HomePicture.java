package unleashed.launcher;

import static unleashed.launcher.Ui.rgb;
import static unleashed.launcher.Ui.rgba;

import java.util.Calendar;

/**
 * The main menu's picture: a coast with a village, a windmill, a lighthouse and a boat, the port's own pixel art
 * drawn from code in whole launcher pixels (2 units each). It follows the device's clock: day, sunset or night.
 */
final class HomePicture {
    static final int DAY = 0, SUNSET = 1, NIGHT = 2;
    /** For tests and stills: DAY, SUNSET or NIGHT whatever the clock says; -1: the clock. */
    int fixed = -1;

    // sky (top to bottom), sea (top to bottom), far hills, near hills, grass, grass shade, rock, rock shade, wall, wall shade,
    // roof, roof shade, window, sun or moon, cloud, cloud shade
    private static final int[][] SKY = {
        {0x2C86E4, 0x4AA0F0, 0x74BEF8, 0xA2D8FE, 0xD2F0FF},
        {0x38287E, 0x733896, 0xC04E8C, 0xF2845C, 0xFFC46C},
        {0x040A2C, 0x08124A, 0x101F66, 0x1A3080, 0x284696},
    };
    private static final int[][] SEA = {{0x2A86D8, 0x1C70C4, 0x1259A8}, {0x9A4A8A, 0x6E3884, 0x4A2A74}, {0x16307C, 0x102464, 0x0A184C}};
    private static final int[][] LAND = {
        // far, near, grass, grass shade, rock, rock shade, wall, wall shade, roof, roof shade, window, cloud, cloud shade
        {0x9CC4EA, 0x74A6D8, 0x56CC5E, 0x34A24C, 0xC89258, 0x9C6C40, 0xF8FCFF, 0xC6D6EC, 0xEC7A40, 0xBC562C, 0x3C78C0, 0xFFFFFF, 0xDCEEFC},
        {0x8A4690, 0x633580, 0x4C9A62, 0x30704E, 0xA0685A, 0x74484C, 0xFFDCBC, 0xD49E9C, 0xC25440, 0x8C3838, 0xFFE884, 0xFFB08C, 0xD8748C},
        {0x1C2E74, 0x14225C, 0x1E5A54, 0x144244, 0x3A3A5C, 0x282848, 0x8494C4, 0x5E6CA0, 0x6A3A5C, 0x4A2848, 0xFFE070, 0x2C4288, 0x203270},
    };

    private final Launcher l;
    private Ui ui;
    private float ox, oy;
    private int w, h;
    private long now;
    private int time;

    HomePicture(Launcher l) {
        this.l = l;
    }

    /** Day from 7, sunset from 17, night from 20, and the early light from 5. */
    static int timeOf(int hour) {
        return hour >= 7 && hour < 17 ? DAY : hour >= 17 && hour < 20 || hour == 5 || hour == 6 ? SUNSET : NIGHT;
    }

    /** Draws the picture in the box (whole launcher pixels: even units); what sticks out is cut by the caller's clip. */
    void draw(float x, float y, float width, float height) {
        ui = l.ui;
        ox = x;
        oy = y;
        w = (int) (width / 2);
        h = (int) (height / 2);
        now = l.platform.uptimeMillis();
        time = fixed >= 0 ? fixed : timeOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        int[] c = LAND[time];
        int horizon = h * 6 / 10;
        sky(horizon);
        int sunX = w * 64 / 100, sunY = time == SUNSET ? horizon - 6 : 17;
        if (time == NIGHT) {
            disc(sunX, sunY, 8, 0xDCE8FF);
            disc(sunX + 4, sunY - 3, 7, 0x08124A); // a crescent
        } else {
            disc(sunX, sunY, 11, time == DAY ? 0xBCE6FF : 0xFFB064);
            disc(sunX, sunY, 8, time == DAY ? 0xFFF4A8 : 0xFFF0A0);
        }
        clouds(c);
        hills(horizon, 11, 0.071f, 0.4f, c[0]);
        hills(horizon, 7, 0.113f, 2.1f, c[1]);
        sea(horizon, sunX);
        boat(horizon, c);
        lighthouse(horizon, c);
        headland(horizon, c);
    }

    private void sky(int horizon) {
        int[] s = SKY[time];
        int band = (horizon + s.length - 1) / s.length;
        for (int i = 0; i < s.length; i++) {
            px(0, i * band, w, band, s[i]);
            // the bands meet in a row of dots
            if (i > 0) for (int x = i % 2 * 2; x < w; x += 4) px(x, i * band - 1, 2, 1, s[i]);
        }
        if (time != NIGHT) return;
        for (int i = 0; i < 44; i++) {
            if (i % 4 == 0 && (now / 500 + i) % 3 == 0) continue; // a few twinkle
            px(hash(i, 5) % Math.max(1, w), hash(i, 9) % Math.max(1, horizon - 12), 1, 1, i % 5 == 0 ? 0xFDF24C : 0xD6E6FF);
        }
    }

    private void clouds(int[] c) {
        int[][] all = {{0, 9, 1}, {90, 19, 0}, {170, 5, 0}, {230, 14, 1}};
        for (int[] k : all) {
            int span = w + 60, x = (int) ((k[0] + now / (k[2] == 1 ? 260 : 420)) % span) - 40, y = k[1];
            int big = k[2] * 8;
            px(x + 7, y, 9 + big, 2, c[11]);
            px(x + 3, y + 2, 18 + big, 2, c[11]);
            px(x, y + 4, 26 + big, 2, c[11]);
            px(x + 2, y + 6, 21 + big, 1, c[12]);
        }
    }

    private void hills(int horizon, int high, float f, float at, int colour) {
        for (int x = 0; x < w; x += 2) {
            double k = Math.sin(x * f + at) * 0.55 + Math.sin(x * f * 2.3 + at * 3) * 0.3 + 0.75;
            int t = Math.max(1, (int) Math.round(high * k * 0.7));
            px(x, horizon - t, 2, t, colour);
        }
    }

    private void sea(int horizon, int sunX) {
        int[] s = SEA[time];
        int band = (h - horizon + s.length - 1) / s.length;
        for (int i = 0; i < s.length; i++) px(0, horizon + i * band, w, band, s[i]);
        int light = time == DAY ? 0x9CDCFF : time == SUNSET ? 0xFFB87C : 0x5C80CC;
        int beat = (int) (now / 450);
        for (int i = 0; i < 26; i++) {
            if ((hash(i, 21) + beat) % 3 == 0) continue;
            px(hash(i, 23) % Math.max(1, w), horizon + 2 + hash(i, 27) % Math.max(1, h - horizon - 3), 3 + i % 3, 1, light);
        }
        // the sun's (or the moon's) path on the water
        int bright = time == DAY ? 0xE4F8FF : time == SUNSET ? 0xFFF0A0 : 0xDCE8FF;
        for (int y = 0; y < h - horizon; y += 2) {
            int half = 2 + y / 4 + (hash(y, beat) % 3);
            px(sunX - half, horizon + y, half * 2, 1, bright);
        }
    }

    /** A small sail boat that rocks on the waves and crosses slowly. */
    private void boat(int horizon, int[] c) {
        int x = (int) ((w * 0.5f + now / 700) % (w + 24)) - 12, y = horizon + 7 + (int) ((now / 700) & 1);
        for (int i = 0; i < 5; i++) px(x + 5, y - 10 + i * 2, 1 + i, 2, c[6]);
        for (int i = 0; i < 4; i++) px(x + 3 - i / 2, y - 8 + i * 2, 1 + i / 2, 2, c[7]);
        px(x + 4, y - 11, 1, 11, c[9]);
        px(x, y, 11, 1, c[8]);
        px(x + 1, y + 1, 9, 1, c[9]);
    }

    private void lighthouse(int horizon, int[] c) {
        int x = w - 17, base = horizon + 5;
        // the rock it stands on
        px(x - 9, base + 2, 26, h, c[5]);
        px(x - 6, base, 23, 2, c[4]);
        px(x - 12, base + 5, 29, h, c[5]);
        px(x - 11, base + 5, 8, 2, c[4]);
        px(x - 4, base - 1, 20, 1, c[2]);
        int top = base - 25;
        if (time == NIGHT) {
            // the lamp's beam, sweeping
            int phase = (int) (now / 220 % 12);
            int len = phase < 6 ? 14 + phase * 9 : 14 + (11 - phase) * 9;
            for (int i = 0; i < len; i += 2) raw(x - 2 - i, top + 1 - i / 14, 2, 2 + i / 7, rgba(0xFFF0A0, Math.max(20, 110 - i)));
        }
        for (int i = 0; i < 4; i++) { // the tower: stripes, wider at the foot
            int g = i / 2;
            px(x - 2 - g, top + 4 + i * 5, 6 + 2 * g, 5, i % 2 == 0 ? c[6] : c[8]);
            px(x + 2 + g, top + 4 + i * 5, 2, 5, i % 2 == 0 ? c[7] : c[9]);
        }
        px(x - 4, top + 3, 10, 1, c[9]);
        px(x - 2, top, 6, 3, time == DAY ? 0xBCE6FF : 0xFFF0A0);
        px(x - 3, top - 1, 8, 1, c[8]);
        px(x - 1, top - 3, 4, 2, c[8]);
    }

    /** The ground's height over the horizon at {@code x} on the headland (the left), 0 past its end. */
    private int ground(int x) {
        float end = w * 0.46f;
        if (x >= end) return -h;
        float k = x / end;
        return Math.round(15 - 13 * k * k + 2 * (float) Math.sin(x * 0.19f)) - (k > 0.88f ? (int) ((k - 0.88f) * 120) : 0);
    }

    private void headland(int horizon, int[] c) {
        for (int x = 0; x < w * 0.46f; x += 2) {
            int y = horizon - ground(x);
            px(x, y, 2, h - y, c[4]);
            px(x, y + 9 + hash(x, 3) % 4, 2, h, c[5]);
            px(x, y, 2, 3 + hash(x, 7) % 3, c[2]);
            px(x, y + 3, 2, 1 + hash(x, 9) % 2, c[3]);
        }
        house(horizon, 4, 11, 9, c);
        house(horizon, 47, 12, 8, c);
        house(horizon, 17, 9, 12, c);
        house(horizon, 60, 9, 6, c);
        windmill(horizon, 36, c);
        // bushes
        for (int i = 0; i < 5; i++) {
            int x = new int[] {0, 14, 28, 45, 70}[i], y = horizon - ground(x);
            px(x, y - 2, 5, 3, c[3]);
            px(x + 1, y - 3, 3, 1, c[2]);
        }
    }

    private void house(int horizon, int x, int hw, int hh, int[] c) {
        int base = horizon - Math.min(ground(x), ground(x + hw - 1)) + 1, y = base - hh;
        if (ground(x + hw) <= 0) return; // no room on a narrow picture
        px(x, y, hw, hh, c[6]);
        px(x + hw - 3, y, 3, hh, c[7]);
        px(x - 1, y - 1, hw + 2, 1, c[9]);
        px(x, y - 3, hw, 2, c[8]);
        px(x + 2, y - 4, hw - 4, 1, c[8]);
        px(x + 2, y + 2, 2, 2, c[10]);
        if (hw > 10) px(x + 6, y + 2, 2, 2, c[10]);
        px(x + hw / 2 - 1, base - 4, 2, 4, c[9]);
    }

    private void windmill(int horizon, int x, int[] c) {
        int base = horizon - ground(x) + 1, top = base - 17;
        for (int i = 0; i < 3; i++) {
            px(x - 3 - i, top + i * 6, 7 + 2 * i, 6, c[6]);
            px(x + 2 + i / 2, top + i * 6, 2 + (i + 1) / 2, 6, c[7]);
        }
        px(x - 4, top - 2, 9, 2, c[8]);
        px(x - 2, top - 4, 5, 2, c[8]);
        px(x - 1, base - 5, 3, 5, c[9]);
        px(x, top + 7, 1, 2, c[10]);
        // four sails turning, a step at a time
        double turn = (now / 120 % 48) * Math.PI / 24;
        int cx = x, cy = top;
        for (int k = 0; k < 4; k++) {
            double a = turn + k * Math.PI / 2, cos = Math.cos(a), sin = Math.sin(a);
            for (int r = 1; r <= 13; r++) {
                int sx = cx + (int) Math.round(cos * r), sy = cy + (int) Math.round(sin * r);
                if (r >= 4) {
                    for (int o = 1; o <= 3; o++) {
                        px(cx + (int) Math.round(cos * r - sin * o), cy + (int) Math.round(sin * r + cos * o), 1, 1, o == 3 ? c[7] : c[6]);
                    }
                }
                px(sx, sy, 1, 1, c[9]);
            }
        }
        px(cx - 1, cy - 1, 2, 2, c[9]);
    }

    private void disc(int cx, int cy, int r, int colour) {
        for (int y = -r; y < r; y++) {
            int half = (int) Math.round(Math.sqrt(r * r - (y + 0.5) * (y + 0.5)));
            if (half > 0) px(cx - half, cy + y, half * 2, 1, colour);
        }
    }

    /** A rectangle in launcher pixels, cut to the picture. */
    private void px(int x, int y, int pw, int ph, int colour) {
        raw(x, y, pw, ph, rgb(colour));
    }

    private void raw(int x, int y, int pw, int ph, int argb) {
        int x1 = Math.min(w, x + pw), y1 = Math.min(h, y + ph);
        x = Math.max(0, x);
        y = Math.max(0, y);
        if (x1 > x && y1 > y) ui.rect(ox + x * 2, oy + y * 2, (x1 - x) * 2, (y1 - y) * 2, argb);
    }

    private static int hash(int a, int b) {
        int n = a * 73856093 ^ b * 19349663;
        n ^= n >>> 13;
        n *= 0x5bd1e995;
        n ^= n >>> 15;
        return n & 0x7fffffff;
    }
}
