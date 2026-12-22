package unleashed.pc.editor;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.List;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import unleashed.editor.Editor;

/**
 * The HISTORY tab (plan item 10): every step in plain words ("PAINT 12 TILES", "PLACE SPRING"), the
 * oldest at the top, the one the stage is at now marked, the undone ones (still redoable) greyed.
 * A click goes back (or forward) to that step as one TOCK flash.
 */
final class EditorHistoryList extends JPanel {
    private final Editor editor;
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> list = new JList<>(model);
    private final JLabel head = new JLabel();
    private int current = -1, shownVersion = Integer.MIN_VALUE;
    private boolean refreshing;
    /** A row was clicked: go to step {@code index} (-1: before every step). */
    java.util.function.IntConsumer onJump = i -> {};

    EditorHistoryList(Editor editor, Font font) {
        super(new BorderLayout());
        this.editor = editor;
        head.setFont(font);
        head.setForeground(new Color(0xFDF24C));
        head.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 6, 4, 6));
        head.setText("<html>CLICK A STEP TO GO BACK TO IT. UNDONE STEPS (GREY) STAY UNTIL YOU CHANGE SOMETHING</html>");
        list.setFont(font);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, s, index, sel, focus) -> {
            // row 0 is "the stage as opened"; step i is row i + 1
            boolean now = index - 1 == current, undone = index - 1 > current;
            JLabel r = new JLabel((now ? "> " : "  ") + s);
            r.setFont(font);
            r.setOpaque(true);
            EditorPalettes.style(r, sel);
            if (!sel) r.setForeground(now ? EditorPalettes.YELLOW : undone ? new Color(0x8090B8) : Color.WHITE);
            return r;
        });
        list.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || refreshing || list.getSelectedIndex() < 0) return;
            int i = list.getSelectedIndex() - 1;
            if (i != current) onJump.accept(i);
        });
        add(head, BorderLayout.NORTH);
        add(new JScrollPane(list), BorderLayout.CENTER);
    }

    /** Reads the history again if it changed (cheap when nothing did). */
    void refresh() {
        int v = editor.history.version();
        if (v == shownVersion && model.size() > 0) return;
        shownVersion = v;
        refreshing = true;
        try {
            List<String> labels = editor.history.labels();
            current = editor.history.current();
            model.clear();
            model.addElement("THE STAGE AS OPENED");
            for (String s : labels) model.addElement(s);
            list.setSelectedIndex(current + 1);
            list.ensureIndexIsVisible(current + 1);
        } finally {
            refreshing = false;
        }
    }

    /** Forces the next refresh (the document was replaced). */
    void reset() {
        shownVersion = Integer.MIN_VALUE;
        model.clear();
    }
}
