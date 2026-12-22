import java.io.InputStream;
import java.util.Hashtable;
import java.util.Random;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.midlet.MIDlet;

/**
 * The game's library base class: the full-screen canvas and its game loop thread, key state,
 * fixed-point trigonometry, resource packs (the numbered files in the jar), the string table and
 * the localized texts, plus thin wrappers over {@link Graphics}. {@link Game} extends it.
 */
public abstract class GameLib extends Canvas implements Runnable {
   /** {@code runState}: the game loop is stopped or must stop. */
   private static final int RUN_STOPPED = -1;
   /** {@code runState}: the game loop is running. */
   private static final int RUN_RUNNING = 0;
   /** Number of game keys (the size of the key state arrays). */
   private static final int GAME_KEY_COUNT = 20;
   /** Largest held-frame count stored for a key. */
   private static final int KEY_HELD_MAX = 126;
   /** Game key: up (also the 2 key). */
   private static final int GAME_KEY_UP = 1;
   /** Game key: down (also the 8 key). */
   private static final int GAME_KEY_DOWN = 2;
   /** Game key: left (also the 4 key). */
   private static final int GAME_KEY_LEFT = 3;
   /** Game key: right (also the 6 key). */
   private static final int GAME_KEY_RIGHT = 4;
   /** Game key: fire / select (also the 5 key). */
   private static final int GAME_KEY_FIRE = 5;
   /** Game key: the 0 key. The digit keys are 6 + digit; 2, 4, 5, 6 and 8 map to the directions. */
   private static final int GAME_KEY_NUM0 = 6;
   /** Game key: the 1 key. */
   private static final int GAME_KEY_NUM1 = 7;
   /** Game key: the 3 key. */
   private static final int GAME_KEY_NUM3 = 9;
   /** Game key: the 7 key. */
   private static final int GAME_KEY_NUM7 = 13;
   /** Game key: the 9 key. */
   private static final int GAME_KEY_NUM9 = 15;
   /** Game key: the * key. */
   private static final int GAME_KEY_STAR = 16;
   /** Game key: the # key. */
   private static final int GAME_KEY_POUND = 17;
   /** Game key: the left soft key. Keys from here on are released automatically after one frame. */
   private static final int GAME_KEY_SOFT_LEFT = 18;
   /** Game key: the right soft key. */
   private static final int GAME_KEY_SOFT_RIGHT = 19;
   /** Key code -1, sign dropped: up on Motorola phones. */
   private static final int KEYCODE_UP = 1;
   /** Key code -6, sign dropped: down on Motorola phones. */
   private static final int KEYCODE_DOWN = 6;
   /** Key code -2, sign dropped: left on Motorola phones. */
   private static final int KEYCODE_LEFT = 2;
   /** Key code -5, sign dropped: right on Motorola phones. */
   private static final int KEYCODE_RIGHT = 5;
   /** Key code -20, sign dropped: select on Motorola phones. */
   private static final int KEYCODE_SELECT = 20;
   /** Key code -21, sign dropped: left soft key on Motorola phones. */
   private static final int KEYCODE_SOFT_LEFT = 21;
   /** Key code -22, sign dropped: right soft key on Motorola phones. */
   private static final int KEYCODE_SOFT_RIGHT = 22;
   /** Packed array type: byte elements. */
   private static final int ARRAY_BYTE = 0;
   /** Packed array type: short elements. */
   private static final int ARRAY_SHORT = 1;
   /** Packed array type: int elements. */
   private static final int ARRAY_INT = 2;
   /** Packed array header bit: the length is a short, not a byte. */
   private static final int ARRAY_LONG_LENGTH = 8;
   /** Packed array header: the low 3 bits give the type (ARRAY_BYTE, ARRAY_SHORT, ARRAY_INT, or 4 and up for an array of arrays). */
   private static final int ARRAY_TYPE_MASK = 7;
   /** Packed array of arrays: the low 2 bits of the type give the element type (ARRAY_BYTE, ARRAY_SHORT, else int). */
   private static final int ARRAY_ELEMENT_TYPE_MASK = 3;
   /** Packed array header: the size code is stored above this many bits. */
   private static final int ARRAY_SIZE_SHIFT = 4;
   /** Packed array size code: elements are stored as bytes. */
   private static final int ARRAY_STORED_BYTES = 0;
   /**
    * Packed array size code: elements are stored as shorts. A short array stores shorts for any
    * code but ARRAY_STORED_BYTES; an int array stores ints for codes above this one.
    */
   private static final int ARRAY_STORED_SHORTS = 1;
   /** Packed array of arrays size code: two-dimensional (any other code: three-dimensional). */
   private static final int ARRAY_NESTED_2D = 2;
   /** Language index (getLanguageCode): EN. */
   static final int LANGUAGE_EN = 0;
   /** Language index (getLanguageCode): DE. */
   private static final int LANGUAGE_DE = 1;
   /** Language index (getLanguageCode): FR. */
   private static final int LANGUAGE_FR = 2;
   /** Language index (getLanguageCode): IT. */
   private static final int LANGUAGE_IT = 3;
   /** Language index (getLanguageCode): ES. */
   private static final int LANGUAGE_ES = 4;
   /** Language index (getLanguageCode): BR. */
   private static final int LANGUAGE_BR = 5;
   /** Language index (getLanguageCode): PT. */
   private static final int LANGUAGE_PT = 6;
   /** Language index (getLanguageCode): JP. */
   private static final int LANGUAGE_JP = 7;
   /** Language index (getLanguageCode): CN. */
   private static final int LANGUAGE_CN = 8;
   /** Language index (getLanguageCode): KR. */
   private static final int LANGUAGE_KR = 9;
   /** Language index (getLanguageCode): RU. */
   private static final int LANGUAGE_RU = 10;
   /** Language index (getLanguageCode): TR. */
   private static final int LANGUAGE_TR = 11;
   /** Language index (getLanguageCode): PL. */
   private static final int LANGUAGE_PL = 12;
   /** Language index (getLanguageCode): CZ. */
   private static final int LANGUAGE_CZ = 13;

