package unleashed.pc.editor;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * A FlowLayout whose preferred size wraps its rows to the container's width, so a tool bar in a narrow
 * window goes on a second row instead of losing its last buttons.
 */
final class WrapLayout extends FlowLayout {
    WrapLayout(int align, int hgap, int vgap) {
        super(align, hgap, vgap);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
        return size(target, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
        Dimension d = size(target, false);
        d.width -= getHgap() + 1;
        return d;
    }

    private Dimension size(Container target, boolean preferred) {
        synchronized (target.getTreeLock()) {
            Container c = target;
            while (c.getSize().width == 0 && c.getParent() != null) c = c.getParent();
            int width = c.getSize().width;
            if (width == 0) width = Integer.MAX_VALUE;
            Insets in = target.getInsets();
            int max = width - (in.left + in.right + getHgap() * 2);
            Dimension d = new Dimension(0, 0);
            int rowW = 0, rowH = 0;
            for (Component m : target.getComponents()) {
                if (!m.isVisible()) continue;
                Dimension md = preferred ? m.getPreferredSize() : m.getMinimumSize();
                if (rowW + md.width > max && rowW > 0) {
                    d.width = Math.max(d.width, rowW);
                    d.height += rowH + getVgap();
                    rowW = 0;
                    rowH = 0;
                }
                if (rowW > 0) rowW += getHgap();
                rowW += md.width;
                rowH = Math.max(rowH, md.height);
            }
            d.width = Math.max(d.width, rowW);
            d.height += rowH;
            d.width += in.left + in.right + getHgap() * 2;
            d.height += in.top + in.bottom + getVgap() * 2;
            Container scroll = (Container) SwingUtilities.getAncestorOfClass(JScrollPane.class, target);
            if (scroll != null && target.isValid()) d.width -= getHgap() + 1;
            return d;
        }
    }
}
