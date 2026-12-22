import java.util.HashMap;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.rms.RecordStore;
import unleashed.port.Extras;

/**
 * PORT (extras): the code behind the port's optional extras (docs/EXTRAS.md), kept out of the
 * decomp's classes; the game calls in from small hooks listed in docs/GAME-CHANGES.md ("Extras").
 * Every hook returns at once unless its option ({@link Extras}) is on. None of them changes
 * anything the game reads: they only look at the game's state, draw over the picture, play
 * sounds, and keep their own data (the ghost runs, in their own record stores).
 */
final class ExtrasHooks {
   private ExtrasHooks() {
   }

   // Player values (private in Player; the same numbers).
   private static final int P_RINGS = 13;
   private static final int STATE_AIRBORNE = 16;
   private static final int STATE_HURT = 19;
   private static final int STATE_DEAD = 20;
   private static final int AIR_JUMP_HELD = 512;
   private static final int AIR_HOMING = 2048;
   private static final int ANIM_SPIN_DASH_CHARGE = 7;
   private static final int ABILITY_BOOST = 2;
   private static final int KEYS_FIRE = 16416;
   private static final int DRAW_FLIP_X = 1;

   // ---------------- skip night stages ----------------

   /**
    * The first stage from {@code level} on that is not a night stage ({@code nightFlag} set in
    * {@code stageTypeFlags}). If every stage from there to the last is a night stage, the last one
    * (it can't be skipped: nothing comes after it).
    */
   static int firstDayStageFrom(int level, int[] stageTypeFlags, int nightFlag) {
      int last = stageTypeFlags.length - 1;
      int stage = level;
      while (stage < last && (stageTypeFlags[stage] & nightFlag) != 0) {
         stage++;
      }
      return stage;
   }

   // ---------------- after each update of level play ----------------

   private static Player watched;
   private static int lastRings, lastState, lastStateArg, lastAnim, lastEnemies, lastItems;
   private static boolean lastBoosting;
   private static long lastLevelTimeMs = -1;

   /** True while Sonic boosts: the same test as the original's lightning streak (Player.drawActor). */
   static boolean isBoosting() {
      return Player.hasAbilityFlag(ABILITY_BOOST) && Game.cameraCatchupLatched && Game.isKeyMaskActive(KEYS_FIRE, true);
   }

   /**
    * Hook: after each update of level play (Game.runLevelPhase). Turns changes of the player's
    * state into sound effect events, and records the Time Attack ghost.
    */
   static void afterLevelUpdate() {
      Player p = Actor.player;
      if (p == null) {
         watched = null;
         return;
      }
      long time = Game.extrasLevelTimeMs();
      if (Extras.ghostRun) {
         recordGhost(p, time);
      }
      if (!Extras.soundEffects) {
         watched = null;
         return;
      }
      int rings = p.params[P_RINGS];
      int state = p.state;
      int arg = p.stateArg;
      int anim = p.getAnim();
      int enemies = Game.scoredEnemyDefeatCount;
      int items = Game.scoredRewardPickupCount;
      boolean boosting = isBoosting();
      // a new level, a restart or a respawn: start watching again
      if (watched != p || time < lastLevelTimeMs || enemies < lastEnemies || items < lastItems) {
         watched = p;
      } else if (Game.extrasSoundEnabled()) {
         int events = detectEvents(lastRings, lastState, lastStateArg, lastAnim, lastEnemies, lastItems, lastBoosting,
               rings, state, arg, anim, enemies, items, boosting, p.velY);
         for (int e = 0; events != 0; e++, events >>>= 1) {
            if ((events & 1) != 0) {
               Extras.sfx(e);
            }
         }
      }
      lastRings = rings;
      lastState = state;
      lastStateArg = arg;
      lastAnim = anim;
      lastEnemies = enemies;
      lastItems = items;
      lastBoosting = boosting;
      lastLevelTimeMs = time;
   }