   public static Graphics graphics = null;
   private static Graphics paintGraphics = null;
   static boolean paused;
   private static int runState;
   private static long frameStartTime;
   private static long lastPaintTime;
   static boolean justResumed;
   private static int screenWidth = 0;
   private static int screenHeight = 0;
   private static Display display;
   private static boolean frameInProgress;
   static MIDlet midlet;
   private static int frameDurationMs = 62;
   private long lastFrameTime;
   private Image backBuffer = null;
   private Graphics backBufferGraphics = null;
   static int frameDeltaMs;
   private static long lastUpdateTime;
   private static int totalElapsedMs;
   static int frameCount;
   static GameLib instance;
   private static byte[] keysThisFrame;
   private static byte[] keysLive;
   private static int unusedMinus9999 = -9999;
   private static Hashtable keyCodeToKey;
   private static Hashtable dpadKeyCodeToKey;
   private static int atanTableSize = 256;
   private static Random random;
   private static int[] sinTable;
   private static int[] atanTable;
   private static int angleUnits = 256;
   // ORIGINAL BEHAVIOR: set in the static initializer, not a compile-time constant, so reads stay field reads.
   static final int ANGLE_90;
   static {
       ANGLE_90 = degreesToAngle(90);
   }

   // ORIGINAL BEHAVIOR: set in the static initializer, not a compile-time constant, so reads stay field reads.
   static final int ANGLE_180;
   static {
       ANGLE_180 = degreesToAngle(180);
   }

   private static int ANGLE_270 = degreesToAngle(270);
   private static int ANGLE_360 = degreesToAngle(360);
   private static int FIXED_PI = 804;
   private static String packName;
   private static InputStream packStream;
   /** PORT (stages125): the selected pack is served by unleashed.stages125.Stages125 (never true otherwise). */
   private static boolean packVirtual;
   private static int packPosition;
   private static short packEntryCount;
   private static int[] packEntryOffsets;
   private static short packFileCount;
   private static short[] packFileFirstEntry;
   private static int packCurrentFile;
   static int packEntryFlags;
   private static boolean packFlag;
   private static byte[] skipBuffer;
   private static byte[][] stringTable;
   private static int arrayReadCount = 0;
   private static int textCount;
   private static String textEncoding = "UTF-8";
   private static byte[] textData;
   private static int[] textOffsets;
   private static String[] textCache;
   private static String LANG_EN = "EN";
   private static String LANG_DE = "DE";
   private static String LANG_FR = "FR";
   private static String LANG_IT = "IT";
   private static String LANG_ES = "ES";
   private static String LANG_BR = "BR";
   private static String LANG_PT = "PT";
   private static String LANG_JP = "JP";
   private static String LANG_CN = "CN";
   private static String LANG_KR = "KR";
   private static String LANG_RU = "RU";
   private static String LANG_TR = "TR";
   private static String LANG_PL = "PL";
   private static String LANG_CZ = "CZ";

   /** Runs one frame of the game: update and draw into {@link #graphics}. Called from {@link #paint}. */
   abstract void onFrame();

   /**
    * Makes the canvas current and full screen and sets up the default key-code-to-game-key
    * tables. {@code midletObject} is the {@link MIDlet}, {@code displayObject} its
    * {@link Display}.
    */
   public GameLib(Object midletObject, Object displayObject) {
      instance = this;
      runState = RUN_STOPPED;
      frameInProgress = true;
      midlet = (MIDlet)midletObject;
      display = (Display)displayObject;
      this.showFullScreen();
      dpadKeyCodeToKey = new Hashtable();
      (keyCodeToKey = new Hashtable()).put(new Integer(KEY_NUM0), new Integer(GAME_KEY_NUM0));
      keyCodeToKey.put(new Integer(KEY_NUM1), new Integer(GAME_KEY_NUM1));
      keyCodeToKey.put(new Integer(KEY_NUM2), new Integer(GAME_KEY_UP));
      keyCodeToKey.put(new Integer(KEY_NUM3), new Integer(GAME_KEY_NUM3));
      keyCodeToKey.put(new Integer(KEY_NUM4), new Integer(GAME_KEY_LEFT));
      keyCodeToKey.put(new Integer(KEY_NUM5), new Integer(GAME_KEY_FIRE));
      keyCodeToKey.put(new Integer(KEY_NUM6), new Integer(GAME_KEY_RIGHT));
      keyCodeToKey.put(new Integer(KEY_NUM7), new Integer(GAME_KEY_NUM7));
      keyCodeToKey.put(new Integer(KEY_NUM8), new Integer(GAME_KEY_DOWN));
      keyCodeToKey.put(new Integer(KEY_NUM9), new Integer(GAME_KEY_NUM9));
      keyCodeToKey.put(new Integer(KEY_POUND), new Integer(GAME_KEY_POUND));
      keyCodeToKey.put(new Integer(KEY_STAR), new Integer(GAME_KEY_STAR));
      keyCodeToKey.put(new Integer(KEYCODE_SOFT_LEFT), new Integer(GAME_KEY_SOFT_LEFT));
      keyCodeToKey.put(new Integer(KEYCODE_SOFT_RIGHT), new Integer(GAME_KEY_SOFT_RIGHT));
      dpadKeyCodeToKey.put(new Integer(KEYCODE_SELECT), new Integer(GAME_KEY_FIRE));
      dpadKeyCodeToKey.put(new Integer(KEYCODE_UP), new Integer(GAME_KEY_UP));
      dpadKeyCodeToKey.put(new Integer(KEYCODE_DOWN), new Integer(GAME_KEY_DOWN));
      dpadKeyCodeToKey.put(new Integer(KEYCODE_LEFT), new Integer(GAME_KEY_LEFT));
      dpadKeyCodeToKey.put(new Integer(KEYCODE_RIGHT), new Integer(GAME_KEY_RIGHT));
      lastUpdateTime = unleashed.port.Clock.millis(); // PORT (clock)
      this.lastFrameTime = lastUpdateTime;
   }

