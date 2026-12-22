package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Json;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageDescription;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StagePath;

/**
 * Writes a {@code .uastage} file: one stage for Sonic Advance 2 Redux (Unleashed-Advance-2-Redux)
 * to load at run time, without a rebuild (docs/UNLEASHED-RUNTIME.md there). Pure Java (lcdui from
 * the shim, no AWT), so the PC editor, {@code desktop uastage} and the phone editor all make the same
 * file from a stage description and the player's own jar.
 *
 * <p>The file holds the stage in the exporter's neutral form (what {@code desktop sa2-export} writes
 * for {@code sa2convert.py}): the stage and background layers as palette indices, both collision
 * layers per pixel, the objects and paths as {@link StageLoader} made them, the Java sprite frames.
 * The game does the SA2 conversion (sa2convert.py's rules, ported to C) when it loads the stage. The
 * edit chunks are for Redux's in-game edit mode: the description itself, its sections, where every
 * object record came from, and the stage's tile and object palettes.
 *
 * <p>The file is the player's game data (art from their jar): keep it out of git and out of shared builds.
 *
 * <pre>
 * header: "UASTAGE1", u32 version, u32 chunk count; chunk: 4 ASCII bytes, u32 size, data, padded to 4
 * (all little-endian)
 * </pre>
 */
public final class UaStageFile {
    public static final int VERSION = 1;
    /** Original sprite kinds whose animations the SA2 build may draw instead of Advance 2's (Sa2Export.SPRITE_KINDS). */
    static final int[] SPRITE_KINDS = {1, 4, 6, 7, 9, 10, 11, 12, 13, 18, 26, 27, 28, 31, 36, 37, 38, 39};

    private UaStageFile() {}

    /** An original level, imported unchanged. */
    public static byte[] ofLevel(int level, int slot) throws IOException {
        Map<String, Object> root = StageDescription.describe(level, false);
        return write(root, null, slot);
    }

