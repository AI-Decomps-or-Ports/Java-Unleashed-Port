package unleashed.pc.editor;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.text.JTextComponent;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject.Kind;
import unleashed.editor.DocFormat;
import unleashed.editor.DocObject;
import unleashed.editor.Editor;
import unleashed.editor.Navigator;
import unleashed.editor.Palettes;
import unleashed.editor.RingTool;
import unleashed.editor.Section;
import unleashed.editor.Sections;
import unleashed.editor.Shapes;
import unleashed.editor.Stamp;
import unleashed.editor.Stamps;
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlay;
import unleashed.editor.Validator;
import unleashed.editor.Versions;

/**
 * The PC stage editor (docs/EDITOR.md):
 * <pre>
 * desktop editor --jar game.jar [--level n | --open file.stage.json] [--shots /tmp/editor2]
 * </pre>
 * Tiles and sprites are read from the game jar; files hold ids and positions only. {@code --shots}
 * runs a scripted tour and saves screenshots (game art: under /tmp only), then quits. The editor's
 * own things (autosaved versions, stamps, the recent files) are kept in {@code ~/.unleashed-editor}.
 */
public final class EditorApp {
    private final Editor editor;
    /** The STYLE button (CLASSIC / MOBILE). */
    private JButton styleButton;
    /** BUILD (Mario Maker's side) or PRO (the Sonic editors' tools). */
    private unleashed.editor.EditorViews.View view = unleashed.editor.EditorViews.View.BUILD;
    private JButton viewButton;
    /** The BUILD view's parts bar: groups, the parts of the chosen group, the recent ones. */
    private final JPanel partsBar = new JPanel(new WrapLayout(FlowLayout.LEFT, 3, 2));
    private unleashed.editor.BuildParts.Group partsGroup = unleashed.editor.BuildParts.Group.values()[0];
    private final unleashed.editor.BuildParts recent = new unleashed.editor.BuildParts();
    /** The PRO view's overlays: gates (loops and switches), the ground angles of collision layer A or B. */
    private boolean showGates, showAngles;
    private int angleLayer;
    /** The other build's jar (--other-jar or picked), for the style switch and test-play in that style. */
    static String otherJarPath;

    /** Starts the Java port with a stage file as level {@code level} (the PC app: its game process). */
    public interface GamePlayer {
        /** The game's process (the editor takes the test-play back when it ends), or null if not known. */
        Process play(File stageFile, int level) throws Exception;
    }

    /** Test-play in the Java port itself; null: the editor's own quick test-play (Advance side only). */
    static GamePlayer gamePlayer;
    /** The player's own stages (FILE dialogs start here); null: the home folder. */
    static File stagesDir;
    /** The game data the launcher installed: never saved into (the game's own stages stay as they are). */
    static File gameDir;
    /** Stage files the Java port plays (beside the editor's .stage.json document). */
    public static final String LEVEL_EXT = ".level";

    /**
     * The PC app's editor (PcMain --editor): the game data the launcher installed, the 240x320 jar if the
     * player added one, the editor's own folder (versions, stamps, recent files, test files) and the
     * player's stages folder. Opens the last stage worked on, or Chun-Nan act 1.
     */
    public static void openForPc(File gameData, File hdJar, File home, File stages, GamePlayer player) throws Exception {
        GameData.installPath(gameData);
        gameDir = gameData;
        if (hdJar != null && hdJar.isFile()) {
            GameData.installAlternatePath(hdJar);
            otherJarPath = hdJar.getPath();
        }
        home.mkdirs();
        stages.mkdirs();
        stagesDir = stages;
        gamePlayer = player;
        File last = null;
        for (String r : Versions.recent(new File(home, "recent.txt"))) {
            if (new File(r).isFile()) { last = new File(r); break; }
        }
        StageDoc doc = null;
        if (last != null) {
            try {
                doc = readStage(last);
            } catch (Exception e) {
                last = null;
            }
        }
        if (doc == null) doc = unleashed.editor.JavaStages.open(0);
        final StageDoc d = doc;
        final File f = last;
        SwingUtilities.invokeAndWait(() -> {
            EditorApp app = new EditorApp(d, home);
            if (f != null) app.file = f;
            app.show(false);
        });
    }

    /** A stage file: the editor's document (.stage.json) or a Java port stage file (.level). */
    static StageDoc readStage(File f) throws Exception {
        if (f.getName().endsWith(LEVEL_EXT)) return unleashed.editor.JavaStages.read(java.nio.file.Files.readAllBytes(f.toPath()));
        try (InputStream in = new FileInputStream(f)) {
            return DocFormat.read(in);
        }
    }

