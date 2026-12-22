import unleashed.port.StageStatus;

/**
 * PORT (status): not original code. Fills {@link StageStatus} for the platform's second screen
 * after each game update, only while the platform has set {@link StageStatus#listener}. Reads the
 * game's state and never changes it. See docs/GAME-CHANGES.md, "Status for the second screen".
 */
final class StatusReport {
   private static final StageStatus status = new StageStatus();
   private static byte[] lastCollision;
   private static int lastTitleTextId = -1;

   private StatusReport() {
   }

   /**
    * Called by Game.onFrame after the update, with Game's private values passed in: the state,
    * the level, its title text (-1 for none), the level clock, and the collision map and its size
    * in tiles.
    */
   static void report(int gameState, int levelIndex, int titleTextId, long levelElapsedMs, byte[] collision,
         int widthTiles, int heightTiles) {
      StageStatus.Listener l = StageStatus.listener;
      if (l == null) {
         return;
      }
      StageStatus s = status;
      Player p = Actor.player;
      s.active = (gameState == Game.STATE_LEVEL || gameState == Game.STATE_PAUSE_MENU)
         && p != null && collision != null && widthTiles > 0 && heightTiles > 0;
      s.stageIndex = levelIndex;
      if (titleTextId != lastTitleTextId) {
         lastTitleTextId = titleTextId;
         s.stageName = titleTextId >= 0 ? GameLib.getText(titleTextId) : null;
      }
      s.timeMs = levelElapsedMs;
      if (p != null) {
         s.rings = p.params[Player.P_RINGS];
         s.lives = p.params[Player.P_LIVES];
         s.playerX = p.xFixed >> 8;
         s.playerY = p.yFixed >> 8;
      }
      if (collision != lastCollision) {
         lastCollision = collision;
         s.collisionSerial++;
      }
      s.collision = collision;
      s.collisionWidth = widthTiles;
      s.collisionHeight = heightTiles;
      s.stageWidth = widthTiles << 4;
      s.stageHeight = heightTiles << 4;
      l.onStageStatus(s);
   }
}
