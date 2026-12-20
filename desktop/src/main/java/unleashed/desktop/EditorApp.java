package unleashed.desktop;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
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
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.text.JTextComponent;
import unleashed.advance.game.AdvanceSession;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject.Kind;
import unleashed.editor.DocFormat;
import unleashed.editor.DocObject;
import unleashed.editor.Editor;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.Sections;
import unleashed.editor.Shapes;
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlay;
import unleashed.editor.Validator;

/**
 * The PC stage editor (docs/EDITOR.md):
 * <pre>
 * desktop editor --jar game.jar [--level n | --open file.stage.json] [--shots /tmp/editor]
 * </pre>
 * Tiles and sprites are read from the game jar; files hold ids and positions only. {@code --shots}
 * runs a scripted tour and saves screenshots (game art: under /tmp only), then quits.
 */
final class EditorApp {
    private final Editor editor;
    private final JFrame frame = new JFrame("Unleashed stage editor");
    private final EditorCanvas canvas;
    private final EditorPlayPanel play = new EditorPlayPanel();
    private final CardLayout cards = new CardLayout();
    private final JPanel centre = new JPanel(cards);
    private final JLabel status = new JLabel(" ");
    private final DefaultListModel<Section> sectionModel = new DefaultListModel<>();
    private final JList<Section> sectionList = new JList<>(sectionModel);
    private final EditorPalettes.TileGrid tileGrid = new EditorPalettes.TileGrid(1), bgGrid = new EditorPalettes.TileGrid(0);
    private final JList<Integer> shapeList;
    private final JList<Palettes.ObjectEntry> objectList;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JTextArea checkText = new JTextArea();
    private final JPanel inspector = new JPanel(new BorderLayout());
    private final JLabel inspectorTitle = new JLabel(" ");
    private final ParamModel params = new ParamModel();
    private final JTable paramTable = new JTable(params);
    private final JCheckBox flipBox = new JCheckBox("FLIP / FACE LEFT");
    private final JComboBox<String> addMode = new JComboBox<>(new String[] {"RUNWAY", "BLANK", "COPY"});
    private final JSpinner addWidth = new JSpinner(new SpinnerNumberModel(40, 4, 1000, 4));
    private final JToggleButton[] toolButtons = new JToggleButton[EditorCanvas.Tool.values().length];
    private final JComboBox<String> layerBox = new JComboBox<>(new String[] {"STAGE TILES", "BACKGROUND", "COLLISION ONLY"});
    private File file;
    private Font font = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    private int savedVersion;

    static void main(String[] args) throws Exception {
        String jar = null, open = null, shots = null;
        int level = 0;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar": case "--data": jar = args[++i]; break;
                case "--level": level = Integer.parseInt(args[++i]); break;
                case "--open": open = args[++i]; break;
                case "--shots": shots = args[++i]; break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (jar == null) throw new IllegalArgumentException("usage: editor --jar game.jar [--level n | --open file] [--shots /tmp/dir]");
        GameData.installPath(new File(jar));
        StageDoc doc;
        if (open != null) {
            try (InputStream in = new FileInputStream(open)) {
                doc = DocFormat.read(in);
            }
        } else {
            doc = StageDoc.fromOriginal(level);
        }
        final StageDoc d = doc;
        final String o = open, sh = shots;
        EditorApp[] app = new EditorApp[1];
        SwingUtilities.invokeAndWait(() -> {
            app[0] = new EditorApp(d);
            if (o != null) app[0].file = new File(o);
            app[0].show(sh != null);
        });
        if (shots != null) {
            File dir = new File(shots).getCanonicalFile();
            if (!dir.getPath().startsWith("/tmp/")) throw new IllegalArgumentException("screenshots contain game art: --shots must be under /tmp");
            dir.mkdirs();
            app[0].tour(dir);
            System.exit(0);
        }
    }

    EditorApp(StageDoc doc) {
        editor = new Editor(doc);
        canvas = new EditorCanvas(editor);
        loadFont();
        styleUi();
        shapeList = new JList<>(shapeValues());
        objectList = new JList<>(Palettes.objects().toArray(new Palettes.ObjectEntry[0]));
        build();
        refreshAll();
    }

    private static Integer[] shapeValues() {
        Integer[] v = new Integer[Shapes.LIST.length];
        for (int i = 0; i < v.length; i++) v[i] = Shapes.LIST[i];
        return v;
    }