   /**
    * The sound effect events between two updates, as a bit mask (1 << Extras.SFX_ value), from the
    * player's state before ({@code last*}) and after: rings, state, state bits, animation, the
    * stage's enemy and item counters, whether boosting, and the vertical speed after.
    */
   static int detectEvents(int lastRings, int lastState, int lastArg, int lastAnim, int lastEnemies, int lastItems,
         boolean lastBoost, int rings, int state, int arg, int anim, int enemies, int items, boolean boosting, int velY) {
      int events = 0;
      if (state == STATE_DEAD && lastState != STATE_DEAD) {
         events |= 1 << Extras.SFX_DEATH;
      } else if (state == STATE_HURT && lastState != STATE_HURT) {
         events |= 1 << (lastRings > 0 && rings == 0 ? Extras.SFX_RING_LOSS : Extras.SFX_HURT);
      } else if (rings > lastRings) {
         events |= 1 << Extras.SFX_RING;
      }
      boolean wasAir = lastState == STATE_AIRBORNE;
      if (state == STATE_AIRBORNE && (arg & AIR_JUMP_HELD) != 0 && !(wasAir && (lastArg & AIR_JUMP_HELD) != 0)) {
         events |= 1 << Extras.SFX_JUMP;
      }
      if (state == STATE_AIRBORNE && (arg & AIR_HOMING) != 0 && !(wasAir && (lastArg & AIR_HOMING) != 0)) {
         events |= 1 << Extras.SFX_HOMING;
      }
      if (wasAir && (lastArg & AIR_HOMING) != 0 && (state != STATE_AIRBORNE || (arg & AIR_HOMING) == 0) && velY < 0
         && state != STATE_HURT && state != STATE_DEAD) {
         events |= 1 << Extras.SFX_HOMING_HIT; // the homing attack ended in a bounce: it hit something
      }
      if (enemies > lastEnemies) {
         events |= 1 << Extras.SFX_ENEMY;
      }
      if (items > lastItems) {
         events |= 1 << Extras.SFX_ITEM;
      }
      if (boosting && !lastBoost) {
         events |= 1 << Extras.SFX_BOOST;
      }
      if (lastAnim == ANIM_SPIN_DASH_CHARGE && anim != ANIM_SPIN_DASH_CHARGE && state != STATE_HURT && state != STATE_DEAD) {
         events |= 1 << Extras.SFX_SPIN_DASH;
      }
      return events;
   }

   /** Hook: a launcher (spring, dash ring, ...) just launched the player (Actor, TYPE_LAUNCHER). */
   static void onLaunched() {
      if (Extras.soundEffects && Game.extrasSoundEnabled()) {
         Extras.sfx(Extras.SFX_SPRING);
      }
   }

   // ---------------- drawing: boost aura and the ghost ----------------

   private static final int TRAIL = 24;
   private static final int[] trailX = new int[TRAIL], trailY = new int[TRAIL], trailAnim = new int[TRAIL];
   private static final int[] trailAFrame = new int[TRAIL], trailFlags = new int[TRAIL];
   private static final long[] trailTime = new long[TRAIL];
   private static final boolean[] trailBoost = new boolean[TRAIL];
   private static int trailHead;
   private static Player trailPlayer;
   private static final int[] GHOST_AGES_MS = {45, 90, 135};
   /** Alpha of the after-images, newest first. */
   private static final int[] GHOST_ALPHA = {0x90, 0x60, 0x34};
   private static final int GLOW_COLOR = 0x48B8FF;
   private static final int AFTERIMAGE_COLOR = 0x3070FF;
   private static final int GHOST_COLOR = 0xE8F8FF;
   private static final int GHOST_EDGE_COLOR = 0x10205A;

