package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Undo and redo. Every change to the document is made by {@link Editor} through {@link #apply},
 * which runs it and keeps how to undo it; the changes between {@link #begin} and {@link #end}
 * (one brush stroke, one paste, one new section) are one step. At most {@link #LIMIT} steps.
 */
public final class History {
    /** One reversible change. */
    public interface Change {
        void redo();

        void undo();
    }

    static final int LIMIT = 200;

    private static final class Step {
        final String label;
        final List<Change> changes = new ArrayList<Change>();

        Step(String label) {
            this.label = label;
        }
    }

    private final List<Step> done = new ArrayList<Step>();
    private final List<Step> undone = new ArrayList<Step>();
    private Step open;
    private int depth;
    /** Bumped on every change, undo and redo (views redraw when it moves). */
    private int version;

    public void begin(String label) {
        if (depth++ == 0) open = new Step(label);
    }

    public void end() {
        if (depth == 0) return;
        if (--depth == 0) {
            if (!open.changes.isEmpty()) {
                done.add(open);
                if (done.size() > LIMIT) done.remove(0);
                undone.clear();
            }
            open = null;
        }
    }

    /** Runs a change and records it (in the open step, or as a step of its own). */
    public void apply(String label, Change c) {
        begin(label);
        c.redo();
        open.changes.add(c);
        version++;
        end();
    }

    public boolean canUndo() {
        return depth == 0 && !done.isEmpty();
    }

    public boolean canRedo() {
        return depth == 0 && !undone.isEmpty();
    }

    public String undoLabel() {
        return done.isEmpty() ? null : done.get(done.size() - 1).label;
    }

    public String redoLabel() {
        return undone.isEmpty() ? null : undone.get(undone.size() - 1).label;
    }

    /** The next undo's words as the history list shows them ("PAINT 12 TILES"), or null. */
    public String undoText() {
        return done.isEmpty() ? null : describe(done.get(done.size() - 1));
    }

    /** The next redo's words, or null. */
    public String redoText() {
        return undone.isEmpty() ? null : describe(undone.get(undone.size() - 1));
    }

    public boolean undo() {
        if (!canUndo()) return false;
        Step s = done.remove(done.size() - 1);
        for (int i = s.changes.size() - 1; i >= 0; i--) s.changes.get(i).undo();
        undone.add(s);
        version++;
        return true;
    }

    public boolean redo() {
        if (!canRedo()) return false;
        Step s = undone.remove(undone.size() - 1);
        for (Change c : s.changes) c.redo();
        done.add(s);
        version++;
        return true;
    }

    public int version() {
        return version;
    }

    public int steps() {
        return done.size();
    }

    /** Steps that can be redone. */
    public int redoSteps() {
        return undone.size();
    }

    /** True while a step is open (between {@link #begin} and {@link #end}: a brush stroke in progress). */
    public boolean inStep() {
        return depth > 0;
    }

    /**
     * The steps for the history list, oldest first: the done ones, then the undone ones (the next redo
     * first). Plain words in capitals ("PAINT 12 TILES", "PLACE SPRING UP"); {@link #current()} marks
     * where the document is.
     */
    public List<String> labels() {
        List<String> out = new ArrayList<String>();
        for (Step s : done) out.add(describe(s));
        for (int i = undone.size() - 1; i >= 0; i--) out.add(describe(undone.get(i)));
        return out;
    }

    /** The index in {@link #labels()} of the last done step (-1: before every step). */
    public int current() {
        return done.size() - 1;
    }

    /**
     * Undoes or redoes until step {@code index} of {@link #labels()} is the last done one (-1: undo
     * them all). Returns the steps moved: negative for undos, positive for redos, 0 if nothing moved.
     */
    public int undoTo(int index) {
        if (depth != 0) return 0;
        int target = Math.max(-1, Math.min(index, done.size() + undone.size() - 1));
        int moved = 0;
        while (current() > target && undo()) moved--;
        while (current() < target && redo()) moved++;
        return moved;
    }

    /** A step's words: the label, with how many cells it changed for paint, fill and erase. */
    static String describe(Step s) {
        String l = s.label == null ? "change" : s.label;
        int n = s.changes.size();
        String up = l.toUpperCase(java.util.Locale.ROOT);
        if (l.equals("paint") || l.equals("fill") || l.equals("erase")) return up + " " + n + (n == 1 ? " TILE" : " TILES");
        if (l.equals("paint background")) return "PAINT " + n + " BACKGROUND " + (n == 1 ? "TILE" : "TILES");
        return up;
    }

    public void clear() {
        done.clear();
        undone.clear();
        version++;
    }
}
