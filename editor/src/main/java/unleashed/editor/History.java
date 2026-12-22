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

    public void clear() {
        done.clear();
        undone.clear();
        version++;
    }
}
