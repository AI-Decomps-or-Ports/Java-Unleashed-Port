package unleashed.desktop;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;
import unleashed.hdart.SpriteView;

/**
 * Extracts every image of the player's own 240x320 jar (Sonic Unleashed v1.2.5, "Mobile Java") into
 * a PRIVATE cache: sprites (modules, frames, animations, palettes), tilesets, the level layers drawn
 * as pictures, and the jar's loose PNGs. Shared by the main port (ART: MOBILE JAVA) and the
 * other tools. Uses the game's own Sprite decoder (the formats are the same
 * as v1.2.9's once the LZMA wrapping of each pack entry is removed).
 *
 * <pre>
 * desktop hd-art --jar game_240x320.jar [--out DIR] [--sheets DIR] [--classic game.jar]
 *   --out     cache folder (default ~/hd-art-cache/v125); must be outside every git checkout
 *   --sheets  contact sheets (default <temp>/hd-art/sheets)
 *   --classic the v1.2.9 jar, for the side-by-side numbers in mapping.tsv
 * </pre>
 *
 * Everything written contains game data: never commit it, never share it.
 */
final class HdArtExtract {
    private HdArtExtract() {}

    private static final String[] SPRITE_PACKS = {"2", "5", "7", "8", "9", "10", "11"};
    private static final int SHEET_W = 2048;

    static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null, classic = null;
        File out = new File(System.getProperty("user.home"), "hd-art-cache/v125");
        File sheets = new File(System.getProperty("java.io.tmpdir"), "hd-art/sheets");
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar": jar = args[++i]; break;
                case "--classic": classic = args[++i]; break;
                case "--out": out = new File(args[++i]); break;
                case "--sheets": sheets = new File(args[++i]); break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (jar == null) {
            throw new IllegalArgumentException("--jar <the 240x320 jar> is required");
        }
        out = out.getCanonicalFile();
        refuseGit(out);
        out.mkdirs();
        sheets.mkdirs();
        HdPacks hd = new HdPacks(HdPacks.fileSource(new File(jar)));
        HdArt.install(hd);
        HdPacks old = classic != null ? new HdPacks(HdPacks.fileSource(new File(classic))) : null;

        List<String> index = new ArrayList<String>();
        index.add("kind\tpack\tentry\tflag\tbytes\tmodules\tframes\taframes\tanims\tpalettes\tframe_w\tframe_h\tnote");
        writeText(new File(out, "README.txt"),
                "PRIVATE: images extracted from the player's own Sonic Unleashed 240x320 jar (v1.2.5).\n"
                + "Game data. Never commit, upload or share any file in this folder.\n"
                + "Made by: desktop hd-art (unleashed-port, branch art-hd).\n"
                + "Layout: sprites/p<pack>_e<entry>/{sprite.json,payload.bin,modules_pal<N>.png,frames/f<NNN>.png},\n"
                + "levels/p<NN>/{bg.png,fg.png,layers.json}, loose/*.png, index.tsv, mapping.tsv\n");

