package unleashed.editor;

import java.io.IOException;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;

/**
 * The Java port's stages in the editor: which levels can be opened, how the port's level numbers map
 * onto each build's own, and the {@link JavaStageSource} in use (the level-pack reader and writer;
 * until another is installed, {@link JarStageSource}).
 */
public final class JavaStages {
    private JavaStages() {}

    /** The 240x320 stages the port plays (unleashed.stages125.Stages125.MAZURI_1, CHUNNAN_3). */
    public static final int MAZURI_1 = 8, CHUNNAN_3 = 9;
    /** The day stages the editor opens, in the stage selection's order. */
    public static final int[] LEVELS = {0, 2, 9, 3, 5, 8};
    /** The 240x320 build's own level number of each port level 8, 9. */
    private static final int[] MOBILE_LEVEL = {8, 2};

    private static JavaStageSource source;

    /** The source in use. */
    public static synchronized JavaStageSource source() {
        if (source == null) source = new JarStageSource(); // the level-pack reader / writer (docs/STAGE-FORMAT.md)
        return source;
    }

    /** Installs a level-pack reader / writer (null: back to {@link JarStageSource}). */
    public static synchronized void install(JavaStageSource s) {
        source = s;
    }

    /** True for a 240x320 stage (8, 9). */
    public static boolean isMobile(int javaLevel) {
        return javaLevel == MAZURI_1 || javaLevel == CHUNNAN_3;
    }

    /** The build of port level {@code javaLevel}. */
    public static GameVariant variant(int javaLevel) {
        return isMobile(javaLevel) ? GameVariant.MOBILE : GameVariant.CLASSIC;
    }

    /** That build's own level number of port level {@code javaLevel}. */
    public static int buildLevel(int javaLevel) {
        if (isMobile(javaLevel)) return MOBILE_LEVEL[javaLevel - MAZURI_1];
        if (javaLevel < 0 || javaLevel >= GameVariant.CLASSIC.levelCount) throw new IllegalArgumentException("no Java port level " + javaLevel);
        return javaLevel;
    }

    /** The port level of a build's level, or -1 if the port doesn't play it. */
    public static int javaLevel(GameVariant v, int buildLevel) {
        if (v == GameVariant.CLASSIC) return buildLevel >= 0 && buildLevel < v.levelCount ? buildLevel : -1;
        for (int i = 0; i < MOBILE_LEVEL.length; i++) if (MOBILE_LEVEL[i] == buildLevel) return MAZURI_1 + i;
        return -1;
    }

    /** True if the build's files for port level {@code javaLevel} are here (the 240x320 jar for 8 and 9). */
    public static boolean available(int javaLevel) {
        return unleashed.advance.stage.GameData.available(variant(javaLevel));
    }

    /** The port level a document plays as: its own, its first import's, or its tileset's first day stage. */
    public static int levelOf(StageDoc doc) {
        if (doc.javaLevel >= 0) return doc.javaLevel;
        for (Section s : doc.sections) {
            if (s.imported != null) {
                int l = javaLevel(doc.variant, s.imported.level);
                if (l >= 0) return l;
            }
        }
        for (int l : LEVELS) {
            if (variant(l) == doc.variant && doc.variant.tileset(buildLevel(l)) == doc.tileset) return l;
        }
        return -1;
    }

    /** The original of port level {@code javaLevel} as a document (an import of it). */
    public static StageDoc open(int javaLevel) {
        StageDoc doc = StageDoc.fromOriginal(variant(javaLevel), buildLevel(javaLevel));
        doc.javaLevel = javaLevel;
        return doc;
    }

    /** A player's stage file as a document. */
    public static StageDoc read(byte[] file) throws IOException {
        LevelData d = source().read(file);
        return StageDoc.fromLevel(d, javaLevel(d.variant, d.levelIndex));
    }

    /** The document's stage as the player's own file. */
    public static byte[] save(StageDoc doc) throws IOException {
        LevelData d = level(doc, null);
        if (doc.name != null) d.name = doc.name;
        return source().save(d);
    }

