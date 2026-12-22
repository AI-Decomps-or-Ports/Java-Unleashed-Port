/**
 * PORT (frame rate): not original code. Smooth display at 60 or 120 frames per second while the
 * game itself keeps running at its original rate. See docs/GAME-CHANGES.md, "Frame rate".
 *
 * <p>The original updates the game and draws it in the same call, once every 62 ms (about 16 times
 * a second): speeds, gravity, timers and most animations count those updates. This class keeps
 * exactly that update (a "tick"), every 62 ms of game time, and in between has the level drawn
 * again with the camera and the actors placed part of the way from where they were after the
 * previous tick to where they are after the latest one. The game's rules never see the frames in
 * between, so it plays as the original: same speeds, jump heights, collisions, timers and sounds.
 * The cost is that what is on screen trails the game by up to one tick (62 ms).
 *
 * <h3>Choosing the rate (for the platform)</h3>
 * <ul>
 * <li>{@link #setTargetFps(int)} with {@link #ORIGINAL} (0, the default), or a display rate such as
 *     30, 60, 90 or 120 (any value from 20 to 240). It can be called from any thread, before the
 *     game starts or while it runs; the game loop applies it before its next frame.</li>
 * <li>Or the system property {@code unleashed.fps} ("original", "60", "120", ...), read once when
 *     the game loop starts, for runners that cannot call into the game's classes.</li>
 * </ul>
 * The game classes are in the default package, so code in a named package (the Android app) calls
 * the setter by reflection: {@code Class.forName("FrameRate").getMethod("setTargetFps",
 * int.class).invoke(null, 60)}.
 *
 * <p>Only level play is drawn in between ticks. Menus, loading, results and dialogs only change on
 * ticks, as in the original, and the loop does not redraw them in between.
 */
public final class FrameRate {
   /** {@link #setTargetFps} value for the original pacing: one update and draw every 62 ms. */
   public static final int ORIGINAL = 0;
   /** The original's time per update, in ms ({@code GameLib.frameDurationMs}). */
   static final int TICK_MS = 62;
   /** Actors or a camera that moved further than this (pixels) in one tick are not interpolated. */
   private static final int SNAP_PIXELS = 64;

   /** True while the loop runs in smooth mode (a target rate is set); read by the game thread. */
   static boolean smooth;
   /** Applied target rate, ORIGINAL or 20..240. */
   private static int targetFps = ORIGINAL;
   /** Rate asked for by {@link #setTargetFps}, -1 when nothing is pending. */
   private static volatile int requestedFps = -1;
   private static boolean propertyRead;

   // Tick schedule, in game-loop milliseconds (unleashed.port.Clock.millis: the system clock on phones).
   private static boolean scheduled;
   private static long lastTickMs;
   private static long nextTickMs;
   // Display frame schedule, in microseconds so 60 and 120 Hz periods stay exact.
   private static long framePeriodUs;
   private static long nextFrameUs;

   // Where things were after the previous tick (captured just before each tick runs).
   static boolean captured;
   private static Actor[] capturedActors = new Actor[32];
   private static int[] capturedX = new int[32];
   private static int[] capturedY = new int[32];
   private static int capturedCount;
   private static int capturedCameraX;
   private static int capturedCameraY;
   private static int[] capturedScroll = new int[4];

   // What an in-between frame changes, saved so it can be put back (see beginInBetween).
   private static Actor[] savedActors = new Actor[32];
   private static int[] savedFields = new int[32 * 4];
   private static int[][] savedParams = new int[32][];
   private static int savedCount;
   private static boolean scrollSaved;
   private static boolean bossEffectsSaved;
   private static Actor savedLinkActor;
   private static int savedLinkX;
   private static int savedLinkY;
   private static int[] savedBossEffects;
   private static int[] savedScroll = new int[4];
   private static int[] scrollScratch = new int[4];

   private FrameRate() {
   }

   /**
    * Sets the display rate: {@link #ORIGINAL} (0) for the original pacing, or 20 to 240 frames per
    * second (out-of-range values are clamped). Safe from any thread; applied at the next frame.
    */
   public static void setTargetFps(int fps) {
      requestedFps = normalize(fps);
   }

   /** The rate in use: {@link #ORIGINAL} or frames per second. */
   public static int getTargetFps() {
      int pending = requestedFps;
      return pending >= 0 ? pending : targetFps;
   }

   private static int normalize(int fps) {
      if (fps <= ORIGINAL) {
         return ORIGINAL;
      }
      return fps < 20 ? 20 : (fps > 240 ? 240 : fps);
   }

