package unleashed.editor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Undo and redo with feedback (the Mario Maker touch): what the step changed flashes on the
 * stage, and the {@link Mascot} shows which way it went and how many steps are left. The changed
 * places are found by comparing the document before and after the step (cells, objects, ground
 * lines, sections), so every kind of edit flashes without the editor having to report it.
 */
public final class UndoFlash {
    /** How long the flash lasts. */
    public static final long FLASH_MS = 700;

    /** The places (stage px {l, t, r, b}) the last undo or redo changed. */
    public final List<int[]> rects = new ArrayList<int[]>();
    /** The last step's words ("PAINT 12 TILES", "PLACE SPRING UP"), or null. */
    public String label;
    /** +1 after a redo, -1 after an undo, 0 when there was nothing to undo or redo. */
    public int direction;
    /** When the last undo / redo happened (ms; the host's clock), or a large negative before any. */
    public long at = Long.MIN_VALUE / 2;

    /** Undoes one step and works out what flashes. Returns false if there was nothing to undo. */
    public boolean undo(Editor ed, long nowMs) {
        String l = ed.history.undoText();
        if (!ed.history.canUndo()) {
            nothing(nowMs);
            return false;
        }
        Snapshot before = new Snapshot(ed.doc());
        ed.history.undo();
        done(ed, before, l, -1, nowMs);
        return true;
    }

    /** Redoes one step and works out what flashes. Returns false if there was nothing to redo. */
    public boolean redo(Editor ed, long nowMs) {
        String l = ed.history.redoText();
        if (!ed.history.canRedo()) {
            nothing(nowMs);
            return false;
        }
        Snapshot before = new Snapshot(ed.doc());
        ed.history.redo();
        done(ed, before, l, 1, nowMs);
        return true;
    }

    /** Steps the last change moved: 1 for an undo or redo, more after {@link #jumpTo}. */
    public int count;

    /**
     * Goes back (or forward) to step {@code index} of {@link History#labels()} as one flash: TOCK winds
     * the way it went and the caption says how many steps. Returns false if nothing moved.
     */
    public boolean jumpTo(Editor ed, int index, long nowMs) {
        if (index == ed.history.current() || ed.history.inStep()) {
            nothing(nowMs);
            return false;
        }
        Snapshot before = new Snapshot(ed.doc());
        java.util.List<String> labels = ed.history.labels();
        int moved = ed.history.undoTo(index);
        if (moved == 0) {
            nothing(nowMs);
            return false;
        }
        String l = moved < 0 ? labels.get(index + 1) : labels.get(index);
        done(ed, before, l, moved < 0 ? -1 : 1, nowMs);
        count = Math.abs(moved);
        return true;
    }

    private void nothing(long nowMs) {
        rects.clear();
        label = null;
        direction = 0;
        count = 0;
        at = nowMs;
    }

    private void done(Editor ed, Snapshot before, String l, int dir, long nowMs) {
        rects.clear();
        rects.addAll(before.diff(new Snapshot(ed.doc())));
        label = l;
        direction = dir;
        count = 1;
        at = nowMs;
        if (ed.selectedObject != null && ed.sectionOf(ed.selectedObject) == null) ed.selectedObject = null;
    }

    /** The flash's strength now: 1 right after the step, fading to 0 over {@link #FLASH_MS}; it blinks (on / dim) every 120 ms. */
    public float flash(long nowMs) {
        long t = nowMs - at;
        if (t < 0 || t >= FLASH_MS || rects.isEmpty()) return 0;
        float fade = 1 - t / (float) FLASH_MS;
        boolean on = (t / 120) % 2 == 0;
        return on ? fade : fade * 0.35f;
    }

    /** True while the feedback (flash or mascot) is showing: hosts keep redrawing until then. */
    public boolean showing(long nowMs) {
        long t = nowMs - at;
        return t >= 0 && t < Mascot.SHOW_MS;
    }

    /**
     * The line the mascot shows: "UNDO PAINT 12 TILES  (12 LEFT)", "UNDO PLACE RING  (LAST ONE)" when no
     * undo step is left, "UNDO 5 STEPS  (3 LEFT)" after a jump in the history list, or "NOTHING THERE".
     */
    public String caption(Editor ed) {
        if (direction == 0) return "NOTHING THERE";
        String what = count > 1 ? " " + count + " STEPS" : label == null ? "" : " " + label.toUpperCase(java.util.Locale.ROOT);
        int left = direction < 0 ? ed.history.steps() : ed.history.redoSteps();
        String tail = left == 0 ? "LAST ONE" : left + " LEFT";
        return (direction < 0 ? "UNDO" : "REDO") + what + "  (" + tail + ")";
    }

    /** The document's cells, objects, lines and sections at one moment (copies, compared by identity). */
    static final class Snapshot {
        final int tile;
        final Map<Section, int[][]> cells = new IdentityHashMap<Section, int[][]>();
        final Map<Section, int[]> place = new IdentityHashMap<Section, int[]>();
        final Map<DocObject, int[]> objects = new IdentityHashMap<DocObject, int[]>();
        final Map<DocPath, int[]> paths = new IdentityHashMap<DocPath, int[]>();

        Snapshot(StageDoc d) {
            tile = d.tile;
            for (Section s : d.sections) {
                cells.put(s, new int[][] {s.tiles.clone(), s.flips.clone(), s.coll.clone()});
                place.put(s, new int[] {s.px(), s.py(), s.widthPx(), s.heightPx()});
                for (DocObject o : s.objects) objects.put(o, objectKey(s, o));
                for (DocPath p : s.paths) paths.put(p, pathKey(s, p));
            }
        }

