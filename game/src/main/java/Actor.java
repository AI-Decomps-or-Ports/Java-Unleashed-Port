import javax.microedition.lcdui.Graphics;

public class Actor extends Entity {
   int xFixed;
   int yFixed;
   int aframeOffsetXFixed;
   int aframeOffsetYFixed;
   byte layer;
   int type;
   short actorId = 999;
   int visibilityFlags;
   int uniqueId = -1;
   int state;
   int stateArg;
   private int hitPoints = 1;
   int[] bbox;
   int[] params;
   private boolean isUpdatingMotion;
   int velX;
   int velY;
   int flags;
   byte poolIndex = -1;
   short dynamicSlot = -1;
   private boolean animationCompleted;
   static Player player;
   static Actor playerLinkActor;
   static Actor bossActor;
   static Actor bossAuxiliaryActor;
   static Actor[] bossSpawnedHazards;
   static Actor encounterZoneActor;
   // PORT (frame rate): package access so FrameRate can save and restore it around in-between frames.
   static int[] bossEffectData;
   private static boolean[] encounterPositionEnabled;
   public static Actor collisionProbeActor;
   Actor attachedActor;
   private static Actor encounterTargetActor;
   /** A table no code reads; the original's optimizer removed the field but kept its initializer. */
   private static final int[] unusedPattern = new int[]{1, 2, 1, 2, 1, 1, 2, 2};
   static int[] scratchInts = new int[32];
   public byte[][] tileCollisionResults;
   public int tileCollisionFlags;
   public static int[][] pathData = new int[100][];
   /**
    * PORT (stages125, docs/STAGES125.md): on a stage checked against the 240x320 jar, every path as that
    * build has it (the same layout as pathData, in its own pixels, 8.8; null for a path whose vertices it
    * lacks). The player follows paths in that build's units (Player.advanceAlongPath): slopes, steps and
    * segment ends are integer maths that depend on the scale.
    */
   static int[][] stages125JarPaths;
   /** PORT (stages125): true while pathData is stages125JarPaths and the player's position is in that build's pixels. */
   static boolean stages125InJarSpace;
   /** PORT (stages125): the player's protection pose is on: no other actor is updated (only set on a 240x320 stage). */
   static boolean stages125PlayerOnly;
   /** PORT (stages125): the frame this actor draws meets the 240x320 screen, in widescreen the wider picture (Game.shouldDrawActor, stages125DrawRect). */
   boolean stages125DrawnInView;
   /** PORT (stages125): the last path move ran in the 240x320 units (its velX, velY are that build's). */
   static boolean stages125MovedInJarSpace;
   /** PORT (stages125): during the player's scaled move, its speeds in the 240x320 units; a latch that used them. */
   static int stages125MoveSpeedX, stages125MoveSpeedY;
   static boolean stages125ScaledMove, stages125LatchedInJarUnits;
   /**
    * PORT (stages125): the player's position in the 240x320 build's pixels (8.8), with the game position it
    * was last written to: while the game position is unchanged the exact value is kept (the game position
    * is the 4/5, truncated), so the player moves as that build's numbers do; changed elsewhere, it is worked
    * out again from the game position.
    */
   int s125JarX, s125JarY, s125JarPathX, s125JarPathY;
   /**
    * PORT (stages125, docs/STAGES125.md): an item's icon flying to the HUD on a 240x320 stage, kept as that build
    * keeps it: its screen place in its pixels (velX, velY its step there); s125Icon marks such an icon.
    */
   int s125IconX, s125IconY;
   boolean s125Icon;
   int s125SeenX = Integer.MIN_VALUE, s125SeenY = Integer.MIN_VALUE, s125SeenPathX = Integer.MIN_VALUE, s125SeenPathY = Integer.MIN_VALUE;

   final int s125JarX() {
      if (this.xFixed != this.s125SeenX) {
         this.s125JarX = unleashed.stages125.Stages125.jarPosition(this.xFixed);
         this.s125SeenX = this.xFixed;
      }
      return this.s125JarX;
   }

   final int s125JarY() {
      if (this.yFixed != this.s125SeenY) {
         this.s125JarY = unleashed.stages125.Stages125.jarPosition(this.yFixed);
         this.s125SeenY = this.yFixed;
      }
      return this.s125JarY;
   }

   final int s125JarPathX() {
      if (this.pathXFixed != this.s125SeenPathX) {
         // on the player's own position (an attach): its exact value
         this.s125JarPathX = this.pathXFixed == this.s125SeenX ? this.s125JarX : unleashed.stages125.Stages125.jarPosition(this.pathXFixed);
         this.s125SeenPathX = this.pathXFixed;
      }
      return this.s125JarPathX;
   }

   final int s125JarPathY() {
      if (this.pathYFixed != this.s125SeenPathY) {
         // on the player's own position (an attach): its exact value
         this.s125JarPathY = this.pathYFixed == this.s125SeenY ? this.s125JarY : unleashed.stages125.Stages125.jarPosition(this.pathYFixed);
         this.s125SeenPathY = this.pathYFixed;
      }
      return this.s125JarPathY;
   }

   /** PORT (stages125): sets the position from 240x320 values (8.8): exact there, 4/5 in game pixels. */
   final void s125SetJarPosition(int x, int y) {
      this.s125JarX = x;
      this.s125JarY = y;
      this.xFixed = this.s125SeenX = unleashed.stages125.Stages125.toGame(x);
      this.yFixed = this.s125SeenY = unleashed.stages125.Stages125.toGame(y);
   }

   final void s125SetJarPathPosition(int x, int y) {
      this.s125JarPathX = x;
      this.s125JarPathY = y;
      this.pathXFixed = this.s125SeenPathX = unleashed.stages125.Stages125.toGame(x);
      this.pathYFixed = this.s125SeenPathY = unleashed.stages125.Stages125.toGame(y);
   }

   /** PORT (stages125): path {@code path} in the 240x320 build's pixels (stages125JarPaths) on a 240x320 stage, else null. */
   static int[] stages125JarPath(int path) {
      return stages125HasJarPath(path) ? stages125JarPaths[path] : null;
   }

   /** PORT (stages125): the 240x320 path table may be used for path {@code path}. */
   static boolean stages125HasJarPath(int path) {
      return stages125JarPaths != null && path >= 0 && path < stages125JarPaths.length && stages125JarPaths[path] != null
         && unleashed.stages125.Stages125.scalesPlayer();
   }

   /**
    * PORT (stages125): inside the 240x320 units (stages125InJarSpace), runs a tile test in game pixels: the
    * position goes to game pixels for it, and comes back exact unless the tile test moved the actor.
    * Returns {x, y} in that build's pixels.
    */
   final void s125TilesFromJarSpace(int which) {
      int jx = this.xFixed, jy = this.yFixed;
      int gx = unleashed.stages125.Stages125.toGame(jx), gy = unleashed.stages125.Stages125.toGame(jy);
      this.xFixed = gx;
      this.yFixed = gy;
      try {
         if (which == 0) {
            this.bbox[BOX_BOTTOM] -= 409; // 2 of its pixels
            this.sampleTileCollisions();
            this.bbox[BOX_BOTTOM] += 409;
         } else {
            player.resolveGroundContact();
         }
      } finally {
         this.xFixed = this.xFixed == gx ? jx : unleashed.stages125.Stages125.jarPosition(this.xFixed);
         this.yFixed = this.yFixed == gy ? jy : unleashed.stages125.Stages125.jarPosition(this.yFixed);
      }
   }
   public static int pathCount;
   public static int segmentStartXFixed;
   public static int segmentEndXFixed;
   public static int segmentStartYFixed;
   public static int segmentEndYFixed;
   public short pathIndex = -1;
   public short pathSegmentIndex;
   public int pathXFixed;
   public int pathYFixed;
   public boolean pathForward;
   public int pathSpeedFixed;
   public int pathSlopeAccelerationFixed;
   public static int pathSegmentTagFilter = -1;
   private static int[] tempRect = new int[4];
   private static boolean isHandlingTileCollision;
   private static final int[] bossActionPattern = new int[]{0, 1, 0, 1, 0, 2, 1, 1, 0, 1};
   static int cameraSmoothingCountdown = 0;
   private static final boolean[][] encounterPositionPatterns = new boolean[][]{
      {true, false, true, false, true},
      {false, true, false, true, false},
      {true, true, true, false, false},
      {false, false, true, true, true},
      {true, true, false, true, true}
   };
   private static int[][] lineRectIntersectionPoints = new int[2][2];
   byte stateFrameCounter = 0;
   private static byte[][] playerLinkStartOffsets = new byte[][]{{0, -20}, {0, -18}, {1, -17}, {-1, -21}, {-1, -18}, {-2, -19}, {2, -18}, {-15, 33}};
   private static byte[][] playerLinkFirstEndOffsets = new byte[][]{
      {-12, -26},
      {-12, -14},
      {-11, -26},
      {-9, -15},
      {-12, -20},
      {-6, -11},
      {-10, -18},
      {-1, -7},
      {-9, -10},
      {4, -8},
      {-7, -8},
      {5, -9},
      {-4, -11},
      {9, -10},
      {-15, 14},
      {-7, 16}
   };
   private static byte[][] playerLinkSecondEndOffsets = new byte[][]{
      {-12, -24},
      {-12, -16},
      {-11, -23},
      {-10, -17},
      {-9, -17},
      {-8, -13},
      {-7, -14},
      {-3, -10},
      {-6, -9},
      {-1, -7},
      {-4, -10},
      {2, -10},
      {-1, -11},
      {5, -10},
      {-14, 16},
      {-9, 17}
   };
   public static int suppressRingSpawnSoundFlag = 0;
   static int updatedDynamicSlot = -1;

   // ---------------------------------------------------------------------------------------
   // Named constants. They are compile-time constants, so javac inlines them and the compiled
   // code is the same as with the plain numbers. Meanings come from reading the code; see also
   // docs/objects.md.
   // ---------------------------------------------------------------------------------------

   /** Actor type: generic sprite, scenery or flagged collision object. */
   private static final int TYPE_GENERIC = Integer.MIN_VALUE;
   /** Actor type: region trigger that runs an action when watched actors are inside it. */
   private static final int TYPE_REGION_TRIGGER = 37;
   /** Actor type: region trigger that starts or stops scripted tasks. */
   private static final int TYPE_REGION_TASK_TRIGGER = 38;
   /** Actor type: trigger that tests the state of other actors. */
   private static final int TYPE_STATE_TRIGGER = 39;
   /** Actor type: camera region that limits the camera while the player is inside. */
   private static final int TYPE_CAMERA_REGION = 40;
   /** Actor type: object that plays an animation when the player comes near or touches it. */
   private static final int TYPE_PROXIMITY_ANIMATED = 41;
   /** Actor type: swinging chain of links the player can hang on. */
   private static final int TYPE_SWING_CHAIN = 42;
   /** Actor type: moving platform that can also collapse. */
   private static final int TYPE_MOVING_PLATFORM = 44;
   /** Actor type: lift that carries the player upward. */
   private static final int TYPE_LIFT = 45;
   /** Actor type: enemy-group encounter zone (see encounterZoneActor). */
   private static final int TYPE_ENCOUNTER_ZONE = 48;
   /** Actor type: short-lived animated effect that can hurt the player. */
   private static final int TYPE_HAZARD_EFFECT = 49;
   /** Actor type: hazard that starts moving when the player enters its region. */
   private static final int TYPE_REGION_HAZARD = 50;
   /** Actor type: checkpoint. */
   private static final int TYPE_CHECKPOINT = 51;
   /** Actor type: object that gives the player rings when touched. */
   private static final int TYPE_RING_REWARD = 52;
   /** Actor type: platform moving back and forth inside a rectangle; can crush the player. */
   private static final int TYPE_CRUSHING_PLATFORM = 53;
   /** Actor type: hazard that hurts the player on touch. */
   private static final int TYPE_TOUCH_HAZARD = 54;
   /** Actor type: the scrolling-stage boss (second boss kind; see bossActor). */
   private static final int TYPE_SCROLLING_BOSS = 55;
   /** Actor type: object with no update of its own (use unknown). */
   private static final int TYPE_INERT = 56;
   /** Actor type: falling hazard spawned in groups during the scrolling boss fight. */
   private static final int TYPE_BOSS_FALLING_HAZARD = 58;
   /** Actor type: moving hazard spawned during a boss encounter. */
   private static final int TYPE_BOSS_MOVING_HAZARD = 59;
   /** Actor type: companion actor linked to the scrolling boss (see bossAuxiliaryActor). */
   private static final int TYPE_BOSS_COMPANION = 60;
   /** Actor type: sprite placed relative to the camera (parallax decoration). */
   private static final int TYPE_PARALLAX_SPRITE = 61;
   /** Actor type: object that activates or synchronizes a boss encounter. */
   private static final int TYPE_ENCOUNTER_SWITCH = 62;
   /** Actor type: emitter that spawns TYPE_FALLING_HAZARD actors. */
   private static final int TYPE_HAZARD_EMITTER = 63;
   /** Actor type: falling hazard spawned by TYPE_HAZARD_EMITTER. */
   private static final int TYPE_FALLING_HAZARD = 64;
   /** Actor type: animated moving hazard or projectile. */
   private static final int TYPE_PROJECTILE = 65;
   /** Actor type: display-only actor made by the four-argument constructor. */
   private static final int TYPE_DISPLAY = 99;
   /** Actor type: spring or other launcher that throws the player. */
   private static final int TYPE_LAUNCHER = 65537;
   /** Actor type: breakable object (for example an item box). */
   private static final int TYPE_BREAKABLE = 65538;
   /** Actor type: the laser boss (first boss kind; see bossActor). */
   private static final int TYPE_LASER_BOSS = 65539;
   /** Actor type: patrolling enemy. */
   private static final int TYPE_ENEMY = 65542;
   /** Actor type: ring or other collectible. */
   private static final int TYPE_COLLECTIBLE = 65543;
   /** Actor type: enemy that leaps at the player. */
   private static final int TYPE_LEAPING_ENEMY = 65545;
   /** Actor type: tether / hook that links the player to a point (see playerLinkActor). */
   private static final int TYPE_PLAYER_LINK = 65547;
   /** Actor type: level-data alias of TYPE_ENEMY with another animation set; becomes TYPE_ENEMY. */
   private static final int TYPE_ENEMY_ALT = 65548;
   /** Actor type: the player. */
   private static final int TYPE_PLAYER = 196608;
   /** Actor type: short-lived animated effect, removed when its animation ends. */
   private static final int TYPE_EFFECT = 1073741824;

   /** drawFlags bit: sprite mirrored horizontally. Clear means the actor faces right. */
   private static final int DRAW_FLIP_X = 1;
   /** drawFlags bit: sprite mirrored vertically. */
   private static final int DRAW_FLIP_Y = 2;
   /** drawFlags bit: actor is disabled: neither updated nor drawn (Game.shouldUpdateActor). */
   private static final int DRAW_DISABLED = 262144;
   /**
    * drawFlags bit: actor is activated: Game.shouldUpdateActor updates it when VISIBLE_NEAR and
    * Game.shouldDrawActor draws it when VISIBLE_ON_SCREEN (see DRAW_ACTIVE_IF_VISIBLE).
    */
   private static final int DRAW_ACTIVE = 2097152;
   /** drawFlags bit: actor is not drawn (scripted tasks use it to hide the player). */
   private static final int DRAW_HIDDEN = 8388608;
   /** drawFlags bit: the current animation plays once and holds its last frame (ANIM_ONCE). */
   private static final int DRAW_PLAY_ONCE = 4096;
   /** drawFlags bit: the current animation plays backward (ANIM_REVERSE). */
   private static final int DRAW_PLAY_BACKWARD = 8192;
   /** drawFlags bit: a non-player actor moves along its path (pathIndex) instead of freely. */
   private static final int DRAW_FOLLOWS_PATH = 2048;
   /**
    * drawFlags bit: advanceAnimation moves the actor (moveWithCollisionChecks): once if no frame
    * step is due this call, otherwise once after each frame step it processes. So it moves at
    * least once per call while its animation runs.
    */
   private static final int DRAW_MOVE_WITH_ANIM = 33554432;
   /** drawFlags bit: the animation clock is stopped. */
   private static final int DRAW_ANIM_PAUSED = 536870912;
   /**
    * drawFlags bit: together with DRAW_ACTIVE, the actor is updated and drawn whenever
    * visibilityFlags is nonzero (either visibility bit), instead of needing VISIBLE_NEAR to be
    * updated and VISIBLE_ON_SCREEN to be drawn. It does not reach actors whose visibilityFlags is
    * 0 (for example more than a screen width from the player); Game's checks reject those first.
    */
   private static final int DRAW_ACTIVE_IF_VISIBLE = 4194304;
   /**
    * drawFlags bit: actor is updated whenever visibilityFlags is nonzero, even when not
    * activated (Game.shouldUpdateActor).
    */
   private static final int DRAW_ALWAYS_UPDATE = 1073741824;
   /**
    * drawFlags bit: actor is drawn whenever visibilityFlags is nonzero, even when not activated
    * (Game.shouldDrawActor).
    */
   private static final int DRAW_ALWAYS_DRAW = Integer.MIN_VALUE;

   /**
    * flags bits 0..3 are the sides on which the player touches this actor (CONTACT_* bits; the
    * touch makes the player stand on it or get hurt) and bit 4 their CONTACT_ALWAYS_TEST option;
    * bits 5..8 are the sides on which it is solid and bit 9 their CONTACT_ALWAYS_TEST option (the
    * same bits shifted left by this amount). getActorContactMask ignores any higher bits.
    */
   private static final int FLAG_SOLID_SIDES_SHIFT = 5;
   /** flags mask: any touch side (bits 0..3) or solid side (bits 5..8) is set. */
   private static final int FLAG_ANY_CONTACT_SIDE = 495;
   /** flags value: the scrolling boss's back can be stood on (touch top, solid front and back). */
   private static final int FLAG_BOSS_STANDABLE = 385;
   /** flags bit: an attached player is moved along with this actor. */
   private static final int FLAG_CARRIES_PLAYER = 1024;
   /** flags bit: the player's tether can latch onto this actor (hook point, swing chain). */
   private static final int FLAG_HOOK_POINT = 8192;
   /** flags bit: a player riding this actor is kept on its top when its animation changes. */
   private static final int FLAG_KEEPS_RIDER_ON_TOP = 16384;
   /** flags bit: bumping into its side only slows the player down instead of stopping it. */
   private static final int FLAG_SOFT_SIDES = 32768;
   /** flags bit: landing on or bumping under it does not zero the player's velY. */
   private static final int FLAG_KEEPS_PLAYER_VEL_Y = 65536;
   /** flags bit: can be hit by the tether and targeted by the player's attacks. */
   private static final int FLAG_ATTACK_TARGET = 262144;
   /** flags bit: hurts the player when touched. */
   private static final int FLAG_HURTS_ON_CONTACT = 524288;
   /** flags bit: is hit by TYPE_HAZARD_EFFECT actors. */
   private static final int FLAG_HIT_BY_HAZARD_EFFECTS = 1048576;
   /** flags bit: is hit by TYPE_REGION_HAZARD actors. */
   private static final int FLAG_HIT_BY_REGION_HAZARDS = 2097152;
   /** flags bit: the actor removes itself when its animation completes. */
   private static final int FLAG_REMOVE_WHEN_ANIM_DONE = 1073741824;

   /** visibilityFlags bit: the actor's bounds overlap the on-screen update rectangle. */
   private static final int VISIBLE_ON_SCREEN = 1;
   /** visibilityFlags bit: the actor is inside the larger near-camera rectangle. */
   private static final int VISIBLE_NEAR = 2;

   /** Key mask (Game key bits): left d-pad plus the 1, 4 and 7 keys. */
   private static final int KEYS_LEFT = 4242;
   /** Key mask (Game key bits): right d-pad plus the 3, 6 and 9 keys. */
   private static final int KEYS_RIGHT = 8776;
   /** Key mask (Game key bits): up d-pad plus the 1, 2 and 3 keys. */
   private static final int KEYS_UP = 1038;

   /** Camera region limit bit (params[2] of TYPE_CAMERA_REGION): limit the camera's left edge. */
   private static final int CAMERA_LIMIT_LEFT = 1;
   /** Camera region limit bit: limit the camera's top edge. */
   private static final int CAMERA_LIMIT_TOP = 2;
   /** Camera region limit bit: limit the camera's right edge. */
   private static final int CAMERA_LIMIT_RIGHT = 4;
   /** Camera region limit bit: limit the camera's bottom edge. */
   private static final int CAMERA_LIMIT_BOTTOM = 8;

   /** Enemy state: first update; starts the boss music for special enemies (params[21] > 0). */
   private static final int ENEMY_STATE_INIT = 1024;
   /** Enemy state: walking back and forth between params[4] and params[5]. */
   private static final int ENEMY_STATE_PATROL = 1;
   /** Enemy state: turning around at the end of the patrol range. */
   private static final int ENEMY_STATE_TURN = 2;
   /** Enemy state: wind-up animation before a charge. */
   private static final int ENEMY_STATE_WINDUP = 4;
   /** Enemy state: charging at the player. */
   private static final int ENEMY_STATE_CHARGE = 8;
   /** Enemy state: defeated and knocked away. */
   private static final int ENEMY_STATE_KNOCKED_OUT = 16;
   /** Enemy state: death animation, then removed. */
   private static final int ENEMY_STATE_DYING = 32;
   /** Enemy state: moving back to its home position (params[6], params[7]). */
   private static final int ENEMY_STATE_RETURN_HOME = 64;
   /** Enemy state: hit but still alive (hit reaction animation). */
   private static final int ENEMY_STATE_HIT = 256;
   /** Enemy state: hit by the player's spin / combo attack and pushed back. */
   private static final int ENEMY_STATE_COMBO_HIT = 512;

   /** Collectible reward (params[1]): one ring, plus a little boost. */
   private static final int REWARD_RING = 1;
   /** Collectible reward: boost energy. */
   private static final int REWARD_BOOST = 2;
   /** Collectible reward: five rings, plus a little boost. */
   private static final int REWARD_RING_BUNDLE = 4;
   /** Collectible reward: timed protection (player.params[25]). */
   private static final int REWARD_TIMED_PROTECTION = 8;
   /** Collectible reward: one-hit shield (player.params[24]). */
   private static final int REWARD_SHIELD = 16;
   /** Collectible reward: extra life. */
   private static final int REWARD_EXTRA_LIFE = 32;

   /** onActorInteraction kind: plain contact or a body attack by the player. */
   private static final int HIT_CONTACT = 0;
   /** onActorInteraction kind: hit by the player's tether (playerLinkActor). */
   private static final int HIT_TETHER = 1;
   /** onActorInteraction kind: hit by the player's spin / combo attack (tryPlayerSpinAttack). */
   private static final int HIT_SPIN_ATTACK = 2;
   /** onActorInteraction kind: hit by a TYPE_HAZARD_EFFECT actor. */
   private static final int HIT_HAZARD_EFFECT = 3;
   /** onActorInteraction kind: hit by a TYPE_REGION_HAZARD actor. */
   private static final int HIT_REGION_HAZARD = 4;
   /** onActorInteraction kind (on the player): kills at once. */
   private static final int HIT_INSTANT_KILL = 5;

   /** setAnim option: restart the animation even if it is already playing. */
   private static final int ANIM_RESTART = 1;
   /** setAnim option: keep velX (otherwise it is set to 0). */
   private static final int ANIM_KEEP_VEL_X = 2;
   /** setAnim option: keep velY (otherwise it is set to 0). */
   private static final int ANIM_KEEP_VEL_Y = 4;
   /** setAnim option: keep pathSpeedFixed (otherwise it is set to 0). */
   private static final int ANIM_KEEP_PATH_SPEED = 8;
   /** setAnim option: move the actor down by the bottom of its bbox before and after the change. */
   private static final int ANIM_SHIFT_BY_BBOX_BOTTOM = 32;
   /** setAnim option: play backward, starting from the last frame. */
   private static final int ANIM_REVERSE = 64;
   /** setAnim option: play once and hold the last frame instead of looping. */
   private static final int ANIM_ONCE = 128;
   /** setAnim option (player only): do not swap in the path-following variant of the animation. */
   private static final int ANIM_NO_PATH_VARIANT = 256;

   /** tileCollisionFlags bit: sample the wall tiles ahead when moving horizontally. */
   private static final int TILE_TEST_WALLS = 1;
   /** tileCollisionFlags bit: sample the tiles below when falling and above when rising. */
   private static final int TILE_TEST_VERTICAL = 2;
   /** tileCollisionFlags bit: always sample the tiles under the feet (TILE_ROW_GROUND). */
   private static final int TILE_TEST_GROUND = 4;
   /** tileCollisionFlags bit: hitting a wall sets velX to 0. */
   private static final int TILE_STOP_AT_WALL = 8;
   /** tileCollisionFlags bit: hitting a floor or ceiling sets velY to 0. */
   private static final int TILE_STOP_AT_FLOOR = 16;
   /** tileCollisionFlags bit: on a wall hit, snap the actor's side to the tile edge. */
   private static final int TILE_SNAP_TO_WALL = 32;
   /** tileCollisionFlags bit: on a floor or ceiling hit, snap the actor to the tile edge. */
   private static final int TILE_SNAP_TO_FLOOR = 64;

   /** tileCollisionFlags bit reused by enemies: tough enemy (more than 3 hits, own hit animations). */
   private static final int ENEMY_TOUGH = 128;
   /** tileCollisionFlags preset: walls and floors, stop and snap on both axes (the default). */
   private static final int TILES_SOLID_BODY = TILE_TEST_WALLS | TILE_TEST_VERTICAL | TILE_STOP_AT_WALL
         | TILE_STOP_AT_FLOOR | TILE_SNAP_TO_WALL | TILE_SNAP_TO_FLOOR;

   /** tileCollisionResults row: tiles at the leading side (walls). */
   static final int TILE_ROW_WALL = 0;
   /** tileCollisionResults row: tiles below (falling) or above (rising). */
   static final int TILE_ROW_VERTICAL = 1;
   /** tileCollisionResults row: tiles under the feet. */
   static final int TILE_ROW_GROUND = 2;
   /** tileCollisionResults summary bit: a solid tile (code 1) was found. */
   static final int TILE_HIT_SOLID = 16;
   /**
    * tileCollisionResults summary bit: a code-2 tile was found below the actor (set only by the
    * downward and ground samples). Code 2 is not solid: resolveTileCollisions neither snaps nor
    * stops on it. The player dies when its ground row reports it (Player.checkLethalTileContact).
    * It marks deadly ground: the Android port's stage converter, reading the retail levels, found
    * code 2 on spike pits and pit bottoms (port docs/ADVANCE.md, "Collision codes"). Other actors
    * ignore it.
    */
   static final int TILE_HIT_LETHAL = 32;

   /** tileCollisionResults[row] index of the row's summary byte: sample count (TILE_COUNT_MASK) and TILE_HIT_* bits. */
   static final int TILE_SUMMARY = 0;
   /** tileCollisionResults[row] index of the first sample; the samples follow in order. */
   static final int TILE_FIRST_SAMPLE = 1;
   /** Mask of the sample count in a row's TILE_SUMMARY byte (Player reads count = summary {@code & 15}). */
   static final int TILE_COUNT_MASK = 15;

   // ---------------------------------------------------------------------------------------
   // Array slot names used by more than one class (see CONTRIBUTING.md, "Naming array slots").
   // Package-private so Player and Game can use them; javac inlines them like the numbers.
   // ---------------------------------------------------------------------------------------

   /** Authored level params (levelParams, shared layout of most kinds): facing, 0 = right (setFacingFlag). */
   static final int LP_FACING = 0;
   /** Authored level params: variant, selects the animation (8 = REWARD_RING for a collectible). */
   static final int LP_VARIANT = 1;
   /** Authored level params: draw layer. */
   static final int LP_LAYER = 2;

   /** pathData[path] slot: path flags (getPathFlags). */
   static final int PATH_FLAGS = 0;
   /** pathData[path] slot: segment count (getPathSegmentCount). */
   static final int PATH_SEGMENT_COUNT = 1;
   /** pathData[path] slot: bounds, left (world 8.8, padded by 48 pixels). */
   static final int PATH_LEFT = 2;
   /** pathData[path] slot: bounds, top. */
   static final int PATH_TOP = 3;
   /** pathData[path] slot: bounds, right. */
   static final int PATH_RIGHT = 4;
   /** pathData[path] slot: bounds, bottom. */
   static final int PATH_BOTTOM = 5;
   /** pathData[path] slot: first vertex (x, y pairs; then segment lengths, then segment flags). */
   static final int PATH_VERTICES = 6;

   /** params of a collectible (type 65543): 1 for a scattered ring (bounces, ages, vanishes after Player.P_SCATTERED_RING_LIFETIME). */
   static final int COLLECTIBLE_SCATTERED = 2;

   /** params of a swing chain (TYPE_SWING_CHAIN): link count (authored segment count; the last link is this - 1). */
   static final int SWING_LINK_COUNT = 3;
   /** params of a swing chain: swing angle, 8.8 (angle = {@code value >> 8}; animation frame = value / 2275). */
   static final int SWING_ANGLE = 6;
   /** params of a swing chain: the link the player hangs from (9 pixels per link; slides to the last link). */
   static final int SWING_PLAYER_LINK = 7;
   /** params of a swing chain: angle step per update (+-2275). */
   static final int SWING_ANGLE_STEP = 8;
   /** params of a swing chain: direction, 0 = angle increasing, 1 = decreasing (also flips the player). */
   static final int SWING_DIRECTION = 9;
   /** params of a swing chain: delay counter before the player can grab again (state 2). */
   static final int SWING_REGRAB_TIMER = 10;

   /** params of the player's link (tether) actor: flight angle; copied to player.params[Player.P_LAUNCH_ANGLE]. */
   static final int LINK_ANGLE = 3;
   /** params of the player's link actor: arm-throw charge power (capped at Player's ARM_MAX_POWER). */
   static final int LINK_POWER = 4;

   // scratchInts is a shared output buffer: its slots mean what the method that last filled it says.
   /** scratchInts after selectPathAnimation: the draw flags. */
   static final int SCRATCH_DRAW_FLAGS = 0;
   /** scratchInts after findNearestGrabTarget / findNearestDirectionalTarget: the distance. */
   static final int SCRATCH_DISTANCE = 0;
   /** scratchInts after writeSegmentNormalVelocity: velocity x. */
   static final int SCRATCH_VEL_X = 0;
   /** scratchInts after writeSegmentNormalVelocity: velocity y. */
   static final int SCRATCH_VEL_Y = 1;
   /** scratchInts after tryAdvancePathSegment: the segment. */
   static final int SCRATCH_SEGMENT = 0;
   /** scratchInts after tryAdvancePathSegment: x on the path. */
   static final int SCRATCH_PATH_X = 1;
   /** scratchInts after tryAdvancePathSegment: y on the path. */
   static final int SCRATCH_PATH_Y = 2;
   /**
    * scratchInts after findMovementSegmentIntersection / intersectLines (the crossing point, read by
    * tryAttachToPath) and writePositionAlongSegment (the new point): x.
    */
   static final int SCRATCH_X = 0;
   /** scratchInts after the same methods as SCRATCH_X: y. */
   static final int SCRATCH_Y = 1;
   /** scratchInts after projectVelocityOntoPath: the speed along the path. */
   static final int SCRATCH_PATH_SPEED = 0;
   /** scratchInts after writeWorldBoundsToScratch(SCRATCH_BOX_A): the first box (the other actor / the player), BOX_* layout. */
   static final int SCRATCH_BOX_A = 0;
   /** scratchInts after writeWorldBoundsToScratch(SCRATCH_BOX_B): the second box (this actor), BOX_* layout; rectsOverlapScratch tests A against B. */
   static final int SCRATCH_BOX_B = 4;

   // ---- Array slot names used only or mainly in Actor (see CONTRIBUTING.md, "Naming array slots").
   // Package-private like the shared ones above; javac inlines them like the numbers. ----

   /** saveState array: uniqueId. Game keeps these arrays for checkpoint restarts. */
   static final int SAVED_UNIQUE_ID = 0;
   /** saveState array: xFixed. */
   static final int SAVED_X = 1;
   /** saveState array: yFixed. */
   static final int SAVED_Y = 2;
   /** saveState array: aframeOffsetXFixed. */
   static final int SAVED_AFRAME_OFFSET_X = 3;
   /** saveState array: aframeOffsetYFixed. */
   static final int SAVED_AFRAME_OFFSET_Y = 4;
   /** saveState array: drawFlags. */
   static final int SAVED_DRAW_FLAGS = 5;
   /** saveState array: state (0 for a camera region). */
   static final int SAVED_STATE = 6;
   /** saveState array: stateArg. Index 8 is never written or read. */
   static final int SAVED_STATE_ARG = 7;
   /** saveState array: animation. */
   static final int SAVED_ANIM = 9;
   /** saveState array: animation frame (written, not read back by loadState). */
   static final int SAVED_AFRAME = 10;
   /** saveState array: params[0]; params[i] is at SAVED_PARAMS + i. */
   static final int SAVED_PARAMS = 11;

   /** params of a scripted task actor (any type): x step per task update, 8.8; set by Game's TASK_OP_SET_PARAMS, applied by applyParamDisplacement. */
   static final int TASK_STEP_X = 0;
   /** params of a scripted task actor: y step per task update, 8.8 (see TASK_STEP_X). */
   static final int TASK_STEP_Y = 1;

   /** params of TYPE_PARALLAX_SPRITE: its level x in pixels (updateParallaxPosition). */
   static final int PARALLAX_HOME_X = 2;
   /** params of TYPE_PARALLAX_SPRITE: its level y in pixels. */
   static final int PARALLAX_HOME_Y = 3;

   /** levelParams of a launcher: launch velX in pixels per frame (stored at 95 %). */
   static final int LAUNCHER_LP_VEL_X = 2;
   /** levelParams of a launcher: launch velY in pixels per frame (stored at 95 %). */
   static final int LAUNCHER_LP_VEL_Y = 3;
   /** levelParams of a launcher: draw layer. */
   static final int LAUNCHER_LP_LAYER = 4;
   /** levelParams of a launcher: 1 = no gravity after the launch (port editor's "no gravity"). */
   static final int LAUNCHER_LP_NO_GRAVITY = 5;
   /** levelParams of a launcher: 1 = no air control after the launch (port editor's "no control"). */
   static final int LAUNCHER_LP_NO_CONTROL = 6;
   /** params of TYPE_LAUNCHER: variant, also its idle animation and the snap point for the player. */
   static final int LAUNCHER_VARIANT = 0;
   /** params of TYPE_LAUNCHER: player velX given by the launch, pixels per frame. */
   static final int LAUNCHER_VEL_X = 1;
   /** params of TYPE_LAUNCHER: player velY given by the launch, pixels per frame. */
   static final int LAUNCHER_VEL_Y = 2;
   /** params of TYPE_LAUNCHER: the player's animation after the launch. */
   static final int LAUNCHER_PLAYER_ANIM = 3;
   /** params of TYPE_LAUNCHER: the launcher's own launch animation. */
   static final int LAUNCHER_ANIM = 4;
   /** params of TYPE_LAUNCHER: the player state the launch sets (16 airborne, 0 ground). */
   static final int LAUNCHER_PLAYER_STATE = 5;
   /** params of TYPE_LAUNCHER: 1 until the first update restores the idle animation. */
   static final int LAUNCHER_RESET_ANIM = 6;
   /** params of TYPE_LAUNCHER: 1 once the player is off it; a launch needs it and clears it. */
   static final int LAUNCHER_ARMED = 7;
   /** params of TYPE_LAUNCHER: 1 = the launch adds air flag 256 (Player's AIR_NO_GRAVITY). */
   static final int LAUNCHER_NO_GRAVITY = 8;
   /** params of TYPE_LAUNCHER: 1 = the launch adds air flags 192 (Player's AIR_NO_CONTROL_RISING / FALLING). */
   static final int LAUNCHER_NO_CONTROL = 9;

   /** levelParams of an enemy (TYPE_ENEMY, TYPE_LEAPING_ENEMY): region x offset in pixels. */
   static final int ENEMY_LP_REGION_X = 2;
   /** levelParams of an enemy: region y offset in pixels. */
   static final int ENEMY_LP_REGION_Y = 3;
   /** levelParams of an enemy: region width in pixels. */
   static final int ENEMY_LP_REGION_WIDTH = 4;
   /** levelParams of an enemy: region height in pixels. */
   static final int ENEMY_LP_REGION_HEIGHT = 5;
   /** levelParams of an enemy: draw layer. */
   static final int ENEMY_LP_LAYER = 6;
   /** levelParams of TYPE_ENEMY: encounter group (copied to ENEMY_GROUP). */
   static final int ENEMY_LP_GROUP = 7;
   /** levelParams of TYPE_ENEMY: wave in the group (copied to ENEMY_WAVE). */
   static final int ENEMY_LP_WAVE = 8;
   /** levelParams of TYPE_ENEMY: hits it takes (copied to ENEMY_HITS_LEFT). */
   static final int ENEMY_LP_HITS = 9;
   /** params of TYPE_ENEMY: patrol left end (world x). params[BOX_*] is its activation region. */
   static final int ENEMY_PATROL_LEFT = 4;
   /** params of TYPE_ENEMY: patrol right end (world x). */
   static final int ENEMY_PATROL_RIGHT = 5;
   /** params of TYPE_ENEMY: x where the last charge started, and the x it walks back to (ENEMY_STATE_RETURN_HOME). */
   static final int ENEMY_CHARGE_START_X = 6;
   /** params of TYPE_ENEMY: home y (the spawn y), walked back to when it differs. */
   static final int ENEMY_HOME_Y = 7;
   /** params of TYPE_ENEMY: walk animation (33 marks a variant that a tether or power hit does not knock back). */
   static final int ENEMY_ANIM_WALK = 8;
   /** params of TYPE_ENEMY: turn animation. */
   static final int ENEMY_ANIM_TURN = 9;
   /** params of TYPE_ENEMY: wind-up animation before a charge. */
   static final int ENEMY_ANIM_WINDUP = 10;
   /** params of TYPE_ENEMY: charge animation. */
   static final int ENEMY_ANIM_CHARGE = 11;
   /** params of TYPE_ENEMY: flattened animation (hit by the spinning player or a rolling hazard). */
   static final int ENEMY_ANIM_FLATTENED = 12;
   /** params of TYPE_ENEMY: death animation (then removed). */
   static final int ENEMY_ANIM_DEATH = 13;
   /** params of TYPE_ENEMY: knocked-away animation (plain hit). */
   static final int ENEMY_ANIM_KNOCKED_AWAY = 14;
   /** params of TYPE_ENEMY: hit-reaction animation; toggles 7 and 8 (9 and 10 for the second set), the higher one after a heavy hit. */
   static final int ENEMY_ANIM_HIT = 15;
   /** params of TYPE_ENEMY: encounter group, the actorId of its TYPE_ENCOUNTER_ZONE. */
   static final int ENEMY_GROUP = 16;
   /** params of TYPE_ENEMY: the encounter wave it appears in. */
   static final int ENEMY_WAVE = 17;
   /** params of TYPE_ENEMY: hits left (more than 3 makes it ENEMY_TOUGH); drawn over it while hit. */
   static final int ENEMY_HITS_LEFT = 18;
   /**
    * params of TYPE_ENEMY: above 0 for a big enemy: it starts the boss music (port docs/EXTRAS.md, BOSS
    * track), survives plain hits and gets the encounter banner. Set to 0 at init and nowhere else.
    */
   static final int ENEMY_BIG = 21;
   /** params of TYPE_ENEMY: tough enemy's hit animation for the player's combo animation 230. */
   static final int ENEMY_ANIM_COMBO_A = 22;
   /** params of TYPE_ENEMY: tough enemy's hit animation for combo animation 231. */
   static final int ENEMY_ANIM_COMBO_B = 23;
   /** params of TYPE_ENEMY: tough enemy's hit animation for combo animation 232; also its push-back animation. */
   static final int ENEMY_ANIM_COMBO_C = 24;
   /** params of TYPE_LEAPING_ENEMY: 1 once it is hit (it falls and plays its defeat animation). params[BOX_*] is its trigger region. */
   static final int LEAPER_HIT = 4;

   /** levelParams of a collectible: number of copies the level loader adds in a row. */
   static final int COLLECTIBLE_LP_COPY_COUNT = 3;
   /** levelParams of a collectible: x step between copies, pixels. */
   static final int COLLECTIBLE_LP_COPY_STEP_X = 4;
   /** levelParams of a collectible: y step between copies, pixels. */
   static final int COLLECTIBLE_LP_COPY_STEP_Y = 5;
   /** params of TYPE_COLLECTIBLE: variant, its idle animation (8 ring, 3 boost, 6 shield, 0 ring bundle, 13 life, 10 protection). */
   static final int COLLECTIBLE_VARIANT = 0;
   /** params of TYPE_COLLECTIBLE: the reward, a REWARD_* value. */
   static final int COLLECTIBLE_REWARD = 1;
   /** params of TYPE_COLLECTIBLE: age of a scattered ring in milliseconds. */
   static final int COLLECTIBLE_AGE = 3;
   /** params of TYPE_COLLECTIBLE: gravity added to a scattered ring's velY each update (256; 0 once on a path). */
   static final int COLLECTIBLE_GRAVITY = 4;
   /** params of TYPE_COLLECTIBLE: 1 for a HUD pickup icon, which moves in screen coordinates. */
   static final int COLLECTIBLE_SCREEN_ICON = 5;
   /** params of TYPE_COLLECTIBLE: 1 once the ring magnet pulls it toward the player. */
   static final int COLLECTIBLE_ATTRACTED = 6;
   /** params of TYPE_COLLECTIBLE: number of copies the level loader adds (Game.instantiateLevelActor). */
   static final int COLLECTIBLE_COPY_COUNT = 7;
   /** params of TYPE_COLLECTIBLE: x step between copies, pixels. */
   static final int COLLECTIBLE_COPY_STEP_X = 8;
   /** params of TYPE_COLLECTIBLE: y step between copies, pixels. */
   static final int COLLECTIBLE_COPY_STEP_Y = 9;

   /** params of the region triggers (TYPE_REGION_TRIGGER, TYPE_REGION_TASK_TRIGGER): width in pixels. */
   static final int TRIGGER_WIDTH = 0;
   /** params of the region triggers: height in pixels. */
   static final int TRIGGER_HEIGHT = 1;
   /** params of the region triggers: action, 0 activate / start, 1 deactivate / stop, 2 checkpoint, 3 level complete. */
   static final int TRIGGER_ACTION = 2;
   /** params of the region triggers: first of three watched actor ids. */
   static final int TRIGGER_WATCHED_IDS = 3;
   /** params of the region triggers: first of three target actor ids (task ids for the task trigger). */
   static final int TRIGGER_TARGET_IDS = 6;
   /** params of TYPE_STATE_TRIGGER: condition (% 10: 0/3 destroyed, 1/4 active, 2/5 inactive; below 10 enables). */
   static final int STATE_TRIGGER_CONDITION = 0;
   /** params of TYPE_STATE_TRIGGER: first of three watched actor ids. */
   static final int STATE_TRIGGER_WATCHED_IDS = 1;
   /** params of TYPE_STATE_TRIGGER: first of three target actor ids or task ids. */
   static final int STATE_TRIGGER_TARGET_IDS = 4;

   /** params of TYPE_CAMERA_REGION: width of the camera area, pixels. */
   static final int CAMERA_REGION_WIDTH = 0;
   /** params of TYPE_CAMERA_REGION: height of the camera area, pixels. */
   static final int CAMERA_REGION_HEIGHT = 1;
   /** params of TYPE_CAMERA_REGION: CAMERA_LIMIT_* bits. */
   static final int CAMERA_REGION_LIMITS = 2;
   /** params of TYPE_CAMERA_REGION: trigger rectangle x offset, pixels. */
   static final int CAMERA_REGION_TRIGGER_X = 3;
   /** params of TYPE_CAMERA_REGION: trigger rectangle y offset, pixels. */
   static final int CAMERA_REGION_TRIGGER_Y = 4;
   /** params of TYPE_CAMERA_REGION: trigger rectangle width, pixels (the laser boss uses it as the arena width). */
   static final int CAMERA_REGION_TRIGGER_WIDTH = 5;
   /** params of TYPE_CAMERA_REGION: trigger rectangle height, pixels. */
   static final int CAMERA_REGION_TRIGGER_HEIGHT = 6;

   /** levelParams of a swing chain: initial swing direction (copied to SWING_DIRECTION). */
   static final int SWING_LP_DIRECTION = 5;
   /** params of a swing chain: animation of its head (drawChain). */
   static final int SWING_HEAD_ANIM = 0;
   /** params of a swing chain: palette of its sprite (drawChain). */
   static final int SWING_PALETTE = 4;

   /** params of TYPE_MOVING_PLATFORM: variant, its idle animation (+1 touched, +2 returning; 15 and 21 crumble). */
   static final int PLATFORM_VARIANT = 0;
   /** params of TYPE_MOVING_PLATFORM: axis, 0 = x, 1 = y. */
   static final int PLATFORM_AXIS = 3;
   /** params of TYPE_MOVING_PLATFORM: speed (authored in pixels, stored 8.8). */
   static final int PLATFORM_SPEED = 4;
   /** params of TYPE_MOVING_PLATFORM: frames it waits at each end. */
   static final int PLATFORM_WAIT = 5;
   /** params of TYPE_MOVING_PLATFORM: travel distance, 8.8, signed; flips at each end. */
   static final int PLATFORM_TRAVEL = 6;
   /** params of TYPE_MOVING_PLATFORM: x where the current leg started. */
   static final int PLATFORM_START_X = 7;
   /** params of TYPE_MOVING_PLATFORM: y where the current leg started. */
   static final int PLATFORM_START_Y = 8;
   /** params of TYPE_MOVING_PLATFORM: wait counter. */
   static final int PLATFORM_WAIT_COUNTER = 9;

   /** levelParams of a lift: ride duration (copied to LIFT_DURATION). */
   static final int LIFT_LP_DURATION = 1;
   /** params of TYPE_LIFT: ride duration; the ride ends when LIFT_RIDE_COUNTER / 2 reaches it. */
   static final int LIFT_DURATION = 0;
   /** params of TYPE_LIFT: home x, restored after the ride. */
   static final int LIFT_HOME_X = 1;
   /** params of TYPE_LIFT: home y. */
   static final int LIFT_HOME_Y = 2;
   /** params of TYPE_LIFT: ride counter (drawActor shows the countdown). */
   static final int LIFT_RIDE_COUNTER = 3;

   /** params of both bosses: the authored variant (record param 1); nothing reads it. */
   static final int BOSS_VARIANT = 0;
   /** params of both bosses: health (laser boss 8, scrolling boss 6); Game's boss meter reads it. */
   static final int BOSS_HEALTH = 1;
   /** params of both bosses: the state BOSS_STATE_GOTO_PENDING switches to. */
   static final int BOSS_PENDING_STATE = 10;
   /** params of the laser boss: attack counter, an index into bossActionPattern (prepareBossState). */
   static final int BOSS_ATTACK_INDEX = 23;
   /** params of both bosses: phase, 0 then 1 (laser boss: second phase at health 5; scrolling boss: last phase). */
   static final int BOSS_PHASE = 25;
   /** params of the laser boss: fly-by timer (state 1, 60 updates). */
   static final int LASER_BOSS_FLYBY_TIMER = 2;
   /** params of the laser boss: laser origin x. */
   static final int LASER_BOSS_ORIGIN_X = 5;
   /** params of the laser boss: laser origin y. */
   static final int LASER_BOSS_ORIGIN_Y = 6;
   /** params of the laser boss: x of the spot it fires from (updateBossApproach). */
   static final int LASER_BOSS_SPOT_X = 7;
   /** params of the laser boss: y of that spot. */
   static final int LASER_BOSS_SPOT_Y = 8;
   /** params of the laser boss: chase timer (state 6, 40 updates). */
   static final int LASER_BOSS_CHASE_TIMER = 9;
   /** params of the laser boss: effect frame counter in the drop states, beam pattern timer in states 37 and 38. */
   static final int LASER_BOSS_EFFECT_COUNTER = 11;
   /** params of the laser boss: countdown, the warning frame in state 16 and the wait in state 39. */
   static final int LASER_BOSS_COUNTDOWN = 12;
   /** params of the laser boss: time left on the ground (state 9, 80 updates). */
   static final int LASER_BOSS_GROUND_TIMER = 13;
   /** params of the laser boss: first laser end x in pixels, -1 when off. */
   static final int LASER_BOSS_END1_X = 16;
   /** params of the laser boss: first laser end y in pixels. */
   static final int LASER_BOSS_END1_Y = 17;
   /** params of the laser boss: second laser end x in pixels (phase 1), -1 when off. */
   static final int LASER_BOSS_END2_X = 18;
   /** params of the laser boss: second laser end y in pixels. */
   static final int LASER_BOSS_END2_Y = 19;
   /** params of the laser boss: step of the laser sweep (updateBossLaserSweep). */
   static final int LASER_BOSS_SWEEP_STEP = 20;
   /** params of the laser boss: spread of the beam markers (bossEffectData). */
   static final int LASER_BOSS_BEAM_SPREAD = 28;
   /** params of the laser boss: sweep direction, 0 = rightward (player on the left), 1 = leftward. */
   static final int LASER_BOSS_SWEEP_DIRECTION = 29;
   /** bossEffectData of the laser boss: x of the first of its 7 beams (the others follow). */
   static final int LASER_BEAM_X = 0;
   /** bossEffectData of the laser boss: y of the beams. */
   static final int LASER_BEAM_Y = 7;
   /** params of the scrolling boss: shockwave marker x in level pixels (states 21, 22). */
   static final int SCROLL_BOSS_MARKER_X = 7;
   /** params of the scrolling boss: shockwave marker y in screen pixels. */
   static final int SCROLL_BOSS_MARKER_Y = 8;
   /** params of the scrolling boss: chase timer (state 23, 40 updates). */
   static final int SCROLL_BOSS_CHASE_TIMER = 9;
   /** params of the scrolling boss: grab-attack frame counter (a target every 8 frames). */
   static final int SCROLL_BOSS_GRAB_COUNTER = 15;
   /** params of the scrolling boss: grab marker x, relative to the camera, which drawActor subtracts again (port docs/GAME-CHANGES.md). */
   static final int SCROLL_BOSS_GRAB_MARKER_X = 16;
   /** params of the scrolling boss: grab marker y in pixels. */
   static final int SCROLL_BOSS_GRAB_MARKER_Y = 17;
   /** params of the scrolling boss: arena left edge (follows the camera). */
   static final int SCROLL_BOSS_ARENA_LEFT = 21;
   /** params of the scrolling boss: arena right edge. */
   static final int SCROLL_BOSS_ARENA_RIGHT = 22;
   /** params of the scrolling boss: next attack, 1 = charge (state 20), 2 = grab (state 1). */
   static final int SCROLL_BOSS_NEXT_ATTACK = 23;
   /** params of the scrolling boss: x where the next falling hazard drops (state 28). */
   static final int SCROLL_BOSS_DROP_X = 24;
   /** bossEffectData of the scrolling boss: grab targets, 3 ints each (at target * 3): x. */
   static final int GRAB_TARGET_X = 0;
   /** bossEffectData grab target: y, where its falling hazard stops. */
   static final int GRAB_TARGET_Y = 1;
   /** bossEffectData grab target: marker animation frame, counting down from 9. */
   static final int GRAB_TARGET_MARKER_FRAME = 2;
   /** params of the boss hazards (TYPE_BOSS_FALLING_HAZARD, TYPE_BOSS_MOVING_HAZARD): animation. */
   static final int BOSS_HAZARD_ANIM = 0;
   /** params of TYPE_BOSS_FALLING_HAZARD: its grab target (0..2), or -1 for one that falls to the ground. */
   static final int BOSS_HAZARD_TARGET = 1;
   /** params of TYPE_BOSS_MOVING_HAZARD: direction, 0 = right, else left. */
   static final int BOSS_HAZARD_DIRECTION = 1;
   /** params of TYPE_BOSS_COMPANION: the state it switches to from state 1, or -1 (hidden). */
   static final int COMPANION_PENDING_STATE = 1;
   /** params of TYPE_HAZARD_EMITTER: drops left. */
   static final int EMITTER_DROPS_LEFT = 0;
   /** params of TYPE_FALLING_HAZARD: the y it falls to, pixels. */
   static final int FALLING_HAZARD_TARGET_Y = 0;

   /** levelParams of an encounter zone: x offset of the zone (left = x - (this + width) / 2), pixels. */
   static final int ZONE_LP_OFFSET_X = 1;
   /** levelParams of an encounter zone: y offset (top = y - (this + height) / 2), pixels. */
   static final int ZONE_LP_OFFSET_Y = 2;
   /** levelParams of an encounter zone: width, pixels. */
   static final int ZONE_LP_WIDTH = 3;
   /** levelParams of an encounter zone: height, pixels. */
   static final int ZONE_LP_HEIGHT = 4;
   /** levelParams of an encounter zone: last wave. */
   static final int ZONE_LP_LAST_WAVE = 5;
   /** levelParams of an encounter zone: draw layer. */
   static final int ZONE_LP_LAYER = 6;
   /** params of TYPE_ENCOUNTER_ZONE: current wave (from 1). params[BOX_*] is the zone. */
   static final int ZONE_WAVE = 4;
   /** params of TYPE_ENCOUNTER_ZONE: last wave. */
   static final int ZONE_LAST_WAVE = 5;
   /** params of TYPE_ENCOUNTER_ZONE: 1 while the current wave still has enemies. */
   static final int ZONE_WAVE_HAS_ENEMIES = 6;
   /** params of TYPE_ENCOUNTER_ZONE: enemies of the zone left (scoreboard digits). */
   static final int ZONE_ENEMY_COUNT = 7;
   /** params of TYPE_ENCOUNTER_ZONE: scoreboard x, screen pixels. */
   static final int ZONE_SCOREBOARD_X = 8;
   /** params of TYPE_ENCOUNTER_ZONE: scoreboard y, screen pixels (slides up to 30). */
   static final int ZONE_SCOREBOARD_Y = 9;
   /** params of TYPE_ENCOUNTER_ZONE: frames before the scoreboard slides (30). */
   static final int ZONE_SCOREBOARD_DELAY = 10;
   /** params of TYPE_ENCOUNTER_ZONE: 1 while the scoreboard is shown (the player is in the zone). */
   static final int ZONE_SCOREBOARD_SHOWN = 11;
   /** params of TYPE_ENCOUNTER_ZONE: big-enemy banner x, screen pixels. */
   static final int ZONE_BANNER_X = 12;
   /** params of TYPE_ENCOUNTER_ZONE: big-enemy banner y (slides to 100, then fades out by 8). */
   static final int ZONE_BANNER_Y = 13;
   /** params of TYPE_ENCOUNTER_ZONE: banner blink counter (0..5). */
   static final int ZONE_BANNER_BLINK = 14;
   /** params of TYPE_ENCOUNTER_ZONE: 1 once the big-enemy banner is on. */
   static final int ZONE_BANNER_ON = 15;

   /** levelParams of TYPE_REGION_HAZARD and TYPE_CRUSHING_PLATFORM: rectangle x offset, pixels. */
   static final int RECT_LP_X = 1;
   /** levelParams of those types: rectangle y offset, pixels. */
   static final int RECT_LP_Y = 2;
   /** levelParams of those types: rectangle width, pixels. */
   static final int RECT_LP_WIDTH = 3;
   /** levelParams of those types: rectangle height, pixels. */
   static final int RECT_LP_HEIGHT = 4;
   /** levelParams of TYPE_REGION_HAZARD: draw layer. */
   static final int REGION_HAZARD_LP_LAYER = 5;
   /** levelParams of TYPE_CRUSHING_PLATFORM: axis (copied to CRUSHER_AXIS). */
   static final int CRUSHER_LP_AXIS = 5;
   /** levelParams of TYPE_CRUSHING_PLATFORM: direction, 0 = toward smaller coordinates. */
   static final int CRUSHER_LP_DIRECTION = 6;
   /** levelParams of TYPE_CRUSHING_PLATFORM: speed, pixels. */
   static final int CRUSHER_LP_SPEED = 7;
   /** levelParams of TYPE_CRUSHING_PLATFORM: draw layer. */
   static final int CRUSHER_LP_LAYER = 8;
   /** params of TYPE_CRUSHING_PLATFORM: axis, 1 = x, else y. params[BOX_*] is the rectangle it moves in. */
   static final int CRUSHER_AXIS = 4;
   /** params of TYPE_CRUSHING_PLATFORM: the authored direction. */
   static final int CRUSHER_DIRECTION = 5;
   /** params of TYPE_CRUSHING_PLATFORM: signed speed, 8.8. */
   static final int CRUSHER_SPEED = 6;
   /** params of type 47 (identity unknown, no creator in this build): durability. params[BOX_*] are its world bounds. */
   static final int DAMAGEABLE_DURABILITY = 12;

   /** Contact side bit (getActorContactMask, low bits of flags): other is on top. */
   private static final int CONTACT_TOP = 1;
   /** Contact side bit: other is underneath. */
   private static final int CONTACT_BOTTOM = 2;
   /** Contact side bit: other is in front (the side this actor faces). */
   private static final int CONTACT_FRONT = 4;
   /** Contact side bit: other is behind. */
   private static final int CONTACT_BACK = 8;
   /** Contact option bit: test the sides even when the actors are not moving toward each other. */
   private static final int CONTACT_ALWAYS_TEST = 16;

   /** Speed-limit argument meaning "no limit" (adjustFacingRelativeVelocityX). */
   private static final int NO_SPEED_LIMIT = 2139062143;
   /** Boss state that switches to the pending state stored in params[BOSS_PENDING_STATE]. */
   private static final int BOSS_STATE_GOTO_PENDING = 13;

   /** Clears every per-actor field back to its default so a pooled actor can be reused. */
   public final void resetActor() {
      this.reset();
      this.s125Icon = false; // PORT (stages125): a reused actor is no 240x320 HUD icon any more
      this.xFixed = 0;
      this.yFixed = 0;
      this.aframeOffsetXFixed = 0;
      this.aframeOffsetYFixed = 0;
      this.layer = 0;
      this.type = 0;
      this.actorId = 999;
      this.visibilityFlags = 0;
      this.uniqueId = -1;
      this.state = 0;
      this.stateArg = 0;
      this.hitPoints = 1;
      this.bbox = null;
      this.params = null;
      this.isUpdatingMotion = false;
      this.velX = 0;
      this.velY = 0;
      this.flags = 0;
      this.poolIndex = -1;
      this.dynamicSlot = -1;
      this.animationCompleted = false;
      this.attachedActor = null;
      this.tileCollisionResults = null;
      this.pathIndex = -1;
      this.pathSegmentIndex = 0;
      this.pathXFixed = 0;
      this.pathYFixed = 0;
      this.pathForward = false;
      this.pathSpeedFixed = 0;
      this.pathSlopeAccelerationFixed = 0;
      this.stateFrameCounter = 0;
   }

   /**
    * Forgets all static actor references (player, boss, encounter actors). Called when a level
    * is unloaded or restarted.
    */
   static void clearStaticActors() {
      player = null;
      playerLinkActor = null;
      bossActor = null;
      if (bossSpawnedHazards != null) {
         for (int i = 0; i < bossSpawnedHazards.length; i++) {
            bossSpawnedHazards[i] = null;
         }
      }

      bossSpawnedHazards = null;
      bossEffectData = null;
      encounterPositionEnabled = null;
      bossAuxiliaryActor = null;
      encounterZoneActor = null;
      collisionProbeActor = null;
      updatedDynamicSlot = -1;
   }

   /**
    * Packs position, flags, state, animation and params into an int array so the actor can be
    * restored after a checkpoint restart. Index 8 is left unused; params start at index 11.
    */
   final int[] saveState() {
      int paramCount = this.params != null ? this.params.length : 0;
      int[] saved;
      (saved = new int[paramCount + SAVED_PARAMS])[SAVED_UNIQUE_ID] = this.uniqueId;
      saved[SAVED_X] = this.xFixed;
      saved[SAVED_Y] = this.yFixed;
      saved[SAVED_AFRAME_OFFSET_X] = this.aframeOffsetXFixed;
      saved[SAVED_AFRAME_OFFSET_Y] = this.aframeOffsetYFixed;
      saved[SAVED_DRAW_FLAGS] = super.drawFlags;
      saved[SAVED_STATE] = this.state;
      if (this.type == TYPE_CAMERA_REGION) {
         saved[SAVED_STATE] = 0;
      }

      saved[SAVED_STATE_ARG] = this.stateArg;
      saved[SAVED_ANIM] = this.getAnim();
      saved[SAVED_AFRAME] = this.getAFrame();

      for (int i = 0; i < paramCount; i++) {
         saved[i + SAVED_PARAMS] = this.params[i];
      }

      return saved;
   }

   /** Restores the fields written by saveState() (the reverse of saveState). */
   final void loadState(int[] saved) {
      this.xFixed = saved[SAVED_X];
      this.yFixed = saved[SAVED_Y];
      this.aframeOffsetXFixed = saved[SAVED_AFRAME_OFFSET_X];
      this.aframeOffsetYFixed = saved[SAVED_AFRAME_OFFSET_Y];
      super.drawFlags = saved[SAVED_DRAW_FLAGS];
      this.state = saved[SAVED_STATE];
      this.stateArg = saved[SAVED_STATE_ARG];
      this.setAnim(saved[SAVED_ANIM], 0);
      int paramCount = this.params != null ? this.params.length : 0;

      for (int i = 0; i < paramCount; i++) {
         this.params[i] = saved[i + SAVED_PARAMS];
      }
   }

   /**
    * Recomputes visibilityFlags: VISIBLE_ON_SCREEN if the actor's bounds overlap the camera's
    * update rectangle and VISIBLE_NEAR if it is inside the larger near-camera rectangle. Actors
    * more than a screen width from the player stay invisible (0).
    */
   final void updateVisibility() {
      this.visibilityFlags = 0;
      // PORT (stages125): the 240x320 build has no such distance test (its rectangles alone decide)
      if (!unleashed.stages125.Stages125.playing(Game.levelIndex)
         && (player.xFixed - this.xFixed > Game.viewWidth << 8 || player.xFixed - this.xFixed < -(Game.viewWidth << 8))) {
         return;
      }

      if (this.type == TYPE_MOVING_PLATFORM && this.state == 0) {
         this.setAnim(this.params[PLATFORM_VARIANT], 0);
      }

      int[] box;
      int i;
      if (this.type == TYPE_REGION_TRIGGER
         || this.type == TYPE_REGION_TASK_TRIGGER
         || this.type == TYPE_CAMERA_REGION
         || this.type == TYPE_STATE_TRIGGER
         || this.type == 43
         || this.type == 57
         || this.type == 47
         || this.type == TYPE_ENCOUNTER_ZONE) {
         box = this.updateBoundingBox();

         for (i = 0; i < tempRect.length; i++) {
            tempRect[i] = box[i];
         }
      } else {
         if (super.sprite != null) {
            try {
               super.sprite
                  .getAFrameRect(
                     GameLib.atLeastZero(this.getAnim(), 0),
                     GameLib.atLeastZero(this.getClampedAFrame(), 0),
                     super.sprite
                           .getFrameRectCount(
                              super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0))
                           )
                        - 1,
                     tempRect,
                     super.drawFlags
                  );
               tempRect[BOX_RIGHT] += tempRect[BOX_LEFT];
               tempRect[BOX_BOTTOM] += tempRect[BOX_TOP];
               tempRect[BOX_LEFT] = this.xFixed + (tempRect[BOX_LEFT] << 8);
               tempRect[BOX_RIGHT] = this.xFixed + (tempRect[BOX_RIGHT] << 8);
               tempRect[BOX_TOP] = this.yFixed + (tempRect[BOX_TOP] << 8);
               tempRect[BOX_BOTTOM] = this.yFixed + (tempRect[BOX_BOTTOM] << 8);
            } catch (Exception e) {
               System.out.println("error in screen test act id = " + this.actorId);
               e.printStackTrace();
            }
         }
      }

      if (rectsOverlap(tempRect, Game.updateRect)) {
         this.visibilityFlags |= 1;
      }
      this.stages125DrawnInView = false;
      if (unleashed.stages125.Stages125.scalesPlayer() && super.sprite != null && this.type != TYPE_PLAYER) {
         int[] drawn = new int[4];
         this.stages125DrawnBounds(drawn);
         // widescreen: against all the wider picture shows (Game.stages125DrawRect; the 240x320 screen otherwise)
         int[] view = Game.stages125DrawRect();
         this.stages125DrawnInView = rectsOverlap(drawn, view) || view != Game.updateRect && rectsOverlap(tempRect, view);
      }

      if (pointInRect(this.xFixed, this.yFixed, Game.nearRect)) {
         this.visibilityFlags |= 2;
      }

      if ((this.type == 47 || this.type == 43 || this.type == 57 || this.type == TYPE_ENCOUNTER_ZONE || this.type == TYPE_CAMERA_REGION) && rectsOverlap(tempRect, Game.nearRect)) {
         this.visibilityFlags |= 2;
         if (this.type == 43 || this.type == 57) {
            this.visibilityFlags |= 1;
         }
      }
   }

   /** Returns true if a tile collision code is 1. */
   public static boolean isSolidCollisionCode(int code) {
      if (code == 1) {
          return true;
      } else {
          return false;
      }
   }

   /** Returns true if a tile collision code is 0 (empty). */
   public static boolean isEmptyCollisionCode(int code) {
      if (code == 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Returns true if the point lies inside the rectangle (inclusive). The corners may be given
    * in either order.
    */
   static final boolean pointInRect(int x, int y, int left, int top, int right, int bottom) {
      if (between(x, left, right) && between(y, top, bottom)) {
          return true;
      } else {
          return false;
      }
   }

   /** Returns true if the point lies inside rect {left, top, right, bottom} (inclusive). */
   public static final boolean pointInRect(int x, int y, int[] rect) {
      if (between(x, rect[BOX_LEFT], rect[BOX_RIGHT]) && between(y, rect[BOX_TOP], rect[BOX_BOTTOM])) {
          return true;
      } else {
          return false;
      }
   }

   /** Returns true if two {left, top, right, bottom} rectangles overlap (touching counts). */
   private static boolean rectsOverlap(int[] a, int[] b) {
       if (!(a[BOX_LEFT] <= b[BOX_RIGHT] && a[BOX_RIGHT] >= b[BOX_LEFT] && a[BOX_TOP] <= b[BOX_BOTTOM] && a[BOX_BOTTOM] >= b[BOX_TOP])) {
           return false;
       } else {
           return true;
       }
   }

   /** Returns true if two rectangles given by their edges overlap (touching counts). */
   static final boolean rectsOverlap(int left1, int top1, int right1, int bottom1, int left2, int top2, int right2, int bottom2) {
       if (!(left1 <= right2 && right1 >= left2 && top1 <= bottom2 && bottom1 >= top2)) {
           return false;
       } else {
           return true;
       }
   }

   /**
    * Returns true if the bounding boxes of two actors overlap after each box is stretched by
    * that actor's velocity this frame (a swept test, so fast actors do not pass through each
    * other).
    */
   /**
    * PORT (stages125): the actor's velocity as a move in game pixels. On a 240x320 stage the player's
    * speeds are that build's (moveWithCollisionChecks moves 4/5 of them), so tests that add a speed to a
    * position take 4/5 of the player's; every other actor (and the player elsewhere) as it is.
    */
   /** PORT (stages125): how far apart (8.8) two edges may be here and still meet as on the 240x320 build. */
   private static final int S125_TOUCH = 8;

   static int moveX(Actor a) {
      return a.type == TYPE_PLAYER && !stages125ScaledMove && unleashed.stages125.Stages125.scalesPlayer() ? unleashed.stages125.Stages125.toGame(a.velX) : a.velX;
   }

   static int moveY(Actor a) {
      return a.type == TYPE_PLAYER && !stages125ScaledMove && unleashed.stages125.Stages125.scalesPlayer() ? unleashed.stages125.Stages125.toGame(a.velY) : a.velY;
   }

   private static boolean movingActorsOverlap(Actor a, Actor b) {
      int aExtendLeft = 0;
      int aExtendRight = 0;
      int aExtendUp = 0;
      int aExtendDown = 0;
      int bExtendLeft = 0;
      int bExtendRight = 0;
      int bExtendUp = 0;
      int bExtendDown = 0;
      // PORT (stages125, docs/STAGES125.md): the 240x320 build tests the boxes where they are, without the speeds;
      // edges that meet there (touching counts) may be a few 1/256 apart here (4/5 of its 8.8 values, rounded)
      boolean still = unleashed.stages125.Stages125.scalesPlayer();
      int aVelX = still ? 0 : a.velX, aVelY = still ? 0 : a.velY, bVelX = still ? 0 : b.velX, bVelY = still ? 0 : b.velY;
      if (still) {
         aExtendLeft = aExtendUp = -S125_TOUCH;
         aExtendRight = aExtendDown = S125_TOUCH;
      }
      if (aVelX > 0) {
         aExtendRight = aVelX;
      } else if (aVelX < 0) {
         aExtendLeft = aVelX;
      }

      if (aVelY > 0) {
         aExtendDown = aVelY;
      } else if (aVelY < 0) {
         aExtendUp = aVelY;
      }

      if (bVelX >= 0) {
         bExtendRight = bVelX;
      } else {
         bExtendLeft = bVelX;
      }

      if (bVelY >= 0) {
         bExtendDown = bVelY;
      } else {
         bExtendUp = bVelY;
      }

      return rectsOverlap(
         a.bbox[BOX_LEFT] + a.xFixed + aExtendLeft,
         a.bbox[BOX_TOP] + a.yFixed + aExtendUp,
         a.bbox[BOX_RIGHT] + a.xFixed + aExtendRight,
         a.bbox[BOX_BOTTOM] + a.yFixed + aExtendDown,
         b.bbox[BOX_LEFT] + b.xFixed + bExtendLeft,
         b.bbox[BOX_TOP] + b.yFixed + bExtendUp,
         b.bbox[BOX_RIGHT] + b.xFixed + bExtendRight,
         b.bbox[BOX_BOTTOM] + b.yFixed + bExtendDown
      );
   }

   /**
    * Returns true if the actor's world bounding box overlaps rect {left, top, right, bottom}.
    */
   private static boolean actorOverlapsRect(Actor actor, int[] rect) {
      return rectsOverlap(
         actor.bbox[BOX_LEFT] + actor.xFixed, actor.bbox[BOX_TOP] + actor.yFixed, actor.bbox[BOX_RIGHT] + actor.xFixed, actor.bbox[BOX_BOTTOM] + actor.yFixed, rect[BOX_LEFT], rect[BOX_TOP], rect[BOX_RIGHT], rect[BOX_BOTTOM]
      );
   }

   /** Returns true if actor's position (origin) lies inside container's world bounding box. */
   private static boolean actorOriginInside(Actor actor, Actor container) {
      int t = unleashed.stages125.Stages125.scalesPlayer() ? S125_TOUCH : 0; // PORT (stages125): see movingActorsOverlap
      return pointInRect(
         actor.xFixed, actor.yFixed, container.xFixed + container.bbox[BOX_LEFT] - t, container.yFixed + container.bbox[BOX_TOP] - t, container.xFixed + container.bbox[BOX_RIGHT] + t, container.yFixed + container.bbox[BOX_BOTTOM] + t
      );
   }

   /**
    * Returns true if the player's position lies inside this actor's bbox (used only where bbox
    * holds world coordinates).
    */
   private boolean containsPlayer() {
      return pointInRect(player.xFixed, player.yFixed, this.bbox);
   }

   /**
    * Returns true if rect overlaps the rectangle stored in scratch[4..7]. The two int arguments
    * are not used.
    */
   private static boolean rectsOverlapScratch(int[] rect, int unusedIndex, int[] scratch, int unusedIndex2) {
      if (rect[BOX_LEFT] <= scratch[SCRATCH_BOX_B + BOX_RIGHT] && scratch[SCRATCH_BOX_B + BOX_LEFT] <= rect[BOX_RIGHT] && rect[BOX_TOP] <= scratch[SCRATCH_BOX_B + BOX_BOTTOM] && scratch[SCRATCH_BOX_B + BOX_TOP] <= rect[BOX_BOTTOM]) {
          return true;
      } else {
          return false;
      }
   }

   /** Returns true if value lies between the two bounds (inclusive), in either order. */
   private static boolean between(int value, int bound1, int bound2) {
      if (bound1 < bound2) {
          if (value >= bound1 && value <= bound2) {
              return true;
          } else {
              return false;
          }
      } else {
          if (value >= bound2 && value <= bound1) {
              return true;
          } else {
              return false;
          }
      }
   }

   /** Like between(), but widens the range by margin on both sides. */
   private static boolean betweenWithMargin(int value, int bound1, int bound2, int margin) {
      if (bound1 < bound2) {
          if (value >= bound1 - margin && value <= bound2 + margin) {
              return true;
          } else {
              return false;
          }
      } else {
          if (value >= bound2 - margin && value <= bound1 + margin) {
              return true;
          } else {
              return false;
          }
      }
   }

   /**
    * Approximates sqrt(dx*dx + dy*dy) with shifts and adds: about 0.96*max + 0.40*min. Works in
    * any unit.
    */
   public static final int approxDistance(int dx, int dy) {
      if (dx < 0) {
         dx = -dx;
      }

      if (dy < 0) {
         dy = -dy;
      }

      int minor;
      int major;
      if (dx < dy) {
         minor = dx;
         major = dy;
      } else {
         minor = dy;
         major = dx;
      }

      return (major << 8) + (major << 3) - (major << 4) - (major << 1) + (minor << 7) - (minor << 5) + (minor << 3) - (minor << 1) >> 8;
   }

   /**
    * Returns true if a key pointing AWAY from the way the actor faces is down now
    * (currentlyDown) or was newly pressed this frame (!currentlyDown). Despite the name, this is
    * the "brake / turn around" test: facing right it checks the left keys.
    */
   public boolean isPressingAgainstFacing(boolean currentlyDown) {
      int keys = currentlyDown ? Game.keysDown : Game.keysNewlyPressed;
      if ((super.drawFlags & DRAW_FLIP_X) == 0) {
          if ((keys & KEYS_LEFT) != 0) {
              return true;
          } else {
              return false;
          }
      } else {
          if ((keys & KEYS_RIGHT) != 0) {
              return true;
          } else {
              return false;
          }
      }
   }

   /**
    * Returns true if a key pointing the SAME way the actor faces is down now (currentlyDown) or
    * was newly pressed this frame (!currentlyDown). Despite the name, this is the "accelerate"
    * test: facing right it checks the right keys.
    */
   public boolean isPressingTowardFacing(boolean currentlyDown) {
      int keys = currentlyDown ? Game.keysDown : Game.keysNewlyPressed;
      if ((super.drawFlags & DRAW_FLIP_X) != 0) {
          if ((keys & KEYS_LEFT) != 0) {
              return true;
          } else {
              return false;
          }
      } else {
          if ((keys & KEYS_RIGHT) != 0) {
              return true;
          } else {
              return false;
          }
      }
   }

   /**
    * Creates a pooled actor. type is still 0 here, so the type test always passes: the actor
    * starts with DRAW_MOVE_WITH_ANIM, TILES_SOLID_BODY and the top bit of flags set.
    */
   Actor() {
      this.bbox = new int[4];
      if ((this.type & 2097152) == 0) {
         super.drawFlags = DRAW_MOVE_WITH_ANIM;
         this.tileCollisionFlags = TILES_SOLID_BODY;
         this.flags |= Integer.MIN_VALUE;
      }
   }

   /**
    * Creates an actor at run time (not from the level file): builds a level-style parameter
    * record, stores it in a free Game.dynamicActorParams slot (up to 30) so it survives
    * restarts, then takes a free actor from the pool and initializes it. x and y are in pixels.
    * Returns null if no pool slot is free.
    */
   static Actor createDynamicActor(int actorType, int spriteIndex, int x, int y, short[] extraParams) {
      try {
         int slot = -1;
         short[] record = null;
         if (extraParams != null) {
            (record = new short[extraParams.length + 5 + 2])[Game.REC_FLAGS] = 2; // RECORD_SPAWNED
            record[Game.REC_UNIQUE_ID] = (short)(20000 + (short)(Game.nextDynamicActorId++));
            record[Game.REC_KIND] = (short)spriteIndex;
            record[Game.REC_ACTOR_ID] = record[Game.REC_UNIQUE_ID];
            record[Game.REC_X] = (short)x;
            record[Game.REC_Y] = (short)y;
            record[Game.REC_ACTIVATION] = 1;

            for (int i = Game.REC_PARAMS; i < record.length; i++) {
               record[i] = extraParams[i - 5 - 2];
            }

            for (int j = 0; j < 30; j++) {
               if (Game.dynamicActorParams[j] == null) {
                  Game.dynamicActorParams[j] = record;
                  slot = j;
                  Game.dynamicActorCount++;
                  break;
               }
            }

            if (slot == -1) {
               System.out.println(" dynamic actor out of range 30");
            }
         }

         byte poolSlot;
         if ((poolSlot = Game.findFreeActorSlot()) == -1) {
            System.out.println(" error when createDynamicActor no available actor can get");
            return null;
         } else {
            Actor newActor;
            (newActor = Game.actorPool[poolSlot]).resetActor();
            newActor.poolIndex = poolSlot;
            newActor.dynamicSlot = (short)slot;
            newActor.xFixed = x << 8;
            newActor.yFixed = y << 8;
            newActor.sprite = getSprite(spriteIndex);
            newActor.type = actorType;
            newActor.bbox = new int[4];
            if (record != null) {
               newActor.uniqueId = record[Game.REC_UNIQUE_ID];
            }

            newActor.initFromParams(extraParams);
            Game.addLevelActor(newActor);
            return newActor;
         }
      } catch (Exception e) {
         System.out.println(" err in create dynamic actor");
         return null;
      }
   }

   /**
    * Places a pooled actor at pixel position (x, y), sets its sprite and type, runs type setup
    * from the level parameters and registers it with the level. Called by the level loader.
    */
   static Actor initActor(Actor actor, int actorType, int spriteIndex, int x, int y, short[] levelParams) {
      actor.xFixed = x << 8;
      actor.yFixed = y << 8;
      actor.sprite = getSprite(spriteIndex);
      actor.type = actorType;
      actor.bbox = new int[4];
      actor.s125Icon = false; // PORT (stages125): as resetActor
      actor.initFromParams(levelParams);
      Game.addLevelActor(actor);
      return actor;
   }

   /**
    * Creates a display-only actor (TYPE_DISPLAY) at pixel position (x, y) on the given layer,
    * always drawn.
    */
   Actor(int spriteIndex, int x, int y, int layerValue) {
      this.bbox = new int[4];
      this.xFixed = x << 8;
      this.yFixed = y << 8;
      this.layer = (byte)layerValue;
      this.type = TYPE_DISPLAY;
      super.sprite = getSprite(spriteIndex);
      super.drawFlags = DRAW_ALWAYS_DRAW | 32;
   }

   /**
    * Runs type-specific setup from the level parameters. Types that collide with tiles (and the
    * next actor after Player requests it) get a tileCollisionResults buffer first.
    */
   private void initFromParams(short[] levelParams) {
      int[] paramsCopy = null;
      if (levelParams != null) {
         paramsCopy = new int[levelParams.length];

         for (int i = 0; i < levelParams.length; i++) {
            paramsCopy[i] = levelParams[i];
         }
      }

      switch (this.type) {
         case TYPE_REGION_HAZARD:
         case TYPE_CRUSHING_PLATFORM:
         case TYPE_TOUCH_HAZARD:
         case TYPE_SCROLLING_BOSS:
         case TYPE_BOSS_FALLING_HAZARD:
         case TYPE_BOSS_MOVING_HAZARD:
         case TYPE_BOSS_COMPANION:
         case TYPE_FALLING_HAZARD:
         case TYPE_PROJECTILE:
         case TYPE_LASER_BOSS:
         case 65540:
         case TYPE_ENEMY:
         case TYPE_LEAPING_ENEMY:
         case TYPE_PLAYER:
            this.tileCollisionResults = new byte[3][8];
         default:
            if (Player.allocateCollisionResultsForNextActor == 1) {
               this.tileCollisionResults = new byte[3][8];
               Player.allocateCollisionResultsForNextActor = 0;
            }

            this.initTypeParams(paramsCopy);
      }
   }

   /** Copies a type-42 chain's level data into a fresh params array. Inlined by the original's optimizer. */
   private void initChainParams(int[] levelParams) {
      this.params = new int[11];

      for (int i = 0; i < levelParams.length; i++) {
         this.params[i] = levelParams[i];
      }

      this.layer = (byte)levelParams[LP_LAYER];
      this.params[SWING_DIRECTION] = levelParams[SWING_LP_DIRECTION];
      this.params[SWING_PLAYER_LINK] = this.params[SWING_LINK_COUNT] - 1;
   }

   /** Sets up params and state for this actor's type from its level data. Inlined by the original's optimizer. */
   private void initTypeParams(int[] levelParams) {
      switch (this.type) {
      case TYPE_LAUNCHER:
         this.params = new int[10];
         this.params[LAUNCHER_VARIANT] = levelParams[LP_VARIANT];
         this.params[LAUNCHER_VEL_X] = levelParams[LAUNCHER_LP_VEL_X] * 95 / 100;
         this.params[LAUNCHER_VEL_Y] = levelParams[LAUNCHER_LP_VEL_Y] * 95 / 100;
         this.params[LAUNCHER_NO_GRAVITY] = levelParams[LAUNCHER_LP_NO_GRAVITY];
         this.params[LAUNCHER_NO_CONTROL] = levelParams[LAUNCHER_LP_NO_CONTROL];
         this.setFacingFlag(levelParams[LP_FACING]);
         if (this.params[LAUNCHER_VARIANT] >= 0 && this.params[LAUNCHER_VARIANT] <= 7
            || this.params[LAUNCHER_VARIANT] >= 16 && this.params[LAUNCHER_VARIANT] <= 23
            || this.params[LAUNCHER_VARIANT] >= 57 && this.params[LAUNCHER_VARIANT] <= 64
            || this.params[LAUNCHER_VARIANT] == 54
            || this.params[LAUNCHER_VARIANT] == 55) {
            if (this.params[LAUNCHER_VARIANT] >= 0 && this.params[LAUNCHER_VARIANT] <= 7) {
               this.params[LAUNCHER_PLAYER_ANIM] = 52 + this.params[LAUNCHER_VARIANT];
            } else if (this.params[LAUNCHER_VARIANT] >= 16 && this.params[LAUNCHER_VARIANT] <= 23) {
               this.params[LAUNCHER_PLAYER_ANIM] = 52 + (this.params[LAUNCHER_VARIANT] - 16);
            } else if (this.params[LAUNCHER_VARIANT] >= 57 && this.params[LAUNCHER_VARIANT] <= 64) {
               this.params[LAUNCHER_PLAYER_ANIM] = 52 + (this.params[LAUNCHER_VARIANT] - 57);
            } else if (this.params[LAUNCHER_VARIANT] == 54 || this.params[LAUNCHER_VARIANT] == 55) {
               this.params[LAUNCHER_PLAYER_ANIM] = 54;
            }

            if (this.params[LAUNCHER_VARIANT] == 54 || this.params[LAUNCHER_VARIANT] == 55) {
               this.params[LAUNCHER_ANIM] = this.params[LAUNCHER_VARIANT];
            } else {
               this.params[LAUNCHER_ANIM] = this.params[LAUNCHER_VARIANT] + 8;
            }

            this.params[LAUNCHER_PLAYER_STATE] = 16;
            if (this.params[LAUNCHER_VARIANT] == 16 || this.params[LAUNCHER_VARIANT] == 20) {
               this.params[LAUNCHER_PLAYER_ANIM] = 4;
               this.params[LAUNCHER_PLAYER_STATE] = 0;
            }
         } else {
            if (this.params[LAUNCHER_VARIANT] >= 32 && this.params[LAUNCHER_VARIANT] <= 39) {
               this.params[LAUNCHER_PLAYER_ANIM] = 60 + (this.params[LAUNCHER_VARIANT] - 32);
               if (this.params[LAUNCHER_VEL_Y] > 0) {
                  this.params[LAUNCHER_PLAYER_ANIM] = 66;
               }

               if (this.params[LAUNCHER_VEL_X] < 0) {
                  this.params[LAUNCHER_PLAYER_ANIM] = 64;
               }

               this.params[LAUNCHER_ANIM] = this.params[LAUNCHER_VARIANT];
               this.params[LAUNCHER_PLAYER_STATE] = 16;
            } else if (this.params[LAUNCHER_VARIANT] >= 40 && this.params[LAUNCHER_VARIANT] <= 47) {
               this.params[LAUNCHER_PLAYER_ANIM] = 4;
               this.params[LAUNCHER_ANIM] = this.params[LAUNCHER_VARIANT];
               this.params[LAUNCHER_PLAYER_STATE] = 0;
            }
         }

         this.params[LAUNCHER_RESET_ANIM] = 1;
         this.layer = (byte)levelParams[LAUNCHER_LP_LAYER];
         return;
      case TYPE_TOUCH_HAZARD:
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[levelParams.length];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         this.state = 0;
         return;
      case TYPE_LEAPING_ENEMY:
         this.state = 1;
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[5];
         this.params[BOX_LEFT] = this.xFixed + (levelParams[ENEMY_LP_REGION_X] << 8);
         this.params[BOX_TOP] = this.yFixed + (levelParams[ENEMY_LP_REGION_Y] << 8);
         this.params[BOX_RIGHT] = this.params[BOX_LEFT] + (levelParams[ENEMY_LP_REGION_WIDTH] << 8);
         this.params[BOX_BOTTOM] = this.params[BOX_TOP] + (levelParams[ENEMY_LP_REGION_HEIGHT] << 8);
         this.params[LEAPER_HIT] = 0;
         this.layer = (byte)levelParams[ENEMY_LP_LAYER];
         return;
      case TYPE_ENEMY_ALT:
         this.state = ENEMY_STATE_INIT;
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[25];
         this.params[BOX_LEFT] = this.xFixed + (levelParams[ENEMY_LP_REGION_X] << 8);
         this.params[BOX_TOP] = this.yFixed + (levelParams[ENEMY_LP_REGION_Y] << 8);
         this.params[BOX_RIGHT] = this.params[BOX_LEFT] + (levelParams[ENEMY_LP_REGION_WIDTH] << 8);
         this.params[BOX_BOTTOM] = this.params[BOX_TOP] + (levelParams[ENEMY_LP_REGION_HEIGHT] << 8);
         int patrolLeft = this.params[BOX_LEFT] + 12288;
         int patrolRight = this.params[BOX_RIGHT] - 12288;
         if (patrolLeft < patrolRight) {
            this.params[ENEMY_PATROL_LEFT] = patrolLeft;
            this.params[ENEMY_PATROL_RIGHT] = patrolRight;
         } else {
            this.params[ENEMY_PATROL_LEFT] = this.params[BOX_LEFT];
            this.params[ENEMY_PATROL_RIGHT] = this.params[BOX_RIGHT];
         }

         this.params[ENEMY_CHARGE_START_X] = 0;
         this.params[ENEMY_HOME_Y] = this.yFixed;
         this.params[ENEMY_GROUP] = levelParams[ENEMY_LP_GROUP];
         this.params[ENEMY_WAVE] = levelParams[ENEMY_LP_WAVE];
         this.params[ENEMY_HITS_LEFT] = levelParams[ENEMY_LP_HITS];
         this.params[ENEMY_BIG] = 0;
         switch (levelParams[LP_VARIANT]) {
            case 0:
               this.params[ENEMY_ANIM_WALK] = 0;
               this.params[ENEMY_ANIM_TURN] = 1;
               this.params[ENEMY_ANIM_WINDUP] = 2;
               this.params[ENEMY_ANIM_CHARGE] = 3;
               this.params[ENEMY_ANIM_FLATTENED] = 4;
               this.params[ENEMY_ANIM_DEATH] = 5;
               this.params[ENEMY_ANIM_KNOCKED_AWAY] = 8;
               this.params[ENEMY_ANIM_HIT] = 10;
            default:
               if (this.params[ENEMY_HITS_LEFT] > 3) {
                  this.tileCollisionFlags |= ENEMY_TOUGH;
               }

               this.layer = (byte)levelParams[ENEMY_LP_LAYER];
               this.flags |= FLAG_ATTACK_TARGET | FLAG_HIT_BY_REGION_HAZARDS;
               this.type = TYPE_ENEMY;
               return;
         }
      case TYPE_ENEMY:
         this.state = ENEMY_STATE_INIT;
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[25];
         this.params[BOX_LEFT] = this.xFixed + (levelParams[ENEMY_LP_REGION_X] << 8);
         this.params[BOX_TOP] = this.yFixed + (levelParams[ENEMY_LP_REGION_Y] << 8);
         this.params[BOX_RIGHT] = this.params[BOX_LEFT] + (levelParams[ENEMY_LP_REGION_WIDTH] << 8);
         this.params[BOX_BOTTOM] = this.params[BOX_TOP] + (levelParams[ENEMY_LP_REGION_HEIGHT] << 8);
         int patrolLeft2 = this.params[BOX_LEFT] + 12288;
         int patrolRight2 = this.params[BOX_RIGHT] - 12288;
         if (patrolLeft2 < patrolRight2) {
            this.params[ENEMY_PATROL_LEFT] = patrolLeft2;
            this.params[ENEMY_PATROL_RIGHT] = patrolRight2;
         } else {
            this.params[ENEMY_PATROL_LEFT] = this.params[BOX_LEFT];
            this.params[ENEMY_PATROL_RIGHT] = this.params[BOX_RIGHT];
         }

         this.params[ENEMY_CHARGE_START_X] = 0;
         this.params[ENEMY_HOME_Y] = this.yFixed;
         this.params[ENEMY_GROUP] = levelParams[ENEMY_LP_GROUP];
         this.params[ENEMY_WAVE] = levelParams[ENEMY_LP_WAVE];
         this.params[ENEMY_HITS_LEFT] = levelParams[ENEMY_LP_HITS];
         this.params[ENEMY_BIG] = 0;
         // PORT (stages125): the 240x320 build's robot variants get their animations (none otherwise)
         if (unleashed.stages125.Stages125.playing(Game.levelIndex)) {
            stages125EnemyAnims(this.params, levelParams[LP_VARIANT]);
         }
         switch (levelParams[LP_VARIANT]) {
            case 0:
               this.params[ENEMY_ANIM_WALK] = 0;
               this.params[ENEMY_ANIM_TURN] = 1;
               this.params[ENEMY_ANIM_WINDUP] = 2;
               this.params[ENEMY_ANIM_CHARGE] = 3;
               this.params[ENEMY_ANIM_FLATTENED] = 4;
               this.params[ENEMY_ANIM_DEATH] = 5;
               this.params[ENEMY_ANIM_KNOCKED_AWAY] = 6;
               this.params[ENEMY_ANIM_HIT] = 8;
               this.params[ENEMY_ANIM_COMBO_A] = 13;
               this.params[ENEMY_ANIM_COMBO_B] = 14;
               this.params[ENEMY_ANIM_COMBO_C] = 15;
            default:
               if (this.params[ENEMY_HITS_LEFT] > 3) {
                  this.tileCollisionFlags |= ENEMY_TOUGH;
               }

               this.layer = (byte)levelParams[ENEMY_LP_LAYER];
               this.flags |= FLAG_ATTACK_TARGET | FLAG_HIT_BY_REGION_HAZARDS;
               return;
         }
      case TYPE_COLLECTIBLE:
         this.state = 1;
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[10];
         this.params[COLLECTIBLE_VARIANT] = levelParams[LP_VARIANT];
         this.params[COLLECTIBLE_REWARD] = 0;
         this.params[COLLECTIBLE_SCATTERED] = 0;
         this.params[COLLECTIBLE_AGE] = 0;
         this.params[COLLECTIBLE_GRAVITY] = 256;
         this.params[COLLECTIBLE_SCREEN_ICON] = 0;
         this.params[COLLECTIBLE_ATTRACTED] = 0;
         if (levelParams.length > 3) {
            this.params[COLLECTIBLE_COPY_COUNT] = levelParams[COLLECTIBLE_LP_COPY_COUNT];
            this.params[COLLECTIBLE_COPY_STEP_X] = levelParams[COLLECTIBLE_LP_COPY_STEP_X];
            this.params[COLLECTIBLE_COPY_STEP_Y] = levelParams[COLLECTIBLE_LP_COPY_STEP_Y];
         }

         this.layer = (byte)levelParams[LP_LAYER];
         return;
      case 43: // PORT (stages125): the 240x320 build's 3D dragon pillar (record kind 107; only on its stages)
         this.stages125InitPillar(levelParams);
         return;
      case TYPE_BREAKABLE:
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[levelParams.length];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         this.state = 0;
         super.drawFlags |= DRAW_ALWAYS_UPDATE;
         this.flags |= FLAG_ATTACK_TARGET;
         return;
      case TYPE_INERT:
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[levelParams.length];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         this.layer = (byte)levelParams[LP_LAYER];
         this.state = 0;
         super.drawFlags |= DRAW_ALWAYS_UPDATE;
         return;
      case TYPE_PARALLAX_SPRITE:
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = new int[4];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         this.layer = -10;
         this.params[PARALLAX_HOME_X] = this.xFixed >> 8;
         this.params[PARALLAX_HOME_Y] = this.yFixed >> 8;
         return;
      case TYPE_GENERIC:
      case TYPE_PROXIMITY_ANIMATED:
      case TYPE_CHECKPOINT:
      case TYPE_ENCOUNTER_SWITCH:
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = levelParams;
         this.layer = (byte)this.params[LP_LAYER];
         // The labeled block and the second return reproduce the original's jump layout.
         setState: {
            if (this.type == TYPE_CHECKPOINT) {
               if (this.params[LP_VARIANT] == 0) {
                  this.state = 0;
                  break setState;
               }

               this.state = 2;
            }

            return;
         }

         return;
      case TYPE_REGION_TRIGGER:
      case TYPE_REGION_TASK_TRIGGER:
      case TYPE_STATE_TRIGGER:
      case TYPE_CAMERA_REGION:
         this.params = levelParams;
         this.updateBoundingBox();
         return;
      case TYPE_SWING_CHAIN:
         this.initChainParams(levelParams);
         this.flags |= FLAG_ATTACK_TARGET | FLAG_HOOK_POINT;
         return;
      case TYPE_MOVING_PLATFORM:
         this.params = new int[10];

         for (int i = 0; i < levelParams.length; i++) {
            this.params[i] = levelParams[i];
         }

         this.params[PLATFORM_SPEED] = this.params[PLATFORM_SPEED] << 8;
         this.params[PLATFORM_TRAVEL] = this.params[PLATFORM_TRAVEL] << 8;
         this.params[PLATFORM_START_X] = this.xFixed;
         this.params[PLATFORM_START_Y] = this.yFixed;
         this.layer = 9;
         this.flags |= CONTACT_TOP;
         if (this.params[PLATFORM_VARIANT] == 15) {
            this.drawFlags |= DRAW_ALWAYS_UPDATE;
         }

         return;
      case TYPE_LIFT:
         this.state = 1;
         this.params = new int[4];
         this.params[LIFT_DURATION] = levelParams[LIFT_LP_DURATION];
         this.params[LIFT_HOME_X] = this.xFixed;
         this.params[LIFT_HOME_Y] = this.yFixed;
         this.params[LIFT_RIDE_COUNTER] = 0;
         this.layer = (byte)levelParams[LP_LAYER];
         this.flags |= CONTACT_TOP;
         return;
      case TYPE_LASER_BOSS:
         this.state = 0;
         this.params = new int[30];
         this.params[BOSS_VARIANT] = levelParams[LP_VARIANT];
         this.layer = 19;
         this.tileCollisionFlags = TILE_TEST_VERTICAL | TILE_STOP_AT_FLOOR | TILE_SNAP_TO_FLOOR;
         this.params[BOSS_PHASE] = 0;
         return;
      case TYPE_BOSS_FALLING_HAZARD:
      case TYPE_BOSS_MOVING_HAZARD:
      case 65540:
         this.state = 1;
         this.params = new int[levelParams.length];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         return;
      case TYPE_SCROLLING_BOSS:
         this.state = 0;
         this.params = new int[30];
         this.params[BOSS_VARIANT] = levelParams[LP_VARIANT];
         this.layer = 19;
         this.tileCollisionFlags = TILE_TEST_VERTICAL | TILE_STOP_AT_FLOOR | TILE_SNAP_TO_FLOOR;
         super.drawFlags |= DRAW_ALWAYS_UPDATE;
         super.drawFlags |= DRAW_ALWAYS_DRAW;
         this.params[BOSS_HEALTH] = 6;
         this.params[BOSS_PHASE] = 0;
         return;
      case TYPE_BOSS_COMPANION:
         this.state = 0;
         this.params = new int[levelParams.length];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         return;
      case TYPE_PLAYER_LINK:
         super.drawFlags |= 1082130432;
         playerLinkActor = this;
         this.params = new int[5];
         System.arraycopy(levelParams, 0, this.params, 0, levelParams.length);
         this.layer = 21;
         return;
      case TYPE_ENCOUNTER_ZONE:
         this.state = 0;
         this.params = new int[16];
         this.params[BOX_LEFT] = this.xFixed - ((levelParams[ZONE_LP_OFFSET_X] << 8) + (levelParams[ZONE_LP_WIDTH] << 8)) / 2;
         this.params[BOX_TOP] = this.yFixed - ((levelParams[ZONE_LP_OFFSET_Y] << 8) + (levelParams[ZONE_LP_HEIGHT] << 8)) / 2;
         this.params[BOX_RIGHT] = this.params[BOX_LEFT] + (levelParams[ZONE_LP_WIDTH] << 8);
         this.params[BOX_BOTTOM] = this.params[BOX_TOP] + (levelParams[ZONE_LP_HEIGHT] << 8);
         this.params[ZONE_WAVE] = 1;
         this.params[ZONE_WAVE_HAS_ENEMIES] = 0;
         this.params[ZONE_LAST_WAVE] = levelParams[ZONE_LP_LAST_WAVE];
         this.params[ZONE_SCOREBOARD_X] = 88;
         this.params[ZONE_SCOREBOARD_Y] = 39;
         this.params[ZONE_SCOREBOARD_DELAY] = 0;
         this.params[ZONE_SCOREBOARD_SHOWN] = 0;
         this.params[ZONE_BANNER_X] = 88;
         this.params[ZONE_BANNER_Y] = 0;
         this.params[ZONE_BANNER_BLINK] = 0;
         this.params[ZONE_BANNER_ON] = 0;
         this.layer = (byte)levelParams[ZONE_LP_LAYER];
         encounterZoneActor = this;
         return;
      case TYPE_REGION_HAZARD:
         this.state = 0;
         this.params = new int[4];
         this.params[BOX_LEFT] = this.xFixed + (levelParams[RECT_LP_X] << 8);
         this.params[BOX_TOP] = this.yFixed + (levelParams[RECT_LP_Y] << 8);
         this.params[BOX_RIGHT] = this.params[BOX_LEFT] + (levelParams[RECT_LP_WIDTH] << 8);
         this.params[BOX_BOTTOM] = this.params[BOX_TOP] + (levelParams[RECT_LP_HEIGHT] << 8);
         this.layer = (byte)levelParams[REGION_HAZARD_LP_LAYER];
         this.tileCollisionFlags = TILE_TEST_WALLS | TILE_TEST_VERTICAL | TILE_STOP_AT_FLOOR | TILE_SNAP_TO_WALL | TILE_SNAP_TO_FLOOR;
         super.drawFlags |= DRAW_ALWAYS_UPDATE;
         return;
      case TYPE_RING_REWARD:
         this.state = 0;
         this.setFacingFlag(levelParams[LP_FACING]);
         this.params = levelParams;
         this.layer = (byte)this.params[LP_LAYER];
         return;
      case TYPE_CRUSHING_PLATFORM:
         this.state = 0;
         this.params = new int[7];
         this.params[BOX_LEFT] = this.xFixed + (levelParams[RECT_LP_X] << 8);
         this.params[BOX_TOP] = this.yFixed + (levelParams[RECT_LP_Y] << 8);
         this.params[BOX_RIGHT] = this.params[BOX_LEFT] + (levelParams[RECT_LP_WIDTH] << 8);
         this.params[BOX_BOTTOM] = this.params[BOX_TOP] + (levelParams[RECT_LP_HEIGHT] << 8);
         this.params[CRUSHER_AXIS] = levelParams[CRUSHER_LP_AXIS];
         this.params[CRUSHER_DIRECTION] = levelParams[CRUSHER_LP_DIRECTION];
         if (this.params[CRUSHER_DIRECTION] == 0) {
            this.params[CRUSHER_SPEED] = -(levelParams[CRUSHER_LP_SPEED] << 8);
         } else {
            this.params[CRUSHER_SPEED] = levelParams[CRUSHER_LP_SPEED] << 8;
         }

         this.layer = (byte)levelParams[CRUSHER_LP_LAYER];
         return;
      case TYPE_HAZARD_EMITTER:
         this.state = 0;
         this.params = new int[1];
         this.params[EMITTER_DROPS_LEFT] = levelParams[EMITTER_DROPS_LEFT];
         this.layer = 30;
         return;
      case TYPE_FALLING_HAZARD:
         this.state = 0;
         this.params = new int[1];
         this.params[FALLING_HAZARD_TARGET_Y] = levelParams[FALLING_HAZARD_TARGET_Y];
         this.layer = 30;
         return;
      case TYPE_PROJECTILE:
         this.tileCollisionFlags = TILE_TEST_WALLS | TILE_TEST_VERTICAL | TILE_STOP_AT_FLOOR | TILE_SNAP_TO_WALL | TILE_SNAP_TO_FLOOR;
         break;
      }
   }


   /**
    * Sets DRAW_ACTIVE from bit 0 of mode, and DRAW_ACTIVE_IF_VISIBLE when mode is 10 or more.
    * Called by Game.instantiateLevelActor (also for the copies it makes) with the activation
    * word stored in the actor's level record.
    */
   final void setActivationFlags(int mode) {
      if (mode >= 10) {
         super.drawFlags |= DRAW_ACTIVE_IF_VISIBLE;
      } else {
         super.drawFlags &= ~DRAW_ACTIVE_IF_VISIBLE;
      }

      if ((mode & 1) == 0) {
         super.drawFlags &= ~DRAW_ACTIVE;
         return;
      } else {
         super.drawFlags |= DRAW_ACTIVE;
      }
   }

   /** Sets DRAW_ACTIVE so the actor is updated and drawn. */
   final void activate() {
      super.drawFlags |= DRAW_ACTIVE;
   }

   /**
    * Clears DRAW_ACTIVE and DRAW_ALWAYS_UPDATE. A camera region that is in use also releases
    * the camera.
    */
   final void deactivate() {
      super.drawFlags &= ~DRAW_ACTIVE;
      super.drawFlags &= ~DRAW_ALWAYS_UPDATE;
      if (this.type == TYPE_CAMERA_REGION && this.state == 1 && Game.activeCameraRegionActor == this) {
         Game.activeCameraRegionActor.state = 0;
         Game.activeCameraRegionActor = null;
         this.resetCameraBounds();
      }
   }

   /** Returns true if DRAW_ACTIVE is set. */
   private boolean isActivated() {
      if ((super.drawFlags & DRAW_ACTIVE) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /** Sets or clears DRAW_FLIP_X (true = facing left) and recomputes the bounding box. */
   public final void setFacingFlipped(boolean flipped) {
      if (flipped) {
         super.drawFlags |= DRAW_FLIP_X;
      } else {
         super.drawFlags &= ~DRAW_FLIP_X;
      }

      this.updateBoundingBox();
   }

   /** Faces left (DRAW_FLIP_X) when the level-data orientation value is 1, otherwise right. */
   private void setFacingFlag(int orientation) {
      if (orientation == 1) {
         super.drawFlags |= DRAW_FLIP_X;
         return;
      } else {
         super.drawFlags &= ~DRAW_FLIP_X;
      }
   }

   /** Returns the current animation frame index, clamped to the last frame of the animation. */
   public final int getClampedAFrame() {
      int frameIndex;
      if ((frameIndex = this.getAFrame()) >= this.getAFrameCount()) {
          return this.getAFrameCount() - 1;
      } else {
          return frameIndex;
      }
   }

   /**
    * Copies the current animation frame's offset from the sprite into aframeOffsetXFixed/YFixed
    * (8.8 fixed point), mirrored when the sprite is flipped.
    */
   private void updateAFrameOffsets() {
      if (!(this.getAnim() >= 0 && this.getClampedAFrame() >= 0)) {
          return;
      }
      int aframeIndex = super.sprite.animFirstAFrame[this.getAnim()] + this.getClampedAFrame();
      this.aframeOffsetXFixed = super.sprite.aframeX[aframeIndex] << 8;
      if ((super.drawFlags & DRAW_FLIP_X) != 0) {
            this.aframeOffsetXFixed = -this.aframeOffsetXFixed;
         }
      this.aframeOffsetYFixed = super.sprite.aframeY[aframeIndex] << 8;
      if ((super.drawFlags & DRAW_FLIP_Y) != 0) {
            this.aframeOffsetYFixed = -this.aframeOffsetYFixed;
         }
   }

   /**
    * Recomputes bbox (relative to the actor's position, 8.8 fixed point) and returns it.
    * Trigger types use their params; region types (43, 47, 57, encounter zone) store world
    * bounds in params[0..3]; sprite actors use the current frame's first or last collision
    * rectangle.
    */
   final int[] updateBoundingBox() {
       if (this.type == TYPE_REGION_TRIGGER || this.type == TYPE_REGION_TASK_TRIGGER) {
           this.bbox[BOX_LEFT] = this.xFixed;
           this.bbox[BOX_TOP] = this.yFixed;
           this.bbox[BOX_RIGHT] = this.xFixed + (this.params[TRIGGER_WIDTH] << 8);
           this.bbox[BOX_BOTTOM] = this.yFixed + (this.params[TRIGGER_HEIGHT] << 8);
       } else if (this.type == TYPE_CAMERA_REGION) {
           this.bbox[BOX_LEFT] = this.xFixed + (this.params[CAMERA_REGION_TRIGGER_X] << 8);
           this.bbox[BOX_TOP] = this.yFixed + (this.params[CAMERA_REGION_TRIGGER_Y] << 8);
           this.bbox[BOX_RIGHT] = this.bbox[BOX_LEFT] + (this.params[CAMERA_REGION_TRIGGER_WIDTH] << 8);
           this.bbox[BOX_BOTTOM] = this.bbox[BOX_TOP] + (this.params[CAMERA_REGION_TRIGGER_HEIGHT] << 8);
       } else if (this.type == TYPE_STATE_TRIGGER) {
           this.bbox[BOX_LEFT] = this.xFixed;
           this.bbox[BOX_TOP] = this.yFixed;
           this.bbox[BOX_RIGHT] = this.xFixed + 4096;
           this.bbox[BOX_BOTTOM] = this.yFixed + 4096;
       } else if (this.type == 43 || this.type == 47 || this.type == 57 || this.type == TYPE_ENCOUNTER_ZONE) {
           this.bbox[BOX_LEFT] = this.params[BOX_LEFT];
           this.bbox[BOX_TOP] = this.params[BOX_TOP];
           this.bbox[BOX_RIGHT] = this.params[BOX_RIGHT];
           this.bbox[BOX_BOTTOM] = this.params[BOX_BOTTOM];
       } else if (super.sprite != null) {
           this.updateAFrameOffsets();
           if (!(this.type != TYPE_PLAYER && this.type != TYPE_MOVING_PLATFORM && this.type != TYPE_LIFT && this.type != TYPE_COLLECTIBLE && this.type != TYPE_BREAKABLE && this.type != TYPE_LASER_BOSS && this.type != TYPE_CRUSHING_PLATFORM && this.type != TYPE_TOUCH_HAZARD && this.type != TYPE_ENEMY && this.type != TYPE_SCROLLING_BOSS && this.type != TYPE_BOSS_COMPANION && (this.flags & FLAG_HURTS_ON_CONTACT) == 0)) {
               super.sprite.getAFrameRect(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), 0, this.bbox, super.drawFlags);
               this.bbox[BOX_RIGHT] += this.bbox[BOX_LEFT];
               this.bbox[BOX_BOTTOM] += this.bbox[BOX_TOP];
               this.bbox[BOX_LEFT] -= -(this.aframeOffsetXFixed >> 8);
               this.bbox[BOX_RIGHT] -= -(this.aframeOffsetXFixed >> 8);
               this.bbox[BOX_TOP] -= -(this.aframeOffsetYFixed >> 8);
               this.bbox[BOX_BOTTOM] -= -(this.aframeOffsetYFixed >> 8);
               this.stages125ExactBox(0, true);
           } else {
               super.sprite.getAFrameRect(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), super.sprite.getFrameRectCount(super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0))) - 1, this.bbox, super.drawFlags);
               this.bbox[BOX_RIGHT] += this.bbox[BOX_LEFT];
               this.bbox[BOX_BOTTOM] += this.bbox[BOX_TOP];
               this.stages125ExactBox(super.sprite.getFrameRectCount(super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0))) - 1, false);
           }
           this.bbox[BOX_LEFT] <<= 8;
           this.bbox[BOX_RIGHT] <<= 8;
           this.bbox[BOX_TOP] <<= 8;
           this.bbox[BOX_BOTTOM] <<= 8;
           if (this.stages125BoxExact) {
              this.stages125BoxExact = false;
              System.arraycopy(stages125Box, 0, this.bbox, 0, 4);
           }
       }
       return this.bbox;
   }

   /**
    * Sets bbox from collision rectangle rectIndex of the current frame, adjusted by the frame
    * offset.
    */
   private void updateBoundingBoxFromRect(int rectIndex) {
       if (super.sprite != null) {
           this.updateAFrameOffsets();
           super.sprite.getAFrameRect(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), rectIndex, this.bbox, super.drawFlags);
           this.bbox[BOX_RIGHT] += this.bbox[BOX_LEFT];
           this.bbox[BOX_BOTTOM] += this.bbox[BOX_TOP];
           this.bbox[BOX_LEFT] -= -(this.aframeOffsetXFixed >> 8);
           this.bbox[BOX_RIGHT] -= -(this.aframeOffsetXFixed >> 8);
           this.bbox[BOX_TOP] -= -(this.aframeOffsetYFixed >> 8);
           this.bbox[BOX_BOTTOM] -= -(this.aframeOffsetYFixed >> 8);
           this.bbox[BOX_LEFT] <<= 8;
           this.bbox[BOX_RIGHT] <<= 8;
           this.bbox[BOX_TOP] <<= 8;
           this.bbox[BOX_BOTTOM] <<= 8;
           if (this.stages125ExactBox(rectIndex, true)) {
              this.stages125BoxExact = false;
              System.arraycopy(stages125Box, 0, this.bbox, 0, 4);
           }
       }
   }

   /**
    * Writes the current frame's drawn bounds, in world 8.8 fixed point, into bounds {left, top,
    * right, bottom}.
    */
   private void getWorldAFrameBounds(int[] bounds) {
      if (super.sprite != null) {
         super.sprite.getAFrameBounds(bounds, GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), 0, 0, super.drawFlags);
         bounds[BOX_LEFT] = this.xFixed + (bounds[BOX_LEFT] << 8);
         bounds[BOX_RIGHT] = this.xFixed + (bounds[BOX_RIGHT] << 8);
         bounds[BOX_TOP] = this.yFixed + (bounds[BOX_TOP] << 8);
         bounds[BOX_BOTTOM] = this.yFixed + (bounds[BOX_BOTTOM] << 8);
      }
   }

   /** Returns Game.sprites[spriteIndex], or null if the index is outside 0..100. */
   private static Sprite getSprite(int spriteIndex) {
       if (!(spriteIndex >= 0 && spriteIndex <= 100)) {
           return null;
       } else {
           return Game.sprites[spriteIndex];
       }
   }

   /**
    * Adds amount to the size of velY (keeping its sign); if the sign flips, velY becomes 0. The
    * last two arguments are not used.
    */
   private void adjustVerticalVelocityMagnitude(int amount, boolean unusedFlag, int unusedLimit) {
       int oldVelY = this.velY;
       this.velY += (this.velY >= 0 ? amount : -amount);
       if (this.velY * oldVelY < 0) {
           this.velY = 0;
       }
   }

   /**
    * Changes velX by amount relative to the facing direction: accelerate=true speeds up the way
    * the actor faces, false slows down / pushes backward. With clampBackwardToZero, a result
    * pointing against the facing direction becomes 0 (whatever velX was before, so a backward
    * velX can be clamped or pushed forward, but never left backward). With a maxSpeed other than NO_SPEED_LIMIT, nothing happens if |velX| is already
    * above maxSpeed, and the result is clamped to it.
    */
   public final void adjustFacingRelativeVelocityX(int amount, boolean accelerate, boolean clampBackwardToZero, int maxSpeed) {
      if (!(maxSpeed == NO_SPEED_LIMIT || Math.abs(this.velX) <= maxSpeed)) {
          return;
      }
      if (accelerate) {
            if ((super.drawFlags & DRAW_FLIP_X) == 0) {
               this.velX += amount;
               if (clampBackwardToZero && this.velX < 0) {
                  this.velX = 0;
               }
            } else {
               this.velX -= amount;
               if (clampBackwardToZero && this.velX > 0) {
                  this.velX = 0;
               }
            }
         } else if ((super.drawFlags & DRAW_FLIP_X) == 0) {
            this.velX -= amount;
            if (clampBackwardToZero && this.velX < 0) {
               this.velX = 0;
            }
         } else {
            this.velX += amount;
            if (clampBackwardToZero && this.velX > 0) {
               this.velX = 0;
            }
         }
      if (maxSpeed != NO_SPEED_LIMIT) {
            if (this.velX > maxSpeed) {
               this.velX = maxSpeed;
            }

            if (this.velX < -maxSpeed) {
               this.velX = -maxSpeed;
            }
         }
   }

   /**
    * Per-frame update of one actor, called by the game loop for each level actor. Skips actors
    * that Game.shouldUpdateActor rejects, runs the contact checks against the player
    * (handleActorCollisions) and then dispatches to the behavior for this actor's type. Player
    * overrides this method.
    */
   void updateActor() {
      if (stages125PlayerOnly) {
         return; // PORT (stages125): only the player is updated during the 240x320 build's protection pose
      }
      if (!Game.shouldUpdateActor(this)) {
         return;
      }

      if (this.handleActorCollisions()) {
         return;
      }

      switch (this.type) {
      case TYPE_LAUNCHER:
         this.updatePlayerLauncher();
         return;
      case 43: // PORT (stages125): the 3D dragon pillar
         this.stages125UpdatePillar();
         return;
      case TYPE_LASER_BOSS:
         this.updateLaserBoss();
         break;
      case TYPE_SCROLLING_BOSS:
         this.updateScrollingBoss();
         return;
      case TYPE_BOSS_FALLING_HAZARD:
         this.updateEncounterFallingHazard(); // falling hazard group
         return;
      case TYPE_BOSS_MOVING_HAZARD:
         this.updateEncounterHorizontalHazard(); // moving hazard
         return;
      case TYPE_BOSS_COMPANION:
         this.updateBossAuxiliaryActor(); // boss companion
         return;
      case TYPE_ENEMY:
         this.updatePatrollingEnemy(); // patrolling enemy
         return;
      case TYPE_COLLECTIBLE:
         this.updateCollectibleState();
         return;
      case TYPE_REGION_TRIGGER:
         this.updateRegionActorTrigger(false);
         return;
      case TYPE_REGION_TASK_TRIGGER:
         this.updateRegionActorTrigger(true);
         return;
      case TYPE_STATE_TRIGGER:
         this.updateActorStateTrigger();
         return;
      case TYPE_CAMERA_REGION:
         this.updateCameraBoundsTrigger();
         return;
      case TYPE_GENERIC:
         this.setAnimationFromParams();
         return;
      case TYPE_PARALLAX_SPRITE:
         this.updateParallaxPosition();
         return;
      case TYPE_PROXIMITY_ANIMATED:
         this.updateProximityAnimation();
         return;
      case TYPE_HAZARD_EFFECT:
      case TYPE_EFFECT:
         this.updateEffectActor();
         return;
      case TYPE_MOVING_PLATFORM:
         this.updateMovingPlatform();
         return;
      case TYPE_LIFT:
         this.updateLiftingActor(); // lift
         return;
      case TYPE_PLAYER_LINK:
         this.updatePlayerLinkActor(null);
         return;
      case TYPE_ENCOUNTER_ZONE:
         this.updateEncounterZone();
         return;
      case TYPE_RING_REWARD:
         this.updateRingRewardPickup();
         return;
      case TYPE_TOUCH_HAZARD:
         this.updateTouchHazard(); // touch hazard
         return;
      case TYPE_LEAPING_ENEMY:
         this.updateLeapingEnemy(); // leaping enemy
         return;
      case TYPE_SWING_CHAIN:
         this.updateSwingingActor();
         return;
      case TYPE_REGION_HAZARD:
         this.updateRegionHazard();
         return;
      case TYPE_CRUSHING_PLATFORM:
         this.updateCrushingPlatform();
         return;
      case TYPE_HAZARD_EMITTER:
         this.updateFallingHazardEmitter(); // hazard emitter
         return;
      case TYPE_FALLING_HAZARD:
         this.updateFallingActor();
         return;
      case TYPE_PROJECTILE:
         this.updateProjectile(); // projectile
         return;
      case TYPE_BREAKABLE:
         this.updateBreakableActor(); // breakable object
         return;
      case TYPE_INERT:
         return;
      case TYPE_ENCOUNTER_SWITCH:
         this.updateEncounterSwitch(); // encounter switch
         return;
      case TYPE_CHECKPOINT:
         this.updateCheckpointTrigger();
         break;
      }
   }

   /** Type 65537: launches the player when it touches the actor and restores the idle animation. Inlined by the original's optimizer. */
   private void updatePlayerLauncher() {
      // PORT (stages125, docs/STAGES125.md): on a stage checked against the 240x320 jar, its launcher contact (port code)
      if (unleashed.stages125.Stages125.scalesPlayer()) {
         this.stages125UpdateLauncher();
         return;
      }
      if (this.params[LAUNCHER_RESET_ANIM] == 1) {
         this.setAnim(this.params[LAUNCHER_VARIANT], 0);
         this.params[LAUNCHER_RESET_ANIM] = 0;
         this.params[LAUNCHER_ARMED] = 0;
      }

      this.loadLastFrameRectBounds();

      int centerX = (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
      int centerY = (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
      int rectCount;
      int rectIndex;
      int launchFlags;
      if (movingActorsOverlap(player, this)) {
         if (this.params[LAUNCHER_ARMED] == 1) {
            rectCount = super.sprite
               .getFrameRectCount(
                  super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0))
               );

            // Test each collision rectangle of the frame; keep a fast player from skipping over it.
            for (rectIndex = 0; rectIndex < rectCount; rectIndex++) {
               this.updateBoundingBoxFromRect(rectIndex);
               int playerMoveX = moveX(player), playerMoveY = moveY(player); // PORT (stages125)
               if (playerMoveY > 0 && (player.yFixed < this.yFixed + this.bbox[BOX_TOP] || player.yFixed - playerMoveY < this.yFixed + this.bbox[BOX_TOP])) {
                  if (player.yFixed + playerMoveY > this.yFixed + this.bbox[BOX_BOTTOM]) {
                     player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
                  }
               } else if (playerMoveY < 0 && player.yFixed > this.yFixed + this.bbox[BOX_BOTTOM] && player.yFixed + playerMoveY < this.yFixed + this.bbox[BOX_TOP]
                  )
                {
                  player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
               }

               if (playerMoveX > 0 && player.xFixed < this.xFixed + this.bbox[BOX_LEFT]) {
                  if (player.xFixed + playerMoveX > this.xFixed + this.bbox[BOX_RIGHT]) {
                     player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                  }
               } else if (playerMoveX < 0 && player.xFixed > this.xFixed + this.bbox[BOX_RIGHT] && player.xFixed + playerMoveX < this.xFixed + this.bbox[BOX_LEFT]
                  )
                {
                  player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
               }

               if (actorOriginInside(player, this)) {
                  // Snap the player to the launch point for this launcher variant.
                  switch(this.params[LAUNCHER_VARIANT]) {
                      case 1:
                      case 3:
                      case 5:
                      case 7:
                          player.xFixed = this.xFixed + centerX;
                          player.yFixed = this.yFixed + centerY;
                          break;
                      case 2:
                          player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                          break;
                      case 16:
                      case 20:
                      case 40:
                      case 44:
                      case 57:
                      case 61:
                          if ((player.drawFlags & DRAW_FLIP_X) == 0 && this.params[LAUNCHER_VEL_X] < 0 || (player.drawFlags & DRAW_FLIP_X) != 0 && this.params[LAUNCHER_VEL_X] > 0) {
                              player.reverseFacing();
                          }
                          if (Player.excludedPathSegmentKey == -1) {
                              player.dropUntilGroundContact(4096);
                          }
                          if (this.params[LAUNCHER_VEL_X] > 0) {
                              player.xFixed = this.xFixed + this.bbox[BOX_RIGHT] + 2560;
                          } else if (this.params[LAUNCHER_VEL_X] < 0) {
                              player.xFixed = this.xFixed + this.bbox[BOX_LEFT] - 2560;
                          }
                          break;
                      case 17:
                      case 58:
                          player.xFixed = this.xFixed + this.bbox[BOX_RIGHT];
                          player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                          break;
                      case 18:
                      case 59:
                          player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                          player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                          break;
                      case 19:
                      case 60:
                          player.xFixed = this.xFixed + this.bbox[BOX_LEFT];
                          player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                          break;
                      case 21:
                      case 62:
                          player.xFixed = this.xFixed + this.bbox[BOX_LEFT];
                          player.yFixed = this.yFixed + this.bbox[BOX_BOTTOM];
                          break;
                      case 22:
                      case 63:
                          player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                          player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                          break;
                      case 23:
                      case 64:
                          player.xFixed = this.xFixed + this.bbox[BOX_RIGHT];
                          player.yFixed = this.yFixed + this.bbox[BOX_BOTTOM];
                          break;
                      case 32:
                      case 33:
                      case 34:
                      case 35:
                      case 36:
                      case 37:
                      case 38:
                      case 39:
                          player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                          player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
                      }

                  // Launch: set the player's velocity, state and animation.
                  player.velX = this.params[LAUNCHER_VEL_X] << 8;
                  player.velY = this.params[LAUNCHER_VEL_Y] << 8;
                  if (player.velY == 0) {
                     if (player.velX > 0) {
                        Game.clearKeyMask(KEYS_LEFT);
                     } else if (player.velX < 0) {
                        Game.clearKeyMask(KEYS_RIGHT);
                     }
                  }

                  if (this.params[LAUNCHER_PLAYER_STATE] == 16) {
                     launchFlags = 0;
                     if (this.params[LAUNCHER_NO_GRAVITY] == 1) {
                        launchFlags = 256;
                     }

                     if (this.params[LAUNCHER_NO_CONTROL] == 1) {
                        launchFlags |= 192;
                     }

                     player.setPlayerState(this.params[LAUNCHER_PLAYER_STATE], launchFlags);
                     if ((player.drawFlags & DRAW_FLIP_X) != 0) {
                        player.drawFlags ^= DRAW_FLIP_X;
                     }
                  } else {
                     player.setPlayerState(this.params[LAUNCHER_PLAYER_STATE], 0);
                  }

                  player.setAnim(this.params[LAUNCHER_PLAYER_ANIM], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  // ORIGINAL BEHAVIOR: 4096 is no setAnim option (it is the DRAW_PLAY_ONCE draw bit), so it acts as 0.
                  this.setAnim(this.params[LAUNCHER_ANIM], 4096);
                  this.params[LAUNCHER_ARMED] = 0;
                  Player.excludedPathSegmentKey = -1;
                  Game.playGameSound(1, -1, false);
                  ExtrasHooks.onLaunched(); // PORT (extras): spring sound effect
                  if (player.attachedActor != null && player.attachedActor.type == TYPE_LIFT) {
                     player.attachedActor.setAnim(2, 0);
                     player.attachedActor.state = 8;
                     Player.clearInputBlock();
                     player.attachedActor = null;
                  }
                  break;
               }
            }
         }
      } else {
         this.params[LAUNCHER_ARMED] = 1;
      }

      if (this.animationCompleted && this.getAnim() != this.params[LAUNCHER_VARIANT]) {
         this.setAnim(this.params[LAUNCHER_VARIANT], 0);
      }
   }

   /** Loads the bounding box from the last collision rect of the current frame. Inlined by the original's optimizer. */
   private void loadLastFrameRectBounds() {
      if (super.sprite != null) {
         super.sprite
            .getAFrameRect(
               GameLib.atLeastZero(this.getAnim(), 0),
               GameLib.atLeastZero(this.getClampedAFrame(), 0),
               super.sprite
                     .getFrameRectCount(
                        super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0))
                     )
                  - 1,
               this.bbox,
               super.drawFlags
            );
         this.bbox[BOX_RIGHT] += this.bbox[BOX_LEFT];
         this.bbox[BOX_BOTTOM] += this.bbox[BOX_TOP];
         this.bbox[BOX_LEFT] <<= 8;
         this.bbox[BOX_RIGHT] <<= 8;
         this.bbox[BOX_TOP] <<= 8;
         this.bbox[BOX_BOTTOM] <<= 8;
         if (this.stages125ExactBox(super.sprite.getFrameRectCount(super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0))) - 1, false)) {
            this.stages125BoxExact = false;
            System.arraycopy(stages125Box, 0, this.bbox, 0, 4);
         }
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md): copies the whole state of another actor into this one, all
    * but the pool's bookkeeping (pool slot, record slot, unique id). The 240x320 build makes every actor
    * of a stage when it loads and never drops one: an actor out of reach just stops, and goes on where
    * it stopped when the player comes back. The game drops far actors and makes them again from their
    * records; on those stages Game keeps a copy of a dropped actor and puts it back with this.
    */
   final void stages125CopyState(Actor from) {
      this.stages125CopyEntity(from);
      this.xFixed = from.xFixed;
      this.yFixed = from.yFixed;
      this.aframeOffsetXFixed = from.aframeOffsetXFixed;
      this.aframeOffsetYFixed = from.aframeOffsetYFixed;
      this.layer = from.layer;
      this.type = from.type;
      this.actorId = from.actorId;
      this.visibilityFlags = from.visibilityFlags;
      this.state = from.state;
      this.stateArg = from.stateArg;
      this.hitPoints = from.hitPoints;
      this.bbox = from.bbox == null ? null : from.bbox.clone();
      this.params = from.params == null ? null : from.params.clone();
      this.isUpdatingMotion = false;
      this.velX = from.velX;
      this.velY = from.velY;
      this.flags = from.flags;
      this.animationCompleted = from.animationCompleted;
      this.attachedActor = from.attachedActor;
      if (from.tileCollisionResults == null) {
         this.tileCollisionResults = null;
      } else {
         this.tileCollisionResults = new byte[from.tileCollisionResults.length][];
         for (int i = 0; i < from.tileCollisionResults.length; i++) {
            this.tileCollisionResults[i] = from.tileCollisionResults[i] == null ? null : from.tileCollisionResults[i].clone();
         }
      }
      this.tileCollisionFlags = from.tileCollisionFlags;
      this.pathIndex = from.pathIndex;
      this.pathSegmentIndex = from.pathSegmentIndex;
      this.pathXFixed = from.pathXFixed;
      this.pathYFixed = from.pathYFixed;
      this.pathForward = from.pathForward;
      this.pathSpeedFixed = from.pathSpeedFixed;
      this.pathSlopeAccelerationFixed = from.pathSlopeAccelerationFixed;
      this.stateFrameCounter = from.stateFrameCounter;
      this.stages125BoxExact = false;
   }

   /**
    * PORT (stages125, docs/STAGES125.md): on a 240x320 stage a patrolling enemy that hurts the player first
    * turns the player to face it when he faces away and is not in his hurt cooldown, as that build does;
    * the knock-back (Player.onActorInteraction) then goes by that facing. Nothing otherwise.
    */
   private void stages125TurnPlayerToMe() {
      if (!unleashed.stages125.Stages125.scalesPlayer() || player.params[Player.P_HURT_COOLDOWN] > 0) {
         return;
      }
      boolean facingRight = (player.drawFlags & DRAW_FLIP_X) == 0;
      if (this.xFixed < player.xFixed && facingRight || this.xFixed > player.xFixed && !facingRight) {
         player.drawFlags ^= DRAW_FLIP_X;
         player.updateBoundingBox();
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md): after every actor's update and before the moves (Game's actor loop),
    * as the 240x320 build tests its items: an item box (not a ring) opens to a ball or a fast player whose
    * drawn frame meets its drawn frame where they are, falling or level (the player's gravity already
    * added); a falling ball bounces off it.
    */
   static void stages125ItemTests() {
      if (player == null || !(player.getAnim() == 6 || isPlayerAboveSpeedThreshold()) || player.velY < 0) {
         return;
      }
      int[] a = new int[4], b = new int[4];
      ((Actor) player).stages125DrawnBounds(a);
      a[BOX_LEFT] += Math.min(0, moveX(player));
      a[BOX_RIGHT] += Math.max(0, moveX(player));
      a[BOX_BOTTOM] += Math.max(0, moveY(player));
      for (int i = 0; i < Game.activeActorCount; i++) {
         Actor item = Game.activeActors[i];
         if (item == null || item.type != TYPE_COLLECTIBLE || item.state != 2 || item.params == null || item.params[COLLECTIBLE_REWARD] == REWARD_RING) {
            continue;
         }
         item.stages125DrawnBounds(b);
         if (rectsOverlap(a, b)) {
            boolean ball = player.getAnim() == 6;
            item.flags &= ~FLAG_ANY_CONTACT_SIDE;
            item.onActorInteraction(player, HIT_CONTACT);
            if (ball && player.velY > 0) {
               player.velY = -player.velY;
            }
            return;
         }
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md): the 240x320 build takes a ring when the frame the player is drawn with
    * (where it is drawn, not his collision box) meets the ring's box.
    */
   private boolean stages125RingTouched() {
      int[] drawn = new int[4];
      ((Actor) player).stages125DrawnBounds(drawn);
      // edges that meet there may be a few 1/256 apart here (4/5 of its 8.8 values, rounded), as in movingActorsOverlap
      return rectsOverlap(drawn[BOX_LEFT] - S125_TOUCH, drawn[BOX_TOP] - S125_TOUCH, drawn[BOX_RIGHT] + S125_TOUCH, drawn[BOX_BOTTOM] + S125_TOUCH, this.xFixed + this.bbox[BOX_LEFT], this.yFixed + this.bbox[BOX_TOP],
         this.xFixed + this.bbox[BOX_RIGHT], this.yFixed + this.bbox[BOX_BOTTOM]); // its box is kept from its position
   }

   /** PORT (stages125): the world bounds (8.8) of the frame drawn, exact for a 240x320 own sprite. */
   private void stages125DrawnBounds(int[] out) {
      if (super.sprite != null && super.sprite.getAFrameBoundsFixed125(out, GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), super.drawFlags)) {
         out[BOX_LEFT] += this.xFixed;
         out[BOX_RIGHT] += this.xFixed;
         out[BOX_TOP] += this.yFixed;
         out[BOX_BOTTOM] += this.yFixed;
      } else {
         this.getWorldAFrameBounds(out);
      }
   }

   /** PORT (stages125): the exact box of the last stages125ExactBox call, and whether bbox is to take it. */
   private static final int[] stages125Box = new int[4];
   private boolean stages125BoxExact;

   /**
    * PORT (stages125): for an actor drawn with a 240x320 sprite of its own (Sprite.getAFrameBox125), puts
    * the exact 8.8 box of rectangle {@code rectIndex} of the current frame, moved by the frame offset
    * (whole game pixels), in stages125Box and returns true; false (nothing changed) otherwise.
    */
   private boolean stages125ExactBox(int rectIndex, boolean withOffset) {
      if (super.sprite == null || !super.sprite.hdRectFixed(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), rectIndex, stages125Box, super.drawFlags, withOffset)) {
         return false;
      }
      this.stages125BoxExact = true;
      return true;
   }


   /** Type 65539: runs the laser boss's state machine. Inlined by the original's optimizer. */
   private void updateLaserBoss() {
      switch (this.state) {
      case BOSS_STATE_GOTO_PENDING: // enter the pending state params[BOSS_PENDING_STATE]
         this.state = this.params[BOSS_PENDING_STATE];
         this.prepareBossState();
         break;
      case 14: // sweep attack (second phase): fly across the arena
      case 15:
      case 16:
         this.updateBossSweep();
         if (Game.activeCameraRegionActor != null) {
            this.state = BOSS_STATE_GOTO_PENDING;
            this.params[BOSS_PENDING_STATE] = 1;
         }
         break;
      case 0: // entry animation
         this.setAnim(4, ANIM_ONCE);
         if (this.getAnim() == 4 && this.hasAnimationCompleted()) {
            this.params[BOSS_HEALTH] = 8;
            this.state = BOSS_STATE_GOTO_PENDING;
            this.params[BOSS_PENDING_STATE] = 1;
            this.xFixed = 62464;
            this.yFixed = 11520;
            super.drawFlags |= DRAW_ALWAYS_UPDATE;
            super.drawFlags |= DRAW_ALWAYS_DRAW;
         }
         break;
      case 1: // fly back and forth
         this.updateBossFlyBy();
         break;
      case 2: // laser attack
      case 3:
      case 4:
      case 5:
         this.updateBossLaser();
         break;
      case 6: // chase the player
         this.updateBossChase();
         break;
      case 7: // drop to the ground, stay open to attacks, rise again
      case 8:
      case 9:
      case 10:
      case 11:
         this.updateBossDrop();
         break;
      case 35: // beam attack: follow the player, then vertical beams
      case 36:
      case 37:
      case 38:
      case 39:
         this.updateBossBeams();
         break;
      case 12: // defeated: level complete after the animation
         if (this.getAnim() == 13 && this.hasAnimationCompleted()) {
            Game.onLevelCompleted();
         }
      }
   }

   /** Walks the boss toward its laser spot. Inlined by the original's optimizer. */
   private void updateBossApproach() {
      this.yFixed += this.velY;
      this.xFixed += this.velX;
      if (this.xFixed > this.params[LASER_BOSS_SPOT_X] + 3840) {
          if ((super.drawFlags & DRAW_FLIP_X) == 0) {
              super.drawFlags ^= DRAW_FLIP_X;
          }
          this.velX = -2560;
      } else if (this.xFixed < this.params[LASER_BOSS_SPOT_X] - 3840) {
          if ((super.drawFlags & DRAW_FLIP_X) != 0) {
              super.drawFlags ^= DRAW_FLIP_X;
          }
          this.velX = 2560;
      } else {
          this.velX = 0;
          this.velY = 0;
          this.xFixed = this.params[LASER_BOSS_SPOT_X];
          this.yFixed = this.params[LASER_BOSS_SPOT_Y];
          this.state = 3;
          this.setAnim(5, ANIM_ONCE);
      }
   }

   /** Moves the boss's laser end points. Inlined by the original's optimizer. */
   private void updateBossLaserSweep() {
      if (this.params[BOSS_PHASE] == 0) {
          switch(this.params[LASER_BOSS_SWEEP_STEP]) {
              case 1:
                  this.params[LASER_BOSS_END1_Y] += 6;
                  if (this.params[LASER_BOSS_END1_Y] == (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178) {
                      this.params[LASER_BOSS_SWEEP_STEP] = 2;
                  }
                  break;
              case 2:
                  if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 0) {
                      this.params[LASER_BOSS_END1_X] += 10;
                      if (this.params[LASER_BOSS_END1_X] >= (Game.activeCameraRegionActor.bbox[BOX_LEFT] >> 8) + Game.activeCameraRegionActor.params[CAMERA_REGION_TRIGGER_WIDTH] * 3 / 4) {
                          this.state = 5;
                      }
                  } else {
                      this.params[LASER_BOSS_END1_X] -= 10;
                      if (this.params[LASER_BOSS_END1_X] <= (Game.activeCameraRegionActor.bbox[BOX_LEFT] >> 8) + Game.activeCameraRegionActor.params[CAMERA_REGION_TRIGGER_WIDTH] / 4) {
                          this.state = 5;
                      }
                  }
              }
      } else if (this.params[BOSS_PHASE] == 1) {
          switch(this.params[LASER_BOSS_SWEEP_STEP]) {
              case 1:
                  if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 0) {
                      this.params[LASER_BOSS_END1_X] += 10;
                      if (this.params[LASER_BOSS_END1_X] >= (Game.activeCameraRegionActor.bbox[BOX_LEFT] >> 8) + 48) {
                          this.params[LASER_BOSS_SWEEP_STEP] = 2;
                      }
                  } else if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 1) {
                      this.params[LASER_BOSS_END1_X] -= 10;
                      if (this.params[LASER_BOSS_END1_X] <= (Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) - 42) {
                          this.params[LASER_BOSS_SWEEP_STEP] = 2;
                      }
                  }
                  break;
              case 2:
                  this.params[LASER_BOSS_END1_Y] += 6;
                  if (this.params[LASER_BOSS_END1_Y] >= (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178) {
                      this.params[LASER_BOSS_SWEEP_STEP] = 3;
                  }
                  break;
              case 3:
                  if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 0) {
                      this.params[LASER_BOSS_END1_X] += 10;
                      if (this.params[LASER_BOSS_END1_X] >= (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) / 2) {
                          this.params[LASER_BOSS_SWEEP_STEP] = 4;
                          this.params[LASER_BOSS_END2_X] = Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8;
                          this.params[LASER_BOSS_END2_Y] = (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - 48;
                      }
                  } else if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 1) {
                      this.params[LASER_BOSS_END1_X] -= 10;
                      if (this.params[LASER_BOSS_END1_X] <= (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) / 2) {
                          this.params[LASER_BOSS_SWEEP_STEP] = 4;
                          this.params[LASER_BOSS_END2_X] = Game.activeCameraRegionActor.bbox[BOX_LEFT] >> 8;
                          this.params[LASER_BOSS_END2_Y] = (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - 48;
                      }
                  }
                  break;
              case 4:
                  if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 0) {
                      this.params[LASER_BOSS_END2_X] -= 10;
                      if (this.params[LASER_BOSS_END2_X] <= (Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) - 48) {
                          this.params[LASER_BOSS_SWEEP_STEP] = 5;
                      }
                      if (this.params[LASER_BOSS_END1_X] <= (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) / 2 + 20) {
                          if (this.params[LASER_BOSS_END1_X] != -1) {
                              this.params[LASER_BOSS_END1_X] += 10;
                          }
                      } else {
                          this.params[LASER_BOSS_END1_X] = -1;
                      }
                  } else if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 1) {
                      this.params[LASER_BOSS_END2_X] += 10;
                      if (this.params[LASER_BOSS_END2_X] >= (Game.activeCameraRegionActor.bbox[BOX_LEFT] >> 8) + 42) {
                          this.params[LASER_BOSS_SWEEP_STEP] = 5;
                      }
                      if (this.params[LASER_BOSS_END1_X] >= (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) / 2 - 20) {
                          if (this.params[LASER_BOSS_END1_X] != -1) {
                              this.params[LASER_BOSS_END1_X] -= 10;
                          }
                      } else {
                          this.params[LASER_BOSS_END1_X] = -1;
                      }
                  }
                  break;
              case 5:
                  this.params[LASER_BOSS_END2_Y] += 6;
                  if (this.params[LASER_BOSS_END2_Y] >= (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178) {
                      this.params[LASER_BOSS_SWEEP_STEP] = 6;
                  }
                  break;
              case 6:
                  if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 0) {
                      this.params[LASER_BOSS_END2_X] -= 10;
                      if (this.params[LASER_BOSS_END2_X] <= (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) / 2 - 48) {
                          this.state = 5;
                      }
                  } else if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 1) {
                      this.params[LASER_BOSS_END2_X] += 10;
                      if (this.params[LASER_BOSS_END2_X] >= (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8) / 2 + 42) {
                          this.state = 5;
                      }
                  }
              }
      }
   }

   /** Runs the boss's laser phase (states 2 to 5). Inlined by the original's optimizer. */
   private void updateBossLaser() {
      switch(this.state) {
          case 2:
              this.updateBossApproach();
              break;
          case 3:
              if (this.getAnim() == 5 && this.hasAnimationCompleted()) {
                  this.state = 4;
                  this.setAnim(6, 0);
                  this.params[LASER_BOSS_SWEEP_STEP] = 1;
                  this.params[LASER_BOSS_ORIGIN_X] = this.params[LASER_BOSS_SPOT_X];
                  this.params[LASER_BOSS_ORIGIN_Y] = this.params[LASER_BOSS_SPOT_Y] + 13056;
                  if (player.xFixed < this.xFixed) {
                      this.params[LASER_BOSS_SWEEP_DIRECTION] = 0;
                  } else {
                      this.params[LASER_BOSS_SWEEP_DIRECTION] = 1;
                  }
                  if (this.params[LASER_BOSS_SWEEP_DIRECTION] == 0) {
                      this.params[LASER_BOSS_END1_X] = Game.activeCameraRegionActor.bbox[BOX_LEFT] >> 8;
                      this.params[LASER_BOSS_END1_Y] = (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - 60;
                      if (this.params[BOSS_PHASE] == 1) {
                          this.params[LASER_BOSS_END1_Y] = (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - 48;
                      }
                      this.params[LASER_BOSS_END2_X] = -1;
                      this.params[LASER_BOSS_END2_Y] = -1;
                  } else {
                      this.params[LASER_BOSS_END1_X] = Game.activeCameraRegionActor.bbox[BOX_RIGHT] >> 8;
                      this.params[LASER_BOSS_END1_Y] = (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - 60;
                      if (this.params[BOSS_PHASE] == 1) {
                          this.params[LASER_BOSS_END1_Y] = (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - 48;
                      }
                      this.params[LASER_BOSS_END2_X] = -1;
                      this.params[LASER_BOSS_END2_Y] = -1;
                  }
              }
              break;
          case 4:
              this.updateBossLaserSweep();
              if (this.params[LASER_BOSS_END1_X] != -1 && intersectLineWithRect(this.params[LASER_BOSS_ORIGIN_X], this.params[LASER_BOSS_ORIGIN_Y], this.params[LASER_BOSS_END1_X] << 8, this.params[LASER_BOSS_END1_Y] << 8, player.xFixed + player.bbox[BOX_LEFT], player.yFixed + player.bbox[BOX_TOP], player.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT], player.bbox[BOX_BOTTOM] - player.bbox[BOX_TOP]) != 0) {
                  player.onActorInteraction(this, HIT_CONTACT);
                  break;
              }
              if (this.params[LASER_BOSS_END2_X] != -1 && intersectLineWithRect(this.params[LASER_BOSS_ORIGIN_X], this.params[LASER_BOSS_ORIGIN_Y], this.params[LASER_BOSS_END2_X] << 8, this.params[LASER_BOSS_END2_Y] << 8, player.xFixed + player.bbox[BOX_LEFT], player.yFixed + player.bbox[BOX_TOP], player.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT], player.bbox[BOX_BOTTOM] - player.bbox[BOX_TOP]) != 0) {
                  player.onActorInteraction(this, HIT_CONTACT);
                  break;
              }
              break;
          case 5:
              this.state = BOSS_STATE_GOTO_PENDING;
              this.params[BOSS_PENDING_STATE] = 27;
          }
   }

   /** Follows the player, then sets up the beam pattern. Inlined by the original's optimizer. */
   private void updateBossTrackPlayer() {
      this.yFixed += this.velY;
      this.xFixed += this.velX;
      if (this.xFixed > player.xFixed + 3840) {
          if ((super.drawFlags & DRAW_FLIP_X) == 0) {
              super.drawFlags ^= DRAW_FLIP_X;
          }
          this.velX = -2560;
      } else if (this.xFixed < player.xFixed - 3840) {
          if ((super.drawFlags & DRAW_FLIP_X) != 0) {
              super.drawFlags ^= DRAW_FLIP_X;
          }
          this.velX = 2560;
      } else {
          this.xFixed = player.xFixed;
          this.setAnim(5, ANIM_ONCE);
      }
      if (this.getAnim() == 5) {
          this.xFixed = player.xFixed;
          if (this.hasAnimationCompleted()) {
              this.state = 36;
              bossEffectData = new int[8];
              (encounterPositionEnabled = new boolean[7])[0] = true;
              encounterPositionEnabled[6] = true;
              for (int i = 0; i < 8; i++) {
                  bossEffectData[i] = this.xFixed;
              }
              this.params[LASER_BOSS_BEAM_SPREAD] = 0;
              bossEffectData[LASER_BEAM_Y] = this.yFixed + 3840;
              this.setAnim(31, 0);
              this.params[LASER_BOSS_COUNTDOWN] = 0;
              return;
          }
      }
   }

   /** Runs the boss's beam phase (states 35 to 39). Inlined by the original's optimizer. */
   private void updateBossBeams() {
      int beam;
      int slot;
      switch(this.state) {
          case 35:
              this.updateBossTrackPlayer();
              break;
          case 36:
              this.params[LASER_BOSS_BEAM_SPREAD] += 512;
              bossEffectData[LASER_BEAM_Y] += 768;
              bossEffectData[LASER_BEAM_X] = player.xFixed - this.params[LASER_BOSS_BEAM_SPREAD] * 3;
              bossEffectData[LASER_BEAM_X + 1] = player.xFixed - (this.params[LASER_BOSS_BEAM_SPREAD] << 1);
              bossEffectData[LASER_BEAM_X + 2] = player.xFixed - this.params[LASER_BOSS_BEAM_SPREAD];
              bossEffectData[LASER_BEAM_X + 3] = player.xFixed;
              bossEffectData[LASER_BEAM_X + 4] = player.xFixed + this.params[LASER_BOSS_BEAM_SPREAD];
              bossEffectData[LASER_BEAM_X + 5] = player.xFixed + (this.params[LASER_BOSS_BEAM_SPREAD] << 1);
              bossEffectData[LASER_BEAM_X + 6] = player.xFixed + this.params[LASER_BOSS_BEAM_SPREAD] * 3;
              if (this.params[LASER_BOSS_BEAM_SPREAD] >= 7680) {
                  this.state = 37;
                  this.params[LASER_BOSS_EFFECT_COUNTER] = 0;
                  System.arraycopy(encounterPositionPatterns[0], 0, encounterPositionEnabled, 1, 5);
              }
              break;
          case 37:
              if (this.params[LASER_BOSS_EFFECT_COUNTER] < 190) {
                  if (this.params[LASER_BOSS_EFFECT_COUNTER] % 38 == 0) {
                      System.arraycopy(encounterPositionPatterns[this.params[LASER_BOSS_EFFECT_COUNTER] / 38], 0, encounterPositionEnabled, 1, 5);
                  }
                  this.params[LASER_BOSS_EFFECT_COUNTER]++;
              } else {
                  this.state = 39;
              }
              for (beam = 0; beam < 7; beam++) {
                  if (encounterPositionEnabled[beam]) {
                      if (beam != 0 && beam != 6 && this.params[LASER_BOSS_EFFECT_COUNTER] % 38 >= 0 && this.params[LASER_BOSS_EFFECT_COUNTER] % 38 <= 18) {
                          break;
                      }
                      if (bossEffectData[beam] > player.xFixed + player.bbox[BOX_LEFT] && bossEffectData[beam] < player.xFixed + player.bbox[BOX_RIGHT]) {
                          player.onActorInteraction(this, HIT_CONTACT);
                          this.state = 38;
                      }
                  }
              }
              break;
          case 38:
              if (player.params[Player.P_HURT_COOLDOWN] > 0) {
                  bossEffectData[LASER_BEAM_X] = player.xFixed - this.params[LASER_BOSS_BEAM_SPREAD] * 3;
                  bossEffectData[LASER_BEAM_X + 1] = player.xFixed - (this.params[LASER_BOSS_BEAM_SPREAD] << 1);
                  bossEffectData[LASER_BEAM_X + 2] = player.xFixed - this.params[LASER_BOSS_BEAM_SPREAD];
                  bossEffectData[LASER_BEAM_X + 3] = player.xFixed;
                  bossEffectData[LASER_BEAM_X + 4] = player.xFixed + this.params[LASER_BOSS_BEAM_SPREAD];
                  bossEffectData[LASER_BEAM_X + 5] = player.xFixed + (this.params[LASER_BOSS_BEAM_SPREAD] << 1);
                  bossEffectData[LASER_BEAM_X + 6] = player.xFixed + this.params[LASER_BOSS_BEAM_SPREAD] * 3;
                  break;
              }
              this.state = 37;
              this.params[LASER_BOSS_EFFECT_COUNTER] = 0;
              for (slot = 1; slot < 6; slot++) {
                  if (slot % 2 == 0) {
                      encounterPositionEnabled[slot] = true;
                  } else {
                      encounterPositionEnabled[slot] = false;
                  }
              }
              break;
          case 39:
              if (this.params[LASER_BOSS_COUNTDOWN] < 20) {
                  this.params[LASER_BOSS_COUNTDOWN]++;
                  break;
              }
              this.state = BOSS_STATE_GOTO_PENDING;
              this.params[BOSS_PENDING_STATE] = 27;
              break;
          }
   }

   /** Runs the boss's sweep phase (states 13 to 16). Inlined by the original's optimizer. */
   private void updateBossSweep() {
      switch(this.state) {
          case BOSS_STATE_GOTO_PENDING:
              this.state = this.params[BOSS_PENDING_STATE];
              this.prepareBossState();
              break;
          case 14:
              this.yFixed += this.velY;
              this.xFixed += this.velX;
              int oldVelX = this.velX;
              if (this.xFixed + this.bbox[BOX_RIGHT] < 0) {
                  this.yFixed = 66048;
                  this.xFixed = -25600;
                  this.state = 16;
                  this.params[LASER_BOSS_COUNTDOWN] = 15;
                  this.setAnim(11, 0);
                  this.velX = -(oldVelX - 512);
                  if ((super.drawFlags & DRAW_FLIP_X) != 0) {
                      super.drawFlags ^= DRAW_FLIP_X;
                  }
                  this.velY = 0;
              } else if (this.xFixed > 204800) {
                  this.yFixed = 66048;
                  this.xFixed = 230400;
                  this.state = 16;
                  this.params[LASER_BOSS_COUNTDOWN] = 15;
                  this.setAnim(11, 0);
                  this.velX = -(oldVelX + 512);
                  if ((super.drawFlags & DRAW_FLIP_X) == 0) {
                      super.drawFlags ^= DRAW_FLIP_X;
                  }
                  this.velY = 0;
              }
              break;
          case 16:
              if (this.params[LASER_BOSS_COUNTDOWN] >= 0) {
                  this.params[LASER_BOSS_COUNTDOWN]--;
              } else {
                  this.state = 15;
              }
              break;
          case 15:
              this.yFixed += this.velY;
              this.xFixed += this.velX;
              this.updateBoundingBox();
              if (movingActorsOverlap(this, player)) {
                  player.onActorInteraction(this, HIT_CONTACT);
              }
              if (this.xFixed + this.bbox[BOX_LEFT] < 0 && this.velX < 0) {
                  this.state = 14;
              } else if (this.xFixed > 204800 && this.velX > 0) {
                  this.state = 14;
              }
              break;
          }
   }

   /** Runs the boss's drop phase (states 7 to 11). Inlined by the original's optimizer. */
   private void updateBossDrop() {
      switch(this.state) {
          case 7:
              if (this.getAnim() == 7 && this.hasAnimationCompleted()) {
                  this.state = 8;
                  this.setAnim(8, ANIM_ONCE);
                  this.velX = 0;
                  this.velY = 2048;
              }
              break;
          case 8:
              this.yFixed += this.velY;
              this.xFixed += this.velX;
              this.updateBoundingBox();
              if (movingActorsOverlap(this, player)) {
                  player.onActorInteraction(this, HIT_CONTACT);
              }
              this.sampleTileCollisions();
              if (this.resolveTileCollisions()) {
                  this.state = 10;
                  this.setAnim(9, ANIM_ONCE);
                  this.velX = 0;
                  this.velY = 0;
              }
              break;
          case 10:
              if (movingActorsOverlap(this, player)) {
                  player.onActorInteraction(this, HIT_CONTACT);
              }
              if (this.getAnim() == 9 && this.hasAnimationCompleted()) {
                  this.state = 9;
                  this.setAnim(26, 0);
                  this.params[LASER_BOSS_GROUND_TIMER] = 80;
              }
              break;
          case 9:
              if (movingActorsOverlap(this, player) && player.getAnim() != 6 && this.getAnim() == 26) {
                  player.onActorInteraction(this, HIT_CONTACT);
              }
              if (this.getAnim() == 26 && this.params[BOSS_HEALTH] >= 0 && movingActorsOverlap(this, player) && player.getAnim() == 6) {
                  this.onActorInteraction(player, HIT_CONTACT);
              }
              if ((this.getAnim() == 26 && this.params[LASER_BOSS_GROUND_TIMER] <= 0 || this.getAnim() == 12 && this.hasAnimationCompleted()) && this.params[BOSS_HEALTH] >= 0) {
                  this.state = 11;
                  this.setAnim(2, ANIM_ONCE);
                  this.velX = 0;
                  this.velY = -2048;
              }
              if (this.params[BOSS_HEALTH] <= 0) {
                  this.state = 12;
                  this.setAnim(13, ANIM_ONCE);
              }
              if (this.getAnim() == 26) {
                  this.params[LASER_BOSS_GROUND_TIMER]--;
              }
              break;
          case 11:
              this.yFixed += this.velY;
              this.xFixed += this.velX;
              if (movingActorsOverlap(this, player)) {
                  player.velX = -player.velX;
              }
              if (this.yFixed <= Game.activeCameraRegionActor.bbox[BOX_TOP] + 11520) {
                  this.state = BOSS_STATE_GOTO_PENDING;
                  this.params[BOSS_PENDING_STATE] = 27;
              }
              break;
          }
   }

   /** Chases the player until the timer runs out (state 6). Inlined by the original's optimizer. */
   private void updateBossChase() {
      int dx;
      int dy;
      if (this.params[LASER_BOSS_CHASE_TIMER] < 40) {
          this.yFixed += this.velY;
          this.xFixed += this.velX;
          dx = player.xFixed - this.xFixed;
          dy = player.yFixed - this.yFixed;
          if (dx > 0 && (super.drawFlags & DRAW_FLIP_X) != 0 || dx < 0 && (super.drawFlags & DRAW_FLIP_X) == 0) {
              super.drawFlags ^= DRAW_FLIP_X;
          }
          if (dx != 0 || dy != 0) {
              this.velX = dx * 1536 / approxDistance(dx, dy);
              this.velY = dy * 1536 / approxDistance(dx, dy);
          }
          if (this.yFixed > Game.activeCameraRegionActor.bbox[BOX_TOP] + 12800) {
              this.velY = 0;
          }
      } else {
          this.setAnim(7, ANIM_ONCE);
          this.state = 7;
      }
      this.params[LASER_BOSS_CHASE_TIMER]++;
   }

   /** Flies the boss back and forth (state 1). Inlined by the original's optimizer. */
   private void updateBossFlyBy() {
      if (this.params[LASER_BOSS_FLYBY_TIMER] < 60) {
          this.yFixed -= this.velY;
          this.xFixed += this.velX;
          if (player.velX == 0) {
              this.velX = 2560;
          } else {
              this.velX = 4096;
          }
          label571: {
              if ((super.drawFlags & DRAW_FLIP_X) == 0) {
                  if (this.xFixed > Game.logicViewRect[BOX_RIGHT]) {
                      super.drawFlags ^= DRAW_FLIP_X;
                  } else {
                      // The do/while (false) makes javac emit its own goto here, as the original has.
                      do {
                          break label571;
                      } while (false);
                  }
              } else if (this.xFixed < Game.logicViewRect[BOX_LEFT]) {
                  super.drawFlags ^= DRAW_FLIP_X;
                  break label571;
              }
              this.velX = -this.velX;
          }
          this.params[LASER_BOSS_FLYBY_TIMER]++;
          return;
      }
      this.params[LASER_BOSS_FLYBY_TIMER] = 0;
      this.state = BOSS_STATE_GOTO_PENDING;
      this.params[BOSS_PENDING_STATE] = 2;
   }

   /** Type 55: keeps the boss in view and runs its state machine. Inlined by the original's optimizer. */
   private void updateScrollingBoss() {
      if (!Game.taskRunning) {
         // The arena's left and right edges (SCROLL_BOSS_ARENA_LEFT / RIGHT) follow the scrolling camera.
         Game.mapHeightTiles = 11;
         // Widescreen: worked out from the original's camera and 176-pixel view (see Game.logicCameraX).
         if (Game.logicCameraX * Game.mapHeightTiles / Game.mapWidthTiles > (Game.mapHeightTiles << 4) - (Game.viewWidth - Game.wideExtra())) {
            this.params[SCROLL_BOSS_ARENA_LEFT] = 170 - ((Game.mapHeightTiles << 4) - (Game.viewWidth - Game.wideExtra())) + Game.logicCameraX << 8;
            this.params[SCROLL_BOSS_ARENA_RIGHT] = 261 - ((Game.mapHeightTiles << 4) - (Game.viewWidth - Game.wideExtra())) + Game.logicCameraX << 8;
         } else {
            this.params[SCROLL_BOSS_ARENA_LEFT] = 170 - Game.logicCameraX * Game.mapHeightTiles / Game.mapWidthTiles + Game.logicCameraX << 8;
            this.params[SCROLL_BOSS_ARENA_RIGHT] = 261 - Game.logicCameraX * Game.mapHeightTiles / Game.mapWidthTiles + Game.logicCameraX << 8;
         }

         switch(this.state) {
          case BOSS_STATE_GOTO_PENDING: // enter the pending state params[BOSS_PENDING_STATE]
              this.state = this.params[BOSS_PENDING_STATE];
              this.prepareScrollingBossState();
              break;
          case 0: // entry animation
              this.setAnim(0, ANIM_ONCE);
              if (this.getAnim() == 0 && this.hasAnimationCompleted()) {
                  this.state = BOSS_STATE_GOTO_PENDING;
                  this.params[BOSS_PENDING_STATE] = 19;
              }
              break;
          case 19: // stomp forward across the stage, shaking the camera
              if (this.getClampedAFrame() == 1 || this.getClampedAFrame() == 2 || this.getClampedAFrame() == 3 || this.getClampedAFrame() == 4) {
                  this.velX = 0;
              } else {
                  this.velX += 512;
                  if (this.velX > 2867) {
                      this.velX = 2867;
                  }
              }
              this.yFixed += this.velY;
              this.xFixed += this.velX;
              if (this.xFixed < Game.logicViewRect[BOX_LEFT]) {
                  this.xFixed = Game.logicViewRect[BOX_LEFT];
              }
              if (this.getClampedAFrame() == 4) {
                  Game.startCameraShake(3, 3, 3);
              }
              if (movingActorsOverlap(this, player)) {
                  player.onActorInteraction(this, HIT_INSTANT_KILL);
              }
              if (this.xFixed >= 205824) {
                  this.xFixed = 205824;
                  this.velY = 0;
                  this.velX = 0;
                  bossAuxiliaryActor.xFixed = 205824;
                  bossAuxiliaryActor.velX = 0;
                  if (Game.activeCameraRegionActor != null) {
                      this.state = BOSS_STATE_GOTO_PENDING;
                      this.params[BOSS_PENDING_STATE] = 1;
                  }
              }
              break;
          case 28: // last phase: falling hazards rain down
              // Drop a falling hazard every 5 frames, moving the drop point to the right.
              this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
              this.yFixed = 35840;
              if (Game.frameCounter % 5 == 0 && this.params[SCROLL_BOSS_DROP_X] < 512000) {
                  short[] hazardParams;
                  (hazardParams = new short[2])[BOSS_HAZARD_ANIM] = 18;
                  hazardParams[BOSS_HAZARD_TARGET] = -1;
                  Actor hazard;
                  (hazard = createDynamicActor(TYPE_BOSS_FALLING_HAZARD, 30, this.params[SCROLL_BOSS_DROP_X] >> 8, 0, hazardParams)).activate();
                  hazard.tileCollisionFlags = TILE_TEST_VERTICAL | TILE_STOP_AT_FLOOR | TILE_SNAP_TO_FLOOR;
              }
              this.params[SCROLL_BOSS_DROP_X] += 1638;
              if (player.velX == 0 && this.params[SCROLL_BOSS_DROP_X] < Game.logicViewRect[BOX_LEFT]) {
                  this.params[SCROLL_BOSS_DROP_X] = Game.logicViewRect[BOX_LEFT];
              }
              if (Game.activeCameraRegionActor != null) {
                  this.state = BOSS_STATE_GOTO_PENDING;
                  this.params[BOSS_PENDING_STATE] = 1;
              }
              break;
          case 12: // defeated: level complete after the companion's animation
              if (bossAuxiliaryActor.getAnim() == 57 && bossAuxiliaryActor.hasAnimationCompleted()) {
                  Game.onLevelCompleted();
              }
              break;
         case 1: // rise in the middle of the arena
            this.updateBossRiseState();
            break;
         case 2: // grab attack, then falling hazards on the marked spots
         case 3:
         case 4:
         case 5:
         case 17:
            this.updateBossGrabStates();
            break;
          case 20: // charge, stomp, hazards and exit; 32 to 34: final stages
          case 21:
          case 22:
          case 23:
          case 24:
          case 25:
          case 26:
          case 32:
          case 33:
          case 34:
              this.updateScrollingBossEncounterStates();
              break;
         }

         this.layer = 19;
         bossAuxiliaryActor.layer = 19;
      }
   }

   /** Centers the boss and waits for its rise animation (state 1). Inlined by the original's optimizer. */
   private void updateBossRiseState() {
   int riseAnim = this.params[BOSS_HEALTH] > 1 ? 30 : 48;
   this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
   if (this.getAnim() == riseAnim && this.hasAnimationCompleted()) {
       this.state = BOSS_STATE_GOTO_PENDING;
       this.params[BOSS_PENDING_STATE] = 2;
   }
   }

   /** Runs the boss's grab attack (states 2 to 5 and 17). Inlined by the original's optimizer. */
   private void updateBossGrabStates() {
      this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
      switch (this.state) {
      case 2:
         int windupAnim = this.params[BOSS_HEALTH] > 1 ? 3 : 43;
         this.setAnim(windupAnim, ANIM_ONCE);
         this.state = 3;
         break;
      case 3:
         int windupAnimToo = this.params[BOSS_HEALTH] > 1 ? 3 : 43;
         int grabAnim = this.params[BOSS_HEALTH] > 1 ? 4 : 44;
         if (this.getAnim() == windupAnimToo && this.hasAnimationCompleted()) {
            this.state = 17;
            this.setAnim(grabAnim, ANIM_ONCE);
            this.params[SCROLL_BOSS_GRAB_COUNTER] = 0;
            bossEffectData = new int[9];
         }
         break;
      case 17:
         // Remember where the player was every 8 frames (3 targets), then drop hazards there.
         if (this.params[SCROLL_BOSS_GRAB_COUNTER] <= 24) {
            this.params[SCROLL_BOSS_GRAB_MARKER_X] = player.xFixed - (Game.logicCameraX << 8) - (player.velX << 1) >> 8;
            this.params[SCROLL_BOSS_GRAB_MARKER_Y] = player.yFixed - 6400 >> 8;
            if (this.params[SCROLL_BOSS_GRAB_COUNTER] % 8 == 0 && this.params[SCROLL_BOSS_GRAB_COUNTER] != 0) {
               bossEffectData[(this.params[SCROLL_BOSS_GRAB_COUNTER] / 8 - 1) * 3] = player.xFixed; // GRAB_TARGET_X
               bossEffectData[(this.params[SCROLL_BOSS_GRAB_COUNTER] / 8 - 1) * 3 + GRAB_TARGET_Y] = player.yFixed;
               bossEffectData[(this.params[SCROLL_BOSS_GRAB_COUNTER] / 8 - 1) * 3 + GRAB_TARGET_MARKER_FRAME] = 9;
            }

            this.params[SCROLL_BOSS_GRAB_COUNTER]++;
         } else {
            this.state = 4;
            this.params[SCROLL_BOSS_GRAB_COUNTER] = 0;
            spawnBossFallingHazards();
         }
         break;
      case 4:
         break;
      case 5:
         this.state = BOSS_STATE_GOTO_PENDING;
         this.params[BOSS_PENDING_STATE] = 27;
      }
   }

   /** Removes a one-shot effect actor once its animation has finished. Inlined by the original's optimizer. */
   private void updateEffectActor() {
      if (this.hasAnimationCompleted()) {
         Game.removeActorPermanently(this);
      }
   }

   /**
    * Draws the actor for this frame, called by the game's draw loop in layer order. Besides the
    * sprite, it draws type-specific extras: the tether rope between the player and
    * playerLinkActor, the boss lasers and beam markers, the lift's countdown, an enemy's
    * remaining hits, and debug boxes when debug flag 1 is set. Player overrides this.
    */
   void drawActor() {
      if (this.type == 43 && unleashed.stages125.Stages125.current() >= 0) { // PORT (stages125): the 3D dragon pillar
         this.stages125DrawPillar();
         return;
      }
      if (super.sprite == null && this.type != 43 && this.type != 47 && this.type != 57) {
         return;
      }

      if ((super.drawFlags & DRAW_HIDDEN) != 0) {
         return;
      }

      if ((super.drawFlags & DRAW_DISABLED) != 0) {
         return;
      }

      if (this.type == TYPE_SCROLLING_BOSS && Game.taskRunning) {
         return;
      }

      // Blink: scattered rings near the end of their life, and enemies in hit animations 7 and 9.
      if (this.type == TYPE_COLLECTIBLE && this.params[COLLECTIBLE_SCATTERED] == 1 && Game.frameCounter % 2 == 1 && this.params[COLLECTIBLE_AGE] >= player.params[Player.P_SCATTERED_RING_LIFETIME] * 3 / 5
         || this.type == TYPE_ENEMY && (this.getAnim() == 9 || this.getAnim() == 7) && Game.frameCounter % 2 == 1) {
         return;
      }

      if (this.type == TYPE_SWING_CHAIN) {
         this.drawChain(GameLib.graphics);
         return;
      }

      int screenX = (this.xFixed >> 8) - Entity.getScrollX(1);
      int screenY = (this.yFixed >> 8) - (Entity.getScrollY(1) - Game.viewOffsetY);
      if (this.type != TYPE_COLLECTIBLE || this.params[COLLECTIBLE_SCREEN_ICON] != 1) {
         this.setPosition(screenX, screenY);
      }

      if (this.type == TYPE_ENCOUNTER_ZONE && this.params[ZONE_SCOREBOARD_SHOWN] == 1) {
         this.drawScoreboardOverlay();
      }

      if (this.type == TYPE_ENCOUNTER_ZONE && (this.state == 0 || this.state == 3)) {
         return;
      }

      // The tether rope between the player and playerLinkActor: two filled triangles.
      if (this.type == TYPE_PLAYER && playerLinkActor != null && playerLinkActor.state != 0) {
         Actor self = this;
         int linkScreenX = (playerLinkActor.xFixed >> 8) - Entity.getScrollX(1);
         int linkScreenY = (playerLinkActor.yFixed >> 8) - (Entity.getScrollY(1) - Game.viewOffsetY);
         playerLinkActor.setPosition(linkScreenX, linkScreenY);
         int angleIndex;
         if ((
               angleIndex = getLinkAngleIndex(
                  GameLib.atan2(Math.abs(player.xFixed - playerLinkActor.xFixed), Math.abs(playerLinkActor.yFixed - player.yFixed))
               )
            )
            > 6) {
            angleIndex = 6;
         }

         int sideSign = player.xFixed < playerLinkActor.xFixed ? 1 : -1;
         if (playerLinkActor.getAnim() == 10) {
            angleIndex = 7;
            sideSign = (player.drawFlags & DRAW_FLIP_X) == 0 ? 1 : -1;
         }

         int ropeStartX = player.posX + (player.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT] >> 8);
         if ((self.drawFlags & DRAW_FLIP_X) != 0) {
            ropeStartX = player.posX - (player.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT] >> 8);
         }

         int ropeStartY = player.posY - (player.bbox[BOX_BOTTOM] - player.bbox[BOX_TOP] >> 8);
         GameLib.graphics.setColor(1613039);
         GameLib.fillTriangle(
            ropeStartX + sideSign * playerLinkStartOffsets[angleIndex][0],
            ropeStartY + playerLinkStartOffsets[angleIndex][1],
            playerLinkActor.posX + sideSign * playerLinkFirstEndOffsets[angleIndex << 1][0],
            playerLinkActor.posY + playerLinkFirstEndOffsets[angleIndex << 1][1],
            playerLinkActor.posX + sideSign * playerLinkFirstEndOffsets[(angleIndex << 1) + 1][0],
            playerLinkActor.posY + playerLinkFirstEndOffsets[(angleIndex << 1) + 1][1]
         );
         GameLib.graphics.setColor(8421504);
         GameLib.fillTriangle(
            ropeStartX + sideSign * playerLinkStartOffsets[angleIndex][0],
            ropeStartY + playerLinkStartOffsets[angleIndex][1],
            playerLinkActor.posX + sideSign * playerLinkSecondEndOffsets[angleIndex << 1][0],
            playerLinkActor.posY + playerLinkSecondEndOffsets[angleIndex << 1][1],
            playerLinkActor.posX + sideSign * playerLinkSecondEndOffsets[(angleIndex << 1) + 1][0],
            playerLinkActor.posY + playerLinkSecondEndOffsets[(angleIndex << 1) + 1][1]
         );
      }

      if (this.type == TYPE_PARALLAX_SPRITE
         && (
            bossActor.state == 23
               || bossActor.state == 24
               || bossActor.state == 25
               || bossActor.state == 26
               || bossActor.state == 14
               || bossActor.state == 15
               || bossActor.state == 16
               || bossActor.state == 29
               || bossActor.state == 30
               || bossActor.state == 31
         )) {
         Game.sprites[30].paintAFrame(GameLib.graphics, 34, 0, (bossActor.params[SCROLL_BOSS_ARENA_LEFT] >> 8) - Game.cameraX + 63, 175, 0, 0, 0);
      }

      this.paint();
      // Extras drawn over the sprite: lift countdown, enemy hit count, laser boss effects.
      if (this.type == TYPE_LIFT && this.state == 4) {
         int countdown = (this.params[LIFT_DURATION] - this.params[LIFT_RIDE_COUNTER] / 2 + 1) / 3;
         Game.fontSprites[0].drawString(GameLib.graphics, "" + countdown, super.posX - 5, super.posY - 45, 0);
      } else if (this.type == TYPE_ENEMY && (this.state == ENEMY_STATE_HIT || this.state == ENEMY_STATE_COMBO_HIT) && this.params[ENEMY_HITS_LEFT] >= 1) {
         Game.fontSprites[0].drawString(GameLib.graphics, "" + this.params[ENEMY_HITS_LEFT], super.posX - 5, (this.bbox[BOX_TOP] >> 8) + super.posY - 20, 0);
      } else if (this.type == TYPE_LASER_BOSS && this.state == 4) {
         if (this.params[LASER_BOSS_END1_X] != -1) {
            GameLib.setColor(16711680);
            GameLib.drawLine(
               (this.params[LASER_BOSS_ORIGIN_X] >> 8) - Game.cameraX,
               (this.params[LASER_BOSS_ORIGIN_Y] >> 8) - Game.cameraY,
               this.params[LASER_BOSS_END1_X] - Game.cameraX,
               this.params[LASER_BOSS_END1_Y] - Game.cameraY
            );
            GameLib.drawLine(
               (this.params[LASER_BOSS_ORIGIN_X] >> 8) - Game.cameraX + 1,
               (this.params[LASER_BOSS_ORIGIN_Y] >> 8) - Game.cameraY,
               this.params[LASER_BOSS_END1_X] - Game.cameraX + 1,
               this.params[LASER_BOSS_END1_Y] - Game.cameraY
            );
         }

         if (this.params[BOSS_PHASE] == 0) {
            Game.sprites[14]
               .paintAFrame(
                  GameLib.graphics, 28, Game.frameCounter % 3, this.params[LASER_BOSS_END1_X] - Game.cameraX, this.params[LASER_BOSS_END1_Y] - Game.cameraY, 0, 0, 0
               );
         } else if (this.params[BOSS_PHASE] == 1) {
            Game.sprites[14]
               .paintAFrame(
                  GameLib.graphics, 27, Game.frameCounter % 3, this.params[LASER_BOSS_END1_X] - Game.cameraX, this.params[LASER_BOSS_END1_Y] - Game.cameraY, 0, 0, 0
               );
         }

         if (this.params[BOSS_PHASE] == 1 && this.params[LASER_BOSS_END2_X] != -1) {
            GameLib.setColor(16711680);
            GameLib.drawLine(
               (this.params[LASER_BOSS_ORIGIN_X] >> 8) - Game.cameraX,
               (this.params[LASER_BOSS_ORIGIN_Y] >> 8) - Game.cameraY,
               this.params[LASER_BOSS_END2_X] - Game.cameraX,
               this.params[LASER_BOSS_END2_Y] - Game.cameraY
            );
            GameLib.drawLine(
               (this.params[LASER_BOSS_ORIGIN_X] >> 8) - Game.cameraX + 1,
               (this.params[LASER_BOSS_ORIGIN_Y] >> 8) - Game.cameraY,
               this.params[LASER_BOSS_END2_X] - Game.cameraX + 1,
               this.params[LASER_BOSS_END2_Y] - Game.cameraY
            );
            Game.sprites[14]
               .paintAFrame(
                  GameLib.graphics, 27, Game.frameCounter % 3, this.params[LASER_BOSS_END2_X] - Game.cameraX, this.params[LASER_BOSS_END2_Y] - Game.cameraY, 0, 0, 0
               );
         }
      } else if (this.type == TYPE_LASER_BOSS && this.state == 16 && player.yFixed <= 45568) {
         if (this.params[LASER_BOSS_COUNTDOWN] >= 0) {
            int warningX = this.xFixed < 0 ? 10 : 230;
            Game.sprites[22].paintAFrame(GameLib.graphics, 35, this.params[LASER_BOSS_COUNTDOWN], warningX, 140, 0, 0, 0);
         }
      } else if (this.type == TYPE_LASER_BOSS
         && (this.state == 7 || this.state == 8 || this.state == 9 || this.state == 11 || this.state == 10 || this.state == 6)) {
         if (this.state == 9) {
            Game.sprites[22].paintAFrame(GameLib.graphics, 32, this.params[LASER_BOSS_EFFECT_COUNTER] % 4, super.posX, super.posY - 20, 0, 0, 0);
         }

         Game.sprites[14].paintAFrame(GameLib.graphics, 15, this.params[LASER_BOSS_EFFECT_COUNTER] % 18, super.posX, this.state == 6 ? super.posY : 50, 0, 0, 0);
         this.params[LASER_BOSS_EFFECT_COUNTER]++;
      }

      // Laser boss beam phase: 7 beam markers (bossEffectData[LASER_BEAM_X ..] x positions, [LASER_BEAM_Y] y).
      if (this.type == TYPE_LASER_BOSS && (this.state == 36 || this.state == 38)) {
         for (int i = 0; i < 7; i++) {
            Game.sprites[14]
               .paintAFrame(
                  GameLib.graphics, 16, Game.frameCounter % 3, (bossEffectData[i] >> 8) - Game.cameraX, (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY, 0, 0, 0
               );
         }
      }

      if (this.type == TYPE_LASER_BOSS && (this.state == 37 || this.state == 38 && player.params[Player.P_HURT_COOLDOWN] == 50)) {
         GameLib.setColor(16711680);
         player.params[Player.P_AIR_LEFT] = 20000 - GameLib.frameDeltaMs;

         for (int i2 = 0; i2 < 7; i2++) {
            if (encounterPositionEnabled[i2]) {
               if (i2 != 0 && i2 != 6 && this.params[LASER_BOSS_EFFECT_COUNTER] % 38 >= 0 && this.params[LASER_BOSS_EFFECT_COUNTER] % 38 <= 18) {
                  Game.sprites[14]
                     .paintAFrame(
                        GameLib.graphics, 30, Game.frameCounter % 3, (bossEffectData[i2] >> 8) - Game.cameraX, (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY, 0, 0, 0
                     );
               } else {
                  GameLib.drawLine(
                     (bossEffectData[i2] >> 8) - Game.cameraX,
                     (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY,
                     (bossEffectData[i2] >> 8) - Game.cameraX,
                     (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - Game.cameraY
                  );
                  GameLib.drawLine(
                     (bossEffectData[i2] >> 8) - Game.cameraX + 1,
                     (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY,
                     (bossEffectData[i2] >> 8) - Game.cameraX + 1,
                     (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - Game.cameraY
                  );
                  Game.sprites[14]
                     .paintAFrame(GameLib.graphics, 30, 0, (bossEffectData[i2] >> 8) - Game.cameraX, (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY, 0, 0, 0);
                  Game.sprites[14]
                     .paintAFrame(
                        GameLib.graphics,
                        27,
                        Game.frameCounter % 3,
                        (bossEffectData[i2] >> 8) - Game.cameraX,
                        (Game.activeCameraRegionActor.bbox[BOX_TOP] >> 8) + 178 - Game.cameraY,
                        0,
                        0,
                        0
                     );
               }
            } else {
               Game.sprites[14]
                  .paintAFrame(
                     GameLib.graphics, 16, Game.frameCounter % 3, (bossEffectData[i2] >> 8) - Game.cameraX, (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY, 0, 0, 0
                  );
            }
         }
      }

      if (this.type == TYPE_LASER_BOSS && this.state == 39) {
         for (int i3 = 0; i3 < 7; i3++) {
            if (Game.frameCounter % 2 != 0) {
               Game.sprites[14]
                  .paintAFrame(GameLib.graphics, 16, 0, (bossEffectData[i3] >> 8) - Game.cameraX, (bossEffectData[LASER_BEAM_Y] >> 8) - Game.cameraY, 0, 0, 0);
            }
         }
      }

      if (this.type == TYPE_PLAYER && bossActor != null && bossActor.state == 17) {
         // PORT (widescreen): params[16] is relative to the original's camera and drawn relative to
         // it once more, as in the original (so it lands left of the original view, usually off its
         // screen). Clip it to where the original 176-pixel view is in the wider picture, so the
         // same part of it shows as on the original's screen.
         boolean wide = Game.wideExtra() > 0;
         int clipX = 0;
         int clipY = 0;
         int clipW = 0;
         int clipH = 0;
         if (wide) {
            clipX = GameLib.graphics.getClipX();
            clipY = GameLib.graphics.getClipY();
            clipW = GameLib.graphics.getClipWidth();
            clipH = GameLib.graphics.getClipHeight();
            GameLib.graphics.clipRect(Game.logicCameraX - Game.cameraX, 0, GameLib.getScreenWidth() - Game.wideExtra(), GameLib.getScreenHeight());
         }

         Game.sprites[35]
            .paintAFrame(
               GameLib.graphics,
               0,
               bossActor.params[SCROLL_BOSS_GRAB_COUNTER] % 5,
               bossActor.params[SCROLL_BOSS_GRAB_MARKER_X] - Game.cameraX,
               bossActor.params[SCROLL_BOSS_GRAB_MARKER_Y] - Game.cameraY,
               0,
               0,
               0
            );
         if (wide) {
            GameLib.graphics.setClip(clipX, clipY, clipW, clipH);
         }
      }

      if (this.type == TYPE_SCROLLING_BOSS && this.state == 21) {
         Game.sprites[30].paintAFrame(GameLib.graphics, 27, 0, this.params[SCROLL_BOSS_MARKER_X] - Game.cameraX, this.params[SCROLL_BOSS_MARKER_Y], 0, 0, 0);
      }

      if (this.type == TYPE_SCROLLING_BOSS && this.state == 22) {
         Game.sprites[30]
            .paintAFrame(GameLib.graphics, 9, 0, this.params[SCROLL_BOSS_MARKER_X] - Game.cameraX, this.params[SCROLL_BOSS_MARKER_Y], this.params[BOSS_PHASE] == 0 ? 0 : 1, 0, 0);
      }

      // Scrolling boss grab attack: the three remembered target markers (bossEffectData, 3 ints per target).
      // ORIGINAL BEHAVIOR: the second paintAFrame below uses cameraX for the y position.
      if (this.type == TYPE_PLAYER && Game.hasStageFlag2And512(Game.levelIndex) && (bossActor.state == 17 || bossActor.state == 4)) {
         for (int target = 0; target < 3; target++) {
            if (bossEffectData[target * 3] != 0) { // GRAB_TARGET_X
               if (bossEffectData[target * 3 + GRAB_TARGET_MARKER_FRAME] >= 0) {
                  Game.sprites[35]
                     .paintAFrame(
                        GameLib.graphics,
                        1,
                        bossEffectData[target * 3 + GRAB_TARGET_MARKER_FRAME],
                        bossEffectData[target * 3] - (Game.cameraX << 8) >> 8,
                        bossEffectData[target * 3 + GRAB_TARGET_Y] - (Game.cameraY << 8) >> 8,
                        0,
                        0,
                        0
                     );
                  bossEffectData[target * 3 + GRAB_TARGET_MARKER_FRAME]--;
               } else {
                  Game.sprites[35]
                     .paintAFrame(
                        GameLib.graphics,
                        2,
                        0,
                        bossEffectData[target * 3] - (Game.cameraX << 8) >> 8,
                        bossEffectData[target * 3 + GRAB_TARGET_Y] - (Game.cameraX << 8) >> 8,
                        0,
                        0,
                        0
                     );
               }
            }
         }
      }

      // Debug: draw bounding boxes and patrol regions.
      if (Game.isDebugFlagSet(1)
         && (
            this.type == TYPE_PLAYER
               || this.type == TYPE_LEAPING_ENEMY
               || this.type == TYPE_ENEMY
               || this.type == TYPE_COLLECTIBLE
               || this.type == TYPE_PROXIMITY_ANIMATED
               || this.type == 43
               || this.type == 57
               || this.type == TYPE_MOVING_PLATFORM
               || this.type == 47
               || this.type == TYPE_HAZARD_EFFECT
               || this.type == TYPE_BREAKABLE
               || this.type == TYPE_CRUSHING_PLATFORM
               || this.type == TYPE_SCROLLING_BOSS
               || this.type == TYPE_BOSS_COMPANION
         )) {
         this.updateBoundingBox();
         GameLib.graphics.setColor(16711680);
         GameLib.graphics
            .drawRect(
               (this.bbox[BOX_LEFT] + this.xFixed >> 8) - Game.cameraX,
               (this.bbox[BOX_TOP] + this.yFixed >> 8) - (Game.cameraY - Game.viewOffsetY),
               this.bbox[BOX_RIGHT] - this.bbox[BOX_LEFT] >> 8,
               this.bbox[BOX_BOTTOM] - this.bbox[BOX_TOP] >> 8
            );
         GameLib.graphics.drawRect((this.xFixed >> 8) - Game.cameraX, (this.yFixed >> 8) - (Game.cameraY - Game.viewOffsetY), 1, 1);
         if (this.type == TYPE_LEAPING_ENEMY || this.type == TYPE_ENEMY || this.type == 43 || this.type == 47 || this.type == TYPE_CRUSHING_PLATFORM || this.type == 57) {
            GameLib.graphics.setColor(16711680);
            GameLib.graphics
               .drawRect(
                  (this.params[BOX_LEFT] >> 8) - Game.cameraX,
                  (this.params[BOX_TOP] >> 8) - Game.cameraY,
                  this.params[BOX_RIGHT] - this.params[BOX_LEFT] >> 8,
                  this.params[BOX_BOTTOM] - this.params[BOX_TOP] >> 8
               );
         }
      }
   }

   /** Draws the type-48 scoreboard overlay. Inlined by the original's optimizer. */
   private void drawScoreboardOverlay() {
      if (this.params[ZONE_SCOREBOARD_DELAY] <= 30) {
         this.params[ZONE_SCOREBOARD_DELAY]++;
      } else {
         this.params[ZONE_SCOREBOARD_X] += 0; // the bytecode keeps a zero x-step here
         this.params[ZONE_SCOREBOARD_Y] += -2;
         if (this.params[ZONE_SCOREBOARD_X] >= 88) {
            this.params[ZONE_SCOREBOARD_X] = 88;
         }

         if (this.params[ZONE_SCOREBOARD_Y] <= 30) {
            this.params[ZONE_SCOREBOARD_Y] = 30;
         }
      }

      // Widescreen: params[8] and params[12] are x positions on the 176-pixel screen; centered.
      int boardX = this.params[ZONE_SCOREBOARD_X] + Game.wideCenter();
      if (super.sprite != null) {
         super.sprite.paintAFrame(GameLib.graphics, 2, 0, boardX, this.params[ZONE_SCOREBOARD_Y], 0, 0, 0);
      }

      int ones = this.params[ZONE_ENEMY_COUNT] % 10;
      int tens = this.params[ZONE_ENEMY_COUNT] / 10;
      if (Game.sprites[22] != null) {
         Game.sprites[22].paintAFrame(GameLib.graphics, ones + 12, 0, boardX + 9, this.params[ZONE_SCOREBOARD_Y] + 13, 0, 0, 0);
         Game.sprites[22].paintAFrame(GameLib.graphics, tens + 12, 0, boardX - 9, this.params[ZONE_SCOREBOARD_Y] + 13, 0, 0, 0);
      }

      if (this.params[ZONE_BANNER_ON] == 1) {
         this.params[ZONE_BANNER_Y] += 2;
         if (this.params[ZONE_BANNER_Y] >= 100) {
            this.params[ZONE_BANNER_Y] = 100;
         }

         byte frame = 0;
         if (this.params[ZONE_BANNER_BLINK] > 2) {
            frame = 1;
         }

         int followOffset = 0;
         if (this.params[ZONE_BANNER_Y] >= 100) {
            followOffset = player.posX - (this.params[ZONE_BANNER_X] + Game.wideCenter()) >> 2;
         }

         super.sprite.paintAFrame(GameLib.graphics, 3, frame, this.params[ZONE_BANNER_X] + Game.wideCenter() + followOffset, this.params[ZONE_BANNER_Y], 0, 0, 0);
         this.params[ZONE_BANNER_BLINK]++;
         if (this.params[ZONE_BANNER_BLINK] >= 6) {
            this.params[ZONE_BANNER_BLINK] = 0;
         }
      }
   }

   /** Draws a type-42 chain: the head frame, then the links swinging along it. Inlined by the original's optimizer. */
   private void drawChain(Graphics g) {
      int screenX = (this.xFixed >> 8) - Game.cameraX;
      int screenY = (this.yFixed >> 8) - (Game.cameraY - Game.viewOffsetY);
      int swingAngle = this.params[SWING_ANGLE];
      int linkLength = unleashed.stages125.Stages125.playing(Game.levelIndex) ? 1843 : 2304; // PORT (stages125): its 9 px links
      int linkStepX = linkLength * GameLib.cos(swingAngle >> 8) >> 8;
      int linkStepY = linkLength * GameLib.sin(swingAngle >> 8) >> 8;
      int linkCount = this.params[SWING_LINK_COUNT] - 1;
      int linkXFixed = screenX << 8;
      int linkYFixed = screenY << 8;
      super.sprite.setPalette(this.params[SWING_PALETTE]);
      super.sprite
         .paintAFrame(
            g,
            this.params[SWING_HEAD_ANIM],
            (Game.gameState != 13 ? 1 : Game.frameCounter) % super.sprite.getAFrameCount(this.params[SWING_HEAD_ANIM]),
            screenX,
            screenY,
            super.drawFlags,
            0,
            0
         );
      linkYFixed = linkYFixed + linkLength;

      for (int link = 1; link <= linkCount; link++) {
         super.sprite.paintAFrame(g, 1, 0, linkXFixed >> 8, linkYFixed >> 8, 0, 0, 0);
         linkXFixed = linkXFixed + linkStepX - (linkStepX * GameLib.sin((link - 1 << 7) / linkCount) >> 10);
         linkYFixed = linkYFixed + linkStepY + (linkStepY * GameLib.sin((link - 1 << 7) / linkCount) >> 10);
      }
   }

   /** Debug view: draws every path segment as a red/yellow/blue line. */
   public static void drawPathSegments(Graphics g) {
      g.setClip(0, Game.viewOffsetY, Game.viewWidth, Game.viewHeight);

      for (int path = 0; path < pathCount; path++) {
         for (int segment = 0; segment < pathData[path][PATH_SEGMENT_COUNT]; segment++) {
            loadSegmentEndpoints(path, segment);
            int startX = segmentStartXFixed >> 8;
            int startY = segmentStartYFixed >> 8;
            int endX = segmentEndXFixed >> 8;
            int endY = segmentEndYFixed >> 8;
            int camX = Game.cameraX;
            int camY = Game.cameraY;
            int screenStartX = startX - camX;
            int screenEndX = endX - camX;
            int screenStartY = startY - camY;
            int screenEndY = endY - camY;
            g.setColor(16711680);
            g.drawLine(screenStartX, screenStartY - 1 + Game.viewOffsetY, screenEndX, screenEndY - 1 + Game.viewOffsetY);
            g.setColor(16776960);
            g.drawLine(screenStartX, screenStartY + Game.viewOffsetY, screenEndX, screenEndY + Game.viewOffsetY);
            g.setColor(255);
            g.drawLine(screenStartX, screenStartY + 1 + Game.viewOffsetY, screenEndX, screenEndY + 1 + Game.viewOffsetY);
         }
      }
   }

   /**
    * Advances the animation clock by elapsedMs and steps frames (forward, or backward with
    * DRAW_PLAY_BACKWARD). At the end the animation loops, or holds its last frame with
    * DRAW_PLAY_ONCE, and animationCompleted is set. Actors with DRAW_MOVE_WITH_ANIM move
    * (moveWithCollisionChecks) once if the current frame's duration has not run out, otherwise
    * once after each frame step processed (all steps use the duration read before the loop).
    * Called every game frame.
    */
   final void advanceAnimation(int elapsedMs) {
      this.animationCompleted = false;
      if (super.sprite == null) {
         return;
      }

      if (super.aframeTimer < 0) {
         return;
      }

      if ((super.drawFlags & DRAW_ANIM_PAUSED) != 0) {
         return;
      }

      if (this.getAnim() < 0) {
         return;
      }

      super.aframeTimer += elapsedMs;
      int frameDurationMs;
      if ((frameDurationMs = this.getAFrameDurationMs()) > super.aframeTimer && (super.drawFlags & DRAW_MOVE_WITH_ANIM) != 0) {
         this.moveWithCollisionChecks();
      }

      int nextFrame;
      while (super.aframeTimer >= frameDurationMs) {
         super.aframeTimer -= frameDurationMs;
         nextFrame = this.getAFrame();
         if ((super.drawFlags & DRAW_PLAY_BACKWARD) == 0) {
            nextFrame++;
         } else {
            nextFrame--;
         }

         if (nextFrame >= this.getAFrameCount() || nextFrame < 0) {
            this.animationCompleted = true;
            if ((super.drawFlags & DRAW_PLAY_ONCE) != 0) {
               if ((super.drawFlags & DRAW_PLAY_BACKWARD) == 0) {
                  this.setAFrame(nextFrame - 1);
               } else {
                  this.setAFrame(0);
               }
            } else {
               if ((super.drawFlags & DRAW_PLAY_BACKWARD) == 0) {
                  this.setAFrame(0);
               } else {
                  this.setAFrame(nextFrame - 1);
               }

               this.aframeOffsetXFixed = 0;
               this.aframeOffsetYFixed = 0;
               this.updateBoundingBox();
            }

            if ((super.drawFlags & DRAW_MOVE_WITH_ANIM) != 0) {
               this.moveWithCollisionChecks();
            }
         } else {
            this.setAFrame(nextFrame);
            this.updateBoundingBox();
            if ((super.drawFlags & DRAW_MOVE_WITH_ANIM) != 0) {
               this.moveWithCollisionChecks();
            }
         }
      }

      if ((this.flags & FLAG_KEEPS_RIDER_ON_TOP) != 0 && player.attachedActor == this && player.state == 3) {
         player.yFixed = this.yFixed + this.bbox[BOX_TOP] - 256;
      }
   }

   /**
    * Returns true if the current animation reached its end during the last advanceAnimation
    * call.
    */
   final boolean hasAnimationCompleted() {
      return this.animationCompleted;
   }

   /**
    * Starts animation animId (if it is not already playing, or always with ANIM_RESTART). By
    * default the velocities and path speed are cleared; the ANIM_KEEP_* options keep them.
    * ANIM_ONCE holds the last frame instead of looping and ANIM_REVERSE plays backward. For the
    * player on a path, the animation is first swapped for its path variant unless
    * ANIM_NO_PATH_VARIANT is set.
    */
   final void setAnim(int animId, int options) {
      switch (this.type) {
         case TYPE_PLAYER:
            if ((options & ANIM_NO_PATH_VARIANT) == 0 && player.isFollowingPath()) {
               if ((animId == 0 || animId == 10 || animId == 11) && Player.getBaseAnimationId(this.getAnim()) != this.getAnim()) {
                  return;
               } else {
                  animId = player.selectPathAnimation(animId);
                  super.drawFlags = scratchInts[SCRATCH_DRAW_FLAGS];
               }
            }
         default:
            if (animId != super.getAnim() || (options & ANIM_RESTART) != 0) {
               this.animationCompleted = false;
               if ((options & ANIM_SHIFT_BY_BBOX_BOTTOM) != 0) {
                  this.yFixed += this.bbox[BOX_BOTTOM];
               }

               super.setAnim(animId, -1);
               this.setAFrame(0);
               super.aframeTimer = 0;
               this.aframeOffsetXFixed = 0;
               this.aframeOffsetYFixed = 0;
               if ((options & ANIM_KEEP_VEL_X) == 0) {
                  this.velX = 0;
               }

               if ((options & ANIM_KEEP_VEL_Y) == 0) {
                  this.velY = 0;
               }

               if ((options & ANIM_KEEP_PATH_SPEED) == 0) {
                  this.pathSpeedFixed = 0;
               }

               super.drawFlags &= ~DRAW_PLAY_ONCE;
               if ((options & ANIM_ONCE) != 0) {
                  super.drawFlags |= DRAW_PLAY_ONCE;
               }

               super.drawFlags &= ~DRAW_PLAY_BACKWARD;
               if ((options & ANIM_REVERSE) != 0) {
                  super.drawFlags |= DRAW_PLAY_BACKWARD;
                  this.setAFrame(super.sprite.getAFrameCount(this.getAFrame()) - 1);
               }
            }

            this.updateBoundingBox();
            if ((options & ANIM_SHIFT_BY_BBOX_BOTTOM) != 0) {
               this.yFixed += this.bbox[BOX_BOTTOM];
            }

            if ((this.flags & FLAG_KEEPS_RIDER_ON_TOP) != 0 && player.attachedActor == this && player.state == 3) {
               player.yFixed = this.yFixed + this.bbox[BOX_TOP] - 256;
            }
      }
   }

   /**
    * Contact checks run at the start of updateActor. Removes the actor if
    * FLAG_REMOVE_WHEN_ANIM_DONE is set and its animation has ended; checks tethers and hazards
    * for actors with the matching flags; then resolves solid contact with the player. Returns
    * true if the actor was removed or its update should be skipped.
    */
   public final boolean handleActorCollisions() {
      if ((this.flags & FLAG_REMOVE_WHEN_ANIM_DONE) != 0 && this.animationCompleted) {
         Game.removeActorPermanently(this);
         return true;
      } else {
         if (((this.flags & FLAG_ATTACK_TARGET) != 0 || (this.flags & FLAG_HIT_BY_HAZARD_EFFECTS) != 0 || (this.flags & FLAG_HIT_BY_REGION_HAZARDS) != 0) && this.collideWithLinkedActors()) {
            return true;
         }

         if ((this.flags & FLAG_ANY_CONTACT_SIDE) != 0) {
            Player thePlayer = player;
            if (this.collideWithActor(thePlayer, this.flags)) {
               return true;
            }
         }

         return false;
      }
   }

   /**
    * Checks the active actors this actor reacts to through its flags: the tether
    * (FLAG_ATTACK_TARGET), hazard effects and region hazards. Returns true if one hit it.
    * Inlined by the original's optimizer.
    */
   private boolean collideWithLinkedActors() {
      for (int i = 0; i < Game.activeActorCount; i++) {
         Actor other = Game.activeActors[i];
         if ((this.flags & FLAG_ATTACK_TARGET) != 0 && other.type == TYPE_PLAYER_LINK) {
            if (other.state == 0 || other.state == 3) {
               continue;
            }

            if (this.overlapsActorBounds(other, false)) {
               other.updatePlayerLinkActor(this);
               this.onActorInteraction(other, HIT_TETHER);
               return true;
            }
         }

         if ((this.flags & FLAG_HIT_BY_HAZARD_EFFECTS) != 0 && other.type == TYPE_HAZARD_EFFECT) {
            if (this.overlapsActorBounds(other, false)) {
               this.onActorInteraction(other, HIT_HAZARD_EFFECT);
               return true;
            }

            if (movingActorsOverlap(other, player)) {
               player.onActorInteraction(other, HIT_HAZARD_EFFECT);
               return true;
            }
         }

         if ((this.flags & FLAG_HIT_BY_REGION_HAZARDS) != 0 && other.type == TYPE_REGION_HAZARD && this.overlapsActorBounds(other, false)) {
            this.onActorInteraction(other, HIT_REGION_HAZARD);
            return true;
         }
      }

      return false;
   }

   /**
    * Resolves contact between this solid actor and {@code other} (the player): first the touch
    * sides in bits 0..3 of {@code flags} (the player lands on platforms, lifts and the boss's
    * back, or is hurt), then the solid sides in bits 5..8, which push the player out. Bits 4 and
    * 9 are the CONTACT_ALWAYS_TEST option of each set (see FLAG_SOLID_SIDES_SHIFT).
    * Inlined by the original's optimizer.
    */
   private boolean collideWithActor(Actor other, int flags) {
      if ((other.drawFlags & DRAW_HIDDEN) == 0 && this != other && (this.bbox[BOX_TOP] > 0 || this.type != TYPE_LIFT)) {
         if (this.bbox[BOX_RIGHT] <= this.bbox[BOX_LEFT] || this.bbox[BOX_BOTTOM] <= this.bbox[BOX_TOP]) {
            return false;
         }

         if (other.bbox[BOX_RIGHT] <= other.bbox[BOX_LEFT] || other.bbox[BOX_BOTTOM] <= other.bbox[BOX_TOP]) {
            return false;
         }

         if (other != player || other.state != 20) {
            collisionProbeActor.copyCollisionStateFrom(other);
            int mask = this.getActorContactMask(other, flags);
            // PORT (stages125, docs/STAGES125.md): an item's solid box (240x320 stages) opens to a ball or a fast
            // player that meets it instead of stopping him, and a falling ball bounces off it as off an enemy
            if (this.type == TYPE_COLLECTIBLE && other == player && unleashed.stages125.Stages125.scalesPlayer()) {
               if (this.state != 2) {
                  return false;
               }
               if (player.getAnim() == 6 || isPlayerAboveSpeedThreshold()) {
                  return false; // not solid to a ball or a fast player: it opens to them (stages125ItemTests)
               }
            }
            if (player.state == 3 && player.attachedActor == this || mask != 0) {
               if ((this.flags & FLAG_HURTS_ON_CONTACT) != 0) {
                  player.onActorInteraction(this, HIT_CONTACT);
                  Game.playGameSound(1, -1, false);
               }

               switch (this.type) {
                  case TYPE_MOVING_PLATFORM:
                     if (player.attachedActor != this) {
                        if (this.params[PLATFORM_VARIANT] != 15) {
                           this.setAnim(this.params[PLATFORM_VARIANT] + 1, 0);
                        }

                        player.attachedActor = this;
                        player.handleActorContactMode(this, 1, 0);
                     }
                     break;
                  case TYPE_LIFT:
                     player.attachedActor = this;
                     player.xFixed = this.xFixed;
                     player.handleActorContactMode(this, 1, 0);
                     break;
                  case 47:
                     if (player.attachedActor != this) {
                        player.attachedActor = this;
                        player.handleActorContactMode(this, 1, 0);
                     }
                     break;
                  case TYPE_SCROLLING_BOSS:
                     if (player.attachedActor != this) {
                        player.attachedActor = this;
                        player.handleActorContactMode(this, 1, 0);
                     }
               }
            }

            // Bits 5..8 of flags are the solid sides (bit 9 their CONTACT_ALWAYS_TEST option);
            // the 511 mask keeps bits 5..13, but getActorContactMask only reads the low 5.
            // Push the player out of them.
            flags = (flags >>= FLAG_SOLID_SIDES_SHIFT) & 511;
            if (collisionProbeActor.velX * other.velX < 0) {
               collisionProbeActor.velX = other.velX;
            }

            if (collisionProbeActor.velY * other.velY < 0) {
               collisionProbeActor.velY = other.velY;
            }

            if ((mask = this.getActorContactMask(collisionProbeActor, flags)) != 0) {
               if (this.type == TYPE_BREAKABLE && this.state == 1 && (player.getAnim() == 4 || player.getAnim() == 6 || player.getAnim() == 181)) {
                  this.onActorInteraction(player, HIT_CONTACT);
                  return true;
               }
               // PORT (stages125, docs/STAGES125.md): an item box met on a side opens to the same poses or a speed of
               // 5632 (its units) or more, as the 240x320 build's contact does
               if (this.type == TYPE_COLLECTIBLE && this.state == 2 && unleashed.stages125.Stages125.scalesPlayer()
                     && (player.getAnim() == 4 || player.getAnim() == 6 || player.getAnim() == 181 || Math.abs(player.getSignedSpeed()) >= 5632)) {
                  this.flags &= ~FLAG_ANY_CONTACT_SIDE;
                  this.onActorInteraction(player, HIT_CONTACT);
                  return true;
               }

               boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;
               if ((mask & (CONTACT_FRONT | CONTACT_BACK)) != 0 && other.attachedActor != this) {
                  if ((this.flags & FLAG_SOFT_SIDES) == 0) {
                     player.setFacingRelativeSpeed(0, true);
                  } else if (Math.abs(player.getSignedSpeed()) > 1792) {
                     player.setFacingRelativeSpeed(1792, true);
                  }

                  int targetX = 2139062143;
                  if ((mask & CONTACT_FRONT) != 0) {
                     if (facingRight) {
                        targetX = this.xFixed + this.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT] + 512;
                     } else {
                        targetX = this.xFixed + this.bbox[BOX_LEFT] - player.bbox[BOX_RIGHT] - 512;
                     }
                  }

                  if ((mask & CONTACT_BACK) != 0) {
                     if (!facingRight) {
                        targetX = this.xFixed + this.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT] + 512;
                     } else {
                        targetX = this.xFixed + this.bbox[BOX_LEFT] - player.bbox[BOX_RIGHT] - 512;
                     }
                  }

                  if (targetX != 2139062143) {
                     collisionProbeActor.copyCollisionStateFrom(player);
                     collisionProbeActor.tileCollisionFlags = TILE_TEST_WALLS | TILE_SNAP_TO_WALL;
                     collisionProbeActor.velX = targetX - collisionProbeActor.xFixed;
                     collisionProbeActor.velY = 0;
                     collisionProbeActor.pathIndex = -1;
                     collisionProbeActor.moveWithCollisionChecks();
                     player.xFixed = collisionProbeActor.xFixed;
                  }
               }

               if (other == player && (mask & (CONTACT_TOP | CONTACT_BOTTOM)) != 0) {
                  int overlapY = player.yFixed + player.bbox[BOX_BOTTOM] - (this.yFixed + this.bbox[BOX_TOP]);
                  if ((mask & CONTACT_TOP) != 0 && player.attachedActor != this && (overlapY <= 0 || overlapY < this.velY + moveY(player))) { // PORT (stages125): moveY
                     player.handleActorContactMode(this, 1, 0);
                     if ((this.flags & FLAG_KEEPS_PLAYER_VEL_Y) == 0) {
                        player.velY = 0;
                     }
                  }

                  if ((mask & CONTACT_BOTTOM) != 0) {
                     player.yFixed = this.yFixed + this.bbox[BOX_BOTTOM] - player.bbox[BOX_TOP];
                     if ((this.flags & FLAG_KEEPS_PLAYER_VEL_Y) == 0) {
                        player.velY = 0;
                     }
                  }
               }
            }
         }
      }

      return false;
   }

   /**
    * Reacts to the results of sampleTileCollisions(): snaps the actor against walls, floors and
    * ceilings and stops its velocity, as its tileCollisionFlags ask. Bouncing scattered rings
    * lose half their speed instead of stopping. Returns true if the actor hit something.
    */
   /** One of the 240x320 build's pixels in game pixels (8.8): 4/5. */
   static final int JAR_PIXEL = 205;

   public final boolean resolveTileCollisions() {
      boolean collided = false;
      if (this.tileCollisionResults == null) {
         return false;
      } else {
         byte[] wallResults;
         if (((wallResults = this.tileCollisionResults[TILE_ROW_WALL])[0] & TILE_HIT_SOLID) != 0
            && this.velX != 0
            && (stages125Tiles || this.tileCollisionResults[TILE_ROW_WALL][TILE_FIRST_SAMPLE + 1] != 0 || this.tileCollisionResults[TILE_ROW_GROUND][TILE_SUMMARY] != 0)) {
            if ((this.tileCollisionFlags & TILE_SNAP_TO_WALL) != 0 && stages125Tiles) {
               // PORT (stages125): the 240x320 build snaps right against the tile, with no pull-back
               if (this.velX > 0) {
                  this.xFixed = ((this.xFixed + this.bbox[BOX_RIGHT] + TILE_PX >> 8) / 16 << 8 << 4) - TILE_PX - this.bbox[BOX_RIGHT];
               } else {
                  this.xFixed = ((this.xFixed + this.bbox[BOX_LEFT] - TILE_PX + 4096 >> 8) / 16 << 8 << 4) + TILE_PX - this.bbox[BOX_LEFT];
               }
            } else if ((this.tileCollisionFlags & TILE_SNAP_TO_WALL) != 0) {
               if (this.velX > 0) {
                  if (this.velX >= 4096) {
                     this.xFixed = ((this.xFixed + this.bbox[BOX_RIGHT] + 256 >> 8) / 16 << 8 << 4) - 256 - this.bbox[BOX_RIGHT] - (this.velX - 4096 >> 2);
                  } else {
                     this.xFixed = ((this.xFixed + this.bbox[BOX_RIGHT] + 256 >> 8) / 16 << 8 << 4) - 256 - this.bbox[BOX_RIGHT] - 768;
                  }
               } else {
                  this.xFixed = ((this.xFixed + this.bbox[BOX_LEFT] - 256 + 4096 >> 8) / 16 << 8 << 4) + 256 - this.bbox[BOX_LEFT];
               }
            }

            if ((this.tileCollisionFlags & TILE_STOP_AT_WALL) != 0) {
               if (stages125Tiles && this.type == TYPE_PLAYER) {
                  // PORT (stages125): there a player running into a wall drops to the idle animation
                  int anim = this.getAnim();
                  if (anim == 2 || anim == 3 || anim == 4 || anim == 68) {
                     this.setAnim(0, 6);
                  }
               }
               this.velX = 0;
               collided = true;
            } else {
               collided = this.handleTileCollisionCallback(true);
            }

            this.sampleTileCollisions();
         }

         byte[] verticalResults;
         byte verticalHit;
         if (((verticalHit = (verticalResults = this.tileCollisionResults[TILE_ROW_VERTICAL])[0]) & TILE_HIT_SOLID) != 0) {
            if ((this.tileCollisionFlags & TILE_SNAP_TO_FLOOR) != 0) {
               if (this.velY > 0) {
                  this.yFixed = ((this.yFixed + this.bbox[BOX_BOTTOM] + TILE_PX >> 8) / 16 << 8 << 4) - TILE_PX - this.bbox[BOX_BOTTOM];
               } else {
                  this.yFixed = ((this.yFixed + this.bbox[BOX_TOP] - TILE_PX + 4096 >> 8) / 16 << 8 << 4) + TILE_PX - this.bbox[BOX_TOP];
               }
            }

            if ((this.tileCollisionFlags & TILE_STOP_AT_FLOOR) != 0) {
               if (this.type == TYPE_COLLECTIBLE) {
                  if (this.params[COLLECTIBLE_SCATTERED] == 1 && this.velY > 0) {
                     this.velY = -(this.velY - (this.velY >> 1));
                  } else {
                     this.velY = 0;
                  }
               } else {
                  this.velY = 0;
               }

               collided = true;
            } else {
               collided = this.handleTileCollisionCallback(false);
            }
         } else if ((verticalHit & TILE_HIT_LETHAL) != 0) {
            // Only code-2 tiles below: not solid, nothing to resolve.
            return false;
         }

         return collided;
      }
   }

   /**
    * Default reaction to a tile hit when the TILE_STOP_* flag is not set: a walking or path-
    * following player that hits a wall stops. Guarded against re-entry. Always returns true
    * unless re-entered.
    */
   private boolean handleTileCollisionCallback(boolean horizontal) {
      if (isHandlingTileCollision) {
         return false;
      } else {
         isHandlingTileCollision = true;
         if (this.type == TYPE_PLAYER && horizontal && (this.state == 0 || this.state == 3 || player.isFollowingPath())) {
            this.velX = 0;
         }

         isHandlingTileCollision = false;
         return true;
      }
   }

   /**
    * Checks whether this frame's movement (velX, velY) crosses a path segment; if it does,
    * snaps the actor onto the path, converts its velocity to path speed and returns true. The
    * player ignores paths with path flag 16384.
    */
   private boolean tryAttachToPath() {
      if (this.velY == 0 && this.velX == 0) {
         return false;
      } else {
         int hitPath = -1;
         int hitSegment = -1;
         int x = this.xFixed;
         int y = this.yFixed;

         for (int path = 0; path < pathCount; path++) {
            int pathFlags = getPathFlags(path);
            if ((this.type != TYPE_PLAYER || (pathFlags & 16384) != 16384)
               && pointInRect(x, y, pathData[path][PATH_LEFT], pathData[path][PATH_TOP], pathData[path][PATH_RIGHT], pathData[path][PATH_BOTTOM])) {
               for (int segment = 0; segment < pathData[path][PATH_SEGMENT_COUNT]; segment++) {
                  if (findMovementSegmentIntersection(x, y, path, segment, this.velX, this.velY) && (x != scratchInts[SCRATCH_X] || y != scratchInts[SCRATCH_Y])) {
                     hitPath = path;
                     hitSegment = segment;
                     break;
                  }
               }

               if (hitPath >= 0) {
                  break;
               }
            }
         }

         if (hitPath >= 0) {
            this.pathIndex = (short)hitPath;
            this.pathSegmentIndex = (short)hitSegment;
            this.xFixed = scratchInts[SCRATCH_X];
            this.yFixed = scratchInts[SCRATCH_Y];
            this.pathForward = (super.drawFlags & DRAW_FLIP_X) == 0;
            this.projectVelocityOntoPath(this.pathIndex, this.pathSegmentIndex, this.velX, this.velY, (super.drawFlags & DRAW_FLIP_X) == 0);
            this.pathSpeedFixed = scratchInts[SCRATCH_PATH_SPEED];
            this.pathXFixed = this.xFixed;
            this.pathYFixed = this.yFixed;
            this.clearPathOnModeOne(0);
            this.velY = 0;
            this.velX = 0;
            if (this.type == TYPE_COLLECTIBLE && this.params[COLLECTIBLE_SCATTERED] == 1) {
               this.params[COLLECTIBLE_GRAVITY] = 0;
            }

            return true;
         } else {
            return false;
         }
      }
   }

   /**
    * Copies position, velocity, path state and bbox from source; used to set up
    * collisionProbeActor for trial moves.
    */
   private void copyCollisionStateFrom(Actor source) {
      this.pathIndex = source.pathIndex;
      this.pathSegmentIndex = source.pathSegmentIndex;
      this.pathForward = source.pathForward;
      this.pathXFixed = source.pathXFixed;
      this.pathYFixed = source.pathYFixed;
      this.xFixed = source.xFixed;
      this.yFixed = source.yFixed;
      this.velX = source.velX;
      this.velY = source.velY;

      for (int i = 0; i < 4; i++) {
         this.bbox[i] = source.bbox[i];
      }
   }

   /**
    * Tests which sides of this actor other touches, sweeping both boxes by their velocities
    * along the tested axis. sides holds the sides to test (CONTACT_* bits) plus
    * CONTACT_ALWAYS_TEST to test even when the actors are not moving toward each other. Returns
    * the CONTACT_* bits that touch.
    */
   private int getActorContactMask(Actor other, int sides) {
       boolean unusedA = false;
       boolean unusedB = false;
       int mask = 0;
       // ORIGINAL BEHAVIOR: a request for CONTACT_BACK alone returns 0 here.
       if ((sides & (CONTACT_TOP | CONTACT_BOTTOM | CONTACT_FRONT)) == 0) {
           return 0;
       } else {
           ((Actor) other).writeWorldBoundsToScratch(SCRATCH_BOX_A);
           this.writeWorldBoundsToScratch(SCRATCH_BOX_B);
           boolean alwaysTest = (sides & CONTACT_ALWAYS_TEST) != 0;
           if ((sides & CONTACT_FRONT) == CONTACT_FRONT) {
               boolean approachingFront;
               byte otherEdge;
               byte thisEdge;
               if ((super.drawFlags & DRAW_FLIP_X) == 0) {
                   approachingFront = (other.velX < 0 || this.velX > 0) && other.xFixed >= this.xFixed;
                   otherEdge = SCRATCH_BOX_A + BOX_LEFT;
                   thisEdge = SCRATCH_BOX_B + BOX_RIGHT;
               } else {
                   approachingFront = (other.velX > 0 || this.velX < 0) && other.xFixed <= this.xFixed;
                   otherEdge = SCRATCH_BOX_A + BOX_RIGHT;
                   thisEdge = SCRATCH_BOX_B + BOX_LEFT;
               }
               if (alwaysTest || approachingFront) {
                   if (approachingFront) {
                       scratchInts[otherEdge] += other.velX;
                       scratchInts[thisEdge] += this.velX;
                   }
                   if (rectsOverlapScratch(scratchInts, 0, scratchInts, 4)) {
                       mask = CONTACT_FRONT;
                   }
                   if (approachingFront) {
                       scratchInts[otherEdge] -= other.velX;
                       scratchInts[thisEdge] -= this.velX;
                   }
               }
           }
           if ((sides & CONTACT_BACK) == CONTACT_BACK) {
               boolean approachingBack;
               byte otherEdge2;
               byte thisEdge2;
               if ((super.drawFlags & DRAW_FLIP_X) == 0) {
                   approachingBack = (other.velX > 0 || this.velX < 0) && other.xFixed <= this.xFixed;
                   otherEdge2 = SCRATCH_BOX_A + BOX_RIGHT;
                   thisEdge2 = SCRATCH_BOX_B + BOX_LEFT;
               } else {
                   approachingBack = (other.velX < 0 || this.velX > 0) && other.xFixed >= this.xFixed;
                   otherEdge2 = SCRATCH_BOX_A + BOX_LEFT;
                   thisEdge2 = SCRATCH_BOX_B + BOX_RIGHT;
               }
               if (alwaysTest || approachingBack) {
                   if (approachingBack) {
                       scratchInts[otherEdge2] += other.velX;
                       scratchInts[thisEdge2] += this.velX;
                   }
                   if (rectsOverlapScratch(scratchInts, 0, scratchInts, 4)) {
                       mask |= CONTACT_BACK;
                   }
                   if (approachingBack) {
                       scratchInts[otherEdge2] -= other.velX;
                       scratchInts[thisEdge2] -= this.velX;
                   }
               }
           }
           if ((sides & CONTACT_TOP) == CONTACT_TOP) {
               boolean approachingFromAbove = (other.velY > 0 || this.velY < 0) && this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2 >= other.yFixed + other.bbox[BOX_BOTTOM];
               if (alwaysTest || approachingFromAbove) {
                   if (approachingFromAbove) {
                       scratchInts[SCRATCH_BOX_A + BOX_BOTTOM] += other.velY;
                       scratchInts[SCRATCH_BOX_B + BOX_TOP] += this.velY;
                   }
                   if (rectsOverlapScratch(scratchInts, 0, scratchInts, 4)) {
                       mask |= CONTACT_TOP;
                   }
                   if (approachingFromAbove) {
                       scratchInts[SCRATCH_BOX_A + BOX_BOTTOM] -= other.velY;
                       scratchInts[SCRATCH_BOX_B + BOX_TOP] -= this.velY;
                   }
               }
           }
           if ((sides & CONTACT_BOTTOM) == CONTACT_BOTTOM) {
               boolean approachingFromBelow = (other.velY < 0 || this.velY > 0) && this.yFixed + (this.bbox[BOX_BOTTOM] + this.bbox[BOX_TOP]) / 2 <= other.yFixed + other.bbox[BOX_TOP];
               if (alwaysTest || approachingFromBelow) {
                   if (approachingFromBelow) {
                       scratchInts[SCRATCH_BOX_A + BOX_TOP] += other.velY;
                       scratchInts[SCRATCH_BOX_B + BOX_BOTTOM] += this.velY;
                   }
                   if (rectsOverlapScratch(scratchInts, 0, scratchInts, 4)) {
                       mask |= CONTACT_BOTTOM;
                   }
                   if (approachingFromBelow) {
                       scratchInts[SCRATCH_BOX_A + BOX_TOP] -= other.velY;
                       scratchInts[SCRATCH_BOX_B + BOX_BOTTOM] -= this.velY;
                   }
               }
           }
           return mask;
       }
   }

   /**
    * Moves the actor toward (targetX, targetY) (8.8 fixed point). The step is |speed| capped at
    * the approximate distance (approxDistance), split into X and Y parts by whole-pixel ratios.
    * An axis whose part rounds to 0 snaps straight to its target coordinate (which can move it
    * by more than speed); neither axis is moved past its target. Returns true without moving if
    * the approximate distance is under one pixel; with a speed of 0, returns whether it is exactly
    * there; otherwise returns true when both coordinates reach the target's pixel.
    */
   public final boolean moveTowardPosition(int targetX, int targetY, int speed) {
      int distance = approxDistance(targetX - this.xFixed, targetY - this.yFixed);
      int step;
      if ((step = Math.abs(speed)) > distance) {
         step = distance;
      }

      if (distance >> 8 == 0) {
         return true;
      } else if (step == 0) {
         if (this.xFixed == targetX && this.yFixed == targetY) {
             return true;
         } else {
             return false;
         }
      } else {
         int stepX = step * (targetX - this.xFixed >> 8) / (distance >> 8);
         int stepY = step * (targetY - this.yFixed >> 8) / (distance >> 8);
         if (stepX == 0) {
            this.xFixed = targetX;
         }

         if (stepY == 0) {
            this.yFixed = targetY;
         }

         int newX = stepX + this.xFixed;
         int newY = stepY + this.yFixed;
         if (this.xFixed <= targetX != newX <= targetX) {
            newX = targetX;
         }

         if (this.yFixed <= targetY != newY <= targetY) {
            newY = targetY;
         }

         this.xFixed = newX;
         this.yFixed = newY;
         if (newX >> 8 == targetX >> 8 && newY >> 8 == targetY >> 8) {
             return true;
         } else {
             return false;
         }
      }
   }

   /**
    * Returns true if the boxes overlap. With useOtherVelocity, other's box is first stretched
    * downward by its velY; otherwise its bottom is moved to one pixel above this actor's
    * bottom.
    */
   public final boolean overlapsActorWithVerticalAdjustment(Actor other, boolean useOtherVelocity) {
       ((Actor) other).writeWorldBoundsToScratch(SCRATCH_BOX_A);
       this.writeWorldBoundsToScratch(SCRATCH_BOX_B);
       if (useOtherVelocity) {
           scratchInts[SCRATCH_BOX_A + BOX_BOTTOM] += other.velY;
       } else {
           scratchInts[SCRATCH_BOX_A + BOX_BOTTOM] = this.yFixed + this.bbox[BOX_BOTTOM] - 256;
       }
       return rectsOverlapScratch(scratchInts, SCRATCH_BOX_A, scratchInts, SCRATCH_BOX_B);
   }

   /**
    * Returns true if the world bounding boxes of this actor and other overlap. The flag is not
    * used.
    */
   private boolean overlapsActorBounds(Actor other, boolean unused) {
      ((Actor)other).writeWorldBoundsToScratch(SCRATCH_BOX_A);
      this.writeWorldBoundsToScratch(SCRATCH_BOX_B);
      return rectsOverlapScratch(scratchInts, SCRATCH_BOX_A, scratchInts, SCRATCH_BOX_B);
   }

   /**
    * Writes this actor's world bounding box to scratchInts[offset .. offset+3] (type 47 keeps
    * world bounds in bbox already).
    */
   private void writeWorldBoundsToScratch(int offset) {
      if (this.type == 47) {
         scratchInts[offset] = this.bbox[BOX_LEFT];
         scratchInts[offset + BOX_TOP] = this.bbox[BOX_TOP];
         scratchInts[offset + BOX_RIGHT] = this.bbox[BOX_RIGHT];
         scratchInts[offset + BOX_BOTTOM] = this.bbox[BOX_BOTTOM];
         return;
      } else {
         scratchInts[offset] = this.xFixed + this.bbox[BOX_LEFT];
         scratchInts[offset + BOX_TOP] = this.yFixed + this.bbox[BOX_TOP];
         scratchInts[offset + BOX_RIGHT] = this.xFixed + this.bbox[BOX_RIGHT];
         scratchInts[offset + BOX_BOTTOM] = this.yFixed + this.bbox[BOX_BOTTOM];
      }
   }

   /**
    * Reads the collision tiles along the edges the actor is moving into and stores them in
    * tileCollisionResults: row TILE_ROW_WALL (the leading side when velX != 0),
    * TILE_ROW_VERTICAL (below when falling, above when rising) and TILE_ROW_GROUND (below the
    * feet, always with TILE_TEST_GROUND). Element 0 of a row is a summary: the number of tiles
    * read, plus TILE_HIT_SOLID (code 1) and, for the downward and ground rows only,
    * TILE_HIT_LETHAL (code 2), or 0 if every tile was empty; elements 1.. hold the tile codes
    * (0 empty, 1 solid, 2 not solid but deadly to the player, see TILE_HIT_LETHAL).
    */
   public final void sampleTileCollisions() {
      byte downRow = -1;
      byte groundRow = -1;
      if (this.tileCollisionResults == null) {
         return;
      }

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 8; col++) {
            this.tileCollisionResults[row][col] = 0;
         }
      }

      if (this.bbox[BOX_RIGHT] <= this.bbox[BOX_LEFT] || this.bbox[BOX_BOTTOM] <= this.bbox[BOX_TOP]) {
         return;
      }

      if ((this.tileCollisionFlags & TILE_TEST_VERTICAL) != 0 && this.velY > 0) {
         downRow = TILE_ROW_VERTICAL;
      }

      if ((this.tileCollisionFlags & TILE_TEST_GROUND) != 0) {
         groundRow = TILE_ROW_GROUND;
      }

      if (downRow >= 0 || groundRow >= 0) {
         int count = 0;
         boolean allEmpty = true;
         int hitBits = 0;
         short probeDepth = 256;
         if (this.type == TYPE_PLAYER && this.state == 0 && this.velY == 0) {
            probeDepth = 1024;
         }
         if (stages125Tiles) { // PORT (stages125): the 240x320 build's samples (see TILE_PX)
            probeDepth = TILE_PX;
         }

         int tileY = (this.yFixed + this.bbox[BOX_BOTTOM] + probeDepth >> 8) / 16;
         int firstTileX = (this.xFixed + this.bbox[BOX_LEFT] + TILE_ROW_START >> 8) / 16;
         int endTileX = (this.xFixed + this.bbox[BOX_RIGHT] + TILE_ROW_END >> 8) / 16;
         if (firstTileX == endTileX && this.bbox[BOX_LEFT] != this.bbox[BOX_RIGHT]) {
            endTileX++;
         }

         for (int tileX = firstTileX; tileX < endTileX; tileX++) {
            int code = Game.getCollisionTileCode(tileX, tileY);
            if (count + 1 >= 8) {
               // ORIGINAL BEHAVIOR: deliberately throws (more tiles than the results row holds).
               count = 1 / 0;
            }

            count++;
            if (downRow >= 0) {
               this.tileCollisionResults[downRow][count] = (byte)code;
            }

            if (groundRow >= 0) {
               this.tileCollisionResults[groundRow][count] = (byte)code;
            }

            if (code != 0) {
               allEmpty = false;
               if (code == 1) {
                  hitBits |= TILE_HIT_SOLID;
               } else if (code == 2) {
                  hitBits |= TILE_HIT_LETHAL;
               }
            }
         }

         int summary = count | hitBits;
         if (allEmpty) {
            summary = 0;
         }

         if (downRow >= 0) {
            this.tileCollisionResults[downRow][TILE_SUMMARY] = (byte)summary;
         }

         if (groundRow >= 0) {
            this.tileCollisionResults[groundRow][TILE_SUMMARY] = (byte)summary;
         }
      }

      if ((this.tileCollisionFlags & TILE_TEST_VERTICAL) != 0 && this.velY < 0) {
         int upCount = 0;
         boolean upAllEmpty = true;
         int upHitBits = 0;
         int upTileY = (this.yFixed + this.bbox[BOX_TOP] - TILE_PX >> 8) / 16;
         int upFirstTileX = (this.xFixed + this.bbox[BOX_LEFT] + TILE_ROW_START >> 8) / 16;
         int upEndTileX = (this.xFixed + this.bbox[BOX_RIGHT] + TILE_ROW_END >> 8) / 16;
         if (upFirstTileX == upEndTileX && this.bbox[BOX_LEFT] != this.bbox[BOX_RIGHT]) {
            upEndTileX++;
         }

         for (int upTileX = upFirstTileX; upTileX < upEndTileX; upTileX++) {
            int upCode = Game.getCollisionTileCode(upTileX, upTileY);
            this.tileCollisionResults[TILE_ROW_VERTICAL][++upCount] = (byte)upCode;
            if (upCode != 0) {
               upAllEmpty = false;
               if (upCode == 1) {
                  upHitBits |= TILE_HIT_SOLID;
               }
            }
         }

         int upSummary = upCount | upHitBits;
         if (upAllEmpty) {
            upSummary = 0;
         }

         this.tileCollisionResults[TILE_ROW_VERTICAL][TILE_SUMMARY] = (byte)upSummary;
      }

      if ((this.tileCollisionFlags & TILE_TEST_WALLS) != 0 && this.velX != 0) {
         int wallCount = 0;
         boolean wallAllEmpty = true;
         int wallHitBits = 0;
         int wallTileX;
         if (this.velX > 0) {
            wallTileX = (this.xFixed + this.bbox[BOX_RIGHT] + TILE_PX >> 8) / 16;
         } else {
            int wallEdgeX;
            wallTileX = (wallEdgeX = this.xFixed + this.bbox[BOX_LEFT] - TILE_PX >> 8) / 16;
            if (wallEdgeX < 0 && wallTileX == 0) {
               wallTileX = -1;
            }
         }

         int firstTileY = (this.yFixed + this.bbox[BOX_TOP] >> 8) / 16;
         int endTileY = (this.yFixed + this.bbox[BOX_BOTTOM] + TILE_ROW_END >> 8) / 16;
         if (firstTileY == endTileY && this.bbox[BOX_TOP] != this.bbox[BOX_BOTTOM]) {
            endTileY++;
         }

         for (int wallTileY = firstTileY; wallTileY < endTileY; wallTileY++) {
            int wallCode = Game.getCollisionTileCode(wallTileX, wallTileY);
            if (wallCount + 1 >= 8) {
               // ORIGINAL BEHAVIOR: deliberately throws (more tiles than the results row holds).
               wallCount = 1 / 0;
            }

            this.tileCollisionResults[TILE_ROW_WALL][++wallCount] = (byte)wallCode;
            if (wallCode != 0) {
               wallAllEmpty = false;
               if (wallCode == 1) {
                  wallHitBits |= TILE_HIT_SOLID;
               }
            }
         }

         int wallSummary = wallCount | wallHitBits;
         if (wallAllEmpty) {
            wallSummary = 0;
         }

         this.tileCollisionResults[TILE_ROW_WALL][TILE_SUMMARY] = (byte)wallSummary;
      }
   }

   /**
    * Moves the actor by (velX, velY) in steps of at most 15 pixels, sampling and resolving tile
    * collisions after each step. Path followers move along their path instead; the player may
    * also latch onto a path. Platforms with FLAG_CARRIES_PLAYER drag an attached player along.
    * Guarded against re-entry by isUpdatingMotion.
    */
   public final void moveWithCollisionChecks() {
      // PORT (stages125, docs/STAGES125.md): on a 240x320 stage the player's speeds are that build's, in its
      // pixels: it moves 4/5 of them in game pixels (a speed changed by the move is scaled back)
      if (this.type == TYPE_PLAYER && !this.isUpdatingMotion && unleashed.stages125.Stages125.scalesPlayer()) {
         int speedX = this.velX, speedY = this.velY;
         int moveX = unleashed.stages125.Stages125.toGame(speedX), moveY = unleashed.stages125.Stages125.toGame(speedY);
         boolean onPath = player.isFollowingPath();
         // PORT (stages125): off paths, the exact position in its pixels
         boolean exact = !onPath;
         int jx = exact ? this.s125JarX() : 0, jy = exact ? this.s125JarY() : 0;
         int startX = this.xFixed, startY = this.yFixed;
         if (exact) {
            // the move ends where that build's does (its position plus its speed, in game pixels), so the tiles
            // are tested there (4/5 of the speed alone could stop 1/256 short of a floor)
            moveX = unleashed.stages125.Stages125.toGame(jx + speedX) - startX;
            moveY = unleashed.stages125.Stages125.toGame(jy + speedY) - startY;
         }
         this.velX = moveX;
         this.velY = moveY;
         stages125MoveSpeedX = speedX;
         stages125MoveSpeedY = speedY;
         stages125ScaledMove = true;
         try {
            this.moveWithCollisionChecksAsOriginal();
            if (exact && !player.isFollowingPath()) {
               // a move the tiles didn't change is the 240x320 build's move: its position plus its speed
               if (this.xFixed == startX + moveX) {
                  this.s125JarX = jx + speedX;
                  this.xFixed = this.s125SeenX = unleashed.stages125.Stages125.toGame(this.s125JarX);
               }
               if (this.yFixed == startY + moveY) {
                  this.s125JarY = jy + speedY;
                  this.yFixed = this.s125SeenY = unleashed.stages125.Stages125.toGame(this.s125JarY);
               }
            }
         } finally {
            stages125ScaledMove = false;
            stages125LatchedInJarUnits = false;
            if (stages125MovedInJarSpace) {
               stages125MovedInJarSpace = false; // the path move left its speeds in the 240x320 units already
            } else {
               this.velX = this.velX == moveX ? speedX : unleashed.stages125.Stages125.fromGame(this.velX);
               this.velY = this.velY == moveY ? speedY : unleashed.stages125.Stages125.fromGame(this.velY);
            }
         }
         return;
      }
      this.moveWithCollisionChecksAsOriginal();
   }

   /**
    * PORT (stages125, docs/STAGES125.md): on a 240x320 stage the tile tests are that build's, in game
    * 8.8 (its pixel is 4/5 of one, 205): one of its pixels around the box (TILE_PX), rows of ground
    * samples that start half a tile (its 10 px) right of the box (TILE_ROW_START) and end one of its
    * tiles less a pixel right of it (TILE_ROW_END), movement in steps of its 19 px (TILE_MOVE_STEP),
    * walls and floors snapped against with no pull-back, and no extra ground reach for a standing
    * player. Set by setStages125Tiles; the game's values otherwise.
    */
   static boolean stages125Tiles;
   static short TILE_PX = 256;
   static int TILE_ROW_START = 0;
   static int TILE_ROW_END = 4096 - 256;
   static short TILE_MOVE_STEP = 3840;

   static void setStages125Tiles(boolean on) {
      stages125Tiles = on;
      TILE_PX = (short) (on ? 205 : 256);
      TILE_ROW_START = on ? 2048 : 0;
      TILE_ROW_END = on ? 3891 : 4096 - 256;
      TILE_MOVE_STEP = (short) (on ? 3891 : 3840);
   }

   /** The original moveWithCollisionChecks (PORT (stages125): split off for the scaled player move above). */
   private void moveWithCollisionChecksAsOriginal() {
      if (this.isUpdatingMotion) {
         return;
      }

      this.isUpdatingMotion = true;
      if (this.type == TYPE_PLAYER) {
         if (player.isFollowingPath()) {
            player.advanceAlongPath();
            this.isUpdatingMotion = false;
            return;
         }

         if (player.state == 5 || player.state == 16 && (player.stateArg & 2048) != 0) {
            this.isUpdatingMotion = false;
            return;
         }
      } else if (this.pathIndex >= 0 && (super.drawFlags & DRAW_FOLLOWS_PATH) != 0) {
         this.advanceAlongPath(this.pathSpeedFixed, 0);
         this.isUpdatingMotion = false;
         return;
      }

      if (this.velX == 0 && this.velY == 0 && (this.tileCollisionFlags & TILE_TEST_GROUND) == 0) {
         this.isUpdatingMotion = false;
         return;
      }

      int remainingX = 0;
      int remainingY = 0;
      remainingX = this.velX;
      remainingY = this.velY;
      int maxComponent;
      if ((maxComponent = Math.abs(remainingX)) < Math.abs(remainingY)) {
         maxComponent = Math.abs(remainingY);
      }

      short stepSizeX = TILE_MOVE_STEP;
      short stepSizeY = TILE_MOVE_STEP;
      int stepCount = maxComponent / TILE_MOVE_STEP;
      int lastX = this.xFixed;
      int lastY = this.yFixed;
      int startX = lastX;
      if (this.type == TYPE_PLAYER) {
         if (player.tryAttachToPath()) {
            stepCount = -1;
            Player.excludedPathSegmentKey = -1;
         } else {
            Player.excludedPathSegmentKey |= 65535;
         }

         if (stepCount < 0) {
            this.isUpdatingMotion = false;
            return;
         }
      }

      int stepX;
      int stepY;
      for (int i = 0; i < stepCount + 1; i++) {
         stepX = stepSizeX;
         if (remainingX < 0) {
            stepX = -stepSizeX;
         }

         if (Math.abs(remainingX) < Math.abs(stepX)) {
            stepX = remainingX;
         }

         remainingX -= stepX;
         this.xFixed += stepX;
         stepY = stepSizeY;
         if (remainingY < 0) {
            stepY = -stepSizeY;
         }

         if (Math.abs(remainingY) < Math.abs(stepY)) {
            stepY = remainingY;
         }

         remainingY -= stepY;
         this.yFixed += stepY;
         this.sampleTileCollisions();
         if (this.type == TYPE_PLAYER) {
            if (!player.resolveMovementStep()) {
               break;
            }
         } else {
            if ((super.drawFlags & DRAW_FOLLOWS_PATH) != 0 && this.tryAttachToPath()) {
               break;
            }

            this.resolveTileCollisions();
            if ((this.flags & FLAG_CARRIES_PLAYER) != 0 && player.attachedActor == this) {
               player.xFixed += (this.xFixed - lastX);
               player.yFixed += (this.yFixed - lastY);
            }
         }

         if (this.velX == 0) {
            remainingX = 0;
            stepSizeX = 0;
         }

         if (this.velY == 0) {
            remainingY = 0;
            stepSizeY = 0;
         }

         if (remainingX == 0 && remainingY == 0) {
            break;
         }

         lastX = this.xFixed;
         lastY = this.yFixed;
      }

      if (this.xFixed != startX && this.type == TYPE_PLAYER) {
         collisionProbeActor.copyCollisionStateFrom(this);
         collisionProbeActor.tileCollisionFlags = TILE_TEST_WALLS | TILE_SNAP_TO_WALL;
         collisionProbeActor.velX = collisionProbeActor.xFixed - startX;
         int nudge = 256;
         if (256 > Math.abs(collisionProbeActor.velX)) {
            nudge = Math.abs(collisionProbeActor.velX);
         }

         int probeVelX;
         int nudgeX = -((probeVelX = collisionProbeActor.velX) < 0 ? -1 : (probeVelX > 0 ? 1 : 0)) * nudge;
         collisionProbeActor.xFixed += nudgeX;
         int nudgedX = collisionProbeActor.xFixed;
         collisionProbeActor.velY = 0;
         collisionProbeActor.pathIndex = -1;
         collisionProbeActor.sampleTileCollisions();
         collisionProbeActor.resolveTileCollisions();
         if (nudgedX != collisionProbeActor.xFixed) {
            this.xFixed = collisionProbeActor.xFixed;
         }
      }

      this.isUpdatingMotion = false;
   }

   /**
    * Moves the actor distance (8.8 fixed point) along its current path, in small steps. When it
    * passes the end of a segment it moves to the next one, recalculating speed for the slope,
    * and recurses with the leftover distance. endMode bit 1 lets it wrap from one end of the path
    * to the other. When it runs off the path, it drops off unless endMode has bit 2 or 4: then it
    * snaps to the nearest endpoint (bit 4 keeps the direction) and endMode is returned. Returns 0
    * otherwise.
    */
   public final int advanceAlongPath(int distance, int endMode) {
      int startPathX = this.pathXFixed;
      int startPathY = this.pathYFixed;
      int startX = this.xFixed;
      int startY = this.yFixed;
      int result = 0;
      if (distance <= 0 || this.pathIndex < 0) {
         return 0;
      } else {
         writePositionAlongSegment(this.pathXFixed, this.pathYFixed, distance, this.pathIndex, this.pathSegmentIndex, this.pathForward);
         int remainingX = scratchInts[SCRATCH_X] - this.pathXFixed;
         int remainingY = scratchInts[SCRATCH_Y] - this.pathYFixed;
         this.velX = remainingX;
         this.velY = remainingY;
         int expectedVelX = this.velX;
         int expectedVelY = this.velY;
         byte stepDivisor = 2;
         int maxPixels;
         // ORIGINAL BEHAVIOR: the > 32 and > 64 branches can never run (> 16 is tested first).
         if (stages125InJarSpace) {
            // PORT (stages125): the 240x320 build's steps (read in its path move): more than 20 of its pixels
            // in 10 steps (its 40 and 80 branches can never run either)
            if (Math.max(Math.abs(remainingX), Math.abs(remainingY)) >> 8 > 20) {
               stepDivisor = 10;
            }
         } else if ((maxPixels = Math.max(Math.abs(remainingX), Math.abs(remainingY)) >> 8) > 16) {
            stepDivisor = (byte) (stages125Tiles ? 10 : 8); // PORT (stages125): that build's 10 steps over its 20 px (16 game px)
         } else if (maxPixels > 32) {
            stepDivisor = 16;
         } else if (maxPixels > 64) {
            stepDivisor = 32;
         }

         int stepSizeX = Math.abs(remainingX / stepDivisor);
         int stepSizeY = Math.abs(remainingY / stepDivisor);
         if (stepSizeX == 0) {
            remainingX = 0;
         }

         if (stepSizeY == 0) {
            remainingY = 0;
         }

         if (stepSizeX == 0 && stepSizeY == 0) {
            return 0;
         } else {
            int stepX;
            int stepY;
            while (remainingX != 0 || remainingY != 0) {
               stepX = stepSizeX;
               if (remainingX < 0) {
                  stepX = -stepSizeX;
               }

               if (Math.abs(remainingX) < Math.abs(stepX)) {
                  stepX = remainingX;
               }

               remainingX -= stepX;
               this.xFixed += stepX;
               this.pathXFixed += stepX;
               stepY = stepSizeY;
               if (remainingY < 0) {
                  stepY = -stepSizeY;
               }

               if (Math.abs(remainingY) < Math.abs(stepY)) {
                  stepY = remainingY;
               }

               remainingY -= stepY;
               this.yFixed += stepY;
               this.pathYFixed += stepY;
               if (tryAdvancePathSegment(this.pathXFixed, this.pathYFixed, this.pathIndex, this.pathSegmentIndex, this.pathForward, (endMode & 1) != 0)) {
                  if ((this.type != TYPE_PLAYER || !player.hasCurrentSegmentFlag256() && !player.hasNextSegmentFlag256())
                     // PORT (stages125): the 240x320 build keeps the speed over a segment end when fast (4505 and
                     // more, its units) or just after a spin dash
                     && (!unleashed.stages125.Stages125.scalesPlayer() || this.pathSpeedFixed < 4505 && Player.stages125SpinDashTimer <= 0)) {
                     this.pathSpeedFixed = adjustSpeedForSegmentTransition(this.pathIndex, this.pathSegmentIndex, this.pathSpeedFixed, this.pathForward);
                  }

                  if (this.pathSpeedFixed < 0) {
                     this.pathSpeedFixed = -this.pathSpeedFixed;
                  }

                  this.pathSegmentIndex = (short)scratchInts[SCRATCH_SEGMENT];
                  if (this.type == TYPE_PLAYER) {
                     if ((this.state & -2147483648) == 0) {
                        if ((getPathFlags(this.pathIndex) & 15) == 1 && (getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 4096) == 0) {
                           player.setPlayerState(2, this.stateArg);
                        } else {
                           player.setPlayerState(1, this.stateArg);
                        }
                     }

                     player.updatePathSlopeAcceleration();
                     this.setAnim(player.selectPathAnimation(this.getAnim()), ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y | ANIM_KEEP_PATH_SPEED);
                     super.drawFlags = scratchInts[SCRATCH_DRAW_FLAGS];
                  }

                  this.pathXFixed = scratchInts[SCRATCH_PATH_X];
                  this.pathYFixed = scratchInts[SCRATCH_PATH_Y];
                  this.xFixed = this.pathXFixed;
                  this.yFixed = this.pathYFixed;
                  // PORT (stages125): a player moved in game pixels there (4/5): so is the slope's part (in its own units in jar space)
                  int leftover = distance - approxDistance(startPathX - this.pathXFixed, startPathY - this.pathYFixed)
                     + (this.type == TYPE_PLAYER && unleashed.stages125.Stages125.scalesPlayer() && !stages125InJarSpace
                        ? unleashed.stages125.Stages125.toGame(this.pathSlopeAccelerationFixed) : this.pathSlopeAccelerationFixed);
                  if ((this.flags & FLAG_CARRIES_PLAYER) != 0 && player.attachedActor == this) {
                     player.xFixed += (this.xFixed - startX);
                     player.yFixed += (this.yFixed - startY);
                  }

                  int nestedResult = this.advanceAlongPath(leftover, endMode);
                  this.clearPathOnModeOne(2);
                  return nestedResult;
               }

               if ((this.tileCollisionFlags & (TILE_TEST_WALLS | TILE_TEST_VERTICAL)) != 0) {
                  if (stages125InJarSpace && this == player) {
                     // PORT (stages125): the tiles are tested in game pixels (see s125TilesFromJarSpace)
                     this.s125TilesFromJarSpace(0);
                     this.s125TilesFromJarSpace(1);
                  } else {
                  this.bbox[BOX_BOTTOM] -= 512;
                  this.sampleTileCollisions();
                  this.bbox[BOX_BOTTOM] += 512;
                  if (this.type == TYPE_PLAYER) {
                     player.resolveGroundContact();
                  }
                  }
               }

               if (expectedVelX != this.velX || expectedVelY != this.velY) {
                  this.xFixed -= stepX;
                  this.pathXFixed -= stepX;
                  this.yFixed -= stepY;
                  this.pathYFixed -= stepY;
                  this.pathSpeedFixed = 0;
                  break;
               }

               if (this.type == TYPE_PLAYER && (this.state & -2147483648) == 0) {
                  if (!player.resolveMovementStep()) {
                     break;
                  }
               } else if (!isWithinSegmentBounds(this.pathXFixed, this.pathYFixed, this.pathIndex, this.pathSegmentIndex)) {
                  if ((endMode & 6) != 0) {
                     boolean wasForward = this.pathForward;
                     this.attachToNearestPathEndpoint(this.pathIndex);
                     this.xFixed = this.pathXFixed;
                     this.yFixed = this.pathYFixed;
                     if ((endMode & 4) != 0) {
                        this.pathForward = wasForward;
                     }

                     result = endMode;
                  } else {
                     this.clearPathOnModeOne(1);
                  }
                  break;
               }
            }

            if ((this.flags & FLAG_CARRIES_PLAYER) != 0 && player.attachedActor == this) {
               player.xFixed += (this.xFixed - startX);
               player.yFixed += (this.yFixed - startY);
            }

            return result;
         }
      }
   }

   /**
    * Off a path, sets velX to speed in the facing direction (forward=true) or against it. On a
    * path, stores speed in pathSpeedFixed as given: forward and the facing are ignored and the
    * path direction (pathForward) is left unchanged.
    */
   public final void setFacingRelativeSpeed(int speed, boolean forward) {
      if (this.pathIndex < 0) {
         this.velX = speed;
         if (forward && (super.drawFlags & DRAW_FLIP_X) != 0 || !forward && (super.drawFlags & DRAW_FLIP_X) == 0) {
            this.velX = -speed;
            return;
         }
      } else {
         this.pathSpeedFixed = speed;
      }
   }

   /** Returns velX, or the path speed signed by the path direction when on a path. */
   public final int getSignedSpeed() {
      if (this.pathIndex < 0) {
         return this.velX;
      } else {
         if (this.pathForward) {
             return this.pathSpeedFixed;
         } else {
             return -this.pathSpeedFixed;
         }
      }
   }

   /** Leaves the path when mode is 1 (other modes do nothing). */
   private void clearPathOnModeOne(int mode) {
      if (mode == 1) {
         this.pathIndex = -1;
      }
   }

   /**
    * Converts the velocity (vx, vy) into a speed along the segment, written to scratchInts[0]
    * (8.8 fixed point), and returns true if the velocity points along the segment's start-to-
    * end direction. With zero velocity it returns whether the segment runs the same way as
    * segment 0, inverted when forward is false.
    */
   public final boolean projectVelocityOntoPath(int path, int segment, int vx, int vy, boolean forward) {
      if (this == player && stages125HasJarPath(path) && !stages125InJarSpace) {
         // PORT (stages125): on the 240x320 path table (its speeds are the player's on such a stage)
         int[][] gamePaths = pathData;
         pathData = stages125JarPaths;
         try {
            return this.projectVelocityOntoPathAsOriginal(path, segment, vx, vy, forward);
         } finally {
            pathData = gamePaths;
         }
      }
      return this.projectVelocityOntoPathAsOriginal(path, segment, vx, vy, forward);
   }

   private boolean projectVelocityOntoPathAsOriginal(int path, int segment, int vx, int vy, boolean forward) {
      if (vx == 0 && vy == 0) {
         loadSegmentEndpoints(path, 0);
         boolean firstSegmentGoesRight = segmentStartXFixed < segmentEndXFixed;
         loadSegmentEndpoints(path, segment);
         boolean sameWay = firstSegmentGoesRight == segmentStartXFixed < segmentEndXFixed;
         if (!forward) {
            sameWay = !sameWay;
         }

         return sameWay;
      } else {
         loadSegmentEndpoints(path, segment);
         int startX = segmentStartXFixed;
         int startY = segmentStartYFixed;
         writePositionAlongSegment(startX, startY, 2048, path, segment, true);
         int unitX = scratchInts[SCRATCH_X] - startX;
         int unitY = scratchInts[SCRATCH_Y] - startY;
         scratchInts[SCRATCH_PATH_SPEED] = 0;
         if (unitX == 0 && unitY == 0) {
            return true;
         } else {
            if (unitX != 0) {
               scratchInts[SCRATCH_PATH_SPEED] = vx * 2048 / unitX;
            } else {
               scratchInts[SCRATCH_PATH_SPEED] = vy * 2048 / unitY;
            }

            scratchInts[SCRATCH_PATH_SPEED] = Math.abs(scratchInts[SCRATCH_PATH_SPEED]);
            if (vx > 0) {
               if (unitX > 0) {
                   return true;
               } else {
                   return false;
               }
            } else if (vx < 0) {
               if (unitX < 0) {
                   return true;
               } else {
                   return false;
               }
            } else if (vy > 0) {
               if (unitY > 0) {
                   return true;
               } else {
                   return false;
               }
            } else {
               if (vy < 0) {
                   if (unitY < 0) {
                       return true;
                   } else {
                       return false;
                   }
               } else {
                   return true;
               }
            }
         }
      }
   }

   /**
    * Writes a velocity of size speed perpendicular to the segment into scratchInts[0..1],
    * pointing away from the segment's solid side (chosen by segment flag 0x8000 and the slope).
    * Its only callers are in Player: the jump off a path (PATH_JUMP_SPEED) and the fall off a
    * path too steep for the current speed (PATH_FALL_OFF_SPEED).
    */
   public static void writeSegmentNormalVelocity(int speed, int path, int segment) {
      loadSegmentEndpoints(path, segment);
      int absDx = Math.abs(segmentStartXFixed - segmentEndXFixed);
      int absDy = Math.abs(segmentStartYFixed - segmentEndYFixed);
      int length = approxDistance(absDx, absDy);
      int normalX = speed * absDy / length;
      int normalY = speed * absDx / length;
      if (absDx == 0 || absDy == 0) {
         if (absDx == 0) {
            normalX = speed;
         } else {
            normalY = speed;
         }

         if ((getSegmentFlags(path, segment) & 32768) == 0) {
            normalX = -normalX;
            normalY = -normalY;
         }
      } else {
         switch(getSegmentOrientationCode(path, segment)) {
         case 4:
            break;
         case 2:
            normalX = -normalX;
            normalY = -normalY;
            break;
         case 3:
            normalX = -normalX;
            break;
         case 1:
            normalY = -normalY;
         }
      }

      scratchInts[SCRATCH_VEL_X] = normalX;
      scratchInts[SCRATCH_VEL_Y] = normalY;
   }

   /**
    * Moves the point (x, y) distance along the segment's direction (toward its end if forward,
    * else toward its start) and writes the new point to scratchInts[0..1].
    */
   private static void writePositionAlongSegment(int x, int y, int distance, int path, int segment, boolean forward) {
      loadSegmentEndpoints(path, segment);
      int newX;
      int newY;
      if (segmentStartXFixed == segmentEndXFixed) {
         newX = segmentStartXFixed;
         int dy = distance;
         if (segmentStartYFixed > segmentEndYFixed) {
            if (forward) {
               dy = -dy;
            }
         } else if (!forward) {
            dy = -dy;
         }

         newY = y + dy;
      } else if (segmentStartYFixed == segmentEndYFixed) {
         int dx = distance;
         if (segmentStartXFixed < segmentEndXFixed) {
            if (!forward) {
               dx = -dx;
            }
         } else if (forward) {
            dx = -dx;
         }

         newX = x + dx;
         newY = segmentStartYFixed;
      } else {
         int length = getSegmentLengthFixed(path, segment);
         int diagDx = Math.abs(distance * (segmentStartXFixed - segmentEndXFixed) / length);
         int diagDy = Math.abs(distance * (segmentStartYFixed - segmentEndYFixed) / length);
         switch (getSegmentOrientationCode(path, segment)) {
            case 2:
            case 4:
               if (segmentStartXFixed < segmentEndXFixed) {
                  if (forward) {
                     diagDy = -diagDy;
                  } else {
                     diagDx = -diagDx;
                  }
               } else if (!forward) {
                  diagDy = -diagDy;
               } else {
                  diagDx = -diagDx;
               }
               break;
            case 1:
            case 3:
               if (segmentStartXFixed < segmentEndXFixed) {
                  if (!forward) {
                     diagDx = -diagDx;
                     diagDy = -diagDy;
                  }
               } else if (forward) {
                  diagDx = -diagDx;
                  diagDy = -diagDy;
               }
         }

         newX = x + diagDx;
         newY = y + diagDy;
      }

      scratchInts[SCRATCH_X] = newX;
      scratchInts[SCRATCH_Y] = newY;
   }

   /**
    * Classifies a sloped segment: 1 if it goes down to the right (screen y grows), 2 if it goes
    * up to the right; 3 and 4 are the same with segment flag 0x8000 set: an upside-down segment
    * (loop tops; the Android port's stage converter, reading the retail levels, found the flag
    * there, port docs/ADVANCE.md "Segment flags"; Player falls off such a segment when its path
    * speed drops too low, as on a loop top).
    */
   public static int getSegmentOrientationCode(int path, int segment) {
      loadSegmentEndpoints(path, segment);
      int leftX = segmentStartXFixed;
      int leftY = segmentStartYFixed;
      int rightX = segmentEndXFixed;
      int rightY = segmentEndYFixed;
      if (leftX > rightX) {
         int swapX = leftX;
         leftX = rightX;
         rightX = swapX;
         int swapY = leftY;
         leftY = rightY;
         rightY = swapY;
      }

      if ((leftX - rightX >> 8) * (leftY - rightY >> 8) < 0) {
         if ((getSegmentFlags(path, segment) & 32768) != 0) {
             return 4;
         } else {
             return 2;
         }
      } else {
         if ((getSegmentFlags(path, segment) & 32768) != 0) {
             return 3;
         } else {
             return 1;
         }
      }
   }

   /** Returns the flags word of a path (pathData[path][0]), or 0 for no path (-1). */
   public static int getPathFlags(int path) {
      if (path < 0) {
          return 0;
      } else {
          return pathData[path][PATH_FLAGS];
      }
   }

   /** Returns the number of segments in a path. The empty if (path < 0) is in the original. */
   public static int getPathSegmentCount(int path) {
      if (path < 0) {
      }

      return pathData[path][PATH_SEGMENT_COUNT];
   }

   /**
    * Returns the flags of one segment, or 0 if the path has no per-segment flags (path flag
    * 0x8000 clear).
    */
   public static int getSegmentFlags(int path, int segment) {
      if ((getPathFlags(path) & 32768) == 0) {
         return 0;
      } else {
         return pathData[path][segmentFlagsIndex(path, segment)];
      }
   }

   /** Index of segment {@code segment}'s flags in path {@code path}'s data. Inlined by the original's optimizer. */
   private static int segmentFlagsIndex(int path, int segment) {
      return segment + PATH_VERTICES + 3 * pathData[path][PATH_SEGMENT_COUNT] + 2;
   }

   /** Returns the stored length of a segment (8.8 fixed point). */
   private static int getSegmentLengthFixed(int path, int segment) {
      return pathData[path][segmentLengthIndex(path, segment)];
   }

   /** Index of segment {@code segment}'s fixed-point length in path {@code path}'s data. Inlined by the original's optimizer. */
   private static int segmentLengthIndex(int path, int segment) {
      return segment + PATH_VERTICES + 2 * pathData[path][PATH_SEGMENT_COUNT] + 2;
   }

   /**
    * If (x, y) has left the segment's bounds, moves on to the next segment in the travel
    * direction (wrapping around the path ends if wrap is set) and returns true with the new
    * segment index in scratchInts[0] and its entry point in scratchInts[1..2]. Returns false if
    * still inside the segment, or if it ran off the end without wrap.
    */
   public static boolean tryAdvancePathSegment(int x, int y, int path, int segment, boolean forward, boolean wrap) {
      if (isWithinSegmentBounds(x, y, path, segment)) {
         return false;
      } else {
         if (forward) {
            segment++;
         } else {
            segment--;
         }

         if (segment < 0 || segment >= getPathSegmentCount(path)) {
            if (!wrap) {
               return false;
            }

            if (segment < 0) {
               segment = getPathSegmentCount(path) - 1;
            } else {
               segment = 0;
            }
         }

         loadSegmentEndpoints(path, segment);
         scratchInts[SCRATCH_SEGMENT] = segment;
         if (forward) {
            scratchInts[SCRATCH_PATH_X] = segmentStartXFixed;
            scratchInts[SCRATCH_PATH_Y] = segmentStartYFixed;
         } else {
            scratchInts[SCRATCH_PATH_X] = segmentEndXFixed;
            scratchInts[SCRATCH_PATH_Y] = segmentEndYFixed;
         }

         return true;
      }
   }

   /**
    * Loads a segment's two end points into segmentStartXFixed/YFixed and
    * segmentEndXFixed/YFixed. Path data layout: [0] flags, [1] segment count n, [2..5] bounding
    * rectangle, then n+1 points (x, y) from index 6, then n segment lengths, then n segment
    * flags.
    */
   public static void loadSegmentEndpoints(int path, int segment) {
      if (path < 0 || segment < 0) {
         return;
      }
      int pointIndex = segment + (segment + PATH_VERTICES);
      int[] data;
      segmentStartXFixed = (data = pathData[path])[pointIndex];
      segmentStartYFixed = data[pointIndex + 1];
      segmentEndXFixed = data[pointIndex + 2];
      segmentEndYFixed = data[pointIndex + 3];
   }

   /**
    * Returns true if the movement from (x, y) by (vx, vy) crosses the segment, writing the
    * crossing point (8.8 fixed point) to scratchInts[0..1]. Works in whole pixels; a nearly
    * flat segment only needs the move to end on its row. Note: overwrites
    * segmentStart/End*Fixed with pixel values.
    */
   public static boolean findMovementSegmentIntersection(int x, int y, int path, int segment, int vx, int vy) {
      // PORT (stages125): on a stage checked against the 240x320 jar, found in that build's whole pixels
      // (x 5/4), as it does, and the crossing brought back to game pixels
      if (unleashed.stages125.Stages125.scalesPlayer()) {
         int[] jar = stages125HasJarPath(path) ? stages125JarPaths[path] : null;
         loadSegmentEndpoints(path, segment);
         int sx = segmentStartXFixed, sy = segmentStartYFixed, ex = segmentEndXFixed, ey = segmentEndYFixed;
         int pointIndex = segment + (segment + 6);
         // the player's exact position and the 240x320 path where known
         int jx = player != null && x == player.xFixed ? player.s125JarX() : jarPosition125(x);
         int jy = player != null && y == player.yFixed ? player.s125JarY() : jarPosition125(y);
         boolean hit = findMovementSegmentIntersection(jx, jy, jar != null ? jar[pointIndex] : jarPosition125(sx), jar != null ? jar[pointIndex + 1] : jarPosition125(sy),
            jar != null ? jar[pointIndex + 2] : jarPosition125(ex), jar != null ? jar[pointIndex + 3] : jarPosition125(ey), jarMove125(vx, stages125MoveSpeedX), jarMove125(vy, stages125MoveSpeedY));
         if (hit) {
            stages125CrossJarX = scratchInts[SCRATCH_X];
            stages125CrossJarY = scratchInts[SCRATCH_Y];
            scratchInts[SCRATCH_X] = stages125CrossGameX = unleashed.stages125.Stages125.toGame(scratchInts[SCRATCH_X]);
            scratchInts[SCRATCH_Y] = stages125CrossGameY = unleashed.stages125.Stages125.toGame(scratchInts[SCRATCH_Y]);
         }
         return hit;
      }
      loadSegmentEndpoints(path, segment);
      return findMovementSegmentIntersection(x, y, segmentStartXFixed, segmentStartYFixed, segmentEndXFixed, segmentEndYFixed, vx, vy);
   }

   /** PORT (stages125): the last path crossing found in the 240x320 build's pixels and in game pixels. */
   static int stages125CrossJarX, stages125CrossJarY, stages125CrossGameX = Integer.MIN_VALUE, stages125CrossGameY = Integer.MIN_VALUE;

   private static int fromGame125(int v) {
      return unleashed.stages125.Stages125.fromGame(v);
   }

   /** A move in game pixels in the 240x320 units: the player's own speed when it is that speed's whole 4/5 (its scaled move). */
   private static int jarMove125(int v, int speed) {
      return stages125ScaledMove && Math.abs(v - unleashed.stages125.Stages125.toGame(speed)) <= 1 ? speed : fromGame125(v);
   }

   private static int jarPosition125(int v) {
      return unleashed.stages125.Stages125.jarPosition(v);
   }

   /** findMovementSegmentIntersection with the segment's endpoints given (PORT (stages125): split off). */
   private static boolean findMovementSegmentIntersection(int x, int y, int sx, int sy, int ex, int ey, int vx, int vy) {
      segmentStartXFixed = sx;
      segmentStartYFixed = sy;
      segmentEndXFixed = ex;
      segmentEndYFixed = ey;
      if (!betweenWithMargin(x, segmentStartXFixed, segmentEndXFixed, 32768) || !betweenWithMargin(y, segmentStartYFixed, segmentEndYFixed, 32768)) {
         return false;
      }
      int endX = x + vx;
      int endY = y + vy;
      int fromPx = x + 128 >> 8;
      int fromPy = y + 128 >> 8;
      int toPx = endX + 128 >> 8;
      int toPy = endY + 128 >> 8;
      segmentStartXFixed = segmentStartXFixed + 128 >> 8;
      segmentStartYFixed = segmentStartYFixed + 128 >> 8;
      segmentEndXFixed = segmentEndXFixed + 128 >> 8;
      segmentEndYFixed = segmentEndYFixed + 128 >> 8;
      if (Math.abs(segmentStartYFixed - segmentEndYFixed) <= 1 && Math.abs((fromPy + toPy) / 2 - segmentStartYFixed) <= 1) {
         scratchInts[SCRATCH_X] = toPx << 8;
         scratchInts[SCRATCH_Y] = segmentStartYFixed << 8;
         return between(toPx, segmentStartXFixed, segmentEndXFixed);
      }
      if (intersectLines(fromPx, fromPy, toPx, toPy, segmentStartXFixed, segmentStartYFixed, segmentEndXFixed, segmentEndYFixed)) {
         scratchInts[SCRATCH_X] <<= 8;
         scratchInts[SCRATCH_Y] <<= 8;
         if (pointInRect(scratchInts[SCRATCH_X] >> 8, scratchInts[SCRATCH_Y] >> 8, fromPx, fromPy, toPx, toPy)
            && pointInRect(scratchInts[SCRATCH_X] >> 8, scratchInts[SCRATCH_Y] >> 8, segmentStartXFixed, segmentStartYFixed, segmentEndXFixed, segmentEndYFixed)) {
            return true;
         }
         return false;
      }
      return false;
   }

   /**
    * Intersects the line through (x1, y1)-(x2, y2) with the line through (x3, y3)-(x4, y4) and
    * writes the point to scratchInts[0..1]. Inlined by the original's optimizer.
    */
   private static boolean intersectLines(int x1, int y1, int x2, int y2, int x3, int y3, int x4, int y4) {
      long dx1 = x1 - x2;
      long dy1 = y1 - y2;
      long dx2 = x3 - x4;
      long dy2 = y3 - y4;
      long c1 = x2 * y1 - x1 * y2;
      long c2 = x4 * y3 - x3 * y4;
      dx1 <<= 8;
      dy1 <<= 8;
      dx2 <<= 8;
      dy2 <<= 8;
      c1 <<= 8;
      c2 <<= 8;
      if (dx1 == 0L && dx2 == 0L) {
         return false;
      }
      if (dx1 == 0L && dy2 == 0L && between(x1, x3, x4) && between(y3, y1, y2)) {
         scratchInts[SCRATCH_X] = x1;
         scratchInts[SCRATCH_Y] = y3;
         return true;
      }
      if (dy1 == 0L && dx2 == 0L && between(x3, x1, x2) && between(y1, y3, y4)) {
         scratchInts[SCRATCH_X] = x3;
         scratchInts[SCRATCH_Y] = y1;
         return true;
      }
      long det = dx2 * dy1 - dx1 * dy2;
      if (dx2 * dy1 == dx1 * dy2) {
         return false;
      }
      long xNum = dx2 * c1 - dx1 * c2;
      c1 *= det;
      c2 *= det;
      long y;
      computeY: {
         if (dy2 != 0L || dx2 == 0L) {
            if (dy1 == 0L && dx1 != 0L) {
               y = (dy1 * xNum - c1) / (dx1 * det);
               break computeY;
            }

            if (dx1 != 0L) {
               y = (dy1 * xNum - c1) / (dx1 * det);
               break computeY;
            }
         }

         y = (dy2 * xNum - c2) / (dx2 * det);
      }
      scratchInts[SCRATCH_X] = (int)(xNum / det);
      scratchInts[SCRATCH_Y] = (int)y;
      return true;
   }

   /**
    * Returns true if (x, y) lies within the segment's x and y ranges (an axis whose extent is
    * under 2 pixels always passes).
    */
   public static boolean isWithinSegmentBounds(int x, int y, int path, int segment) {
      int pointIndex = segment + (segment + PATH_VERTICES);
      int startX = pathData[path][pointIndex];
      int startY = pathData[path][pointIndex + 1];
      int endX = pathData[path][pointIndex + 2];
      int endY = pathData[path][pointIndex + 3];
      if ((Math.abs(startX - endX) < 512 || between(x, startX, endX)) && (Math.abs(startY - endY) < 512 || between(y, startY, endY))) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Returns the speed to keep when moving from segment to the next one in the travel
    * direction, roughly speed times the cosine of the angle between them. Returns speed
    * unchanged at the end of the path.
    */
   public static int adjustSpeedForSegmentTransition(int path, int segment, int speed, boolean forward) {
      // PORT (stages125): on a 240x320 stage worked out on its path in its pixels (integer maths: the
      // ratio depends on the scale)
      int[] p125 = Actor.stages125JarPath(path);
      if (p125 == null) {
         return adjustSpeedForSegmentTransitionAsOriginal(path, segment, speed, forward);
      }
      int[] saved = pathData[path];
      pathData[path] = p125;
      try {
         return adjustSpeedForSegmentTransitionAsOriginal(path, segment, speed, forward);
      } finally {
         pathData[path] = saved;
         int next = forward ? segment + 1 : segment - 1;
         loadSegmentEndpoints(path, next >= 0 && next < getPathSegmentCount(path) ? next : segment);
      }
   }

   private static int adjustSpeedForSegmentTransitionAsOriginal(int path, int segment, int speed, boolean forward) {
      loadSegmentEndpoints(path, segment);
      int fromX;
      int toX;
      int fromY;
      int toY;
      if (forward) {
         fromX = segmentStartXFixed >> 8;
         toX = segmentEndXFixed >> 8;
         fromY = segmentStartYFixed >> 8;
         toY = segmentEndYFixed >> 8;
      } else {
         fromX = segmentEndXFixed >> 8;
         toX = segmentStartXFixed >> 8;
         fromY = segmentEndYFixed >> 8;
         toY = segmentStartYFixed >> 8;
      }

      int length = getSegmentLengthFixed(path, segment) >> 8;
      if (forward) {
         segment++;
      } else {
         segment--;
      }

      if (segment < 0 || segment >= getPathSegmentCount(path)) {
         return speed;
      }

      loadSegmentEndpoints(path, segment);
      int nextFromX;
      int nextToX;
      int nextFromY;
      int nextToY;
      if (forward) {
         nextFromX = segmentStartXFixed >> 8;
         nextToX = segmentEndXFixed >> 8;
         nextFromY = segmentStartYFixed >> 8;
         nextToY = segmentEndYFixed >> 8;
      } else {
         nextFromX = segmentEndXFixed >> 8;
         nextToX = segmentStartXFixed >> 8;
         nextFromY = segmentEndYFixed >> 8;
         nextToY = segmentStartYFixed >> 8;
      }

      int nextLength = getSegmentLengthFixed(path, segment) >> 8;
      int dx = toX - fromX;
      int negDy = toY - fromY;
      int nextFromRelX = nextFromX - fromX;
      int nextToRelX = nextToX - fromX;
      int nextFromRelY = nextFromY - fromY;
      int nextToRelY = nextToY - fromY;
      int dy = -negDy;
      int nextFromRelYFlipped = -nextFromRelY;
      int nextToRelYFlipped = -nextToRelY;
      if (dx < 0) {
         dx = -dx;
         nextFromRelX = -nextFromRelX;
         nextToRelX = -nextToRelX;
      }

      if (dy < 0) {
         dy = -dy;
         nextFromRelYFlipped = -nextFromRelYFlipped;
         nextToRelYFlipped = -nextToRelYFlipped;
      }

      byte turnSign = 1;
      if (nextToRelX < nextFromRelX) {
         turnSign = -1;
      }

      int absDx = Math.abs(dx);
      int absDy = Math.abs(dy);
      int nextAbsDx = Math.abs(nextToRelX - nextFromRelX);
      int nextAbsDy = Math.abs(nextToRelYFlipped - nextFromRelYFlipped);
      return Math.abs(speed * absDx * nextAbsDx / (length * nextLength) + turnSign * (speed * absDy * nextAbsDy) / (length * nextLength));
   }

   /** Puts the actor on whichever end of the path is closer, facing into the path. */
   private void attachToNearestPathEndpoint(int path) {
      int segmentCount = getPathSegmentCount(path);
      this.pathIndex = (short)path;
      loadSegmentEndpoints(path, 0);
      int distToStart = approxDistance(this.xFixed - segmentStartXFixed >> 8, this.yFixed - segmentStartYFixed >> 8);
      this.pathSegmentIndex = 0;
      this.pathForward = true;
      this.pathXFixed = segmentStartXFixed;
      this.pathYFixed = segmentStartYFixed;
      loadSegmentEndpoints(path, segmentCount - 1);
      int distToEnd = approxDistance(this.xFixed - segmentEndXFixed >> 8, this.yFixed - segmentEndYFixed >> 8);
      if (distToStart > distToEnd) {
         this.pathSegmentIndex = (short)(segmentCount - 1);
         this.pathForward = false;
         this.pathXFixed = segmentEndXFixed;
         this.pathYFixed = segmentEndYFixed;
      }
   }

   /**
    * Returns the path direction in which a short step along the segment does not go up the
    * screen, that is the downhill (or level) direction: the current direction, or the opposite
    * one. Its only caller is Player, when it lands on a PATH_FLAG_AUTO_SPIN path.
    */
   public final boolean getPathTraversalDirection(int path, int segment) {
      boolean direction = this.pathForward;
      this.projectAlongPath(this.xFixed, this.yFixed, 512, path, segment, direction, true, false);
      if (scratchInts[SCRATCH_PATH_Y] < this.yFixed) {
         direction = !direction;
      }

      return direction;
   }

   /**
    * Moves the point ({@code x}, {@code y}) {@code step} along segment {@code segment} of path
    * {@code path} and leaves the resulting segment and position in scratchInts[0..2]. The only caller
    * always passes {@code checkBounds} = true; the original kept that constant argument, but how the
    * body used it is a guess. Inlined by the original's optimizer.
    */
   private boolean projectAlongPath(int x, int y, int step, int path, int segment, boolean forward, boolean checkBounds, boolean wrap) {
      if (path < 0 || segment < 0) {
         return false;
      }
      scratchInts[SCRATCH_SEGMENT] = segment;
      scratchInts[SCRATCH_PATH_X] = x;
      scratchInts[SCRATCH_PATH_Y] = y;
      if (checkBounds && !isWithinSegmentBounds(x, y, path, segment)) {
         return false;
      }
      writePositionAlongSegment(x, y, step, path, segment, forward);
      scratchInts[SCRATCH_PATH_Y] = scratchInts[SCRATCH_PATH_X];
      scratchInts[SCRATCH_PATH_X] = scratchInts[SCRATCH_SEGMENT];
      scratchInts[SCRATCH_SEGMENT] = this.pathSegmentIndex;
      if (!isWithinSegmentBounds(scratchInts[SCRATCH_PATH_X], scratchInts[SCRATCH_PATH_Y], path, scratchInts[SCRATCH_SEGMENT])
         && !tryAdvancePathSegment(scratchInts[SCRATCH_PATH_X], scratchInts[SCRATCH_PATH_Y], path, segment, forward, wrap)) {
         this.attachToNearestPathEndpoint(path);
         scratchInts[SCRATCH_SEGMENT] = this.pathSegmentIndex;
         scratchInts[SCRATCH_PATH_X] = this.pathXFixed;
         scratchInts[SCRATCH_PATH_Y] = this.pathYFixed;
         return false;
      }
      return true;
   }

   /**
    * Type TYPE_TOUCH_HAZARD: hurts the player on contact. On stages with stage flag 512 it
    * removes itself after about 25 frames.
    */
   private void updateTouchHazard() {
      switch (this.state) {
         case 0:
            this.setAnim(this.params[LP_VARIANT], 0);
            this.state = 2;
            return;
         case 2:
            if (Game.isBossStage(Game.levelIndex)) {
               this.stateFrameCounter++;
            }

            if (movingActorsOverlap(this, player)) {
               player.onActorInteraction(this, HIT_HAZARD_EFFECT);
               return;
            } else if (Game.isBossStage(Game.levelIndex) && this.stateFrameCounter > 25) {
               this.stateFrameCounter = 0;
               Game.removeActorPermanently(this);
            }
      }
   }

   /**
    * Type TYPE_BREAKABLE: waits until the player hits it with an attack (or the boss touches
    * it), then breaks; resets once it is far from the camera.
    */
   private void updateBreakableActor() {
      switch(this.state) {
          case 0:
              this.setAnim(this.params[LP_VARIANT], 0);
              this.state = 1;
              this.flags |= FLAG_ATTACK_TARGET;
              return;
          case 1:
              ((Actor) player).getWorldAFrameBounds(scratchInts);
              this.writeWorldBoundsToScratch(SCRATCH_BOX_B);
              if (rectsOverlapScratch(scratchInts, SCRATCH_BOX_A, scratchInts, SCRATCH_BOX_B) && (isPlayerSpecialContactAnimation() || this.isSpecialAttackOrEnemyComboHit())) {
                  this.onActorInteraction(player, HIT_CONTACT);
                  return;
              }
              if (bossActor != null && movingActorsOverlap(this, bossActor)) {
                  this.onActorInteraction(bossActor, HIT_CONTACT);
                  return;
              }
              if ((this).animationCompleted && this.getAnim() == this.params[LP_VARIANT] + 1) {
                  this.state = 3;
                  this.setAnim(6, 0);
                  if (bossActor != null) {
                      Game.removeActorPermanently(this);
                      return;
                  }
              }
              break;
          case 3:
              if (!pointInRect(this.xFixed, this.yFixed, Game.nearRect)) {
                  this.state = 0;
              }
          }
   }

   /**
    * Type TYPE_ENCOUNTER_SWITCH: works with the scrolling boss (bossActor) in its end stages
    * (states 25, 32, 33). Variant params[1] 0 pulls the boss toward this point and ends the
    * fight's camera region; variant 1 is triggered when the player touches it while the boss is
    * in state 25.
    */
   private void updateEncounterSwitch() {
      outer: switch (this.state) {
         case 0:
            this.setAnim(this.params[LP_VARIANT], 0);
            this.state = 1;
            return;
         case 1:
            switch (this.params[LP_VARIANT]) {
               case 0:
                  if (bossActor.state == 32) {
                     this.state = 2;
                     bossActor.velY = -3072;
                     if (bossActor.xFixed >= this.xFixed - 3840 && bossActor.xFixed <= this.xFixed + 3840) {
                        bossActor.velX = 0;
                     } else {
                        bossActor.velX = (this.xFixed - bossActor.xFixed) * bossActor.velY / (this.yFixed - bossActor.yFixed);
                     }

                     bossActor.flags &= ~FLAG_BOSS_STANDABLE;
                     break outer;
                  }
                  break;
               case 1:
                  if (movingActorsOverlap(this, player) && this.getAnim() == 1 && bossActor.state == 25) {
                     bossActor.state = 32;
                     this.setAnim(2, ANIM_ONCE);
                     this.state = 2;
                     bossActor.setAnim(10, 0);
                  }
            }
            return;
         case 2:
            switch (this.params[LP_VARIANT]) {
               case 0:
                  if (bossActor.state == 32 && movingActorsOverlap(this, bossActor) && bossActor.velY != 0) {
                     bossActor.velX = 0;
                     bossActor.velY = 0;
                     Game.removeActorPermanently(Game.activeCameraRegionActor);
                     bossActor.setAnim(12, ANIM_ONCE);
                  }

                  if (bossActor.state == 33) {
                     this.state = 1;
                  }

                  if (bossActor.state == 32 && bossAuxiliaryActor.getAnim() != 56) {
                     if (bossAuxiliaryActor.xFixed < this.xFixed - 2560) {
                        bossAuxiliaryActor.xFixed += 1280;
                     }

                     if (bossAuxiliaryActor.xFixed > this.xFixed + 2560) {
                        bossAuxiliaryActor.xFixed -= 1280;
                        return;
                     }
                  }
                  break;
               case 1:
                  if (bossActor.state == 33) {
                     this.state = 1;
                     this.setAnim(1, 0);
                  }
            }
         case 3:
      }
   }

   /**
    * Laser boss: sets up the state just entered from BOSS_STATE_GOTO_PENDING (animation, speed,
    * target spot). State 27 picks the next attack from bossActionPattern; in phase 0
    * (params[25]), once its health (params[1]) is down to 5, it starts the second phase with
    * the sweep attack instead.
    */
   private void prepareBossState() {
      switch (this.state) {
         case 1:
            this.setAnim(3, 0);
            this.velY = 0;
            this.velX = 2560;
            this.params[LASER_BOSS_FLYBY_TIMER] = 0;
            this.yFixed = Game.activeCameraRegionActor.bbox[BOX_TOP] + 11520;
            return;
         case 2:
            this.setAnim(3, 0);
            this.params[LASER_BOSS_SPOT_X] = (Game.activeCameraRegionActor.bbox[BOX_LEFT] + Game.activeCameraRegionActor.bbox[BOX_RIGHT]) / 2;
            this.params[LASER_BOSS_SPOT_Y] = Game.activeCameraRegionActor.bbox[BOX_TOP] + 11520;
            this.yFixed = Game.activeCameraRegionActor.bbox[BOX_TOP] + 11520;
            return;
         case 6:
            this.setAnim(31, 0);
            this.params[LASER_BOSS_CHASE_TIMER] = 0;
            this.params[LASER_BOSS_EFFECT_COUNTER] = 0;
            this.yFixed = Game.activeCameraRegionActor.bbox[BOX_TOP] + 11520;
            this.velX = 0;
            this.velY = 0;
            return;
         case 7:
            this.setAnim(7, ANIM_ONCE);
            this.params[LASER_BOSS_CHASE_TIMER] = 0;
            return;
         case 35:
            this.setAnim(3, 0);
            this.velY = 0;
            this.velX = 2560;
            return;
         case 27:
            if (this.params[BOSS_PHASE] == 0) {
               cameraSmoothingCountdown = 0;
               if (this.params[BOSS_HEALTH] == 5) {
                  this.state = 14;
                  this.velX = -2560;
                  if ((super.drawFlags & DRAW_FLIP_X) == 0) {
                     super.drawFlags ^= DRAW_FLIP_X;
                  }

                  Game.removeActorPermanently(Game.activeCameraRegionActor);
                  this.params[BOSS_PHASE] = 1;
                  this.params[BOSS_ATTACK_INDEX] = 0;
                  cameraSmoothingCountdown = 10;
                  return;
               }
            }

            this.params[BOSS_ATTACK_INDEX]++;
            this.state = BOSS_STATE_GOTO_PENDING;
            int action;
            switch (action = bossActionPattern[this.params[BOSS_ATTACK_INDEX] % bossActionPattern.length]) {
               case 0:
                  this.params[BOSS_PENDING_STATE] = 1;
                  return;
               case 1:
                  this.params[BOSS_PENDING_STATE] = 6;
                  return;
               case 2:
                  if (this.params[BOSS_PHASE] == 0) {
                     this.params[BOSS_PENDING_STATE] = 1;
                     return;
                  } else if (this.params[BOSS_PHASE] == 1) {
                     this.params[BOSS_PENDING_STATE] = 35;
                  }
            }
         default:
            return;
      }
   }

   /**
    * Clips the line through (x1, y1)-(x2, y2) to the rectangle and stores the entry and exit
    * points in lineRectIntersectionPoints. Returns 0 if the line misses, 1 if both points are
    * the same, else 2. Used for the laser boss's beams against the player.
    */
   private static int intersectLineWithRect(int x1, int y1, int x2, int y2, int rectX, int rectY, int rectWidth, int rectHeight) {
      int left = rectX;
      int right = rectX + rectWidth;
      int top = rectY;
      int bottom = rectY + rectHeight;
      if (left > Math.max(x1, x2)) {
         return 0;
      } else if (right < Math.min(x1, x2)) {
         return 0;
      } else if (top > Math.max(y1, y2)) {
         return 0;
      } else if (bottom < Math.min(y1, y2)) {
         return 0;
      } else {
         int hitX1;
         int hitY1;
         int hitX2;
         int hitY2;
         if (x1 - x2 == 0) {
            if (x2 < left || x2 > right) {
               return 0;
            }

            hitX1 = x2;
            hitY1 = top;
            hitX2 = x2;
            hitY2 = bottom;
         } else {
            int slope;
            if ((slope = GameLib.fixedDiv(y1 - y2, x1 - x2)) == 0) {
               if (y2 < top || y2 > bottom) {
                  return 0;
               }

               hitX1 = left;
               hitY1 = y2;
               hitX2 = right;
               hitY2 = y2;
            } else {
               int intercept = -GameLib.fixedMul(slope, x2) + y2;
               hitX1 = left;
               if ((hitY1 = GameLib.fixedMul(slope, hitX1) + intercept) < top || hitY1 > bottom) {
                  hitY1 = hitY1 < top ? top : bottom;
                  if ((hitX1 = GameLib.fixedDiv(intercept - hitY1, -slope)) < left || hitX1 > right) {
                     return 0;
                  }
               }

               hitX2 = right;
               if ((hitY2 = GameLib.fixedMul(slope, hitX2) + intercept) < top || hitY2 > bottom) {
                  hitY2 = hitY2 < top ? top : bottom;
                  if ((hitX2 = GameLib.fixedDiv(intercept - hitY2, -slope)) < left || hitX2 > right) {
                     return 0;
                  }
               }
            }
         }

         lineRectIntersectionPoints[0][0] = hitX1;
         lineRectIntersectionPoints[0][1] = hitY1;
         lineRectIntersectionPoints[1][0] = hitX2;
         lineRectIntersectionPoints[1][1] = hitY2;
         if (hitX1 == hitX2 && hitY1 == hitY2) {
             return 1;
         } else {
             return 2;
         }
      }
   }

   /**
    * Scrolling boss: sets up the state just entered from BOSS_STATE_GOTO_PENDING (the
    * counterpart of prepareBossState). State 27 alternates between attacks (params[23]) and, at
    * 1 health in phase 0, starts the falling-hazard phase (state 28).
    */
   private void prepareScrollingBossState() {
      switch (this.state) {
         case 19:
            this.setAnim(23, 0);
            this.velX = 1024;
            this.yFixed = 47513;
            this.velY = 0;
            bossAuxiliaryActor.xFixed = 38400;
            bossAuxiliaryActor.yFixed = 34816;
            bossAuxiliaryActor.params[COMPANION_PENDING_STATE] = 2;
            bossAuxiliaryActor.setAnim(15, 0);
            bossAuxiliaryActor.velX = 2560;
            bossAuxiliaryActor.velY = 0;
            return;
         case 1:
            int riseAnim = this.params[BOSS_HEALTH] > 1 ? 30 : 48;
            this.setAnim(riseAnim, 0);
            this.velY = 0;
            this.velX = 0;
            this.params[2] = 0; // TODO-SLOT: scrolling boss: written 0 in its state-1 setup, never read
            this.yFixed = 35840;
            this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
            bossAuxiliaryActor.state = 1;
            bossAuxiliaryActor.params[COMPANION_PENDING_STATE] = -1;
            this.params[SCROLL_BOSS_NEXT_ATTACK] = 1;
            return;
         case 27:
            if (this.params[BOSS_PHASE] == 0 && this.params[BOSS_HEALTH] == 1) {
               this.state = 28;
               this.params[SCROLL_BOSS_DROP_X] = Game.logicCameraX << 8;
               Game.removeActorPermanently(Game.activeCameraRegionActor);
               this.setAnim(3, 0);
               bossAuxiliaryActor.state = 1;
               bossAuxiliaryActor.params[COMPANION_PENDING_STATE] = -1;
               if (bossSpawnedHazards != null) {
                  for (int i = 0; i < 2; i++) {
                     bossSpawnedHazards[i].state = 2;
                     Game.removeActorPermanently(bossSpawnedHazards[i]);
                  }

                  bossSpawnedHazards = null;
               }

               this.flags &= ~FLAG_BOSS_STANDABLE;
               this.params[BOSS_PHASE] = 1;
               this.params[26] = 0; // TODO-SLOT: scrolling boss: written 0 when the last phase starts, never read
               return;
            }

            if (this.params[SCROLL_BOSS_NEXT_ATTACK] == 1) {
               this.state = BOSS_STATE_GOTO_PENDING;
               this.params[BOSS_PENDING_STATE] = 20;
            } else if (this.params[SCROLL_BOSS_NEXT_ATTACK] == 2) {
               this.state = BOSS_STATE_GOTO_PENDING;
               this.params[BOSS_PENDING_STATE] = 1;
            }

            if ((super.drawFlags & DRAW_FLIP_X) != 0) {
               super.drawFlags ^= DRAW_FLIP_X;
               return;
            }
            break;
         case 2:
            this.params[SCROLL_BOSS_NEXT_ATTACK] = 1;
            return;
         case 20:
            this.params[SCROLL_BOSS_NEXT_ATTACK] = 2;
            int prepAnim = this.params[BOSS_HEALTH] > 1 ? 7 : 45;
            this.setAnim(prepAnim, ANIM_ONCE);
            this.yFixed = 35840;
            this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
      }
   }

   /**
    * Scrolling boss attack states 20 to 26 and the end-of-fight states 32 to 34: wind-up, chase
    * from the left, stomp down (the player can stand on it, flags 385), spawn two moving
    * hazards, then leave the screen. In the final states the encounter switch (type 62) and the
    * companion (bossAuxiliaryActor) take part.
    */
   private void updateScrollingBossEncounterStates() {
      int firstPrepAnim = this.params[BOSS_HEALTH] > 1 ? 7 : 45;
      int secondPrepAnim = this.params[BOSS_HEALTH] > 1 ? 8 : 46;
      switch(this.state) {
          case 20:
              this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
              if (this.getAnim() == firstPrepAnim && (this).animationCompleted) {
                  this.state = 21;
                  this.params[SCROLL_BOSS_MARKER_X] = this.xFixed >> 8;
                  this.params[SCROLL_BOSS_MARKER_Y] = 107;
                  return;
              }
              break;
          case 21:
              this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
              if (this.getAnim() != secondPrepAnim) {
                  this.params[SCROLL_BOSS_MARKER_X] -= 12;
                  if (this.params[SCROLL_BOSS_MARKER_X] < (Game.logicViewRect[BOX_LEFT] >> 8) - 30) {
                      this.setAnim(secondPrepAnim, ANIM_ONCE);
                  }
              }
              if (this.getAnim() == secondPrepAnim && (this).animationCompleted) {
                  this.state = 22;
                  if (this.params[BOSS_PHASE] == 0) {
                      this.params[SCROLL_BOSS_MARKER_X] = (this.xFixed >> 8) - 27;
                  } else {
                      this.params[SCROLL_BOSS_MARKER_X] = (this.xFixed >> 8) + 27;
                  }
                  this.params[SCROLL_BOSS_MARKER_Y] = 116;
                  return;
              }
              break;
          case 22:
              this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
              if (this.params[BOSS_PHASE] == 0) {
                  this.params[SCROLL_BOSS_MARKER_X] -= 12;
              } else {
                  this.params[SCROLL_BOSS_MARKER_X] += 12;
              }
              if (this.params[SCROLL_BOSS_MARKER_X] < (Game.logicViewRect[BOX_LEFT] >> 8) - 30 || this.params[SCROLL_BOSS_MARKER_X] > (Game.logicViewRect[BOX_RIGHT] >> 8) + 30) {
              this.state = 23;
              this.setAnim(10, 0);
              this.xFixed = Game.logicViewRect[BOX_LEFT] - 7680;
              this.yFixed = this.params[BOSS_HEALTH] > 1 ? 29696 : 25600;
              this.velX = 3481;
              this.params[SCROLL_BOSS_CHASE_TIMER] = 0;
              this.velY = 0;
              bossAuxiliaryActor.params[COMPANION_PENDING_STATE] = 3;
              int companionAnim = this.params[BOSS_HEALTH] > 3 ? 15 : 37;
              if (this.params[BOSS_HEALTH] <= 1) {
                  companionAnim = 38;
              }
              bossAuxiliaryActor.setAnim(companionAnim, 0);
              bossAuxiliaryActor.xFixed = Game.logicViewRect[BOX_LEFT] - 30720;
              // Both arms are the same value in the original.
              bossAuxiliaryActor.yFixed = this.params[BOSS_HEALTH] > 1 ? 30720 : 30720;
              bossAuxiliaryActor.velX = 1280;
              bossAuxiliaryActor.velY = 0;
              return;
              }
              break;
          case 23:
              if (this.params[SCROLL_BOSS_CHASE_TIMER] < 40) {
                  this.yFixed += this.velY;
                  this.xFixed += this.velX;
                  if (this.xFixed >= 753920) {
                      this.xFixed = 753920;
                  }
                  int dx = player.xFixed - this.xFixed;
                  int dy = player.yFixed - this.yFixed;
                  if (dx > 0 && (super.drawFlags & DRAW_FLIP_X) != 0 || dx < 0 && (super.drawFlags & DRAW_FLIP_X) == 0) {
                      super.drawFlags ^= DRAW_FLIP_X;
                  }
                  this.velX = dx * 3481 / approxDistance(dx, dy);
                  this.params[SCROLL_BOSS_CHASE_TIMER]++;
                  return;
              }
              this.setAnim(36, ANIM_ONCE);
              if (this.getAnim() == 36 && (this).animationCompleted) {
                  this.params[SCROLL_BOSS_CHASE_TIMER] = 0;
                  this.state = 24;
                  this.velX = 0;
                  this.velY = 3481;
                  this.flags |= FLAG_BOSS_STANDABLE;
                  return;
              }
              break;
          case 24:
              this.yFixed += this.velY;
              this.xFixed += this.velX;
              if (movingActorsOverlap(this, player)) {
                  player.onActorInteraction(this, HIT_CONTACT);
              }
              this.sampleTileCollisions();
              if (this.resolveTileCollisions()) {
                  this.state = 25;
                  this.setAnim(11, ANIM_ONCE);
                  this.velX = 0;
                  this.velY = 0;
                  Game.startCameraShake(3, 3, 3);
                  Game.playGameSound(1, -1, false);
                  // ORIGINAL BEHAVIOR: "a ? 29696 : 25600 - y" binds as "a ? 29696 : (25600 - y)",
                  // so with params[1] > 1 the companion's y is not subtracted.
                  if (this.params[BOSS_HEALTH] > 1) {
                      if (bossAuxiliaryActor.xFixed < this.xFixed - 17920) {
                          bossAuxiliaryActor.velX = (this.xFixed - 17920 - bossAuxiliaryActor.xFixed << 9) / (this.params[BOSS_HEALTH] > 1 ? 29696 : 25600 - bossAuxiliaryActor.yFixed);
                          return;
                      }
                      if (bossAuxiliaryActor.xFixed > this.xFixed + 17920) {
                          bossAuxiliaryActor.velX = (bossAuxiliaryActor.xFixed - (this.xFixed + 17920) << 9) / (this.params[BOSS_HEALTH] > 1 ? 29696 : 25600 - bossAuxiliaryActor.yFixed);
                          return;
                      }
                      bossAuxiliaryActor.velX = 0;
                      return;
                  }
              }
              break;
          case 25:
              if (this.getAnim() == 11 && (this).animationCompleted) {
                  bossSpawnedHazards = new Actor[2];
                  for (int i = 0; i < 2; i++) {
                      short[] hazardParams;
                      (hazardParams = new short[2])[BOSS_HAZARD_ANIM] = (short) (i + 13);
                      hazardParams[BOSS_HAZARD_DIRECTION] = (short) i;
                      int bossX = bossActor.xFixed;
                      Actor hazard;
                      (hazard = createDynamicActor(TYPE_BOSS_MOVING_HAZARD, 30, bossX >> 8, 225, hazardParams)).activate();
                      hazard.drawFlags |= DRAW_HIDDEN;
                      hazard.drawFlags |= DRAW_ALWAYS_UPDATE;
                      bossSpawnedHazards[i] = hazard;
                  }
                  this.setAnim(12, ANIM_ONCE);
              }
              if (this.getAnim() == 12 && (this).animationCompleted) {
                  this.state = 26;
                  this.setAnim(10, 0);
                  this.velX = 0;
                  this.velY = -2048;
                  int companionAnimToo = this.params[BOSS_HEALTH] > 3 ? 15 : 37;
                  if (this.params[BOSS_HEALTH] <= 1) {
                      companionAnimToo = 38;
                  }
                  bossAuxiliaryActor.setAnim(companionAnimToo, 0);
                  bossAuxiliaryActor.velX = 2560;
                  bossAuxiliaryActor.velY = 0;
                  this.flags &= ~FLAG_BOSS_STANDABLE;
                  player.attachedActor = null;
                  return;
              }
              break;
          case 26:
              if (this.params[BOSS_HEALTH] != 1 || this.params[BOSS_PHASE] != 0) {
                  this.xFixed += this.velX;
                  this.yFixed += this.velY;
              }
              bossAuxiliaryActor.xFixed += bossAuxiliaryActor.velX;
              bossAuxiliaryActor.yFixed += bossAuxiliaryActor.velY;
              if (this.yFixed <= 12800) {
                  this.velX = 2560;
                  this.velY = 0;
              }
              boolean stillOnScreen = false;
              if (this.params[BOSS_HEALTH] == 1 && this.params[BOSS_PHASE] == 0) {
                  stillOnScreen = actorOverlapsRect(bossAuxiliaryActor, Game.logicViewRect);
              } else {
                  stillOnScreen = actorOverlapsRect(this, Game.logicViewRect);
              }
              if (!stillOnScreen) {
                  this.state = BOSS_STATE_GOTO_PENDING;
                  this.params[BOSS_PENDING_STATE] = 27;
                  this.setAnim(35, 0);
                  this.yFixed = 37376;
                  this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
                  if ((super.drawFlags & DRAW_FLIP_X) != 0) {
                      super.drawFlags ^= DRAW_FLIP_X;
                      return;
                  }
              }
              break;
          case 32:
              this.xFixed += this.velX;
              this.yFixed += this.velY;
              if (movingActorsOverlap(this, bossAuxiliaryActor) && bossAuxiliaryActor.getAnim() == 38) {
                  bossAuxiliaryActor.setAnim(56, ANIM_ONCE);
                  spawnAnimatedActor(TYPE_EFFECT, 7, 5, this.xFixed >> 8, this.yFixed >> 8, this.layer + 1, 0);
              }
              if (bossAuxiliaryActor.getAnim() == 56) {
                  if (bossAuxiliaryActor.animationCompleted) {
                      bossAuxiliaryActor.setAnim(50, 0);
                  }
              }
              if (this.velY == 0) {
                  if (this.getAnim() == 12 && (this).animationCompleted) {
                      this.state = 33;
                      this.setAnim(10, 0);
                      this.velY = 2048;
                      this.velX = 0;
                      bossAuxiliaryActor.setAnim(38, 0);
                      bossAuxiliaryActor.velY = 0;
                      bossAuxiliaryActor.velX = 2560;
                      return;
                  }
                  if (movingActorsOverlap(this, player) && player.getAnim() == 6) {
                      this.setAnim(36, ANIM_ONCE);
                      spawnAnimatedActor(TYPE_EFFECT, 7, 5, this.xFixed >> 8, this.yFixed >> 8, this.layer + 1, 0);
                  }
                  if (this.getAnim() == 36 && (this).animationCompleted) {
                      this.state = 34;
                      this.setAnim(10, 0);
                      this.velX = 0;
                      this.velY = 0;
                      return;
                  }
              }
              break;
          case 33:
              this.xFixed += this.velX;
              this.yFixed += this.velY;
              bossAuxiliaryActor.xFixed += bossAuxiliaryActor.velX;
              bossAuxiliaryActor.yFixed += bossAuxiliaryActor.velY;
              if (this.yFixed >= 12800) {
                  this.velX = 2560;
                  this.velY = 0;
              }
              if (!actorOverlapsRect(this, Game.logicViewRect)) {
                  this.state = BOSS_STATE_GOTO_PENDING;
                  this.params[BOSS_PENDING_STATE] = 27;
                  this.setAnim(35, 0);
                  this.yFixed = 37376;
                  this.xFixed = (this.params[SCROLL_BOSS_ARENA_LEFT] + this.params[SCROLL_BOSS_ARENA_RIGHT]) / 2;
                  if ((super.drawFlags & DRAW_FLIP_X) != 0) {
                      super.drawFlags ^= DRAW_FLIP_X;
                      return;
                  }
              }
              break;
          case 34:
              this.xFixed += this.velX;
              this.yFixed += this.velY;
              this.velY += 1024;
              if (movingActorsOverlap(this, bossAuxiliaryActor)) {
                  bossAuxiliaryActor.state = 5;
                  bossAuxiliaryActor.setAnim(57, ANIM_ONCE);
                  spawnAnimatedActor(TYPE_HAZARD_EFFECT, 21, 0, bossAuxiliaryActor.xFixed >> 8, bossAuxiliaryActor.yFixed >> 8, 30, 0);
              }
              this.sampleTileCollisions();
              if (this.resolveTileCollisions()) {
                  this.velX = 0;
                  this.velY = 0;
              }
          }
   }

   /**
    * Type TYPE_BOSS_FALLING_HAZARD: hurts the player on contact. Grouped hazards (params[1] =
    * index 0..2) wait for the scrolling boss to reach state 4, fall to the target y remembered
    * in bossEffectData, play an impact animation and hide; when all three are done the boss moves to state
    * 5. An ungrouped one (params[1] = -1) falls until it hits the ground and then removes
    * itself.
    */
   private void updateEncounterFallingHazard() {
      if (movingActorsOverlap(this, player)) {
         player.onActorInteraction(this, HIT_CONTACT);
      }

      switch (this.state) {
         case 1:
            if (this.params[BOSS_HAZARD_TARGET] != -1) {
               this.state = 2;
               return;
            }

            this.state = 4;
            return;
         case 2:
            if (bossActor.state == 4) {
               this.state = 4;
               return;
            }
            break;
         case 4:
            this.setAnim(this.params[BOSS_HAZARD_ANIM], 0);
            super.drawFlags &= ~DRAW_HIDDEN;
            this.velX = 0;
            this.velY = 3481;
            this.state = 8;
            Game.playGameSound(1, -1, false);
            return;
         case 8:
            this.yFixed += this.velY;
            this.xFixed += this.velX;
            if (this.params[BOSS_HAZARD_TARGET] != -1) {
               if (this.yFixed >= bossEffectData[3 * this.params[BOSS_HAZARD_TARGET] + GRAB_TARGET_Y]) {
                  this.state = 16;
                  this.setAnim(24, ANIM_ONCE);
                  this.yFixed = bossEffectData[3 * this.params[BOSS_HAZARD_TARGET] + GRAB_TARGET_Y];
                  spawnAnimatedActor(TYPE_HAZARD_EFFECT, 21, 0, this.xFixed >> 8, this.yFixed >> 8, 30, 0);
                  return;
               }
            } else {
               this.sampleTileCollisions();
               if (this.resolveTileCollisions()) {
                  this.state = 16;
                  this.setAnim(24, ANIM_ONCE);
                  this.velX = 0;
                  this.velY = 0;
                  spawnAnimatedActor(TYPE_HAZARD_EFFECT, 21, 0, this.xFixed >> 8, this.yFixed >> 8, 30, 0);
                  return;
               }
            }
            break;
         case 16:
            if (this.getAnim() == 24 && (this).animationCompleted) {
               this.state = 32;
               if (this.params[BOSS_HAZARD_TARGET] == -1) {
                  short[] unusedParams;
                  (unusedParams = new short[3])[LP_FACING] = 0;
                  unusedParams[LP_VARIANT] = 3;
                  unusedParams[LP_LAYER] = 0;
                  return;
               }
            }
            break;
         case 32:
            if (this.params[BOSS_HAZARD_TARGET] == -1) {
               Game.removeActorPermanently(this);
               return;
            }

            this.state = 64;
            super.drawFlags |= DRAW_HIDDEN;
            this.xFixed = 0;
            this.yFixed = 0;
            boolean allDone = true;

            for (int i = 0; i < 3; i++) {
               if (bossSpawnedHazards[i].state != 64) {
                  allDone = false;
                  break;
               }
            }

            if (allDone) {
               bossActor.state = 5;

               for (int j = 0; j < 3; j++) {
                  Game.removeActorPermanently(bossSpawnedHazards[j]);
               }

               bossSpawnedHazards = null;
            }
      }
   }

   /**
    * Scrolling boss grab attack: creates three falling hazards (TYPE_BOSS_FALLING_HAZARD) above
    * the three player positions remembered in bossEffectData and keeps them in bossSpawnedHazards.
    */
   private static void spawnBossFallingHazards() {
      bossSpawnedHazards = new Actor[3];

      for (int i = 0; i < 3; i++) {
         short[] hazardParams;
         (hazardParams = new short[2])[BOSS_HAZARD_ANIM] = 18;
         hazardParams[BOSS_HAZARD_TARGET] = (short)i;
         int targetX = bossEffectData[i * 3]; // GRAB_TARGET_X
         Actor hazard;
         (hazard = createDynamicActor(TYPE_BOSS_FALLING_HAZARD, 30, targetX >> 8, -10, hazardParams)).tileCollisionFlags = TILE_TEST_GROUND;
         hazard.activate();
         hazard.drawFlags |= DRAW_ALWAYS_UPDATE;
         bossSpawnedHazards[i] = hazard;
      }
   }

   /**
    * Type TYPE_BOSS_MOVING_HAZARD: waits until the scrolling boss lands (state 25), then slides
    * sideways (params[1] 0 = right, else left) hurting the player, and removes itself after 16
    * frames or when it leaves the camera region.
    */
   private void updateEncounterHorizontalHazard() {
      switch (this.state) {
         case 1:
            this.state = 2;
            return;
         case 2:
            if (bossActor.state == 25) {
               this.state = 4;
               return;
            }
            break;
         case 4:
            this.setAnim(this.params[BOSS_HAZARD_ANIM], 0);
            super.drawFlags &= ~DRAW_HIDDEN;
            this.velX = 3072 * (this.params[BOSS_HAZARD_DIRECTION] == 0 ? 1 : -1);
            this.velY = 0;
            this.state = 8;
            return;
         case 8:
            this.yFixed += this.velY;
            this.xFixed += this.velX;
            if (movingActorsOverlap(this, player)) {
               player.onActorInteraction(this, HIT_CONTACT);
            }

            if (this.stateFrameCounter++ > 15) {
               this.state = 32;
               return;
            }

            if (Game.activeCameraRegionActor == null) {
               return;
            }

            if (!actorOverlapsRect(this, Game.activeCameraRegionActor.bbox)) {
               this.state = 32;
               return;
            }
            break;
         case 32:
            this.state = 64;
            super.drawFlags |= DRAW_HIDDEN;
            this.velX = 0;
            this.velY = 0;
            this.stateFrameCounter = 0;
            Game.removeActorPermanently(this);
      }
   }

   /**
    * Type TYPE_BOSS_COMPANION (bossAuxiliaryActor): follows the scrolling boss. State 1 waits
    * until the boss sets a pending state in params[1]; state 3 reacts to the boss's attack
    * states (follows it in 23, lands and becomes a weak point in 25); state 5 waits for its
    * defeat animation and then sets the boss to state 12 (fight won).
    */
   private void updateBossAuxiliaryActor() {
      outer: switch(this.state) {
          case 0:
              this.state = 1;
              return;
          case 1:
              if (this.params[COMPANION_PENDING_STATE] == -1) {
                  super.drawFlags |= DRAW_HIDDEN;
                  return;
              }
              super.drawFlags &= ~DRAW_HIDDEN;
              this.state = this.params[COMPANION_PENDING_STATE];
              this.params[COMPANION_PENDING_STATE] = -1;
              return;
          case 2:
              this.xFixed = bossActor.xFixed;
              return;
          case 3:
              switch(bossActor.state) {
                  case 23:
                      this.xFixed += this.velX;
                      if (this.xFixed < bossActor.xFixed - 12800) {
                          this.velX = 1280;
                      } else if (this.xFixed > bossActor.xFixed + 12800) {
                          this.velX += -1280;
                      } else {
                          this.velX = (bossActor.xFixed - this.xFixed) * 1280 / 12800;
                      }
                      break outer;
                  case 24:
                      break outer;
                  case 25:
                      int attackAnim;
                      if (bossActor.params[BOSS_PHASE] == 0) {
                          if (this.yFixed < 29696) {
                              this.yFixed += 512;
                              this.xFixed += this.velX;
                          } else {
                              this.yFixed = 29696;
                              if (this.getAnim() == 15 || this.getAnim() == 37) {
                                  this.setAnim(49, 0);
                              }
                              this.velY = 0;
                              this.velX = 0;
                          }
                          attackAnim = bossActor.params[BOSS_HEALTH] > 3 ? 15 : 37;
                          if (movingActorsOverlap(this, player) && (this.getAnim() == attackAnim || this.getAnim() == 49)) {
                              bossActor.onActorInteraction(player, HIT_CONTACT);
                              spawnAnimatedActor(TYPE_EFFECT, 7, 5, this.xFixed >> 8, (this.yFixed >> 8) + 4, this.layer + 1, 0);
                          }
                          if ((this.getAnim() == 19 || this.getAnim() == 39) && (this).animationCompleted) {
                              this.setAnim(attackAnim, 0);
                              bossActor.setAnim(10, 0);
                              bossActor.state = 26;
                              bossActor.flags &= ~FLAG_BOSS_STANDABLE;
                              player.attachedActor = null;
                              this.velX = 2560;
                              this.velY = 0;
                              bossActor.velX = 0;
                              bossActor.velY = -2048;
                              this.state = 4;
                              break outer;
                          }
                      } else if (movingActorsOverlap(this, player)) {
                          if (player.xFixed + player.bbox[BOX_LEFT] < this.xFixed + this.bbox[BOX_LEFT] || player.xFixed + player.bbox[BOX_RIGHT] > this.xFixed + this.bbox[BOX_RIGHT]) {
                              player.velX = -player.velX;
                              if (player.xFixed + player.bbox[BOX_LEFT] < this.xFixed + this.bbox[BOX_LEFT]) {
                                  player.xFixed = this.xFixed + this.bbox[BOX_LEFT] - player.bbox[BOX_RIGHT];
                              }
                              if (player.xFixed + player.bbox[BOX_RIGHT] > this.xFixed + this.bbox[BOX_RIGHT]) {
                                  player.xFixed = this.xFixed + this.bbox[BOX_RIGHT] - player.bbox[BOX_LEFT];
                                  break outer;
                              }
                          } else {
                              player.velY = -player.velY;
                              player.yFixed = this.yFixed + this.bbox[BOX_BOTTOM] - player.bbox[BOX_TOP];
                          }
                      }
                  default:
                      return;
                  }
          case 5:
              if (this.getAnim() == 57 && (this).animationCompleted) {
                  bossActor.state = 12;
              }
          }
   }

   /**
    * Creates the hidden companion actor (TYPE_BOSS_COMPANION) for the scrolling boss if it does
    * not exist yet. Called by the level loader for the boss.
    */
   public final void createBossAuxiliaryActor() {
      if (bossAuxiliaryActor != null) {
          return;
      }
      short[] companionParams;
      (companionParams = new short[2])[0] = 15; // the companion never reads params[0]
      companionParams[COMPANION_PENDING_STATE] = -1;
      Actor companion;
      (companion = createDynamicActor(TYPE_BOSS_COMPANION, 30, 0, 0, companionParams)).activate();
      companion.drawFlags |= DRAW_HIDDEN;
      companion.drawFlags |= DRAW_ALWAYS_UPDATE;
      this.layer = 19;
      bossAuxiliaryActor = companion;
   }

   /**
    * Returns true if the player moves faster than 5824 (about 22.75 pixels per frame), on a
    * path or not.
    */
   private static boolean isPlayerAboveSpeedThreshold() {
      if (player.isFollowingPath()) {
         // PORT (stages125): as above; the 240x320 build's test is "more than" on a path too
         if (unleashed.stages125.Stages125.scalesPlayer() ? player.pathSpeedFixed > Player.stages125FastSpeed() : player.pathSpeedFixed >= Player.stages125FastSpeed()) {
            return true;
         }
      } else if (Math.abs(player.velX) > Player.stages125FastSpeed()) { // PORT (stages125): 5824, or the 240x320 build's 6656 on its stages
         return true;
      }

      return false;
   }

   /**
    * Returns true if the player is attacking: one of its melee combo animations 226-232 (not 229;
    * Player's STATE_COMBO animations, ANIM_COMBO_1 and on) or 233 (ANIM_APPROACH_TARGET), or state
    * 10 with argument 1 (spin attack); also true for an enemy in its state 512.
    */
   private boolean isSpecialAttackOrEnemyComboHit() {
      if (player.getAnim() == 226
         || player.getAnim() == 227
         || player.getAnim() == 228
         || player.getAnim() == 230
         || player.getAnim() == 231
         || player.getAnim() == 232
         || player.getAnim() == 233
         || player.state == 10 && player.stateArg == 1
         || this.type == TYPE_ENEMY && this.state == ENEMY_STATE_COMBO_HIT) {
             return true;
         } else {
             return false;
         }
   }

   /** Lets a spinning player that faces this actor and is in range hit it. Inlined by the original's optimizer. */
   private boolean tryPlayerSpinAttack() {
      if (player.state == 10 && player.stateArg == 1 && isFacingToward(player, this)) {
         ((Actor) player).getWorldAFrameBounds(scratchInts);
         this.writeWorldBoundsToScratch(SCRATCH_BOX_B);
         if (this.isInSpinAttackRange()) {
            this.onActorInteraction(player, HIT_SPIN_ATTACK);
            return true;
         }
      }

      return false;
   }

   /** Whether {@code actor} faces toward {@code other}. Inlined by the original's optimizer. */
   private static boolean isFacingToward(Actor actor, Actor other) {
      return (actor.drawFlags & DRAW_FLIP_X) != 0 && other.xFixed < actor.xFixed || (actor.drawFlags & DRAW_FLIP_X) == 0 && other.xFixed > actor.xFixed;
   }

   /** Whether the player is close enough, and in front, to hit this actor. Inlined by the original's optimizer. */
   private boolean isInSpinAttackRange() {
      boolean facingRight = (player.drawFlags & DRAW_FLIP_X) == 0;
      if ((this.flags & FLAG_ATTACK_TARGET) != 0) {
         if (GameLib.abs(this.yFixed - player.yFixed) > 12288) {
            return false;
         }

         if (facingRight) {
            if (this.xFixed < player.xFixed) {
               return false;
            }
         } else if (this.xFixed > player.xFixed) {
            return false;
         }

         if (approxDistance(player.xFixed - this.xFixed, player.yFixed - this.yFixed) > 16384) {
            return false;
         }
      }

      return true;
   }

   /**
    * Type TYPE_ENEMY: patrolling enemy. First trades hits with the player (the enemy is hurt if
    * the player attacks or moves fast, otherwise the player is hurt), then runs the
    * ENEMY_STATE_* machine: patrol between params[4] and params[5], turn at the ends, wind up
    * and charge when the player is ahead inside its region params[0..3], and the hit, knockback
    * and death states. params[8..15, 22..24] hold its animation ids and params[18] its
    * remaining hits.
    */
   private void updatePatrollingEnemy() {
      // PORT (stages125, docs/STAGES125.md): a 240x320 stage's robots and birds run port code made after that build's
      if (unleashed.stages125.Stages125.playing(Game.levelIndex) && this.params[ENEMY_ANIM_WALK] != 0) {
         this.stages125UpdateEnemy();
         return;
      }
      boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;
      int startX = this.xFixed;
      this.tryPlayerSpinAttack();

      if (!this.isSpecialAttackOrEnemyComboHit() && movingActorsOverlap(this, player) && this.state != ENEMY_STATE_KNOCKED_OUT && this.state != ENEMY_STATE_DYING && this.state != ENEMY_STATE_HIT) {
         if ((isPlayerAboveSpeedThreshold() || player.getAnim() == 6 || player.getAnim() == 181 || player.getAnim() == 182 || isPlayerSpecialContactAnimation()) && this.getAnim() != 72) {
            this.onActorInteraction(player, HIT_CONTACT);
         } else if (player.getAnim() != 180) {
            this.stages125TurnPlayerToMe();
            player.onActorInteraction(this, HIT_CONTACT);
         }
      }

      switch(this.state) {
          case ENEMY_STATE_INIT:
              this.state = ENEMY_STATE_PATROL;
              if (this.params[ENEMY_BIG] > 0) {
                  Game.stopPrimarySound(0);
                  Game.releasePrimarySound(0);
                  Game.playGameSound(0, 4, true);
                  return;
              }
              break;
          case ENEMY_STATE_PATROL:
              this.setAnim(this.params[ENEMY_ANIM_WALK], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
              this.flags |= FLAG_ATTACK_TARGET;
              if (facingRight) {
                  this.velX = 512;
              } else {
                  this.velX = -512;
              }
              if (actorOverlapsRect(player, this.params) && (player.xFixed - startX < 0 && !facingRight || player.xFixed - startX > 0 && facingRight) && Math.abs(player.xFixed - startX) <= 20480 && player.params[Player.P_HURT_COOLDOWN] <= 0 && this.xFixed < this.params[BOX_RIGHT] && this.xFixed > this.params[BOX_LEFT]) {
                  this.setAnim(this.params[ENEMY_ANIM_WINDUP], 0);
                  this.state = ENEMY_STATE_WINDUP;
                  return;
              }
              int nextX;
              if ((nextX = startX + this.velX) > this.params[ENEMY_PATROL_RIGHT] && facingRight || nextX < this.params[ENEMY_PATROL_LEFT] && !facingRight) {
                  this.setAnim(this.params[ENEMY_ANIM_TURN], 0);
                  this.state = ENEMY_STATE_TURN;
                  return;
              }
              this.xFixed += this.velX;
              return;
          case ENEMY_STATE_TURN:
              if (this.getClampedAFrame() < this.getAFrameCount() - 1) {
                  return;
              }
              if (facingRight) {
                  this.velX = -512;
                  this.setFacingFlipped(true);
              } else {
                  this.velX = 512;
                  this.setFacingFlipped(false);
              }
              if (this.yFixed != this.params[ENEMY_HOME_Y]) {
                  this.velX = this.params[ENEMY_CHARGE_START_X] - this.xFixed >> 4;
                  this.velY = this.params[ENEMY_HOME_Y] - this.yFixed >> 4;
                  this.setAnim(this.params[ENEMY_ANIM_WALK], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  this.state = ENEMY_STATE_RETURN_HOME;
                  return;
              }
              this.state = ENEMY_STATE_PATROL;
              return;
          case ENEMY_STATE_WINDUP:
              if (this.getClampedAFrame() < this.getAFrameCount() - 1) {
                  return;
              }
              this.setAnim(this.params[ENEMY_ANIM_CHARGE], ANIM_ONCE | ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
              this.state = ENEMY_STATE_CHARGE;
              this.params[ENEMY_CHARGE_START_X] = this.xFixed;
              return;
          case ENEMY_STATE_CHARGE:
              if (Math.abs(this.xFixed - this.params[ENEMY_CHARGE_START_X]) < 20480 && this.getAnim() != 72 || !this.animationCompleted && this.getAnim() == 72) {
                  if (facingRight) {
                      this.velX = 1536;
                  } else {
                      this.velX = -1536;
                  }
                  int chargeNextX;
                  if ((chargeNextX = startX + this.velX) > this.params[BOX_RIGHT] || chargeNextX < this.params[BOX_LEFT]) {
                      this.velX = 0;
                      this.state = ENEMY_STATE_PATROL;
                      return;
                  }
                  this.xFixed += this.velX;
                  return;
              }
              this.state = ENEMY_STATE_PATROL;
              return;
          case ENEMY_STATE_KNOCKED_OUT:
              this.xFixed += this.velX;
              this.yFixed -= this.velY;
              if (this.animationCompleted) {
                  Game.scoredEnemyDefeatCount++;
                  this.setAnim(this.params[ENEMY_ANIM_DEATH], 0);
                  this.state = ENEMY_STATE_DYING;
                  return;
              }
              break;
          case ENEMY_STATE_DYING:
              if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
                  if (this.params[ENEMY_BIG] > 0) {
                      Game.stopPrimarySound(0);
                      Game.releasePrimarySound(0);
                      Game.ensureLevelMusic();
                  }
                  Game.removeActorPermanently(this);
                  return;
              }
              break;
          case ENEMY_STATE_RETURN_HOME:
              if (GameLib.abs(this.yFixed - this.params[ENEMY_HOME_Y]) <= GameLib.abs(this.velY)) {
                  this.xFixed = this.params[ENEMY_CHARGE_START_X];
                  this.yFixed = this.params[ENEMY_HOME_Y];
                  this.state = ENEMY_STATE_PATROL;
                  return;
              }
              this.xFixed += this.velX;
              this.yFixed += this.velY;
              return;
          case 128: // never entered: no code sets this state
              if (this.animationCompleted) {
                  this.setAnim(this.params[ENEMY_ANIM_TURN], 0);
                  this.state = ENEMY_STATE_TURN;
                  return;
              }
              break;
          case ENEMY_STATE_HIT:
              if (this.params[ENEMY_ANIM_HIT] != 10 && this.params[ENEMY_ANIM_HIT] != 8) {
                  this.xFixed += this.velX;
                  this.yFixed -= this.velY;
              }
              if (this.animationCompleted) {
                  if (this.params[ENEMY_ANIM_HIT] == 10 || this.params[ENEMY_ANIM_HIT] == 8) {
                      if (this.params[ENEMY_ANIM_HIT] == 10) {
                          this.params[ENEMY_ANIM_HIT] = 9;
                      } else if (this.params[ENEMY_ANIM_HIT] == 8) {
                          this.params[ENEMY_ANIM_HIT] = 7;
                      }
                      this.setAnim(this.params[ENEMY_ANIM_HIT], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                      return;
                  }
                  this.flags |= FLAG_ATTACK_TARGET;
                  if (this.params[ENEMY_HITS_LEFT] < 1) {
                      this.setAnim(this.params[ENEMY_ANIM_DEATH], 0);
                      this.state = ENEMY_STATE_DYING;
                      this.params[ENEMY_HITS_LEFT] = 0;
                      return;
                  }
                  if (player.xFixed < this.xFixed && facingRight || player.xFixed > this.xFixed && !facingRight) {
                      this.setAnim(this.params[ENEMY_ANIM_TURN], 0);
                      this.state = ENEMY_STATE_TURN;
                      return;
                  }
                  this.state = ENEMY_STATE_PATROL;
                  return;
              }
              break;
          case ENEMY_STATE_COMBO_HIT:
              boolean pushingBack = false;
              if (this.getAnim() == this.params[ENEMY_ANIM_COMBO_C] && this.getClampedAFrame() >= 10) {
                  pushingBack = true;
                  if (this.xFixed > player.xFixed) {
                      this.velX = 2048;
                  } else {
                      this.velX = -2048;
                  }
                  this.xFixed += this.velX;
                  Game.startCameraShake(3, 2, 5);
              }
              this.flags |= FLAG_ATTACK_TARGET;
              if (this.animationCompleted) {
                  if (this.params[ENEMY_BIG] <= 0 && pushingBack || this.params[ENEMY_HITS_LEFT] < 1) {
                      this.params[ENEMY_HITS_LEFT] = 0;
                      Game.scoredEnemyDefeatCount++;
                      this.setAnim(this.params[ENEMY_ANIM_DEATH], 0);
                      this.state = ENEMY_STATE_DYING;
                      return;
                  }
                  this.state = ENEMY_STATE_PATROL;
                  return;
              }
              break;
          case 2048: // never entered: no code sets this state
              if (this.animationCompleted) {
                  this.state = ENEMY_STATE_PATROL;
              }
          }
   }

   /**
    * Type TYPE_COLLECTIBLE. State 1 picks the reward (params[1], REWARD_*) from the variant;
    * state 2 is collectable: scattered rings (params[2] = 1) bounce under gravity and vanish
    * after the player's ring lifetime (player.params[22]), and rings are pulled toward a player
    * with a ring magnet (params[6], range player.params[21]); state 4 plays the collected
    * animation; state 8 is a HUD pickup icon flying to the top of the screen.
    */
   private void updateCollectibleState() {
      if (this.params[COLLECTIBLE_SCATTERED] == 1) {
         this.params[COLLECTIBLE_AGE] += GameLib.frameDeltaMs;
      }

      switch(this.state) {
          case 1:
              this.setAnim(this.params[COLLECTIBLE_VARIANT], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
              // PORT (stages125, docs/STAGES125.md): on a 240x320 stage every item but a ring is a solid box
              // (stood on, walked into) as that build makes it
              if (unleashed.stages125.Stages125.scalesPlayer() && this.params[COLLECTIBLE_VARIANT] != 8) {
                 this.flags |= FLAG_ANY_CONTACT_SIDE;
              }
              switch(this.params[COLLECTIBLE_VARIANT]) {
                  case 8:
                      this.params[COLLECTIBLE_REWARD] = REWARD_RING;
                      this.state = 2;
                      break;
                  case 3:
                      this.params[COLLECTIBLE_REWARD] = REWARD_BOOST;
                      this.state = 2;
                      break;
                  case 6:
                      this.params[COLLECTIBLE_REWARD] = REWARD_SHIELD;
                      this.state = 2;
                      break;
                  case 0:
                      this.params[COLLECTIBLE_REWARD] = REWARD_RING_BUNDLE;
                      this.state = 2;
                      break;
                  case 13:
                      this.params[COLLECTIBLE_REWARD] = REWARD_EXTRA_LIFE;
                      this.state = 2;
                      break;
                  case 10:
                      this.params[COLLECTIBLE_REWARD] = REWARD_TIMED_PROTECTION;
                      this.state = 2;
                      break;
                  case 2:
                  case 5:
                  case 12:
                  case 15:
                  case 16:
                      this.state = 8;
                  default:
                      return;
              }
              break;
          case 2:
              this.updateBoundingBoxFromRect(0);
              if (this.params[COLLECTIBLE_SCATTERED] == 1) {
                  // PORT (stages125): a scattered ring's speeds are the 240x320 build's pixels there: it moves 4/5 of them
                  boolean s125 = unleashed.stages125.Stages125.scalesPlayer();
                  this.xFixed += s125 ? unleashed.stages125.Stages125.toGame(this.velX) : this.velX;
                  this.yFixed += s125 ? unleashed.stages125.Stages125.toGame(this.velY) : this.velY;
                  this.velY += this.params[COLLECTIBLE_GRAVITY];
                  this.velX -= (this.velX >> 4);
                  this.tryAttachToPath();
                  this.sampleTileCollisions();
                  this.resolveTileCollisions();
                  if (this.params[COLLECTIBLE_AGE] < 8 * GameLib.frameDeltaMs) {
                      return;
                  }
                  if (this.params[COLLECTIBLE_AGE] >= player.params[Player.P_SCATTERED_RING_LIFETIME]) {
                      Game.removeActorPermanently(this);
                      return;
                  }
              }
              if (this.params[COLLECTIBLE_REWARD] == REWARD_RING) {
                  // PORT (stages125): on a 240x320 stage these distances are that build's pixels (4/5 of a game one)
                  boolean s125 = unleashed.stages125.Stages125.scalesPlayer();
                  int attract = s125 ? unleashed.stages125.Stages125.toGame(player.params[Player.P_RING_ATTRACT_RANGE]) : player.params[Player.P_RING_ATTRACT_RANGE];
                  int snap = s125 ? 2048 : 2560;
                  if (GameLib.abs(player.xFixed - this.xFixed) < attract && GameLib.abs(player.yFixed - this.yFixed) < attract) {
                      this.params[COLLECTIBLE_ATTRACTED] = 1;
                  }
                  if (this.params[COLLECTIBLE_ATTRACTED] == 1) {
                      int stepX = GameLib.abs(player.xFixed - this.xFixed) / 3;
                      int stepY = GameLib.abs(player.yFixed - this.yFixed) / 3;
                      if (GameLib.abs(player.xFixed - this.xFixed) < snap || GameLib.abs(player.yFixed - this.yFixed) < snap) {
                          stepX = GameLib.abs(player.xFixed - this.xFixed);
                          stepY = GameLib.abs(player.yFixed - this.yFixed);
                      }
                      if (player.xFixed < this.xFixed) {
                          stepX = -stepX;
                      }
                      if (player.yFixed < this.yFixed) {
                          stepY = -stepY;
                      }
                      this.xFixed += stepX;
                      this.yFixed += stepY;
                  }
              }
              // PORT (stages125): there a touch takes only rings; an item (a solid box) opens to a ball or a fast player
              if ((this.params[COLLECTIBLE_REWARD] == REWARD_RING && unleashed.stages125.Stages125.scalesPlayer() ? this.stages125RingTouched() : movingActorsOverlap(player, this))
                    && (this.params[COLLECTIBLE_REWARD] == REWARD_RING || !unleashed.stages125.Stages125.scalesPlayer()
                    || player.getAnim() == 6 || isPlayerAboveSpeedThreshold())) {
                  this.onActorInteraction(player, HIT_CONTACT);
                  return;
              }
              break;
          case 4:
              if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
                  Game.removeActorPermanently(this);
                  return;
              }
              break;
          case 8:
              if (this.s125Icon) {
                  // PORT (stages125): the same steps on that build's screen, in its pixels
                  if (this.s125IconY - this.velY < 55) {
                      Game.queueTimedId(this.params[COLLECTIBLE_VARIANT], 3000);
                      Game.removeActorPermanently(this);
                      return;
                  }
                  this.s125IconX -= this.velX;
                  this.s125IconY -= this.velY;
                  this.stages125PlaceIcon();
              } else if (this.params[COLLECTIBLE_REWARD] != REWARD_RING) {
                  if (super.posY - this.velY < 55) {
                      Game.queueTimedId(this.params[COLLECTIBLE_VARIANT], 3000);
                      Game.removeActorPermanently(this);
                      return;
                  }
                  super.posX -= this.velX;
                  super.posY -= this.velY;
              }
          }
   }

   /**
    * Creates a screen-space collectible icon (state 8) at the player that flies up to the HUD
    * after an item is picked up.
    */
   private static void spawnHudPickupAnimation(short variant) {
      short[] pickupParams;
      (pickupParams = new short[3])[LP_FACING] = 0;
      pickupParams[LP_VARIANT] = variant;
      pickupParams[LP_LAYER] = 10;
      Actor pickup;
      (pickup = createDynamicActor(TYPE_COLLECTIBLE, 6, player.xFixed >> 8, player.yFixed >> 8, pickupParams)).posX = player.posX;
      pickup.posY = player.posY - 35;
      pickup.velX = pickup.posX - 10 >> 2;
      pickup.velY = pickup.posY - 55 >> 2;
      if (unleashed.stages125.Stages125.scalesPlayer()) {
         // PORT (stages125, docs/STAGES125.md): that build starts the icon 35 of its pixels above the player on its
         // screen and moves it a quarter of the way to (10, 55) of its screen each update, all in its pixels
         pickup.s125Icon = true;
         pickup.s125IconX = (player.s125JarX() >> 8) - Game.stages125CameraJX;
         pickup.s125IconY = (player.s125JarY() >> 8) - Game.stages125CameraJY - 35;
         pickup.velX = pickup.s125IconX - 10 >> 2;
         pickup.velY = pickup.s125IconY + 35 - 55 >> 2;
         pickup.stages125PlaceIcon();
      }
      pickup.params[COLLECTIBLE_SCREEN_ICON] = 1;
      pickup.activate();
   }

   /** PORT (stages125): the game screen place of a 240x320 icon (drawn on its exact pixel: Game.stages125DrawExact). */
   private void stages125PlaceIcon() {
      super.posX = Math.floorDiv(this.s125IconX * 4, 5);
      super.posY = Math.floorDiv(this.s125IconY * 4, 5) + Game.viewOffsetY;
   }

   /**
    * PORT (stages125, docs/STAGES125.md): the device pixel shift that puts a 240x320 icon on its pixel of that build's
    * screen, whose top left is its camera, from the game's scroll (sx, sy: game px).
    */
   final void stages125IconShift(int sx, int sy) {
      javax.microedition.lcdui.Graphics.nativeShiftX = this.s125IconX + Game.stages125CameraJX + Math.floorDiv(-sx * 5, 4) - Math.floorDiv(super.posX * 5, 4);
      javax.microedition.lcdui.Graphics.nativeShiftY = this.s125IconY + Game.stages125CameraJY + Math.floorDiv(-sy * 5, 4) - Math.floorDiv(super.posY * 5, 4);
   }

   /**
    * Type TYPE_LEAPING_ENEMY: waits until the player enters its region params[0..3], then jumps
    * up and falls back (state 2). A player moving fast through it defeats it; when hit
    * (params[4] = 1) it plays its defeat animation (state 4) and is removed.
    */
   private void updateLeapingEnemy() {
      switch(this.state) {
          case 1:
              this.setAnim(0, 0);
              this.updateBoundingBox();
              player.updateBoundingBox();
              if (this.bbox != null && player.bbox != null) {
                  if (isPlayerAboveSpeedThreshold()) {
                      if (movingActorsOverlap(this, player)) {
                          this.onActorInteraction(player, HIT_CONTACT);
                          return;
                      }
                  } else if (actorOverlapsRect(player, this.params)) {
                      // PORT (stages125): the 240x320 build's fish leap at 25 of its pixels per update
                      this.velY = unleashed.stages125.Stages125.scalesPlayer() ? 6400 : 5120;
                      this.velX = 0;
                      this.params[LEAPER_HIT] = 0;
                      this.state = 2;
                      return;
                  }
              }
              break;
          case 2:
              Actor self;
              // PORT (stages125, docs/STAGES125.md): on a stage checked against the 240x320 jar its speeds
              // are that build's (its pixels): moved 4/5 in game pixels, and it lands at its 6912
              boolean jar = unleashed.stages125.Stages125.scalesPlayer();
              (self = this).yFixed -= jar ? unleashed.stages125.Stages125.toGame(self.velY) : self.velY;
              self.xFixed += jar ? unleashed.stages125.Stages125.toGame(self.velX) : self.velX;
              self.velY -= 512;
              if (self.velY < 0 && self.params[LEAPER_HIT] == 1) {
                  self.setAnim(4, 0);
                  self.state = 4;
                  break;
              } else if (Math.abs(self.velY) == (jar ? 6912 : 5632) && self.params[LEAPER_HIT] == 0) {
                  self.setAnim(0, 0);
                  self.state = 1;
                  break;
              } else if (self.params[LEAPER_HIT] == 1) {
                  self.setAnim(3, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  break;
              } else if (self.velY > 0) {
                  self.setAnim(1, ANIM_KEEP_VEL_Y);
                  break;
              } else {
                  if (self.velY < 0) {
                      self.setAnim(2, ANIM_KEEP_VEL_Y);
                  }
                  return;
              }
          case 4:
              if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
                  Game.removeActorPermanently(this);
              }
          }
   }

   /**
    * Types TYPE_REGION_TRIGGER (controlsTasks false) and TYPE_REGION_TASK_TRIGGER (true). When
    * every watched actor (ids params[3..5]) is inside the region, performs action params[2]: 0
    * activates / starts, 1 deactivates / stops (the targets params[6..8] are actors, or
    * scripted tasks for the task trigger), 2 saves a checkpoint, 3 completes the level. One-
    * shot actions remove the trigger.
    */
   private void updateRegionActorTrigger(boolean controlsTasks) {
      Actor[] watched = new Actor[3];
      Actor[] targets = new Actor[3];

      for (int i = 0; i < 3; i++) {
         watched[i] = Game.findLevelActorById(this.params[i + TRIGGER_WATCHED_IDS]);
      }

      for (int j = 0; j < 3; j++) {
         targets[j] = Game.findLevelActorById(this.params[j + TRIGGER_TARGET_IDS]);
      }

      boolean allInside = false;

      for (int k = 0; k < 3; k++) {
         if (watched[k] != null) {
            if (pointInRect(watched[k].xFixed, watched[k].yFixed, this.bbox[BOX_LEFT], this.bbox[BOX_TOP], this.bbox[BOX_RIGHT], this.bbox[BOX_BOTTOM])) {
               allInside = true;
            } else {
               allInside = false;
               break;
            }
         }
      }

      if (allInside) {
         int t;
         switch (this.params[TRIGGER_ACTION]) {
            case 0:
            case 1:
               for (t = 0; t < 3; t++) {
                  if (controlsTasks) {
                     if (this.params[t + TRIGGER_TARGET_IDS] >= 0) {
                        if (this.params[TRIGGER_ACTION] == 0) {
                           Game.startLevelTask(this.params[t + TRIGGER_TARGET_IDS]);
                        } else if (this.params[TRIGGER_ACTION] == 1) {
                           Game.stopLevelTask();
                        }
                        break;
                     }
                  } else if (targets[t] != null) {
                     if (this.params[TRIGGER_ACTION] == 0) {
                        targets[t].activate();
                     } else {
                        targets[t].deactivate();
                     }
                  }
               }
               break;
            case 2:
               Game.removeActorPermanently(this);
               Game.saveCheckpointState();
               return;
            case 3:
               Game.onLevelCompleted();
         }

         if (this.params[TRIGGER_ACTION] != 1 && this.params[TRIGGER_ACTION] != 0 || controlsTasks) {
            Game.removeActorPermanently(this);
         }
      }
   }

   /**
    * Type TYPE_STATE_TRIGGER. Tests the watched actors (ids params[1..3]) with condition
    * params[0] % 10: 0/3 all destroyed, 1/4 all active, 2/5 all inactive. When it holds it
    * activates (params[0] < 10) or deactivates the target actors params[4..6] (conditions
    * 0..2), or starts / stops a scripted task (conditions 3..5).
    */
   private void updateActorStateTrigger() {
      Actor[] watched = new Actor[3];
      Actor[] targets = new Actor[3];

      for (int i = 0; i < 3; i++) {
         watched[i] = Game.findLevelActorById(this.params[i + STATE_TRIGGER_WATCHED_IDS]);
      }

      boolean conditionMet = false;
      boolean enable = this.params[STATE_TRIGGER_CONDITION] < 10;
      boolean targetsAreActors = this.params[STATE_TRIGGER_CONDITION] % 10 <= 2;
      int condition = this.params[STATE_TRIGGER_CONDITION] % 10;

      for (int j = 0; j < 3; j++) {
         if (condition == 0 || condition == 3) {
            if (this.params[j + STATE_TRIGGER_WATCHED_IDS] >= 0) {
               if (watched[j] == null || watched[j].checkDestroyed()) {
                  conditionMet = true;
               } else {
                  conditionMet = false;
                  break;
               }
            }
         } else if (condition == 4 || condition == 1) {
            if (this.params[j + STATE_TRIGGER_WATCHED_IDS] >= 0) {
               if (watched[j] != null && watched[j].isActivated()) {
                  conditionMet = true;
               } else {
                  conditionMet = false;
                  break;
               }
            }
         } else if ((condition == 5 || condition == 2) && this.params[j + STATE_TRIGGER_WATCHED_IDS] >= 0) {
            if (watched[j] != null && !watched[j].isActivated()) {
               conditionMet = true;
            } else {
               conditionMet = false;
               break;
            }
         }
      }

      if (conditionMet) {
         int k;
         if (targetsAreActors) {
            for (k = 0; k < 3; k++) {
               targets[k] = Game.findLevelActorById(this.params[k + STATE_TRIGGER_TARGET_IDS]);
               if (targets[k] != null) {
                  if (enable) {
                     targets[k].activate();
                  } else {
                     targets[k].deactivate();
                  }
               }
            }
         } else {
            for (int t = 0; t < 3; t++) {
               if (this.params[t + STATE_TRIGGER_TARGET_IDS] >= 0) {
                  if (enable) {
                     Game.startLevelTask(this.params[t + STATE_TRIGGER_TARGET_IDS]);
                     return;
                  }

                  Game.stopLevelTask();
                  return;
               }
            }
         }
      }
   }

   /**
    * Returns true if the actor counts as destroyed (hitPoints is 0 or less). Nothing lowers hitPoints from
    * 1, so this is always false for ordinary actors; triggers see removed actors as destroyed
    * because their lookup returns null. Player overrides this.
    */
   boolean checkDestroyed() {
      if (this.hitPoints <= 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Camera region: gives back the edges this region limited (CAMERA_LIMIT_* bits in params[2])
    * to the whole map. Called when the player leaves the region or it is deactivated.
    */
   public final void resetCameraBounds() {
      int limits;
      if (((limits = this.params[CAMERA_REGION_LIMITS]) & CAMERA_LIMIT_LEFT) != 0) {
         Game.cameraMinX = 0;
      }

      if ((limits & CAMERA_LIMIT_RIGHT) != 0) {
         Game.cameraMaxX = (Game.mapWidthTiles << 4) - Game.viewWidth;
      }

      if ((limits & CAMERA_LIMIT_TOP) != 0) {
         Game.cameraMinY = 0;
      }

      if ((limits & CAMERA_LIMIT_BOTTOM) != 0) {
         Game.cameraMaxY = (Game.layerHeightTiles << 4) - Game.viewHeight;
      }
      if (unleashed.stages125.Stages125.playing(Game.levelIndex)) {
         cameraSmoothingCountdown = 12; // PORT (stages125): the 240x320 build eases the camera 12 updates on new bounds
      }
      Game.stages125ForgetCameraBounds(limits); // PORT (stages125)
   }

   /**
    * Camera region: keeps actor (the player) at least 24 pixels inside the camera's left and
    * right limits, stopping it at the edge.
    */
   public final void enforceHorizontalCameraBounds(Actor actor) {
      int limits;
      if (((limits = this.params[CAMERA_REGION_LIMITS]) & CAMERA_LIMIT_LEFT) != 0 && actor.xFixed < (Game.cameraMinX << 8) + 6144) {
         actor.xFixed = (Game.cameraMinX << 8) + 6144;
         actor.velX = 0;
      }

      if ((limits & CAMERA_LIMIT_RIGHT) != 0 && actor.xFixed > (Game.cameraMaxX + Game.viewWidth << 8) - 6144) {
         actor.xFixed = (Game.cameraMaxX + Game.viewWidth << 8) - 6144;
         actor.velX = 0;
      }
   }

   /**
    * Type TYPE_CAMERA_REGION: while the player is inside the region, it becomes
    * Game.activeCameraRegionActor and limits the camera edges chosen by params[2] to the region
    * (size params[0] x params[1] pixels); on exit the limits are reset.
    */
   private void updateCameraBoundsTrigger() {
      if (this.state == 0) {
         if (this.containsPlayer()) {
            this.state = 1;
            if (Game.activeCameraRegionActor != this) {
               Game.clearActiveCameraRegion();
            }

            Game.activeCameraRegionActor = this;
            Actor region;
            int limits;
            if (((limits = (region = this).params[CAMERA_REGION_LIMITS]) & CAMERA_LIMIT_LEFT) != 0) {
               Game.cameraMinX = region.xFixed >> 8;
            }

            if ((limits & CAMERA_LIMIT_RIGHT) != 0) {
               Game.cameraMaxX = (region.xFixed >> 8) + region.params[CAMERA_REGION_WIDTH] - Game.viewWidth;
            }

            if ((limits & CAMERA_LIMIT_TOP) != 0) {
               Game.cameraMinY = region.yFixed >> 8;
            }

            if ((limits & CAMERA_LIMIT_BOTTOM) != 0) {
               Game.cameraMaxY = (region.yFixed >> 8) + region.params[CAMERA_REGION_HEIGHT] - Game.viewHeight;
            }
            if (unleashed.stages125.Stages125.playing(Game.levelIndex)) {
               cameraSmoothingCountdown = 12; // PORT (stages125): as above
               Game.stages125NoteCameraBounds(region.actorId, limits); // and the bounds in that build's pixels
            }

            return;
         }
      } else if (this.state == 1 && !this.containsPlayer()) {
         if (Game.activeCameraRegionActor == this) {
            Game.clearActiveCameraRegion();
         }

         this.resetCameraBounds();
         this.state = 0;
      }
   }

   /** Type TYPE_GENERIC: keeps playing the animation given in params[1]. */
   private void setAnimationFromParams() {
      this.setAnim(this.params[LP_VARIANT], 0);
   }

   /**
    * Type TYPE_PARALLAX_SPRITE: positions the sprite relative to the camera so it scrolls more
    * slowly than the level (horizontal factor mapHeightTiles / mapWidthTiles); params[2..3]
    * hold its pixel position.
    */
   private void updateParallaxPosition() {
      // The vertical parallax factor is 0 in the original (cameraY * 0).
      this.setAnimationFromParams();
      if (Game.cameraX * Game.mapHeightTiles / Game.mapWidthTiles > (Game.mapHeightTiles << 4) - Game.viewWidth) {
         this.xFixed = this.params[PARALLAX_HOME_X] - ((Game.mapHeightTiles << 4) - Game.viewWidth) + Game.cameraX << 8;
         this.yFixed = this.params[PARALLAX_HOME_Y] - Game.cameraY * 0 / Game.layerHeightTiles + Game.cameraY << 8;
         return;
      } else {
         this.xFixed = this.params[PARALLAX_HOME_X] - Game.cameraX * Game.mapHeightTiles / Game.mapWidthTiles + Game.cameraX << 8;
         this.yFixed = this.params[PARALLAX_HOME_Y] - Game.cameraY * 0 / Game.layerHeightTiles + Game.cameraY << 8;
      }
   }

   /**
    * Creates an always-updated, always-drawn actor at pixel position (x, y) playing animId
    * once; used for effects (TYPE_EFFECT, TYPE_HAZARD_EFFECT). extraDrawFlags are added to its
    * drawFlags (for example DRAW_FLIP_X).
    */
   public static Actor spawnAnimatedActor(int actorType, int spriteIndex, int animId, int x, int y, int layerValue, int extraDrawFlags) {
      Actor effect;
      (effect = createDynamicActor(actorType, spriteIndex, x, y, null)).layer = (byte)layerValue;
      effect.drawFlags |= DRAW_ALWAYS_DRAW | DRAW_ALWAYS_UPDATE | extraDrawFlags;
      effect.setAnim(animId, ANIM_ONCE);
      return effect;
   }

   /**
    * Moves the actor by (params[TASK_STEP_X], params[TASK_STEP_Y]) if either is non-zero. Used by
    * scripted tasks: its only caller is Game.stepLevelTask, for each task actor every update, and
    * the steps are set by the task instruction TASK_OP_SET_PARAMS.
    */
   public final void applyParamDisplacement() {
       if (this.params != null && (this.params[TASK_STEP_X] != 0 || this.params[TASK_STEP_Y] != 0)) {
           this.xFixed += this.params[TASK_STEP_X];
           this.yFixed += this.params[TASK_STEP_Y];
           this.updateBoundingBox();
       }
   }

   /**
    * Type TYPE_PROXIMITY_ANIMATED: plays animation params[1]+1 when the player touches it, then
    * holds params[1]+2 until it scrolls off screen, then resets.
    */
   private void updateProximityAnimation() {
      switch (this.state) {
         case 0:
            this.setAnim(this.params[LP_VARIANT], 0);
            if (movingActorsOverlap(this, player)) {
               this.setAnim(this.params[LP_VARIANT] + 1, ANIM_ONCE);
               this.state = 1;
               return;
            }
            break;
         case 1:
            if ((this).animationCompleted) {
               this.setAnim(this.params[LP_VARIANT] + 2, ANIM_ONCE);
               this.state = 2;
               return;
            }
            break;
         case 2:
            if (!actorOverlapsRect(this, Game.updateRect)) {
               this.setAnim(this.params[LP_VARIANT], ANIM_ONCE);
               this.state = 0;
            }
      }
   }

   /**
    * Returns the even chain link {@code target} can grab, or -1 when it is out of reach.
    * Inlined by the original's optimizer.
    */
   private int getGrabbedLinkIndex(Actor target) {
      if (target.yFixed < this.yFixed) {
         return -1;
      }

      // PORT (stages125): on a 240x320 stage the link (9 px), reach and hand sizes are that build's pixels
      boolean s125 = unleashed.stages125.Stages125.playing(Game.levelIndex);
      int linkLength = s125 ? 1843 : 2304;
      int reach = linkLength * this.params[SWING_LINK_COUNT];
      if (target.xFixed > this.xFixed + reach) {
         return -1;
      }

      if (target.xFixed < this.xFixed - reach) {
         return -1;
      }

      if (target.yFixed > this.yFixed + reach + (s125 ? 8192 : 10240)) {
         return -1;
      }

      target.writeWorldBoundsToScratch(SCRATCH_BOX_A);
      if ((super.drawFlags & DRAW_FLIP_X) != 0) {
         scratchInts[SCRATCH_BOX_A + BOX_LEFT] = target.xFixed - (s125 ? 3277 : 4096);
         scratchInts[SCRATCH_BOX_A + BOX_RIGHT] = target.xFixed;
      } else {
         scratchInts[SCRATCH_BOX_A + BOX_LEFT] = target.xFixed;
         scratchInts[SCRATCH_BOX_A + BOX_RIGHT] = target.xFixed + (s125 ? 3277 : 4096);
      }

      int length = linkLength * this.params[SWING_PLAYER_LINK];
      int angle = this.params[SWING_ANGLE] >> 8;
      int dx = length * GameLib.cos(angle) >> 8;
      int dy = length * GameLib.sin(angle) >> 8;
      if (dx > 0) {
         this.bbox[BOX_LEFT] = this.xFixed - (s125 ? 819 : 1024);
         this.bbox[BOX_RIGHT] = this.xFixed + dx + (s125 ? 819 : 1024);
      } else {
         this.bbox[BOX_LEFT] = this.xFixed + dx - (s125 ? 819 : 1024);
         this.bbox[BOX_RIGHT] = this.xFixed + (s125 ? 819 : 1024);
      }

      this.bbox[BOX_TOP] = this.yFixed;
      this.bbox[BOX_BOTTOM] = this.yFixed + dy + reach - length;
      if (!rectsOverlap(scratchInts, this.bbox)) {
         return -1;
      }

      int linkHeight = linkLength * GameLib.sin(angle) >> 8;
      int link;
      if ((link = (target.yFixed - this.yFixed) / linkHeight) < 0) {
         link = 0;
      }

      if (link > this.params[SWING_LINK_COUNT] - 2) {
         link = this.params[SWING_LINK_COUNT] - 2;
      }

      if (link < 0) {
         return -1;
      }

      return link & 65534;
   }

   /**
    * Type TYPE_SWING_CHAIN: swings the chain back and forth (angle params[6], direction
    * params[9], limits set by the player's swing animation 81). In state 0 the player (with
    * ability flag 2) grabs it when touching a link; in state 1 the player slides to the bottom
    * link and swings with it; state 2 waits a few frames before it can be grabbed again.
    */
   private void updateSwingingActor() {
      int swingFrameCount = player.sprite.getAFrameCount(81);
      // PORT (stages125): the 240x320 build's angle step and its Sonic's swing frames (17)
      int step = 2275;
      if (unleashed.stages125.Stages125.playing(Game.levelIndex)) {
         step = unleashed.stages125.Stages125.SWING_STEP;
         swingFrameCount = unleashed.stages125.Stages125.SWING_FRAMES;
      }
      if (this.params[SWING_DIRECTION] == 0) {
         this.params[SWING_ANGLE_STEP] = step;
      } else {
         this.params[SWING_ANGLE_STEP] = -step;
      }

      this.params[SWING_ANGLE] += this.params[SWING_ANGLE_STEP];
      if (this.params[SWING_ANGLE] < -step * (swingFrameCount / 2)) {
         this.params[SWING_DIRECTION] = 0;
         this.params[SWING_ANGLE] = -step * (swingFrameCount / 2);
      } else if (this.params[SWING_ANGLE] > step * (swingFrameCount / 2)) {
         this.params[SWING_DIRECTION] = 1;
         this.params[SWING_ANGLE] = step * (swingFrameCount / 2);
      }

      grab: {
         if (this.state == 0 && player.attachedActor != this && player.state != 7 && Player.hasAbilityFlag(2) && player.state != 20) {
            this.params[SWING_PLAYER_LINK] = this.params[SWING_LINK_COUNT] - 1;
            int link;
            if ((link = this.getGrabbedLinkIndex(player)) < 0) {
               break grab;
            }

            this.params[SWING_PLAYER_LINK] = link;
            player.attachedActor = this;
            this.state = 1;
            this.positionActorAtAngle(player);
            player.state = 7;
            player.setAnim(81, 0);
            this.updateAttachedPlayerFrame();
            return;
         } else {
            if (this.state == 1) {
               if (this.params[SWING_PLAYER_LINK] < this.params[SWING_LINK_COUNT] - 1) {
                  this.params[SWING_PLAYER_LINK]++;
               }

               this.positionActorAtAngle(player);
               this.updateAttachedPlayerFrame();
               return;
            }

            if (this.state == 2) {
               this.params[SWING_REGRAB_TIMER]++;
               if (this.params[SWING_REGRAB_TIMER] > 5) {
                  this.params[SWING_REGRAB_TIMER] = 0;
                  this.state = 0;
               }
            }
         }
      }
   }

   /**
    * Swing chain: shows the frame of the player's swing animation (81) that matches the chain's
    * current angle.
    */
   final void updateAttachedPlayerFrame() {
      int frameCount = player.sprite.getAFrameCount(81);
      int frame = this.params[SWING_ANGLE] / 2275 + frameCount / 2;
      if (unleashed.stages125.Stages125.playing(Game.levelIndex)) {
         // PORT (stages125): the 240x320 build's frame (of 17), shown as the matching one of this Sonic's
         int n = unleashed.stages125.Stages125.SWING_FRAMES;
         frame = ((this.params[SWING_ANGLE] / unleashed.stages125.Stages125.SWING_STEP + n / 2) * frameCount + n / 2) / n;
      }
      if (this.params[SWING_DIRECTION] == 0) {
         player.setFacingFlipped(false);
      } else {
         player.setFacingFlipped(true);
         frame = frameCount - frame;
      }

      if (frame < 0) {
         frame = 0;
      } else if (frame >= frameCount) {
         frame = frameCount - 1;
      }

      player.setAnim(81, 0);
      player.setAFrame(frame);
      if (unleashed.stages125.Stages125.scalesPlayer()) {
         player.updateBoundingBox(); // PORT (stages125): the 240x320 build's box follows the frame (the release jump starts from it)
      }
   }

   /**
    * Swing chain: puts actor at the chain link params[7] (9 pixels per link) along the chain's
    * current angle. Skipped when debug flag 0 is set.
    */
   public final void positionActorAtAngle(Actor actor) {
      if (Game.isDebugFlagSet(0)) {
          return;
      }
      int radius = this.params[SWING_PLAYER_LINK] * (unleashed.stages125.Stages125.playing(Game.levelIndex) ? 1843 : 2304); // PORT (stages125): its 9 px links
      int angle = this.params[SWING_ANGLE] >> 8;
      int offsetX = radius * GameLib.cos(angle) >> 8;
      int offsetY = radius * GameLib.sin(angle) >> 8;
      actor.xFixed = this.xFixed + offsetX;
      actor.yFixed = this.yFixed + offsetY;
   }

   /**
    * Type TYPE_MOVING_PLATFORM: waits params[5] frames, then moves params[6] (8.8 fixed point)
    * along axis params[3] (0 = x, 1 = y) at speed params[4] and back, carrying an attached
    * player. Variants 15 and 21 instead crumble once the player stands on them (state 3) and
    * break when the animation ends or they near the screen edge.
    */
   /**
    * PORT (stages125, docs/STAGES125.md): Actor.updateMovingPlatform state 3 as the 240x320 build has it
    * (read from its classes): when the crumble animation ends or the piece nears the view's side (40 of its
    * pixels: 32 game pixels), the player is let go, the burst is shown, and the piece turns into its empty
    * animation (26) and keeps updating (state 4) until it is outside the area around the view; then it
    * starts again (state 0). The 176x220 build removes it for good instead.
    */
   private void stages125Crumble() {
      if ((this).animationCompleted || this.xFixed < Game.updateRect[BOX_LEFT] + 8192 || this.xFixed > Game.updateRect[BOX_RIGHT] - 8192) {
         if (player.attachedActor == this) {
            player.attachedActor = null;
         }

         spawnAnimatedActor(TYPE_HAZARD_EFFECT, 21, 0, this.xFixed >> 8, this.yFixed >> 8, 30, 0);
         this.setAnim(26, 0);
         this.state = 4;
         super.drawFlags |= DRAW_ALWAYS_UPDATE;
      }
   }

   private void updateMovingPlatform() {
      // PORT (stages125): a crumbled piece keeps its empty animation until it comes back (240x320 build)
      if ((this).animationCompleted && !(this.state == 4 && unleashed.stages125.Stages125.playing(Game.levelIndex))) {
         switch (this.getAnim() % 3) {
            case 0:
            case 2:
               this.setAnim(this.params[PLATFORM_VARIANT], 0);
               break;
            case 1:
               this.setAnim(this.params[PLATFORM_VARIANT] + 2, 0);
         }
      }

      switch (this.state) {
         case 0:
            this.setAnim(this.params[PLATFORM_VARIANT], 0);
            this.state = 1;
            if (unleashed.stages125.Stages125.playing(Game.levelIndex)) { // PORT (stages125): as the 240x320 build
               super.drawFlags &= ~DRAW_ALWAYS_UPDATE;
            }
            break;
         case 1:
            if (this.params[PLATFORM_VARIANT] == 15 || this.params[PLATFORM_VARIANT] == 21) {
               if (player.attachedActor == this) {
                  this.setAnim(16, 0);
                  this.state = 3;
                  this.params[PLATFORM_WAIT_COUNTER] = 0;
               }
            } else {
               this.params[PLATFORM_WAIT_COUNTER]++;
               if (this.params[PLATFORM_WAIT_COUNTER] > this.params[PLATFORM_WAIT]) {
                  this.state = 2;
                  this.params[PLATFORM_WAIT_COUNTER] = 0;
               }
            }

            this.velX = this.velY = 0;
            break;
         case 2:
            if (this.params[PLATFORM_AXIS] == 0) {
               this.velY = 0;
               int oldX = this.xFixed;
               if (Math.abs(Math.abs(this.xFixed - this.params[PLATFORM_START_X]) - Math.abs(this.params[PLATFORM_TRAVEL])) <= this.params[PLATFORM_SPEED]) {
                  this.state = 1;
                  this.xFixed = this.params[PLATFORM_START_X] + this.params[PLATFORM_TRAVEL];
                  this.params[PLATFORM_START_X] = this.xFixed;
                  this.params[PLATFORM_TRAVEL] = -this.params[PLATFORM_TRAVEL];
               } else {
                  this.xFixed += (this.params[PLATFORM_TRAVEL] > 0 ? this.params[PLATFORM_SPEED] : -this.params[PLATFORM_SPEED]);
               }

               this.velX = this.xFixed - oldX;
            } else if (this.params[PLATFORM_AXIS] == 1) {
               this.velX = 0;
               int oldY = this.yFixed;
               if (Math.abs(Math.abs(this.yFixed - this.params[PLATFORM_START_Y]) - Math.abs(this.params[PLATFORM_TRAVEL])) <= this.params[PLATFORM_SPEED]) {
                  this.state = 1;
                  this.yFixed = this.params[PLATFORM_START_Y] + this.params[PLATFORM_TRAVEL];
                  this.params[PLATFORM_START_Y] = this.yFixed;
                  this.params[PLATFORM_TRAVEL] = -this.params[PLATFORM_TRAVEL];
               } else {
                  this.yFixed += (this.params[PLATFORM_TRAVEL] > 0 ? this.params[PLATFORM_SPEED] : -this.params[PLATFORM_SPEED]);
               }

               this.velY = this.yFixed - oldY;
            }
            break;
         case 3:
            // PORT (stages125, docs/STAGES125.md): a 240x320 stage's pieces crumble as that build's do
            if (unleashed.stages125.Stages125.playing(Game.levelIndex)) {
               this.stages125Crumble();
               break;
            }
            if ((this).animationCompleted || this.xFixed < Game.updateRect[BOX_LEFT] + 16640 || this.xFixed > Game.updateRect[BOX_RIGHT] - 16640) {
               if (player.attachedActor == this) {
                  player.attachedActor = null;
               }

               spawnAnimatedActor(TYPE_HAZARD_EFFECT, 21, 0, this.xFixed >> 8, this.yFixed >> 8, 30, 0);
               Game.removeActorPermanently(this);
            }
            break;
         case 4: // PORT (stages125): only reached on a 240x320 stage (stages125Crumble)
            if (!pointInRect(this.xFixed, this.yFixed, Game.nearRect)) {
               this.state = 0;
            }
      }

      if (player.attachedActor == this) {
         player.xFixed += this.velX;
         player.yFixed += this.velY;
         player.updateBoundingBox();
      }
   }

   /**
    * Type TYPE_LIFT: when the player touches it, locks the controls and holds the player on it
    * (state 4). Each state-4 update moves both up by 8 pixels (only while there is no
    * bossActor), refills the player's air (params[20]) and counts params[3] up; it ends when
    * params[3] / 2 reaches params[0] (about 2 * params[0] updates) or an up key is pressed.
    * Then it disappears and returns to its start position (states 8 and 16). The countdown is
    * drawn by drawActor.
    */
   private void updateLiftingActor() {
      switch (this.state) {
         case 1:
            this.setAnim(1, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
            this.state = 2;
            return;
         case 2:
            if (movingActorsOverlap(player, this) || player.attachedActor == this) {
               this.state = 4;
               player.attachedActor = this;
               player.state = 3;
               Player.blockInputKeys(293872, -1);
               player.velX = 0;
               player.velY = 0;
               player.xFixed = this.xFixed;
               player.yFixed = this.yFixed + 4608;
               player.setAnim(160, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
               return;
            }
            break;
         case 4:
            if (bossActor == null) {
               this.yFixed -= 2048;
               player.yFixed -= 2048;
            }

            this.params[LIFT_RIDE_COUNTER]++;
            player.params[Player.P_AIR_LEFT] = 20000;
            if (this.params[LIFT_RIDE_COUNTER] / 2 >= this.params[LIFT_DURATION] || Game.isKeyMaskActive(KEYS_UP, true)) {
               this.setAnim(2, 0);
               this.state = 8;
               Player.clearInputBlock();
               player.attachedActor = null;
               return;
            }
            break;
         case 8:
            if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
               super.drawFlags |= DRAW_HIDDEN;
            }

            if (this.stateFrameCounter++ > 20) {
               super.drawFlags &= ~DRAW_HIDDEN;
               this.stateFrameCounter = 0;
               this.setAnim(0, 0);
               this.state = 16;
               this.xFixed = this.params[LIFT_HOME_X];
               this.yFixed = this.params[LIFT_HOME_Y];
               return;
            }
            break;
         case 16:
            if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
               this.setAnim(1, 0);
               this.state = 2;
               this.params[LIFT_RIDE_COUNTER] = 0;
            }
      }
   }

   /**
    * Tether (playerLinkActor): latches onto anchor, an actor with FLAG_HOOK_POINT. It then
    * pulls the player to the anchor (state 3), or for a swing chain hands the player over to
    * the chain (state 4). The tether's angle (params[3]) is copied to the player.
    */
   private void attachPlayerLinkToActor(Actor anchor) {
      this.state = 3;
      if (anchor.type == TYPE_SWING_CHAIN) {
         this.state = 4;
         this.attachedActor = anchor;
      }

      player.setPlayerState(5, 0);
      player.setAnim(175, 0);
      this.velX = this.velY = 0;
      this.xFixed = anchor.xFixed;
      this.yFixed = anchor.yFixed;
      player.yFixed = player.yFixed + -7168;
      player.xFixed = player.xFixed + (((super.drawFlags & DRAW_FLIP_X) == 0 ? 1 : -1) * 10 << 8);
      this.setAnim(10, 0);
      player.params[Player.P_LAUNCH_ANGLE] = this.params[LINK_ANGLE];
   }

   /**
    * Type TYPE_PLAYER_LINK, the player's tether: state 1 flies out (hitActor is the actor it
    * touched this frame, from collideWithLinkedActors) until it hits something or the screen
    * edge; state 2 flies back to the player; states 3 and 4 pull the player to a hook point
    * (d()); state 0 is hidden.
    */
   private void updatePlayerLinkActor(Actor hitActor) {
      boolean reverse = false;
      switch (this.state) {
         case 0:
            this.setAnim(0, 0);
            super.drawFlags |= DRAW_HIDDEN;
            return;
         case 1:
            if (hitActor != null) {
               if ((hitActor.flags & FLAG_HOOK_POINT) != 0) {
                  this.attachPlayerLinkToActor(hitActor);
                  return;
               }

               if (hitActor.type == 47) {
                  if (this.velX > 0) {
                     this.xFixed = hitActor.bbox[BOX_LEFT];
                  } else {
                     this.xFixed = hitActor.bbox[BOX_RIGHT];
                  }
               } else if (this.velX > 0) {
                  this.xFixed = hitActor.xFixed + hitActor.bbox[BOX_LEFT];
               } else {
                  this.xFixed = hitActor.xFixed + hitActor.bbox[BOX_RIGHT];
               }

               reverse = true;
            }

            if (this.velX == 0 && this.velY == 0
               || this.velX > 0 && this.xFixed + this.bbox[BOX_RIGHT] + this.velX >= Game.updateRect[BOX_RIGHT]
               || this.velX < 0 && this.xFixed + this.bbox[BOX_LEFT] + this.velX <= Game.updateRect[BOX_LEFT]) {
               reverse = true;
            }

            if (reverse) {
               this.velX = -this.velX;
               this.velY = -this.velY;
               this.state = 2;
               super.drawFlags &= ~DRAW_MOVE_WITH_ANIM;
               return;
            } else if (this.velY == 0) {
               this.adjustFacingRelativeVelocityX(4096, false, true, NO_SPEED_LIMIT);
               return;
            } else {
               if (this.velX == 0) {
                  this.adjustVerticalVelocityMagnitude(-4096, true, NO_SPEED_LIMIT);
                  return;
               }

               int angleStepX = 4096 * GameLib.sin(this.params[LINK_ANGLE]) >> 8;
               int angleStepY = 4096 * GameLib.cos(this.params[LINK_ANGLE]) >> 8;
               this.adjustFacingRelativeVelocityX(Math.abs(angleStepX), false, true, NO_SPEED_LIMIT);
               this.adjustVerticalVelocityMagnitude(-Math.abs(angleStepY), true, NO_SPEED_LIMIT);
               return;
            }
         case 2:
            if (hitActor != null && (hitActor.flags & FLAG_HOOK_POINT) != 0) {
               this.attachPlayerLinkToActor(hitActor);
               return;
            } else {
               if (this.moveTowardPosition(player.xFixed, player.yFixed, this.velX)) {
                  this.state = 0;
                  super.drawFlags |= DRAW_HIDDEN;
                  return;
               }

               this.adjustFacingRelativeVelocityX(4096, true, true, NO_SPEED_LIMIT);
               return;
            }
         case 3:
            this.setAnim(10, 0);
            this.velX = this.velY = 0;
            if (player.moveTowardPosition(this.xFixed, this.yFixed, player.velX)) {
               this.state = 0;
               super.drawFlags |= DRAW_HIDDEN;
               player.setAnim(176, ANIM_ONCE);
               return;
            }

            player.adjustFacingRelativeVelocityX(896, true, true, 3360);
            return;
         case 4:
            this.setAnim(10, 0);
            this.velX = this.velY = 0;
            if (player.moveTowardPosition(this.xFixed, this.yFixed, player.velX)) {
               if (approxDistance(player.xFixed - this.xFixed, player.yFixed - this.yFixed) <= 13516) {
                  this.attachedActor.params[SWING_PLAYER_LINK] = 0;
                  player.attachedActor = this.attachedActor;
                  this.attachedActor.state = 1;
                  this.attachedActor.positionActorAtAngle(player);
                  this.attachedActor.params[SWING_DIRECTION] = (player.drawFlags & DRAW_FLIP_X) == 0 ? 0 : 1;
                  this.attachedActor.params[SWING_ANGLE] = ((player.drawFlags & DRAW_FLIP_X) == 0 ? -1 : 1) * (Math.abs(this.params[LINK_ANGLE]) % GameLib.ANGLE_90);
                  this.attachedActor.params[SWING_ANGLE] <<= 8;
                  player.state = 7;
                  player.setAnim(81, 0);
                  this.attachedActor.updateAttachedPlayerFrame();
                  this.state = 0;
                  super.drawFlags |= DRAW_HIDDEN;
                  this.attachedActor = null;
                  return;
               }
            } else {
               player.adjustFacingRelativeVelocityX(896, true, true, 3360);
            }
      }
   }

   /**
    * Maps a tether angle to a row of the rope drawing tables (playerLinkStartOffsets etc.): 0
    * for straight up/down, larger as it tilts toward horizontal.
    */
   static int getLinkAngleIndex(int angle) {
      int absAngle = Math.abs(angle);
      if (angle > GameLib.ANGLE_90) {
         absAngle = GameLib.ANGLE_180 - absAngle;
      }

      int twelfths;
      return (twelfths = absAngle * 12 / GameLib.ANGLE_90) / 2 + twelfths % 2;
   }

   /**
    * Type TYPE_ENCOUNTER_ZONE, an enemy-wave controller: while the player is in the zone
    * (params[0..3]) it counts the enemies of this zone (enemy params[16] == actorId) for the
    * scoreboard, then activates the inactive enemies of the current wave (enemy params[17] ==
    * params[4]) one by one with an appear animation. When all waves (up to params[5]) are done
    * it fades out its scoreboard and removes itself.
    */
   private void updateEncounterZone() {
      if (actorOverlapsRect(player, this.params)) {
         this.params[ZONE_ENEMY_COUNT] = 0;

         for (int i = 0; i < Game.levelActorCount; i++) {
            Actor enemy;
            if ((enemy = Game.levelActors[i]).type == TYPE_ENEMY && enemy.params[ENEMY_GROUP] == this.actorId) {
               this.params[ZONE_ENEMY_COUNT]++;
            }
         }
      }

      switch (this.state) {
         case 0:
            this.setAnim(0, 0);
            if (actorOverlapsRect(player, this.params)) {
               this.params[ZONE_SCOREBOARD_SHOWN] = 1;
               this.params[ZONE_WAVE_HAS_ENEMIES] = 0;
               if (this.params[ZONE_BANNER_Y] != 100 && this.params[ZONE_BANNER_ON] == 1) {
                  return;
               }

               for (int j = 0; j < Game.levelActorCount; j++) {
                  Actor candidate;
                  if ((candidate = Game.levelActors[j]).type == TYPE_ENEMY && candidate.params[ENEMY_GROUP] == this.actorId && candidate.params[ENEMY_WAVE] == this.params[ZONE_WAVE]) {
                     if (candidate.params[ENEMY_WAVE] == this.params[ZONE_WAVE]) {
                        this.params[ZONE_WAVE_HAS_ENEMIES] = 1;
                     }

                     if (!candidate.isActivated()) {
                        if (candidate.params[ENEMY_BIG] > 0 && this.params[ZONE_BANNER_ON] == 0) {
                           this.params[ZONE_BANNER_ON] = 1;
                           return;
                        }

                        encounterTargetActor = candidate;
                        this.xFixed = encounterTargetActor.xFixed;
                        this.yFixed = encounterTargetActor.yFixed - 5120;
                        this.setAnim(0, 0);
                        this.state = 1;
                        return;
                     }
                  }
               }

               if (this.params[ZONE_WAVE_HAS_ENEMIES] == 0) {
                  this.params[ZONE_WAVE]++;
               }

               if (this.params[ZONE_WAVE] > this.params[ZONE_LAST_WAVE]) {
                  this.state = 3;
                  return;
               }
            } else {
               this.params[ZONE_SCOREBOARD_SHOWN] = 0;
               return;
            }
            break;
         case 1:
            if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
               this.setAnim(1, 0);
               encounterTargetActor.activate();
               boolean enemyFacingRight = (encounterTargetActor.drawFlags & DRAW_FLIP_X) == 0;
               if (player.xFixed - encounterTargetActor.xFixed < 0 && enemyFacingRight || player.xFixed - encounterTargetActor.xFixed > 0 && !enemyFacingRight) {
                  encounterTargetActor.setAnim(encounterTargetActor.params[ENEMY_ANIM_TURN], 0);
                  encounterTargetActor.state = 2;
               }

               this.state = 2;
               return;
            }
            break;
         case 2:
            if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
               this.state = 0;
               return;
            }
            break;
         case 3:
            this.params[ZONE_BANNER_Y] -= 8;
            if (this.params[ZONE_BANNER_Y] <= 0 || this.params[ZONE_BANNER_ON] != 1) {
               Game.removeActorPermanently(this);
               encounterTargetActor = null;
               encounterZoneActor = null;
            }
      }
   }

   /**
    * The path direction that keeps this actor moving the way it faces on segment
    * {@code segment} of path {@code path}. Inlined by the original's optimizer.
    */
   private boolean getForwardForFacing(int path, int segment) {
      int orientation = getSegmentOrientationCode(path, segment);
      boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;
      switch (orientation) {
         case 2:
         case 4:
            return this.pathForward ? !facingRight : facingRight;
         case 1:
         case 3:
            if (!this.pathForward) {
               return !facingRight;
            }
         default:
            return facingRight;
      }
   }

   /**
    * Type TYPE_REGION_HAZARD: idle it only hurts on touch; when the player enters its region
    * params[0..3] it starts rolling in its facing direction (along paths if it meets one),
    * shaking the camera, and then kills the player on contact.
    */
   private void updateRegionHazard() {
      switch (this.state) {
         case 0:
            if (movingActorsOverlap(player, this)) {
               player.onActorInteraction(this, HIT_CONTACT);
            }
            break;
         case 1:
         case 2:
            if (movingActorsOverlap(player, this)) {
               player.setAnim(80, ANIM_ONCE);
               player.setPlayerState(20, 0);
               player.attachedActor = null;
            }
      }

      switch (this.state) {
         case 0:
            this.setAnim(0, 0);
            if (actorOverlapsRect(player, this.params)) {
               this.setAnim(1, 0);
               this.state = 1;
               return;
            }
            break;
         case 1:
            if ((this).animationCompleted) {
               this.setAnim(3, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
               this.state = 2;
               super.drawFlags |= DRAW_ALWAYS_DRAW;
               return;
            }
            break;
         case 2:
            if (pointInRect(this.xFixed, this.yFixed, Game.nearRect)) {
               Game.startCameraShake(1, 1, 3);
            }

            if ((super.drawFlags & DRAW_FLIP_X) != 0) {
               this.velX -= 1024;
            } else {
               this.velX += 1024;
            }

            this.velY += 768;
            if (pointInRect(this.xFixed, this.yFixed, Game.updateRect)) {
               if (this.velX > 1241) {
                  this.velX = 1241;
               } else if (this.velX < -1241) {
                  this.velX = -1241;
               }
            } else if (this.velX > 3226) {
               this.velX = 3226;
            } else if (this.velX < -3226) {
               this.velX = -3226;
            }

            if (GameLib.abs(this.velX) > 620) {
               this.setAnim(4, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
            }

            this.tryAttachToPath();
            if (this.pathIndex >= 0 && this.pathSegmentIndex >= 0) {
               this.pathForward = this.getForwardForFacing(this.pathIndex, this.pathSegmentIndex);
            }

            this.setFacingFlipped(!this.pathForward);
            this.advanceAlongPath(this.pathSpeedFixed, 0);
            if (this.pathIndex == -1) {
               this.xFixed += this.velX;
               this.yFixed += this.velY;
            }

            this.sampleTileCollisions();
            this.resolveTileCollisions();
      }
   }

   /**
    * Reaction of this actor to being touched or hit by other (usually the player); hitKind is
    * one of HIT_*. Collectibles give their reward to the player; enemies lose hits (params[18])
    * and are knocked back, stunned or defeated depending on the player's attack; breakables
    * break; the bosses lose health (params[1]); type 47 loses durability (params[12]). Player
    * overrides this with its own damage handling.
    */
   void onActorInteraction(Actor other, int hitKind) {
      switch(this.type) {
          case TYPE_COLLECTIBLE:
              Actor collectible;
              switch((collectible = this).params[COLLECTIBLE_REWARD]) {
                  case REWARD_RING:
                      collectible.setAnim(9, 0);
                      if (player.params[Player.P_RINGS] < 0) {
                          player.params[Player.P_RINGS] = 0;
                      }
                      if (collectible.uniqueId == 29999) {
                          player.params[Player.P_RINGS] = player.params[Player.P_RINGS] + Player.scatteredRingRecoveryCount;
                      } else if (collectible.uniqueId == 29998) {
                          player.params[Player.P_RINGS] = player.params[Player.P_RINGS] + 5;
                      } else {
                          player.params[Player.P_RINGS]++;
                      }
                      if (player.params[Player.P_RINGS] > 999) {
                          player.params[Player.P_RINGS] = 999;
                      }
                      player.params[Player.P_ENERGY]++;
                      if (player.params[Player.P_ENERGY] > 100) {
                          player.params[Player.P_ENERGY] = 100;
                      }
                      break;
                  case REWARD_SHIELD:
                      collectible.setAnim(7, 0);
                      spawnHudPickupAnimation((short) 16);
                      player.params[Player.P_SHIELD] = 1;
                      Game.playGameSound(1, -1, false);
                      break;
                  case REWARD_BOOST:
                      collectible.setAnim(4, 0);
                      spawnHudPickupAnimation((short) 5);
                      player.params[Player.P_ENERGY] += 30;
                      if (player.params[Player.P_ENERGY] > 100) {
                          player.params[Player.P_ENERGY] = 100;
                      }
                      break;
                  case REWARD_RING_BUNDLE:
                      collectible.setAnim(1, 0);
                      spawnHudPickupAnimation((short) 2);
                      if (player.params[Player.P_RINGS] < 0) {
                          player.params[Player.P_RINGS] = 0;
                      }
                      player.params[Player.P_RINGS] += 5;
                      if (player.params[Player.P_RINGS] > 999) {
                          player.params[Player.P_RINGS] = 999;
                      }
                      player.params[Player.P_ENERGY] += 5;
                      if (player.params[Player.P_ENERGY] > 100) {
                          player.params[Player.P_ENERGY] = 100;
                      }
                      break;
                  case REWARD_EXTRA_LIFE:
                      collectible.setAnim(14, 0);
                      spawnHudPickupAnimation((short) 15);
                      Game.stopPrimarySound(0);
                      Game.releasePrimarySound(0);
                      Game.playGameSound(0, -1, false);
                      player.params[Player.P_LIVES]++;
                      if (player.params[Player.P_LIVES] > 99) {
                          player.params[Player.P_LIVES] = 99;
                      }
                      break;
                  case REWARD_TIMED_PROTECTION:
                      if (unleashed.stages125.Stages125.scalesPlayer()) {
                          // PORT (stages125, docs/STAGES125.md): the 240x320 build's protection pose: everything but
                          // the player stops, and the player takes pose 166, still (Player.stages125ProtectionPose)
                          stages125PlayerOnly = true;
                          player.setAnim(Player.ANIM_S125_PROTECTION, 0);
                          player.drawFlags &= ~DRAW_MOVE_WITH_ANIM;
                      }
                      collectible.setAnim(11, 0);
                      spawnHudPickupAnimation((short) 12);
                      player.params[Player.P_TIMED_PROTECTION_FRAMES] = 200;
                      Game.stopPrimarySound(0);
                      Game.releasePrimarySound(0);
                      Game.playGameSound(0, -1, false);
                      break;
                  }
              collectible.state = 4;
              if (this.params[COLLECTIBLE_REWARD] != REWARD_RING) {
                  Game.scoredRewardPickupCount++;
                  if (unleashed.stages125.Stages125.scalesPlayer()) {
                      // PORT (stages125, docs/STAGES125.md): an item box opened by the player there bursts in that
                      // build's cloud (its sprite 7/4, animation 10) on its whole pixel, a layer above the box
                      Actor cloud = spawnAnimatedActor(TYPE_EFFECT, 4, 10, collectible.xFixed >> 8, collectible.yFixed >> 8, collectible.layer + 1, 0);
                      if (cloud != null) {
                          cloud.s125SetJarPosition(collectible.s125JarX() >> 8 << 8, collectible.s125JarY() >> 8 << 8);
                      }
                  }
              }
              break;
          case TYPE_ENEMY:
              if (this.state == ENEMY_STATE_KNOCKED_OUT || this.state == ENEMY_STATE_DYING || this.state == ENEMY_STATE_HIT || this.getAnim() == 72) {
                  return;
              }
              // A plain hit or a rolling hazard defeats an ordinary enemy at once.
              if (hitKind == HIT_CONTACT && !isPlayerSpecialContactAnimation() && this.params[ENEMY_BIG] <= 0 || hitKind == HIT_REGION_HAZARD) {
                  this.params[ENEMY_HITS_LEFT] = 0;
                  if (other.type == TYPE_PLAYER && other.getAnim() == 6 || hitKind == HIT_REGION_HAZARD) {
                      this.velX = 0;
                      this.velY = 0;
                      this.setAnim(this.params[ENEMY_ANIM_FLATTENED], ANIM_ONCE | ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  } else {
                      this.velX = (other.velX * 6 / 5 << 3) / 10;
                      this.velY = 1280;
                      this.setAnim(this.params[ENEMY_ANIM_KNOCKED_AWAY], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  }
              } else {
                  // Tether or power attack: knock back; a strong enough power attack defeats it.
                  if (hitKind == HIT_TETHER || isPlayerSpecialContactAnimation() || this.params[ENEMY_ANIM_WALK] == 33) {
                      if (this.xFixed > other.xFixed) {
                          this.velX = 2048;
                      } else {
                          this.velX = -2048;
                      }
                      this.velY = 0;
                      if (other.params[4] >= 3 && this.params[ENEMY_ANIM_WALK] != 33 && player.getAnim() != 197 && player.getAnim() != 199 && player.getAnim() != 200 && player.getAnim() != 201 && player.getAnim() != 202) { // TODO-SLOT: params[4] is LINK_POWER on the link actor (hitKind HIT_TETHER), Player.P_JUMP_START_ANIM on the player (power attacks)
                          this.params[ENEMY_HITS_LEFT] = 0;
                          this.velX += (this.velX * (other.params[4] - 3) >> 2); // TODO-SLOT: two kinds share this site, see above
                          this.velY = 640;
                      } else {
                          this.params[ENEMY_HITS_LEFT]--;
                      }
                      if (player.getAnim() == 197) {
                          Game.startCameraShake(3, 3, 7);
                          if (this.params[ENEMY_ANIM_HIT] == 9) {
                              this.params[ENEMY_ANIM_HIT] = 10;
                          } else if (this.params[ENEMY_ANIM_HIT] == 7) {
                              this.params[ENEMY_ANIM_HIT] = 8;
                          }
                      } else if (this.params[ENEMY_ANIM_HIT] == 10) {
                          this.params[ENEMY_ANIM_HIT] = 9;
                      } else if (this.params[ENEMY_ANIM_HIT] == 8) {
                          this.params[ENEMY_ANIM_HIT] = 7;
                      }
                      this.setAnim(this.params[ENEMY_ANIM_HIT], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  } else {
                      // Spin / combo attack: each combo animation costs one hit; push the enemy
                      // out of the player's way without entering a wall.
                      if (hitKind == HIT_SPIN_ATTACK) {
                          this.setFacingFlipped((player.drawFlags & DRAW_FLIP_X) == 0);
                          if ((this.tileCollisionFlags & ENEMY_TOUGH) != 0 && this.params[ENEMY_HITS_LEFT] >= 1) {
                              if (player.getAnim() == 230 && this.getAnim() != this.params[ENEMY_ANIM_COMBO_A]) {
                                  this.setAnim(this.params[ENEMY_ANIM_COMBO_A], ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (player.getAnim() == 231 && this.getAnim() != this.params[ENEMY_ANIM_COMBO_B]) {
                                  this.setAnim(this.params[ENEMY_ANIM_COMBO_B], ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (player.getAnim() == 232 && this.getAnim() != this.params[ENEMY_ANIM_COMBO_C]) {
                                  this.setAnim(this.params[ENEMY_ANIM_COMBO_C], ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (this.getAnim() != this.params[ENEMY_ANIM_HIT] && (player.getAnim() == 226 || player.getAnim() == 227 || player.getAnim() == 228 || player.getAnim() == 229)) {
                                  this.setAnim(this.params[ENEMY_ANIM_HIT], ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              }
                          } else if (this.params[ENEMY_HITS_LEFT] >= 1) {
                              if (player.getAnim() == 226 && this.getAnim() != 9) {
                                  this.setAnim(9, ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (player.getAnim() == 227 && this.getAnim() != 10) {
                                  this.setAnim(10, ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (player.getAnim() == 228 && this.getAnim() != 11) {
                                  this.setAnim(11, ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (player.getAnim() == 229 && this.getAnim() != 12) {
                                  this.setAnim(12, ANIM_ONCE | ANIM_KEEP_VEL_X);
                                  this.params[ENEMY_HITS_LEFT]--;
                              } else if (player.getAnim() == 232) {
                                  this.params[ENEMY_HITS_LEFT] = 0;
                              }
                          }
                          if (player.getAnim() != 226 && player.getAnim() != 227 && player.getAnim() != 228 && player.getAnim() != 229) {
                              ((Actor) player).writeWorldBoundsToScratch(SCRATCH_BOX_A);
                          }
                          if (rectsOverlapScratch(scratchInts, SCRATCH_BOX_A, scratchInts, SCRATCH_BOX_B)) {
                              int unusedZero = 0;
                              int tileRow = (this.yFixed + this.bbox[BOX_TOP] - 256) / 4096;
                              if ((player.drawFlags & DRAW_FLIP_X) != 0) {
                                  if (this.xFixed > scratchInts[SCRATCH_BOX_A + BOX_LEFT] + 256) {
                                      do {
                                          this.xFixed -= 1536;
                                      } while (Game.getCollisionTileCode((this.xFixed + this.bbox[BOX_LEFT]) / 4096, tileRow) != 1 && this.xFixed >= scratchInts[SCRATCH_BOX_A + BOX_LEFT] + 256);
                                      this.xFixed += 1536;
                                  }
                              } else if (this.xFixed < scratchInts[SCRATCH_BOX_A + BOX_RIGHT] - 256) {
                                  do {
                                      this.xFixed += 1536;
                                  } while (Game.getCollisionTileCode((this.xFixed + this.bbox[BOX_RIGHT]) / 4096, tileRow) != 1 && this.xFixed <= scratchInts[SCRATCH_BOX_A + BOX_RIGHT] - 256);
                                  this.xFixed -= 1536;
                              }
                          }
                          this.state = ENEMY_STATE_COMBO_HIT;
                          return;
                      }
                  }
              }
              if (this.params[ENEMY_HITS_LEFT] >= 1) {
                  this.state = ENEMY_STATE_HIT;
              } else {
                  this.state = ENEMY_STATE_KNOCKED_OUT;
                  this.params[ENEMY_HITS_LEFT] = 0;
              }
              if (player.getAnim() == 6) {
                  if ((player.stateArg & 2048) != 0) {
                      player.stateArg &= -2049;
                      player.velX = (-player.params[Player.P_PREV_X] + player.xFixed) / 2;
                      player.velY = -player.params[Player.P_PREV_Y] + player.yFixed;
                  }
                  if (player.velY > 0) {
                      player.velY = -player.velY;
                  }
              }
              this.spawnContactEffect(hitKind);
              Game.playGameSound(1, -1, false);
              return;
          case TYPE_LEAPING_ENEMY:
              this.velY = 3840;
              this.velX = other.velX;
              this.params[LEAPER_HIT] = 1;
              this.state = 2;
              Game.scoredEnemyDefeatCount++;
              Game.playGameSound(1, -1, false);
              return;
          case TYPE_BREAKABLE:
              if (hitKind == HIT_TETHER || hitKind == HIT_CONTACT) {
                  this.setAnim(this.params[LP_VARIANT] + 1, ANIM_ONCE);
                  Game.startCameraShake(3, 3, 7);
                  Game.unusedBreakableHitHook(300);
                  this.flags &= ~FLAG_ATTACK_TARGET;
              } else {
                  Game.startCameraShake(3, 3, 7);
                  Game.unusedBreakableHitHook(300);
              }
              this.spawnContactEffect(hitKind);
              return;
          case TYPE_INERT:
              return;
          case TYPE_LASER_BOSS:
              if (player.getAnim() == 6 && player.velY > 0) {
                  player.velY = -player.velY;
              }
              this.params[BOSS_HEALTH]--;
              this.setAnim(12, ANIM_ONCE);
              this.spawnContactEffect(hitKind);
              break;
          case TYPE_SCROLLING_BOSS:
              if (player.getAnim() == 6) {
                  label323: {
                      if (this.state == 30) {
                          if (player.velY > 0) {
                              // Bounce: falls through to the velY flip below.
                          } else {
                              break label323;
                          }
                      } else if (player.xFixed + player.bbox[BOX_LEFT] < bossAuxiliaryActor.xFixed + bossAuxiliaryActor.bbox[BOX_LEFT] || player.xFixed + player.bbox[BOX_RIGHT] > bossAuxiliaryActor.xFixed + bossAuxiliaryActor.bbox[BOX_RIGHT]) {
                          player.velX = -player.velX;
                          break label323;
                      }
                      player.velY = -player.velY;
                  }
                  this.params[BOSS_HEALTH]--;
              }
              int companionHitAnim = this.params[BOSS_HEALTH] > 3 ? 19 : 39;
              if (this.state == 30) {
                  this.setAnim(32, ANIM_ONCE);
                  return;
              }
              bossAuxiliaryActor.setAnim(companionHitAnim, ANIM_ONCE);
              return;
          case 47:
              this.params[DAMAGEABLE_DURABILITY]--;
              if (this.params[DAMAGEABLE_DURABILITY] >= 1) {
                  this.state = 16;
              } else {
                  this.state = 2;
                  this.params[DAMAGEABLE_DURABILITY] = 0;
              }
              this.spawnContactEffect(hitKind);
          }
   }

   /**
    * Spawns the hit spark effect at this actor; the spark animation depends on the kind of hit
    * (tether, power attack, laser boss, other).
    */
   private void spawnContactEffect(int hitKind) {
      int effectY = this.yFixed;
      if (this.type == 47) {
         effectY = effectY + 33280;
      }

      if (hitKind == HIT_TETHER) {
         spawnAnimatedActor(TYPE_EFFECT, 7, 5, this.xFixed >> 8, effectY >> 8, playerLinkActor.layer, playerLinkActor.drawFlags);
         return;
      } else if (isPlayerSpecialContactAnimation()) {
         spawnAnimatedActor(TYPE_EFFECT, 7, 6, this.xFixed >> 8, effectY >> 8, this.layer + 1, super.drawFlags);
         return;
      } else if (this.type == TYPE_LASER_BOSS) {
         spawnAnimatedActor(TYPE_EFFECT, 7, 7, this.xFixed >> 8, effectY >> 8, this.layer + 1, super.drawFlags);
         return;
      } else {
         spawnAnimatedActor(TYPE_EFFECT, 7, 5, this.xFixed >> 8, effectY >> 8, this.layer + 1, super.drawFlags);
      }
   }

   /**
    * Returns true if the player is in a power attack animation (197-202, or 181/182). Such
    * attacks defeat enemies outright.
    */
   private static boolean isPlayerSpecialContactAnimation() {
      if (player.getAnim() == 197
         || player.getAnim() == 198
         || player.getAnim() == 199
         || player.getAnim() == 200
         || player.getAnim() == 201
         || player.getAnim() == 202
         || player.getAnim() == 181
         || player.getAnim() == 182) {
             return true;
         } else {
             return false;
         }
   }

   /**
    * Type TYPE_RING_REWARD: when the player touches it, plays its animation and then scatters
    * 10 collectable rings (Player.scatterRingsOrUseProtection) before removing itself.
    */
   private void updateRingRewardPickup() {
      switch (this.state) {
         case 0:
            this.setAnim(3, 0);
            if (actorOriginInside(player, this)) {
               this.setAnim(4, 0);
               this.state = 1;
               return;
            }
            break;
         case 1:
            if ((this).animationCompleted) {
               Game.playGameSound(1, -1, false);
               suppressRingSpawnSoundFlag = 1;
               player.scatterRingsOrUseProtection(this.xFixed, this.yFixed, 10);
               this.state = 2;
               return;
            }
            break;
         case 2:
            Game.removeActorPermanently(this);
      }
   }

   /**
    * Type TYPE_CHECKPOINT: on first touch, saves the checkpoint (Game.saveCheckpointState) and
    * plays its activation animation; the activated look is written back into the level actor
    * record so it survives a restart.
    */
   private void updateCheckpointTrigger() {
      switch (this.state) {
         case 0:
            this.setAnim(this.params[LP_VARIANT], 0);
            if (movingActorsOverlap(this, player)) {
               this.setAnim(this.params[LP_VARIANT] + 1, ANIM_ONCE);
               this.state = 1;
               Game.saveCheckpointState();
               return;
            }
            break;
         case 1:
            if ((this).animationCompleted) {
               this.setAnim(this.params[LP_VARIANT] + 2, ANIM_ONCE);
               this.state = 2;
               Game.levelActorParams[this.dynamicSlot][Game.REC_PARAMS + LP_VARIANT] = (short)(this.params[LP_VARIANT] + 2);
               updatedDynamicSlot = this.dynamicSlot;
               return;
            }
            break;
         case 2:
            this.setAnim(2, 0);
      }
   }

   /**
    * Type TYPE_CRUSHING_PLATFORM: moves back and forth inside the rectangle params[0..3] along
    * axis params[4] (1 = x, else y) at speed params[6], carrying an attached player. If the
    * player is caught in a gap narrower than 10 pixels (x) or 30 pixels (y) between the
    * platform and the rectangle edge, the player dies.
    */
   private void updateCrushingPlatform() {
      this.updateBoundingBox();
      int[] box = new int[4];
      int moveX = this.velX;
      int moveY = this.velY;
      switch (this.state) {
         case 0:
            if (this.params[CRUSHER_AXIS] == 1) {
               this.velX = this.params[CRUSHER_SPEED];
               this.velY = 0;
            } else {
               this.velX = 0;
               this.velY = this.params[CRUSHER_SPEED];
            }

            this.setAnim(0, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
            this.state = 1;
            break;
         case 1:
            this.xFixed += this.velX;
            this.yFixed += this.velY;
            int movedX = this.xFixed;
            int movedY = this.yFixed;
            box[BOX_LEFT] = this.xFixed + this.bbox[BOX_LEFT];
            box[BOX_TOP] = this.yFixed + this.bbox[BOX_TOP];
            box[BOX_RIGHT] = this.xFixed + this.bbox[BOX_RIGHT];
            box[BOX_BOTTOM] = this.yFixed + this.bbox[BOX_BOTTOM];
            if (this.params[CRUSHER_AXIS] == 1) {
               if (box[BOX_LEFT] <= this.params[BOX_LEFT]) {
                  this.xFixed = this.params[BOX_LEFT] - this.bbox[BOX_LEFT];
                  moveX = this.velX - (movedX - this.xFixed);
                  this.velX = -this.velX;
               } else if (box[BOX_RIGHT] >= this.params[BOX_RIGHT]) {
                  this.xFixed = this.params[BOX_RIGHT] - this.bbox[BOX_RIGHT];
                  moveX = this.velX - (movedX - this.xFixed);
                  this.velX = -this.velX;
               }
            } else if (box[BOX_TOP] <= this.params[BOX_TOP]) {
               this.yFixed = this.params[BOX_TOP] - this.bbox[BOX_TOP];
               moveY = this.velY - (movedY - this.yFixed);
               this.velY = -this.velY;
            } else if (box[BOX_BOTTOM] >= this.params[BOX_BOTTOM]) {
               this.yFixed = this.params[BOX_BOTTOM] - this.bbox[BOX_BOTTOM];
               moveY = this.velY - (movedY - this.yFixed);
               this.velY = -this.velY;
            }
      }

      if (player.attachedActor == this) {
         player.xFixed += moveX;
         player.yFixed += moveY;
         player.updateBoundingBox();
      }

      // Crush check: the free space between the platform and the ends of its rectangle.
      Actor platform = this;
      int[] gapBefore = new int[4];
      int[] gapAfter = new int[4];
      if (platform.params[CRUSHER_AXIS] == 1) {
         gapBefore[BOX_LEFT] = platform.params[BOX_LEFT];
         gapBefore[BOX_TOP] = platform.params[BOX_TOP];
         gapBefore[BOX_RIGHT] = platform.xFixed + platform.bbox[BOX_LEFT];
         gapBefore[BOX_BOTTOM] = platform.params[BOX_BOTTOM];
         gapAfter[BOX_LEFT] = platform.xFixed + platform.bbox[BOX_RIGHT];
         gapAfter[BOX_TOP] = platform.params[BOX_TOP];
         gapAfter[BOX_RIGHT] = platform.params[BOX_RIGHT];
         gapAfter[BOX_BOTTOM] = platform.params[BOX_BOTTOM];
         if (pointInRect(player.xFixed, player.yFixed - 3840, gapBefore) && gapBefore[BOX_RIGHT] - gapBefore[BOX_LEFT] <= 2560
            || pointInRect(player.xFixed, player.yFixed - 3840, gapAfter) && gapAfter[BOX_RIGHT] - gapAfter[BOX_LEFT] <= 2560) {
            player.setAnim(80, ANIM_ONCE);
            Game.playGameSound(1, -1, false);
            player.setPlayerState(20, 0);
            player.attachedActor = null;
            return;
         }
      } else {
         gapBefore[BOX_LEFT] = platform.params[BOX_LEFT];
         gapBefore[BOX_TOP] = platform.params[BOX_TOP];
         gapBefore[BOX_RIGHT] = platform.params[BOX_RIGHT];
         gapBefore[BOX_BOTTOM] = platform.yFixed + platform.bbox[BOX_TOP];
         gapAfter[BOX_LEFT] = platform.params[BOX_LEFT];
         gapAfter[BOX_TOP] = platform.yFixed + platform.bbox[BOX_BOTTOM];
         gapAfter[BOX_RIGHT] = platform.params[BOX_RIGHT];
         gapAfter[BOX_BOTTOM] = platform.params[BOX_BOTTOM];
         if (actorOverlapsRect(player, gapBefore) && gapBefore[BOX_BOTTOM] - gapBefore[BOX_TOP] <= 7680 || actorOverlapsRect(player, gapAfter) && gapAfter[BOX_BOTTOM] - gapAfter[BOX_TOP] <= 7680) {
            player.setAnim(80, ANIM_ONCE);
            Game.playGameSound(1, -1, false);
            player.setPlayerState(20, 0);
            player.attachedActor = null;
         }
      }
   }

   /**
    * Scripted task helper: moves the boss to a task marker actor and makes it start state 1
    * next.
    */
   static void positionBossAtMarker(int taskActorIndex) {
      bossActor.xFixed = Game.taskActors[taskActorIndex].xFixed;
      bossActor.yFixed = Game.taskActors[taskActorIndex].yFixed;
      bossActor.state = BOSS_STATE_GOTO_PENDING;
      bossActor.params[BOSS_PENDING_STATE] = 1;
   }

   /**
    * Type TYPE_HAZARD_EMITTER: each time its animation ends it drops a TYPE_FALLING_HAZARD from
    * the top of the screen above itself (falling to its own y), then moves to the player's
    * position; it removes itself after params[0] drops.
    */
   private void updateFallingHazardEmitter() {
      switch (this.state) {
         case 0:
            this.setAnim(1, 0);
            this.state = 1;
            return;
         case 1:
            if ((this).animationCompleted) {
               if (Game.sprites[4] != null) {
                  short[] hazardParams;
                  (hazardParams = new short[1])[FALLING_HAZARD_TARGET_Y] = (short)(this.yFixed >> 8);
                  createDynamicActor(TYPE_FALLING_HAZARD, 4, this.xFixed >> 8, Game.updateRect[BOX_TOP] >> 8, hazardParams).activate();
               }

               this.params[EMITTER_DROPS_LEFT]--;
               if (this.params[EMITTER_DROPS_LEFT] > 0) {
                  this.xFixed = player.xFixed;
                  this.yFixed = player.yFixed;
                  this.state = 0;
                  return;
               } else {
                  Game.removeActorPermanently(this);
               }
            }
      }
   }

   /**
    * Type TYPE_FALLING_HAZARD: falls 24 pixels per frame until it touches the player or reaches
    * the target y in params[0], then bursts (TYPE_HAZARD_EFFECT) and removes itself. The burst
    * effect is what hurts the player.
    */
   private void updateFallingActor() {
      switch (this.state) {
         case 0:
            this.setAnim(99, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y | ANIM_KEEP_PATH_SPEED);
            this.state = 1;
            return;
         case 1:
            this.yFixed += 6144;
            if (movingActorsOverlap(this, player) || this.yFixed >= this.params[FALLING_HAZARD_TARGET_Y] << 8) {
               spawnAnimatedActor(TYPE_HAZARD_EFFECT, 21, 0, this.xFixed >> 8, this.yFixed >> 8, 30, 0);
               Game.removeActorPermanently(this);
            }
      }
   }

   /**
    * Type TYPE_PROJECTILE: hurts the player on contact. State 0 waits for its launch animation,
    * 1 flies in an arc until it hits a tile, 2 plays the impact animation, 3 flies straight
    * until it leaves the screen or hits a tile; 4 removes it.
    */
   private void updateProjectile() {
      if (movingActorsOverlap(this, player)) {
         player.onActorInteraction(this, HIT_CONTACT);
      }

      this.sampleTileCollisions();
      switch(this.state) {
          case 3:
              this.xFixed += this.velX;
              if (!pointInRect(this.xFixed, this.yFixed, Game.updateRect) || this.resolveTileCollisions()) {
                  this.state = 4;
                  return;
              }
              break;
          case 0:
              if ((this).animationCompleted) {
                  this.setAnim(9, ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
                  this.state = 1;
                  this.velY = 3840;
                  return;
              }
              break;
          case 1:
              this.xFixed += this.velX;
              this.yFixed -= this.velY;
              this.velY -= 768;
              if (this.resolveTileCollisions()) {
                  this.setAnim(10, 0);
                  this.state = 2;
                  return;
              }
              break;
          case 2:
              if ((this).animationCompleted) {
                  this.state = 4;
                  return;
              }
              break;
          case 5:
              return;
          case 4:
              Game.removeActorPermanently(this);
              break;
          }
   }


   // ---------------------------------------------------------------------------------------
   // PORT (stages125, docs/STAGES125.md, "The dragon pillar"): the 240x320 build's 3D dragon pillar
   // (record kind 107, runtime type 43: the 176x220 engine still knows the type's box and activation,
   // but has no code for it). Port code written from the behaviour notes: a box the player runs
   // through on an ordinary ramp; while he is inside, the camera holds him in the middle and the
   // pillar, drawn at his place, turns with his speed as if he ran round it (unleashed.stages125.Pillar3D
   // draws the jar's own model).

   /** A swing distance of the code (fixed point): in game units on a stage checked against the 240x320 jar (x 4/5), else as is. */
   private static int stages125SwingUnit(int v) {
      return unleashed.stages125.Stages125.scalesPlayer() ? s125(v) : v;
   }


   /** True while the player is inside a pillar's box (the camera holds him in the middle). */
   static boolean stages125InPillar;

   /** The pillar's radius in its build's pixels (the turn per pixel run). */
   private static final int PILLAR_RADIUS = 110;
   /** levelParams of a dragon pillar: width in pixels. */
   private static final int PILLAR_LP_WIDTH = 0;
   /** levelParams of a dragon pillar: height in pixels. */
   private static final int PILLAR_LP_HEIGHT = 1;
   /** levelParams of a dragon pillar: the record's p2, kept in params[PILLAR_P2]. */
   private static final int PILLAR_LP_P2 = 2;
   /** levelParams of a dragon pillar: 0 = ZhuZi.m3g, else the mirrored model (ZhuZI_Mirror.m3g). */
   private static final int PILLAR_LP_MIRROR = 3;
   /** params of a dragon pillar (its box is params[BOX_LEFT..BOX_BOTTOM], fixed point): the turn, 1/1000 degree. */
   private static final int PILLAR_TURN = 4;
   /** params of a dragon pillar: the world x (fixed point) it is drawn at, Integer.MIN_VALUE for the middle of the view. */
   private static final int PILLAR_SCREEN_X = 5;
   /** params of a dragon pillar: the record's p2 (at least 0); nothing reads it. */
   private static final int PILLAR_P2 = 7;
   /** params of a dragon pillar: the model, as PILLAR_LP_MIRROR (also sets the turn per degree drawn). */
   private static final int PILLAR_MIRROR = 8;
   /** params of a dragon pillar: the side the player entered from (1 left, 0 right, -1 not yet). */
   private static final int PILLAR_SIDE = 9;

   /** {w, h, -, mirror, layer}: params 0-3 the box (fixed point), 4 the turn (1/1000 degree), 5-6 its screen place, 7-8 p2 p3, 9 the side entered from. */
   private void stages125InitPillar(int[] levelParams) {
      this.params = new int[10];
      this.params[BOX_LEFT] = this.xFixed;
      this.params[BOX_TOP] = this.yFixed;
      this.params[BOX_RIGHT] = this.xFixed + (levelParams[PILLAR_LP_WIDTH] << 8);
      this.params[BOX_BOTTOM] = this.yFixed + (levelParams[PILLAR_LP_HEIGHT] << 8);
      this.params[PILLAR_P2] = Math.max(0, levelParams[PILLAR_LP_P2]);
      this.params[PILLAR_MIRROR] = levelParams[PILLAR_LP_MIRROR];
      this.params[PILLAR_SIDE] = -1;
      this.layer = (byte) -9; // after the tile layers, before every other actor: the player and rings stay in front
      this.state = 0;
      super.drawFlags |= DRAW_ALWAYS_UPDATE;
   }

   private void stages125UpdatePillar() {

      int r = s125(PILLAR_RADIUS << 8);
      boolean inside = pointInRect(player.xFixed, player.yFixed, this.params[BOX_LEFT], this.params[BOX_TOP], this.params[BOX_RIGHT], this.params[BOX_BOTTOM])
         || player.xFixed + player.bbox[BOX_RIGHT] >= this.params[BOX_LEFT] && player.xFixed + player.bbox[BOX_LEFT] <= this.params[BOX_RIGHT]
            && player.yFixed + player.bbox[BOX_BOTTOM] >= this.params[BOX_TOP] && player.yFixed + player.bbox[BOX_TOP] <= this.params[BOX_BOTTOM];
      this.state = inside ? 1 : 0;
      stages125InPillar = inside;
      if (inside && this.params[PILLAR_SIDE] == -1) {
         this.params[PILLAR_SIDE] = player.xFixed < (this.params[BOX_LEFT] + this.params[BOX_RIGHT]) >> 1 ? 1 : 0;
      }
      if (inside && player.xFixed > this.params[BOX_LEFT] + r && player.xFixed < this.params[BOX_RIGHT]) {
         // turns as far as the player runs round its radius: his speed (its units) over the circumference
         this.params[PILLAR_TURN] += (int) (player.velX / 256f * 360f / (6.28f * PILLAR_RADIUS) * 1000f);
         this.params[PILLAR_SCREEN_X] = Integer.MIN_VALUE; // drawn at the middle of the view
      } else {
         if (inside && (player.xFixed < this.params[BOX_LEFT] + r && this.params[PILLAR_SIDE] == 1 || player.xFixed > this.params[BOX_RIGHT] - r && this.params[PILLAR_SIDE] == 0)) {
            this.params[PILLAR_TURN] = 0;
         }
         int at = Math.min(this.xFixed, this.params[BOX_RIGHT] - r);
         if (player.xFixed > this.params[BOX_RIGHT] - r) {
            at = this.params[BOX_RIGHT] - r;
         }
         this.params[PILLAR_SCREEN_X] = at + r;
      }
   }

   private void stages125DrawPillar() {
      int viewW = Game.viewWidth, viewY = Game.viewOffsetY, viewH = Game.viewHeight;
      int baseX = this.params[PILLAR_SCREEN_X] == Integer.MIN_VALUE ? viewW >> 1 : (this.params[PILLAR_SCREEN_X] >> 8) - Entity.getScrollX(1);
      int baseY = (this.params[BOX_BOTTOM] >> 8) - (Entity.getScrollY(1) - viewY);
      float degrees = this.params[PILLAR_TURN] / 1000f * (this.params[PILLAR_MIRROR] == 0 ? 1.15f : 1.71f);
      unleashed.stages125.Pillar3D.draw(GameLib.graphics, this.params[PILLAR_MIRROR] == 0 ? 0 : 1, degrees, baseX, baseY, viewW, viewY, viewH);
   }

   // ---------------------------------------------------------------------------------------
   // PORT (stages125, docs/STAGES125.md): the 240x320 build's launchers (springs, dash panels, drums,
   // rainbow rings: record kinds 1 and 37, type 65537). Port code written from the behaviour notes in
   // docs/STAGES125.md ("Launchers"), learnt by running the 240x320 jar and reading its classes; the
   // 176x220 build's updatePlayerLauncher differs in how it finds the contact (its last collision
   // rectangle and a velocity sweep; the 240x320 build: the drawn bounds of the frame, then a snap to
   // the rectangle). Only on a 240x320 stage (Stages125.scalesPlayer).

   /** A 240x320 build distance (8.8) on its stages: in game units (x 4/5). */
   private static int s125(int v) {
      return unleashed.stages125.Stages125.toGame(v);
   }

   /** Plain box overlap, edges included (the 240x320 build's actor overlap; edges within S125_TOUCH meet). */
   private static boolean stages125Overlap(Actor a, Actor b) {
      int t = S125_TOUCH;
      return a.xFixed + a.bbox[BOX_LEFT] <= b.xFixed + b.bbox[BOX_RIGHT] + t && a.xFixed + a.bbox[BOX_RIGHT] + t >= b.xFixed + b.bbox[BOX_LEFT]
         && a.yFixed + a.bbox[BOX_TOP] <= b.yFixed + b.bbox[BOX_BOTTOM] + t && a.yFixed + a.bbox[BOX_BOTTOM] + t >= b.yFixed + b.bbox[BOX_TOP];
   }

   /** The last launcher variant that played its sound and when (updates), as the 240x320 build keeps them. */
   private static int stages125LastLaunchVariant = -1;
   private static int stages125LastLaunchTick;
   private static int stages125Ticks;

   private void stages125UpdateLauncher() {
      int variant = this.params[LAUNCHER_VARIANT];
      if (player.state == 20 || variant >= 73 && variant <= 77) {
         return; // the player is held (state 20); the plant variants do nothing
      }
      stages125Ticks++;
      if (this.params[LAUNCHER_RESET_ANIM] == 1) {
         this.setAnim(variant, 0);
         this.params[LAUNCHER_RESET_ANIM] = 0;
         this.params[LAUNCHER_ARMED] = 0;
      }
      // the box: where the current frame is drawn
      if (super.sprite != null) {
         super.sprite.getAFrameBoundsFixed(this.bbox, GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0), super.drawFlags);
      }
      int centerX = (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
      int centerY = (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
      if (stages125Overlap(player, this)) {
         if ((variant == 40 || variant == 44) && player.getAnim() == 6) {
            return; // a dash panel lets a spinning player through
         }
         if (variant == 78 && player.getAnim() == 54) {
            return; // nor does variant 78 take a player already in its launch pose
         }
         if (this.params[LAUNCHER_ARMED] == 1 && super.sprite != null) {
            int rectCount = super.sprite.getFrameRectCount(super.sprite.getAFrameFrame(GameLib.atLeastZero(this.getAnim(), 0), GameLib.atLeastZero(this.getClampedAFrame(), 0)));
            for (int rect = 0; rect < rectCount; rect++) {
               this.updateBoundingBoxFromRect(rect);
               int top = this.yFixed + this.bbox[BOX_TOP], bottom = this.yFixed + this.bbox[BOX_BOTTOM], left = this.xFixed + this.bbox[BOX_LEFT], right = this.xFixed + this.bbox[BOX_RIGHT];
               int moveX = s125(player.velX), moveY = s125(player.velY);
               // a player that would pass through the rectangle this update is caught in its middle
               if (moveY > 0 ? player.yFixed < top && player.yFixed + moveY > bottom : moveY < 0 && player.yFixed > bottom && player.yFixed + moveY < top) {
                  player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
               }
               if (moveX > 0 ? player.xFixed < left && player.xFixed + moveX > right : moveX < 0 && player.xFixed > right && player.xFixed + moveX < left) {
                  player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
               }
               if (variant == 40 || variant == 44 || variant == 16 || variant == 20 || variant == 57 || variant == 61) {
                  player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2; // dash panels and side springs take the player in
                  player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
               }
               if (variant == 2 && player.getAnim() == 6 && player.velY > 0 && player.xFixed < right && player.xFixed > left) {
                  player.yFixed = top;
               }
               if (variant == 23 && (player.getAnim() == 56 || player.getAnim() == 57 || player.getAnim() == 64 || player.getAnim() == 65)) {
                  player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                  player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
               }
               if (!actorOriginInside(player, this)) {
                  continue;
               }
               // where the player leaves from, per variant
               switch (variant) {
                  case 1:
                  case 3:
                  case 5:
                  case 7:
                     player.xFixed = this.xFixed + centerX;
                     player.yFixed = this.yFixed + centerY;
                     break;
                  case 2:
                     player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                     break;
                  case 16:
                  case 20:
                  case 40:
                  case 44:
                  case 57:
                  case 61:
                     if ((player.drawFlags & DRAW_FLIP_X) == 0 && this.params[LAUNCHER_VEL_X] < 0 || (player.drawFlags & DRAW_FLIP_X) != 0 && this.params[LAUNCHER_VEL_X] > 0) {
                        player.reverseFacing();
                     }
                     player.stages125DropUntilGroundContact();
                     if (this.params[LAUNCHER_VEL_X] > 0) {
                        player.xFixed = this.xFixed + this.bbox[BOX_RIGHT] + s125(2560);
                     } else if (this.params[LAUNCHER_VEL_X] < 0) {
                        player.xFixed = this.xFixed + this.bbox[BOX_LEFT] - s125(2560);
                     }
                     break;
                  case 17:
                  case 58:
                     player.xFixed = this.xFixed + this.bbox[BOX_RIGHT];
                     player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                     break;
                  case 18:
                  case 59:
                  case 22:
                  case 63:
                     player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                     player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                     break;
                  case 19:
                  case 60:
                     player.xFixed = this.xFixed + this.bbox[BOX_LEFT];
                     player.yFixed = this.yFixed + this.bbox[BOX_TOP];
                     break;
                  case 21:
                  case 62:
                     player.xFixed = this.xFixed + this.bbox[BOX_LEFT];
                     player.yFixed = this.yFixed + this.bbox[BOX_BOTTOM];
                     break;
                  case 23:
                  case 64:
                     player.xFixed = this.xFixed + this.bbox[BOX_RIGHT];
                     player.yFixed = this.yFixed + this.bbox[BOX_BOTTOM];
                     break;
                  default:
                     if (variant >= 32 && variant <= 39 || variant == 78) {
                        player.xFixed = this.xFixed + (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                        player.yFixed = this.yFixed + (this.bbox[BOX_TOP] + this.bbox[BOX_BOTTOM]) / 2;
                     }
               }
               // the launch: the record's speed (the 240x320 build's units, as the player's on these stages)
               player.velX = this.params[LAUNCHER_VEL_X] << 8;
               player.velY = this.params[LAUNCHER_VEL_Y] << 8;
               if (player.velY == 0) {
                  if (player.velX > 0) {
                     Game.clearKeyMask(KEYS_LEFT);
                  } else if (player.velX < 0) {
                     Game.clearKeyMask(KEYS_RIGHT);
                     unleashed.stages125.Stages125.testRightCleared(); // (desktop testing only)
                  }
               }
               if (this.params[LAUNCHER_PLAYER_STATE] == 16) {
                  int launchFlags = this.params[LAUNCHER_NO_GRAVITY] == 1 ? 256 : 0;
                  if (this.params[LAUNCHER_NO_CONTROL] == 1) {
                     launchFlags |= 192;
                  }
                  player.setPlayerState(16, launchFlags);
                  if ((player.drawFlags & DRAW_FLIP_X) != 0) {
                     player.drawFlags ^= DRAW_FLIP_X;
                  }
               } else {
                  player.setPlayerState(this.params[LAUNCHER_PLAYER_STATE], 0);
               }
               player.setAnim(this.params[LAUNCHER_PLAYER_ANIM], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
               this.setAnim(this.params[LAUNCHER_ANIM], 4096);
               this.params[LAUNCHER_ARMED] = 0;
               Player.excludedPathSegmentKey = -1;
               // the sound, but not again for a row of rainbow rings passed within 5 updates
               if (!(stages125LastLaunchVariant >= 32 && stages125LastLaunchVariant <= 39 && stages125Ticks - stages125LastLaunchTick <= 5)) {
                  Game.playGameSound(1, -1, false);
                  ExtrasHooks.onLaunched(); // PORT (extras): spring sound effect
               }
               stages125LastLaunchTick = stages125Ticks;
               stages125LastLaunchVariant = variant;
               if (player.attachedActor != null && player.attachedActor.type == TYPE_LIFT) {
                  player.attachedActor.setAnim(2, 0);
                  player.attachedActor.state = 8;
                  Player.clearInputBlock();
                  player.attachedActor = null;
               }
               break;
            }
         }
      } else {
         this.params[LAUNCHER_ARMED] = 1;
      }
      if (this.animationCompleted && this.getAnim() != variant) {
         this.setAnim(variant, 0);
      }
   }

   // ---------------------------------------------------------------------------------------
   // PORT (stages125, docs/STAGES125.md): the 240x320 build's patrolling robots and bird (record kind 4,
   // runtime type 65542, variants 13 blue robot, 19 bird, 119 shielded robot) on a 240x320 stage. Port
   // code: made after that build's behaviour (read in its classes and in the owner's UA2 port of it,
   // docs/OBJECTS-V125.md there), in game units (its pixels x 4/5), on this game's actor framework
   // (animations from the 240x320 sprite 7/4, the game's own hit reaction onActorInteraction). Only runs
   // while such a stage is played; the 176x220 code is untouched otherwise.

   /** The variants' animations in the 240x320 enemy sheet: walk, turn, wind-up, attack, defeated by a ball, exploding, defeated fast. */
   private static int[] stages125VariantAnims(int variant) {
      switch (variant) {
         case 5: return new int[] {5, 6, 7, 8, 9, 10, 27};
         case 13: return new int[] {13, 14, 15, 16, 17, 18, 28};
         case 19: return new int[] {19, 20, 21, 22, 23, 24, 25};
         case 105: return new int[] {105, 106, 107, 108, 109, 110, 111};
         case 119: return new int[] {119, 120, 123, 124, 140, 141, 142};
         default: return null;
      }
   }

   /** initTypeParams (TYPE_ENEMY): params[8..15], [22..24] for a 240x320 variant. */
   private static void stages125EnemyAnims(int[] params, int variant) {
      int[] a = stages125VariantAnims(variant);
      if (a == null) {
         return;
      }
      for (int i = 0; i < 7; i++) {
         params[ENEMY_ANIM_WALK + i] = a[i];
      }
      params[ENEMY_ANIM_HIT] = a[4];
      params[ENEMY_ANIM_COMBO_A] = params[ENEMY_ANIM_COMBO_B] = params[ENEMY_ANIM_COMBO_C] = a[4];
   }

   /** Walk 2 px a tick, charge 10 (the shielded robot 5), detection 100 px: the 240x320 build's pixels, in game pixels (x 4/5). */
   private static final int S125_WALK = 410, S125_CHARGE = 2048, S125_CHARGE_SHIELD = 1024, S125_DETECT = 20480, S125_THROWN_UP = 1024;
   /** params of TYPE_ENEMY on a 240x320 stage (a slot the 176x220 enemy leaves unused): the bird's swoop target x. */
   private static final int S125_ENEMY_SWOOP_X = 19;
   /** params of TYPE_ENEMY on a 240x320 stage (unused by the 176x220 enemy): the bird's swoop target y. */
   private static final int S125_ENEMY_SWOOP_Y = 20;

   private void stages125UpdateEnemy() {
      int variant = this.params[ENEMY_ANIM_WALK]; // a 240x320 variant's walk animation is its variant (stages125VariantAnims)
      boolean right = (super.drawFlags & DRAW_FLIP_X) == 0;
      this.tryPlayerSpinAttack();

      // contact (the 240x320 rules): a ball or a fast player defeats it, any other touch hurts; the shielded
      // robot: a ball defeats it, a fast player too unless it is charging
      if (!this.isSpecialAttackOrEnemyComboHit() && movingActorsOverlap(this, player) && this.state != ENEMY_STATE_KNOCKED_OUT
            && this.state != ENEMY_STATE_DYING && this.state != ENEMY_STATE_HIT) {
         boolean ball = player.getAnim() == 6;
         int fastSpeed = Player.stages125FastSpeed();
         boolean fast = player.isFollowingPath() ? player.pathSpeedFixed >= fastSpeed : Math.abs(player.velX) > fastSpeed;
         boolean defeats = variant == 119 ? ball || fast && this.state != ENEMY_STATE_CHARGE : ball || fast || isPlayerSpecialContactAnimation();
         if (defeats) {
            int playerVelY = player.velY;
            this.onActorInteraction(player, HIT_CONTACT);
            if (this.state == ENEMY_STATE_KNOCKED_OUT) {
               if (!ball) {
                  this.velY = S125_THROWN_UP; // thrown 5 of its pixels a tick up
               } else if (variant == 19 && playerVelY < 0) {
                  this.velY = S125_THROWN_UP; // the bird hit from below goes up
               }
            }
         } else if (player.getAnim() != 180) {
            this.stages125TurnPlayerToMe();
            player.onActorInteraction(this, HIT_CONTACT);
         }
      }

      int[] box = this.params; // the patrol / detection rectangle (params[BOX_LEFT..BOX_BOTTOM], fixed)
      switch (this.state) {
         case ENEMY_STATE_INIT:
            this.state = ENEMY_STATE_PATROL;
            break;
         case ENEMY_STATE_PATROL: {
            this.setAnim(this.params[ENEMY_ANIM_WALK], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
            this.flags |= FLAG_ATTACK_TARGET;
            this.velX = right ? S125_WALK : -S125_WALK;
            // its 2 px a tick in its own pixels (4/5 rounded drifted it an update off at the patrol's end)
            int jx = this.s125JarX() + (right ? 512 : -512);
            int nx = unleashed.stages125.Stages125.toGame(jx);
            if (nx > this.params[ENEMY_PATROL_RIGHT] && right || nx < this.params[ENEMY_PATROL_LEFT] && !right) {
               this.setAnim(this.params[ENEMY_ANIM_TURN], 0);
               this.state = ENEMY_STATE_TURN;
               break;
            }
            this.xFixed = this.s125SeenX = nx;
            this.s125JarX = jx;
            // the attack: the player in the rectangle, the robot on screen, facing the player, the player within 100 px,
            // not just hurt, the robot inside the rectangle
            if (actorOverlapsRect(player, box) && this.xFixed > Game.updateRect[BOX_LEFT] + 60 && this.xFixed < Game.updateRect[BOX_RIGHT] - 60
                  && (player.xFixed - nx < 0 && !right || player.xFixed - nx > 0 && right) && Math.abs(player.xFixed - nx) <= S125_DETECT
                  && player.params[Player.P_HURT_COOLDOWN] <= 0 && this.xFixed < box[BOX_RIGHT] && this.xFixed > box[BOX_LEFT]) {
               this.setAnim(this.params[ENEMY_ANIM_WINDUP], 0);
               this.state = ENEMY_STATE_WINDUP;
            }
            break;
         }
         case ENEMY_STATE_TURN:
            if (this.getClampedAFrame() < this.getAFrameCount() - 1) {
               break;
            }
            this.velX = right ? -S125_WALK : S125_WALK;
            this.setFacingFlipped(right);
            if (variant == 19 && this.yFixed != this.params[ENEMY_HOME_Y]) {
               this.velX = this.params[ENEMY_CHARGE_START_X] - this.xFixed >> 4;
               this.velY = this.params[ENEMY_HOME_Y] - this.yFixed >> 4;
               this.setAnim(this.params[ENEMY_ANIM_WALK], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
               this.state = ENEMY_STATE_RETURN_HOME;
               break;
            }
            this.state = ENEMY_STATE_PATROL;
            break;
         case ENEMY_STATE_WINDUP:
            if (this.getClampedAFrame() < this.getAFrameCount() - 1) {
               break;
            }
            this.setAnim(this.params[ENEMY_ANIM_CHARGE], ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y);
            this.state = ENEMY_STATE_CHARGE;
            this.params[ENEMY_CHARGE_START_X] = this.xFixed;
            if (variant == 19) {
               // the swoop: to where the player is, an eighth of the way a tick
               this.params[ENEMY_HOME_Y] = this.yFixed;
               this.params[S125_ENEMY_SWOOP_X] = player.xFixed;
               this.params[S125_ENEMY_SWOOP_Y] = player.yFixed;
               this.velX = player.xFixed - this.xFixed >> 3;
               this.velY = player.yFixed - this.yFixed >> 3;
            }
            break;
         case ENEMY_STATE_CHARGE:
            if (variant == 19) {
               if (Math.abs(this.yFixed - this.params[S125_ENEMY_SWOOP_Y]) <= Math.abs(this.velY) || this.velX == 0 && this.velY == 0) {
                  this.xFixed = this.params[S125_ENEMY_SWOOP_X];
                  this.yFixed = this.params[S125_ENEMY_SWOOP_Y];
                  this.setAnim(this.params[ENEMY_ANIM_WINDUP], 0);
                  this.state = 128;
                  break;
               }
               this.xFixed += this.velX;
               this.yFixed += this.velY;
               break;
            }
            // the charge, to the rectangle's edge; past the view's edge it gives up
            if (this.xFixed < Game.updateRect[BOX_LEFT] + 60 && !right || this.xFixed > Game.updateRect[BOX_RIGHT] - 60 && right) {
               this.state = ENEMY_STATE_PATROL;
               break;
            }
            int speed = variant == 119 ? S125_CHARGE_SHIELD : S125_CHARGE;
            this.velX = right ? speed : -speed;
            this.updateBoundingBox();
            if (this.xFixed + this.bbox[BOX_RIGHT] >= box[BOX_RIGHT] && right || this.xFixed + this.bbox[BOX_LEFT] <= box[BOX_LEFT] && !right) {
               this.velX = 0;
               this.state = ENEMY_STATE_TURN;
               break;
            }
            this.xFixed += this.velX;
            break;
         case ENEMY_STATE_KNOCKED_OUT:
            this.xFixed += this.velX;
            this.yFixed -= this.velY;
            if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
               Game.scoredEnemyDefeatCount++;
               this.setAnim(this.params[ENEMY_ANIM_DEATH], 0);
               this.state = ENEMY_STATE_DYING;
            }
            break;
         case ENEMY_STATE_DYING:
            if (this.getClampedAFrame() == this.getAFrameCount() - 1) {
               Game.removeActorPermanently(this);
            }
            break;
         case ENEMY_STATE_RETURN_HOME:
            if (Math.abs(this.yFixed - this.params[ENEMY_HOME_Y]) <= Math.abs(this.velY)) {
               this.xFixed = this.params[ENEMY_CHARGE_START_X];
               this.yFixed = this.params[ENEMY_HOME_Y];
               this.state = ENEMY_STATE_PATROL;
               break;
            }
            this.xFixed += this.velX;
            this.yFixed += this.velY;
            break;
         case 128: // the bird at the swoop's end: once its animation has played, it turns
            if (this.animationCompleted) {
               this.setAnim(this.params[ENEMY_ANIM_TURN], 0);
               this.state = ENEMY_STATE_TURN;
            }
            break;
         default:
            break;
      }
   }
}