    /** True if {@code f} is in the installed game data's folder ({@link #gameDir}), where nothing is saved. */
    static boolean insideGameData(File f) {
        if (gameDir == null || f == null) return false;
        try {
            java.nio.file.Path game = gameDir.getCanonicalFile().toPath(), p = f.getCanonicalFile().toPath();
            return p.startsWith(game);
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** The Java port's stage file beside a document {@code name.stage.json}: {@code name.level}. */
    static File levelFileFor(File doc) {
        String n = doc.getName();
        if (n.endsWith(LEVEL_EXT)) return doc;
        n = n.endsWith(".stage.json") ? n.substring(0, n.length() - 11) : n.endsWith(".json") ? n.substring(0, n.length() - 5) : n;
        return new File(doc.getParentFile(), n + LEVEL_EXT);
    }

    /** The stage's tile size (16, or 20 for the 240x320 build's stages). */
    private int T() {
        return editor.doc().tile;
    }
    private final JFrame frame = new JFrame("Unleashed stage editor");
    private final EditorCanvas canvas;
    private final EditorMinimap minimap;
    private final EditorPlayPanel play = new EditorPlayPanel();
    private final CardLayout cards = new CardLayout();
    private final JPanel centre = new JPanel(cards);
    private final JLabel status = new JLabel(" ");
    private final JLabel where = new JLabel(" ");
    private final DefaultListModel<Section> sectionModel = new DefaultListModel<>();
    private final JList<Section> sectionList = new JList<>(sectionModel);
    private final EditorPalettes.TileGrid tileGrid = new EditorPalettes.TileGrid(1), bgGrid = new EditorPalettes.TileGrid(0);
    private final JList<Integer> shapeList;
    private final DefaultListModel<Palettes.ObjectEntry> objectModel = new DefaultListModel<>();
    private final JList<Palettes.ObjectEntry> objectList = new JList<>(objectModel);
    private final JTextField objectSearch = new JTextField();
    private final JComboBox<String> objectGroup;
    private final DefaultListModel<Stamp> stampModel = new DefaultListModel<>();
    private final JList<Stamp> stampList = new JList<>(stampModel);
    private final DefaultListModel<Validator.Issue> problemModel = new DefaultListModel<>();
    private final JList<Validator.Issue> problemList = new JList<>(problemModel);
    private final JTextArea problemSummary = new JTextArea();
    private final DefaultListModel<Navigator.Target> gotoModel = new DefaultListModel<>();
    private final JList<Navigator.Target> gotoList = new JList<>(gotoModel);
    private final JTabbedPane tabs = new JTabbedPane();
    private final JPanel inspector = new JPanel(new BorderLayout());
    private final JLabel inspectorTitle = new JLabel(" ");
    /** The line under the inspector's title (what the part does), wrapped, in the small pixel font. */
    private final EditorPalettes.Words inspectorHelp = EditorPalettes.words(EditorPalettes.pixelFont(8, false), EditorPalettes.PALE);
    private final ParamModel params = new ParamModel();
    private final JTable paramTable = new JTable(params);
    private final JCheckBox flipBox = new JCheckBox("FLIP / FACE LEFT");
    /** The part row under the inspector (FLIP, DELETE, PLAY HERE): hidden with nothing selected (InspectorRow). */
    private JPanel partRow;
    private JButton deleteButton, playHereButton;
    private final JPanel manyBar = new JPanel(new GridLayout(0, 4, 3, 3));
    private final JComboBox<String> addMode = new JComboBox<>(new String[] {"RUNWAY", "BLANK", "COPY"});
    private final JSpinner addWidth = new JSpinner(new SpinnerNumberModel(40, 4, 1000, 4));
    private final JToggleButton[] toolButtons = new JToggleButton[EditorCanvas.Tool.values().length];
    private final JComboBox<String> layerBox = new JComboBox<>(new String[] {"STAGE TILES", "BACKGROUND", "COLLISION ONLY"});
    private final JLabel toolHelp = new JLabel(" ");
    /** Pinned parts (right-click a part in the parts bar or the OBJECTS list), kept in the editor's folder. */
    private final unleashed.editor.Pins pins;
    /** COPY on a placed part's menu: the part (Ctrl+V puts copies at the pointer while it is the last thing copied). */
    private DocObject partClip;
    private boolean partClipLast;
    /** COPY PARAMS (Ctrl+Shift+C): the params of a part, for parts of the same kind. */
    private int[] paramClip;
    private int paramClipKind = -1;
    private String paramClipName;
    /** The last test-play's start (x &lt; 0: the stage's start), for PLAY AGAIN; null before the first. */
    private int[] lastPlay;
    /** When the last test-play started (ms), and whether the editor waits for the player to come back. */
    private long playStarted;
    private boolean justBack;
    /** The test-play's game: back (trail, PLAY AGAIN) only once it has ended. */
    private final TestPlayWatch playWatch = new TestPlayWatch();
    /** The limits meter on the status line and in the inspector (nothing selected). */
    private EditorPalettes.Meter meterSmall, meterBig;
    private EditorHistoryList historyList;
    private EditorTour tourShown;
    private JButton saveButton, playButton, checkButton, helpButton;
    /** The inspector's two faces: a part's params, or (nothing selected) the stage, its limits and the tool's help. */
    private final CardLayout inspectorCards = new CardLayout();
    private final JPanel inspectorBody = new JPanel(inspectorCards);
    /** The stage view | the palettes and inspector. */
    private JSplitPane centreSplit;
    private final JLabel stageName = new JLabel(" ");
    private final EditorPalettes.Words stageSummary = EditorPalettes.words(EditorPalettes.pixelFont(16, false), Color.WHITE),
            noneHelp = EditorPalettes.words(EditorPalettes.pixelFont(16, false), EditorPalettes.PALE);
    /** The tile palette's filter chips. */
    private final List<JToggleButton> tileChips = new ArrayList<>();
    private File file;
    private Font font = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    private int savedVersion, autosavedVersion;
    private Validator.Report lastReport;
    private int checkpointTurn;
    final File home;
    private final Versions versions;

    static final int TAB_TILES = 0, TAB_BG = 1, TAB_SHAPES = 2, TAB_OBJECTS = 3, TAB_STAMPS = 4, TAB_PROBLEMS = 5, TAB_GOTO = 6, TAB_HISTORY = 7;

    public static void main(String[] args) throws Exception {
        String jar = null, open = null, shots = null, other = null, game = null;
        boolean quick = false, polish = false;
        int level = 0;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar": case "--data": jar = args[++i]; break;
                case "--level": level = Integer.parseInt(args[++i]); break;
                case "--open": open = args[++i]; break;
                case "--shots": shots = args[++i]; break;
                // with --shots: only the stills of the stage (overview, tiles, collision, grid, palettes), no test-play
                case "--quick": quick = true; break;
                // with --shots: the stills of this round's polish (meter, options menu, handles, history, ...)
                case "--polish": polish = true; break;
                // with --shots: the window's size (WxH), as on that screen
                case "--size": shotSize = args[++i]; break;
                // the other build's files (the 240x320 jar beside a 176x220 --jar, or the reverse): its stages open too
                case "--other-jar": other = args[++i]; break;
                // which build's original --level opens: classic (176x220) or mobile (240x320); default: the --jar's
                case "--game": game = args[++i]; break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (jar == null) throw new IllegalArgumentException("usage: editor --jar game.jar [--other-jar game_240x320.jar] [--game classic|mobile] [--level n | --open file] [--shots /tmp/dir]");
        GameData.installPath(new File(jar));
        if (other != null && new File(other).isFile() && !new File(other).getCanonicalFile().equals(new File(jar).getCanonicalFile())) {
            GameData.installAlternatePath(new File(other));
            otherJarPath = other;
        }
        StageDoc doc;
        if (open != null) {
            try (InputStream in = new FileInputStream(open)) {
                doc = DocFormat.read(in);
            }
        } else {
            unleashed.advance.stage.GameVariant v = game == null ? unleashed.advance.stage.GameVariant.current()
                    : game.equals("mobile") ? unleashed.advance.stage.GameVariant.MOBILE : unleashed.advance.stage.GameVariant.CLASSIC;
            doc = StageDoc.fromOriginal(v, level);
        }
        File home = new File(System.getProperty("user.home"), ".unleashed-editor");
        if (shots != null) {
            File dir = new File(shots).getCanonicalFile();
            if (!dir.getPath().startsWith("/tmp/")) throw new IllegalArgumentException("screenshots contain game art: --shots must be under /tmp");
            dir.mkdirs();
            home = new File(dir, "home");
        }
        final StageDoc d = doc;
        final String o = open, sh = shots;
        final File h = home;
        EditorApp[] app = new EditorApp[1];
        SwingUtilities.invokeAndWait(() -> {
            app[0] = new EditorApp(d, h);
            if (o != null) {
                app[0].file = new File(o);
                app[0].addRecent(app[0].file);
            }
            app[0].show(sh != null);
        });
        if (shots != null) {
            if (polish) app[0].polishTour(new File(shots).getCanonicalFile());
            else if (quick) app[0].quickTour(new File(shots).getCanonicalFile());
            else app[0].tour(new File(shots).getCanonicalFile());
            System.exit(0);
        }
    }

    /** --size WxH for the screenshot tours (null: the usual size). */
    static String shotSize;

    /** The open editor window (one per process), for the controller. */
    private static EditorApp current;

    /**
     * A controller button (PadMap.BUTTONS names; on the Swing thread): the d-pad moves the cursor a tile
     * (the view follows), A uses the tool there, B erases there, LB / RB the tools, X undo, Y play from the
     * cursor in the game, START check, BACK the BUILD / PRO view.
     */
    public static void padButton(String name) {
        if (current != null && current.frame.isActive()) {
            current.canvas.endSweep(); // a button ends STYLE's change-over at once
            current.pad(name);
        }
    }

    /**
     * The launcher's effects volume (EXTRAS: SFX VOLUME, 0..100) for the editor's own sounds (STYLE's chime); the
     * editor's process (unleashed.pc.PcEditor) reads it from the launcher's settings.
     */
    public static volatile java.util.function.IntSupplier effectsVolume = () -> 70;

    private void pad(String name) {
        int t = T();
        if (canvas.mouseX == Integer.MIN_VALUE) {
            canvas.mouseX = canvas.toStageX(canvas.getWidth() / 2);
            canvas.mouseY = canvas.toStageY(canvas.getHeight() / 2);
        }
        int cx = Math.floorDiv(canvas.mouseX, t) * t + t / 2, cy = Math.floorDiv(canvas.mouseY, t) * t + t / 2;
        switch (name) {
            case "UP": padMove(cx, cy - t); break;
            case "DOWN": padMove(cx, cy + t); break;
            case "LEFT": padMove(cx - t, cy); break;
            case "RIGHT": padMove(cx + t, cy); break;
            case "A": padClick(java.awt.event.MouseEvent.BUTTON1, cx, cy); break;
            case "B": padClick(java.awt.event.MouseEvent.BUTTON3, cx, cy); break;
            case "LB": case "RB": {
                EditorCanvas.Tool[] all = EditorCanvas.Tool.values();
                int i = (canvas.tool.ordinal() + (name.equals("RB") ? 1 : all.length - 1)) % all.length;
                setTool(all[i]);
                showStatus("TOOL: " + all[i].label);
                break;
            }
            case "X": undo(); break;
            case "Y": playFrom(cx, cy); break;
            case "START": check(); break;
            case "BACK": toggleView(); break;
            default: break;
        }
    }

    private void padMove(int x, int y) {
        canvas.mouseX = x;
        canvas.mouseY = y;
        int sx = canvas.toScreenX(x), sy = canvas.toScreenY(y), m = 48;
        if (sx < m || sy < m || sx > canvas.getWidth() - m || sy > canvas.getHeight() - m) canvas.centreOn(x, y);
        showWhere();
        canvas.repaint();
    }

    /** A click of {@code button} at stage pixel (x, y), as the mouse would make it. */
    private void padClick(int button, int x, int y) {
        int sx = canvas.toScreenX(x), sy = canvas.toScreenY(y);
        long now = System.currentTimeMillis();
        int mod = button == java.awt.event.MouseEvent.BUTTON3 ? InputEvent.BUTTON3_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
        canvas.dispatchEvent(new java.awt.event.MouseEvent(canvas, java.awt.event.MouseEvent.MOUSE_PRESSED, now, mod, sx, sy, 1, false, button));
        canvas.dispatchEvent(new java.awt.event.MouseEvent(canvas, java.awt.event.MouseEvent.MOUSE_RELEASED, now, 0, sx, sy, 1, false, button));
        canvas.mouseX = x;
        canvas.mouseY = y;
    }

    EditorApp(StageDoc doc, File home) {
        current = this;
        this.home = home;
        versions = new Versions(new File(home, "versions"));
        pins = new unleashed.editor.Pins(home);
        editor = new Editor(doc);
        canvas = new EditorCanvas(editor);
        canvas.onPlaced = this::blip;
        // any key, click or wheel in the editor's window ends STYLE's change-over at once (it goes on as always)
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(ev -> {
            int id = ev.getID();
            if (id != java.awt.event.KeyEvent.KEY_PRESSED && id != java.awt.event.MouseEvent.MOUSE_PRESSED && id != java.awt.event.MouseEvent.MOUSE_WHEEL) return;
            Object src = ev.getSource();
            if (src instanceof java.awt.Component && SwingUtilities.getWindowAncestor((java.awt.Component) src) == frame
                    || src == frame) canvas.endSweep();
        }, java.awt.AWTEvent.KEY_EVENT_MASK | java.awt.AWTEvent.MOUSE_EVENT_MASK | java.awt.AWTEvent.MOUSE_WHEEL_EVENT_MASK);
        minimap = new EditorMinimap(editor, canvas);
        loadFont();
        styleUi();
        shapeList = new JList<>(shapeValues());
        String[] groups = new String[Palettes.Category.values().length + 1];
        groups[0] = "ALL GROUPS";
        for (Palettes.Category c : Palettes.Category.values()) groups[c.ordinal() + 1] = c.title;
        objectGroup = new JComboBox<>(groups);
        build();
        refreshAll();
        refreshObjects();
        refreshStamps();
    }

    private static Integer[] shapeValues() {
        Integer[] v = new Integer[Shapes.LIST.length];
        for (int i = 0; i < v.length; i++) v[i] = Shapes.LIST[i];
        return v;
    }

    private void loadFont() {
        try (InputStream in = EditorApp.class.getResourceAsStream("/fonts/Silkscreen-Regular.ttf")) {
            if (in != null) font = EditorPalettes.pixelFont(16, false); // whole pixels (Silkscreen at 16)
        } catch (Exception e) {
            // the default font then
        }
    }

    private void styleUi() {
        Color navy = EditorPalettes.NAVY, azure = EditorPalettes.AZURE;
        for (String k : new String[] {"Panel.background", "TabbedPane.background", "List.background", "Viewport.background",
                "ScrollPane.background", "CheckBox.background", "SplitPane.background", "OptionPane.background", "ToolBar.background",
                "Slider.background", "MenuBar.background", "Menu.background", "MenuItem.background", "PopupMenu.background"}) {
            UIManager.put(k, navy);
        }
        for (String k : new String[] {"Label.foreground", "List.foreground", "CheckBox.foreground", "TabbedPane.foreground",
                "OptionPane.messageForeground", "TitledBorder.titleColor", "Menu.foreground", "MenuItem.foreground", "MenuItem.acceleratorForeground"}) {
            UIManager.put(k, Color.WHITE);
        }
        UIManager.put("Menu.selectionBackground", azure);
        UIManager.put("MenuItem.selectionBackground", azure);
        UIManager.put("Button.background", azure);
        UIManager.put("Button.foreground", Color.WHITE);
        UIManager.put("ToggleButton.background", EditorPalettes.AZURE_DK);
        UIManager.put("ToggleButton.foreground", Color.WHITE);
        UIManager.put("ToggleButton.select", EditorPalettes.YELLOW);
        UIManager.put("TabbedPane.selected", azure);
        UIManager.put("Table.background", EditorPalettes.PALE);
        UIManager.put("Table.foreground", EditorPalettes.INK);
        UIManager.put("TextArea.background", EditorPalettes.PALE);
        UIManager.put("TextArea.foreground", EditorPalettes.INK);
        UIManager.put("TextField.background", EditorPalettes.PALE);
        UIManager.put("TextField.foreground", EditorPalettes.INK);
    }

    private JButton button(String label, Runnable r) {
        JButton b = new JButton(label);
        b.setFont(font);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(3, 6, 3, 6));
        b.addActionListener(e -> r.run());
        return b;
    }

    /** A button with our pixel icon before its words (the words alone while the icon is empty). */
    private JButton iconButton(String label, unleashed.editor.Icons.Icon icon, Runnable r) {
        JButton b = button(label, r);
        javax.swing.ImageIcon ic = EditorPalettes.toolIcon(icon, 0xFFFFFFFF, 2);
        if (ic != null) {
            b.setIcon(ic);
            b.setIconTextGap(4);
        }
        return b;
    }

    /** The icon of each tool (unleashed.editor.Icons: our own pictures). */
    static unleashed.editor.Icons.Icon toolIcon(EditorCanvas.Tool t) {
        switch (t) {
            case BRUSH: return unleashed.editor.Icons.Icon.BRUSH;
            case ERASE: return unleashed.editor.Icons.Icon.ERASER;
            case FILL: return unleashed.editor.Icons.Icon.BUCKET;
            case SELECT: return unleashed.editor.Icons.Icon.BOX;
            case OBJECT: return unleashed.editor.Icons.Icon.PART;
            case RINGS: return unleashed.editor.Icons.Icon.RING;
            case LINE: return unleashed.editor.Icons.Icon.LINE;
            case CURVE: return unleashed.editor.Icons.Icon.CURVE;
            case LOOP: return unleashed.editor.Icons.Icon.LOOP;
            case POINTS: return unleashed.editor.Icons.Icon.POINTS;
            default: return unleashed.editor.Icons.Icon.STAMP;
        }
    }

    private JToggleButton toggle(String label, boolean on, java.util.function.Consumer<Boolean> r) {
        JToggleButton b = new JToggleButton(label, on);
        b.setFont(font);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(3, 5, 3, 5));
        b.addActionListener(e -> r.accept(b.isSelected()));
        // selected: the game's yellow with navy letters
        b.setForeground(on ? EditorPalettes.NAVY : Color.WHITE);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? EditorPalettes.NAVY : Color.WHITE));
        return b;
    }

    private JLabel heading(String s) {
        JLabel l = new JLabel(s);
        l.setFont(EditorPalettes.pixelFont(16, true));
        l.setForeground(new Color(0xFDF24C));
        l.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        return l;
    }

    private JLabel label(String s) {
        JLabel l = new JLabel(s);
        l.setFont(font);
        return l;
    }

    private JSpinner spinner(int value, int min, int max, int step, java.util.function.IntConsumer on) {
        JSpinner sp = new JSpinner(new SpinnerNumberModel(value, min, max, step));
        sp.setFont(font);
        sp.addChangeListener(e -> on.accept((Integer) sp.getValue()));
        ((JSpinner.DefaultEditor) sp.getEditor()).getTextField().setColumns(3);
        return sp;
    }

    // ------------------------------------------------------------------ the shortcuts (menus and the list)

    /** Every shortcut, for the menus' accelerators and the KEYS list (F1). */
    static final String[][] SHORTCUTS = {
        {"left mouse", "use the tool: paint, place, draw (a part dragged in from the parts bar takes the OBJECT tool)"},
        {"right mouse", "erase: drag over tiles; on a placed part: its options (play from here, copy, flip, delete, same kind, params)"},
        {"Shift + right click", "delete the part under the pointer at once"},
        {"Alt + click", "pick: the tile or shape under the pointer (with the part tools: select the part)"},
        {"middle drag, Space + drag", "pan"},
        {"wheel, + / -", "zoom around the pointer (whole pixels, never smoothed)"},
        {"arrows", "pan; with parts picked or one selected: nudge them 1 px (Shift 8 px, Ctrl a tile)"},
        {"B / E / G", "brush, erase, fill"},
        {"S / O", "select (Shift+click picks several parts), object"},
        {"R", "rings: drag a line, an arc or a circle (shape and spacing on the tool bar)"},
        {"L / C", "slope line / curve: drag from one end to the other (ground, solid side below)"},
        {"K", "loop: click above flat ground (a loop line; its art: a loop stamp)"},
        {"V", "edit points: drag a point, Ctrl+click (or double-click) a line adds one, Delete removes it, right-click: ROUND THIS CORNER"},
        {"handles", "the last slope, curve or loop drawn keeps handles: drag its ends, a curve's bow, a loop's size and place"},
        {"T", "stamp: click to drop the chosen stamp"},
        {"J", "tidy: snap the picked parts (or the ones in view) and drop them onto the ground"},
        {"F", "flip the selected part (the start: which way it faces), or the brush"},
        {"H", "mirror the selection left to right"},
        {"Delete", "delete the selection, the parts or the point"},
        {"Ctrl+C / X / V", "copy, cut, paste at the pointer"},
        {"Ctrl+Shift+T", "save the selection as a stamp"},
        {"Ctrl+Z, Ctrl+Y", "undo, redo (what changed flashes); the HISTORY tab goes back several steps at once"},
        {"Ctrl+Shift+C / V", "copy a part's params, paste them on the picked parts of the same kind"},
        {"++16  --8  *2  /2", "in the PARAM table: change the value of every picked part of that kind by that much"},
        {"Z", "zoom to fit the whole stage"},
        {"Home / End", "go to the start / the goal"},
        {"N / F8", "next checkpoint / next problem"},
        {"F2", "BUILD / PRO view"},
        {"F4 / F5", "PRO: ground angles on collision A / B"},
        {"Ctrl+N / O / S / Shift+S", "new stage (a starter or a stage of the game), open your stage, save, save as"},
        {"Ctrl+D", "duplicate the stage (a copy to save under a new name)"},
        {"P / Shift+P / Ctrl+P", "play in the game from the pointer / the next checkpoint / the start"},
        {"Enter (R just after)", "play again from the same place as the last test-play"},
        {"Ctrl+K", "check the stage"},
        {"F1", "this list (HELP > TOUR shows TOCK's short tour again)"},
        {"Esc", "clear the selection (and the last line's handles)"},
        {"controller", "d-pad moves the cursor (the view follows), A uses the tool, B erases, LB / RB tools, X undo, Y play, START check, BACK view"},
    };

    private JMenuItem item(JMenu m, String label, KeyStroke key, Runnable r) {
        JMenuItem i = new JMenuItem(label);
        i.setFont(font);
        if (key != null) i.setAccelerator(key);
        i.addActionListener(e -> r.run());
        m.add(i);
        return i;
    }

    private JMenu menu(String label) {
        JMenu m = new JMenu(label);
        m.setFont(font);
        return m;
    }

    private static KeyStroke ctrl(int k) {
        return KeyStroke.getKeyStroke(k, InputEvent.CTRL_DOWN_MASK);
    }

    private static KeyStroke ctrlShift(int k) {
        return KeyStroke.getKeyStroke(k, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
    }

    private JMenu recentMenu;

    private JMenuBar menus() {
        JMenuBar bar = new JMenuBar();
        JMenu f = menu("FILE");
        item(f, "NEW STAGE...", ctrl(KeyEvent.VK_N), this::newStage);
        item(f, "OPEN A STAGE OF THE GAME...", null, this::openOriginal);
        item(f, "OPEN...", ctrl(KeyEvent.VK_O), this::openFile);
        recentMenu = menu("OPEN RECENT");
        f.add(recentMenu);
        refreshRecent();
        f.addSeparator();
        item(f, "SAVE", ctrl(KeyEvent.VK_S), () -> save(false));
        item(f, "SAVE AS...", ctrlShift(KeyEvent.VK_S), () -> save(true));
        item(f, "DUPLICATE STAGE", ctrl(KeyEvent.VK_D), this::duplicate);
        item(f, "VERSIONS (AUTOSAVES)...", null, this::versionsDialog);
        f.addSeparator();
        item(f, "QUIT", ctrl(KeyEvent.VK_Q), this::quit);
        bar.add(f);
        JMenu e = menu("EDIT");
        item(e, "UNDO", ctrl(KeyEvent.VK_Z), this::undo);
        item(e, "REDO", ctrl(KeyEvent.VK_Y), this::redo);
        e.addSeparator();
        item(e, "COPY", ctrl(KeyEvent.VK_C), this::copy);
        item(e, "CUT", ctrl(KeyEvent.VK_X), this::cut);
        item(e, "PASTE AT THE POINTER", ctrl(KeyEvent.VK_V), this::paste);
        item(e, "DELETE   (DEL)", null, this::deleteSelected);
        item(e, "MIRROR THE SELECTION   (H)", null, this::flipSelection);
        item(e, "SAVE THE SELECTION AS A STAMP...", ctrlShift(KeyEvent.VK_T), this::saveStamp);
        e.addSeparator();
        item(e, "COPY THE PART'S PARAMS", ctrlShift(KeyEvent.VK_C), this::copyParams);
        item(e, "PASTE PARAMS ON THE PICKED PARTS", ctrlShift(KeyEvent.VK_V), this::pasteParams);
        item(e, "HISTORY (GO BACK SEVERAL STEPS)", ctrlShift(KeyEvent.VK_H), () -> tabs.setSelectedIndex(TAB_HISTORY));
        bar.add(e);
        JMenu v = menu("VIEW");
        item(v, "ZOOM TO FIT   (Z)", null, () -> canvas.fitAll());
        item(v, "FIT THE HEIGHT", null, () -> canvas.fitHeight());
        item(v, "GO TO THE START   (HOME)", null, () -> go(Navigator.Kind.START, false));
        item(v, "GO TO THE GOAL   (END)", null, () -> go(Navigator.Kind.GOAL, false));
        item(v, "NEXT CHECKPOINT   (N)", null, () -> go(Navigator.Kind.CHECKPOINT, true));
        item(v, "NEXT PROBLEM   (F8)", null, () -> go(Navigator.Kind.PROBLEM, true));
        v.addSeparator();
        item(v, "BUILD / PRO VIEW   (F2)", null, this::toggleView);
        if (unleashed.editor.EditorFeatures.ADVANCE) item(v, "PRO: GATES (LOOPS AND LAYER SWITCHES)   (F3)", null, this::toggleGates);
        item(v, "PRO: GROUND ANGLES, COLLISION A   (F4)", null, () -> toggleAngles(0));
        item(v, "PRO: GROUND ANGLES, COLLISION B   (F5)", null, () -> toggleAngles(1));
        item(v, "PRO: MARKERS (START, CHECKPOINTS, GOAL)...", null, this::markersDialog);
        item(v, "PRO: CHUNKS AND CAMERA AREAS...", null, this::chunksDialog);
        item(v, "PRO: SELECT THE CHUNK UNDER THE POINTER (THEN STAMP OR COPY IT)", null, this::selectChunk);
        item(v, "BUILD: SOUND WHEN PLACING ON / OFF", null, () -> {
            unleashed.editor.PlaceFeel.sound = !unleashed.editor.PlaceFeel.sound;
            showStatus("PLACING SOUND " + (unleashed.editor.PlaceFeel.sound ? "ON" : "OFF"));
        });
        item(v, "GO TO...", ctrl(KeyEvent.VK_G), () -> { refreshGoto(); tabs.setSelectedIndex(TAB_GOTO); });
        bar.add(v);
        JMenu p = menu("PLAY");
        item(p, "FROM THE POINTER   (P)", null, this::playFromPointer);
        item(p, "FROM THE NEXT CHECKPOINT   (SHIFT+P)", null, this::playFromCheckpoint);
        item(p, "FROM THE START", ctrl(KeyEvent.VK_P), () -> playFrom(-1, -1));
        item(p, "PLAY AGAIN FROM THE SAME PLACE   (ENTER)", null, this::playAgain);
        if (unleashed.editor.EditorFeatures.ADVANCE) { // the quick test-play on the Advance gameplay runner
            item(p, "FROM THE POINTER, RUNNING (PRO)", null, () -> playWithSpeed(unleashed.editor.EditorViews.Speed.RUN));
            item(p, "FROM THE POINTER, FULL BOOST (PRO)", null, () -> playWithSpeed(unleashed.editor.EditorViews.Speed.BOOST));
        }
        item(p, "CLEAR THE TRAIL", null, this::clearTrail);
        p.addSeparator();
        item(p, "CHECK THE STAGE", ctrl(KeyEvent.VK_K), this::check);
        bar.add(p);
        JMenu h = menu("HELP");
        item(h, "TOUR (TOCK'S FIRST STEPS)", null, this::startTour);
        item(h, "KEYS AND MOUSE...   (F1)", null, this::shortcutsDialog);
        item(h, "HOW TO MAKE A STAGE LONGER", null, this::longerHelp);
        bar.add(h);
        return bar;
    }

    private void build() {
        // ---- tool bar: tools, layer, what to show, check and play
        JPanel bar = new JPanel(new WrapLayout(FlowLayout.LEFT, 3, 3));
        bar.setBackground(EditorPalettes.NAVY);
        ButtonGroup tg = new ButtonGroup();
        for (EditorCanvas.Tool t : EditorCanvas.Tool.values()) {
            // our own pixel icon beside the name (the key letter is in the tooltip); words alone if the icon is empty
            javax.swing.ImageIcon ic = EditorPalettes.toolIcon(toolIcon(t), 0xFFFFFFFF, 2);
            JToggleButton b = toggle(ic != null ? t.label : t.label + " " + t.key, t == canvas.tool, on -> setTool(t));
            if (ic != null) {
                b.setIcon(ic);
                b.setSelectedIcon(EditorPalettes.toolIcon(toolIcon(t), 0xFF000000 | EditorPalettes.NAVY.getRGB(), 2));
                b.setIconTextGap(4);
            }
            b.setToolTipText(t.label + " (" + t.key + "): " + toolText(t));
            tg.add(b);
            toolButtons[t.ordinal()] = b;
            bar.add(b);
        }
        // one wrapping row for the tools and the rest (fewer lines on a wide window)
        JPanel bar2 = bar;
        bar2.add(label(" |"));
        layerBox.setFont(font);
        layerBox.setFocusable(false);
        layerBox.addActionListener(e -> setLayer(layerBox.getSelectedIndex()));
        bar2.add(layerBox);
        styleButton = button(styleLabel(), this::toggleStyle);
        styleButton.setToolTipText("STYLE (Mario Maker's game style): the stage drawn with the 176x220 (CLASSIC) or the 240x320 (MOBILE) game's art; the stage itself doesn't change");
        bar2.add(styleButton);
        viewButton = button("VIEW: BUILD", this::toggleView);
        viewButton.setToolTipText("BUILD: big parts, tap a part to change it, TIDY (J), undo with a flash. PRO: every tool and the Sonic editors' modes (ground angles A / B, camera boxes, markers, chunks)");
        bar2.add(viewButton);
        bar2.add(label(" SHOW"));
        bar2.add(toggle("BG", true, on -> { canvas.renderer.showBackground = on; canvas.repaint(); }));
        bar2.add(toggle("TILES", true, on -> { canvas.renderer.showStage = on; canvas.repaint(); }));
        bar2.add(toggle("OBJECTS", true, on -> { canvas.renderer.showObjects = on; canvas.showRegions = on; canvas.repaint(); }));
        JToggleButton beh = toggle("WHAT THEY DO", true, on -> { canvas.showBehaviour = on; canvas.repaint(); });
        beh.setToolTipText("Enemy boxes and patrols, platform travel, spring and boost arcs");
        bar2.add(beh);
        bar2.add(toggle("COLLISION", false, on -> { canvas.showCollision = on; canvas.repaint(); }));
        bar2.add(toggle("LAYERS", false, on -> { canvas.showLayers = on; canvas.repaint(); }));
        JSlider alpha = new JSlider(10, 100, 80);
        alpha.setPreferredSize(new Dimension(80, 20));
        alpha.setFocusable(false);
        alpha.setToolTipText("How strong the collision and layer colours are");
        alpha.addChangeListener(e -> { canvas.overlayAlpha = alpha.getValue() / 100f; canvas.repaint(); });
        bar2.add(alpha);
        bar2.add(toggle("GRID", true, on -> { canvas.showGrid = on; canvas.repaint(); }));
        bar2.add(toggle("RULER", true, on -> { canvas.showRuler = on; canvas.repaint(); }));
        JToggleButton trailToggle = toggle("TRAIL", true, on -> { canvas.showTrail = on; canvas.repaint(); });
        trailToggle.setToolTipText("Where Sonic went in your last test-play (X: where he died); PLAY > CLEAR THE TRAIL removes it");
        bar2.add(trailToggle);
        bar2.add(toggle("SNAP 8", true, on -> { editor.snap = on ? 8 : 1; showStatus(on ? "OBJECTS SNAP TO 8 PX" : "OBJECTS MOVE BY THE PIXEL"); }));
        bar2.add(label("  "));
        bar2.add(button("FIT", () -> canvas.fitAll()));
        checkButton = iconButton("CHECK", unleashed.editor.Icons.Icon.CHECK, this::check);
        checkButton.setToolTipText("Check the stage (Ctrl+K): problems, then tips");
        bar2.add(checkButton);
        playButton = iconButton("PLAY", unleashed.editor.Icons.Icon.PLAY, () -> playFrom(-1, -1));
        playButton.setToolTipText("Play the stage in the game from its start (P: from the pointer; Enter: again from the same place)");
        bar2.add(playButton);
        saveButton = iconButton("SAVE", unleashed.editor.Icons.Icon.SAVE, () -> save(false));
        saveButton.setToolTipText("Save (Ctrl+S): your .stage.json and the .level beside it that the game plays");
        bar2.add(saveButton);
        helpButton = iconButton("?", unleashed.editor.Icons.Icon.HELP, this::helpMenu);
        helpButton.setToolTipText("Help: TOCK's short tour, the keys and mouse (F1)");
        bar2.add(helpButton);
        // ---- tool options: rings, lines, loops
        JPanel opts = new JPanel(new WrapLayout(FlowLayout.LEFT, 4, 1));
        opts.setBackground(EditorPalettes.AZURE_DK);
        JComboBox<RingTool.Shape> shape = new JComboBox<>(RingTool.Shape.values());
        shape.setFont(font);
        shape.setFocusable(false);
        shape.addActionListener(e -> canvas.ringShape = (RingTool.Shape) shape.getSelectedItem());
        opts.add(label("RINGS"));
        opts.add(shape);
        opts.add(label("APART"));
        opts.add(spinner(canvas.ringSpacing, 8, 128, 4, v -> canvas.ringSpacing = v));
        opts.add(label("  ARC / CURVE BOW"));
        opts.add(spinner(canvas.bow, -400, 400, 8, v -> canvas.bow = v));
        opts.add(label("  LOOP RADIUS"));
        opts.add(spinner(canvas.loopRadius, 40, 128, 4, v -> canvas.loopRadius = v));
        toolHelp.setFont(font);
        toolHelp.setForeground(new Color(0xFDF24C));
        opts.add(label("   "));
        opts.add(toolHelp);
        JPanel top = new JPanel(new BorderLayout());
        top.add(bar, BorderLayout.CENTER);
        JPanel optsAndParts = new JPanel(new BorderLayout());
        optsAndParts.add(opts, BorderLayout.NORTH);
        partsBar.setBackground(EditorPalettes.NAVY);
        optsAndParts.add(partsBar, BorderLayout.SOUTH);
        top.add(optsAndParts, BorderLayout.SOUTH);

        // ---- left: sections, extend, minimap
        JPanel left = new JPanel(new BorderLayout());
        left.add(heading("SECTIONS"), BorderLayout.NORTH);
        sectionList.setFont(font);
        sectionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sectionList.setCellRenderer((list, s, index, sel, focus) -> {
            JLabel l = new JLabel(String.format(Locale.ROOT, "%d  %s   %dx%d @ %d,%d%s", index + 1, s.name, s.cols, s.rows, s.ox, s.oy, s.imported != null ? " (ORIGINAL)" : ""));
            l.setFont(font);
            l.setOpaque(true);
            EditorPalettes.style(l, sel);
            return l;
        });
        sectionList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && sectionList.getSelectedValue() != null && !refreshing) {
                Section s = sectionList.getSelectedValue();
                canvas.centreOn(s.px() + Math.min(s.widthPx() / 2, canvas.getWidth() / canvas.zoom() / 2), s.py() + s.heightPx() / 2);
            }
        });
        left.add(new JScrollPane(sectionList), BorderLayout.CENTER);
        JPanel sb = new JPanel(new GridLayout(0, 2, 3, 3));
        sb.add(button("+ BEFORE", () -> addSection(false)));
        sb.add(button("+ AFTER", () -> addSection(true)));
        addMode.setFont(font);
        sb.add(addMode);
        addWidth.setFont(font);
        addWidth.setToolTipText("Tiles to add (also for LONGER / SHORTER)");
        sb.add(addWidth);
        sb.add(button("< LONGER", () -> extend(true, 1)));
        sb.add(button("LONGER >", () -> extend(false, 1)));
        sb.add(button("< SHORTER", () -> extend(true, -1)));
        sb.add(button("SHORTER >", () -> extend(false, -1)));
        sb.add(button("UP", () -> nudge(-1)));
        sb.add(button("DOWN", () -> nudge(1)));
        sb.add(button("RENAME", this::renameSection));
        sb.add(button("REMOVE", this::removeSection));
        JPanel leftBottom = new JPanel(new BorderLayout());
        leftBottom.add(sb, BorderLayout.NORTH);
        leftBottom.add(heading("MAP"), BorderLayout.CENTER);
        minimap.setPreferredSize(new Dimension(300, 110));
        leftBottom.add(minimap, BorderLayout.SOUTH);
        left.add(leftBottom, BorderLayout.SOUTH);
        left.setPreferredSize(new Dimension(310, 200));

        // ---- right: palettes, stamps, problems, go to; the inspector
        tileGrid.onPick = t -> { editor.brushTile = t; if (canvas.tool != EditorCanvas.Tool.BRUSH && canvas.tool != EditorCanvas.Tool.FILL) setTool(EditorCanvas.Tool.BRUSH); setLayerQuiet(0); showStatus("TILE " + t + " (GROUND: " + Shapes.name(editor.shapeFor(t)) + ")"); };
        bgGrid.onPick = t -> { editor.brushTile = t; if (canvas.tool != EditorCanvas.Tool.BRUSH && canvas.tool != EditorCanvas.Tool.FILL) setTool(EditorCanvas.Tool.BRUSH); setLayerQuiet(1); showStatus("BACKGROUND TILE " + t); };
        shapeList.setCellRenderer(new EditorPalettes.ShapeRenderer());
        shapeList.setFont(font);
        shapeList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || shapeList.getSelectedValue() == null || refreshing) return;
            editor.collisionShape = shapeList.getSelectedValue();
            setLayerQuiet(2);
            if (canvas.tool != EditorCanvas.Tool.BRUSH && canvas.tool != EditorCanvas.Tool.FILL) setTool(EditorCanvas.Tool.BRUSH);
            if (!canvas.showCollision) showStatus("SHAPE " + Shapes.name(editor.collisionShape) + " (TURN ON SHOW COLLISION TO SEE IT)");
        });
        EditorPalettes.ObjectRenderer objectRenderer = new EditorPalettes.ObjectRenderer();
        objectRenderer.pinned = pins::pinned;
        objectList.setCellRenderer(objectRenderer);
        // right-click a part in the list: pin it (pinned parts come first, here and in the parts bar)
        objectList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent ev) {
                if (!SwingUtilities.isRightMouseButton(ev)) return;
                int i = objectList.locationToIndex(ev.getPoint());
                if (i >= 0 && objectList.getCellBounds(i, i).contains(ev.getPoint())) togglePin(objectModel.get(i));
            }
        });
        objectList.setToolTipText("Click a part, then the stage. Right-click pins it (pinned parts come first)");
        objectList.setFont(font);
        objectList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || objectList.getSelectedValue() == null || refreshing) return;
            canvas.objectBrush = objectList.getSelectedValue();
            if (canvas.tool != EditorCanvas.Tool.RINGS || canvas.objectBrush.template.kind != 6) setTool(EditorCanvas.Tool.OBJECT);
            showStatus("PLACE " + canvas.objectBrush.name + ": CLICK THE STAGE (OR DRAG IT THERE). " + canvas.objectBrush.help);
        });
        // drag from the palette onto the stage
        objectList.setDragEnabled(true);
        objectList.setTransferHandler(new TransferHandler() {
            @Override public int getSourceActions(JComponent c) { return COPY; }
            @Override protected Transferable createTransferable(JComponent c) {
                Palettes.ObjectEntry e = objectList.getSelectedValue();
                return e == null ? null : new StringSelection(e.name);
            }
        });
        objectSearch.setFont(font);
        objectSearch.setToolTipText("Search: a name, a group or what it does (\"enemy\", \"spring up\", \"lift\")");
        objectSearch.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refreshObjects(); }
            @Override public void removeUpdate(DocumentEvent e) { refreshObjects(); }
            @Override public void changedUpdate(DocumentEvent e) { refreshObjects(); }
        });
        objectGroup.setFont(font);
        objectGroup.setFocusable(false);
        objectGroup.addActionListener(e -> refreshObjects());
        JPanel objTab = new JPanel(new BorderLayout());
        JPanel objTop = new JPanel(new GridLayout(2, 1, 2, 2));
        JPanel searchRow = new JPanel(new BorderLayout(4, 0));
        searchRow.add(label(" FIND"), BorderLayout.WEST);
        searchRow.add(objectSearch, BorderLayout.CENTER);
        objTop.add(searchRow);
        objTop.add(objectGroup);
        objTab.add(objTop, BorderLayout.NORTH);
        objTab.add(new JScrollPane(objectList), BorderLayout.CENTER);

        stampList.setFont(font);
        stampList.setCellRenderer((list, s, index, sel, focus) -> {
            JLabel l = new JLabel((s.builtIn ? "" : "MINE: ") + s.name + "   " + s.cols() + "x" + s.rows() + (s.hasTiles() ? " TILES" : "") + " " + s.objectCount() + " OBJ"
                    + (s.pathCount() > 0 ? " " + s.pathCount() + " LINE" : ""));
            l.setFont(font);
            l.setOpaque(true);
            EditorPalettes.style(l, sel);
            return l;
        });
        stampList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || stampList.getSelectedValue() == null) return;
            canvas.stampBrush = stampList.getSelectedValue();
            setTool(EditorCanvas.Tool.STAMP);
            showStatus("STAMP " + canvas.stampBrush.name + ": CLICK WHERE ITS BOTTOM MIDDLE GOES");
        });
        JPanel stampTab = new JPanel(new BorderLayout());
        stampTab.add(new JScrollPane(stampList), BorderLayout.CENTER);
        JPanel stampButtons = new JPanel(new GridLayout(1, 2, 3, 3));
        stampButtons.add(button("SAVE SELECTION AS STAMP", this::saveStamp));
        stampButtons.add(button("DELETE MY STAMP", this::deleteStamp));
        stampTab.add(stampButtons, BorderLayout.SOUTH);

        problemList.setFont(font);
        problemList.setCellRenderer((list, i, index, sel, focus) -> {
            boolean tip = lastReport != null && lastReport.tips.contains(i);
            boolean firstTip = tip && lastReport.tips.indexOf(i) == 0;
            JLabel l = new JLabel("<html>" + (firstTip ? "<font color='#7FE8DC'>TIPS: ADVICE, NEVER AN ERROR</font><br>" : "")
                    + "<b>" + (i.error ? "ERROR " : tip ? "TIP " : "NOTE ") + "</b>" + esc(i.text) + (i.hint.isEmpty() ? "" : "<br><font color='#FDF24C'>" + (tip ? "TRY: " : "FIX: ") + esc(i.hint) + "</font>")
                    + "</html>");
            l.setFont(font);
            l.setOpaque(true);
            EditorPalettes.style(l, sel);
            l.setForeground(sel ? EditorPalettes.YELLOW : i.error ? new Color(0xFF8080) : tip ? new Color(0xB4EDFF) : Color.WHITE);
            return l;
        });
        problemList.addListSelectionListener(e -> {
            Validator.Issue i = problemList.getSelectedValue();
            if (e.getValueIsAdjusting() || i == null) return;
            if (i.hasPlace()) {
                canvas.centreOn(i.x, i.y);
                showStatus("AT " + i.x + "," + i.y + ": " + i.hint);
            } else {
                showStatus(i.hint);
            }
        });
        problemSummary.setFont(font);
        problemSummary.setEditable(false);
        problemSummary.setLineWrap(true);
        problemSummary.setWrapStyleWord(true);
        problemSummary.setRows(6);
        JPanel probTab = new JPanel(new BorderLayout());
        probTab.add(new JScrollPane(problemSummary), BorderLayout.NORTH);
        probTab.add(new JScrollPane(problemList), BorderLayout.CENTER);
        probTab.add(button("CHECK AGAIN", this::check), BorderLayout.SOUTH);

        gotoList.setFont(font);
        gotoList.setCellRenderer((list, t, index, sel, focus) -> {
            JLabel l = new JLabel(t.label + "   (" + t.x + "," + t.y + ")");
            l.setFont(font);
            l.setOpaque(true);
            EditorPalettes.style(l, sel);
            return l;
        });
        gotoList.addListSelectionListener(e -> {
            Navigator.Target t = gotoList.getSelectedValue();
            if (!e.getValueIsAdjusting() && t != null) canvas.centreOn(t.x, t.y);
        });

        tabs.setFont(font);
        // TILES: filter chips (what the ground does), the grid, and the legend of the corner marks
        JPanel tilesTab = new JPanel(new BorderLayout());
        JPanel chips = new JPanel(new WrapLayout(FlowLayout.LEFT, 2, 2));
        chips.setBackground(EditorPalettes.NAVY);
        ButtonGroup cg = new ButtonGroup();
        for (Palettes.TileGroup tgp : Palettes.TileGroup.values()) {
            JToggleButton c = toggle(tgp.title, tgp == Palettes.TileGroup.ALL, on -> {
                if (!on) return;
                tileGrid.setGroup(tgp);
                showStatus(tgp == Palettes.TileGroup.ALL ? "ALL TILES" : tgp.title + " TILES: " + tileGrid.shown());
            });
            c.setFont(EditorPalettes.pixelFont(8, false));
            c.setMargin(new java.awt.Insets(2, 4, 2, 4));
            cg.add(c);
            tileChips.add(c);
            chips.add(c);
        }
        tilesTab.add(chips, BorderLayout.NORTH);
        tilesTab.add(new JScrollPane(tileGrid), BorderLayout.CENTER);
        tilesTab.add(new EditorPalettes.Legend(), BorderLayout.SOUTH);
        tabs.addTab("TILES", tilesTab);
        tabs.addTab("BG", new JScrollPane(bgGrid));
        tabs.addTab("SHAPES", new JScrollPane(shapeList));
        tabs.addTab("OBJECTS", objTab);
        tabs.addTab("STAMPS", stampTab);
        tabs.addTab("PROBLEMS", probTab);
        tabs.addTab("GO TO", new JScrollPane(gotoList));
        historyList = new EditorHistoryList(editor, font);
        historyList.onJump = this::jumpTo;
        tabs.addTab("HISTORY", historyList);
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedIndex() == TAB_GOTO) refreshGoto();
            if (tabs.getSelectedIndex() == TAB_HISTORY) historyList.refresh();
        });

        inspector.setBackground(EditorPalettes.NAVY);
        inspector.setOpaque(true);
        inspectorTitle.setOpaque(true);
        inspectorTitle.setBackground(EditorPalettes.NAVY);
        inspectorTitle.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        inspectorTitle.setFont(EditorPalettes.pixelFont(16, true));
        inspectorTitle.setForeground(new Color(0xFDF24C));
        JPanel titles = new JPanel(new BorderLayout());
        titles.setBackground(EditorPalettes.NAVY);
        titles.add(inspectorTitle, BorderLayout.NORTH);
        titles.add(inspectorHelp, BorderLayout.CENTER);
        inspector.add(titles, BorderLayout.NORTH);
        paramTable.setFont(font);
        paramTable.setRowHeight(20);
        paramTable.setToolTipText("Type a number, or ++16, --8, *2, /2 to change every picked part of this kind by that much");
        inspectorBody.add(new JScrollPane(paramTable), "part");
        // nothing selected: the stage at a glance, the limits meter and the tool's help (not an empty box)
        EditorPalettes.WidthPanel none = new EditorPalettes.WidthPanel(new BorderLayout());
        none.setBackground(EditorPalettes.NAVY);
        JPanel noneTop = new JPanel(new BorderLayout());
        noneTop.setBackground(EditorPalettes.NAVY);
        stageName.setFont(font);
        stageName.setForeground(EditorPalettes.YELLOW);
        stageName.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        noneTop.add(stageName, BorderLayout.NORTH);
        noneTop.add(stageSummary, BorderLayout.CENTER);
        none.add(noneTop, BorderLayout.NORTH);
        meterBig = new EditorPalettes.Meter(editor, false);
        none.add(meterBig, BorderLayout.CENTER);
        none.add(noneHelp, BorderLayout.SOUTH);
        JScrollPane noneScroll = new JScrollPane(none, javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        noneScroll.setBorder(null);
        noneScroll.getVerticalScrollBar().setUnitIncrement(16);
        inspectorBody.add(noneScroll, "none");
        inspector.add(inspectorBody, BorderLayout.CENTER);
        JPanel ib = new JPanel(new BorderLayout());
        JPanel one = new JPanel(new WrapLayout(FlowLayout.LEFT, 4, 2));
        partRow = one;
        flipBox.setFont(font);
        flipBox.setFocusable(false);
        flipBox.addActionListener(e -> { if (editor.selectedObject != null && !refreshing) { editor.toggleFlip(editor.selectedObject); changed(); } });
        one.add(flipBox);
        one.add(deleteButton = button("DELETE", this::deleteSelected));
        one.add(playHereButton = button("PLAY HERE", () -> {
            DocObject o = editor.selectedObject;
            Section s = o == null ? null : editor.sectionOf(o);
            if (s != null) playFrom(s.px() + o.x, s.py() + o.y);
        }));
        ib.add(one, BorderLayout.NORTH);
        manyBar.add(button("ALIGN LEFT", () -> align(Editor.Align.LEFT)));
        manyBar.add(button("CENTRE", () -> align(Editor.Align.CENTRE)));
        manyBar.add(button("RIGHT", () -> align(Editor.Align.RIGHT)));
        manyBar.add(button("SPREAD X", () -> spread(true)));
        manyBar.add(button("ALIGN TOP", () -> align(Editor.Align.TOP)));
        manyBar.add(button("MIDDLE", () -> align(Editor.Align.MIDDLE)));
        manyBar.add(button("BOTTOM", () -> align(Editor.Align.BOTTOM)));
        manyBar.add(button("SPREAD Y", () -> spread(false)));
        manyBar.add(button("MIRROR SEL", this::flipSelection));
        manyBar.add(button("AS STAMP", this::saveStamp));
        manyBar.add(button("COPY", this::copy));
        manyBar.add(button("DELETE ALL", this::deleteSelected));
        ib.add(manyBar, BorderLayout.SOUTH);
        inspector.add(ib, BorderLayout.SOUTH);
        inspector.setPreferredSize(new Dimension(340, 300));
        JSplitPane right = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, inspector);
        right.setResizeWeight(0.6);
        right.setPreferredSize(new Dimension(340, 400));

        centre.add(canvas, "edit");
        centre.add(play, "play");
        play.onExit = this::playEnded;

        JPanel root = new JPanel(new BorderLayout());
        root.add(top, BorderLayout.NORTH);
        tabs.setMinimumSize(new Dimension(240, 120));
        inspector.setMinimumSize(new Dimension(240, 120));
        right.setMinimumSize(new Dimension(240, 200));
        centreSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, centre, right);
        JSplitPane mid = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, centreSplit);
        ((JSplitPane) mid.getRightComponent()).setResizeWeight(1);
        mid.setResizeWeight(0);
        root.add(mid, BorderLayout.CENTER);
        JPanel foot = new JPanel(new BorderLayout());
        for (JLabel l : new JLabel[] {status, where}) {
            l.setFont(font);
            l.setOpaque(true);
            l.setBackground(EditorPalettes.AZURE_DK);
            l.setForeground(Color.WHITE);
            l.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        }
        foot.add(status, BorderLayout.CENTER);
        JPanel footRight = new JPanel(new BorderLayout());
        meterSmall = new EditorPalettes.Meter(editor, true);
        footRight.add(meterSmall, BorderLayout.WEST);
        footRight.add(where, BorderLayout.EAST);
        foot.add(footRight, BorderLayout.EAST);
        // the mouse and the main keys, always on screen (F1: all of them)
        hints.setFont(font);
        hints.setOpaque(true);
        hints.setBackground(EditorPalettes.NAVY);
        hints.setForeground(new Color(0xFDF24C));
        hints.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        foot.add(hints, BorderLayout.NORTH);
        hints.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) { showHints(hintTool); }
        });
        root.add(foot, BorderLayout.SOUTH);
        frame.setJMenuBar(menus());
        frame.setContentPane(root);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { quit(); }
        });

        canvas.onChange = this::changed;
        canvas.partMenu = this::partMenu;
        canvas.pointMenu = this::pointMenu;
        canvas.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent e) { justBack = false; }
        });
        // back from a test-play in the game's own window: the trail, and PLAY AGAIN on Enter (or R)
        frame.addWindowFocusListener(new java.awt.event.WindowAdapter() {
            @Override public void windowGainedFocus(java.awt.event.WindowEvent e) { backFromPlay(); }
        });
        canvas.toolRequest = this::setTool;
        canvas.onSelect = this::refreshInspector;
        canvas.status = this::showStatus;
        canvas.setFont(font);
        play.setFont(font);
        canvas.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override public void mouseMoved(java.awt.event.MouseEvent e) { showWhere(); minimap.repaint(); }
            @Override public void mouseDragged(java.awt.event.MouseEvent e) { showWhere(); minimap.repaint(); }
        });
        canvas.addMouseWheelListener(e -> minimap.repaint());
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this::dispatchKey);
        // autosave a version every 60 s when something changed
        new Timer(60_000, e -> autosave()).start();
        setTool(EditorCanvas.Tool.BRUSH);
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String toolText(EditorCanvas.Tool t) {
        switch (t) {
            case BRUSH: return "PAINT THE CHOSEN TILE (WITH ITS GROUND)";
            case ERASE: return "CLEAR TILES";
            case FILL: return "FILL AN AREA OF THE SAME TILE";
            case SELECT: return "DRAG A BOX; DRAG IT TO MOVE; SHIFT+CLICK PICKS OBJECTS";
            case OBJECT: return "CLICK TO PLACE THE CHOSEN OBJECT; DRAG ONE TO MOVE IT";
            case RINGS: return "DRAG TO LAY RINGS IN A LINE, ARC OR CIRCLE";
            case LINE: return "DRAG A STRAIGHT GROUND LINE (A SLOPE OR A FLOOR)";
            case CURVE: return "DRAG A CURVED GROUND LINE (BOW SETS THE CURVE)";
            case LOOP: return "CLICK ABOVE FLAT GROUND: A LOOP LINE (ITS ART: A LOOP STAMP)";
            case POINTS: return "DRAG LINE POINTS; CTRL+CLICK ADDS ONE; DELETE REMOVES";
            case STAMP: return "CLICK TO DROP THE CHOSEN STAMP";
            default: return "";
        }
    }

    void show(boolean forShots) {
        setView(forShots ? unleashed.editor.EditorViews.View.PRO : view); // the scripted tour uses every tool
        if (forShots) unleashed.editor.PlaceFeel.sound = false;
        // fits the screen (resizable; the tool bars wrap, the palettes take as many columns as fit)
        java.awt.Rectangle screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setMinimumSize(new Dimension(Math.min(960, screen.width), Math.min(600, screen.height)));
        frame.setSize(Math.min(1700, screen.width), Math.min(960, screen.height));
        if (forShots && shotSize != null) {
            String[] wh = shotSize.toLowerCase(Locale.ROOT).split("x");
            frame.setMinimumSize(new Dimension(640, 480));
            frame.setSize(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]));
        }
        frame.setLocationRelativeTo(null);
        if (!forShots && (screen.width < 1700 || screen.height < 960)) frame.setExtendedState(JFrame.MAXIMIZED_BOTH);
        frame.setVisible(true);
        // the window is up: get the other style ready while the player looks around (low priority, in the background)
        javax.swing.Timer warm = new javax.swing.Timer(400, e -> styleWarm.start(editor.doc()));
        warm.setRepeats(false);
        warm.start();
        SwingUtilities.invokeLater(() -> {
            // the palettes take about a third of the room beside the sections (the stage view the rest),
            // so a 1366 px screen still has a wide stage view
            int w = centreSplit.getWidth();
            if (w > 0) centreSplit.setDividerLocation(w - Math.max(300, Math.min(560, w * 36 / 100)));
            canvas.fitHeight();
            canvas.requestFocusInWindow();
        });
        // the first time: TOCK's short tour (skippable; HELP > TOUR shows it again)
        boolean seen = true;
        try {
            seen = unleashed.editor.Tour.seen(home);
        } catch (RuntimeException e) {
            // shown from HELP only
        }
        if (!forShots && !seen) SwingUtilities.invokeLater(this::startTour);
    }

    // ------------------------------------------------------------------ refreshing

    private boolean refreshing;

    private void refreshAll() {
        refreshing = true;
        try {
            Section sel = sectionList.getSelectedValue();
            sectionModel.clear();
            for (Section s : editor.doc().sections) sectionModel.addElement(s);
            if (sel != null && sectionModel.contains(sel)) sectionList.setSelectedValue(sel, false);
            tileGrid.setTileset(editor.doc().tileset);
            bgGrid.setTileset(editor.doc().tileset);
        } finally {
            refreshing = false;
        }
        refreshInspector();
        updateTitle();
        minimap.repaint();
    }

    private void refreshObjects() {
        refreshing = true;
        try {
            int g = objectGroup.getSelectedIndex();
            Palettes.ObjectEntry keep = objectList.getSelectedValue();
            objectModel.clear();
            // pinned parts first
            List<Palettes.ObjectEntry> list = Palettes.filter(objectSearch.getText()), rest = new ArrayList<>();
            for (Palettes.ObjectEntry e : list) {
                if (g > 0 && e.category.ordinal() != g - 1) continue;
                if (pins.pinned(e)) objectModel.addElement(e);
                else rest.add(e);
            }
            for (Palettes.ObjectEntry e : rest) objectModel.addElement(e);
            if (keep != null && objectModel.contains(keep)) objectList.setSelectedValue(keep, false);
        } finally {
            refreshing = false;
        }
    }

    private File stampsDir() {
        return new File(home, "stamps");
    }

    private void refreshStamps() {
        stampModel.clear();
        for (Stamp s : Stamps.builtIns(editor.doc().tileset)) stampModel.addElement(s);
        for (Stamp s : Stamps.load(stampsDir())) stampModel.addElement(s);
    }

    private void refreshGoto() {
        gotoModel.clear();
        for (Navigator.Target t : Navigator.targets(editor.doc(), lastReport)) gotoModel.addElement(t);
    }

    private void updateTitle() {
        frame.setTitle("Unleashed stage editor - " + editor.doc().name + (file != null ? " - " + file.getName() : "")
                + (dirty() ? " *" : ""));
    }

    private boolean dirty() {
        return editor.version() != savedVersion;
    }

    private void changed() {
        canvas.repaint();
        sectionList.repaint();
        minimap.repaint();
        if (meterSmall != null) meterSmall.repaint();
        if (historyList != null && tabs.getSelectedIndex() == TAB_HISTORY) historyList.refresh();
        if (sectionModel.size() != editor.doc().sections.size()) refreshAll();
        refreshInspector();
        updateTitle();
    }

    private void showWhere() {
        if (canvas.mouseX == Integer.MIN_VALUE) return;
        Section s = editor.doc().sectionAt(Math.floorDiv(canvas.mouseX, T()), Math.floorDiv(canvas.mouseY, T()));
        where.setText(String.format(Locale.ROOT, "X %d  Y %d   TILE %d,%d   %s   %d%%", canvas.mouseX, canvas.mouseY, Math.floorDiv(canvas.mouseX, T()),
                Math.floorDiv(canvas.mouseY, T()), s == null ? "OUTSIDE" : s.name, (int) (canvas.zoom() * 100)));
    }

    /** FLIP / DELETE / PLAY HERE only where they act on something (none with nothing selected). */
    private void showPartRow(int picked, boolean onePart, boolean box) {
        if (partRow == null) return;
        boolean part = InspectorRow.partButtons(picked, onePart);
        flipBox.setVisible(part);
        playHereButton.setVisible(part);
        deleteButton.setVisible(InspectorRow.delete(picked, onePart, box));
        boolean row = InspectorRow.row(picked, onePart, box);
        if (partRow.isVisible() != row) {
            partRow.setVisible(row);
            partRow.revalidate();
        }
    }

    private void refreshInspector() {
        refreshing = true;
        try {
            List<DocObject> many = editor.selectedObjects();
            manyBar.setVisible(many.size() >= 2 || editor.selection() != null);
            DocObject o = editor.selectedObject;
            if ((o == null || !many.contains(o)) && many.size() >= 2) o = many.get(0);
            Section s = o == null ? null : editor.sectionOf(o);
            // several parts all of one kind: the table edits them together (++16, --8, *2 change each one)
            boolean sameKind = s != null && many.size() >= 2 && sameKind(many, o);
            showPartRow(many.size(), s != null && editor.selectedObject != null && many.size() < 2, editor.selection() != null);
            if (s == null || many.size() >= 2 && !sameKind) {
                int[] r = editor.selection();
                inspectorTitle.setText(many.size() >= 2 ? many.size() + " OBJECTS: ALIGN, SPREAD, DELETE"
                        : r != null ? String.format(Locale.ROOT, "SELECTION %dx%d TILES (H MIRRORS IT)", r[2] - r[0] + 1, r[3] - r[1] + 1) : "THE STAGE");
                params.set(null, null);
                flipBox.setEnabled(false);
                setHelp(null);
                showStageSummary(); // also beside a box or a mixed pick: the stage stays in view
                return;
            }
            inspectorCards.show(inspectorBody, "part");
            if (sameKind) {
                inspectorTitle.setText(many.size() + " x " + Palettes.name(o));
                setHelp("TYPE A NUMBER FOR ALL OF THEM, OR ++16 --8 *2 /2 TO CHANGE EACH ONE BY THAT MUCH");
            } else {
                inspectorTitle.setText(Palettes.name(o) + "  AT " + (s.px() + o.x) + "," + (s.py() + o.y));
                setHelp((Palettes.category(o).title + ". " + Palettes.help(o)).toUpperCase(Locale.ROOT));
            }
            params.set(o, s);
            flipBox.setSelected(o.flipped());
            flipBox.setEnabled(o.canFlip());
        } finally {
            refreshing = false;
        }
    }

    /** The inspector's table: position, then the kind's params by name. */
    final class ParamModel extends AbstractTableModel {
        DocObject o;
        Section s;
        String[] names = new String[0];

        void set(DocObject o, Section s) {
            this.o = o;
            this.s = s;
            names = o == null ? new String[0] : Palettes.paramNames(o);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return o == null ? 0 : 2 + Math.max(names.length, o.params.length); }
        @Override public int getColumnCount() { return 2; }
        @Override public String getColumnName(int c) { return c == 0 ? "PARAM" : "VALUE"; }
        @Override public boolean isCellEditable(int r, int c) { return c == 1; }

        @Override
        public Object getValueAt(int r, int c) {
            if (r == 0) return c == 0 ? "x (stage px)" : "" + (s.px() + o.x);
            if (r == 1) return c == 0 ? "y (stage px)" : "" + (s.py() + o.y);
            int i = r - 2;
            if (c == 0) return i < names.length ? names[i] : "p" + i;
            if (i >= o.params.length) return "";
            // picked parts of one kind with different values: shown as "*"
            for (DocObject other : editor.selectedObjects()) {
                if (other != o && other.kind == o.kind && other.param(i, 0) != o.params[i]) return o.params[i] + " *";
            }
            return "" + o.params[i];
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            Num num = Num.parse(v.toString());
            if (num == null) {
                showStatus("NOT A NUMBER: " + v + " (A NUMBER, OR ++16, --8, *2, /2)");
                return;
            }
            // the shown part and, with several picked, every picked part of its kind (one undo step)
            List<DocObject> all = new ArrayList<>();
            all.add(o);
            for (DocObject other : editor.selectedObjects()) if (other != o && other.kind == o.kind) all.add(other);
            int keep = editor.snap;
            editor.snap = 1; // typed positions are exact
            String what = all.size() > 1 ? all.size() + " x " + Palettes.name(o) : Palettes.name(o);
            editor.history.begin(r < 2 ? "move " + what : "set " + what);
            try {
                for (DocObject obj : all) {
                    int[] p = editor.stagePos(obj);
                    if (p == null) continue;
                    if (r == 0) editor.move(obj, clamp16(num.apply(p[0])) - p[0], 0);
                    else if (r == 1) editor.move(obj, 0, clamp16(num.apply(p[1])) - p[1]);
                    else editor.setParam(obj, r - 2, clamp16(num.apply(obj.param(r - 2, 0))));
                }
            } finally {
                editor.history.end();
                editor.snap = keep;
            }
            if (all.size() > 1) showStatus("CHANGED " + all.size() + " PARTS (" + num + ")");
            SwingUtilities.invokeLater(EditorApp.this::changed);
        }
    }

    /** A typed value: a number, or a change to each value (++n, --n, *n, /n), as in the pro level editors. */
    static final class Num {
        final char op;
        final int n;

        Num(char op, int n) {
            this.op = op;
            this.n = n;
        }

        static Num parse(String t) {
            t = t.trim().replace(" *", "").replace(" ", "");
            try {
                if (t.startsWith("++")) return new Num('+', Integer.parseInt(t.substring(2)));
                if (t.startsWith("--")) return new Num('-', Integer.parseInt(t.substring(2)));
                if (t.startsWith("*")) return new Num('*', Integer.parseInt(t.substring(1)));
                if (t.startsWith("/")) {
                    int d = Integer.parseInt(t.substring(1));
                    return d == 0 ? null : new Num('/', d);
                }
                return new Num('=', Integer.parseInt(t));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        int apply(int v) {
            switch (op) {
                case '+': return v + n;
                case '-': return v - n;
                case '*': return v * n;
                case '/': return Math.floorDiv(v, n);
                default: return n;
            }
        }

        @Override
        public String toString() {
            return op == '=' ? "= " + n : op == '+' ? "++" + n : op == '-' ? "--" + n : op + "" + n;
        }
    }

    /** Record fields are 16 bits. */
    static int clamp16(int v) {
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v));
    }

    private static boolean sameKind(List<DocObject> many, DocObject o) {
        for (DocObject x : many) if (x.kind != o.kind) return false;
        return true;
    }

    /** The inspector's line under its title (null: none). */
    private void setHelp(String s) {
        inspectorHelp.setVisible(s != null);
        if (s != null && !s.equals(inspectorHelp.getText())) inspectorHelp.setText(s);
    }

    /** Nothing (or a box) selected: the stage at a glance, its limits and what the tool does. */
    private void showStageSummary() {
        inspectorCards.show(inspectorBody, "none");
        StageDoc d = editor.doc();
        int parts = 0, rings = 0, enemies = 0, springs = 0, checkpoints = 0;
        boolean start = !d.starts().isEmpty(), goal = !d.goals().isEmpty();
        for (Section sec : d.sections) {
            for (DocObject o : sec.objects) {
                parts++;
                switch (Palettes.category(o)) {
                    case RINGS: rings += Math.max(1, o.copies()); break;
                    case ENEMIES: enemies++; break;
                    case LAUNCHERS: springs++; break;
                    case GOAL: if (!o.isGoal()) checkpoints++; break;
                    default: break;
                }
            }
        }
        String nm = d.name == null ? "THIS STAGE" : d.name.toUpperCase(Locale.ROOT);
        if (!nm.equals(stageName.getText())) stageName.setText(nm);
        String sum = d.widthTiles() * d.tile + " x " + d.heightTiles() * d.tile + " PX, " + d.sections.size() + (d.sections.size() == 1 ? " SECTION" : " SECTIONS") + "\n"
                + parts + " PARTS: " + rings + " RINGS, " + enemies + " ENEMIES, " + springs + " SPRINGS AND BOOSTERS, " + checkpoints + " CHECKPOINTS\n"
                + (start ? "START: YES" : "START: NONE YET (START & GOAL)") + "   " + (goal ? "GOAL: YES" : "GOAL: NONE YET (START & GOAL)");
        // set only when it changed (a brush stroke refreshes this for every cell)
        if (!sum.equals(stageSummary.getText())) stageSummary.setText(sum);
        EditorCanvas.Tool t = canvas.tool;
        String help = t.label + " (" + t.key + "): " + toolText(t) + "\nCLICK A PART TO SEE ITS PARAMS. RIGHT-CLICK ONE FOR ITS OPTIONS.";
        if (!help.equals(noneHelp.getText())) noneHelp.setText(help);
        meterBig.repaint();
    }

    // ------------------------------------------------------------------ actions

    /** The always-shown line of mouse and key hints, for the tool in use. */
    private final JLabel hints = new JLabel(" ");

    private void showHints(EditorCanvas.Tool t) {
        String left;
        switch (t) {
            case BRUSH: left = "PAINT"; break;
            case ERASE: left = "ERASE"; break;
            case FILL: left = "FILL"; break;
            case SELECT: left = "BOX / MOVE"; break;
            case OBJECT: left = "PLACE / MOVE / CHANGE"; break;
            case RINGS: left = "DRAG RINGS"; break;
            case STAMP: left = "DROP STAMP"; break;
            default: left = "DRAW"; break;
        }
        hintTool = t;
        // as many hints as the window has room for, in this order, F1 KEYS always last (no "..." cut)
        String[] items = {"LEFT " + left, "RIGHT " + (t == EditorCanvas.Tool.OBJECT || t == EditorCanvas.Tool.SELECT ? "OPTIONS" : "ERASE"),
            "MIDDLE PAN", "WHEEL ZOOM", "CTRL+Z / Y UNDO / REDO", "P PLAY", "ENTER AGAIN", "CTRL+S SAVE", "ALT PICK", "J TIDY"};
        String end = "F1 KEYS";
        java.awt.FontMetrics fm = hints.getFontMetrics(hints.getFont());
        java.awt.Insets in = hints.getInsets();
        int room = hints.getWidth() - in.left - in.right - 4;
        StringBuilder b = new StringBuilder();
        for (String it : items) {
            String next = b.length() == 0 ? it : b + "  " + it;
            if (room > 0 && fm.stringWidth(next + "  " + end) > room) continue;
            b.setLength(0);
            b.append(next);
        }
        hints.setText(b + "  " + end);
    }

    private EditorCanvas.Tool hintTool = EditorCanvas.Tool.BRUSH;

    private void setTool(EditorCanvas.Tool t) {
        showHints(t);
        canvas.tool = t;
        toolButtons[t.ordinal()].setSelected(true);
        toolHelp.setText(t.label + ": " + toolText(t));
        if (t == EditorCanvas.Tool.STAMP) tabs.setSelectedIndex(TAB_STAMPS);
        if (t == EditorCanvas.Tool.OBJECT && canvas.objectBrush == null) tabs.setSelectedIndex(TAB_OBJECTS);
        if (meterBig != null && editor.selectedObject == null && editor.picked.isEmpty()) refreshInspector();
        canvas.repaint();
    }

    private void setLayer(int i) {
        editor.layer = Editor.Layer.values()[i];
        if (i == 2 && !canvas.showCollision) showStatus("PAINTING COLLISION SHAPES (SHOW COLLISION TO SEE THEM)");
    }

    private void setLayerQuiet(int i) {
        if (layerBox.getSelectedIndex() != i) layerBox.setSelectedIndex(i);
        editor.layer = Editor.Layer.values()[i];
    }

    private void showStatus(String s) {
        status.setText(s);
    }

    /** Undo and redo flash what they changed and show the mascot (unleashed.editor.UndoFlash / Mascot). */
    private final unleashed.editor.UndoFlash flash = new unleashed.editor.UndoFlash();

    private void undo() {
        String l = editor.history.undoText();
        if (flash.undo(editor, System.currentTimeMillis())) showStatus("UNDID " + l);
        else flash.at = System.currentTimeMillis(); // nothing to undo: the mascot shakes
        canvas.flash = flash;
        fixSelection();
        changed();
    }

    private void redo() {
        String l = editor.history.redoText();
        if (flash.redo(editor, System.currentTimeMillis())) showStatus("REDID " + l);
        canvas.flash = flash;
        fixSelection();
        changed();
    }

    private void fixSelection() {
        if (editor.selectedObject != null && editor.sectionOf(editor.selectedObject) == null) editor.selectedObject = null;
        editor.picked.removeIf(o -> editor.sectionOf(o) == null);
        if (canvas.pickedVertex != null && !canvas.pickedVertex.section.paths.contains(canvas.pickedVertex.path)) canvas.pickedVertex = null;
    }

    private void copy() {
        if (editor.copy()) {
            partClipLast = false;
            showStatus("COPIED (CTRL+V PASTES AT THE POINTER)");
        } else {
            showStatus("SELECT A BOX FIRST (S), OR RIGHT-CLICK A PART: COPY");
        }
    }

    private void cut() {
        if (editor.cutSelection()) {
            partClipLast = false;
            showStatus("CUT");
            changed();
        }
    }

    private void paste() {
        if (partClipLast && partClip != null) {
            if (canvas.mouseX == Integer.MIN_VALUE) { showStatus("POINT AT THE STAGE, THEN CTRL+V"); return; }
            DocObject o = placeCopy(partClip, canvas.mouseX, canvas.mouseY);
            showStatus(o == null ? "OUTSIDE EVERY SECTION" : "PUT A COPY OF " + Palettes.name(partClip) + " (CTRL+V AGAIN FOR MORE)");
            canvas.placed(o);
            changed();
            return;
        }
        if (canvas.mouseX != Integer.MIN_VALUE && editor.paste(Math.floorDiv(canvas.mouseX, T()), Math.floorDiv(canvas.mouseY, T()))) {
            showStatus("PASTED");
            setTool(EditorCanvas.Tool.SELECT);
            changed();
        }
    }

    private void deleteSelected() {
        if (canvas.tool == EditorCanvas.Tool.POINTS && canvas.pickedVertex != null) {
            Editor.PathHit h = canvas.pickedVertex;
            editor.deleteVertex(h.section, h.path, h.vertex);
            canvas.pickedVertex = null;
            showStatus("DELETED THE POINT");
        } else {
            List<DocObject> many = editor.selectedObjects();
            if (editor.selection() != null) editor.deleteSelection();
            else if (!many.isEmpty()) editor.deleteAll(many);
        }
        fixSelection();
        changed();
    }

    private void flipSelection() {
        if (editor.flipSelection()) {
            showStatus("MIRRORED THE SELECTION (TILES, GROUND, OBJECTS, LINES)");
            changed();
        } else {
            showStatus("SELECT A BOX FIRST (S), THEN H");
        }
    }

    private void align(Editor.Align a) {
        List<DocObject> many = editor.selectedObjects();
        if (many.size() < 2) { showStatus("PICK TWO OR MORE OBJECTS (SHIFT+CLICK, OR A BOX)"); return; }
        editor.align(many, a);
        showStatus("LINED UP " + many.size() + " OBJECTS");
        changed();
    }

    private void spread(boolean x) {
        List<DocObject> many = editor.selectedObjects();
        if (many.size() < 3) { showStatus("PICK THREE OR MORE OBJECTS"); return; }
        editor.distribute(many, x);
        showStatus("SPREAD " + many.size() + " OBJECTS EVENLY");
        changed();
    }

    private void saveStamp() {
        if (editor.selection() == null) { showStatus("SELECT A BOX FIRST (S), THEN SAVE IT AS A STAMP"); return; }
        String n = JOptionPane.showInputDialog(frame, "Name of the stamp", "MY STAMP");
        if (n == null || n.trim().isEmpty()) return;
        try {
            Stamps.save(stampsDir(), editor.stampFromSelection(n.trim().toUpperCase(Locale.ROOT)));
            refreshStamps();
            tabs.setSelectedIndex(TAB_STAMPS);
            showStatus("SAVED THE STAMP " + n.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't save the stamp", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void deleteStamp() {
        Stamp s = stampList.getSelectedValue();
        if (s == null || s.builtIn) { showStatus("CHOOSE ONE OF YOUR OWN STAMPS (THE BUILT-IN ONES STAY)"); return; }
        if (JOptionPane.showConfirmDialog(frame, "Delete the stamp " + s.name + "?", "Delete stamp", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        Stamps.delete(stampsDir(), s);
        refreshStamps();
    }

    private int selectedSectionIndex() {
        int i = sectionList.getSelectedIndex();
        if (i >= 0) return i;
        // the section under the middle of the view
        int tx = (int) ((canvas.viewX + canvas.getWidth() / canvas.zoom() / 2) / T());
        Section s = editor.doc().sectionAtColumn(tx);
        return s == null ? editor.doc().sections.size() - 1 : editor.doc().sections.indexOf(s);
    }

    private void addSection(boolean after) {
        int i = selectedSectionIndex();
        Sections.Mode mode = Sections.Mode.values()[addMode.getSelectedIndex()];
        Section s = editor.addSection(i, after, mode, (Integer) addWidth.getValue());
        refreshAll();
        sectionList.setSelectedValue(s, true);
        showStatus("ADDED " + s.name + " (" + mode + ") " + (after ? "AFTER" : "BEFORE") + " " + editor.doc().sections.get(after ? i : i + 1).name);
        changed();
    }

    private void extend(boolean leftSide, int sign) {
        Section s = editor.doc().sections.get(selectedSectionIndex());
        int n = (Integer) addWidth.getValue() * sign;
        showStatus(editor.extendSection(s, leftSide ? n : 0, leftSide ? 0 : n));
        refreshAll();
        changed();
    }

    private void nudge(int dy) {
        Section s = sectionList.getSelectedValue();
        if (s == null) { showStatus("CHOOSE A SECTION FIRST"); return; }
        editor.nudgeSection(s, dy);
        changed();
    }

    private void renameSection() {
        Section s = sectionList.getSelectedValue();
        if (s == null) return;
        String n = JOptionPane.showInputDialog(frame, "Section name", s.name);
        if (n != null && !n.trim().isEmpty()) editor.renameSection(s, n.trim().toUpperCase(Locale.ROOT));
        changed();
    }

    private void removeSection() {
        Section s = sectionList.getSelectedValue();
        if (s == null || editor.doc().sections.size() < 2) { showStatus("CHOOSE A SECTION (THE LAST ONE STAYS)"); return; }
        editor.removeSection(s);
        refreshAll();
        showStatus("REMOVED " + s.name + " (UNDO BRINGS IT BACK)");
        changed();
    }

    private void go(Navigator.Kind k, boolean next) {
        List<Navigator.Target> ts = Navigator.targets(editor.doc(), lastReport);
        int fromX = (int) (canvas.viewX + canvas.getWidth() / canvas.zoom() / 2);
        Navigator.Target t = next ? Navigator.next(ts, k, fromX) : Navigator.first(ts, k);
        if (t == null) {
            showStatus(k == Navigator.Kind.PROBLEM ? "NO PROBLEMS WITH A PLACE (CHECK FIRST: CTRL+K)" : "NO " + k + " IN THIS STAGE");
            return;
        }
        canvas.centreOn(t.x, t.y);
        showStatus(t.label);
        minimap.repaint();
    }

    // ------------------------------------------------------------------ a placed part's options, pins, params, history

    /** The palette entry a placed part was made from (its name and kind), or null. */
    private static Palettes.ObjectEntry entryOf(DocObject o) {
        String n = Palettes.name(o);
        Palettes.ObjectEntry kind = null;
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            if (e.template.kind != o.kind) continue;
            if (e.name.equals(n)) return e;
            if (kind == null) kind = e;
        }
        return kind;
    }

    /** A copy of a placed part (its params too) with its base at stage (x, y), one undo step; null if it can't be. */
    private DocObject placeCopy(DocObject src, int x, int y) {
        Palettes.ObjectEntry e = entryOf(src);
        if (e == null || src.region() != null) return null;
        editor.history.begin("copy " + Palettes.name(src));
        DocObject p;
        try {
            p = editor.place(e, x, y);
            if (p != null) for (int i = 0; i < src.params.length; i++) editor.setParam(p, i, src.params[i]);
        } finally {
            editor.history.end();
        }
        if (p != null) p.activation = src.activation;
        return p;
    }

    /** Right-click on a placed part: its options (Shift+right-click deletes it at once). */
    private void partMenu(DocObject o, java.awt.event.MouseEvent e) {
        refreshInspector();
        javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
        java.util.function.BiFunction<String, Runnable, JMenuItem> add = (label, r) -> {
            JMenuItem i = new JMenuItem(label);
            i.setFont(font);
            i.addActionListener(ev -> r.run());
            m.add(i);
            return i;
        };
        JMenuItem head = new JMenuItem(Palettes.name(o));
        head.setFont(EditorPalettes.pixelFont(16, true));
        head.setEnabled(false);
        m.add(head);
        add.apply("PLAY FROM HERE", () -> {
            int[] p = editor.stagePos(o);
            if (p != null) playFrom(p[0], p[1] - 2);
        });
        JMenuItem copyItem = add.apply("COPY   (CTRL+V PUTS COPIES AT THE POINTER)", () -> {
            partClip = o.copy();
            partClipLast = true;
            showStatus("COPIED " + Palettes.name(o) + ": CTRL+V PUTS A COPY AT THE POINTER");
        });
        copyItem.setEnabled(o.region() == null && entryOf(o) != null);
        add.apply("FLIP   (F)", () -> { editor.toggleFlip(o); changed(); }).setEnabled(o.canFlip());
        boolean many = editor.picked.contains(o) && editor.picked.size() > 1;
        add.apply(many ? "DELETE THE " + editor.picked.size() + " PICKED" : "DELETE   (DEL)", () -> {
            if (many) editor.deleteAll(new ArrayList<>(editor.picked));
            else editor.delete(o);
            fixSelection();
            changed();
        });
        int same = 0;
        String name = Palettes.name(o);
        for (Section sec : editor.doc().sections) for (DocObject x : sec.objects) if (x.kind == o.kind && Palettes.name(x).equals(name)) same++;
        final int sameN = same;
        add.apply("SAME KIND: PICK ALL " + same, () -> {
            editor.picked.clear();
            for (Section sec : editor.doc().sections) for (DocObject x : sec.objects) if (x.kind == o.kind && Palettes.name(x).equals(name)) editor.picked.add(x);
            editor.selectedObject = o;
            showStatus("PICKED " + sameN + " x " + name + ": THE PARAM TABLE CHANGES THEM ALL (++16, --8, *2)");
            changed();
        });
        add.apply("PARAMS", () -> {
            refreshInspector();
            if (paramTable.getRowCount() > 2) {
                paramTable.requestFocusInWindow();
                paramTable.changeSelection(2, 1, false, false);
                paramTable.editCellAt(2, 1);
            } else {
                paramTable.requestFocusInWindow();
            }
            showStatus("TYPE A VALUE, OR ++16, --8, *2, /2");
        });
        m.addSeparator();
        add.apply("COPY ITS PARAMS   (CTRL+SHIFT+C)", this::copyParams);
        add.apply("PASTE PARAMS   (CTRL+SHIFT+V)", this::pasteParams).setEnabled(paramClip != null && paramClipKind == o.kind);
        m.show(canvas, e.getX(), e.getY());
    }

    /** Right-click on a point of a line (EDIT POINTS). */
    private void pointMenu(unleashed.editor.Editor.PathHit h, java.awt.event.MouseEvent e) {
        javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
        JMenuItem round = new JMenuItem("ROUND THIS CORNER");
        round.setFont(font);
        round.setEnabled(h.vertex > 0 && h.vertex < h.path.points() - 1);
        round.addActionListener(ev -> showStatus(canvas.roundCorner(h)));
        m.add(round);
        JMenuItem del = new JMenuItem("DELETE THE POINT   (DEL)");
        del.setFont(font);
        del.addActionListener(ev -> {
            editor.deleteVertex(h.section, h.path, h.vertex);
            canvas.pickedVertex = null;
            fixSelection();
            changed();
            showStatus("DELETED THE POINT");
        });
        m.add(del);
        m.show(canvas, e.getX(), e.getY());
    }

    private void copyParams() {
        DocObject o = editor.selectedObject;
        if (o == null || editor.sectionOf(o) == null) { showStatus("SELECT A PART FIRST (CLICK IT), THEN CTRL+SHIFT+C"); return; }
        paramClip = o.params.clone();
        paramClipKind = o.kind;
        paramClipName = Palettes.name(o);
        showStatus("COPIED THE PARAMS OF " + paramClipName + ": PICK PARTS OF THE SAME KIND, THEN CTRL+SHIFT+V");
    }

    private void pasteParams() {
        if (paramClip == null) { showStatus("COPY A PART'S PARAMS FIRST (CTRL+SHIFT+C)"); return; }
        List<DocObject> to = new ArrayList<>();
        for (DocObject o : editor.selectedObjects()) if (o.kind == paramClipKind) to.add(o);
        if (to.isEmpty()) { showStatus("PICK PARTS LIKE " + paramClipName + " FIRST (THE PARAMS FIT ONLY THAT KIND)"); return; }
        editor.history.begin("paste params");
        try {
            for (DocObject o : to) for (int i = 0; i < paramClip.length; i++) editor.setParam(o, i, paramClip[i]);
        } finally {
            editor.history.end();
        }
        showStatus("PASTED THE PARAMS ON " + to.size() + (to.size() == 1 ? " PART" : " PARTS"));
        changed();
    }

    /** HISTORY: back (or forward) to step {@code i} as one TOCK flash. */
    private void jumpTo(int i) {
        int before = editor.history.current();
        if (flash.jumpTo(editor, i, System.currentTimeMillis())) {
            int n = flash.count;
            showStatus((i < before ? "WENT BACK " : "WENT FORWARD ") + n + (n == 1 ? " STEP" : " STEPS") + (i < 0 ? ": THE STAGE AS OPENED" : ""));
        }
        canvas.flash = flash;
        fixSelection();
        changed();
        historyList.refresh();
    }

    private void togglePin(Palettes.ObjectEntry e) {
        if (!pins.pinned(e) && pins.full()) {
            showStatus("ALREADY " + unleashed.editor.Pins.MAX + " PINNED: RIGHT-CLICK ONE TO UNPIN IT FIRST");
            return;
        }
        boolean on = pins.toggle(e);
        showStatus(on ? "PINNED " + e.name + ": IT COMES FIRST IN THE PARTS (RIGHT-CLICK AGAIN UNPINS)" : "UNPINNED " + e.name);
        refreshParts();
        refreshObjects();
        objectList.repaint();
    }

    // ------------------------------------------------------------------ the tour, NEW and play again

    /** The ? button: the tour, the keys, making a stage longer. */
    private void helpMenu() {
        javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
        for (Object[] it : new Object[][] {{"TOUR (TOCK'S FIRST STEPS)", (Runnable) this::startTour},
                {"KEYS AND MOUSE   (F1)", (Runnable) this::shortcutsDialog}, {"HOW TO MAKE A STAGE LONGER", (Runnable) this::longerHelp}}) {
            JMenuItem i = new JMenuItem((String) it[0]);
            i.setFont(font);
            i.addActionListener(ev -> ((Runnable) it[1]).run());
            m.add(i);
        }
        m.show(helpButton, 0, helpButton.getHeight());
    }

    private void startTour() {
        if (tourShown != null && tourShown.showing()) return;
        tourShown = EditorTour.start(frame, home, this::tourTarget, () -> {
            tourShown = null;
            canvas.requestFocusInWindow();
            showStatus("TOUR DONE: HELP > TOUR SHOWS IT AGAIN");
        });
        if (tourShown == null) showStatus("NO TOUR IN THIS BUILD");
    }

    /** The real button a tour card points at (null: the card stands in the middle). */
    private Component tourTarget(unleashed.editor.Tour.Target t) {
        switch (t) {
            case PAINT: return toolButtons[EditorCanvas.Tool.BRUSH.ordinal()];
            case PARTS: return partsBar.isShowing() ? partsBar : tabs;
            case LINE: {
                Component c = toolButtons[EditorCanvas.Tool.LINE.ordinal()];
                return c.isShowing() ? c : viewButton;
            }
            case PLAY: return playButton;
            case SAVE: return saveButton;
            default: return null;
        }
    }

    /** NEW: a starter (BLANK RUNWAY, SHORT COURSE) in a zone's tiles, or a stage of the game. */
    private void newStage() {
        unleashed.advance.stage.GameVariant now = editor.doc().variant;
        List<String> names = new ArrayList<>();
        List<Integer> levels = new ArrayList<>();
        for (int l : unleashed.editor.JavaStages.LEVELS) {
            if (!unleashed.editor.JavaStages.available(l)) continue;
            unleashed.advance.stage.GameVariant v = unleashed.editor.JavaStages.variant(l);
            try {
                StageDoc.use(v);
                names.add(StageLoader.load(unleashed.editor.JavaStages.buildLevel(l)).name().toUpperCase(Locale.ROOT)
                        + (v == unleashed.advance.stage.GameVariant.MOBILE ? "  (240x320)" : ""));
                levels.add(l);
            } catch (RuntimeException e) {
                // a level the files don't have: left out
            }
        }
        StageDoc.use(now);
        if (levels.isEmpty()) { openOriginal(); return; }
        JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
        ButtonGroup g = new ButtonGroup();
        javax.swing.JRadioButton[] kinds = new javax.swing.JRadioButton[unleashed.editor.Starters.Kind.values().length + 1];
        for (int i = 0; i < kinds.length; i++) {
            String label = i < kinds.length - 1
                    ? unleashed.editor.Starters.Kind.values()[i].title + ": " + unleashed.editor.Starters.Kind.values()[i].help
                    : "A STAGE OF THE GAME: AS IT IS, TO CHANGE OR MAKE LONGER";
            kinds[i] = new javax.swing.JRadioButton(label, i == 0);
            kinds[i].setFont(font);
            kinds[i].setOpaque(false);
            kinds[i].setForeground(Color.WHITE);
            g.add(kinds[i]);
            p.add(kinds[i]);
        }
        JComboBox<String> zone = new JComboBox<>(names.toArray(new String[0]));
        zone.setFont(font);
        p.add(label("IN THE TILES, BACKGROUND AND MUSIC OF:"));
        p.add(zone);
        if (JOptionPane.showConfirmDialog(frame, p, "New stage", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        if (!keepWork()) return;
        int level = levels.get(zone.getSelectedIndex());
        int k = 0;
        while (k < kinds.length && !kinds[k].isSelected()) k++;
        try {
            if (k >= kinds.length - 1) {
                StageDoc d = unleashed.editor.JavaStages.open(level);
                opened(d, null, "OPENED " + d.name.toUpperCase(Locale.ROOT) + (unleashed.editor.JavaStages.isMobile(level) ? " (240x320 STAGE, 20 PX TILES)" : ""));
                return;
            }
            unleashed.editor.Starters.Kind kind = unleashed.editor.Starters.Kind.values()[k];
            String zoneName = names.get(zone.getSelectedIndex());
            showStatus("MAKING THE " + kind.title + "...");
            frame.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
            // it builds the stage from your game files (under a second): off the window's thread
            new Thread(() -> {
                StageDoc d = null;
                Exception err = null;
                try {
                    d = unleashed.editor.Starters.make(kind, level);
                } catch (Exception | LinkageError ex) {
                    err = ex instanceof Exception ? (Exception) ex : new Exception(ex);
                }
                final StageDoc dd = d;
                final Exception ee = err;
                SwingUtilities.invokeLater(() -> {
                    frame.setCursor(java.awt.Cursor.getDefaultCursor());
                    if (dd == null) {
                        StageDoc.use(now);
                        JOptionPane.showMessageDialog(frame, String.valueOf(ee == null ? "?" : ee.getMessage()), "Couldn't make the stage", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    opened(dd, null, "NEW " + kind.title + " IN " + zoneName + ": BUILD ON IT, THEN SAVE IT UNDER A NAME");
                    savedVersion = -1;
                    updateTitle();
                });
            }, "starter").start();
        } catch (Exception e) {
            StageDoc.use(now);
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't make the stage", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void playAgain() {
        if (lastPlay == null) { showStatus("PLAY ONCE FIRST (P FROM THE POINTER, OR PLAY): ENTER THEN PLAYS AGAIN FROM THERE"); return; }
        playFrom(lastPlay[0], lastPlay[1]);
    }

    private File testDir() {
        return new File(home, "test");
    }

    /** The CHECK's flow strip (the trail's replaces it while there is one). */
    private unleashed.editor.Flow checkFlow;

    /**
     * The editor's window has the focus again after a test-play in the game's window: the trail the game
     * wrote (where Sonic went, where he died), PLAY AGAIN on Enter (or R now). The view, zoom, tool and
     * selection are as they were: the editor stayed open.
     */
    private void backFromPlay() {
        // the game still running (the editor clicked mid-play): nothing yet; its end brings this back
        if (!playWatch.over()) return;
        playWatch.takenBack();
        unleashed.editor.TestPlayTrailFile.Trail t = null;
        try {
            t = unleashed.editor.TestPlayTrailFile.read(testDir(), unleashed.editor.JavaStages.levelOf(editor.doc()), playStarted);
        } catch (RuntimeException e) {
            // no trail: just the PLAY AGAIN note
        }
        justBack = true;
        String again = "ENTER (OR R NOW) PLAYS AGAIN FROM " + (lastPlay == null || lastPlay[0] < 0 ? "THE START" : "THE SAME PLACE");
        if (t == null || t.isEmpty()) {
            showStatus("BACK IN THE EDITOR: " + again);
            return;
        }
        canvas.trail = new ArrayList<>(t.points);
        canvas.deaths = new ArrayList<>(t.deaths);
        try {
            minimap.flow = unleashed.editor.Flow.fromTrail(t.pointsOnly(), unleashed.editor.TestPlayTrailFile.FRAME_STEP, editor.doc().widthTiles() * editor.doc().tile);
        } catch (RuntimeException e) {
            // the strip stays as it was
        }
        canvas.repaint();
        minimap.repaint();
        showStatus("BACK: " + t.summary() + ". THE CYAN LINE IS WHERE SONIC WENT" + (t.deaths.isEmpty() ? "" : ", X WHERE HE DIED") + ". " + again);
    }

    private void clearTrail() {
        canvas.trail.clear();
        canvas.deaths.clear();
        unleashed.editor.TestPlayTrailFile.clear(testDir());
        minimap.flow = checkFlow;
        canvas.repaint();
        minimap.repaint();
        showStatus("TRAIL CLEARED");
    }

    // ------------------------------------------------------------------ files and safety

    private JFileChooser chooser() {
        JFileChooser fc = new JFileChooser(file != null ? file.getParentFile() : stagesDir != null ? stagesDir : new File(System.getProperty("user.home")));
        fc.setFileFilter(new FileNameExtensionFilter("Your stages (.stage.json, .level)", "json", "level"));
        pixelText(fc);
        return fc;
    }

    /**
     * The editor's pixel text (Silkscreen at its whole-pixel 16) on a file chooser's own parts: its lists,
     * fields, labels and buttons; the rest of Swing keeps its look. Text smoothing is off for the whole
     * editor (PcEditor: awt.useSystemAAFontSettings / swing.aatext).
     */
    private void pixelText(java.awt.Component c) {
        if (!font.getFamily().equals(Font.MONOSPACED)) c.setFont(font); // no Silkscreen loaded: Swing's own
        if (c instanceof java.awt.Container) {
            for (java.awt.Component k : ((java.awt.Container) c).getComponents()) pixelText(k);
        }
        if (c instanceof javax.swing.JComboBox) {
            javax.swing.ListCellRenderer<?> r = ((javax.swing.JComboBox<?>) c).getRenderer();
            if (r instanceof java.awt.Component) pixelText((java.awt.Component) r);
        }
    }

    /** Asks what to do with unsaved changes; false = cancel. */
    private boolean keepWork() {
        if (!dirty()) return true;
        int c = JOptionPane.showConfirmDialog(frame, "Save the changes to " + editor.doc().name + " first?", "Unsaved changes", JOptionPane.YES_NO_CANCEL_OPTION);
        if (c == JOptionPane.CANCEL_OPTION || c == JOptionPane.CLOSED_OPTION) return false;
        if (c == JOptionPane.YES_OPTION) return save(false);
        autosave(); // a version stays, just in case
        return true;
    }

    private void opened(StageDoc d, File f, String what) {
        canvas.endSweep();
        styleLoading = false;
        editor.open(d);
        SwingUtilities.invokeLater(() -> styleWarm.start(editor.doc())); // the other style for this stage's zone
        if (unleashed.editor.StyleSwitch.style() == d.variant) unleashed.editor.StyleSwitch.setStyle(null); // its own art
        if (styleButton != null) restyled();
        file = f;
        savedVersion = autosavedVersion = editor.version();
        canvas.renderer.clear();
        canvas.trail.clear();
        canvas.deaths.clear();
        canvas.shaped = null;
        minimap.flow = checkFlow = null;
        lastPlay = null;
        justBack = false;
        playWatch.takenBack();
        if (historyList != null) historyList.reset();
        lastReport = null;
        problemModel.clear();
        refreshAll();
        refreshStamps();
        canvas.fitHeight();
        if (f != null) addRecent(f);
        showStatus(what);
    }

    private void openFile() {
        if (!keepWork()) return;
        JFileChooser fc = chooser();
        if (fc.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        openPath(fc.getSelectedFile());
    }

    private void openPath(File f) {
        try {
            opened(readStage(f), f, "OPENED " + f.getName());
        } catch (Exception e) {
            StageDoc.use(editor.doc().variant); // reading it may have switched to the other build's files
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't open", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openOriginal() {
        if (!keepWork()) return;
        // the Java port's day stages: the 176x220 game's, and the 240x320 stages it plays (Mazuri 1, Chun-Nan 3)
        unleashed.advance.stage.GameVariant now = editor.doc().variant;
        java.util.List<String> names = new java.util.ArrayList<String>();
        java.util.List<Integer> levels = new java.util.ArrayList<Integer>();
        for (int l : unleashed.editor.JavaStages.LEVELS) {
            if (!unleashed.editor.JavaStages.available(l)) continue;
            unleashed.advance.stage.GameVariant v = unleashed.editor.JavaStages.variant(l);
            StageDoc.use(v);
            names.add(StageLoader.load(unleashed.editor.JavaStages.buildLevel(l)).name().toUpperCase(Locale.ROOT)
                    + (v == unleashed.advance.stage.GameVariant.MOBILE ? "  (240x320 STAGE)" : ""));
            levels.add(l);
        }
        StageDoc.use(now);
        if (!unleashed.editor.JavaStages.available(unleashed.editor.JavaStages.MAZURI_1)) {
            names.add("MAZURI 1, CHUN-NAN 3: ADD YOUR 240x320 JAR IN THE LAUNCHER (ART)");
            levels.add(-1);
        }
        Object c = JOptionPane.showInputDialog(frame, "Open a stage of the game (it becomes section 1)", "Original stage",
                JOptionPane.PLAIN_MESSAGE, null, names.toArray(), names.get(0));
        if (c == null) return;
        int level = levels.get(names.indexOf(c.toString()));
        if (level < 0) return;
        StageDoc d = unleashed.editor.JavaStages.open(level);
        opened(d, null, "OPENED " + d.name.toUpperCase(Locale.ROOT) + (unleashed.editor.JavaStages.isMobile(level) ? " (240x320 STAGE, 20 PX TILES)" : ""));
    }

    private void duplicate() {
        try {
            StageDoc d = Versions.duplicate(editor.doc());
            opened(d, null, "A COPY: SAVE IT UNDER A NEW NAME (THE ORIGINAL FILE IS UNCHANGED)");
            savedVersion = -1;
            updateTitle();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't duplicate", JOptionPane.ERROR_MESSAGE);
        }
    }

    private boolean save(boolean as) {
        if (file == null || as) {
            JFileChooser fc = chooser();
            fc.setSelectedFile(new File(fc.getCurrentDirectory(), editor.doc().name.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase(Locale.ROOT) + ".stage.json"));
            if (fc.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return false;
            File chosen = fc.getSelectedFile();
            if (chosen.getName().endsWith(LEVEL_EXT)) chosen = new File(chosen.getPath().substring(0, chosen.getPath().length() - LEVEL_EXT.length()) + ".stage.json");
            if (!chosen.getName().endsWith(".json")) chosen = new File(chosen.getPath() + ".stage.json");
            if (insideGameData(chosen)) {
                // the game's levels are never changed: a stage is always the player's own file elsewhere
                JOptionPane.showMessageDialog(frame, "That folder holds the game's own data. Your stages are saved as your own files: choose another folder (your stages folder is the usual place).",
                        "Choose another folder", JOptionPane.WARNING_MESSAGE);
                return false;
            }
            file = chosen;
        }
        return saveTo(file);
    }

    boolean saveTo(File f) {
        // a .level opened on its own is saved as a document beside it (the .level is written again too)
        if (f.getName().endsWith(LEVEL_EXT)) f = file = new File(f.getPath().substring(0, f.getPath().length() - LEVEL_EXT.length()) + ".stage.json");
        try (OutputStream out = new FileOutputStream(f)) {
            DocFormat.write(editor.doc(), out);
            savedVersion = editor.version();
            updateTitle();
            addRecent(f);
            if (unleashed.editor.EditorFeatures.ADVANCE) {
                showStatus("SAVED " + f.getName() + " (" + DocFormat.NAME + ")");
                return true;
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't save", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        // beside it, the stage as the Java port plays it (the player's own file; never written into a jar)
        File level = levelFileFor(f);
        try {
            java.nio.file.Files.write(level.toPath(), unleashed.editor.JavaStages.save(editor.doc()));
            showStatus("SAVED " + f.getName() + " AND " + level.getName() + " (PLAYS IN THE GAME)");
            return true;
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't save", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private String versionKey() {
        return file != null ? file.getName() : editor.doc().name;
    }

    /** Saves a version if anything changed since the last one (kept: the newest 20 per stage). */
    void autosave() {
        if (editor.version() == autosavedVersion) return;
        try {
            versions.save(versionKey(), editor.doc());
            autosavedVersion = editor.version();
        } catch (Exception e) {
            showStatus("AUTOSAVE FAILED: " + e.getMessage());
        }
    }

    private void versionsDialog() {
        autosave();
        List<Versions.Version> vs = versions.list(versionKey());
        if (vs.isEmpty()) { showStatus("NO VERSIONS YET (ONE IS KEPT EVERY MINUTE WHILE YOU WORK)"); return; }
        String[] labels = new String[vs.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = (i + 1) + ".  " + vs.get(i).label();
        Object c = JOptionPane.showInputDialog(frame, "Restore a version of " + versionKey() + " (the newest " + Versions.KEEP + " are kept).\n"
                + "It opens as unsaved changes: SAVE keeps it, UNDO isn't needed.", "Versions", JOptionPane.PLAIN_MESSAGE, null, labels, labels[0]);
        if (c == null) return;
        Versions.Version v = vs.get(java.util.Arrays.asList(labels).indexOf(c));
        try {
            StageDoc d = Versions.restore(v);
            File f = file;
            opened(d, f, "RESTORED THE VERSION OF " + v.label() + " (SAVE TO KEEP IT)");
            savedVersion = -1;
            updateTitle();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't restore", JOptionPane.ERROR_MESSAGE);
        }
    }

    private File recentFile() {
        return new File(home, "recent.txt");
    }

    void addRecent(File f) {
        try {
            Versions.addRecent(recentFile(), f.getCanonicalPath());
        } catch (java.io.IOException e) {
            Versions.addRecent(recentFile(), f.getAbsolutePath());
        }
        refreshRecent();
    }

    private void refreshRecent() {
        if (recentMenu == null) return;
        recentMenu.removeAll();
        List<String> r = Versions.recent(recentFile());
        if (r.isEmpty()) {
            JMenuItem none = new JMenuItem("(NOTHING YET)");
            none.setEnabled(false);
            recentMenu.add(none);
        }
        for (String p : r) item(recentMenu, new File(p).getName(), null, () -> { if (keepWork()) openPath(new File(p)); });
    }

    private void quit() {
        if (!keepWork()) return;
        frame.dispose();
        System.exit(0);
    }

    // ------------------------------------------------------------------ checks and test-play

    private void check() {
        tabs.setSelectedIndex(TAB_PROBLEMS);
        problemSummary.setText("CHECKING (THE WALKER EXPLORES THE STAGE, THE ARCS AND GAPS ARE TRIED WITH THE REAL PHYSICS)...");
        problemModel.clear();
        new Thread(() -> {
            Validator.Report r;
            StageDoc doc = editor.doc();
            try {
                r = Validator.deep(doc);
            } catch (RuntimeException e) {
                SwingUtilities.invokeLater(() -> problemSummary.setText("CHECK FAILED: " + e));
                return;
            }
            SwingUtilities.invokeLater(() -> showReport(r));
            // the flow strip under the map: the physics holding right (a test-play's trail replaces it)
            unleashed.editor.Flow f = null;
            try {
                f = unleashed.editor.Flow.of(doc);
            } catch (RuntimeException e) {
                // no strip
            }
            final unleashed.editor.Flow ff = f;
            SwingUtilities.invokeLater(() -> {
                if (editor.doc() != doc) return;
                checkFlow = ff;
                if (canvas.trail.isEmpty()) minimap.flow = ff;
                minimap.repaint();
            });
        }, "check").start();
    }

    void showReport(Validator.Report r) {
        lastReport = r;
        problemSummary.setText(summary(r));
        problemSummary.setCaretPosition(0);
        problemModel.clear();
        for (Validator.Issue i : r.issues) problemModel.addElement(i);
        for (Validator.Issue i : r.tips) problemModel.addElement(i);
        String tips = r.tips.isEmpty() ? "" : ", " + r.tips.size() + (r.tips.size() == 1 ? " TIP" : " TIPS");
        showStatus(r.ok() ? "CHECK: OK, " + r.issues.size() + " NOTE(S)" + tips + ". CLICK ONE TO GO THERE" : "CHECK: " + r.errors() + " ERROR(S)" + tips + ". CLICK ONE TO GO THERE");
    }

    static String summary(Validator.Report r) {
        StringBuilder b = new StringBuilder();
        b.append(r.ok() ? "READY TO PLAY" : "FIX THE ERRORS FIRST").append('\n');
        if (unleashed.editor.EditorFeatures.ADVANCE) b.append(String.format(Locale.ROOT, "SIZE %d x %d PX (REDUX MAX %d; LARGEST SA2 ACT %d x %d)%n", r.widthPx, r.heightPx, Validator.MAX_PX, Validator.KNOWN_W, Validator.KNOWN_H));
        else b.append(String.format(Locale.ROOT, "SIZE %d x %d PX%n", r.widthPx, r.heightPx));
        if (unleashed.editor.EditorFeatures.ADVANCE && r.tiles8 >= 0) b.append(String.format(Locale.ROOT, "8x8 TILES ABOUT %d OF %d, COLLISION SHAPES ABOUT %d OF %d%n", r.tiles8, Validator.MAX_TILES, r.shapes8, Validator.MAX_SHAPES));
        if (unleashed.editor.EditorFeatures.ADVANCE && r.colours >= 0) b.append(String.format(Locale.ROOT, "COLOURS ABOUT %d (STAGE + BACKGROUND; %d WITH THE SPRITES)%n", r.colours, Validator.MAX_COLOURS));
        if (r.walk != null) b.append("WALKER: ").append(r.goalReached ? "REACHES THE GOAL" : "DOESN'T REACH THE GOAL").append('\n');
        if (r.issues.isEmpty()) b.append("NO PROBLEMS FOUND.\n");
        if (!r.tips.isEmpty()) b.append(r.tips.size()).append(r.tips.size() == 1 ? " TIP" : " TIPS").append(" BELOW: ADVICE, NEVER AN ERROR.\n");
        return b.toString();
    }

    static String report(Validator.Report r) {
        StringBuilder b = new StringBuilder(summary(r));
        for (Validator.Issue i : r.issues) b.append(i.error ? "ERROR: " : "NOTE: ").append(i.text).append(i.hint.isEmpty() ? "" : "  FIX: " + i.hint).append('\n');
        for (Validator.Issue i : r.tips) b.append("TIP: ").append(i.text).append(i.hint.isEmpty() ? "" : "  TRY: " + i.hint).append('\n');
        return b.toString();
    }

    private void playFromPointer() {
        if (canvas.mouseX != Integer.MIN_VALUE) playFrom(canvas.mouseX, canvas.mouseY);
        else playFrom(-1, -1);
    }

    private void playFromCheckpoint() {
        int[] p = TestPlay.checkpointFoot(editor.doc(), checkpointTurn++);
        if (p == null) { showStatus("NO CHECKPOINTS: PLAYING FROM THE START"); playFrom(-1, -1); return; }
        playFrom(p[0], p[1] - 2);
    }

    /** Test-play from stage pixel (x, y), or the stage's start if x &lt; 0. */
    // ------------------------------------------------------------------ views (BUILD / PRO)

    private void toggleView() {
        setView(view == unleashed.editor.EditorViews.View.BUILD ? unleashed.editor.EditorViews.View.PRO : unleashed.editor.EditorViews.View.BUILD);
    }

    private void setView(unleashed.editor.EditorViews.View v) {
        view = v;
        viewButton.setText("VIEW: " + v.name());
        for (EditorCanvas.Tool t : EditorCanvas.Tool.values()) {
            toolButtons[t.ordinal()].setVisible(unleashed.editor.EditorViews.offers(v, t.name()));
        }
        if (!unleashed.editor.EditorViews.offers(v, canvas.tool.name())) setTool(EditorCanvas.Tool.OBJECT);
        canvas.tapCycles = v == unleashed.editor.EditorViews.View.BUILD;
        showGates = showAngles = false;
        canvas.gates = null;
        canvas.angles = null;
        refreshParts();
        if (v == unleashed.editor.EditorViews.View.PRO) {
            proModes();
        }
        frame.getContentPane().revalidate();
        canvas.repaint();
        showStatus(v == unleashed.editor.EditorViews.View.BUILD ? "BUILD: PICK A PART, CLICK TO PUT IT, CLICK IT AGAIN TO CHANGE IT, J TIDIES"
                : unleashed.editor.EditorFeatures.ADVANCE ? "PRO: EVERY TOOL; GATES, ANGLES A / B, CAMERA BOXES, MARKERS, TEST WITH SPEED (PLAY MENU)"
                : "PRO: EVERY TOOL; GROUND ANGLES A / B (F4 / F5), CAMERA BOXES, MARKERS, CHUNKS (VIEW MENU)");
    }

    /** The BUILD view's parts bar: group buttons, then big icons of the group's parts (and the recent ones). */
    private void refreshParts() {
        partsBar.removeAll();
        partsBar.setVisible(view == unleashed.editor.EditorViews.View.BUILD);
        if (view != unleashed.editor.EditorViews.View.BUILD) return;
        for (unleashed.editor.BuildParts.Group g : unleashed.editor.BuildParts.groups()) {
            final unleashed.editor.BuildParts.Group gg = g;
            JButton b = button(g.title, () -> { partsGroup = gg; refreshParts(); });
            if (g == partsGroup) b.setForeground(new Color(0xF8EA04));
            partsBar.add(b);
        }
        partsBar.add(label(" | "));
        // pinned parts first (right-click a part pins it), then the recent ones not pinned
        List<Palettes.ObjectEntry> pinned = pins.list();
        List<Palettes.ObjectEntry> parts = new ArrayList<>(pins.withRecent(recent.recent()));
        parts.removeAll(pinned);
        if (!pinned.isEmpty()) partsBar.add(label("PINNED"));
        for (Palettes.ObjectEntry e : pinned) partsBar.add(partButton(e));
        if (!parts.isEmpty()) partsBar.add(label("RECENT"));
        for (Palettes.ObjectEntry e : parts) partsBar.add(partButton(e));
        if (!parts.isEmpty() || !pinned.isEmpty()) partsBar.add(label(" | "));
        int n = 0;
        for (Palettes.ObjectEntry e : unleashed.editor.BuildParts.parts(partsGroup)) {
            if (n++ >= 24) break; // the rest: the OBJECTS tab's list
            partsBar.add(partButton(e));
        }
        partsBar.revalidate();
        partsBar.repaint();
    }

    private JButton partButton(Palettes.ObjectEntry e) {
        JButton b = new JButton(EditorPalettes.icon(e.template));
        // drag it straight onto the stage (the canvas takes the part's name, as from the OBJECTS list)
        b.setTransferHandler(new TransferHandler() {
            @Override public int getSourceActions(JComponent c) { return COPY; }
            @Override protected Transferable createTransferable(JComponent c) {
                recent.used(e);
                return new StringSelection(e.name);
            }
        });
        b.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override public void mouseDragged(java.awt.event.MouseEvent ev) {
                b.getTransferHandler().exportAsDrag(b, ev, TransferHandler.COPY);
            }
        });
        boolean pin = pins.pinned(e);
        b.setToolTipText(e.name + ": " + Palettes.help(e.template) + (pin ? " (PINNED: RIGHT-CLICK UNPINS)" : " (RIGHT-CLICK PINS IT)"));
        b.setFocusable(false);
        b.setBackground(e == canvas.objectBrush ? new Color(0x1A5CC8) : EditorPalettes.NAVY);
        b.setBorder(javax.swing.BorderFactory.createLineBorder(e == canvas.objectBrush ? new Color(0xF8EA04) : pin ? EditorPalettes.PALE : new Color(0x0E1A40), 2));
        b.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent ev) {
                if (SwingUtilities.isRightMouseButton(ev)) togglePin(e);
            }
        });
        b.addActionListener(ev -> {
            canvas.objectBrush = e;
            recent.used(e);
            setTool(EditorCanvas.Tool.OBJECT);
            showStatus(e.name + ": CLICK THE STAGE TO PUT IT");
            refreshParts();
        });
        return b;
    }

    /** PRO: what the view's modes offer (the overlays are in the VIEW menu, F3-F5). */
    private void proModes() {
    }

    /** PRO LAYERS / CHUNKS: the chunk under the pointer becomes the selection, to stamp elsewhere (SAVE AS STAMP) or copy. */
    private void selectChunk() {
        if (canvas.mouseX == Integer.MIN_VALUE) {
            showStatus("POINT AT THE STAGE FIRST");
            return;
        }
        int[] r = unleashed.editor.EditorViews.chunkAt(editor.doc(), canvas.mouseX, canvas.mouseY);
        editor.select(r[0], r[1], r[2], r[3]);
        setTool(EditorCanvas.Tool.SELECT);
        canvas.repaint();
        showStatus("CHUNK " + (r[2] - r[0] + 1) + " x " + (r[3] - r[1] + 1) + " TILES SELECTED: CTRL+SHIFT+T SAVES IT AS A STAMP, CTRL+C COPIES IT");
    }

    /** PLACE FEEL's blip (our own synthesized sound), played without waiting. */
    /** STYLE's chime (ours, synthesized), at the launcher's effects volume. */
    private void chime() {
        byte[] b = unleashed.editor.StyleSweep.chimeBytes(effectsVolume.getAsInt());
        if (b != null) play(b);
    }

    /** One of our own synthesized sounds (16-bit mono little-endian at PlaceFeel.RATE), played once without waiting. */
    private static void play(byte[] b) {
        new Thread(() -> {
            try {
                javax.sound.sampled.AudioFormat f = new javax.sound.sampled.AudioFormat(unleashed.editor.PlaceFeel.RATE, 16, 1, true, false);
                javax.sound.sampled.Clip c = javax.sound.sampled.AudioSystem.getClip();
                c.open(f, b, 0, b.length);
                c.addLineListener(ev -> { if (ev.getType() == javax.sound.sampled.LineEvent.Type.STOP) c.close(); });
                c.start();
            } catch (Exception | LinkageError e) {
                // no sound device (a server, Xvfb): silent
            }
        }, "editor-sound").start();
    }

    private void blip() {
        if (!unleashed.editor.PlaceFeel.sound) return;
        new Thread(() -> {
            try {
                byte[] b = unleashed.editor.PlaceFeel.blipBytes();
                javax.sound.sampled.AudioFormat f = new javax.sound.sampled.AudioFormat(unleashed.editor.PlaceFeel.RATE, 16, 1, true, false);
                javax.sound.sampled.Clip c = javax.sound.sampled.AudioSystem.getClip();
                c.open(f, b, 0, b.length);
                c.addLineListener(ev -> { if (ev.getType() == javax.sound.sampled.LineEvent.Type.STOP) c.close(); });
                c.start();
            } catch (Exception | LinkageError e) {
                // no sound device (a server, Xvfb): silent
            }
        }, "blip").start();
    }

    /** MARKERS: the start with its facing, the checkpoints numbered, the goal; pick one to go there. */
    private void markersDialog() {
        List<String[]> ms = unleashed.editor.EditorViews.markers(editor.doc());
        String[] names = new String[ms.size()];
        for (int i = 0; i < names.length; i++) names[i] = ms.get(i)[0] + "   AT " + ms.get(i)[1] + "," + ms.get(i)[2];
        if (names.length == 0) {
            showStatus("NO START, CHECKPOINTS OR GOAL YET");
            return;
        }
        Object c = JOptionPane.showInputDialog(frame, "Markers", "MARKERS", JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(c)) canvas.centreOn(Integer.parseInt(ms.get(i)[1]), Integer.parseInt(ms.get(i)[2]));
        }
    }

    /** CHUNKS AND CAMERA AREAS: the stage's chunks (distinct tiles each) and its camera areas, with the stage size. */
    private void chunksDialog() {
        StageDoc d = editor.doc();
        List<int[]> ch = unleashed.editor.EditorViews.chunks(d);
        int most = 0;
        for (int[] c : ch) most = Math.max(most, c[2]);
        StringBuilder b = new StringBuilder();
        b.append("STAGE ").append(d.widthTiles() * d.tile).append(" x ").append(d.heightTiles() * d.tile).append(" PX (")
                .append(d.widthTiles()).append(" x ").append(d.heightTiles()).append(" TILES OF ").append(d.tile).append(" PX)\n");
        int n = unleashed.editor.EditorViews.chunkTiles(d);
        b.append(ch.size()).append(" CHUNKS OF ").append(n).append(" x ").append(n).append(" TILES; THE BUSIEST HAS ").append(most).append(" DIFFERENT TILES\n\nCAMERA AREAS:\n");
        for (Object[] cb : unleashed.editor.EditorViews.cameraBoxes(d)) {
            int[] r = (int[]) cb[2];
            b.append("  ").append(r[0]).append(",").append(r[1]).append(" TO ").append(r[2]).append(",").append(r[3]).append("\n");
        }
        JOptionPane.showMessageDialog(frame, b.toString(), "CHUNKS AND CAMERA AREAS", JOptionPane.PLAIN_MESSAGE);
    }

    /** J: tidies the picked parts, or every part in view (one undo step). */
    private void tidy() {
        int[] box = {(int) canvas.viewX, (int) canvas.viewY, (int) (canvas.viewX + canvas.getWidth() / canvas.zoom()), (int) (canvas.viewY + canvas.getHeight() / canvas.zoom())};
        List<DocObject> parts = unleashed.editor.Tidy.targets(editor, box);
        unleashed.editor.Tidy.Result r = unleashed.editor.Tidy.tidy(editor, parts, canvas.builtNow());
        showStatus(r.toString());
        changed();
    }

    private void toggleGates() {
        showGates = !showGates;
        canvas.gates = showGates ? unleashed.editor.Gates.marks(editor.doc(), canvas.builtNow()) : null;
        canvas.repaint();
        showStatus(showGates ? "GATES: A>B / B<A ON EVERY LAYER SWITCH (LOOP GATES DARKER); CLICK ONE AND PRESS X TO SWAP IT" : "GATES OFF");
    }

    private void toggleAngles(int layer) {
        if (showAngles && angleLayer == layer) {
            showAngles = false;
            canvas.angles = null;
        } else {
            showAngles = true;
            angleLayer = layer;
            canvas.angleLayer = layer;
            canvas.angles = canvas.builtNow();
        }
        canvas.repaint();
        showStatus(showAngles ? "GROUND ANGLES ON COLLISION " + (layer == 0 ? "A" : "B") : "ANGLES OFF");
    }

    private void playWithSpeed(unleashed.editor.EditorViews.Speed sp) {
        if (canvas.mouseX == Integer.MIN_VALUE) {
            showStatus("POINT AT THE STAGE FIRST");
            return;
        }
        try {
            styleForPlay();
            TestPlay.Run run = unleashed.editor.EditorViews.runWithSpeed(editor.doc(), canvas.mouseX, canvas.mouseY, sp, false, false);
            cards.show(centre, "play");
            play.start(run, "FROM " + canvas.mouseX + "," + canvas.mouseY + ", " + sp.title + playStyleNote);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e), "Couldn't start the test", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ------------------------------------------------------------------ style (CLASSIC / MOBILE)

    private static unleashed.advance.stage.GameVariant otherBuild(unleashed.advance.stage.GameVariant v) {
        return v == unleashed.advance.stage.GameVariant.CLASSIC ? unleashed.advance.stage.GameVariant.MOBILE : unleashed.advance.stage.GameVariant.CLASSIC;
    }

    /** The style the stage is drawn in now. */
    private unleashed.advance.stage.GameVariant shownStyle() {
        unleashed.advance.stage.GameVariant s = unleashed.editor.StyleSwitch.style();
        return s == null ? editor.doc().variant : s;
    }

    private String styleLabel() {
        if (styleLoading) return "STYLE: LOADING...";
        return "STYLE: " + (shownStyle() == unleashed.advance.stage.GameVariant.MOBILE ? "MOBILE" : "CLASSIC");
    }

    /** STYLE: flips the art between the stage's own build and the other one (asks for the other jar first). */
    private void toggleStyle() {
        unleashed.advance.stage.GameVariant own = editor.doc().variant, to = otherBuild(shownStyle());
        if (styleLoading) {
            // STYLE again while the other style is still loading: it stays as it is (as two quick switches)
            styleLoading = false;
            styleButton.setText(styleLabel());
            showStatus(styleLabel() + " (AS IT WAS)");
            return;
        }
        if (to != own && !GameData.available(to)) {
            JFileChooser fc = new JFileChooser();
            pixelText(fc);
            fc.setDialogTitle(to == unleashed.advance.stage.GameVariant.MOBILE ? "Your 240x320 Sonic Unleashed jar" : "Your 176x220 Sonic Unleashed jar");
            if (fc.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
                showStatus(to == unleashed.advance.stage.GameVariant.MOBILE ? "NO 240x320 JAR: THE STYLE STAYS" : "NO CLASSIC JAR: THE STYLE STAYS");
                return;
            }
            try {
                GameData.installAlternatePath(fc.getSelectedFile());
            } catch (Exception e) {
                showStatus("THAT FILE CAN'T BE READ");
                return;
            }
            if (!GameData.available(to)) {
                GameData.installAlternate(null);
                showStatus(to == unleashed.advance.stage.GameVariant.MOBILE ? "THAT ISN'T THE 240x320 GAME" : "THAT ISN'T THE 176x220 GAME");
                return;
            }
            otherJarPath = fc.getSelectedFile().getPath();
        }
        if (to != own && !styleWarm.ready(editor.doc())) {
            // the other jar isn't read yet: the editor goes on, the button says LOADING..., the switch comes when ready
            styleLoading = true;
            styleButton.setText(styleLabel());
            showStatus("STYLE: LOADING THE " + (to == unleashed.advance.stage.GameVariant.MOBILE ? "240x320" : "176x220") + " ART (KEEP EDITING)");
            StageDoc doc = editor.doc();
            styleWarm.whenReady(doc, () -> {
                if (!styleLoading || editor.doc() != doc) return; // pressed again, or another stage opened
                styleLoading = false;
                switchStyle(own, to);
            });
            return;
        }
        switchStyle(own, to);
    }

    /** True while a STYLE press waits for the other style to be ready (the button says LOADING...). */
    private boolean styleLoading;
    /** Gets the other style ready in the background (StyleSwitch.prepare), from when the window is shown. */
    final unleashed.editor.StyleWarm styleWarm = new unleashed.editor.StyleWarm(SwingUtilities::invokeLater);

    /** Switches the style now: the old picture kept, the style set, the new pictures made, then the sweep runs. */
    private void switchStyle(unleashed.advance.stage.GameVariant own, unleashed.advance.stage.GameVariant to) {
        // the change-over: the old picture is kept, the style set, the new pictures made, then the sweep runs
        canvas.endSweep();
        canvas.keepOldPicture();
        int n = canvas.sweep.begin(to == own ? null : to);
        restyled();
        SwingUtilities.invokeLater(() -> {
            if (canvas.prepareSweep(n)) chime();
        });
        showStatus("STYLE: " + (to == unleashed.advance.stage.GameVariant.MOBILE ? "MOBILE (240x320 ART)" : "CLASSIC (176x220 ART)")
                + (to == own ? "" : ": GREY = NO COUNTERPART IN THIS STYLE"));
    }

    /** Draws everything again after a style change. */
    private void restyled() {
        styleButton.setText(styleLabel());
        canvas.renderer.clear();
        tileGrid.restyle();
        bgGrid.restyle();
        objectList.repaint();
        canvas.repaint();
    }

    private void playFrom(int x, int y) {
        if (editor.doc().starts().isEmpty() && x < 0) {
            showStatus("NO PLAYER START: PRESS P OVER THE STAGE TO PLAY FROM THE POINTER");
            return;
        }
        lastPlay = new int[] {x, y};
        justBack = false;
        if (!unleashed.editor.EditorFeatures.ADVANCE || gamePlayer != null) {
            playInGame(x, y);
            return;
        }
        try {
            styleForPlay();
            TestPlay.Run run = new TestPlay.Run(editor.doc(), x, y, false);
            cards.show(centre, "play");
            play.start(run, (x < 0 ? "FROM THE START" : "FROM " + x + "," + y) + playStyleNote);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e), "Couldn't start the test", JOptionPane.ERROR_MESSAGE);
        }
    }

    private String playStyleNote = "";

    /**
     * Test-play in the Java port: the stage (its start moved to (x, y) when x >= 0) is written to a test
     * file in the editor's folder and the game starts it as its level, in its own window (Classic gameplay:
     * the Advance runner doesn't read the player's stage; its saves are kept in memory only). The editor stays open.
     */
    private void playInGame(int x, int y) {
        int level = unleashed.editor.JavaStages.levelOf(editor.doc());
        if (level < 0) { showStatus("THIS STAGE'S TILESET HAS NO STAGE IN THE GAME TO PLAY IT AS"); return; }
        if (gamePlayer == null) { showStatus("TEST-PLAY RUNS FROM THE GAME'S LAUNCHER: MAIN MENU > EDITOR > OPEN EDITOR"); return; }
        Validator.Report quick = Validator.quick(editor.doc());
        for (Validator.Issue i : quick.issues) {
            if (i.error && !(x >= 0 && i.text.startsWith("No PLAYER START"))) {
                showStatus("CAN'T PLAY YET: " + i.text.toUpperCase(Locale.ROOT));
                return;
            }
        }
        try {
            unleashed.advance.stage.LevelData d = unleashed.editor.JavaStages.level(editor.doc(), x < 0 ? null : new int[] {x, y});
            if (editor.doc().name != null) d.name = editor.doc().name;
            File dir = new File(home, "test");
            dir.mkdirs();
            File f = new File(dir, "test" + LEVEL_EXT);
            java.nio.file.Files.write(f.toPath(), unleashed.editor.JavaStages.source().save(d));
            playStarted = System.currentTimeMillis();
            Process game = gamePlayer.play(f, level);
            // when the game ends: back at once if the editor has the focus, else at its next focus gain
            playWatch.started(game, () -> javax.swing.SwingUtilities.invokeLater(() -> { if (frame.isFocused()) backFromPlay(); }));
            showStatus("PLAYING IN THE GAME " + (x < 0 ? "FROM THE START" : "FROM " + x + "," + y)
                    + (unleashed.editor.JavaStages.isMobile(level) ? " (MOBILE JAVA ART)" : "") + ": CLOSE ITS WINDOW TO COME BACK (ENTER THEN PLAYS AGAIN)");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't start the test", JOptionPane.ERROR_MESSAGE);
        }
    }
    private Boolean hdBefore;

    /**
     * Test-play in the chosen style: a 176x220 stage in MOBILE plays with the port's art switch (the
     * 240x320 sprites, HUD and background). A 240x320 stage in CLASSIC plays with its own art: the 176x220
     * game has no art for its levels' tiles, so the runner can't swap them (written down in EDITOR-V125-PLAN.md).
     */
    private void styleForPlay() {
        playStyleNote = "";
        hdBefore = null;
        unleashed.advance.stage.GameVariant own = editor.doc().variant;
        if (shownStyle() == own) return;
        if (own == unleashed.advance.stage.GameVariant.CLASSIC) {
            try {
                if (unleashed.hdart.HdArt.packs() == null && otherJarPath != null) {
                    unleashed.hdart.HdArt.install(new unleashed.hdart.HdPacks(unleashed.hdart.HdPacks.fileSource(new File(otherJarPath))));
                }
                hdBefore = unleashed.hdart.HdArt.mobileChosen();
                unleashed.hdart.HdArt.setMobile(true);
                playStyleNote = " (MOBILE ART)";
            } catch (Exception e) {
                playStyleNote = " (ITS OWN ART: THE 240x320 JAR CAN'T BE READ)";
            }
        } else {
            playStyleNote = " (240x320 ART: THE CLASSIC GAME HAS NO TILES FOR THESE LEVELS)";
        }
    }

    private void playEnded() {
        if (hdBefore != null) {
            unleashed.hdart.HdArt.setMobile(hdBefore);
            hdBefore = null;
        }
        TestPlay.Run r = play.run;
        if (r != null) {
            canvas.trail = new ArrayList<>(r.trail);
            canvas.deaths = new ArrayList<>(r.deathsAt);
        }
        cards.show(centre, "edit");
        canvas.requestFocusInWindow();
        showStatus(r == null ? "BACK IN THE EDITOR" : "BACK IN THE EDITOR" + (r.cleared ? ": CLEARED!" : "") + " (THE CYAN LINE IS WHERE SONIC WENT" + (r.deaths > 0 ? ", X WHERE HE DIED" : "") + ")");
        canvas.repaint();
    }

    // ------------------------------------------------------------------ keys

    private boolean dispatchKey(KeyEvent e) {
        if (!frame.isActive() && !frame.isVisible()) return false;
        if (play.running()) return false; // the play panel has the keys
        Component f = e.getComponent();
        // keys in a dialog (a file chooser, a question) are the dialog's
        if (f != null && SwingUtilities.getWindowAncestor(f) != frame && f != frame) return false;
        if (tourShown != null && tourShown.showing()) return tourShown.key(e);
        if (f instanceof JTextComponent || f instanceof JTable && ((JTable) f).isEditing() || f instanceof JSpinner
                || SwingUtilities.getAncestorOfClass(JSpinner.class, f) != null) {
            return false;
        }
        if (e.getKeyCode() == KeyEvent.VK_SPACE && e.getID() != KeyEvent.KEY_TYPED) {
            canvas.setSpace(e.getID() == KeyEvent.KEY_PRESSED);
            return true;
        }
        if (e.getID() != KeyEvent.KEY_PRESSED) return false;
        int k = e.getKeyCode();
        // arrows with parts picked: nudge them (1 px, Shift 8, Ctrl a tile); with nothing picked they pan
        if ((k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_UP || k == KeyEvent.VK_DOWN) && !e.isAltDown() && !e.isMetaDown()) {
            if (canvas.nudge(e)) return true;
            if (e.isControlDown()) return false;
        }
        if (e.isControlDown() || e.isMetaDown() || e.isAltDown()) return false; // the menus' accelerators
        boolean back = justBack;
        justBack = false;
        if (k == KeyEvent.VK_R && back && !e.isShiftDown()) { playAgain(); return true; }
        switch (k) {
            case KeyEvent.VK_ENTER: playAgain(); return true;
            case KeyEvent.VK_P: if (e.isShiftDown()) playFromCheckpoint(); else playFromPointer(); return true;
            case KeyEvent.VK_N: go(Navigator.Kind.CHECKPOINT, true); return true;
            case KeyEvent.VK_Z: canvas.fitAll(); minimap.repaint(); return true;
            case KeyEvent.VK_H: flipSelection(); return true;
            case KeyEvent.VK_J: tidy(); return true; // TIDY (shake)
            case KeyEvent.VK_X: if (editor.selectedObject != null && editor.selectedObject.kind == DocObject.SWITCH) { unleashed.editor.Gates.swap(editor, editor.selectedObject); changed(); showStatus("GATE: " + unleashed.editor.Gates.label(editor.selectedObject)); } return true;
            case KeyEvent.VK_F2: toggleView(); return true;
            case KeyEvent.VK_F3: if (unleashed.editor.EditorFeatures.ADVANCE) toggleGates(); return true;
            case KeyEvent.VK_F4: toggleAngles(0); return true;
            case KeyEvent.VK_F5: toggleAngles(1); return true;
            case KeyEvent.VK_HOME: go(Navigator.Kind.START, false); return true;
            case KeyEvent.VK_END: go(Navigator.Kind.GOAL, false); return true;
            case KeyEvent.VK_F8: go(Navigator.Kind.PROBLEM, true); return true;
            case KeyEvent.VK_F1: shortcutsDialog(); return true;
            case KeyEvent.VK_DELETE: deleteSelected(); return true;
            default: break;
        }
        for (EditorCanvas.Tool t : EditorCanvas.Tool.values()) {
            if (k == KeyEvent.getExtendedKeyCodeForChar(Character.toLowerCase(t.key)) && !e.isShiftDown()) {
                setTool(t);
                return true;
            }
        }
        switch (k) {
            case KeyEvent.VK_F:
                if (editor.selectedObject != null) { editor.toggleFlip(editor.selectedObject); changed(); }
                else { editor.brushFlip ^= 1; showStatus("BRUSH FLIP " + (editor.brushFlip & 1)); }
                return true;
            case KeyEvent.VK_BACK_SPACE: deleteSelected(); return true;
            case KeyEvent.VK_ESCAPE:
                canvas.shaped = null;
                editor.clearSelection();
                editor.selectedObject = null;
                editor.picked.clear();
                canvas.pickedVertex = null;
                changed();
                return true;
            default:
                return canvas.key(e);
        }
    }

    private void shortcutsDialog() {
        StringBuilder b = new StringBuilder("<html><table>");
        for (String[] s : SHORTCUTS) b.append("<tr><td><b><font color='#FDF24C'>").append(esc(s[0])).append("</font></b></td><td>").append(esc(s[1])).append("</td></tr>");
        b.append("</table></html>");
        JLabel l = new JLabel(b.toString());
        l.setFont(font);
        JOptionPane.showMessageDialog(frame, l, "Keys and mouse", JOptionPane.PLAIN_MESSAGE);
    }

    static final String LONGER = "1. FILE > NEW FROM AN ORIGINAL: the stage becomes section 1.\n"
            + "2. In SECTIONS choose it, pick RUNWAY and a width, press + AFTER (or LONGER >). The floor carries on.\n"
            + "3. Fill the runway: STAMPS (a loop, a spring chain, a boost ring run, a checkpoint area), RINGS (R),\n"
            + "   enemies from OBJECTS > ENEMIES, slopes with SLOPE LINE (L) or CURVE (C), a LOOP (K).\n"
            + "4. Move the GOAL to the new end (the old one moves when you place a new one).\n"
            + "5. CHECK (Ctrl+K): click each problem to go there. Then PLAY in the game from the pointer (P) or a checkpoint (Shift+P).\n"
            + "6. SAVE: your stage file (.level) plays in the game; the .stage.json beside it keeps your sections for the editor.";

    private void longerHelp() {
        JTextArea t = new JTextArea(LONGER);
        t.setFont(font);
        t.setEditable(false);
        JOptionPane.showMessageDialog(frame, t, "How to make a stage longer", JOptionPane.PLAIN_MESSAGE);
    }

    // ------------------------------------------------------------------ the screenshot tour

    private void shot(File dir, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JComponent c = (JComponent) frame.getRootPane();
            BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
            c.paint(img.getGraphics());
            try {
                ImageIO.write(img, "png", new File(dir, name + ".png"));
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        });
        System.out.println("  " + new File(dir, name + ".png"));
    }

    private void onUi(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {});
    }

    private Palettes.ObjectEntry entry(String name) {
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals(name)) return e;
        return Palettes.objects().get(0);
    }

    /** A scripted tour of the editor for screenshots (and a smoke test of every part). */
    /** Stills only (no test-play): the overview, a close look with the grid, the collision, the tile palette. */
    void quickTour(File dir) throws Exception {
        String p = "pc-" + (editor.doc().tile == 20 ? "240x320-" : "") + "l" + editor.doc().sourceLevel() + "-";
        Thread.sleep(800);
        onUi(() -> canvas.fitHeight());
        shot(dir, p + "01-overview");
        onUi(() -> {
            canvas.zoomIndex = 5;
            for (Section s : editor.doc().sections) for (DocObject o : s.objects) if (o.isStart()) canvas.centreOn(s.px() + o.x + 120, s.py() + o.y - 40);
            tabs.setSelectedIndex(0);
        });
        shot(dir, p + "02-start-grid-tiles");
        onUi(() -> { canvas.showCollision = true; canvas.repaint(); });
        shot(dir, p + "03-collision");
        onUi(() -> { canvas.showCollision = false; canvas.repaint(); });
    }

    /** This round's stills: the stage summary and limits, the ghost, a part's options, line handles, many parts, history, tips. */
    void polishTour(File dir) throws Exception {
        String p = "pc-polish-" + frame.getWidth() + "x" + frame.getHeight() + "-";
        Thread.sleep(800);
        // BUILD view, nothing selected: the stage, its limits, the tool's help; tile chips and the legend
        onUi(() -> { setView(unleashed.editor.EditorViews.View.BUILD); canvas.fitHeight(); tabs.setSelectedIndex(TAB_TILES); editor.selectedObject = null; refreshInspector(); });
        shot(dir, p + "01-build-nothing-selected-limits");
        // a filter chip, and the ghost of a spring under the pointer
        final int[] at = new int[2];
        onUi(() -> {
            tileChips.get(Palettes.TileGroup.SLOPES.ordinal()).doClick();
            canvas.zoomIndex = 5;
            for (Section s : editor.doc().sections) for (DocObject o : s.objects) if (o.isStart()) { at[0] = s.px() + o.x + 96; at[1] = s.py() + o.y; }
            canvas.centreOn(at[0], at[1] - 40);
            Palettes.ObjectEntry spring = null;
            for (Palettes.ObjectEntry e : Palettes.objects()) if (spring == null && e.category == Palettes.Category.LAUNCHERS) spring = e;
            canvas.objectBrush = spring;
            setTool(EditorCanvas.Tool.OBJECT);
            canvas.mouseX = at[0];
            canvas.mouseY = at[1];
            canvas.repaint();
        });
        shot(dir, p + "02-ghost-before-placing-slope-chip");
        // a placed part's options
        onUi(() -> {
            DocObject o = editor.place(canvas.objectBrush, at[0], at[1]);
            changed();
            canvas.mouseX = Integer.MIN_VALUE;
            int[] q = editor.stagePos(o);
            java.awt.event.MouseEvent me = new java.awt.event.MouseEvent(canvas, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0,
                    canvas.toScreenX(q[0]), canvas.toScreenY(q[1] - 8), 1, true, java.awt.event.MouseEvent.BUTTON3);
            partMenu(o, me);
        });
        shot(dir, p + "03-part-options");
        onUi(() -> javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath());
        // PRO: a curve with its handles
        onUi(() -> {
            setView(unleashed.editor.EditorViews.View.PRO);
            int[] f = canvas.floorBelow(at[0] + 160, at[1] - 60);
            int fy = f == null ? at[1] : f[1];
            unleashed.editor.DocPath added = editor.addPath(unleashed.editor.PathTools.curve(at[0] + 100, fy, at[0] + 260, fy - 64, 24));
            canvas.shaped = EditorCanvas.Shaped.line(editor, added, true, at[0] + 100, fy, at[0] + 260, fy - 64, 24);
            setTool(EditorCanvas.Tool.CURVE);
            canvas.zoomIndex = 4;
            canvas.centreOn(at[0] + 180, fy - 40);
            changed();
        });
        shot(dir, p + "04-curve-handles");
        // many rings of one kind picked: the table edits them all
        onUi(() -> {
            editor.picked.clear();
            DocObject first = null;
            for (Section s : editor.doc().sections) for (DocObject o : s.objects) {
                if (Palettes.category(o) == Palettes.Category.RINGS && "RING".equals(Palettes.name(o)) && editor.picked.size() < 6) {
                    editor.picked.add(o);
                    if (first == null) first = o;
                }
            }
            if (first != null) {
                editor.selectedObject = first;
                int[] q = editor.stagePos(first);
                canvas.zoomIndex = 4;
                canvas.centreOn(q[0], q[1] - 20);
                refreshInspector();
                if (paramTable.getRowCount() > 1) params.setValueAt("--8", 1, 1);
            }
            setTool(EditorCanvas.Tool.SELECT);
            changed();
        });
        shot(dir, p + "05-many-rings-minus-8");
        // the history list, gone back two steps
        onUi(() -> {
            editor.picked.clear();
            editor.selectedObject = null;
            tabs.setSelectedIndex(TAB_HISTORY);
            historyList.refresh();
            jumpTo(Math.max(-1, editor.history.current() - 2));
        });
        shot(dir, p + "06-history-back-two");
        // CHECK: problems, then tips; the flow strip under the map
        Validator.Report rep = Validator.deep(editor.doc());
        unleashed.editor.Flow fl = unleashed.editor.Flow.of(editor.doc());
        onUi(() -> { showReport(rep); tabs.setSelectedIndex(TAB_PROBLEMS); minimap.flow = checkFlow = fl; canvas.fitAll(); });
        shot(dir, p + "07-check-tips-flow");
        // the first-run tour's first card (when the cards exist)
        onUi(() -> { tabs.setSelectedIndex(TAB_TILES); startTour(); });
        if (tourShown != null) {
            shot(dir, p + "08-tour-card-1");
            onUi(() -> tourShown.key(new java.awt.event.KeyEvent(canvas, java.awt.event.KeyEvent.KEY_PRESSED, 0, 0, java.awt.event.KeyEvent.VK_RIGHT, ' ')));
            shot(dir, p + "09-tour-card-2");
            onUi(() -> tourShown.end());
        } else {
            System.out.println("  (no tour cards in this build: no tour shots)");
        }
        System.out.println(report(rep));
    }

    void tour(File dir) throws Exception {
        Thread.sleep(800);
        onUi(() -> canvas.fitHeight());
        shot(dir, "pc-01-overview");
        // the enemies group with what they do drawn
        onUi(() -> {
            tabs.setSelectedIndex(TAB_OBJECTS);
            objectGroup.setSelectedIndex(Palettes.Category.ENEMIES.ordinal() + 1);
            canvas.builtNow();
            canvas.zoomIndex = 5;
            for (Section s : editor.doc().sections) for (DocObject o : s.objects) if (o.type() == Kind.ENEMY && editor.selectedObject == null) {
                editor.selectedObject = o;
                canvas.centreOn(s.px() + o.x, s.py() + o.y - 30);
            }
            refreshInspector();
            setTool(EditorCanvas.Tool.OBJECT);
        });
        shot(dir, "pc-02-enemies-and-what-they-do");
        // springs: their arcs, and a search
        onUi(() -> {
            objectGroup.setSelectedIndex(0);
            objectSearch.setText("spring up");
            editor.selectedObject = null;
            for (Section s : editor.doc().sections) for (DocObject o : s.objects) if (o.type() == Kind.SPRING && editor.selectedObject == null && o.param(1, 0) == 18) {
                editor.selectedObject = o;
                canvas.zoomIndex = 4;
                canvas.centreOn(s.px() + o.x, s.py() + o.y - 120);
            }
            refreshInspector();
        });
        shot(dir, "pc-03-spring-arcs-search");
        onUi(() -> objectSearch.setText(""));
        // the layer view on a loop's switches
        onUi(() -> {
            canvas.showLayers = true;
            canvas.zoomIndex = 4;
            unleashed.advance.stage.Stage b = canvas.builtNow();
            for (unleashed.advance.stage.StageObject so : b.objects()) {
                if (so.kind == Kind.LAYER_SWITCH && so.param(4, 0) == 1) { canvas.centreOn(so.x, so.y - 40); break; }
            }
        });
        shot(dir, "pc-04-layers-loop-switches");
        // a long runway after the stage
        final Section[] run = new Section[1];
        onUi(() -> {
            canvas.showLayers = false;
            editor.selectedObject = null;
            sectionList.clearSelection();
            sectionList.setSelectedIndex(editor.doc().sections.size() - 1);
            addMode.setSelectedIndex(0);
            addWidth.setValue(120);
            addSection(true);
            run[0] = editor.doc().sections.get(editor.doc().sections.size() - 1);
        });
        // stamps: a loop and a spring chain on the runway; rings in an arc; a slope line; an enemy
        onUi(() -> {
            Section r = run[0];
            int floor = Sections.floorY(editor.doc(), r, false);
            Stamp loop = null, chain = null;
            for (Stamp s : Stamps.builtIns(editor.doc().tileset)) {
                if (loop == null && s.name.startsWith("LOOP") && s.paths().get(0).ys[0] == s.paths().get(0).ys[s.paths().get(0).points() - 1]) loop = s;
                if (s.name.equals("SPRING CHAIN") || s.name.equals("BOOST RING RUN")) chain = s;
            }
            if (loop != null) editor.pasteStamp(loop, r.ox + 12, r.oy + Math.floorDiv(floor - 1 - loop.paths().get(0).ys[0], T()));
            if (chain != null) editor.pasteStamp(chain, r.ox + 60, r.oy + floor / T() - chain.rows());
            editor.clearSelection();
            canvas.ringShape = RingTool.Shape.ARC;
            editor.placeAll(entry("RING"), RingTool.arc(r.px() + 40 * T(), r.py() + floor - 24, r.px() + 52 * T(), r.py() + floor - 24, -64, 24));
            editor.addPath(unleashed.editor.PathTools.slope(r.px() + 90 * T(), r.py() + floor - 1, r.px() + 100 * T(), r.py() + floor - 81));
            editor.place(entry("EGG FIGHTER"), r.px() + 30 * T(), r.py() + floor);
            canvas.builtNow();
            canvas.zoomIndex = 3;
            canvas.showCollision = true;
            canvas.centreOn(r.px() + 40 * T(), r.py() + floor - 80);
            tabs.setSelectedIndex(TAB_STAMPS);
            stampList.setSelectedIndex(0);
            setTool(EditorCanvas.Tool.RINGS);
            changed();
        });
        shot(dir, "pc-05-runway-stamps-rings-line");
        // edit points on the slope line
        onUi(() -> {
            Section r = run[0];
            unleashed.editor.DocPath p = r.paths.get(r.paths.size() - 1);
            editor.insertVertex(r, p, 0, r.px() + (p.xs[0] + p.xs[1]) / 2, r.py() + (p.ys[0] + p.ys[1]) / 2 - 30);
            canvas.pickedVertex = editor.pathAt(r.px() + (p.xs[0] + p.xs[2]) / 2, r.py() + (p.ys[0] + p.ys[2]) / 2 - 30, 4);
            setTool(EditorCanvas.Tool.POINTS);
            canvas.zoomIndex = 5;
            canvas.centreOn(r.px() + p.xs[1], r.py() + p.ys[1]);
            changed();
        });
        shot(dir, "pc-06-edit-points");
        // several objects picked: align
        onUi(() -> {
            canvas.showCollision = false;
            Section r = run[0];
            editor.picked.clear();
            for (DocObject o : r.objects) if (o.kind == 6 && editor.picked.size() < 5) editor.picked.add(o);
            editor.selectedObject = editor.picked.get(0);
            setTool(EditorCanvas.Tool.SELECT);
            canvas.zoomIndex = 5;
            int[] p = editor.stagePos(editor.picked.get(2));
            canvas.centreOn(p[0], p[1] - 30);
            refreshInspector();
        });
        shot(dir, "pc-07-many-objects-align");
        onUi(() -> { editor.align(editor.selectedObjects(), Editor.Align.TOP); editor.picked.clear(); editor.selectedObject = null; changed(); });
        // a selection mirrored
        onUi(() -> {
            Section r = run[0];
            editor.select(r.ox + 8, r.oy + 2, r.ox + 40, r.oy + r.rows - 1);
            editor.flipSelection();
            canvas.zoomIndex = 2;
            canvas.centreOn(r.px() + 24 * T(), r.py() + r.heightPx() / 2);
            refreshInspector();
        });
        shot(dir, "pc-08-mirrored-selection");
        // check: the problem list
        onUi(() -> { editor.clearSelection(); editor.picked.clear(); changed(); });
        Validator.Report rep = Validator.deep(editor.doc());
        onUi(() -> {
            showReport(rep);
            if (!problemModel.isEmpty()) problemList.setSelectedIndex(0);
            refreshGoto();
        });
        shot(dir, "pc-09-problems");
        System.out.println(report(rep));
        onUi(() -> { tabs.setSelectedIndex(TAB_GOTO); canvas.fitAll(); });
        shot(dir, "pc-10-goto-fit-minimap");
        // test-play on the runway, holding right; then the trail
        final int[] at = new int[2];
        onUi(() -> {
            Section r = run[0];
            at[0] = r.px() + 40;
            at[1] = r.py() + Sections.floorY(editor.doc(), r, false) - 40;
            try {
                TestPlay.Run tr = new TestPlay.Run(editor.doc(), at[0], at[1], false);
                cards.show(centre, "play");
                play.start(tr, "FROM " + at[0] + "," + at[1]);
                tr.session.keyEvent(54, true);
                play.step(150);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        shot(dir, "pc-11-test-play-numbers");
        onUi(() -> {
            play.step(150);
            play.stop();
            canvas.zoomIndex = 3;
            canvas.centreOn(at[0] + 300, at[1]);
        });
        shot(dir, "pc-12-trail-after-play");
        onUi(this::autosave);
        File saved = new File(dir, "tour.stage.json");
        onUi(() -> saveTo(saved));
        System.out.println("  saved " + saved + " (" + saved.length() + " bytes), versions " + versions.list(versionKey()).size());
        onUi(() -> {
            JLabel l = new JLabel();
            StringBuilder b = new StringBuilder();
            for (String[] s : SHORTCUTS) b.append(s[0]).append(" : ").append(s[1]).append('\n');
            System.out.println(b.length() > 0 ? SHORTCUTS.length + " shortcuts listed" : "");
            l.setText("");
        });
    }
}