    /**
     * The stage of a description. {@code text}: the description's own text (kept for the edit mode), or
     * null to write it out again. {@code slot}: the Redux level slot it is meant for, or -1.
     */
    @SuppressWarnings("unchecked")
    public static byte[] write(Map<String, Object> root, String text, int slot) throws IOException {
        Object game = root.get("game");
        try {
            StageDoc.use(unleashed.advance.stage.GameVariant.fromDescriptionName(game instanceof String ? (String) game : null));
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new IOException(e.getMessage());
        }
        LevelData d = StageDescription.toLevel(root);
        Stage stage = StageLoader.load(d);
        int w = stage.width(), h = stage.height();
        // the original's region triggers that watch the player (fix-level, as the SA2 build's tools/unleashed/UaTriggers.java)
        List<int[]> trigs = triggers(root, stage);
        Set<Long> hidden = hiddenDecorations(trigs);
        int[] fg = renderLayer(stage, 1, w, h, true, hidden);
        int bgw = backgroundRepeatWidth(stage, h, d.tile);
        int[] bg = renderLayer(stage, 0, bgw, h, false);

        // sprites: the stage's own kinds first (they set the palette as sa2convert does), then the edit palette's
        TreeSet<Integer> used = new TreeSet<Integer>();
        for (StageObject o : stage.objects()) for (int k : SPRITE_KINDS) if (o.originalKind == k) used.add(k);
        if (!hidden.isEmpty()) used.add(KIND_HINT); // the hint decorations the game draws until their trigger
        List<Anim> anims = sprites(used);
        if (d.tile != 16) {
            // the 3D objects' pictures (pillars 107 / 109, the column 108), rendered from the jar's M3G models as the
            // PC build's m3gframes.py does
            TreeSet<Integer> models = new TreeSet<Integer>();
            for (StageObject o : stage.objects()) if (M3gFrames.isModelKind(o.originalKind)) models.add(o.originalKind);
            anims.addAll(M3gFrames.anims(models));
        }
        List<Templ> templs = templates();
        TreeSet<Integer> extra = new TreeSet<Integer>();
        for (Templ t : templs) for (int k : SPRITE_KINDS) if (t.record[0] == k && !used.contains(k)) extra.add(k);
        List<Anim> extraAnims = sprites(extra);

        // the per-pixel palette (sa2convert.build_direct): stage and background colours by count, then the sprites'
        Palette pal = new Palette();
        pal.count(fg, 1);
        pal.count(bg, 1);
        pal.order();
        Map<Integer, Integer> sprCount = new HashMap<Integer, Integer>();
        for (Anim a : anims) for (int[] f : a.frames) countInto(sprCount, f, 5);
        pal.append(sprCount);
        Map<Integer, Integer> extraCount = new HashMap<Integer, Integer>();
        for (Anim a : extraAnims) for (int[] f : a.frames) countInto(extraCount, f, 5);
        int tileset = d.tileset;
        final int T = d.tile;
        List<Palettes.TileEntry> tiles = Palettes.tiles(tileset, 1);
        int[][] tileArt = new int[256][];
        for (Palettes.TileEntry e : tiles) {
            if (e.tile < 0 || e.tile > 254) continue;
            tileArt[e.tile] = renderTile(tileset, e.tile, T);
            countInto(extraCount, tileArt[e.tile], 0);
        }
        pal.append(extraCount);
        pal.finish();
        // the 240x320 build's stages need more than 255 colours: three tables (the lead's BPAL / SPAL), each
        // most used first: DPAL the stage layer (and the tile palette's art), BPAL the background, SPAL the sprites
        Palette stagePal = pal, bgPal = pal, sprPal = pal;
        boolean split = T != 16;
        if (split) {
            stagePal = new Palette();
            stagePal.count(fg, 1);
            stagePal.order();
            Map<Integer, Integer> tileCount = new HashMap<Integer, Integer>();
            for (int[] a : tileArt) if (a != null) countInto(tileCount, a, 0);
            stagePal.append(tileCount);
            stagePal.finish();
            bgPal = new Palette();
            bgPal.count(bg, 1);
            bgPal.order();
            bgPal.finish();
            sprPal = new Palette();
            sprPal.append(sprCount);
            Map<Integer, Integer> extraSpr = new HashMap<Integer, Integer>();
            for (Anim a : extraAnims) for (int[] f : a.frames) countInto(extraSpr, f, 5);
            sprPal.append(extraSpr);
            sprPal.finish();
        }

        Out out = new Out();
        // ---- INFO
        Out info = new Out();
        info.s32(d.levelIndex);
        info.s32(w);
        info.s32(h);
        info.s32(bgw);
        info.s32(stage.musicId());
        info.s32(slot);
        Object gf = root.get("groundFill");
        info.s32(gf instanceof Boolean && !((Boolean) gf) ? 0 : 1);
        info.s32(tileset);
        info.str(stage.name());
        // the tile size, only when it isn't 16 (the 240x320 build's 20): after the name, so older readers stop
        // before it, and a 176x220 stage's file stays exactly what it was. Readers: present only if 4 or more
        // bytes follow the name; absent = 16; only 16 and 20 are accepted, anything else refuses the file.
        if (T != 16) info.s32(T);
        out.chunk("INFO", info);
        // ---- graphics
        Out dp = new Out();
        for (int i = 0; i < 256; i++) dp.u16(stagePal.gba[i]);
        out.chunk("DPAL", dp);
        if (split) {
            Out bp = new Out();
            for (int i = 0; i < 256; i++) bp.u16(bgPal.gba[i]);
            out.chunk("BPAL", bp);
            Out spp = new Out();
            for (int i = 0; i < 256; i++) spp.u16(sprPal.gba[i]);
            out.chunk("SPAL", spp);
        }
        out.chunk("SIDX", rl(stagePal.index(fg)));
        out.chunk("BIDX", rl(bgPal.index(bg)));
        // ---- collision, per pixel (CollisionMap values: 0 empty, 1 solid, 2 top only), both layers, RL
        CollisionMap map = stage.collision();
        byte[] coll = new byte[w * h * 2];
        for (int layer = 0; layer < 2; layer++) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) coll[layer * w * h + x + y * w] = (byte) map.solid(x, y, layer);
            }
        }
        Out co = new Out();
        co.bytes(rlCompress(coll));
        out.chunk("COLL", co);
        // ---- sprites
        Out sp = new Out();
        List<Anim> all = new ArrayList<Anim>(anims);
        all.addAll(extraAnims);
        sp.s32(all.size());
        for (Anim a : all) {
            sp.s16(a.kind);
            sp.s16(a.anim);
            sp.u16(a.frames.size());
            for (int i = 0; i < a.frames.size(); i++) {
                int[] m = a.meta.get(i);
                sp.u16(m[0]);
                sp.u16(m[1]);
                sp.s16(m[2]);
                sp.s16(m[3]);
                sp.u16(m[4]);
                sp.raw(sprPal.index(a.frames.get(i), 5).toByteArray());
            }
        }
        out.chunk("SPRA", sp);
        // ---- the frames' collision rects, in SPRA's order: per frame s16 x, y, w, h (w 0: none); readers without it
        // use none (docs/UNLEASHED-RUNTIME.md). Only the 240x320 build's stages have objects that use them
        Out sr = new Out();
        int nf = 0;
        for (Anim a : all) nf += a.frames.size();
        sr.s32(nf);
        for (Anim a : all) {
            for (int[] m : a.meta) {
                for (int i = 5; i < 9; i++) sr.s16(m.length > i ? m[i] : 0);
            }
        }
        if (d.tile != 16) out.chunk("SPRR", sr); // a 176x220 stage's file stays as it was
        // ---- objects and paths (stage.txt's content)
        Out ob = new Out();
        ob.s32(stage.objects().size());
        for (StageObject o : stage.objects()) writeObject(ob, o, 0, 0);
        out.chunk("OBJS", ob);
        Out pa = new Out();
        pa.s32(stage.scriptedPaths().size() + stage.groundPaths().size());
        for (StagePath p : stage.scriptedPaths()) writePath(pa, p, 0);
        for (StagePath p : stage.groundPaths()) writePath(pa, p, 1);
        out.chunk("PATH", pa);
        // ---- region triggers: {x, y, w, h, action, target kind, target x, y, anim, flip} (sa2convert triggers_c)
        Out tr = new Out();
        tr.s32(trigs.size());
        for (int[] t : trigs) for (int v : t) tr.s32(v);
        out.chunk("TRIG", tr);
        // ---- scripted player moves (Spagonia 1's tubes): {box x, y, w, h, end x, y, n, (x, y, ticks) x n} (sa2convert tubes_c)
        Out tu = new Out();
        List<int[]> tubes = tubes(root);
        tu.s32(tubes.size());
        for (int[] t : tubes) for (int v : t) tu.s32(v);
        out.chunk("TUBE", tu);

        // ---- edit chunks
        Out ed = new Out();
        ed.raw((text != null ? text : Json.write(root)).getBytes(StandardCharsets.UTF_8));
        out.chunk("EDSC", ed);
        List<StageDescription.Sec> secs = StageDescription.sections(root);
        Out es = new Out();
        Out er = new Out();
        es.s32(secs.size());
        List<int[]> rid = new ArrayList<int[]>();
        for (int k = 0; k < secs.size(); k++) {
            StageDescription.Sec s = secs.get(k);
            int maxObj = 0, maxPath = 0;
            for (short[] r : s.objects) {
                rid.add(new int[] {k, r[1]});
                maxObj = Math.max(maxObj, r[1]);
            }
            for (int i = 0; i < s.switches.size(); i++) rid.add(new int[] {k, -1 - i});
            for (int[][] p : s.paths) maxPath = Math.max(maxPath, p[0][1]);
            es.str(s.id != null ? s.id : "section-" + (k + 1));
            es.s32(s.atX);
            es.s32(s.atY);
            es.s32(s.cols);
            es.s32(s.rows);
            es.s32(s.imported != null ? s.imported.levelIndex : -1);
            es.s32(maxObj);
            es.s32(maxPath);
        }
        out.chunk("ESEC", es);
        er.s32(rid.size());
        for (int[] r : rid) {
            er.s16(r[0]);
            er.s32(r[1]);
        }
        out.chunk("ERID", er);
        // the merged tile grid (cells as the description writes them, -1 empty) and collision codes
        Out eg = new Out();
        int gc = d.cols[1], gr = d.rows[1];
        eg.s32(gc);
        eg.s32(gr);
        for (int y = 0; y < gr; y++) {
            for (int x = 0; x < gc; x++) {
                int t = d.tile(1, x, y);
                eg.s16(t == 255 ? -1 : (t | (d.tileFlag(1, x, y) << 8)));
            }
        }
        for (int y = 0; y < gr; y++) for (int x = 0; x < gc; x++) eg.u8(d.collisionCode(x, y));
        out.chunk("EGRD", eg);
        // the tile palette: art (palette indices), the shape a painted tile gets, its ground pieces
        Out et = new Out();
        TileShapes shapes = TileShapes.of(d.variant, tileset);
        et.s32(tileset);
        int nt = 0;
        for (int t = 0; t < 255; t++) if (tileArt[t] != null) nt++;
        et.s32(nt);
        for (int t = 0; t < 255; t++) {
            if (tileArt[t] == null) continue;
            et.u8(t);
            et.u8(shapes.defaultShape(t));
            et.u16(Math.min(0xFFFF, shapes.uses(t)));
            et.raw(stagePal.index(tileArt[t], 0).toByteArray());
            int[][] ps = shapes.pieces(t, 0);
            et.u8(ps.length);
            for (int[] p : ps) {
                et.s16(p[0]);
                et.s16(p[1]);
                et.s16(p[2]);
                et.s16(p[3]);
                et.u16(p[4]);
            }
        }
        out.chunk("ETIL", et);
        // the object palette: records relative to where they are put, and what the loader makes of them
        Out eo = new Out();
        eo.s32(templs.size());
        for (Templ t : templs) {
            eo.str(t.name);
            eo.u8(t.category);
            eo.u8(t.record.length - 5);
            for (int i = 0; i < t.record.length; i++) {
                if (i != 1) eo.s16(t.record[i]); // no id
            }
            eo.u8(t.objects.size());
            for (StageObject o : t.objects) writeObject(eo, o, REF, REF);
        }
        out.chunk("EOBJ", eo);
        return out.file();
    }

    // ---------------------------------------------------------------- objects

    static void writeObject(Out o, StageObject s, int dx, int dy) {
        o.u8(s.kind.ordinal());
        o.u8(s.originalFlip ? 1 : 0);
        o.s16(s.originalKind);
        o.s16(s.originalAnim);
        o.s32(s.x - dx);
        o.s32(s.y - dy);
        o.s16(s.boxX);
        o.s16(s.boxY);
        o.s16(s.boxW);
        o.s16(s.boxH);
        o.s32(s.originalId);
        int[] p = s.params.clone();
        if (dx != 0 || dy != 0) relativeParams(s.kind, p, dx, dy);
        o.u8(p.length);
        for (int v : p) o.s32(v);
    }

    /** Params that hold positions (enemy patrol boxes, the goal region, crusher boxes) made relative too. */
    static void relativeParams(StageObject.Kind k, int[] p, int dx, int dy) {
        if (k == StageObject.Kind.ENEMY && p.length >= 6) {
            p[2] -= dx;
            p[3] -= dy;
            p[4] -= dx;
            p[5] -= dy;
        } else if (k == StageObject.Kind.GOAL && p.length >= 4) {
            p[0] -= dx;
            p[1] -= dy;
            p[2] -= dx;
            p[3] -= dy;
        } else if (k == StageObject.Kind.PLATFORM && p.length >= 5 && p[0] == StageObject.PLATFORM_CRUSHER) {
            p[1] -= dx;
            p[2] -= dy;
            p[3] -= dx;
            p[4] -= dy;
        }
    }

    static void writePath(Out o, StagePath p, int tag) {
        o.u8(tag);
        o.u8(0);
        o.s16(p.behavior);
        o.s32(p.originalPathFlags);
        o.u16(p.xs.length);
        for (int i = 0; i < p.xs.length; i++) {
            o.s32(p.xs[i]);
            o.s32(p.ys[i]);
            o.s32(p.segmentFlags != null && i < p.segmentFlags.length ? p.segmentFlags[i] : 0);
        }
    }

    /** Reference point the palette's records are mapped at (a multiple of 16, so relative values are exact). */
    static final int REF = 1024;

    static final class Templ {
        String name;
        int category;
        short[] record;
        List<StageObject> objects;
    }

    /** What the in-game edit mode can place: rings, item boxes, launchers, enemies, checkpoints and the goal. */
    static List<Templ> templates() {
        List<Templ> out = new ArrayList<Templ>();
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            Palettes.Category c = e.category;
            if (c != Palettes.Category.RINGS && c != Palettes.Category.LAUNCHERS && c != Palettes.Category.ENEMIES
                    && c != Palettes.Category.GOAL) continue;
            if (e.template.kind == 7) continue; // the big ring: not converted to SA2 yet
            Templ t = new Templ();
            t.name = e.name;
            t.category = c.ordinal();
            DocObject o = e.template.copy();
            t.record = o.toRecord(0, 0, 0);
            short[] r = o.toRecord(1, REF, REF);
            List<short[]> one = new ArrayList<short[]>();
            one.add(r);
            t.objects = StageLoader.mapRecords(one);
            if (t.objects.isEmpty()) continue;
            out.add(t);
        }
        return out;
    }

    // ---------------------------------------------------------------- pictures

    static final class Anim {
        int kind, anim;
        List<int[]> frames = new ArrayList<int[]>();
        /** per frame {w, h, ox, oy, ms, rect x, y, w, h} (rect: rect 0 moved by the frame's offset, w 0 none) */
        List<int[]> meta = new ArrayList<int[]>();
    }

    /** Every animation frame of these original sprite kinds (Sa2Export.writeSprites, frames kept apart). */
    static List<Anim> sprites(Iterable<Integer> kinds) throws IOException {
        List<Anim> out = new ArrayList<Anim>();
        Pack objects = Pack.open("/7");
        for (int kind : kinds) {
            if (kind >= objects.size()) continue;
            byte[] data = objects.entry(kind);
            if (data.length == 0) continue;
            OriginalSprite s = OriginalSprite.load(data, 1);
            s.setPalette(0);
            int[] b = new int[4];
            for (int anim = 0; anim < s.animCount(); anim++) {
                int n = s.aframeCount(anim);
                if (n == 0) continue;
                Anim a = new Anim();
                a.kind = kind;
                a.anim = anim;
                for (int f = 0; f < n; f++) {
                    s.aframeBounds(anim, f, 0, b);
                    int fw = Math.max(1, b[2] - b[0]), fh = Math.max(1, b[3] - b[1]);
                    int ox = -b[0], oy = -b[1];
                    if (fw > 4096 || fh > 4096 || b[2] < b[0]) { // an empty frame (no bounds)
                        fw = 1;
                        fh = 1;
                        ox = 0;
                        oy = 0;
                    }
                    int[] k = drawFrame(s, anim, f, fw, fh, ox, oy, 0x000000);
                    int[] wh = drawFrame(s, anim, f, fw, fh, ox, oy, 0xFFFFFF);
                    for (int i = 0; i < k.length; i++) k[i] = (k[i] & 0xFFFFFF) == (wh[i] & 0xFFFFFF) ? 0xFF000000 | k[i] : 0;
                    a.frames.add(k);
                    if (ox < -32768 || ox > 32767 || oy < -32768 || oy > 32767) {
                        ox = 0;
                        oy = 0;
                    }
                    // the frame's rect 0 moved by its offset (the original's actor box for the rect types;
                    // Sa2Export.writeSprites' `rect`), w 0: none
                    int[] rc = new int[4], off = new int[2];
                    int nr = s.aframeRectCount(anim, f);
                    if (nr > 0) {
                        s.aframeRect(anim, f, 0, 0, rc);
                        s.aframeOffset(anim, f, off);
                        rc[0] += off[0];
                        rc[1] += off[1];
                    }
                    a.meta.add(new int[] {fw, fh, ox, oy, Math.max(16, s.aframeTimeMs(anim, f)), rc[0], rc[1], rc[2], rc[3]});
                }
                out.add(a);
            }
        }
        return out;
    }

    private static int[] drawFrame(OriginalSprite s, int anim, int f, int w, int h, int ox, int oy, int fill) {
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, w, h);
        s.paintAFrame(g, anim, f, ox, oy, 0);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        return px;
    }

    static int[] renderTile(int tileset, int tile) {
        return renderTile(tileset, tile, 16);
    }

    /** A tile of {@code t} x {@code t} px over black and over white; pixels that differ are transparent. */
    static int[] renderTile(int tileset, int tile, int t) {
        int[] a = tileOver(tileset, tile, 0x000000, t), b = tileOver(tileset, tile, 0xFFFFFF, t);
        for (int i = 0; i < a.length; i++) a[i] = (a[i] & 0xFFFFFF) == (b[i] & 0xFFFFFF) ? 0xFF000000 | a[i] : 0;
        return a;
    }

    private static int[] tileOver(int tileset, int tile, int fill, int t) {
        Image img = Image.createImage(t, t);
        Graphics g = img.getGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, t, t);
        Art.paintTile(g, tileset, 1, tile, 0, 0, 0);
        int[] px = new int[t * t];
        img.getRGB(px, 0, t, 0, 0, t, t);
        return px;
    }

    /** A layer drawn over black and over white; pixels that differ are transparent (Sa2Export.renderLayer). */
    static int[] renderLayer(Stage stage, int layer, int w, int h, boolean statics) throws IOException {
        return renderLayer(stage, layer, w, h, statics, new HashSet<Long>());
    }

    /** As above, leaving out the decorations at {@code hidden} positions ({@link #hiddenDecorations}). */
    static int[] renderLayer(Stage stage, int layer, int w, int h, boolean statics, Set<Long> hidden) throws IOException {
        int[] a = draw(stage, layer, w, h, 0x000000, statics, hidden);
        int[] b = draw(stage, layer, w, h, 0xFFFFFF, statics, hidden);
        for (int i = 0; i < a.length; i++) a[i] = (a[i] & 0xFFFFFF) == (b[i] & 0xFFFFFF) ? 0xFF000000 | a[i] : 0;
        return a;
    }

    private static int[] draw(Stage stage, int layer, int w, int h, int fill, boolean statics) throws IOException {
        return draw(stage, layer, w, h, fill, statics, new HashSet<Long>());
    }

    private static int[] draw(Stage stage, int layer, int w, int h, int fill, boolean statics, Set<Long> hidden) throws IOException {
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(fill);
        g.fillRect(0, 0, w, h);
        stage.drawLayer(g, layer, 0, 0, w, h);
        if (statics) drawStatics(g, stage, hidden);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        return px;
    }

    /** Decorations and checkpoint posts baked into the stage layer in their first frame (Sa2Export.drawStatics). */
    static void drawStatics(Graphics g, Stage stage) {
        drawStatics(g, stage, new HashSet<Long>());
    }

    /** As above, without the decorations at {@code hidden} positions (a region trigger hides them; the game draws them). */
    static void drawStatics(Graphics g, Stage stage, Set<Long> hidden) {
        for (StageObject o : stage.objects()) {
            if (o.kind != StageObject.Kind.DECORATION && o.kind != StageObject.Kind.CHECKPOINT) continue;
            if (o.isLiveDecoration()) continue; // drawn by the game (Sa2Export.drawStatics)
            if (o.kind == StageObject.Kind.DECORATION && hidden.contains(pos(o.x, o.y))) continue;
            int kind = o.originalKind;
            if (kind <= 0 || kind >= 42 || !StageObject.originalCreatesActor(kind)) continue; // as Sa2Export.bakesOriginalKind
            OriginalSprite s = Art.sprite(kind);
            if (s == null) continue;
            int anim = Math.max(0, o.originalAnim);
            if (anim >= s.animCount()) anim = 0;
            if (s.animCount() > 0 && s.aframeCount(anim) > 0) s.paintAFrame(g, anim, 0, o.x, o.y, o.originalFlip ? 1 : 0);
        }
    }

    // ---------------------------------------------------------------- region triggers

    static final int KIND_REGION_TRIGGER = 102;
    /** The decoration kind a trigger hides (Chun-Nan 1's start hint icons). */
    static final int KIND_HINT = 22;

    static long pos(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    /**
     * The original's region triggers (record 102, action 0 activate / 1 deactivate;
     * Actor.updateRegionActorTrigger) whose watched actors are all the player: one row per target,
     * {x, y, w, h, action, target kind, target x, target y, anim, flip}. Record ids are section-local
     * (StageDescription.toLevel renumbers them), so they are resolved per section. The SA2 build's
     * tools/unleashed/UaTriggers.java makes the same rows (triggers.txt).
     */
    static List<int[]> triggers(Map<String, Object> root, Stage stage) throws IOException {
        List<int[]> out = new ArrayList<int[]>();
        final int T = tileOf(root);
        for (StageDescription.Sec sec : StageDescription.sections(root)) {
            int ox = sec.atX * T, oy = sec.atY * T;
            Map<Integer, short[]> byId = new HashMap<Integer, short[]>();
            int playerId = -1;
            for (short[] r : sec.objects) {
                if (r.length >= 4 && r[0] >= 0) {
                    byId.put((int) r[1], r);
                    if (r[0] == 0) playerId = r[1];
                }
            }
            for (short[] r : sec.objects) {
                // {kind, id, x, y, activation, w, h, action, watched x3, targets x3}
                if (r.length < 14 || r[0] != KIND_REGION_TRIGGER) continue;
                int action = r[7];
                if (action != 0 && action != 1) continue;
                boolean watchesPlayer = false;
                for (int k = 8; k < 11; k++) {
                    if (r[k] >= 0 && r[k] == playerId) {
                        watchesPlayer = true;
                    } else if (r[k] >= 0) {
                        watchesPlayer = false;
                        break;
                    }
                }
                if (!watchesPlayer) continue;
                for (int k = 11; k < 14; k++) {
                    short[] t = r[k] >= 0 ? byId.get((int) r[k]) : null;
                    if (t == null) continue;
                    int tx = t[2] + ox, ty = t[3] + oy;
                    int anim = t.length > 5 ? t[5] : 0, flip = 0;
                    for (StageObject o : stage.objects()) {
                        if (o.originalKind == t[0] && o.x == tx && o.y == ty) {
                            anim = Math.max(0, o.originalAnim);
                            flip = o.originalFlip ? 1 : 0;
                        }
                    }
                    out.add(new int[] {r[2] + ox, r[3] + oy, r[5], r[6], action, t[0], tx, ty, anim, flip});
                }
            }
        }
        return out;
    }

    static final int KIND_TASK_TRIGGER = 103;

    /**
     * The original's scripted player moves (Spagonia 1's tubes): a task trigger (record 103, watching the
     * player, action 0) whose level task hides the player (event 0/3), moves a task sprite with set-params /
     * wait steps and puts the player where it ends (event 10). Per trigger {box x, y, w, h, end x, y, n,
     * (x, y, ticks) x n}: the sprite's start with the ticks it waits there, then each point it reaches and
     * the ticks it takes. The SA2 build's tools/unleashed/UaTriggers.java makes the same (triggers.txt tube lines).
     */
    static List<int[]> tubes(Map<String, Object> root) throws IOException {
        List<int[]> out = new ArrayList<int[]>();
        for (StageDescription.Sec sec : StageDescription.sections(root)) {
            if (sec.imported == null) continue;
            byte[] b = Pack.open("/" + (12 + sec.imported.levelIndex)).entry(GameVariant.current().tasksEntry()); // LevelData.LEVEL_PACK_BASE; the build's task entry
            List<byte[]> tasks = new ArrayList<byte[]>();
            int at = 1;
            while (b != null && at + 2 <= b.length) {
                int len = (short) ((b[at] & 255) | (b[at + 1] << 8));
                at += 2;
                if (len < 0 || at + len > b.length) break;
                tasks.add(Arrays.copyOfRange(b, at, at + len));
                at += len;
            }
            int ox = sec.atX * tileOf(root), oy = sec.atY * tileOf(root), playerId = -1;
            for (short[] r : sec.objects) if (r.length >= 4 && r[0] == 0) playerId = r[1];
            for (short[] r : sec.objects) {
                if (r.length < 14 || r[0] != KIND_TASK_TRIGGER || r[7] != 0 || r[8] != playerId) continue;
                int task = -1;
                for (int k = 11; k < 14; k++) if (r[k] >= 0) { task = r[k]; break; }
                if (task < 0 || task >= tasks.size()) continue;
                int[] path = tubePath(tasks.get(task), ox, oy);
                if (path == null) continue;
                int[] row = new int[4 + path.length];
                row[0] = r[2] + ox;
                row[1] = r[3] + oy;
                row[2] = r[5];
                row[3] = r[6];
                System.arraycopy(path, 0, row, 4, path.length);
                out.add(row);
            }
        }
        return out;
    }

    private static int taskOpBytes(int op) {
        switch (op) {
            case 11: return 5;
            case 21: return 8;
            case 22: return 1;
            case 23: case 24: return 5;
            case 25: return 3;
            case 26: return 2;
            case 27: return 3;
            case 29: return 1;
            case 30: case 31: return 5;
            case 33: return 2;
            case 41: return 1;
            case 42: return 1;
            case 43: return 2;
            case 46: return 2;
            default: return -1;
        }
    }

    /** {end x, end y, n, (x, y, ticks) x n} of a task that carries the hidden player along a sprite's moves, or null. */
    private static int[] tubePath(byte[] t, int ox, int oy) {
        int[] sx = new int[8], sy = new int[8], vx = new int[8], vy = new int[8];
        boolean[] live = new boolean[8];
        boolean hides = false;
        int slot = -1, endX = 0, endY = 0;
        List<int[]> pts = new ArrayList<int[]>();
        int p = 0;
        while (p < t.length) {
            int op = t[p++];
            int n = taskOpBytes(op);
            if (n < 0) continue;
            if (p + n > t.length) break;
            int a0 = t[p] & 255;
            if (op == 21 && a0 < 8) {
                sx[a0] = (short) ((t[p + 3] & 255) | (t[p + 4] << 8));
                sy[a0] = (short) ((t[p + 5] & 255) | (t[p + 6] << 8));
                vx[a0] = vy[a0] = 0;
                live[a0] = true;
                if (pts.isEmpty()) {
                    slot = a0;
                    pts.add(new int[] {sx[a0], sy[a0], 0});
                }
            } else if (op == 31 && a0 < 8) {
                vx[a0] = (short) ((t[p + 1] & 255) | (t[p + 2] << 8));
                vy[a0] = (short) ((t[p + 3] & 255) | (t[p + 4] << 8));
            } else if (op == 42 && slot >= 0 && live[slot]) {
                int ticks = a0;
                if (vx[slot] == 0 && vy[slot] == 0 && pts.size() == 1) {
                    pts.get(0)[2] += ticks;
                } else {
                    sx[slot] += vx[slot] * ticks;
                    sy[slot] += vy[slot] * ticks;
                    pts.add(new int[] {sx[slot], sy[slot], ticks});
                }
            } else if (op == 43) {
                int arg = t[p + 1] & 255;
                if (a0 == 0 && arg == 3) hides = true;
                if (a0 == 10 && arg < 8 && arg == slot) {
                    endX = sx[arg];
                    endY = sy[arg];
                }
            }
            p += n;
        }
        if (!hides || slot < 0 || pts.size() < 2 || (endX == 0 && endY == 0)) return null;
        int[] out = new int[3 + 3 * pts.size()];
        out[0] = endX + ox;
        out[1] = endY + oy;
        out[2] = pts.size();
        for (int i = 0; i < pts.size(); i++) {
            out[3 + 3 * i] = pts.get(i)[0] + ox;
            out[4 + 3 * i] = pts.get(i)[1] + oy;
            out[5 + 3 * i] = pts.get(i)[2];
        }
        return out;
    }

    /** Positions of the decorations a trigger hides (action 1, kind 22): not baked into the stage layer. */
    static Set<Long> hiddenDecorations(List<int[]> trigs) {
        Set<Long> out = new HashSet<Long>();
        for (int[] t : trigs) if (t[4] == 1 && t[5] == KIND_HINT) out.add(pos(t[6], t[7]));
        return out;
    }

    /** The tile size of a description: 16, or 20 for the 240x320 build ("game"). */
    static int tileOf(Map<String, Object> root) {
        Object g = root.get("game");
        return unleashed.advance.stage.GameVariant.fromDescriptionName(g instanceof String ? (String) g : null).tile;
    }

    /**
     * The background's repeat period in x (a multiple of 16 px, at most 1024; Sa2Export.backgroundRepeatWidth;
     * for 20 px tiles a multiple of 40, so it stays on whole tiles and on the 8 px grid).
     */
    static int backgroundRepeatWidth(Stage stage, int h) throws IOException {
        return backgroundRepeatWidth(stage, h, 16);
    }

    static int backgroundRepeatWidth(Stage stage, int h, int tile) throws IOException {
        int probe = 2048;
        int[] px = draw(stage, 0, probe, h, 0x000000, false);
        int step = tile == 16 ? 16 : 40;
        for (int p = step; p <= 1024; p += step) {
            boolean same = true;
            for (int y = 0; y < h && same; y++) {
                for (int x = 0; x + p < probe && same; x++) {
                    if (px[x + y * probe] != px[x + p + y * probe]) same = false;
                }
            }
            if (same) return p;
        }
        return 1024 / step * step; // nothing repeats: the widest whole number of steps (1024, or 1000 for 20 px tiles)
    }

    // ---------------------------------------------------------------- the per-pixel palette

    /** RGB -> the 15-bit key sa2convert uses ((r >> 3) << 10 | (g >> 3) << 5 | b >> 3), -1 transparent. */
    static int key(int argb, int alphaMin) {
        int a = argb >>> 24;
        if (alphaMin == 5 ? a < 128 : a < 128) return -1;
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
    }

    static void countInto(Map<Integer, Integer> m, int[] px, int unused) {
        for (int v : px) {
            int k = key(v, 0);
            if (k >= 0) {
                Integer c = m.get(k);
                m.put(k, c == null ? 1 : c + 1);
            }
        }
    }

    static final class Palette {
        final Map<Integer, Integer> counts = new HashMap<Integer, Integer>();
        final List<Integer> order = new ArrayList<Integer>();
        final Map<Integer, Integer> lut = new HashMap<Integer, Integer>();
        final int[] gba = new int[256];

        void count(int[] px, int unused) {
            countInto(counts, px, 0);
        }

        void order() {
            append(counts);
        }

        /** Adds the colours not seen yet, most used first (ties: lower key first). */
        void append(Map<Integer, Integer> m) {
            List<Map.Entry<Integer, Integer>> es = new ArrayList<Map.Entry<Integer, Integer>>(m.entrySet());
            java.util.Collections.sort(es, (a, b) -> a.getValue().equals(b.getValue()) ? a.getKey() - b.getKey() : b.getValue() - a.getValue());
            java.util.Set<Integer> seen = new java.util.HashSet<Integer>(order);
            for (Map.Entry<Integer, Integer> e : es) if (seen.add(e.getKey())) order.add(e.getKey());
        }

        void finish() {
            int kept = Math.min(255, order.size());
            for (int i = 0; i < kept; i++) {
                int v = order.get(i);
                lut.put(v, i + 1);
                int r = (v >> 10) & 31, g = (v >> 5) & 31, b = v & 31;
                gba[i + 1] = r | (g << 5) | (b << 10);
            }
            for (int i = kept; i < order.size(); i++) {
                int v = order.get(i);
                int best = 1, bd = Integer.MAX_VALUE;
                for (int j = 0; j < kept; j++) {
                    int u = order.get(j);
                    int dr = ((u >> 10) & 31) - ((v >> 10) & 31), dg = ((u >> 5) & 31) - ((v >> 5) & 31), db = (u & 31) - (v & 31);
                    int dd = dr * dr + dg * dg + db * db;
                    if (dd < bd) {
                        bd = dd;
                        best = j + 1;
                    }
                }
                lut.put(v, best);
            }
        }

        Out index(int[] px) {
            return index(px, 0);
        }

        Out index(int[] px, int unused) {
            Out o = new Out();
            byte[] b = new byte[px.length];
            for (int i = 0; i < px.length; i++) {
                int k = key(px[i], 0);
                b[i] = (byte) (k < 0 ? 0 : lut.get(k));
            }
            o.raw(b);
            return o;
        }
    }

    static Out rl(Out raw) {
        Out o = new Out();
        o.raw(rlCompress(raw.toByteArray()));
        return o;
    }

    // ---------------------------------------------------------------- RL (GBA BIOS run-length, sa2ents.rl_compress)

    /**
     * RL data. Header 0x30 + 24-bit size (GBA BIOS); for 16 MiB or more (every 240x320 day stage's SIDX and
     * COLL) the PROPOSED long form 0x31, 0, 0, 0, u32 size (8 bytes), then the same blocks. A 16 px stage's
     * file is unchanged. Readers that don't know 0x31 refuse the file (the built-in stage plays). Not yet
     * agreed with the stage format's owner, and Redux's readers don't take 0x31 yet.
     */
    static byte[] rlCompress(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 4 + 16);
        if (data.length >= 1 << 24) {
            out.write(0x31);
            out.write(0);
            out.write(0);
            out.write(0);
            out.write(data.length & 255);
            out.write((data.length >> 8) & 255);
            out.write((data.length >> 16) & 255);
            out.write((data.length >>> 24) & 255);
        } else {
            out.write(0x30);
            out.write(data.length & 255);
            out.write((data.length >> 8) & 255);
            out.write((data.length >> 16) & 255);
        }
        int i = 0;
        ByteArrayOutputStream lit = new ByteArrayOutputStream();
        while (i < data.length) {
            int j = i;
            while (j < data.length && data[j] == data[i] && j - i < 130) j++;
            if (j - i >= 3) {
                flush(out, lit);
                out.write(0x80 | (j - i - 3));
                out.write(data[i]);
                i = j;
            } else {
                lit.write(data[i]);
                i++;
            }
        }
        flush(out, lit);
        while (out.size() % 4 != 0) out.write(0);
        return out.toByteArray();
    }

    private static void flush(ByteArrayOutputStream out, ByteArrayOutputStream lit) {
        byte[] b = lit.toByteArray();
        for (int k = 0; k < b.length; k += 128) {
            int n = Math.min(128, b.length - k);
            out.write(n - 1);
            out.write(b, k, n);
        }
        lit.reset();
    }

    // ---------------------------------------------------------------- bytes

    static final class Out {
        final ByteArrayOutputStream b = new ByteArrayOutputStream();
        int chunks;
        final ByteArrayOutputStream body = new ByteArrayOutputStream();

        void u8(int v) {
            b.write(v & 0xFF);
        }

        void u16(int v) {
            u8(v);
            u8(v >> 8);
        }

        void s16(int v) {
            u16(v);
        }

        void s32(int v) {
            u16(v);
            u16(v >> 16);
        }

        void raw(byte[] v) {
            b.write(v, 0, v.length);
        }

        void bytes(byte[] v) {
            raw(v);
        }

        void str(String s) {
            byte[] v = s.getBytes(StandardCharsets.UTF_8);
            u16(v.length);
            raw(v);
        }

        byte[] toByteArray() {
            return b.toByteArray();
        }

        void chunk(String id, Out data) {
            byte[] d = data.toByteArray();
            byte[] tag = id.getBytes(StandardCharsets.US_ASCII);
            body.write(tag, 0, 4);
            int n = d.length;
            body.write(n & 255);
            body.write((n >> 8) & 255);
            body.write((n >> 16) & 255);
            body.write((n >> 24) & 255);
            body.write(d, 0, n);
            while (body.size() % 4 != 0) body.write(0);
            chunks++;
        }

        byte[] file() {
            Out h = new Out();
            h.raw("UASTAGE1".getBytes(StandardCharsets.US_ASCII));
            h.s32(VERSION);
            h.s32(chunks);
            h.raw(body.toByteArray());
            return h.toByteArray();
        }
    }

    // keep unused-import checkers quiet on older javac
    @SuppressWarnings("unused")
    private static final Class<?>[] USED = {Arrays.class, LinkedHashMap.class};
}
