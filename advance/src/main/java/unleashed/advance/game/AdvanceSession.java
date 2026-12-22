package unleashed.advance.game;

import java.io.IOException;
import javax.microedition.lcdui.Graphics;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;
import unleashed.port.Extras;
import unleashed.port.Gameplay;

/**
 * An {@link AdvanceStage} as the game's hooks see it ({@link Gameplay.DayStage}): keys in, frames
 * out, the pause overlay (right soft key: RESUME, RESTART, QUIT) and the timing. With MENUS: NEW
 * ({@link #useGamePauseMenu}) the game's own pause menu is used instead: the pause key freezes the
 * stage and asks the game for it ({@link #takePauseRequest}); the game resumes or restarts it.
 *
 * <p>Timing: the engine runs 60 updates a second. At a 60 Hz display each frame is exactly one
 * update. At 120 Hz every second frame runs an update and the frames are drawn half an update
 * behind, so each one is half way between two updates (motion stays even). At any other rate the
 * updates follow the clock and frames are interpolated between the last two. After a stall (the
 * app was in the background) the clock restarts instead of catching up.
 */
public final class AdvanceSession implements Gameplay.DayStage {
    private final AdvanceStage stage;
    private final Keys keys = new Keys();
    private boolean paused;
    /**
     * MENUS: NEW: the game's pause menu instead of the overlay; frozen for it (until {@link #resume});
     * the request not yet taken by the game.
     */
    private boolean gamePauseMenu, pauseRequested, requestWaiting;
    private int menu, prevKeys;
    private int status = Gameplay.RUNNING;
    private long lastMs = -1;
    private long accUs;
    private int frameToggle;
    private int alpha = 256;
    private final Art art;
    private boolean quit;
    /** Desktop testing ({@code -Dunleashed.advance.test=goal|fail|bot}): skip to the goal, lose every life, or let the bot play. */
    private final String test;
    private Bot bot;

    public AdvanceSession(Stage stage, Tuning tuning, int lives, AdvanceStage.Sound sound) throws IOException {
        this.stage = new AdvanceStage(stage, tuning, lives, sound);
        this.art = this.stage.art();
        String t = null;
        try {
            t = System.getProperty("unleashed.advance.test");
        } catch (SecurityException e) {
            t = null;
        }
        this.test = t;
        if ("bot".equals(test)) bot = new Bot(this.stage, null);
    }

    /** Builds level {@code level} from the game files (the game's host or GameData's). */
    public static AdvanceSession start(int level, int lives, boolean soundOn) throws IOException {
        Stage s = StageLoader.load(level);
        AdvanceStage.Sound sound = soundOn ? new AdvanceStage.Sound() {
            @Override public void play(int effect) { Extras.sfx(effect); }
        } : null;
        return new AdvanceSession(s, Tuning.unleashed(), lives, sound);
    }

    public AdvanceStage stage() {
        return stage;
    }

    public boolean isPaused() {
        return paused;
    }

    @Override
    public void keyEvent(int keyCode, boolean down) {
        keys.event(keyCode, down);
    }

    /** One update (or a pause-menu step), for tools that drive the session frame by frame. */
    public void tick() {
        int b = keys.poll();
        int pressed = b & ~prevKeys;
        prevKeys = b;
        if (paused) {
            menuInput(pressed);
            return;
        }
        if (pauseRequested) {
            return; // frozen until the game's pause menu is open and closed again
        }
        if ((pressed & Keys.SOFT_RIGHT) != 0 && stage.status() == AdvanceStage.RUNNING) {
            if (gamePauseMenu) {
                pauseRequested = requestWaiting = true;
            } else {
                paused = true;
                menu = 0;
            }
            return;
        }
        if (test != null && stage.frames() == 120) {
            if (test.equals("goal")) {
                unleashed.advance.stage.StageObject g = stage.stage().first(unleashed.advance.stage.StageObject.Kind.GOAL);
                if (g != null) stage.teleport((g.param(0, 0) + g.param(2, 0)) / 2, g.param(3, 0) - 2);
            }
        }
        if ("fail".equals(test) && stage.frames() % 150 == 100) stage.killForTest();
        stage.step(bot != null ? bot.buttons() : b & 0x7F);
        if (stage.status() != AdvanceStage.RUNNING && status == Gameplay.RUNNING) {
            status = stage.status();
        }
    }

