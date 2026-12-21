package unleashed.advance.game;

import unleashed.port.Gameplay;

/**
 * Starts Advance day stages for the game's hooks; found by name by {@link Gameplay#factory()}.
 * A stage that cannot be built (missing files, a loader error) gives null, and the game then
 * plays that stage on the Classic engine.
 */
public final class AdvanceFactory implements Gameplay.Factory {
    public AdvanceFactory() {}

    @Override
    public Gameplay.DayStage start(int levelIndex, int lives, boolean timeAttack, boolean soundOn) {
        try {
            AdvanceSession s = AdvanceSession.start(levelIndex, lives, soundOn);
            if (timeAttack) s.stage().setTimeAttack(Gameplay.timeAttackBestMs, Gameplay.timeAttackBestText);
            return s;
        } catch (Exception | LinkageError e) {
            e.printStackTrace();
            return null;
        }
    }
}
