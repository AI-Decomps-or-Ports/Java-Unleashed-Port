package unleashed.port;

/**
 * PORT: what the platform's on-screen controls need to know about the game, filled by the game
 * after each update (game/Game.onFrame, docs/GAME-CHANGES.md). Read only by the platform.
 */
public final class TouchHints {
    private TouchHints() {
    }

    /**
     * True while the Werehog is being played (a night stage in play, not in menus or the pause menu):
     * the touch controls then also show the Werehog's 1 and 3 (jump left / right).
     */
    public static volatile boolean werehogInPlay;
}
