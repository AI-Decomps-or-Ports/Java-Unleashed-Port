package unleashed.pc;

import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import unleashed.launcher.BugReport;
import unleashed.launcher.GameFile;
import unleashed.launcher.Launcher;
import unleashed.launcher.Platform;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Ui;

/**
 * The PC launcher: the shared launcher screens ({@link Launcher}) in a window, drawn about 270 pixels
 * high with {@link Java2dGfx} and scaled up by a whole number with nearest neighbour (sharp, never
 * blurred). Mouse, keyboard (arrows / WASD move, Enter / Space / X OK, Esc / Backspace back) and
 * controllers. PLAY starts the game as its own process ({@link PcGame}) and hides the launcher until
 * the game ends.
 */
final class PcLauncher extends JPanel implements Platform {
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    private final PcPaths paths;
    private final PcPrefs prefs;
    private final Launcher launcher;
    private final PcUpdates updates;
    private final Java2dGfx gfx = new Java2dGfx();
    private final PcMusic music = new PcMusic();
    private final long t0 = System.nanoTime();
    private JFrame frame;
    private BufferedImage picture;
    private boolean fullscreen;
    private Rectangle windowedBounds;
    private volatile Process game;
    /** Sound test: the track it plays, or -1. */
    private int testTrack = -1;

