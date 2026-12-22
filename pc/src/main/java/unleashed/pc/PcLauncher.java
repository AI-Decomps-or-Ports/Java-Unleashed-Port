package unleashed.pc;

import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import unleashed.launcher.BugReport;
import unleashed.launcher.GameFile;
import unleashed.launcher.LastCrash;
import unleashed.launcher.Launcher;
import unleashed.launcher.Platform;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.ReleaseUpdate;
import unleashed.launcher.Screens;
import unleashed.launcher.Ui;

/**
 * The PC launcher: the shared launcher ({@link Launcher}) in the desktop style, with the PC's own main
 * menu, settings and key bindings ({@link PcScreens}), drawn 270 pixels high with
 * {@link Java2dGfx} and scaled up by a whole number with nearest neighbour (sharp, never blurred);
 * the picture is as wide and as tall as the window (a window taller than 16:9 gets more sky, with
 * the header at its top and the bottom bar at its bottom), so nothing is cut off and there are no bars.
 * Mouse first (hover, click), the keyboard (arrows / WASD move, Enter / Space choose, Esc back, Tab the
 * screen's second action, F11 fullscreen) and controllers (hints then show the buttons).
 * The window: resizable, its size, place and monitor remembered, the screen mode and size presets from
 * SETTINGS. PLAY starts the game as its own process ({@link PcGame}) and hides the launcher until the
 * game ends; if the game crashed, REPORT BUG is offered with the crash summary.
 */
final class PcLauncher extends JPanel implements Platform {
    static final String TITLE = "Sonic Unleashed (Java Edition)";
    /** "launcher" settings (PC): the game pauses / sound mutes when the window isn't active; F12's scale; sound output. */
    static final String PAUSE_INACTIVE = "pause_inactive", MUTE_INACTIVE = "mute_inactive",
            SCREENSHOT_SCALE = "screenshot_scale", OUTPUT = "output";
    static final String BOUNDS = "launcher_bounds";
    /** The settings file holding the latest release's news (not backed up). */
    static final String NEWS = "news";
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    /** Java2D's V-Sync on Windows needs this internal package (GameWindow); the game process gets it too. */
    static final String VSYNC_EXPORTS = "--add-exports=java.desktop/sun.java2d.pipe.hw=ALL-UNNAMED";

    private final PcPaths paths;
    private final PcPrefs prefs;
    private final Launcher launcher;
    private final PcScreens screens;
    private final PcUpdates updates;
    private final Java2dGfx gfx = new Java2dGfx();
    private final PcMusic music = new PcMusic();
    private final long t0 = System.nanoTime();
    private JFrame frame;
    private BufferedImage picture;
    private float unit = 0.5f;
    /** Window pixels above the launcher's 540-unit field (pointer positions are taken from here). */
    private volatile int top;
    private final FineText fine = new FineText();
    private String mode;
    private Rectangle windowed;
    private boolean maximized;
    private volatile Process game;
    private volatile boolean padInUse;
    private volatile boolean checkingNews;
    /** The title picture: loaded once from the 240x320 jar (null: none), reset when the jar changes. */
    private volatile BufferedImage title;
    private volatile boolean titleLoaded;
    /** Sound test: the track it plays, or -1. */
    private int testTrack = -1;

