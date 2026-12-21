package unleashed.port;

import java.util.ArrayList;
import java.util.List;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Graphics;
import javax.microedition.midlet.MIDlet;

/** A MIDlet like the game's: a full-screen canvas with its own loop thread doing repaint + serviceRepaints. */
public class TestMIDlet extends MIDlet {
    static final List<String> log = new ArrayList<String>();
    static volatile TestMIDlet instance;
    static volatile boolean stopLoop;

    final TestCanvas canvas = new TestCanvas();
    private Thread loop;

    public TestMIDlet() {
        instance = this;
    }

    static synchronized void log(String s) {
        log.add(s + (Thread.currentThread().getName().equals("j2me-events") ? "@events" : "@" + Thread.currentThread().getName()));
    }

    static synchronized List<String> logCopy() {
        return new ArrayList<String>(log);
    }

    protected void startApp() {
        log("startApp");
        if (loop == null) {
            Display.getDisplay(this).setCurrent(canvas);
            canvas.setFullScreenMode(true);
            loop = new Thread(new Runnable() {
                public void run() {
                    while (!stopLoop) {
                        canvas.repaint();
                        canvas.serviceRepaints();
                        try {
                            Thread.sleep(10);
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    notifyDestroyed();
                }
            }, "game");
            loop.start();
        }
    }

    protected void pauseApp() {
        log("pauseApp");
    }

    protected void destroyApp(boolean unconditional) {
        log("destroyApp");
        stopLoop = true;
    }

    static final class TestCanvas extends Canvas {
        volatile int frames;
        volatile boolean painting;
        volatile boolean overlap;
        volatile int lastKey;

        protected void paint(Graphics g) {
            painting = true;
            frames++;
            g.setColor(frames % 2 == 0 ? 0xFF0000 : 0x0000FF);
            g.fillRect(0, 0, getWidth(), getHeight());
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
            }
            painting = false;
        }

        protected void keyPressed(int keyCode) {
            if (painting) {
                overlap = true;
            }
            lastKey = keyCode;
            log("keyPressed " + keyCode);
        }

        protected void keyReleased(int keyCode) {
            if (painting) {
                overlap = true;
            }
            log("keyReleased " + keyCode);
        }

        protected void showNotify() {
            log("showNotify");
        }

        protected void hideNotify() {
            log("hideNotify");
        }

        protected void sizeChanged(int w, int h) {
            log("sizeChanged " + w + "x" + h);
        }
    }
}
