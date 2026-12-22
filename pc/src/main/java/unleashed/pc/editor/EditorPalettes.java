package unleashed.pc.editor;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.microedition.lcdui.Image;
import javax.swing.DefaultListCellRenderer;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import unleashed.editor.Art;
import unleashed.editor.DocObject;
import unleashed.editor.Palettes;
import unleashed.editor.Shapes;

/** The PC editor's palettes: tiles (with their ground), collision shapes, and objects with their sprites. */
final class EditorPalettes {
    private static Font regular, bold;

    /**
     * The launcher's pixel font (Silkscreen, OFL) at a whole-pixel size: Silkscreen's pixel is an eighth of
     * its size, so 8, 16 or 24 keep every letter on whole pixels (other sizes make uneven pixels).
     */
    static synchronized Font pixelFont(float size, boolean b) {
        if (regular == null) {
            regular = load("/fonts/Silkscreen-Regular.ttf");
            bold = load("/fonts/Silkscreen-Bold.ttf");
            if (bold == null) bold = regular;
        }
        Font f = b ? bold : regular;
        float whole = Math.max(8, Math.round(size / 8f) * 8);
        return f == null ? new Font(Font.MONOSPACED, b ? Font.BOLD : Font.PLAIN, (int) whole) : f.deriveFont(whole);
    }