    private void loadFont() {
        try (InputStream in = EditorApp.class.getResourceAsStream("/fonts/Silkscreen-Regular.ttf")) {
            if (in != null) font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(11f);
        } catch (Exception e) {
            // the default font then
        }
    }

    private void styleUi() {
        Color navy = EditorPalettes.NAVY, azure = EditorPalettes.AZURE;
        for (String k : new String[] {"Panel.background", "TabbedPane.background", "List.background", "Viewport.background",
                "ScrollPane.background", "CheckBox.background", "SplitPane.background", "OptionPane.background", "ToolBar.background"}) {
            UIManager.put(k, navy);
        }
        for (String k : new String[] {"Label.foreground", "List.foreground", "CheckBox.foreground", "TabbedPane.foreground",
                "OptionPane.messageForeground", "TitledBorder.titleColor"}) {
            UIManager.put(k, Color.WHITE);
        }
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
    }

    private JButton button(String label, Runnable r) {
        JButton b = new JButton(label);
        b.setFont(font);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(3, 6, 3, 6));
        b.addActionListener(e -> r.run());
        return b;
    }

    private JToggleButton toggle(String label, boolean on, java.util.function.Consumer<Boolean> r) {
        JToggleButton b = new JToggleButton(label, on);
        b.setFont(font);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(3, 6, 3, 6));
        b.addActionListener(e -> r.accept(b.isSelected()));
        // selected: the game's yellow with navy letters
        b.setForeground(on ? EditorPalettes.NAVY : Color.WHITE);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? EditorPalettes.NAVY : Color.WHITE));
        return b;
    }

    private JLabel heading(String s) {
        JLabel l = new JLabel(s);
        l.setFont(font.deriveFont(Font.BOLD, 13f));
        l.setForeground(new Color(0xFDF24C));
        l.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        return l;
    }

    private void build() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        bar.setBackground(EditorPalettes.NAVY);
        bar.add(button("OPEN", this::openFile));
        bar.add(button("ORIGINAL...", this::openOriginal));
        bar.add(button("SAVE", () -> save(false)));
        bar.add(button("SAVE AS", () -> save(true)));
        bar.add(button("UNDO", this::undo));
        bar.add(button("REDO", this::redo));
        bar.add(new JLabel("  "));
        ButtonGroup tg = new ButtonGroup();
        String[] tn = {"BRUSH (B)", "ERASE (E)", "FILL (G)", "SELECT (S)", "OBJECT (O)"};
        for (EditorCanvas.Tool t : EditorCanvas.Tool.values()) {
            JToggleButton b = toggle(tn[t.ordinal()], t == canvas.tool, on -> setTool(t));
            tg.add(b);
            toolButtons[t.ordinal()] = b;
            bar.add(b);
        }
        layerBox.setFont(font);
        layerBox.setFocusable(false);
        layerBox.addActionListener(e -> setLayer(layerBox.getSelectedIndex()));
        bar.add(layerBox);
        bar.add(new JLabel("  SHOW"));
        bar.add(toggle("BG", true, on -> { canvas.renderer.showBackground = on; canvas.repaint(); }));
        bar.add(toggle("TILES", true, on -> { canvas.renderer.showStage = on; canvas.repaint(); }));
        bar.add(toggle("OBJECTS", true, on -> { canvas.renderer.showObjects = on; canvas.showRegions = on; canvas.repaint(); }));
        bar.add(toggle("COLLISION", false, on -> { canvas.showCollision = on; canvas.repaint(); }));
        bar.add(toggle("LAYERS", false, on -> { canvas.showLayers = on; canvas.repaint(); }));
        bar.add(toggle("GRID", true, on -> { canvas.showGrid = on; canvas.repaint(); }));
        bar.add(toggle("SNAP 8", true, on -> { editor.snap = on ? 8 : 1; showStatus(on ? "OBJECTS SNAP TO 8 PX (THE SA2 BUILD'S GRID)" : "OBJECTS MOVE BY THE PIXEL"); }));
        bar.add(new JLabel("  "));
        bar.add(button("CHECK", this::check));
        bar.add(button("PLAY (P: FROM MOUSE)", () -> playFrom(-1, -1)));

        // left: sections
        JPanel left = new JPanel(new BorderLayout());
        left.add(heading("SECTIONS"), BorderLayout.NORTH);
        sectionList.setFont(font);
        sectionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sectionList.setCellRenderer((list, s, index, sel, focus) -> {
            JLabel l = new JLabel(String.format(Locale.ROOT, "%d  %s   %dx%d @ %d,%d", index + 1, s.name, s.cols, s.rows, s.ox, s.oy));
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
        sb.add(addWidth);
        sb.add(button("UP", () -> nudge(-1)));
        sb.add(button("DOWN", () -> nudge(1)));
        sb.add(button("RENAME", this::renameSection));
        sb.add(button("REMOVE", this::removeSection));
        left.add(sb, BorderLayout.SOUTH);
        left.setPreferredSize(new Dimension(300, 200));

        // right: palettes and the inspector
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
        objectList.setCellRenderer(new EditorPalettes.ObjectRenderer());
        objectList.setFont(font);
        objectList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || objectList.getSelectedValue() == null) return;
            canvas.objectBrush = objectList.getSelectedValue();
            setTool(EditorCanvas.Tool.OBJECT);
            showStatus("PLACE " + canvas.objectBrush.name + ": CLICK THE STAGE");
        });
        checkText.setFont(font);
        checkText.setEditable(false);
        checkText.setLineWrap(true);
        checkText.setWrapStyleWord(true);
        tabs.setFont(font);
        tabs.addTab("TILES", new JScrollPane(tileGrid));
        tabs.addTab("BG", new JScrollPane(bgGrid));
        tabs.addTab("SHAPES", new JScrollPane(shapeList));
        tabs.addTab("OBJECTS", new JScrollPane(objectList));
        tabs.addTab("CHECK", new JScrollPane(checkText));

        inspector.setBackground(EditorPalettes.NAVY);
        inspector.setOpaque(true);
        inspectorTitle.setOpaque(true);
        inspectorTitle.setBackground(EditorPalettes.NAVY);
        inspectorTitle.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        inspectorTitle.setFont(font.deriveFont(Font.BOLD, 13f));
        inspectorTitle.setForeground(new Color(0xFDF24C));
        inspector.add(inspectorTitle, BorderLayout.NORTH);
        paramTable.setFont(font);
        paramTable.setRowHeight(20);
        inspector.add(new JScrollPane(paramTable), BorderLayout.CENTER);
        JPanel ib = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        flipBox.setFont(font);
        flipBox.setFocusable(false);
        flipBox.addActionListener(e -> { if (editor.selectedObject != null && !refreshing) { editor.toggleFlip(editor.selectedObject); changed(); } });
        ib.add(flipBox);
        ib.add(button("DELETE", () -> { if (editor.selectedObject != null) { editor.delete(editor.selectedObject); changed(); } }));
        ib.add(button("PLAY HERE", () -> {
            DocObject o = editor.selectedObject;
            Section s = o == null ? null : editor.sectionOf(o);
            if (s != null) playFrom(s.px() + o.x, s.py() + o.y);
        }));
        inspector.add(ib, BorderLayout.SOUTH);
        inspector.setPreferredSize(new Dimension(330, 260));
        JSplitPane right = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, inspector);
        right.setResizeWeight(0.62);
        right.setPreferredSize(new Dimension(330, 400));

        centre.add(canvas, "edit");
        centre.add(play, "play");
        play.onExit = () -> { cards.show(centre, "edit"); canvas.requestFocusInWindow(); showStatus("BACK IN THE EDITOR"); };

        JPanel root = new JPanel(new BorderLayout());
        root.add(bar, BorderLayout.NORTH);
        JSplitPane mid = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, centre, right));
        ((JSplitPane) mid.getRightComponent()).setResizeWeight(1);
        mid.setResizeWeight(0);
        root.add(mid, BorderLayout.CENTER);
        status.setFont(font);
        status.setOpaque(true);
        status.setBackground(EditorPalettes.AZURE_DK);
        status.setForeground(Color.WHITE);
        status.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        root.add(status, BorderLayout.SOUTH);
        frame.setContentPane(root);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) { System.exit(0); }
        });

        canvas.onChange = this::changed;
        canvas.onSelect = this::refreshInspector;
        canvas.status = this::showStatus;
        canvas.setFont(font);
        play.setFont(font);
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this::dispatchKey);
    }

    void show(boolean forShots) {
        frame.setSize(1600, 900);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        SwingUtilities.invokeLater(() -> { canvas.fitHeight(); canvas.requestFocusInWindow(); });
    }

    // ------------------------------------------------------------------ actions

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
    }

    private void updateTitle() {
        frame.setTitle("Unleashed stage editor - " + editor.doc().name + (file != null ? " - " + file.getName() : "")
                + (editor.version() != savedVersion ? " *" : ""));
    }

    private void changed() {
        canvas.repaint();
        sectionList.repaint();
        if (sectionModel.size() != editor.doc().sections.size()) refreshAll();
        refreshInspector();
        updateTitle();
    }

    private void refreshInspector() {
        refreshing = true;
        try {
            DocObject o = editor.selectedObject;
            Section s = o == null ? null : editor.sectionOf(o);
            if (s == null) {
                int[] r = editor.selection();
                inspectorTitle.setText(r != null ? String.format(Locale.ROOT, "SELECTION %dx%d TILES (CTRL+C / X / V, DEL)", r[2] - r[0] + 1, r[3] - r[1] + 1)
                        : "NOTHING SELECTED");
                params.set(null, null);
                flipBox.setEnabled(false);
                return;
            }
            inspectorTitle.setText(Palettes.name(o) + "  AT " + (s.px() + o.x) + "," + (s.py() + o.y) + "  (" + s.name + ")");
            params.set(o, s);
            flipBox.setEnabled(true);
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
            return i < o.params.length ? "" + o.params[i] : "";
        }

        @Override
        public void setValueAt(Object v, int r, int c) {
            int n;
            try {
                n = Integer.parseInt(v.toString().trim());
            } catch (NumberFormatException e) {
                showStatus("NOT A NUMBER: " + v);
                return;
            }
            DocObject obj = o;
            if (r == 0) editor.move(obj, n - (s.px() + obj.x), 0);
            else if (r == 1) editor.move(obj, 0, n - (s.py() + obj.y));
            else editor.setParam(obj, r - 2, n);
            SwingUtilities.invokeLater(EditorApp.this::changed);
        }
    }

    private void setTool(EditorCanvas.Tool t) {
        canvas.tool = t;
        toolButtons[t.ordinal()].setSelected(true);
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

    private void undo() {
        String l = editor.history.undoLabel();
        if (editor.history.undo()) showStatus("UNDID " + l.toUpperCase(Locale.ROOT));
        if (editor.selectedObject != null && editor.sectionOf(editor.selectedObject) == null) editor.selectedObject = null;
        changed();
    }

    private void redo() {
        String l = editor.history.redoLabel();
        if (editor.history.redo()) showStatus("REDID " + l.toUpperCase(Locale.ROOT));
        changed();
    }

    private int selectedSectionIndex() {
        int i = sectionList.getSelectedIndex();
        if (i >= 0) return i;
        // the section under the middle of the view
        int tx = (int) ((canvas.viewX + canvas.getWidth() / canvas.zoom() / 2) / 16);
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

    private JFileChooser chooser() {
        JFileChooser fc = new JFileChooser(file != null ? file.getParentFile() : new File(System.getProperty("user.home")));
        fc.setFileFilter(new FileNameExtensionFilter("Unleashed stages (.stage.json)", "json"));
        return fc;
    }

    private void openFile() {
        JFileChooser fc = chooser();
        if (fc.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        try (InputStream in = new FileInputStream(fc.getSelectedFile())) {
            editor.open(DocFormat.read(in));
            file = fc.getSelectedFile();
            savedVersion = editor.version();
            canvas.renderer.clear();
            refreshAll();
            canvas.fitHeight();
            showStatus("OPENED " + file.getName());
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't open", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openOriginal() {
        String[] names = new String[StageLoader.DAY_STAGES.length];
        for (int i = 0; i < names.length; i++) names[i] = StageLoader.DAY_STAGES[i] + ": " + StageLoader.load(StageLoader.DAY_STAGES[i]).name();
        Object c = JOptionPane.showInputDialog(frame, "Open an original day stage (it becomes section 1)", "Original stage",
                JOptionPane.PLAIN_MESSAGE, null, names, names[0]);
        if (c == null) return;
        int level = Integer.parseInt(c.toString().substring(0, c.toString().indexOf(':')));
        editor.open(StageDoc.fromOriginal(level));
        file = null;
        savedVersion = editor.version();
        canvas.renderer.clear();
        refreshAll();
        canvas.fitHeight();
        showStatus("OPENED THE ORIGINAL " + editor.doc().name.toUpperCase(Locale.ROOT));
    }

    private void save(boolean as) {
        if (file == null || as) {
            JFileChooser fc = chooser();
            fc.setSelectedFile(new File(editor.doc().name.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase(Locale.ROOT) + ".stage.json"));
            if (fc.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;
            file = fc.getSelectedFile();
            if (!file.getName().endsWith(".json")) file = new File(file.getPath() + ".stage.json");
        }
        saveTo(file);
    }

    void saveTo(File f) {
        try (OutputStream out = new FileOutputStream(f)) {
            DocFormat.write(editor.doc(), out);
            savedVersion = editor.version();
            updateTitle();
            showStatus("SAVED " + f.getName() + " (" + DocFormat.NAME + ")");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e.getMessage()), "Couldn't save", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void check() {
        tabs.setSelectedIndex(4);
        checkText.setText("CHECKING (THE WALKER EXPLORES THE STAGE)...");
        new Thread(() -> {
            Validator.Report r;
            try {
                r = Validator.deep(editor.doc());
            } catch (RuntimeException e) {
                SwingUtilities.invokeLater(() -> checkText.setText("CHECK FAILED: " + e));
                return;
            }
            String text = report(r);
            SwingUtilities.invokeLater(() -> { checkText.setText(text); checkText.setCaretPosition(0); showStatus(r.ok() ? "CHECK: OK" : "CHECK: " + r.errors() + " ERROR(S)"); });
        }, "check").start();
    }

    static String report(Validator.Report r) {
        StringBuilder b = new StringBuilder();
        b.append(r.ok() ? "READY TO PLAY" : "FIX THESE FIRST").append("\n\n");
        b.append(String.format(Locale.ROOT, "SIZE %d x %d PX (REDUX MAX %d; LARGEST SA2 ACT %d x %d)%n", r.widthPx, r.heightPx, Validator.MAX_PX, Validator.KNOWN_W, Validator.KNOWN_H));
        if (r.tiles8 >= 0) b.append(String.format(Locale.ROOT, "8x8 TILES ABOUT %d OF %d%n8x8 COLLISION SHAPES ABOUT %d OF %d%n", r.tiles8, Validator.MAX_TILES, r.shapes8, Validator.MAX_SHAPES));
        if (r.colours >= 0) b.append(String.format(Locale.ROOT, "COLOURS ABOUT %d (STAGE + BACKGROUND; %d WITH THE SPRITES)%n", r.colours, Validator.MAX_COLOURS));
        if (r.walk != null) b.append("WALKER: ").append(r.goalReached ? "REACHES THE GOAL" : "DOESN'T REACH THE GOAL").append('\n');
        b.append('\n');
        if (r.issues.isEmpty()) b.append("NO PROBLEMS FOUND.\n");
        for (Validator.Issue i : r.issues) b.append(i.error ? "ERROR: " : "NOTE: ").append(i.text).append('\n');
        return b.toString();
    }

    /** Test-play from stage pixel (x, y), or the stage's start if x &lt; 0. */
    private void playFrom(int x, int y) {
        Validator.Report q = Validator.quick(editor.doc());
        if (!q.ok() && editor.doc().starts().isEmpty() && x < 0) {
            showStatus("NO PLAYER START: PRESS P OVER THE STAGE TO PLAY FROM THE MOUSE");
            return;
        }
        try {
            AdvanceSession s = TestPlay.start(editor.doc(), x, y, false);
            cards.show(centre, "play");
            play.start(s, x < 0 ? "FROM THE START" : "FROM " + x + "," + y);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(frame, String.valueOf(e), "Couldn't start the test", JOptionPane.ERROR_MESSAGE);
        }
    }

    private boolean dispatchKey(KeyEvent e) {
        if (!frame.isActive() && !frame.isVisible()) return false;
        if (play.running()) return false; // the play panel has the keys
        Component f = e.getComponent();
        if (f instanceof JTextComponent || f instanceof JTable && ((JTable) f).isEditing() || f instanceof JSpinner
                || SwingUtilities.getAncestorOfClass(JSpinner.class, f) != null) {
            return false;
        }
        if (e.getKeyCode() == KeyEvent.VK_SPACE && e.getID() != KeyEvent.KEY_TYPED) {
            canvas.setSpace(e.getID() == KeyEvent.KEY_PRESSED);
            return true;
        }
        if (e.getID() != KeyEvent.KEY_PRESSED) return false;
        boolean ctrl = e.isControlDown() || e.isMetaDown();
        int k = e.getKeyCode();
        if (ctrl) {
            switch (k) {
                case KeyEvent.VK_Z: if (e.isShiftDown()) redo(); else undo(); return true;
                case KeyEvent.VK_Y: redo(); return true;
                case KeyEvent.VK_S: save(e.isShiftDown()); return true;
                case KeyEvent.VK_O: openFile(); return true;
                case KeyEvent.VK_C: if (editor.copy()) showStatus("COPIED"); return true;
                case KeyEvent.VK_X: if (editor.cutSelection()) { showStatus("CUT"); changed(); } return true;
                case KeyEvent.VK_V:
                    if (canvas.mouseX != Integer.MIN_VALUE && editor.paste(Math.floorDiv(canvas.mouseX, 16), Math.floorDiv(canvas.mouseY, 16))) {
                        showStatus("PASTED");
                        setTool(EditorCanvas.Tool.SELECT);
                        changed();
                    }
                    return true;
                default: return false;
            }
        }
        switch (k) {
            case KeyEvent.VK_B: setTool(EditorCanvas.Tool.BRUSH); return true;
            case KeyEvent.VK_E: setTool(EditorCanvas.Tool.ERASE); return true;
            case KeyEvent.VK_G: setTool(EditorCanvas.Tool.FILL); return true;
            case KeyEvent.VK_S: setTool(EditorCanvas.Tool.SELECT); return true;
            case KeyEvent.VK_O: setTool(EditorCanvas.Tool.OBJECT); return true;
            case KeyEvent.VK_F:
                if (editor.selectedObject != null) { editor.toggleFlip(editor.selectedObject); changed(); }
                else { editor.brushFlip ^= 1; showStatus("BRUSH FLIP " + (editor.brushFlip & 1)); }
                return true;
            case KeyEvent.VK_DELETE:
            case KeyEvent.VK_BACK_SPACE:
                if (editor.selectedObject != null) editor.delete(editor.selectedObject);
                else editor.deleteSelection();
                changed();
                return true;
            case KeyEvent.VK_ESCAPE: editor.clearSelection(); editor.selectedObject = null; changed(); return true;
            case KeyEvent.VK_P:
                if (canvas.mouseX != Integer.MIN_VALUE) playFrom(canvas.mouseX, canvas.mouseY);
                else playFrom(-1, -1);
                return true;
            default:
                return canvas.key(e);
        }
    }

    // ------------------------------------------------------------------ the screenshot tour

    private void shot(File dir, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JComponent c = (JComponent) frame.getContentPane();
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

    /** A scripted tour of the editor for screenshots (and a smoke test of every part). */
    void tour(File dir) throws Exception {
        Thread.sleep(800);
        onUi(() -> canvas.fitHeight());
        shot(dir, "pc-1-overview");
        // zoom in on the start with the collision view
        onUi(() -> {
            canvas.zoomIndex = 4;
            List<Object[]> st = editor.doc().starts();
            Section s = (Section) st.get(0)[0];
            DocObject o = (DocObject) st.get(0)[1];
            canvas.centreOn(s.px() + o.x - 120, s.py() + o.y - 40);
            canvas.showCollision = true;
            tabs.setSelectedIndex(2);
        });
        shot(dir, "pc-2-collision");
        // the layer view on the first loop's switches
        onUi(() -> {
            canvas.showCollision = false;
            canvas.showLayers = true;
            canvas.zoomIndex = 3;
            unleashed.advance.stage.Stage b = canvas.built.get(editor);
            for (unleashed.advance.stage.StageObject so : b.objects()) {
                if (so.kind == Kind.LAYER_SWITCH && so.param(4, 0) == 1) { canvas.centreOn(so.x, so.y - 40); break; }
            }
        });
        shot(dir, "pc-3-layers");
        // select a spring: the inspector
        onUi(() -> {
            canvas.showLayers = false;
            for (Section s : editor.doc().sections) for (DocObject o : s.objects) if (o.type() == Kind.SPRING && editor.selectedObject == null) {
                editor.selectedObject = o;
                canvas.centreOn(s.px() + o.x, s.py() + o.y - 30);
            }
            canvas.zoomIndex = 4;
            DocObject o = editor.selectedObject;
            Section s = editor.sectionOf(o);
            canvas.centreOn(s.px() + o.x, s.py() + o.y - 30);
            tabs.setSelectedIndex(3);
            objectList.ensureIndexIsVisible(0);
            refreshInspector();
            setTool(EditorCanvas.Tool.OBJECT);
        });
        shot(dir, "pc-4-object-inspector");
        // a runway after the stage's last section, a copy after that; paint on the runway
        onUi(() -> {
            sectionList.clearSelection();
            int last = editor.doc().sections.size() - 1;
            sectionList.setSelectedIndex(last);
            addMode.setSelectedIndex(0);
            addWidth.setValue(48);
            addSection(true);
            Section run = editor.doc().sections.get(editor.doc().sections.size() - 1);
            // a few platforms of the stage's own ground tiles, and rings over them
            int ground = -1;
            for (Palettes.TileEntry t : Palettes.tiles(editor.doc().tileset, 1)) if (ground < 0 && t.shape == Shapes.SOLID && t.uses > 20) ground = t.tile;
            editor.layer = Editor.Layer.STAGE;
            editor.brushTile = ground;
            int floorRow = Sections.floorY(editor.doc(), run, false) / 16;
            editor.history.begin("platforms");
            for (int k = 0; k < 3; k++) for (int x = 0; x < 6; x++) editor.paint(run.ox + 10 + k * 12 + x, run.oy + floorRow - 4 - k * 2);
            editor.history.end();
            Palettes.ObjectEntry ring = null;
            for (Palettes.ObjectEntry e : Palettes.objects()) if (e.template.type() == Kind.RING) ring = e;
            for (int k = 0; k < 5; k++) editor.place(ring, run.px() + 10 * 16 + k * 24, run.py() + (floorRow - 5) * 16);
            editor.selectedObject = null;
            canvas.zoomIndex = 2;
            canvas.centreOn(run.px() + 200, run.py() + run.heightPx() / 2);
            tabs.setSelectedIndex(0);
            changed();
        });
        shot(dir, "pc-5-runway-section");
        onUi(() -> {
            sectionList.setSelectedIndex(editor.doc().sections.size() - 1);
            addMode.setSelectedIndex(2);
            addSection(true);
            canvas.fitHeight();
            canvas.viewX = Math.max(0, editor.doc().widthTiles() * 16 - canvas.getWidth() / canvas.zoom());
            canvas.repaint();
        });
        shot(dir, "pc-6-sections");
        // a selection being copied
        onUi(() -> {
            Section run = editor.doc().sections.get(editor.doc().sections.size() - 2);
            editor.select(run.ox + 8, run.oy + 4, run.ox + 30, run.oy + run.rows - 2);
            setTool(EditorCanvas.Tool.SELECT);
            canvas.zoomIndex = 2;
            canvas.centreOn(run.px() + 300, run.py() + run.heightPx() / 2);
            refreshInspector();
        });
        shot(dir, "pc-7-selection");
        // check
        onUi(() -> editor.clearSelection());
        Validator.Report r = Validator.deep(editor.doc());
        onUi(() -> { tabs.setSelectedIndex(4); checkText.setText(report(r)); });
        shot(dir, "pc-8-check");
        System.out.println(report(r));
        // test-play from a point on the runway, holding right
        final int[] at = new int[2];
        onUi(() -> {
            Section run = editor.doc().sections.get(editor.doc().sections.size() - 2);
            at[0] = run.px() + 40;
            at[1] = run.py() + Sections.floorY(editor.doc(), run, false) - 40;
            try {
                AdvanceSession s = TestPlay.start(editor.doc(), at[0], at[1], false);
                cards.show(centre, "play");
                play.start(s, "FROM " + at[0] + "," + at[1]);
                play.onExit = () -> {};
                s.keyEvent(54, true);
                play.step(90);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        shot(dir, "pc-9-test-play");
        File saved = new File(dir, "tour.stage.json");
        onUi(() -> saveTo(saved));
        System.out.println("  saved " + saved + " (" + saved.length() + " bytes)");
    }
}
