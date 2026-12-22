package unleashed.android.launcher;

import java.io.IOException;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.editor.DocBuilder;
import unleashed.editor.JavaStages;
import unleashed.editor.StageDoc;

/**
 * The stage file a test-play hands the game (StageOverride.testPlay): the document's stage as the
 * player's file (JavaStages' source), with Sonic's start moved to a chosen point if one is given (put
 * up out of the ground there, as the editor's own builds do). The document itself is not changed.
 */
final class TestPlayFile {
    private TestPlayFile() {}

    static byte[] of(StageDoc doc, int[] start) throws IOException {
        if (start == null) return JavaStages.save(doc);
        int[] at = start;
        Stage built = DocBuilder.build(doc, start);
        StageObject st = built.first(StageObject.Kind.PLAYER_START);
        if (st != null) at = new int[] {st.x, st.y};
        LevelData d = DocBuilder.level(doc, at);
        if (doc.name != null) d.name = doc.name;
        return JavaStages.source().save(d);
    }
}