   /** Widescreen: the original screen width, and the narrowest the port allows. */
   static final int BASE_SCREEN_WIDTH = 176;
   /** Widescreen: the widest screen the port allows (about 2.4:1 at 220 lines). */
   static final int MAX_SCREEN_WIDTH = 528;

   /**
    * Widescreen: the screen width to use for a canvas {@code width} pixels wide: 176 for 0 or
    * less (size not known), otherwise the width kept within 176 to MAX_SCREEN_WIDTH.
    */
   static int chooseScreenWidth(int width) {
      if (width <= 0) {
         return BASE_SCREEN_WIDTH;
      }
      return Math.min(Math.max(width, BASE_SCREEN_WIDTH), MAX_SCREEN_WIDTH);
   }

   /**
    * Starts the game loop thread (once): fixes the screen size, makes the key
    * arrays and seeds the random generator with the time. The original fixed the size at
    * 176 x 220; for widescreen the width comes from the canvas (176 to MAX_SCREEN_WIDTH) and the
    * height stays 220.
    */
   protected final void startGameLoop() {
      if (runState >= RUN_RUNNING) {
          return;
      }
      screenWidth = chooseScreenWidth(this.getWidth());
      screenHeight = 220;
      keysThisFrame = new byte[GAME_KEY_COUNT];
      keysLive = new byte[GAME_KEY_COUNT];
      long now = unleashed.port.Clock.millis(); // PORT (clock)
      if (random == null) {
            random = new Random(now);
         } else {
            random.setSeed(now);
         }
      runState = RUN_RUNNING;
      new Thread(this).start();
   }

   /** Pauses the game loop (frames stop running until {@link #resume()}). */
   protected static void pause() {
      paused = true;
   }

   /**
    * Leaves the paused state: resets the frame timers, makes the canvas current again, clears
    * all keys and sets {@link #justResumed} for one frame so the game redraws everything.
    */
   protected final void resume() {
      if (paused) {
         long now;
         frameStartTime = now = unleashed.port.Clock.millis(); // PORT (clock)
         lastUpdateTime = now;
         this.lastFrameTime = now;
         paused = false;
         this.showFullScreen();
         justResumed = true;
         this.repaint();
         if (keysThisFrame != null && keysLive != null) {
            for (int key = 0; key < GAME_KEY_COUNT; key++) {
               keysThisFrame[key] = 0;
               keysLive[key] = 0;
            }
         }
      }
   }

   /** Called by the system when the canvas is hidden (a call, another app): pauses. */
   public void hideNotify() {
      paused = true;
   }

   /** Called by the system when the canvas is shown again: resumes. */
   public void showNotify() {
      this.resume();
   }

   /**
    * Called by the system when the canvas size changes. The original recorded the new size; for
    * widescreen the size chosen in startGameLoop stays (the level view, tile buffers and actor
    * lists are sized from it), so this does nothing.
    */
   public void sizeChanged(int width, int height) {
   }

   /** Makes this canvas the current displayable, in full-screen mode. */
   private void showFullScreen() {
      if (display.getCurrent() != this) {
         display.setCurrent(this);
      }

      this.setFullScreenMode(true);
   }

   /** Asks the game loop to stop; the MIDlet then exits. */
   protected static void requestExit() {
      runState = RUN_STOPPED;
   }

   /**
    * The game loop thread: while running, repaints (which runs one frame) and sleeps for what
    * is left of the frame time ({@code frameDurationMs}); when it ends, shuts down.
    */
   public void run() {
      try {
         this.showFullScreen();
         frameInProgress = false;

         while (runState >= RUN_RUNNING) {
            // PORT (frame rate): smooth mode paces display frames itself (see FrameRate).
            FrameRate.applyRequested(unleashed.port.Clock.millis()); // PORT (clock)
            if (FrameRate.smooth && !paused) {
               this.runSmoothFrame();
            } else if (!paused) {
               this.repaint();
               this.serviceRepaints();
               long now = unleashed.port.Clock.millis(); // PORT (clock)
               this.lastFrameTime = Math.min(this.lastFrameTime, now);

               try {
                  unleashed.port.Clock.sleep(Math.max(1L, frameDurationMs - (now - this.lastFrameTime))); // PORT (clock)
               } catch (Exception e) {
               }

               this.lastFrameTime = unleashed.port.Clock.millis(); // PORT (clock)
            } else {
               this.lastFrameTime = Math.min(this.lastFrameTime, unleashed.port.Clock.millis()); // PORT (clock)

               try {
                  unleashed.port.Clock.sleep(1L); // PORT (clock)
               } catch (Exception e) {
               }
            }
         }
      } catch (Exception e) {
         runState = RUN_STOPPED;
      }

      this.shutdown();
   }

   /**
    * PORT (frame rate): one pass of the loop in smooth mode. Repaints when a game update is due or
    * the game draws frames in between updates (paintFrame decides which), then sleeps until the
    * next display frame, or the next update when nothing is drawn in between.
    */
   private void runSmoothFrame() {
      if (FrameRate.tickDue(unleashed.port.Clock.millis()) || this.drawsInBetween()) { // PORT (clock)
         this.repaint();
         this.serviceRepaints();
      }

      try {
         unleashed.port.Clock.sleep(FrameRate.sleepMs(unleashed.port.Clock.millis(), this.drawsInBetween())); // PORT (clock)
      } catch (Exception e) {
      }

      this.lastFrameTime = unleashed.port.Clock.millis(); // PORT (clock)
   }

   /** PORT (frame rate): true while the game draws frames between its updates (Game overrides). */
   boolean drawsInBetween() {
      return false;
   }

   /**
    * PORT (frame rate): draws a frame between game updates, {@code alpha}/256 of the way from the
    * previous update to the latest one, without changing the game (Game overrides).
    */
   void drawInBetween(int alpha) {
   }

