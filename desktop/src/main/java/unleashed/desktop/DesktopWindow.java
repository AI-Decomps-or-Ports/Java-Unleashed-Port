package unleashed.desktop;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import unleashed.port.Port;

/** Optional window (--window): shows the frames scaled up and sends the keyboard to the game. */
final class DesktopWindow extends JPanel {
    private final DesktopHost host;
    private final int scale;
    private final Set<Integer> down = new HashSet<>();

    private DesktopWindow(DesktopHost host, int scale) {
        this.host = host;
        this.scale = scale;
        setPreferredSize(new Dimension(host.screenWidth() * scale, host.screenHeight() * scale));
        setFocusable(true);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int code = Keys.fromAwt(e.getKeyCode());
                if (code != 0 && down.add(code)) {
                    Port.keyPressed(code);
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                int code = Keys.fromAwt(e.getKeyCode());
                if (code != 0 && down.remove(code)) {
                    Port.keyReleased(code);
                }
            }
        });
    }

    static DesktopWindow open(DesktopHost host, int scale) throws Exception {
        DesktopWindow[] made = new DesktopWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            DesktopWindow panel = new DesktopWindow(host, scale);
            JFrame frame = new JFrame("Sonic Unleashed (shim)");
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    Port.stop();
                    host.exit();
                }

                @Override
                public void windowIconified(WindowEvent e) {
                    Port.pause();
                }

                @Override
                public void windowDeiconified(WindowEvent e) {
                    Port.resume();
                }
            });
            frame.add(panel);
            frame.pack();
            frame.setVisible(true);
            panel.requestFocusInWindow();
            made[0] = panel;
        });
        host.setFrameListener(() -> made[0].repaint());
        return made[0];
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        BufferedImage img = host.latestImage();
        if (img != null) {
            g.drawImage(img, 0, 0, img.getWidth() * scale, img.getHeight() * scale, null);
        }
    }
}
