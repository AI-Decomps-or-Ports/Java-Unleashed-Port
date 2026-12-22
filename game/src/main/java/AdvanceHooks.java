import javax.microedition.lcdui.Graphics;
import unleashed.port.Gameplay;

/**
 * PORT (advance): not original code. Runs the day stages on the Advance engine when
 * {@link Gameplay#advance} is on (docs/ADVANCE.md; the hooks are listed in docs/GAME-CHANGES.md,
 * "Advance mode"). With the switch off, or for night stages and bosses, every method here does
 * nothing and the game plays exactly as before.
 *
 * <p>How it fits: the original still loads the level as usual (its music, HUD sprites, results and
 * save code stay in charge). When level play starts on a day stage, a {@link Gameplay.DayStage} is
 * started; while it runs, the original's level update is skipped and the frames are the Advance
 * stage's. Its time, rings and lives are copied into the original's player every update, so the
 * results screen, the second screen's status (StatusReport) and the saves see them. When the
 * Advance stage is cleared or failed, the original's own onLevelCompleted / onLevelFailed carry
 * on (results, emeralds, story order, Time Attack records).
 *
 * <p>Timing: Advance runs 60 updates a second, so during an Advance stage the loop is put in
 * smooth mode (FrameRate) at 60 frames a second if the player chose the original pacing, and the
 * Advance stage draws every display frame (the game's own in-between frames).
 */
final class AdvanceHooks {
   private static Gameplay.DayStage stage;
   private static boolean finished;
   /** The frame rate to put back when the stage ends (-1: none changed). */
   private static int savedFps = -1;

   private AdvanceHooks() {
   }

   /** True while an Advance stage is being played or shown (behind the results). */
   static boolean active() {
      return stage != null;
   }

   /**
    * Level play begins (Game.runLevelPhase, PHASE_ENTER). Starts the Advance stage for a day stage
    * in Advance mode; otherwise makes sure no old one is left.
    */
   static void onLevelEnter(int levelIndex, boolean timeAttack, int lives, boolean soundOn) {
      if (stage != null && !finished && stage.status() == Gameplay.RUNNING) {
         stage.resume(); // back in level play from somewhere else (the game's pause menu): carry on
         return;
      }
      release();
      if (!Gameplay.advance || !Gameplay.isDayStage(levelIndex)) {
         return;
      }
      Gameplay.Factory f = Gameplay.factory();
      if (f == null) {
         return;
      }
      // the Extras best-time banner of an Advance stage reads the game's own Time Attack records
      Gameplay.timeAttackBestMs = timeAttack ? Game.extrasBestTime(levelIndex) : 0;
      Gameplay.timeAttackBestText = timeAttack ? Game.extrasFormatTime(Gameplay.timeAttackBestMs) : null;
      try {
         stage = f.start(levelIndex, lives, timeAttack, soundOn);
      } catch (RuntimeException e) {
         e.printStackTrace();
         stage = null;
      }
      finished = false;
      if (stage != null) {
         // PORT (settings in game): MENUS: NEW pauses with the game's restyled pause menu, not the stage's overlay
         stage.useGamePauseMenu(unleashed.port.InGameSettings.enabled);
      }
      if (stage != null && FrameRate.getTargetFps() == FrameRate.ORIGINAL) {
         savedFps = FrameRate.ORIGINAL;
         FrameRate.setTargetFps(60);
      }
   }

   /**
    * Game.runLevelPhase, PHASE_UPDATE (one original update, every 62 ms). Returns true when the
    * Advance stage handles level play (the original's update is then skipped). Copies the
    * stage's numbers into the game, and hands a finished stage to the original's results.
    */
   static boolean levelUpdate() {
      if (stage == null) {
         return false;
      }
      if (finished) {
         return true;
      }
      if (GameLib.justResumed) {
         stage.pause();
      }
      if (stage.takePauseRequest()) {
         // MENUS: NEW: the stage froze for the game's own pause menu (only asked when that is on)
         Game.advanceMirror(stage.timeMs(), stage.rings(), stage.lives(), stage.playerX(), stage.playerY());
         Game.advanceOpenPauseMenu();
         return true;
      }
      Game.advanceMirror(stage.timeMs(), stage.rings(), stage.lives(), stage.playerX(), stage.playerY());
      switch (stage.status()) {
         case Gameplay.CLEARED:
            finished = true;
            Game.advanceScore(stage.enemies(), stage.items());
            Game.onLevelCompleted();
            break;
         case Gameplay.FAILED:
            finished = true;
            Game.advanceMirror(stage.timeMs(), stage.rings(), 0, stage.playerX(), stage.playerY());
            Game.onLevelFailed();
            break;
         case Gameplay.QUIT:
            finished = true;
            Game.advanceQuitToMenu();
            break;
         default:
            break;
      }
      return true;
   }

   /**
    * Game.drawLevelAndHud: draws the Advance stage instead of the original level. In level play
    * in smooth mode it draws nothing, as the in-between frame that follows at once does it.
    */
   static boolean drawLevel(Graphics g) {
      if (stage == null) {
         return false;
      }
      if (Game.advanceInLevelPlay() && !finished) {
         if (!FrameRate.smooth) {
            stage.frame(g, GameLib.getScreenWidth(), GameLib.getScreenHeight(), unleashed.port.Clock.millis(), 16); // PORT (clock)
         }
         return true;
      }
      stage.redraw(g, GameLib.getScreenWidth(), GameLib.getScreenHeight());
      return true;
   }

   /** Game.drawsInBetween: the Advance stage draws every display frame during level play. */
   static boolean drawsInBetween() {
      return stage != null && !finished && Game.advanceInLevelPlay();
   }

   /** Game.drawInBetween: one display frame of the Advance stage. */
   static boolean drawInBetween(Graphics g) {
      if (!drawsInBetween()) {
         return false;
      }
      stage.frame(g, GameLib.getScreenWidth(), GameLib.getScreenHeight(), unleashed.port.Clock.millis(), FrameRate.getTargetFps()); // PORT (clock)
      return true;
   }

   /** Game.keyPressed / keyReleased: the Advance stage reads the keys itself. */
   static void key(int keyCode, boolean down) {
      Gameplay.DayStage s = stage;
      if (s != null) {
         s.keyEvent(keyCode, down);
      }
   }

   /**
    * The game's pause menu (MENUS: NEW) chose RESTART during an Advance stage: the stage starts again.
    * Returns false when no Advance stage is playing (the original restart is all there is).
    */
   static boolean restartFromPauseMenu() {
      if (stage == null || finished) {
         return false;
      }
      stage.restart();
      return true;
   }

   /** The level is unloaded, or another level begins: the Advance stage is done. */
   static void release() {
      if (stage != null) {
         stage.dispose();
         stage = null;
      }
      finished = false;
      if (savedFps >= 0) {
         FrameRate.setTargetFps(savedFps);
         savedFps = -1;
      }
   }
}