        Map<String, int[]> sizes = new HashMap<String, int[]>();
        for (String pack : SPRITE_PACKS) {
            int n = hd.size(pack);
            List<BufferedImage> sheetParts = new ArrayList<BufferedImage>();
            List<String> labels = new ArrayList<String>();
            for (int e = 0; e < n; e++) {
                byte[] p = hd.entry(pack, e);
                if (p.length < 8 || (p[0] & 0xFF) != 0xDF || p[1] != 0x05) {
                    index.add("data\t" + pack + "\t" + e + "\t" + hd.flag(pack, e) + "\t" + p.length + "\t\t\t\t\t\t\t\tnot a sprite (" + describeArray(p) + ")");
                    File dir = new File(out, "data");
                    dir.mkdirs();
                    write(new File(dir, "p" + pack + "_e" + e + ".bin"), p);
                    continue;
                }
                SpriteView v = HdArt.hdSprite(pack, e);
                if (v == null) {
                    index.add("error\t" + pack + "\t" + e + "\t\t" + p.length + "\t\t\t\t\t\t\t\tsprite did not load");
                    continue;
                }
                File dir = new File(out, "sprites/p" + pack + "_e" + e);
                dir.mkdirs();
                write(new File(dir, "payload.bin"), p);
                int[] med = exportSprite(v, dir, p);
                sizes.put(pack + "/" + e, med);
                int af = 0;
                for (int a = 0; a < v.animCount(); a++) {
                    af += v.aframeCount(a);
                }
                index.add("sprite\t" + pack + "\t" + e + "\t" + hd.flag(pack, e) + "\t" + p.length + "\t" + v.moduleCount() + "\t"
                        + v.frameCount() + "\t" + af + "\t" + v.animCount() + "\t" + v.paletteCount() + "\t" + med[0] + "\t" + med[1] + "\t");
                sheetParts.add(spriteStrip(v, pack + "/" + e));
            }
            writeSheet(new File(sheets, "pack" + pack + ".png"), sheetParts);
        }

        // Levels: the background (layer 0) and ground (layer 1) drawn whole, for reference only
        for (int lv = HdPacks.LEVEL_FIRST; lv <= HdPacks.LEVEL_LAST; lv++) {
            String pack = String.valueOf(lv);
            if (!hd.has(pack)) {
                continue;
            }
            int tileset = guessTileset(hd, lv);
            File dir = new File(out, "levels/p" + lv);
            dir.mkdirs();
            StringBuilder js = new StringBuilder("{\n");
            for (int layer = 0; layer < 2; layer++) {
                byte[] dims = hd.entry(pack, layer * 3);
                int w = s16(dims, 0), h = s16(dims, 2);
                byte[] ids = hd.entry(pack, layer * 3 + 1);
                byte[] attrs = hd.entry(pack, layer * 3 + 2);
                SpriteView ts = HdArt.hdSprite(String.valueOf(tileset), layer);
                int maxId = 0;
                for (byte b : ids) {
                    if ((b & 0xFF) != 255) {
                        maxId = Math.max(maxId, b & 0xFF);
                    }
                }
                js.append("  \"layer").append(layer).append("\": {\"cols\": ").append(w).append(", \"rows\": ").append(h)
                        .append(", \"tile\": 20, \"tileset\": ").append(tileset).append(", \"palette\": ").append(levelPalette(lv))
                        .append(", \"levelFlags\": ").append(LEVEL_FLAGS[lv - HdPacks.LEVEL_FIRST]).append(", \"tilesetEntry\": ").append(layer)
                        .append(", \"maxTileId\": ").append(maxId).append(", \"tilesetFrames\": ").append(ts == null ? 0 : ts.frameCount())
                        .append("},\n");
                if (ts != null) {
                    int own = Math.min(levelPalette(lv), Math.max(0, ts.paletteCount() - 1));
                    for (int pal = 0; pal < Math.max(1, Math.min(2, ts.paletteCount())); pal++) {
                        BufferedImage img = drawLayer(ts, w, h, ids, attrs, 20, pal, layer == 0);
                        // bg.png / fg.png use the level's own palette; the other one is kept as _palN
                        String name = (layer == 0 ? "bg" : "fg") + (pal == own ? "" : "_pal" + pal) + ".png";
                        ImageIO.write(img, "png", new File(dir, name));
                        if (layer == 0 && pal == own) {
                            ImageIO.write(img, "png", new File(sheets, "level" + lv + "_bg.png"));
                        }
                        if (layer == 1 && pal == own) {
                            ImageIO.write(shrink(img, 4), "png", new File(sheets, "level" + lv + "_fg_quarter.png"));
                        }
                    }
                }
            }
            byte[] actors = hd.entry(pack, 7);
            js.append("  \"actorBytes\": ").append(actors.length).append(", \"actorRecords\": ").append(countRecords(actors))
                    .append(", \"collisionBytes\": ").append(hd.entry(pack, 6).length).append("\n}\n");
            writeText(new File(dir, "layers.json"), js.toString());
            for (int k = 0; k < hd.size(pack); k++) {
                write(new File(dir, "entry" + k + ".bin"), hd.entry(pack, k));
            }
            index.add("level\t" + pack + "\t\t\t\t\t\t\t\t\t\t\ttileset " + tileset + ", " + countRecords(actors) + " actor records");
        }

