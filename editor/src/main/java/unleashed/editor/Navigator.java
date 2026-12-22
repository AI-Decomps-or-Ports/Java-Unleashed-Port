package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Places to jump to: the start, the goal, every checkpoint, every section and (after a check)
 * every problem that has a place. Stage pixels; the editors centre the view there.
 */
public final class Navigator {
    private Navigator() {}

    public enum Kind { START, GOAL, CHECKPOINT, SECTION, PROBLEM }

    public static final class Target {
        public final Kind kind;
        public final String label;
        public final int x, y;

        Target(Kind kind, String label, int x, int y) {
            this.kind = kind;
            this.label = label;
            this.x = x;
            this.y = y;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** The targets, in order: start, checkpoints (left to right), goal, sections, problems. */
    public static List<Target> targets(StageDoc doc, Validator.Report report) {
        List<Target> out = new ArrayList<Target>();
        for (Object[] so : doc.starts()) out.add(at(Kind.START, "START", so));
        List<Object[]> cps = doc.all(o -> o.kind == 26);
        cps.sort((a, b) -> Integer.compare(((Section) a[0]).px() + ((DocObject) a[1]).x, ((Section) b[0]).px() + ((DocObject) b[1]).x));
        int n = 1;
        for (Object[] so : cps) out.add(at(Kind.CHECKPOINT, "CHECKPOINT " + n++, so));
        for (Object[] so : doc.goals()) {
            Section s = (Section) so[0];
            DocObject o = (DocObject) so[1];
            int[] r = o.region();
            out.add(new Target(Kind.GOAL, "GOAL", s.px() + (r[0] + r[2]) / 2, s.py() + r[3]));
        }
        for (int i = 0; i < doc.sections.size(); i++) {
            Section s = doc.sections.get(i);
            out.add(new Target(Kind.SECTION, "SECTION " + (i + 1) + " " + s.name, s.px() + Math.min(s.widthPx() / 2, 240), s.py() + s.heightPx() / 2));
        }
        if (report != null) {
            for (Validator.Issue i : report.issues) {
                if (i.hasPlace()) out.add(new Target(Kind.PROBLEM, (i.error ? "ERROR: " : "") + i.text, i.x, i.y));
            }
        }
        return out;
    }

    static Target at(Kind k, String label, Object[] so) {
        Section s = (Section) so[0];
        DocObject o = (DocObject) so[1];
        return new Target(k, label, s.px() + o.x, s.py() + o.y - (k == Kind.CHECKPOINT ? -45 : 16));
    }

    /** The first target of a kind, or null. */
    public static Target first(List<Target> ts, Kind k) {
        for (Target t : ts) if (t.kind == k) return t;
        return null;
    }

    /** The next target of a kind after the one nearest x (wrapping), for "next checkpoint / problem". */
    public static Target next(List<Target> ts, Kind k, int fromX) {
        Target first = null, best = null;
        for (Target t : ts) {
            if (t.kind != k) continue;
            if (first == null || t.x < first.x) first = t;
            if (t.x > fromX + 8 && (best == null || t.x < best.x)) best = t;
        }
        return best != null ? best : first;
    }
}