   /**
    * PORT (frame rate): drawInBetween for now. A failure there only loses that frame (the game's
    * state is put back by drawInBetween itself), so it does not stop the game.
    */
   private void drawInBetweenNow() {
      try {
         this.drawInBetween(FrameRate.alpha(unleashed.port.Clock.millis())); // PORT (clock)
      } catch (Exception e) {
      }
   }

   /** Releases the input and text buffers and ends the MIDlet. Inlined by the original's optimizer. */
   private void shutdown() {
      ignoreArgument(this);
      keysThisFrame = null;
      keysLive = null;
      stringTable = null;
      System.gc();
      midlet.notifyDestroyed();
   }

   /**
    * MATCHING AID (not original code): does nothing. Gameloft's optimizer kept the unused
    * parameters here, but our ProGuard replay would delete them; passing them to this method keeps
    * them, so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static void ignoreArgument(Object argument) {
   }

   /** Called by the system to draw the canvas: runs one game frame into {@code g}. */
   public void paint(Graphics g) {
      this.paintFrame(g);
   }

   /** Runs one frame of the game loop, drawing into {@code g}. Inlined by the original's optimizer. */
   private void paintFrame(Graphics g) {
      // A long gap since the last paint (the phone was busy) counts as a pause and resume
      int pauseThresholdMs = 4000;
      long sinceLastPaintMs = unleashed.port.Clock.millis() - lastPaintTime; // PORT (clock)
      lastPaintTime = unleashed.port.Clock.millis(); // PORT (clock)
      if (sinceLastPaintMs > pauseThresholdMs && lastPaintTime != 0L) {
         paused = true;
         this.resume();
      }

      if (paused || frameInProgress) {
         return;
      }

      frameInProgress = true;
      // PORT (frame rate): in smooth mode, between game updates only an in-between frame is drawn.
      boolean smooth = FrameRate.smooth;
      if (smooth && !FrameRate.tickDue(unleashed.port.Clock.millis())) { // PORT (clock)
         graphics = paintGraphics = g;
         this.drawInBetweenNow();
         frameInProgress = false;
         return;
      }

      // Snapshot the keys and age them: held keys count up, released keys clear, soft keys
      // release themselves after one frame
      for (int key = 0; key < GAME_KEY_COUNT; key++) {
         keysThisFrame[key] = keysLive[key];
         if (keysLive[key] != 0) {
            if (keysLive[key] < 0) {
               keysLive[key] = 0;
            } else if (keysLive[key] < KEY_HELD_MAX) {
               keysLive[key]++;
               if (key >= GAME_KEY_SOFT_LEFT) {
                  keysLive[key] *= -1;
               }
            }
         }
      }

      // Frame time, clamped to 0..1000 ms
      if ((frameDeltaMs = (int)((frameStartTime = unleashed.port.Clock.millis()) - lastUpdateTime)) < 0) { // PORT (clock)
         frameDeltaMs = 0;
      }

      // PORT (frame rate): smooth mode gives each update the original's 62 ms (see FrameRate.beginTick).
      if (smooth) {
         frameDeltaMs = FrameRate.beginTick(frameStartTime, frameDeltaMs);
      }

      if (frameDeltaMs > 1000) {
         frameDeltaMs = 1000;
      }

      lastUpdateTime = frameStartTime;
      totalElapsedMs = totalElapsedMs + frameDeltaMs;
      frameCount++;

      try {
         graphics = paintGraphics = g;
         this.onFrame();
      } catch (Exception e) {
         runState = RUN_STOPPED;
      }

      // PORT (frame rate): show this update the way the frames in between will (interpolated).
      if (smooth) {
         this.drawInBetweenNow();
      }

      justResumed = false;
      frameInProgress = false;
   }

   /**
    * Records a key press: the game key's state becomes 1 (then counts frames held). {@link Game}
    * overrides this with its own key handling.
    */
   protected void keyPressed(int keyCode) {
      byte key = keyCodeToGameKey(keyCode);
      if (keysLive[key] > 0) {
          return;
      }
      if (keysLive[key] < 0) {
            keysLive[key] = 0;
         }
      if (keysLive[key] < KEY_HELD_MAX) {
            keysLive[key]++;
         }
   }

   /**
    * Records a key release: a held game key's state turns negative, cleared on the next frame.
    * {@link Game} overrides this with its own key handling.
    */
   protected void keyReleased(int keyCode) {
      byte key = keyCodeToGameKey(keyCode);
      if (keysLive[key] > 0) {
         keysLive[key] *= -1;
      }
   }

   /** Maps {@code keyCode} to game key {@code gameKey}, replacing any mapping it had. {@code unused} is ignored. */
   public static void setKeyMapping(boolean unused, int keyCode, int gameKey) {
      Hashtable map = null;
      Integer code = new Integer(keyCode);
      Integer previous;
      if ((previous = (Integer)(map = keyCodeToKey).get(code)) != null) {
         map.remove(code);
      }

      map.put(code, new Integer(gameKey));
   }

   /** Returns the game key for {@code keyCode} (its sign dropped), or 0 when it has none. */
   private static byte keyCodeToGameKey(int keyCode) {
      if (keyCode < 0) {
         keyCode = -keyCode;
      }

      Integer code = new Integer(keyCode);
      Integer key;
      if ((key = (Integer)keyCodeToKey.get(code)) != null) {
         return key.byteValue();
      } else {
         Integer softKey;
         if ((softKey = (Integer)dpadKeyCodeToKey.get(code)) != null) {
             return softKey.byteValue();
         } else {
             return 0;
         }
      }
   }

   /**
    * Loads the sine table from entry 0 of pack {@code name} (entry 1 is read and dropped).
    * {@code unusedEntry1} and {@code unusedEntry2} are ignored (the game passes 0, 1).
    */
   static void loadMathTables(String name, int unusedEntry1, int unusedEntry2) {
      openPack(name);
      sinTable = (int[])(Object) readPackArray(0);
      readPackArray(1);
      closePack();
   }