    private PcLauncher(PcPaths paths) {
        this.paths = paths;
        this.prefs = new PcPrefs(paths.settings);
        this.launcher = new Launcher(this, prefs);
        this.screens = new PcScreens(launcher, this);
        this.updates = new PcUpdates(launcher, this);
        PcAudio.useOutput(prefs.getString(PrefKeys.LAUNCHER, OUTPUT, ""));
        PcAudio.usePhoneSound(!PrefKeys.pcMusicSound(prefs));
        setBackground(Color.BLACK);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                padInUse = false;
                int vk = e.getKeyCode();
                if (vk == KeyEvent.VK_F11 || (vk == KeyEvent.VK_ENTER && e.isAltDown())) {
                    toggleFullscreen();
                    return;
                }
                if (screens.rawKey(vk)) return;
                int nav = navKey(vk);
                if (nav >= 0) launcher.ui.nav(nav);
            }
        });
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                padInUse = false;
                if (e.getButton() == MouseEvent.BUTTON1) launcher.ui.pointer(Ui.P_DOWN, e.getX(), e.getY() - top, true);
                requestFocusInWindow();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) launcher.ui.pointer(Ui.P_UP, e.getX(), e.getY() - top, true);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                padInUse = false;
                launcher.ui.pointer(Ui.P_MOVE, e.getX(), e.getY() - top, true);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                launcher.ui.pointer(Ui.P_MOVE, e.getX(), e.getY() - top, true);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                launcher.ui.pointerGone();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    /**
     * Launcher keys: arrows / WASD move, Enter / Space / X / K choose, Esc / Backspace back, Tab second
     * action, Page Up / Page Down the previous / next tab, E the main menu's EDITOR drawer; else -1.
     */
    static int navKey(int vk) {
        switch (vk) {
            case KeyEvent.VK_UP: case KeyEvent.VK_W: case KeyEvent.VK_KP_UP: return Ui.NAV_UP;
            case KeyEvent.VK_DOWN: case KeyEvent.VK_S: case KeyEvent.VK_KP_DOWN: return Ui.NAV_DOWN;
            case KeyEvent.VK_LEFT: case KeyEvent.VK_A: case KeyEvent.VK_KP_LEFT: return Ui.NAV_LEFT;
            case KeyEvent.VK_RIGHT: case KeyEvent.VK_D: case KeyEvent.VK_KP_RIGHT: return Ui.NAV_RIGHT;
            case KeyEvent.VK_ENTER: case KeyEvent.VK_SPACE: case KeyEvent.VK_X: case KeyEvent.VK_K: return Ui.NAV_OK;
            case KeyEvent.VK_ESCAPE: case KeyEvent.VK_BACK_SPACE: return Ui.NAV_BACK;
            case KeyEvent.VK_TAB: return Ui.NAV_ALT;
            case KeyEvent.VK_PAGE_UP: return Ui.NAV_PREV_TAB;
            case KeyEvent.VK_PAGE_DOWN: return Ui.NAV_NEXT_TAB;
            case KeyEvent.VK_E: return Ui.NAV_EDITOR; // the main menu's STAGE EDITOR drawer
            default: return -1;
        }
    }

    static void main() throws Exception {
        PcPaths paths = PcPaths.forThisUser();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            LastCrash.record(paths.logs, e); // the app frames only, for REPORT BUG
            e.printStackTrace();
        });
        SwingUtilities.invokeAndWait(() -> {
            PcLauncher p = new PcLauncher(paths);
            JFrame f = new JFrame(TITLE);
            f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            f.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    p.quit();
                }
            });
            f.addWindowFocusListener(new WindowAdapter() {
                @Override
                public void windowLostFocus(WindowEvent e) {
                    if (p.game == null && p.prefs.getBoolean(PrefKeys.LAUNCHER, MUTE_INACTIVE, true)) p.music.pause();
                }

                @Override
                public void windowGainedFocus(WindowEvent e) {
                    if (p.game == null && !p.music.isPlaying()) p.musicChanged();
                }
            });
            f.addComponentListener(new ComponentAdapter() {
                @Override
                public void componentMoved(ComponentEvent e) {
                    p.windowChanged();
                }

                @Override
                public void componentResized(ComponentEvent e) {
                    p.windowChanged();
                }
            });
            PcIcon.apply(f);
            f.setContentPane(p);
            p.frame = f;
            PcWindows.place(f, p, p.prefs, BOUNDS, p.autoSize());
            p.windowed = f.getBounds();
            p.maximized = PcWindows.maximized(f);
            p.mode = PcWindows.WINDOW;
            String m = PcWindows.mode(p.prefs);
            if (PcWindows.WINDOW.equals(m)) f.setVisible(true);
            else p.applyDisplay();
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
                            if (p.game != null || !p.frame.isActive() || p.screens.capturing()) return;
                            p.padInUse = true;
                            p.launcher.ui.nav(navKey);
                        });
                    }

                    @Override
                    public void button(String name) {
                        SwingUtilities.invokeLater(() -> {
                            if (p.game != null || !p.frame.isActive()) return;
                            p.padInUse = true;
                            p.screens.rawButton(name);
                        });
                    }

                    @Override
                    public void used(String type) {
                        if (type != null) p.padPlaystation = unleashed.port.PromptNames.playstationController(type);
                    }
                }, PadMap.parse(p.prefs.getString(PrefKeys.INPUT, PadMap.PREF_KEY, null)));
            }
        });
    }

    /** A 16:9 window: 270 launcher pixels high times the largest whole number that fits the screen. */
    private Dimension autoSize() {
        Rectangle u = PcWindows.usable(frame);
        int k = PixelFit.wholeScale(u.width * 9 / 10, u.height * 9 / 10 - 40, 480, 270);
        return new Dimension(480 * k, 270 * k);
    }

    // ---------------- drawing ----------------

    /** The launcher picture's height: its pixel font is sharp at exactly this size (8-pixel letters). */
    static final int PICTURE_H = 270;

    /**
     * The whole-number scale for a window {@code h} pixels high: the largest that fits the 270-pixel
     * picture (never blurred or uneven letters); the picture then gets extra rows to fill the rest.
     */
    static int scaleFor(int h) {
        return Math.max(1, h / PICTURE_H);
    }

    /**
     * How the launcher fills a {@code w} x {@code h} window (unit-tested): {k, fw, fh, extra, y}: k window
     * pixels per launcher pixel, a picture fw x fh launcher pixels (at least the window, at most one
     * launcher pixel more each way), {@code extra} launcher pixels above the 270-pixel field (as many
     * below), and the picture drawn {@code y} window pixels down (0 or a little less: the part past
     * the window, under one launcher pixel at each edge, is cut).
     */
    static int[] layout(int w, int h) {
        int k = scaleFor(h);
        int fw = (w + k - 1) / k;
        int rows = (h + k - 1) / k; // whole launcher pixels covering the window
        int extra = Math.max(0, (rows - PICTURE_H + 1) / 2); // the same above and below
        int fh = PICTURE_H + 2 * extra;
        int y = (h - fh * k) / 2;
        return new int[] {k, fw, fh, extra, y};
    }

    @Override
    protected void paintComponent(Graphics g) {
        paintFrame((Graphics2D) g, getWidth(), getHeight());
        Toolkit.getDefaultToolkit().sync();
    }

    /** For tests and stills: a launcher with no window, its settings in {@code paths}. */
    static PcLauncher offscreen(PcPaths paths) {
        return new PcLauncher(paths);
    }

    /** For tests and stills: one frame as a {@code w} x {@code h} window shows it. */
    BufferedImage render(int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        paintFrame(g, w, h);
        g.dispose();
        return out;
    }

    Launcher launcher() {
        return launcher;
    }

    PcScreens pcScreens() {
        return screens;
    }

    /** Draws a frame of the launcher on {@code g}, a window {@code w} x {@code h} pixels. */
    private void paintFrame(Graphics2D g2, int w, int h) {
        if (w <= 0 || h <= 0) return;
        int[] lay = layout(w, h);
        int k = lay[0], fw = lay[1], fh = lay[2], extra = lay[3], y = lay[4];
        if (picture == null || picture.getWidth() != fw || picture.getHeight() != fh) {
            picture = new BufferedImage(fw, fh, BufferedImage.TYPE_INT_RGB);
        }
        top = y + extra * k;
        Graphics2D pg = picture.createGraphics();
        unit = PICTURE_H / 540f; // launcher pixels per virtual unit (0.5)
        pg.translate(0, extra); // the 540-unit field, in the middle
        pg.scale(unit, unit);
        gfx.begin(pg);
        fine.begin(unit * k);
        launcher.frame(gfx, fw / unit, fh / unit, unit * k);
        pg.dispose();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.drawImage(picture, 0, y, fw * k, fh * k, null);
        g2.translate(0, top);
        fine.draw(g2, unleashed.launcher.Ui.K_NIGHT);
        g2.translate(0, -top);
    }

    /** Smaller lettering drawn on the window after the scale-up (unused since KEYS & BUTTONS became the KEYBOARD and CONTROLLER tabs). */
    FineText fine() {
        return fine;
    }

    /** For the PC screens: launcher pixels per virtual unit, and the drawing. */
    float unit() {
        return unit;
    }

    Java2dGfx gfx() {
        return gfx;
    }

    /** The title picture from the player's 240x320 jar (loaded in the background the first time), or null. */
    BufferedImage titleImage() {
        if (!titleLoaded) {
            titleLoaded = true;
            File jar = paths.hdJar;
            Thread t = new Thread(() -> title = TitleArt.load(jar), "title-picture");
            t.setDaemon(true);
            t.start();
        }
        return title;
    }

    private void forgetTitle() {
        title = null;
        titleLoaded = false;
    }

    // ---------------- Platform ----------------

    @Override public String name() { return "PC"; }
    @Override public String device() { return "computer"; }
    @Override public String version() { return PcMain.version(); }
    @Override public String commit() { return PcMain.commit(); }
    @Override public String appName() { return "Sonic Unleashed"; }
    @Override public String versionKind() { return "PC"; }
    @Override public long uptimeMillis() { return (System.nanoTime() - t0) / 1_000_000L; }
    @Override public File gameDir() { return paths.game; }
    @Override public boolean touchScreen() { return false; }
    /** MUSIC SOUND: PHONE (Sonivox EAS's instruments, in the jar) and PC (Gervill's own). */
    @Override public boolean musicSounds() { return PcAudio.hasPhoneSound(); }
    @Override public boolean desktop() { return true; }

    private final PcMenuSounds menuSounds = new PcMenuSounds();

    @Override
    public void uiSound(int sound) {
        if (frame == null || game != null) return; // no window (tests), or the game is running
        menuSounds.play(sound, PrefKeys.clampPercent(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.SFX_VOLUME, PrefKeys.DEFAULT_SFX_VOLUME)));
    }
    @Override public boolean padInUse() { return padInUse; }
    /** BUTTON STYLE: AUTO: the SDL type of the controller used last is a PlayStation one. */
    volatile boolean padPlaystation;
    @Override public boolean playstationPad() { return padPlaystation; }
    @Override public Screens screens() { return screens; }
    @Override public boolean updatesInstallInApp() { return false; }

    /** The system's file dialog for one kind of file; null if cancelled. */
    private File pick(String title, String extension, int dialogMode, String suggested) {
        FileDialog d = new FileDialog(frame, title, dialogMode);
        d.setFilenameFilter((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(extension));
        if (suggested != null) d.setFile(suggested);
        else if (WINDOWS) d.setFile("*" + extension); // Windows' dialog ignores the filter but takes a pattern
        d.setVisible(true);
        frame.toFront(); // the keyboard back to the launcher
        requestFocusInWindow();
        String file = d.getFile(), dir = d.getDirectory();
        return file == null || dir == null ? null : new File(dir, file);
    }

    @Override
    public void chooseGameFile() {
        SwingUtilities.invokeLater(() -> {
            File f = pick("Choose your game file (Sonic Unleashed 1.2.9, 176x220, .jar)", ".jar", FileDialog.LOAD, null);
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
            File f = pick("Choose your 240x320 game file (.jar) for VERSION: MOBILE", ".jar", FileDialog.LOAD, null);
            if (f == null) return;
            String why;
            try (InputStream in = new FileInputStream(f)) {
                why = HdJar.install(in, paths.hdJar);
            } catch (IOException e) {
                why = "Couldn't read the file: " + e.getMessage();
            }
            forgetTitle();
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
        forgetTitle();
    }

    /** The command that starts this program again as the game process. */
    static List<String> gameCommand() {
        List<String> cmd = selfCommand();
        cmd.add("--play");
        return cmd;
    }

    /** The command that starts this program again (its arguments to be added). */
    static List<String> selfCommand() {
        List<String> cmd = new ArrayList<>();
        String app = System.getProperty("jpackage.app-path"); // the packaged program's own launcher
        File java = Paths.get(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java").toFile();
        if (app != null && new File(app).isFile()) {
            cmd.add(app);
        } else if (java.isFile()) {
            cmd.add(java.getPath());
            cmd.add("-Dsun.java2d.uiScale=1");
            cmd.add("-Dsun.java2d.dpiaware=true");
            cmd.add(VSYNC_EXPORTS);
            cmd.add(PcAudio.SOUND_EXPORTS); // MUSIC SOUND: PHONE at 22050 Hz
            cmd.add("-cp");
            cmd.add(System.getProperty("java.class.path"));
            cmd.add(PcMain.class.getName());
        } else {
            // a packaged runtime has no java command: start this program's own executable again
            cmd.add(ProcessHandle.current().info().command().orElse("UnleashedJava"));
        }
        return cmd;
    }

    @Override
    public void play() {
        SwingUtilities.invokeLater(this::startGame); // not while the launcher is painting
    }

    private void startGame() {
        launch(gameCommand(), "game.log");
    }

    /** The main menu's EDITOR drawer: once the game file is installed (the editor reads the stages from it). */
    @Override
    public boolean hasEditor() {
        return GameFile.installed(paths.game);
    }

    /** The EDITOR drawer's OPEN EDITOR: the editor in a process of its own, like the game (the launcher waits hidden). */
    @Override
    public void openEditor() {
        SwingUtilities.invokeLater(() -> {
            List<String> cmd = selfCommand();
            cmd.add("--editor");
            launch(cmd, "editor.log");
        });
    }

    private void launch(List<String> command, String logName) {
        if (game != null) return;
        if (!GameFile.installed(paths.game)) {
            launcher.error("NO GAME DATA", "Choose your game file again on the SET UP screen.");
            return;
        }
        music.stop();
        testTrack = -1;
        paths.logs.mkdirs();
        File log = new File(paths.logs, logName);
        // a game (or editor) window with no remembered place opens on the launcher's monitor
        java.awt.GraphicsConfiguration gc = frame.getGraphicsConfiguration();
        if (gc != null) prefs.putString(PrefKeys.DISPLAY, PcWindows.LAUNCHER_SCREEN, PcWindows.formatBounds(gc.getBounds()));
        ProcessBuilder pb = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log);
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
        prefs.reload(); // the game window may have changed the screen mode or its place
        screens.reloadBindings();
        frame.setVisible(true);
        applyDisplay();
        frame.toFront();
        requestFocusInWindow();
        if (code == PcGame.EXIT_NO_DATA) {
            launcher.error("NO GAME DATA", "Choose your game file again on the SET UP screen.");
        } else if (code == PcGame.EXIT_CRASH) {
            // crash help: the summary LastCrash kept (app frames only), shown before anything is sent
            launcher.confirm("THE GAME STOPPED", "It crashed. A short summary was kept (the program's own steps, "
                    + "no files or paths). REPORT BUG shows it to you first; nothing is sent unless you choose to.",
                    "REPORT BUG", "CLOSE", () -> launcher.bugReport.enter(Launcher.S_HOME));
        } else if (code != 0) {
            launcher.error("THE GAME STOPPED", "It was closed from outside (code " + code + "). The details are in "
                    + log.getParent() + ".");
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
        PcAudio.usePhoneSound(!PrefKeys.pcMusicSound(prefs)); // MUSIC SOUND may have changed: the next notes use it
        if (game != null || testTrack >= 0) return;
        boolean active = frame == null || frame.isActive() || !prefs.getBoolean(PrefKeys.LAUNCHER, MUTE_INACTIVE, true);
        boolean on = prefs.getBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, true) && GameFile.installed(paths.game);
        if (!on) {
            music.stop();
            return;
        }
        if (!active) return;
        int track = PrefKeys.validLauncherTrack(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.LAUNCHER_TRACK, 0));
        int mv = PrefKeys.clampPercent(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME));
        music.stop(); // a new volume or track takes effect at once
        music.start(paths.game, track, true, Math.round(60f * mv / 100f));
    }

    /** SETTINGS > SOUND > OUTPUT changed: sound reopens on the new output. */
    void outputChanged() {
        music.stop();
        PcAudio.close();
        PcAudio.useOutput(prefs.getString(PrefKeys.LAUNCHER, OUTPUT, ""));
        musicChanged();
    }

    @Override
    public void playTrack(int track) {
        if (track == Launcher.TRACK_LAUNCHER) {
            testTrack = -1;
            music.stop();
            musicChanged();
        } else if (track == Launcher.TRACK_SILENCE) {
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

    // ---------------- the window ----------------

    @Override
    public void displayChanged() {
        SwingUtilities.invokeLater(this::applyDisplay); // not while the launcher is painting
    }

    /** F11 / Alt+Enter, or the hint bar: between the window and the fullscreen kind last chosen. */
    @Override
    public void toggleFullscreen() {
        String m = PcWindows.mode(prefs);
        PcWindows.saveMode(prefs, PcWindows.WINDOW.equals(m) ? PcWindows.fullscreenKind(prefs) : PcWindows.WINDOW);
        displayChanged();
    }

    private void applyDisplay() {
        String m = PcWindows.mode(prefs);
        if (m.equals(mode) && frame.isVisible()) return;
        if (PcWindows.WINDOW.equals(mode) && frame.isVisible()) {
            maximized = PcWindows.maximized(frame);
            if (!maximized) windowed = frame.getBounds();
        }
        mode = m;
        if (game != null) return;
        PcWindows.show(frame, m, windowed, maximized);
        requestFocusInWindow();
    }

    /** The window moved or changed size: remembered (a plain window), and its size kept for coming back from fullscreen. */
    private void windowChanged() {
        if (!PcWindows.WINDOW.equals(mode) || frame == null || !frame.isShowing() || frame.isUndecorated()) return;
        PcWindows.remember(frame, prefs, BOUNDS);
        maximized = PcWindows.maximized(frame);
        if (!maximized) windowed = frame.getBounds();
    }

    /** SETTINGS > WINDOW SIZE changed: the window takes the preset (in window mode). */
    void windowSizeChanged() {
        prefs.remove(PrefKeys.DISPLAY, GameWindow.BOUNDS); // the game window takes the new size next time
        prefs.remove(PrefKeys.DISPLAY, GameWindow.BOUNDS + PcWindows.MAXIMIZED);
        SwingUtilities.invokeLater(() -> {
            if (!PcWindows.WINDOW.equals(mode)) return;
            if (PcWindows.maximized(frame)) frame.setExtendedState(JFrame.NORMAL);
            maximized = false;
            PcWindows.applySize(frame, this, prefs, autoSize());
            windowed = frame.getBounds();
            PcWindows.remember(frame, prefs, BOUNDS);
        });
    }

    @Override
    public String[][] controls() {
        return new String[][] {
            {"MOVE", "ARROWS OR WASD; D-PAD OR STICK"},
            {"JUMP", "Z, SPACE OR UP; PAD B, X OR Y"},
            {"BOOST / ATTACK / OK", "X, ENTER OR K; PAD A"},
            {"PAUSE / BACK", "ESC, E OR F2; PAD BACK"},
        };
    }

    // ---------------- REPORT BUG ----------------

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

    // ---------------- UPDATES and NEWS ----------------

    @Override public void checkForUpdates() { updates.check(true); }
    @Override public void cancelUpdate() { updates.cancel(); }
    @Override public void automaticUpdatesChanged(boolean enabled) { updates.automaticChanged(enabled); }

    void checkingNews(boolean on) {
        checkingNews = on;
    }

    /** The update check read the latest release: keep its news for the main menu (and for offline). */
    void newsFetched(ReleaseUpdate.News n) {
        prefs.putString(NEWS, "tag", n.tag);
        prefs.putString(NEWS, "notes", n.notes);
        prefs.putString(NEWS, "checked", new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
    }

    PcNews news() {
        String notes = prefs.getString(NEWS, "notes", null), tag = prefs.getString(NEWS, "tag", null);
        if (notes != null && tag != null) return new PcNews(tag, notes, prefs.getString(NEWS, "checked", null), null);
        if (checkingNews) return PcNews.message("Checking this project's GitHub Releases...");
        if (!launcher.updates.automatic()) {
            return PcNews.message("News comes from this project's GitHub Releases when the launcher starts. "
                    + "It's off: turn on AUTO CHECK AT START in UPDATES, or check there.");
        }
        return PcNews.message("No news yet. It is read from this project's GitHub Releases when the launcher "
                + "starts (the internet is needed once; it is kept for offline).");
    }

    // ---------------- FILES ----------------

    void exportSaves() {
        SwingUtilities.invokeLater(() -> {
            String name = "SonicUnleashed-saves-" + new SimpleDateFormat("yyyyMMdd").format(new Date()) + ".zip";
            File f = pick("Back up your saves and settings", ".zip", FileDialog.SAVE, name);
            if (f == null) return;
            if (!f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) f = new File(f.getPath() + ".zip");
            try {
                int n = SaveBackup.export(paths, f);
                launcher.toast("BACKED UP " + n + " FILES");
            } catch (IOException e) {
                launcher.error("COULDN'T BACK UP", String.valueOf(e.getMessage()));
            }
        });
    }

    void importSaves() {
        SwingUtilities.invokeLater(() -> {
            File f = pick("Restore saves and settings from a backup", ".zip", FileDialog.LOAD, null);
            if (f == null) return;
            final SaveBackup.Contents c;
            try {
                c = SaveBackup.read(f);
            } catch (IOException e) {
                launcher.error("CAN'T USE THAT FILE", String.valueOf(e.getMessage()));
                return;
            }
            launcher.confirm("RESTORE SAVES AND SETTINGS?", SaveBackup.describe(c)
                    + " They replace your saves; what you have now is copied to the backups folder first.",
                    "RESTORE", "NO", () -> {
                        try {
                            SaveBackup.restore(paths, c);
                            prefs.reload();
                            screens.reloadBindings();
                            musicChanged();
                            launcher.toast("RESTORED. THE OLD ONES ARE IN BACKUPS");
                        } catch (IOException e) {
                            launcher.error("COULDN'T RESTORE", String.valueOf(e.getMessage()));
                        }
                    });
        });
    }

    void openScreenshots() {
        paths.pictures.mkdirs();
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            launcher.error("SCREENSHOTS", "They are saved in " + paths.pictures + ".");
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Desktop.getDesktop().open(paths.pictures);
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> launcher.error("SCREENSHOTS", "They are saved in " + paths.pictures + "."));
            }
        }, "open-folder");
        t.setDaemon(true);
        t.start();
    }
}
