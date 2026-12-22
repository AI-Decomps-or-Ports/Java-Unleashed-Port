package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;

/**
 * Gets the other style (STYLE: CLASSIC / MOBILE) ready off the UI thread: the other build's jar read and the
 * counterparts worked out ({@link StyleSwitch#prepare}) on a low-priority background thread, which the editors
 * start once the editor is shown (and again for a stage of another zone). So the first STYLE press usually finds
 * it ready; one before that leaves the editor working and the STYLE button saying it is loading, and the switch
 * (with its sweep, {@link StyleSweep}) runs on the UI thread the moment it is ready ({@link #whenReady}).
 */
public final class StyleWarm {
    private final Executor ui;
    /** The zone being got ready on the background thread, or null. */
    private String running;
    /** {zone, what to run on the UI thread once it is ready}. */
    private final List<Object[]> waiting = new ArrayList<Object[]>();
    /** Background threads started (tests). */
    volatile int started;

    /** {@code ui} runs a task on the editor's UI thread (Android: the main handler; PC: the event thread). */
    public StyleWarm(Executor ui) {
        this.ui = ui;
    }

    /** The build whose art the other style shows for a stage of build {@code v}. */
    public static GameVariant other(GameVariant v) {
        return v == GameVariant.MOBILE ? GameVariant.CLASSIC : GameVariant.MOBILE;
    }

    private static String zone(StageDoc d) {
        return d.variant.name() + d.tileset + "/" + d.tile;
    }

    /** True if the other style can be shown for {@code d} without reading the other jar (or there is no other jar). */
    public boolean ready(StageDoc d) {
        GameVariant to = other(d.variant);
        return !GameData.available(to) || StyleSwitch.prepared(d.variant, d.tileset, to, d.tile);
    }

    /** True while the background thread is getting a zone ready. */
    public synchronized boolean loading() {
        return running != null;
    }

    /**
     * Starts getting the other style ready for {@code d} on a low-priority background thread (call it on the UI
     * thread: it notes the parts to get ready there). Nothing if it is ready, already being got ready, or the
     * other build's files aren't here.
     */
    public void start(StageDoc d) {
        final GameVariant from = d.variant, to = other(from);
        final int tileset = d.tileset, cell = d.tile;
        if (!GameData.available(to) || ready(d)) return;
        final String zone = zone(d);
        synchronized (this) {
            if (zone.equals(running)) return;
            running = zone;
        }
        // the parts whose other-build sprites it reads: the tray's and the stage's (copies: the stage goes on changing)
        final List<DocObject> parts = new ArrayList<DocObject>();
        for (Palettes.ObjectEntry e : Palettes.objects()) parts.add(e.template);
        for (Section s : d.sections) for (DocObject o : s.objects) parts.add(o.copy());
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    StyleSwitch.prepare(from, tileset, to, cell, parts);
                } catch (RuntimeException e) {
                    // drawing makes what is missing when it needs it (as before)
                } finally {
                    done(zone);
                }
            }
        }, "style-warm");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        started++;
        t.start();
    }

    private void done(String zone) {
        final List<Runnable> run = new ArrayList<Runnable>();
        synchronized (this) {
            if (zone.equals(running)) running = null;
            for (int i = 0; i < waiting.size(); i++) {
                if (!zone.equals(waiting.get(i)[0])) continue;
                run.add((Runnable) waiting.remove(i--)[1]);
            }
        }
        if (run.isEmpty()) return;
        ui.execute(new Runnable() {
            @Override
            public void run() {
                for (Runnable r : run) r.run();
            }
        });
    }

    /**
     * Runs {@code r} on the UI thread once the other style is ready for {@code d}: here and now if it is, else when
     * the background thread is done (it is started if it isn't running). Call it on the UI thread.
     */
    public void whenReady(StageDoc d, Runnable r) {
        synchronized (this) {
            if (!ready(d)) {
                waiting.add(new Object[] {zone(d), r});
                r = null;
            }
        }
        if (r != null) {
            r.run();
            return;
        }
        start(d);
    }
}