   /** Returns a random int from the shared generator. */
   static final int randomInt() {
      return random.nextInt();
   }

   /** Converts degrees to angle units (256 per turn). */
   private static int degreesToAngle(int degrees) {
      return degrees * angleUnits / 360;
   }

   /** Converts an angle in angle units (256 per turn) to degrees. */
   static int angleToDegrees(int angle) {
      return angle * 360 >> 8;
   }

   /** Cosine of {@code angle} (256 units per turn), in the sine table's fixed point. */
   static int cos(int angle) {
      return sin(ANGLE_90 - angle);
   }

   /**
    * Sine of {@code angle} (256 units per turn), in the sine table's fixed point; the table holds
    * one quarter turn. Note: a negative angle is made positive first, so sin(-a) == sin(a).
    */
   static int sin(int angle) {
      if (angle < 0) {
         angle = -angle;
      }

      int wrapped;
      if ((wrapped = angle & ANGLE_360 - 1) <= ANGLE_90) {
         return sinTable[wrapped];
      } else if (wrapped < ANGLE_180) {
         int index = ANGLE_180 - wrapped;
         return -sinTable[index];
      } else if (wrapped <= ANGLE_270) {
         int index = wrapped - ANGLE_180;
         return -sinTable[index];
      } else {
         int index = ANGLE_360 - wrapped;
         return sinTable[index];
      }
   }

   /** Cotangent of {@code angle} in 8.8 fixed point, or Integer.MAX_VALUE where the sine is 0. */
   private static int cot(int angle) {
      int sine;
      if ((sine = sin(angle)) == 0) {
          return Integer.MAX_VALUE;
      } else {
          return (cos(angle) << 8) / sine;
      }
   }

   /**
    * Returns the angle in [{@code from}, {@code to}) whose cotangent range holds
    * {@code cotangent}; if none, 90 or 270 degrees when that is an end of the range, else 0.
    * Used to fill the arctangent table.
    */
   private static int searchAngleByCot(int from, int to, int cotangent) {
       for (int angle = from; angle < to; angle++) {
           if (cot(angle) <= cotangent && cotangent < cot(angle + 1)) {
               return angle;
           }
       }
       if (from == ANGLE_90 || to == ANGLE_90) {
           return ANGLE_90;
       } else {
           if (!(from != ANGLE_270 && to != ANGLE_270)) {
               return ANGLE_270;
           } else {
               return 0;
           }
       }
   }

   /**
    * Angle of the vector (x, y) found by searching the cotangent table: the slow path used to
    * fill {@code atanTable}. Inlined by the original's optimizer.
    */
   private static int computeAngle(int x, int y) {
      if (x > 0) {
         if (y > 0) {
            return searchAngleByCot(0, ANGLE_90, y * atanTableSize / x);
         } else if (y == 0) {
            return 0;
         } else {
            return searchAngleByCot(ANGLE_270, ANGLE_360, y * atanTableSize / x);
         }
      } else if (x == 0) {
         if (y > 0) {
            return ANGLE_90;
         } else if (y == 0) {
            return 0;
         } else {
            return ANGLE_270;
         }
      } else if (y > 0) {
         return searchAngleByCot(ANGLE_90, ANGLE_180, y * atanTableSize / x);
      } else if (y == 0) {
         return ANGLE_180;
      } else {
         return searchAngleByCot(ANGLE_180, ANGLE_270, y * atanTableSize / x);
      }
   }

   /**
    * Angle of the vector ({@code x}, {@code y}) in angle units (256 per turn), from a table
    * built on the first call (the game calls atan2(5, 5) at startup for that).
    */
   static int atan2(int x, int y) {
      if (atanTable == null) {
         atanTable = new int[atanTableSize + 1];

         for (int i = 0; i < atanTableSize + 1; i++) {
            atanTable[i] = computeAngle(atanTableSize, i);
         }
      }

      if (x == 0) {
         if (y > 0) {
            return ANGLE_90;
         } else {
            if (y == 0) {
                return 0;
            } else {
                return ANGLE_270;
            }
         }
      } else if (x > 0) {
         if (y >= 0) {
            if (x >= y) {
               int index = y * atanTableSize / x;
               return atanTable[index];
            } else {
               int index = x * atanTableSize / y;
               return ANGLE_90 - atanTable[index];
            }
         } else {
            int negY = -y;
            if (x >= negY) {
               int index = negY * atanTableSize / x;
               return ANGLE_360 - atanTable[index];
            } else {
               int index = x * atanTableSize / negY;
               return ANGLE_270 + atanTable[index];
            }
         }
      } else {
         int negX = -x;
         if (y >= 0) {
            if (negX >= y) {
               int index = y * atanTableSize / negX;
               return ANGLE_180 - atanTable[index];
            } else {
               int index = negX * atanTableSize / y;
               return ANGLE_90 + atanTable[index];
            }
         } else {
            int negY = -y;
            if (negX >= negY) {
               int index = negY * atanTableSize / negX;
               return ANGLE_180 + atanTable[index];
            } else {
               int index = negX * atanTableSize / negY;
               return ANGLE_270 - atanTable[index];
            }
         }
      }
   }

   /** Multiplies two 8.8 fixed-point numbers, rounding. */
   static int fixedMul(int a, int b) {
      return (int)((long)a * b + (atanTableSize >> 1) >> 8);
   }

   /** Divides two 8.8 fixed-point numbers, rounding. */
   static int fixedDiv(int a, int b) {
      return (int)(((long)a << 8 << 1) / b + 1L) >> 1;
   }

   /** Returns the absolute value of {@code value}. */
   static final int abs(int value) {
      return Math.abs(value);
   }

   /** Returns {@code value}, or 0 if it is negative. {@code unused} is ignored (callers pass 0). */
   static final int atLeastZero(int value, int unused) {
      return Math.max(value, 0);
   }