   /**
    * Hook: just before Player.drawActor draws Sonic (with the positions of this frame, interpolated
    * at 60/120 fps). Draws the Time Attack ghost and, while boosting, the boost aura, behind him.
    */
   static void beforePlayerDrawn(Player p) {
      if (Extras.ghostRun) {
         drawGhost(p);
      }
      if (!Extras.boostAura || p.sprite == null || p.getAnim() < 0) {
         return;
      }
      Graphics g = GameLib.graphics;
      long now = unleashed.port.Clock.millis(); // PORT (clock)
      int wx = p.xFixed >> 8, wy = p.yFixed >> 8;
      boolean boosting = isBoosting();
      if (trailPlayer != p) {
         trailPlayer = p;
         java.util.Arrays.fill(trailTime, 0L);
      }
      int last = (trailHead + TRAIL - 1) % TRAIL;
      if (trailTime[last] != now) {
         trailX[trailHead] = wx;
         trailY[trailHead] = wy;
         trailAnim[trailHead] = p.getAnim();
         trailAFrame[trailHead] = p.getClampedAFrame();
         trailFlags[trailHead] = p.drawFlags & DRAW_FLIP_X;
         trailBoost[trailHead] = boosting;
         trailTime[trailHead] = now;
         trailHead = (trailHead + 1) % TRAIL;
      }
      int scrollX = Entity.getScrollX(1), scrollY = Entity.getScrollY(1) - Game.viewOffsetY;
      // after-images, oldest first, from where Sonic was a moment ago
      for (int k = GHOST_AGES_MS.length - 1; k >= 0; k--) {
         int i = sampleAt(now - GHOST_AGES_MS[k]);
         if (i < 0 || !trailBoost[i] || Math.abs(trailX[i] - wx) > 160 || Math.abs(trailY[i] - wy) > 160) {
            continue;
         }
         if (trailX[i] == wx && trailY[i] == wy) {
            continue;
         }
         Image img = silhouette(p.sprite, trailAnim[i], trailAFrame[i], trailFlags[i], KIND_AFTERIMAGE + k);
         drawAt(g, img, trailX[i] - scrollX, trailY[i] - scrollY);
      }
      if (boosting) {
         Image glow = silhouette(p.sprite, p.getAnim(), p.getClampedAFrame(), p.drawFlags & DRAW_FLIP_X, KIND_GLOW);
         drawAt(g, glow, wx - scrollX, wy - scrollY);
      }
   }

   /** The newest trail sample at or before {@code time}, or -1. */
   private static int sampleAt(long time) {
      for (int n = 1; n <= TRAIL; n++) {
         int i = (trailHead - n + TRAIL) % TRAIL;
         if (trailTime[i] == 0L) {
            return -1;
         }
         if (trailTime[i] <= time) {
            return i;
         }
      }
      return -1;
   }

   private static void drawAt(Graphics g, Image img, int anchorX, int anchorY) {
      if (img == null) {
         return;
      }
      SilhouetteImage s = (SilhouetteImage) silhouetteInfo.get(img);
      if (s != null) {
         g.drawImage(img, anchorX + s.offsetX, anchorY + s.offsetY, 0);
      }
   }

   // Silhouettes: the sprite frame drawn into a scratch image, then turned into a tinted,
   // translucent picture (with an outline for the glow). Cached per frame and kind.

   private static final int KIND_GLOW = 0;
   private static final int KIND_AFTERIMAGE = 1; // + age index (1..3)
   private static final int KIND_GHOST = 8;
   private static final int OUTLINE = 2;
   private static final HashMap silhouettes = new HashMap();
   private static final HashMap silhouetteInfo = new HashMap();
   private static Sprite silhouetteSprite;
   private static final int[] bounds = new int[4];

   private static final class SilhouetteImage {
      final int offsetX, offsetY;

      SilhouetteImage(int offsetX, int offsetY) {
         this.offsetX = offsetX;
         this.offsetY = offsetY;
      }
   }

   private static Image silhouette(Sprite sprite, int anim, int aframe, int flip, int kind) {
      if (sprite != silhouetteSprite || silhouettes.size() > 600) {
         silhouettes.clear();
         silhouetteInfo.clear();
         silhouetteSprite = sprite;
      }
      Integer key = Integer.valueOf(((anim * 64 + aframe) * 2 + flip) * 16 + kind);
      Object cached = silhouettes.get(key);
      if (cached != null) {
         return cached instanceof Image ? (Image) cached : null;
      }
      Image img = null;
      try {
         img = makeSilhouette(sprite, anim, aframe, flip, kind);
      } catch (RuntimeException e) {
         img = null;
      }
      silhouettes.put(key, img != null ? (Object) img : (Object) Boolean.FALSE);
      return img;
   }