    /**
     * The document as the Java game's level (start moved to {@code start} = {x, y} when not null). A stage
     * that is one original, edited in place (one section importing it at 0, 0), keeps the original's records
     * as they were: their ids and order (the level tasks and other records name records by id), the line
     * records of every line not changed (and the original's stray line records), with only the edits applied;
     * new parts and changed lines get new ids above the original's. Other stages are built as the
     * description says (DocBuilder.level: records renumbered).
     */
    public static LevelData level(StageDoc doc, int[] start) {
        LevelData d = DocBuilder.level(doc, start);
        if (doc.sections.size() != 1) return d;
        Section s = doc.sections.get(0);
        if (s.imported == null || s.ox != 0 || s.oy != 0 || d.rawEntries == null) return d;
        int recE = d.variant == GameVariant.MOBILE ? 7 : 8;
        if (recE >= d.rawEntries.length || d.rawEntries[recE] == null) return d;
        java.util.List<short[]> raw = parseRecords(d.rawEntries[recE]);
        int maxId = 0;
        java.util.Map<Integer, short[]> pathRec = new java.util.HashMap<Integer, short[]>();
        for (short[] r : raw) {
            maxId = Math.max(maxId, r[1] & 0xFFFF);
            if ((r[0] == LevelData.KIND_PATH_HEADER || r[0] == LevelData.KIND_PATH_POINT) && !pathRec.containsKey((int) r[1])) pathRec.put((int) r[1], r);
        }
        // the original lines, header id -> their records (header and chained points), and the built level's lines
        java.util.Map<Integer, java.util.List<short[]>> chains = new java.util.HashMap<Integer, java.util.List<short[]>>();
        for (short[] r : raw) {
            if (r[0] != LevelData.KIND_PATH_HEADER) continue;
            java.util.List<short[]> c = new java.util.ArrayList<short[]>();
            c.add(r);
            int next = r.length > 5 ? r[5] : -1;
            java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
            while (next != -1 && pathRec.containsKey(next) && seen.add(next) && c.size() < 1001) {
                short[] v = pathRec.get(next);
                if (v[0] != LevelData.KIND_PATH_POINT) break;
                c.add(v);
                next = v.length > 5 ? v[5] : -1;
            }
            chains.put((int) r[1], c);
        }
        java.util.Set<short[]> keepPath = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<short[], Boolean>());
        java.util.List<LevelData.Path> newPaths = new java.util.ArrayList<LevelData.Path>();
        java.util.Set<Integer> matched = new java.util.HashSet<Integer>();
        for (LevelData.Path p : d.paths) {
            Integer hit = null;
            for (java.util.Map.Entry<Integer, java.util.List<short[]>> e : chains.entrySet()) {
                if (!matched.contains(e.getKey()) && sameLine(p, e.getValue())) { hit = e.getKey(); break; }
            }
            if (hit == null) newPaths.add(p);
            else {
                matched.add(hit);
                keepPath.addAll(chains.get(hit));
            }
        }
        // lines the editor never read (a header with fewer than 2 points, points no header reaches): kept as they are
        java.util.Set<short[]> inChains = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<short[], Boolean>());
        for (java.util.Map.Entry<Integer, java.util.List<short[]>> e : chains.entrySet()) if (e.getValue().size() >= 3) inChains.addAll(e.getValue());
        // the stage's parts, by their original ids (in their order), the moved start from the build
        java.util.Map<Integer, java.util.ArrayDeque<DocObject>> byId = new java.util.HashMap<Integer, java.util.ArrayDeque<DocObject>>();
        for (DocObject o : s.objects) {
            if (o.kind == DocObject.SWITCH) continue;
            byId.computeIfAbsent(o.id, k -> new java.util.ArrayDeque<DocObject>()).add(o);
        }
        short[] movedStart = null;
        if (start != null) for (short[] r : d.records) if (r[0] == 0) { movedStart = r; break; }
        java.util.List<short[]> out = new java.util.ArrayList<short[]>();
        java.util.Set<DocObject> used = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<DocObject, Boolean>());
        boolean startDone = false;
        for (short[] r : raw) {
            if (r[0] == LevelData.KIND_PATH_HEADER || r[0] == LevelData.KIND_PATH_POINT) {
                if (keepPath.contains(r) || !inChains.contains(r)) out.add(r.clone());
                continue;
            }
            java.util.ArrayDeque<DocObject> q = byId.get((int) r[1]);
            DocObject o = q == null ? null : q.poll();
            if (o == null) continue; // removed
            used.add(o);
            short[] c = o.toRecord(o.id, 0, 0);
            if (o.kind == 0 && movedStart != null && !startDone) {
                c[2] = movedStart[2];
                c[3] = movedStart[3];
                startDone = true;
            } else if (o.kind == 0 && movedStart != null) {
                continue; // the build keeps one start when it moves it
            }
            out.add(c);
        }
        int next = maxId + 1;
        for (DocObject o : s.objects) {
            if (used.contains(o) || o.kind == DocObject.SWITCH) continue;
            out.add(o.toRecord(next++, 0, 0));
        }
        for (LevelData.Path p : newPaths) {
            int head = next++, n = p.xs.length;
            out.add(new short[] {(short) LevelData.KIND_PATH_HEADER, (short) head, (short) p.xs[0], (short) p.ys[0], (short) p.flags, (short) (head + 1)});
            for (int k = 0; k < n; k++) {
                int id = next++;
                out.add(new short[] {(short) LevelData.KIND_PATH_POINT, (short) id, (short) p.xs[k], (short) p.ys[k],
                        (short) (k < p.rawSegFlags.length ? p.rawSegFlags[k] : 0), (short) (k + 1 < n ? id + 1 : -1)});
            }
        }
        d.records.clear();
        d.records.addAll(out);
        return d;
    }

    private static boolean sameLine(LevelData.Path p, java.util.List<short[]> chain) {
        if (chain.size() - 1 != p.xs.length || (chain.get(0)[4] & 0xFFFF) != p.flags) return false;
        for (int i = 0; i < p.xs.length; i++) {
            short[] v = chain.get(i + 1);
            if (v[2] != p.xs[i] || v[3] != p.ys[i]) return false;
            if (i < p.rawSegFlags.length && (v[4] & 0xFFFF) != p.rawSegFlags[i]) return false;
        }
        return true;
    }

    static java.util.List<short[]> parseRecords(byte[] data) {
        java.util.List<short[]> out = new java.util.ArrayList<short[]>();
        int pos = 0;
        while (pos < data.length) {
            int n = data[pos++] & 0xFF;
            short[] r = new short[n];
            for (int j = 0; j < n && pos + 1 < data.length; j++, pos += 2) r[j] = (short) ((data[pos] & 0xFF) | (data[pos + 1] & 0xFF) << 8);
            out.add(r);
        }
        return out;
    }
}