   /**
    * Opens resource pack {@code name} (does nothing if it is already the open pack): reads the
    * entry count, the first entry of each of its files ({@code name}, {@code name.1}, ...) and
    * the entry offsets of the first file.
    */
   static void openPack(String name) {
       // PORT (stages125, docs/STAGES125.md): while a 240x320 stage is played, its level and tileset
       // packs come from the player's 240x320 jar (converted); never otherwise
       // PORT (stage editor, docs/STAGE-FORMAT.md): a level with a player's stage file set for it
       // (unleashed.stages.pack.StageOverride, test-play) is read from that file; never otherwise
       if (unleashed.stages125.Stages125.servesPack(name) || unleashed.stages.pack.StageOverride.servesPack(name)) {
           closePack();
           packName = name;
           packVirtual = true;
           return;
       }
       if (packVirtual) {
           packVirtual = false;
           packName = null;
       }
       if (!(packName == null || name.compareTo(packName) != 0)) {
           return;
       }
       closePack();
       packStream = openResource(packName = name);
       packEntryCount = (short) readShort();
       packFileFirstEntry = new short[packFileCount = (short) readShort()];
       for (int i = 0; i < packFileCount; i++) {
           packFileFirstEntry[i] = (short) readShort();
       }
       packCurrentFile = 0;
       readPackOffsets();
   }

   /** Opens jar resource {@code path}. PORT CHANGE: read through the platform (docs/GAME-CHANGES.md). */
   private static InputStream openResource(String path) {
      String resourcePath = path;
      return unleashed.port.Port.host().openResource(resourcePath);
   }

   /** Reads the entry offset table (little-endian ints) of the current pack file. */
   private static void readPackOffsets() {
      int entryCount;
      if (packCurrentFile == packFileCount - 1) {
         entryCount = packEntryCount - packFileFirstEntry[packCurrentFile];
      } else {
         entryCount = packFileFirstEntry[packCurrentFile + 1] - packFileFirstEntry[packCurrentFile];
      }

      packEntryOffsets = new int[entryCount + 1];

      for (int i = 0; i < entryCount + 1; i++) {
         packEntryOffsets[i] = readByte() & 0xFF | (readByte() & 0xFF) << 8 | ((readByte() & 0xFF) << 16 | (readByte() & 0xFF) << 24);
      }
   }

   /** Closes the open pack stream (the pack stays selected, so it can be reopened). */
   static void closePack() {
      if (packStream != null) {
         try {
            packStream.close();
         } catch (Exception e) {
         }

         packStream = null;
      }

      packPosition = 0;
      System.gc();
   }

   /**
    * Positions the pack stream at entry {@code entry}, switching to (or reopening) the pack
    * file that holds it and skipping forward. Reads the entry's first byte into
    * {@code packEntryFlags} and returns the size of the rest of the entry.
    */
   private static int seekPackEntry(int entry) {
      int file = packFileCount - 1;

      while (file >= 0 && packFileFirstEntry[file] > entry) {
         file--;
      }

      if (packCurrentFile != file) {
         packCurrentFile = file;
         closePack();
         if (packCurrentFile == 0) {
            String name = packName;
            packName = null;
            openPack(name);
         } else {
            packStream = openResource(packName + "." + packCurrentFile);
            readPackOffsets();
         }
      } else if (packStream == null) {
         if (packCurrentFile == 0) {
            String name = packName;
            packName = null;
            openPack(name);
         } else {
            packStream = openResource(packName + "." + packCurrentFile);
         }
      }

      int localEntry = entry - packFileFirstEntry[packCurrentFile];
      int offset = packEntryOffsets[localEntry];
      int size = packEntryOffsets[localEntry + 1] - packEntryOffsets[localEntry];
      int skip = offset;
      if (packPosition != skip) {
         if (packPosition > skip) {
            // Behind us: reopen the file and skip from its start
            closePack();
            if (packCurrentFile == 0) {
               packStream = openResource(packName);
            } else {
               packStream = openResource(packName + "." + packCurrentFile);
            }
         } else {
            skip -= packPosition;
         }

         skipBytes(skip);
      }

      packFlag = false;
      if (size > 0) {
         packEntryFlags = readByte() & 0xFF;
         size--;
      }

      return size;
   }

   /** Reads entry {@code entry} of the open pack (after its first byte, see seekPackEntry) as raw bytes. */
   static byte[] readPackEntry(int entry) {
       if (packVirtual) { // PORT (stages125): a pack served by unleashed.stages125.Stages125
           if (unleashed.stages.pack.StageOverride.servesPack(packName)) { // PORT (stage editor): or by the stage file
               return unleashed.stages.pack.StageOverride.packEntry(packName, entry);
           }
           return unleashed.stages125.Stages125.packEntry(packName, entry);
       }
       int size = seekPackEntry(entry);
       Object unused = null;
       byte[] data;
       readBytes(data = new byte[size], 0, data.length);
       // PORT (level fixes, docs/GAME-CHANGES.md): a few additions to the original levels
       data = unleashed.levelfix.LevelPatches.apply(packName, entry, data);
       // PORT (stages125): a 240x320 stage's music in place of its tileset's (only while one is played)
       return unleashed.stages125.Stages125.replaceEntry(packName, entry, data);
   }

   /** Skips {@code count} bytes of the pack stream by reading them into a scratch buffer. */
   private static void skipBytes(int count) {
      if (count == 0) {
          return;
      }
      if (skipBuffer == null) {
            skipBuffer = new byte[256];
         }
      while (count > 256) {
            readBytes(skipBuffer, 0, 256);
            count = count - 256;
         }
      if (count > 0) {
            readBytes(skipBuffer, 0, count);
         }
   }

   /** Reads one byte of the pack stream (0 on error) and advances {@code packPosition}. */
   private static int readByte() {
      int value = 0;

      try {
         value = packStream.read();
      } catch (Exception e) {
      }

      packPosition++;
      return value;
   }

   /** Reads a little-endian unsigned short from the pack stream. */
   private static int readShort() {
      return readByte() & 0xFF | (readByte() & 0xFF) << 8;
   }