   private static Image makeSilhouette(Sprite sprite, int anim, int aframe, int flip, int kind) {
      if (anim < 0 || anim >= sprite.animFirstAFrame.length || aframe < 0 || aframe >= sprite.getAFrameCount(anim)) {
         return null;
      }
      sprite.getAFrameBounds(bounds, anim, aframe, 0, 0, flip);
      int minX = bounds[Entity.BOX_LEFT], minY = bounds[Entity.BOX_TOP];
      int w = bounds[Entity.BOX_RIGHT] - minX, h = bounds[Entity.BOX_BOTTOM] - minY;
      if (w <= 0 || h <= 0 || w > 256 || h > 256) {
         return null;
      }
      int pad = OUTLINE;
      int bw = w + pad * 2, bh = h + pad * 2;
      // Draw twice over two key colors: a pixel is part of the sprite unless both show the key.
      int[] a = renderOver(sprite, anim, aframe, flip, -minX + pad, -minY + pad, bw, bh, 0xFF00FF);
      int[] b = renderOver(sprite, anim, aframe, flip, -minX + pad, -minY + pad, bw, bh, 0x00FF00);
      boolean[] solid = new boolean[bw * bh];
      for (int i = 0; i < solid.length; i++) {
         solid[i] = (a[i] & 0xFFFFFF) != 0xFF00FF || (b[i] & 0xFFFFFF) != 0x00FF00;
      }
      int[] out = new int[bw * bh];
      if (kind == KIND_GLOW) {
         // an outline 2 pixels wide around the sprite: bright next to it, fainter further out
         for (int y = 0; y < bh; y++) {
            for (int x = 0; x < bw; x++) {
               if (solid[y * bw + x]) {
                  continue;
               }
               int d = distanceToSolid(solid, bw, bh, x, y, OUTLINE);
               if (d == 1) {
                  out[y * bw + x] = 0xC0 << 24 | GLOW_COLOR;
               } else if (d == 2) {
                  out[y * bw + x] = 0x58 << 24 | GLOW_COLOR;
               }
            }
         }
      } else if (kind == KIND_GHOST) {
         // the sprite's own colors, paled and see-through, with a thin dark edge so it reads on the sky too
         for (int y = 0; y < bh; y++) {
            for (int x = 0; x < bw; x++) {
               int i = y * bw + x;
               if (solid[i]) {
                  int src = a[i];
                  int r = ((src >> 16 & 255) + (GHOST_COLOR >> 16 & 255)) / 2;
                  int gr = ((src >> 8 & 255) + (GHOST_COLOR >> 8 & 255)) / 2;
                  int bl = ((src & 255) + (GHOST_COLOR & 255)) / 2;
                  out[i] = 0x98 << 24 | r << 16 | gr << 8 | bl;
               } else if (distanceToSolid(solid, bw, bh, x, y, 1) == 1) {
                  out[i] = 0x60 << 24 | GHOST_EDGE_COLOR;
               }
            }
         }
      } else {
         int color = AFTERIMAGE_COLOR;
         int alpha = GHOST_ALPHA[Math.min(GHOST_ALPHA.length - 1, kind - KIND_AFTERIMAGE)];
         for (int i = 0; i < out.length; i++) {
            if (solid[i]) {
               // keep a little of the sprite's shading so the shape reads
               int src = a[i];
               int lum = ((src >> 16 & 255) * 3 + (src >> 8 & 255) * 6 + (src & 255)) / 10;
               int r = ((color >> 16 & 255) * 3 + lum) / 4;
               int gr = ((color >> 8 & 255) * 3 + lum) / 4;
               int bl = ((color & 255) * 3 + lum) / 4;
               out[i] = alpha << 24 | r << 16 | gr << 8 | bl;
            }
         }
      }
      Image img = Image.createRGBImage(out, bw, bh, true);
      silhouetteInfo.put(img, new SilhouetteImage(minX - pad, minY - pad));
      return img;
   }

   private static int distanceToSolid(boolean[] solid, int w, int h, int x, int y, int max) {
      for (int d = 1; d <= max; d++) {
         for (int dy = -d; dy <= d; dy++) {
            for (int dx = -d; dx <= d; dx++) {
               if (Math.max(Math.abs(dx), Math.abs(dy)) != d) {
                  continue;
               }
               int xx = x + dx, yy = y + dy;
               if (xx >= 0 && yy >= 0 && xx < w && yy < h && solid[yy * w + xx]) {
                  return d;
               }
            }
         }
      }
      return 0;
   }