    private PcLauncher(PcPaths paths) {
        this.paths = paths;
        this.prefs = new PcPrefs(paths.settings);
        this.launcher = new Launcher(this, prefs);
        this.updates = new PcUpdates(launcher);
        setBackground(Color.BLACK);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int vk = e.getKeyCode();
                if (vk == KeyEvent.VK_F11 || (vk == KeyEvent.VK_ENTER && e.isAltDown())) {
                    prefs.putBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, !fullscreen);
                    displayChanged();
                    return;
                }
                int nav = navKey(vk);
                if (nav >= 0) launcher.ui.nav(nav);
            }
        });
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) launcher.ui.pointer(Ui.P_DOWN, e.getX(), e.getY(), true);
                requestFocusInWindow();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) launcher.ui.pointer(Ui.P_UP, e.getX(), e.getY(), true);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                launcher.ui.pointer(Ui.P_MOVE, e.getX(), e.getY(), true);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                launcher.ui.pointer(Ui.P_MOVE, e.getX(), e.getY(), true);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                launcher.ui.pointerGone();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    /** Launcher keys: arrows / WASD move, Enter / Space / X / K OK, Esc / Backspace back; else -1. */
    static int navKey(int vk) {
        switch (vk) {
            case KeyEvent.VK_UP: case KeyEvent.VK_W: case KeyEvent.VK_KP_UP: return Ui.NAV_UP;
            case KeyEvent.VK_DOWN: case KeyEvent.VK_S: case KeyEvent.VK_KP_DOWN: return Ui.NAV_DOWN;
            case KeyEvent.VK_LEFT: case KeyEvent.VK_A: case KeyEvent.VK_KP_LEFT: return Ui.NAV_LEFT;
            case KeyEvent.VK_RIGHT: case KeyEvent.VK_D: case KeyEvent.VK_KP_RIGHT: return Ui.NAV_RIGHT;
            case KeyEvent.VK_ENTER: case KeyEvent.VK_SPACE: case KeyEvent.VK_X: case KeyEvent.VK_K: return Ui.NAV_OK;
            case KeyEvent.VK_ESCAPE: case KeyEvent.VK_BACK_SPACE: return Ui.NAV_BACK;
            default: return -1;
        }
    }

    static void main() throws Exception {
        PcPaths paths = PcPaths.forThisUser();
        SwingUtilities.invokeAndWait(() -> {
            PcLauncher p = new PcLauncher(paths);
            JFrame f = new JFrame("Sonic Unleashed");
            f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            f.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    p.quit();
                }

                @Override
                public void windowIconified(WindowEvent e) {
                    p.music.pause();
                }

                @Override
                public void windowDeiconified(WindowEvent e) {
                    p.musicChanged();
                }
            });
            PcIcon.apply(f);
            f.setContentPane(p);
            p.frame = f;
            GraphicsConfiguration gc = f.getGraphicsConfiguration();
            Rectangle screen = gc.getBounds();
            java.awt.Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
            // a 16:9 window, 270 launcher pixels high times the largest whole number that fits
            int k = PixelFit.wholeScale((screen.width - in.left - in.right) * 9 / 10,
                    (screen.height - in.top - in.bottom) * 9 / 10 - 40, 480, 270);
            p.setPreferredSize(new Dimension(480 * k, 270 * k));
            f.pack();
            f.setLocationRelativeTo(null);
            p.windowedBounds = f.getBounds();
            if (p.prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, false)) p.applyDisplay();
            else f.setVisible(true);
            p.requestFocusInWindow();
            new Timer(16, a -> p.repaint()).start();
            p.musicChanged();
            p.updates.start();
            if (p.prefs.getBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, true)) {
                Gamepads.start(new Gamepads.Sink() {
                    @Override
                    public void game(String source, int code) {
                    }

                    @Override
                    public void nav(int navKey) {
                        SwingUtilities.invokeLater(() -> {
                            if (p.game == null && p.frame.isActive()) p.launcher.ui.nav(navKey);
                        });
                    }
                });
            }
        });
    }

    // ---------------- drawing ----------------

    /** The whole-number scale for a window {@code h} pixels high (the launcher is drawn about 270 high). */
    static int scaleFor(int h) {
        return Math.max(1, Math.round(h / 270f));
    }

    @Override
    protected void paintComponent(Graphics g) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int k = scaleFor(h);
        int fw = (w + k - 1) / k, fh = (h + k - 1) / k;
        if (picture == null || picture.getWidth() != fw || picture.getHeight() != fh) {
            picture = new BufferedImage(fw, fh, BufferedImage.TYPE_INT_RGB);
        }
        Graphics2D pg = picture.createGraphics();
        float unit = fh / 540f; // launcher pixels per virtual unit
        pg.scale(unit, unit);
        gfx.begin(pg);
        launcher.frame(gfx, fw / unit, unit * k);
        pg.dispose();
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.drawImage(picture, 0, 0, fw * k, fh * k, null);
        Toolkit.getDefaultToolkit().sync();
    }

    // ---------------- Platform ----------------

    @Override
    public String name() {
        return "PC";
    }

    @Override
    public String device() {
        return "computer";
    }

    @Override
    public String version() {
        return PcMain.version();
    }

    @Override
    public String commit() {
        return PcMain.commit();
    }

    @Override
    public long uptimeMillis() {
        return (System.nanoTime() - t0) / 1_000_000L;
    }

    @Override
    public File gameDir() {
        return paths.game;
    }

    /** A file picker for .jar files (the system's own dialog); null if cancelled. */
    private File pickJar(String title) {
        FileDialog d = new FileDialog(frame, title, FileDialog.LOAD);
        d.setFilenameFilter((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (WINDOWS) d.setFile("*.jar"); // Windows' dialog ignores the filter but takes a pattern
        d.setVisible(true);
        frame.toFront(); // the keyboard back to the launcher
        requestFocusInWindow();
        String file = d.getFile(), dir = d.getDirectory();
        return file == null || dir == null ? null : new File(dir, file);
    }

    @Override
    public void chooseGameFile() {
        SwingUtilities.invokeLater(() -> {
            File f = pickJar("Choose your game file (Sonic Unleashed 1.2.9, 176x220, .jar)");
            if (f == null) return;
            GameFile.Check c;
            try (InputStream in = new FileInputStream(f)) {
                c = GameFile.check(in);
            } catch (IOException e) {
                launcher.error("CAN'T READ THAT FILE", String.valueOf(e.getMessage()));
                return;
            }
            launcher.fileChosen(f.getName(), c);
        });
    }

    @Override
    public void chooseHdJar() {
        SwingUtilities.invokeLater(() -> {
            File f = pickJar("Choose your 240x320 game file (.jar) for the MOBILE JAVA art");
            if (f == null) return;
            String why;
            try (InputStream in = new FileInputStream(f)) {
                why = HdJar.install(in, paths.hdJar);
            } catch (IOException e) {
                why = "Couldn't read the file: " + e.getMessage();
            }
            launcher.hdJarChosen(why);
        });
    }

    @Override
    public boolean hasHdJar() {
        return paths.hdJar.isFile();
    }

    @Override
    public void forgetHdJar() {
        if (!paths.hdJar.delete() && paths.hdJar.exists()) launcher.toast("COULDN'T REMOVE THE JAR");
    }

    /** The command that starts this program again as the game process. */
    static List<String> gameCommand() {
        List<String> cmd = new ArrayList<>();
        String app = System.getProperty("jpackage.app-path"); // the packaged program's own launcher
        File java = Paths.get(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java").toFile();
        if (app != null && new File(app).isFile()) {
            cmd.add(app);
        } else if (java.isFile()) {
            cmd.add(java.getPath());
            cmd.add("-Dsun.java2d.uiScale=1");
            cmd.add("-cp");
            cmd.add(System.getProperty("java.class.path"));
            cmd.add(PcMain.class.getName());
        } else {
            // a packaged runtime has no java command: start this program's own executable again
            cmd.add(ProcessHandle.current().info().command().orElse("SonicUnleashed"));
        }
        cmd.add("--play");
        return cmd;
    }

    @Override
    public void play() {
        SwingUtilities.invokeLater(this::startGame); // not while the launcher is painting
    }

    private void startGame() {
        if (game != null) return;
        if (!GameFile.installed(paths.game)) {
            launcher.error("NO GAME DATA", "Choose your game file again on the SET UP screen.");
            return;
        }
        music.stop();
        testTrack = -1;
        paths.logs.mkdirs();
        File log = new File(paths.logs, "game.log");
        ProcessBuilder pb = new ProcessBuilder(gameCommand()).redirectErrorStream(true)
                .redirectOutput(log);
        final Process p;
        try {
            p = pb.start();
        } catch (IOException e) {
            launcher.error("THE GAME DIDN'T START", String.valueOf(e.getMessage()));
            musicChanged();
            return;
        }
        game = p;
        frame.setVisible(false);
        Thread waiter = new Thread(() -> {
            int code;
            try {
                code = p.waitFor();
            } catch (InterruptedException e) {
                code = -1;
            }
            final int exit = code;
            SwingUtilities.invokeLater(() -> gameEnded(exit, log));
        }, "game-process");
        waiter.setDaemon(true);
        waiter.start();
    }

    private void gameEnded(int code, File log) {
        game = null;
        prefs.reload(); // the game window may have changed the fullscreen setting
        if (fullscreen != prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, false)) applyDisplay();
        frame.setVisible(true);
        frame.toFront();
        requestFocusInWindow();
        if (code == PcGame.EXIT_NO_DATA) {
            launcher.error("NO GAME DATA", "Choose your game file again on the SET UP screen.");
        } else if (code != 0) {
            launcher.error("THE GAME STOPPED", "Something went wrong (code " + code + "). The details are in "
                    + log.getParent() + ". Please report it (REPORT BUG), without game files.");
        }
        musicChanged();
    }

    @Override
    public void quit() {
        music.stop();
        PcAudio.close();
        frame.dispose();
        System.exit(0);
    }

    @Override
    public void musicChanged() {
        if (game != null || testTrack >= 0) return;
        boolean on = prefs.getBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, true) && GameFile.installed(paths.game);
        if (!on) {
            music.stop();
            return;
        }
        int track = PrefKeys.validLauncherTrack(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.LAUNCHER_TRACK, 0));
        int mv = PrefKeys.clampPercent(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME));
        music.start(paths.game, track, true, Math.round(60f * mv / 100f));
    }

    @Override
    public void playTrack(int track) {
        if (track == Launcher.TRACK_LAUNCHER) {
            testTrack = -1;
            music.stop();
            musicChanged();
        } else if (track == Launcher.TRACK_SILENCE) {
            testTrack = -1;
            music.stop();
            testTrack = -2; // keeps the launcher music off while the sound test is open
        } else {
            int mv = PrefKeys.clampPercent(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME));
            music.stop();
            testTrack = track;
            music.start(paths.game, track, PrefKeys.isMusic(track), Math.round(Math.max(15f, 80f * mv / 100f)));
        }
    }

    @Override
    public int playingTrack() {
        return testTrack >= 0 && music.isPlaying() && music.track() == testTrack ? testTrack : -1;
    }

    @Override
    public int widescreenWidth() {
        Rectangle b = frame.getGraphicsConfiguration().getBounds();
        return PrefKeys.widescreenWidth(b.width, b.height);
    }

    @Override
    public boolean touchScreen() {
        return false;
    }

    @Override
    public void displayChanged() {
        SwingUtilities.invokeLater(this::applyDisplay); // not while the launcher is painting
    }

    private void applyDisplay() {
        boolean on = prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, false);
        if (frame.isVisible() && on == fullscreen) return;
        if (!fullscreen && frame.isVisible()) windowedBounds = frame.getBounds();
        fullscreen = on;
        Rectangle screen = frame.getGraphicsConfiguration().getBounds();
        boolean show = game == null;
        frame.dispose();
        frame.setUndecorated(on);
        frame.setBounds(on ? screen : windowedBounds);
        if (show) frame.setVisible(true);
        requestFocusInWindow();
    }

    @Override
    public String appName() {
        return "Sonic Unleashed";
    }

    @Override
    public String versionKind() {
        return "PC";
    }

    @Override
    public BugReport bugReport() {
        return PcBugReport.collect(paths, prefs);
    }

    @Override
    public boolean copyText(String text) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Opens a GitHub page of this project in the browser (on its own thread: browse() can be slow). */
    @Override
    public boolean openUrl(String url) {
        if (!PcBugReport.allowedUrl(url) || !Desktop.isDesktopSupported()
                || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            return false;
        }
        final URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        Thread t = new Thread(() -> {
            try {
                Desktop.getDesktop().browse(uri);
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> launcher.toast("NO BROWSER: COPY THE REPORT INSTEAD"));
            }
        }, "browse");
        t.setDaemon(true);
        t.start();
        return true;
    }

    @Override
    public void checkForUpdates() {
        updates.check(true);
    }

    @Override
    public void cancelUpdate() {
        updates.cancel();
    }

    @Override
    public void automaticUpdatesChanged(boolean enabled) {
        updates.automaticChanged(enabled);
    }

    @Override
    public boolean updatesInstallInApp() {
        return false;
    }

    @Override
    public String[][] controls() {
        return new String[][] {
            {"MOVE", "ARROWS OR WASD; D-PAD OR STICK"},
            {"JUMP", "Z, SPACE OR UP; PAD B"},
            {"BOOST / ATTACK / OK", "X, ENTER OR K; PAD A"},
            {"DIAGONAL JUMP", "1 / 3; PAD X / Y"},
            {"CROUCH", "DOWN OR S; PAD LB / RB"},
            {"SELECT", "Q OR F1; PAD START"},
            {"PAUSE / BACK", "ESC, E OR F2; PAD BACK"},
            {"FULLSCREEN", "F11 OR ALT+ENTER"},
        };
    }
}