   /**
    * Reads {@code length} bytes of the pack stream into the start of {@code buffer} and returns
    * {@code length}. Note: {@code unusedOffset} is ignored; reading always starts at index 0.
    */
   private static int readBytes(byte[] buffer, int unusedOffset, int length) {
       int position = 0;
       int remaining = length;
       boolean unused = false;
       try {
           while (remaining > 0) {
               int read = packStream.read(buffer, position, remaining);
               remaining -= read;
               position += read;
           }
       } catch (Exception e) {
       }
       packPosition += length;
       return length;
   }

   /** Reads entry {@code entry} of the open pack as a packed array (see readArray). */
   static Object readPackArray(int entry) {
      seekPackEntry(entry);
      arrayReadCount = 0;
      Object array = readArray(packStream);
      packPosition = packPosition + arrayReadCount;
      return array;
   }

   /**
    * Loads the string table from resource {@code name} once: a count byte, then strings of a
    * length byte and UTF-8 bytes. Leaves the pack stream as it was.
    */
   static void loadStringTable(String name) {
      if (stringTable == null) {
         InputStream savedStream = packStream;
         packStream = openResource(name);
         int count;
         stringTable = new byte[count = readByte()][];

         for (int i = 0; i < count; i++) {
            int length = readByte();
            stringTable[i] = new byte[length];
            readBytes(stringTable[i], 0, length);
         }

         try {
            packStream.close();
         } catch (Exception e) {
         }

         packStream = savedStream;
      }
   }

   /** Returns string {@code index} of the string table, or "" if there is none. */
   static String getString(int index) {
      if (index >= stringTable.length) {
         return "";
      } else {
         try {
            return new String(stringTable[index], "UTF-8");
         } catch (Exception e) {
            return "";
         }
      }
   }

   /** Returns the screen width in pixels. */
   static final int getScreenWidth() {
      return screenWidth;
   }

   /** Returns the screen height in pixels. */
   static final int getScreenHeight() {
      return screenHeight;
   }

   /** Runs the garbage collector. */
   static final void gc() {
      System.gc();
   }

   /** Sets the drawing color (0xRRGGBB) of {@link #graphics}. */
   static final void setColor(int color) {
      graphics.setColor(color);
   }

   /** Returns the clip x of {@link #graphics}. */
   static final int getClipX() {
      return graphics.getClipX();
   }

   /** Returns the clip y of {@link #graphics}. */
   static final int getClipY() {
      return graphics.getClipY();
   }

   /** Returns the clip width of {@link #graphics}. */
   static final int getClipWidth() {
      return graphics.getClipWidth();
   }

   /** Returns the clip height of {@link #graphics}. */
   static final int getClipHeight() {
      return graphics.getClipHeight();
   }

   /** Sets the clip rectangle of {@link #graphics}. */
   static final void setClip(int x, int y, int width, int height) {
      graphics.setClip(x, y, width, height);
   }

   /** Draws a line on {@link #graphics}. */
   static final void drawLine(int x1, int y1, int x2, int y2) {
      graphics.drawLine(x1, y1, x2, y2);
   }

   /** Fills a rectangle on {@link #graphics}. */
   static final void fillRect(int x, int y, int width, int height) {
      graphics.fillRect(x, y, width, height);
   }

   /** Draws a rectangle outline on {@link #graphics}. */
   static final void drawRect(int x, int y, int width, int height) {
      graphics.drawRect(x, y, width, height);
   }