   private static int[] renderOver(Sprite sprite, int anim, int aframe, int flip, int x, int y, int w, int h, int key) {
      Image scratch = Image.createImage(w, h);
      Graphics g = scratch.getGraphics();
      g.setColor(key);
      g.fillRect(0, 0, w, h);
      sprite.paintAFrame(g, anim, aframe, x, y, flip, 0, 0);
      int[] px = new int[w * h];
      scratch.getRGB(px, 0, w, 0, 0, w, h);
      return px;
   }

   // ---------------- Time Attack: best time and ghost ----------------

   /** How long the best time shows at the start of a Time Attack run. */
   private static final int BEST_TIME_SHOW_MS = 4000;

   /** The original's full air meter (Player.AIR_FULL, player params[20]). */
   private static final int AIR_FULL = 20000;
   private static final int P_AIR_LEFT = 20;
   /** The number the drown warning drew last frame, -1 for none (desktop tests read it). */
   static int lastDrownDigit = -1;

   /**
    * PORT (DROWN WARNING, unleashed.port.GameOptions): with the option on, in the last 12 s of air a
    * countdown 5..0 in the game's font, in a small bubble above Sonic. Nothing with it off.
    */
   private static void drawDrownWarning() {
      lastDrownDigit = -1;
      if (!unleashed.port.GameOptions.drownWarning) {
         return;
      }
      Player p = Actor.player;
      Sprite font = Game.fontSprites == null ? null : Game.fontSprites[0];
      if (p == null || p.params == null || p.params.length <= P_AIR_LEFT || p.state == STATE_DEAD || font == null) {
         return;
      }
      int digit = unleashed.port.GameOptions.drownDigit(p.params[P_AIR_LEFT], AIR_FULL);
      if (digit < 0) {
         return;
      }
      Graphics g = GameLib.graphics;
      int x = (p.xFixed >> 8) - Entity.getScrollX(1);
      int y = (p.yFixed >> 8) - (Entity.getScrollY(1) - Game.viewOffsetY) - unleashed.port.GameOptions.RISE;
      int top = Game.viewOffsetY + unleashed.port.GameOptions.BUBBLE_H / 2 + 1;
      if (y < top) {
         y = top; // Sonic near the top of the view: the bubble stays in it
      }
      int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
      g.setClip(0, Game.viewOffsetY, GameLib.getScreenWidth(), Game.viewHeight);
      unleashed.port.GameOptions.drawBubble(g, x, y, digit);
      font.setPalette(0);
      font.drawString(g, String.valueOf(digit), x, y, 3);
      g.setClip(cx, cy, cw, ch);
      lastDrownDigit = digit;
   }

   /** Hook: at the end of the level drawing (Game.drawLevelAndHud), in level play. */
   static void drawLevelOverlay() {
      drawDrownWarning();
      if (!Extras.bestTimeBanner || !Game.extrasTimeAttack()) {
         return;
      }
      long t = Game.extrasLevelTimeMs();
      int best = Game.extrasBestTime(Game.levelIndex);
      if (best <= 0 || t >= BEST_TIME_SHOW_MS) {
         return;
      }
      if (t > BEST_TIME_SHOW_MS - 800 && (t / 100) % 2 == 1) {
         return; // blinks before it goes
      }
      Sprite font = Game.fontSprites == null ? null : Game.fontSprites[0];
      if (font == null) {
         return;
      }
      Graphics g = GameLib.graphics;
      String text = "BEST  " + Game.extrasFormatTime(best);
      int cx = GameLib.getScreenWidth() >> 1;
      int y = Game.viewOffsetY + 34;
      int halfW = 62;
      g.setColor(0x000000);
      g.fillRect(cx - halfW - 1, y - 8, halfW * 2 + 2, 17);
      g.setColor(0x1E5AD6);
      g.fillRect(cx - halfW, y - 7, halfW * 2, 15);
      font.setPalette(4);
      font.drawString(g, text, cx, y, 3);
      font.setPalette(0);
   }

   // The ghost: Sonic's position and frame at each update of the best run, keyed by the level timer.
   private static final int GHOST_MAX = 16 * 60 * 15; // 15 minutes of updates
   private static short[] recX = new short[1024], recY = new short[1024], recAnim = new short[1024];
   private static byte[] recAFrame = new byte[1024], recFlags = new byte[1024];
   private static int[] recTime = new int[1024];
   private static int recCount;
   private static int recLevel = -1;
   private static long recLastTime = -1;
   private static boolean recActive;