    private void menuInput(int pressed) {
        if ((pressed & Keys.MENU_UP) != 0) menu = (menu + 2) % 3;
        if ((pressed & Keys.MENU_DOWN) != 0) menu = (menu + 1) % 3;
        if ((pressed & Keys.SOFT_RIGHT) != 0) {
            paused = false;
            return;
        }
        if ((pressed & Keys.SELECT) != 0) {
            switch (menu) {
                case 0:
                    paused = false;
                    break;
                case 1:
                    stage.restart();
                    paused = false;
                    break;
                default:
                    paused = false;
                    quit = true;
                    status = Gameplay.QUIT;
                    break;
            }
        }
    }

    @Override
    public void frame(Graphics g, int width, int height, long nowMs, int displayFps) {
        int steps;
        if (lastMs < 0 || nowMs - lastMs > 250 || nowMs < lastMs) {
            lastMs = nowMs;
            accUs = 0;
            steps = 1;
            alpha = 256;
        } else if (displayFps >= 55 && displayFps <= 65) {
            steps = 1;
            alpha = 256;
            lastMs = nowMs;
        } else if (displayFps >= 110 && displayFps <= 130) {
            frameToggle ^= 1;
            steps = frameToggle;
            alpha = frameToggle == 1 ? 128 : 256;
            lastMs = nowMs;
        } else {
            accUs += (nowMs - lastMs) * 1000;
            lastMs = nowMs;
            steps = (int) (accUs / 16667);
            accUs -= steps * 16667L;
            if (steps > 4) {
                steps = 4;
                accUs = 0;
            }
            alpha = (int) (accUs * 256 / 16667);
        }
        for (int i = 0; i < steps && status == Gameplay.RUNNING; i++) {
            tick();
        }
        draw(g, width, height, paused || pauseRequested ? 256 : alpha);
    }

    /** Draws without updating. */
    public void draw(Graphics g, int width, int height, int alpha) {
        stage.draw(g, width, height, alpha);
        if (paused) drawPause(g, width, height);
    }

    @Override
    public void redraw(Graphics g, int width, int height) {
        stage.draw(g, width, height, 256);
    }

    private static final String[] MENU = {"RESUME", "RESTART", "QUIT"};

    private void drawPause(Graphics g, int w, int h) {
        g.setClip(0, 0, w, h);
        // dim the view
        int[] row = new int[w];
        java.util.Arrays.fill(row, 0x90000020);
        for (int y = Hud.VIEW_TOP; y < Hud.VIEW_TOP + Hud.VIEW_HEIGHT; y++) g.drawRGB(row, 0, w, 0, y, w, 1, true);
        int cx = w / 2, y0 = 70;
        art.font.setPalette(4);
        art.font.drawString(g, "PAUSE", cx, y0, Graphics.HCENTER);
        for (int i = 0; i < MENU.length; i++) {
            int y = y0 + 26 + i * 22;
            if (i == menu) {
                g.setColor(0x2A6AD0);
                g.fillRect(cx - 50, y - 3, 100, 15);
                g.setColor(0xFFE000);
                g.drawRect(cx - 50, y - 3, 99, 14);
            }
            art.font.setPalette(i == menu ? 1 : 0);
            art.font.drawString(g, MENU[i], cx, y, Graphics.HCENTER);
        }
        art.font.setPalette(0);
    }

    @Override
    public void pause() {
        if (stage.status() == AdvanceStage.RUNNING) {
            if (gamePauseMenu) {
                pauseRequested = requestWaiting = true;
            } else {
                paused = true;
                menu = 0;
            }
        }
        lastMs = -1;
    }

    @Override
    public void useGamePauseMenu(boolean on) {
        gamePauseMenu = on;
    }

    @Override
    public boolean takePauseRequest() {
        boolean r = requestWaiting;
        requestWaiting = false;
        if (r) lastMs = -1;
        return r;
    }

    @Override
    public void resume() {
        pauseRequested = requestWaiting = false;
        paused = false;
        // keys still held count again, but nothing pressed during the menu (its BACK or SELECT)
        prevKeys = keys.poll();
        lastMs = -1;
    }

    @Override
    public void restart() {
        stage.restart();
        resume();
    }

    @Override public int status() { return status; }
    @Override public long timeMs() { return stage.timeMs(); }
    @Override public int rings() { return stage.rings(); }
    @Override public int lives() { return stage.lives(); }
    @Override public int enemies() { return stage.enemies(); }
    @Override public int items() { return stage.items(); }
    @Override public int playerX() { return stage.player().x(); }
    @Override public int playerY() { return stage.player().y(); }

    @Override
    public void dispose() {
        keys.clear();
    }

    /** Buttons now held (for tools). */
    int held() {
        return prevKeys & (Buttons.LEFT | Buttons.RIGHT | Buttons.UP | Buttons.DOWN | Buttons.JUMP | Buttons.BOOST);
    }
}
