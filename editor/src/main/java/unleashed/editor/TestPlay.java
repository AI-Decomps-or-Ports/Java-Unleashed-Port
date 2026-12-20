package unleashed.editor;

import java.io.IOException;
import unleashed.advance.game.AdvanceSession;
import unleashed.advance.game.AdvanceStage;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.Stage;
import unleashed.port.Extras;

/**
 * Test-play: the document built into an Advance stage ({@link DocBuilder}) and played by the
 * Advance runner ({@link AdvanceSession}: the real physics, objects, camera, HUD and pause menu)
 * from a chosen point. The editors drive the session (keys in, frames out) and come back when
 * it ends or the player leaves.
 */
public final class TestPlay {
    private TestPlay() {}

    /** A session on the document, the player starting with its feet at stage pixel (x, y) (or the stage's start if x &lt; 0). */
    public static AdvanceSession start(StageDoc doc, int x, int y, boolean sound) throws IOException {
        Stage s = DocBuilder.build(doc, x < 0 ? null : new int[] {x, y});
        AdvanceStage.Sound snd = sound ? new AdvanceStage.Sound() {
            @Override
            public void play(int effect) {
                Extras.sfx(effect);
            }
        } : null;
        return new AdvanceSession(s, Tuning.unleashed(), 3, snd);
    }

    /** The built stage, cached until the document changes (for the layer view and checks). */
    public static final class Built {
        private Stage stage;
        private int version = -1;
        private StageDoc doc;

        public synchronized Stage get(Editor e) {
            if (stage == null || version != e.version() || doc != e.doc()) {
                stage = DocBuilder.build(e.doc());
                version = e.version();
                doc = e.doc();
            }
            return stage;
        }

        /** The last one built (possibly out of date), or null. */
        public synchronized Stage last() {
            return stage;
        }

        public synchronized boolean current(Editor e) {
            return stage != null && version == e.version() && doc == e.doc();
        }
    }
}