   /** Fills a triangle on {@link #graphics}. */
   static final void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
      graphics.fillTriangle(x1, y1, x2, y2, x3, y3);
   }

   /** Reads a little-endian short from {@code data} at {@code offset}. */
   static short readShortLE(byte[] data, int offset) {
      return (short)(data[offset++] & 255 | (data[offset] & 255) << 8);
   }

   /** Reads a little-endian int from {@code data} at {@code offset}. */
   static int readIntLE(byte[] data, int offset) {
      return data[offset++] & 0xFF | (data[offset++] & 0xFF) << 8 | (data[offset++] & 0xFF) << 16 | (data[offset] & 0xFF) << 24;
   }

   /**
    * Reads a packed array from {@code in} (null on error). A header byte gives the element type
    * (low 3 bits: ARRAY_BYTE, ARRAY_SHORT, ARRAY_INT, or 4 and up for an array of arrays), the
    * stored element size (high 4 bits: 0 = byte, 1 = short, 2 = int; for an array of arrays,
    * 2 = two-dimensional, else three) and whether a short length follows instead of a byte.
    * Arrays of arrays hold packed arrays, read recursively.
    */
   private static Object readArray(InputStream in) {
      Object result = null;

      try {
         int header;
         int sizeCode = (header = readByteCounted(in)) >> ARRAY_SIZE_SHIFT;
         int type = header & ARRAY_TYPE_MASK;
         int length;
         if ((header & ARRAY_LONG_LENGTH) != 0) {
            length = readShortCounted(in);
         } else {
            length = readByteCounted(in);
         }

         // (The loop counters have distinct names because the cases share one scope.)
         switch (type) {
            case ARRAY_BYTE:
               byte[] bytes = new byte[length];

               for (int i = 0; i < length; i++) {
                  bytes[i] = (byte)readByteCounted(in);
               }

               result = bytes;
               break;
            case ARRAY_SHORT:
               short[] shorts = new short[length];
               int iByte;
               int iShort;
               if (sizeCode == ARRAY_STORED_BYTES) {
                  for (iByte = 0; iByte < length; iByte++) {
                     shorts[iByte] = (byte)readByteCounted(in);
                  }
               } else {
                  for (iShort = 0; iShort < length; iShort++) {
                     shorts[iShort] = (short)readShortCounted(in);
                  }
               }

               result = shorts;
               break;
            case ARRAY_INT:
               int[] ints = new int[length];
               int jByte;
               int jShort;
               int jInt;
               if (sizeCode == ARRAY_STORED_BYTES) {
                  for (jByte = 0; jByte < length; jByte++) {
                     ints[jByte] = (byte)readByteCounted(in);
                  }
               } else if (sizeCode == ARRAY_STORED_SHORTS) {
                  for (jShort = 0; jShort < length; jShort++) {
                     ints[jShort] = (short)readShortCounted(in);
                  }
               } else {
                  for (jInt = 0; jInt < length; jInt++) {
                     ints[jInt] = readIntCounted(in);
                  }
               }

               result = ints;
               break;
            default:
               // Array of arrays; the low 2 bits give the element type
               int elementType;
               Object[] arrays;
               switch (elementType = type & ARRAY_ELEMENT_TYPE_MASK) {
                  case ARRAY_BYTE:
                     if (sizeCode == ARRAY_NESTED_2D) {
                        arrays = (Object[])(new byte[length][]);
                     } else {
                        arrays = (Object[])(new byte[length][][]);
                     }
                     break;
                  case ARRAY_SHORT:
                     if (sizeCode == ARRAY_NESTED_2D) {
                        arrays = (Object[])(new short[length][]);
                     } else {
                        arrays = (Object[])(new short[length][][]);
                     }
                     break;
                  default:
                     if (sizeCode == ARRAY_NESTED_2D) {
                        arrays = (Object[])(new int[length][]);
                     } else {
                        arrays = (Object[])(new int[length][][]);
                     }
               }

               for (int k = 0; k < length; k++) {
                  arrays[k] = readArray(in);
               }

               result = arrays;
         }
      } catch (Exception e) {
      }

      return result;
   }

   /** Reads one byte from {@code in}, counting it in {@code arrayReadCount}. */
   private static int readByteCounted(InputStream in) throws Exception {
      int value;
      if ((value = in.read()) >= 0) {
         arrayReadCount++;
      }

      return value;
   }

   /** Reads a little-endian unsigned short from {@code in}, counting its bytes. */
   private static int readShortCounted(InputStream in) throws Exception {
      return readByteCounted(in) & 0xFF | (readByteCounted(in) & 0xFF) << 8;
   }

   /** Reads a little-endian int from {@code in}, counting its bytes. */
   private static int readIntCounted(InputStream in) throws Exception {
      return readByteCounted(in) & 0xFF | (readByteCounted(in) & 0xFF) << 8 | ((readByteCounted(in) & 0xFF) << 16 | (readByteCounted(in) & 0xFF) << 24);
   }

   /**
    * Reads {@code length} bytes from {@code in} into the start of {@code buffer}, counting them,
    * and returns {@code length}. Note: {@code unusedOffset} is ignored; reading starts at index 0.
    */
   private static int readBytesCounted(InputStream in, byte[] buffer, int unusedOffset, int length) {
       int position = 0;
       int remaining = length;
       boolean unused = false;
       try {
           while (remaining > 0) {
               int read = in.read(buffer, position, remaining);
               remaining -= read;
               position += read;
           }
       } catch (Exception e) {
       }
       arrayReadCount += length;
       return length;
   }

   /** Returns the two-letter code of language {@code language} (the text resource is "/" + code), or null. */
   static String getLanguageCode(int language) {
      switch(language) {
          case LANGUAGE_EN:
              return LANG_EN;
          case LANGUAGE_DE:
              return LANG_DE;
          case LANGUAGE_FR:
              return LANG_FR;
          case LANGUAGE_IT:
              return LANG_IT;
          case LANGUAGE_ES:
              return LANG_ES;
          case LANGUAGE_BR:
              return LANG_BR;
          case LANGUAGE_PT:
              return LANG_PT;
          case LANGUAGE_JP:
              return LANG_JP;
          case LANGUAGE_CN:
              return LANG_CN;
          case LANGUAGE_KR:
              return LANG_KR;
          case LANGUAGE_RU:
              return LANG_RU;
          case LANGUAGE_PL:
              return LANG_PL;
          case LANGUAGE_TR:
              return LANG_TR;
          case LANGUAGE_CZ:
              return LANG_CZ;
          default:
              return null;
          }
   }

   /**
    * Reads a text pack from {@code in}: the text count, the end offset of each text (ints), then
    * all the text bytes. Returns the number of bytes the tables take.
    */
   private static int readTextPack(InputStream in) {
      try {
         textOffsets = new int[(textCount = readIntCounted(in)) + 1];

         for (int i = 1; i < textCount + 1; i++) {
            textOffsets[i] = readIntCounted(in);
         }

         textData = new byte[textOffsets[textCount]];
         readBytesCounted(in, textData, 0, textData.length);
      } catch (Exception e) {
      }

      return textData.length + (textCount + 1 << 2);
   }

   /**
    * Drops the loaded texts and loads entry 0 of pack {@code name} (a language's text file) as
    * the texts. {@code unused} is ignored (the game passes 0).
    */
   static void loadText(String name, int unused) {
      if (textCache != null) {
         for (int i = 0; i < textCount; i++) {
            textCache[i] = null;
         }

         textCache = null;
      }

      textOffsets = null;
      textData = null;
      textCount = 0;
      openPack(name);
      seekPackEntry(0);
      readTextPack(packStream);
      closePack();
   }

   /** Sets the character encoding used to decode texts. */
   static final void setTextEncoding(String encoding) {
      textEncoding = encoding;
   }

   /** Returns text {@code index} of the loaded language, or null if it is empty or missing. */
   static String getText(int index) {
      try {
         int length;
         if ((length = textOffsets[index + 1] - textOffsets[index]) == 0) {
             return null;
         } else {
             // PORT (BUTTON PROMPTS, docs/GAME-CHANGES.md): with YOUR CONTROLS the texts that name the
             // phone's keys name the player's own; off (ORIGINAL) the text is returned as it is
             return unleashed.port.KeyPrompts.text(index, new String(textData, textOffsets[index], length, textEncoding));
         }
      } catch (Exception e) {
         return null;
      }
   }
}