   /** Called by the game loop before each frame: applies the property (once) and any new rate. */
   static void applyRequested(long nowMs) {
      if (!propertyRead) {
         propertyRead = true;
         if (requestedFps < 0) {
            String value = null;
            try {
               value = System.getProperty("unleashed.fps");
            } catch (Exception e) {
            }
            if (value != null && !value.equals("original")) {
               try {
                  requestedFps = normalize(Integer.parseInt(value.trim()));
               } catch (Exception e) {
               }
            }
         }
      }
      int pending = requestedFps;
      if (pending >= 0) {
         requestedFps = -1;
         targetFps = pending;
         smooth = pending != ORIGINAL;
         if (smooth) {
            framePeriodUs = 1000000L / pending;
         }
         scheduled = false;
         captured = false;
      }
      if (smooth && !scheduled) {
         scheduled = true;
         lastTickMs = nowMs - TICK_MS;
         nextTickMs = nowMs;
         nextFrameUs = nowMs * 1000L;
      }
   }

   /** Smooth mode: true when the next game update is due at {@code nowMs}. */
   static boolean tickDue(long nowMs) {
      return nowMs >= nextTickMs;
   }

   /**
    * Smooth mode: a game update runs now. Returns the frame time to give it: the original's 62 ms,
    * or, after the loop fell more than a tick behind (a stall, a resume), {@code measuredMs} (the
    * time since the previous update, as the original measures it), and the schedule restarts.
    */
   static int beginTick(long nowMs, int measuredMs) {
      if (nowMs - nextTickMs >= TICK_MS) {
         lastTickMs = nowMs;
         nextTickMs = nowMs + TICK_MS;
         return measuredMs;
      }
      lastTickMs = nextTickMs;
      nextTickMs += TICK_MS;
      return TICK_MS;
   }

   /** Smooth mode: how far {@code nowMs} is from the latest update to the next, 0..256. */
   static int alpha(long nowMs) {
      long since = nowMs - lastTickMs;
      if (since <= 0) {
         return 0;
      }
      if (since >= TICK_MS) {
         return 256;
      }
      return (int)(since * 256 / TICK_MS);
   }

   /**
    * Smooth mode: how long the loop sleeps after a frame. With in-between frames it wakes for the
    * next display frame; otherwise (menus) for the next update.
    */
   static long sleepMs(long nowMs, boolean drawingInBetween) {
      long nowUs = nowMs * 1000L;
      nextFrameUs += framePeriodUs;
      if (nextFrameUs < nowUs - framePeriodUs) {
         nextFrameUs = nowUs;
      }
      long wakeMs = drawingInBetween ? (nextFrameUs + 999L) / 1000L : nextTickMs;
      if (!drawingInBetween) {
         nextFrameUs = nextTickMs * 1000L;
      }
      long sleep = wakeMs - nowMs;
      return sleep < 1L ? 1L : sleep;
   }

   /**
    * Records where the drawn actors and the camera are, just before an update. {@code actors} null
    * means the level is not being played (nothing to interpolate after this update).
    */
   static void capture(Actor[] actors, int count, int cameraX, int cameraY) {
      if (actors == null) {
         captured = false;
         return;
      }
      if (capturedActors.length < count) {
         capturedActors = new Actor[count + 16];
         capturedX = new int[count + 16];
         capturedY = new int[count + 16];
      }
      for (int i = 0; i < count; i++) {
         Actor actor = actors[i];
         capturedActors[i] = actor;
         capturedX[i] = actor.xFixed;
         capturedY[i] = actor.yFixed;
      }
      for (int i = count; i < capturedCount; i++) {
         capturedActors[i] = null;
      }
      capturedCount = count;
      capturedCameraX = cameraX;
      capturedCameraY = cameraY;
      Entity.saveLayerScroll(capturedScroll);
      captured = true;
   }

   /** Interpolates an int between its captured value and {@code current}; snaps after a jump. */
   static int lerp(int previous, int current, int alpha, int snapDistance) {
      int delta = current - previous;
      if (delta > snapDistance || delta < -snapDistance) {
         return current;
      }
      return previous + ((delta * alpha + 128) >> 8);
   }

   static int cameraX(int current, int alpha) {
      return lerp(capturedCameraX, current, alpha, SNAP_PIXELS);
   }

   static int cameraY(int current, int alpha) {
      return lerp(capturedCameraY, current, alpha, SNAP_PIXELS);
   }

