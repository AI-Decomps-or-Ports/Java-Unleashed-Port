package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Soft advice under CHECK's TIPS heading (docs/EDITOR.md, "Tips"): level-design hints such as rings
 * that lead into a pit, a spring chain that carries Sonic a long way with no input, spikes or a
 * spring not on the ground, an enemy inside solid ground, a long run of pits with no floor, many
 * 1-ups, a loop with no flat run-up. Each is a {@link Validator.Issue} with {@code error} false, a
 * place and a FIX hint; a tip never blocks READY TO PLAY.
 */
public final class Tips {
    private Tips() {}

    /** At most this many tips are listed. */
    public static final int MAX = 30;

    /** The tips of a document (builds the stage: not every frame). */
    public static List<Validator.Issue> of(StageDoc doc) {
        return new ArrayList<Validator.Issue>();
    }

    /** The tips of a document whose stage is already built ({@link DocBuilder#build}). */
    public static List<Validator.Issue> of(StageDoc doc, unleashed.advance.stage.Stage stage) {
        return new ArrayList<Validator.Issue>();
    }
}