        /** {stage x, stage y, l, t, r, b (bounds), kind, activation, params...}. */
        static int[] objectKey(Section s, DocObject o) {
            int[] b = safeBounds(o);
            int[] k = new int[8 + o.params.length];
            k[0] = s.px() + o.x;
            k[1] = s.py() + o.y;
            System.arraycopy(b, 0, k, 2, 4);
            k[6] = o.kind;
            k[7] = o.activation;
            System.arraycopy(o.params, 0, k, 8, o.params.length);
            return k;
        }

        static int[] safeBounds(DocObject o) {
            try {
                return Art.drawnBounds(o); // the flash rings the picture as drawn (in the chosen style)
            } catch (RuntimeException e) {
                return new int[] {-8, -16, 8, 0};
            }
        }

        static int[] pathKey(Section s, DocPath p) {
            int n = p.points();
            int[] k = new int[2 + n * 3];
            k[0] = p.flags;
            k[1] = n;
            for (int i = 0; i < n; i++) {
                k[2 + i * 3] = s.px() + p.xs[i];
                k[3 + i * 3] = s.py() + p.ys[i];
                k[4 + i * 3] = p.segFlags != null && i < p.segFlags.length ? p.segFlags[i] : 0;
            }
            return k;
        }

        /** The places that differ between this snapshot and a later one. */
        List<int[]> diff(Snapshot now) {
            List<int[]> out = new ArrayList<int[]>();
            // sections added, removed or moved: the whole section
            for (Map.Entry<Section, int[]> e : place.entrySet()) {
                int[] p = now.place.get(e.getKey());
                if (p == null || !java.util.Arrays.equals(p, e.getValue())) out.add(box(e.getValue()));
            }
            for (Map.Entry<Section, int[]> e : now.place.entrySet()) {
                int[] p = place.get(e.getKey());
                if (p == null || !java.util.Arrays.equals(p, e.getValue())) out.add(box(e.getValue()));
            }
            // cells: one box around the changed cells of each section
            for (Map.Entry<Section, int[][]> e : cells.entrySet()) {
                Section s = e.getKey();
                int[][] a = e.getValue(), b = now.cells.get(s);
                if (b == null || !java.util.Arrays.equals(place.get(s), now.place.get(s))) continue;
                int l = Integer.MAX_VALUE, t = Integer.MAX_VALUE, r = Integer.MIN_VALUE, bt = Integer.MIN_VALUE;
                for (int i = 0; i < a[0].length; i++) {
                    if (a[0][i] != b[0][i] || a[1][i] != b[1][i] || a[2][i] != b[2][i]) {
                        int cx = i % s.cols, cy = i / s.cols;
                        l = Math.min(l, cx);
                        r = Math.max(r, cx);
                        t = Math.min(t, cy);
                        bt = Math.max(bt, cy);
                    }
                }
                if (l <= r) out.add(new int[] {s.px() + l * tile, s.py() + t * tile, s.px() + (r + 1) * tile, s.py() + (bt + 1) * tile});
            }
            // objects: where they were and where they are
            for (Map.Entry<DocObject, int[]> e : objects.entrySet()) {
                int[] k = now.objects.get(e.getKey());
                if (k == null || !java.util.Arrays.equals(k, e.getValue())) out.add(objectBox(e.getValue()));
                if (k != null && !java.util.Arrays.equals(k, e.getValue())) out.add(objectBox(k));
            }
            for (Map.Entry<DocObject, int[]> e : now.objects.entrySet()) {
                if (!objects.containsKey(e.getKey())) out.add(objectBox(e.getValue()));
            }
            // ground lines
            for (Map.Entry<DocPath, int[]> e : paths.entrySet()) {
                int[] k = now.paths.get(e.getKey());
                if (k == null || !java.util.Arrays.equals(k, e.getValue())) out.add(pathBox(e.getValue()));
                if (k != null && !java.util.Arrays.equals(k, e.getValue())) out.add(pathBox(k));
            }
            for (Map.Entry<DocPath, int[]> e : now.paths.entrySet()) {
                if (!paths.containsKey(e.getKey())) out.add(pathBox(e.getValue()));
            }
            return dedupe(out);
        }

        static int[] box(int[] place) {
            return new int[] {place[0], place[1], place[0] + place[2], place[1] + place[3]};
        }

        static int[] objectBox(int[] k) {
            return new int[] {k[0] + k[2], k[1] + k[3], k[0] + k[4], k[1] + k[5]};
        }

        static int[] pathBox(int[] k) {
            int l = Integer.MAX_VALUE, t = Integer.MAX_VALUE, r = Integer.MIN_VALUE, b = Integer.MIN_VALUE;
            for (int i = 0; i < k[1]; i++) {
                l = Math.min(l, k[2 + i * 3]);
                r = Math.max(r, k[2 + i * 3]);
                t = Math.min(t, k[3 + i * 3]);
                b = Math.max(b, k[3 + i * 3]);
            }
            return l > r ? new int[] {0, 0, 0, 0} : new int[] {l - 2, t - 2, r + 2, b + 2};
        }

        static List<int[]> dedupe(List<int[]> in) {
            List<int[]> out = new ArrayList<int[]>();
            outer:
            for (int[] a : in) {
                for (int[] b : out) if (java.util.Arrays.equals(a, b)) continue outer;
                out.add(a);
            }
            return out;
        }
    }
}
