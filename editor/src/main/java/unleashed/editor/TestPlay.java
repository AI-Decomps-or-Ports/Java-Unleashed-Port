package unleashed.editor;

import java.io.IOException;
import java.util.List;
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

    /** Lives in test-play: enough that dying only sends Sonic back to the last checkpoint. */
    public static final int LIVES = 99;

    /** A session on the document, the player starting with its feet at stage pixel (x, y) (or the stage's start if x &lt; 0). */
    public static AdvanceSession start(StageDoc doc, int x, int y, boolean sound) throws IOException {
        return start(doc, x, y, sound, 3);
    }

    static AdvanceSession start(StageDoc doc, int x, int y, boolean sound, int lives) throws IOException {
        StageDoc.use(doc.variant); // the stage's own build's files (both builds may be loaded)
        Stage s = DocBuilder.build(doc, x < 0 ? null : new int[] {x, y});
        AdvanceStage.Sound snd = sound ? new AdvanceStage.Sound() {
            @Override
            public void play(int effect) {
                Extras.sfx(effect);
            }
        } : null;
        return new AdvanceSession(s, Tuning.unleashed(), lives, snd);
    }

    /** Where a test-play can start: the stage's start, a checkpoint's foot, or any point (the cursor). */
    public static int[] checkpointFoot(StageDoc doc, int n) {
        List<Navigator.Target> cps = new java.util.ArrayList<Navigator.Target>();
        for (Navigator.Target t : Navigator.targets(doc, null)) if (t.kind == Navigator.Kind.CHECKPOINT) cps.add(t);
        if (cps.isEmpty()) return null;
        Navigator.Target t = cps.get(Math.floorMod(n, cps.size()));
        return new int[] {t.x, t.y};
    }

    /**
     * One test-play run: the session, the trail Sonic leaves (drawn back in the editor after),
     * instant restart, dying and coming back at the last checkpoint without leaving (99 lives; if
     * they still run out the run starts again), and the numbers for the speed and state overlay.
     */
    public static final class Run {
        private final StageDoc doc;
        public final int startX, startY;
        private final boolean sound;
        public AdvanceSession session;
        /** Feet points (stage px) every other update; kept after the run for the editor to draw. */
        public final List<int[]> trail = new java.util.ArrayList<int[]>();
        /** Trail points where Sonic died. */
        public final List<int[]> deathsAt = new java.util.ArrayList<int[]>();
        public int deaths, restarts, updates;
        private boolean wasDead;
        public boolean cleared;
        public static final int MAX_TRAIL = 40000;

        /** A run from stage pixel (x, y), or the stage's start if x &lt; 0. */
        public Run(StageDoc doc, int x, int y, boolean sound) throws IOException {
            this.doc = doc;
            this.startX = x;
            this.startY = y;
            this.sound = sound;
            session = start(doc, x, y, sound, LIVES);
        }

        /** One update. Returns false once the stage is cleared or left (QUIT). */
        public boolean tick() {
            session.tick();
            updates++;
            unleashed.advance.physics.Player p = session.stage().player();
            if ((updates & 1) == 0 && trail.size() < MAX_TRAIL) trail.add(new int[] {p.x(), p.y()});
            boolean dead = p.isDead();
            if (dead && !wasDead) {
                deaths++;
                deathsAt.add(new int[] {p.x(), p.y()});
            }
            wasDead = dead;
            int st = session.status();
            if (st == unleashed.port.Gameplay.FAILED) {
                // out of lives: start again from the same point, the trail goes on
                try {
                    session = start(doc, startX, startY, sound, LIVES);
                } catch (IOException e) {
                    return false;
                }
                restarts++;
                return true;
            }
            if (st == unleashed.port.Gameplay.CLEARED) cleared = true;
            return st == unleashed.port.Gameplay.RUNNING;
        }

        /** Back to where this run started, at once (time, rings and objects reset). */
        public void restart() {
            session.stage().restart();
            restarts++;
            trail.add(null); // a break in the trail
        }

        /** The overlay's lines: speed, state, place, rings, time, deaths. */
        public String[] overlay() {
            unleashed.advance.physics.Player p = session.stage().player();
            double vx = p.velX() / 256.0, vy = p.velY() / 256.0;
            long ms = session.stage().timeMs();
            return new String[] {
                String.format(java.util.Locale.ROOT, "SPEED %.1f PX/F  (X %.1f  Y %.1f)", Math.hypot(vx, vy), vx, vy),
                p.state() + (p.isOnGround() ? "  GROUND" : "  AIR") + "  LAYER " + p.layer() + (p.isOnGround() ? "  ANGLE " + p.angle() : "")
                        + (p.isBoosting() ? "  BOOST" : ""),
                "AT " + p.x() + "," + p.y() + String.format(java.util.Locale.ROOT, "   RINGS %d   TIME %d:%02d.%d", session.stage().rings(), ms / 60000, ms / 1000 % 60,
                        ms / 100 % 10),
                "DEATHS " + deaths + "   R: RESTART   ESC / BACK: EDITOR",
            };
        }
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

        /**
         * A stage built elsewhere from {@code e}'s document as it is now (the phone editor's loading thread
         * builds it before the editor is on the screen, so the first frames don't).
         */
        public synchronized void offer(Stage s, Editor e) {
            if (s == null) return;
            stage = s;
            version = e.version();
            doc = e.doc();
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