    private static Font load(String path) {
        try (java.io.InputStream in = EditorPalettes.class.getResourceAsStream(path)) {
            if (in == null) return null;
            Font f = Font.createFont(Font.TRUETYPE_FONT, in);
            // registered, so the HTML in labels and lists finds Silkscreen by its name too (else it fell back to a smooth font)
            java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(f);
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private EditorPalettes() {}

    static final Color NAVY = new Color(0x020662), AZURE = new Color(0x03A1FB), PALE = new Color(0xB4EDFF), YELLOW = new Color(0xF8EA04),
            INK = new Color(0x181858), AZURE_DK = new Color(0x1878D8);

    /** Draws with the shim into an ARGB image (transparent where nothing is drawn). */
    interface Painter {
        void paint(javax.microedition.lcdui.Graphics g);
    }

    static BufferedImage draw(int w, int h, Painter p) {
        Image a = Image.createImage(w, h), b = Image.createImage(w, h);
        javax.microedition.lcdui.Graphics ga = a.getGraphics(), gb = b.getGraphics();
        ga.setColor(0x000000);
        ga.fillRect(0, 0, w, h);
        gb.setColor(0xFF00FF);
        gb.fillRect(0, 0, w, h);
        p.paint(ga);
        p.paint(gb);
        int[] pa = new int[w * h], pb = new int[w * h];
        a.getRGB(pa, 0, w, 0, 0, w, h);
        b.getRGB(pb, 0, w, 0, 0, w, h);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < pa.length; i++) pa[i] = (pa[i] & 0xFFFFFF) == (pb[i] & 0xFFFFFF) ? 0xFF000000 | pa[i] : 0;
        out.setRGB(0, 0, w, h, pa, 0, w);
        return out;
    }

    /** A grid of tiles; click picks one. Each tile has a corner mark for the ground it brings. */
    static final class TileGrid extends JComponent implements Scrollable {
        /** Columns: as many whole cells as the panel is wide (at least 4), so the palette fits the window. */
        int cols() {
            int w = getParent() instanceof javax.swing.JViewport ? getParent().getWidth() : getWidth();
            return Math.max(4, w / CELL);
        }
        /** A tile drawn at twice its size (sharp pixels: whole-number scale only), with a 2 px frame. */
        int CELL = unleashed.advance.stage.GameVariant.current().tile * 2 + 4;
        private unleashed.advance.stage.GameVariant variant;
        private List<Palettes.TileEntry> tiles = java.util.Collections.emptyList();
        private int tileset = -1, layer = 1;
        /** The filter chip chosen above the palette (ALL, SOLID, SLOPES, DEADLY, DECOR). */
        private Palettes.TileGroup group = Palettes.TileGroup.ALL;
        private final Map<Integer, BufferedImage> thumbs = new HashMap<>();
        int selected = -1;
        java.util.function.IntConsumer onPick = t -> {};

        TileGrid(int layer) {
            this.layer = layer;
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    int cols = cols();
                    int i = e.getY() / CELL * cols + e.getX() / CELL;
                    if (e.getX() / CELL < cols && i >= 0 && i < tiles.size()) {
                        selected = tiles.get(i).tile;
                        onPick.accept(selected);
                        repaint();
                    }
                }
            });
            setToolTipText("");
            // the window was resized: as many columns as fit
            addComponentListener(new java.awt.event.ComponentAdapter() {
                private int last = -1;

                @Override
                public void componentResized(java.awt.event.ComponentEvent e) {
                    int c = cols();
                    if (c != last) {
                        last = c;
                        revalidate();
                        repaint();
                    }
                }
            });
        }

        /** Shows only the tiles of one group (the chips above the palette). */
        void setGroup(Palettes.TileGroup g) {
            group = g == null ? Palettes.TileGroup.ALL : g;
            if (tileset >= 0) tiles = Palettes.tiles(tileset, layer, group);
            revalidate();
            repaint();
        }

        /** How many tiles show now. */
        int shown() {
            return tiles.size();
        }

        /** Draws the thumbnails again (the style changed). */
        void restyle() {
            thumbs.clear();
            repaint();
        }

        void setTileset(int ts) {
            unleashed.advance.stage.GameVariant v = unleashed.advance.stage.GameVariant.current();
            if (ts == tileset && v == variant) return;
            tileset = ts;
            variant = v;
            CELL = v.tile * 2 + 4;
            tiles = Palettes.tiles(ts, layer, group);
            thumbs.clear();
            revalidate();
            repaint();
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            int cols = cols();
            if (e.getX() / CELL >= cols) return null;
            int i = e.getY() / CELL * cols + e.getX() / CELL;
            if (i < 0 || i >= tiles.size()) return null;
            Palettes.TileEntry t = tiles.get(i);
            return layer == 1 ? Palettes.groundLine(tileset, t) : "TILE " + t.tile + "  USED " + t.uses + "x";
        }

        @Override
        public Dimension getPreferredSize() {
            int cols = cols();
            return new Dimension(cols * CELL, Math.max(1, (tiles.size() + cols - 1) / cols) * CELL);
        }

        private BufferedImage thumb(int tile) {
            BufferedImage b = thumbs.get(tile);
            if (b == null) {
                final int t = tile;
                final int ts = unleashed.advance.stage.GameVariant.current().tile;
                b = draw(ts, ts, g -> Art.paintTileStyled(g, tileset, layer, t, 0, 0, 0));
                thumbs.put(tile, b);
            }
            return b;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setColor(NAVY);
            g.fillRect(0, 0, getWidth(), getHeight());
            int cols = cols();
            for (int i = 0; i < tiles.size(); i++) {
                Palettes.TileEntry t = tiles.get(i);
                int x = i % cols * CELL, y = i / cols * CELL;
                g.setColor(new Color(0x0E1A40));
                g.fillRect(x + 1, y + 1, CELL - 2, CELL - 2);
                g.drawImage(thumb(t.tile), x + 2, y + 2, CELL - 4, CELL - 4, null);
                int mark = layer == 1 ? Palettes.markColour(t.shape) : 0;
                if (mark != 0) {
                    g.setColor(new Color(mark, true));
                    g.fillRect(x + CELL - 8, y + 2, 6, 6);
                }
                if (t.tile == selected) {
                    g.setColor(YELLOW);
                    g.drawRect(x, y, CELL - 1, CELL - 1);
                    g.drawRect(x + 1, y + 1, CELL - 3, CELL - 3);
                }
            }
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(8 * CELL, 8 * CELL); }
        @Override public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) { return CELL; }
        @Override public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) { return CELL * 4; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /**
     * The line under the tile palette that says what its corner marks mean: a square of each colour
     * (the same colours the palette draws, {@link Palettes#markColour}) and its words.
     */
    static final class Legend extends JComponent {
        private static final Object[][] ITEMS = {
            {Shapes.SOLID, "SOLID"}, {Shapes.SLOPE_UP, "SHAPED GROUND"}, {Shapes.DEADLY, "DEADLY"}, {Shapes.EMPTY, "NO MARK: NO GROUND"},
        };

        Legend() {
            setToolTipText("The corner mark on each tile: the ground it paints with it");
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(200, 34);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setColor(NAVY);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setFont(pixelFont(8, false));
            java.awt.FontMetrics fm = g.getFontMetrics();
            int x = 6, y = 4;
            for (Object[] it : ITEMS) {
                int c = Palettes.markColour((Integer) it[0]);
                String w = (String) it[1];
                int iw = (c != 0 ? 10 : 0) + fm.stringWidth(w) + 12;
                if (x + iw > getWidth() && x > 6) { x = 6; y += 14; } // wraps onto a second line in a narrow panel
                if (c != 0) {
                    g.setColor(new Color(c, true));
                    g.fillRect(x, y + 2, 6, 6);
                    x += 10;
                }
                g.setColor(Color.WHITE);
                g.drawString(w, x, y + 8);
                x += fm.stringWidth(w) + 12;
            }
        }
    }

    /**
     * The limits meter (plan item 1): one bar per game table (parts, path points, paths, camera and
     * level areas), teal while fine, yellow from 90%, red over the limit (a 176x220 level over one won't
     * load). {@code compact}: one row of short bars for the status line (numbers in the tooltip); else a
     * row per table with its numbers, for the inspector. Counts from {@link unleashed.editor.Budget#of(unleashed.editor.Editor)}.
     */
    static final class Meter extends JComponent {
        private final unleashed.editor.Editor editor;
        private final boolean compact;

        Meter(unleashed.editor.Editor editor, boolean compact) {
            this.editor = editor;
            this.compact = compact;
            setToolTipText("");
        }

        private unleashed.editor.Budget budget() {
            try {
                return unleashed.editor.Budget.of(editor);
            } catch (RuntimeException e) {
                return unleashed.editor.Budget.NONE;
            }
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            unleashed.editor.Budget b = budget();
            if (!b.known) return "LIMITS: NOT COUNTED YET";
            if (!b.hard) return "<html>THIS STAGE'S TABLES: " + b.summary() + "<br>(A 240x320 STAGE: THE 176x220 LIMITS DON'T APPLY, SO COUNTS ONLY)</html>";
            return "<html>THE GAME'S LIMITS: " + b.summary() + (b.worst() == unleashed.editor.Budget.Level.OVER
                    ? (b.hard ? "<br>OVER A LIMIT: THE GAME CAN'T LOAD THIS STAGE" : "<br>OVER A LIMIT") : "") + "</html>";
        }

        @Override
        public Dimension getPreferredSize() {
            return compact ? new Dimension(unleashed.editor.Budget.Table.values().length * 74 + 8, 22)
                    : new Dimension(260, unleashed.editor.Budget.Table.values().length * 16 + 24);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setColor(compact ? AZURE_DK : NAVY);
            g.fillRect(0, 0, getWidth(), getHeight());
            unleashed.editor.Budget b = budget();
            g.setFont(pixelFont(8, false));
            java.awt.FontMetrics fm = g.getFontMetrics();
            if (compact && !b.hard) {
                // a 240x320 stage: counts only, no bars (its limits aren't the 176x220 game's)
                g.setColor(Color.WHITE);
                g.drawString(b.known ? b.summary() : "", 4, 15);
                return;
            }
            if (compact) {
                int x = 4;
                for (unleashed.editor.Budget.Table t : unleashed.editor.Budget.Table.values()) {
                    String l = t.label.equals("PATH PTS") ? "PTS" : t.label;
                    g.setColor(Color.WHITE);
                    g.drawString(l, x, 15);
                    int bx = x + fm.stringWidth(l) + 4, bw = 70 - fm.stringWidth(l) - 8;
                    bar(g, b, t, bx, 7, bw, 8);
                    x += 74;
                }
                return;
            }
            int y = 4;
            g.setColor(YELLOW);
            g.drawString(!b.known ? "THE GAME'S LIMITS (COUNTING...)" : b.hard ? "THE GAME'S LIMITS" : "THE STAGE'S TABLES (240x320: COUNTS ONLY)", 6, y + 8);
            y += 16;
            int lw = 0;
            for (unleashed.editor.Budget.Table t : unleashed.editor.Budget.Table.values()) lw = Math.max(lw, fm.stringWidth(t.label));
            for (unleashed.editor.Budget.Table t : unleashed.editor.Budget.Table.values()) {
                g.setColor(Color.WHITE);
                g.drawString(t.label, 6, y + 8);
                if (!b.hard) {
                    g.drawString(String.valueOf(b.used(t)), 6 + lw + 8, y + 8);
                    y += 16;
                    continue;
                }
                String n = b.used(t) + "/" + t.limit;
                int nw = fm.stringWidth(n);
                int bx = 6 + lw + 8, bw = Math.max(20, getWidth() - bx - nw - 14);
                bar(g, b, t, bx, y + 1, bw, 8);
                g.setColor(b.level(t) == unleashed.editor.Budget.Level.OK ? Color.WHITE : new Color(b.colour(t), true));
                g.drawString(n, bx + bw + 6, y + 8);
                y += 16;
            }
        }

        /** One bar: a dark trough, filled to the share used (whole pixels; a full bar when over). */
        private static void bar(Graphics2D g, unleashed.editor.Budget b, unleashed.editor.Budget.Table t, int x, int y, int w, int h) {
            g.setColor(new Color(0x0E1A40));
            g.fillRect(x, y, w, h);
            int f = (int) Math.min(w - 2, Math.floor((w - 2) * Math.min(1f, b.fill(t))));
            if (b.used(t) > 0) f = Math.max(1, f);
            g.setColor(new Color(b.colour(t), true));
            g.fillRect(x + 1, y + 1, f, h - 2);
        }
    }

    /**
     * A tool icon (our own 12 x 12 pixels, {@link unleashed.editor.Icons}) in one colour at a whole-number
     * scale, or null if the icon has no pixels (then the button shows its words only).
     */
    static ImageIcon toolIcon(unleashed.editor.Icons.Icon icon, int argb, int scale) {
        int[] px;
        try {
            px = unleashed.editor.Icons.mono(icon, argb);
        } catch (RuntimeException e) {
            return null;
        }
        boolean any = false;
        for (int p : px) if (p != 0) { any = true; break; }
        if (!any) return null;
        int s = unleashed.editor.Icons.SIZE;
        BufferedImage small = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        small.setRGB(0, 0, s, s, px, 0, s);
        BufferedImage big = new BufferedImage(s * scale, s * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(small, 0, 0, s * scale, s * scale, null);
        g.dispose();
        return new ImageIcon(big);
    }

    /** A panel as wide as its scroll pane's view (so wrapped text inside it wraps), scrolling only up and down. */
    static final class WidthPanel extends javax.swing.JPanel implements Scrollable {
        WidthPanel(java.awt.LayoutManager l) {
            super(l);
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) { return 16; }
        @Override public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) { return 64; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    /** Wrapped words in the pixel font, on navy. */
    static Words words(Font f, Color c) {
        return new Words(f, c);
    }

    /**
     * Words wrapped to the width they are given ("\n" starts a new line), in the pixel font with no
     * smoothing. Its preferred width is small, so a long line never widens the panel it is in.
     */
    static final class Words extends JComponent {
        private String text = "";
        private int laidW = -1, laidLines = 1;

        Words(Font f, Color c) {
            setFont(f);
            setForeground(c);
            setBackground(NAVY);
            setOpaque(true);
            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override public void componentResized(java.awt.event.ComponentEvent e) {
                    if (lines(getWidth()).size() != laidLines) revalidate();
                    repaint();
                }
            });
        }

        String getText() {
            return text;
        }

        void setText(String t) {
            text = t == null ? "" : t;
            revalidate();
            repaint();
        }

        private java.util.List<String> lines(int width) {
            java.util.List<String> out = new java.util.ArrayList<String>();
            java.awt.FontMetrics fm = getFontMetrics(getFont());
            int room = Math.max(40, width - 16);
            for (String para : text.split("\n", -1)) {
                StringBuilder line = new StringBuilder();
                for (String w : para.split(" ")) {
                    if (w.isEmpty()) continue;
                    String next = line.length() == 0 ? w : line + " " + w;
                    if (line.length() > 0 && fm.stringWidth(next) > room) {
                        out.add(line.toString());
                        line.setLength(0);
                        line.append(w);
                    } else {
                        line.setLength(0);
                        line.append(next);
                    }
                }
                out.add(line.toString());
            }
            return out;
        }

        @Override
        public Dimension getPreferredSize() {
            int w = getWidth() > 0 ? getWidth() : getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : 240;
            java.util.List<String> ls = lines(w);
            laidW = w;
            laidLines = ls.size();
            java.awt.FontMetrics fm = getFontMetrics(getFont());
            return new Dimension(40, ls.size() * (fm.getHeight() + 2) + 6);
        }

        @Override
        public Dimension getMinimumSize() {
            return new Dimension(40, getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setFont(getFont());
            g.setColor(getForeground());
            java.awt.FontMetrics fm = g.getFontMetrics();
            int y = 3 + fm.getAscent();
            for (String l : lines(getWidth())) {
                g.drawString(l, 8, y);
                y += fm.getHeight() + 2;
            }
        }
    }

    /** A picture of a collision shape (for the shapes list). */
    static ImageIcon shapeIcon(int shape) {
        BufferedImage small = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        small.setRGB(0, 0, 16, 16, Shapes.picture(shape), 0, 16);
        BufferedImage b = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = b.createGraphics();
        g.drawImage(small, 0, 0, 32, 32, null);
        g.dispose();
        return new ImageIcon(b);
    }

    static final class ShapeRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
            super.getListCellRendererComponent(list, value, index, sel, focus);
            int shape = (Integer) value;
            setText(Shapes.name(shape) + (shape == Shapes.TILE ? " (THE TILE'S OWN)" : ""));
            setIcon(shapeIcon(shape));
            style(this, sel);
            return this;
        }
    }

    static void style(javax.swing.JLabel l, boolean sel) {
        l.setBackground(sel ? AZURE : NAVY);
        l.setForeground(sel ? YELLOW : Color.WHITE);
        l.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 4, 2, 4));
    }

    /** Object list rows: the sprite (or a marker) and the name. */
    static final class ObjectRenderer extends DefaultListCellRenderer {
        private final Map<String, ImageIcon> icons = new HashMap<>();
        /** Pinned parts get a mark (null: none). */
        java.util.function.Predicate<Palettes.ObjectEntry> pinned;

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
            super.getListCellRendererComponent(list, value, index, sel, focus);
            Palettes.ObjectEntry e = (Palettes.ObjectEntry) value;
            setText(pinned != null && pinned.test(e) ? e.name + "  (PINNED)" : e.name);
            // keyed by the build and style too: the same name draws differently in the other style
            setIcon(icons.computeIfAbsent(unleashed.advance.stage.GameVariant.current() + "/" + unleashed.editor.StyleSwitch.style() + "/" + e.name, k -> icon(e.template)));
            setHorizontalTextPosition(SwingConstants.RIGHT);
            style(this, sel);
            return this;
        }
    }

    /** A 40 x 40 icon of an object's sprite, scaled down to fit. */
    static ImageIcon icon(DocObject o) {
        int[] b = Art.drawnBounds(o); // the picture's box in the chosen style (the 240x320 sprites are bigger)
        int w = Math.max(1, b[2] - b[0] + 1), h = Math.max(1, b[3] - b[1] + 1);
        BufferedImage pic;
        if (Art.look(o) != null && w <= 300 && h <= 300) {
            pic = draw(w, h, g -> Art.paintObjectStyled(g, o, -b[0], -b[1]));
        } else {
            pic = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = pic.createGraphics();
            g.setColor(new Color(0xFF60A0));
            g.drawRect(1, 1, 13, 13);
            g.setFont(pixelFont(8, true));
            g.drawString(o.type().name().substring(0, 1), 4, 12);
            g.dispose();
            w = h = 16;
        }
        // whole-number scales only (sharp, even pixels); a picture bigger than the icon is shown at 1:1, cropped round its middle
        double s = Math.max(1, Math.min(2, Math.min(40 / w, 40 / h)));
        BufferedImage out = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        int dw = (int) Math.max(1, w * s), dh = (int) Math.max(1, h * s);
        g.drawImage(pic, (40 - dw) / 2, (40 - dh) / 2, dw, dh, null);
        g.dispose();
        return new ImageIcon(out);
    }
}