        // Loose images in the jar (icon, M3G textures)
        File loose = new File(out, "loose");
        loose.mkdirs();
        for (String name : new String[] {"icon.png", "new.png", "zhonglou.png", "ZhuZi2.png", "rome.png"}) {
            byte[] b = hd.file(name);
            if (b != null) {
                write(new File(loose, name), b);
                index.add("png\t" + name + "\t\t\t" + b.length + "\t\t\t\t\t\t\t\tloose PNG");
            }
        }
        writeLines(new File(out, "index.tsv"), index);
        if (old != null) {
            writeLines(new File(out, "mapping.tsv"), mapping(hd, old, sizes));
        }
        System.out.println("hd-art: wrote " + out + " (private) and sheets in " + sheets);
    }

    // ---- sprites ----

    /** Writes sprite.json, the module atlases and every frame; returns the median frame size. */
    private static int[] exportSprite(SpriteView v, File dir, byte[] payload) throws IOException {
        File frames = new File(dir, "frames");
        frames.mkdirs();
        StringBuilder js = new StringBuilder();
        js.append("{\n  \"modules\": ").append(v.moduleCount()).append(",\n  \"palettes\": ").append(v.paletteCount())
                .append(",\n  \"frames\": [\n");
        List<Integer> ws = new ArrayList<Integer>(), hs = new ArrayList<Integer>();
        for (int f = 0; f < v.frameCount(); f++) {
            int[] box = v.frameBounds(f, 0, 0, 0);
            js.append("    {\"id\": ").append(f);
            if (box != null && box[2] > box[0] && box[3] > box[1]) {
                int[] px = v.renderFrame(f, 0, 0, 0, 0, box);
                BufferedImage img = toImage(px, box[2] - box[0], box[3] - box[1]);
                int[] crop = opaqueBox(img);
                if (crop != null) {
                    BufferedImage c = img.getSubimage(crop[0], crop[1], crop[2] - crop[0], crop[3] - crop[1]);
                    ImageIO.write(c, "png", new File(frames, String.format(Locale.ROOT, "f%03d.png", f)));
                    js.append(", \"x\": ").append(box[0] + crop[0]).append(", \"y\": ").append(box[1] + crop[1])
                            .append(", \"w\": ").append(crop[2] - crop[0]).append(", \"h\": ").append(crop[3] - crop[1]);
                    ws.add(crop[2] - crop[0]);
                    hs.add(crop[3] - crop[1]);
                }
            }
            js.append(", \"rects\": ").append(v.frameRectCount(f)).append("}").append(f + 1 < v.frameCount() ? ",\n" : "\n");
        }
        js.append("  ],\n  \"anims\": [\n");
        for (int a = 0; a < v.animCount(); a++) {
            js.append("    [");
            for (int k = 0; k < v.aframeCount(a); k++) {
                js.append(k == 0 ? "" : ", ").append("[").append(v.aframeFrame(a, k)).append(", ").append(v.aframeTime(a, k))
                        .append(", ").append(v.aframeX(a, k)).append(", ").append(v.aframeY(a, k)).append(", ")
                        .append(v.aframeFlags(a, k)).append("]");
            }
            js.append("]").append(a + 1 < v.animCount() ? ",\n" : "\n");
        }
        js.append("  ],\n  \"aframeFields\": [\"frame\", \"time40ms\", \"x\", \"y\", \"flags\"]\n}\n");
        writeText(new File(dir, "sprite.json"), js.toString());
        return new int[] {median(ws), median(hs)};
    }

    /** One strip per sprite for the pack sheet: its label, then every frame (palette 0), wrapped. */
    private static BufferedImage spriteStrip(SpriteView v, String label) {
        List<BufferedImage> imgs = new ArrayList<BufferedImage>();
        for (int f = 0; f < v.frameCount(); f++) {
            int[] box = v.frameBounds(f, 0, 0, 0);
            if (box == null || box[2] <= box[0] || box[3] <= box[1] || (long) (box[2] - box[0]) * (box[3] - box[1]) > 4_000_000) {
                imgs.add(null);
                continue;
            }
            imgs.add(toImage(v.renderFrame(f, 0, 0, 0, 0, box), box[2] - box[0], box[3] - box[1]));
        }
        int x = 0, y = 16, rowH = 0, total = 16;
        List<int[]> pos = new ArrayList<int[]>();
        for (BufferedImage im : imgs) {
            int w = im == null ? 8 : Math.min(SHEET_W - 4, im.getWidth()) + 4;
            int h = im == null ? 8 : im.getHeight() + 12;
            if (x + w > SHEET_W) {
                x = 0;
                y += rowH;
                rowH = 0;
            }
            pos.add(new int[] {x, y});
            x += w;
            rowH = Math.max(rowH, h);
        }
        total = y + rowH + 4;
        BufferedImage strip = new BufferedImage(SHEET_W, Math.max(total, 24), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = strip.createGraphics();
        g.setColor(new Color(0x40, 0x48, 0x58));
        g.fillRect(0, 0, strip.getWidth(), strip.getHeight());
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
        g.setColor(Color.YELLOW);
        g.drawString("v1.2.5 " + label + ": " + v.frameCount() + " frames, " + v.animCount() + " anims, " + v.paletteCount() + " palettes", 2, 12);
        for (int i = 0; i < imgs.size(); i++) {
            BufferedImage im = imgs.get(i);
            int[] p = pos.get(i);
            if (im != null) {
                g.drawImage(im, p[0], p[1], null);
                g.setColor(new Color(0xA0, 0xC0, 0xFF));
                g.drawString(String.valueOf(i), p[0], p[1] + im.getHeight() + 10);
            }
        }
        g.dispose();
        return strip;
    }

    private static void writeSheet(File f, List<BufferedImage> parts) throws IOException {
        int h = 0;
        for (BufferedImage p : parts) {
            h += p.getHeight();
        }
        if (h == 0) {
            return;
        }
        // Very tall packs are split into several files
        int maxH = 12000, n = 0, y = 0;
        BufferedImage sheet = null;
        Graphics2D g = null;
        for (BufferedImage p : parts) {
            if (sheet == null || y + p.getHeight() > maxH) {
                if (sheet != null) {
                    g.dispose();
                    ImageIO.write(sheet.getSubimage(0, 0, SHEET_W, y), "png", partName(f, n++));
                }
                sheet = new BufferedImage(SHEET_W, Math.max(maxH, p.getHeight()), BufferedImage.TYPE_INT_ARGB);
                g = sheet.createGraphics();
                y = 0;
            }
            g.drawImage(p, 0, y, null);
            y += p.getHeight();
        }
        g.dispose();
        ImageIO.write(sheet.getSubimage(0, 0, SHEET_W, y), "png", n == 0 ? f : partName(f, n));
    }

    private static File partName(File f, int n) {
        String name = f.getName().replace(".png", "");
        return new File(f.getParentFile(), name + (n == 0 ? "" : "_part" + (n + 1)) + ".png");
    }

    // ---- levels ----

    /**
     * The v1.2.5 game's own level table (read from its code, as v1.2.9's Game.stageTypeFlags): tileset
     * pack = 8 + (value & 0xFF); 0x100 = night (Werehog, tileset palette 1), 0x200 boss, 0x400 another
     * stage type. Levels are packs 12 + index.
     */
    static final int[] LEVEL_FLAGS = {0, 256, 0, 1025, 1, 513, 3, 259, 2, 258, 514};

    static int guessTileset(HdPacks hd, int level) {
        return 8 + (LEVEL_FLAGS[level - HdPacks.LEVEL_FIRST] & 0xFF);
    }

    static int levelPalette(int level) {
        return (LEVEL_FLAGS[level - HdPacks.LEVEL_FIRST] & 0x100) != 0 ? 1 : 0;
    }

    private static BufferedImage drawLayer(SpriteView ts, int cols, int rows, byte[] ids, byte[] attrs, int tile, int pal, boolean background) {
        BufferedImage img = new BufferedImage(cols * tile, rows * tile, BufferedImage.TYPE_INT_ARGB);
        Map<Integer, BufferedImage> cache = new HashMap<Integer, BufferedImage>();
        Map<Integer, int[]> boxes = new HashMap<Integer, int[]>();
        Graphics2D g = img.createGraphics();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = c + r * cols;
                if (i >= ids.length) {
                    continue;
                }
                int id = ids[i] & 0xFF;
                // a background layer (pal/layer 0) whose tileset has 256 tiles uses 255 for its last tile
                if ((id == 255 && !(background && ts.frameCount() > 255)) || id >= ts.frameCount()) {
                    continue;
                }
                int fl = attrs != null && i < attrs.length ? attrs[i] & 3 : 0;
                int key = id << 4 | fl;
                BufferedImage t = cache.get(key);
                if (!cache.containsKey(key)) {
                    int[] box = ts.frameBounds(id, (fl & 1) != 0 ? tile : 0, (fl & 2) != 0 ? tile : 0, fl);
                    if (box != null && box[2] > box[0] && box[3] > box[1]) {
                        t = toImage(ts.renderFrame(id, pal, (fl & 1) != 0 ? tile : 0, (fl & 2) != 0 ? tile : 0, fl, box),
                                box[2] - box[0], box[3] - box[1]);
                        boxes.put(key, box);
                    }
                    cache.put(key, t);
                }
                if (t != null) {
                    int[] box = boxes.get(key);
                    g.drawImage(t, c * tile + box[0], r * tile + box[1], null);
                }
            }
        }
        g.dispose();
        return img;
    }

    private static int countRecords(byte[] a) {
        int o = 0, n = 0;
        while (o < a.length) {
            o += 1 + 2 * (a[o] & 0xFF);
            n++;
        }
        return n;
    }

    // ---- mapping table ----

    private static List<String> mapping(HdPacks hd, HdPacks old, Map<String, int[]> sizes) throws IOException {
        List<String> rows = new ArrayList<String>();
        rows.add("pack\tentry\tv129_frames\tv125_frames\tv129_anims\tv125_anims\tanims_match\tv129_aframes\tv125_aframes\tsame_length_anims\tv129_frame_wh\tv125_frame_wh\tsize_ratio\tstatus");
        for (String pack : SPRITE_PACKS) {
            int n = Math.max(old.has(pack) ? old.size(pack) : 0, hd.size(pack));
            for (int e = 0; e < n; e++) {
                byte[] a = old.has(pack) && e < old.size(pack) ? old.entry(pack, e) : new byte[0];
                byte[] b = e < hd.size(pack) ? hd.entry(pack, e) : new byte[0];
                boolean sa = a.length > 18 && (a[0] & 0xFF) == 0xDF, sb = b.length > 18 && (b[0] & 0xFF) == 0xDF;
                if (!sa && !sb) {
                    continue;
                }
                SpriteView va = sa ? classicView(a) : null;
                SpriteView vb = sb ? HdArt.hdSprite(pack, e) : null;
                int[] wa = va != null ? medianSize(va) : null;
                int[] wb = sizes.get(pack + "/" + e);
                int aa = va == null ? 0 : va.animCount(), ab = vb == null ? 0 : vb.animCount();
                int same = 0;
                for (int k = 0; k < Math.min(aa, ab); k++) {
                    if (va.aframeCount(k) == vb.aframeCount(k)) {
                        same++;
                    }
                }
                String status;
                if (va == null || va.moduleCount() == 0) {
                    status = "ONLY IN 240x320";
                } else if (vb == null) {
                    status = "only in v1.2.9";
                } else if (aa == ab && aa > 0) {
                    status = same == aa ? "anims match" : "anims match by number; " + (aa - same) + " differ in length (time-matched)";
                } else if (aa > 0) {
                    status = "anim count differs: needs a table";
                } else {
                    status = va.frameCount() == vb.frameCount() ? "frames match by number" : "frame count differs";
                }
                rows.add(pack + "\t" + e + "\t" + (va == null ? 0 : va.frameCount()) + "\t" + (vb == null ? 0 : vb.frameCount())
                        + "\t" + aa + "\t" + ab + "\t" + (aa == ab) + "\t" + totalAFrames(va) + "\t" + totalAFrames(vb) + "\t" + same
                        + "\t" + (wa == null ? "" : wa[0] + "x" + wa[1]) + "\t" + (wb == null ? "" : wb[0] + "x" + wb[1])
                        + "\t" + (wa != null && wb != null && wa[1] > 0 ? String.format(Locale.ROOT, "%.2f", wb[1] / (double) wa[1]) : "")
                        + "\t" + status);
            }
        }
        return rows;
    }

    private static int totalAFrames(SpriteView v) {
        if (v == null) {
            return 0;
        }
        int n = 0;
        for (int a = 0; a < v.animCount(); a++) {
            n += v.aframeCount(a);
        }
        return n;
    }

    private static SpriteView classicView(byte[] payload) {
        return HdArt.decode(payload);
    }

    private static int[] medianSize(SpriteView v) {
        List<Integer> ws = new ArrayList<Integer>(), hs = new ArrayList<Integer>();
        for (int f = 0; f < v.frameCount(); f++) {
            int[] b = v.frameBounds(f, 0, 0, 0);
            if (b != null && b[2] > b[0]) {
                ws.add(b[2] - b[0]);
                hs.add(b[3] - b[1]);
            }
        }
        return new int[] {median(ws), median(hs)};
    }

    // ---- helpers ----

    private static String describeArray(byte[] p) {
        if (p.length == 0) {
            return "empty";
        }
        int d = p[0] & 0xFF;
        return "typed array? descriptor 0x" + Integer.toHexString(d) + ", " + p.length + " bytes";
    }

    private static BufferedImage toImage(int[] px, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, w, h, px, 0, w);
        return img;
    }

    private static BufferedImage shrink(BufferedImage src, int by) {
        int w = Math.max(1, src.getWidth() / by), h = Math.max(1, src.getHeight() / by);
        BufferedImage d = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = d.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR); // F-ART6: never smoothed
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return d;
    }

    private static int[] opaqueBox(BufferedImage img) {
        int x0 = img.getWidth(), y0 = img.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) >>> 24) != 0) {
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x);
                    y1 = Math.max(y1, y);
                }
            }
        }
        return x1 < 0 ? null : new int[] {x0, y0, x1 + 1, y1 + 1};
    }

    private static int median(List<Integer> v) {
        if (v.isEmpty()) {
            return 0;
        }
        List<Integer> s = new ArrayList<Integer>(v);
        java.util.Collections.sort(s);
        return s.get(s.size() / 2);
    }

    private static int s16(byte[] b, int at) {
        return (short) ((b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8);
    }

    private static void refuseGit(File dir) throws IOException {
        for (File d = dir; d != null; d = d.getParentFile()) {
            if (new File(d, ".git").exists()) {
                throw new IOException("refusing to write game data inside a git checkout: " + d);
            }
        }
    }

    private static void write(File f, byte[] b) throws IOException {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(b);
        } finally {
            o.close();
        }
    }

    private static void writeText(File f, String s) throws IOException {
        write(f, s.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeLines(File f, List<String> lines) throws IOException {
        Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8);
        try {
            for (String l : lines) {
                w.write(l);
                w.write('\n');
            }
        } finally {
            w.close();
        }
    }
}