   private static short[] ghostX, ghostY, ghostAnim;
   private static byte[] ghostAFrame, ghostFlags;
   private static int[] ghostTime;
   private static int ghostCount;
   private static int ghostLevel = -1;
   private static int ghostCursor;
   private static int ghostRunTimeMs;

   private static void recordGhost(Player p, long time) {
      if (!Game.extrasTimeAttack()) {
         recActive = false;
         return;
      }
      int level = Game.levelIndex;
      if (!recActive || level != recLevel || time < recLastTime || time == 0 && recCount > 0) {
         // a new run (or a restart): start over, and load the best run to race against
         recActive = true;
         recLevel = level;
         recCount = 0;
         ghostCursor = 0;
         if (ghostLevel != level) {
            loadGhost(level);
         }
      }
      if (time == recLastTime && recCount > 0) {
         return; // the timer didn't move (dialogs, cutscenes)
      }
      recLastTime = time;
      if (recCount >= GHOST_MAX) {
         return;
      }
      if (recCount == recX.length) {
         int n = recX.length * 2;
         recX = copy(recX, n);
         recY = copy(recY, n);
         recAnim = copy(recAnim, n);
         recAFrame = copy(recAFrame, n);
         recFlags = copy(recFlags, n);
         int[] t = new int[n];
         System.arraycopy(recTime, 0, t, 0, recCount);
         recTime = t;
      }
      recX[recCount] = (short) (p.xFixed >> 8);
      recY[recCount] = (short) (p.yFixed >> 8);
      recAnim[recCount] = (short) p.getAnim();
      recAFrame[recCount] = (byte) p.getClampedAFrame();
      recFlags[recCount] = (byte) ((p.drawFlags & DRAW_FLIP_X) | ((p.drawFlags & 8388608) != 0 ? 2 : 0));
      recTime[recCount] = (int) time;
      recCount++;
   }

   private static short[] copy(short[] a, int n) {
      short[] b = new short[n];
      System.arraycopy(a, 0, b, 0, Math.min(a.length, n));
      return b;
   }

   private static byte[] copy(byte[] a, int n) {
      byte[] b = new byte[n];
      System.arraycopy(a, 0, b, 0, Math.min(a.length, n));
      return b;
   }

   /**
    * Hook: the player reached the goal in Time Attack (Game.onLevelCompleted), before the game
    * records the time. Keeps this run as the stage's ghost if it is the new best time.
    */
   static void onTimeAttackFinished(int level, long timeMs) {
      if (!Extras.ghostRun || !recActive || level != recLevel || recCount < 2 || timeMs <= 0) {
         return;
      }
      if (ghostLevel == level && ghostCount > 0 && timeMs >= ghostRunTimeMs) {
         return; // not faster than the ghost's run
      }
      saveGhost(level, (int) timeMs);
      // the next try races this run
      ghostLevel = -1;
      recActive = false;
   }

   private static String storeName(int level) {
      return "xghost" + level;
   }

   /** Writes the recorded run: version, time, count, then per update x, y, anim, aframe, flags, time. */
   private static void saveGhost(int level, int timeMs) {
      int n = recCount;
      byte[] data = new byte[12 + n * 12];
      int pos = 0;
      pos = putInt(data, pos, 1);
      pos = putInt(data, pos, timeMs);
      pos = putInt(data, pos, n);
      for (int i = 0; i < n; i++) {
         pos = putShort(data, pos, recX[i]);
         pos = putShort(data, pos, recY[i]);
         pos = putShort(data, pos, recAnim[i]);
         data[pos++] = recAFrame[i];
         data[pos++] = recFlags[i];
         pos = putInt(data, pos, recTime[i]);
      }
      RecordStore store = null;
      try {
         store = RecordStore.openRecordStore(storeName(level), true);
         if (store.getNumRecords() > 0) {
            store.setRecord(1, data, 0, data.length);
         } else {
            store.addRecord(data, 0, data.length);
         }
      } catch (Exception e) {
         e.printStackTrace();
      } finally {
         closeQuietly(store);
      }
   }