   /**
    * Before an in-between frame: saves everything drawing the actors can change (screen positions,
    * params, the boss effect table, the layer scroll), then moves the drawn actors and the layer
    * scroll part of the way ({@code alpha}/256) from their captured places to the current ones.
    * {@link #endInBetween} puts everything back.
    */
   static void beginInBetween(Actor[] actors, int count, int alpha) {
      // Each part is marked saved as soon as it is, so endInBetween can undo a partial run.
      savedCount = 0;
      savedLinkActor = null;
      bossEffectsSaved = false;
      scrollSaved = false;
      if (savedActors.length < count) {
         savedActors = new Actor[count + 16];
         savedFields = new int[(count + 16) * 4];
         int[][] params = new int[count + 16][];
         System.arraycopy(savedParams, 0, params, 0, savedParams.length);
         savedParams = params;
      }
      int hint = 0;
      int snapFixed = SNAP_PIXELS << 8;
      for (int i = 0; i < count; i++) {
         Actor actor = actors[i];
         savedActors[i] = actor;
         int field = i << 2;
         savedFields[field] = actor.xFixed;
         savedFields[field + 1] = actor.yFixed;
         savedFields[field + 2] = actor.posX;
         savedFields[field + 3] = actor.posY;
         int[] params = actor.params;
         if (params != null) {
            if (savedParams[i] == null || savedParams[i].length < params.length) {
               savedParams[i] = new int[params.length];
            }
            System.arraycopy(params, 0, savedParams[i], 0, params.length);
         }
         savedCount = i + 1;
         // Find the actor among the captured ones (the lists usually keep their order).
         int found = -1;
         for (int n = 0; n < capturedCount; n++) {
            int index = hint + n;
            if (index >= capturedCount) {
               index -= capturedCount;
            }
            if (capturedActors[index] == actor) {
               found = index;
               break;
            }
         }
         if (found >= 0) {
            hint = found + 1;
            actor.xFixed = lerp(capturedX[found], actor.xFixed, alpha, snapFixed);
            actor.yFixed = lerp(capturedY[found], actor.yFixed, alpha, snapFixed);
         }
      }
      // The player's drawing also positions the rope actor (playerLinkActor).
      savedLinkActor = Actor.playerLinkActor;
      if (savedLinkActor != null) {
         savedLinkX = savedLinkActor.posX;
         savedLinkY = savedLinkActor.posY;
      }
      int[] effects = Actor.bossEffectData;
      if (effects != null) {
         if (savedBossEffects == null || savedBossEffects.length < effects.length) {
            savedBossEffects = new int[effects.length];
         }
         System.arraycopy(effects, 0, savedBossEffects, 0, effects.length);
         bossEffectsSaved = true;
      }
      Entity.saveLayerScroll(savedScroll);
      scrollSaved = true;
      for (int i = 0; i < 4; i++) {
         scrollScratch[i] = lerp(capturedScroll[i], savedScroll[i], alpha, SNAP_PIXELS);
      }
      Entity.restoreLayerScroll(scrollScratch);
   }

   /**
    * The layer scroll of the update while a frame between two updates is drawn ({@code i}: layer x 2, + 1 for
    * y; see Entity.saveLayerScroll), else {@code drawn} (the scroll being drawn is the update's own). For
    * what is placed from a camera of the update's (Entity.stages125BackgroundAt).
    */
   static int updateScroll(int i, int drawn) {
      return scrollSaved ? savedScroll[i] : drawn;
   }

   /** After an in-between frame: puts back everything {@link #beginInBetween} saved. */
   static void endInBetween() {
      if (scrollSaved) {
         Entity.restoreLayerScroll(savedScroll);
         scrollSaved = false;
      }
      int[] effects = Actor.bossEffectData;
      if (bossEffectsSaved && effects != null && savedBossEffects.length >= effects.length) {
         System.arraycopy(savedBossEffects, 0, effects, 0, effects.length);
      }
      bossEffectsSaved = false;
      if (savedLinkActor != null) {
         savedLinkActor.posX = savedLinkX;
         savedLinkActor.posY = savedLinkY;
         savedLinkActor = null;
      }
      for (int i = savedCount - 1; i >= 0; i--) {
         Actor actor = savedActors[i];
         int field = i << 2;
         actor.xFixed = savedFields[field];
         actor.yFixed = savedFields[field + 1];
         actor.posX = savedFields[field + 2];
         actor.posY = savedFields[field + 3];
         if (actor.params != null && savedParams[i] != null && savedParams[i].length >= actor.params.length) {
            System.arraycopy(savedParams[i], 0, actor.params, 0, actor.params.length);
         }
         savedActors[i] = null;
      }
      savedCount = 0;
   }
}
