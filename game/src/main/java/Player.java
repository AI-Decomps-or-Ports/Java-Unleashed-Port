final class Player extends Actor {
   // Units: positions and speeds are fixed point with 8 fractional bits (256 = 1 pixel); one tile is
   // 16 pixels (4096). A speed is the distance added each time Actor's movement code moves the player.

   // ---- Player states (Actor.state) ----
   /** State: on the ground, not following a path. */
   private static final int STATE_GROUND = 0;
   /** State: following a path (a slope, loop or similar line). */
   private static final int STATE_ON_PATH = 1;
   /** State: following a path of kind 1 (path flags & 15 == 1) on a segment without flag 4096; the slope pull is weaker. */
   private static final int STATE_ON_KIND1_PATH = 2;
   /** State: standing on {@code attachedActor} (a platform or similar). */
   private static final int STATE_ON_ACTOR = 3;
   /** State: grab animation, then launch from the grabbed actor (animations 176 and 248). */
   private static final int STATE_GRAB_LAUNCH = 5;
   /** State: swinging on {@code attachedActor} (a type-42 swinging attachment). */
   private static final int STATE_SWINGING = 7;
   /** State: melee combo animations (226 to 232). */
   private static final int STATE_COMBO = 10;
   /** State: moving toward {@code pendingInteractionActor} before a combo (animation 233). */
   private static final int STATE_APPROACH_TARGET = 11;
   /** State: in the air (jumping, falling, launched). */
   private static final int STATE_AIRBORNE = 16;
   /** State: hurt knockback; falls until it lands. */
   private static final int STATE_HURT = 19;
   /** State: dying; when the death animation ends a life is used or the level is failed. */
   private static final int STATE_DEAD = 20;

   // ---- stateArg bits while STATE_AIRBORNE ----
   /** Airborne stateArg bit: started by a jump (stronger gravity). */
   private static final int AIR_JUMPED = 1;
   /** Airborne stateArg bit: strongest gravity. Not set in this class. */
   private static final int AIR_HEAVY_GRAVITY = 2;
   /** Airborne stateArg bit: rolling jump off a path; keeps the spin animation and the speed. */
   private static final int AIR_ROLL_JUMP = 4;
   /** Airborne stateArg bit: launched out of a grab (state 5); no air control. */
   private static final int AIR_GRAB_LAUNCHED = 16;
   /** Airborne stateArg bit: no air control while moving up (set by launchers). */
   private static final int AIR_NO_CONTROL_RISING = 64;
   /** Airborne stateArg bit: no air control while moving down (set by launchers). */
   private static final int AIR_NO_CONTROL_FALLING = 128;
   /** Airborne stateArg bit: no gravity (set by launchers). */
   private static final int AIR_NO_GRAVITY = 256;
   /** Airborne stateArg bit: the jump key is still held, so the jump goes higher (variable jump height). */
   private static final int AIR_JUMP_HELD = 512;
   /** Airborne stateArg bit: a homing attack may be started. */
   private static final int AIR_HOMING_READY = 1024;
   /** Airborne stateArg bit: a homing attack is under way toward params[P_HOMING_TARGET_X/Y]. */
   private static final int AIR_HOMING = 2048;
   /** Airborne stateArg bit: weak air control while moving up. Not set in this class. */
   private static final int AIR_WEAK_RISE_CONTROL = 16384;
   /**
    * Airborne stateArg bit: inside a level region, which is water (lower gravity, splash, air meter
    * P_AIR_LEFT). Seen in Java-Unleashed-Port, which runs this code: its DrownWarningRunTest drops
    * the player into level region 0 of Apotos act 1 (the act's water) and reads the air meter, which
    * runs down from AIR_FULL to under 1500 within 30 seconds; its docs/ADVANCE.md describes the
    * splash (animation 165) at the region's top and the water of Apotos act 2.
    */
   private static final int AIR_IN_WATER = 32768;

   // ---- Path flags (Actor.getPathFlags) ----
   /** Path flags: the path kind (kind 1 gives STATE_ON_KIND1_PATH). */
   private static final int PATH_KIND_MASK = 15;
   /** Path flag: probably a bar to hang from (animations 239/240, top speed MAX_SPEED_HANGING, down drops off). */
   private static final int PATH_FLAG_HANGING = 2048;
   /** Path flag: needs at least MIN_FLAG4096_PATH_SPEED, mostly horizontal, to attach or stay on. */
   private static final int PATH_FLAG_NEEDS_SPEED = 4096;
   /** Path flag: carries the player in a spin at AUTO_SPIN_PATH_SPEED with no control (probably a tube). */
   private static final int PATH_FLAG_AUTO_SPIN = 8192;
   /** Path flag: the player never attaches to it, and falls if it is on one. */
   private static final int PATH_FLAG_NO_ATTACH = 16384;

   /** stateArg value in STATE_COMBO: attacking (Actor tests this for hits). */
   private static final int COMBO_ATTACKING = 1;
   /** handleActorContactMode mode: land on the actor and stand on it (state 3). */
   private static final int CONTACT_STAND_ON = 1;
   /** handleActorContactMode mode: move toward the actor, then play an animation (state 11). */
   private static final int CONTACT_APPROACH = 4;

   /** stateArg value on a path: sliding back down a slope that was too steep. */
   private static final int PATH_SLIDING_BACK = 2;

   // ---- abilityFlags bits ----
   /** Ability: werehog melee (combos, ground pound, arm throws, action chain). */
   private static final int ABILITY_COMBAT = 1;
   /** Ability: boost (higher top speed, boost meter in params[P_ENERGY]) and homing attack. */
   private static final int ABILITY_BOOST = 2;
   /** Ability: werehog grab and swing, werehog jump animations, no variable jump height. */
   private static final int ABILITY_GRAB = 4;
   /** Ability: crouch then spin dash. */
   private static final int ABILITY_SPIN_DASH = 8;

   // ---- Key bits (Game.keysDown: held, Game.keysNewlyPressed: newly pressed) ----
   /** Key bit: keypad 1 (jump up and left). */
   private static final int KEY_NUM1 = 2;
   /** Key bit: keypad 3 (jump up and right). */
   private static final int KEY_NUM3 = 8;
   /** Key bit: keypad 7 (down and left). */
   private static final int KEY_NUM7 = 128;
   /** Key bit: keypad 9 (down and right). */
   private static final int KEY_NUM9 = 512;
   /** Key bit: d-pad left. */
   private static final int KEY_LEFT = 4096;
   /** Key bit: d-pad right. */
   private static final int KEY_RIGHT = 8192;
   /** Key mask: d-pad up or keypad 2 (jump). */
   private static final int KEYS_UP = 1028;
   /** Key mask: d-pad down or keypad 8 (crouch). */
   private static final int KEYS_DOWN = 2304;
   /** Key mask: d-pad down or keypad 7, 8 or 9. */
   private static final int KEYS_DOWN_ANY = 2944;
   /** Key mask: d-pad left or keypad 4. */
   private static final int KEYS_LEFT = 4112;
   /** Key mask: d-pad right or keypad 6. */
   private static final int KEYS_RIGHT = 8256;
   /** Key mask: d-pad left or keypad 1, 4 or 7. */
   private static final int KEYS_LEFT_ANY = 4242;
   /** Key mask: d-pad right or keypad 3, 6 or 9. */
   private static final int KEYS_RIGHT_ANY = 8776;
   /** Key mask: fire or keypad 5 (boost, homing attack, attacks). */
   private static final int KEYS_FIRE = 16416;

   // ---- drawFlags bits ----
   /** drawFlags bit: sprite mirrored, i.e. facing left. */
   private static final int DRAW_FLIP_X = 1;
   /** drawFlags bit: the animation stops on its last frame instead of looping. */
   private static final int DRAW_HOLD_LAST_FRAME = 4096;
   /** drawFlags bit: not drawn. */
   private static final int DRAW_HIDDEN = 8388608;

   // ---- Option bits for setAnim(anim, options) ----
   /** setAnim option: restart the animation even if it is already playing. */
   private static final int ANIM_RESTART = 1;
   /** setAnim option: keep velX (otherwise it is set to 0). */
   private static final int ANIM_KEEP_VEL_X = 2;
   /** setAnim option: keep velY (otherwise it is set to 0). */
   private static final int ANIM_KEEP_VEL_Y = 4;
   /** setAnim option: keep pathSpeedFixed (otherwise it is set to 0). */
   private static final int ANIM_KEEP_PATH_SPEED = 8;
   /** setAnim options: keep all speeds. */
   private static final int ANIM_KEEP_MOTION = ANIM_KEEP_VEL_X | ANIM_KEEP_VEL_Y | ANIM_KEEP_PATH_SPEED;
   /** setAnim option: add bbox[BOX_BOTTOM] to yFixed before and after the change. */
   private static final int ANIM_SHIFT_BY_BBOX_BOTTOM = 32;
   /** setAnim option: play once and hold the last frame (sets DRAW_HOLD_LAST_FRAME). */
   private static final int ANIM_PLAY_ONCE = 128;
   /** setAnim option: use the animation as given, without picking a slope variant for the path. */
   private static final int ANIM_NO_PATH_VARIANT = 256;

   // ---- Animation ids (player sprite) ----
   /** Animation: standing. */
   private static final int ANIM_IDLE = 0;
   /** Animation: walking (see WALK_SELECTION_SPEED and updateSpeedAnimation). */
   private static final int ANIM_WALK = 2;
   /** Animation: running (speed from RUN_SPEED). */
   private static final int ANIM_RUN = 3;
   /** Animation: fastest run (speed from DASH_SPEED); also the base of the loop animations. */
   private static final int ANIM_DASH = 4;
   /** Animation: spin ball (jump, roll, spin dash). */
   private static final int ANIM_SPIN = 6;
   /** Animation: spin dash charging (after a crouch). */
   private static final int ANIM_SPIN_DASH_CHARGE = 7;
   /** Animation: falling after a jump or launch. */
   private static final int ANIM_FALL_AFTER_JUMP = 8;
   /** Animation: falling. */
   private static final int ANIM_FALL = 9;
   /** Animation: braking. */
   private static final int ANIM_BRAKE = 12;
   /** Animation: braking from DASH_SPEED or more. */
   private static final int ANIM_BRAKE_FAST = 13;
   /** Animation: crouching. */
   private static final int ANIM_CROUCH = 15;
   /** First of the 8 slope variants of ANIM_WALK (17 to 24). */
   private static final int ANIM_WALK_SLOPED = 17;
   /** First of the 8 slope variants of ANIM_RUN (26 to 33). */
   private static final int ANIM_RUN_SLOPED = 26;
   /** First of the 8 slope variants of ANIM_DASH (35 to 42), also used for ANIM_SPIN on a path. */
   private static final int ANIM_DASH_SLOPED = 35;
   /** First of the 8 slope variants of ANIM_SPIN (44 to 51). */
   private static final int ANIM_SPIN_SLOPED = 44;
   /** First of the 8 slope variants of animation 69 (70 to 77). */
   private static final int ANIM_69_SLOPED = 70;
   /** Animation: hurt knockback. */
   private static final int ANIM_HURT = 79;
   /** Animation: death. */
   private static final int ANIM_DEATH = 80;
   /** Animation: swinging on a swinging attachment. */
   private static final int ANIM_SWING = 81;
   /** Animation: werehog jump. */
   private static final int ANIM_WEREHOG_JUMP = 173;
   /** Animation: werehog landing. */
   private static final int ANIM_WEREHOG_LAND = 174;
   /** Animation: launch out of a grab. */
   private static final int ANIM_GRAB_LAUNCH = 176;
   /** Animation: start of the arm-throw charge (fire held). */
   private static final int ANIM_ARM_CHARGE_START = 178;
   /** Animation: arm-throw charge; the power (playerLinkActor.params[LINK_POWER]) grows each frame. */
   private static final int ANIM_ARM_CHARGE = 179;
   /** Animation: ground pound start (in the air). */
   private static final int ANIM_GROUND_POUND_START = 180;
   /** Animation: ground pound fall. */
   private static final int ANIM_GROUND_POUND_FALL = 181;
   /** Animation: ground pound landing (shakes the camera). */
   private static final int ANIM_GROUND_POUND_LAND = 182;
   /** First of the 7 arm-throw animations (190 to 196), one per throw angle. */
   private static final int ANIM_ARM_THROW = 190;
   /** Animation: start of the action chain. */
   private static final int ANIM_CHAIN_START = 199;
   /** Animation: turning strike at a target behind (then the player turns around). */
   private static final int ANIM_TURN_STRIKE = 200;
   /** Animation: action chain, first follow-up. */
   private static final int ANIM_CHAIN_A = 201;
   /** Animation: action chain, repeated follow-up. */
   private static final int ANIM_CHAIN_B = 202;
   /** Animation: action chain end. */
   private static final int ANIM_CHAIN_END = 203;
   /** Animation: combo hit 1. */
   private static final int ANIM_COMBO_1 = 226;
   /** Animation: combo hit 2. */
   private static final int ANIM_COMBO_2 = 227;
   /** Animation: combo finisher (one of two). */
   private static final int ANIM_COMBO_FINISH_A = 228;
   /** Animation: combo finisher used near a target (one of two). */
   private static final int ANIM_COMBO_FINISH_B = 229;
   /** Animation: moving toward the combo target. */
   private static final int ANIM_APPROACH_TARGET = 233;
   /** Animation: moving along a path with flag 2048 (probably hanging from a bar). */
   private static final int ANIM_HANG_MOVE = 239;
   /** Animation: still on a path with flag 2048 (probably hanging from a bar). */
   private static final int ANIM_HANG_IDLE = 240;
   /** Animation: grabbing an actor. */
   private static final int ANIM_GRAB = 248;

   // ---- Player params[] indices ----
   /** params index: velX of the previous update. */
   static final int P_PREV_VEL_X = 0;
   /** params index: velY of the previous update. */
   static final int P_PREV_VEL_Y = 1;
   /** params index: the (base) animation the current jump started from; 0 when not jumping from a pose. */
   static final int P_JUMP_START_ANIM = 4;
   /** params index: the key mask that started the jump (held for a higher jump). */
   static final int P_JUMP_KEYS = 5;
   /** params index: the key mask that started the crouch (released to end it). */
   static final int P_CROUCH_KEYS = 8;
   /** params index: 1 if the crouch began while standing, so releasing the spin dash gives a speed boost. */
   static final int P_SPIN_DASH_PENDING = 9;
   /** params index: 1 while the player is frozen (freezeControlUpdate). */
   static final int P_FROZEN = 10;
   /** params index: xFixed of the previous update. */
   static final int P_PREV_X = 11;
   /** params index: yFixed of the previous update. */
   static final int P_PREV_Y = 12;
   /** params index: ring count. */
   static final int P_RINGS = 13;
   /** params index: lives left. */
   static final int P_LIVES = 14;
   /** params index: boost / energy meter. */
   static final int P_ENERGY = 15;
   /** params index: frames of damage protection left after a hit (the sprite blinks). */
   static final int P_HURT_COOLDOWN = 17;
   /** params index: 1 once a hit with no rings must kill the player (see z()). */
   static final int P_KILLED = 18;
   /** params index: 1 to keep the player inside Game.updateRect. */
   static final int P_KEEP_IN_UPDATE_RECT = 19;
   /**
    * params index: air left while in a level region (under water, see AIR_IN_WATER), starting at AIR_FULL. The
    * player dies when updateTimedRegionCountdown takes it below 0 (it is then set to 0); exactly
    * 0 is not yet fatal.
    */
   static final int P_AIR_LEFT = 20;
   /**
    * params index: ring-magnet range (8.8 fixed point, 7680 = 30 pixels): a ring is pulled in once
    * both |dx| and |dy| to the player are below it (Actor's collectible update).
    */
   static final int P_RING_ATTRACT_RANGE = 21;
   /**
    * params index: lifetime of scattered rings in milliseconds (starts at 5000): a scattered ring is
    * removed once its age reaches it and blinks from 3/5 of it. Each hit shortens it.
    */
   static final int P_SCATTERED_RING_LIFETIME = 22;
   /** params index: launch angle used by the grab launch. */
   static final int P_LAUNCH_ANGLE = 23;
   /** params index: 1 while a one-hit shield is held. */
   static final int P_SHIELD = 24;
   /**
    * params index: frames left of the timed protection given by Actor's REWARD_TIMED_PROTECTION
    * pickup (200); the player is drawn with palette 1 meanwhile. It is not full invincibility:
    * onActorInteraction only turns contact with a TYPE_PATROL_ENEMY into a hit on that enemy;
    * every other hit is handled as usual.
    */
   static final int P_TIMED_PROTECTION_FRAMES = 25;
   /**
    * params index: action-chain input. In ANIM_CHAIN_A / ANIM_CHAIN_B, 1 when a follow-up is queued.
    * In animations 197 / 198 (a charge released with the target too close to throw at, so no throw)
    * it counts updates; fire within 8 starts the chain. The real arm throws (ANIM_ARM_THROW + angle)
    * do not use it; they check the link actor's state instead.
    */
   static final int P_CHAIN_INPUT = 26;
   /** params index: target x of the homing attack. */
   static final int P_HOMING_TARGET_X = 28;
   /** params index: target y of the homing attack. */
   static final int P_HOMING_TARGET_Y = 29;
   /** params index: frames left during which isPressingTowardFacing is forced true. */
   static final int P_FORCED_INPUT_FRAMES = 30;
   /** Size of the player's params array. */
   static final int PARAM_COUNT = 31;

   // ---- Physics (fixed point, per update) ----
   /** One tile (16 pixels) in fixed point. */
   private static final int TILE_SIZE_FIXED = 4096;
   /** Draw layer of the player. */
   private static final int PLAYER_LAYER = 20;
   /** Gravity while airborne. */
   private static final int GRAVITY = 512;
   /** Gravity while airborne in water. */
   private static final int GRAVITY_WATER = 409;
   /** Gravity after a jump (AIR_JUMPED). */
   private static final int GRAVITY_JUMP = 1024;
   /** Gravity after a jump in water. */
   private static final int GRAVITY_JUMP_WATER = 819;
   /** Gravity with AIR_HEAVY_GRAVITY. */
   private static short GRAVITY_HEAVY = 1280; // PORT (stages125): not final, see stages125Physics
   /** Gravity with AIR_HEAVY_GRAVITY in water. */
   private static short GRAVITY_HEAVY_WATER = 1024; // PORT (stages125): not final, see stages125Physics
   /** Gravity along a sloped path (scaled by the slope in computeSlopeAcceleration). */
   private static final int SLOPE_GRAVITY = 512;
   /** Gravity along a sloped path in STATE_ON_KIND1_PATH. */
   private static final int SLOPE_GRAVITY_KIND1 = 384;
   /** Gravity along a path segment with flag 16384. */
   private static final int SLOPE_GRAVITY_STRONG = 2560;
   /** Gravity in the hurt state. */
   private static int GRAVITY_HURT = 672; // PORT (stages125): not final, see stages125Physics
   /**
    * Falling-speed cap of the ordinary airborne update. Not a universal limit: it is skipped when
    * both AIR_NO_CONTROL_RISING and AIR_NO_CONTROL_FALLING are set and after plain gravity with
    * AIR_GRAB_LAUNCHED, and dropUntilGroundContact starts faster than it.
    */
   private static final int MAX_FALL_SPEED = 4608;
   /** Falling speed when the ground pound starts its fall. */
   private static int GROUND_POUND_FALL_SPEED = 4032; // PORT (stages125): not final, see stages125Physics
   /** Upward speed of a jump from the ground. */
   private static int JUMP_SPEED = 5152; // PORT (stages125): not final, see stages125Physics
   /** Upward speed of a jump on an alternate-mode stage (Game.isWerehogStage). */
   private static int JUMP_SPEED_ALT_STAGE = 5600; // PORT (stages125): not final, see stages125Physics
   /** Speed of a jump off a path, along the segment's normal. */
   private static int PATH_JUMP_SPEED = 3584; // PORT (stages125): not final, see stages125Physics
   /** Vertical speed of a werehog jump on a PATH_FLAG_HANGING path (upward from a path, downward otherwise). */
   private static int HANG_JUMP_SPEED = 6720; // PORT (stages125): not final, see stages125Physics
   /** Sideways speed of a diagonal jump (keypad 1 or 3) from standing. */
   private static int DIAGONAL_JUMP_SPEED_X = 1120; // PORT (stages125): not final, see stages125Physics
   /** Extra upward speed each update while the jump key is held. */
   private static short JUMP_HOLD_LIFT = 280; // PORT (stages125): not final, see stages125Physics
   /** Extra upward speed each update while the jump key is held, in water. */
   private static short JUMP_HOLD_LIFT_WATER = 196; // PORT (stages125): not final, see stages125Physics
   /** Holding the jump key never makes the upward speed larger than this. */
   private static int MAX_JUMP_HOLD_RISE_SPEED = 5376; // PORT (stages125): not final, see stages125Physics
   /** Air control: acceleration while pressing toward the facing direction. */
   private static final int AIR_ACCEL = 768;
   /** Air control: acceleration with AIR_WEAK_RISE_CONTROL while moving up. */
   private static final int AIR_ACCEL_WEAK = 128;
   /** Air drag when no direction is pressed. */
   private static final int AIR_DRAG = 128;
   /** Highest horizontal speed that air control accelerates to. */
   private static int MAX_AIR_SPEED_X = 1792; // PORT (stages125): not final, see stages125Physics
   /** Speed limit value that means "no limit" for Actor.adjustFacingRelativeVelocityX. */
   private static final int SPEED_UNLIMITED = 2139062143;
   /** Ground acceleration while pressing toward the facing direction. */
   private static int GROUND_ACCEL = 168; // PORT (stages125): not final, see stages125Physics
   /** Ground deceleration with no key pressed (and against the facing while spinning). */
   private static int GROUND_FRICTION = 168; // PORT (stages125): not final, see stages125Physics
   /** Ground deceleration while braking. */
   private static int BRAKE_DECEL = 140; // PORT (stages125): not final, see stages125Physics
   /** Ground deceleration while braking with ABILITY_BOOST. */
   private static int BRAKE_DECEL_BOOST = 588; // PORT (stages125): not final, see stages125Physics
   /** Ground deceleration above MAX_SPEED_BOOST. */
   private static int OVERSPEED_DECEL = 112; // PORT (stages125): not final, see stages125Physics
   private static int TARGET_ROW_TOLERANCE = 512; // PORT (stages125): not final (that build: 1280)
   private static int SPIN_UNCURL_SPEED = 392; // PORT (stages125): not final, see stages125Physics
   // PORT (stages125): the path speed steps written as numbers in the code (here named), set by stages125Physics
   private static int PATH_ACCEL_FLAG512 = 290, PATH_ACCEL_FLAG2048 = 448, PATH_SLOW_SPIN = 784, PATH_SLOW_FLAG256 = 1008,
      PATH_SLOW_FLAG2048 = 672, PATH_SLIDE_BACK_DECEL = 224, PATH_FRICTION_FLAG256 = 672, PATH_FRICTION_FLAG2048 = 224, PATH_FRICTION = 448;
   /** Ground deceleration while walking or running with no key pressed. */
   private static int RUN_FRICTION = 294; // PORT (stages125): not final, see stages125Physics
   /** Path acceleration while pressing toward the facing direction. */
   private static int PATH_ACCEL = 336; // PORT (stages125): not final, see stages125Physics
   /** Top speed. */
   private static int MAX_SPEED = 2482; // PORT (stages125): not final, see stages125Physics
   /** Top speed with ABILITY_BOOST. */
   private static int MAX_SPEED_BOOST = 5824; // PORT (stages125): not final, see stages125Physics
   /** Top speed on a path with flag 2048. */
   private static int MAX_SPEED_HANGING = 1344; // PORT (stages125): not final, see stages125Physics
   /** Below this path speed the player falls off a steep segment (and the least speed on a flag-512 segment). */
   private static int MIN_PATH_SPEED = 1344; // PORT (stages125): not final, see stages125Physics
   /** Least speed to stay on (or attach to) a path with flag 4096. */
   private static int MIN_FLAG4096_PATH_SPEED = 3449; // PORT (stages125): not final, see stages125Physics
   /** Path speed on a PATH_FLAG_AUTO_SPIN path. */
   private static int AUTO_SPIN_PATH_SPEED = 4480; // PORT (stages125): not final, see stages125Physics
   /** Speed, along the segment's normal, of a fall off a path that is too steep for the current speed. */
   private static int PATH_FALL_OFF_SPEED = 2240; // PORT (stages125): not final, see stages125Physics
   /** Speed given when starting to walk from standing. */
   private static int START_WALK_SPEED = 896; // PORT (stages125): not final, see stages125Physics
   /** Inside a level region (water, see AIR_IN_WATER) ground speeds below this are cut by 10% each update. */
   private static int WATER_SLOW_SPEED_LIMIT = 3360; // PORT (stages125): not final, see stages125Physics
   /** Least horizontal speed, mostly horizontal, to attach to a flag-256 (loop) segment. */
   private static int MIN_LOOP_ATTACH_SPEED = 3017; // PORT (stages125): not final, see stages125Physics
   /** Rising slower than this (horizontally, not spinning), the player does not attach to paths. */
   private static int MIN_RISING_ATTACH_SPEED_X = 896; // PORT (stages125): not final, see stages125Physics
   /**
    * Walk threshold of selectMoveAnimationBySpeed (idle below it), and the least speed that
    * updateLandingAnimation gives a player landing with a direction held. Not a general minimum:
    * updateSpeedAnimation switches from idle to ANIM_WALK at any nonzero speed and keeps walking
    * at any speed below RUN_SPEED.
    */
   private static int WALK_SELECTION_SPEED = 448; // PORT (stages125): not final, see stages125Physics
   /** Least speed for ANIM_RUN. */
   private static int RUN_SPEED = 1792; // PORT (stages125): not final, see stages125Physics
   /** Least speed for ANIM_DASH. */
   private static int DASH_SPEED = 4928; // PORT (stages125): not final, see stages125Physics
   /** Speed given by the boost (fire held with ABILITY_BOOST). */
   private static int BOOST_SPEED = 7168; // PORT (stages125): not final, see stages125Physics
   /** Speed given by releasing a spin dash started from standing. */
   private static int SPIN_DASH_SPEED = 4076; // PORT (stages125): not final, see stages125Physics
   /** Speed of the homing attack. */
   private static int HOMING_SPEED = 7168; // PORT (stages125): not final, see stages125Physics
   /** Range of the homing attack and of target search (128 pixels). */
   private static final int TARGET_RANGE = 32768;
   /** Range of the grab, of a combo that needs no approach, and of the "too close to throw" test (48 pixels). */
   private static final int CLOSE_RANGE = 12288;
   /** Upward speed of a jump off a swinging attachment. */
   private static int SWING_JUMP_SPEED = 5600; // PORT (stages125): not final, see stages125Physics
   /** Sideways push of a diagonal jump off a swinging attachment. */
   private static int SWING_JUMP_PUSH_X = 672; // PORT (stages125): not final, see stages125Physics
   /** Horizontal speed of a jump off a swinging attachment near the end of its swing. */
   private static int SWING_FLING_SPEED_X = 1792; // PORT (stages125): not final, see stages125Physics
   /** Speed of the launch out of a grab. */
   private static int GRAB_LAUNCH_SPEED = 1792; // PORT (stages125): not final, see stages125Physics
   /** Least horizontal speed of the launch out of a grab. */
   private static final int GRAB_LAUNCH_MIN_SPEED_X = 512;
   /** Speed of the move toward a combo target (state 11). */
   private static final int APPROACH_SPEED = 5120;
   /** Range of a combo on a patrolling enemy; beyond CLOSE_RANGE the player first moves to it (about 85 pixels). */
   private static final int COMBO_APPROACH_RANGE = 21845;
   /** Highest power of an arm throw (the charge counter is capped here). */
   private static final int ARM_MAX_POWER = 6;
   /** Speed of an arm throw at power 0. */
   private static final int ARM_THROW_SPEED = 14336;
   /** Extra arm-throw speed per unit of power. */
   private static final int ARM_THROW_SPEED_PER_POWER = 768;
   /** Horizontal and vertical speed of the hurt knockback. */
   private static int KNOCKBACK_SPEED = 2688; // PORT (stages125): not final, see stages125Physics
   /** Frames of damage protection after a hit. */
   private static int HURT_COOLDOWN_FRAMES = 25; // PORT (stages125): not final, see stages125Physics (that build: 50)
   /** Full air meter (params[P_AIR_LEFT]). */
   static final int AIR_FULL = 20000;
   /** Energy used by a ground pound. */
   private static final int GROUND_POUND_COST = 20;
   /** Energy used by an action-chain follow-up. */
   private static final int CHAIN_COST = 5;
   /** Actor type of the player. */
   private static final int TYPE_PLAYER = 196608;
   /** Actor type of the patrolling enemy. */
   private static final int TYPE_PATROL_ENEMY = 65542;
   /** Actor type of rings and other collectibles. */
   private static final int TYPE_COLLECTIBLE = 65543;
   /**
    * onActorInteraction hit kind that kills at once, skipping the shield, rings and hurt
    * cooldown. It is still ignored with debug flag 4, when already dead, and for a patrolling
    * enemy during the timed protection (those checks come first).
    */
   private static final int HIT_LETHAL = 5;
   /** Actor type of the swinging attachment. */
   private static final int TYPE_SWING = 42;
   /** Actor type of the lifting object. */
   private static final int TYPE_LIFT = 45;
   /** Actor flags bit: can be grabbed. */
   private static final int ACTOR_GRABBABLE = 8192;
   /** Actor flags bit: can be a homing or attack target. */
   private static final int ACTOR_TARGETABLE = 262144;

   private int previousState;
   private int previousStateArg;
   private int maxMoveSpeedFixed;
   private static int syntheticDirectionInputFlags;
   static int abilityFlags;
   static int excludedPathSegmentKey = -1;
   static int disabledKeyMask;
   static int disabledKeyFramesRemaining;
   private static Actor aimTarget;
   private static Actor pendingInteractionActor;
   public static int allocateCollisionResultsForNextActor = 0;
   public static int scatteredRingRecoveryCount = 0;
   private static int lastComboPressFrame;
   private static boolean comboPressWithinWindow;

   /** Whether any of the ability bits in {@code abilityMask} (ABILITY_*) is set for the current player. */
   static boolean hasAbilityFlag(int abilityMask) {
      if ((abilityFlags & abilityMask) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Clears the player's static state (path exclusion, key block, aim target, abilities). Called only by
    * Game.releaseLevelResources, when a level is freed (unloading it, or leaving the results screen).
    */
   static void resetPlayerStatics() {
      excludedPathSegmentKey = -1;
      disabledKeyMask = 0;
      aimTarget = null;
      abilityFlags = 0;
   }

   /**
    * Sets up this actor as the player when a level spawns it: position in pixels, facing, a fresh params
    * array (3 lives, 0 rings, energy, air), and the ability set for {@code playerKind} (0: Sonic with
    * boost and spin dash; otherwise the werehog with combat and grab).
    */
   final void initPlayer(int actorType, int pixelX, int pixelY, boolean facingLeft, int playerKind) {
      super.bbox = new int[4];
      super.state = STATE_GROUND;
      super.stateArg = 0;
      super.drawFlags &= -536870913;
      super.drawFlags &= ~DRAW_HIDDEN;
      super.drawFlags |= 33554432;
      Actor.stages125PlayerOnly = false; // PORT (stages125): no protection pose left over from a restart
      if (facingLeft) {
         super.drawFlags |= DRAW_FLIP_X;
      } else {
         super.drawFlags &= ~DRAW_FLIP_X;
      }

      super.drawFlags |= -1073741824;
      super.flags |= 1050624;
      super.tileCollisionFlags |= 4;
      if (!unleashed.stages125.Stages125.scalesPlayer()) { // PORT (stages125): that build's player keeps "stop at walls"
         super.tileCollisionFlags &= -9;
      }
      super.xFixed = pixelX << 8;
      super.yFixed = pixelY << 8;
      super.layer = PLAYER_LAYER;
      super.type = actorType;
      super.params = new int[PARAM_COUNT];
      super.params[P_LIVES] = 3;
      super.params[P_RINGS] = 0;
      if (playerKind == 0) {
         super.params[P_ENERGY] = 30;
      } else {
         super.params[P_ENERGY] = 60;
      }

      super.params[16] = 0; // TODO-SLOT: written 0 at spawn, never read
      super.params[P_AIR_LEFT] = AIR_FULL;
      super.params[P_RING_ATTRACT_RANGE] = 7680;
      super.params[P_SCATTERED_RING_LIFETIME] = 5000;
      if (Actor.collisionProbeActor == null) {
         Actor.collisionProbeActor = new Actor();
      }

      Game.addLevelActor(this);
      this.activate();
      if (playerKind == 0) {
         abilityFlags = ABILITY_BOOST | ABILITY_SPIN_DASH;
      } else {
         abilityFlags = ABILITY_COMBAT | ABILITY_GRAB;
      }

      super.tileCollisionResults = new byte[3][8];
   }

   /** Whether the player is attached to a path (states 1 and 2). */
   public final boolean isFollowingPath() {
      if (super.state == STATE_ON_PATH || super.state == STATE_ON_KIND1_PATH) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Whether the player follows a path and its current segment has flag 512 (uses animation 69 and a
    * minimum speed).
    */
   private boolean isOnSegmentFlag512() {
      if (super.pathIndex < 0) {
          return false;
      } else {
          if (this.isFollowingPath() && (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 512) != 0) {
              return true;
          } else {
              return false;
          }
      }
   }

   /**
    * Whether the current path segment has flag 256 (loop-like segment: uses the 83 to 159 animation
    * ranges).
    */
   final boolean hasCurrentSegmentFlag256() {
      if ((Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 256) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /** Whether the next segment in the travel direction exists and has flag 256. */
   final boolean hasNextSegmentFlag256() {
       int nextSegment = super.pathSegmentIndex;
       if (super.pathForward) {
           nextSegment++;
       } else {
           nextSegment--;
       }
       if (!(nextSegment >= 0 && nextSegment < Actor.getPathSegmentCount(super.pathIndex))) {
           return false;
       } else {
           if ((Actor.getSegmentFlags(super.pathIndex, nextSegment) & 256) != 0) {
               return true;
           } else {
               return false;
           }
       }
   }

   /** Whether the player follows a path with flag 4096. Inlined by the original's optimizer. */
   private boolean isOnPathFlag4096() {
      return this.isFollowingPath() && (Actor.getPathFlags(super.pathIndex) & PATH_FLAG_NEEDS_SPEED) != 0;
   }

   /**
    * Whether the player follows a path with flag 2048 (probably a bar to hang from: animations 239/240,
    * low top speed).
    */
   private boolean isOnPathFlag2048() {
      if (this.isFollowingPath() && (Actor.getPathFlags(super.pathIndex) & PATH_FLAG_HANGING) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Moves the player along the current path by its path speed; if it stayed on the same segment, picks
    * the slope variant of the animation again.
    */
   public final void advanceAlongPath() {
      int segmentKeyBefore = (super.pathIndex << 16) + super.pathSegmentIndex;
      if (Actor.stages125HasJarPath(super.pathIndex) && !Actor.stages125InJarSpace) {
         // PORT (stages125, docs/STAGES125.md): on a stage checked against the 240x320 jar the path is followed
         // in that build's own units (its path table, its pixels, its speed), as that build does
         int[][] gamePaths = Actor.pathData;
         int jx = this.s125JarX(), jy = this.s125JarY(), jpx = this.s125JarPathX(), jpy = this.s125JarPathY();
         Actor.pathData = Actor.stages125JarPaths;
         Actor.stages125InJarSpace = true;
         super.xFixed = jx;
         super.yFixed = jy;
         super.pathXFixed = jpx;
         super.pathYFixed = jpy;
         try {
            this.advanceAlongPath(super.pathSpeedFixed, 0);
         } finally {
            Actor.pathData = gamePaths;
            Actor.stages125InJarSpace = false;
            Actor.stages125MovedInJarSpace = true;
            this.s125SetJarPosition(super.xFixed, super.yFixed);
            this.s125SetJarPathPosition(super.pathXFixed, super.pathYFixed);
         }
         if (segmentKeyBefore == (super.pathIndex << 16) + super.pathSegmentIndex) {
            this.setAnim(this.selectPathAnimation(this.getAnim()), ANIM_KEEP_MOTION);
            super.drawFlags = Actor.scratchInts[SCRATCH_DRAW_FLAGS];
         }
         return;
      }
      // PORT (stages125): on a 240x320 stage 4/5 of the path speed in game pixels (see Actor.moveWithCollisionChecks)
      this.advanceAlongPath(unleashed.stages125.Stages125.scalesPlayer() ? unleashed.stages125.Stages125.toGame(super.pathSpeedFixed) : super.pathSpeedFixed, 0);
      if (segmentKeyBefore == (super.pathIndex << 16) + super.pathSegmentIndex) {
         this.setAnim(this.selectPathAnimation(this.getAnim()), ANIM_KEEP_MOTION);
         super.drawFlags = Actor.scratchInts[SCRATCH_DRAW_FLAGS];
      }
   }

   /** Starts a grab on the nearest grabbable actor ahead when the attack key is pressed. Inlined by the original's optimizer. */
   private boolean tryStartGrabAttack() {
      if (hasAbilityFlag(ABILITY_GRAB) && Game.isKeyMaskActive(KEYS_FIRE, true)) {
         Actor target;
         if ((target = this.findNearestGrabTarget()) != null) {
            Actor.player.setAnim(ANIM_GRAB, ANIM_PLAY_ONCE);
            Actor.player.setPlayerState(STATE_GRAB_LAUNCH, 0);
            Actor.player.yFixed = target.yFixed + 7936;
            pendingInteractionActor = target;
            return true;
         }
      }

      return false;
   }

   /** The nearest grabbable actor (flag 8192) ahead within range, or null. Inlined by the original's optimizer. */
   private Actor findNearestGrabTarget() {
      Actor nearest = null;
      int nearestDistance = CLOSE_RANGE;
      Actor.scratchInts[SCRATCH_DISTANCE] = CLOSE_RANGE;
      int distance = 0;
      boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;

      for (int i = 0; i < Game.activeActorCount; i++) {
         Actor actor;
         if (((actor = Game.activeActors[i]).flags & ACTOR_GRABBABLE) == 0) {
            continue;
         }

         if (facingRight) {
            if (actor.xFixed < super.xFixed) {
               continue;
            }
         } else if (actor.xFixed > super.xFixed) {
            continue;
         }

         if ((distance = Actor.approxDistance(super.xFixed - actor.xFixed, super.yFixed - actor.yFixed)) <= CLOSE_RANGE
            && (nearest == null || nearest != null && distance < nearestDistance)) {
            nearestDistance = distance;
            nearest = actor;
            Actor.scratchInts[SCRATCH_DISTANCE] = distance;
         }
      }

      return nearest;
   }

   /** State 3: standing on the attached actor; falls (state 16) once it is gone. Inlined by the original's optimizer. */
   private void updateOnAttachedActor() {
      if (this.attachedActor == null || !this.attachedActor.overlapsActorWithVerticalAdjustment(this, false)) {
         this.attachedActor = null;
         this.setPlayerState(STATE_AIRBORNE, 0);
      } else {
         this.handleGroundControls();
         int anim;
         if ((anim = this.getAnim()) == ANIM_GROUND_POUND_START) {
            this.velY = this.velX = 0;
            if (this.hasAnimationCompleted()) {
               this.setAnim(ANIM_GROUND_POUND_FALL, 0);
            }

            // The original's jump layout needs this return (its false branch ends here, not at the chain's end).
            return;
         }

         if (anim == ANIM_GROUND_POUND_FALL) {
            this.setAnim(ANIM_GROUND_POUND_LAND, ANIM_PLAY_ONCE);
            Game.startCameraShake(3, 3, 7);
         } else if (anim == ANIM_WEREHOG_JUMP) {
            this.setAnim(ANIM_FALL, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
         }
      }
   }

   /** State 16: airborne (jumping or falling). Inlined by the original's optimizer. */
   private void updateAirborne() {
      int anim = this.getAnim();
      if (this.attachedActor != null && !this.attachedActor.overlapsActorWithVerticalAdjustment(this, true)) {
         this.attachedActor = null;
      }

      // Ground pound: hang in the air until the start animation ends, then fall
      if (anim == ANIM_GROUND_POUND_START) {
         this.velY = this.velX = 0;
         if (this.hasAnimationCompleted()) {
            this.setAnim(ANIM_GROUND_POUND_FALL, 0);
            this.velY = GROUND_POUND_FALL_SPEED;
         }

         // The original's jump layout needs this return (its false branch ends here, not at the method's end).
         return;
      } else {
         int regionIndex;
         // Entering a level region (water): spawn a splash (animation 165) at its top edge
         if ((regionIndex = Game.findContainingLevelRegion(this)) >= 0 && (this.stateArg & AIR_IN_WATER) == 0) {
            Actor.spawnAnimatedActor(1073741824, 0, 165, this.xFixed >> 8, Game.levelRegionRects[regionIndex][BOX_TOP] >> 8, 30, 0);
         }

         // Inside the region the air meter runs down; outside it is refilled
         if (regionIndex >= 0) {
            this.stateArg |= AIR_IN_WATER;
            this.updateTimedRegionCountdown();
         } else {
            this.stateArg &= ~AIR_IN_WATER;
            this.params[P_AIR_LEFT] = AIR_FULL;
         }

         Actor homingTarget;
         // Homing attack: fire pressed in a spin jump with a target ahead and below in range
         if ((this.stateArg & AIR_HOMING_READY) != 0
            && hasAbilityFlag(ABILITY_BOOST)
            && Game.isKeyMaskActive(KEYS_FIRE, false)
            && this.getAnim() == ANIM_SPIN
            && (homingTarget = this.findNearestDirectionalTarget(true, true)) != null
            && Actor.approxDistance(this.xFixed - homingTarget.xFixed, this.yFixed - homingTarget.yFixed) <= TARGET_RANGE) {
            this.params[P_HOMING_TARGET_X] = homingTarget.xFixed;
            this.params[P_HOMING_TARGET_Y] = homingTarget.yFixed;
            this.stateArg |= AIR_HOMING;
            this.stages125BoostTimer = 30; // PORT (stages125): as the boost (240x320 build); 0 otherwise unused
         } else {
            // Homing attack under way: fly at the target until reached or stopped
            if ((this.stateArg & AIR_HOMING) != 0) {
               if (this.moveTowardPosition(this.params[P_HOMING_TARGET_X], this.params[P_HOMING_TARGET_Y], HOMING_SPEED)) {
                  this.stateArg &= ~AIR_HOMING;
               }

               if (this.velY == 0) {
                  this.setAnim(ANIM_FALL, ANIM_KEEP_MOTION);
                  this.stateArg &= ~AIR_HOMING;
               }

               if (this.velY != 0) {
                  return;
               }
            }

            // Otherwise: werehog grab, ground pound, landing, or ordinary air movement
            if (!this.tryStartGrabAttack()) {
               if (anim != ANIM_GROUND_POUND_START && anim != ANIM_GROUND_POUND_FALL && Game.isKeyMaskActive(KEYS_FIRE, true) && hasAbilityFlag(ABILITY_COMBAT) && this.params[P_ENERGY] >= GROUND_POUND_COST) {
                  this.params[P_ENERGY] -= GROUND_POUND_COST;
                  this.setAnim(ANIM_GROUND_POUND_START, ANIM_PLAY_ONCE);
                  this.velY = this.velX = 0;
               // Landed (stopped falling on a ground probe with TILE_HIT_SOLID): snap to the tile grid
               } else if (this.velY == 0 && (this.tileCollisionResults[TILE_ROW_GROUND][TILE_SUMMARY] & TILE_HIT_SOLID) != 0) {
                  this.yFixed += this.bbox[BOX_BOTTOM];
                  if (this.state == STATE_AIRBORNE) {
                     this.setPlayerState(STATE_GROUND, 0);
                     this.updateLandingAnimation();
                     this.velY = 0;
                  }

                  int px = stages125On ? 205 : 256; // PORT (stages125): one of the 240x320 build's pixels
                  this.yFixed = ((this.yFixed + this.bbox[BOX_BOTTOM] + px) / 4096 << 12) - px - this.bbox[BOX_BOTTOM];
                  if (Game.isKeyMaskActive(KEYS_DOWN, true)) {
                     this.setAnim(ANIM_CROUCH, ANIM_PLAY_ONCE);
                  }

                  // The original's jump layout needs this return (its false branch ends here, not at the method's end).
                  return;
               } else {
                  // Variable jump height: holding the jump key keeps lifting (not for the werehog)
                  if (((this.stateArg & AIR_NO_CONTROL_RISING) == 0 || this.velY > 0) && ((this.stateArg & AIR_NO_CONTROL_FALLING) == 0 || this.velY < 0) && (this.stateArg & AIR_JUMP_HELD) != 0) {
                     short holdLift;
                     if (Game.isKeyMaskActive(this.params[P_JUMP_KEYS], true) && !hasAbilityFlag(ABILITY_GRAB)) {
                        holdLift = JUMP_HOLD_LIFT;
                        if ((this.stateArg & AIR_IN_WATER) != 0) {
                           holdLift = JUMP_HOLD_LIFT_WATER;
                        }

                        this.velY -= holdLift;
                        if (this.velY < -MAX_JUMP_HOLD_RISE_SPEED) {
                           this.velY = -MAX_JUMP_HOLD_RISE_SPEED;
                        }
                     } else {
                        this.stateArg &= ~AIR_JUMP_HELD;
                     }
                  }

                  if (this.getAnim() == ANIM_WEREHOG_JUMP) {
                     this.drawFlags |= DRAW_HOLD_LAST_FRAME;
                  }

                  // Turn around when the key against the facing (or the diagonal jump key behind) is pressed
                  if ((
                        this.isPressingAgainstFacing(false)
                           || (this.drawFlags & DRAW_FLIP_X) == 0 && Game.isKeyMaskActive(KEY_NUM1, true)
                           || (this.drawFlags & DRAW_FLIP_X) != 0 && Game.isKeyMaskActive(KEY_NUM3, true)
                     )
                     && this.getAnim() != ANIM_SPIN) {
                     this.reverseFacing();
                  }

                  int slopedAnim;
                  int baseAnim;
                  // Still showing a slope variant from the path: step it back one variant at a time toward the upright animation
                  if (this.hasAnimationCompleted() && (baseAnim = getBaseAnimationId(slopedAnim = this.getAnim())) != slopedAnim) {
                     slopedAnim--;
                     switch(baseAnim) {
                         case ANIM_WALK:
                             if (slopedAnim < ANIM_WALK_SLOPED) {
                                 slopedAnim = ANIM_WALK;
                             }
                             break;
                         case ANIM_RUN:
                             if (slopedAnim < ANIM_RUN_SLOPED) {
                                 slopedAnim = ANIM_RUN;
                             }
                             break;
                         case ANIM_DASH:
                             if (slopedAnim < ANIM_DASH_SLOPED) {
                                 slopedAnim = ANIM_DASH;
                             }
                             break;
                         case ANIM_SPIN:
                             if (slopedAnim < ANIM_SPIN_SLOPED) {
                                 slopedAnim = ANIM_SPIN;
                             }
                         }

                     this.setAnim(slopedAnim, ANIM_KEEP_MOTION);
                  }

                  // Moving down with no special animation: switch to a falling animation and face the direction of motion
                  if (this.velY >= 0
                     && this.getAnim() != ANIM_SPIN
                     && this.getAnim() != ANIM_DASH
                     && this.getAnim() != ANIM_FALL
                     && (this.stateArg & (AIR_NO_GRAVITY | AIR_NO_CONTROL_FALLING | AIR_NO_CONTROL_RISING)) == 0
                     && this.getAnim() != ANIM_GROUND_POUND_FALL
                     && (this.stateArg & AIR_ROLL_JUMP) == 0) {
                     if (this.getAnim() == ANIM_HANG_IDLE || this.getAnim() == ANIM_HANG_MOVE) {
                        this.setAnim(ANIM_FALL, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
                     } else if ((this.stateArg & (AIR_JUMPED | 32)) != 0) {
                        this.setAnim(ANIM_FALL_AFTER_JUMP, ANIM_KEEP_MOTION);
                     } else {
                        this.setAnim(ANIM_FALL, ANIM_KEEP_MOTION);
                     }

                     this.drawFlags |= DRAW_HOLD_LAST_FRAME;
                     if ((this.drawFlags & DRAW_FLIP_X) == 0 && this.velX < 0 || (this.drawFlags & DRAW_FLIP_X) != 0 && this.velX > 0) {
                        this.reverseFacing();
                     }
                  }
               }
            }
         }
      }
   }

   /** State 19 (hurt): falls with GRAVITY_HURT until it lands, then returns to the ground state (or dies if marked). Inlined by the original's optimizer. */
   private void updateHurt() {
      this.handleGroundControls();
      if (this.velY == 0 && (this.tileCollisionResults[TILE_ROW_GROUND][TILE_SUMMARY] & TILE_HIT_SOLID) != 0) {
         this.yFixed += this.bbox[BOX_BOTTOM];
         int px = stages125On ? 205 : 256; // PORT (stages125): one of the 240x320 build's pixels
         this.yFixed = ((this.yFixed + this.bbox[BOX_BOTTOM] + px >> 8) / 16 << 8 << 4) - px - this.bbox[BOX_BOTTOM];
         this.setPlayerState(STATE_GROUND, 0);
         this.setAnim(ANIM_IDLE, 0);
         if (this.checkDestroyed()) {
            return;
         }
      }

      this.velY += GRAVITY_HURT;
   }

   /** State 7: swinging on the attached actor; a jump key (up, or keypad 1 / 3 for a diagonal) jumps off it. Inlined by the original's optimizer. */
   private void updateSwinging() {
      boolean jumpUp = Game.isKeyMaskActive(KEYS_UP, false);
      boolean jumpLeft = Game.isKeyMaskActive(KEY_NUM1, false);
      boolean jumpRight = Game.isKeyMaskActive(KEY_NUM3, false);
      if (this.attachedActor != null) {
         this.attachedActor.positionActorAtAngle(this);
      }

      if (jumpUp || jumpLeft || jumpRight) {
         this.setPlayerState(STATE_AIRBORNE, AIR_HOMING_READY | AIR_JUMP_HELD | AIR_JUMPED);
         this.params[P_JUMP_START_ANIM] = 0;
         this.velY -= SWING_JUMP_SPEED;
         if (jumpLeft) {
            this.velX -= SWING_JUMP_PUSH_X;
            this.drawFlags |= DRAW_FLIP_X;
         }

         if (jumpRight) {
            this.velX += SWING_JUMP_PUSH_X;
            this.drawFlags &= ~DRAW_FLIP_X;
         }

         this.params[P_JUMP_KEYS] = jumpUp ? KEYS_UP : (jumpLeft ? KEY_NUM1 : KEY_NUM3);
         int swingFrameCount = Actor.player.sprite.getAFrameCount(ANIM_SWING);
         int swingFrame = this.attachedActor.params[SWING_ANGLE] / 2275;
         if (stages125On) { // PORT (stages125): the 240x320 build's swing (see Actor.updateSwingingActor)
            swingFrameCount = unleashed.stages125.Stages125.SWING_FRAMES;
            swingFrame = this.attachedActor.params[SWING_ANGLE] / unleashed.stages125.Stages125.SWING_STEP;
         }
         int lastSwingFrame = swingFrameCount / 2 - 1;
         if (Math.abs(swingFrame) >= lastSwingFrame) {
            this.drawFlags &= ~DRAW_FLIP_X;
            this.velX = SWING_FLING_SPEED_X;
            this.velY = -SWING_JUMP_SPEED;
            if (swingFrame < 0) {
               this.drawFlags |= DRAW_FLIP_X;
               this.velX = -this.velX;
            }
         }

         if (hasAbilityFlag(ABILITY_GRAB)) {
            this.setAnim(ANIM_WEREHOG_JUMP, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
         } else {
            this.setAnim(ANIM_SPIN, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
         }

         this.attachedActor.state = 2;
         this.attachedActor = null;
      }
   }

   /** State 5: grab and launch from the grabbed actor (animations 176 and 248). Inlined by the original's optimizer. */
   private void updateGrabLaunch() {
      switch (this.getAnim()) {
         case ANIM_GRAB_LAUNCH:
            if (this.hasAnimationCompleted()) {
               this.setPlayerState(STATE_AIRBORNE, AIR_GRAB_LAUNCHED);
               this.setAnim(ANIM_WEREHOG_JUMP, 0);
               int launchSpeedX = GRAB_LAUNCH_SPEED * GameLib.sin(this.params[P_LAUNCH_ANGLE]) >> 8;
               this.velX = Math.max(Math.abs(launchSpeedX), GRAB_LAUNCH_MIN_SPEED_X);
               if ((this.drawFlags & DRAW_FLIP_X) != 0) {
                  this.velX = -this.velX;
               }

               this.velY = -GRAB_LAUNCH_SPEED;
            }
            break;
         case ANIM_GRAB:
            if (this.hasAnimationCompleted()) {
               if (pendingInteractionActor.type == TYPE_SWING) {
                  this.attachedActor = pendingInteractionActor;
                  this.attachedActor.params[SWING_PLAYER_LINK] = 0;
                  this.attachedActor.state = 1;
                  this.attachedActor.positionActorAtAngle(this);
                  this.attachedActor.params[SWING_DIRECTION] = (this.drawFlags & DRAW_FLIP_X) == 0 ? 0 : 1;
                  this.attachedActor.params[SWING_ANGLE] = ((this.drawFlags & DRAW_FLIP_X) == 0 ? -1 : 1)
                     * (
                        GameLib.ANGLE_90
                           - GameLib.atan2(
                                 Math.abs(this.xFixed - pendingInteractionActor.xFixed), Math.abs(pendingInteractionActor.yFixed - this.yFixed)
                              )
                              % GameLib.ANGLE_90
                     );
                  this.attachedActor.params[SWING_ANGLE] <<= 8;
                  this.state = STATE_SWINGING;
                  this.setAnim(ANIM_SWING, 0);
                  this.attachedActor.updateAttachedPlayerFrame();
               } else {
                  this.xFixed = pendingInteractionActor.xFixed;
                  this.yFixed = pendingInteractionActor.yFixed;
                  this.velX = 896;
                  this.params[P_LAUNCH_ANGLE] = GameLib.ANGLE_90 / 2;
                  Actor.player.setPlayerState(STATE_GRAB_LAUNCH, 0);
                  Actor.player.setAnim(ANIM_GRAB_LAUNCH, ANIM_PLAY_ONCE);
               }

               pendingInteractionActor = null;
            }
         default:
            return;
      }
   }

   /**
    * State 11: moves toward {@code pendingInteractionActor} (animation 233), then plays the animation saved in
    * stateArg and enters the combo state. Inlined by the original's optimizer.
    */
   private void updateGrabbedPull() {
      // Declared here, not in the block, so javac's jump layout matches the original's.
      int targetX;
      int contactX;
      switch (this.getAnim()) {
         case ANIM_APPROACH_TARGET:
            if (this.velX != 0) {
               // ORIGINAL BEHAVIOR: adds and removes velX again (no net effect).
               this.xFixed += this.velX;
               this.xFixed -= this.velX;
               targetX = pendingInteractionActor.xFixed;
               if (this.velX > 0) {
                  contactX = targetX + pendingInteractionActor.bbox[BOX_LEFT];
               } else {
                  contactX = targetX + pendingInteractionActor.bbox[BOX_RIGHT];
               }

               if (this.moveTowardPosition(contactX, pendingInteractionActor.yFixed, APPROACH_SPEED)) {
                  this.xFixed = contactX;
                  if (this.velX > 0) {
                     this.xFixed -= this.bbox[BOX_RIGHT];
                  } else {
                     this.xFixed -= this.bbox[BOX_LEFT];
                  }

                  pendingInteractionActor = null;
                  this.velX = 0;
               }
            } else {
               this.setAnim(this.stateArg, ANIM_PLAY_ONCE);
               this.setPlayerState(STATE_COMBO, COMBO_ATTACKING);
            }
         default:
            return;
      }
   }

   /** Applies the current state's movement rules (acceleration, gravity, air control). Inlined by the original's optimizer. */
   private void applyStateMovement() {
      switch (this.state) {
         case STATE_GROUND:
         case STATE_ON_ACTOR:
            this.applyGroundMovement();
            break;
         case STATE_ON_PATH:
         case STATE_ON_KIND1_PATH:
            this.applyPathMovement();
            break;

         case STATE_AIRBORNE:
            // Airborne: gravity (none with AIR_NO_GRAVITY; a grab launch also skips the air control below)
            label770: {
               Player self;
               if (((self = this).stateArg & AIR_NO_GRAVITY) == 0) {
                  short gravity = GRAVITY;
                  short jumpGravity = GRAVITY_JUMP;
                  short heavyGravity = GRAVITY_HEAVY;
                  if ((self.stateArg & AIR_IN_WATER) != 0) {
                     gravity = GRAVITY_WATER;
                     jumpGravity = GRAVITY_JUMP_WATER;
                     heavyGravity = GRAVITY_HEAVY_WATER;
                  }

                  if ((self.stateArg & AIR_JUMPED) != 0) {
                     self.velY += jumpGravity;
                  } else if ((self.stateArg & AIR_HEAVY_GRAVITY) != 0) {
                     self.velY += heavyGravity;
                  } else {
                     if ((self.stateArg & AIR_GRAB_LAUNCHED) != 0) {
                        self.velY += gravity;
                        break label770;
                     }

                     self.velY += gravity;
                  }
               }

               // Air control: speed up toward the facing direction, slow down when pressing against it, drag otherwise
               if ((self.stateArg & (AIR_NO_CONTROL_RISING | AIR_NO_CONTROL_FALLING)) != (AIR_NO_CONTROL_RISING | AIR_NO_CONTROL_FALLING)) {
                  int baseAnim = getBaseAnimationId(self.getAnim());
                  int speedLimit = MAX_AIR_SPEED_X;
                  if (baseAnim == ANIM_DASH) {
                     speedLimit = SPEED_UNLIMITED;
                  }

                  boolean pressingAheadFacingRight = (self.drawFlags & DRAW_FLIP_X) == 0 && Game.isKeyMaskActive(KEYS_RIGHT_ANY, true);
                  boolean pressingAheadFacingLeft = (self.drawFlags & DRAW_FLIP_X) != 0 && Game.isKeyMaskActive(KEYS_LEFT_ANY, true);
                  if (((self.stateArg & AIR_NO_CONTROL_RISING) == 0 || self.velY > 0) && ((self.stateArg & AIR_NO_CONTROL_FALLING) == 0 || self.velY < 0) && baseAnim != ANIM_GROUND_POUND_FALL) {
                     if (pressingAheadFacingRight || pressingAheadFacingLeft) {
                        short airAccel = AIR_ACCEL;
                        if ((self.stateArg & AIR_WEAK_RISE_CONTROL) != 0 && self.velY < 0) {
                           airAccel = AIR_ACCEL_WEAK;
                        }

                        self.adjustFacingRelativeVelocityX(airAccel, true, false, MAX_AIR_SPEED_X);
                     } else if (self.isPressingAgainstFacing(true)) {
                        self.adjustFacingRelativeVelocityX(AIR_ACCEL, false, false, speedLimit);
                     } else if ((self.stateArg & (AIR_JUMP_HELD | AIR_ROLL_JUMP)) == 0) {
                        self.adjustFacingRelativeVelocityX(AIR_DRAG, false, true, speedLimit);
                     }
                  }

                  // Cap the falling speed (only on this path; see MAX_FALL_SPEED)
                  if (self.velY >= MAX_FALL_SPEED && !stages125On) { // PORT (stages125): no cap in the 240x320 build
                     self.velY = MAX_FALL_SPEED;
                  }
               }
            }
            break;
         case STATE_SWINGING:
            this.velX = this.velY = 0;
            break;
         case 4:
         case STATE_GRAB_LAUNCH:
         case 6:
         case 8:
         case 9:
         case STATE_COMBO:
         case STATE_APPROACH_TARGET:
         case 12:
         case 13:
         case 14:
         case 15:
         default:
            break;
      }
   }

   /** States 0 and 3: ground acceleration, braking and turning. Inlined by the original's optimizer. */
   private void applyGroundMovement() {
      // Braking (or starting a chain / turn strike): slow down only
      if (this.getAnim() == ANIM_BRAKE || this.getAnim() == ANIM_BRAKE_FAST || this.getAnim() == ANIM_CHAIN_START || this.getAnim() == ANIM_TURN_STRIKE) {
         if (hasAbilityFlag(ABILITY_BOOST)) {
            this.adjustFacingRelativeVelocityX(BRAKE_DECEL_BOOST, false, true, this.maxMoveSpeedFixed);
         } else {
            this.adjustFacingRelativeVelocityX(BRAKE_DECEL, false, true, this.maxMoveSpeedFixed);
         }

         // The original's jump layout needs this return (an extra jump that its optimizer shortened only once).
         return;
      } else {
         if (this.updateSpeedAnimation(Math.abs(this.velX))) {
            if (!isActionChainAnimation(this.getAnim()) && hasAbilityFlag(ABILITY_COMBAT) && Game.isKeyMaskActive(KEYS_FIRE, true)) {
               this.beginActionChain();
            }

            // isPressingTowardFacing/isPressingAgainstFacing mean toward/against the facing (see their Javadoc)
            if (this.isPressingTowardFacing(true)) {
               this.adjustFacingRelativeVelocityX(GROUND_ACCEL, true, true, this.maxMoveSpeedFixed);
            } else if (this.isPressingAgainstFacing(true)) {
               if (this.getAnim() == ANIM_SPIN) {
                  this.adjustFacingRelativeVelocityX(GROUND_FRICTION, false, true, 4076);
               } else {
                  if (this.getAnim() == ANIM_WALK) {
                     this.setAnim(ANIM_IDLE, 0);
                  }

                  if (isActionChainAnimation(this.getAnim())) {
                     this.reverseFacing();
                  } else if (this.getAnim() != ANIM_WALK) {
                     this.beginBrakeOrTurnAnimation();
                  }
               }
            } else if (this.velX > MAX_SPEED_BOOST) {
               if (stages125SpinDashTimer <= 0) { // PORT (stages125): none just after a spin dash (only ever set on a 240x320 stage)
                  this.adjustFacingRelativeVelocityX(OVERSPEED_DECEL, false, true, this.maxMoveSpeedFixed);
               }
            } else if (this.getAnim() != ANIM_SPIN && (this.getAnim() == ANIM_WALK || this.getAnim() == ANIM_RUN)) {
               this.adjustFacingRelativeVelocityX(RUN_FRICTION, false, true, this.maxMoveSpeedFixed);
            } else {
               this.adjustFacingRelativeVelocityX(GROUND_FRICTION, false, true, this.maxMoveSpeedFixed);
            }
         }

         // Never move backward relative to the facing
         if ((this.drawFlags & DRAW_FLIP_X) != 0 && this.velX > 0) {
            this.velX = 0;
         }

         if ((this.drawFlags & DRAW_FLIP_X) == 0 && this.velX < 0) {
            this.velX = 0;
         }
      }
   }

   /** States 1 and 2: speed along the current path, slope handling and falling off steep segments. Inlined by the original's optimizer. */
   private void applyPathMovement() {
      if ((Actor.getPathFlags(this.pathIndex) & PATH_FLAG_AUTO_SPIN) != 0) {
         this.pathSpeedFixed = AUTO_SPIN_PATH_SPEED;
      } else {
         boolean controllable = this.updateSpeedAnimation(this.pathSpeedFixed);
         if (this.hasCurrentSegmentFlag256()) {
            controllable = true;
         }

         // Work out whether the input speeds up or slows down along the path (accounting for inverted segments and for paths drawn right to left)
         if (controllable) {
            boolean invertedSegment = (Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 32768) != 0;
            boolean speedUp = false;
            boolean slowDown = false;
            boolean facingRight = (this.drawFlags & DRAW_FLIP_X) == 0;
            boolean wasMovingRight = this.params[P_PREV_VEL_X] > 0;
            speedUp = this.isPressingTowardFacing(true);
            slowDown = this.isPressingAgainstFacing(true);
            // Acceleration, braking and friction along the path
            if (speedUp) {
               speedUp = this.params[P_PREV_VEL_X] == 0 ? true : (facingRight ? wasMovingRight : !wasMovingRight);
               if (invertedSegment) {
                  speedUp = !speedUp;
               }

               slowDown = !speedUp;
            } else if (slowDown && this.stateArg != PATH_SLIDING_BACK) {
               if (this.params[P_PREV_VEL_X] == 0) {
                  speedUp = false;
               } else if (facingRight) {
                  speedUp = !wasMovingRight;
               } else {
                  speedUp = wasMovingRight;
               }

               if (invertedSegment) {
                  speedUp = !speedUp;
               }

               slowDown = !speedUp;
            }

            if ((speedUp || slowDown) && !invertedSegment) {
               Actor.loadSegmentEndpoints(this.pathIndex, this.pathSegmentIndex);
               if (Actor.segmentStartXFixed != Actor.segmentEndXFixed) {
                  boolean segmentRunsLeft = Actor.segmentStartXFixed > Actor.segmentEndXFixed;
                  Actor.loadSegmentEndpoints(this.pathIndex, 0);
                  if (segmentRunsLeft != Actor.segmentStartXFixed > Actor.segmentEndXFixed || Actor.segmentStartXFixed > Actor.segmentEndXFixed) {
                     boolean swap = speedUp;
                     speedUp = slowDown;
                     slowDown = swap;
                  }
               }
            }

            if (!isActionChainAnimation(this.getAnim()) && hasAbilityFlag(ABILITY_COMBAT) && Game.isKeyMaskActive(KEYS_FIRE, true)) {
               this.beginActionChain();
            }

            if (speedUp) {
               if ((Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 2048) == 0 || this.hasCurrentSegmentFlag256()) {
                  if ((Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 512) != 0) {
                     this.pathSpeedFixed += PATH_ACCEL_FLAG512;
                  } else {
                     this.pathSpeedFixed += PATH_ACCEL;
                  }
               } else {
                  this.pathSpeedFixed += PATH_ACCEL_FLAG2048;
               }
            } else if (this.isFollowingPath() && (Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 512) == 0) {
               if (this.getAnim() == ANIM_BRAKE_FAST || this.getAnim() == ANIM_BRAKE || this.getAnim() == ANIM_CHAIN_START || this.getAnim() == ANIM_TURN_STRIKE) {
                  if (hasAbilityFlag(ABILITY_BOOST)) {
                     this.pathSpeedFixed -= BRAKE_DECEL_BOOST;
                  } else {
                     this.pathSpeedFixed -= BRAKE_DECEL;
                  }
               } else {
                  if (slowDown) {
                     if (this.getAnim() == ANIM_SPIN) {
                        this.pathSpeedFixed -= PATH_SLOW_SPIN;
                     } else if (this.hasCurrentSegmentFlag256()) {
                        this.pathSpeedFixed -= PATH_SLOW_FLAG256;
                     } else if (this.isOnPathFlag2048()) {
                        this.pathSpeedFixed -= PATH_SLOW_FLAG2048;
                     } else {
                        if (isActionChainAnimation(this.getAnim())) {
                           // ORIGINAL BEHAVIOR: leftover debug print.
                           System.out.println("turn!!!!!!!!!!!!!!!!!!");
                           this.reverseFacing();
                           this.pathSpeedFixed = PATH_ACCEL;
                           return;
                        }

                        if (!this.requiresSlopeMotion()) {
                           this.beginBrakeOrTurnAnimation();
                        }
                     }
                  } else if (this.pathSpeedFixed > MAX_SPEED_BOOST) {
                     if (!stages125On || stages125SpinDashTimer <= 0) { // PORT (stages125): none just after a spin dash there
                        this.pathSpeedFixed -= OVERSPEED_DECEL;
                     }
                  } else if (this.stateArg == PATH_SLIDING_BACK) {
                     if (!this.requiresSlopeMotion()) {
                        this.pathSpeedFixed -= PATH_SLIDE_BACK_DECEL;
                     }
                  } else if (!this.requiresSlopeMotion()) {
                     if (this.getAnim() == ANIM_WALK || this.getAnim() == ANIM_RUN) {
                        this.pathSpeedFixed -= RUN_FRICTION;
                     } else if (this.hasCurrentSegmentFlag256()) {
                        this.pathSpeedFixed -= PATH_FRICTION_FLAG256;
                     } else if (this.isOnPathFlag2048()) {
                        this.pathSpeedFixed -= PATH_FRICTION_FLAG2048;
                     } else {
                        this.pathSpeedFixed -= PATH_FRICTION;
                     }
                  }
               }
            }

            if (this.pathSpeedFixed < 0) {
               this.pathSpeedFixed = 0;
            }

            if (this.pathSpeedFixed > this.maxMoveSpeedFixed) {
               this.pathSpeedFixed = this.maxMoveSpeedFixed;
            }

            if (this.getAnim() == ANIM_BRAKE_FAST || this.getAnim() == ANIM_BRAKE || this.getAnim() == ANIM_CHAIN_START || this.getAnim() == ANIM_TURN_STRIKE || this.getAnim() == ANIM_HANG_IDLE) {
               int unused = 0;
               return;
            }

            if (this.getAnim() == ANIM_HANG_MOVE) {
               if (this.pathSpeedFixed == 0) {
                  this.setAnim(ANIM_HANG_IDLE, 0);
               }
               return;
            }
         }

         // Slope pull (six times stronger going downhill), then fall off a steep segment when too slow
         label827:
         if (this.isFollowingPath()) {
            if (this.getAnim() != ANIM_IDLE
               && this.getAnim() != 10
               && this.getAnim() != 11
               && (this.pathSpeedFixed != 0 || (Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 512) != 0)) {
               int slopePull = this.pathSlopeAccelerationFixed;
               if (this.velY >= 0 && slopePull > 0 && this.stateArg != PATH_SLIDING_BACK) {
                  slopePull *= 6;
               }

               this.pathSpeedFixed += slopePull;
            }

            if (this.pathSpeedFixed < 0) {
               this.pathSpeedFixed = 0;
            }

            if (this.pathSpeedFixed > this.maxMoveSpeedFixed) {
               this.pathSpeedFixed = this.maxMoveSpeedFixed;
            }

            if (this.pathSpeedFixed < MIN_PATH_SPEED || this.pathSpeedFixed < MIN_FLAG4096_PATH_SPEED && (Actor.getPathFlags(this.pathIndex) & PATH_FLAG_NEEDS_SPEED) != 0) {
               if ((Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 512) != 0) {
                  if (this.pathSpeedFixed == 0) {
                     this.reverseFacing();
                     this.pathSpeedFixed += PATH_ACCEL;
                     break label827;
                  }
               } else if ((
                     (Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 32768) != 0
                        || (Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 256) != 0
                  )
                  && (this.velY <= 0 || (Actor.getSegmentFlags(this.pathIndex, this.pathSegmentIndex) & 256) != 0)) {
                  Actor.loadSegmentEndpoints(this.pathIndex, this.pathSegmentIndex);
                  if (Math.abs(Actor.segmentStartXFixed - Actor.segmentEndXFixed) << 2
                     > Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed)) {
                     Actor.writeSegmentNormalVelocity(PATH_FALL_OFF_SPEED, this.pathIndex, this.pathSegmentIndex);
                     this.velX = Actor.scratchInts[SCRATCH_VEL_X] * 3 / 4;
                     if (Math.abs(this.velX) < 768) {
                        this.velX = Actor.scratchInts[SCRATCH_VEL_X];
                     }

                     if (this.hasCurrentSegmentFlag256()) {
                        this.velX = 0;
                     }

                     this.velY = Actor.scratchInts[SCRATCH_VEL_Y];
                     this.setPlayerState(STATE_AIRBORNE, AIR_NO_CONTROL_RISING | AIR_NO_CONTROL_FALLING);
                     this.params[P_JUMP_START_ANIM] = 0;
                     this.xFixed += (this.bbox[BOX_LEFT] + this.bbox[BOX_RIGHT]) / 2;
                     this.yFixed += this.bbox[BOX_BOTTOM];
                     this.setAnim(ANIM_FALL, ANIM_KEEP_MOTION);
                     this.pathIndex = -1;
                     break label827;
                  }
               }
            }

            // Stopped on the path: slide back down a steep slope, or settle into the idle pose
            label793:
            if (this.pathSpeedFixed == 0) {
               if (this.stateArg == PATH_SLIDING_BACK) {
                  this.pathForward = !this.pathForward;
                  this.setAnim(ANIM_IDLE, 0);
               }

               this.stateArg = 0;
               boolean reprojectDirection = true;
               if (this.requiresSlopeMotion()) {
                  if (this.pathSlopeAccelerationFixed < 0) {
                     // PORT (stages125, docs/STAGES125.md): the 240x320 build turns round here whatever is pressed
                     // (and does not slide back)
                     if (stages125On || this.isPressingAgainstFacing(true)) {
                        this.reverseFacing();
                        break label793;
                     }

                     this.pathForward = !this.pathForward;
                     this.updatePathSlopeAcceleration();
                     this.pathSpeedFixed = MIN_PATH_SPEED;
                     this.stateArg = PATH_SLIDING_BACK;
                  } else {
                     this.updatePathSlopeAcceleration();
                     this.pathSpeedFixed = stages125On ? 1024 : 896; // PORT (stages125): that build's start down a slope
                  }

                  reprojectDirection = false;
               } else if (this.getAnim() != 11
                  && this.getAnim() != 10
                  && this.getAnim() != ANIM_IDLE
                  && this.getAnim() != ANIM_SPIN
                  && this.getAnim() != ANIM_SPIN_DASH_CHARGE
                  && this.getAnim() != ANIM_CROUCH
                  && this.getAnim() != ANIM_ARM_CHARGE
                  && this.getAnim() != ANIM_ARM_CHARGE_START
                  && this.getAnim() != 177
                  && this.getAnim() != ANIM_GROUND_POUND_LAND
                  && (this.getAnim() < 183 || this.getAnim() > 196)
                  && this.getAnim() != 197
                  && this.getAnim() != 198
                  && this.getAnim() != ANIM_CHAIN_START
                  && this.getAnim() != ANIM_TURN_STRIKE
                  && this.getAnim() != ANIM_CHAIN_A
                  && this.getAnim() != ANIM_CHAIN_B
                  && this.getAnim() != ANIM_CHAIN_END
                  && this.getAnim() != ANIM_HANG_IDLE
                  && this.getAnim() != ANIM_HANG_MOVE) {
                  if (this.usesInclinedIdlePose()) {
                     this.setAnim(this.selectPathAnimation(10), ANIM_NO_PATH_VARIANT);
                  } else {
                     this.setAnim(ANIM_IDLE, ANIM_NO_PATH_VARIANT);
                  }
               }

               if (reprojectDirection) {
                  this.pathForward = this.projectVelocityOntoPath(this.pathIndex, this.pathSegmentIndex, 0, 0, (this.drawFlags & DRAW_FLIP_X) == 0);
               }
            }
         }
      }
   }

   /**
    * The player's per-frame update (overrides Actor's): timers, debug free movement, freeze, the death
    * sequence, the current state's controls, the top speed and the state's movement rules.
    */
   final void updateActor() {
      if (stages125On && this.getAnim() == ANIM_S125_PROTECTION) {
         this.stages125ProtectionPose();
         return;
      }
      this.handleActorCollisions();
      // Count down the hurt, timed-protection and forced-input timers, and remember this frame's motion
      if (super.params[P_HURT_COOLDOWN] > 0) {
         super.params[P_HURT_COOLDOWN]--;
      }

      if (super.params[P_TIMED_PROTECTION_FRAMES] > 0) {
         super.params[P_TIMED_PROTECTION_FRAMES]--;
      }

      if (super.params[P_FORCED_INPUT_FRAMES] > 0) {
         super.params[P_FORCED_INPUT_FRAMES]--;
      }

      super.params[P_PREV_VEL_X] = super.velX;
      super.params[P_PREV_VEL_Y] = super.velY;
      super.params[P_PREV_X] = super.xFixed;
      super.params[P_PREV_Y] = super.yFixed;
      super.pathXFixed = super.xFixed;
      super.pathYFixed = super.yFixed;
      aimTarget = null;
      // Debug flag 0: free movement, one tile per frame, no physics
      if (Game.isDebugFlagSet(0)) {
         if (Game.isKeyMaskActive(KEYS_LEFT, true)) {
            super.xFixed -= TILE_SIZE_FIXED;
         }

         if (Game.isKeyMaskActive(KEYS_RIGHT, true)) {
            super.xFixed += TILE_SIZE_FIXED;
         }

         if (Game.isKeyMaskActive(KEYS_UP, true)) {
            super.yFixed -= TILE_SIZE_FIXED;
         }

         if (Game.isKeyMaskActive(KEYS_DOWN, true)) {
            super.yFixed += TILE_SIZE_FIXED;
         }

         this.updateBoundingBox();
         super.state = STATE_GROUND;
         return;
      } else if (super.params[P_FROZEN] == 1) {
         super.xFixed = super.params[P_PREV_X];
         super.yFixed = super.params[P_PREV_Y];
         return;
      } else {
         // PORT (stages125, docs/STAGES125.md): the 240x320 build puts the player under the ground layer
         // on a segment with flag 512 (behind the scenery there, e.g. on rails and through loops)
         super.layer = (byte) (stages125On && this.isOnSegmentFlag512() ? -10 : PLAYER_LAYER);
         // Never set in this class: makes a diagonal jump key held toward the facing count as the d-pad direction
         if ((syntheticDirectionInputFlags & 1) != 0) {
            if (Game.isKeyMaskActive(KEY_NUM3, true) && (super.drawFlags & DRAW_FLIP_X) == 0 || Game.isKeyMaskActive(KEY_NUM1, true) && (super.drawFlags & DRAW_FLIP_X) != 0) {
               if ((super.drawFlags & DRAW_FLIP_X) == 0) {
                  Game.keysDown |= KEY_RIGHT;
               } else {
                  Game.keysDown |= KEY_LEFT;
               }
            } else {
               syntheticDirectionInputFlags &= -2;
               Game.keysDown &= ~KEY_LEFT;
            }
         }

         // Dying: when the death animation ends, restart with one life less or fail the level
         if (super.state == STATE_DEAD) {
            super.drawFlags &= -33554433;
            super.params[P_TIMED_PROTECTION_FRAMES] = 0;
            super.params[P_SHIELD] = 0;
            if (this.hasAnimationCompleted()) {
               if (super.params[P_LIVES] > 0) {
                  int livesLeft = super.params[P_LIVES];
                  if (Game.isBossStage(Game.levelIndex)) {
                     Game.restartLevelState(0);
                  } else {
                     Game.restartLevelState(1);
                  }

                  livesLeft--;
                  Actor.player.params[P_LIVES] = livesLeft;
                  return;
               }

               Game.onLevelFailed();
               return;
            }

            return;
         }

         if (this.checkLethalTileContact()) {
            return;
         }

         // The current state's controls
         switch (super.state) {
            case STATE_GROUND:
               this.handleGroundControls();
               break;
            case STATE_ON_ACTOR:
               this.updateOnAttachedActor();
               break;
            case STATE_AIRBORNE:
               this.updateAirborne();
               break;
            case STATE_ON_PATH:
               this.handlePathControls();
               break;
            case STATE_ON_KIND1_PATH:
               this.handlePathControls();
               break;
            case STATE_HURT:
               this.updateHurt();
               break;
            case STATE_SWINGING:
               this.updateSwinging();
               break;
            case STATE_GRAB_LAUNCH:
               this.updateGrabLaunch();
               break;
            case STATE_COMBO:
               this.updateComboAnimation(false);
               break;
            case STATE_APPROACH_TARGET:
               this.updateGrabbedPull();
               break;
            case 4:
            case 6:
            case 8:
            case 9:
            case 12:
            case 13:
            case 14:
            case 15:
            case 17:
            case 18:
            default:
               break;
         }

         // Top speed for this frame (applyMeteredSpeedBoost may raise it)
         if (hasAbilityFlag(ABILITY_BOOST)) {
            if (stages125On && (this.stages125BoostTimer > 0 || this.getAnim() == ANIM_SPIN)) {
               // PORT (stages125): the 240x320 build keeps the boost's top speed for 30 updates after the
               // boost (or a homing attack), and while in the ball
               this.maxMoveSpeedFixed = BOOST_SPEED;
            } else if (this.isFollowingPath()) {
               this.maxMoveSpeedFixed = MAX_SPEED_BOOST;
            } else {
               this.maxMoveSpeedFixed = MAX_SPEED_BOOST;
            }
         } else if (this.isOnPathFlag2048()) {
            this.maxMoveSpeedFixed = MAX_SPEED_HANGING;
         } else {
            this.maxMoveSpeedFixed = MAX_SPEED;
         }

         this.applyStateMovement();

         Actor.player.keepInsideUpdateRect();
      }
   }

   /** Keeps this player inside the update area when params[P_KEEP_IN_UPDATE_RECT] asks for it, then applies the camera region's bounds. Inlined by the original's optimizer. Widescreen: the original's 176-pixel view (Game.logicViewRect), not the wider picture. */
   private void keepInsideUpdateRect() {
      if (super.params[P_KEEP_IN_UPDATE_RECT] == 1) {
         if (super.xFixed < Game.logicViewRect[BOX_LEFT] + TILE_SIZE_FIXED) {
            super.xFixed = Game.logicViewRect[BOX_LEFT] + TILE_SIZE_FIXED;
         } else if (super.xFixed > Game.logicViewRect[BOX_RIGHT] - TILE_SIZE_FIXED) {
            super.xFixed = Game.logicViewRect[BOX_RIGHT] - TILE_SIZE_FIXED;
         }

         if (super.bbox[BOX_TOP] < Game.logicViewRect[BOX_TOP]) {
            super.yFixed += (Game.logicViewRect[BOX_TOP] - super.bbox[BOX_TOP]);
         } else if (super.bbox[BOX_BOTTOM] > Game.logicViewRect[BOX_BOTTOM]) {
            super.yFixed -= (super.bbox[BOX_BOTTOM] - Game.logicViewRect[BOX_BOTTOM]);
         }
      }

      if (Game.activeCameraRegionActor != null && Game.activeCameraRegionActor.state == 1) {
         Game.activeCameraRegionActor.enforceHorizontalCameraBounds(this);
      }
   }

   /**
    * Changes the player's state and stateArg, remembering the old pair in
    * previousState/previousStateArg. On a path (or with the state's top bit set) it turns off tile
    * collision bits 16/32/64 and picks the path's special animation; off a path it turns them on and
    * detaches from the path.
    */
   public final void setPlayerState(int newState, int newStateArg) {
      if (super.type == TYPE_PLAYER) {
         this.previousState = super.state;
         this.previousStateArg = super.stateArg;
      }

      super.state = newState;
      super.stateArg = newStateArg;
      if (super.type == TYPE_PLAYER) {
         if (Actor.player.isFollowingPath() || (super.state & -2147483648) != 0) {
            super.tileCollisionFlags &= -113;
            if (this.isOnSegmentFlag512()) {
               if (super.pathSpeedFixed < MIN_PATH_SPEED) {
                  super.pathSpeedFixed = MIN_PATH_SPEED;
               }

               this.setAnim(69, ANIM_KEEP_MOTION);
            } else if (this.isOnPathFlag4096()) {
               this.setAnim(68, ANIM_KEEP_MOTION);
            } else if (this.isOnPathFlag2048()) {
               this.setAnim(ANIM_HANG_IDLE, 0);
            } else if (this.previousState == STATE_COMBO) {
               this.setAnim(ANIM_IDLE, 0);
            }
         } else {
            super.tileCollisionFlags |= 112;
            super.pathIndex = -1;
         }

         if (super.state == STATE_GROUND) {
            excludedPathSegmentKey = -1;
         }
      }
   }

   /**
    * Moves between the idle, walk, run and dash animations (and similar pairs) according to {@code
    * speed}, repeating until the animation settles; returns whether the current animation lets the
    * player accelerate or brake.
    */
   private boolean updateSpeedAnimation(int speed) {
      boolean allowsControl = false;
      int animBefore;
      int anim = animBefore = this.getAnim();
      boolean pressingAhead = this.isPressingTowardFacing(true);
      if (this.isFollowingPath()) {
         anim = getBaseAnimationId(this.getAnim());
      }

      switch(anim) {
          case ANIM_GROUND_POUND_LAND:
              return false;
          case ANIM_IDLE:
          case 10:
          case 11:
              if (speed != 0) {
                  this.setAnim(ANIM_WALK, ANIM_KEEP_MOTION);
                  allowsControl = true;
              }
              break;
          case ANIM_WALK:
              if (speed >= RUN_SPEED) {
                  this.setAnim(ANIM_RUN, ANIM_KEEP_MOTION);
              } else {
                  allowsControl = true;
              }
              break;
          case ANIM_RUN:
              if (speed >= DASH_SPEED) {
                  this.setAnim(ANIM_DASH, ANIM_KEEP_MOTION);
              } else if (speed < RUN_SPEED && !pressingAhead) {
                  this.setAnim(ANIM_WALK, ANIM_KEEP_MOTION);
              } else {
                  allowsControl = true;
              }
              break;
          case ANIM_SPIN:
              if (speed < SPIN_UNCURL_SPEED && !pressingAhead) { // PORT (stages125): 392, that build 512
                  this.setAnim(ANIM_WALK, ANIM_KEEP_MOTION);
              } else {
                  allowsControl = true;
              }
              break;
          case ANIM_DASH:
              if (speed < DASH_SPEED && !pressingAhead) {
                  this.setAnim(ANIM_RUN, ANIM_KEEP_MOTION);
              } else {
                  allowsControl = true;
              }
              break;
          case 68:
              allowsControl = true;
              break;
          case ANIM_HANG_IDLE:
              if (speed != 0) {
                  this.setAnim(ANIM_HANG_MOVE, ANIM_KEEP_VEL_X | ANIM_KEEP_PATH_SPEED);
                  allowsControl = true;
              }
              break;
          case ANIM_HANG_MOVE:
              allowsControl = true;
              break;
          case 69:
              if (speed < this.maxMoveSpeedFixed) {
                  allowsControl = true;
              }
              break;
          case 82:
          case 95:
          case 108:
          case 121:
          case 134:
          case 147:
              return false;
          case ANIM_BRAKE:
          case ANIM_BRAKE_FAST:
          case ANIM_CHAIN_START:
          case ANIM_TURN_STRIKE:
          case ANIM_CHAIN_A:
          case ANIM_CHAIN_B:
          case ANIM_CHAIN_END:
              allowsControl = true;
      }

      if (!allowsControl && animBefore != this.getAnim()) {
         return this.updateSpeedAnimation(speed);
      } else {
         return allowsControl;
      }
   }

   /**
    * Whether the player cannot stand still on the current path segment (too steep, or flag 32768), so it
    * must slide; false when not on a path.
    */
   private boolean requiresSlopeMotion() {
       if (super.pathIndex < 0) {
           return false;
       } else {
           int segmentFlags;
           if (((segmentFlags = Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex)) & 32768) != 0) {
               return true;
           } else {
               Actor.loadSegmentEndpoints(super.pathIndex, super.pathSegmentIndex);
               int segmentWidth = Math.abs(Actor.segmentStartXFixed - Actor.segmentEndXFixed) >> 8;
               int segmentHeight = Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed) >> 8;
               if (!((Actor.getPathFlags(super.pathIndex) & PATH_KIND_MASK) != 1 || (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 4096) != 0))
                   if ((segmentFlags & 1024) == 0) {
                       if (this.selectPathAnimation(ANIM_WALK) != ANIM_WALK) {
                           return true;
                       } else {
                           return false;
                       }
                   } else {
                       if (!((Actor.segmentStartYFixed <= Actor.segmentEndYFixed || super.xFixed <= (Actor.segmentStartXFixed + Actor.segmentEndXFixed) / 2) && (Actor.segmentStartYFixed >= Actor.segmentEndYFixed || super.xFixed >= (Actor.segmentStartXFixed + Actor.segmentEndXFixed) / 2))) {
                           return false;
                       } else {
                           if (segmentHeight >= segmentWidth / 2) {
                               return true;
                           } else {
                               return false;
                           }
                       }
                   }
               else {
                   if (GameLib.angleToDegrees(GameLib.atan2(segmentWidth, segmentHeight)) >= 50) {
                       return true;
                   } else {
                       return false;
                   }
               }
           }
       }
   }

   /**
    * Whether the current path segment slopes between 40 and 50 degrees (or has flag 32768), so standing
    * still uses the tilted idle animation (10/11).
    */
   private boolean usesInclinedIdlePose() {
      if ((Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 32768) != 0) {
         return true;
      } else {
         Actor.loadSegmentEndpoints(super.pathIndex, super.pathSegmentIndex);
         int segmentWidth = Math.abs(Actor.segmentStartXFixed - Actor.segmentEndXFixed) >> 8;
         int segmentHeight = Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed) >> 8;
         int slopeDegrees;
         if ((slopeDegrees = GameLib.angleToDegrees(GameLib.atan2(segmentWidth, segmentHeight))) > 40 && slopeDegrees < 50) {
             return true;
         } else {
             return false;
         }
      }
   }

   /**
    * Starts braking after the key against the facing was pressed: a turning strike if the werehog has a
    * target behind, otherwise the brake animation (fast brake from DASH_SPEED).
    */
   private void beginBrakeOrTurnAnimation() {
      // ORIGINAL BEHAVIOR: with "||" this test is always true (probably meant "&&").
      if (this.getAnim() != ANIM_BRAKE_FAST && this.getAnim() != ANIM_BRAKE && this.getAnim() != ANIM_CHAIN_START || this.getAnim() != ANIM_TURN_STRIKE) {
         Game.playGameSound(1, -1, false);
         if (hasAbilityFlag(ABILITY_COMBAT) && this.findNearestDirectionalTarget(false, false) != null) {
            this.setAnim(ANIM_TURN_STRIKE, ANIM_KEEP_MOTION);
            return;
         }

         if (this.getSignedSpeed() >= DASH_SPEED) {
            this.setAnim(ANIM_BRAKE_FAST, ANIM_KEEP_MOTION);
            return;
         }

         this.setAnim(ANIM_BRAKE, ANIM_KEEP_MOTION);
      }
   }

   /** Whether {@code anim} is one of the action-chain animations (199, 201, 202, 203). */
   private static boolean isActionChainAnimation(int anim) {
      if (anim == ANIM_CHAIN_START || anim == ANIM_CHAIN_A || anim == ANIM_CHAIN_B || anim == ANIM_CHAIN_END) {
          return true;
      } else {
          return false;
      }
   }

   /** Starts the action chain (animation 199) unless already chaining, braking or hanging. */
   private void beginActionChain() {
      if (!isActionChainAnimation(this.getAnim())
         && this.getAnim() != ANIM_HANG_MOVE
         && this.getAnim() != ANIM_BRAKE_FAST
         && this.getAnim() != ANIM_BRAKE
         && this.getAnim() != ANIM_CHAIN_START
         && this.getAnim() != ANIM_TURN_STRIKE) {
         this.setAnim(ANIM_CHAIN_START, ANIM_KEEP_MOTION);
         Game.playGameSound(1, -1, false);
      }
   }

   /**
    * Sets the forced-input counter params[P_FORCED_INPUT_FRAMES] to {@code frames} (a scripted task's
    * operand, Game.java); while it is positive, isPressingTowardFacing returns true (pushes the player
    * along its facing). updateActor counts it down before running the controls, so the controls see
    * the forced input on about {@code frames - 1} updates; a value of 1 only affects calls made before
    * the next update.
    */
   public final void forceTowardFacingInputForFrames(int frames) {
      super.params[P_FORCED_INPUT_FRAMES] = frames;
   }

   /**
    * True when the direction key AGAINST the facing is pressed (overrides Actor's): on
    * a path, against the path's travel direction (always tested on held keys); otherwise Actor's test
    * ({@code held}: held keys, else newly pressed keys).
    */
   public final boolean isPressingAgainstFacing(boolean held) {
       if (this.isFollowingPath()) {
           if (!super.pathForward && Game.isKeyMaskActive(KEYS_RIGHT, true) || super.pathForward && Game.isKeyMaskActive(KEYS_LEFT, true)) {
               return true;
           } else {
               return false;
           }
       } else {
           return super.isPressingAgainstFacing(held);
       }
   }

   /**
    * True when the direction key TOWARD the facing is pressed (overrides Actor's), or
    * while params[P_FORCED_INPUT_FRAMES] runs: on a path, along the path's travel direction; otherwise
    * Actor's test.
    */
   public final boolean isPressingTowardFacing(boolean held) {
       if (super.params[P_FORCED_INPUT_FRAMES] > 0) {
           return true;
       } else {
           if (this.isFollowingPath()) {
               if (super.pathForward && Game.isKeyMaskActive(KEYS_RIGHT, true) || !super.pathForward && Game.isKeyMaskActive(KEYS_LEFT, true)) {
                   return true;
               } else {
                   return false;
               }
           } else {
               return super.isPressingTowardFacing(held);
           }
       }
   }

   /**
    * Recomputes pathSlopeAccelerationFixed, the pull of gravity along the current path segment in the
    * travel direction.
    */
   public final void updatePathSlopeAcceleration() {
      if (Actor.stages125HasJarPath(super.pathIndex) && !Actor.stages125InJarSpace) {
         // PORT (stages125): the slope worked out on the 240x320 path table (its integer maths depends on the scale)
         int[][] gamePaths = Actor.pathData;
         Actor.pathData = Actor.stages125JarPaths;
         try {
            this.updatePathSlopeAccelerationAsOriginal();
         } finally {
            Actor.pathData = gamePaths;
         }
         return;
      }
      this.updatePathSlopeAccelerationAsOriginal();
   }

   private void updatePathSlopeAccelerationAsOriginal() {
      short slopeGravity = SLOPE_GRAVITY;
      if (super.state == STATE_ON_KIND1_PATH) {
         slopeGravity = SLOPE_GRAVITY_KIND1;
      }

      if ((Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 16384) != 0) {
         slopeGravity = SLOPE_GRAVITY_STRONG;
      }

      if (this.hasCurrentSegmentFlag256()) {
         slopeGravity = 0;
      }

      super.pathSlopeAccelerationFixed = computeSlopeAcceleration(super.pathIndex, super.pathSegmentIndex, slopeGravity, super.pathForward);
   }

   /**
    * The part of {@code acceleration} that pulls along segment {@code segment} of path
    * {@code path}, signed for the travel direction. Inlined by the original's optimizer.
    */
   private static int computeSlopeAcceleration(int path, int segment, int acceleration, boolean forward) {
      // PORT (stages125): on a 240x320 stage on its path in its pixels (see Actor.adjustSpeedForSegmentTransition)
      int[] p125 = Actor.stages125JarPath(path);
      if (p125 == null || path < 0) {
         return computeSlopeAccelerationAsOriginal(path, segment, acceleration, forward);
      }
      int[] saved = Actor.pathData[path];
      Actor.pathData[path] = p125;
      try {
         return computeSlopeAccelerationAsOriginal(path, segment, acceleration, forward);
      } finally {
         Actor.pathData[path] = saved;
         Actor.loadSegmentEndpoints(path, segment);
      }
   }

   private static int computeSlopeAccelerationAsOriginal(int path, int segment, int acceleration, boolean forward) {
      Actor.loadSegmentEndpoints(path, segment);
      if (Actor.segmentStartYFixed == Actor.segmentEndYFixed) {
         return 0;
      }

      if (Actor.segmentStartXFixed == Actor.segmentEndXFixed) {
         if (Actor.segmentStartYFixed < Actor.segmentEndYFixed ^ forward) {
            acceleration = -acceleration;
         }

         return acceleration;
      }

      int dx = Math.abs(Actor.segmentStartXFixed - Actor.segmentEndXFixed);
      int dy = Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed);
      int length = Actor.approxDistance(dx, dy);
      acceleration = acceleration * (dy >> 8) / (length >> 8);
      switch (Actor.getSegmentOrientationCode(path, segment)) {
         case 2:
         case 4:
            if (Actor.segmentStartXFixed > Actor.segmentEndXFixed ^ forward) {
               acceleration = -acceleration;
            }

            return acceleration;
         case 1:
         case 3:
            if (Actor.segmentStartXFixed < Actor.segmentEndXFixed ^ forward) {
               acceleration = -acceleration;
            }

            return acceleration;
         default:
            return acceleration;
      }
   }

   /**
    * The upright animation that {@code anim} is a variant of: slope variants map to walk, run, dash,
    * spin or 69, and the loop animations (83 to 159, picked by selectPathAnimation on flag-256 segments)
    * map to the dash; any other id is returned as is.
    */
   public static int getBaseAnimationId(int anim) {
      if (anim >= ANIM_WALK_SLOPED && anim <= ANIM_WALK_SLOPED + 7) {
         return ANIM_WALK;
      } else if (anim >= ANIM_RUN_SLOPED && anim <= ANIM_RUN_SLOPED + 7) {
         return ANIM_RUN;
      } else if (anim >= ANIM_DASH_SLOPED && anim <= ANIM_DASH_SLOPED + 7) {
         return ANIM_DASH;
      } else if (anim >= ANIM_SPIN_SLOPED && anim <= ANIM_SPIN_SLOPED + 7) {
         return ANIM_SPIN;
      } else if (anim >= ANIM_69_SLOPED && anim <= ANIM_69_SLOPED + 7) {
         return 69;
      } else if (anim >= 83 && anim <= 94) {
         return ANIM_DASH;
      } else if (anim >= 96 && anim <= 107) {
         return ANIM_DASH;
      } else if (anim >= 135 && anim <= 146) {
         return ANIM_DASH;
      } else if (anim >= 109 && anim <= 120) {
         return ANIM_DASH;
      } else if (anim >= 122 && anim <= 133) {
         return ANIM_DASH;
      } else {
         if (anim >= 148 && anim <= 159) {
             return ANIM_DASH;
         } else {
             return anim;
         }
      }
   }

   /** Starts a jump when a jump key is pressed in a standing or running animation; true if it did. Inlined by the original's optimizer. */
   private boolean tryStartJump(int anim) {
      if (anim == ANIM_IDLE
         || anim == ANIM_WALK
         || anim == ANIM_RUN
         || anim == ANIM_DASH
         || anim == ANIM_SPIN
         || anim == 69
         || anim == 10
         || anim == 11
         || anim == 160
         || anim == ANIM_HANG_IDLE
         || anim == ANIM_HANG_MOVE) {
         boolean onPath = this.isFollowingPath();
         boolean jumpUp = Game.isKeyMaskActive(KEYS_UP, false);
         boolean jumpLeft = Game.isKeyMaskActive(KEY_NUM1, false);
         boolean jumpRight = Game.isKeyMaskActive(KEY_NUM3, false);
         label591:
         if (jumpUp || jumpLeft || jumpRight) {
            // Leaving a path: remember it so tryAttachToPath does not grab it again at once; a PATH_FLAG_NEEDS_SPEED path cannot be jumped off
            if (onPath) {
               Actor.pathSegmentTagFilter = Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 15;
               excludedPathSegmentKey = super.pathIndex << 16 | super.pathSegmentIndex;
               if ((Actor.getPathFlags(super.pathIndex) & PATH_FLAG_NEEDS_SPEED) != 0) {
                  break label591;
               }

               if ((Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 8192) != 0) {
                  super.velX = super.velX >> 1;
               }
            }

            // Jump off a path along the segment's normal
            if (onPath && (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 8192) == 0) {
               super.params[P_JUMP_START_ANIM] = anim;
               short jumpPath = super.pathIndex;
               short jumpSegment = super.pathSegmentIndex;
               if (this.hasCurrentSegmentFlag256()) {
                  super.velX = (super.drawFlags & DRAW_FLIP_X) == 0 ? Math.abs(super.velX) : -Math.abs(super.velX);
               }

               if (hasAbilityFlag(ABILITY_GRAB)) {
                  if (this.isOnPathFlag2048()) {
                     this.setAnim(ANIM_WEREHOG_JUMP, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
                     super.velY = -HANG_JUMP_SPEED;
                  } else {
                     this.setAnim(ANIM_WEREHOG_JUMP, 0);
                  }

                  this.setPlayerState(STATE_AIRBORNE, AIR_HOMING_READY | AIR_JUMP_HELD | AIR_JUMPED);
               } else {
                  this.setAnim(ANIM_SPIN, ANIM_NO_PATH_VARIANT);
                  this.setPlayerState(STATE_AIRBORNE, AIR_HOMING_READY | AIR_JUMP_HELD | AIR_ROLL_JUMP);
               }

               if (!this.isOnPathFlag2048()) {
                  Actor.writeSegmentNormalVelocity(PATH_JUMP_SPEED, jumpPath, jumpSegment);
                  super.velX = Actor.scratchInts[SCRATCH_VEL_X];
                  super.velY = Actor.scratchInts[SCRATCH_VEL_Y];
               }

               super.params[P_JUMP_KEYS] = jumpUp ? KEYS_UP : (jumpLeft ? KEY_NUM1 : KEY_NUM3);
               return true;
            }

            // Jump from standing: straight up, or diagonally with keypad 1 / 3
            if (anim == ANIM_IDLE || anim == 10 || anim == 11) {
               boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;
               super.params[P_JUMP_KEYS] = jumpUp ? KEYS_UP : (jumpLeft ? KEY_NUM1 : KEY_NUM3);
               if (facingRight && jumpLeft || !facingRight && jumpRight) {
                  this.reverseFacing();
               }

               this.setPlayerState(STATE_AIRBORNE, AIR_HOMING_READY | AIR_JUMP_HELD | AIR_JUMPED);
               super.velY = -JUMP_SPEED;
               if (Game.isWerehogStage(Game.levelIndex)) {
                  super.velY = -JUMP_SPEED_ALT_STAGE;
               }

               if (jumpUp) {
                  if (hasAbilityFlag(ABILITY_GRAB)) {
                     if (this.isOnPathFlag2048()) {
                        super.velY = HANG_JUMP_SPEED;
                        this.setAnim(ANIM_WEREHOG_JUMP, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
                     } else {
                        this.setAnim(ANIM_WEREHOG_JUMP, ANIM_KEEP_MOTION);
                     }
                  } else {
                     this.setAnim(ANIM_SPIN, ANIM_KEEP_VEL_Y);
                  }
               } else {
                  if (hasAbilityFlag(ABILITY_GRAB)) {
                     if (this.isOnPathFlag2048()) {
                        super.velY = HANG_JUMP_SPEED;
                        this.setAnim(ANIM_WEREHOG_JUMP, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_VEL_Y);
                     } else {
                        this.setAnim(ANIM_WEREHOG_JUMP, ANIM_KEEP_VEL_Y);
                     }
                  } else {
                     this.setAnim(ANIM_SPIN, ANIM_KEEP_VEL_Y);
                  }

                  super.velX = DIAGONAL_JUMP_SPEED_X;
                  if (jumpLeft) {
                     super.velX = -DIAGONAL_JUMP_SPEED_X;
                  }
               }

               return true;
            }

            // Jump while moving on the ground (or off a path with segment flag 8192)
            this.setPlayerState(STATE_AIRBORNE, AIR_HOMING_READY | AIR_JUMP_HELD | AIR_JUMPED);
            super.params[P_JUMP_START_ANIM] = anim;
            super.velY = -JUMP_SPEED;
            if (Game.isWerehogStage(Game.levelIndex)) {
               super.velY = -JUMP_SPEED_ALT_STAGE;
            }

            super.params[P_JUMP_KEYS] = jumpUp ? KEYS_UP : (jumpLeft ? KEY_NUM1 : KEY_NUM3);
            if (anim == ANIM_DASH || anim == ANIM_SPIN) {
               super.velY = -JUMP_SPEED;
            }

            if (hasAbilityFlag(ABILITY_GRAB)) {
               if (this.isOnPathFlag2048()) {
                  super.velY = HANG_JUMP_SPEED;
                  this.setAnim(ANIM_WEREHOG_JUMP, ANIM_SHIFT_BY_BBOX_BOTTOM | ANIM_KEEP_MOTION);
               } else {
                  this.setAnim(ANIM_WEREHOG_JUMP, ANIM_KEEP_MOTION);
               }
            } else {
               this.setAnim(ANIM_SPIN, ANIM_KEEP_MOTION);
            }

            return true;
         }
      }

      return false;
   }

   /**
    * Werehog: when fire is newly pressed while standing or walking on the ground with the arm actor
    * (playerLinkActor) idle, hits a near patrolling enemy, moves to a farther one, starts an arm-throw
    * charge, or starts a combo. Returns true for the first three; a plain combo start returns false, so the
    * ground controls go on. Inlined by the original's optimizer.
    */
   private boolean tryStartComboAttack(int anim) {
      label518:
      if (hasAbilityFlag(ABILITY_COMBAT)) {
         if (!Game.isKeyMaskActive(KEYS_FIRE, (abilityFlags & ABILITY_COMBAT) == 0) || Actor.playerLinkActor == null) {
            return false;
         }

         // "== false" (not "!") because the original computes this test as a 0/1 value first (probably an
         // inlined boolean helper; written back as one, our ProGuard replay keeps extra parameter stores).
         if (((anim == ANIM_IDLE || anim == ANIM_WALK || anim == 10 || anim == 11) && (super.tileCollisionResults[TILE_ROW_GROUND][TILE_SUMMARY] != 0 || super.attachedActor != null)) == false
            || Actor.playerLinkActor.state != 0 && Actor.playerLinkActor.state != 3) {
            return false;
         }

         // A patrolling enemy in range: hit it now, or first move to it
         Actor target = this.findNearestDirectionalTarget(true, false);
         if (!this.isFollowingPath() && target != null && target.type == TYPE_PATROL_ENEMY && Actor.scratchInts[SCRATCH_DISTANCE] <= COMBO_APPROACH_RANGE) {
            if (Actor.scratchInts[SCRATCH_DISTANCE] <= CLOSE_RANGE) {
               this.updateComboAnimation(true);
               this.setPlayerState(STATE_COMBO, COMBO_ATTACKING);
               this.setAnim(ANIM_COMBO_1, 0);
            } else {
               Actor.player.handleActorContactMode(target, CONTACT_APPROACH, ANIM_COMBO_1);
            }

            return true;
         }

         // On a path, or the target needs the arm: charge an arm throw (when the target is not level with the player)
         if (this.isFollowingPath() || target != null && (target.flags & 4202496) != 0) {
            if (Actor.playerLinkActor.state != 0) {
               break label518;
            }

            if (target == null || (target.flags & 4202496) == 0 || super.state != STATE_GROUND || Math.abs(target.yFixed - super.yFixed >> 8) >= 2) {
               this.setAnim(ANIM_ARM_CHARGE_START, ANIM_NO_PATH_VARIANT | ANIM_RESTART);
               return true;
            }
         }

         this.updateComboAnimation(true);
         this.setPlayerState(STATE_COMBO, COMBO_ATTACKING);
         this.setAnim(ANIM_COMBO_1, 0);
      }

      return false;
   }

   /** False while sliding back down a slope (stateArg 2). Inlined by the original's optimizer. */
   private boolean isNotSlidingBack() {
      return super.stateArg != PATH_SLIDING_BACK;
   }

   /**
    * Ground controls for states 0, 1, 2, 3 and 19: boost, jump, attacks, crouch and spin dash, then the
    * per-animation rules (turning, starting to walk, brake and chain endings), and the water region.
    */
   private void handleGroundControls() {
      boolean crouchDown = Game.isKeyMaskActive(KEYS_DOWN, true);
      boolean crouchDownLeft = Game.isKeyMaskActive(KEY_NUM7, true);
      boolean crouchDownRight = Game.isKeyMaskActive(KEY_NUM9, true);
      if (this.getAnim() < 0) {
         this.setAnim(ANIM_IDLE, 0);
      }

      if (super.attachedActor != null && !super.attachedActor.overlapsActorWithVerticalAdjustment(this, false)) {
         super.attachedActor = null;
      }

      // Boost while fire is held (needs ABILITY_BOOST; see applyMeteredSpeedBoost)
      int jumpAnim = this.getAnim();
      if (Game.isKeyMaskActive(KEYS_FIRE, true) && super.state != STATE_HURT) {
         this.applyMeteredSpeedBoost(BOOST_SPEED);
      }

      if (this.isFollowingPath()) {
         jumpAnim = getBaseAnimationId(this.getAnim());
      }

      // Jump, fall off paths the player cannot stay on, or start a werehog attack
      if (this.tryStartJump(jumpAnim)) {
         Game.playGameSound(1, -1, false);
         return;
      } else {
         if (this.isFollowingPath()) {
            if ((Actor.getPathFlags(super.pathIndex) & PATH_FLAG_NO_ATTACH) != 0) {
               this.setPlayerState(STATE_AIRBORNE, 0);
               this.setAnim(ANIM_FALL, ANIM_KEEP_MOTION);
               return;
            }

            if ((Actor.getPathFlags(super.pathIndex) & PATH_FLAG_NEEDS_SPEED) != 0 && Math.abs(super.velX) < MIN_FLAG4096_PATH_SPEED) {
               this.setPlayerState(STATE_AIRBORNE, 0);
               this.setAnim(ANIM_FALL, ANIM_KEEP_MOTION);
               return;
            }
         }

         if (this.tryStartComboAttack(jumpAnim)) {
            return;
         }

         int anim;
         // Crouch with down or keypad 7 / 9 (Sonic rolls instead when already moving)
         if (((anim = this.getAnim()) == ANIM_IDLE || anim == ANIM_WALK || anim == ANIM_RUN || anim == ANIM_DASH || anim == 10 || anim == 11) && (crouchDown || crouchDownLeft || crouchDownRight)) {
            super.params[P_CROUCH_KEYS] = crouchDown ? KEYS_DOWN : (crouchDownLeft ? KEY_NUM7 : KEY_NUM9);
            if (this.isPressingAgainstFacing(true) && anim == ANIM_IDLE) {
               this.reverseFacing();
            }

            if (hasAbilityFlag(ABILITY_SPIN_DASH)) {
               if ((anim == ANIM_WALK || anim == ANIM_RUN || anim == ANIM_DASH) && this.getSignedSpeed() != 0) {
                  this.setAnim(ANIM_SPIN, ANIM_KEEP_MOTION);
               } else {
                  this.setAnim(ANIM_CROUCH, ANIM_PLAY_ONCE | ANIM_KEEP_MOTION);
               }

               if (anim == ANIM_IDLE || anim == 10 || anim == 11) {
                  super.params[P_SPIN_DASH_PENDING] = 1;
               }

               return;
            }

            if (anim != ANIM_WALK && anim != ANIM_RUN && anim != ANIM_DASH) {
               this.setAnim(ANIM_CROUCH, ANIM_PLAY_ONCE | ANIM_KEEP_MOTION);
               return;
            }
         }

         // What the current animation does with the input
         switch (anim) {
            case ANIM_WEREHOG_LAND:
               if (this.getAnim() == ANIM_WEREHOG_LAND && this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_IDLE, 0);
               }
               break;
            case ANIM_FALL:
               this.setAnim(ANIM_IDLE, 0);
            case ANIM_IDLE:
            case 10:
            case 11:
               if (this.isFollowingPath() && this.usesInclinedIdlePose()) {
                  this.setAnim(this.selectPathAnimation(10), ANIM_NO_PATH_VARIANT);
               } else if (!this.isFollowingPath() && anim == 10) {
                  if (this.isPressingAgainstFacing(false)) {
                     this.setAnim(ANIM_IDLE, 0);
                  }

                  if (this.isPressingTowardFacing(false)) {
                     this.setAnim(ANIM_WALK, 17);
                     break;
                  }
               }

               if (this.isPressingTowardFacing(true)) {
                  this.setAnim(ANIM_WALK, 0);
                  if (this.isFollowingPath()) {
                     super.pathSpeedFixed = START_WALK_SPEED;
                  } else {
                     this.adjustFacingRelativeVelocityX(START_WALK_SPEED, true, true, this.maxMoveSpeedFixed);
                  }
               }

               if (this.isPressingAgainstFacing(true)) {
                  this.reverseFacing();
               }
               break;
            case ANIM_CROUCH:
               // Declared here, not in the block, so javac's jump layout matches the original's.
               int savedFrame;
               int savedVelY;
               if (!Game.isKeyMaskActive(super.params[P_CROUCH_KEYS], true)) {
                  // Crouch key released: stand up only if the standing box fits (probe one pixel up)
                  savedFrame = this.getAFrame();
                  savedVelY = super.velY;
                  this.setAnim(ANIM_IDLE, -1);
                  this.updateBoundingBox();
                  super.velY = -256;
                  this.sampleTileCollisions();
                  this.setAnim(ANIM_CROUCH, ANIM_PLAY_ONCE);
                  this.setAFrame(savedFrame);
                  this.updateBoundingBox();
                  super.velY = savedVelY;
                  if (super.tileCollisionResults[TILE_ROW_VERTICAL][TILE_SUMMARY] == 0) {
                     this.setAnim(ANIM_IDLE, 0);
                     if (this.isFollowingPath() && super.stateArg == PATH_SLIDING_BACK) {
                        super.stateArg = 0;
                     }
                  }
               } else if (this.hasAnimationCompleted() && hasAbilityFlag(ABILITY_SPIN_DASH)) {
                  this.setAnim(ANIM_SPIN_DASH_CHARGE, ANIM_KEEP_MOTION);
                  // PORT (enhancements): the charge starts (Enhancements, faster spin dash).
                  Enhancements.spinDashChargeStarted();
               }
               break;
            case ANIM_WALK:
               boolean stopWalking;
               if (!(
                  stopWalking = this.isPressingAgainstFacing(true)
                     && (!this.isFollowingPath() || (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 512) == 0)
               )) {
                  if (this.isFollowingPath()) {
                     stopWalking = this.isNotSlidingBack() && super.pathSpeedFixed == 0;
                  } else {
                     stopWalking = super.velX == 0 && !this.isPressingTowardFacing(true);
                  }
               }

               if (stopWalking) {
                  this.setAnim(ANIM_IDLE, 0);
               }

               break;
            case ANIM_BRAKE:
            case ANIM_BRAKE_FAST:
            case ANIM_TURN_STRIKE:
               if (this.hasAnimationCompleted()) {
                  if (anim == ANIM_TURN_STRIKE) {
                     this.reverseFacing();
                  }

                  this.setAnim(ANIM_IDLE, 0);
               }
               break;
            case ANIM_SPIN:
               break;
            case ANIM_SPIN_DASH_CHARGE:
               // Releasing the crouch key lets the spin dash go (with a boost only if it began from standing)
               Game.playGameSound(1, -1, false);
               if (!Game.isKeyMaskActive(super.params[P_CROUCH_KEYS], true)) {
                  if (super.params[P_SPIN_DASH_PENDING] == 1) {
                     // PORT (enhancements): SPIN_DASH_SPEED unless the faster spin dash is on.
                     this.applyMeteredSpeedBoost(Enhancements.spinDashSpeed(SPIN_DASH_SPEED));
                     if (stages125On) {
                        stages125SpinDashTimer = 22; // PORT (stages125): as the 240x320 build
                     }
                     super.params[P_SPIN_DASH_PENDING] = 0;
                  }

                  this.setAnim(ANIM_SPIN, ANIM_KEEP_MOTION);
               } else {
                  // PORT (enhancements): one more update of charge (counted only with the option on).
                  Enhancements.spinDashCharging();
               }
               break;
            case 69:
               if (!this.isOnSegmentFlag512()) {
                  this.selectMoveAnimationBySpeed(this.getSignedSpeed(), true);
               }
               break;
            case ANIM_HANG_IDLE:
               if (this.isPressingTowardFacing(true)) {
                  this.setAnim(ANIM_HANG_MOVE, 0);
                  super.pathSpeedFixed = START_WALK_SPEED;
               }

               if (this.isPressingAgainstFacing(true)) {
                  this.reverseFacing();
               }

               if (!this.isOnPathFlag2048() || Game.isKeyMaskActive(KEYS_DOWN_ANY, true)) {
                  this.setPlayerState(STATE_AIRBORNE, 0);
                  this.setAnim(ANIM_FALL, ANIM_SHIFT_BY_BBOX_BOTTOM);
               }
               break;
            case 78:
            case ANIM_HURT:
               if (this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_FALL, ANIM_KEEP_MOTION);
               }
               break;
            case ANIM_ARM_CHARGE_START:
               Actor.playerLinkActor.params[LINK_POWER] = 0;
               if (!Game.isKeyMaskActive(KEYS_FIRE, true)) {
                  int throwAngle;
                  if ((throwAngle = this.launchAimedActor()) == -1) {
                     this.setAnim(197, ANIM_PLAY_ONCE);
                  } else {
                     this.setAnim(ANIM_ARM_THROW + Actor.getLinkAngleIndex(throwAngle), ANIM_PLAY_ONCE);
                  }
               } else if (this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_ARM_CHARGE, 0);
               }
               break;
            case ANIM_ARM_CHARGE:
               Actor.playerLinkActor.params[LINK_POWER]++;
               if (!Game.isKeyMaskActive(KEYS_FIRE, true)) {
                  int throwAngle;
                  if ((throwAngle = this.launchAimedActor()) == -1) {
                     this.setAnim(198, ANIM_PLAY_ONCE);
                  } else {
                     this.setAnim(ANIM_ARM_THROW + Actor.getLinkAngleIndex(throwAngle), ANIM_PLAY_ONCE);
                  }
               }
               break;
            case ANIM_CHAIN_A:
            case ANIM_CHAIN_B:
               if (Game.isKeyMaskActive(KEYS_FIRE, false) && super.params[P_ENERGY] >= CHAIN_COST) {
                  super.params[P_CHAIN_INPUT] = 1;
               }

               if (this.hasAnimationCompleted()) {
                  if (super.params[P_CHAIN_INPUT] == 1) {
                     this.setAnim(ANIM_CHAIN_B, ANIM_KEEP_MOTION);
                     super.params[P_CHAIN_INPUT] = 0;
                     super.params[P_ENERGY] -= CHAIN_COST;
                  } else {
                     this.setAnim(ANIM_CHAIN_END, ANIM_PLAY_ONCE | ANIM_KEEP_MOTION);
                  }
               }
               break;
            case ANIM_CHAIN_START:
               if (Game.isKeyMaskActive(KEYS_FIRE, false)) {
                  this.setAnim(ANIM_CHAIN_A, ANIM_PLAY_ONCE | ANIM_KEEP_MOTION);
                  super.params[P_CHAIN_INPUT] = 0;
                  super.params[P_ENERGY] -= CHAIN_COST;
               }

               if (this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_IDLE, 0);
               }
               break;
            case 197:
            case 198:
               // After a charge with the target too close to throw at: fire within 8 frames starts the chain
               super.params[P_CHAIN_INPUT]++;
               if (Game.isKeyMaskActive(KEYS_FIRE, false) && super.params[P_CHAIN_INPUT] <= 8 && super.params[P_ENERGY] >= CHAIN_COST) {
                  this.setAnim(ANIM_CHAIN_A, ANIM_PLAY_ONCE);
                  super.params[P_CHAIN_INPUT] = 0;
                  super.params[P_ENERGY] -= CHAIN_COST;
                  Actor.playerLinkActor.state = 0;
               }

               if (this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_IDLE, 0);
               }
               break;
            case ANIM_CHAIN_END:
               if (this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_IDLE, 0);
               }
               break;
            case 190:
            case 191:
            case 192:
            case 193:
            case 194:
            case 195:
            case 196:
               // Arm throw (ANIM_ARM_THROW + angle index): fire while the arm is out starts the chain
               if (Game.isKeyMaskActive(KEYS_FIRE, false) && Actor.playerLinkActor.state == 1 && super.params[P_ENERGY] >= CHAIN_COST) {
                  this.setAnim(ANIM_CHAIN_A, ANIM_PLAY_ONCE);
                  super.params[P_CHAIN_INPUT] = 0;
                  super.params[P_ENERGY] -= CHAIN_COST;
                  Actor.playerLinkActor.state = 0;
               } else if (this.hasAnimationCompleted() && Actor.playerLinkActor.state == 0) {
                  this.setAnim(ANIM_IDLE, 0);
               }
               break;
            case ANIM_GROUND_POUND_LAND:
               if (this.hasAnimationCompleted()) {
                  this.setAnim(ANIM_IDLE, 0);
               }
            default:
         }

         // Inside a level region (water): slow down and use up air
         if (Game.findContainingLevelRegion(this) >= 0) {
            if (Math.abs(this.getSignedSpeed()) < WATER_SLOW_SPEED_LIMIT) {
               int slowedSpeed = this.getSignedSpeed() * 90 / 100;
               this.setFacingRelativeSpeed(this.isFollowingPath() ? Math.abs(slowedSpeed) : slowedSpeed, (super.drawFlags & DRAW_FLIP_X) == 0);
            }

            this.updateTimedRegionCountdown();
         } else {
            super.params[P_AIR_LEFT] = AIR_FULL;
         }
      }
   }

   /**
    * Turns the player around (flips the sprite and the path direction). On a path it recomputes the
    * slope pull, and if it was sliding back it keeps the travel direction and stops sliding.
    */
   public final void reverseFacing() {
      super.drawFlags ^= DRAW_FLIP_X;
      super.pathForward = !super.pathForward;
      this.updateBoundingBox();
      if (this.isFollowingPath()) {
         this.updatePathSlopeAcceleration();
         if (super.stateArg == PATH_SLIDING_BACK) {
            int pathAnim = this.selectPathAnimation(this.getAnim());
            this.setAnim(pathAnim);
            this.updateBoundingBox();
            super.stateArg = 0;
            super.pathForward = !super.pathForward;
         }
      }
   }

   /**
    * Controls for states 1 and 2: on a PATH_FLAG_AUTO_SPIN path the player just spins facing its motion;
    * otherwise the ground controls apply.
    */
   private void handlePathControls() {
      if ((Actor.getPathFlags(super.pathIndex) & PATH_FLAG_AUTO_SPIN) != 0) {
         this.setAnim(ANIM_SPIN, ANIM_KEEP_MOTION);
         this.setFacingFlipped(super.velX < 0);
         return;
      } else {
         this.handleGroundControls();
      }
   }

   /**
    * Called by Actor's movement code after each small movement step of the player. On a path it moves on
    * to the next segment when the current one is passed; off a path it resolves tile collisions and
    * lethal tiles. Leaving the path's segment bounds makes the player fall (or land on solid ground).
    * Returns false to stop the rest of this frame's movement.
    */
   public final boolean resolveMovementStep() {
      // PORT (stages125): in the 240x320 build's units (Actor.stages125InJarSpace) the tiles are found in game
      // pixels; the tile under the feet 2 of its pixels down there
      boolean jarSpace = Actor.stages125InJarSpace;
      int tileX = (jarSpace ? unleashed.stages125.Stages125.toGame(super.xFixed) : super.xFixed) / TILE_SIZE_FIXED;
      int tileY = ((jarSpace ? unleashed.stages125.Stages125.toGame(super.yFixed) : super.yFixed) + (stages125On ? 410 : 512)) / TILE_SIZE_FIXED;
      if (this.isFollowingPath()) {
         // Passed the end of the segment: carry the speed over to the next one
         if (Actor.tryAdvancePathSegment(super.pathXFixed, super.pathYFixed, super.pathIndex, super.pathSegmentIndex, super.pathForward, false)) {
            super.pathSpeedFixed = Actor.adjustSpeedForSegmentTransition(super.pathIndex, super.pathSegmentIndex, super.pathSpeedFixed, super.pathForward);
            if (super.pathSpeedFixed < 0) {
               super.pathSpeedFixed = -super.pathSpeedFixed;
            }

            super.pathSegmentIndex = (short)Actor.scratchInts[SCRATCH_SEGMENT];
            if ((super.state & -2147483648) == 0) {
               if ((Actor.getPathFlags(super.pathIndex) & PATH_KIND_MASK) == 1 && (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 4096) == 0) {
                  this.setPlayerState(STATE_ON_KIND1_PATH, super.stateArg);
               } else {
                  this.setPlayerState(STATE_ON_PATH, super.stateArg);
               }
            }

            this.updatePathSlopeAcceleration();
            super.pathXFixed = Actor.scratchInts[SCRATCH_PATH_X];
            super.pathYFixed = Actor.scratchInts[SCRATCH_PATH_Y];
            super.xFixed = super.pathXFixed;
            super.yFixed = super.pathYFixed;
            return false;
         }
      } else if (jarSpace) {
         // PORT (stages125): off the path inside the 240x320 units: the tile tests in game pixels
         int jx = super.xFixed, jy = super.yFixed;
         int gx = unleashed.stages125.Stages125.toGame(jx), gy = unleashed.stages125.Stages125.toGame(jy);
         super.xFixed = gx;
         super.yFixed = gy;
         boolean ground, lethal = false;
         try {
            ground = this.resolveGroundContact();
            if (!ground) {
               lethal = this.checkLethalTileContact();
            }
         } finally {
            super.xFixed = super.xFixed == gx ? jx : unleashed.stages125.Stages125.jarPosition(super.xFixed);
            super.yFixed = super.yFixed == gy ? jy : unleashed.stages125.Stages125.jarPosition(super.yFixed);
         }
         if (ground) {
            return true;
         }
         if (lethal) {
            return false;
         }
      } else {
         if (this.resolveGroundContact()) {
            return true;
         }

         if (this.checkLethalTileContact()) {
            return false;
         }
      }

      switch (super.state) {
         case STATE_ON_PATH:
         case STATE_ON_KIND1_PATH:
            // Ran off the path: fall, facing the motion, or stand if the tile below is solid
            if (super.pathIndex >= 0 && !Actor.isWithinSegmentBounds(super.pathXFixed, super.pathYFixed, super.pathIndex, super.pathSegmentIndex)) {
               int oldStateArg = super.stateArg;
               this.setPlayerState(STATE_AIRBORNE, 0);
               super.params[P_JUMP_START_ANIM] = 0;
               super.pathIndex = -1;
               Actor.pathSegmentTagFilter = -1;
               if (super.velY > 0 && oldStateArg != PATH_SLIDING_BACK) {
                  if (super.velX < 0) {
                     super.drawFlags |= DRAW_FLIP_X;
                  } else {
                     super.drawFlags &= ~DRAW_FLIP_X;
                  }
               }

               if (Actor.isSolidCollisionCode(Game.getCollisionTileCode(tileX, tileY))) {
                  this.setPlayerState(STATE_GROUND, 0);
                  super.yFixed = (tileY << 12) - (stages125On ? 205 : 256);
                  if (jarSpace) {
                     super.yFixed = unleashed.stages125.Stages125.jarPosition(super.yFixed); // PORT (stages125)
                  }
                  super.velY = 0;
               }

               return false;
            }
         default:
            return true;
      }
   }

   /**
    * Resolves tile collisions off a path. On the ground with nothing below, the player starts to fall;
    * otherwise it is snapped onto the tile grid (reaching further when standing still) and may start the
    * ledge-balance pose. Returns the tile collision result (true when falling starts).
    */
   public final boolean resolveGroundContact() {
      if (super.state == STATE_SWINGING) {
         return true;
      } else {
         boolean collided = this.resolveTileCollisions();
         if (super.state == STATE_GROUND) {
            byte[] groundProbe;
            // PORT (stages125): in the 240x320 build a player standing on an actor does not fall here
            if ((groundProbe = super.tileCollisionResults[TILE_ROW_GROUND])[TILE_SUMMARY] == 0 && !(stages125On && super.attachedActor != null)) {
               if (Game.isWerehogStage(Game.levelIndex) && getBaseAnimationId(this.getAnim()) == ANIM_GROUND_POUND_LAND) {
                  return false;
               }

               this.setPlayerState(STATE_AIRBORNE, 0);
               int baseAnim;
               if ((baseAnim = getBaseAnimationId(this.getAnim())) != ANIM_SPIN && baseAnim != ANIM_SPIN_DASH_CHARGE) {
                  this.setAnim(ANIM_FALL, 0);
               }

               return true;
            }

            short snapReach = 256;
            if (super.type == TYPE_PLAYER && super.state == STATE_GROUND && super.velY == 0) {
               snapReach = 1024;
            }

            if (!stages125On) { // PORT (stages125): the 240x320 build does not hold the player on the tile top here
               super.yFixed = ((super.yFixed + super.bbox[BOX_BOTTOM] + snapReach >> 8) / 16 << 8 << 4) - 256 - super.bbox[BOX_BOTTOM];
            }
            if (hasAbilityFlag(ABILITY_BOOST) && (this.getAnim() == ANIM_WALK || this.getAnim() == ANIM_IDLE)) {
               this.tryLedgeBalance();
            }
         }

         return collided;
      }
   }

   /** Plays the ledge-balance animation when standing on a ledge edge. Inlined by the original's optimizer. */
   private boolean tryLedgeBalance() {
      byte[] results = super.tileCollisionResults[TILE_ROW_GROUND];
      int count = results[TILE_SUMMARY] & TILE_COUNT_MASK;
      if (this.isPressingTowardFacing(false)) {
         count = 0;
      }

      if (count >= 2 && this.isOnLedgeEdge(results)) {
         this.setAnim(10, 0);
         return true;
      }

      return false;
   }

   /** Whether the ground samples in {@code results} end at a ledge in front of this actor. Inlined by the original's optimizer. */
   private boolean isOnLedgeEdge(byte[] results) {
      int count;
      if ((count = results[TILE_SUMMARY] & TILE_COUNT_MASK) >= 2) {
         byte ahead;
         byte behind;
         if ((super.drawFlags & DRAW_FLIP_X) == 0) {
            ahead = results[count];
            behind = results[count - 1];
         } else {
            ahead = results[TILE_FIRST_SAMPLE];
            behind = results[TILE_FIRST_SAMPLE + 1];
         }

         if (Actor.isEmptyCollisionCode(ahead) && Actor.isSolidCollisionCode(behind)) {
            if (super.type == TYPE_PLAYER) {
               this.setAnim(10, 0);
            }

            return true;
         }
      }

      return false;
   }

   /**
    * The variant of {@code anim} that fits the current path segment's slope (or the loop animation on a
    * flag-256 segment); animations without variants come back as their base id. Also leaves the
    * drawFlags to use in Actor.scratchInts[SCRATCH_DRAW_FLAGS]. Called by Actor.setAnim for the player on a path.
    */
   public final int selectPathAnimation(int anim) {
      Actor.scratchInts[SCRATCH_DRAW_FLAGS] = super.drawFlags;
      if (super.pathIndex < 0 || super.pathSegmentIndex < 0) {
         return anim;
      }

      int baseAnim;
      if ((baseAnim = getBaseAnimationId(anim)) != ANIM_WALK
         && baseAnim != ANIM_RUN
         && baseAnim != ANIM_DASH
         && baseAnim != ANIM_SPIN
         && baseAnim != 69
         && baseAnim != 10
         && baseAnim != 11
         && baseAnim != 82
         && baseAnim != 95
         && baseAnim != 108
         && baseAnim != 134
         && baseAnim != 121
         && baseAnim != 147) {
         return baseAnim;
      } else {
         Actor.loadSegmentEndpoints(super.pathIndex, super.pathSegmentIndex);
         boolean invertedSegment = (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 32768) != 0;
         boolean loopSegment = (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 256) != 0;
         boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;
         int segmentWidth = Math.abs(Actor.segmentStartXFixed - Actor.segmentEndXFixed) >> 8;
         int segmentHeight = Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed) >> 8;
         int[] p125 = Actor.stages125JarPath(super.pathIndex);
         if (p125 != null) {
            // PORT (stages125, docs/STAGES125.md): on any 240x320 stage the slope step (which sprite, which way
            // up) is read from its own segment in its pixels: a wall 1 of its px off vertical is a steep slope
            // there, not a vertical one (4/5 of it rounds to 0 here and turned Sonic upside down)
            int[] saved = Actor.pathData[super.pathIndex];
            Actor.pathData[super.pathIndex] = p125;
            try {
               Actor.loadSegmentEndpoints(super.pathIndex, super.pathSegmentIndex);
               segmentWidth = Math.abs(Actor.segmentStartXFixed - Actor.segmentEndXFixed) >> 8;
               segmentHeight = Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed) >> 8;
            } finally {
               Actor.pathData[super.pathIndex] = saved;
               Actor.loadSegmentEndpoints(super.pathIndex, super.pathSegmentIndex);
            }
         }
         int slopeStep = 2;
         int orientation = Actor.getSegmentOrientationCode(super.pathIndex, super.pathSegmentIndex);
         if (loopSegment) {
            // Loop segment (flag 256): one of the loop animations (83 to 159), chosen by the height
            // within the segment, the facing, the direction of travel and segment flag 512
            Player self;
            boolean kind1Segment = (Actor.getSegmentFlags((self = this).pathIndex, self.pathSegmentIndex) & 15) == 1;
            Actor.loadSegmentEndpoints(self.pathIndex, self.pathSegmentIndex);
            int loopOrientation = Actor.getSegmentOrientationCode(self.pathIndex, self.pathSegmentIndex);
            boolean selfFacingRight = (self.drawFlags & DRAW_FLIP_X) == 0;
            int loopHeight = Math.abs(Actor.segmentStartYFixed - Actor.segmentEndYFixed);
            int loopTop = Math.min(Actor.segmentStartYFixed, Actor.segmentEndYFixed);
            int loopBottom = Math.max(Actor.segmentStartYFixed, Actor.segmentEndYFixed);
            boolean movingDown = self.velY >= 0;
            boolean onFlag512Segment = self.isOnSegmentFlag512();
            int loopAnim = 0;
            switch (loopOrientation) {
               case 2:
               case 4:
                  if (kind1Segment) {
                     if (movingDown) {
                        if (selfFacingRight) {
                           if (onFlag512Segment) {
                              loopAnim = 154 + Math.abs(self.yFixed - loopTop) * 6 / loopHeight;
                           } else {
                              loopAnim = 128 + Math.abs(self.yFixed - loopTop) * 6 / loopHeight;
                           }
                        } else if (onFlag512Segment) {
                           loopAnim = 148 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                        } else {
                           loopAnim = 122 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                        }
                     } else if (selfFacingRight) {
                        if (onFlag512Segment) {
                           loopAnim = 135 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                        } else {
                           loopAnim = 109 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                        }
                     } else if (onFlag512Segment) {
                        loopAnim = 141 + Math.abs(self.yFixed - loopBottom) * 5 / loopHeight;
                     } else {
                        loopAnim = 115 + Math.abs(self.yFixed - loopBottom) * 5 / loopHeight;
                     }
                  } else if (selfFacingRight) {
                     if (onFlag512Segment) {
                        loopAnim = 83 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                     } else {
                        loopAnim = 96 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                     }
                  } else if (onFlag512Segment) {
                     loopAnim = 89 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                  } else {
                     loopAnim = 102 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                  }
                  break;
               case 1:
               case 3:
                  if (kind1Segment) {
                     if (movingDown) {
                        if (!selfFacingRight) {
                           if (onFlag512Segment) {
                              loopAnim = 154 + Math.abs(self.yFixed - loopTop) * 6 / loopHeight;
                           } else {
                              loopAnim = 128 + Math.abs(self.yFixed - loopTop) * 6 / loopHeight;
                           }
                        } else if (onFlag512Segment) {
                           loopAnim = 148 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                        } else {
                           loopAnim = 122 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                        }
                     } else if (!selfFacingRight) {
                        if (onFlag512Segment) {
                           loopAnim = 135 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                        } else {
                           loopAnim = 109 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                        }
                     } else if (onFlag512Segment) {
                        loopAnim = 141 + Math.abs(self.yFixed - loopBottom) * 5 / loopHeight;
                     } else {
                        loopAnim = 115 + Math.abs(self.yFixed - loopBottom) * 5 / loopHeight;
                     }
                  } else if (!selfFacingRight) {
                     if (onFlag512Segment) {
                        loopAnim = 83 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                     } else {
                        loopAnim = 96 + Math.abs(self.yFixed - loopBottom) * 6 / loopHeight;
                     }
                  } else if (onFlag512Segment) {
                     loopAnim = 89 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                  } else {
                     loopAnim = 102 + Math.abs(self.yFixed - loopTop) * 5 / loopHeight;
                  }
            }

            return loopAnim;
         } else {
            // Ordinary segment: slope step 0 (flat, up to 45 degrees), 1 (up to about 63) or 2 (steeper), +5 on
            // inverted segments, mirrored for the orientation and the facing; steps 0 and 9 use the upright animation
            if (segmentWidth == 0) {
               slopeStep = 2;
               if (invertedSegment) {
                  slopeStep = 7;
               }
            } else {
               if (segmentHeight <= segmentWidth) {
                  slopeStep = 0;
               } else if (segmentHeight <= segmentWidth << 1) {
                  slopeStep = 1;
               }

               // ORIGINAL BEHAVIOR: unreachable; would throw ArithmeticException.
               if (slopeStep < 0) {
                  slopeStep = 1 / 0;
               }

               switch (orientation) {
                  case 2:
                  case 4:
                     if (invertedSegment) {
                        slopeStep = slopeStep + 5;
                     }
                     break;
                  case 1:
                  case 3:
                     if (invertedSegment) {
                        slopeStep = slopeStep + 5;
                     }

                     slopeStep = 9 - slopeStep;
               }
            }

            // Tilted idle: 10 or 11 by facing and orientation
            if (baseAnim == 10 || baseAnim == 11) {
               if (facingRight) {
                  if (orientation == 2 || orientation == 4) {
                     return 11;
                  }

                  return 10;
               }

               if (orientation == 2 || orientation == 4) {
                  return 10;
               }

               return 11;
            }

            if (slopeStep == 0 || slopeStep == 9) {
               return baseAnim;
            }

            if (!facingRight) {
               slopeStep = 9 - slopeStep;
            }

            switch (baseAnim) {
               case ANIM_WALK:
                  return slopeStep + ANIM_WALK_SLOPED - 1;
               case ANIM_RUN:
                  return slopeStep + ANIM_RUN_SLOPED - 1;
               case ANIM_DASH:
               case ANIM_SPIN:
                  return slopeStep + ANIM_DASH_SLOPED - 1;
               case 69:
                  return slopeStep + ANIM_69_SLOPED - 1;
               default:
                  return baseAnim;
            }
         }
      }
   }

   /** Whether path {@code path} has flag 4096 set. Inlined by the original's optimizer. */
   private static boolean pathHasFlag4096(int path) {
      return (Actor.getPathFlags(path) & PATH_FLAG_NEEDS_SPEED) != 0;
   }

   /**
    * Looks for a path segment that the player's motion this frame crosses and, if one is found, attaches the
    * player to it (state 1 or 2) with its speed projected onto the segment. Called by Actor's movement code.
    * Returns whether it attached.
    */
   public final boolean tryAttachToPath() {
      if (super.velY == 0 && super.velX == 0) {
         return false;
      } else if (super.state == STATE_AIRBORNE && super.velY < 0 && this.getAnim() != ANIM_SPIN && Math.abs(super.velX) < MIN_RISING_ATTACH_SPEED_X) {
         return false;
      } else {
         int foundPath = -1;
         int foundSegment = -1;
         boolean facingRight = (super.drawFlags & DRAW_FLIP_X) == 0;
         int x = super.xFixed;
         int y = super.yFixed;
         int tagFilter = Actor.pathSegmentTagFilter;

         for (int path = 0; path < Actor.pathCount; path++) {
            int pathFlags;
            if (((pathFlags = Actor.getPathFlags(path)) & PATH_FLAG_NO_ATTACH) != PATH_FLAG_NO_ATTACH
               && Actor.pointInRect(x, y, Actor.pathData[path][PATH_LEFT], Actor.pathData[path][PATH_TOP], Actor.pathData[path][PATH_RIGHT], Actor.pathData[path][PATH_BOTTOM])) {
               boolean hangingPath = (Actor.getPathFlags(path) & PATH_FLAG_HANGING) != 0;
               if (!pathHasFlag4096(path) || Math.abs(super.velX / 3) >= Math.abs(super.velY) && Math.abs(super.velX) >= MIN_FLAG4096_PATH_SPEED) {
                  boolean kind1Path = (pathFlags & PATH_KIND_MASK) == 1;

                  for (int segment = 0; segment < Actor.pathData[path][PATH_SEGMENT_COUNT]; segment++) {
                     int segmentFlags;
                     if (((segmentFlags = Actor.getSegmentFlags(path, segment)) & 32768) == 0) {
                        // Hanging path: catch it while falling through it
                        if (hangingPath) {
                           Actor.loadSegmentEndpoints(path, segment);
                           if (super.velY > 0
                              && Actor.rectsOverlap(
                                 super.xFixed,
                                 super.yFixed + super.bbox[BOX_TOP],
                                 super.xFixed,
                                 super.yFixed + super.bbox[BOX_BOTTOM],
                                 Actor.segmentStartXFixed < Actor.segmentEndXFixed ? Actor.segmentStartXFixed : Actor.segmentEndXFixed,
                                 Actor.segmentStartYFixed < Actor.segmentEndYFixed ? Actor.segmentStartYFixed : Actor.segmentEndYFixed,
                                 Actor.segmentStartXFixed > Actor.segmentEndXFixed ? Actor.segmentStartXFixed : Actor.segmentEndXFixed,
                                 Actor.segmentStartYFixed > Actor.segmentEndYFixed ? Actor.segmentStartYFixed : Actor.segmentEndYFixed
                              )) {
                              Actor.scratchInts[SCRATCH_X] = super.xFixed;
                              Actor.scratchInts[SCRATCH_Y] = Actor.segmentStartYFixed;
                              foundPath = path;
                              foundSegment = segment;
                              break;
                           }
                        } else {
                           // Loop segment (flag 256): getSegmentOrientationCode loads this segment's endpoints. Skip it
                           // when, measured against the endpoint farther from the player, the player is left of it while
                           // facing left (codes 2/4, rising to the right) or right of it while facing right (codes 1/3,
                           // falling to the right), or when the motion is not fast (MIN_LOOP_ATTACH_SPEED) and mostly
                           // horizontal.
                           if ((segmentFlags & 256) != 0) {
                              switch (Actor.getSegmentOrientationCode(path, segment)) {
                                 case 2:
                                 case 4:
                                    int farEndXWhenLeft;
                                    if (!facingRight) {
                                       farEndXWhenLeft = Math.abs(super.xFixed - Actor.segmentStartXFixed) > Math.abs(super.xFixed - Actor.segmentEndXFixed)
                                          ? Actor.segmentStartXFixed
                                          : Actor.segmentEndXFixed;
                                       if (super.xFixed < farEndXWhenLeft) {
                                          continue;
                                       }
                                    }
                                    break;
                                 case 1:
                                 case 3:
                                    int farEndXWhenRight = Math.abs(super.xFixed - Actor.segmentStartXFixed) > Math.abs(super.xFixed - Actor.segmentEndXFixed)
                                       ? Actor.segmentStartXFixed
                                       : Actor.segmentEndXFixed;
                                    if (facingRight && super.xFixed > farEndXWhenRight) {
                                       continue;
                                    }
                              }

                              if (Math.abs(super.velX / 3) < Math.abs(super.velY) || Math.abs(super.velX) < MIN_LOOP_ATTACH_SPEED) {
                                 continue;
                              }
                           }

                           // Otherwise attach where this frame's motion crosses the segment, skipping the segment just
                           // jumped off and, on kind-1 paths, segments whose tag differs from the one left
                           if ((
                                 !kind1Path
                                    || (segmentFlags & 4096) != 0
                                    || tagFilter < 0
                                    || (Actor.getSegmentFlags(path, segment) & 15) == tagFilter
                                    || excludedPathSegmentKey >> 16 != path
                              )
                              && (excludedPathSegmentKey < 0 || excludedPathSegmentKey != (path << 16 | segment))
                              && Actor.findMovementSegmentIntersection(x, y, path, segment, super.velX, super.velY)) {
                              foundPath = path;
                              foundSegment = segment;
                              break;
                           }
                        }
                     }
                  }

                  if (foundPath >= 0) {
                     break;
                  }
               }
            }
         }

         // Attach: project the velocity onto the segment and set the travel direction and state
         if (foundPath >= 0) {
            int stateBefore = super.state;
            Actor.pathSegmentTagFilter = -1;
            super.pathIndex = (short)foundPath;
            super.pathSegmentIndex = (short)foundSegment;
            super.xFixed = Actor.scratchInts[SCRATCH_X];
            super.yFixed = Actor.scratchInts[SCRATCH_Y];
            if (unleashed.stages125.Stages125.scalesPlayer() && super.xFixed == Actor.stages125CrossGameX && super.yFixed == Actor.stages125CrossGameY) {
               this.s125SetJarPosition(Actor.stages125CrossJarX, Actor.stages125CrossJarY); // PORT (stages125): exact
            }
            super.pathForward = (super.drawFlags & DRAW_FLIP_X) == 0;
            if (Actor.stages125ScaledMove && Actor.stages125HasJarPath(super.pathIndex)) {
               // PORT (stages125): the latch's speed from the move's 240x320 speeds on its path table
               this.projectVelocityOntoPath(super.pathIndex, super.pathSegmentIndex, Actor.stages125MoveSpeedX, Actor.stages125MoveSpeedY, (super.drawFlags & DRAW_FLIP_X) == 0);
               Actor.stages125LatchedInJarUnits = true;
            } else {
               this.projectVelocityOntoPath(super.pathIndex, super.pathSegmentIndex, super.velX, super.velY, (super.drawFlags & DRAW_FLIP_X) == 0);
               if (Actor.stages125ScaledMove) { // PORT (stages125): projected from the game-pixel move: back to a speed
                  Actor.scratchInts[SCRATCH_PATH_SPEED] = unleashed.stages125.Stages125.fromGame(Actor.scratchInts[SCRATCH_PATH_SPEED]);
               }
            }
            super.pathSpeedFixed = Actor.scratchInts[SCRATCH_PATH_SPEED];
            this.updatePathSlopeAcceleration();
            Actor.loadSegmentEndpoints(foundPath, 0);
            if (Actor.segmentStartXFixed > Actor.segmentEndXFixed) {
               super.pathForward = !super.pathForward;
            }

            boolean firstSegmentRunsLeft = Actor.segmentStartXFixed > Actor.segmentEndXFixed;
            Actor.loadSegmentEndpoints(foundPath, foundSegment);
            if (firstSegmentRunsLeft != Actor.segmentStartXFixed > Actor.segmentEndXFixed) {
               super.pathForward = !super.pathForward;
            }

            boolean autoSpin = false;
            if ((Actor.getPathFlags(super.pathIndex) & PATH_FLAG_AUTO_SPIN) != 0) {
               super.pathForward = this.getPathTraversalDirection(super.pathIndex, super.pathSegmentIndex);
               autoSpin = true;
            }

            if (this.requiresSlopeMotion()) {
               this.setAnim(ANIM_WALK, 0);
            }

            if ((super.state & -2147483648) == 0) {
               if ((Actor.getPathFlags(super.pathIndex) & PATH_KIND_MASK) == 1 && (Actor.getSegmentFlags(super.pathIndex, super.pathSegmentIndex) & 4096) == 0) {
                  this.setPlayerState(STATE_ON_KIND1_PATH, 0);
               } else {
                  this.setPlayerState(STATE_ON_PATH, 0);
               }

               if (stateBefore == STATE_AIRBORNE && !this.requiresSlopeMotion() && !autoSpin) {
                  this.updateLandingAnimation();
               }
            }

            super.pathXFixed = super.xFixed;
            super.pathYFixed = super.yFixed;
            super.velY = 0;
            if (this.isOnSegmentFlag512()) {
               if (super.pathSpeedFixed < MIN_PATH_SPEED) {
                  super.pathSpeedFixed = MIN_PATH_SPEED;
               }

               this.setAnim(69, ANIM_KEEP_MOTION);
            } else if (this.isOnPathFlag2048()) {
               this.setAnim(ANIM_HANG_IDLE, 0);
            }

            return true;
         } else {
            return false;
         }
      }
   }

   /**
    * Picks the dash, run or walk animation for {@code speed} (either sign), or idle below WALK_SELECTION_SPEED
    * when {@code allowIdle}; does nothing while spinning. Returns whether it set an animation.
    */
   private boolean selectMoveAnimationBySpeed(int speed, boolean allowIdle) {
      if (speed < 0) {
         speed = -speed;
      }

      if (getBaseAnimationId(this.getAnim()) == ANIM_SPIN) {
         return false;
      } else {
         if (speed >= DASH_SPEED) {
            this.setAnim(ANIM_DASH, ANIM_KEEP_MOTION);
         } else if (speed >= RUN_SPEED) {
            this.setAnim(ANIM_RUN, ANIM_KEEP_MOTION);
         } else if (speed >= WALK_SELECTION_SPEED) {
            this.setAnim(ANIM_WALK, ANIM_KEEP_MOTION);
         } else {
            if (allowIdle) {
                this.setAnim(ANIM_IDLE, 0);
            } else {
               return false;
            }

         }

         return true;
      }
   }

   /**
    * Picks the animation on landing (or attaching to a path from the air): keep moving if a direction is
    * held or the speed allows, otherwise the landing pose, the ground pound landing (with a camera
    * shake) or idle.
    */
   private void updateLandingAnimation() {
      int speed = this.getSignedSpeed();
      this.setAnim(getBaseAnimationId(this.getAnim()), 0);
      Actor.pathSegmentTagFilter = -1;
      this.updateBoundingBox();
      if (this.isPressingTowardFacing(true) && this.getAnim() != ANIM_GROUND_POUND_LAND && this.getAnim() != ANIM_GROUND_POUND_FALL) {
         this.setAnim(ANIM_WALK, ANIM_KEEP_MOTION);
         if (Math.abs(speed) < WALK_SELECTION_SPEED) {
            this.setFacingRelativeSpeed(WALK_SELECTION_SPEED, true);
            speed = WALK_SELECTION_SPEED;
         }

         this.selectMoveAnimationBySpeed(speed, false);
         return;
      }

      if (hasAbilityFlag(ABILITY_BOOST) && (this.getAnim() == ANIM_FALL || this.getAnim() == ANIM_FALL_AFTER_JUMP)) {
         this.setAnim(ANIM_DASH, ANIM_KEEP_MOTION);
         this.selectMoveAnimationBySpeed(speed, true);
         return;
      }

      if ((this.getAnim() == ANIM_FALL_AFTER_JUMP
            || this.getAnim() == ANIM_RUN
            || this.getAnim() == ANIM_DASH
            || this.getAnim() == ANIM_WALK
            || this.getAnim() == 69
            || this.getAnim() == 10
            || this.getAnim() == 11)
         && this.selectMoveAnimationBySpeed(speed, false)) {
         return;
      }

      if (this.getAnim() == ANIM_FALL || this.getAnim() == ANIM_FALL_AFTER_JUMP || this.getAnim() == ANIM_SPIN) {
         if (hasAbilityFlag(ABILITY_COMBAT)) {
            this.setAnim(ANIM_WEREHOG_LAND, ANIM_PLAY_ONCE);
            return;
         }

         this.setAnim(ANIM_IDLE, ANIM_PLAY_ONCE);
         return;
      }

      if (this.getAnim() == ANIM_GROUND_POUND_FALL) {
         this.setAnim(ANIM_GROUND_POUND_LAND, ANIM_PLAY_ONCE);
         Game.startCameraShake(3, 3, 7);
         return;
      }

      if (this.getAnim() == ANIM_FALL) {
         this.setAnim(ANIM_IDLE, 0);
      }

      if (this.getAnim() == ANIM_WEREHOG_JUMP) {
         this.setAnim(ANIM_WEREHOG_LAND, ANIM_PLAY_ONCE);
      }
   }

   /**
    * With ABILITY_BOOST: raises the top speed and the ground or path speed to at least {@code
    * boostSpeed} in the facing direction, using one unit of energy (the boost stops at 0 energy). Also
    * starts the camera catch-up and, on a new fire press, spawns the boost effect. Used by the boost
    * (BOOST_SPEED) and the spin dash release (SPIN_DASH_SPEED).
    */
   private void applyMeteredSpeedBoost(int boostSpeed) {
      if (!hasAbilityFlag(ABILITY_BOOST)) {
         return;
      }

      if (boostSpeed > this.maxMoveSpeedFixed) {
         this.maxMoveSpeedFixed = boostSpeed;
      }

      super.params[P_ENERGY]--;
      if (super.params[P_ENERGY] <= 0 && boostSpeed == BOOST_SPEED) {
         Game.cameraCatchupLatched = false;
         super.params[P_ENERGY] = 0;
         return;
      }

      int speed = this.isFollowingPath() ? super.pathSpeedFixed : super.velX;
      if (Game.cameraCatchupXFixed8 == 0 && !Game.cameraCatchupLatched) {
         Game.cameraCatchupElapsedMs = 0;
         Game.cameraCatchupXFixed8 = super.xFixed;
         Game.stages125CatchupJX = this.s125JarX(); // PORT (stages125): the point in the 240x320 build's pixels
         Game.cameraCatchupLatched = true;
      }

      if (Math.abs(speed) < boostSpeed) {
         if ((super.drawFlags & DRAW_FLIP_X) == 0) {
            speed = boostSpeed;
         } else {
            speed = -boostSpeed;
         }
      }

      if (this.isFollowingPath()) {
         super.pathSpeedFixed = Math.abs(speed);
      } else {
         super.velX = speed;
      }

      if (Game.isKeyMaskActive(KEYS_FIRE, false)) {
         Actor.spawnAnimatedActor(1073741824, 3, 0, super.xFixed >> 8, super.yFixed >> 8, 30, super.drawFlags);
         Game.playGameSound(1, -1, false);
      }
      this.stages125BoostTimer = 30; // PORT (stages125): the 240x320 build's after-boost time (top speed, after-images)
   }

   /**
    * Unless already on the ground or a path: lifts the player one tile, makes it airborne with
    * ANIM_FALL (which clears velX unless that animation was already playing) and velY 16384, then runs
    * moveWithCollisionChecks and whole updates (which may change its motion or state) for as long as it
    * stays airborne and falling (velY > 0). Then it asks for the animation it had before. It does not
    * steer velX itself, and the loop also ends when velY stops being positive, not only on landing.
    * The argument is not used. Called by Actor's launcher contact code before it repositions the player.
    */
   /**
    * PORT (stages125, docs/STAGES125.md): the 240x320 build's drop after a dash panel or side spring
    * (launchers): as {@link #dropUntilGroundContact}, but from any state (also on the ground or a path),
    * from 20 of its pixels higher and falling at 20480 (its units, the player's on its stages).
    */
   public final void stages125DropUntilGroundContact() {
      int animBefore = this.getAnim();
      super.yFixed -= unleashed.stages125.Stages125.toGame(5120);
      this.setPlayerState(STATE_AIRBORNE, 0);
      this.setAnim(ANIM_FALL, 0);
      super.velY = 20480;
      for (int guard = 0; guard < 600 && super.state == STATE_AIRBORNE && super.velY > 0; guard++) { // (a cap the 240x320 build lacks)
         this.moveWithCollisionChecks();
         this.updateActor();
      }
      this.setAnim(animBefore, 0);
   }

   public final void dropUntilGroundContact(int unusedDistance) {
      if (!(super.state != STATE_GROUND && !this.isFollowingPath())) {
          return;
      }
      int animBefore = this.getAnim();
      super.yFixed -= TILE_SIZE_FIXED;
      this.setPlayerState(STATE_AIRBORNE, 0);
      this.setAnim(ANIM_FALL, 0);
      super.velY = 16384;
      while (super.state == STATE_AIRBORNE && super.velY > 0) {
            this.moveWithCollisionChecks();
            this.updateActor();
         }
      this.setAnim(animBefore, 0);
   }

   /**
    * Freezes the player in place (updateActor keeps restoring the previous position) until
    * resumeControlUpdate.
    */
   final void freezeControlUpdate() {
      super.params[P_FROZEN] = 1;
   }

   /** Ends a freeze started by freezeControlUpdate. */
   final void resumeControlUpdate() {
      super.params[P_FROZEN] = 0;
   }

   /** Moves the player to the position of Game.taskActors[{@code taskIndex}]. */
   static void moveToTaskActorPosition(int taskIndex) {
      Actor.player.xFixed = Game.taskActors[taskIndex].xFixed;
      Actor.player.yFixed = Game.taskActors[taskIndex].yFixed;
   }

   /**
    * Called when another actor hurts the player (overrides Actor's). Ignored with debug flag 4.
    * During the timed protection (P_TIMED_PROTECTION_FRAMES), a patrolling enemy's hit is turned
    * into a hit on that enemy; other sources go on as usual. Then, unless already dead: hit kind
    * HIT_LETHAL kills at once; otherwise, unless still protected after a previous hit, the player
    * loses its shield or rings (dying with none) and is knocked back into the hurt state.
    */
   final void onActorInteraction(Actor source, int hitKind) {
      if (Game.isDebugFlagSet(4)) {
         return;
      }

      // Knocked off a lifting object
      if (super.attachedActor != null && super.attachedActor.type == TYPE_LIFT) {
         super.attachedActor.setAnim(2, 0);
         super.attachedActor.state = 8;
         clearInputBlock();
         Actor.player.attachedActor = null;
      }

      if (super.params[P_TIMED_PROTECTION_FRAMES] > 0 && source.type == TYPE_PATROL_ENEMY) {
         source.onActorInteraction(Actor.player, 0);
         return;
      }

      if (super.state == STATE_DEAD) {
         return;
      }

      if (hitKind == HIT_LETHAL) {
         this.startDeathSequence();
         return;
      }

      if (super.params[P_HURT_COOLDOWN] > 0) {
         return;
      }

      // Hurt: lose the shield or the rings (no rings: die), then get knocked back
      super.params[P_HURT_COOLDOWN] = HURT_COOLDOWN_FRAMES;
      if (!this.scatterRingsOrUseProtection(super.xFixed, super.yFixed, 0)) {
         super.params[P_KILLED] = 1;
         super.params[P_HURT_COOLDOWN] = 0;
         if (this.checkDestroyed()) {
            return;
         }
      }

      super.params[P_SCATTERED_RING_LIFETIME] -= super.params[P_SCATTERED_RING_LIFETIME] - 2000 >> 2;
      if (Math.abs(this.getSignedSpeed()) < KNOCKBACK_SPEED) {
         this.setFacingRelativeSpeed(KNOCKBACK_SPEED, false);
      } else {
         this.setFacingRelativeSpeed(KNOCKBACK_SPEED, true);
      }

      this.setAnim(ANIM_HURT, ANIM_PLAY_ONCE | ANIM_KEEP_MOTION);
      super.velY = -KNOCKBACK_SPEED;
      this.setPlayerState(STATE_HURT, 0);
   }

   /**
    * If params[P_KILLED] is set, starts the death (animation 80, state 20) and returns true; otherwise
    * false.
    */
   final boolean checkDestroyed() {
      if (super.params[P_KILLED] != 0) {
         this.setAnim(ANIM_DEATH, ANIM_PLAY_ONCE);
         Game.playGameSound(1, -1, false);
         this.setPlayerState(STATE_DEAD, 0);
         super.attachedActor = null;
         return true;
      } else {
         return false;
      }
   }

   /** Starts the death if the ground probe reports a lethal tile (TILE_HIT_LETHAL); returns whether it did. */
   private boolean checkLethalTileContact() {
      if ((super.tileCollisionResults[TILE_ROW_GROUND][TILE_SUMMARY] & TILE_HIT_LETHAL) != 0) {
         this.startDeathSequence();
         return true;
      } else {
         return false;
      }
   }

   /** Starts the death animation and state 20, and drops any attached actor. */
   private void startDeathSequence() {
      Game.actorScanFrameInterval = 1;
      this.setAnim(ANIM_DEATH, ANIM_PLAY_ONCE);
      this.setPlayerState(STATE_DEAD, 0);
      super.attachedActor = null;
      Game.playGameSound(1, -1, false);
   }

   /**
    * With {@code rewardRings} == 0 (a hit): uses up the shield if there is one, otherwise drops the held
    * rings as one bouncing ring actor at ({@code x}, {@code y}) (collecting it gives back
    * scatteredRingRecoveryCount) and sets the count to 0; returns false if there was nothing to lose.
    * Checked on the original jar by Java-Unleashed-Port (docs/GAME-CHANGES.md, "Ring loss and drown warning"): a hit
    * holding 20 rings on Chun-Nan act 1 threw one ring (unique id 29999), and collecting it gave the
    * 20 rings back. Reward rings get unique id 29998.
    * With {@code rewardRings} > 0 (a ring-reward object): spawns 1 to 3 ring actors (one per 5 rings)
    * without taking any. Returns true when rings were spawned or the shield was used.
    */
   public final boolean scatterRingsOrUseProtection(int x, int y, int rewardRings) {
       if (super.params[P_SHIELD] == 1 && rewardRings <= 0) {
           super.params[P_SHIELD] = 0;
           return true;
       } else if (super.params[P_RINGS] == 0 && rewardRings <= 0) {
           return false;
       } else {
           if (super.params[P_RINGS] > 0 && Actor.suppressRingSpawnSoundFlag != 1) {
               Game.playGameSound(1, -1, false);
               Actor.suppressRingSpawnSoundFlag = 0;
           }
           if (stages125On) {
               this.stages125ScatterRings(x, y, rewardRings); // PORT (stages125): the 240x320 build's rings
               return true;
           }
           if (rewardRings <= 0 && (unleashed.hdart.HdArt.active() || unleashed.port.GameOptions.ringScatter)) {
               // PORT (VERSION: MOBILE, or RING LOSS: SCATTER; docs/GAME-CHANGES.md "Rings lost"): a hit loses the
               // rings as the 240x320 build does, every ring on its own; the 176x220 build (VERSION: CLASSIC, RING
               // LOSS: ONE RING, the default) throws one ring worth them all, as below
               this.stages125ScatterRings(x, y, 0);
               return true;
           }
           int ringCount;
           if (rewardRings <= 0) {
               ringCount = super.params[P_RINGS];
           } else {
               ringCount = rewardRings;
           }
           int ringActorCount = ringCount / 5;
           // ORIGINAL BEHAVIOR: never true (probably meant "> 0").
           if (ringCount % 5 > 5) {
               ringActorCount++;
           }
           if (ringActorCount == 0) {
               ringActorCount = 1;
           }
           if (ringActorCount > 3) {
               ringActorCount = 3;
           }
           if (rewardRings == 0) {
               ringActorCount = 1;
           }
           // Spawn the ring actors 120 degrees apart; they bounce away and can be collected again
           int angleDegrees = 0;
           for (int i = 0; i < ringActorCount; i++) {
               short[] ringParams;
               (ringParams = new short[3])[LP_FACING] = 0;
               ringParams[LP_VARIANT] = 8;
               ringParams[LP_LAYER] = 10;
               int ringVelX = 10 * GameLib.sin((angleDegrees << 8) / 360);
               int ringVelY = 10 * GameLib.cos((angleDegrees << 8) / 360);
               int spawnY;
               if (rewardRings <= 0) {
                   spawnY = y - (stages125On ? 4096 : 5120); // PORT (stages125): 20 of the 240x320 build's pixels there
               } else {
                   spawnY = y;
               }
               allocateCollisionResultsForNextActor = 1;
               Actor ring = Actor.createDynamicActor(TYPE_COLLECTIBLE, 6, x >> 8, spawnY >> 8, ringParams);
               if (rewardRings != 0) {
                   ring.uniqueId = 29998;
               } else {
                   ring.uniqueId = 29999;
               }
               scatteredRingRecoveryCount = super.params[P_RINGS];
               ring.params[COLLECTIBLE_SCATTERED] = 1;
               ring.tileCollisionFlags = 123;
               ring.drawFlags |= 1073741824;
               ring.velX = ringVelX;
               if (ringActorCount == 1) {
                   ring.velY = -ringVelY;
               } else {
                   ring.velY = ringVelY;
               }
               ring.activate();
               angleDegrees += 120;
           }
           if (rewardRings <= 0) {
               super.params[P_RINGS] = 0;
           }
           return true;
       }
   }

   /**
    * Draws the player (overrides Actor's): hidden with DRAW_HIDDEN, second palette during the
    * timed protection, blinking during the hurt cooldown, and the boost effect (sprite 3) while
    * boosting.
    */
   final void drawActor() {
      if ((super.drawFlags & DRAW_HIDDEN) != 0) {
          return;
      }
      if (super.params[P_TIMED_PROTECTION_FRAMES] > 0 && !stages125On) { // PORT (stages125): the 240x320 build keeps palette 0
            super.sprite.setPalette(1);
         } else {
            super.sprite.setPalette(0);
         }
      if (stages125On && hasAbilityFlag(ABILITY_BOOST) && super.params[P_TIMED_PROTECTION_FRAMES] > 0) {
         this.stages125DrawSparkleTrail(); // PORT (stages125): the 240x320 build's protection sparkles, behind everything
      }
      if (super.params[P_HURT_COOLDOWN] % 2 == 0) {
            this.stages125DrawAfterImages(); // PORT (stages125): the 240x320 build's after-images; nothing otherwise
            ExtrasHooks.beforePlayerDrawn(this); // PORT (extras): boost aura, Time Attack ghost
            // PORT (ART: MOBILE JAVA): the 240x320 build's boost aura, behind Sonic, replaces the streak
            boolean hdAura = !stages125On && hasAbilityFlag(ABILITY_BOOST) && Game.cameraCatchupLatched && Game.isKeyMaskActive(KEYS_FIRE, true)
               && unleashed.hdart.HdArt.boostAura(GameLib.graphics, this.getAnim(), Game.frameCounter,
                  // where drawActor puts Sonic (the level view starts viewOffsetY rows down the screen)
                  (this.xFixed >> 8) - Entity.getScrollX(1), (this.yFixed >> 8) - (Entity.getScrollY(1) - Game.viewOffsetY), this.drawFlags & 1);
            super.drawActor();
            if (stages125On && super.params[P_TIMED_PROTECTION_FRAMES] > 0) {
               // PORT (stages125): and its sparkles over Sonic, in his animation's own frame, opaque (that build has set
               // the sparkle palette's alpha back to 255 after the trail, its half-transparent colours included)
               GameLib.graphics.setPortAlphaOpaque();
               try {
                  unleashed.hdart.HdArt.sparkle(GameLib.graphics, this.getAnim(), this.getClampedAFrame(),
                     (this.xFixed >> 8) - Entity.getScrollX(1), (this.yFixed >> 8) - (Entity.getScrollY(1) - Game.viewOffsetY), this.drawFlags);
               } finally {
                  GameLib.graphics.setPortAlpha(255);
               }
            }
            if (stages125On && hasAbilityFlag(ABILITY_BOOST) && this.stages125BoostTimer > 0 && Game.isKeyMaskActive(KEYS_FIRE, true)
               && this.getAnim() != ANIM_S125_PROTECTION) {
               // PORT (stages125): the 240x320 build draws the aura over Sonic, its colours at alpha 179
               GameLib.graphics.setPortAlpha(179);
               try {
                  hdAura = unleashed.hdart.HdArt.boostAura(GameLib.graphics, this.getAnim(), Game.frameCounter,
                     (this.xFixed >> 8) - Entity.getScrollX(1), (this.yFixed >> 8) - (Entity.getScrollY(1) - Game.viewOffsetY), this.drawFlags & 1);
               } finally {
                  GameLib.graphics.setPortAlpha(255);
               }
            }
            // PORT (stages125): no streak on a 240x320 stage (that build has its aura only; the streak frame count is this Sonic's)
            if (!stages125On && !hdAura && hasAbilityFlag(ABILITY_BOOST) && Game.cameraCatchupLatched && Game.isKeyMaskActive(KEYS_FIRE, true)) {
               Player self = Actor.player;
               Game.sprites[3]
                  .paintAFrame(
                     GameLib.graphics,
                     0,
                     Game.frameCounter % self.sprite.getAFrameCount(0),
                     (self.xFixed >> 8) - Game.cameraX,
                     (self.yFixed >> 8) - Game.cameraY,
                     self.drawFlags,
                     0,
                     0
                  );
            }
         }
   }

   /**
    * Called by other actors on contact. Mode 1: stand on {@code actor} (state 3). Mode 4: move toward
    * {@code actor}, then play {@code animAfterApproach} (state 11).
    */
   public final void handleActorContactMode(Actor actor, int mode, int animAfterApproach) {
      switch (mode) {
         case CONTACT_STAND_ON:
            Actor.player.updateLandingAnimation();
            super.attachedActor = actor;
            if (actor.type == 47) {
               super.yFixed = actor.bbox[BOX_TOP] - 256;
            } else {
               super.yFixed = actor.yFixed + actor.bbox[BOX_TOP] - 256;
            }

            if (super.state == STATE_HURT) {
               this.setAnim(ANIM_IDLE, 0);
            }

            this.setPlayerState(STATE_ON_ACTOR, 0);
            super.velY = 0;
            return;
         case CONTACT_APPROACH:
            this.setPlayerState(STATE_APPROACH_TARGET, animAfterApproach);
            this.setAnim(ANIM_APPROACH_TARGET, 0);
            this.setFacingRelativeSpeed(1, true);
            pendingInteractionActor = actor;
      }
   }

   /**
    * Blocks the keys in {@code keyMask} until clearInputBlock (Game.onFrame masks them out); the second
    * argument is not used.
    */
   public static void blockInputKeys(int keyMask, int unusedFrames) {
      disabledKeyMask = keyMask;
      disabledKeyFramesRemaining = -1;
   }

   /** Ends a key block started by blockInputKeys. */
   public static void clearInputBlock() {
      disabledKeyMask = 0;
      disabledKeyFramesRemaining = 0;
   }

   /**
    * Inside a level region (water, see AIR_IN_WATER): runs the air meter params[P_AIR_LEFT] down by two thirds of the
    * frame time (integer division), and starts the death when it goes below 0 (clamping it to 0).
    * Paused while Game.pausePlayerMeterDrain.
    */
   private void updateTimedRegionCountdown() {
       if (Game.pausePlayerMeterDrain) {
           return;
       }
       super.params[P_AIR_LEFT] -= (GameLib.frameDeltaMs << 1) / 3;
       if (super.params[P_AIR_LEFT] < 0) {
           super.params[P_AIR_LEFT] = 0;
           Game.playGameSound(1, -1, false);
           this.setAnim(ANIM_DEATH, ANIM_PLAY_ONCE);
           this.setPlayerState(STATE_DEAD, 0);
           super.attachedActor = null;
       }
   }

   /**
    * Werehog arm throw on fire release: aims at the nearest target ahead (or straight ahead) and throws
    * the arm actor with the charged power. Returns the throw angle, or -1 without throwing when the
    * target is within CLOSE_RANGE.
    */
   private int launchAimedActor() {
      aimTarget = this.findNearestDirectionalTarget(true, false);
      int angle = (super.drawFlags & DRAW_FLIP_X) == 0 ? 0 : GameLib.ANGLE_180;
      if (aimTarget != null) {
         if (Actor.approxDistance(super.xFixed - aimTarget.xFixed, super.yFixed - aimTarget.yFixed) <= CLOSE_RANGE) {
            return -1;
         }

         angle = GameLib.atan2(aimTarget.xFixed - super.xFixed, super.yFixed - aimTarget.yFixed);
      }

      this.launchLinkActor(Actor.playerLinkActor.params[LINK_POWER], 0, angle);
      return angle;
   }

   /** Throws the link actor at {@code angle} with a speed from {@code power}. Inlined by the original's optimizer. */
   private void launchLinkActor(int power, int baseAnim, int angle) {
      if (power > ARM_MAX_POWER) {
         power = ARM_MAX_POWER;
      }

      Actor.playerLinkActor.setAnim(baseAnim + Actor.getLinkAngleIndex(angle), 0);
      int speed = ARM_THROW_SPEED + power * ARM_THROW_SPEED_PER_POWER;
      Actor.playerLinkActor.drawFlags &= ~DRAW_FLIP_X;
      Actor.playerLinkActor.drawFlags |= super.drawFlags & DRAW_FLIP_X;
      Actor.playerLinkActor.velX = speed * GameLib.sin(angle) >> 8;
      Actor.playerLinkActor.velY = -speed * GameLib.cos(angle) >> 8;
      Actor.playerLinkActor.params[LINK_ANGLE] = angle;
      Actor.playerLinkActor.xFixed = super.xFixed;
      Actor.playerLinkActor.yFixed = super.yFixed + super.bbox[BOX_BOTTOM];
      Actor.playerLinkActor.state = 1;
      Actor.playerLinkActor.drawFlags &= -8388609;
      Actor.playerLinkActor.drawFlags |= 33554432;
      Actor.playerLinkActor.updateBoundingBox();
   }

   /**
    * The nearest targetable actor (ACTOR_TARGETABLE) by approximate distance within TARGET_RANGE, on
    * the side the player faces ({@code ahead}) or the other side (an actor at the same x counts for
    * both). With {@code below} (homing attack) its y must be at least 2 pixels (512) greater than the
    * player's; without, at most 2 pixels greater (anything higher qualifies). With an active camera
    * region, its distance must also not exceed the horizontal distance from the player to that
    * region's bbox[BOX_RIGHT] (searching right) or bbox[BOX_LEFT] (searching left); the target's own position is
    * not checked against the region. Leaves its distance in Actor.scratchInts[SCRATCH_DISTANCE]. Null if none.
    */
   private Actor findNearestDirectionalTarget(boolean ahead, boolean below) {
      Actor nearest = null;
      int nearestDistance = TARGET_RANGE;
      Actor.scratchInts[SCRATCH_DISTANCE] = TARGET_RANGE;
      int distance = 0;
      boolean searchRight = (super.drawFlags & DRAW_FLIP_X) == 0;
      if (!ahead) {
         searchRight = !searchRight;
      }

      for (int i = 0; i < Game.activeActorCount; i++) {
         Actor actor;
         if (((actor = Game.activeActors[i]).flags & ACTOR_TARGETABLE) == 0) {
            continue;
         }

         if (below) {
            if (actor.yFixed - super.yFixed < TARGET_ROW_TOLERANCE) {
               continue;
            }
         } else if (actor.yFixed - super.yFixed > TARGET_ROW_TOLERANCE) {
            continue;
         }

         if (searchRight) {
            if (actor.xFixed < super.xFixed) {
               continue;
            }
         } else if (actor.xFixed > super.xFixed) {
            continue;
         }

         distance = Actor.approxDistance(super.xFixed - actor.xFixed, super.yFixed - actor.yFixed);
         int cameraBoundDistance = -9999;
         if (Game.activeCameraRegionActor != null) {
            if (searchRight) {
               cameraBoundDistance = Actor.approxDistance(super.xFixed - Game.activeCameraRegionActor.bbox[BOX_RIGHT], 0);
            } else {
               cameraBoundDistance = Actor.approxDistance(super.xFixed - Game.activeCameraRegionActor.bbox[BOX_LEFT], 0);
            }
         }

         if (distance <= TARGET_RANGE && (cameraBoundDistance == -9999 || distance <= cameraBoundDistance) && (nearest == null || nearest != null && distance < nearestDistance)) {
            nearestDistance = distance;
            nearest = actor;
            Actor.scratchInts[SCRATCH_DISTANCE] = distance;
         }
      }

      return nearest;
   }

   /**
    * State 10: runs the werehog's melee combo. A fire press within the timing window moves on to the next
    * hit when the current one ends; otherwise the combo ends and the previous state comes back. With
    * {@code reset} it only clears the press timing (called when a combo starts). Falls if the actor it
    * stands on is gone.
    */
   private void updateComboAnimation(boolean reset) {
      if (super.attachedActor != null && !super.attachedActor.overlapsActorWithVerticalAdjustment(this, false)) {
         super.attachedActor = null;
         this.setPlayerState(STATE_AIRBORNE, 0);
         return;
      } else if (reset) {
         lastComboPressFrame = 0;
         comboPressWithinWindow = false;
         return;
      } else {
         // Fire pressed again soon enough (within 6 frames of the last press, or 3 frames ago) queues the next hit
         if (Game.isKeyMaskActive(KEYS_FIRE, false)) {
            comboPressWithinWindow = Game.frameCounter - lastComboPressFrame < 6;
            lastComboPressFrame = Game.frameCounter;
         } else {
            if (Game.hasNewKeyInput(false)) {
               lastComboPressFrame = 0;
            }

            comboPressWithinWindow = false;
         }

         boolean comboEnded = false;
         boolean nextHitQueued = comboPressWithinWindow || Game.frameCounter - lastComboPressFrame < 3;
         switch (this.getAnim()) {
            case ANIM_COMBO_1:
               this.setFacingRelativeSpeed(512, true);
               super.params[27] = 2; // TODO-SLOT: 2 for combo hits 1 and 2, 5 for the finishers; never read
               if (this.hasAnimationCompleted()) {
                  if (nextHitQueued) {
                     this.setAnim(ANIM_COMBO_2, 0);
                  } else {
                     comboEnded = true;
                  }
               }
               break;
            case ANIM_COMBO_2:
               this.setFacingRelativeSpeed(512, true);
               super.params[27] = 2; // TODO-SLOT: 2 for combo hits 1 and 2, 5 for the finishers; never read
               if (this.hasAnimationCompleted()) {
                  if (nextHitQueued) {
                     if (this.findNearestDirectionalTarget(true, false) != null && GameLib.randomInt() % 2 == 0) {
                        this.setAnim(ANIM_COMBO_FINISH_B, 0);
                     } else {
                        this.setAnim(ANIM_COMBO_FINISH_A, 0);
                     }
                  } else {
                     comboEnded = true;
                  }
               }
               break;
            case ANIM_COMBO_FINISH_A:
            case ANIM_COMBO_FINISH_B:
               this.setFacingRelativeSpeed(512, true);
               super.params[27] = 5; // TODO-SLOT: 2 for combo hits 1 and 2, 5 for the finishers; never read
               if (this.hasAnimationCompleted()) {
                  comboEnded = true;
               }
               break;
            case 230:
               // 230 to 232: a second combo string; nothing in this class starts it
               if (this.hasAnimationCompleted()) {
                  this.previousState = STATE_GROUND;
                  this.previousStateArg = 0;
                  if (nextHitQueued) {
                     this.setAnim(231, 0);
                  } else {
                     comboEnded = true;
                  }
               }
               break;
            case 231:
               if (this.hasAnimationCompleted()) {
                  this.previousState = STATE_GROUND;
                  this.previousStateArg = 0;
                  if (nextHitQueued) {
                     this.setAnim(232, 0);
                  } else {
                     comboEnded = true;
                  }
               }
               break;
            case 232:
               if (this.hasAnimationCompleted()) {
                  this.previousState = STATE_GROUND;
                  this.previousStateArg = 0;
                  comboEnded = true;
               }
         }

         if (comboEnded) {
            lastComboPressFrame = 0;
            comboPressWithinWindow = false;
         }

         // Combo over: return to the state before it (state 11 becomes the ground state)
         if (comboEnded) {
            if (this.previousState == STATE_APPROACH_TARGET) {
               this.previousState = STATE_GROUND;
               this.previousStateArg = 0;
            }

            this.setPlayerState(this.previousState, this.previousStateArg);
            this.setAnim(ANIM_IDLE, 0);
         }
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md "Rings lost"): on a 240x320 stage the rings are lost as that build
    * loses them (port code from the behaviour notes): every ring flies out on its own and is worth one when
    * taken back, in rings of up to 18, 20 degrees apart (one ring when only 1 to 5 are left over, at most
    * three rings of rings), the first at 10 of its pixels a tick and each next one faster (+4 per ring, as it
    * counts); a single ring of rings goes up, more go every way. They start 20 of its pixels above the
    * player (at the point given for a reward). Their speeds are in its pixels (moved 4/5 in game pixels).
    */
   private void stages125ScatterRings(int x, int y, int rewardRings) {
      int left = rewardRings > 0 ? rewardRings : super.params[P_RINGS];
      int perRing = 18;
      int rounds = left / perRing;
      if (left % perRing > 5) {
         rounds++;
      }
      rounds = Math.max(1, Math.min(3, rounds));
      int speed = 10;
      for (int r = 0; r < rounds; r++) {
         if (left < perRing) {
            perRing = left;
         }
         for (int k = 0, angle = 0; k < perRing; k++, angle += 20) {
            short[] ringParams = {0, 8, 10};
            int vx = speed * GameLib.sin((angle << 8) / 360);
            int vy = speed * GameLib.cos((angle << 8) / 360);
            if (!stages125On) { // ART: MOBILE JAVA on a 176x220 stage: the 240x320 build's speeds in this game's pixels
               vx = unleashed.stages125.Stages125.toGame(vx);
               vy = unleashed.stages125.Stages125.toGame(vy);
            }
            allocateCollisionResultsForNextActor = 1;
            Actor ring = Actor.createDynamicActor(TYPE_COLLECTIBLE, 6, x >> 8, (rewardRings > 0 ? y : y - 4096) >> 8, ringParams);
            if (ring == null) {
               continue;
            }
            ring.params[COLLECTIBLE_SCATTERED] = 1;
            ring.tileCollisionFlags = 123;
            ring.drawFlags |= 1073741824;
            ring.velX = vx;
            ring.velY = rounds == 1 ? -vy : vy;
            ring.activate();
         }
         left -= perRing;
         speed += r * 4;
      }
      if (rewardRings <= 0) {
         super.params[P_RINGS] = 0;
      }
   }

   /** PORT (stages125): the 240x320 build's boost after-time (updates left; see stages125EndOfUpdate). */
   int stages125BoostTimer;
   /** PORT (stages125): updates left after a spin dash (the 240x320 build: 22; no speed lost at path segment ends meanwhile). */
   static int stages125SpinDashTimer;
   /** PORT (stages125): stages125Physics is on. */
   static boolean stages125On;
   /** PORT (stages125): the 240x320 build's protection pose (its Sonic sprite's animation 166). */
   static final int ANIM_S125_PROTECTION = 166;

   /**
    * PORT (stages125, docs/STAGES125.md): the player's whole update while the protection pose plays, as the
    * 240x320 build does it: one of its pixels up, and when the pose has played through, the move with the
    * animation and the other actors are back and the idle pose starts; the state is the ground state. Nothing
    * else of the update runs (no timers, controls or contacts).
    */
   private void stages125ProtectionPose() {
      this.s125SetJarPosition(this.s125JarX(), this.s125JarY() - 256);
      if (this.hasAnimationCompleted()) {
         super.drawFlags |= 33554432; // moves with its animation again
         this.setAnim(ANIM_IDLE, ANIM_RESTART);
         Actor.stages125PlayerOnly = false;
      }
      this.updateBoundingBox();
      super.state = STATE_GROUND;
   }

   /**
    * PORT (stages125): end of the player's update on a 240x320 stage: the after-boost time counts down
    * (not on the hurt blink's odd updates, as that build counts it where it draws the player) and the
    * after-image history moves on (Stages125Trail).
    */
   final void stages125EndOfUpdate() {
      if (stages125SpinDashTimer > 0) {
         stages125SpinDashTimer--;
      }
      if (hasAbilityFlag(ABILITY_BOOST) && super.params[P_HURT_COOLDOWN] % 2 == 0) {
         if (this.stages125BoostTimer > 0 && --this.stages125BoostTimer <= 0) {
            this.stages125TrailFading = true;
         }
         if (this.stages125TrailFading && --this.stages125TrailLength <= 0) {
            this.stages125TrailLength = 3;
            this.stages125TrailFading = false;
         }
      }
      // the history: two updates ago, one update ago, now (position in its pixels, animation, frame, flip)
      System.arraycopy(this.stages125Trail, 5, this.stages125Trail, 0, 10);
      this.stages125Trail[10] = this.s125JarX();
      this.stages125Trail[11] = this.s125JarY();
      this.stages125Trail[12] = this.getAnim();
      this.stages125Trail[13] = this.getClampedAFrame();
      this.stages125Trail[14] = super.drawFlags;
   }

   /** PORT (stages125): the after-image history, 3 entries of {x, y (240x320 pixels, 8.8), anim, frame, flags}, oldest first. */
   private final int[] stages125Trail = new int[15];
   /** PORT (stages125): the after-images' length (3, shorter while fading) and fading flag (240x320 build). */
   private int stages125TrailLength = 3;
   private boolean stages125TrailFading;

   /**
    * PORT (stages125, docs/STAGES125.md "Speed effect"): the 240x320 build's after-images, drawn behind
    * the player while the after-boost time runs: Sonic's own sprite at the history's older entries and
    * half-way between each and the next, the oldest faintest (alpha 51 + k * 153 / (2 * length - 1), k =
    * 0, 1, 2, 3 from the oldest), each pixel of the sprite at that alpha (Graphics.setPortAlpha: the
    * build sets its palette's alpha). Whole pixels; nothing smoothed.
    */
   private void stages125DrawAfterImages() {
      if (!stages125On || !hasAbilityFlag(ABILITY_BOOST) || this.stages125BoostTimer <= 0 || super.sprite == null) {
         return;
      }
      javax.microedition.lcdui.Graphics g = GameLib.graphics;
      int len = this.stages125TrailLength;
      int[] t = this.stages125Trail;
      int oldX = javax.microedition.lcdui.Graphics.nativeShiftX, oldY = javax.microedition.lcdui.Graphics.nativeShiftY;
      try {
         for (int i = 3 - len; i < 2; i++) {
            int e = i * 5, n = (i + 1) * 5;
            int anim = t[e + 2], frame = t[e + 3], flags = t[e + 4];
            if (anim < 0 || anim >= super.sprite.animFirstAFrame.length || frame < 0 || frame >= super.sprite.getAFrameCount(anim)) {
               continue;
            }
            g.setPortAlpha(51 + (i << 1) * 153 / ((len << 1) - 1));
            this.stages125PaintAt(g, -1, anim, frame, t[e], t[e + 1], flags);
            g.setPortAlpha(51 + ((i << 1) + 1) * 153 / ((len << 1) - 1));
            this.stages125PaintAt(g, -1, anim, frame, (t[e] + t[n]) / 2, (t[e + 1] + t[n + 1]) / 2, flags);
         }
      } finally {
         g.setPortAlpha(255);
         javax.microedition.lcdui.Graphics.nativeShiftX = oldX;
         javax.microedition.lcdui.Graphics.nativeShiftY = oldY;
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md "Protection"): while the protection lasts, the 240x320 build draws its
    * sparkle sprite (its 7/40, one animation per Sonic animation) at the after-image history's places, behind
    * everything of the player's and whatever the after-boost time: in each copy's animation, at the frame
    * counter's frame of it (animation 81 at the copy's own frame), each pixel at alpha 102 + k * 153 / (2 *
    * length - 1), k = 0..3 from the oldest. Whole pixels, nothing smoothed; the 240x320 sprite at run time.
    */
   private void stages125DrawSparkleTrail() {
      javax.microedition.lcdui.Graphics g = GameLib.graphics;
      int len = this.stages125TrailLength;
      int[] t = this.stages125Trail;
      int oldX = javax.microedition.lcdui.Graphics.nativeShiftX, oldY = javax.microedition.lcdui.Graphics.nativeShiftY;
      try {
         for (int i = 3 - len; i < 2; i++) {
            int e = i * 5, n = (i + 1) * 5;
            int anim = t[e + 2], count = unleashed.hdart.HdArt.sparkleFrames(anim);
            if (count <= 0) {
               continue;
            }
            int frame = anim == 81 ? t[e + 3] : Game.frameCounter % count;
            g.setPortAlpha(102 + (i << 1) * 153 / ((len << 1) - 1));
            this.stages125PaintAt(g, frame, anim, frame, t[e], t[e + 1], t[e + 4]);
            g.setPortAlpha(102 + ((i << 1) + 1) * 153 / ((len << 1) - 1));
            this.stages125PaintAt(g, frame, anim, frame, (t[e] + t[n]) / 2, (t[e + 1] + t[n + 1]) / 2, t[e + 4]);
         }
      } finally {
         g.setPortAlpha(255);
         javax.microedition.lcdui.Graphics.nativeShiftX = oldX;
         javax.microedition.lcdui.Graphics.nativeShiftY = oldY;
      }
   }

   /**
    * PORT (stages125): draws at 240x320 place (jx, jy) (that build's pixels, 8.8), on its exact pixel from the
    * ground's origin (as Game.stages125DrawExact places actors): Sonic's frame {@code frame} of {@code anim}, or,
    * with {@code sparkle} >= 0, that frame of the sparkle sprite's animation {@code anim}.
    */
   private void stages125PaintAt(javax.microedition.lcdui.Graphics g, int sparkle, int anim, int frame, int jx, int jy, int flags) {
      int sx = Entity.getScrollX(1), sy = Entity.getScrollY(1) - Game.viewOffsetY;
      int gx = (unleashed.stages125.Stages125.toGame(jx) >> 8) - sx, gy = (unleashed.stages125.Stages125.toGame(jy) >> 8) - sy;
      javax.microedition.lcdui.Graphics.nativeShiftX = Math.floorDiv(-sx * 5, 4) + (jx >> 8) - Math.floorDiv(gx * 5, 4);
      javax.microedition.lcdui.Graphics.nativeShiftY = Math.floorDiv(-sy * 5, 4) + (jy >> 8) - Math.floorDiv(gy * 5, 4);
      if (sparkle >= 0) {
         unleashed.hdart.HdArt.sparkle(g, anim, frame, gx, gy, flags);
      } else {
         super.sprite.paintAFrame(g, anim, frame, gx, gy, flags, 0, 0);
      }
   }

   /** PORT (stages125): the speed above which the player is "fast" for the 240x320 enemies (that build's e.i(): its top boost speed). */
   static int stages125FastSpeed() {
      return MAX_SPEED_BOOST;
   }

   /**
    * PORT (stages125, docs/STAGES125.md): the player's speeds, accelerations and the stronger gravities
    * as the 240x320 build has them (read in its player class, method by method against this one's: most
    * are this game's x 8/7, the jump x 5/4, the top speeds more) while a 240x320 stage is played
    * ({@code on}); this game's own values otherwise. Together with the 4/5 scale of the player's
    * movement (Actor.moveWithCollisionChecks, advanceAlongPath) the player moves as on the 240x320 build,
    * in game pixels. Gravity (512, 1024), air acceleration and drag and the slope gravities are the same
    * in both builds.
    */
   static void stages125Physics(boolean on) {
      stages125On = on;
      Actor.setStages125Tiles(on);
      stages125SpinDashTimer = 0;
      OVERSPEED_DECEL = on ? 25 : 112;
      HURT_COOLDOWN_FRAMES = on ? 50 : 25;
      TARGET_ROW_TOLERANCE = on ? 1024 : 512; // that build 1280 = 5 of its px: 4 game px
      SPIN_UNCURL_SPEED = on ? 512 : 392;
      PATH_ACCEL_FLAG512 = on ? 332 : 290;
      PATH_ACCEL_FLAG2048 = on ? 512 : 448;
      PATH_SLOW_SPIN = on ? 691 : 784;
      PATH_SLOW_FLAG256 = on ? 1152 : 1008;
      PATH_SLOW_FLAG2048 = on ? 768 : 672;
      PATH_SLIDE_BACK_DECEL = on ? 256 : 224;
      PATH_FRICTION_FLAG256 = on ? 768 : 672;
      PATH_FRICTION_FLAG2048 = on ? 256 : 224;
      PATH_FRICTION = on ? 307 : 448;
      JUMP_SPEED = (on ? 6400 : 5152);
      JUMP_SPEED_ALT_STAGE = (on ? 6400 : 5600);
      HANG_JUMP_SPEED = (on ? 7680 : 6720);
      DIAGONAL_JUMP_SPEED_X = (on ? 1280 : 1120);
      PATH_JUMP_SPEED = (on ? 4096 : 3584);
      MAX_JUMP_HOLD_RISE_SPEED = (on ? 7680 : 5376);
      JUMP_HOLD_LIFT = (short) (on ? 320 : 280);
      JUMP_HOLD_LIFT_WATER = (short) (on ? 224 : 196);
      SWING_JUMP_SPEED = (on ? 6400 : 5600);
      SWING_JUMP_PUSH_X = (on ? 768 : 672);
      SWING_FLING_SPEED_X = (on ? 2048 : 1792);
      GRAVITY_HURT = (on ? 768 : 672);
      KNOCKBACK_SPEED = (on ? 3072 : 2688);
      MAX_SPEED_BOOST = (on ? 6656 : 5824);
      MAX_SPEED_HANGING = (on ? 1536 : 1344);
      MAX_SPEED = (on ? 3242 : 2482);
      BRAKE_DECEL_BOOST = (on ? 672 : 588);
      BRAKE_DECEL = (on ? 160 : 140);
      GROUND_ACCEL = (on ? 192 : 168);
      GROUND_FRICTION = (on ? 192 : 168);
      SPIN_DASH_SPEED = (on ? 7679 : 4076); // 7679: that build's spin dash, unlike the boost's 7680, never stops at 0 energy
      RUN_FRICTION = (on ? 336 : 294);
      AUTO_SPIN_PATH_SPEED = (on ? 5120 : 4480);
      PATH_ACCEL = (on ? 384 : 336);
      WALK_SELECTION_SPEED = (on ? 512 : 448);
      MIN_PATH_SPEED = (on ? 1536 : 1344);
      MIN_FLAG4096_PATH_SPEED = (on ? 4505 : 3449);
      PATH_FALL_OFF_SPEED = (on ? 2560 : 2240);
      GRAVITY_HEAVY = (short) (on ? 1536 : 1280);
      GRAVITY_HEAVY_WATER = (short) (on ? 1228 : 1024);
      MAX_AIR_SPEED_X = (on ? 1536 : 1792);
      MIN_LOOP_ATTACH_SPEED = (on ? 3942 : 3017);
      WATER_SLOW_SPEED_LIMIT = (on ? 3840 : 3360);
      DASH_SPEED = (on ? 5632 : 4928);
      MIN_RISING_ATTACH_SPEED_X = (on ? 1024 : 896);
      START_WALK_SPEED = (on ? 1024 : 896);
      RUN_SPEED = (on ? 2048 : 1792);
      BOOST_SPEED = (on ? 7680 : 7168);
      HOMING_SPEED = (on ? 7680 : 7168);
      GRAB_LAUNCH_SPEED = (on ? 3072 : 1792);
      GROUND_POUND_FALL_SPEED = (on ? 4608 : 4032);
   }
}