   private static void loadGhost(int level) {
      ghostLevel = level;
      ghostCount = 0;
      ghostCursor = 0;
      RecordStore store = null;
      try {
         store = RecordStore.openRecordStore(storeName(level), false);
         if (store.getNumRecords() == 0) {
            return;
         }
         byte[] data = store.getRecord(1);
         if (data == null || data.length < 12 || getInt(data, 0) != 1) {
            return;
         }
         int n = getInt(data, 8);
         if (n <= 0 || n > GHOST_MAX || data.length < 12 + n * 12) {
            return;
         }
         ghostX = new short[n];
         ghostY = new short[n];
         ghostAnim = new short[n];
         ghostAFrame = new byte[n];
         ghostFlags = new byte[n];
         ghostTime = new int[n];
         int pos = 12;
         for (int i = 0; i < n; i++) {
            ghostX[i] = (short) getShort(data, pos);
            ghostY[i] = (short) getShort(data, pos + 2);
            ghostAnim[i] = (short) getShort(data, pos + 4);
            ghostAFrame[i] = data[pos + 6];
            ghostFlags[i] = data[pos + 7];
            ghostTime[i] = getInt(data, pos + 8);
            pos += 12;
         }
         ghostCount = n;
         ghostRunTimeMs = getInt(data, 4);
      } catch (Exception e) {
         ghostCount = 0; // no ghost yet (the store doesn't exist) or a damaged one
      } finally {
         closeQuietly(store);
      }
   }

   private static void drawGhost(Player p) {
      if (!Game.extrasTimeAttack() || ghostLevel != Game.levelIndex || ghostCount < 2 || p.sprite == null) {
         return;
      }
      long time = Game.extrasLevelTimeMs();
      // the latest ghost update at or before the level timer (the timer only grows during a run)
      if (ghostCursor >= ghostCount || ghostTime[ghostCursor] > time) {
         ghostCursor = 0;
      }
      while (ghostCursor + 1 < ghostCount && ghostTime[ghostCursor + 1] <= time) {
         ghostCursor++;
      }
      int i = ghostCursor;
      if (ghostTime[i] > time || i == ghostCount - 1 && time - ghostTime[i] > 1000) {
         return; // before the ghost's start, or the ghost has finished
      }
      if ((ghostFlags[i] & 2) != 0) {
         return; // hidden at that moment
      }
      int x = ghostX[i], y = ghostY[i];
      // at 60/120 fps, glide from the previous update's place like the actors do
      if (FrameRate.smooth && i > 0) {
         int alpha = FrameRate.alpha(unleashed.port.Clock.millis()); // PORT (clock)
         x = FrameRate.lerp(ghostX[i - 1], x, alpha, 64);
         y = FrameRate.lerp(ghostY[i - 1], y, alpha, 64);
      }
      int anim = ghostAnim[i];
      if (anim < 0 || anim >= p.sprite.animFirstAFrame.length) {
         return;
      }
      Image img = silhouette(p.sprite, anim, ghostAFrame[i] & 255, ghostFlags[i] & 1, KIND_GHOST);
      drawAt(GameLib.graphics, img, x - Entity.getScrollX(1), y - (Entity.getScrollY(1) - Game.viewOffsetY));
   }

   private static void closeQuietly(RecordStore store) {
      if (store != null) {
         try {
            store.closeRecordStore();
         } catch (Exception ignored) {
            // nothing to do
         }
      }
   }

   private static int putInt(byte[] b, int pos, int v) {
      b[pos] = (byte) (v >> 24);
      b[pos + 1] = (byte) (v >> 16);
      b[pos + 2] = (byte) (v >> 8);
      b[pos + 3] = (byte) v;
      return pos + 4;
   }

   private static int putShort(byte[] b, int pos, int v) {
      b[pos] = (byte) (v >> 8);
      b[pos + 1] = (byte) v;
      return pos + 2;
   }

   private static int getInt(byte[] b, int pos) {
      return (b[pos] & 255) << 24 | (b[pos + 1] & 255) << 16 | (b[pos + 2] & 255) << 8 | b[pos + 3] & 255;
   }

   private static int getShort(byte[] b, int pos) {
      return (short) ((b[pos] & 255) << 8 | b[pos + 1] & 255);
   }
}
