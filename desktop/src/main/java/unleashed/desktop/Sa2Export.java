package unleashed.desktop;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StagePath;

/**
 * Exports one Advance stage in a neutral form (tiles, collision, paths, objects) for outside
 * converters.
 *
 * <pre>
 * desktop sa2-export --jar game.jar (--level n | --stage description.json) --out dir
 * </pre>
 * Writes into {@code dir} (a git-ignored build folder or /tmp; the files are the player's own game
 * data, made at build time, and must never be committed):
 * <ul>
 * <li>{@code fg.png}: the stage layer (layer 1), whole stage, RGBA (transparent where nothing is drawn);</li>
 * <li>{@code bg.png}: the background layer (layer 0) over its own repeat width x the stage height;</li>
 * <li>{@code coll0.bin}, {@code coll1.bin}: one byte per pixel, row-major, 0 empty, 1 solid, 2 top only
 *     (CollisionMap values), for the Advance layers 0 and 1;</li>
 * <li>{@code stage.txt}: line-based description: {@code stage}, {@code object} and {@code path} lines
 *     (format in {@link #writeText}).</li>
 * </ul>
 */
public final class Sa2Export {
    private Sa2Export() {}

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null;
        String out = null;
        String stageFile = null;
        int level = 0;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar":
                case "--data": jar = args[++i]; break;
                case "--level": level = Integer.parseInt(args[++i]); break;
                case "--out": out = args[++i]; break;
                case "--stage": stageFile = args[++i]; break; // a stage description (docs/STAGE-FORMAT.md)
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (jar == null || out == null) {
            throw new IllegalArgumentException("usage: sa2-export --jar game.jar --level n --out dir");
        }
        File outDir = new File(out);
        outDir.mkdirs();
        GameData.installPath(new File(jar));
        Stage stage;
        if (stageFile != null) {
            String text = new String(java.nio.file.Files.readAllBytes(new File(stageFile).toPath()), StandardCharsets.UTF_8);
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> root = (java.util.Map<String, Object>) unleashed.advance.stage.Json.parse(text);
            stage = StageLoader.load(unleashed.advance.stage.StageDescription.toLevel(root));
        } else {
            stage = StageLoader.load(level);
        }
        int w = stage.width(), h = stage.height();
        ImageIO.write(renderLayer(stage, 1, w, h), "png", new File(outDir, "fg.png"));
        int bgw = backgroundRepeatWidth(stage, h);
        ImageIO.write(renderLayer(stage, 0, bgw, h), "png", new File(outDir, "bg.png"));
        CollisionMap map = stage.collision();
        for (int layer = 0; layer < 2; layer++) {
            byte[] px = new byte[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    px[x + y * w] = (byte) map.solid(x, y, layer);
                }
            }
            try (OutputStream o = new FileOutputStream(new File(outDir, "coll" + layer + ".bin"))) {
                o.write(px);
            }
        }
        writeText(stage, bgw, new File(outDir, "stage.txt"));
        writeSprites(stage, new File(outDir, "sprites"));
        System.out.printf(Locale.ROOT, "exported level %d \"%s\" %dx%d (background repeat %d px), %d objects, %d scripted paths to %s%n",
                stage.levelIndex(), stage.name(), w, h, bgw, stage.objects().size(), stage.scriptedPaths().size(), outDir);
    }

    /**
     * Draws a layer twice, over black and over white, and keeps a pixel only where both agree,
     * so pixels the tiles do not cover come out transparent.
     */
    static BufferedImage renderLayer(Stage stage, int layer, int w, int h) {
        int[] a = draw(stage, layer, w, h, 0x000000);
        int[] b = draw(stage, layer, w, h, 0xFFFFFF);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            px[i] = (a[i] & 0xFFFFFF) == (b[i] & 0xFFFFFF) ? 0xFF000000 | a[i] : 0;
        }
        img.setRGB(0, 0, w, h, px, 0, w);
        return img;
    }

    private static int[] draw(Stage stage, int layer, int w, int h, int fill) {
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, w, h);
        stage.drawLayer(g, layer, 0, 0, w, h);
        if (layer == 1) {
            drawStatics(g, stage);
        }
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        return px;
    }

    /**
     * Static original sprites that Advance 2 has nothing for are baked into the stage layer:
     * decorations (vines, arrow signs, the END sign, pillar marks) and the checkpoint posts, in
     * their first frame, as the runner draws them (sprite pack /7, entry = original kind).
     */
    static void drawStatics(Graphics g, Stage stage) {
        Pack objects;
        try {
            objects = Pack.open("/7");
        } catch (IOException e) {
            return;
        }
        java.util.Map<Integer, OriginalSprite> cache = new java.util.HashMap<>();
        for (StageObject o : stage.objects()) {
            if (o.kind != StageObject.Kind.DECORATION && o.kind != StageObject.Kind.CHECKPOINT) {
                continue;
            }
            int kind = o.originalKind;
            if (!bakesOriginalKind(kind) || kind >= objects.size()) {
                continue;
            }
            OriginalSprite s = cache.get(kind);
            if (s == null && !cache.containsKey(kind)) {
                try {
                    byte[] data = objects.entry(kind);
                    if (data.length > 0) {
                        s = OriginalSprite.load(data, 1);
                        s.setPalette(0);
                    }
                } catch (RuntimeException e) {
                    s = null;
                }
                cache.put(kind, s);
            }
            if (s == null) {
                continue;
            }
            int anim = Math.max(0, o.originalAnim);
            if (anim >= s.animCount()) {
                anim = 0;
            }
            if (s.animCount() > 0 && s.aframeCount(anim) > 0) {
                s.paintAFrame(g, anim, 0, o.x, o.y, o.originalFlip ? 1 : 0);
            }
        }
    }

    /**
     * Whether drawStatics may bake an object of this original record kind: a sprite of pack /7
     * (1..41) that the original's level loader creates an actor for
     * ({@link StageObject#originalCreatesActor}); kinds it creates nothing for (2, 3, 21, 29, 35,
     * 41) never show in the game.
     */
    static boolean bakesOriginalKind(int kind) {
        return kind > 0 && kind < 42 && StageObject.originalCreatesActor(kind);
    }

    /** Original sprite kinds whose animations the SA2 build may draw instead of Advance 2's. */
    static final int[] SPRITE_KINDS = {1, 4, 6, 7, 10, 12, 13, 26, 27, 37, 38, 39};

    /**
     * Every animation frame of the object sprites the stage uses (SPRITE_KINDS), for the SA2
     * build's Java-sprite objects: sprites/k&lt;kind&gt;_a&lt;anim&gt;.png (frames side by side, RGBA) and
     * sprites/sprites.txt: {@code frame <kind> <anim> <index> <x in strip> <width> <height>
     * <originX> <originY> <ms>}, origin = where the object's point is inside the frame.
     */
    static void writeSprites(Stage stage, File dir) throws IOException {
        dir.mkdirs();
        java.util.Set<Integer> used = new java.util.TreeSet<>();
        for (StageObject o : stage.objects()) {
            for (int k : SPRITE_KINDS) {
                if (o.originalKind == k) used.add(k);
            }
        }
        Pack objects = Pack.open("/7");
        try (PrintWriter p = new PrintWriter(new File(dir, "sprites.txt"), StandardCharsets.UTF_8.name())) {
            for (int kind : used) {
                if (kind >= objects.size()) continue;
                byte[] data = objects.entry(kind);
                if (data.length == 0) continue;
                OriginalSprite s = OriginalSprite.load(data, 1);
                s.setPalette(0);
                int[] b = new int[4];
                for (int anim = 0; anim < s.animCount(); anim++) {
                    int n = s.aframeCount(anim);
                    if (n == 0) continue;
                    int[][] bounds = new int[n][];
                    int total = 0, maxH = 1;
                    for (int f = 0; f < n; f++) {
                        s.aframeBounds(anim, f, 0, b);
                        bounds[f] = b.clone();
                        int w = Math.max(1, b[2] - b[0]), h = Math.max(1, b[3] - b[1]);
                        total += w;
                        maxH = Math.max(maxH, h);
                    }
                    int[] black = drawStrip(s, anim, bounds, total, maxH, 0x000000);
                    int[] white = drawStrip(s, anim, bounds, total, maxH, 0xFFFFFF);
                    BufferedImage img = new BufferedImage(total, maxH, BufferedImage.TYPE_INT_ARGB);
                    for (int i = 0; i < black.length; i++) {
                        black[i] = (black[i] & 0xFFFFFF) == (white[i] & 0xFFFFFF) ? 0xFF000000 | black[i] : 0;
                    }
                    img.setRGB(0, 0, total, maxH, black, 0, total);
                    ImageIO.write(img, "png", new File(dir, "k" + kind + "_a" + anim + ".png"));
                    int x = 0;
                    for (int f = 0; f < n; f++) {
                        int w = Math.max(1, bounds[f][2] - bounds[f][0]), h = Math.max(1, bounds[f][3] - bounds[f][1]);
                        p.printf(Locale.ROOT, "frame %d %d %d %d %d %d %d %d %d%n", kind, anim, f, x, w, h, -bounds[f][0], -bounds[f][1],
                                s.aframeTimeMs(anim, f));
                        x += w;
                    }
                }
            }
        }
    }

    private static int[] drawStrip(OriginalSprite s, int anim, int[][] bounds, int w, int h, int fill) {
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, w, h);
        int x = 0;
        for (int f = 0; f < bounds.length; f++) {
            int fw = Math.max(1, bounds[f][2] - bounds[f][0]);
            g.setClip(x, 0, fw, h);
            s.paintAFrame(g, anim, f, x - bounds[f][0], -bounds[f][1], 0);
            x += fw;
        }
        g.setClip(0, 0, w, h);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        return px;
    }

    /** The background layer repeats in x; finds its period (a multiple of 16 px, at most 1024). */
    static int backgroundRepeatWidth(Stage stage, int h) {
        int probe = 1024 + 1024;
        int[] px = draw(stage, 0, probe, h, 0x000000);
        for (int p = 16; p <= 1024; p += 16) {
            boolean same = true;
            for (int y = 0; y < h && same; y++) {
                for (int x = 0; x + p < probe && same; x++) {
                    if (px[x + y * probe] != px[x + p + y * probe]) {
                        same = false;
                    }
                }
            }
            if (same) {
                return p;
            }
        }
        return 1024;
    }

    /**
     * stage.txt lines, fields separated by spaces:
     * <pre>
     * stage &lt;level&gt; &lt;width&gt; &lt;height&gt; &lt;bg repeat width&gt; &lt;music id&gt; &lt;name with _ for spaces&gt;
     * object &lt;KIND&gt; &lt;x&gt; &lt;y&gt; &lt;originalKind&gt; &lt;originalAnim&gt; &lt;flip 0/1&gt; &lt;boxX&gt; &lt;boxY&gt; &lt;boxW&gt; &lt;boxH&gt; &lt;param count&gt; params...
     * path &lt;scripted|ground&gt; &lt;behavior&gt; &lt;original flags&gt; &lt;point count&gt; x,y,segflags ...
     * </pre>
     */
    static void writeText(Stage stage, int bgw, File f) throws IOException {
        try (PrintWriter p = new PrintWriter(f, StandardCharsets.UTF_8.name())) {
            p.printf(Locale.ROOT, "stage %d %d %d %d %d %s%n", stage.levelIndex(), stage.width(), stage.height(), bgw,
                    stage.musicId(), stage.name().replace(' ', '_'));
            for (StageObject o : stage.objects()) {
                StringBuilder sb = new StringBuilder();
                sb.append(String.format(Locale.ROOT, "object %s %d %d %d %d %d %d %d %d %d %d", o.kind.name(), o.x, o.y,
                        o.originalKind, o.originalAnim, o.originalFlip ? 1 : 0, o.boxX, o.boxY, o.boxW, o.boxH,
                        o.params.length));
                for (int v : o.params) {
                    sb.append(' ').append(v);
                }
                p.println(sb);
            }
            writePaths(p, "scripted", stage.scriptedPaths());
            writePaths(p, "ground", stage.groundPaths());
        }
    }

    private static void writePaths(PrintWriter p, String tag, java.util.List<StagePath> paths) {
        for (StagePath sp : paths) {
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.ROOT, "path %s %d %d %d", tag, sp.behavior, sp.originalPathFlags, sp.xs.length));
            for (int i = 0; i < sp.xs.length; i++) {
                int sf = sp.segmentFlags != null && i < sp.segmentFlags.length ? sp.segmentFlags[i] : 0;
                sb.append(' ').append(sp.xs[i]).append(',').append(sp.ys[i]).append(',').append(sf);
            }
            p.println(sb);
        }
    }
}
