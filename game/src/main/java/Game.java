import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Graphics;
import javax.microedition.rms.RecordStore;

/**
 * The game itself: a state machine ({@link #gameState}) that runs the boot, menus, loading
 * screens, level play and result screens; level and actor management; the camera; key input;
 * the level task (cutscene) interpreter; and drawing of the HUD and menus.
 *
 * <p>Each frame, {@link #runFrame} calls {@link #runStatePhase} with one of the PHASE_ values:
 * PHASE_ENTER once when a state starts, PHASE_UPDATE and PHASE_DRAW every frame, and PHASE_EXIT
 * once when {@link #requestGameState} has asked for a new state.
 *
 * <p>The constants below are compile-time constants, so javac inlines them and the bytecode is
 * the same as with the plain numbers. Text ids index the language pack (see docs/formats/text.md).
 */
public final class Game extends GameLib implements Constants {
   // ---- Game states (gameState, pendingGameState, deferredGameState, menuReturnState) ----

   /** Startup: sets up image caches, math tables and the sprite arrays. */
   static final int STATE_STARTUP = 1;
   /** Boot loading: splash screens and copyright text while fonts, menu sprites and sounds load. */
   static final int STATE_BOOT_LOAD = 2;
   /** Title screen with the "do you want sound?" question, then "press 5". */
   static final int STATE_SOUND_PROMPT = 3;
   /**
    * Loading screen: runs the load in requestedLoadKind step by step, then goes to
    * deferredGameState.
    */
   static final int STATE_LOADING = 4;
   /** Main menu. */
   static final int STATE_MAIN_MENU = 6;
   /** Options menu (sound on/off, reset game). Returns to menuReturnState. */
   static final int STATE_OPTIONS = 7;
   /** Stage selection for normal play (zone tabs, act rows). */
   static final int STATE_STAGE_SELECT = 10;
   /** Pause menu over the level. */
   static final int STATE_PAUSE_MENU = 11;
   /** Level play. */
   static final int STATE_LEVEL = 13;
   /**
    * About screen: scrolling version and copyright text (reached from the main menu and after
    * the ending).
    */
   static final int STATE_CREDITS = 14;
   /** Help pages (controls for Sonic and the Werehog). Returns to menuReturnState. */
   static final int STATE_HELP = 15;
   /** Level results ("debriefing"): time, trick and ring bonus, total score and rank. */
   static final int STATE_LEVEL_RESULTS = 18;
   /** Level failed: "Sonic lost! Restart?" yes/no dialog over the level. */
   static final int STATE_LEVEL_FAILED = 19;
   /** Time attack stage selection. */
   static final int STATE_TIME_ATTACK_SELECT = 21;
   /** Time attack: the chosen stage's five best times, before the run starts. */
   static final int STATE_TIME_ATTACK_RECORDS = 22;
   /** Time attack result: the run's time and rank, with try again / select stage / quit. */
   static final int STATE_TIME_ATTACK_RESULT = 23;
   /** Stage intro: the stage title and its scrolling story text. */
   static final int STATE_STAGE_INTRO = 24;
   /** Emerald reward screen shown after a stage that awards an emerald. */
   static final int STATE_EMERALD_REWARD = 25;
   /** Ending text after the last stage; goes on to the credits. */
   static final int STATE_ENDING = 26;

   // ---- Phases of a state (the argument of runStatePhase and the run...Phase helpers) ----

   /** First frame of a state: set it up. */
   private static final int PHASE_ENTER = 0;
   /** Every frame: input and logic. */
   private static final int PHASE_UPDATE = 1;
   /** Every frame (when no dialog covers it): drawing. */
   private static final int PHASE_DRAW = 2;
   /** Last frame of a state, after a new state was requested: clean up. */
   private static final int PHASE_EXIT = 3;

   // ---- Load kinds (requestedLoadKind, activeLoadKind) for STATE_LOADING ----

   /** Load the title background and HUD sprites (8 steps). */
   private static final int LOAD_MENU = 0;
   /** Load the level in levelIndex (100 steps, see loadLevelStep). */
   private static final int LOAD_LEVEL = 1;
   /** Unload the current level (10 steps, see unloadLevelStep). */
   private static final int LOAD_UNLOAD_LEVEL = 2;
   /** No load requested (set once a load has finished). */
   private static final int LOAD_NONE = 5;

   // ---- Actions run when a menu's close transition ends (pendingMenuAction) ----

   /** Nothing pending. */
   private static final int MENU_ACTION_NONE = 0;
   /** Go to the loading screen (STATE_LOADING), which then goes to deferredGameState. */
   private static final int MENU_ACTION_LOAD = 1;
   /** Show the prepared dialog. */
   private static final int MENU_ACTION_OPEN_DIALOG = 2;
   /** Hide the dialog (its answer was given). */
   private static final int MENU_ACTION_CLOSE_DIALOG = 3;
   /** Go to deferredGameState. */
   private static final int MENU_ACTION_CHANGE_STATE = 4;

   // ---- Key bits (keysDown, keysNewlyPressed, rawKeyMask), set by mapKeyCodeToMask ----

   /** Key 0. */
   static final int KEYMASK_NUM0 = 1;
   /** Key 1. */
   static final int KEYMASK_NUM1 = 2;
   /** Key 2. */
   static final int KEYMASK_NUM2 = 4;
   /** Key 3. */
   static final int KEYMASK_NUM3 = 8;
   /** Key 4. */
   static final int KEYMASK_NUM4 = 16;
   /** Key 5. */
   static final int KEYMASK_NUM5 = 32;
   /** Key 6. */
   static final int KEYMASK_NUM6 = 64;
   /** Key 7. */
   static final int KEYMASK_NUM7 = 128;
   /** Key 8. */
   static final int KEYMASK_NUM8 = 256;
   /** Key 9. */
   static final int KEYMASK_NUM9 = 512;
   /** D-pad up. */
   static final int KEYMASK_UP = 1024;
   /** D-pad down. */
   static final int KEYMASK_DOWN = 2048;
   /** D-pad left. */
   static final int KEYMASK_LEFT = 4096;
   /** D-pad right. */
   static final int KEYMASK_RIGHT = 8192;
   /** D-pad center (fire / OK). */
   static final int KEYMASK_FIRE = 16384;
   /** Left soft key. */
   static final int KEYMASK_SOFT_LEFT = 32768;
   /** Right soft key. */
   static final int KEYMASK_SOFT_RIGHT = 65536;
   /** Key *. */
   static final int KEYMASK_STAR = 262144;
   /** Key #. */
   static final int KEYMASK_POUND = 524288;
   /** Every key bit (for clearKeyMask). */
   static final int KEYMASK_ALL = -1;
   /** Up: d-pad up or 2. */
   static final int KEYS_UP = KEYMASK_UP | KEYMASK_NUM2;
   /** Down: d-pad down or 8. */
   static final int KEYS_DOWN = KEYMASK_DOWN | KEYMASK_NUM8;
   /** Left: d-pad left or 4. */
   static final int KEYS_LEFT = KEYMASK_LEFT | KEYMASK_NUM4;
   /** Right: d-pad right or 6. */
   static final int KEYS_RIGHT = KEYMASK_RIGHT | KEYMASK_NUM6;
   /** Action: d-pad center or 5. */
   static final int KEYS_ACTION = KEYMASK_FIRE | KEYMASK_NUM5;
   /** Menu select: left soft key, d-pad center or 5. */
   static final int KEYS_SELECT = KEYMASK_SOFT_LEFT | KEYMASK_FIRE | KEYMASK_NUM5;

   // ---- Debug flags (bits of debugFlags, toggled by typing a code from debugCodeStrings, then #) ----

   /** Code "00": free movement for the player (Player) and some actors (Actor). */
   static final int DEBUG_FREE_MOVE = 0;
   /** Code "11": draw collision tile codes and path segments over the level. */
   static final int DEBUG_SHOW_COLLISION = 1;
   /** Code "99": show frames per second. */
   static final int DEBUG_SHOW_FPS = 2;
   /** Code "98": show memory use. */
   static final int DEBUG_SHOW_MEMORY = 3;
   /** Code "33": the player ignores actor hits (Player.onActorInteraction returns early). */
   static final int DEBUG_INVINCIBLE = 4;
   /** Code "77": unlock every stage and emerald (checked on the main menu). */
   static final int DEBUG_UNLOCK_ALL = 5;

   // ---- Menu items (menuTextIds entries) ----

   /** Mask that takes the text id out of a menu entry. */
   private static final int MENU_TEXT_ID_MASK = 0x0FFFFFFF;
   /** Bit set on a menu entry that is disabled (skipped by the cursor, drawn greyed). */
   private static final int MENU_ITEM_DISABLED = 0x80000000;
   /** savedMenuSelectionIndices slot of the main menu. */
   private static final int MENU_SLOT_MAIN = 0;
   /**
    * savedMenuSelectionIndices slot of the options menu: reset when the main menu opens the
    * options; no menu uses it in this build (the options screen keeps settingsSelectionIndex).
    */
   private static final int MENU_SLOT_OPTIONS = 2;
   /** savedMenuSelectionIndices slot of the pause menu. */
   private static final int MENU_SLOT_PAUSE = 5;
   /** savedMenuSelectionIndices slot of the stage selection. */
   private static final int MENU_SLOT_STAGE_SELECT = 8;
   /** savedMenuSelectionIndices slot of the time attack stage selection. */
   private static final int MENU_SLOT_TIME_ATTACK_SELECT = 9;
   /** menuTextIds index of the pause menu's sound on/off entry (pauseMenuTextIds). */
   private static final int PAUSE_ITEM_SOUND = 2;
   /** Number of menu rows shown at once. */
   private static final int MENU_VISIBLE_ROWS = 5;
   /** Light blue fill color of menu panels and dialogs (0xB4EDFF). */
   private static final int COLOR_PANEL = 0xB4EDFF;
   /** Length in milliseconds of a menu's open or close transition. */
   private static final long MENU_TRANSITION_MS = 300L;

   // ---- Sounds (playGameSound sound ids; 4 to 9 are the stage music tracks) ----

   /** No sound: playGameSound ignores it. */
   private static final int SOUND_NONE = -1;
   /** Title and menu music. */
   private static final int SOUND_TITLE_MUSIC = 0;
   /** Menu confirmation sound (played when sound is switched on). */
   private static final int SOUND_MENU_CONFIRM = 1;
   /** Level clear jingle. */
   private static final int SOUND_LEVEL_CLEAR = 2;
   /** Level failed jingle. */
   private static final int SOUND_LEVEL_FAILED = 3;
   /** Music of the day stages with tileset 0. */
   private static final int MUSIC_TILESET0 = 7;
   /** Music of the Werehog (night) stages. */
   private static final int MUSIC_WEREHOG = 8;
   /** Music of the boss stage with tileset 1. */
   private static final int MUSIC_BOSS_TILESET1 = 4;
   /** Music of the boss stage with tileset 2. */
   private static final int MUSIC_BOSS_TILESET2 = 9;
   /** Music of the day stages with tileset 1. */
   private static final int MUSIC_TILESET1 = 6;
   /** Music of the day stages with tileset 2. */
   private static final int MUSIC_TILESET2 = 5;
   /** soundVolumeLevels index of full volume (100). */
   private static final int VOLUME_LEVEL_FULL = 3;
   /** Number of sound ids (0 to 9). */
   private static final int SOUND_COUNT = 10;
   /** Primary sound channel (music). */
   private static final int CHANNEL_MUSIC = 0;
   /** Secondary sound channel (effects). */
   private static final int CHANNEL_EFFECTS = 1;

   // ---- Stage types (stageTypeFlags entries) ----

   /** Low byte of a stage type: its tileset (and music) index. */
   private static final int STAGE_TILESET_MASK = 0xFF;
   /** Stage type bit: a night stage played as the Werehog. */
   private static final int STAGE_FLAG_WEREHOG = 256;
   /** Stage type bit: a boss stage. */
   private static final int STAGE_FLAG_BOSS = 512;
   /** Index of the last stage. */
   private static final int LAST_LEVEL_INDEX = 7;
   /**
    * Number of best times kept per stage for time attack (bestLevelTimesMs holds 8 stages of
    * 5).
    */
   private static final int BEST_TIMES_PER_STAGE = 5;

   // ---- Emerald reward screen (rewardDisplayState) ----

   /** The emerald's reveal animation is playing in the middle of the screen. */
   private static final int REWARD_REVEAL = 0;
   /** The emerald moves to its slot. */
   private static final int REWARD_TO_SLOT = 1;
   /** All of the stage's emeralds are shown; waiting for the left soft key. */
   private static final int REWARD_DONE = 2;
   /** Looks for the stage's next emerald not yet unlocked. */
   private static final int REWARD_NEXT = 3;
   /** "New time attack stage unlocked" message; the left soft key goes on. */
   private static final int REWARD_UNLOCK_MESSAGE = 4;

   /** levelRewardAnimationIds[level] index of the stage's first emerald (-1 for none). */
   private static final int STAGE_FIRST_EMERALD = 0;

   // ---- Where to go after the level results (nextStageRoute) ----

   /** Last stage done: unload the level and show the ending. */
   private static final int ROUTE_ENDING = 0;
   /** Go to the next stage's intro. */
   private static final int ROUTE_NEXT_STAGE = 1;
   /** Show the emerald reward screen first. */
   private static final int ROUTE_EMERALD_REWARD = 2;

   // ---- Level actor records (levelActorParams entries: [0] flags, [1] unique id, [2] kind, [4] x, [5] y, ...) ----

   // Record slots (short[] records in levelActorParams / dynamic and region records; written by
   // parseLevelActorData and Actor.createDynamicActor). Package-private, shared with Actor.
   /** Record slot: RECORD_* flags. */
   static final int REC_FLAGS = 0;
   /** Record slot: unique id. */
   static final int REC_UNIQUE_ID = 1;
   /** Record slot: record kind (RECORD_KIND_*). */
   static final int REC_KIND = 2;
   /** Record slot: actor id. */
   static final int REC_ACTOR_ID = 3;
   /** Record slot: x (pixels). */
   static final int REC_X = 4;
   /** Record slot: y (pixels). */
   static final int REC_Y = 5;
   /** Record slot: activation word. */
   static final int REC_ACTIVATION = 6;
   /** Record slot: first authored param; record[REC_PARAMS + i] is the actor's levelParams[i]. */
   static final int REC_PARAMS = 7;
   /** Record slot of a RECORD_KIND_ITEM record: number of copies to make (0 once expanded). */
   private static final int REC_ITEM_COPY_COUNT = REC_PARAMS + 3;
   /** Record slot of a RECORD_KIND_ITEM record: x step (pixels) from one copy to the next. */
   private static final int REC_ITEM_COPY_STEP_X = REC_PARAMS + 4;
   /** Record slot of a RECORD_KIND_ITEM record: y step (pixels) from one copy to the next. */
   private static final int REC_ITEM_COPY_STEP_Y = REC_PARAMS + 5;
   /**
    * Record slot of a RECORD_KIND_ENCOUNTER_ZONE record: box x offset; the loader adds half of it
    * and half the width to x (Actor's encounter zone takes the same halves off again).
    */
   private static final int REC_ZONE_BOX_X = REC_PARAMS + 1;
   /** Record slot of a RECORD_KIND_ENCOUNTER_ZONE record: box y offset (see REC_ZONE_BOX_X). */
   private static final int REC_ZONE_BOX_Y = REC_PARAMS + 2;
   /** Record slot of a RECORD_KIND_ENCOUNTER_ZONE record: box width (pixels). */
   private static final int REC_ZONE_WIDTH = REC_PARAMS + 3;
   /** Record slot of a RECORD_KIND_ENCOUNTER_ZONE record: box height (pixels). */
   private static final int REC_ZONE_HEIGHT = REC_PARAMS + 4;
   /** Record slot of a RECORD_KIND_CAMERA_REGION record: width (pixels) of the area that spawns it. */
   private static final int REC_CAMERA_REGION_WIDTH = REC_PARAMS;
   /** Record slot of a RECORD_KIND_CAMERA_REGION record: height (pixels) of that area. */
   private static final int REC_CAMERA_REGION_HEIGHT = REC_PARAMS + 1;
   /**
    * Record slot of a checkpoint record (kind 26): its levelParams[1], the base animation. The
    * checkpoint writes its activated animation here so it survives a restart.
    */
   private static final int REC_CHECKPOINT_ANIM = REC_PARAMS + 1;
   /** Kind param (actorParams) of a water region record: width in pixels. */
   private static final int WATER_REGION_WIDTH = 0;
   /** Kind param (actorParams) of a water region record: height in pixels. */
   private static final int WATER_REGION_HEIGHT = 1;
   /** Kind param (actorParams) of a path header or path point record: the next point's id (-1 ends the path). */
   private static final int PATH_RECORD_NEXT_ID = 0;

   // Path records gathered by addRawPathSegment for buildPathSegments (rawPathSegmentRecords[i]).
   /** Raw path record slot: the record's authored id. */
   private static final int RAW_PATH_ID = 0;
   /** Raw path record slot: 0 for a path header, 1 for a path point. */
   private static final int RAW_PATH_TYPE = 1;
   /** Raw path record slot: the activation word (path flags of a header, segment flags of a point). */
   private static final int RAW_PATH_FLAGS = 2;
   /** Raw path record slot: x (pixels). */
   private static final int RAW_PATH_X = 3;
   /** Raw path record slot: y (pixels). */
   private static final int RAW_PATH_Y = 4;
   /** Raw path record slot: the next point's id; buildPathSegments turns it into its index (-1 = end). */
   private static final int RAW_PATH_NEXT = 5;

   /**
    * Record flag: the record has been processed by instantiateLevelActor (set on entry, also for
    * path and region records that create no actor) and is skipped by the spawn scans. Cleared
    * when the actor is taken out of the level (removeLevelActor), so it can be spawned again.
    */
   private static final int RECORD_SPAWNED = 2;
   /**
    * Record flag: excluded from spawning (the spawn scans skip it, instantiateLevelActor creates no
    * actor). Set by removeActorPermanently, and at load for path and level-region records, which
    * never become actors. A checkpoint restart clears it again on records that did not have it
    * when the checkpoint was saved.
    */
   private static final int RECORD_REMOVED = 4;
   /** Record kind of the player start in Sonic (day) stages. */
   private static final int RECORD_KIND_PLAYER = 0;
   /**
    * Record kind of the player start in Werehog (night) stages; both kinds create the Player,
    * and Player.initPlayer gives this one a larger energy meter (60 instead of 30). Seen in the
    * retail stage data: kind 19 is the player record of stages 1 and 6 exactly, the two
    * STAGE_FLAG_WEREHOG stages, and kind 0 that of the others; the Android port's stage
    * tools name it the same way (RecordKinds.PLAYER_WEREHOG).
    */
   private static final int RECORD_KIND_PLAYER_WEREHOG = 19;
   /**
    * Record kind of a ring or item box, or a row of them: parseLevelActorData expands
    * record[REC_ITEM_COPY_COUNT] copies, each a step further on.
    */
   private static final int RECORD_KIND_ITEM = 6;
   /** Record kind of the player link actor (Actor.playerLinkActor), spawned at load. */
   private static final int RECORD_KIND_PLAYER_LINK = 17;
   /**
    * Record kind of an encounter zone (Actor.encounterZoneActor); the loader moves its position
    * to the middle of its box.
    */
   private static final int RECORD_KIND_ENCOUNTER_ZONE = 20;
   /**
    * Record kind of a path header: its activation word becomes the path's flags (pathData[path][0],
    * Actor.getPathFlags) and its next-record id points to the first vertex. Its own x and y are
    * not used.
    */
   private static final int RECORD_KIND_PATH_HEADER = 100;
   /**
    * Record kind of a path vertex: x, y, next-record id, and an activation word that becomes the
    * flags of the segment starting here (Actor.getSegmentFlags), except on the last vertex.
    */
   private static final int RECORD_KIND_PATH_POINT = 101;
   /**
    * Record kind of a water region (a levelRegionRects rectangle; kind params WATER_REGION_WIDTH
    * and WATER_REGION_HEIGHT). Inside one (findContainingLevelRegion) the player falls with
    * Player.GRAVITY_WATER, its air meter (Player.P_AIR_LEFT) runs down and the HUD shows the air
    * gauge; entering one spawns a splash animation at its top edge. The Android port's notes
    * on this code name kind 105 the same way ("level region (water)", docs/ADVANCE.md there).
    */
   private static final int RECORD_KIND_WATER_REGION = 105;
   /** Record kind of a camera region (actor type 40), spawned when the player enters it. */
   private static final int RECORD_KIND_CAMERA_REGION = 106;
   /** Actor drawFlags bit: the actor was removed for good (neither updated nor drawn). */
   private static final int DRAW_FLAG_REMOVED = 0x40000;
   /** Unique ids above this belong to dynamic actors (dynamicActorParams), not level records. */
   private static final int DYNAMIC_ID_BASE = 20000;

   // ---- Level pack entries (GameLib.readPackEntry ids; docs/formats/tilemaps.md, levels.md) ----

   /** Level pack entry: background layer header (size). */
   private static final int LEVEL_ENTRY_BACKGROUND_HEADER = 0;
   /** Level pack entry: background layer tile ids. */
   private static final int LEVEL_ENTRY_BACKGROUND_TILES = 1;
   /** Level pack entry: background layer tile flags. */
   private static final int LEVEL_ENTRY_BACKGROUND_FLAGS = 2;
   /** Level pack entry: main layer header (size). */
   private static final int LEVEL_ENTRY_MAIN_HEADER = 3;
   /** Level pack entry: main layer tile ids. */
   private static final int LEVEL_ENTRY_MAIN_TILES = 4;
   /** Level pack entry: main layer tile flags. */
   private static final int LEVEL_ENTRY_MAIN_FLAGS = 5;
   /** Level pack entry: collision tiles (collisionTileData). */
   private static final int LEVEL_ENTRY_COLLISION = 7;
   /** Level pack entry: actor records (parseLevelActorData). */
   private static final int LEVEL_ENTRY_ACTORS = 8;
   /** Level pack entry: level tasks (levelTaskData). */
   private static final int LEVEL_ENTRY_TASKS = 9;

   // ---- savedCameraState slots (saveCheckpointState, restartLevelState) ----

   /** savedCameraState slot: cameraMode. */
   private static final int CAMERA_SAVE_MODE = 0;
   /** savedCameraState slot: cameraX. */
   private static final int CAMERA_SAVE_X = 1;
   /** savedCameraState slot: cameraY. */
   private static final int CAMERA_SAVE_Y = 2;
   /** savedCameraState slot: checkpointCameraSlot3Value (only saved and restored; nothing else sets it). */
   private static final int CAMERA_SAVE_SLOT3 = 3;
   /** savedCameraState slot: checkpointCameraSlot4Value (only saved and restored; nothing else sets it). */
   private static final int CAMERA_SAVE_SLOT4 = 4;
   /** savedCameraState slot: cameraMinX. */
   private static final int CAMERA_SAVE_MIN_X = 5;
   /** savedCameraState slot: cameraMaxX. */
   private static final int CAMERA_SAVE_MAX_X = 6;
   /** savedCameraState slot: cameraMinY. */
   private static final int CAMERA_SAVE_MIN_Y = 7;
   /** savedCameraState slot: cameraMaxY. */
   private static final int CAMERA_SAVE_MAX_Y = 8;
   /** Length of savedCameraState. */
   private static final int CAMERA_SAVE_SIZE = 9;

   // ---- timedIdSlots entries (queueTimedId) ----

   /** timedIdSlots entry slot: the id (-1 = free). */
   private static final int TIMED_SLOT_ID = 0;
   /** timedIdSlots entry slot: milliseconds left. */
   private static final int TIMED_SLOT_MS_LEFT = 1;

   // ---- restartLevelState modes ----

   /** Restart the whole level (after "restart" or "try again"). */
   static final int RESTART_FULL = 0;
   /** Go back to the last checkpoint (after losing a life). */
   static final int RESTART_CHECKPOINT = 1;

   // ---- Camera modes (cameraMode) ----

   /** The camera follows the player (updateFollowCamera). */
   private static final int CAMERA_FOLLOW = 0;
   /** The camera is moved by the level task (TASK_OP_CAMERA_MOVE). */
   private static final int CAMERA_TASK = 1;

   // ---- Screen overlay (screenOverlayState), a translucent cover over the level view ----

   /** No overlay. */
   private static final int OVERLAY_OFF = 0;
   /** Overlay shown at screenOverlayAmount. */
   private static final int OVERLAY_ON = 1;
   /** Overlay growing to 60%, then OVERLAY_ON. */
   private static final int OVERLAY_FADING_IN = 2;
   /** Overlay shrinking to 0, then OVERLAY_OFF. */
   private static final int OVERLAY_FADING_OUT = 3;

   // ---- Level task (cutscene script) opcodes, read by stepLevelTask ----

   /** Move the task camera: x, y (s16), frames (u8). */
   private static final int TASK_OP_CAMERA_MOVE = 11;
   /** Create a task actor: slot, (logged only), sprite, x, y, layer. */
   private static final int TASK_OP_SPRITE_NEW = 21;
   /** Delete a task actor: slot. */
   private static final int TASK_OP_SPRITE_DELETE = 22;
   /** OR a mask into a task actor's draw flags: slot, mask (s32). */
   private static final int TASK_OP_ADD_FLAGS = 23;
   /** Clear a mask from a task actor's draw flags: slot, mask (s32). */
   private static final int TASK_OP_REMOVE_FLAGS = 24;
   /**
    * Logged as "SetModule", but selects no sprite module: slot, animation, frame (255 = -1). Sets
    * the task actor's animation and frame and freezes its animation clock (aframeTimer = -1); if
    * both are -1, restarts the clock instead (aframeTimer = 0), so it animates again.
    */
   private static final int TASK_OP_SET_ANIM_FRAME = 25;
   /** Set a task actor's animation: slot, animation. */
   private static final int TASK_OP_SET_ANIM = 26;
   /** Set a task actor's animation relative to an animation base: slot, offset, base slot. */
   private static final int TASK_OP_SET_ANIM_EX = 27;
   /**
    * Logged as "ApplyAnimOff": slot. Calls the task actor's moveWithCollisionChecks, which moves
    * it by velX / velY (with tile collisions, or along its path); it does not add the animation
    * frame offset itself. How this relates to the logged name is unverified.
    */
   private static final int TASK_OP_APPLY_ANIM_OFFSET = 29;
   /** Set a task actor's position: slot, x, y (s16). */
   private static final int TASK_OP_SET_POS = 30;
   /** Set a task actor's two parameters (pixels, stored as fixed point): slot, a, b (s16). */
   private static final int TASK_OP_SET_PARAMS = 31;
   /**
    * Logged as "SetPalette": slot, palette. Only stores the value in the task actor's stateArg;
    * nothing found reads it as a palette (no Sprite.setPalette call follows), so its visible
    * effect is unverified.
    */
   private static final int TASK_OP_SET_PALETTE = 33;
   /** Wait until a task actor's animation ends: slot. */
   private static final int TASK_OP_WAIT_END_ANIM = 41;
   /** Wait a number of frames: frames. */
   private static final int TASK_OP_WAIT = 42;
   /** Run an event (triggerTaskEvent): group (a TASK_EVENT_ value), argument. */
   private static final int TASK_OP_EVENT = 43;
   /** Set an animation base used by TASK_OP_SET_ANIM_EX: base slot, value. */
   private static final int TASK_OP_SET_ANIM_BASE = 46;

   // ---- Level task event groups (the first operand of TASK_OP_EVENT) ----

   /** Player control; the argument: 0 enable input, 1 block input and stop, 2 and 3 clear or set a
    * player draw flag (3 also stops it), 4 enable input and clear that flag, 5 and 6 freeze or
    * resume the player's control update. */
   private static final int TASK_EVENT_PLAYER_CONTROL = 0;
   /** Set cameraMode to the argument. */
   private static final int TASK_EVENT_CAMERA_MODE = 2;
   /** Activate the level actor with the argument as id. */
   private static final int TASK_EVENT_ACTIVATE_ACTOR = 3;
   /** Cutscene letterbox bars; the argument picks show, hide or slide, small (16) or large (70). */
   private static final int TASK_EVENT_LETTERBOX = 4;
   /** Deactivate the level actor with the argument as id. */
   private static final int TASK_EVENT_DEACTIVATE_ACTOR = 6;
   /** Remove for good the level actor with the argument as id. */
   private static final int TASK_EVENT_REMOVE_ACTOR = 7;
   /** Move the player to the task actor in the argument's slot. */
   private static final int TASK_EVENT_MOVE_PLAYER = 10;
   /** Show the screen overlay at 80%. */
   private static final int TASK_EVENT_OVERLAY_ON = 12;
   /** Fade the screen overlay out. */
   private static final int TASK_EVENT_OVERLAY_FADE_OUT = 13;
   /** Fade the screen overlay in. */
   private static final int TASK_EVENT_OVERLAY_FADE_IN = 14;
   /**
    * Keep the player inside the camera view (argument 0) or let it go (1): sets or clears
    * Player.P_KEEP_IN_UPDATE_RECT, which makes Player.keepInsideUpdateRect clamp the player to
    * updateRect; nothing else reads that slot.
    */
   private static final int TASK_EVENT_KEEP_PLAYER_IN_VIEW = 18;
   /** Disable (argument 0) or enable (1) skipping the task with the left soft key. */
   private static final int TASK_EVENT_ALLOW_SKIP = 19;
   /** Resume (argument 0) or pause (1) the drain of the player's air meter (Player.P_AIR_LEFT). */
   private static final int TASK_EVENT_PAUSE_AIR_DRAIN = 20;
   /** Move the boss to the marker in the argument. */
   private static final int TASK_EVENT_BOSS_TO_MARKER = 21;
   /** Shake the camera for the argument's number of frames. */
   private static final int TASK_EVENT_CAMERA_SHAKE = 22;
   /**
    * Force input toward the player's facing (Player.isPressingTowardFacing) for about the
    * argument's number of frames (Player.forceTowardFacingInputForFrames).
    */
   private static final int TASK_EVENT_FORCE_TOWARD_FACING = 23;
   /** Dialog spoken by Sonic (or the Werehog); the argument is the text id. */
   private static final int TASK_EVENT_SONIC_SAYS = 24;
   /** Dialog spoken by Eggman; the argument is the text id. */
   private static final int TASK_EVENT_EGGMAN_SAYS = 25;
   /** Wait the argument's number of frames for the dialog to be read (or a key). */
   private static final int TASK_EVENT_DIALOG_WAIT = 26;
   /** Close the dialog (Chip flies away). */
   private static final int TASK_EVENT_DIALOG_END = 27;
   /** Dialog spoken by Chip, who flies in; the argument is the text id. */
   private static final int TASK_EVENT_CHIP_SAYS = 31;

   // ---- Text ids (GameLib.getText) ----

   /** Soft key label "select". */
   private static final int TEXT_SELECT = 39;
   /** Soft key label "OK". */
   private static final int TEXT_OK = 40;
   /** Soft key label "back". */
   private static final int TEXT_BACK = 41;
   /** Soft key label "next". */
   private static final int TEXT_NEXT = 43;
   /** Soft key label "skip". */
   private static final int TEXT_SKIP = 44;
   /** Dialog answer "yes". */
   private static final int TEXT_YES = 45;
   /** Dialog answer "no". */
   private static final int TEXT_NO = 46;
   /** Question asking whether to play with sound. */
   private static final int TEXT_ASK_SOUND = 51;
   /** Options label "sound". */
   private static final int TEXT_SOUND = 52;
   /** Option value "on". */
   private static final int TEXT_ON = 59;
   /** Option value "off". */
   private static final int TEXT_OFF = 60;
   /** "Loading..." */
   private static final int TEXT_LOADING = 61;
   /** "Press 5" prompt. */
   private static final int TEXT_PRESS_5 = 63;
   /** Question asking whether to exit the game. */
   private static final int TEXT_ASK_EXIT = 64;
   /** Main menu title. */
   private static final int TEXT_MAIN_MENU = 68;
   /** Main menu entry "new game". */
   private static final int TEXT_NEW_GAME = 69;
   /** "More games" entry (drawn in another palette); not in this build's menus. */
   private static final int TEXT_MORE_GAMES = 70;
   /** Menu entry and title "options". */
   private static final int TEXT_OPTIONS = 72;
   /** Menu entry and title "help". */
   private static final int TEXT_HELP = 73;
   /** Main menu entry and title "about". */
   private static final int TEXT_ABOUT = 75;
   /** Menu entry "exit". */
   private static final int TEXT_EXIT = 77;
   /** Options entry "reset game". */
   private static final int TEXT_RESET_GAME = 85;
   /** Question warning that all progress will be deleted. */
   private static final int TEXT_ASK_RESET = 87;
   /** Message that the game was reset. */
   private static final int TEXT_GAME_RESET = 88;
   /** Pause menu title. */
   private static final int TEXT_PAUSED = 89;
   /** Main menu entry "continue" (opens the stage selection). */
   private static final int TEXT_CONTINUE = 91;
   /** Pause menu entry "resume". */
   private static final int TEXT_RESUME = 92;
   /** Pause menu entry "restart". */
   private static final int TEXT_RESTART = 93;
   /** Question asking whether to go back to the main menu. */
   private static final int TEXT_ASK_MAIN_MENU = 94;
   /** Question asking whether to try again. */
   private static final int TEXT_ASK_TRY_AGAIN = 95;
   /** About text, with a "%s0" placeholder for the version. */
   private static final int TEXT_ABOUT_TEXT = 136;
   /** Main menu entry "time attack". */
   private static final int TEXT_TIME_ATTACK = 152;
   /** Soft key label "skip" for cutscenes. */
   private static final int TEXT_SKIP_CUTSCENE = 154;
   /** Level results title. */
   private static final int TEXT_DEBRIEFING = 155;
   /** Level results row "time bonus". */
   private static final int TEXT_TIME_BONUS = 156;
   /** Level results row "trick bonus". */
   private static final int TEXT_TRICK_BONUS = 157;
   /** Level results row "ring bonus". */
   private static final int TEXT_RING_BONUS = 158;
   /** Label "rank". */
   private static final int TEXT_RANK = 159;
   /** Message that Sonic lost (level failed). */
   private static final int TEXT_SONIC_LOST = 160;
   /** Stage selection tab label "zone". */
   private static final int TEXT_ZONE = 161;
   /** Name of the first zone; the next zones follow. */
   private static final int TEXT_FIRST_ZONE_NAME = 166;
   /** Story text of the first stage; the next stages follow. */
   private static final int TEXT_FIRST_STAGE_STORY = 171;
   /** Ending text. */
   private static final int TEXT_ENDING_STORY = 182;
   /** Help heading for Sonic; the Werehog's follows. */
   private static final int TEXT_FIRST_HELP_CHARACTER = 183;
   /** First help page; the next three follow. */
   private static final int TEXT_FIRST_HELP_PAGE = 185;
   /** Loading screen heading "Sonic controls". */
   private static final int TEXT_SONIC_CONTROLS = 197;
   /** Emerald reward screen title. */
   private static final int TEXT_GOT_EMERALD = 198;
   /** Emerald reward screen congratulation. */
   private static final int TEXT_EMERALD_CONGRATULATIONS = 199;
   /** Copyright text on the boot screen. */
   private static final int TEXT_COPYRIGHT = 202;
   /** Time attack result title on success. */
   private static final int TEXT_TIME_ATTACK_SUCCESS = 204;
   /** Time attack result title on failure. */
   private static final int TEXT_TIME_ATTACK_FAILED = 205;
   /** Label "your time". */
   private static final int TEXT_YOUR_TIME = 206;
   /** Label "your rank". */
   private static final int TEXT_YOUR_RANK = 207;
   /** Label "best time". */
   private static final int TEXT_BEST_TIME = 208;
   /** "1st"; "2nd" to "5th" follow. */
   private static final int TEXT_FIRST_PLACE = 209;
   /** Time attack result entry "select stage". */
   private static final int TEXT_SELECT_STAGE = 214;
   /** Time attack result entry "try again". */
   private static final int TEXT_TRY_AGAIN = 215;
   /** Time attack result entry "quit". */
   private static final int TEXT_QUIT = 216;
   /** Dialog speaker name "Sonic". */
   private static final int TEXT_SPEAKER_SONIC = 217;
   /** Dialog speaker name "Werehog". */
   private static final int TEXT_SPEAKER_WEREHOG = 218;
   /** Dialog speaker name "Chip". */
   private static final int TEXT_SPEAKER_CHIP = 219;
   /** Dialog speaker name "Eggman". */
   private static final int TEXT_SPEAKER_EGGMAN = 220;
   /** Message that a new time attack stage was unlocked. */
   private static final int TEXT_TIME_ATTACK_UNLOCKED = 221;
   /** Message that the run did not reach a rank. */
   private static final int TEXT_RANK_NOT_REACHED = 222;
   /** Pause menu entry "sound: off". */
   private static final int TEXT_SOUND_OFF = 223;
   /** Pause menu entry "sound: on". */
   private static final int TEXT_SOUND_ON = 224;
   /** Thanks-for-playing text after all stages (see showAlternateAboutText). */
   private static final int TEXT_ALL_LEVELS_FINISHED = 225;
   /** Prompt to look at other games (see showAlternateAboutText). */
   private static final int TEXT_OTHER_GAMES = 226;

   private static Display unusedDisplay;
   public static int gameState;
   private static int pendingGameState;
   private static boolean stateChangePending;
   private static boolean stateEntryPending;
   public static int frameCounter;
   private static int stateElapsedMs;
   static int viewOffsetY;
   static int viewWidth;
   static int viewHeight;
   static int mapWidthTiles;
   static int layerHeightTiles;
   static int mapHeightTiles;
   static int cameraX;
   static int cameraY;
   public static int cameraMaxX;
   public static int cameraMaxY;
   public static int cameraMinX;
   public static int cameraMinY;
   private static int checkpointCameraSlot3Value;
   private static int checkpointCameraSlot4Value;
   static Actor activeCameraRegionActor;
   static int[] updateRect = new int[4];
   static int[] nearRect = new int[4];
   /**
    * Widescreen: the camera the original game would have (for its 176-pixel view). The camera
    * code and the boss logic use it; cameraX is the camera of the (wider) picture, made from it
    * by updateWideCamera. The same as cameraX on the original screen.
    */
   static int logicCameraX;
   /** PORT (stages125): the camera look-ahead in the 240x320 build's pixels (updateFollowCamera). */
   static int stages125LeadX;
   /** PORT (stages125): the 240x320 build's camera (its screen's top left, game px), see updateFollowCamera. */
   static int stages125CameraX, stages125CameraY;
   /** PORT (stages125): the same camera in that build's own pixels (what it computes with). */
   static int stages125CameraJX, stages125CameraJY;
   /**
    * PORT (stages125, docs/STAGES125.md): the camera bounds a 240x320 camera region set (left, right, top, bottom), in
    * that build's pixels as it sets them, beside the game bound each was set with: while the game bound is still that
    * one, the 240x320 camera uses the exact value (the game bound x 5/4 was up to a pixel off it).
    */
   static final int[] stages125BoundJar = new int[4], stages125BoundGame = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};

   /** PORT (stages125): see {@link #stages125BoundJar}; the bounds in {@code limits} are the whole map's again. */
   static void stages125ForgetCameraBounds(int limits) {
      for (int i = 0; i < 4; i++) {
         if ((limits & (i == 0 ? 1 : i == 1 ? 4 : i == 2 ? 2 : 8)) != 0) {
            stages125BoundGame[i] = Integer.MIN_VALUE;
         }
      }
   }

   /** PORT (stages125): see {@link #stages125BoundJar}; camera region record {@code id} has set the bounds in {@code limits}. */
   static void stages125NoteCameraBounds(int id, int limits) {
      int[] r = unleashed.stages125.Stages125.cameraRegionJar(id);
      if (r == null) {
         return;
      }
      if ((limits & 1) != 0) { // CAMERA_LIMIT_LEFT
         stages125BoundGame[0] = cameraMinX;
         stages125BoundJar[0] = r[0];
      }
      if ((limits & 4) != 0) { // CAMERA_LIMIT_RIGHT
         stages125BoundGame[1] = cameraMaxX;
         stages125BoundJar[1] = r[0] + r[2] - 240;
      }
      if ((limits & 2) != 0) { // CAMERA_LIMIT_TOP
         stages125BoundGame[2] = cameraMinY;
         stages125BoundJar[2] = r[1];
      }
      if ((limits & 8) != 0) { // CAMERA_LIMIT_BOTTOM
         stages125BoundGame[3] = cameraMaxY;
         stages125BoundJar[3] = r[1] + r[3] - 320;
      }
   }
   /**
    * Widescreen: the original's 176-pixel view (logicCameraX, cameraY, 176 x viewHeight, 8.8
    * fixed point), for the boss and arena logic that keeps things on screen; updateRect is the
    * whole (wider) view. The same as updateRect on the original screen.
    */
   static int[] logicViewRect = new int[4];
   /** CAMERA_FOLLOW or CAMERA_TASK. */
   private static int cameraMode;
   public static int levelIndex = -1;
   private static int timeTrialLevelIndex = -1;
   private static boolean progressRecordFlagByte6;
   private static int highestUnlockedLevel;
   private static int highestTimeTrialLevel;
   private static int[] soundVolumeLevels = new int[]{0, 33, 80, 100};
   private static int progressRecordValueByte4 = 3;
   private static int progressRecordValueByte3 = 3;
   private static byte[] musicDurationSeconds = new byte[]{36, 3, 9, 7, 20, 20, 22, 25, 26, 30};
   private static long musicLoopStartMs = -1L;
   private static int interruptedSoundId = -1;
   private static int currentSoundId = -1;
   private static boolean resumeSoundLoop;
   /** The load running in STATE_LOADING (a LOAD_ value). */
   private static int activeLoadKind;
   /**
    * Step number of the running load (STATE_LOADING), or the scroll position of the stage intro
    * and about texts.
    */
   private static int screenStepOrScrollY;
   private static int loadStepCount;
   /** The load the next STATE_LOADING will run (a LOAD_ value). */
   private static int requestedLoadKind;
   /** The state to go to after a menu transition or a load. */
   private static int deferredGameState;
   /** The state the options and help screens return to (main menu or pause menu). */
   private static int menuReturnState;
   private static boolean loadTransitionPending;
   private static boolean loadComplete;
   private static boolean drawLoadingProgress;
   private static boolean showLoadingBackground;
   private static String loadStatusText;
   private static int leftSoftKeyTextId = -1;
   private static int rightSoftKeyTextId = -1;
   private static boolean preservedSoftKeyLabelFlag = false;
   private static int[] savedMenuSelectionIndices = new int[10];
   private static int[] menuSourceTextIds;
   private static int[] menuTextIds = new int[20];
   private static int menuSelectionIndex;
   private static int menuFirstVisibleIndex;
   private static int menuItemCount;
   private static int menuVisibleItemLimit;
   /** Action to run when the menu's close transition ends (a MENU_ACTION_ value). */
   private static int pendingMenuAction;
   private static boolean hasEnabledMenuItems = false;
   private static boolean showMenuScrollArrows = false;
   private static int selectedStageGroup = 0;
   private static int maxSelectableStageGroup = -1;
   private static int[] stageTabColors = new int[]{14835037, 1201877, 16371768, 4249262};
   private static int[] mainMenuTextIds = new int[]{TEXT_CONTINUE, TEXT_NEW_GAME, TEXT_TIME_ATTACK, TEXT_OPTIONS, TEXT_HELP, TEXT_ABOUT, TEXT_EXIT};
   /**
    * A second copy of the main menu's entries that nothing reads; the original's optimizer
    * removed the field but kept its initializer.
    */
   private static int[] spareMainMenuTextIds = new int[]{TEXT_CONTINUE, TEXT_NEW_GAME, TEXT_TIME_ATTACK, TEXT_OPTIONS, TEXT_HELP, TEXT_ABOUT, TEXT_EXIT};
   private static int[] pauseMenuTextIds = new int[]{TEXT_RESUME, TEXT_RESTART, TEXT_SOUND_OFF, TEXT_HELP, TEXT_MAIN_MENU, TEXT_EXIT};
   private static int[] levelTitleTextIds = new int[]{141, 142, 143, 144, 145, 146, 147, 148};
   private static int[] timeTrialResultMenuTextIds = new int[]{TEXT_TRY_AGAIN, TEXT_SELECT_STAGE, TEXT_QUIT};
   private static int[] stageGroup0TextIds = new int[]{162, 163};
   private static int[] stageGroup1TextIds = new int[]{162, 163, 165};
   private static int[] stageGroup2TextIds = new int[]{162, 163, 165};
   private static int[][] stageGroupTextIds = new int[][]{stageGroup0TextIds, stageGroup1TextIds, stageGroup2TextIds};
   private static boolean dialogVisible = false;
   private static boolean dialogResultPending = false;
   private static int dialogKind;
   private static int dialogTextId;
   private static String dialogRawText;
   private static int dialogSelection;
   private static boolean dialogAllowsCancel;
   private static int dialogTextHeight;
   private static int elapsedTimeScore = 0;
   private static int actorInteractionScore = 0;
   private static int collectedItemScore = 0;
   private static int totalStageScore = 0;
   private static int stageRankIndex = 0;
   private static String[] rankLabels = new String[]{"S", "A", "B", "C"};
   private static long slowerTimeScoreThresholdMs = 300000L;
   private static long fasterTimeScoreThresholdMs = 150000L;
   public static int scoredRewardPickupCount = 0;
   public static int scoredEnemyDefeatCount = 0;
   private static boolean soundEnabled;
   /** One bit per emerald unlocked (bit 0 also unlocks time attack). */
   private static int unlockedRewardBits;
   private static boolean progressRecordFlagByte0;
   private static boolean progressRecordFlagByte1;
   // PORT (stages125): two more entries, Mazuri's (level 8) and Chun-Nan act 3's (level 9), kept in their own
   // record store; "sn" still holds 8
   private static int[] bestLevelRanks = new int[10];
   private static int[] bestLevelTimesMs = new int[40];
   private int unusedStartupValue = 0;
   private static int levelDrawWarmupCounter = 0;
   private int bootLoadStep = 0;
   private static String[] startupTextLines;
   private static boolean loadingScreenDirty = true;
   private int[] loadingTipTextIds = new int[]{189, 190, 191, 192, 193, 194, 195, 196};
   private static int loadingTipState = 0;
   private static int restartMenuMusic = 0;
   private static int settingsSelectionIndex = 0;
   private boolean showAlternateAboutText;
   private static String[] creditsTextLines;
   private static int helpPageIndex = 0;
   private static int helpSectionIndex = 0;
   private static int resultsDismissedState = 0;
   /** Where to go after the level results (a ROUTE_ value). */
   private static int nextStageRoute = ROUTE_ENDING;
   private static boolean timeTrialMode = false;
   private int newTimeRankIndex;
   private static long resultTimeMs = 0L;
   private static Actor rewardDisplayActor;
   private static int[][] levelRewardAnimationIds = new int[][]{{-1}, {17}, {19}, {-1}, {21}, {23}, {25}, {27, 29}};
   private static int[] rewardSlotAnimationIds = new int[]{18, 20, 22, 24, 26, 28, 30};
   /** State of the emerald reward screen (a REWARD_ value). */
   private static int rewardDisplayState;
   private static int rewardRevealAnimationId;
   private static int rewardSlotX;
   private static boolean hasAutoPaused;
   public static Sprite[] sprites;
   private static Sprite[] tilesetSprites;
   public static Sprite[] fontSprites;
   private static Sprite splashSprites;
   private static Sprite hudSprites;
   private static Sprite menuSprites;
   private static Sprite titleBackgroundSprite;
   private static String currentWrappedText;
   private static int currentTextHeight;
   private static int menuTransitionDirection;
   private static long menuTransitionElapsedMs;
   private boolean unusedInstanceFlag;
   private static boolean screenDirty = false;
   private static boolean pauseMenuDirty = false;
   private static Entity[] tileLayerEntities;
   private static byte[] levelActorData;
   private static long requiredSpriteMask;
   private static int spriteLoadIndex;
   private static int levelPackBaseId = Integer.parseInt("/12".substring("/12".indexOf(47) + 1, "/12".length()));
   private static int tilesetPackBaseId = Integer.parseInt("/8".substring("/8".indexOf(47) + 1, "/8".length()));
   /**
    * Type of each stage: the tileset index in the low byte, plus STAGE_FLAG_WEREHOG and
    * STAGE_FLAG_BOSS.
    */
   private static int[] stageTypeFlags = new int[]{0, STAGE_FLAG_WEREHOG, 1, 1, STAGE_FLAG_BOSS | 1, 2, STAGE_FLAG_WEREHOG | 2, STAGE_FLAG_BOSS | 2};
   private static byte[][] layerEntryPayloads;
   public static Actor[] levelActors;
   public static Actor[] actorPool;
   private static byte[] usedActorSlot;
   public static short[][] levelActorParams;
   private static byte[] savedActorRemovedFlags;
   private static short[][] regionActorParams;
   private static int regionActorCount;
   public static short[][] dynamicActorParams;
   private static int levelActorParamCount;
   public static int levelActorCount;
   public static int dynamicActorCount;
   public static Actor[] activeActors = new Actor[30];
   public static int activeActorCount;
   private static Actor[] actorDrawList = new Actor[25];
   private static int actorDrawCount;
   static int nextDynamicActorId;
   private static int[] savedCameraState;
   private static int[] savedPlayerState;
   private static int savedLevelIndex = -1;
   private static int removedActorIdCount;
   private static short[] removedActorIds = new short[360];
   private static byte[] collisionTileData;
   static int actorScanFrameInterval = 1;
   private static int cameraLeadX = 0;
   public static int cameraCatchupXFixed8 = 0;
   /** PORT (stages125): the catch-up point in the 240x320 build's pixels (8.8) while cameraCatchupXFixed8 runs. */
   static int stages125CatchupJX;
   public static int cameraCatchupElapsedMs = 0;
   public static boolean cameraCatchupLatched = false;
   private static boolean unusedStaticFlag = false;
   private static int cameraShakeOffsetX = 0;
   private static int cameraShakeOffsetY = 0;
   private static int cameraShakeElapsedMs = 0;
   private static int cameraShakeDurationMs = 0;
   private static int cameraShakeAmplitudeX = 0;
   private static int cameraShakeAmplitudeY = 0;
   /**
    * Keys down this frame (KEYMASK_ bits). Despite the name, these are the held keys:
    * isKeyMaskActive(mask, true) reads them.
    */
   static int keysDown;
   /**
    * Keys that went down this frame (pressed now, not last frame). Despite the name, these are
    * the new presses: isKeyMaskActive(mask, false) reads them.
    */
   static int keysNewlyPressed;
   /**
    * Keys down as reported by keyPressed and keyReleased, copied into keysDown at the start
    * of each frame.
    */
   private static int rawKeyMask;
   /**
    * Keys released before the frame saw them; rawKeyMask is cleared at the end of the frame so
    * the press still counts once.
    */
   private static int releasedBeforeFrameMask;
   private static int[][] rawPathSegmentRecords = new int[600][];
   private static int rawPathSegmentCount = 0;
   private static int regionRectCapacity = 10;
   public static int[][] levelRegionRects;
   private static int levelRegionRectCount;
   private static String debugCodeInput = "";
   private static int[] debugKeyHistory = new int[32];
   private static boolean debugCodeSubmitPending = false;
   /** DEBUG_ flag bits. */
   private static int debugFlags;
   private static int debugKeyHistoryIndex;
   private static String[] debugCodeStrings = new String[]{"00", "11", "99", "98", "33", "77"};
   private static byte[] levelTaskData;
   static boolean taskRunning;
   private static boolean taskSkipEnabled;
   private static int taskScanIndex;
   private static int taskStartOffset;
   private static int taskEndOffset;
   private static int taskInstructionOffset;
   private static int taskInstructionCount;
   private static int taskWaitFrames;
   private static int taskCameraXFixed8;
   private static int taskCameraYFixed8;
   private static int taskCameraTargetXFixed8;
   private static int taskCameraTargetYFixed8;
   private static int taskCameraMoveFrames;
   static Actor[] taskActors;
   private static int[] taskAnimationBases;
   private static boolean taskFastForward = false;
   private static boolean taskDialogWaiting = false;
   private static int taskDialogWaitFrames = 0;
   private static int dialogSpeakerSlot = -1;
   private static int dialogMessageTextId = -1;
   private static boolean taskDialogVisible = false;
   private static int taskDialogX = 0;
   private static int taskDialogY = 0;
   private static int taskDialogWidth = 48;
   private static int taskDialogHeight = 7;
   private static int taskDialogStepX = 0;
   private static int taskDialogStepY = 0;
   private static int taskDialogPage = 0;
   private static int taskDialogPageCount = 0;
   private static String taskDialogContinueLabel = "5 >>";
   private static String[] taskDialogPages;
   private static Actor taskDialogActor = null;
   private static int taskDialogActorFrames = 0;
   private static boolean taskDialogActorLeaving = false;
   private static int letterboxBarHeight;
   /**
    * Cutscene letterbox bars: 0 none, 1 and 4 shown, 3 and 6 growing, 2 and 5 shrinking (see
    * drawLevelAndHud).
    */
   private static int letterboxState;
   private static int letterboxTargetHeight;
   /** An OVERLAY_ value. */
   private static int screenOverlayState;
   private static int screenOverlayAmount;
   static boolean pausePlayerMeterDrain = false;
   private static long levelElapsedMs = 0L;
   private static String levelTimerText;
   private static int[][] timedIdSlots = new int[][]{{-1, 0}, {-1, 0}, {-1, 0}};
   private static int lastSpeedMeterWidth = 0;
   private static String lastHudCounterText = "999";
   private static int lastPlayerMeterWidth = 999;
   private static int lastHudLives = 999;
   private static boolean hudBackgroundDirty = true;
   private static int lastOtherActorMeterWidth = 999;
   private static int lastPlayerNarrowMeterWidth = 999;
   private static int hudBarWidthScratch = 999;
   private static boolean hudValuesDirty = true;
   private static boolean timeTrialFailed = false;
   private static boolean creditsAdvanceRequested;

   /**
    * Called by the system when the game is hidden (a call, the menu key): remembers the music
    * that was playing so showNotify can restart it, stops the music and pauses the game loop.
    */
   public final void hideNotify() {
      Game self = this;
      interruptedSoundId = -1;

      try {
         if (currentSoundId >= 0 && Entity.isChannelPlaying(CHANNEL_MUSIC)) {
            interruptedSoundId = currentSoundId;
            resumeSoundLoop = true;
            if (currentSoundId == SOUND_LEVEL_CLEAR || currentSoundId == SOUND_LEVEL_FAILED) {
               resumeSoundLoop = false;
            }
         }

         System.out.println("s_interruptedSoundID = " + interruptedSoundId);
      } catch (Exception e) {
         interruptedSoundId = -1;
      }

      stopPrimarySound(CHANNEL_MUSIC);
      GameLib.pause();
   }

   /**
    * Called by the system when the game is shown again: resumes the game loop, restarts the
    * music that hideNotify interrupted and drops any keys held meanwhile.
    */
   public final void showNotify() {
      (this).resume();
      playGameSound(CHANNEL_MUSIC, interruptedSoundId, resumeSoundLoop);
      clearKeyMask(KEYMASK_ALL);
   }

   /**
    * Starts the stage music if the music channel is idle. Called every other frame during level
    * play.
    */
   static void ensureLevelMusic() {
      tryStartLevelMusic();
   }

   /** Starts the level music if needed, printing any error. Inlined by the original's optimizer. */
   private static void tryStartLevelMusic() {
      try {
         startLevelMusicIfIdle();
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /**
    * Starts the stage's music track when the music channel is idle. Inlined by the original's
    * optimizer.
    */
   private static void startLevelMusicIfIdle() {
      if (!Entity.isChannelPlaying(CHANNEL_MUSIC)) {
         if (isBaseTilesetStageZero(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, MUSIC_TILESET0, true);
            return;
         }

         if (isWerehogStage(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, MUSIC_WEREHOG, true);
            return;
         }

         if (hasStageFlag1And512(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, MUSIC_BOSS_TILESET1, true);
            return;
         }

         if (hasStageFlag2And512(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, MUSIC_BOSS_TILESET2, true);
            return;
         }

         if (isTilesetStageOne(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, MUSIC_TILESET1, true);
            return;
         }

         if (isTilesetStageTwo(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, MUSIC_TILESET2, true);
            return;
         }

         if (isTilesetStageThree(levelIndex)) {
            playGameSound(CHANNEL_MUSIC, SOUND_NONE, true);
         }
      }
   }

   /** Sets up the sound engine at boot and loads every sound except the stage music tracks. */
   private static void initializeSoundEngine() {
      loadStatusText = "-- LOAD SOUND ENGINE --";

      try {
         System.out.println("s_snd_maxNbSoundSlot : " + Entity.soundSlotCount);
         GameLib.loadStringTable("/0");
         Entity.initSound(SOUND_COUNT);
         Entity.setSoundVolume(soundVolumeLevels[VOLUME_LEVEL_FULL]);
         System.out.println("s_snd_maxNbSoundSlot : " + Entity.soundSlotCount);

         for (int sound = 0; sound < SOUND_COUNT; sound++) {
            // Every sound but the stage music; loadLevelMusic loads the one track a stage needs.
            if (sound != MUSIC_TILESET0 && sound != MUSIC_WEREHOG && sound != MUSIC_BOSS_TILESET1 && sound != MUSIC_BOSS_TILESET2 && sound != MUSIC_TILESET1 && sound != MUSIC_TILESET2 && sound != SOUND_NONE) {
               Entity.loadSound("/3", sound);
            }
         }
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /**
    * Plays a sound (one of the SOUND_ or MUSIC_ ids) if sound is enabled, stopping every other
    * sound first.
    * A looping sound is restarted by runFrame once its length in musicDurationSeconds has passed.
    * SOUND_NONE does nothing.
    */
   static void playGameSound(int channel, int soundId, boolean loop) {
      if (soundId == SOUND_NONE) {
         return;
      }

      if (soundEnabled) {
         try {
            stopSoundsBeforePlay();
            if (loop) {
               musicLoopStartMs = unleashed.port.Clock.millis(); // PORT (clock)
            } else {
               musicLoopStartMs = -1L;
            }

            Entity.playSound(channel, soundId, 1, 100, soundId);
            currentSoundId = soundId;
            return;
         } catch (Exception e) { e.printStackTrace(); } // one line: see the note above saveProgressRecord
      }
   }

   /**
    * Stops all game sounds before a new one starts.
    * MATCHING AID (not original code): the int result, always 0, which the caller ignores.
    * Gameloft's optimizer left a pushed-and-popped constant 0 right after this stop, but our
    * ProGuard replay would delete a plain unused constant; returning it from this method keeps it,
    * so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static int stopSoundsBeforePlay() {
      stopGameSounds();
      return 0;
   }

   /** Stops the music channel (the argument is ignored) and cancels the music loop. */
   static void stopPrimarySound(int unusedChannel) {
      if (soundEnabled) {
         Entity.stopChannel(CHANNEL_MUSIC);
         musicLoopStartMs = -1L;
      }
   }

   /** Stops every sound and cancels the music loop. */
   private static void stopGameSounds() {
      musicLoopStartMs = -1L;
      Entity.stopAllSounds();
   }

   /** Releases the music channel's player (the argument is ignored). */
   static void releasePrimarySound(int unusedChannel) {
      if (soundEnabled) {
         Entity.releaseChannel(CHANNEL_MUSIC);
      }
   }

   /** Tells whether sound is enabled and the music channel is playing (the argument is ignored). */
   private static boolean isPrimarySoundPlaying(int unusedChannel) {
      if (soundEnabled) {
         try {
            return Entity.isChannelPlaying(CHANNEL_MUSIC);
         } catch (Exception e) {
            return false;
         }
      } else {
         return false;
      }
   }

   /**
    * Asks for a change to another state (a STATE_ value). The change happens at the end of the
    * frame,
    * after the current state has run its PHASE_EXIT.
    */
   private static void requestGameState(int state) {
      pendingGameState = state;
      stateChangePending = true;
   }

   // ORIGINAL BEHAVIOR (not byte-identical): One spot differs, in state 24 (STATE_STAGE_INTRO's draw
   //   phase): the retail bytecode has 'GETSTATIC; INVOKESTATIC; BIPUSH 56; ISUB; POP2', left
   //   behind when Gameloft's optimizer inlined a helper and dropped its two unused int arguments
   //   with one POP2. Our ProGuard 4.2 replay either deletes that argument code or keeps it as
   //   separate POPs/ISTOREs; javac never compiles source to that shape. Every other instruction
   //   and jump target matches. Behavior is identical.
   /**
    * Runs one phase (a PHASE_ value) of the current game state, then the debug code input and
    * overlay.
    */
   private void runStatePhase(int phase) {
      try {
         switch (gameState) {
            case STATE_STARTUP:
               this.runStartupPhase(phase);
               break;
            case STATE_BOOT_LOAD:
               this.runBootLoadPhase(phase);
               break;
            case STATE_LOADING:
               this.runLoadingPhase(phase);
               break;
            case STATE_LEVEL:
               this.runLevelPhase(phase);
               break;
            case STATE_SOUND_PROMPT:
               this.runSoundPromptPhase(phase);
               break;
            case STATE_MAIN_MENU:
               this.runMainMenuPhase(phase);
               break;
            case STATE_OPTIONS:
               this.runSettingsPhase(phase);
               break;
            case STATE_PAUSE_MENU:
               this.runPauseMenuPhase(phase);
               break;
            case STATE_CREDITS:
               this.runCreditsPhase(phase);
               break;
            case STATE_HELP:
               runHelpPhase(phase);
               break;
            case STATE_LEVEL_RESULTS:
               this.runLevelResultsPhase(phase);
               break;
            case STATE_LEVEL_FAILED:
               this.runLevelFailedPhase(phase);
               break;
            case STATE_STAGE_SELECT:
               this.runStageSelectPhase(phase);
               break;
            case STATE_TIME_ATTACK_SELECT:
               this.runTimeTrialSelectionPhase(phase);
               break;
            case STATE_TIME_ATTACK_RECORDS:
               runTimeTrialRecordPhase(phase);
               break;
            case STATE_TIME_ATTACK_RESULT:
               this.runTimeTrialResultPhase(phase);
               break;
            case STATE_STAGE_INTRO:
               this.runStageIntroPhase(phase);
               break;
            case STATE_EMERALD_REWARD:
               this.runRewardDisplayPhase(phase);
               break;
            case STATE_ENDING:
               runEndingPhase(phase);
               break;
            // States 5, 8, 9, 12, 16, 17 and 20 are not used by this build.
            case 5:
            case 8:
            case 9:
            case 12:
            case 16:
            case 17:
            case 20:
            default:
               new StringBuffer().append("State [").append(gameState).append("] is undefined.").toString();
               break;
         }

         updateDebugInputAndOverlay();
      } catch (Exception e) {
      }
   }

   /** Runs one phase of the startup (STATE_STARTUP). Inlined by the original's optimizer. */
   private void runStartupPhase(int phase) {
      if (phase == PHASE_ENTER) {
         Sprite.initImageCachePools(2);
         Sprite.createImageCachePool(Sprite.CACHE_POOL_FONT, 40);
         Sprite.createImageCachePool(Sprite.CACHE_POOL_SPRITES, 50);
         GameLib.loadMathTables("/1", 0, 1);
         GameLib.openPack("/1");
         GameLib.closePack();
         GameLib.setTextEncoding("UTF-8");
         sprites = new Sprite[64];
         fontSprites = new Sprite[1];
         soundEnabled = false;
         this.unusedStartupValue = 0;
         hasAutoPaused = false;
         GameLib.atan2(5, 5);
      }

      if (phase == PHASE_UPDATE) {
         requestGameState(STATE_BOOT_LOAD);
      }
   }

   /** Runs one phase of the boot loading (STATE_BOOT_LOAD). Inlined by the original's optimizer. */
   private void runBootLoadPhase(int phase) {

      try {
         if (phase == PHASE_ENTER) {
            this.bootLoadStep = 0;

            try {
               GameLib.loadText("/" + GameLib.getLanguageCode(GameLib.LANGUAGE_EN), 0);
               startupTextLines = splitTextLines(GameLib.getText(TEXT_COPYRIGHT).toUpperCase());
               GameLib.openPack("/2");
               fontSprites[0] = loadSpriteFromPack(0, 7, false, false);
               fontSprites[0].useImageCachePool(Sprite.CACHE_POOL_FONT);
               short[] charMap = (short[]) (Object) GameLib.readPackArray(1); // (Object): one checkcast, as in the original
               fontSprites[0].setCharMap(charMap);
               GameLib.closePack();
            } catch (Exception e) {
               e.printStackTrace();
            }
         }

         if (phase == PHASE_UPDATE) {
            switch (this.bootLoadStep) {
               case 0:
                  GameLib.openPack("/5");
                  splashSprites = loadSpriteFromPack(0, 1, true, true);
                  GameLib.closePack();
                  screenDirty = true;
                  GameLib.loadMathTables("/1", 0, 1);
                  loadProgressRecord();
                  soundEnabled = false;
                  break;
               case 1:
                  GameLib.openPack("/5");
                  if (menuSprites == null) {
                     menuSprites = loadSpriteFromPack(3, 3, true, true);
                  }
                  break;
               case 2:
                  if (hudSprites == null) {
                     hudSprites = loadSpriteFromPack(2, 1, true, true);
                  }

                  GameLib.closePack();
                  break;
               case 3:
                  initializeSoundEngine();
            }

            this.bootLoadStep++;
            if (stateElapsedMs > 16000 && !tryFinishLoadTransition() && this.bootLoadStep >= 4) {
               deferredGameState = STATE_SOUND_PROMPT;
               requestedLoadKind = LOAD_MENU;
               requestGameState(STATE_LOADING);
            }
         }

         if (phase == PHASE_DRAW) {
            if (stateElapsedMs < 4000) {
               GameLib.setColor(-1);
               GameLib.fillRect(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
               splashSprites.paintFrame(
                  GameLib.graphics,
                  0,
                  GameLib.getScreenWidth() - splashSprites.getFrameWidth(0) >> 1,
                  GameLib.getScreenHeight() - splashSprites.getFrameHeight(0) >> 1,
                  0
               );
            } else if (stateElapsedMs < 8000) {
               GameLib.setColor(-1);
               GameLib.fillRect(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
               splashSprites.paintFrame(
                  GameLib.graphics,
                  1,
                  GameLib.getScreenWidth() - splashSprites.getFrameWidth(1) >> 1,
                  GameLib.getScreenHeight() - splashSprites.getFrameHeight(1) >> 1,
                  0
               );
            } else if (stateElapsedMs < 12000 && fontSprites[0] != null) {
               GameLib.setColor(0);
               GameLib.fillRect(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
               int lineHeight = fontSprites[0].getLineHeight();

               for (int line = 0; line < startupTextLines.length; line++) {
                  fontSprites[0].setPalette(5);
                  fontSprites[0].drawString(GameLib.graphics, startupTextLines[line], GameLib.getScreenWidth() >> 1, 40 + line * (lineHeight + 8), 17);
               }
            }

            screenDirty = false;
         }

         if (phase == PHASE_EXIT) {
            splashSprites = null;
            startupTextLines = null;
         }
      } catch (Exception ignored) {
      }
   }

   /**
    * Runs one phase of the sound prompt (STATE_SOUND_PROMPT). Inlined by the original's
    * optimizer.
    */
   private void runSoundPromptPhase(int phase) {
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(-1, -1, false);
         prepareConfirmationDialog(TEXT_ASK_SOUND, 1, false);
         dialogVisible = true;
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
      }

      if (phase == PHASE_UPDATE) {
         if (dialogResultPending) {
            dialogResultPending = false;
            if (dialogTextId == TEXT_ASK_SOUND) {
               if (dialogSelection == 1) {
                  soundEnabled = true;
                  progressRecordValueByte3 = 2;
                  progressRecordValueByte4 = 2;
                  playGameSound(CHANNEL_MUSIC, SOUND_TITLE_MUSIC, true);
                  saveProgressRecord();
               } else {
                  soundEnabled = false;
                  saveProgressRecord();
                  progressRecordValueByte3 = 2;
                  progressRecordValueByte4 = 2;
               }
            }
         }

         if (isKeyMaskActive(KEYS_ACTION, false)) {
            requestGameState(STATE_MAIN_MENU);
         }
      }

      if (phase == PHASE_DRAW) {
         if (titleBackgroundSprite != null && !dialogVisible) {
            drawTitleArt(0);
         } else {
            drawTitleArt(1);
         }

         if (!dialogVisible && (unleashed.port.Clock.millis() & 512L) != 0L) { // PORT (clock)
            this.drawCenteredText(0, 0, GameLib.getText(TEXT_PRESS_5).toUpperCase(), GameLib.getScreenWidth() >> 1, GameLib.getScreenHeight() - 18, 3);
         }
      }
   }

   /**
    * Looks up the resource for a load kind; every case was compiled out and yields null, which
    * is discarded. Inlined by the original's optimizer.
    */
   private static void selectLoadResource(int kind) {
      switch (kind) {
         case 0:
            getCompiledOutResource();
            break;
         case 1:
            getCompiledOutResource();
            break;
         case 2:
            getCompiledOutResource();
            break;
         case 4:
            getCompiledOutResource();
            break;
         case 3:
         default:
            getCompiledOutResource();
      }
   }

   /**
    * MATCHING AID (not original code): returns null, the value every case of the compiled-out
    * resource switch yields. The check never throws (the kind is always 0); it only makes our
    * ProGuard replay treat the call as having side effects, so it keeps the switch whose cases
    * only produce null, as Gameloft's optimizer did. Behavior is unaffected and the optimizer
    * removes the call.
    */
   private static Object getCompiledOutResource() {
      if (getCompiledOutLoadKind() != 0) {
         throw new IllegalStateException();
      }
      return null;
   }

   /** Runs one step of the current load. Inlined by the original's optimizer. */
   private void runLoadStep() {
      if (activeLoadKind == LOAD_MENU) {
         // Empty cases: the original keeps them (their code was compiled out).
         switch (screenStepOrScrollY) {
            case 0:
               break;
            case 2:
               break;
            case 3:
               break;
            case 4:
               break;
            case 5:
               break;
            case 1:
               GameLib.openPack("/5");
               titleBackgroundSprite = loadSpriteFromPack(1, 3, true, true);
               hudSprites = loadSpriteFromPack(2, 1, false, false);
               GameLib.closePack();
            case 6:
            case 7:
            default:
               break;
         }
      } else if (activeLoadKind == LOAD_LEVEL) {
         this.loadLevelStep();
      } else if (activeLoadKind == LOAD_UNLOAD_LEVEL) {
         unloadLevelStep();
      }
   }

   /**
    * MATCHING AID (not original code): returns the constant 0. Gameloft's optimizer kept a switch
    * on this 0 in runLoadingPhase, but our ProGuard replay would fold a literal 0 and drop the
    * switch; passing the 0 through this getter hides it from the replay's parameter propagation,
    * so the switch keeps the original's shape. Behavior is unaffected and the optimizer removes
    * the call.
    */
   private static int getCompiledOutLoadKind() {
      return 0;
   }

   /** Runs one phase of the loading screen (STATE_LOADING). Inlined by the original's optimizer. */
   private void runLoadingPhase(int phase) {
      if (phase == PHASE_ENTER) {
         loadingScreenDirty = true;
         setSoftKeyLabels(-1, -1, false);
         int loadKind = requestedLoadKind;
         loadComplete = false;
         loadTransitionPending = true;
         screenStepOrScrollY = 0;
         activeLoadKind = loadKind;
         rawPathSegmentCount = 0;
         loadStatusText = "";
         switch (activeLoadKind) {
            case 0:
               loadStepCount = 8;
               break;
            case 1:
               loadStepCount = 100;
               unloadAllLevelSteps();
               break;
            case 2:
               loadStepCount = 10;
         }

         drawLoadingProgress = true;
         showLoadingBackground = true;
         loadingTipState = 0;
         stopPrimarySound(CHANNEL_MUSIC);
         if (activeLoadKind == LOAD_LEVEL) {
            titleBackgroundSprite = null;
         }
      }

      if (phase == PHASE_EXIT) {
         requestedLoadKind = LOAD_NONE;
      }

      if (phase == PHASE_UPDATE) {
         selectLoadResource(getCompiledOutLoadKind());
         this.runLoadStep();
         if (!loadComplete && ++screenStepOrScrollY >= loadStepCount) {
            loadComplete = true;
         }

         if (loadComplete) {
            tryFinishLoadTransition();
         }
      }

      if (phase == PHASE_DRAW && drawLoadingProgress) {
         GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         if (showLoadingBackground && loadingScreenDirty || GameLib.justResumed) {
            drawMenuBackground();
         }

         if (drawLoadingProgress) {
            int barWidth;
            if ((barWidth = 134 * screenStepOrScrollY / loadStepCount) > 134) {
               barWidth = 134;
            }

            if (menuSprites == null) {
               GameLib.setColor(16777215);
               GameLib.drawRect(wideCenter() + 21, 192, 134, 16);
               GameLib.setColor(9437184);
               GameLib.fillRect(wideCenter() + 22, 193, barWidth - 2, 14);
            } else {
               if (requestedLoadKind == LOAD_LEVEL && (loadingScreenDirty || GameLib.justResumed) && activeLoadKind != LOAD_MENU) {
                  setRgbColor(COLOR_PANEL);
                  fillClippedRect(0, 18, GameLib.getScreenWidth(), 165);
                  paintMenuBar(GameLib.graphics, 2, (GameLib.getScreenHeight() >> 1) - 40);
                  paintMenuBar(GameLib.graphics, 3, (GameLib.getScreenHeight() >> 1) - 10);
                  fontSprites[0].setPalette(4);
                  Sprite font = fontSprites[0];
                  font.drawString(GameLib.graphics, GameLib.getText(TEXT_SONIC_CONTROLS).toUpperCase(), GameLib.getScreenWidth() >> 1, 25, 3);
               }

               if (activeLoadKind != LOAD_MENU) {
                  if (requestedLoadKind == LOAD_LEVEL) {
                     GameLib.setColor(238075);
                  } else {
                     GameLib.setColor(0);
                  }

                  GameLib.fillRect(wideCenter() + 118, 172, 15, 8);
                  fontSprites[0].setPalette(1);
                  Sprite font2 = fontSprites[0];
                  font2.drawString(GameLib.graphics, GameLib.getText(TEXT_LOADING).toUpperCase(), (GameLib.getScreenWidth() >> 1) - 10, 176, 3);
                  fontSprites[0]
                     .drawString(GameLib.graphics, "" + screenStepOrScrollY * (100 / loadStepCount), (GameLib.getScreenWidth() >> 1) + 40, 176, 3);
               }

               if (activeLoadKind == LOAD_LEVEL && (loadingScreenDirty || GameLib.justResumed) && activeLoadKind != LOAD_MENU) {
                  this.drawLoadingTip();
               }

               if (loadingScreenDirty || GameLib.justResumed) {
                  menuSprites.paintAFrame(GameLib.graphics, 13, 0, GameLib.getScreenWidth() >> 1, 192, 0, 0, 0);
                  loadingScreenDirty = false;
               }

               GameLib.setClip(wideCenter() + 21, 184, barWidth, 16);
               menuSprites.paintAFrame(GameLib.graphics, 14, 0, GameLib.getScreenWidth() >> 1, 192, 0, 0, 0);
               GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
            }
         }
      }
   }

   /** Picks a loading tip on first use, then draws it. Inlined by the original's optimizer. */
   private void drawLoadingTip() {
      switch (loadingTipState) {
         case 0:
            int tipIndex;
            byte tipBase;
            if (!isWerehogStage(levelIndex)) {
               tipIndex = GameLib.abs(GameLib.randomInt()) % 4;
               tipBase = 0;
            } else {
               tipIndex = GameLib.abs(GameLib.randomInt()) % 4;
               tipBase = 4;
            }

            int textId;
            currentWrappedText = GameLib.getText(textId = this.loadingTipTextIds[tipBase + tipIndex]).toUpperCase();
            currentWrappedText = fontSprites[0].wrapText(currentWrappedText, GameLib.getScreenWidth() - 40);
            fontSprites[0].measureText(currentWrappedText);
            loadingTipState = 1;
         default:
            fontSprites[0].setPalette(4);
            fontSprites[0]
               .drawMultilineString(
                  GameLib.graphics, currentWrappedText, GameLib.getScreenWidth() >> 1, (GameLib.getScreenHeight() >> 1) + 5 - 20, 3
               );
      }
   }

   /** Runs one phase of the main menu (STATE_MAIN_MENU). Inlined by the original's optimizer. */
   private void runMainMenuPhase(int phase) {
      this.keepReceiver();
      fontSprites[0].setLineSpacing(5);
      if (phase == PHASE_ENTER) {
         if (restartMenuMusic == 1) {
            playGameSound(CHANNEL_MUSIC, SOUND_TITLE_MUSIC, true);
            restartMenuMusic = 0;
         }

         stages125Leave(); // PORT (stages125): a 240x320 stage was left; does nothing otherwise
         initializeMenuItems(MENU_SLOT_MAIN, mainMenuTextIds, MENU_VISIBLE_ROWS);
         extrasUnlockAllOnMainMenu(); // PORT (extras): does nothing unless the option is on
         if (!hasSavedLevel()) {
            removeMenuItem(TEXT_CONTINUE, true);
         }

         if ((extrasUnlockedRewardBits() & 1) == 0) { // PORT (extras)
            removeMenuItem(TEXT_TIME_ATTACK, true);
         }

         setSoftKeyLabels(-1, TEXT_SELECT, false);
         timeTrialMode = false;
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         screenDirty = true;
         ensureTitleBackgroundLoaded();
         showMenuScrollArrows = true;
      }

      if (phase == PHASE_EXIT) {
         savedMenuSelectionIndices[MENU_SLOT_MAIN] = menuSelectionIndex;
         showMenuScrollArrows = false;
      }

      if (phase == PHASE_UPDATE) {
         if (isDebugFlagSet(DEBUG_UNLOCK_ALL)) {
            highestUnlockedLevel = levelIndex = LAST_LEVEL_INDEX;
            unlockedRewardBits = 127;
         }

         stages125StartIfRequested(); // PORT (stages125): debug entry (desktop runner); does nothing otherwise
         stageOverrideStartIfRequested(); // PORT (stage editor): test-play start; does nothing otherwise
         if (dialogResultPending) {
            dialogResultPending = false;
            menuTransitionElapsedMs = 0L;
            menuTransitionDirection = 1;
            if (dialogTextId == TEXT_ASK_EXIT && dialogSelection == 1) {
               GameLib.requestExit();
               return;
            }

            if (dialogTextId == TEXT_ASK_RESET && dialogSelection == 1) {
               resetProgress();
               levelIndex = 0;
               saveProgressRecord();
               requestGameState(STATE_STAGE_INTRO);
               return;
            }
         } else {
            updateMenuSelection();
            if (isKeyMaskActive(KEYS_SELECT, false)) {
               if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_NEW_GAME) {
                  if (hasSavedLevel()) {
                     pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                     prepareConfirmationDialog(TEXT_ASK_RESET, 0, true);
                  } else {
                     pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                     deferredGameState = STATE_STAGE_INTRO;
                     levelIndex = 0;
                     highestUnlockedLevel = 0;
                  }
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_OPTIONS) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_OPTIONS;
                  menuReturnState = STATE_MAIN_MENU;
                  savedMenuSelectionIndices[MENU_SLOT_OPTIONS] = 0;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_HELP) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_HELP;
                  menuReturnState = STATE_MAIN_MENU;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_ABOUT) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_CREDITS;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_CONTINUE) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_STAGE_SELECT;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_EXIT) {
                  pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                  prepareConfirmationDialog(TEXT_ASK_EXIT, 0, true);
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_TIME_ATTACK) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_TIME_ATTACK_SELECT;
               }
            }
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW) {
         if (dialogResultPending && dialogTextId == TEXT_ASK_EXIT && dialogSelection == 1) {
            GameLib.requestExit();
         } else if (screenDirty || GameLib.justResumed) {
            drawMenuBackground();
            if (!dialogVisible) {
               paintMenuBar(GameLib.graphics, 0, 0);
               fontSprites[0].setPalette(0);
               Sprite font = fontSprites[0];
               font.drawString(GameLib.graphics, GameLib.getText(TEXT_MAIN_MENU).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3);
               drawMenuItems(GameLib.graphics, 114);
               paintMenuBar(GameLib.graphics, 1, GameLib.getScreenHeight());
               GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
            }

            screenDirty = false;
         }
      }
   }

   /** Runs one phase of the settings menu (STATE_OPTIONS). Inlined by the original's optimizer. */
   private void runSettingsPhase(int phase) {
      this.keepReceiver();
      if (phase == PHASE_ENTER) {
         settingsSelectionIndex = 0;
         setSoftKeyLabels(TEXT_BACK, TEXT_SELECT, false);
         screenDirty = true;
         menusOptionsEnter(); // PORT (settings in game): opens the new OPTIONS page; does nothing when off
      }

      if (phase == PHASE_EXIT) {
         saveProgressRecord();
      }

      if (phase == PHASE_UPDATE) {
         byte lastOption = 1;
         if (menuReturnState == STATE_PAUSE_MENU || !hasSavedLevel()) {
            lastOption = 0;
         }

         if (dialogResultPending) {
            dialogResultPending = false;
            menuTransitionElapsedMs = 0L;
            menuTransitionDirection = 1;
            if (dialogTextId == TEXT_ASK_RESET && dialogSelection == 1) {
               resetProgress();
               saveProgressRecord();
               savedMenuSelectionIndices[MENU_SLOT_MAIN] = 1;
               String message = GameLib.getText(TEXT_GAME_RESET).toUpperCase();
               dialogKind = 0;
               dialogTextId = -1;
               dialogRawText = message;
               currentWrappedText = fontSprites[0].wrapText(dialogRawText, 156);
               fontSprites[0].measureText(currentWrappedText);
               dialogTextHeight = Sprite.getTextHeight();
               screenDirty = true;
               dialogVisible = true;
            }
         } else if (!menusOptionsUpdate()) { // PORT (settings in game): the new OPTIONS page's keys; false when off
            if (isKeyMaskActive(KEYS_UP, false)) {
               if (--settingsSelectionIndex < 0) {
                  settingsSelectionIndex = lastOption;
               }

               screenDirty = true;
            }

            if (isKeyMaskActive(KEYS_DOWN, false)) {
               if (++settingsSelectionIndex > lastOption) {
                  settingsSelectionIndex = 0;
               }

               screenDirty = true;
            }

            if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
               pendingMenuAction = MENU_ACTION_CHANGE_STATE;
               if ((deferredGameState = menuReturnState) == STATE_MAIN_MENU && !isPrimarySoundPlaying(CHANNEL_MUSIC)) {
                  playGameSound(CHANNEL_MUSIC, SOUND_TITLE_MUSIC, true);
               }
            }

            switch (settingsSelectionIndex) {
               case 0:
                  if (isKeyMaskActive(KEYS_RIGHT, false) || isKeyMaskActive(KEYS_LEFT, false) || isKeyMaskActive(KEYS_SELECT, false)) {
                     soundEnabled = !soundEnabled;
                     screenDirty = true;
                     if (soundEnabled) {
                        playGameSound(CHANNEL_EFFECTS, SOUND_MENU_CONFIRM, false);
                        restartMenuMusic = 1;
                     } else {
                        stopGameSounds();
                        restartMenuMusic = 0;
                     }
                  }
                  break;
               case 1:
                  if (isKeyMaskActive(KEYS_SELECT, false)) {
                     pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                     prepareConfirmationDialog(TEXT_ASK_RESET, 0, true);
                     screenDirty = true;
                  }
            }

            updateMenuTransition(true);
         }
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawMenuBackground();
         if (!dialogVisible) {
            if (!menusDrawOptions()) { // PORT (settings in game): the new OPTIONS page; false when off
               drawSettingsMenu();
            }
            GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         }

         screenDirty = false;
      }
   }

   /**
    * Runs one phase of the stage selection (STATE_STAGE_SELECT). Inlined by the original's
    * optimizer.
    */
   private void runStageSelectPhase(int phase) {
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(TEXT_BACK, TEXT_SELECT, false);
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         selectedStageGroup = getStageGroupForLevel(levelIndex);
         savedMenuSelectionIndices[MENU_SLOT_STAGE_SELECT] = getLevelRowInSelectedGroup(levelIndex);
         maxSelectableStageGroup = getStageGroupForLevel(extrasHighestUnlockedLevel()); // PORT (extras)
         stages125StageSelect(); // PORT (stages125): the MAZURI zone; does nothing otherwise
         initializeStageSelectionMenu();
         screenDirty = true;
      }

      if (phase == PHASE_UPDATE) {
         this.updateStageSelectionMenu();
         if (isKeyMaskActive(KEYS_SELECT, false) && hasEnabledMenuItems) {
            levelIndex = getLevelIndexForGroupRow(menuSelectionIndex);
            pendingMenuAction = MENU_ACTION_CHANGE_STATE;
            deferredGameState = STATE_STAGE_INTRO;
         }

         if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
            requestGameState(STATE_MAIN_MENU);
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawMenuBackground();
         drawStageSelectionMenu();
         GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         screenDirty = false;
      }
   }

   /** Runs one phase of the pause menu (STATE_PAUSE_MENU). Inlined by the original's optimizer. */
   private void runPauseMenuPhase(int phase) {
      this.keepReceiver();
      if (phase == PHASE_ENTER) {
         // PORT (stage editor): in a test-play RETURN TO EDITOR in place of MAIN MENU (unleashed.menus.TestPlayMenu);
         // the original's rows otherwise
         initializeMenuItems(MENU_SLOT_PAUSE, unleashed.menus.TestPlayMenu.pauseItems(pauseMenuTextIds, TEXT_MAIN_MENU,
            unleashed.stages.pack.StageOverride.testing()), MENU_VISIBLE_ROWS);
         if (soundEnabled) {
            menuTextIds[PAUSE_ITEM_SOUND] = TEXT_SOUND_ON;
         }

         menusPauseEnter(); // PORT (settings in game): OPTIONS in place of SOUND; does nothing when off
         setSoftKeyLabels(TEXT_BACK, TEXT_SELECT, false);
         stopGameSounds();
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         screenDirty = true;
         showMenuScrollArrows = true;
      }

      if (phase == PHASE_EXIT) {
         if (pendingGameState == STATE_LEVEL || pendingGameState == STATE_LOADING) {
            menuSelectionIndex = 0;
            hasAutoPaused = false;
            showMenuScrollArrows = false;
            menusStageBehind = null; // PORT (settings in game): the stage picture is from this pause only
            menusHudBehind = null;
         }

         savedMenuSelectionIndices[MENU_SLOT_PAUSE] = menuSelectionIndex;
      }

      if (phase == PHASE_UPDATE) {
         if (dialogResultPending) {
            dialogResultPending = false;
            menuTransitionElapsedMs = 0L;
            menuTransitionDirection = 1;
            if (dialogTextId == TEXT_ASK_MAIN_MENU && dialogSelection == 1) {
               requestedLoadKind = LOAD_UNLOAD_LEVEL;
               deferredGameState = STATE_MAIN_MENU;
               restartMenuMusic = 1;
               requestGameState(STATE_LOADING);
               return;
            }

            if ((dialogTextId == TEXT_RESTART || dialogTextId == TEXT_ASK_TRY_AGAIN) && dialogSelection == 1) {
               savedPlayerState = null;
               levelElapsedMs = 0L;
               restartLevelState(RESTART_FULL);
               AdvanceHooks.restartFromPauseMenu(); // PORT (advance, menus new): an Advance stage starts again too
               requestGameState(STATE_LEVEL);
               return;
            }

            if (dialogTextId == TEXT_ASK_EXIT && dialogSelection == 1) {
               GameLib.requestExit();
               return;
            }
         } else if (!menusPauseUpdate()) { // PORT (settings in game): OPTIONS and QUICK OPTIONS; false when off
            updateMenuSelection();
            if (isKeyMaskActive(KEYS_SELECT, false)) {
               if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_RESUME) {
                  clearKeyMask(KEYMASK_ALL);
                  hudBackgroundDirty = true;
                  hudValuesDirty = true;
                  requestGameState(STATE_LEVEL);
                  return;
               }

               if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_RESTART && unleashed.port.Extras.quickRestart) {
                  // PORT (extras): quick restart, the same as answering yes to "try again?"
                  savedPlayerState = null;
                  levelElapsedMs = 0L;
                  restartLevelState(RESTART_FULL);
                  AdvanceHooks.restartFromPauseMenu(); // PORT (advance, menus new): an Advance stage starts again too
                  requestGameState(STATE_LEVEL);
                  return;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_RESTART) {
                  pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                  prepareConfirmationDialog(TEXT_ASK_TRY_AGAIN, 0, true);
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_SOUND_ON || (menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_SOUND_OFF) {
                  screenDirty = true;
                  if (soundEnabled = !soundEnabled) {
                     menuTextIds[PAUSE_ITEM_SOUND] = TEXT_SOUND_ON;
                     playGameSound(CHANNEL_EFFECTS, SOUND_MENU_CONFIRM, false);
                  } else {
                     stopGameSounds();
                     menuTextIds[PAUSE_ITEM_SOUND] = TEXT_SOUND_OFF;
                  }
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_HELP) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_HELP;
                  menuReturnState = STATE_PAUSE_MENU;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_MAIN_MENU) {
                  pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                  prepareConfirmationDialog(TEXT_ASK_MAIN_MENU, 0, true);
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_EXIT) {
                  pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                  prepareConfirmationDialog(TEXT_ASK_EXIT, 0, true);
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == unleashed.menus.TestPlayMenu.RETURN_TO_EDITOR) {
                  // PORT (stage editor): RETURN TO EDITOR (test-play only): the game ends as after EXIT's "yes",
                  // and the editor takes the test-play back
                  clearKeyMask(KEYMASK_ALL);
                  GameLib.requestExit();
                  return;
               }
            } else if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
               hudBackgroundDirty = true;
               hudValuesDirty = true;
               requestGameState(STATE_LEVEL);
               return;
            }

            updateMenuTransition(true);
         }
      }

      if (phase == PHASE_DRAW) {
         if (dialogResultPending) {
            if (dialogTextId == TEXT_ASK_EXIT && dialogSelection == 1) {
               GameLib.requestExit();
               return;
            }

            if (dialogTextId == TEXT_ASK_TRY_AGAIN && dialogSelection == 1) {
               return;
            }
         }

         if (screenDirty || GameLib.justResumed || pauseMenuDirty) {
            if (screenDirty && !menusDrawStageBehind()) { // PORT (settings in game): the dimmed stage; false when off
               drawLevelAndHud();
            } else if (pauseMenuDirty) {
               // PORT (settings in game): the kept stage picture again, so a selection frame that reaches past the
               // panel (QUICK OPTIONS rows) leaves nothing behind when it moves; does nothing when off
               menusDrawStageBehind();
            }

            setSoftKeyLabels(TEXT_BACK, TEXT_SELECT, false);
            if (menusDrawPause()) {
               // PORT (settings in game): the restyled pause menu was drawn; false when off
            } else if (!dialogVisible) {
               GameLib.graphics.setColor(COLOR_PANEL);
               GameLib.fillRect(20, 25, GameLib.getScreenWidth() - 40, GameLib.getScreenHeight() - 51);
               GameLib.graphics.setColor(0);
               GameLib.fillRect(0, 0, GameLib.getScreenWidth(), 16);
               GameLib.fillRect(0, GameLib.getScreenHeight() - 16, GameLib.getScreenWidth(), 16);
               paintMenuBar(GameLib.graphics, 0, 0);
               fontSprites[0].setPalette(0);
               Sprite font = fontSprites[0];
               font.drawString(GameLib.graphics, GameLib.getText(TEXT_PAUSED).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3);
               drawMenuItems(GameLib.graphics, 114);
               GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
            } else {
               GameLib.graphics.setColor(0);
               GameLib.fillRect(0, 0, GameLib.getScreenWidth(), 16);
            }

            screenDirty = false;
            pauseMenuDirty = false;
         }
      }
   }

   /** Runs one phase of the level play (STATE_LEVEL). Inlined by the original's optimizer. */
   private void runLevelPhase(int phase) {

      try {
         if (phase == PHASE_ENTER) {
            resultsDismissedState = 0;
            setSoftKeyLabels(-2, -1, false);
            stopPrimarySound(CHANNEL_MUSIC);
            releasePrimarySound(CHANNEL_MUSIC);
            requestedLoadKind = LOAD_NONE;
            // PORT (advance): a day stage in Advance mode starts the Advance engine (does nothing in Classic)
            AdvanceHooks.onLevelEnter(levelIndex, timeTrialMode, Actor.player != null ? Actor.player.params[Player.P_LIVES] : 3, soundEnabled);
            unleashed.hdart.HdArt.enterLevel(); // PORT (art): MOBILE JAVA animations follow level time
         }

         if (phase == PHASE_UPDATE) {
            if (frameCounter % 2 == 0) {
               ensureLevelMusic();
            }

            unleashed.hdart.HdArt.levelUpdate(); // PORT (art): MOBILE JAVA animations stop when the level does
            if (!AdvanceHooks.levelUpdate()) { // PORT (advance): the Advance stage replaces the level update
               this.updateLevelFrame();
               ExtrasHooks.afterLevelUpdate(); // PORT (extras): sound effect events, ghost recording
               if (unleashed.stages.pack.StageOverride.testing() && Actor.player != null) { // PORT (stage editor): the test-play trail (state 20: dead)
                  unleashed.stages.pack.TestPlayTrail.frame(levelIndex, Actor.player.xFixed, Actor.player.yFixed, Actor.player.state == 20,
                     stateChangePending && pendingGameState == STATE_LEVEL_RESULTS);
               }
            }
         }

         if (phase == PHASE_DRAW) {
            drawLevelAndHud();
            unleashed.port.Clock.millis(); // PORT (clock)
         }
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /**
    * Runs one frame of level play: task, camera, actors and the pause check. Inlined by the
    * original's optimizer.
    */
   private void updateLevelFrame() {
      this.keepReceiver();
      if (taskRunning) {
         stepLevelTask();
      }

      switch (cameraMode) {
         case CAMERA_TASK:
            logicCameraX = taskCameraXFixed8 >> 8;
            cameraY = cameraY + getSmoothedCameraDelta((taskCameraYFixed8 >> 8) - cameraY);
            break;
         case CAMERA_FOLLOW:
            updateFollowCamera(false);
      }

      if (!isWerehogStage(levelIndex) && !isBossStage(levelIndex)) {
         logicCameraX = clampInt(logicCameraX, cameraMinX, cameraMaxX + wideExtra());
      }

      cameraY = clampInt(cameraY, cameraMinY, cameraMaxY);
      updateWideCamera();
      Entity.setLayerScroll(Entity.MAP_LAYER_BACKGROUND, cameraX, cameraY);
      Entity.setLayerScroll(Entity.MAP_LAYER_MAIN, cameraX, cameraY);
      updateRect[Entity.BOX_LEFT] = cameraX << 8;
      updateRect[Entity.BOX_TOP] = cameraY << 8;
      updateRect[Entity.BOX_RIGHT] = cameraX + viewWidth << 8;
      updateRect[Entity.BOX_BOTTOM] = cameraY + viewHeight << 8;
      nearRect[Entity.BOX_LEFT] = cameraX - BASE_WIDTH * 70 / 100 << 8;
      nearRect[Entity.BOX_TOP] = cameraY - BASE_WIDTH * 70 / 100 << 8;
      nearRect[Entity.BOX_RIGHT] = cameraX + viewWidth + BASE_WIDTH * 70 / 100 << 8;
      nearRect[Entity.BOX_BOTTOM] = cameraY + viewHeight + BASE_WIDTH * 70 / 100 << 8;
      if (unleashed.stages125.Stages125.playing(levelIndex)) {
         stages125UpdateRects();
      }
      updateActorListsAndActors();
      int scanPhase;
      if ((scanPhase = GameLib.frameCount % actorScanFrameInterval) == 0) {
         cullDistantActors();
      }

      if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false) || GameLib.justResumed && !hasAutoPaused) {
         hasAutoPaused = true;
         clearKeyMask(KEYMASK_ALL);
         requestGameState(STATE_PAUSE_MENU);
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md): draws an actor on a 240x320 stage at its exact 240x320 pixel (its place
    * there, rounded down, from the ground layer's origin), as that build does: drawn from its whole game pixel at
    * 5/4 it could land a pixel off, leaving a 1-px seam between the pieces of a big object.
    */
   private static void stages125DrawExact(Actor actor) {
      int sx = Entity.getScrollX(1), sy = Entity.getScrollY(1) - viewOffsetY;
      // its exact place there where it is known (placed at its record, moved in that build's units), else the 5/4
      int jx = actor.s125JarX() >> 8, jy = actor.s125JarY() >> 8;
      javax.microedition.lcdui.Graphics.nativeShiftX = Math.floorDiv(-sx * 5, 4) + jx - Math.floorDiv(((actor.xFixed >> 8) - sx) * 5, 4);
      javax.microedition.lcdui.Graphics.nativeShiftY = Math.floorDiv(-sy * 5, 4) + jy - Math.floorDiv(((actor.yFixed >> 8) - sy) * 5, 4);
      if (actor.s125Icon) {
         actor.stages125IconShift(sx, sy); // an item's icon on its way to the HUD: on that build's screen
      }
      try {
         actor.drawActor();
      } finally {
         javax.microedition.lcdui.Graphics.nativeShiftX = 0;
         javax.microedition.lcdui.Graphics.nativeShiftY = 0;
      }
   }

   /**
    * PORT (stages125, docs/STAGES125.md): the 240x320 build's rectangles: its camera (stages125CameraX, Y) and
    * its whole 240x320 screen, 192 x 256 game pixels, with its margin of 70% of its width.
    */
   private static void stages125UpdateRects() {
      if (cameraMode != CAMERA_FOLLOW) {
         stages125CameraX = logicCameraX - (S125_VIEW_W - BASE_WIDTH >> 1);
         stages125CameraY = cameraY - (S125_VIEW_H - viewHeight >> 1);
      }
      updateRect[Entity.BOX_LEFT] = stages125CameraX << 8;
      updateRect[Entity.BOX_TOP] = stages125CameraY << 8;
      updateRect[Entity.BOX_RIGHT] = stages125CameraX + S125_VIEW_W << 8;
      updateRect[Entity.BOX_BOTTOM] = stages125CameraY + S125_VIEW_H << 8;
      nearRect[Entity.BOX_LEFT] = stages125CameraX - S125_NEAR << 8;
      nearRect[Entity.BOX_TOP] = stages125CameraY - S125_NEAR << 8;
      nearRect[Entity.BOX_RIGHT] = stages125CameraX + S125_VIEW_W + S125_NEAR << 8;
      nearRect[Entity.BOX_BOTTOM] = stages125CameraY + S125_VIEW_H + S125_NEAR << 8;
      // widescreen: what the wider picture shows (its whole height, the MOBILE HUD's bands too) is drawn as
      // well; which actors move stays the 240x320 build's (updateRect, nearRect above)
      // (with a margin for the frames drawn between two updates, whose camera is between theirs)
      stages125DrawRect[Entity.BOX_LEFT] = Math.min(updateRect[Entity.BOX_LEFT], cameraX - S125_DRAW_MARGIN << 8);
      stages125DrawRect[Entity.BOX_TOP] = Math.min(updateRect[Entity.BOX_TOP], cameraY - viewOffsetY - S125_DRAW_MARGIN << 8);
      stages125DrawRect[Entity.BOX_RIGHT] = Math.max(updateRect[Entity.BOX_RIGHT], cameraX + viewWidth + S125_DRAW_MARGIN << 8);
      stages125DrawRect[Entity.BOX_BOTTOM] = Math.max(updateRect[Entity.BOX_BOTTOM], cameraY - viewOffsetY + GameLib.getScreenHeight() + S125_DRAW_MARGIN << 8);
   }

   /** PORT (stages125, widescreen): the 240x320 build's screen and the wider picture around it (stages125UpdateRects). */
   private static final int[] stages125DrawRect = new int[4];
   private static final int S125_DRAW_MARGIN = 32;

   /**
    * PORT (stages125, docs/STAGES125.md): the rectangle an actor's drawn frame is tested against to be drawn
    * (Actor.stages125DrawnInView): the 240x320 build's screen (updateRect); in widescreen also all the wider
    * picture shows, so that no piece is left out at its sides (drawing only).
    */
   static int[] stages125DrawRect() {
      return wideExtra() > 0 ? stages125DrawRect : updateRect;
   }

   /**
    * MATCHING AID (not original code): does nothing. Gameloft's optimizer kept the state helpers
    * that never use {@code this} as instance methods (their receiver store survives), but our
    * ProGuard replay would make them static; calling this keeps them instance methods, so the
    * bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private void keepReceiver() {
   }

   /** Runs one phase of the help screens (STATE_HELP). Inlined by the original's optimizer. */
   private static void runHelpPhase(int phase) {
      if (phase == PHASE_ENTER) {
         helpPageIndex = 0;
         helpSectionIndex = 0;
         setSoftKeyLabels(TEXT_BACK, TEXT_NEXT, false);
         screenDirty = true;
      }

      if (phase == PHASE_UPDATE) {
         if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
            requestGameState(menuReturnState);
         }

         if (isKeyMaskActive(KEYS_LEFT, false)) {
            if (--helpPageIndex < 0) {
               helpPageIndex = 3;
            }

            screenDirty = true;
         }

         if (isKeyMaskActive(KEYS_RIGHT, false) || isKeyMaskActive(KEYS_SELECT, false)) {
            if (++helpPageIndex > 3) {
               helpPageIndex = 0;
            }

            screenDirty = true;
         }

         helpSectionIndex = 0;
         if (helpPageIndex > 1) {
            helpSectionIndex = 1;
         }
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawMenuBackground();
         paintMenuBar(GameLib.graphics, 0, 0);
         fontSprites[0].setPalette(0);
         Sprite font = fontSprites[0];
         font.drawString(GameLib.graphics, GameLib.getText(TEXT_HELP).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3);
         fontSprites[0].setPalette(4);
         int characterTextId;
         fontSprites[0]
            .drawString(GameLib.graphics, GameLib.getText(characterTextId = TEXT_FIRST_HELP_CHARACTER + helpSectionIndex).toUpperCase(), GameLib.getScreenWidth() >> 1, 24, 3);
         fontSprites[0].setPalette(0);
         int pageTextId;
         fontSprites[0]
            .drawMultilineString(GameLib.graphics, GameLib.getText(pageTextId = TEXT_FIRST_HELP_PAGE + helpPageIndex).toUpperCase(), GameLib.getScreenWidth() >> 1, 54, 17);
         String pageLabel = "( " + (helpPageIndex + 1) + " / " + 4 + " )";
         fontSprites[0].setPalette(4);
         fontSprites[0].drawString(GameLib.graphics, pageLabel, GameLib.getScreenWidth() >> 1, GameLib.getScreenHeight() - 20, 17);
      }
   }

   /**
    * Runs one phase of the level results (STATE_LEVEL_RESULTS). Inlined by the original's
    * optimizer.
    */
   private void runLevelResultsPhase(int phase) {
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(-1, TEXT_NEXT, false);
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         // Time bonus: 10000 under 2.5 minutes, 5000 at 5 minutes or more. In between it is 5000 plus
         // 500 per full 15 s over 2.5 minutes, so a slower run scores more there (probably a bug in
         // the original; 10000 minus that was likely meant).
         if (levelElapsedMs >= slowerTimeScoreThresholdMs) {
            elapsedTimeScore = 5000;
         } else if (levelElapsedMs < fasterTimeScoreThresholdMs) {
            elapsedTimeScore = 10000;
         } else {
            elapsedTimeScore = (int)(
               5000L + (levelElapsedMs - fasterTimeScoreThresholdMs) / ((slowerTimeScoreThresholdMs - fasterTimeScoreThresholdMs) / 10L) * 500L
            );
         }

         // Ring bonus from the ring count (Player.P_RINGS).
         if (Actor.player.params[Player.P_RINGS] > 120) {
            collectedItemScore = 5000;
         } else if (Actor.player.params[Player.P_RINGS] > 100 && Actor.player.params[Player.P_RINGS] <= 120) {
            collectedItemScore = 4500;
         } else if (Actor.player.params[Player.P_RINGS] > 90 && Actor.player.params[Player.P_RINGS] <= 100) {
            collectedItemScore = 4000;
         } else {
            collectedItemScore = 4000 - ((90 - Actor.player.params[Player.P_RINGS]) / 10 + 1) * 500;
         }

         if (collectedItemScore < 0) {
            collectedItemScore = 0;
         }

         // Trick bonus (capped at 10000), total and rank: 4 = S, 3 = A, 2 = B, 1 = C.
         if ((actorInteractionScore = scoredRewardPickupCount * 300 + scoredEnemyDefeatCount * 200) > 10000) {
            actorInteractionScore = 10000;
         }

         if ((totalStageScore = elapsedTimeScore + actorInteractionScore + collectedItemScore) >= 17000) {
            stageRankIndex = 4;
         } else if (totalStageScore >= 10000 && totalStageScore < 17000) {
            stageRankIndex = 3;
         } else if (totalStageScore >= 5000 && totalStageScore < 10000) {
            stageRankIndex = 2;
         } else {
            stageRankIndex = 1;
         }

         boolean newBestRank = false;
         if (stageRankIndex > bestLevelRanks[levelIndex]) {
            bestLevelRanks[levelIndex] = stageRankIndex;
            newBestRank = true;
         }

         if (newBestRank) {
            saveProgressRecord();
         }

         screenDirty = true;
         playGameSound(CHANNEL_MUSIC, SOUND_LEVEL_CLEAR, false);
      }

      if (phase == PHASE_UPDATE) {
         if (isKeyMaskActive(KEYMASK_SOFT_LEFT, false)) {
            this.advanceStageRoute();
            releaseLevelResources();
            resultsDismissedState = 1;
         } else if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false) && rightSoftKeyTextId != -1) {
            requestedLoadKind = LOAD_UNLOAD_LEVEL;
            deferredGameState = STATE_MAIN_MENU;
            requestGameState(STATE_LOADING);
            restartMenuMusic = 1;
            if (!timeTrialMode && levelIndex == highestUnlockedLevel && highestUnlockedLevel < LAST_LEVEL_INDEX) {
               highestUnlockedLevel++;
               saveProgressRecord();
            }
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawLevelAndHud();
         int revealWidth = (int)(GameLib.getScreenWidth() * menuTransitionElapsedMs / MENU_TRANSITION_MS);
         GameLib.setClip(GameLib.getScreenWidth() - revealWidth >> 1, 0, revealWidth, GameLib.getScreenHeight());
         if (resultsDismissedState != 1) {
            GameLib.graphics.setColor(0);
            GameLib.fillRect(0, 0, GameLib.getScreenWidth(), 16);
            GameLib.fillRect(0, GameLib.getScreenHeight() - 16, GameLib.getScreenWidth(), 16);
            setRgbColor(COLOR_PANEL);
            fillClippedRect(0, 62, GameLib.getScreenWidth(), 96);
            paintMenuBar(GameLib.graphics, 2, GameLib.getScreenHeight() >> 1);
            paintMenuBar(GameLib.graphics, 3, (GameLib.getScreenHeight() >> 1) - 20);
            Sprite font = fontSprites[0];
            font.drawMultilineString(GameLib.graphics, GameLib.getText(TEXT_DEBRIEFING).toUpperCase(), GameLib.getScreenWidth() >> 1, 64, 3);
            font = fontSprites[0];
            font.drawString(GameLib.graphics, GameLib.getText(TEXT_TIME_BONUS).toUpperCase(), wideCenter() + 10, 90, 4);
            font = fontSprites[0];
            font.drawString(GameLib.graphics, GameLib.getText(TEXT_TRICK_BONUS).toUpperCase(), wideCenter() + 10, 106, 4);
            font = fontSprites[0];
            font.drawString(GameLib.graphics, GameLib.getText(TEXT_RING_BONUS).toUpperCase(), wideCenter() + 10, 122, 4);
            font = fontSprites[0];
            font.drawString(GameLib.graphics, GameLib.getText(TEXT_RANK).toUpperCase(), wideCenter() + 10, 138, 4);
            fontSprites[0].drawString(GameLib.graphics, "" + elapsedTimeScore, (GameLib.getScreenWidth() >> 1) + 20, 90, 4);
            fontSprites[0].drawString(GameLib.graphics, "" + actorInteractionScore, (GameLib.getScreenWidth() >> 1) + 20, 106, 4);
            fontSprites[0].drawString(GameLib.graphics, "" + collectedItemScore, (GameLib.getScreenWidth() >> 1) + 20, 122, 4);
            fontSprites[0].drawString(GameLib.graphics, "" + totalStageScore, (GameLib.getScreenWidth() >> 1) + 20, 138, 4);
            fontSprites[0].setPalette(4);
            fontSprites[0].drawString(GameLib.graphics, "" + rankLabels[4 - stageRankIndex], (GameLib.getScreenWidth() >> 1) + 20 + 50, 138, 4);
         }

         GameLib.setColor(0);
         GameLib.fillRect(0, GameLib.getScreenHeight() - 20, GameLib.getScreenWidth(), 20);
         screenDirty = false;
      }
   }

   /**
    * Runs one phase of the level failed screen (STATE_LEVEL_FAILED): "Sonic lost! Restart?";
    * yes restarts the level, no unloads it and returns to the main menu. Inlined by the
    * original's optimizer.
    */
   private void runLevelFailedPhase(int phase) {
      this.keepReceiver();
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(-1, TEXT_SELECT, false);
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         screenDirty = true;
         pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
         StringBuffer buffer = new StringBuffer();
         buffer = buffer.append(GameLib.getText(TEXT_SONIC_LOST).toUpperCase()).append("       ");
         String question = buffer.append(GameLib.getText(TEXT_RESTART).toUpperCase()).append("? ").toString();
         prepareTextDialog(question, 0, false);
      }

      if (phase == PHASE_UPDATE) {
         if (dialogResultPending) {
            dialogResultPending = false;
            menuTransitionElapsedMs = 0L;
            menuTransitionDirection = 1;
            if (dialogSelection == 1) {
               savedPlayerState = null;
               levelElapsedMs = 0L;
               restartLevelState(RESTART_FULL);
               requestGameState(STATE_LEVEL);
               return;
            }

            if (dialogSelection == 0) {
               requestedLoadKind = LOAD_UNLOAD_LEVEL;
               deferredGameState = STATE_MAIN_MENU;
               requestGameState(STATE_LOADING);
               restartMenuMusic = 1;
            }
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawLevelAndHud();
         screenDirty = false;
      }
   }

   /**
    * Runs one phase of the time trial results (STATE_TIME_ATTACK_RESULT). Inlined by the
    * original's optimizer.
    */
   private void runTimeTrialResultPhase(int phase) {
      if (phase == PHASE_ENTER) {
         initializeMenuItems(MENU_SLOT_MAIN, timeTrialResultMenuTextIds, MENU_VISIBLE_ROWS);
         setSoftKeyLabels(-1, TEXT_SELECT, false);
         ensureTitleBackgroundLoaded();
         this.newTimeRankIndex = insertBestLevelTime(resultTimeMs);
         if (this.newTimeRankIndex >= 0) {
            saveProgressRecord();
         }

         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         screenDirty = true;
      }

      if (phase == PHASE_UPDATE) {
         if (dialogResultPending) {
            dialogResultPending = false;
            menuTransitionElapsedMs = 0L;
            menuTransitionDirection = 1;
            if (dialogTextId == TEXT_ASK_TRY_AGAIN && dialogSelection == 1) {
               deferredGameState = STATE_LEVEL;
               requestedLoadKind = LOAD_LEVEL;
               requestGameState(STATE_LOADING);
               requestGameState(STATE_LOADING);
               return;
            }

            if (dialogTextId == TEXT_ASK_MAIN_MENU && dialogSelection == 1) {
               requestGameState(STATE_MAIN_MENU);
               timeTrialMode = false;
               return;
            }
         } else {
            updateMenuSelection();
            if (isKeyMaskActive(KEYS_SELECT, false)) {
               if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_SELECT_STAGE) {
                  pendingMenuAction = MENU_ACTION_CHANGE_STATE;
                  deferredGameState = STATE_TIME_ATTACK_SELECT;
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_TRY_AGAIN) {
                  pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                  prepareConfirmationDialog(TEXT_ASK_TRY_AGAIN, 0, true);
               } else if ((menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_QUIT) {
                  pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
                  prepareConfirmationDialog(TEXT_ASK_MAIN_MENU, 0, true);
               }
            }
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed) && (!dialogResultPending || dialogTextId != TEXT_ASK_TRY_AGAIN || dialogSelection != 1)) {
         drawMenuBackground();
         if (!dialogVisible) {
            drawMenuBackground();
            paintMenuBar(GameLib.graphics, 0, 0);
            short titleTextId = TEXT_TIME_ATTACK_SUCCESS;
            if (timeTrialFailed) {
               titleTextId = TEXT_TIME_ATTACK_FAILED;
            }

            fontSprites[0].drawString(GameLib.graphics, GameLib.getText(titleTextId).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3);
            fontSprites[0].setPalette(1);
            StringBuffer buffer = new StringBuffer();
            String timeLine = buffer.append(GameLib.getText(TEXT_YOUR_TIME).toUpperCase()).append("    ").append(formatRecordTime(resultTimeMs)).toString();
            fontSprites[0].drawString(GameLib.graphics, timeLine, GameLib.getScreenWidth() >> 1, 48, 3);
            String rankLine;
            if (!timeTrialFailed && this.newTimeRankIndex >= 0) {
               buffer = new StringBuffer();
               int placeTextId;
               rankLine = buffer.append(GameLib.getText(TEXT_YOUR_RANK).toUpperCase())
                  .append("    ")
                  .append(GameLib.getText(placeTextId = TEXT_FIRST_PLACE + this.newTimeRankIndex).toUpperCase())
                  .toString();
            } else {
               rankLine = GameLib.getText(TEXT_RANK_NOT_REACHED).toUpperCase();
            }

            fontSprites[0].drawString(GameLib.graphics, rankLine, GameLib.getScreenWidth() >> 1, 78, 3);
            drawMenuItems(GameLib.graphics, 152);
            GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         }

         screenDirty = false;
      }
   }

   /**
    * Runs one phase of the stage intro text (STATE_STAGE_INTRO). Inlined by the original's
    * optimizer.
    */
   private void runStageIntroPhase(int phase) {
      if (phase == PHASE_ENTER) {
         int introLevel = levelIndex; // PORT (stages125)
         extrasSkipNightStages(); // PORT (extras): does nothing unless the option is on
         stages125IntroEnter(introLevel); // PORT (stages125): Mazuri's turn in the story; does nothing otherwise
         currentWrappedText = getUpperCaseText(TEXT_FIRST_STAGE_STORY + levelIndex);
         if (unleashed.stages125.Stages125.playing(levelIndex)) { // PORT (stages125): its story, from the 240x320 jar
            currentWrappedText = unleashed.stages125.Stages125.storyText(levelIndex, currentWrappedText).toUpperCase();
         }
         currentWrappedText = fontSprites[0].wrapText(currentWrappedText, GameLib.getScreenWidth() - 10);
         fontSprites[0].measureText(currentWrappedText);
         currentTextHeight = Sprite.getTextHeight();
         fontSprites[0].setLineSpacing(5);
         setSoftKeyLabels(-1, -1, false);
         screenStepOrScrollY = GameLib.getScreenHeight() - 28;
         ensureTitleBackgroundLoaded();
         screenDirty = true;
         saveProgressRecord();
      }

      if (phase == PHASE_UPDATE) {
         byte scrollStep = 1;
         if (isKeyMaskActive(KEYS_ACTION, false)) {
            pendingMenuAction = MENU_ACTION_LOAD;
            deferredGameState = STATE_LEVEL;
            requestedLoadKind = LOAD_LEVEL;
         } else if (isKeyMaskActive(KEYS_DOWN, true)) {
            scrollStep = 2;
         } else if (isKeyMaskActive(KEYS_UP, true)) {
            scrollStep = -1;
         }

         if (screenStepOrScrollY + currentTextHeight > 28) {
            screenStepOrScrollY -= scrollStep;
         } else {
            screenStepOrScrollY = GameLib.getScreenHeight() - 28;
         }

         if (currentTextHeight <= GameLib.getScreenHeight() - 56) {
            screenStepOrScrollY = GameLib.getScreenHeight() >> 1;
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW) {
         drawMenuBackground();
         if ((unleashed.port.Clock.millis() & 512L) != 0L) { // PORT (clock)
            this.drawCenteredText(0, 0, GameLib.getText(TEXT_PRESS_5).toUpperCase(), GameLib.getScreenWidth() >> 1, GameLib.getScreenHeight() - 18, 3);
         }

         paintMenuBar(GameLib.graphics, 0, 0);
         int titleTextId;
         fontSprites[0]
            .drawString(GameLib.graphics, GameLib.getText(titleTextId = stages125TitleTextId(levelIndex)).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3); // PORT (stages125)
         GameLib.setClip(0, 28, GameLib.getScreenWidth(), GameLib.getScreenHeight() - 56);
         fontSprites[0].setPalette(4);
         // The original computes currentTextHeight and this value and pops both with one pop2
         // (probably unused arguments of an inlined helper); our ProGuard replay cannot produce that.
         int unusedTextAreaHeight = GameLib.getScreenHeight() - 56;
         fontSprites[0].drawString(GameLib.graphics, currentWrappedText, GameLib.getScreenWidth() >> 1, screenStepOrScrollY, 3);
         GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
      }
   }

   /** Runs one phase of the ending text (STATE_ENDING). Inlined by the original's optimizer. */
   private static void runEndingPhase(int phase) {
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(-1, TEXT_SKIP, true);
         creditsAdvanceRequested = false;
         ensureTitleBackgroundLoaded();
      }

      if (phase == PHASE_UPDATE && creditsAdvanceRequested) {
         requestGameState(STATE_CREDITS);
      }

      if (phase == PHASE_DRAW) {
         GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         if (titleBackgroundSprite != null) {
            drawTitleArt(1);
         }

         Sprite font = fontSprites[0];
         String wrappedText = font.wrapText(GameLib.getText(TEXT_ENDING_STORY).toUpperCase(), GameLib.getScreenWidth() - 40);
         fontSprites[0].drawMultilineString(GameLib.graphics, wrappedText, GameLib.getScreenWidth() >> 1, GameLib.getScreenHeight() >> 1, 3);
         if (isKeyMaskActive(KEYMASK_SOFT_LEFT, false)) {
            creditsAdvanceRequested = true;
         }
      }
   }

   /**
    * When a load has finished, requests deferredGameState and returns true; otherwise returns
    * false.
    */
   private static boolean tryFinishLoadTransition() {
      if (loadTransitionPending && loadComplete) {
         requestGameState(deferredGameState);
         loadTransitionPending = false;
         deferredGameState = -1;
         return true;
      } else {
         return false;
      }
   }

   /** Loads a new sprite from an entry of the open pack. See the five-argument form. */
   private static Sprite loadSpriteFromPack(int entry, int paletteMask, boolean buildCache, boolean freeModules) {
      return loadSpriteFromPack(null, entry, paletteMask, buildCache, freeModules);
   }

   /**
    * Loads a sprite from an entry of the open pack into the given sprite object. See
    * loadSpriteFromPack.
    */
   private static Sprite loadSpriteFromPackInto(Sprite sprite, int entry, int paletteMask, boolean buildCache, boolean freeModules) {
      return loadSpriteFromPack(sprite, entry, paletteMask, buildCache, freeModules);
   }

   /**
    * Loads a sprite from an entry of the open pack (into a new Sprite when {@code sprite} is null).
    * For each palette whose bit is set in {@code paletteMask}, either builds the image cache now
    * ({@code buildCache}) or attaches the sprite to image cache pool 1 to build images on demand.
    * With both {@code buildCache} and {@code freeModules}, the raw module data is freed afterwards.
    */
   private static Sprite loadSpriteFromPack(Sprite sprite, int entry, int paletteMask, boolean buildCache, boolean freeModules) {
      if (sprite == null) {
         sprite = new Sprite();
      }

      byte[] data = GameLib.readPackEntry(entry);
      sprite.load(data, 0);

      for (int palette = 0; paletteMask >> palette != 0; palette++) {
         if ((paletteMask >> palette & 1) != 0) {
            if (buildCache) {
               sprite.buildImageCache(palette, 0, -1, -1);
            } else {
               sprite.useImageCachePool(Sprite.CACHE_POOL_SPRITES);
            }
         }
      }

      if (buildCache && freeModules) {
         sprite.freeModuleData();
      }

      return sprite;
   }

   /**
    * Sets the soft key labels drawn by drawSoftKeyLabels. Note the order: the right key's text
    * id comes first. -1 means no label; -2 on the left key draws a small triangle instead of a
    * text. The flag is stored in preservedSoftKeyLabelFlag, which runFrame saves and restores
    * with the labels around a dialog's soft keys; nothing else reads it, and no effect on drawing
    * has been found.
    */
   private static void setSoftKeyLabels(int rightTextId, int leftTextId, boolean softKeyFlag) {
      leftSoftKeyTextId = leftTextId;
      rightSoftKeyTextId = rightTextId;
      preservedSoftKeyLabelFlag = softKeyFlag;
   }

   /** Draws the soft key labels at the bottom corners (not during the first frames of a level). */
   private static void drawSoftKeyLabels(Graphics g) {
      if (levelDrawWarmupCounter > 0) {
         return;
      }
      if (fontSprites[0] != null) {
         fontSprites[0].setPalette(0);
         if (leftSoftKeyTextId != -1) {
            if (leftSoftKeyTextId == -2) {
               GameLib.setColor(16777215);
               GameLib.fillTriangle(0, GameLib.getScreenHeight() - 10 + 1, 10, GameLib.getScreenHeight() - 10 + 1, 5, GameLib.getScreenHeight() - 1);
            } else {
               if (menuSprites != null && (gameState != STATE_MAIN_MENU || dialogVisible)) {
                  menuSprites.paintAFrame(g, 4, 0, 0, GameLib.getScreenHeight(), 0, 0, 0);
               }

               fontSprites[0].drawString(g, unleashed.port.KeyPrompts.softKey(GameLib.getText(leftSoftKeyTextId).toUpperCase(), true), 4, GameLib.getScreenHeight() - 5, 36); // PORT (BUTTON PROMPTS)
            }
         }

         if (rightSoftKeyTextId != -1 && rightSoftKeyTextId != -2) {
            if (menuSprites != null && (gameState != STATE_MAIN_MENU || dialogVisible)) {
               menuSprites.paintAFrame(g, 5, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight(), 0, 0, 0);
            }

            fontSprites[0].drawString(g, unleashed.port.KeyPrompts.softKey(GameLib.getText(rightSoftKeyTextId).toUpperCase(), false), GameLib.getScreenWidth() - 4, GameLib.getScreenHeight() - 5, 40); // PORT (BUTTON PROMPTS)
         }
      }
   }

   /**
    * Fills the current menu with the given text ids and restores the selection saved in a menu slot
    * (a MENU_SLOT_ value).
    */
   private static void initializeMenuItems(int menuSlot, int[] textIds, int unusedVisibleRows) {
      menuSourceTextIds = textIds;
      menuItemCount = textIds.length;

      for (int i = 0; i < menuItemCount; i++) {
         menuTextIds[i] = textIds[i];
      }

      restoreMenuSelection(menuSlot, getMenuVisibleItemLimit());
   }

   /**
    * MATCHING AID (not original code): returns the constant 5. Gameloft's optimizer kept the
    * constant visible-item-limit parameter of restoreMenuSelection, but our ProGuard replay would
    * propagate and delete it; passing it through this getter keeps it, so the bytecode matches.
    * Behavior is unaffected and the optimizer removes the call.
    */
   private static int getMenuVisibleItemLimit() {
      return 5;
   }

   /**
    * Restores a menu's saved selection and scrolls it into view. Inlined by the original's
    * optimizer.
    */
   private static void restoreMenuSelection(int menuId, int visibleLimit) {
      menuFirstVisibleIndex = 0;
      menuVisibleItemLimit = visibleLimit;
      if ((menuSelectionIndex = menuId < 0 ? 0 : savedMenuSelectionIndices[menuId]) > menuItemCount) {
         menuSelectionIndex = 0;
      }

      if (menuSelectionIndex > menuVisibleItemLimit - 1) {
         menuFirstVisibleIndex = menuSelectionIndex - (menuVisibleItemLimit - 1);
      }
   }

   /**
    * Removes the entry with the given text id from the current menu, shifting the later entries up.
    */
   private static void removeMenuItem(int textId, boolean unusedFlag) {
       boolean found = false;
       for (int i = 0; i < menuItemCount; i++) {
           if (menuTextIds[i] == textId) {
               menuTextIds[i] |= MENU_ITEM_DISABLED;
               found = true;
           }
           if (found) {
               menuTextIds[i] = menuTextIds[i + 1];
           }
       }
       if (found) {
           menuItemCount--;
           if (menuSelectionIndex > menuItemCount) {
               menuSelectionIndex = 0;
           }
           if (menuSelectionIndex > menuVisibleItemLimit - 1) {
               menuFirstVisibleIndex = menuSelectionIndex - (menuVisibleItemLimit - 1);
           }
       }
   }

   /**
    * Moves the menu cursor up or down on key presses, skipping disabled entries and scrolling the
    * visible rows. Does nothing when every entry is disabled.
    */
   private static void updateMenuSelection() {
      hasEnabledMenuItems = false;

      for (int i = 0; i < menuItemCount; i++) {
         if ((menuTextIds[i] & MENU_ITEM_DISABLED) != MENU_ITEM_DISABLED) {
            hasEnabledMenuItems = true;
            break;
         }
      }

      if (!hasEnabledMenuItems) {
          return;
      }
      if (isKeyMaskActive(KEYS_UP, false)) {
            do {
               if (--menuSelectionIndex < menuFirstVisibleIndex) {
                  menuFirstVisibleIndex--;
               }

               if (menuSelectionIndex < 0) {
                  menuSelectionIndex = menuItemCount - 1;
                  menuFirstVisibleIndex = 0 > menuItemCount - menuVisibleItemLimit ? 0 : menuItemCount - menuVisibleItemLimit;
               }
            } while ((menuTextIds[menuSelectionIndex] & MENU_ITEM_DISABLED) == MENU_ITEM_DISABLED);

            screenDirty = true;
            if (gameState == STATE_PAUSE_MENU) {
               screenDirty = false;
               pauseMenuDirty = true;
            }
         }
      if (isKeyMaskActive(KEYS_DOWN, false)) {
            do {
               if (++menuSelectionIndex > menuFirstVisibleIndex + menuVisibleItemLimit - 1) {
                  menuFirstVisibleIndex++;
               }

               if (menuSelectionIndex == menuItemCount) {
                  menuSelectionIndex = 0;
                  menuFirstVisibleIndex = 0;
               }
            } while ((menuTextIds[menuSelectionIndex] & MENU_ITEM_DISABLED) == MENU_ITEM_DISABLED);

            screenDirty = true;
            if (gameState == STATE_PAUSE_MENU) {
               screenDirty = false;
               pauseMenuDirty = true;
            }
         }
   }

   /**
    * Advances the menu's open or close transition (MENU_TRANSITION_MS long). When a menu action is
    * pending, the menu closes first; when it has closed, the action (a MENU_ACTION_ value) runs.
    * Returns true on the frame a transition ends.
    */
   private static boolean updateMenuTransition(boolean unusedFlag) {
      if (pendingMenuAction != MENU_ACTION_NONE && menuTransitionDirection == 0) {
         menuTransitionDirection = -1;
      }

      if (menuTransitionDirection > 0) {
         menuTransitionElapsedMs = menuTransitionElapsedMs + GameLib.frameDeltaMs;
         screenDirty = true;
         if (menuTransitionElapsedMs > MENU_TRANSITION_MS) {
            menuTransitionElapsedMs = MENU_TRANSITION_MS;
            menuTransitionDirection = 0;
            return true;
         }
      } else if (menuTransitionDirection < 0) {
         menuTransitionElapsedMs = menuTransitionElapsedMs - GameLib.frameDeltaMs;
         screenDirty = true;
         if (menuTransitionElapsedMs <= 0L) {
            menuTransitionElapsedMs = 0L;
            menuTransitionDirection = 0;
            if (pendingMenuAction == MENU_ACTION_CHANGE_STATE) {
               requestGameState(deferredGameState);
            } else if (pendingMenuAction == MENU_ACTION_LOAD) {
               requestGameState(STATE_LOADING);
            } else if (pendingMenuAction == MENU_ACTION_OPEN_DIALOG) {
               dialogVisible = true;
               menuTransitionDirection = 1;
            } else if (pendingMenuAction == MENU_ACTION_CLOSE_DIALOG) {
               dialogVisible = false;
               menuTransitionDirection = 1;
            }

            pendingMenuAction = MENU_ACTION_NONE;
            return true;
         }
      }

      return false;
   }

   /**
    * Draws the visible rows of the current menu, ending at {@code bottomY}, with scroll arrows when
    * enabled. The stage selection adds each stage's best rank and the time attack selection its
    * best time.
    */
   private static void drawMenuItems(Graphics g, int bottomY) {
      if (showMenuScrollArrows) {
         hudSprites.paintAFrame(g, 17, 0, GameLib.getScreenWidth() >> 1, 30, 0, 0, 0);
         hudSprites.paintAFrame(g, 15, 0, GameLib.getScreenWidth() >> 1, 188, 0, 0, 0);
         if (isKeyMaskActive(KEYS_DOWN, false)) {
            hudSprites.paintAFrame(g, 16, 0, GameLib.getScreenWidth() >> 1, 188, 0, 0, 0);
         }

         if (isKeyMaskActive(KEYS_UP, false)) {
            hudSprites.paintAFrame(g, 18, 0, GameLib.getScreenWidth() >> 1, 30, 0, 0, 0);
         }
      }

      int rowY = bottomY - ((menuItemCount < menuVisibleItemLimit ? menuItemCount : menuVisibleItemLimit) - 1) * 15;
      byte textOffsetX = 0;

      for (int row = 0; row < (menuItemCount < menuVisibleItemLimit ? menuItemCount : menuVisibleItemLimit); row++) {
         int item;
         if ((item = (menuFirstVisibleIndex + row) % menuItemCount) >= 0) {
            String label = menuSourceTextIds != null
               ? menuItemText(menuTextIds[item] & MENU_TEXT_ID_MASK).toUpperCase() // PORT (stage editor): RETURN TO EDITOR too
               : GameLib.getText(0).toUpperCase() + " " + (item + 1);
            fontSprites[0].measureText(label.toUpperCase());
            byte frameBase = 6;
            if (gameState == STATE_STAGE_SELECT) {
               frameBase = 9;
               textOffsetX = 25;
            } else if (gameState == STATE_TIME_ATTACK_SELECT) {
               frameBase = 19;
               textOffsetX = 38;
            }

            byte pressedFrame = 0;
            int frame;
            if ((menuTextIds[item] & MENU_ITEM_DISABLED) == MENU_ITEM_DISABLED) {
               frame = frameBase + 2;
               fontSprites[0].setPalette(2);
            } else if (row + menuFirstVisibleIndex == menuSelectionIndex) {
               if ((menuTextIds[item] & MENU_TEXT_ID_MASK) == TEXT_MORE_GAMES) {
                  fontSprites[0].setPalette(6);
               } else {
                  fontSprites[0].setPalette(1);
               }

               frame = frameBase;
               if (frameCounter % 2 == 1 && pendingMenuAction != MENU_ACTION_NONE) {
                  pressedFrame = 1;
               }
            } else {
               if ((menuTextIds[item] & MENU_TEXT_ID_MASK) == TEXT_MORE_GAMES) {
                  fontSprites[0].setPalette(6);
               } else {
                  fontSprites[0].setPalette(0);
               }

               frame = frameBase + 1;
            }

            menuSprites.paintAFrame(g, frame, pressedFrame, GameLib.getScreenWidth() >> 1, rowY - 15, 0, 0, 0);
            fontSprites[0].drawString(g, label.toUpperCase(), (GameLib.getScreenWidth() >> 1) - textOffsetX, rowY - 5, 3);
            if (gameState == STATE_STAGE_SELECT) {
               fontSprites[0].drawString(g, GameLib.getText(TEXT_RANK).toUpperCase(), (GameLib.getScreenWidth() >> 1) + 15, rowY - 5, 3);
               if (bestLevelRanks[getLevelIndexForGroupRow(row)] != 0) {
                  if (row + menuFirstVisibleIndex != menuSelectionIndex) {
                     fontSprites[0].setPalette(4);
                  } else {
                     fontSprites[0].setPalette(0);
                  }

                  fontSprites[0]
                     .drawString(g, rankLabels[4 - bestLevelRanks[getLevelIndexForGroupRow(row)]], (GameLib.getScreenWidth() >> 1) + 40, rowY - 5, 3);
               }
            } else if (gameState == STATE_TIME_ATTACK_SELECT) {
               fontSprites[0]
                  .drawString(
                     g,
                     formatRecordTime(bestLevelTimesMs[getLevelIndexForGroupRow(row + menuFirstVisibleIndex) * BEST_TIMES_PER_STAGE]),
                     (GameLib.getScreenWidth() >> 1) + 15,
                     rowY - 5,
                     3
                  );
            }
         }

         rowY += 30;
      }
   }

   /**
    * Fills the menu with the acts of the selected zone, removing the acts not yet unlocked (by
    * normal
    * play, or by emeralds in time attack).
    */
   private static void initializeStageSelectionMenu() {
      int highestLevel = extrasHighestUnlockedLevel(); // PORT (extras): highestUnlockedLevel unless unlock-all
      if (gameState == STATE_TIME_ATTACK_SELECT) {
         initializeMenuItems(MENU_SLOT_TIME_ATTACK_SELECT, stageGroupTextIds[selectedStageGroup], MENU_VISIBLE_ROWS);
         highestLevel = highestTimeTrialLevel;
      } else {
         initializeMenuItems(MENU_SLOT_STAGE_SELECT, stages125GroupRows(stageGroupTextIds[selectedStageGroup]), MENU_VISIBLE_ROWS); // PORT (stages125): ZONE1's ACT 3
      }

      for (int row = 0; row < stageGroupTextIds[selectedStageGroup].length; row++) {
         if (getLevelIndexForGroupRow(row) > stages125HighestLevel(highestLevel, getLevelIndexForGroupRow(row))) { // PORT (stages125)
            removeMenuItem(stageGroupTextIds[selectedStageGroup][row], true);
         }
      }
      stages125RemoveLockedRow(highestLevel); // PORT (stages125): ZONE1's ACT 3 opens with Apotos act 1; does nothing otherwise

      extrasGreyNightStageRows(); // PORT (extras): does nothing unless the option is on
   }

   /** Switches between the zone tabs with left and right, then moves the cursor within the zone. */
   private void updateStageSelectionMenu() {
      // PORT (stages125): the last zone tab is the table's (2 as the original's literal, 3 with MAZURI)
      int lastGroup = maxSelectableStageGroup > stageGroupTextIds.length - 1 || maxSelectableStageGroup < 0 ? stageGroupTextIds.length - 1 : maxSelectableStageGroup;
      if (isKeyMaskActive(KEYS_LEFT, false)) {
         if (--selectedStageGroup < 0) {
            selectedStageGroup = lastGroup;
         }

         if (gameState == STATE_TIME_ATTACK_SELECT) {
            savedMenuSelectionIndices[MENU_SLOT_TIME_ATTACK_SELECT] = 0;
         } else {
            savedMenuSelectionIndices[MENU_SLOT_STAGE_SELECT] = 0;
         }

         initializeStageSelectionMenu();
         screenDirty = true;
      }

      if (isKeyMaskActive(KEYS_RIGHT, false)) {
         if (++selectedStageGroup > lastGroup) {
            selectedStageGroup = 0;
         }

         if (gameState == STATE_TIME_ATTACK_SELECT) {
            savedMenuSelectionIndices[MENU_SLOT_TIME_ATTACK_SELECT] = 0;
         } else {
            savedMenuSelectionIndices[MENU_SLOT_STAGE_SELECT] = 0;
         }

         initializeStageSelectionMenu();
         screenDirty = true;
      }

      updateMenuSelection();
   }

   /** Returns the level index of a row of the selected zone. */
   private static int getLevelIndexForGroupRow(int row) {
      if (stages125IsChunNan3Row(row)) { // PORT (stages125): ZONE1's ACT 3 row is Chun-Nan act 3 (level 9)
         return unleashed.stages125.Stages125.CHUNNAN_3;
      }
      int firstLevel = 0;

      for (int group = 0; group < selectedStageGroup; group++) {
         firstLevel += stageGroupTextIds[group].length;
      }

      int level;
      return level = firstLevel + row;
   }

   /** Draws the stage selection: the zone tabs, the panel, the zone name and the act rows. */
   private static void drawStageSelectionMenu() {
      // PORT (stages125): the last zone tab is the table's (2 as the original's literal, 3 with MAZURI)
      int lastGroup = maxSelectableStageGroup > stageGroupTextIds.length - 1 || maxSelectableStageGroup < 0 ? stageGroupTextIds.length - 1 : maxSelectableStageGroup;
      setRgbColor(COLOR_PANEL);
      fillClippedRect(0, 58, GameLib.getScreenWidth(), 125);

      for (int group = 0; group <= lastGroup; group++) {
         if (group != selectedStageGroup) {
            drawStageGroupTab(wideCenter() + group * 40, 38, group);
         }
      }

      drawStageGroupTab(wideCenter() + selectedStageGroup * 40, 36, selectedStageGroup);
      paintMenuBar(GameLib.graphics, 2, GameLib.getScreenHeight() >> 1);
      paintMenuBar(GameLib.graphics, 3, GameLib.getScreenHeight() >> 1);
      fontSprites[0].setPalette(0);
      int zoneTextId;
      fontSprites[0]
         .drawString(
            GameLib.graphics,
            GameLib.getText(zoneTextId = TEXT_FIRST_ZONE_NAME + selectedStageGroup).toUpperCase(),
            GameLib.getScreenWidth() >> 1,
            (GameLib.getScreenHeight() >> 1) - 46,
            3
         );
      drawMenuItems(GameLib.graphics, (GameLib.getScreenHeight() >> 1) - -20);
   }

   /** Draws one zone tab ("zone N") in its color. */
   private static void drawStageGroupTab(int x, int y, int group) {
      GameLib.graphics.setColor(stageTabColors[group]);
      GameLib.graphics.fillRect(x + 1, y + 3, 43, 17);
      menuSprites.paintAFrame(GameLib.graphics, 12, 0, x, y, 0, 0, 0);
      StringBuffer buffer = new StringBuffer();
      String label = buffer.append(GameLib.getText(TEXT_ZONE).toUpperCase()).append(group + 1).toString();
      fontSprites[0].setPalette(0);
      fontSprites[0].drawString(GameLib.graphics, label, x + 7, y + 8, 0);
   }

   /**
    * Prepares a yes/no dialog with the given text id and initial selection (1 = yes). The
    * caller shows
    * it, usually through MENU_ACTION_OPEN_DIALOG.
    */
   private static void prepareConfirmationDialog(int textId, int selection, boolean allowsCancel) {
      dialogKind = 1;
      dialogAllowsCancel = allowsCancel;
      dialogTextId = textId;
      dialogRawText = GameLib.getText(textId).toUpperCase();
      dialogSelection = selection;
      currentWrappedText = fontSprites[0].wrapText(dialogRawText, 156);
      fontSprites[0].measureText(currentWrappedText);
      dialogTextHeight = Sprite.getTextHeight();
      screenDirty = true;
   }

   /** Opens a yes/no dialog showing a ready-made text. Inlined by the original's optimizer. */
   private static void prepareTextDialog(String text, int selection, boolean allowsCancel) {
      dialogKind = 1;
      dialogAllowsCancel = allowsCancel;
      dialogTextId = -1;
      dialogRawText = text;
      dialogSelection = selection;
      currentWrappedText = fontSprites[0].wrapText(dialogRawText, 156);
      fontSprites[0].measureText(currentWrappedText);
      dialogTextHeight = Sprite.getTextHeight();
      screenDirty = true;
   }

   /** Sets the drawing color, ignoring the alpha byte. */
   private static void setRgbColor(int argb) {
      GameLib.graphics.setColor(argb & 16777215);
   }

   /** Fills the part of a rectangle that lies inside the current clip, then restores the clip. */
   private static void fillClippedRect(int x, int y, int width, int height) {
      int clipX = GameLib.getClipX();
      int clipY = GameLib.getClipY();
      int clipWidth = GameLib.getClipWidth();
      int clipHeight = GameLib.getClipHeight();
      GameLib.fillRect(
         x > clipX ? x : clipX,
         y > clipY ? y : clipY,
         (x + width < clipX + clipWidth ? x + width : clipX + clipWidth) - (x > clipX ? x : clipX),
         (y + height < clipY + clipHeight ? y + height : clipY + clipHeight) - (y > clipY ? y : clipY)
      );
      GameLib.setClip(clipX, clipY, clipWidth, clipHeight);
   }

   // Note on one-line catch clauses (here, in playGameSound, drawLevelAndHud and
   // runRewardDisplayPhase): the instructions are the same either way, but with the handler body
   // on its own line javac puts a line-number entry inside the handler, and the verify tool counts
   // that entry as a jump target, so it can't tell that the handler's "dup; astore" store is never
   // read. On one line the handler compares like the original's.
   /**
    * Writes the progress record (record 1 of the "sn" record store, 203 bytes): settings, level
    * progress, emerald bits, best ranks and the time attack best times.
    */
   private static void saveProgressRecord() {
      try {
         byte[] record = new byte[203];
         RecordStore store = RecordStore.openRecordStore("sn", true);
         int pos = 0;
         record[pos++] = (byte)(progressRecordFlagByte0 ? 1 : 0);
         record[pos++] = (byte)(progressRecordFlagByte1 ? 1 : 0);
         record[pos++] = (byte)(soundEnabled ? 1 : 0);
         record[pos++] = (byte)progressRecordValueByte3;
         record[pos++] = (byte)progressRecordValueByte4;
         record[pos++] = 0;
         record[pos++] = (byte)(progressRecordFlagByte6 ? 1 : 0);
         record[pos++] = (byte)unleashed.stages125.Stages125.savedLevel(levelIndex); // PORT (stages125): the real level while a 240x320 stage is played
         record[pos++] = (byte)highestUnlockedLevel;
         record[pos++] = (byte)unlockedRewardBits;

         for (int level = 0; level < 8; level++) {
            record[pos++] = (byte)bestLevelRanks[level];
            record[pos++] = toByte(bestLevelRanks[level] >> 8 & 0xFF);
            record[pos++] = toByte(bestLevelRanks[level] >> 16 & 0xFF);
            record[pos++] = toByte(bestLevelRanks[level] >> 24);
         }

         for (int slot = 0; slot < 40; slot++) {
            record[pos++] = (byte)bestLevelTimesMs[slot];
            record[pos++] = toByte(bestLevelTimesMs[slot] >> 8 & 0xFF);
            record[pos++] = toByte(bestLevelTimesMs[slot] >> 16 & 0xFF);
            record[pos++] = toByte(bestLevelTimesMs[slot] >> 24);
         }

         record[pos] = (byte)timeTrialLevelIndex;
         store.setRecord(1, record, 0, 203);
         unleashed.stages125.Stages125.saveRank(8, bestLevelRanks[8]); // PORT (stages125): Mazuri's rank, own store
         unleashed.stages125.Stages125.saveRank(9, bestLevelRanks[9]); // PORT (stages125): Chun-Nan act 3's rank, own store
      } catch (Exception e) { e.printStackTrace(); } // one line: see the note above saveProgressRecord
   }

   /** Narrows a value to a byte. Inlined by the original's optimizer. */
   private static byte toByte(int value) {
      return (byte)value;
   }

   /** Reads the progress record written by saveProgressRecord, or creates an empty one. */
   private static void loadProgressRecord() {
      try {
         byte[] record = new byte[203];
         RecordStore store;
         if ((store = RecordStore.openRecordStore("sn", true)) != null && store.getNumRecords() > 0) {
            store.getRecord(1, record, 0);
            int pos = 0;
            progressRecordFlagByte0 = (record[pos++] & 255) == 0 ? false : true;
            progressRecordFlagByte1 = (record[pos++] & 255) == 0 ? false : true;
            soundEnabled = (record[pos++] & 255) == 0 ? false : true;
            progressRecordValueByte3 = record[pos++];
            progressRecordValueByte4 = record[pos++];
            pos++;
            progressRecordFlagByte6 = (record[pos++] & 255) == 0 ? false : true;
            levelIndex = record[pos++];
            highestUnlockedLevel = record[pos++] & 255;
            unlockedRewardBits = record[pos++] & 255;

            for (int level = 0; level < 8; level++) {
               bestLevelRanks[level] = (record[pos++] & 255) + ((record[pos++] & 255) << 8) + ((record[pos++] & 255) << 16) + ((record[pos++] & 255) << 24);
            }

            for (int slot = 0; slot < 40; slot++) {
               bestLevelTimesMs[slot] = (record[pos++] & 255) + ((record[pos++] & 255) << 8) + ((record[pos++] & 255) << 16) + ((record[pos++] & 255) << 24);
            }

            timeTrialLevelIndex = record[pos] & 255;
         } else {
            store.addRecord(record, 0, 203);
         }

         bestLevelRanks[8] = unleashed.stages125.Stages125.loadRank(8); // PORT (stages125): Mazuri's rank, own store
         bestLevelRanks[9] = unleashed.stages125.Stages125.loadRank(9); // PORT (stages125): Chun-Nan act 3's rank, own store

         store.closeRecordStore();
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /** Clears all progress: levels, ranks, best times and emeralds (settings are kept). */
   private static void resetProgress() {
      levelIndex = -1;
      highestUnlockedLevel = 0;
      timeTrialLevelIndex = -1;
      highestTimeTrialLevel = 0;
      selectedStageGroup = 0;
      progressRecordFlagByte6 = false;

      for (int level = 0; level < bestLevelRanks.length; level++) {
         bestLevelRanks[level] = 0;
      }

      for (int slot = 0; slot < bestLevelTimesMs.length; slot++) {
         bestLevelTimesMs[slot] = 0;
      }

      unlockedRewardBits = 0;
   }

   /** Tells whether a game was started (levelIndex is set), so the main menu shows "continue". */
   private static boolean hasSavedLevel() {
      if (levelIndex >= 0) {
          return true;
      } else {
          return false;
      }
   }

   /** Draws a text centered at (x, y) in the default palette. The other arguments are ignored. */
   private void drawCenteredText(int unusedX, int unusedY, String text, int x, int y, int unusedAnchor) {
      fontSprites[0].setPalette(0);
      fontSprites[0].drawString(GameLib.graphics, text, x, y, 3);
   }

   // "hudValuesDirty == true" below: the original compares the flag with 1 (iconst_1; if_icmpne).
   /**
    * Draws the level (tile layers and actors in draw order) and, during level play, the HUD: timer,
    * lives, speed meter, rings, boost (or boss and player health) meter and the air gauge.
    * Then the camera shake, screen overlay, cutscene letterbox bars and the task dialog. Skips the
    * first two frames after a level starts.
    */
   private static void drawLevelAndHud() {
      if (AdvanceHooks.drawLevel(GameLib.graphics)) { // PORT (advance): the Advance stage draws itself
         return;
      }

      if (levelDrawWarmupCounter == 0) {
         levelDrawWarmupCounter = 1;
      }

      if (levelDrawWarmupCounter++ < 3 && levelDrawWarmupCounter > 1) {
         return;
      }

      // Level: actors in draw order; tile layers 0 and 1 are both drawn just before the first actor
      // whose layer is above -10 (actors before it are drawn under both). If there is no such
      // actor, only layer 1 is drawn, after all actors, and layer 0 not at all.
      levelDrawWarmupCounter = -1;
      // PORT (HUD = MOBILE, docs/ART.md): the stage also fills the bands above and below the view,
      // under the 240x320 HUD (drawing only: the camera and the view stay the original's)
      boolean stageInBands = gameState == STATE_LEVEL && HdArtBridge.mobileHud();
      if (stageInBands) {
         Entity.bandTop = viewOffsetY;
         Entity.bandBottom = GameLib.getScreenHeight() - viewOffsetY - viewHeight;
         GameLib.setClip(0, 0, viewWidth, GameLib.getScreenHeight());
      } else {
         GameLib.setClip(0, viewOffsetY, viewWidth, viewHeight);
      }

      try {
         boolean layersDrawn = false;
         // PORT (stages125, docs/STAGES125.md): the 240x320 build draws layer 0 first, under every actor
         boolean s125Layers = unleashed.stages125.Stages125.playing(levelIndex);
         if (s125Layers) {
            Entity.drawLayer(GameLib.graphics, 0, 16, Entity.MAP_LAYER_BACKGROUND);
         }

         for (int i = 0; i < actorDrawCount; i++) {
            Actor actor = actorDrawList[i];
            if (!layersDrawn && actor.layer > -10) {
               if (!s125Layers) {
                  Entity.drawLayer(GameLib.graphics, 0, 16, Entity.MAP_LAYER_BACKGROUND);
               }
               Entity.drawLayer(GameLib.graphics, 0, 16, Entity.MAP_LAYER_MAIN);
               layersDrawn = true;
            }

            if (s125Layers) {
               stages125DrawExact(actor);
            } else {
               actor.drawActor();
            }
         }

         if (!layersDrawn) {
            Entity.drawLayer(GameLib.graphics, 0, 16, Entity.MAP_LAYER_MAIN);
         }

         if (wideExtra() > 0) {
            blankOutsideMap();
            drawArenaWalls(stageInBands); // PORT (widescreen): the walls of a camera region show
         }

         if (isDebugFlagSet(DEBUG_SHOW_COLLISION)) {
            drawCollisionOverlay(cameraX, cameraY);
         }
      } catch (Exception e) { e.printStackTrace(); } // one line: see the note above saveProgressRecord
      Entity.bandTop = 0; // PORT (HUD = MOBILE)
      Entity.bandBottom = 0;

      if (isDebugFlagSet(DEBUG_SHOW_COLLISION)) {
         Actor.drawPathSegments(GameLib.graphics);
      }

      GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
      boolean mobileHud = gameState == STATE_LEVEL && HdArtBridge.mobileHud(); // PORT (HUD = MOBILE)
      if (mobileHud) {
         paintMobileHud(!taskDialogVisible);
      }
      // HUD (only redrawn where a value changed, unless hudValuesDirty).
      if (!mobileHud && !taskDialogVisible && gameState == STATE_LEVEL) {
         paintHud(GameLib.graphics, 14);
         if (hudBackgroundDirty) {
            GameLib.setColor(0);
            GameLib.fillRect(0, 0, GameLib.getScreenWidth(), viewOffsetY);
            GameLib.fillRect(0, viewOffsetY + viewHeight, GameLib.getScreenWidth(), GameLib.getScreenHeight() - viewOffsetY - viewHeight);
            if (Actor.bossActor != null) {
               paintHud(GameLib.graphics, 5);
            } else {
               paintHud(GameLib.graphics, 0);
            }

            hudBackgroundDirty = false;
         }

         if (gameState == STATE_LEVEL && !(stages125ClockStopped && unleashed.stages125.Stages125.scalesPlayer())) {
            levelElapsedMs = levelElapsedMs + GameLib.frameDeltaMs;
         }

         if (levelElapsedMs > 599000L) {
            levelElapsedMs = 599000L;
         }

         // Timer (capped at 9:59) and lives.
         levelTimerText = formatElapsedTime(levelElapsedMs);
         GameLib.setColor(5524879);
         GameLib.fillRect((wideExtra() >> 1) + 70, 7, 45, 8);
         fontSprites[0].drawString(GameLib.graphics, levelTimerText, (wideExtra() >> 1) + 70, 7, 0);
         if (lastHudLives != Actor.player.params[Player.P_LIVES] || hudValuesDirty == true) {
            GameLib.setColor(5524879);
            GameLib.fillRect(30, 5, 5, 8);
            fontSprites[0].drawString(GameLib.graphics, "" + Actor.player.params[Player.P_LIVES], 30, 5, 0);
            lastHudLives = Actor.player.params[Player.P_LIVES];
         }

         // Speed meter.
         int speedX = Math.abs(Actor.player.velX >> 8);
         int speedY = Math.abs(Actor.player.velY >> 8);
         int speedSquared = speedX * speedX + speedY * speedY;
         int speedBarWidth;
         if (Actor.bossActor == null) {
            if ((speedBarWidth = speedSquared * (125 + wideExtra()) / 484) != lastSpeedMeterWidth || hudValuesDirty == true) {
               paintHud(GameLib.graphics, 10);
               GameLib.graphics.setClip(38, 213, speedBarWidth, 5);
               paintHud(GameLib.graphics, 1);
               lastSpeedMeterWidth = speedBarWidth;
            }
         } else if ((hudBarWidthScratch = speedSquared * (80 + wideExtra()) / 484) != lastSpeedMeterWidth || hudValuesDirty == true) {
            paintHud(GameLib.graphics, 13);
            GameLib.graphics.setClip(38, 213, hudBarWidthScratch, 5);
            paintHud(GameLib.graphics, 8);
            lastSpeedMeterWidth = hudBarWidthScratch;
         }

         // Ring counter (Player.P_RINGS), three digits.
         if (Actor.player.params[Player.P_RINGS] >= 999) {
            Actor.player.params[Player.P_RINGS] = 999;
         }

         int[] ringDigits;
         (ringDigits = new int[3])[0] = Actor.player.params[Player.P_RINGS] % 10;
         ringDigits[1] = Actor.player.params[Player.P_RINGS] / 10 % 10;
         ringDigits[2] = Actor.player.params[Player.P_RINGS] / 100;
         String ringText = "" + ringDigits[2] + ringDigits[1] + ringDigits[0];
         if (!lastHudCounterText.equals(ringText) || hudValuesDirty == true) {
            GameLib.graphics.setClip(17, GameLib.getScreenHeight() - 9, 25, 8);
            paintHud(GameLib.graphics, 11);
            fontSprites[0].setPalette(0);
            fontSprites[0].drawString(GameLib.graphics, ringText, 21, 212, 0);
            lastHudCounterText = ringText;
         }

         // Boss fight: boss health and player boost meters; otherwise the long boost meter (Player.P_ENERGY).
         if (Actor.bossActor != null) {
            hudBarWidthScratch = (37 + wideExtra() - (wideExtra() >> 1)) * Actor.bossActor.params[Actor.BOSS_HEALTH] / 8;
            if (levelIndex == LAST_LEVEL_INDEX && isBossStage(levelIndex)) {
               hudBarWidthScratch = (37 + wideExtra() - (wideExtra() >> 1)) * Actor.bossActor.params[Actor.BOSS_HEALTH] / 6;
            }

            if (hudBarWidthScratch != lastOtherActorMeterWidth || hudValuesDirty == true) {
               GameLib.graphics.setClip(90 + (wideExtra() >> 1), 207, 45 + wideExtra() - (wideExtra() >> 1), 5);
               paintHud(GameLib.graphics, 5);
               GameLib.graphics.setClip(90 + wideExtra() + (37 - hudBarWidthScratch), 207, 47 + wideExtra() - (wideExtra() >> 1), 5);
               paintHud(GameLib.graphics, 6);
               lastOtherActorMeterWidth = hudBarWidthScratch;
            }

            if ((hudBarWidthScratch = (37 + (wideExtra() >> 1)) * Actor.player.params[Player.P_ENERGY] / 100) != lastPlayerNarrowMeterWidth || hudValuesDirty == true) {
               GameLib.graphics.setClip(42, 207, 45 + (wideExtra() >> 1), 5);
               paintHud(GameLib.graphics, 5);
               GameLib.graphics.setClip(42, 207, hudBarWidthScratch, 5);
               paintHud(GameLib.graphics, 7);
               lastPlayerNarrowMeterWidth = hudBarWidthScratch;
               hudValuesDirty = false;
            }
         } else if ((hudBarWidthScratch = (122 + wideExtra()) * Actor.player.params[Player.P_ENERGY] / 100) != lastPlayerMeterWidth || hudValuesDirty == true) {
            GameLib.graphics.setClip(42, GameLib.getScreenHeight() - 13, 125 + wideExtra(), 5);
            paintHud(GameLib.graphics, 12);
            GameLib.graphics.setClip(42, GameLib.getScreenHeight() - 13, hudBarWidthScratch, 5);
            paintHud(GameLib.graphics, 2);
            lastPlayerMeterWidth = hudBarWidthScratch;
            hudValuesDirty = false;
         }

         // Air gauge (Player.P_AIR_LEFT, Player.AIR_FULL = full), shown while it runs down in a water region.
         int airBarWidth = 53 * Actor.player.params[Player.P_AIR_LEFT] / Player.AIR_FULL;
         if (Actor.player.params[Player.P_AIR_LEFT] < Player.AIR_FULL) {
            GameLib.graphics.setClip(0, 18, 55, 31);
            paintHud(GameLib.graphics, 3);
            GameLib.graphics.setClip(0, 18, airBarWidth, 31);
            paintHud(GameLib.graphics, 4);
         }
      }

      // Camera shake: flip the offsets every frame.
      if (cameraShakeElapsedMs < cameraShakeDurationMs) {
         cameraShakeOffsetX = cameraShakeOffsetX == cameraShakeAmplitudeX ? -cameraShakeAmplitudeX : cameraShakeAmplitudeX;
         cameraShakeOffsetY = cameraShakeOffsetY == cameraShakeAmplitudeY ? -cameraShakeAmplitudeY : cameraShakeAmplitudeY;
         cameraShakeElapsedMs = cameraShakeElapsedMs + GameLib.frameDeltaMs;
      } else {
         cameraShakeDurationMs = 0;
         cameraShakeOffsetX = 0;
         cameraShakeOffsetY = 0;
      }

      if (screenOverlayState != OVERLAY_OFF) {
         drawScreenOverlay(GameLib.graphics, screenOverlayAmount);
      }

      // Cutscene letterbox bars.
      switch (letterboxState) {
         case 0:
            break;
         case 1:
         case 4:
            setSoftKeyLabels(-1, TEXT_SKIP_CUTSCENE, true);
            GameLib.graphics.setColor(0);
            GameLib.graphics.setClip(0, 0, viewWidth, GameLib.getScreenHeight());
            GameLib.graphics.fillRect(0, 0, viewWidth, letterboxTargetHeight << 1);
            GameLib.graphics.fillRect(0, GameLib.getScreenHeight() - letterboxTargetHeight, viewWidth, letterboxTargetHeight << 1);
            break;
         case 3:
         case 6:
            if (letterboxBarHeight < letterboxTargetHeight) {
               letterboxBarHeight++;
            } else {
               letterboxState = 1;
            }

            GameLib.graphics.setColor(0);
            GameLib.graphics.setClip(0, viewOffsetY, viewWidth, viewHeight);
            GameLib.graphics.fillRect(0, viewOffsetY, viewWidth, letterboxBarHeight);
            GameLib.graphics.fillRect(0, viewOffsetY + viewHeight - letterboxBarHeight, viewWidth, letterboxBarHeight);
            break;
         case 2:
         case 5:
            if (letterboxBarHeight > 0) {
               letterboxBarHeight--;
            } else {
               letterboxState = 0;
            }

            GameLib.graphics.setColor(0);
            GameLib.graphics.setClip(0, viewOffsetY, viewWidth, viewHeight);
            GameLib.graphics.fillRect(0, viewOffsetY, viewWidth, letterboxBarHeight);
            GameLib.graphics.fillRect(0, viewOffsetY + viewHeight - letterboxBarHeight, viewWidth, letterboxBarHeight);
      }

      if (gameState == STATE_LEVEL) {
         ExtrasHooks.drawLevelOverlay(); // PORT (extras): Time Attack best time
         if (unleashed.stages.pack.StageOverride.testing()) {
            TestPlayHooks.drawHint(); // PORT (stage editor): test-play only, "PAUSE: RETURN TO EDITOR" at its start
         }
      }

      // Cutscene dialog box: grows out of the speaker, or Chip flies in or out first.
      if (taskDialogVisible) {
         if (taskRunning && taskDialogVisible && (taskDialogActorFrames >= 16 || dialogSpeakerSlot < 3) && !taskDialogActorLeaving) {
            if (taskDialogX > 0 && taskDialogY > 0 && taskDialogPage == 0) {
               taskDialogX = taskDialogX + taskDialogStepX;
               taskDialogY = taskDialogY + taskDialogStepY;
               taskDialogWidth += (GameLib.getScreenWidth() - 48) / 7;
               taskDialogHeight += 4;
            } else {
               taskDialogX = 0;
               taskDialogY = 0;
               taskDialogWidth = GameLib.getScreenWidth();
               taskDialogHeight = 41;
            }
         } else if (taskDialogActor != null) {
            taskDialogActor.xFixed += taskDialogActor.velX;
            taskDialogActor.yFixed += taskDialogActor.velY;
            taskDialogActorFrames++;
            if (taskDialogActorLeaving) {
               taskDialogActor.setFacingFlipped(true);
            }

            taskDialogActor.setAnim(0, 6);
         }

         if (taskDialogActorFrames >= 16 && taskDialogActorLeaving) {
            if (taskDialogActor != null) {
               removeActorPermanently(taskDialogActor);
               taskDialogActor = null;
            }

            taskDialogWaiting = false;
            taskDialogVisible = false;
            taskWaitFrames = 0;
         } else if ((taskDialogActorFrames >= 16 || dialogSpeakerSlot < 3) && !taskDialogActorLeaving) {
            drawTaskDialogPanel(taskDialogX, taskDialogY + 3, taskDialogWidth, taskDialogHeight);
         }

         hudBackgroundDirty = true;
         hudValuesDirty = true;
         if (gameState != STATE_LEVEL) {
            return;
         }

         paintHud(GameLib.graphics, 14);
      }
   }

   /**
    * Draws the task dialog panel with its current page and the blinking continue label. Inlined
    * by the original's optimizer.
    */
   private static void drawTaskDialogPanel(int x, int y, int width, int height) {
      GameLib.setClip(x, y, width, height);
      drawRoundedPanel(GameLib.graphics, x, y, width, height, 255);
      drawRoundedPanel(GameLib.graphics, x + 1, y + 1, width - 3, height - 3, 0);
      drawRoundedPanel(GameLib.graphics, x + 2, y + 2, width - 5, height - 5, 16777215);
      if (taskDialogX == 0 && taskDialogY == 0) {
         int lineSpacing = fontSprites[0].getLineSpacing();
         fontSprites[0].setLineSpacing(lineSpacing + 2);
         fontSprites[0].setPalette(1);
         fontSprites[0].drawString(GameLib.graphics, taskDialogPages[taskDialogPage], x + 6, y + 8, 20);
         fontSprites[0].setLineSpacing(lineSpacing);
      }

      if (frameCounter % 4 > 1) {
         fontSprites[0].drawString(GameLib.graphics, unleashed.port.KeyPrompts.keyText(taskDialogContinueLabel), x + width - 3, y + height - 3, 40); // PORT (BUTTON PROMPTS)
      }

      GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
   }

   /**
    * Draws the screen overlay at the given strength (0-100). Inlined by the original's
    * optimizer.
    */
   private static void drawScreenOverlay(Graphics g, int amount) {
      fillViewOverlay(g, amount, 21);
   }

   /**
    * Covers the level view with a color at the given strength (0-100). Inlined by the
    * original's optimizer.
    */
   private static void fillViewOverlay(Graphics g, int amount, int color) {
      if (gameState == STATE_LEVEL && HdArtBridge.mobileHud()) { // PORT (HUD = MOBILE): the bands show the stage too
         int screenHeight = GameLib.getScreenHeight();
         g.setClip(0, 0, viewWidth, screenHeight);
         if (amount == 100) {
            fillSolidRect(color, getViewLeft(), 0, viewWidth, screenHeight);
         } else if (amount != 0) {
            fillTranslucentRect(color, amount, getViewLeft(), 0, viewWidth, screenHeight);
         }
         return;
      }
      g.setClip(0, viewOffsetY, viewWidth, viewHeight);
      if (amount != 0) {
         if (amount == 100) {
            fillSolidRect(color, getViewLeft(), viewOffsetY, viewWidth, viewHeight);
         } else {
            fillTranslucentRect(color, amount, getViewLeft(), viewOffsetY, viewWidth, viewHeight);
         }
      }
   }

   /**
    * MATCHING AID (not original code): returns the constant 0, the level view's left edge.
    * Gameloft's optimizer kept this 0 as a stored parameter of the two fill helpers below, but our
    * ProGuard replay would propagate a literal 0 into them; going through this getter keeps the
    * original's shape. Behavior is unaffected and the optimizer removes the call.
    */
   private static int getViewLeft() {
      return 0;
   }

   /** Fills a rectangle with a solid color. Inlined by the original's optimizer. */
   private static void fillSolidRect(int color, int x, int y, int width, int height) {
      GameLib.graphics.setColor(color);
      GameLib.fillRect(x, y, width, height);
   }

   /**
    * Fills a rectangle of the level view with a color at the given strength (0-100). Inlined by
    * the original's optimizer.
    */
   private static void fillTranslucentRect(int color, int amount, int x, int y, int width, int height) {
      GameLib.graphics.setClip(0, viewOffsetY, viewWidth, viewHeight);
      setRgbColor(amount * 255 / 100 << 24 | color & 16777215);
      fillClippedRect(x, y, width, height);
   }

   /**
    * Draws the collision tile codes over the visible part of the level (debug view). Inlined by
    * the original's optimizer.
    */
   private static void drawCollisionOverlay(int camX, int camY) {
      int firstCol = camX / 16;
      int firstRow = (camY + viewOffsetY) / 16;
      int lastCol = (camX + viewWidth) / 16;
      int lastRow = (camY + viewHeight + viewOffsetY) / 16;
      int x = (firstCol << 4) - camX;

      for (int col = firstCol; col <= lastCol; col++) {
         int y = (firstRow << 4) - camY;

         for (int row = firstRow; row <= lastRow; row++) {
            drawCollisionTile(x, y);
            y += 16;
         }

         x += 16;
      }
   }

   /**
    * Draws one collision tile's outline and code at a screen position (debug view). Inlined by
    * the original's optimizer.
    */
   private static void drawCollisionTile(int x, int y) {
      int code = getCollisionTileCode((x + cameraX) / 16, (y + cameraY) / 16);
      GameLib.graphics.setColor(1613039);
      GameLib.graphics.drawRect(x, y, 16, 16);
      GameLib.graphics.drawString("" + code, x + 8, y + 8, 0);
   }

   /**
    * Draws the options menu: the sound on/off line and, when a game was started and the menu
    * was not
    * opened from the pause menu, the reset line.
    */
   private static void drawSettingsMenu() {
      paintMenuBar(GameLib.graphics, 0, 0);
      fontSprites[0].setPalette(0);
      fontSprites[0].drawString(GameLib.graphics, GameLib.getText(TEXT_OPTIONS).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3);
      fontSprites[0].setPalette(4);
      fontSprites[0].drawString(GameLib.graphics, GameLib.getText(TEXT_SOUND).toUpperCase(), GameLib.getScreenWidth() >> 1, Constants.soundOptionLabelYPositions[0], 3);

      for (int option = 0; option <= 1; option++) {
         String label = null;
         if (option == 0) {
            if (!soundEnabled) {
               StringBuffer buffer = new StringBuffer();
               StringBuffer soundOffLabel = buffer.append(GameLib.getText(TEXT_SOUND).toUpperCase()).append("  < ");
               label = soundOffLabel.append(GameLib.getText(TEXT_OFF).toUpperCase()).append(" >").toString();
            } else {
               StringBuffer buffer2 = new StringBuffer();
               StringBuffer soundOnLabel = buffer2.append(GameLib.getText(TEXT_SOUND).toUpperCase()).append("  < ");
               label = soundOnLabel.append(GameLib.getText(TEXT_ON).toUpperCase()).append(" >").toString();
            }
         } else if (option == 1) {
            label = GameLib.getText(TEXT_RESET_GAME).toUpperCase();
            if (menuReturnState == STATE_PAUSE_MENU || !hasSavedLevel()) {
               if (!hasSavedLevel()) {
                  settingsSelectionIndex = 0;
               }

               return;
            }
         }

         fontSprites[0].setPalette(0);
         if (option == settingsSelectionIndex) {
            fontSprites[0].setPalette(1);
         }

         fontSprites[0].drawString(GameLib.graphics, label, GameLib.getScreenWidth() >> 1, Constants.settingsOptionYPositions[option], 3);
      }
   }

   /** Does nothing. Called from Actor; probably a debug hook compiled out of the retail build. */
   public static void unusedBreakableHitHook(int unused) {
   }

   /** Splits a text at its newlines (at most 200 lines). */
   private static String[] splitTextLines(String text) {
      String[] lines = new String[200];
      String separator = "\n";
      text.length();
      String rest = text;
      int lineCount = 0;

      for (int i = 0; i < 200; i++) {
         int newline;
         if ((newline = rest.indexOf(separator)) != -1) {
            String line = rest.substring(0, newline);
            rest = rest.substring(newline + 1);
            lines[lineCount++] = line;
         } else {
            lines[lineCount++] = rest;
            break;
         }
      }

      String[] result = new String[lineCount];

      for (int j = 0; j < lineCount; j++) {
         result[j] = lines[j];
      }

      return result;
   }

   /** Returns a text in upper case. Inlined by the original's optimizer. */
   private static String getUpperCaseText(int textId) {
      return GameLib.getText(textId).toUpperCase();
   }

   /** Fills a text's single "%s0" placeholder. Inlined by the original's optimizer. */
   private static String formatText(String pattern, String arg) {
      return formatText(pattern, new String[]{arg});
   }

   /** Replaces each "%sN" in a pattern with args[N]. Inlined by the original's optimizer. */
   private static String formatText(String pattern, String[] args) {
      String result = "";
      if (pattern.indexOf(37) < 0) {
         return pattern;
      }

      int start = 0;
      int pos = 0;

      do {
         if ((pos = pattern.indexOf(37, pos)) < 0 || pos == pattern.length() - 1) {
            result = result + pattern.substring(start);
            pos = -1;
         } else {
            if (pattern.charAt(pos + 1) != 's') {
               new StringBuffer().append("Invalid string format pattern '").append(pattern).append("'").toString();
            }

            int digit;
            if ((digit = pattern.charAt(pos + 2) - '0') >= 0 && digit <= 9) {
               result = result + pattern.substring(start, pos);
               result = result + args[digit];
               pos = start = pos + 3;
            } else {
               pos++;
            }
         }
      } while (pos >= 0);

      return result;
   }

   /**
    * Runs one phase of the about screen (STATE_CREDITS): the version and copyright text scrolls up;
    * up and down change the speed and the right soft key returns to the main menu.
    */
   private void runCreditsPhase(int phase) {
      if (phase == PHASE_ENTER) {
         creditsTextLines = splitTextLines(
            currentWrappedText = formatText(currentWrappedText = getUpperCaseText(TEXT_ABOUT_TEXT), GameLib.midlet.getAppProperty("MIDlet-Version"))
         );
         creditsAdvanceRequested = false;
         if (creditsAdvanceRequested) {
            setSoftKeyLabels(-1, TEXT_NEXT, false);
         } else {
            setSoftKeyLabels(TEXT_BACK, -1, false);
         }

         fontSprites[0].measureText(currentWrappedText);
         currentTextHeight = Sprite.getTextHeight();
         fontSprites[0].setLineSpacing(5);
         screenStepOrScrollY = GameLib.getScreenHeight() - 28;
         screenDirty = true;
         this.showAlternateAboutText = false;
      }

      if (phase == PHASE_UPDATE) {
         int unusedZero = 0; // never read: the original stores this 0 too
         byte scrollStep = 2;
         if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false) && !creditsAdvanceRequested) {
            pendingMenuAction = MENU_ACTION_CHANGE_STATE;
            deferredGameState = STATE_MAIN_MENU;
            if (!isPrimarySoundPlaying(CHANNEL_MUSIC)) {
               playGameSound(CHANNEL_MUSIC, SOUND_TITLE_MUSIC, true);
            }

            requestGameState(STATE_MAIN_MENU);
            creditsTextLines = null;
         } else if (isKeyMaskActive(KEYS_DOWN, true)) {
            scrollStep = 4;
         } else if (isKeyMaskActive(KEYS_UP, true)) {
            scrollStep = -2;
         } else if (creditsAdvanceRequested && isKeyMaskActive(KEYMASK_SOFT_LEFT, false)) {
            this.showAlternateAboutText = true;
         }

         if (screenStepOrScrollY + currentTextHeight + 400 > 28) {
            screenStepOrScrollY -= scrollStep;
         } else {
            screenStepOrScrollY = GameLib.getScreenHeight() - 28;
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW) {
         if (screenDirty || GameLib.justResumed) {
            GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
            GameLib.setColor(0);
            GameLib.fillRect(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         }

         if (this.showAlternateAboutText) {
            GameLib.setClip(0, 28, GameLib.getScreenWidth(), GameLib.getScreenHeight() - 56);
            GameLib.fillRect(0, 28, GameLib.getScreenWidth(), GameLib.getScreenHeight() - 56);
            currentWrappedText = getUpperCaseText(TEXT_ALL_LEVELS_FINISHED);
            currentWrappedText = fontSprites[0].wrapText(currentWrappedText, GameLib.getScreenWidth() - 40);
            fontSprites[0].measureText(currentWrappedText);
            currentTextHeight = Sprite.getTextHeight();
            fontSprites[0].setPalette(0);
            fontSprites[0]
               .drawMultilineString(
                  GameLib.graphics, currentWrappedText, GameLib.getScreenWidth() >> 1, (GameLib.getScreenHeight() - currentTextHeight >> 1) - 5, 3
               );
            currentWrappedText = getUpperCaseText(TEXT_OTHER_GAMES);
            currentWrappedText = fontSprites[0].wrapText(currentWrappedText, GameLib.getScreenWidth() - 40);
            fontSprites[0].measureText(currentWrappedText);
            currentTextHeight = Sprite.getTextHeight();
            fontSprites[0].setPalette(0);
            fontSprites[0]
               .drawMultilineString(
                  GameLib.graphics, currentWrappedText, GameLib.getScreenWidth() >> 1, (GameLib.getScreenHeight() + currentTextHeight >> 1) + 5, 3
               );
            GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
            return;
         }

         if (screenDirty || GameLib.justResumed) {
            fontSprites[0].drawString(GameLib.graphics, getUpperCaseText(TEXT_ABOUT), GameLib.getScreenWidth() >> 1, 8, 3);
         }

         GameLib.setClip(0, 28, GameLib.getScreenWidth(), GameLib.getScreenHeight() - 56);
         GameLib.fillRect(0, 28, GameLib.getScreenWidth(), GameLib.getScreenHeight() - 56);
         int lineSpacing = fontSprites[0].getLineSpacing();
         int lineHeight = fontSprites[0].getLineHeight();
         if (creditsTextLines != null) {
            for (int line = 0; line < creditsTextLines.length; line++) {
               if (screenStepOrScrollY + line * (lineHeight + lineSpacing) <= GameLib.getScreenHeight() - 28 && screenStepOrScrollY + line * (lineHeight + lineSpacing) >= 28) {
                  fontSprites[0].setPalette(0);
                  fontSprites[0]
                     .drawString(GameLib.graphics, creditsTextLines[line], GameLib.getScreenWidth() >> 1, screenStepOrScrollY + line * (lineHeight + lineSpacing), 17);
               }
            }
         }

         GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         screenDirty = false;
      }
   }

   /**
    * Decides where to go after the level results: the emerald reward screen if the stage awards an
    * emerald not yet unlocked, otherwise the next stage's intro, or the ending after the last
    * stage.
    */
   private void advanceStageRoute() {
      if (stages125RouteFromExtraStage()) { // PORT (stages125): after Mazuri, the final boss; does nothing otherwise
         return;
      }
      if (nextStageRoute != ROUTE_EMERALD_REWARD
         && levelRewardAnimationIds[levelIndex][STAGE_FIRST_EMERALD] > 0
         && (unlockedRewardBits >> (levelRewardAnimationIds[levelIndex][STAGE_FIRST_EMERALD] - 17 >> 1) & 1) == 0) {
         nextStageRoute = ROUTE_EMERALD_REWARD;
         dispatchStageRoute();
         return;
      } else if (levelIndex >= levelTitleTextIds.length - 1) {
         nextStageRoute = ROUTE_ENDING;
         dispatchStageRoute();
         return;
      } else {
         if (stages125RouteToExtraStage()) { // PORT (stages125): after Spagonia act 2, Mazuri; does nothing otherwise
            return;
         }
         levelIndex++;
         int groupEnd = 0;

         for (int group = 0; group <= selectedStageGroup; group++) {
            groupEnd += stageGroupTextIds[group].length;
         }

         if (levelIndex >= groupEnd) {
            selectedStageGroup++;
         }

         int row = levelIndex;

         for (int group2 = 0; group2 < selectedStageGroup; group2++) {
            row -= stageGroupTextIds[group2].length;
         }

         if ((stageGroupTextIds[selectedStageGroup][row] & MENU_ITEM_DISABLED) == MENU_ITEM_DISABLED) {
            levelIndex++;
         }

         if (levelIndex > levelTitleTextIds.length - 1) {
            nextStageRoute = ROUTE_ENDING;
            dispatchStageRoute();
         } else {
            nextStageRoute = ROUTE_NEXT_STAGE;
            dispatchStageRoute();
         }
      }
   }

   /** Goes to the screen chosen in nextStageRoute (a ROUTE_ value). */
   private static void dispatchStageRoute() {
      switch (nextStageRoute) {
         case 2:
            pendingMenuAction = MENU_ACTION_CHANGE_STATE;
            deferredGameState = STATE_EMERALD_REWARD;
            return;
         case 0:
            requestedLoadKind = LOAD_UNLOAD_LEVEL;
            deferredGameState = STATE_ENDING;
            requestGameState(STATE_LOADING);
            return;
         case 1:
            pendingMenuAction = MENU_ACTION_CHANGE_STATE;
            deferredGameState = STATE_STAGE_INTRO;
      }
   }

   /**
    * Runs one phase of the time attack stage selection (STATE_TIME_ATTACK_SELECT). Stages are
    * available up to the last one whose emerald was unlocked.
    */
   private void runTimeTrialSelectionPhase(int phase) {
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(TEXT_BACK, TEXT_SELECT, false);
         menuTransitionDirection = 1;
         menuTransitionElapsedMs = 0L;
         timeTrialMode = true;

         for (int level = 0; level <= extrasHighestUnlockedLevel(); level++) { // PORT (extras)
            if (levelRewardAnimationIds[level][STAGE_FIRST_EMERALD] >= 0) {
               if ((extrasUnlockedRewardBits() >> (levelRewardAnimationIds[level][STAGE_FIRST_EMERALD] - 17) / 2 & 1) == 0) { // PORT (extras)
                  break;
               }

               highestTimeTrialLevel = level;
            }
         }

         if (timeTrialLevelIndex < 0) {
            timeTrialLevelIndex = 0;
         }

         if (highestTimeTrialLevel < timeTrialLevelIndex) {
            timeTrialLevelIndex = highestTimeTrialLevel;
         }

         selectedStageGroup = getStageGroupForLevel(timeTrialLevelIndex);
         savedMenuSelectionIndices[MENU_SLOT_TIME_ATTACK_SELECT] = getLevelRowInSelectedGroup(timeTrialLevelIndex);
         maxSelectableStageGroup = getStageGroupForLevel(highestTimeTrialLevel);
         initializeStageSelectionMenu();
         screenDirty = true;
      }

      if (phase == PHASE_UPDATE) {
         this.updateStageSelectionMenu();
         if (isKeyMaskActive(KEYS_SELECT, false) && hasEnabledMenuItems) {
            levelIndex = timeTrialLevelIndex = getLevelIndexForGroupRow(menuSelectionIndex);
            pendingMenuAction = MENU_ACTION_CHANGE_STATE;
            deferredGameState = STATE_TIME_ATTACK_RECORDS;
         }

         if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
            requestGameState(STATE_MAIN_MENU);
            timeTrialMode = false;
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawMenuBackground();
         drawStageSelectionMenu();
         GameLib.setClip(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
         screenDirty = false;
      }
   }

   /**
    * Runs one phase of the time attack records screen (STATE_TIME_ATTACK_RECORDS): shows the five
    * best times; select starts the run, back returns to the selection.
    */
   private static void runTimeTrialRecordPhase(int phase) {
      if (phase == PHASE_ENTER) {
         setSoftKeyLabels(TEXT_BACK, TEXT_NEXT, false);
         ensureTitleBackgroundLoaded();
         screenDirty = true;
      }

      if (phase == PHASE_UPDATE) {
         if (isKeyMaskActive(KEYS_SELECT, false)) {
            pendingMenuAction = MENU_ACTION_LOAD;
            deferredGameState = STATE_LEVEL;
            requestedLoadKind = LOAD_LEVEL;
         } else if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
            pendingMenuAction = MENU_ACTION_CHANGE_STATE;
            deferredGameState = STATE_TIME_ATTACK_SELECT;
         }

         updateMenuTransition(true);
      }

      if (phase == PHASE_DRAW && (screenDirty || GameLib.justResumed)) {
         drawMenuBackground();
         paintMenuBar(GameLib.graphics, 0, 0);
         int titleTextId;
         fontSprites[0]
            .drawString(GameLib.graphics, GameLib.getText(titleTextId = levelTitleTextIds[timeTrialLevelIndex]).toUpperCase(), GameLib.getScreenWidth() >> 1, 8, 3);
         int y = 48;
         fontSprites[0].setPalette(4);
         fontSprites[0].drawString(GameLib.graphics, GameLib.getText(TEXT_BEST_TIME).toUpperCase(), GameLib.getScreenWidth() >> 1, 48, 3);
         y += 30;

         for (int place = 0; place < BEST_TIMES_PER_STAGE; place++) {
            fontSprites[0].setPalette(1);
            int placeTextId;
            fontSprites[0].drawString(GameLib.graphics, GameLib.getText(placeTextId = place + TEXT_FIRST_PLACE).toUpperCase(), (GameLib.getScreenWidth() >> 1) - 38, y, 3);
            fontSprites[0]
               .drawString(GameLib.graphics, formatRecordTime(bestLevelTimesMs[timeTrialLevelIndex * BEST_TIMES_PER_STAGE + place]), (GameLib.getScreenWidth() >> 1) + 30, y, 3);
            y += 20;
         }

         screenDirty = false;
      }
   }

   /**
    * Inserts a time into the time attack stage's five best times. Returns its place (0 to 4), or -1
    * if it did not make the list or the time is 0 (a failed run).
    */
   private static int insertBestLevelTime(long timeMs) {
      if (timeMs <= 0L) {
         return -1;
      } else {
         int[] newTimes = new int[BEST_TIMES_PER_STAGE];
         int newPlace = -1;
         int oldPlace = 0;

         for (int place = 0; place < BEST_TIMES_PER_STAGE; place++) {
            if ((bestLevelTimesMs[timeTrialLevelIndex * BEST_TIMES_PER_STAGE + oldPlace] > timeMs || bestLevelTimesMs[timeTrialLevelIndex * BEST_TIMES_PER_STAGE + oldPlace] <= 0) && newPlace < 0) {
               newTimes[place] = (int)timeMs;
               newPlace = place;
            } else {
               newTimes[place] = bestLevelTimesMs[timeTrialLevelIndex * BEST_TIMES_PER_STAGE + oldPlace];
               oldPlace++;
            }
         }

         for (int i = 0; i < BEST_TIMES_PER_STAGE; i++) {
            bestLevelTimesMs[timeTrialLevelIndex * BEST_TIMES_PER_STAGE + i] = newTimes[i];
         }

         return newPlace;
      }
   }

   /** Returns the zone (stage selection tab) of a level index. */
   private static int getStageGroupForLevel(int level) {
      int group = 0;
      int remaining = level;

      for (int i = 0; i < 3; i++) {
         if ((remaining -= stageGroupTextIds[i].length) >= 0) {
             group++;
         } else {
            return group;
         }

      }

      return 3;
   }

   /** Returns the row of a level index within the selected zone. */
   private static int getLevelRowInSelectedGroup(int level) {
      int row = level;

      for (int group = 0; group < selectedStageGroup; group++) {
         row -= stageGroupTextIds[group].length;
      }

      return row;
   }

   /**
    * Runs one phase of the emerald reward screen (STATE_EMERALD_REWARD): reveals each emerald
    * the stage
    * awards and moves it to its slot (see the REWARD_ states), then shows that a time attack stage
    * was unlocked.
    */
   private void runRewardDisplayPhase(int phase) {
      try {
         if (phase == PHASE_ENTER) {
            ensureTitleBackgroundLoaded();
            setSoftKeyLabels(-1, TEXT_NEXT, false);
            if (rewardDisplayActor == null) {
               rewardDisplayActor = new Actor();
               GameLib.openPack("/7");
               rewardDisplayActor.sprite = loadSpriteFromPack(6, 511, true, true);
               GameLib.closePack();
            }

            rewardDisplayState = REWARD_NEXT;
            screenDirty = true;
         }

         if (phase == PHASE_EXIT) {
            rewardDisplayActor = null;
         }

         if (phase == PHASE_UPDATE) {
            if (isKeyMaskActive(KEYMASK_SOFT_LEFT, false) && rewardDisplayState != REWARD_DONE && rewardDisplayState != REWARD_UNLOCK_MESSAGE) {
               for (int i = 0; i < levelRewardAnimationIds[levelIndex].length; i++) {
                  if ((unlockedRewardBits >> (levelRewardAnimationIds[levelIndex][i] - 17 >> 1) & 1) == 0) {
                     unlockedRewardBits = unlockedRewardBits | 1 << (levelRewardAnimationIds[levelIndex][i] - 17 >> 1);
                  }
               }

               rewardDisplayState = REWARD_DONE;
               return;
            }

            if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false) && rightSoftKeyTextId != -1) {
               requestedLoadKind = LOAD_UNLOAD_LEVEL;
               deferredGameState = STATE_MAIN_MENU;
               requestGameState(STATE_LOADING);
               titleBackgroundSprite = null;
               restartMenuMusic = 1;
               if (!timeTrialMode && levelIndex == highestUnlockedLevel && highestUnlockedLevel < LAST_LEVEL_INDEX) {
                  highestUnlockedLevel++;
                  saveProgressRecord();
               }
            }

            int slot;
            switch(rewardDisplayState) {
                case 3:
                    for (int i2 = 0; i2 < levelRewardAnimationIds[levelIndex].length; i2++) {
                        if ((unlockedRewardBits >> (levelRewardAnimationIds[levelIndex][i2] - 17 >> 1) & 1) == 0) {
                            rewardDisplayState = REWARD_REVEAL;
                            rewardDisplayActor.setAnim(levelRewardAnimationIds[levelIndex][i2] + 1, 0);
                            rewardRevealAnimationId = levelRewardAnimationIds[levelIndex][i2] + 1;
                            return;
                        }
                    }
                    rewardDisplayState = REWARD_DONE;
                    break;
                case 0:
                    if (rewardDisplayActor.getClampedAFrame() == rewardDisplayActor.getAFrameCount() - 1) {
                        rewardDisplayActor.setAnim(rewardRevealAnimationId, 0);
                        rewardDisplayState = REWARD_TO_SLOT;
                        for (slot = 0; slot < rewardSlotAnimationIds.length; slot++) {
                            rewardSlotX = wideCenter() + 28 + slot * 20;
                            if (rewardSlotAnimationIds[slot] == rewardRevealAnimationId) {
                                break;
                            }
                        }
                    }
                    break;
                case 1:
                    if (rewardDisplayActor.getClampedAFrame() == rewardDisplayActor.getAFrameCount() - 1) {
                        unlockedRewardBits = unlockedRewardBits | 1 << (rewardRevealAnimationId - 1 - 17 >> 1);
                        rewardDisplayState = REWARD_NEXT;
                    }
                    break;
                case 2:
                    if (isKeyMaskActive(KEYMASK_SOFT_LEFT, false)) {
                        rewardDisplayState = REWARD_UNLOCK_MESSAGE;
                        setSoftKeyLabels(-1, TEXT_NEXT, false);
                    }
                    break;
                case 4:
                    if (isKeyMaskActive(KEYMASK_SOFT_LEFT, false)) {
                        this.advanceStageRoute();
                    }
                }

            rewardDisplayActor.advanceAnimation(GameLib.frameDeltaMs);
            updateMenuTransition(true);
         }

         if (phase == PHASE_DRAW) {
            drawMenuBackground();
            setRgbColor(COLOR_PANEL);
            fillClippedRect(0, 58, GameLib.getScreenWidth(), 125);
            paintMenuBar(GameLib.graphics, 2, GameLib.getScreenHeight() >> 1);
            paintMenuBar(GameLib.graphics, 3, GameLib.getScreenHeight() >> 1);
            fontSprites[0].setPalette(4);
            fontSprites[0].drawString(GameLib.graphics, GameLib.getText(TEXT_GOT_EMERALD).toUpperCase(), GameLib.getScreenWidth() >> 1, 65, 3);
            if (rewardDisplayState != REWARD_UNLOCK_MESSAGE) {
               for (int slot2 = 0; slot2 < rewardSlotAnimationIds.length; slot2++) {
                  int slotX = wideCenter() + 28 + slot2 * 20;
                  if ((unlockedRewardBits >> slot2 & 1) == 0) {
                     rewardDisplayActor.sprite.paintAFrame(GameLib.graphics, 31, 0, slotX, 146, 0, 0, 0);
                  } else {
                     rewardDisplayActor.sprite.paintAFrame(GameLib.graphics, rewardSlotAnimationIds[slot2], 0, slotX, 146, 0, 0, 0);
                  }
               }
            }

            if (rewardDisplayState == REWARD_REVEAL) {
               rewardDisplayActor.setPosition(GameLib.getScreenWidth() >> 1, GameLib.getScreenHeight() >> 1);
               rewardDisplayActor.paint();
            } else if (rewardDisplayState == REWARD_TO_SLOT) {
               rewardDisplayActor.setPosition(rewardSlotX, 146);
               rewardDisplayActor.paint();
            } else if (rewardDisplayState == REWARD_DONE) {
               fontSprites[0].drawString(
                  GameLib.graphics, GameLib.getText(TEXT_EMERALD_CONGRATULATIONS).toUpperCase(), GameLib.getScreenWidth() >> 1, (GameLib.getScreenHeight() >> 1) - 10, 3
               );
            } else if (rewardDisplayState == REWARD_UNLOCK_MESSAGE) {
               fontSprites[0].drawString(GameLib.graphics, GameLib.getText(TEXT_TIME_ATTACK_UNLOCKED).toUpperCase(), GameLib.getScreenWidth() >> 1, GameLib.getScreenHeight() >> 1, 3);
            }
         }
      } catch (Exception e) { e.printStackTrace(); } // one line: see the note above saveProgressRecord
   }

   /** Creates the game canvas, sets the key repeat mapping and starts in STATE_STARTUP. */
   Game(Object midletObject, Object displayObject) {
      super(midletObject, displayObject);
      int[] unusedTable = new int[]{167, 168, 169, 170, 242, 243, 244, 245};
      this.showAlternateAboutText = false;
      this.newTimeRankIndex = -1;
      this.unusedInstanceFlag = false;
      GameLib.setKeyMapping(false, 50, 8);
      GameLib.setKeyMapping(false, 52, 10);
      GameLib.setKeyMapping(false, 54, 12);
      GameLib.setKeyMapping(false, 56, 14);
      GameLib.setKeyMapping(false, 53, 11);
      unusedDisplay = Display.getDisplay(GloftSOUN.instance);
      pendingGameState = -1;
      stateChangePending = false;
      stateEntryPending = true;
      frameCounter = 0;
      stateElapsedMs = 0;
      gameState = STATE_STARTUP;
   }

   /** Called by GameLib once per frame. */
   final void onFrame() {
      // PORT (frame rate): remember where the level's actors and camera are before this update.
      if (FrameRate.smooth) {
         FrameRate.capture(gameState == STATE_LEVEL && !stateEntryPending && !dialogVisible ? actorDrawList : null, actorDrawCount, cameraX, cameraY);
      }

      // PORT (stages125): desktop testing: a key the test script holds stays held (as in the other build's
      // harness), even if the game forgot it, before the update
      if (unleashed.stages125.Stages125.testHoldsRight() && gameState == STATE_LEVEL && (rawKeyMask & KEYS_RIGHT) == 0) {
         this.keyPressed(54);
      }
      this.runFrame();
      // PORT (stages125): desktop testing, -Dunleashed.stages125.trace prints the player each update of a 240x320 stage
      if (unleashed.stages125.Stages125.TRACE && gameState == STATE_LEVEL && Actor.player != null && unleashed.stages125.Stages125.current() >= 0) {
         unleashed.stages125.Stages125.trace(levelElapsedMs, Actor.player.xFixed, Actor.player.yFixed, Actor.player.velX, Actor.player.velY, Actor.player.state, Actor.player.getAnim(),
            Actor.player.pathIndex, Actor.player.pathSegmentIndex, Actor.player.pathSpeedFixed, Actor.player.pathSlopeAccelerationFixed, Actor.player.params[Player.P_RINGS], Actor.player.drawFlags);
         System.out.println("s125more ps=" + Actor.player.pathSpeedFixed + " sl=" + Actor.player.pathSlopeAccelerationFixed + " sa=" + Actor.player.stateArg + " pi=" + Actor.player.pathIndex + " seg=" + Actor.player.pathSegmentIndex + " fr=" + Actor.player.getClampedAFrame() + " flip=" + (Actor.player.drawFlags & 1) + " bb=" + Actor.player.bbox[Entity.BOX_LEFT] + ":" + Actor.player.bbox[Entity.BOX_TOP] + ":" + Actor.player.bbox[Entity.BOX_RIGHT] + ":" + Actor.player.bbox[Entity.BOX_BOTTOM] + " rings=" + Actor.player.params[Player.P_RINGS] + " en=" + Actor.player.params[Player.P_ENERGY] + " cam=" + cameraX + "," + cameraY + " jcam=" + stages125CameraX + "," + stages125CameraY + " jjcam=" + stages125CameraJX + "," + stages125CameraJY + " lead=" + stages125LeadX + " p0=" + Actor.player.params[Player.P_PREV_VEL_X]);
         if (unleashed.stages125.Stages125.TRACE_ENEMIES) {
            StringBuilder enemies = new StringBuilder("s125enemies");
            for (int i = 0; i < levelActorCount; i++) {
               Actor a = levelActors[i];
               if (a != null && (a.type == 65542 || a.type == 65545 || a.type == 42)) {
                  enemies.append(' ').append(a.type).append(':').append(a.uniqueId).append(':').append(a.xFixed).append(',').append(a.yFixed).append(',').append(a.state); // 8.8
                  if (a.type == 42 && a.params != null && a.params.length > 9) {
                     enemies.append(',').append(a.params[Actor.SWING_ANGLE]).append(',').append(a.params[Actor.SWING_DIRECTION]);
                  }
               }
            }
            System.out.println(enemies);
         }
         for (int ti = 0; ti < levelActorCount && unleashed.stages125.Stages125.TRACE_TYPES != null; ti++) {
            Actor ta = levelActors[ti];
            if (ta != null && ta != Actor.player && unleashed.stages125.Stages125.tracesType(ta.type)
               && Math.abs(ta.xFixed - Actor.player.xFixed) < (320 << 8) && Math.abs(ta.yFixed - Actor.player.yFixed) < (240 << 8)) {
               unleashed.stages125.Stages125.traceActor(System.identityHashCode(ta), ta.type, ta.xFixed, ta.yFixed, ta.state, ta.getAnim(), ta.getClampedAFrame(), ta.drawFlags, ta.params);
            }
         }
      }
      // PORT (stages125): desktop testing, -Dunleashed.stages125.keys presses keys by update count on a 240x320 stage
      if (unleashed.stages125.Stages125.TEST_KEYS != null && gameState == STATE_LEVEL && Actor.player != null && unleashed.stages125.Stages125.current() >= 0) {
         int[] keys = unleashed.stages125.Stages125.testKeys(Actor.player.xFixed);
         for (int i = 0; i + 1 < keys.length; i += 2) {
            if (keys[i + 1] == 1) {
               this.keyPressed(keys[i]);
            } else {
               this.keyReleased(keys[i]);
            }
         }
      }
      // PORT (touch): the touch controls show the Werehog's 1 and 3 while he is played (read only)
      unleashed.port.TouchHints.werehogInPlay = gameState == STATE_LEVEL && !AdvanceHooks.active() && Actor.player != null && Player.hasAbilityFlag(4);
      // PORT (status): report the stage to the platform's second screen, if it asked (read only).
      if (unleashed.port.StageStatus.listener != null) {
         StatusReport.report(gameState, levelIndex, levelIndex >= 0 && (levelIndex < levelTitleTextIds.length || unleashed.stages125.Stages125.isExtraLevel(levelIndex)) ? stages125TitleTextId(levelIndex) : -1, // PORT (stages125): Mazuri's title too
            levelElapsedMs, collisionTileData, mapWidthTiles, layerHeightTiles);
      }
   }

   /** PORT (frame rate): true when the level is in play and can be drawn between updates. */
   final boolean drawsInBetween() {
      if (AdvanceHooks.active()) { // PORT (advance): the Advance stage draws every display frame
         return AdvanceHooks.drawsInBetween();
      }

      return FrameRate.captured
         && gameState == STATE_LEVEL
         && !stateEntryPending
         && !stateChangePending
         && !dialogVisible
         && !taskDialogVisible
         && levelDrawWarmupCounter == -1
         && Actor.player != null;
   }

   /**
    * PORT (frame rate): draws the level and HUD with the actors and the camera alpha/256 of the way
    * from their places before the latest update to their current ones, then puts back everything
    * the drawing changes, so the game plays exactly as if this frame had not been drawn. Draws
    * nothing while drawsInBetween is false (the screen keeps the update's own drawing).
    */
   final void drawInBetween(int alpha) {
      if (AdvanceHooks.drawInBetween(GameLib.graphics)) { // PORT (advance): one Advance display frame
         drawSoftKeyLabels(GameLib.graphics);
         return;
      }

      if (!this.drawsInBetween()) {
         return;
      }

      int savedFrameDeltaMs = GameLib.frameDeltaMs;
      int savedCameraX = cameraX;
      int savedCameraY = cameraY;
      long savedLevelElapsedMs = levelElapsedMs;
      int savedShakeOffsetX = cameraShakeOffsetX;
      int savedShakeOffsetY = cameraShakeOffsetY;
      int savedShakeElapsedMs = cameraShakeElapsedMs;
      int savedShakeDurationMs = cameraShakeDurationMs;
      int savedLetterboxBarHeight = letterboxBarHeight;
      int savedLetterboxState = letterboxState;

      try {
         FrameRate.beginInBetween(actorDrawList, actorDrawCount, alpha);
         // No time passes in this frame (the HUD timer, camera shake and meters stay put).
         GameLib.frameDeltaMs = 0;
         cameraX = FrameRate.cameraX(savedCameraX, alpha);
         cameraY = FrameRate.cameraY(savedCameraY, alpha);
         drawLevelAndHud();
         drawSoftKeyLabels(GameLib.graphics);
      } finally {
         FrameRate.endInBetween();
         GameLib.frameDeltaMs = savedFrameDeltaMs;
         cameraX = savedCameraX;
         cameraY = savedCameraY;
         levelElapsedMs = savedLevelElapsedMs;
         cameraShakeOffsetX = savedShakeOffsetX;
         cameraShakeOffsetY = savedShakeOffsetY;
         cameraShakeElapsedMs = savedShakeElapsedMs;
         cameraShakeDurationMs = savedShakeDurationMs;
         letterboxBarHeight = savedLetterboxBarHeight;
         letterboxState = savedLetterboxState;
      }
   }


   /**
    * Clips drawing to a full-height band of the given width centered on the screen.
    * MATCHING AID (not original code): the int result, always 0, which the caller ignores.
    * Gameloft's optimizer left a pushed-and-popped constant 0 right after this clip, but our
    * ProGuard replay would delete a plain unused constant; returning it from this method keeps it,
    * so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static int clipToCenteredWidth(int width) {
      GameLib.setClip(GameLib.getScreenWidth() - width >> 1, 0, width, GameLib.getScreenHeight());
      return 0;
   }

   /**
    * Runs one frame: input, the state machine, dialogs and frame pacing. Inlined by the
    * original's optimizer.
    */
   private void runFrame() {
      // Key snapshot: new presses since last frame, then everything held.
      keysNewlyPressed = ~keysDown & rawKeyMask;
      keysDown = rawKeyMask;
      // Level play: the action key turns the cutscene dialog's page; a task may block keys.
      if (gameState == STATE_LEVEL) {
         if (taskDialogWaiting && taskRunning && (taskDialogActorFrames >= 16 || taskDialogActor == null) && isKeyMaskActive(KEYS_ACTION, false)) {
            if (++taskDialogPage >= taskDialogPageCount) {
               taskWaitFrames = 0;
               taskDialogWaiting = false;
               taskDialogVisible = false;
            }

            rawKeyMask &= ~KEYS_ACTION;
         }

         if (Player.disabledKeyFramesRemaining > 0) {
            Player.disabledKeyFramesRemaining--;
         }

         if (Player.disabledKeyFramesRemaining != 0) {
            keysDown = keysDown & ~Player.disabledKeyMask;
            keysNewlyPressed = keysNewlyPressed & ~Player.disabledKeyMask;
         }
      }

      // First frame of a new state.
      if (stateEntryPending) {
         stateEntryPending = false;
         frameCounter = 0;
         stateElapsedMs = 0;
         this.runStatePhase(PHASE_ENTER);
      }

      // A dialog is open: it takes the keys, and is drawn over the state's own drawing.
      if (dialogVisible) {
         if (dialogKind == 1 && !dialogResultPending && (isKeyMaskActive(KEYS_DOWN, false) || isKeyMaskActive(KEYS_UP, false))) {
            dialogSelection = (dialogSelection + 1) % 2;
            screenDirty = true;
         }

         if (isKeyMaskActive(KEYS_SELECT, false)) {
            pendingMenuAction = MENU_ACTION_CLOSE_DIALOG;
            dialogResultPending = true;
         }

         if (dialogKind == 1 && dialogAllowsCancel && isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
            dialogResultPending = true;
            pendingMenuAction = MENU_ACTION_CLOSE_DIALOG;
            dialogSelection = 2;
         }

         if (GameLib.justResumed) {
            dialogSelection = 0;
            screenDirty = true;
         }

         updateMenuTransition(true);
         if (screenDirty) {
            this.runStatePhase(PHASE_DRAW);
            screenDirty = false;
            if (dialogVisible) {
               Graphics g = GameLib.graphics;
               clipToCenteredWidth(GameLib.getScreenWidth());
               // Dialog panel: kind 0 is a message, kind 1 a yes/no question.
               int panelHeight = dialogTextHeight + 32;
               if (dialogKind == 0) {
                  setRgbColor(COLOR_PANEL);
                  fillClippedRect(0, 110 - (panelHeight >> 1), GameLib.getScreenWidth(), panelHeight);
                  GameLib.setColor(COLOR_PANEL);
                  GameLib.drawRect(0, 110 - (panelHeight >> 1), GameLib.getScreenWidth(), panelHeight);
                  fontSprites[0].drawMultilineString(g, currentWrappedText, GameLib.getScreenWidth() >> 1, 110, 3);
               } else if (dialogKind == 1) {
                  panelHeight += 92;
                  setRgbColor(COLOR_PANEL);
                  fillClippedRect(0, 110 - (panelHeight >> 1), GameLib.getScreenWidth(), panelHeight);
                  GameLib.setColor(COLOR_PANEL);
                  GameLib.drawRect(0, 110 - (panelHeight >> 1), GameLib.getScreenWidth(), panelHeight);
                  paintMenuBar(g, 2, BASE_WIDTH + 12 >> 1);
                  paintMenuBar(g, 3, BASE_WIDTH + 12 >> 1);
                  fontSprites[0].setPalette(4);
                  int textY = 110 - (panelHeight >> 1) + 16 + (dialogTextHeight >> 1);
                  fontSprites[0].drawMultilineString(g, currentWrappedText, GameLib.getScreenWidth() >> 1, textY + 10, 17);
                  int buttonY = textY + ((dialogTextHeight >> 1) + 16 + 30 - 10);
                  fontSprites[0].measureText(GameLib.getText(TEXT_YES).toUpperCase());
                  byte yesPressedFrame = 0;
                  byte noPressedFrame = 0;
                  if (pendingMenuAction == MENU_ACTION_CLOSE_DIALOG && frameCounter % 2 == 1) {
                     if (dialogSelection == 1) {
                        yesPressedFrame = 1;
                     } else {
                        noPressedFrame = 1;
                     }
                  }

                  menuSprites.paintAFrame(g, dialogSelection == 1 ? 15 : 16, yesPressedFrame, GameLib.getScreenWidth() >> 1, buttonY, 0, 0, 0);
                  fontSprites[0].setPalette(dialogSelection == 1 ? 1 : 0);
                  fontSprites[0].drawString(g, GameLib.getText(TEXT_YES).toUpperCase(), GameLib.getScreenWidth() >> 1, buttonY + 1, 3);
                  buttonY += 30;
                  menuSprites.paintAFrame(g, dialogSelection == 0 ? 15 : 16, noPressedFrame, GameLib.getScreenWidth() >> 1, buttonY, 0, 0, 0);
                  fontSprites[0].setPalette(dialogSelection == 0 ? 1 : 0);
                  fontSprites[0].drawString(g, GameLib.getText(TEXT_NO).toUpperCase(), GameLib.getScreenWidth() >> 1, buttonY + 1, 3);
               }

               if (gameState == STATE_PAUSE_MENU || gameState == STATE_LEVEL_FAILED) {
                  GameLib.graphics.setColor(0);
                  GameLib.fillRect(0, GameLib.getScreenHeight() - 16, GameLib.getScreenWidth(), 16);
                  GameLib.fillRect(0, 0, GameLib.getScreenWidth(), 16);
               }

               // Draw the dialog's soft keys, then restore the state's own labels.
               Graphics g2 = GameLib.graphics;
               int savedLeftTextId = leftSoftKeyTextId;
               int savedRightTextId = rightSoftKeyTextId;
               boolean savedSoftKeyFlag = preservedSoftKeyLabelFlag;
               if (dialogKind == 1) {
                  if (dialogAllowsCancel) {
                     setSoftKeyLabels(TEXT_BACK, TEXT_SELECT, true);
                  } else {
                     setSoftKeyLabels(-1, TEXT_SELECT, true);
                  }
               } else {
                  setSoftKeyLabels(-1, TEXT_OK, true);
               }

               drawSoftKeyLabels(g2);
               setSoftKeyLabels(savedRightTextId, savedLeftTextId, savedSoftKeyFlag);
            }
         }

         if (!dialogVisible) {
            keysDown = 0;
            keysNewlyPressed = 0;
            rawKeyMask = 0;
            this.runStatePhase(PHASE_UPDATE);
         }
      } else {
         this.runStatePhase(PHASE_UPDATE);
         if (!dialogVisible) {
            if (MenuBackgrounds.changed(gameState)) { // PORT (MENU BACKGROUND): stars twinkle, a stage scrolls; never with ORIGINAL
               screenDirty = true;
            }
            this.runStatePhase(PHASE_DRAW);
            drawSoftKeyLabels(GameLib.graphics);
         }
      }

      // Requested state change: run the old state's exit phase, enter the new state next frame.
      if (stateChangePending) {
         this.runStatePhase(PHASE_EXIT);
         stateChangePending = false;
         stateEntryPending = true;
         gameState = pendingGameState;
         pendingGameState = -1;
      }

      frameCounter++;
      stateElapsedMs = stateElapsedMs + GameLib.frameDeltaMs;

      try {
         // Restart looping music once its length has passed.
         Entity.updateSound();
         if (musicLoopStartMs != -1L && unleashed.port.Clock.millis() - musicLoopStartMs > musicDurationSeconds[currentSoundId] * 1000) { // PORT (clock)
            releasePrimarySound(CHANNEL_MUSIC);
            Thread.currentThread();
            unleashed.port.Clock.sleep(10L); // PORT (clock)
            playGameSound(0, currentSoundId, true);
         }
      } catch (Exception e) {
         e.printStackTrace();
      }

      if (releasedBeforeFrameMask != 0) {
         rawKeyMask = 0;
      }

      releasedBeforeFrameMask = 0;
   }

   /** Fills the 64 level sprite slots with empty sprites. */
   private static void initializeSpriteSlots() {
      int i;
      if (sprites == null) {
         sprites = new Sprite[64];

         for (i = 0; i < sprites.length; i++) {
            sprites[i] = new Sprite();
         }
      } else {
         for (i = 0; i < sprites.length; i++) {
            sprites[i] = null;
            sprites[i] = new Sprite();
         }
      }
   }

   /**
    * Frees the level: actor tables, level sprites, tile layers and actor statics, and clears
    * the score.
    */
   private static void releaseLevelResources() {
      clearActorTables();
      Sprite.clearImageCachePool1(1);
      tilesetSprites = null;
      sprites = null;
      Entity.clearLayer(Entity.MAP_LAYER_BACKGROUND);
      Entity.clearLayer(Entity.MAP_LAYER_MAIN);
      Actor.clearStaticActors();
      Player.resetPlayerStatics();
      clearActiveCameraRegion();
      elapsedTimeScore = 0;
      actorInteractionScore = 0;
      collectedItemScore = 0;
      scoredRewardPickupCount = 0;
      scoredEnemyDefeatCount = 0;
      totalStageScore = 0;
      pausePlayerMeterDrain = false;
      hudBackgroundDirty = true;
      hudValuesDirty = true;
   }

   /** Loads the title background sprite if it is not loaded. */
   private static void ensureTitleBackgroundLoaded() {
      if (titleBackgroundSprite == null) {
         GameLib.openPack("/5");
         titleBackgroundSprite = loadSpriteFromPack(1, 3, true, true);
         GameLib.closePack();
      }
   }

   /** Draws the title background, or black when it is not loaded or a menu load is running. */
   private static void drawMenuBackground() {
      if (titleBackgroundSprite != null && requestedLoadKind != LOAD_MENU) {
         drawTitleArt(1);
         return;
      } else {
         GameLib.setColor(0);
         GameLib.fillRect(0, 0, GameLib.getScreenWidth(), GameLib.getScreenHeight());
      }
   }

   /** Runs one step of LOAD_UNLOAD_LEVEL (the step number is in screenStepOrScrollY). */
   private static void unloadLevelStep() {
      AdvanceHooks.release(); // PORT (advance): the level is left
      unleashed.hdart.HdArt.leaveLevel(); // PORT (art)
      if (screenStepOrScrollY == 1) {
         levelActorData = null;
         stopLevelTask();
         levelTaskData = null;
         savedPlayerState = null;
         removedActorIdCount = 0;
         savedCameraState = null;
         return;
      } else if (screenStepOrScrollY == 2) {
         releaseLevelResources();
         return;
      } else if (screenStepOrScrollY == 3) {
         initializeSpriteSlots();
         return;
      } else {
         if (screenStepOrScrollY == 4) {
            Entity.clearLayer(Entity.MAP_LAYER_BACKGROUND);
            Entity.clearLayer(Entity.MAP_LAYER_MAIN);
            tilesetSprites = null;
         }
      }
   }

   /** Runs every level unload step at once (used before a level load). */
   private static void unloadAllLevelSteps() {
      for (screenStepOrScrollY = 0; screenStepOrScrollY <= 10; screenStepOrScrollY++) {
         unloadLevelStep();
      }

      screenStepOrScrollY = 0;
   }

   /** Tells whether a stage is a day stage with tileset 0. */
   private static boolean isBaseTilesetStageZero(int stage) {
      if ((stageTypeFlags[stage] & STAGE_TILESET_MASK) == 0 && !isWerehogStage(stage)) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Tells whether a stage is a boss stage with tileset 1 (bit 1 of the tileset index; 3 would
    * match too).
    */
   private static boolean hasStageFlag1And512(int stage) {
      if ((stageTypeFlags[stage] & 1) != 0 && isBossStage(stage)) {
          return true;
      } else {
          return false;
      }
   }

   /** Tells whether a stage is a Werehog (night) stage. */
   static boolean isWerehogStage(int stage) {
      if ((stageTypeFlags[stage] & STAGE_FLAG_WEREHOG) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Tells whether a stage uses tileset 1 (low byte of its stageTypeFlags is 1). Werehog and boss
    * stages are not excluded; loadLevelMusic tests those first.
    */
   private static boolean isTilesetStageOne(int stage) {
      if ((stageTypeFlags[stage] & STAGE_TILESET_MASK) == 1) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Tells whether a stage uses tileset 2 (low byte of its stageTypeFlags is 2). Werehog and boss
    * stages are not excluded (the Werehog stage STAGE_FLAG_WEREHOG | 2 matches); loadLevelMusic
    * tests those first.
    */
   private static boolean isTilesetStageTwo(int stage) {
      if ((stageTypeFlags[stage] & STAGE_TILESET_MASK) == 2) {
          return true;
      } else {
          return false;
      }
   }

   /** Tells whether a stage uses tileset 3. Inlined by the original's optimizer. */
   private static boolean isTilesetStageThree(int stage) {
      if ((stageTypeFlags[stage] & STAGE_TILESET_MASK) == 3) {
          return true;
      } else {
          return false;
      }
   }

   /** Tells whether a stage is a boss stage. */
   static boolean isBossStage(int stage) {
      if ((stageTypeFlags[stage] & STAGE_FLAG_BOSS) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Tells whether a stage is a boss stage with tileset 2 (bit 2 of the tileset index; 3 would
    * match too).
    */
   static boolean hasStageFlag2And512(int stage) {
      if ((stageTypeFlags[stage] & 2) != 0 && (stageTypeFlags[stage] & STAGE_FLAG_BOSS) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /** Unloads every level music track. Inlined by the original's optimizer. */
   private static void unloadLevelMusic() {
      for (int sound = 0; sound < SOUND_COUNT; sound++) {
         if (sound == MUSIC_TILESET0 || sound == MUSIC_WEREHOG || sound == MUSIC_BOSS_TILESET1 || sound == MUSIC_BOSS_TILESET2 || sound == MUSIC_TILESET1 || sound == MUSIC_TILESET2 || sound == SOUND_NONE) {
            try {
               Entity.unloadSound(sound);
            } catch (Exception e) {
               e.printStackTrace();
            }
         }
      }
   }

   /**
    * Loads the current stage's music track from the open sound pack. Inlined by the original's
    * optimizer.
    */
   private static void loadLevelMusic() {
      try {
         if (isBaseTilesetStageZero(levelIndex)) {
            Entity.loadSound("/3", MUSIC_TILESET0);
         } else if (isWerehogStage(levelIndex)) {
            Entity.loadSound("/3", MUSIC_WEREHOG);
         } else if (hasStageFlag1And512(levelIndex)) {
            Entity.loadSound("/3", MUSIC_BOSS_TILESET1);
         } else if (hasStageFlag2And512(levelIndex)) {
            Entity.loadSound("/3", MUSIC_BOSS_TILESET2);
         } else if (isTilesetStageOne(levelIndex)) {
            Entity.loadSound("/3", MUSIC_TILESET1);
         } else if (isTilesetStageTwo(levelIndex)) {
            Entity.loadSound("/3", MUSIC_TILESET2);
         }
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /**
    * Runs one step of LOAD_LEVEL (the step number, 0 to 99, is in screenStepOrScrollY). Steps
    * without
    * a case do nothing. Order: sprite slots (1), music (2), level pack: actors, paths and tasks
    * (7 to 12), sprite pack: one sprite per step (13, 20 to 84), tileset pack (87 to 91), level
    * pack:
    * tile layers and collision (92 to 95), then the camera, checkpoint and HUD (98, 99).
    */
   private void loadLevelStep() {
      if (screenStepOrScrollY == 1) {
         initializeSpriteSlots();
         requiredSpriteMask = 34361835528L;
         // PORT (extras): with unlock-all on, playing a stage beyond the real progress doesn't record it
         // PORT (stages125): nor does playing a 240x320 stage
         if (!timeTrialMode && highestUnlockedLevel < levelIndex && !unleashed.port.Extras.unlockAllStages
            && !unleashed.stages125.Stages125.playing(levelIndex)) {
            highestUnlockedLevel = levelIndex;
         }

         saveProgressRecord();
         Sprite.clearImageCachePool1(1);
         if (isWerehogStage(levelIndex)) {
            Sprite.createImageCachePool(Sprite.CACHE_POOL_SPRITES, 25);
            return;
         } else {
            Sprite.createImageCachePool(Sprite.CACHE_POOL_SPRITES, 50);
            return;
         }
      } else if (screenStepOrScrollY == 2) {
         GameLib.openPack("/3");
         unloadLevelMusic();
         loadLevelMusic();
         GameLib.closePack();
         return;
      } else if (screenStepOrScrollY == 7) {
         loadStatusText = "OPEN Level PACK --";
         GameLib.openPack("/" + (levelPackBaseId + levelIndex));
         Actor.pathCount = 0;
         return;
      } else if (screenStepOrScrollY == 10) {
         unleashed.hdart.MapObjects.resetParallaxAnchor(); // PORT (BACKGROUND SCROLL): anchored at this stage's start
         parseLevelActorData(levelActorData = GameLib.readPackEntry(LEVEL_ENTRY_ACTORS));
         buildPathSegments();
         return;
      } else if (screenStepOrScrollY == 11) {
         levelTaskData = GameLib.readPackEntry(LEVEL_ENTRY_TASKS);
         requiredSpriteMask |= unleashed.stages125.Stages125.taskSprites(levelTaskData); // PORT (stages125): 0 unless a 240x320 stage is played
         return;
      } else if (screenStepOrScrollY == 12) {
         loadStatusText = "CLOSE Level PACK --";
         GameLib.closePack();
         return;
      } else if (screenStepOrScrollY == 13) {
         loadStatusText = "OPEN SPRITES PACK --";
         GameLib.openPack("/7");
         spriteLoadIndex = 0;
         return;
      } else if (screenStepOrScrollY >= 20 && screenStepOrScrollY < 84) {
         loadStatusText = "SPRITES --" + spriteLoadIndex;
         if ((requiredSpriteMask & 1L << spriteLoadIndex) != 0L && spriteLoadIndex < 42) {
            if (spriteLoadIndex == 0 || spriteLoadIndex == 6 || spriteLoadIndex == 4 || spriteLoadIndex == 7 || spriteLoadIndex == 19) {
               sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 1, true, true);
            } else if (spriteLoadIndex == 12) {
               sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 3, true, true);
            } else if (spriteLoadIndex == 14) {
               sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 15, true, true);
            } else if (spriteLoadIndex == 13) {
               sprites[spriteLoadIndex] = loadSpriteFromPack(sprites[spriteLoadIndex], spriteLoadIndex, 1, false, false);
            } else if (spriteLoadIndex != 24) {
               if (spriteLoadIndex == 1
                  || spriteLoadIndex == 11
                  || spriteLoadIndex == 23
                  || spriteLoadIndex == 31
                  || spriteLoadIndex == 32
                  || spriteLoadIndex == 33) {
                  sprites[spriteLoadIndex] = loadSpriteFromPackInto(
                     sprites[spriteLoadIndex], spriteLoadIndex, isWerehogStage(levelIndex) ? 2 : 1, false, false
                  );
                  sprites[spriteLoadIndex].setPalette(isWerehogStage(levelIndex) ? 1 : 0);
               } else if (spriteLoadIndex == 4) {
                  if (isWerehogStage(levelIndex)) {
                     sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 1, false, false);
                  } else {
                     sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 1, false, false);
                  }
               } else if (spriteLoadIndex == 15) {
                  sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 3, false, false);
               } else {
                  sprites[spriteLoadIndex] = loadSpriteFromPackInto(sprites[spriteLoadIndex], spriteLoadIndex, 1, false, false);
               }
            }
         } else {
            sprites[spriteLoadIndex] = null;
         }

         if (spriteLoadIndex == 22 && sprites[spriteLoadIndex] != null) {
            sprites[spriteLoadIndex].keyHintDigits = true; // PORT (BUTTON PROMPTS): the trick signs' key numbers
         }

         spriteLoadIndex++;
         return;
      } else if (screenStepOrScrollY == 84) {
         loadStatusText = "CLOSE SPRITES PACK --";
         GameLib.closePack();
         return;
      } else if (screenStepOrScrollY == 98) {
         updateFollowCamera(true);
         pausePlayerMeterDrain = false;
         hudBackgroundDirty = true;
         hudValuesDirty = true;
         taskDialogVisible = false;
         letterboxState = 0;
         sortActorParamsByX(0);
         return;
      } else if (screenStepOrScrollY == 99) {
         cameraLeadX = 0;
         Actor.stages125InPillar = false; // PORT (stages125): only ever set on a 240x320 stage
         stages125ClockStopped = false; // PORT (stages125)
         levelElapsedMs = 0L;
         Player.clearInputBlock();
         saveCheckpointState();
         levelDrawWarmupCounter = 0;
         return;
      } else if (screenStepOrScrollY == 87) {
         (tilesetSprites = new Sprite[2])[Entity.MAP_LAYER_MAIN] = new Sprite();
         tilesetSprites[Entity.MAP_LAYER_BACKGROUND] = new Sprite();
         return;
      } else if (screenStepOrScrollY == 88) {
         loadStatusText = "Open TileSet PACK --";
         int stage = levelIndex;
         int tileset = stageTypeFlags[stage] & STAGE_TILESET_MASK;
         GameLib.openPack("/" + (tilesetPackBaseId + tileset));
         return;
      } else {
         if (screenStepOrScrollY != 89) {
            if (screenStepOrScrollY == 90) {
               tilesetSprites[Entity.MAP_LAYER_MAIN] = loadSpriteFromPack(1, isWerehogStage(levelIndex) ? 2 : 1, true, true);
               tilesetSprites[Entity.MAP_LAYER_MAIN].setPalette(isWerehogStage(levelIndex) ? 1 : 0);
               tilesetSprites[Entity.MAP_LAYER_BACKGROUND] = loadSpriteFromPack(0, isWerehogStage(levelIndex) ? 2 : 1, true, true);
               tilesetSprites[Entity.MAP_LAYER_BACKGROUND].setPalette(isWerehogStage(levelIndex) ? 1 : 0);
               return;
            }

            if (screenStepOrScrollY == 91) {
               loadStatusText = "Close TileSet PACK --";
               GameLib.closePack();
               return;
            }

            if (screenStepOrScrollY == 92) {
               loadStatusText = "OPEN Level PACK --";
               GameLib.openPack("/" + (levelPackBaseId + levelIndex));
               return;
            }

            if (screenStepOrScrollY == 93) {
               viewWidth = GameLib.getScreenWidth();
               viewHeight = GameLib.getScreenHeight() - 32;
               viewOffsetY = 16;
               tileLayerEntities = new Entity[3];
               Entity.initTilemap(viewWidth, viewHeight, 16, 16);
               // layerEntryPayloads[i] holds level pack entry i (LEVEL_ENTRY_BACKGROUND_HEADER to LEVEL_ENTRY_MAIN_FLAGS).
               (layerEntryPayloads = new byte[6][])[LEVEL_ENTRY_BACKGROUND_HEADER] = GameLib.readPackEntry(LEVEL_ENTRY_BACKGROUND_HEADER);
               layerEntryPayloads[LEVEL_ENTRY_BACKGROUND_TILES] = GameLib.readPackEntry(LEVEL_ENTRY_BACKGROUND_TILES);
               layerEntryPayloads[LEVEL_ENTRY_BACKGROUND_FLAGS] = GameLib.readPackEntry(LEVEL_ENTRY_BACKGROUND_FLAGS);
               layerEntryPayloads[LEVEL_ENTRY_MAIN_HEADER] = GameLib.readPackEntry(LEVEL_ENTRY_MAIN_HEADER);
               layerEntryPayloads[LEVEL_ENTRY_MAIN_TILES] = GameLib.readPackEntry(LEVEL_ENTRY_MAIN_TILES);
               layerEntryPayloads[LEVEL_ENTRY_MAIN_FLAGS] = GameLib.readPackEntry(LEVEL_ENTRY_MAIN_FLAGS);
               collisionTileData = GameLib.readPackEntry(LEVEL_ENTRY_COLLISION);
               return;
            }

            if (screenStepOrScrollY == 94) {
               GameLib.closePack();
               GameLib.gc();
               return;
            }

            if (screenStepOrScrollY == 95) {
               tileLayerEntities[Entity.MAP_LAYER_BACKGROUND] = new Entity();
               Entity.loadLayer(
                  Entity.MAP_LAYER_BACKGROUND,
                  layerEntryPayloads[LEVEL_ENTRY_BACKGROUND_HEADER],
                  layerEntryPayloads[LEVEL_ENTRY_BACKGROUND_TILES],
                  layerEntryPayloads[LEVEL_ENTRY_BACKGROUND_FLAGS],
                  tilesetSprites[Entity.MAP_LAYER_BACKGROUND],
                  0, 16, 1, 1
               );
               Entity.setLayerScroll(Entity.MAP_LAYER_BACKGROUND, 0, 0);
               tileLayerEntities[Entity.MAP_LAYER_MAIN] = new Entity();
               Entity.loadLayer(
                  Entity.MAP_LAYER_MAIN,
                  layerEntryPayloads[LEVEL_ENTRY_MAIN_HEADER],
                  layerEntryPayloads[LEVEL_ENTRY_MAIN_TILES],
                  layerEntryPayloads[LEVEL_ENTRY_MAIN_FLAGS],
                  tilesetSprites[Entity.MAP_LAYER_MAIN],
                  0, 16, 0, 0
               );
               Entity.setLayerScroll(Entity.MAP_LAYER_MAIN, 0, 0);
               mapWidthTiles = Entity.getLayerWidth(Entity.MAP_LAYER_MAIN) / 16;
               layerHeightTiles = Entity.getLayerHeight(Entity.MAP_LAYER_MAIN) / 16;
               cameraMaxX = (mapWidthTiles << 4) - viewWidth;
               cameraMaxY = (layerHeightTiles << 4) - viewHeight;
               stages125ForgetCameraBounds(15); // PORT (stages125)
               layerEntryPayloads = null;
               return;
            }

            if (screenStepOrScrollY == 97) {
               loadStatusText = "CLOSE Level PACK --";
               return;
            }

            loadStatusText = "load Idle";
         }
      }
   }

   /** Adds an actor to the level actor list (at most 40). */
   static void addLevelActor(Actor actor) {
      if (levelActorCount < actorPool.length) {
         levelActors[levelActorCount] = actor;
         usedActorSlot[actor.poolIndex] = (byte)levelActorCount;
         levelActorCount++;
         return;
      } else {
         System.out.println("Actors number overstep MAX_LEVEL_ACTOR!");
      }
   }

   /** Adds an actor to this frame's update list (at most 29). */
   private static void addActiveActor(Actor actor) {
      if (activeActorCount < activeActors.length - 1) {
         activeActors[activeActorCount] = actor;
         activeActorCount++;
         return;
      } else {
         System.out.println("Active Actors number overstep MAX_ACTIVE_ACTOR!");
      }
   }

   /**
    * Removes an actor for good: remembers its id, marks its record RECORD_REMOVED so it is not
    * created
    * again, removes it from the level list and frees a dynamic record. Called when an enemy is
    * destroyed or an item collected.
    */
   static void removeActorPermanently(Actor actor) {
      if (actor == null) {
         return;
      }
      if (actor.uniqueId != -1 && removedActorIdCount < removedActorIds.length) {
         removedActorIds[removedActorIdCount++] = (short)actor.uniqueId;
      }

      short[][] records = levelActorParams;
      if (actor.uniqueId > DYNAMIC_ID_BASE) {
         records = dynamicActorParams;
      }

      actor.drawFlags |= DRAW_FLAG_REMOVED;
      if (actor.dynamicSlot != -1 && records[actor.dynamicSlot] != null) {
         records[actor.dynamicSlot][REC_FLAGS] |= RECORD_REMOVED;
      }

      removeLevelActor(actor);
      if (actor.uniqueId > DYNAMIC_ID_BASE) {
         if (actor.dynamicSlot != -1) {
            records[actor.dynamicSlot] = null;
         }

         dynamicActorCount--;
      }

      if (actor.type == 40 && actor.state == 1 && activeCameraRegionActor == actor) {
         activeCameraRegionActor.state = 0;
         activeCameraRegionActor = null;
         actor.resetCameraBounds();
      }
   }

   /**
    * Removes an actor from the level list and frees its pool slot. Its record loses
    * RECORD_SPAWNED, so
    * the actor is created again when the player comes back near it.
    */
   private static void removeLevelActor(Actor actor) {
      if (actor == null) {
         return;
      }
      short[][] records = levelActorParams;
      if (actor.uniqueId > DYNAMIC_ID_BASE) {
         records = dynamicActorParams;
      }

      byte listIndex;
      if ((listIndex = usedActorSlot[actor.poolIndex]) < 0) {
         return;
      }
      levelActors[listIndex] = levelActors[levelActorCount - 1];
      if (actor.dynamicSlot != -1 && records[actor.dynamicSlot] != null) {
         records[actor.dynamicSlot][REC_FLAGS] &= ~RECORD_SPAWNED;
      }

      usedActorSlot[levelActors[listIndex].poolIndex] = listIndex;
      usedActorSlot[actor.poolIndex] = -1;
      levelActors[levelActorCount - 1] = null;
      levelActorCount--;
      if (actor == Actor.bossActor) {
         Actor.bossActor = null;
      }

      if (actor == Actor.bossAuxiliaryActor) {
         Actor.bossAuxiliaryActor = null;
      }
   }

   /**
    * Removes the level actors that are more than a screen width (plus 16 pixels) away from the
    * player
    * horizontally, except the boss, camera regions and other actors that must stay.
    */
   private static void cullDistantActors() {
      int count = levelActorCount;

      for (int i = 0; i < count; i++) {
         if (i >= levelActorCount) {
            levelActors[i] = null;
         } else {
            Actor actor;
            if ((actor = levelActors[i]) == null) {
               System.out.println(" error ");
            }

            if (actor != activeCameraRegionActor
               && actor != Actor.bossActor
               && actor != Actor.bossAuxiliaryActor
               && actor != Actor.playerLinkActor
               && actor != Actor.encounterZoneActor
               && actor.type != 60
               && actor.type != 58
               && actor.type != 55
               && actor.type != 59
               && actor.type != 1073741824
               && actor.type != 49
               && (actor.type != 37 || actor.params[Actor.TRIGGER_ACTION] != 3)
               && (actor.type != 65543 || actor.params[Actor.COLLECTIBLE_SCATTERED] != 1)
               && (actor.type != 45 || actor.stateFrameCounter <= 0)
               && !(actor.type == 43 && unleashed.stages125.Stages125.current() >= 0) // PORT (stages125): a dragon pillar stays
               && !(actor.type == 42 && unleashed.stages125.Stages125.scalesPlayer())) { // PORT (stages125): and a swing (see parseLevelActorData)
               if (Actor.bossSpawnedHazards != null) {
                  boolean isSpawnedType58 = false;

                  for (int j = 0; j < Actor.bossSpawnedHazards.length; j++) {
                     if (actor == Actor.bossSpawnedHazards[j]) {
                        isSpawnedType58 = true;
                        break;
                     }
                  }

                  if (isSpawnedType58) {
                     continue;
                  }
               }

               int actorX = actor.xFixed;
               int reach = spawnReachX();
               if (Actor.player.xFixed - actorX > reach + 16 << 8 || Actor.player.xFixed - actorX < -(reach + 16 << 8)) {
                  stages125KeepActor(actor); // PORT (stages125)
                  removeLevelActor(actor);
               }
            }
         }
      }
   }

   /**
    * Reads the level's actor records (level pack entry 8) into levelActorParams and creates the
    * actor
    * pool. Each record is a count byte and that many little-endian shorts, stored from index 2
    * (index
    * 0 holds the RECORD_ flags, 1 the unique id). The player and path records are spawned at once,
    * camera regions go to regionActorParams, and repeated items (kind 6) are expanded into copies.
    */
   private static void parseLevelActorData(byte[] data) {
      stages125ForgetActors(); // PORT (stages125)
      stages125LeadX = 0;
      try {
         // Widescreen: the actor lists grow with the view (more actors are in it at once).
         // PORT (stages125, docs/STAGES125.md): a 240x320 stage keeps more actors about (its build makes every
         // actor at load and updates up to 399 at once; with the 176x220 game's 40 pooled actors the rainbow
         // rings before Chun-Nan act 3's goal are not made). The pool stays under 128 (pool slots are bytes).
         levelActors = new Actor[unleashed.stages125.Stages125.current() >= 0 ? Math.max(scaleToWidth(50), 240) : scaleToWidth(50)];
         actorPool = new Actor[stages125Capacity(scaleToWidth(40))];
         usedActorSlot = new byte[stages125Capacity(scaleToWidth(40))];
         activeActors = new Actor[stages125Capacity(scaleToWidth(30))];
         actorDrawList = new Actor[stages125Capacity(scaleToWidth(25))];
         regionActorParams = new short[10][];

         for (int i = 0; i < actorPool.length; i++) {
            if (i == 0) {
               actorPool[i] = new Player();
            } else {
               actorPool[i] = new Actor();
            }

            usedActorSlot[i] = -1;
         }

         levelRegionRects = new int[regionRectCapacity][];
         // PORT (stages125): a 240x320 stage may have more records (360 otherwise, as the original)
         levelActorParams = new short[unleashed.stages125.Stages125.recordCapacity(data, 360)][];
         savedActorRemovedFlags = new byte[levelActorParams.length];
         dynamicActorParams = new short[30][];
         levelRegionRectCount = 0;
         nextDynamicActorId = 0;
         levelActorCount = 0;
         levelActorParamCount = 0;
         dynamicActorCount = 0;
         Actor.updatedDynamicSlot = -1;
         short pos = 0;
         rawPathSegmentRecords = null;
         rawPathSegmentCount = 0;

         int valueCount;
         short[] record;
         short kind;
         while (pos < data.length) {
            record = new short[(valueCount = data[pos++] & 255) + 2];

            for (int j = 2; j < valueCount + 2; j++) {
               record[j] = (short)(data[pos++] & 255 | (data[pos++] & 255) << 8);
            }

            record[REC_UNIQUE_ID] = (short)(nextDynamicActorId++);
            record[REC_FLAGS] = 0;
            if (record[REC_KIND] != RECORD_KIND_CAMERA_REGION) {
               levelActorParams[levelActorParamCount++] = record;
            }

            if ((kind = record[REC_KIND]) == RECORD_KIND_PLAYER_WEREHOG || kind == RECORD_KIND_PLAYER) {
               spawnLevelActor(record);
            } else if (kind == 107 && unleashed.stages125.Stages125.playing(levelIndex)) {
               // PORT (stages125): the 3D dragon pillar is there from the start (its box is far taller than the view)
               spawnLevelActor(record);
            } else if (kind == 10 && unleashed.stages125.Stages125.scalesPlayer()) {
               // PORT (stages125): the 240x320 build makes its swings at load and swings them every update from
               // the end of the opening task (measured on its jar: all of Chun-Nan act 3's swings in step)
               spawnLevelActor(record);
            } else if (kind == RECORD_KIND_PLAYER_LINK) {
               spawnLevelActor(record);
               record[REC_UNIQUE_ID] = -1;
            } else if (kind == RECORD_KIND_PATH_HEADER || kind == RECORD_KIND_PATH_POINT || kind == RECORD_KIND_WATER_REGION) {
               record[REC_FLAGS] |= RECORD_REMOVED;
               spawnLevelActor(record);
               record[REC_UNIQUE_ID] = -1;
            } else if (kind == RECORD_KIND_CAMERA_REGION) {
               regionActorParams[regionActorCount++] = record;
            } else if (kind == RECORD_KIND_ENCOUNTER_ZONE) {
               record[REC_X] += (record[REC_ZONE_BOX_X] + record[REC_ZONE_WIDTH]) / 2;
               record[REC_Y] += (record[REC_ZONE_BOX_Y] + record[REC_ZONE_HEIGHT]) / 2;
               requiredSpriteMask |= 1L << kind;
            } else {
               if (kind == RECORD_KIND_ITEM && record.length > 7 && record[REC_ITEM_COPY_COUNT] > 0) {
                  int sourceIndex = levelActorParamCount - 1;
                  short copyCount = record[REC_ITEM_COPY_COUNT];
                  record[REC_ITEM_COPY_COUNT] = 0;

                  for (int copy = 0; copy < copyCount; copy++) {
                     short[] copyRecord = new short[record.length];
                     short baseX = record[REC_X];
                     short baseY = record[REC_Y];
                     short stepX = record[REC_ITEM_COPY_STEP_X];
                     short stepY = record[REC_ITEM_COPY_STEP_Y];
                     System.arraycopy(record, 0, copyRecord, 0, copyRecord.length);
                     copyRecord[REC_X] = (short)(baseX + (copy + 1) * stepX);
                     copyRecord[REC_Y] = (short)(baseY + (copy + 1) * stepY);
                     copyRecord[REC_UNIQUE_ID] = (short)(nextDynamicActorId++);
                     levelActorParams[levelActorParamCount++] = copyRecord;
                  }

                  levelActorParams[sourceIndex][REC_ITEM_COPY_COUNT] = 0;
               }

               if (kind < 64) {
                  requiredSpriteMask |= 1L << kind;
               }
            }
         }
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /** Returns a free actor pool slot, or -1 (printing the pool) if none is free. */
   static byte findFreeActorSlot() {
      for (byte slot = 0; slot < usedActorSlot.length; slot++) {
         if (usedActorSlot[slot] == -1) {
            return slot;
         }
      }

      System.out.println(" get available act error ");

      for (int i = 0; i < usedActorSlot.length; i++) {
         System.out
            .println(
               " used_actor ["
                  + i
                  + "]= "
                  + usedActorSlot[i]
                  + "  actor_pool["
                  + usedActorSlot[i]
                  + "].type = "
                  + actorPool[usedActorSlot[i]].type
                  + " id "
                  + actorPool[usedActorSlot[i]].actorId
            );
      }

      return -1;
   }

   /**
    * Creates the actor described by a level record (kind, id, x, y, activation flags, then the
    * kind's
    * parameters) and marks the record RECORD_SPAWNED. Path and region records are stored
    * instead and
    * return null. {@code dynamicSlot} is the record's index in its table, or -1.
    */
   private static Actor instantiateLevelActor(int dynamicSlot, short[] record) {
      record[REC_FLAGS] |= RECORD_SPAWNED;
      int pos = 2;
      short kind = record[pos++];
      int actorId = record[pos++];
      short x = record[pos++];
      short y = record[pos++];
      short activationFlags = record[pos++];
      short[] actorParams = new short[record.length - 5 - 2];

      for (int i = 0; i < actorParams.length; i++) {
         actorParams[i] = record[pos++];
      }

      Actor actor = null;
      if (kind == RECORD_KIND_CAMERA_REGION && dynamicSlot != -1) {
         record[REC_FLAGS] &= ~RECORD_SPAWNED;
         return null;
      } else {
         if ((record[REC_FLAGS] & RECORD_REMOVED) == 0) {
            byte poolSlot = findFreeActorSlot();
            if (kind == RECORD_KIND_PLAYER_WEREHOG || kind == RECORD_KIND_PLAYER) {
               poolSlot = 0;
            }

            if (poolSlot != -1) {
               (actor = actorPool[poolSlot]).resetActor();
               actor.poolIndex = poolSlot;
               actor.dynamicSlot = (short)dynamicSlot;
               actor.uniqueId = record[REC_UNIQUE_ID];
            }
         }

         if (actor == null && (record[REC_FLAGS] & RECORD_REMOVED) == 0) {
            System.out.println(" error no available actor");
            actor = new Actor();
         }

         // Record kind -> Actor runtime type (see docs/objects.md); kinds without a case create nothing.
         switch (kind) {
            case RECORD_KIND_PLAYER:
            case RECORD_KIND_PLAYER_WEREHOG:
               (Actor.player = (Player)actor).initPlayer(196608, x, y, actorParams[Actor.LP_FACING] != 0, kind);
               break;
            // Path records: the activation word holds the path flags (header) or segment flags (vertex).
            case RECORD_KIND_PATH_HEADER:
               addRawPathSegment(new int[]{actorId, 0, activationFlags & '\uffff', x, y, actorParams[PATH_RECORD_NEXT_ID]});
               return null;
            case RECORD_KIND_PATH_POINT:
               addRawPathSegment(new int[]{actorId, 1, activationFlags & '\uffff', x, y, actorParams[PATH_RECORD_NEXT_ID]});
               return null;
            case 102:
               Actor.initActor(actor, 37, -1, x, y, actorParams);
               break;
            case 103:
               Actor.initActor(actor, 38, -1, x, y, actorParams);
               break;
            case 104:
               Actor.initActor(actor, 39, -1, x, y, actorParams);
               break;
            case 1:
            case 37:
               Actor.initActor(actor, 65537, kind, x, y, actorParams);
               break;
            case RECORD_KIND_WATER_REGION:
               levelRegionRects[levelRegionRectCount] = new int[4];
               levelRegionRects[levelRegionRectCount][Entity.BOX_LEFT] = (x + 8) / 16 << 4 << 8;
               levelRegionRects[levelRegionRectCount][Entity.BOX_TOP] = (y + 8) / 16 << 4 << 8;
               levelRegionRects[levelRegionRectCount][Entity.BOX_RIGHT] = (x + actorParams[WATER_REGION_WIDTH] + 8) / 16 << 4 << 8;
               levelRegionRects[levelRegionRectCount][Entity.BOX_BOTTOM] = (y + actorParams[WATER_REGION_HEIGHT] + 8) / 16 << 4 << 8;
               levelRegionRectCount++;
               return null;
            case RECORD_KIND_CAMERA_REGION:
               Actor.initActor(actor, 40, kind, x, y, actorParams);

               break;
            case 40:
               Actor.initActor(actor, Integer.MIN_VALUE, kind, x, y, actorParams);
               actor.flags |= 270336;
               break;
            case 4:
               Actor.initActor(actor, 65542, kind, x, y, actorParams);
               break;
            case 39:
               Actor.initActor(actor, 65548, kind, x, y, actorParams);
               break;
            case 38:
               Actor.initActor(actor, 65545, kind, x, y, actorParams);
               break;
            case RECORD_KIND_ITEM:
               Actor.initActor(actor, 65543, kind, x, y, actorParams);
               if (actor.params[Actor.COLLECTIBLE_COPY_COUNT] > 0) {
                  for (int copy = 0; copy < actor.params[Actor.COLLECTIBLE_COPY_COUNT]; copy++) {
                     short[] copyParams;
                     (copyParams = new short[6])[Actor.LP_FACING] = (short)(actor.drawFlags & 1);
                     copyParams[Actor.LP_VARIANT] = (short)actor.params[Actor.COLLECTIBLE_VARIANT];
                     copyParams[Actor.LP_LAYER] = actor.layer;
                     Actor copyActor;
                     (copyActor = Actor.createDynamicActor(
                           65543, 6, (actor.xFixed >> 8) + (copy + 1) * actor.params[Actor.COLLECTIBLE_COPY_STEP_X], (actor.yFixed >> 8) + (copy + 1) * actor.params[Actor.COLLECTIBLE_COPY_STEP_Y], copyParams
                        ))
                        .drawFlags = actor.drawFlags;
                     copyActor.setActivationFlags(activationFlags);
                  }

                  levelActorParams[actor.dynamicSlot][REC_ITEM_COPY_COUNT] = 0;
               }
               break;
            case 11:
               if (actorParams[Actor.LP_VARIANT] == 20 || actorParams[Actor.LP_VARIANT] == 21) {
                  Actor.initActor(actor, Integer.MIN_VALUE, kind, x, y, actorParams);
                  actor.flags |= 270336;
               } else {
                  Actor.initActor(actor, 65538, kind, x, y, actorParams);
                  actor.flags |= 495;
               }
               break;
            case 5:
            case 7:
            case 8:
            case 15:
            case 16:
            case 18:
            case 22:
            case 23:
            case 24:
            case 32:
            case 33:
               if (kind == 7 && actorParams[Actor.LP_VARIANT] == 3) {
                  Actor.initActor(actor, 52, kind, x, y, actorParams);
               } else {
                  Actor.initActor(actor, Integer.MIN_VALUE, kind, x, y, actorParams);
               }

               if (kind == 5 && actorParams[Actor.LP_VARIANT] == 2) {
                  actor.flags |= 524704;
               }
               break;
            case 36:
               Actor.initActor(actor, Integer.MIN_VALUE, kind, x, y, actorParams);
               actor.flags |= 524704;
               break;
            case 9:
               Actor.initActor(actor, 41, kind, x, y, actorParams);
               break;
            case 10:
               Actor.initActor(actor, 42, kind, x, y, actorParams);
               break;
            case 12:
               Actor.initActor(actor, 44, kind, x, y, actorParams);
               break;
            case 13:
               Actor.initActor(actor, 45, kind, x, y, actorParams);
               break;
            case RECORD_KIND_PLAYER_LINK:
               Actor.initActor(actor, 65547, kind, x, y, actorParams);
               break;
            case RECORD_KIND_ENCOUNTER_ZONE:
               Actor.initActor(actor, 48, kind, x, y, actorParams);
               break;
            case 25:
               Actor.initActor(actor, 50, kind, x, y, actorParams);
               break;
            case 27:
               Actor.initActor(actor, 53, kind, x, y, actorParams);
               actor.flags |= 480;
               break;
            case 28:
               Actor.initActor(actor, 54, kind, x, y, actorParams);
               break;
            case 34:
               Actor.initActor(actor, 62, kind, x, y, actorParams);
               break;
            case 31:
               Actor.initActor(actor, 56, kind, x, y, actorParams);
               break;
            case 14:
               Actor.bossActor = Actor.initActor(actor, 65539, kind, x, y, actorParams);
               break;
            case 30:
               if (actorParams[Actor.LP_VARIANT] == 25) {
                  Actor.initActor(actor, 61, kind, x, y, actorParams);
               } else {
                  (Actor.bossActor = Actor.initActor(actor, 55, kind, x, y, actorParams)).createBossAuxiliaryActor();
               }
               break;
            case 26:
               Actor.initActor(actor, 51, kind, x, y, actorParams);
               break;
            case 2:
            case 3:
            case 21:
            case 29:
            case 35:
            case 41:
            case 42:
            case 43:
            case 44:
            case 45:
            case 46:
            case 47:
            case 48:
            case 49:
            case 50:
            case 51:
            case 52:
            case 53:
            case 54:
            case 55:
            case 56:
            case 57:
            case 58:
            case 59:
            case 60:
            case 61:
            case 62:
            case 63:
            case 64:
            case 65:
            case 66:
            case 67:
            case 68:
            case 69:
            case 70:
            case 71:
            case 72:
            case 73:
            case 74:
            case 75:
            case 76:
            case 77:
            case 78:
            case 79:
            case 80:
            case 81:
            case 82:
            case 83:
            case 84:
            case 85:
            case 86:
            case 87:
            case 88:
            case 89:
            case 90:
            case 91:
            case 92:
            case 93:
            case 94:
            case 95:
            case 96:
            case 97:
            case 98:
            case 99:
            default:
               // PORT (stages125): the 240x320 build's 3D dragon pillar (record kind 107) as type 43, only on its stages
               if (kind == 107 && unleashed.stages125.Stages125.playing(levelIndex) && actor != null) {
                  Actor.initActor(actor, 43, -1, x, y, actorParams);
                  break;
               }
               return null;
         }

         actor.setActivationFlags(activationFlags);
         actor.actorId = (short)actorId;
         assignActorSprite(kind, actor);
         if (unleashed.stages125.Stages125.playing(levelIndex)) {
            // PORT (stages125): the actor (and the player's start) at the exact 4/5 of its 240x320 place (records hold whole game pixels)
            if (actor.xFixed == x << 8) {
               actor.xFixed = unleashed.stages125.Stages125.actorPointFixed(actorId, x, false);
               int jx = unleashed.stages125.Stages125.actorJarPoint(actorId, x, false);
               if (jx != Integer.MIN_VALUE) {
                  actor.s125JarX = jx; // and its exact 240x320 place (drawn at its whole pixel there)
                  actor.s125SeenX = actor.xFixed;
               }
            }
            if (actor.yFixed == y << 8) {
               actor.yFixed = unleashed.stages125.Stages125.actorPointFixed(actorId, y, true);
               int jy = unleashed.stages125.Stages125.actorJarPoint(actorId, y, true);
               if (jy != Integer.MIN_VALUE) {
                  actor.s125JarY = jy;
                  actor.s125SeenY = actor.yFixed;
               }
            }
         }
         int[] patrol = actor.type == 65542 && actor.params != null && actor.params.length > 7 ? unleashed.stages125.Stages125.enemyRectFixed(actorId) : null;
         if (patrol != null) {
            // PORT (stages125): an enemy's patrol rectangle exact as the 240x320 build has it (its 60 px inset)
            System.arraycopy(patrol, 0, actor.params, 0, 4);
            boolean wide = patrol[Entity.BOX_LEFT] + 12288 < patrol[Entity.BOX_RIGHT] - 12288;
            actor.params[Actor.ENEMY_PATROL_LEFT] = wide ? patrol[Entity.BOX_LEFT] + 12288 : patrol[Entity.BOX_LEFT];
            actor.params[Actor.ENEMY_PATROL_RIGHT] = wide ? patrol[Entity.BOX_RIGHT] - 12288 : patrol[Entity.BOX_RIGHT];
            actor.params[Actor.ENEMY_HOME_Y] = actor.yFixed;
         }
         stages125RestoreActor(record, actor); // PORT (stages125)
         return actor;
      }
   }

   /**
    * Gives the actor the sprite slot of its level record's kind (not its runtime Actor.type,
    * which differs for many kinds) and marks that sprite as needed; does nothing if recordKind is
    * not below sprites.length. Inlined by the original's optimizer.
    */
   private static void assignActorSprite(int recordKind, Actor actor) {
      if (recordKind < sprites.length) {
         actor.sprite = sprites[recordKind];
         requiredSpriteMask |= 1L << recordKind;
      }
   }

   /** Sorts the level records by x, so scanLevelActors can binary-search them. */
   private static void sortActorParamsByX(int unused) {
      for (int i = 0; i < levelActorParamCount - 1; i++) {
         for (int j = i; j < levelActorParamCount; j++) {
            if (levelActorParams[i][REC_X] > levelActorParams[j][REC_X]) {
               short[] swap = levelActorParams[i];
               levelActorParams[i] = levelActorParams[j];
               levelActorParams[j] = swap;
            }
         }
      }
   }

   /** Returns the 2-bit collision code of a tile (4 tiles per byte); outside the map, 1 (solid). */
   static int getCollisionTileCode(int tileX, int tileY) {
      if (tileX < 0 || tileX >= mapWidthTiles || tileY < 0 || tileY >= layerHeightTiles) {
         return 1;
      }
      int tileIndex = tileX + tileY * mapWidthTiles;

      try {
         int shift = tileIndex % 4 << 1;
         return (collisionTileData[tileIndex / 4] & 3 << shift) >> shift;
      } catch (Exception e) {
         e.printStackTrace();
         return 0;
      }
   }

   /**
    * Inserts an actor into a list at an index, shifting the next {@code count - index} entries
    * down.
    */
   private static void insertActorIntoList(Actor[] list, Actor actor, int index, int count) {
      if (index >= 0 && index < list.length) {
         for (int i = count; i > index; i--) {
            list[i] = list[i - 1];
         }

         list[index] = actor;
      }
   }

   /** Returns the level actor with the given actor id (from its record), or null. */
   public static Actor findLevelActorById(int actorId) {
      if (actorId < 0) {
         return null;
      } else {
         for (int i = 0; i < levelActorCount; i++) {
            Actor actor;
            if ((actor = levelActors[i]) != null && actor.actorId == actorId) {
               return actor;
            }
         }

         return null;
      }
   }

   /** Inserts an actor into this frame's draw list, ordered by layer, then by x (at most 24). */
   private static void insertActorInDrawOrder(Actor actor) {
      if (actorDrawCount >= actorDrawList.length - 1) {
         System.out.println("out of index: s_actorDrawList!");
         return;
      } else {
         for (int i = 0; i < actorDrawCount; i++) {
            if (isDrawnBefore(actor, actorDrawList[i])) {
               insertActorIntoList(actorDrawList, actor, i, actorDrawCount);
               actorDrawCount++;
               return;
            }
         }

         insertActorIntoList(actorDrawList, actor, actorDrawCount, actorDrawCount);
         actorDrawCount++;
      }
   }

   /**
    * Whether the actor belongs in front of the listed one in draw order. Inlined by the
    * original's optimizer.
    */
   private static boolean isDrawnBefore(Actor actor, Actor listed) {
      if (actor.layer == listed.layer) {
         return actor.xFixed >= listed.xFixed;
      }
      return actor.layer < listed.layer;
   }

   /** Tells whether an actor is updated this frame, from its visibility and draw flags. */
   public static boolean shouldUpdateActor(Actor actor) {
      if ((actor.drawFlags & DRAW_FLAG_REMOVED) != 0) {
         return false;
      } else if (actor.type == 42 && unleashed.stages125.Stages125.scalesPlayer()) {
         return true; // PORT (stages125): the 240x320 build swings its swings every update (see parseLevelActorData)
      } else if (actor.visibilityFlags == 0) {
         return false;
      } else {
         if ((actor.drawFlags & 1073741824) != 0) {
             return true;
         } else {
             if ((actor.drawFlags & 2097152) != 0 && ((actor.visibilityFlags & 2) != 0 || (actor.drawFlags & 4194304) != 0)) {
                 return true;
             } else {
                 return false;
             }
         }
      }
   }

   /** Tells whether an actor is drawn this frame, from its visibility and draw flags. */
   private static boolean shouldDrawActor(Actor actor) {
       // PORT (stages125, docs/STAGES125.md): on a 240x320 stage a piece is drawn when the frame it draws meets the
       // 240x320 screen, as that build draws it (a big piece whose box is off screen was cut off)
       int vis = actor.visibilityFlags | (actor.stages125DrawnInView ? 1 : 0);
       if ((actor.drawFlags & DRAW_FLAG_REMOVED) != 0) {
           return false;
       } else if (vis == 0) {
           return false;
       } else if ((actor.drawFlags & -2147483648) != 0) {
           return true;
       } else {
           if (!((actor.drawFlags & 2097152) == 0 && actor.type != 44 || (vis & 1) == 0 && (actor.drawFlags & 4194304) == 0)) {
               return true;
           } else {
               if (actor.type == 65547) {
                   return true;
               } else {
                   return false;
               }
           }
       }
   }

   /**
    * Spawns the actor described by a parameter record that has no dynamic slot. Inlined by the
    * original's optimizer.
    */
   private static void spawnLevelActor(short[] params) {
      instantiateLevelActor(-1, params);
   }

   /**
    * Binary-searches the x-sorted actor records for the player's position and spawns the
    * records in view around it. Inlined by the original's optimizer.
    */
   private static void scanLevelActors(short[][] params, int count) {
      int low = 0;
      int high = count - 1;
      int index = count >> 1;
      int probes = 0;
      int foundIndex = -1;

      short[] record = null;

      label345:
      do {
         probes++;
         if ((record = params[index]) != null) {
            if (foundIndex == -1) {
               int recordX = record[REC_X] << 8;
               if (Actor.player.xFixed - recordX > spawnReachX() << 8) {
                  index = ((low = index) + high) / 2;
               } else if (Actor.player.xFixed - recordX < -(spawnReachX() << 8)) {
                  high = index;
                  index = (low + high) / 2;
               } else {
                  foundIndex = index;
               }
            } else {
               int recordX2 = record[REC_X] << 8;
               int recordY = record[REC_Y] << 8;
               boolean inRangeLeft = recordX2 - Actor.player.xFixed > -(spawnReachX() << 8);
               if (Actor.encounterZoneActor != null) {
                  int leftLimit = Actor.player.xFixed - (spawnReachX() << 8);
                  inRangeLeft = recordX2 > (Actor.encounterZoneActor.params[Entity.BOX_LEFT] < leftLimit ? Actor.encounterZoneActor.params[Entity.BOX_LEFT] : leftLimit);
               }

               while (inRangeLeft) {
                  if (record[REC_KIND] != RECORD_KIND_CAMERA_REGION
                     && recordY - Actor.player.yFixed > -(spawnReachY() << 8)
                     && recordY - Actor.player.yFixed < spawnReachY() << 8
                     && (record[REC_FLAGS] & RECORD_REMOVED) == 0
                     && (record[REC_FLAGS] & RECORD_SPAWNED) == 0) {
                     Actor spawned = instantiateLevelActor(index, record);
                     spawned = null;
                  }

                  if (--index < 0) {
                     break;
                  }

                  if ((record = params[index]) != null) {
                     recordX2 = record[REC_X] << 8;
                     recordY = record[REC_Y] << 8;
                  }

                  inRangeLeft = recordX2 - Actor.player.xFixed > -(spawnReachX() << 8);
                  if (Actor.encounterZoneActor != null) {
                     int leftLimit2 = Actor.player.xFixed - (spawnReachX() << 8);
                     inRangeLeft = recordX2 > (Actor.encounterZoneActor.params[Entity.BOX_LEFT] < leftLimit2 ? Actor.encounterZoneActor.params[Entity.BOX_LEFT] : leftLimit2);
                  }
               }

               int index2 = foundIndex;
               short[] record2;
               int recordX3 = (record2 = params[index2])[REC_X] << 8;
               int recordY2 = record2[REC_Y] << 8;
               boolean inRangeRight = recordX3 - Actor.player.xFixed < spawnReachX() << 8;
               if (Actor.encounterZoneActor != null) {
                  int rightLimit = Actor.player.xFixed + (spawnReachX() << 8);
                  inRangeRight = recordX3 < (Actor.encounterZoneActor.params[Entity.BOX_RIGHT] > rightLimit ? Actor.encounterZoneActor.params[Entity.BOX_RIGHT] : rightLimit);
               }

               while (inRangeRight) {
                  if (record2[REC_KIND] != RECORD_KIND_CAMERA_REGION
                     && recordY2 - Actor.player.yFixed > -(spawnReachY() << 8)
                     && recordY2 - Actor.player.yFixed < spawnReachY() << 8
                     && (record2[REC_FLAGS] & RECORD_REMOVED) == 0
                     && (record2[REC_FLAGS] & RECORD_SPAWNED) == 0) {
                     Actor spawned = instantiateLevelActor(index2, record2);
                     spawned = null;
                  }

                  if (++index2 > count - 1) {
                     break label345;
                  }

                  if ((record2 = params[index2]) != null) {
                     recordX3 = record2[REC_X] << 8;
                     recordY2 = record2[REC_Y] << 8;
                  }

                  inRangeRight = recordX3 - Actor.player.xFixed < spawnReachX() << 8;
                  if (Actor.encounterZoneActor != null) {
                     int rightLimit2 = Actor.player.xFixed + (spawnReachX() << 8);
                     inRangeRight = recordX3 < (Actor.encounterZoneActor.params[Entity.BOX_RIGHT] > rightLimit2 ? Actor.encounterZoneActor.params[Entity.BOX_RIGHT] : rightLimit2);
                  }
               }
               break;
            }
         } else {
            index++;
         }
      } while (probes < count);
   }

   /** Rebuilds the actor lists and updates the actors. See updateActorLists. */
   private static void updateActorListsAndActors() {
      updateActorLists();
   }

   /**
    * Rebuilds the draw and update lists, spawning nearby actors, then updates and animates the
    * active ones. Inlined by the original's optimizer.
    */
   private static void updateActorLists() {
      try {
         actorDrawCount = 0;
         activeActorCount = 0;
         if (taskRunning) {
            if (taskSkipEnabled && isKeyMaskActive(KEYMASK_SOFT_LEFT, true)) {
               skipLevelTask();
               clearKeyMask(KEYMASK_ALL);
            } else {
               for (int slot = 39; slot >= 0; slot--) {
                  Actor taskActor;
                  if ((taskActor = taskActors[slot]) != null) {
                     taskActor.updateVisibility();
                     if (shouldDrawActor(taskActor)) {
                        insertActorInDrawOrder(taskActor);
                     }
                  }
               }
            }
         }

         // Spawn camera regions the player is inside, then level and dynamic records near the player.
         if (GameLib.frameCount % actorScanFrameInterval == 0) {
            if (regionActorCount > 0) {
               for (int i = 0; i < regionActorCount; i++) {
                  short[] region;
                  if ((region = regionActorParams[i]) != null) {
                     int regionX = region[REC_X] << 8;
                     int regionY = region[REC_Y] << 8;
                     int regionWidth = region[REC_CAMERA_REGION_WIDTH] << 8;
                     int regionHeight = region[REC_CAMERA_REGION_HEIGHT] << 8;
                     if (Actor.player.xFixed < regionX + regionWidth
                        && Actor.player.xFixed > regionX
                        && Actor.player.yFixed < regionY + regionHeight
                        && Actor.player.yFixed > regionY
                        && (region[REC_FLAGS] & RECORD_REMOVED) == 0
                        && (region[REC_FLAGS] & RECORD_SPAWNED) == 0) {
                        spawnLevelActor(region);
                     }
                  }
               }
            }

            scanLevelActors(levelActorParams, levelActorParamCount);

            if (dynamicActorCount > 0) {
               for (int slot2 = 0; slot2 < 30; slot2++) {
                  short[] record;
                  if ((record = dynamicActorParams[slot2]) != null) {
                     int recordX = record[REC_X] << 8;
                     int recordY = record[REC_Y] << 8;
                     if (recordX - Actor.player.xFixed < spawnReachX() << 8
                        && recordY - Actor.player.yFixed > -(spawnReachY() << 8)
                        && recordY - Actor.player.yFixed < spawnReachY() << 8
                        && (record[REC_FLAGS] & RECORD_REMOVED) == 0
                        && (record[REC_FLAGS] & RECORD_SPAWNED) == 0) {
                        instantiateLevelActor(slot2, record);
                     }
                  }
               }
            }

            // Build the draw and update lists from the level actors.
            insertActorInDrawOrder(Actor.player);
            addActiveActor(Actor.player);

            for (int i2 = 0; i2 < levelActorCount; i2++) {
               Actor actor;
               if ((actor = levelActors[i2]) != null && actor != Actor.player) {
                  actor.updateVisibility();
                  if (actor.type == 1073741824 || actor.type == 49 || actor.type == 58 || actor.type == 37 && actor.params[Actor.TRIGGER_ACTION] == 3) {
                     actor.visibilityFlags |= 1;
                     actor.visibilityFlags |= 2;
                  }

                  if (shouldDrawActor(actor)) {
                     insertActorInDrawOrder(actor);
                  }

                  if ((actor.drawFlags & DRAW_FLAG_REMOVED) == 0
                     && (
                        shouldUpdateActor(actor)
                           || actor == Actor.bossActor
                           || actor == activeCameraRegionActor
                           || actor == Actor.bossAuxiliaryActor
                           || actor.type == 40
                           || actor.type == 65543 && actor.params[Actor.COLLECTIBLE_SCATTERED] == 1
                           || actor.type == 45 && actor.stateFrameCounter > 0
                     )) {
                     if (actor == Actor.bossActor
                        || actor == activeCameraRegionActor
                        || actor == Actor.bossAuxiliaryActor
                        || actor.type == 40
                        || actor.type == 65543 && actor.params[Actor.COLLECTIBLE_SCATTERED] == 1
                        || actor.type == 45 && actor.stateFrameCounter > 0) {
                        actor.visibilityFlags |= 2;
                     }

                     addActiveActor(actor);
                  }
               }
            }
         }

         // Update the actors (generic sprites last), then advance the animations.
         for (int i3 = 0; i3 < activeActorCount; i3++) {
            Actor activeActor;
            if ((activeActor = activeActors[i3]).type != Integer.MIN_VALUE) {
               activeActor.updateActor();
            }
         }

         for (int i4 = 0; i4 < activeActorCount; i4++) {
            Actor activeActor2;
            if ((activeActor2 = activeActors[i4]).type == Integer.MIN_VALUE) {
               activeActor2.updateActor();
            }
         }
         if (unleashed.stages125.Stages125.scalesPlayer()) {
            Actor.stages125ItemTests(); // PORT (stages125): items open to a ball as the 240x320 build tests them
         }


         for (int i5 = 0; i5 < activeActorCount; i5++) {
            if ((activeActors[i5] != Actor.player || activeActors[i5].state != 7)
               && activeActors[i5].type != 42
               && activeActors[i5].type != 43
               && activeActors[i5].type != 47
               && activeActors[i5].type != 57) {
               activeActors[i5].advanceAnimation(GameLib.frameDeltaMs);
            }
         }

         if (unleashed.stages125.Stages125.scalesPlayer() && Actor.player != null) { // PORT (stages125): after-boost time, after-images
            Actor.player.stages125EndOfUpdate(); // after the animations: the player also moves there
         }

         // Fade the screen overlay.
         switch (screenOverlayState) {
            case OVERLAY_FADING_OUT:
               if (screenOverlayAmount > 0) {
                  screenOverlayAmount--;
               } else {
                  screenOverlayState = OVERLAY_OFF;
               }
               break;
            case OVERLAY_FADING_IN:
               if (screenOverlayAmount < 60) {
                  screenOverlayAmount++;
               } else {
                  screenOverlayState = OVERLAY_ON;
               }
         }
      } catch (Exception e) {
         e.printStackTrace();
      }
   }

   /** Clamps a value to [min, max]. */
   private static int clampInt(int value, int min, int max) {
      return Math.min(Math.max(value, min), max);
   }

   /**
    * Returns how far the camera moves this frame toward a target {@code distance} pixels away:
    * large
    * distances move 16 or 22 pixels, medium ones 70%, small ones 1 pixel.
    */
   private static int getSmoothedCameraDelta(int distance) {
      byte sign;
      if (distance > 0) {
         sign = 1;
      } else if (distance == 0) {
         sign = 0;
      } else {
         sign = -1;
      }

      int step;
      if ((step = distance * sign) > 44) {
         step = 22;
      } else if (step >= 22) {
         step = 16;
      } else if (step >= 6) {
         step = step * 70 / 100 + 1;
      } else if (step > 1) {
         step = 1;
      }

      return step * sign;
   }

   /**
    * MATCHING AID (not original code): does nothing for the 0 it is called with; the check only
    * stops the optimizer from dropping the argument as unused. Gameloft's optimizer kept an unused
    * constant 0 at the start of updateFollowCamera, but our ProGuard replay would delete it;
    * passing
    * it to this method keeps it, so the bytecode matches. Behavior is unaffected and the optimizer
    * removes the call.
    */
   private static void ignoreInt(int value) {
      if (value != 0) {
         throw new IllegalArgumentException();
      }
   }

   /**
    * Tells whether none of the keys in a mask is newly pressed (or held). Inlined by the
    * original's optimizer.
    */
   private static boolean isKeyMaskUp(int mask, boolean pressed) {
      if (pressed) {
          if ((mask & keysDown) == 0) {
              return true;
          } else {
              return false;
          }
      } else {
          if ((mask & keysNewlyPressed) == 0) {
              return true;
          } else {
              return false;
          }
      }
   }

   /**
    * Moves the camera to follow the player (or a point between the player and its linked
    * actor), with
    * a look-ahead in the running direction and the camera shake. Smooth in Werehog and boss stages,
    * direct otherwise or when {@code snap} is set; always kept within the camera bounds.
    */
   private static void updateFollowCamera(boolean snap) {
      byte leadDistance = 32;
      ignoreInt(0);
      int targetYFixed = Actor.player.yFixed;
      int targetXFixed;
      boolean s125 = unleashed.stages125.Stages125.playing(levelIndex);
      int catchupJX = Integer.MIN_VALUE;
      // PORT (stages125, docs/STAGES125.md): there the camera follows the catch-up point (which gains its
      // 6656 a tick on the player) and the speeds are its pixels
      int catchupStep = s125 ? unleashed.stages125.Stages125.toGame(6656) : 6656;
      int catchupVelX = s125 ? unleashed.stages125.Stages125.toGame(Actor.player.velX) : Actor.player.velX;
      if (cameraCatchupXFixed8 == 0) {
         cameraCatchupXFixed8 = 0;
         if (Actor.playerLinkActor != null
            && Actor.playerLinkActor.state != 0
            && GameLib.abs(Actor.player.xFixed - Actor.playerLinkActor.xFixed) > BASE_WIDTH / 5 << 8) {
            targetXFixed = Actor.player.xFixed / 5 + (Actor.playerLinkActor.xFixed << 2) / 5;
            targetYFixed = (Actor.player.yFixed >> 1) + (Actor.playerLinkActor.yFixed >> 1);
         } else {
            targetXFixed = Actor.player.xFixed;
         }
      } else {
         startCameraShake(0, 3, 4);
         targetXFixed = Actor.player.xFixed;
         if (s125) {
            // PORT (stages125): the point kept in that build's pixels, as it moves it (its 4/5 in game pixels drifted
            // and put the camera a pixel short of the build's while boosting)
            int pj = Actor.player.s125JarX();
            if ((cameraCatchupElapsedMs = cameraCatchupElapsedMs + GameLib.frameDeltaMs) > 3 * GameLib.frameDeltaMs) {
               if (stages125CatchupJX - pj < 0) {
                  stages125CatchupJX += Actor.player.velX + 6656;
               }
               if (stages125CatchupJX - pj > 0) {
                  stages125CatchupJX += Actor.player.velX - 6656;
               }
            }
            cameraCatchupXFixed8 = unleashed.stages125.Stages125.toGame(stages125CatchupJX);
            targetXFixed = cameraCatchupXFixed8;
            catchupJX = stages125CatchupJX;
            if (Math.abs(stages125CatchupJX - pj) <= 6656 && cameraCatchupElapsedMs > 3 * GameLib.frameDeltaMs) {
               cameraCatchupXFixed8 = 0;
            }
         } else if ((cameraCatchupElapsedMs = cameraCatchupElapsedMs + GameLib.frameDeltaMs) > 3 * GameLib.frameDeltaMs) {
            if (cameraCatchupXFixed8 - Actor.player.xFixed < 0) {
               cameraCatchupXFixed8 = cameraCatchupXFixed8 + catchupVelX + catchupStep;
            }

            if (cameraCatchupXFixed8 - Actor.player.xFixed > 0) {
               cameraCatchupXFixed8 = cameraCatchupXFixed8 + catchupVelX - catchupStep;
            }
         }

         if (!s125) {
            if (Math.abs(cameraCatchupXFixed8 - Actor.player.xFixed) <= catchupStep && cameraCatchupElapsedMs > 3 * GameLib.frameDeltaMs) {
               cameraCatchupXFixed8 = 0;
            }
         }
      }

      if (isKeyMaskUp(KEYS_ACTION, true)) {
         cameraCatchupLatched = false;
      }

      int leadTarget;
      if (Actor.player.state == 2) {
         if (Actor.player.params[Player.P_PREV_VEL_X] < 0) {
            leadDistance = -32;
         }

         leadTarget = leadDistance * Actor.player.pathSpeedFixed / 5120;
      } else {
         if ((Actor.player.drawFlags & 1) != 0) {
            leadDistance = -32;
         }

         leadTarget = leadDistance * Math.abs(Actor.player.velX) / 5120;
      }

      if (s125) {
         // PORT (stages125, docs/STAGES125.md): the 240x320 build's look-ahead, 46 of its px at its 5120 speed
         // (its screen width / 8 + 16), kept in its px, moving 4 of them an update; none in a dragon pillar,
         // where it holds the player in the middle
         int sign = leadDistance < 0 ? -1 : 1;
         leadTarget = Actor.stages125InPillar ? 0 : sign * 46 * (Actor.player.state == 2 ? Actor.player.pathSpeedFixed : Math.abs(Actor.player.velX)) / 5120;
         if (Actor.stages125InPillar) {
            stages125LeadX = 0;
         }
         if (stages125LeadX != leadTarget) {
            if (stages125LeadX < leadTarget) {
               stages125LeadX += 4;
            }
            if (stages125LeadX > leadTarget) {
               stages125LeadX -= 4;
            }
            if (Math.abs(stages125LeadX - leadTarget) <= 4) {
               stages125LeadX = leadTarget;
            }
         }
         cameraLeadX = unleashed.stages125.Stages125.toGame(stages125LeadX);
      } else if (cameraLeadX != leadTarget) {
         if (cameraLeadX < leadTarget) {
            cameraLeadX += 4;
         }

         if (cameraLeadX > leadTarget) {
            cameraLeadX -= 4;
         }

         if (Math.abs(cameraLeadX - leadTarget) <= 4) {
            cameraLeadX = leadTarget;
         }
      }

      int wantedX = (targetXFixed >> 8) - (BASE_WIDTH >> 1) + cameraLeadX + cameraShakeOffsetX;
      int wantedY = (targetYFixed >> 8) - (viewHeight << 1) / 3 + cameraShakeOffsetY;
      if (s125) {
         // PORT (stages125, docs/STAGES125.md): its camera centres its 240x320 screen (192 x 256 game px) on
         // the player and keeps that screen within the camera bounds. That camera (stages125CameraX, Y)
         // decides which actors move; the picture is the middle of its screen, kept within the bounds
         // of the game's smaller one
         // all in its own pixels (5/4 of a game one), as it computes it: its 240 x 320 screen, its easing steps
         // (the player's own position in its pixels when it follows him, exact; else back from game pixels)
         int targetJX = catchupJX != Integer.MIN_VALUE ? catchupJX
            : targetXFixed == Actor.player.xFixed ? Actor.player.s125JarX() : unleashed.stages125.Stages125.jarPosition(targetXFixed);
         int targetJY = targetYFixed == Actor.player.yFixed ? Actor.player.s125JarY() : unleashed.stages125.Stages125.jarPosition(targetYFixed);
         int jarX = (targetJX >> 8) - 120 + stages125LeadX + cameraShakeOffsetX;
         int jarY = (targetJY >> 8) - 160 + cameraShakeOffsetY;
         // its easing: not while Sonic is a ball (animations 6, 9, 43-51); the countdown runs as the game's
         int anim = Actor.player.getAnim();
         boolean smooth = Actor.cameraSmoothingCountdown > 0 && !snap && anim != 9 && anim != 6 && (anim < 43 || anim > 51);
         int minX = cameraMinX * 5 / 4, minY = cameraMinY * 5 / 4;
         int maxX = (cameraMaxX + wideExtra() + BASE_WIDTH) * 5 / 4 - 240, maxY = (cameraMaxY + viewHeight) * 5 / 4 - 320;
         // a camera region's bounds: as that build set them, in its pixels
         minX = stages125BoundGame[0] == cameraMinX ? stages125BoundJar[0] : minX;
         maxX = stages125BoundGame[1] == cameraMaxX ? stages125BoundJar[1] : maxX;
         minY = stages125BoundGame[2] == cameraMinY ? stages125BoundJar[2] : minY;
         maxY = stages125BoundGame[3] == cameraMaxY ? stages125BoundJar[3] : maxY;
         if (smooth) {
            jarX = stages125CameraJX + getSmoothedCameraDelta(clampInt(jarX, minX, maxX) - stages125CameraJX);
            jarY = stages125CameraJY + getSmoothedCameraDelta(clampInt(jarY, minY, maxY) - stages125CameraJY);
         }
         if (jarX > maxX) {
            jarX = maxX;
         }
         if (jarY > maxY) {
            jarY = maxY;
         }
         if (jarX < minX) {
            jarX = minX;
         }
         if (jarY < minY) {
            jarY = minY;
         }
         stages125CameraJX = jarX;
         stages125CameraJY = jarY;
         jarX = Math.round(jarX * 0.8f);
         jarY = Math.round(jarY * 0.8f);
         stages125CameraX = jarX;
         stages125CameraY = jarY;
         wantedX = jarX + (S125_VIEW_W - BASE_WIDTH >> 1);
         wantedY = jarY + (S125_VIEW_H - viewHeight >> 1);
      }
      if (isWerehogStage(levelIndex) && (Actor.player.getAnim() == 239 || Actor.player.getAnim() == 240)) {
         wantedY += Actor.player.bbox[Entity.BOX_BOTTOM] - Actor.player.bbox[Entity.BOX_TOP] >> 8;
      }

      if ((
            isWerehogStage(levelIndex)
               || isBossStage(levelIndex)
                  && Actor.bossActor != null
                  && Actor.bossActor.state != 15
                  && Actor.bossActor.state != 14
                  && Actor.bossActor.state != 16
                  && Actor.bossActor.state != 19
                  && Actor.bossActor.state != 28
               || Actor.cameraSmoothingCountdown-- > 0
         )
         && !snap) {
         int clampedX = clampInt(wantedX, cameraMinX, cameraMaxX + wideExtra());
         logicCameraX = logicCameraX + getSmoothedCameraDelta(clampedX - logicCameraX);
         int clampedY = clampInt(wantedY, cameraMinY, cameraMaxY);
         cameraY = cameraY + getSmoothedCameraDelta(clampedY - cameraY);
      } else {
         logicCameraX = wantedX;
         cameraY = wantedY;
      }

      if (logicCameraX > cameraMaxX + wideExtra()) {
         logicCameraX = cameraMaxX + wideExtra();
      }

      if (cameraY > cameraMaxY) {
         cameraY = cameraMaxY;
      }

      if (logicCameraX < cameraMinX) {
         logicCameraX = cameraMinX;
      }

      if (cameraY < cameraMinY) {
         cameraY = cameraMinY;
      }

      updateWideCamera();
   }

   /** Starts a camera shake of the given amplitude in pixels for a number of frames. */
   public static void startCameraShake(int amplitudeX, int amplitudeY, int frames) {
      cameraShakeElapsedMs = 0;
      cameraShakeDurationMs = frames * GameLib.frameDeltaMs;
      cameraShakeAmplitudeX = amplitudeX;
      cameraShakeAmplitudeY = amplitudeY;
   }

   /** Called by the system when a key goes down: sets its KEYMASK_ bit. */
   protected final void keyPressed(int keyCode) {
      AdvanceHooks.key(keyCode, true); // PORT (advance): the Advance stage reads its own keys
      rawKeyMask = rawKeyMask | mapKeyCodeToMask(keyCode);
   }

   /** Called by the system for key repeats; ignored. */
   protected final void keyRepeated(int keyCode) {
   }

   /**
    * Called by the system when a key goes up: records the digit for the debug codes and clears the
    * key's bit (at the end of the frame if the key was not seen yet, so short presses count).
    */
   protected final void keyReleased(int keyCode) {
      AdvanceHooks.key(keyCode, false); // PORT (advance)
      debugKeyHistory[debugKeyHistoryIndex] = keyCode - KEY_NUM0;
      if (keyCode == KEY_POUND) {
         debugCodeSubmitPending = true;
      }

      if (++debugKeyHistoryIndex >= debugKeyHistory.length) {
         debugKeyHistoryIndex = 0;
      }

      int mask = mapKeyCodeToMask(keyCode);
      if ((keysDown & mask) != 0) {
         rawKeyMask &= ~mask;
         return;
      } else {
         releasedBeforeFrameMask |= mask;
      }
   }

   /**
    * Maps a key code to its KEYMASK_ bit. Negative codes are the usual phone codes for the
    * d-pad and
    * soft keys (-1 up, -2 down, -3 left, -4 right, -5 fire, -6 left soft, -7 right soft); their
    * positive values map the same.
    */
   private static int mapKeyCodeToMask(int keyCode) {
      if (keyCode < 0) {
         keyCode = -keyCode;
      }

      // keyCode is positive here, so the negative labels never match; 1 to 7 are the negated
      // phone codes of the d-pad and soft keys.
      switch(keyCode) {
          case KEY_NUM1:
              return KEYMASK_NUM1;
          case KEY_NUM2:
              return KEYMASK_NUM2;
          case KEY_NUM3:
              return KEYMASK_NUM3;
          case KEY_NUM4:
              return KEYMASK_NUM4;
          case KEY_NUM5:
              return KEYMASK_NUM5;
          case KEY_NUM6:
              return KEYMASK_NUM6;
          case KEY_NUM7:
              return KEYMASK_NUM7;
          case KEY_NUM8:
              return KEYMASK_NUM8;
          case KEY_NUM9:
              return KEYMASK_NUM9;
          case KEY_STAR:
              return KEYMASK_STAR;
          case KEY_NUM0:
              return KEYMASK_NUM0;
          case KEY_POUND:
              return KEYMASK_POUND;
          case -1:
          case 1:
              return KEYMASK_UP;
          case -2:
          case 2:
              return KEYMASK_DOWN;
          case -3:
          case 3:
              return KEYMASK_LEFT;
          case -4:
          case 4:
              return KEYMASK_RIGHT;
          case -5:
          case 5:
              return KEYMASK_FIRE;
          case -6:
          case 6:
              return KEYMASK_SOFT_LEFT;
          case -7:
          case 7:
              return KEYMASK_SOFT_RIGHT;
          case 0:
          case 8:
          case 9:
          case 10:
          case 11:
          case 12:
          case 13:
          case 14:
          case 15:
          case 16:
          case 17:
          case 18:
          case 19:
          case 20:
          case 21:
          case 22:
          case 23:
          case 24:
          case 25:
          case 26:
          case 27:
          case 28:
          case 29:
          case 30:
          case 31:
          case 32:
          case 33:
          case 34:
          case 36:
          case 37:
          case 38:
          case 39:
          case 40:
          case 41:
          case 43:
          case 44:
          case 45:
          case 46:
          case 47:
          default:
              return 0; // not a game key
          }
   }

   /** Tells whether any key was newly pressed this frame. */
   public static boolean hasNewKeyInput(boolean unusedFlag) {
      if (keysNewlyPressed != 0) {
          return true;
      } else {
          return false;
      }
   }

   /**
    * Tells whether a key in the mask is down: held at all when {@code held} is true, or newly
    * pressed
    * this frame when it is false (see the field notes on keysDown and keysNewlyPressed).
    */
   public static boolean isKeyMaskActive(int mask, boolean held) {
      if (held) {
          if ((mask & keysDown) != 0) {
              return true;
          } else {
              return false;
          }
      } else {
          if ((mask & keysNewlyPressed) != 0) {
              return true;
          } else {
              return false;
          }
      }
   }

   /** Forgets the keys in the mask, so they count as released until pressed again. */
   public static void clearKeyMask(int mask) {
      keysDown &= ~mask;
      keysNewlyPressed &= ~mask;
      rawKeyMask &= ~mask;
   }

   /**
    * Stores one path record ({id, 0 = header / 1 = vertex, flags word, x, y, next id}) for
    * buildPathSegments.
    */
   private static void addRawPathSegment(int[] segment) {
      if (rawPathSegmentRecords == null) {
         rawPathSegmentRecords = new int[600][];
         rawPathSegmentCount = 0;
      }

      if (rawPathSegmentCount < rawPathSegmentRecords.length) {
         rawPathSegmentRecords[rawPathSegmentCount++] = segment;
         return;
      } else {
         System.out.println("_segment_raw_data out of index!! ");
      }
   }

   /**
    * Links the path records into paths and builds Actor.pathData, one path per header record: the
    * header's flags word (path flags), the segment count, the bounding box (padded by 48 pixels),
    * the vertices from the header's next record on (the header's own x, y are not used), the
    * segment lengths and each segment's flags word (from its first vertex).
    */
   /**
    * PORT (stages125, docs/STAGES125.md): on a stage checked against the 240x320 jar, path {@code path} (its
    * header record at rawPathSegmentRecords[{@code start}]) as that build has it, in its pixels:
    * Actor.stages125JarPaths, the game's layout (flags, count, points, lengths, segment flags; the box
    * 60 of its pixels around the points). Null when a vertex isn't one of its records.
    */
   private static void stages125BuildJarPath(int path, int start) {
      if (path == 0) {
         Actor.stages125JarPaths = null;
      }
      if (!unleashed.stages125.Stages125.scalesPlayer()) {
         return;
      }
      if (Actor.stages125JarPaths == null || Actor.stages125JarPaths.length < Actor.pathData.length) {
         Actor.stages125JarPaths = Actor.stages125JarPaths == null ? new int[Actor.pathData.length][]
            : java.util.Arrays.copyOf(Actor.stages125JarPaths, Actor.pathData.length);
      }
      int[] game = Actor.pathData[path];
      int[] jar = game.clone();
      int pointCount = game[Actor.PATH_SEGMENT_COUNT] + 1;
      int pos = Actor.PATH_VERTICES;
      int[][] points = new int[pointCount][];
      int k = 0;
      for (int point = rawPathSegmentRecords[start][RAW_PATH_NEXT]; point != -1 && k < pointCount; point = rawPathSegmentRecords[point][RAW_PATH_NEXT]) {
         int[] p = unleashed.stages125.Stages125.jarPathPoint(rawPathSegmentRecords[point][RAW_PATH_ID]);
         if (p == null) {
            Actor.stages125JarPaths[path] = null;
            return;
         }
         points[k++] = p;
         jar[pos++] = p[0] << 8;
         jar[pos++] = p[1] << 8;
      }
      if (k != pointCount) {
         Actor.stages125JarPaths[path] = null;
         return;
      }
      for (int i = 0; i + 1 < pointCount; i++) {
         jar[pos++] = Actor.approxDistance(points[i][0] - points[i + 1][0], points[i][1] - points[i + 1][1]) << 8;
      }
      jar[Actor.PATH_LEFT] = Integer.MAX_VALUE;
      jar[Actor.PATH_TOP] = Integer.MAX_VALUE;
      jar[Actor.PATH_RIGHT] = Integer.MIN_VALUE;
      jar[Actor.PATH_BOTTOM] = Integer.MIN_VALUE;
      for (int[] p : points) {
         jar[Actor.PATH_LEFT] = Math.min(jar[Actor.PATH_LEFT], p[0] << 8);
         jar[Actor.PATH_RIGHT] = Math.max(jar[Actor.PATH_RIGHT], p[0] << 8);
         jar[Actor.PATH_TOP] = Math.min(jar[Actor.PATH_TOP], p[1] << 8);
         jar[Actor.PATH_BOTTOM] = Math.max(jar[Actor.PATH_BOTTOM], p[1] << 8);
      }
      jar[Actor.PATH_LEFT] -= 15360;
      jar[Actor.PATH_RIGHT] += 15360;
      jar[Actor.PATH_TOP] -= 15360;
      jar[Actor.PATH_BOTTOM] += 15360;
      Actor.stages125JarPaths[path] = jar;
   }

   private static void buildPathSegments() {
      for (int i = 0; i < rawPathSegmentCount; i++) {
         if (rawPathSegmentRecords[i][RAW_PATH_NEXT] != -1) {
            int nextIndex = -1;

            for (int j = 0; j < rawPathSegmentCount; j++) {
               if (rawPathSegmentRecords[j][RAW_PATH_ID] == rawPathSegmentRecords[i][RAW_PATH_NEXT]) {
                  nextIndex = j;
                  break;
               }
            }

            rawPathSegmentRecords[i][RAW_PATH_NEXT] = nextIndex;
         }
      }

      for (int start = 0; start < rawPathSegmentCount; start++) {
         if (rawPathSegmentRecords[start][RAW_PATH_TYPE] == 0) {
            int pointCount = 0;
            int point = 0;

            for (point = start; rawPathSegmentRecords[point][RAW_PATH_NEXT] != -1; point = rawPathSegmentRecords[point][RAW_PATH_NEXT]) {
               pointCount++;
            }

            int pathLength = Actor.PATH_VERTICES + (pointCount << 1) + (pointCount - 1) + (pointCount - 1);
            Actor.pathData[Actor.pathCount] = new int[pathLength];
            int[] path;
            (path = Actor.pathData[Actor.pathCount])[0] = rawPathSegmentRecords[start][RAW_PATH_FLAGS];
            path[Actor.PATH_SEGMENT_COUNT] = pointCount - 1;
            int pos = Actor.PATH_VERTICES;
            int point2 = rawPathSegmentRecords[start][RAW_PATH_NEXT];

            for (int k = 0; k < pointCount; k++) {
               // PORT (stages125): on a 240x320 stage the exact 4/5 of its point (the game's own: << 8)
               path[pos++] = unleashed.stages125.Stages125.pathPointFixed(rawPathSegmentRecords[point2][RAW_PATH_ID], rawPathSegmentRecords[point2][RAW_PATH_X], false);
               path[pos++] = unleashed.stages125.Stages125.pathPointFixed(rawPathSegmentRecords[point2][RAW_PATH_ID], rawPathSegmentRecords[point2][RAW_PATH_Y], true);
               point2 = rawPathSegmentRecords[point2][RAW_PATH_NEXT];
            }

            for (int point3 = rawPathSegmentRecords[start][RAW_PATH_NEXT]; point3 != -1 && rawPathSegmentRecords[point3][RAW_PATH_NEXT] != -1; point3 = rawPathSegmentRecords[point3][RAW_PATH_NEXT]) {
               int next;
               if ((next = rawPathSegmentRecords[point3][RAW_PATH_NEXT]) != -1) {
                  int x1 = rawPathSegmentRecords[point3][RAW_PATH_X];
                  int y1 = rawPathSegmentRecords[point3][RAW_PATH_Y];
                  int x2 = rawPathSegmentRecords[next][RAW_PATH_X];
                  int y2 = rawPathSegmentRecords[next][RAW_PATH_Y];
                  path[pos++] = unleashed.stages125.Stages125.pathLengthFixed( // PORT (stages125): the 240x320 length x 4/5 there
                     rawPathSegmentRecords[point3][RAW_PATH_ID], rawPathSegmentRecords[next][RAW_PATH_ID], Actor.approxDistance(x1 - x2, y1 - y2) << 8);
               }
            }

            int point4;
            if ((point4 = rawPathSegmentRecords[start][RAW_PATH_NEXT]) != -1) {
               while (rawPathSegmentRecords[point4][RAW_PATH_NEXT] != -1) {
                  path[pos++] = rawPathSegmentRecords[point4][RAW_PATH_FLAGS];
                  point4 = rawPathSegmentRecords[point4][RAW_PATH_NEXT];
               }

               int pathIndex = Actor.pathCount;
               int[] path2;
               (path2 = Actor.pathData[pathIndex])[2] = Integer.MAX_VALUE;
               path2[Actor.PATH_TOP] = Integer.MAX_VALUE;
               path2[Actor.PATH_RIGHT] = 0;
               path2[Actor.PATH_BOTTOM] = 0;
               int segmentCount = Actor.getPathSegmentCount(pathIndex);

               for (int p = Actor.PATH_VERTICES; p < (segmentCount << 1) + 2 + Actor.PATH_VERTICES; p += 2) {
                  int px = path2[p];
                  int py = path2[p + 1];
                  if (px < path2[Actor.PATH_LEFT]) {
                     path2[Actor.PATH_LEFT] = px;
                  }

                  if (px > path2[Actor.PATH_RIGHT]) {
                     path2[Actor.PATH_RIGHT] = px;
                  }

                  if (py < path2[Actor.PATH_TOP]) {
                     path2[Actor.PATH_TOP] = py;
                  }

                  if (py > path2[Actor.PATH_BOTTOM]) {
                     path2[Actor.PATH_BOTTOM] = py;
                  }
               }

               path2[Actor.PATH_LEFT] -= 12288;
               path2[Actor.PATH_RIGHT] += 12288;
               path2[Actor.PATH_TOP] -= 12288;
               path2[Actor.PATH_BOTTOM] += 12288;
               stages125BuildJarPath(pathIndex, start); // PORT (stages125)
               Actor.pathCount++;
            }
         }
      }

      rawPathSegmentRecords = null;
      rawPathSegmentCount = 0;
   }

   /** Returns the index of the level region rectangle that contains the actor, or -1. */
   static final int findContainingLevelRegion(Actor actor) {
      for (int i = 0; i < levelRegionRectCount; i++) {
         if (Actor.pointInRect(actor.xFixed, actor.yFixed, levelRegionRects[i])) {
            return i;
         }
      }

      return -1;
   }

   /**
    * Checks the digits typed before # against the debug codes, toggling a DEBUG_ flag on a
    * match, and
    * draws the frames-per-second and memory overlays when enabled.
    */
   private static void updateDebugInputAndOverlay() {
      if (debugCodeSubmitPending) {
         debugCodeInput = "";

         for (int i = 0; i < debugKeyHistoryIndex - 1; i++) {
            debugCodeInput = debugCodeInput + Integer.toString(debugKeyHistory[i]);
         }

         debugKeyHistoryIndex = 0;
         debugCodeSubmitPending = false;
      }

      for (int code = 0; code < debugCodeStrings.length; code++) {
         if (debugCodeInput.equals(debugCodeStrings[code])) {
            debugFlags ^= 1 << code;
            debugCodeInput = "";
         }
      }

      if (isDebugFlagSet(DEBUG_SHOW_FPS)) {
         Graphics g;
         (g = GameLib.graphics).setColor(0);
         g.fillRect(0, 0, viewWidth, 24);
         g.setColor(16711680);
         int frameMs = Math.max(1, GameLib.frameDeltaMs);
         g.drawString("fps: " + (1000 / frameMs + (1000 % frameMs >= frameMs / 2 ? 1 : 0)), 2, 2, 0);
      }

      if (isDebugFlagSet(DEBUG_SHOW_MEMORY)) {
         Graphics g2 = GameLib.graphics;
         long totalKb = Runtime.getRuntime().totalMemory() / 1024L;
         long freeKb = Runtime.getRuntime().freeMemory() / 1024L;
         g2.drawString("U:" + (totalKb - freeKb) + " T:" + totalKb + " F:" + freeKb, viewWidth - 2, 2, 24);
      }
   }

   /** Tells whether a DEBUG_ flag is on. */
   public static final boolean isDebugFlagSet(int flag) {
      if ((debugFlags & 1 << flag) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /** Saves a checkpoint: the player's state, which records were removed and the camera state. */
   public static void saveCheckpointState() {
      savedLevelIndex = levelIndex;
      savedPlayerState = Actor.player.saveState();

      for (int i = 0; i < levelActorParams.length; i++) { // PORT (stages125): the table's size (360 in the original)
         if (levelActorParams[i] != null && (levelActorParams[i][REC_FLAGS] & RECORD_REMOVED) != 0) {
            savedActorRemovedFlags[i] = 1;
         }
      }

      savedCameraState = null;
      (savedCameraState = new int[CAMERA_SAVE_SIZE])[CAMERA_SAVE_MODE] = cameraMode;
      savedCameraState[CAMERA_SAVE_X] = logicCameraX;
      savedCameraState[CAMERA_SAVE_Y] = cameraY;
      savedCameraState[CAMERA_SAVE_SLOT3] = checkpointCameraSlot3Value;
      savedCameraState[CAMERA_SAVE_SLOT4] = checkpointCameraSlot4Value;
      savedCameraState[CAMERA_SAVE_MAX_X] = cameraMaxX;
      savedCameraState[CAMERA_SAVE_MAX_Y] = cameraMaxY;
      savedCameraState[CAMERA_SAVE_MIN_X] = cameraMinX;
      savedCameraState[CAMERA_SAVE_MIN_Y] = cameraMinY;
      playGameSound(CHANNEL_EFFECTS, SOUND_NONE, false);
   }

   /**
    * Leaves the active camera region, restoring the camera bounds, and stops the camera
    * catch-up.
    */
   static void clearActiveCameraRegion() {
      if (activeCameraRegionActor != null) {
         activeCameraRegionActor.state = 0;
         activeCameraRegionActor.resetCameraBounds();
         activeCameraRegionActor = null;
      }

      cameraCatchupXFixed8 = 0;
   }

   /** Drops the level's actor lists, records and pool. */
   private static void clearActorTables() {
      activeActors = new Actor[scaleToWidth(30)];
      activeActorCount = 0;
      actorDrawList = new Actor[scaleToWidth(25)];
      actorDrawCount = 0;
      levelActors = null;
      levelActorCount = 0;
      levelActorParams = null;
      savedActorRemovedFlags = null;
      levelActorParamCount = 0;
      actorPool = null;
      usedActorSlot = null;
      regionActorCount = 0;
      regionActorParams = null;
   }

   /**
    * Removes the level actors after the player (keeping the player's linked actor). Inlined by
    * the original's optimizer.
    */
   private static void removeActorsAbovePlayer() {
      int index = levelActorCount;

      while (levelActors[index - 1] != Actor.player) {
         try {
            if (levelActors[index - 1] == Actor.playerLinkActor) {
               index--;
               continue;
            }

            removeLevelActor(levelActors[index - 1]);
            index--;
         } catch (Exception e) {
            e.printStackTrace();
            break;
         }
      }
   }

   /**
    * Restarts the level: with RESTART_FULL, recreates every actor from the records and saves a new
    * checkpoint; with RESTART_CHECKPOINT, puts the player and camera back at the last
    * checkpoint and
    * brings back the actors removed since.
    */
   static void restartLevelState(int mode) {
      hudBackgroundDirty = true;
      hudValuesDirty = true;
      if (taskRunning) {
         skipLevelTask();
      }

      if (mode == RESTART_FULL) {
         unleashed.hdart.MapObjects.resetParallaxAnchor(); // PORT (BACKGROUND SCROLL): anchored at the stage's start again
         clearActorTables();
         clearActiveCameraRegion();
         Actor.clearStaticActors();
         parseLevelActorData(levelActorData);
         sortActorParamsByX(0);
         saveCheckpointState();
         levelDrawWarmupCounter = 0;
      } else if (mode == RESTART_CHECKPOINT) {
         removeActorsAbovePlayer();
         stages125RespawnPillars(); // PORT (stages125): does nothing unless a 240x320 stage is played

         activeCameraRegionActor = null;
         Actor.encounterZoneActor = null;
         if (savedLevelIndex == levelIndex) {
            if (Actor.player != null && savedPlayerState != null) {
               Actor.player.loadState(savedPlayerState);
               Actor.player.params[Player.P_AIR_LEFT] = Player.AIR_FULL;
               Actor.player.state = 0;
               Actor.player.stateArg = 0;
               Actor.player.setAnim(0, 0);
               Actor.player.tileCollisionResults = new byte[3][8];
            }

            // Bring back the actors removed since the checkpoint, and reset the camera regions.
            if (Actor.updatedDynamicSlot != -1) {
               levelActorParams[Actor.updatedDynamicSlot][REC_CHECKPOINT_ANIM] = 0;
            }

            for (int i = 0; i < levelActorParams.length; i++) { // PORT (stages125): the table's size (360 in the original)
               short[] record;
               if (levelActorParams[i] != null && ((record = levelActorParams[i])[REC_FLAGS] & RECORD_REMOVED) != 0 && savedActorRemovedFlags[i] == 0) {
                  record[REC_FLAGS] &= ~RECORD_REMOVED;
               }
            }

            for (int j = 0; j < 10; j++) {
               if (regionActorParams[j] != null) {
                  short[] region;
                  (region = regionActorParams[j])[REC_FLAGS] = 0;
               }
            }

            if (savedCameraState == null) {
               System.out.println("error _savedParam = null");
            } else {
               cameraMode = savedCameraState[CAMERA_SAVE_MODE];
               logicCameraX = savedCameraState[CAMERA_SAVE_X];
               cameraY = savedCameraState[CAMERA_SAVE_Y];
               checkpointCameraSlot3Value = savedCameraState[CAMERA_SAVE_SLOT3];
               checkpointCameraSlot4Value = savedCameraState[CAMERA_SAVE_SLOT4];
               cameraMaxX = savedCameraState[CAMERA_SAVE_MAX_X];
               cameraMaxY = savedCameraState[CAMERA_SAVE_MAX_Y];
               cameraMinX = savedCameraState[CAMERA_SAVE_MIN_X];
               cameraMinY = savedCameraState[CAMERA_SAVE_MIN_Y];
            }
         }
      }

      if (unleashed.stages125.Stages125.playing(levelIndex)) {
         // PORT (stages125, docs/STAGES125.md): the 240x320 build's restart tests its actors against its camera
         // at the restart place (a region there starts its task on the restart's update)
         updateFollowCamera(true);
         stages125UpdateRects();
      }
      updateActorListsAndActors();
      Player.clearInputBlock();
      updateFollowCamera(true);
      actorScanFrameInterval = 1;
      stopPrimarySound(CHANNEL_MUSIC);
      releasePrimarySound(CHANNEL_MUSIC);
   }

   /**
    * Starts a level task (cutscene script) from level pack entry 9. Returns false for a
    * negative index.
    */
   static boolean startLevelTask(int taskIndex) {
      String message = "StartTask(" + taskIndex + ")";
      System.out.println(message);
      if (!taskRunning) {
         taskRunning = true;
         taskFastForward = false;
      }

      if (taskIndex < 0) {
         taskScanIndex = -1;
         taskCameraTargetXFixed8 = 0;
         taskCameraTargetYFixed8 = 0;
         taskCameraMoveFrames = 0;
         return false;
      } else {
         taskScanIndex = 0;
         taskStartOffset = 1;

         for (taskEndOffset = GameLib.readShortLE(levelTaskData, taskStartOffset);
            taskScanIndex < taskIndex;
            taskEndOffset = GameLib.readShortLE(levelTaskData, taskStartOffset)
         ) {
            taskScanIndex++;
            taskStartOffset += 2 + taskEndOffset;
         }

         taskStartOffset += 2;
         String message2 = "TaskLength: " + taskEndOffset + " bytes";
         System.out.println(message2);
         taskEndOffset = taskEndOffset + taskStartOffset;
         taskInstructionOffset = taskStartOffset;
         taskInstructionCount = 0;
         taskWaitFrames = 0;
         taskCameraTargetXFixed8 = 0;
         taskCameraTargetYFixed8 = 0;
         taskCameraMoveFrames = 0;
         taskActors = new Actor[40];
         taskAnimationBases = new int[32];
         taskCameraXFixed8 = logicCameraX << 8;
         taskCameraYFixed8 = cameraY << 8;
         taskSkipEnabled = false;
         return true;
      }
   }

   /** Ends the running level task. */
   static void stopLevelTask() {
      if (!taskRunning) {
          return;
      }
      String message = "StopTask()";
      System.out.println(message);
      taskRunning = false;
      hudBackgroundDirty = true;
      hudValuesDirty = true;
      taskActors = null;
      taskAnimationBases = null;
      taskSkipEnabled = false;
      cameraMode = CAMERA_FOLLOW;
   }

   /** Runs the rest of the level task at once (fast forward), then ends it. */
   private static void skipLevelTask() {
      taskFastForward = true;

      do {
         hudBackgroundDirty = true;
         hudValuesDirty = true;
         stepLevelTask();

         for (int slot = 39; slot >= 0; slot--) {
            Actor actor;
            if ((actor = taskActors[slot]) != null) {
               actor.advanceAnimation(GameLib.frameDeltaMs);
            }
         }
      } while (taskInstructionOffset < taskEndOffset && taskInstructionCount != 0);

      if (taskFastForward && taskDialogActor != null) {
         removeActorPermanently(taskDialogActor);
         taskDialogActor = null;
      }

      stopLevelTask();
   }

   /** PORT (stages125): a cutscene's bars stop the level clock (the 240x320 build; only on a stage checked against its jar). */
   private static boolean stages125ClockStopped;

   /** Runs a task script event. Inlined by the original's optimizer. */
   private static void triggerTaskEvent(int group, int event) {
      String message = "TriggerEvent(" + group + ", " + event + ")...";
      System.out.println(message);
      if (group == TASK_EVENT_PLAYER_CONTROL) {
         switch (event) {
            case 0:
               Player.disabledKeyMask = 0;
               Player.disabledKeyFramesRemaining = 0;
               break;
            case 1:
               Player.disabledKeyMask = 294910;
               Player.disabledKeyFramesRemaining = -1;
               clearKeyMask(KEYMASK_ALL);
               Actor.player.setFacingRelativeSpeed(0, true);
               break;
            case 2:
               Actor.player.drawFlags &= -8388609;
               break;
            case 3:
               Actor.player.drawFlags |= 8388608;
               Actor.player.velX = 0;
               Actor.player.velY = 0;
               break;
            case 4:
               Player.disabledKeyMask = 0;
               Actor.player.drawFlags &= -8388609;
               break;
            case 5:
               Actor.player.freezeControlUpdate();
               break;
            case 6:
               Actor.player.resumeControlUpdate();
         }
      } else if (group == TASK_EVENT_LETTERBOX) {
         // PORT (stages125, docs/STAGES125.md): the 240x320 build stops the level clock while these bars
         // are drawn for a cutscene (events 1, 2, 4, 5) and runs it again with 0, 3, 6 (read in its task
         // events; measured on Chun-Nan act 3: its clock starts after the opening flyover and dialogs)
         stages125ClockStopped = event == 1 || event == 2 || event == 4 || event == 5;
         switch (event) {
            case 0:
               letterboxState = 0;
               letterboxTargetHeight = 0;
               letterboxBarHeight = 0;
               break;
            case 4:
               letterboxTargetHeight = 16;
               letterboxState = 4;
               letterboxBarHeight = 16;
               break;
            case 1:
               letterboxTargetHeight = 70;
               letterboxState = 1;
               letterboxBarHeight = 70;
               break;
            case 5:
               letterboxTargetHeight = 16;
               letterboxState = 5;
               break;
            case 2:
               letterboxTargetHeight = 70;
               letterboxState = 2;
               break;
            case 6:
               letterboxTargetHeight = 16;
               letterboxState = 3;
               break;
            case 3:
               letterboxTargetHeight = 70;
               letterboxState = 3;
               break;
         }
      } else if (group == TASK_EVENT_ACTIVATE_ACTOR) {
         setSoftKeyLabels(-1, -1, true);
         hudValuesDirty = true;
         hudBackgroundDirty = true;
         Actor actor;
         if ((actor = findLevelActorById(event)) != null) {
            actor.activate();
         }
      } else if (group == TASK_EVENT_DEACTIVATE_ACTOR) {
         Actor actor2;
         if ((actor2 = findLevelActorById(event)) != null) {
            actor2.deactivate();
         }
      } else if (group == TASK_EVENT_OVERLAY_ON) {
         screenOverlayState = OVERLAY_ON;
         screenOverlayAmount = 80;
      } else if (group == TASK_EVENT_OVERLAY_FADE_OUT) {
         screenOverlayState = OVERLAY_FADING_OUT;
      } else if (group == TASK_EVENT_OVERLAY_FADE_IN) {
         screenOverlayState = OVERLAY_FADING_IN;
      } else if (group == TASK_EVENT_CAMERA_MODE) {
         cameraMode = event;
         cameraLeadX = 0;
         hudBackgroundDirty = true;
         hudValuesDirty = true;
      } else if (group == TASK_EVENT_MOVE_PLAYER) {
         Player.moveToTaskActorPosition(event);
      } else if (group == TASK_EVENT_BOSS_TO_MARKER) {
         Actor.positionBossAtMarker(event);
      } else if (group == TASK_EVENT_ALLOW_SKIP) {
         if (event == 0) {
            taskSkipEnabled = false;
            setSoftKeyLabels(-1, -1, true);
         } else if (event == 1) {
            taskSkipEnabled = true;
            setSoftKeyLabels(-1, TEXT_SKIP_CUTSCENE, true);
         }
      } else if (group == TASK_EVENT_KEEP_PLAYER_IN_VIEW) {
         if (event == 0) {
            Actor.player.params[Player.P_KEEP_IN_UPDATE_RECT] = 1;
         } else if (event == 1) {
            Actor.player.params[Player.P_KEEP_IN_UPDATE_RECT] = 0;
         }
      } else if (group == TASK_EVENT_REMOVE_ACTOR) {
         Actor actor3;
         if ((actor3 = findLevelActorById(event)) != null) {
            removeActorPermanently(actor3);
         }
      } else if (group == TASK_EVENT_PAUSE_AIR_DRAIN) {
         if (event == 0) {
            pausePlayerMeterDrain = false;
         } else if (event == 1) {
            hudValuesDirty = true;
            hudBackgroundDirty = true;
            pausePlayerMeterDrain = true;
         }
      } else if (group == TASK_EVENT_CAMERA_SHAKE) {
         startCameraShake(0, 3, event);
      } else if (group == TASK_EVENT_FORCE_TOWARD_FACING) {
         Actor.player.forceTowardFacingInputForFrames(event);
      } else if (group == TASK_EVENT_SONIC_SAYS) {
         showTaskDialog(1, event);
      } else if (group == TASK_EVENT_EGGMAN_SAYS) {
         showTaskDialog(2, event);
      } else if (group == TASK_EVENT_CHIP_SAYS) {
         showTaskDialog(3, event);
      } else if (group == TASK_EVENT_DIALOG_WAIT) {
         taskDialogWaitFrames = taskWaitFrames = event;
         taskDialogWaiting = true;
      } else if (group == TASK_EVENT_DIALOG_END) {
         if (taskDialogActor != null) {
            taskDialogActorLeaving = true;
            taskDialogActor.velX = -taskDialogActor.velX;
            taskDialogActor.velY = -taskDialogActor.velY;
            taskDialogActorFrames = 0;
            taskWaitFrames = taskDialogWaitFrames;
            taskDialogWaiting = true;
            taskDialogVisible = true;
         } else {
            taskDialogVisible = false;
         }
      }
   }

   /**
    * Runs the level task for one frame: moves the task camera, animates the task actors, then reads
    * instructions (TASK_OP_ values, see docs/formats/level-tasks.md) until one waits or the
    * task ends.
    */
   private static void stepLevelTask() {
      if (taskInstructionOffset == taskEndOffset && taskWaitFrames == 0) {
         stopLevelTask();
         return;
      } else {
         if (taskCameraMoveFrames > 0) {
            taskCameraXFixed8 = ((taskCameraMoveFrames - 1) * taskCameraXFixed8 + taskCameraTargetXFixed8) / taskCameraMoveFrames;
            taskCameraYFixed8 = ((taskCameraMoveFrames - 1) * taskCameraYFixed8 + taskCameraTargetYFixed8) / taskCameraMoveFrames;
            taskCameraMoveFrames--;
         }

         for (int slot = 0; slot < 40; slot++) {
            Actor actor;
            if ((actor = taskActors[slot]) != null && (actor.drawFlags & 536870912) == 0) {
               actor.advanceAnimation(GameLib.frameDeltaMs);
               actor.applyParamDisplacement();
               if ((actor.drawFlags & 134217728) != 0 && actor.hasAnimationCompleted()) {
                  actor.moveWithCollisionChecks();
                  actor.aframeOffsetXFixed = 0;
                  actor.aframeOffsetYFixed = 0;
               }
            }
         }

         // Read instructions until one waits (returns) or the task ends.
         endOfScript: {
            do {
               if (taskDialogWaiting && taskWaitFrames <= 0 && taskDialogVisible && !taskFastForward) {
                  taskWaitFrames = taskDialogWaitFrames;
               }

               if (taskWaitFrames > 0) {
                  taskWaitFrames--;
                  return;
               }

               if (taskDialogWaiting) {
                  taskDialogWaiting = false;
                  taskDialogVisible = false;
               }

               if (taskInstructionOffset >= taskEndOffset) {
                  break endOfScript;
               }

               int instructionStart = taskInstructionOffset;
               byte opcode = levelTaskData[taskInstructionOffset++];
               taskInstructionCount++;
               switch (opcode) {
                  case TASK_OP_CAMERA_MOVE:
                     short cameraX2 = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     short cameraY2 = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     int moveFrames = levelTaskData[taskInstructionOffset++] & 255;
                     String log = "Camera.MoveTo(" + cameraX2 + ", " + cameraY2 + ", " + moveFrames + ");";
                     System.out.println(log);
                     taskCameraTargetXFixed8 = cameraX2 << 8;
                     taskCameraTargetYFixed8 = cameraY2 << 8;
                     if (moveFrames == 0) {
                        taskCameraXFixed8 = taskCameraTargetXFixed8;
                        taskCameraYFixed8 = taskCameraTargetYFixed8;
                     }

                     taskCameraMoveFrames = moveFrames;
                     break;
                  case TASK_OP_SPRITE_NEW:
                     int newSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int unusedValue = levelTaskData[taskInstructionOffset++] & 255;
                     int spriteIndex = levelTaskData[taskInstructionOffset++] & 255;
                     short newX = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     short newY = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     int newLayer = levelTaskData[taskInstructionOffset++] & 255;
                     String log2 = "Sprite[" + newSlot + "].New(" + unusedValue + ", " + spriteIndex + ", " + newX + ", " + newY + ", " + newLayer + ");";
                     System.out.println(log2);
                     taskActors[newSlot] = new Actor(spriteIndex, newX, newY, newLayer);
                     break;
                  case TASK_OP_SPRITE_DELETE:
                     int deleteSlot = levelTaskData[taskInstructionOffset++] & 255;
                     String log3 = "Sprite[" + deleteSlot + "].Delete();";
                     System.out.println(log3);
                     taskActors[deleteSlot] = null;
                     break;
                  case TASK_OP_ADD_FLAGS:
                     int addSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int addFlags = GameLib.readIntLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 4;
                     String log4 = "Sprite[" + addSlot + "].AddFlags(0x" + Integer.toHexString(addFlags) + ");";
                     System.out.println(log4);
                     taskActors[addSlot].drawFlags |= addFlags;
                     break;
                  case TASK_OP_REMOVE_FLAGS:
                     int removeSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int removeFlags = GameLib.readIntLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 4;
                     String log5 = "Sprite[" + removeSlot + "].RemoveFlags(0x" + Integer.toHexString(removeFlags) + ");";
                     System.out.println(log5);
                     taskActors[removeSlot].drawFlags &= ~removeFlags;
                     break;
                  case TASK_OP_SET_ANIM_FRAME:
                     int frameSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int animIndex;
                     if ((animIndex = levelTaskData[taskInstructionOffset++] & 255) == 255) {
                        animIndex = -1;
                     }

                     int aframeIndex;
                     if ((aframeIndex = levelTaskData[taskInstructionOffset++] & 255) == 255) {
                        aframeIndex = -1;
                     }

                     String log6 = "Sprite[" + frameSlot + "].SetModule(" + animIndex + ", " + aframeIndex + ");";
                     System.out.println(log6);
                     if (animIndex >= 0 || aframeIndex >= 0) {
                        ((Entity)taskActors[frameSlot]).setAnim(animIndex, 0);
                        taskActors[frameSlot].setAFrame(aframeIndex);
                        taskActors[frameSlot].aframeTimer = -1;
                     } else {
                        taskActors[frameSlot].aframeTimer = 0;
                     }
                     break;
                  case TASK_OP_SET_ANIM:
                     int animSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int anim = levelTaskData[taskInstructionOffset++] & 255;
                     String log7 = "Sprite[" + animSlot + "].SetAnim(" + anim + ");";
                     System.out.println(log7);
                     taskActors[animSlot].setAnim(anim, 0);
                     break;
                  case TASK_OP_SET_ANIM_EX:
                     int animExSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int animOffset = levelTaskData[taskInstructionOffset++] & 255;
                     int baseSlot = levelTaskData[taskInstructionOffset++] & 255;
                     String log8 = "Sprite[" + animExSlot + "].SetAnimEx(" + animOffset + ", " + baseSlot + ");";
                     System.out.println(log8);
                     taskActors[animExSlot].setAnim(animOffset + taskAnimationBases[baseSlot], 0);
                     break;
                  case TASK_OP_APPLY_ANIM_OFFSET:
                     int moveSlot = levelTaskData[taskInstructionOffset++] & 255;
                     String log9 = "Sprite[" + moveSlot + "].ApplyAnimOff();";
                     System.out.println(log9);
                     taskActors[moveSlot].moveWithCollisionChecks();
                     break;
                  case TASK_OP_SET_POS:
                     int posSlot = levelTaskData[taskInstructionOffset++] & 255;
                     short posX = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     short posY = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     String log10 = "Sprite[" + posSlot + "].SetPos(" + posX + ", " + posY + ");";
                     System.out.println(log10);
                     taskActors[posSlot].xFixed = posX << 8;
                     taskActors[posSlot].yFixed = posY << 8;
                     break;
                  case TASK_OP_SET_PALETTE:
                     int paletteSlot = levelTaskData[taskInstructionOffset++] & 255;
                     int palette = levelTaskData[taskInstructionOffset++] & 255;
                     String log11 = "Sprite[" + paletteSlot + "].SetPalette(" + palette + ");";
                     System.out.println(log11);
                     taskActors[paletteSlot].stateArg = palette;
                     break;
                  case TASK_OP_WAIT_END_ANIM:
                     int waitSlot = levelTaskData[taskInstructionOffset++] & 255;
                     String log12 = "WaitEndAnim(" + waitSlot + ");";
                     System.out.println(log12);
                     if (!taskActors[waitSlot].hasAnimationCompleted() && !taskFastForward) {
                        taskInstructionOffset = instructionStart;
                        taskInstructionCount--;
                        return;
                     }
                     break;
                  case TASK_OP_WAIT:
                     int waitFrames = levelTaskData[taskInstructionOffset++] & 255;
                     String log13 = "Wait(" + waitFrames + ");";
                     System.out.println(log13);
                     taskWaitFrames = waitFrames;
                     break;
                  case TASK_OP_EVENT:
                     int eventGroup = levelTaskData[taskInstructionOffset++] & 255;
                     int eventArg = levelTaskData[taskInstructionOffset++] & 255;
                     String log14 = "Event(" + eventGroup + ", " + eventArg + ");";
                     System.out.println(log14);
                     triggerTaskEvent(eventGroup, eventArg);
                     break;
                  case TASK_OP_SET_ANIM_BASE:
                     int baseIndex = levelTaskData[taskInstructionOffset++] & 255;
                     int baseValue = levelTaskData[taskInstructionOffset++] & 255;
                     String log15 = "SetAnimBase(" + baseIndex + ", " + baseValue + ");";
                     System.out.println(log15);
                     taskAnimationBases[baseIndex] = baseValue;
                     break;
                  case TASK_OP_SET_PARAMS:
                     int paramSlot = levelTaskData[taskInstructionOffset++] & 255;
                     short param0 = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     short param1 = GameLib.readShortLE(levelTaskData, taskInstructionOffset);
                     taskInstructionOffset += 2;
                     if (taskActors[paramSlot].params == null) {
                        taskActors[paramSlot].params = new int[2];
                     }

                     taskActors[paramSlot].params[Actor.TASK_STEP_X] = param0 << 8;
                     taskActors[paramSlot].params[Actor.TASK_STEP_Y] = param1 << 8;
                     break;
                  case 12:
                  case 13:
                  case 14:
                  case 15:
                  case 16:
                  case 17:
                  case 18:
                  case 19:
                  case 20:
                  case 28:
                  case 32:
                  case 34:
                  case 35:
                  case 36:
                  case 37:
                  case 38:
                  case 39:
                  case 40:
                  case 44:
                  case 45:
                  default:
                     String log16 = "ERROR !!! (Instr: " + taskInstructionCount + ",  OpCodePos: " + taskInstructionOffset + "/" + taskEndOffset + ")";
                     System.out.println(log16);
                     break;
               }
            } while (taskInstructionOffset != taskEndOffset);

            String log17 = "--- END ---";
            System.out.println(log17);
            return;
         }
      }
   }

   /**
    * Opens a cutscene dialog box: speaker 1 is Sonic (or the Werehog), 2 Eggman and 3 Chip, who
    * flies
    * in. The box grows out of the speaker; the text is split into pages of two lines.
    */
   private static void showTaskDialog(int speaker, int textId) {
      dialogSpeakerSlot = speaker;
      dialogMessageTextId = textId;
      taskDialogVisible = true;
      taskDialogActorLeaving = false;
      if (dialogSpeakerSlot < 3 && taskActors[dialogSpeakerSlot] != null) {
         taskDialogX = (taskActors[dialogSpeakerSlot].xFixed >> 8) - Entity.getScrollX(Entity.MAP_LAYER_MAIN);
         taskDialogY = (taskActors[dialogSpeakerSlot].yFixed >> 8) - (Entity.getScrollY(Entity.MAP_LAYER_MAIN) - viewOffsetY) - 7;
         if (taskDialogX > GameLib.getScreenWidth() >> 1) {
            taskDialogX -= 48;
         }
      } else if (dialogSpeakerSlot == 3) {
         if (taskDialogActor == null) {
            (taskDialogActor = Actor.createDynamicActor(68, 41, Actor.player.xFixed >> 8, (Actor.player.yFixed >> 8) - 20, null)).velX = 512;
            taskDialogActor.velY = -512;
            taskDialogActor.layer = Actor.player.layer;
            taskDialogActor.drawFlags |= -1073741824;
            taskDialogActor.setAnim(1, 6);
            taskDialogActorFrames = 0;
         } else {
            taskDialogActorFrames = 16;
         }

         taskDialogX = (taskDialogActor.xFixed >> 8) - Entity.getScrollX(Entity.MAP_LAYER_MAIN);
         taskDialogY = (taskDialogActor.yFixed >> 8) - (Entity.getScrollY(Entity.MAP_LAYER_MAIN) - viewOffsetY) - 7;
         if (taskDialogX > GameLib.getScreenWidth() >> 1) {
            taskDialogX -= 48;
         }
      }

      taskDialogStepX = (0 - taskDialogX) / 7;
      taskDialogStepY = (0 - taskDialogY) / 7;
      taskDialogWidth = 48;
      taskDialogHeight = 7;
      int messageTextId = dialogMessageTextId;
      String text = "\\4" + GameLib.getText(TEXT_SPEAKER_SONIC).toUpperCase() + " \\1" + GameLib.getText(messageTextId).toUpperCase();
      if (dialogSpeakerSlot == 1 && (Player.abilityFlags & 1) != 0) {
         text = "\\4" + GameLib.getText(TEXT_SPEAKER_WEREHOG).toUpperCase() + " \\1" + GameLib.getText(messageTextId).toUpperCase();
      } else if (dialogSpeakerSlot == 2) {
         text = "\\4" + GameLib.getText(TEXT_SPEAKER_EGGMAN).toUpperCase() + " \\1" + GameLib.getText(messageTextId).toUpperCase();
      } else if (dialogSpeakerSlot == 3) {
         text = "\\4" + GameLib.getText(TEXT_SPEAKER_CHIP).toUpperCase() + " \\1" + GameLib.getText(messageTextId).toUpperCase();
      }

      currentWrappedText = text;
      currentWrappedText = fontSprites[0].wrapText(currentWrappedText, GameLib.getScreenWidth() - 10);
      int pageStart = 0;
      int searchPos = 0;
      int lineCount = 0;

      do {
         lineCount++;
         if ((searchPos = currentWrappedText.indexOf(10, searchPos)) < 0 || searchPos == currentWrappedText.length() - 1) {
            searchPos = -1;
         } else {
            searchPos++;
         }
      } while (searchPos >= 0);

      int pageCount;
      String[] pages = new String[pageCount = (lineCount >> 1) + lineCount % 2];

      for (int i = 0; i < pageCount; i++) {
         pages[i] = "";
      }

      int lineEnd = 0;

      for (int page = 0; page < pageCount; page++) {
         int pageLines = 0;

         do {
            pageLines++;
            if ((lineEnd = currentWrappedText.indexOf(10, lineEnd)) < 0 || lineEnd == currentWrappedText.length() - 1) {
               lineEnd = currentWrappedText.length();
               pages[page] += currentWrappedText.substring(pageStart, lineEnd);
               pageLines = 2;
            } else {
               pages[page] += currentWrappedText.substring(pageStart, lineEnd) + '\n';
               pageStart = ++lineEnd;
            }
         } while (pageLines < 2);
      }

      taskDialogPages = pages;
      taskDialogPage = 0;
      taskDialogPageCount = taskDialogPages.length;
   }

   /** Draws a filled panel with rounded corners in a color, line by line. */
   private static void drawRoundedPanel(Graphics g, int x, int y, int width, int height, int color) {
       boolean unusedFlag = false;
       int lineColor = color;
       boolean unusedFlag2 = false;
       int savedColor = g.getColor();
       for (int row = 0; row < height; row++) {
           byte inset = 0;
           if (row == 0 || row == height - 1) {
               inset = 5;
           }
           if (row == 1 || row == height - 2) {
               inset = 3;
           }
           if (row == 2 || row == height - 3) {
               inset = 2;
           }
           if (row == 3 || row == height - 4) {
               inset = 1;
           }
           if (row == 4 || row == height - 5) {
               inset = 1;
           }
           if (row == 0) {
               g.setColor(lineColor);
               g.drawLine(x + inset, y, x + width - inset, y);
           } else if (row == height - 1) {
               g.setColor(lineColor);
               g.drawLine(x + inset, y + row, x + width - inset, y + row);
           } else {
               g.setColor(lineColor);
               g.drawLine(x + inset, y + row, x + inset + 1, y + row);
               g.drawLine(x + inset + 2, y + row, x + width - inset - 2, y + row);
               g.setColor(lineColor);
               g.drawLine(x + width - inset - 1, y + row, x + width - inset, y + row);
           }
       }
       g.setColor(savedColor);
   }

   /**
    * Adds an id with a 3000 ms timer to the three timed slots, dropping the oldest when all are
    * used.
    * Nothing reads the slots; probably a leftover of on-screen messages.
    */
   static void queueTimedId(int id, int unused) {
      int[][] slots = new int[][]{{-1, 0}, {-1, 0}, {-1, 0}};
      int used = 0;

      for (int i = 0; i < timedIdSlots.length; i++) {
         if (timedIdSlots[i][TIMED_SLOT_ID] != -1) {
            slots[used] = timedIdSlots[i];
            used++;
         }
      }

      timedIdSlots = slots;
      if (used == timedIdSlots.length) {
         int k = 0;

         for (int j = 1; j < timedIdSlots.length; j++) {
            slots[k] = timedIdSlots[j];
            k++;
         }

         slots[k][TIMED_SLOT_ID] = id;
         slots[k][TIMED_SLOT_MS_LEFT] = 3000;
         timedIdSlots = slots;
      } else {
         timedIdSlots[used][TIMED_SLOT_ID] = id;
         timedIdSlots[used][TIMED_SLOT_MS_LEFT] = 3000;
      }
   }

   /** Formats a time as "m : ss : hh" (minutes, seconds, hundredths). */
   private static String formatElapsedTime(long timeMs) {
      long minutes = timeMs / 1000L / 60L;
      long seconds = timeMs / 1000L - minutes * 60L;
      long hundredths = (timeMs - seconds * 1000L - minutes * 60L * 1000L) / 10L;
      String secondsText;
      if (seconds < 10L) {
         secondsText = "0" + seconds;
      } else {
         secondsText = "" + seconds;
      }

      return minutes + " : " + secondsText + " : " + hundredths;
   }

   /** Formats a best time, or dashes when there is none. */
   private static String formatRecordTime(long timeMs) {
      String emptyText = "--  :  --  :  --";
      if (timeMs <= 0L) {
          return emptyText;
      } else {
          return formatElapsedTime(timeMs);
      }
   }

   /**
    * Called when the player reaches the goal: goes to the level results, or to the time attack
    * result.
    */
   static void onLevelCompleted() {
      timeTrialFailed = false;
      resultTimeMs = levelElapsedMs;
      if (timeTrialMode) {
         ExtrasHooks.onTimeAttackFinished(levelIndex, levelElapsedMs); // PORT (extras): the ghost run
         requestedLoadKind = LOAD_UNLOAD_LEVEL;
         deferredGameState = STATE_TIME_ATTACK_RESULT;
         requestGameState(STATE_LOADING);
         return;
      } else {
         stopPrimarySound(CHANNEL_MUSIC);
         releasePrimarySound(CHANNEL_MUSIC);
         requestGameState(STATE_LEVEL_RESULTS);
      }
   }

   /**
    * Called when the player has no lives left: goes to the level failed screen, or to the time
    * attack
    * result.
    */
   static void onLevelFailed() {
      timeTrialFailed = true;
      resultTimeMs = 0L;
      if (timeTrialMode) {
         requestedLoadKind = LOAD_UNLOAD_LEVEL;
         deferredGameState = STATE_TIME_ATTACK_RESULT;
         requestGameState(STATE_LOADING);
         return;
      } else {
         stopPrimarySound(CHANNEL_MUSIC);
         releasePrimarySound(CHANNEL_MUSIC);
         playGameSound(CHANNEL_MUSIC, SOUND_LEVEL_FAILED, false);
         requestGameState(STATE_LEVEL_FAILED);
      }
   }

   // ---------------------------------------------------------------------------------------
   // Widescreen (port addition, not original code). The original screen is 176 x 220; the port
   // runs at a wider screen (GameLib.chooseScreenWidth) with the same height. Everything below is
   // a no-op on a 176-pixel screen, so the original picture is unchanged there.
   // ---------------------------------------------------------------------------------------

   /** Widescreen: the original screen width; layouts made for it are centered or spread. */
   private static final int BASE_WIDTH = 176;
   /** Widescreen: the alpha (0-255) of the black laid over the mirrored art next to the picture. */
   private static final int WIDE_SIDE_DIM_ALPHA = 0x90;
   /** Widescreen: the alpha the black over the mirrored art reaches further out. */
   private static final int WIDE_SIDE_DIM_MAX_ALPHA = 0xF0;
   /** Widescreen: how many pixels out from the picture the black reaches WIDE_SIDE_DIM_MAX_ALPHA. */
   private static final int WIDE_SIDE_DIM_RAMP = 110;
   /** Widescreen: a strip of translucent black for dimming the sides (made on first use). */
   private static javax.microedition.lcdui.Image wideDimImage;

   /** Widescreen: the clip saved by paintSpread and by drawTitleArt (x, y, width, height). */
   private static int[] wideSpreadClip = new int[4];
   private static int[] wideTitleClip = new int[4];

   /** Widescreen: stores the clip of {@code g} in {@code clip} (x, y, width, height) and returns it. */
   private static int[] saveClip(Graphics g, int[] clip) {
      clip[0] = g.getClipX();
      clip[1] = g.getClipY();
      clip[2] = g.getClipWidth();
      clip[3] = g.getClipHeight();
      return clip;
   }

   /** Widescreen: how many pixels the screen is wider than the original 176 (0 on the original). */
   static int wideExtra() {
      return GameLib.getScreenWidth() - BASE_WIDTH;
   }

   /** Widescreen: the x offset that centers a layout made for the 176-pixel screen. */
   static int wideCenter() {
      return GameLib.getScreenWidth() - BASE_WIDTH >> 1;
   }

   /**
    * Widescreen: {@code base} scaled by the screen width over 176 (rounded down), for sizes that
    * should grow with the view (actor list sizes); {@code base} on the original screen.
    */
   /** PORT (stages125): the 240x320 build's screen in game pixels (its 240 x 320) and its near margin (70% of its 240). */
   static final int S125_VIEW_W = 192, S125_VIEW_H = 256, S125_NEAR = 134;
   /**
    * PORT (stages125): how far from the player level actors are made (and, plus 16, dropped): the view
    * as in the game; on a 240x320 stage far enough that every actor its build would move (its near
    * rectangle around its camera) is there.
    */
   static int spawnReachX() {
      // widescreen: and every actor the wider picture can show (the player can be near one side of it), so that
      // it is drawn (Game.stages125DrawRect); out of that build's rectangles it does not move
      return unleashed.stages125.Stages125.playing(levelIndex) ? Math.max(S125_VIEW_W + S125_NEAR + 64, viewWidth + 64) : viewWidth;
   }

   static int spawnReachY() {
      return unleashed.stages125.Stages125.playing(levelIndex) ? S125_VIEW_H + S125_NEAR + 64 : viewHeight;
   }

   /** PORT (stages125): dropped actors of a 240x320 stage, by their record (see Actor.stages125CopyState). */
   private static final java.util.Map<short[], Actor> stages125Kept = new java.util.IdentityHashMap<short[], Actor>();

   /** PORT (stages125): on a 240x320 stage keeps a copy of a level actor that is about to be dropped. */
   private static void stages125KeepActor(Actor actor) {
      if (!unleashed.stages125.Stages125.playing(levelIndex) || actor == Actor.player) {
         return;
      }
      short[][] records = actor.uniqueId > DYNAMIC_ID_BASE ? dynamicActorParams : levelActorParams;
      if (actor.dynamicSlot < 0 || records == null || actor.dynamicSlot >= records.length || records[actor.dynamicSlot] == null) {
         return;
      }
      Actor copy = new Actor();
      copy.stages125CopyState(actor);
      stages125Kept.put(records[actor.dynamicSlot], copy);
   }

   /** PORT (stages125): puts back the state of a dropped actor of a 240x320 stage made again from its record. */
   private static void stages125RestoreActor(short[] record, Actor actor) {
      if (actor == null || stages125Kept.isEmpty()) {
         return;
      }
      Actor kept = stages125Kept.remove(record);
      if (kept != null && unleashed.stages125.Stages125.playing(levelIndex)) {
         actor.stages125CopyState(kept);
      }
   }

   /** PORT (stages125): forgets the kept actors (a new level or a restart makes every record new). */
   static void stages125ForgetActors() {
      stages125Kept.clear();
   }

   /**
    * PORT (stages125): an actor list size: on a 240x320 stage 127 (the most a byte pool index holds), as
    * its actors are made farther out (spawnReachX); the given size otherwise.
    */
   static int stages125Capacity(int size) {
      return unleashed.stages125.Stages125.current() >= 0 ? Math.max(size, 127) : size;
   }

   static int scaleToWidth(int base) {
      return base * GameLib.getScreenWidth() / BASE_WIDTH;
   }

   /**
    * Widescreen: makes the picture's camera (cameraX) from the original's camera (logicCameraX)
    * and fills logicViewRect. The wider view is centered on the original one and moved further
    * in the running direction, in proportion to the original look-ahead (cameraLeadX), so the
    * player stays at the same part of the screen as in the original. It is kept within the
    * camera bounds (when the original camera is) and the map; a camera region narrower than
    * the screen is centered. On the original screen cameraX is logicCameraX.
    */
   static void updateWideCamera() {
      int extra = wideExtra();
      cameraX = logicCameraX;
      if (extra > 0) {
         int x = logicCameraX - (extra >> 1) + cameraLeadX * extra / BASE_WIDTH;
         if (cameraMaxX < cameraMinX) {
            x = cameraMinX + cameraMaxX >> 1;
         } else if (logicCameraX >= cameraMinX && logicCameraX <= cameraMaxX + extra) {
            x = clampInt(x, cameraMinX, cameraMaxX);
         }
         int mapMaxX = (mapWidthTiles << 4) - viewWidth;
         cameraX = mapMaxX < 0 ? mapMaxX >> 1 : clampInt(x, 0, mapMaxX);
      }
      logicViewRect[Entity.BOX_LEFT] = logicCameraX << 8;
      logicViewRect[Entity.BOX_TOP] = cameraY << 8;
      logicViewRect[Entity.BOX_RIGHT] = logicCameraX + BASE_WIDTH << 8;
      logicViewRect[Entity.BOX_BOTTOM] = cameraY + viewHeight << 8;
   }

   /**
    * Widescreen: blacks out the columns of the level view left and right of the map, for a map
    * narrower than the screen (none of the retail levels is).
    */
   static void blankOutsideMap() {
      int mapRight = (mapWidthTiles << 4) - cameraX;
      GameLib.setColor(0);
      if (cameraX < 0) {
         GameLib.fillRect(0, viewOffsetY, -cameraX, viewHeight);
      }
      if (mapRight < viewWidth) {
         GameLib.fillRect(mapRight, viewOffsetY, viewWidth - mapRight, viewHeight);
      }
   }

   /**
    * Widescreen: while a camera region holds the player (boss arenas and other locked areas), fills
    * the parts of the wider picture beyond the region's edges, which the player can't enter
    * (Actor.enforceHorizontalCameraBounds stops the player 24 pixels inside them), with a wall: the
    * arena's ground fill (the tiles under its floor) repeated from the floor up and from the edge out,
    * with the bigger of the level's own wall blocks near the region (solid, drawn tiles above the
    * floor past either edge, as the lion pillar in the Apotos boss) once on it, at its own height. With no such block in the level within 40 tiles, the part is blacked out. On the
    * original screen the region is never narrower than the view, so its edges were the screen's
    * edges; in a wider view the level beyond them showed as open ground behind an invisible wall.
    * Drawing only.
    *
    * @param bands true when the stage is also drawn in the bands under the MOBILE HUD
    */
   static void drawArenaWalls(boolean bands) {
      Actor region = activeCameraRegionActor;
      if (region == null || region.state != 1 || Actor.player == null) {
         return;
      }
      int limits = region.params[Actor.CAMERA_REGION_LIMITS];
      int leftEdge = cameraMinX;
      int rightEdge = cameraMaxX + viewWidth;
      int leftWidth = (limits & 1) != 0 ? Math.min(leftEdge - cameraX, viewWidth) : 0; // CAMERA_LIMIT_LEFT
      int rightX = (limits & 4) != 0 ? Math.max(rightEdge - cameraX, 0) : viewWidth; // CAMERA_LIMIT_RIGHT
      if (leftWidth <= 0 && rightX >= viewWidth) {
         return;
      }
      int floorRow = Actor.player.yFixed >> 12; // the player's tile row; the wall goes down to the floor under it
      while (floorRow < layerHeightTiles - 1 && getCollisionTileCode((Actor.player.xFixed >> 12), floorRow) != 1) {
         floorRow++;
      }
      int[] pastRight = findWallBlock(rightEdge >> 4, 1, floorRow);
      int[] pastLeft = findWallBlock((leftEdge - 1) >> 4, -1, floorRow);
      // the wall: the ground under the arena's floor (its fill tiles) stood up from the floor, with
      // the bigger of the level's own wall blocks near the region once on it, at its own height
      int[] block = groundFill(leftEdge, rightEdge, floorRow);
      int[] deco = pastRight == null ? pastLeft : pastLeft == null ? pastRight : pastLeft[3] * pastLeft[1] > pastRight[3] * pastRight[1] ? pastLeft : pastRight;
      if (block == null) {
         block = deco;
         deco = null;
      }
      int[] rightBlock = block;
      int[] leftBlock = block;
      int top = bands ? 0 : viewOffsetY;
      int height = bands ? GameLib.getScreenHeight() : viewHeight;
      int floorY = (floorRow << 4) - cameraY + viewOffsetY; // screen y of the floor's top
      int[] clip = saveClip(GameLib.graphics, new int[4]);
      if (rightX < viewWidth) {
         GameLib.setClip(rightX, top, viewWidth - rightX, height);
         if (rightBlock != null) {
            drawWallBlock(rightBlock, rightX, true, top, floorY);
            if (deco != null) {
               drawBlockOnce(deco, rightX, true);
            }
         } else {
            GameLib.setColor(0);
            GameLib.fillRect(rightX, top, viewWidth - rightX, height);
         }
      }
      if (leftWidth > 0) {
         GameLib.setClip(0, top, leftWidth, height);
         if (leftBlock != null) {
            drawWallBlock(leftBlock, leftWidth, false, top, floorY);
            if (deco != null) {
               drawBlockOnce(deco, leftWidth, false);
            }
         } else {
            GameLib.setColor(0);
            GameLib.fillRect(0, top, leftWidth, height);
         }
      }
      GameLib.setClip(clip[0], clip[1], clip[2], clip[3]);
   }

   /** Widescreen: the arena's ground fill: up to 3 rows under the floor's top row, 4 columns inside the region. */
   static int[] groundFill(int leftEdge, int rightEdge, int floorRow) {
      int col = (rightEdge >> 4) - 4;
      int first = floorRow + 1;
      int rows = 0;
      while (rows < 3 && first + rows < layerHeightTiles && Entity.hasTile(1, col, first + rows) && getCollisionTileCode(col, first + rows) == 1) {
         rows++;
      }
      if (rows == 0) {
         first = floorRow;
         rows = 1;
         if (!Entity.hasTile(1, col, first)) {
            return null;
         }
      }
      return new int[] {col, 4, first, rows};
   }

   /** Widescreen: {@code block} once, at its own height in the level, against the edge. */
   private static void drawBlockOnce(int[] block, int edge, boolean right) {
      for (int r = 0; r < block[3]; r++) {
         int y = ((block[2] + r) << 4) - cameraY + viewOffsetY;
         for (int c = 0; c < block[1]; c++) {
            int x = right ? edge + 16 * c : edge - 16 * (block[1] - c);
            Entity.drawTileAt(GameLib.graphics, 1, block[0] + c, block[2] + r, x, y);
         }
      }
   }

   /**
    * Widescreen: layer 1's tiles of {@code block} (first column, columns, first row, rows) repeated
    * from screen x {@code edge} outwards (to the right if {@code right}, else to the left), with the
    * block's bottom row on the floor's top ({@code floorY}), up to {@code top}.
    */
   private static void drawWallBlock(int[] block, int edge, boolean right, int top, int floorY) {
      int cols = block[1], rows = block[3];
      int nx = (right ? viewWidth - edge : edge) / 16 + 1;
      int ny = (floorY - top) / 16 + 1;
      for (int j = 0; j < ny; j++) {
         int row = block[2] + rows - 1 - j % rows; // from the floor up, the block's rows from its bottom
         int y = floorY - 16 * (j + 1);
         for (int i = 0; i < nx; i++) {
            int col = right ? block[0] + i % cols : block[0] + cols - 1 - i % cols;
            int x = right ? edge + 16 * i : edge - 16 * (i + 1);
            Entity.drawTileAt(GameLib.graphics, 1, col, row, x, y);
         }
      }
   }

   /**
    * Widescreen: the nearest block of solid, drawn tiles (at least 3 rows high) above row {@code floorRow},
    * looking from column {@code col} in direction {@code dir} for at most 40 columns: {first column,
    * columns, first row, rows}, or null.
    */
   static int[] findWallBlock(int col, int dir, int floorRow) {
      for (int n = 0; n < 40 && col >= 0 && col < mapWidthTiles; n++, col += dir) {
         int bottom = floorRow - 1;
         while (bottom >= 0 && getCollisionTileCode(col, bottom) != 1) {
            bottom--;
         }
         if (bottom < 0) {
            continue;
         }
         int first = bottom;
         while (first > 0 && getCollisionTileCode(col, first - 1) == 1) {
            first--;
         }
         while (first <= bottom && !Entity.hasTile(1, col, first)) { // solid but not drawn: not part of the wall's look
            first++;
         }
         while (bottom >= first && !Entity.hasTile(1, col, bottom)) {
            bottom--;
         }
         if (bottom - first + 1 < 3) {
            continue;
         }
         int c0 = col, c1 = col;
         while (c0 - 1 >= 0 && getCollisionTileCode(c0 - 1, bottom) == 1 && getCollisionTileCode(c0 - 1, first) == 1) {
            c0--;
         }
         while (c1 + 1 < mapWidthTiles && getCollisionTileCode(c1 + 1, bottom) == 1 && getCollisionTileCode(c1 + 1, first) == 1) {
            c1++;
         }
         return new int[] {c0, c1 - c0 + 1, first, bottom - first + 1};
      }
      return null;
   }

   /**
    * Widescreen: paints {@code anim} of {@code sprite} at ({@code x}, {@code y}) clipped to the
    * rectangle x0..x1-1, y0..y1-1 intersected with the clip ({@code clip}: x, y, width, height).
    */
   private static void paintClippedPiece(Graphics g, Sprite sprite, int anim, int x, int y, int x0, int x1, int y0, int y1, int[] clip) {
      int left = Math.max(x0, clip[0]);
      int top = Math.max(y0, clip[1]);
      int right = Math.min(x1, clip[0] + clip[2]);
      int bottom = Math.min(y1, clip[1] + clip[3]);
      if (left < right && top < bottom) {
         g.setClip(left, top, right - left, bottom - top);
         sprite.paintAFrame(g, anim, 0, x, y, 0, 0, 0);
      }
   }

   /**
    * Widescreen: fills screen columns {@code from}..{@code to}-1 of a spread paint by repeating
    * the {@code period} layout columns left of {@code cut} (which the part ending at the cut
    * shows with offset {@code offset}), continuing the pattern to the right.
    */
   private static void paintRepeatedColumns(Graphics g, Sprite sprite, int anim, int x, int y, int cut, int offset, int period, int from, int to, int y0, int y1, int[] clip) {
      for (int shift = offset + period; cut - period + shift < to; shift += period) {
         int stripLeft = Math.max(cut - period + shift, from);
         int stripRight = Math.min(cut + shift, to);
         paintClippedPiece(g, sprite, anim, x + shift, y, stripLeft, stripRight, y0, y1, clip);
      }
   }

   /**
    * Widescreen: paints screen rows {@code y0}..{@code y1}-1 of {@code anim} of {@code sprite},
    * a picture laid out for the 176-pixel screen with its anchor at ({@code x}, {@code y}) in
    * that layout, across the whole wide screen without stretching any pixel: layout columns
    * left of {@code cut1} stay at the left edge, columns from {@code cut2} on go to the right
    * edge, and columns between them (if {@code cut1 < cut2}) go to the middle. The gaps that
    * opens are filled by repeating the {@code period} layout columns left of each cut, so the
    * caller picks cuts where those columns are the same (or repeat with that period). Paints
    * within the current clip, which it restores. On the original screen this is a plain paint.
    */
   static void paintSpread(Graphics g, Sprite sprite, int anim, int x, int y, int y0, int y1, int cut1, int cut2, int period) {
      int extra = wideExtra();
      if (extra == 0) {
         sprite.paintAFrame(g, anim, 0, x, y, 0, 0, 0);
         return;
      }
      int[] clip = saveClip(g, wideSpreadClip);
      int middle = cut1 < cut2 ? extra >> 1 : extra;
      paintClippedPiece(g, sprite, anim, x, y, -1000, cut1, y0, y1, clip);
      paintRepeatedColumns(g, sprite, anim, x, y, cut1, 0, period, cut1, cut1 + middle, y0, y1, clip);
      if (cut1 < cut2) {
         paintClippedPiece(g, sprite, anim, x + middle, y, cut1 + middle, cut2 + middle, y0, y1, clip);
         paintRepeatedColumns(g, sprite, anim, x, y, cut2, middle, period, cut2 + middle, cut2 + extra, y0, y1, clip);
      }
      paintClippedPiece(g, sprite, anim, x + extra, y, cut2 + extra, 1000 + extra, y0, y1, clip);
      g.setClip(clip[0], clip[1], clip[2], clip[3]);
   }

   /**
    * Widescreen: paints menu bar {@code anim} of menuSprites (0 and 2: title bars, 1 and 3:
    * bottom bars, 18: the time attack title bar), drawn centered at height {@code y}, across the
    * screen width: these bars are the same from layout column 28 to 146, so the columns from 100
    * on move to the right edge and the gap repeats columns 84 to 99.
    */
   static void paintMenuBar(Graphics g, int anim, int y) {
      paintSpread(g, menuSprites, anim, BASE_WIDTH >> 1, y, -1000, 1000, 100, 100, 16);
   }

   /**
    * Widescreen: paints HUD anim {@code anim} (hudSprites, laid out for the 176 x 220 screen with
    * its anchor at the center) pinned to the wide screen's edges: in the top bar the lives stay
    * left, the timer frame goes to the middle and the end cap right; in the bottom bar the ring
    * counter stays left, the end goes right and the meters get longer (normal HUD: from column
    * 64; boss HUD: from columns 64 and 112, so both short meters grow by half). Things in the
    * level view (the countdown gauge) stay at the left.
    */
   static void paintHud(Graphics g, int anim) {
      int height = GameLib.getScreenHeight();
      if (wideExtra() == 0) {
         hudSprites.paintAFrame(g, anim, 0, GameLib.getScreenWidth() >> 1, height >> 1, 0, 0, 0);
         return;
      }
      int x = BASE_WIDTH >> 1;
      int y = height >> 1;
      paintSpread(g, hudSprites, anim, x, y, -1000, 18, 40, 136, 8);
      paintSpread(g, hudSprites, anim, x, y, 18, height - 34, 1000, 1000, 8);
      if (Actor.bossActor != null) {
         paintSpread(g, hudSprites, anim, x, y, height - 34, 1000, 64, 112, 16);
      } else {
         paintSpread(g, hudSprites, anim, x, y, height - 34, 1000, 64, 64, 16);
      }
   }

   /**
    * PORT (HUD = MOBILE, docs/ART.md): the HUD step of drawLevelAndHud with the 240x320 jar's HUD.
    * When {@code tick} (no cutscene dialog), the clock and the ring cap advance exactly as in the
    * Classic step; the values are worked out as the Classic step does and handed to
    * unleashed.hdart.MobileHud, which only draws (the timer in the 240x320 HUD's own format,
    * "1 : 02 . 7", from the same clock). The stage itself fills the bands above and below the
    * level view (Entity.bandTop / bandBottom), so the HUD hangs over the picture as on that build.
    */
   private static void paintMobileHud(boolean tick) {
      Player player = Actor.player;
      if (tick) {
         if (levelElapsedMs == 0L && unleashed.stages125.Stages125.playing(levelIndex) && !stages125ClockStopped) {
            // PORT (stages125, docs/STAGES125.md): the 240x320 build's clock starts on the update the
            // stage's opening dialog closes (after an opening cutscene's bars), one update before this one's
            levelElapsedMs = GameLib.frameDeltaMs;
         }
         if (!(stages125ClockStopped && unleashed.stages125.Stages125.scalesPlayer())) { // PORT (stages125): see stages125ClockStopped
            levelElapsedMs = levelElapsedMs + GameLib.frameDeltaMs;
         }
         if (levelElapsedMs > 599000L) {
            levelElapsedMs = 599000L;
         }
         levelTimerText = formatElapsedTime(levelElapsedMs);
         if (player.params[Player.P_RINGS] >= 999) {
            player.params[Player.P_RINGS] = 999;
         }
      }
      int rings = Math.min(player.params[Player.P_RINGS], 999);
      String ringText = "" + rings / 100 + rings / 10 % 10 + rings % 10;
      int speedX = Math.abs(player.velX >> 8);
      int speedY = Math.abs(player.velY >> 8);
      boolean boss = Actor.bossActor != null;
      int bossDen = levelIndex == LAST_LEVEL_INDEX && isBossStage(levelIndex) ? 6 : 8;
      unleashed.hdart.MobileHud.paint(GameLib.graphics, GameLib.getScreenWidth(), GameLib.getScreenHeight(), player.params[Player.P_LIVES],
         unleashed.hdart.MobileHud.timeText(levelElapsedMs), ringText,
         speedX * speedX + speedY * speedY, 484, player.params[Player.P_ENERGY], 100, boss, boss ? Actor.bossActor.params[Actor.BOSS_HEALTH] : 0, bossDen,
         player.params[Player.P_AIR_LEFT], 20000, unleashed.hdart.HdArt.animClockMs());
   }

   /**
    * Widescreen: on the original screen, paints title background {@code anim} at (88, 110).
    * On a wider screen it is centered, and the sides show the art without the logo (anim 1)
    * mirrored, so it continues from the picture's edges, and dimmed.
    */
   static void drawTitleArt(int anim) {
      Graphics g = GameLib.graphics;
      // PORT (MENU BACKGROUND, docs/GAME-CHANGES.md "Menu backgrounds"): NIGHT CITY, DAY & NIGHT or a STAGE
      // in place of the menu art (animation 1); false with ORIGINAL, the default: the art as below
      if (anim == 1 && MenuBackgrounds.drawBackdrop(g, gameState)) {
         return;
      }
      int center = wideCenter();
      if (wideExtra() == 0) {
         titleBackgroundSprite.paintAFrame(g, anim, 0, 88, 110, 0, 0, 0);
         return;
      }
      int width = GameLib.getScreenWidth();
      int height = GameLib.getScreenHeight();
      // PORT (MENU EFFECTS): what fills the sides; OFF (the default): the dimmed mirrored art, as before
      int effect = MenuBackgrounds.sideEffect(g, width, height);
      int[] clip = saveClip(g, wideTitleClip);
      paintClippedPiece(g, titleBackgroundSprite, anim, center + 88, 110, center, center + BASE_WIDTH, 0, height, clip);
      if (effect == unleashed.port.MenuLook.PATTERN) {
         MenuBackgrounds.drawPattern(g, center, center + BASE_WIDTH, width, height);
         g.setClip(clip[0], clip[1], clip[2], clip[3]);
         return;
      }
      // Mirrored copies (flip X) end at the picture's left edge and start at its right edge.
      paintFlippedPiece(g, center - 88, 0, center, clip);
      paintFlippedPiece(g, center + BASE_WIDTH + 88, center + BASE_WIDTH, width, clip);
      if (effect != unleashed.port.MenuLook.OFF) {
         MenuBackgrounds.reworkSides(g, effect, center, center + BASE_WIDTH, width, height);
         g.setClip(clip[0], clip[1], clip[2], clip[3]);
         return;
      }
      dimWideSides(g, 0, center, clip, true);
      dimWideSides(g, center + BASE_WIDTH, width, clip, false);
      g.setClip(clip[0], clip[1], clip[2], clip[3]);
   }

   /** Widescreen: paints title anim 1 mirrored at x (y 110), clipped to columns x0..x1-1. */
   private static void paintFlippedPiece(Graphics g, int x, int x0, int x1, int[] clip) {
      int left = Math.max(x0, clip[0]);
      int right = Math.min(x1, clip[0] + clip[2]);
      if (left < right) {
         g.setClip(left, clip[1], right - left, clip[3]);
         titleBackgroundSprite.paintAFrame(g, 1, 0, x, 110, 1, 0, 0);
      }
   }

   /**
    * Widescreen: lays translucent black over screen columns x0..x1-1 (within the clip), darker
    * further from the picture: {@code fromRight} when the picture is right of the columns.
    */
   private static void dimWideSides(Graphics g, int x0, int x1, int[] clip, boolean fromRight) {
      int left = Math.max(x0, clip[0]);
      int right = Math.min(x1, clip[0] + clip[2]);
      if (left >= right) {
         return;
      }
      if (wideDimImage == null) {
         // One 20-row strip, BASE_WIDTH wide, for the right side (darker to the right).
         int[] pixels = new int[BASE_WIDTH * 20];
         for (int x = 0; x < BASE_WIDTH; x++) {
            int alpha = Math.min(WIDE_SIDE_DIM_MAX_ALPHA, WIDE_SIDE_DIM_ALPHA + x * (WIDE_SIDE_DIM_MAX_ALPHA - WIDE_SIDE_DIM_ALPHA) / WIDE_SIDE_DIM_RAMP);
            for (int y = 0; y < 20; y++) {
               pixels[y * BASE_WIDTH + x] = alpha << 24;
            }
         }
         wideDimImage = javax.microedition.lcdui.Image.createRGBImage(pixels, BASE_WIDTH, 20, true);
      }
      g.setClip(left, clip[1], right - left, clip[3]);
      int height = GameLib.getScreenHeight();
      for (int y = 0; y < height; y += 20) {
         if (fromRight) {
            // Mirrored strip (transform 2 = TRANS_MIRROR), ending at x1.
            g.drawRegion(wideDimImage, 0, 0, BASE_WIDTH, 20, 2, x1 - BASE_WIDTH, y, 20);
         } else {
            g.drawImage(wideDimImage, x0, y, 20);
         }
      }
   }

   // ---- Extras (docs/EXTRAS.md): options the port adds; each does nothing unless switched on ----

   /**
    * Extras, "skip night stages": in story mode, a Werehog stage about to start is counted as
    * cleared (its emeralds are given, the next stage is unlocked) and the next day stage starts
    * instead. Called when the stage intro opens. The save then holds what clearing the night stage
    * would have written, so it stays valid with the option off again.
    */
   private static void extrasSkipNightStages() {
      if (!unleashed.port.Extras.skipNightStages || timeTrialMode || levelIndex < 0) {
         return;
      }
      int target = ExtrasHooks.firstDayStageFrom(levelIndex, stageTypeFlags, STAGE_FLAG_WEREHOG);
      for (int level = levelIndex; level < target; level++) {
         for (int i = 0; i < levelRewardAnimationIds[level].length; i++) {
            if (levelRewardAnimationIds[level][i] > 0) {
               unlockedRewardBits |= 1 << (levelRewardAnimationIds[level][i] - 17 >> 1);
            }
         }
      }
      if (target != levelIndex) {
         levelIndex = target;
         if (highestUnlockedLevel < levelIndex) {
            highestUnlockedLevel = levelIndex;
         }
         // advanceStageRoute counts the zone from selectedStageGroup
         selectedStageGroup = getStageGroupForLevel(levelIndex);
      }
   }

   /**
    * Extras, "skip night stages": greys out the Werehog stages in the stage lists (story and time
    * attack), like the game's own disabled entries, and moves the cursor off them. Rows keep their
    * places (the game only ever removes rows at the end of a zone), so rows still map to stages.
    */
   private static void extrasGreyNightStageRows() {
      if (!unleashed.port.Extras.skipNightStages) {
         return;
      }
      for (int item = 0; item < menuItemCount; item++) {
         if (isWerehogStage(getLevelIndexForGroupRow(item))) {
            menuTextIds[item] |= MENU_ITEM_DISABLED;
         }
      }
      if (menuSelectionIndex >= 0 && menuSelectionIndex < menuItemCount
         && (menuTextIds[menuSelectionIndex] & MENU_ITEM_DISABLED) == MENU_ITEM_DISABLED) {
         for (int step = 1; step < menuItemCount; step++) {
            int item = (menuSelectionIndex + step) % menuItemCount;
            if ((menuTextIds[item] & MENU_ITEM_DISABLED) != MENU_ITEM_DISABLED) {
               menuSelectionIndex = item;
               break;
            }
         }
      }
   }

   /** Extras, "unlock all stages": the last stage; otherwise highestUnlockedLevel. Only the menus read this. */
   private static int extrasHighestUnlockedLevel() {
      return unleashed.port.Extras.unlockAllStages ? LAST_LEVEL_INDEX : highestUnlockedLevel;
   }

   /** Extras, "unlock all stages": every emerald; otherwise unlockedRewardBits. Only the menus read this. */
   private static int extrasUnlockedRewardBits() {
      return unleashed.port.Extras.unlockAllStages ? 127 : unlockedRewardBits;
   }

   /**
    * Extras, "unlock all stages": on a profile that never started a game, makes "continue" (the
    * stage selection) available by pointing at the first stage, as "new game" would.
    */
   private static void extrasUnlockAllOnMainMenu() {
      if (unleashed.port.Extras.unlockAllStages && levelIndex < 0) {
         levelIndex = 0;
      }
   }

   /** Extras: whether the player chose sound (the "do you want sound?" prompt, pause menu). */
   static boolean extrasSoundEnabled() {
      return soundEnabled;
   }

   /** Extras: the level timer (ms). */
   static long extrasLevelTimeMs() {
      return levelElapsedMs;
   }

   /** Extras: whether the game is in Time Attack. */
   static boolean extrasTimeAttack() {
      return timeTrialMode;
   }

   /** Extras: the best Time Attack time of stage {@code level} in milliseconds (0: none). */
   static int extrasBestTime(int level) {
      return level < 0 || level > LAST_LEVEL_INDEX ? 0 : bestLevelTimesMs[level * BEST_TIMES_PER_STAGE];
   }

   /** Extras: a time as the game's records show it. */
   static String extrasFormatTime(long timeMs) {
      return formatRecordTime(timeMs);
   }

   // ---------------------------------------------------------------------------------------
   // Advance mode (port addition, not original code): accessors for AdvanceHooks, which runs the
   // day stages on the Advance engine (docs/GAME-CHANGES.md, "Advance mode").
   // ---------------------------------------------------------------------------------------

   /** Advance: level play is on (no state change on its way). */
   static boolean advanceInLevelPlay() {
      return gameState == STATE_LEVEL && !stateEntryPending && !stateChangePending;
   }

   /**
    * Advance: copies the Advance stage's clock, rings, lives and position into the game, for the
    * results, the saves and the second screen's status, as if the original had played them.
    */
   static void advanceMirror(long timeMs, int rings, int lives, int x, int y) {
      levelElapsedMs = Math.min(timeMs, 599000L);
      Player p = Actor.player;
      if (p != null) {
         p.params[Player.P_RINGS] = Math.min(rings, 999);
         p.params[Player.P_LIVES] = lives;
         p.xFixed = x << 8;
         p.yFixed = y << 8;
      }
   }

   /** Advance: the trick bonus counts (enemies destroyed, item boxes broken). */
   static void advanceScore(int enemies, int items) {
      scoredEnemyDefeatCount = enemies;
      scoredRewardPickupCount = items;
   }

   /**
    * Advance with MENUS: NEW: the Advance stage froze for the pause menu; it opens as from level play
    * (the original's pause check in updateLevelFrame, which the Advance stage skips).
    */
   static void advanceOpenPauseMenu() {
      hasAutoPaused = true;
      clearKeyMask(KEYMASK_ALL);
      requestGameState(STATE_PAUSE_MENU);
   }

   /** Advance: Quit in the Advance pause overlay, as the pause menu's "main menu? yes". */
   static void advanceQuitToMenu() {
      requestedLoadKind = LOAD_UNLOAD_LEVEL;
      deferredGameState = STATE_MAIN_MENU;
      restartMenuMusic = 1;
      requestGameState(STATE_LOADING);
   }

   // ---------------------------------------------------------------------------------------
   // Settings in game (port addition, not original code): the new OPTIONS page, the restyled pause
   // menu and QUICK OPTIONS (docs/GAME-CHANGES.md, "Settings in game"). Every method does nothing
   // (or returns false, so the original code runs) unless unleashed.port.InGameSettings.enabled is
   // on. Drawing: InGameMenus; the look: unleashed.menus.MenuStyle; the page:
   // unleashed.menus.OptionsPage; the settings: unleashed.menus.PortSettings.
   // ---------------------------------------------------------------------------------------

   /** The page on screen (the main menu's OPTIONS, or QUICK OPTIONS in the pause menu), or null. */
   private static unleashed.menus.OptionsPage menusPage;
   private static unleashed.menus.PortSettings menusSettings;
   /** Pause menu: QUICK OPTIONS is open in the panel. */
   private static boolean menusQuickOpen;
   /** Pause menu: the stage as it was when the game paused, dimmed (screen pixels), or null. */
   private static int[] menusStageBehind;
   /** PORT (HUD layer, docs/ART.md): the MOBILE HUD over menusStageBehind, dimmed the same (null: none or on the screen). */
   private static int[] menusHudBehind;
   /** A short notice (a change that applies at the next start) and how long it still shows (ms). */
   private static String menusNotice;
   private static int menusNoticeMs;

   private static boolean menusOn() {
      return unleashed.port.InGameSettings.enabled;
   }

   /** Reads the settings and makes a page: the main menu's OPTIONS or QUICK OPTIONS. */
   private static void menusOpenPage(boolean quick) {
      menusSettings = unleashed.menus.PortSettings.load(GameLib.getScreenWidth());
      String touch = menusSettings.canEditTouch() ? "TOUCH" : null;
      menusPage = quick ? unleashed.menus.OptionsPage.quick(touch) : unleashed.menus.OptionsPage.main(touch);
      menusNotice = null;
      menusRefreshEnabled();
   }

   /**
    * Greys what can't be changed now: HUD and ART without the 240x320 jar, PIXELS with a blurred picture
    * (SCALING SMOOTH or SOFT and the CLASSIC art and HUD), RESET GAME with nothing saved.
    */
   private static void menusRefreshEnabled() {
      menusPage.setEnabled(unleashed.menus.OptionsPage.HUD, menusSettings.available(unleashed.menus.OptionsPage.HUD));
      menusPage.setEnabled(unleashed.menus.OptionsPage.ART, menusSettings.available(unleashed.menus.OptionsPage.ART));
      menusPage.setEnabled(unleashed.menus.OptionsPage.PIXELS, menusSettings.available(unleashed.menus.OptionsPage.PIXELS));
      menusPage.setEnabled(unleashed.menus.OptionsPage.BG_SCROLL, menusSettings.available(unleashed.menus.OptionsPage.BG_SCROLL));
      menusPage.setEnabled(unleashed.menus.OptionsPage.RESET, hasSavedLevel());
      // PORT (MENU BACKGROUND, MENU EFFECTS): the rows that only apply to some backgrounds (quick options: none)
      for (int id = unleashed.menus.OptionsPage.MENU_STAGE; id <= unleashed.menus.OptionsPage.MENU_FX; id++) {
         menusPage.setEnabled(id, menusSettings.available(id));
      }
   }

   /** STATE_OPTIONS opens: the new OPTIONS page. */
   private static void menusOptionsEnter() {
      if (menusOn()) {
         menusOpenPage(false);
      }
   }

   /**
    * STATE_OPTIONS update (no dialog open): the new page's keys, in place of the original's. Up and
    * Down choose a row; Left and Right change it (SELECT flips an on/off row); SELECT on RESET GAME
    * asks the original's question (its answer is handled by the original code); BACK leaves as the
    * original does. False when off.
    */
   private static boolean menusOptionsUpdate() {
      if (!menusOn() || menusPage == null) {
         return false;
      }
      menusRefreshEnabled();
      if (isKeyMaskActive(KEYS_UP, false)) {
         menusPage.move(-1);
         screenDirty = true;
      }
      if (isKeyMaskActive(KEYS_DOWN, false)) {
         menusPage.move(1);
         screenDirty = true;
      }
      if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
         pendingMenuAction = MENU_ACTION_CHANGE_STATE;
         if ((deferredGameState = menuReturnState) == STATE_MAIN_MENU && !isPrimarySoundPlaying(CHANNEL_MUSIC)) {
            playGameSound(CHANNEL_MUSIC, SOUND_TITLE_MUSIC, true);
         }
      }
      int id = menusPage.selectedId();
      boolean select = isKeyMaskActive(KEYS_SELECT, false);
      if (id == unleashed.menus.OptionsPage.SOUND) {
         if (isKeyMaskActive(KEYS_RIGHT, false) || isKeyMaskActive(KEYS_LEFT, false) || select) {
            // the original OPTIONS' sound line
            soundEnabled = !soundEnabled;
            screenDirty = true;
            if (soundEnabled) {
               playGameSound(CHANNEL_EFFECTS, SOUND_MENU_CONFIRM, false);
               restartMenuMusic = 1;
            } else {
               stopGameSounds();
               restartMenuMusic = 0;
            }
         }
      } else if (id == unleashed.menus.OptionsPage.RESET) {
         if (select) {
            pendingMenuAction = MENU_ACTION_OPEN_DIALOG;
            prepareConfirmationDialog(TEXT_ASK_RESET, 0, true);
            screenDirty = true;
         }
      } else if (menusChangeRow(id) != unleashed.menus.PortSettings.NOTHING) {
         screenDirty = true;
         if (id == unleashed.menus.OptionsPage.HUD || id == unleashed.menus.OptionsPage.ART) {
            menusRefreshEnabled(); // the MOBILE art and HUD are never blurred: PIXELS may apply now
         }
      }
      if (menusTickNotice()) {
         screenDirty = true;
      }
      updateMenuTransition(true);
      return true;
   }

   /**
    * The selected row's keys for MUSIC, EFFECTS, HUD, ART, SCREEN, STYLE (Left / Right; SELECT also
    * flips the two-value rows) and TOUCH (SELECT opens the layout editor). Returns what the change
    * did (PortSettings.LIVE, NEXT_START or NOTHING); NEXT_START shows the notice.
    */
   private static int menusChangeRow(int id) {
      boolean left = isKeyMaskActive(KEYS_LEFT, false);
      boolean right = isKeyMaskActive(KEYS_RIGHT, false);
      boolean select = isKeyMaskActive(KEYS_SELECT, false);
      if (id == unleashed.menus.OptionsPage.TOUCH) {
         if (select && unleashed.port.InGameSettings.platform != null) {
            clearKeyMask(KEYMASK_ALL);
            unleashed.port.InGameSettings.platform.editTouch();
         }
         return unleashed.menus.PortSettings.NOTHING;
      }
      boolean volume = id == unleashed.menus.OptionsPage.MUSIC || id == unleashed.menus.OptionsPage.EFFECTS;
      if (!left && !right && !(select && !volume)) {
         return unleashed.menus.PortSettings.NOTHING;
      }
      int result = menusSettings.change(id, left ? -1 : 1);
      if (result == unleashed.menus.PortSettings.NEXT_START) {
         menusNotice = unleashed.menus.MenuStyle.NOTICE_NEXT_START;
         menusNoticeMs = unleashed.menus.MenuStyle.NOTICE_MS;
      }
      if (result == unleashed.menus.PortSettings.LIVE && id == unleashed.menus.OptionsPage.EFFECTS && soundEnabled) {
         unleashed.port.Extras.sfx(unleashed.port.Extras.SFX_RING); // a sample at the new volume (if the effects are on)
      }
      return result;
   }

   /** Counts the notice down; true when it has just gone (the screen needs drawing again). */
   private static boolean menusTickNotice() {
      if (menusNotice == null) {
         return false;
      }
      menusNoticeMs -= GameLib.frameDeltaMs;
      if (menusNoticeMs > 0) {
         return false;
      }
      menusNotice = null;
      return true;
   }

   /** STATE_OPTIONS draw (no dialog open): the new page over the dimmed title art. False when off. */
   private static boolean menusDrawOptions() {
      if (!menusOn() || menusPage == null) {
         return false;
      }
      Graphics g = GameLib.graphics;
      int width = GameLib.getScreenWidth();
      InGameMenus.use(menuSprites, hudSprites, fontSprites[0]);
      InGameMenus.dimBackground(g, width, GameLib.getScreenHeight());
      paintMenuBar(g, 0, 0);
      InGameMenus.text(g, GameLib.getText(TEXT_OPTIONS).toUpperCase(), width >> 1, 8, unleashed.menus.MenuStyle.PAL_NORMAL);
      InGameMenus.page(g, menusPage, menusSettings, soundEnabled, width >> 1, unleashed.menus.MenuStyle.OPTIONS_TOP, menusNotice == null,
         isKeyMaskActive(KEYS_UP, false), isKeyMaskActive(KEYS_DOWN, false));
      if (menusNotice != null) {
         InGameMenus.notice(g, menusNotice, width);
      }
      return true;
   }

   /** The pause menu opens: OPTIONS (QUICK OPTIONS) in place of SOUND: ON/OFF. */
   private static void menusPauseEnter() {
      if (menusOn()) {
         menuTextIds[PAUSE_ITEM_SOUND] = TEXT_OPTIONS;
         menusQuickOpen = false;
         menusNotice = null;
         if (menusStageBehind == null) {
            // the stage as it was when the game paused (its actors and HUD too), dimmed, kept until the
            // pause ends (HELP and the questions draw over the screen)
            menusStageBehind = javax.microedition.lcdui.DisplayAccess.copyScreen(null);
            InGameMenus.dimPixels(menusStageBehind);
            menusHudBehind = javax.microedition.lcdui.DisplayAccess.copyHudLayer(); // the HUD on its own layer, if it is
            InGameMenus.dimLayerPixels(menusHudBehind);
         }
      }
   }

   /** Pause menu draw: the dimmed stage picture in place of drawing the stage again. False when off. */
   private static boolean menusDrawStageBehind() {
      if (!menusOn() || !javax.microedition.lcdui.DisplayAccess.restoreScreen(menusStageBehind)) {
         return false;
      }
      javax.microedition.lcdui.DisplayAccess.restoreHudLayer(menusHudBehind); // PORT (HUD layer): the dimmed HUD over it
      return true;
   }

   /**
    * Pause menu update (no dialog open): SELECT on OPTIONS opens QUICK OPTIONS in the panel; while
    * it is open it takes the keys (BACK closes it). False when off, and for everything the original
    * pause menu does itself.
    */
   private static boolean menusPauseUpdate() {
      if (!menusOn()) {
         return false;
      }
      if (!menusQuickOpen) {
         if (isKeyMaskActive(KEYS_SELECT, false) && (menuTextIds[menuSelectionIndex] & MENU_TEXT_ID_MASK) == TEXT_OPTIONS) {
            menusOpenPage(true);
            menusQuickOpen = true;
            pauseMenuDirty = true;
            updateMenuTransition(true);
            return true;
         }
         return false;
      }
      menusRefreshEnabled();
      if (isKeyMaskActive(KEYS_UP, false)) {
         menusPage.move(-1);
         pauseMenuDirty = true;
      }
      if (isKeyMaskActive(KEYS_DOWN, false)) {
         menusPage.move(1);
         pauseMenuDirty = true;
      }
      if (isKeyMaskActive(KEYMASK_SOFT_RIGHT, false)) {
         menusQuickOpen = false;
         menusNotice = null;
         pauseMenuDirty = true;
         updateMenuTransition(true);
         return true;
      }
      int id = menusPage.selectedId();
      if (id == unleashed.menus.OptionsPage.SOUND) {
         if (isKeyMaskActive(KEYS_RIGHT, false) || isKeyMaskActive(KEYS_LEFT, false) || isKeyMaskActive(KEYS_SELECT, false)) {
            // the original pause menu's SOUND line
            pauseMenuDirty = true;
            if (soundEnabled = !soundEnabled) {
               playGameSound(CHANNEL_EFFECTS, SOUND_MENU_CONFIRM, false);
            } else {
               stopGameSounds();
            }
         }
      } else if (menusChangeRow(id) != unleashed.menus.PortSettings.NOTHING) {
         pauseMenuDirty = true;
         if (id == unleashed.menus.OptionsPage.HUD) {
            hudBackgroundDirty = true; // the HUD is drawn whole again when the stage goes on
            hudValuesDirty = true;
         }
      }
      if (menusTickNotice()) {
         pauseMenuDirty = true;
      }
      updateMenuTransition(true);
      return true;
   }

   /**
    * Pause menu draw (no dialog open): the stage dimmed (when it was just drawn again), the dark
    * panel with the stage name, TIME and RINGS and the buttons, or QUICK OPTIONS. False when off.
    */
   private static boolean menusDrawPause() {
      if (!menusOn() || dialogVisible) {
         return false;
      }
      Graphics g = GameLib.graphics;
      int width = GameLib.getScreenWidth();
      int height = GameLib.getScreenHeight();
      int cx = width >> 1;
      InGameMenus.use(menuSprites, hudSprites, fontSprites[0]);
      GameLib.setClip(0, 0, width, height);
      GameLib.graphics.setColor(0);
      GameLib.fillRect(0, 0, width, 16);
      GameLib.fillRect(0, height - 16, width, 16);
      paintMenuBar(g, 0, 0);
      InGameMenus.text(g, GameLib.getText(TEXT_PAUSED).toUpperCase(), cx, 8, unleashed.menus.MenuStyle.PAL_NORMAL);
      InGameMenus.panel(g, width);
      if (menusQuickOpen && menusPage != null) {
         InGameMenus.quick(g, menusPage, menusSettings, soundEnabled, cx);
         if (menusNotice != null) {
            InGameMenus.notice(g, menusNotice, width);
         }
         GameLib.setClip(0, 0, width, height);
         return true;
      }
      // stages125: the extra stages' titles too (Mazuri 1, Chun-Nan 3)
      String title = levelIndex >= 0 && (levelIndex < levelTitleTextIds.length || unleashed.stages125.Stages125.isExtraLevel(levelIndex))
         ? GameLib.getText(stages125TitleTextId(levelIndex)).toUpperCase().replace('\n', ' ') : "";
      InGameMenus.text(g, title, cx, unleashed.menus.MenuStyle.PAUSE_TITLE_Y, unleashed.menus.MenuStyle.PAL_YELLOW);
      int rings = Actor.player != null ? Math.min(Actor.player.params[Player.P_RINGS], 999) : 0;
      InGameMenus.text(g, unleashed.menus.MenuStyle.TIME + menusTime(levelElapsedMs) + unleashed.menus.MenuStyle.RINGS + rings, cx,
         unleashed.menus.MenuStyle.PAUSE_STATS_Y, unleashed.menus.MenuStyle.PAL_NORMAL);
      int shown = menuItemCount < menuVisibleItemLimit ? menuItemCount : menuVisibleItemLimit;
      for (int row = 0; row < shown; row++) {
         int item = (menuFirstVisibleIndex + row) % menuItemCount;
         boolean selected = item == menuSelectionIndex;
         boolean disabled = (menuTextIds[item] & MENU_ITEM_DISABLED) == MENU_ITEM_DISABLED;
         boolean pressed = selected && frameCounter % 2 == 1 && pendingMenuAction != MENU_ACTION_NONE;
         InGameMenus.button(g, menuItemText(menuTextIds[item] & MENU_TEXT_ID_MASK).toUpperCase(), cx,
            unleashed.menus.MenuStyle.PAUSE_FIRST_Y + row * unleashed.menus.MenuStyle.PAUSE_PITCH, selected, disabled, pressed);
      }
      InGameMenus.arrows(g, cx, unleashed.menus.MenuStyle.PAUSE_ARROW_UP_Y, unleashed.menus.MenuStyle.PAUSE_ARROW_DOWN_Y,
         menuFirstVisibleIndex > 0, menuFirstVisibleIndex + shown < menuItemCount, isKeyMaskActive(KEYS_UP, false), isKeyMaskActive(KEYS_DOWN, false));
      GameLib.setClip(0, 0, width, height);
      return true;
   }

   /**
    * PORT (stage editor): a menu row's text: the game's text {@code textId}, or the port's own row
    * (RETURN TO EDITOR, which only a test-play's pause menu has: unleashed.menus.TestPlayMenu).
    */
   private static String menuItemText(int textId) {
      String own = unleashed.menus.TestPlayMenu.text(textId);
      return own != null ? own : GameLib.getText(textId);
   }

   /** The pause panel's time: "m:ss.hh". */
   private static String menusTime(long ms) {
      long hundredths = ms / 10L % 100L;
      long seconds = ms / 1000L % 60L;
      return ms / 60000L + ":" + (seconds < 10L ? "0" : "") + seconds + "." + (hundredths < 10L ? "0" : "") + hundredths;
   }

   // ---------------------------------------------------------------------------------------
   // PORT (stages125, docs/STAGES125.md): the 240x320 build's stages, played from the player's own
   // 240x320 jar (unleashed.stages125.Stages125). Nothing here runs unless a stage was requested.

   /** The game's own stage table while a 240x320 stage is played (it gets the extra levels' entries). */
   private static int[] stages125SavedFlags;

   /**
    * PORT (stage editor, docs/STAGE-FORMAT.md): main menu (update): starts the level the editor's
    * test-play asked for (unleashed.stages.pack.StageOverride.startWhenReady), straight into it as the
    * story's intro does; a 240x320 level (8, 9) as stages125StartIfRequested does. Nothing unless asked.
    */
   private static void stageOverrideStartIfRequested() {
      if (pendingMenuAction != MENU_ACTION_NONE || dialogResultPending || unleashed.stages125.Stages125.current() >= 0) {
         return;
      }
      int level = unleashed.stages.pack.StageOverride.takeStartRequest();
      if (level < 0) {
         return;
      }
      if (unleashed.stages125.Stages125.isExtraLevel(level)) {
         if (!unleashed.stages125.Stages125.available(level) || !stages125Enter(level)) {
            System.out.println("stage override: level " + level + " needs MOBILE JAVA art and the 240x320 jar");
            return;
         }
      } else if (level >= 0 && level < stageTypeFlags.length) {
         levelIndex = level;
      } else {
         return;
      }
      timeTrialMode = false;
      pendingMenuAction = MENU_ACTION_LOAD;
      deferredGameState = STATE_LEVEL;
      requestedLoadKind = LOAD_LEVEL;
   }

   /** Main menu (update): starts a requested 240x320 stage (desktop runner's stage125 command). */
   private static void stages125StartIfRequested() {
      if (pendingMenuAction != MENU_ACTION_NONE || dialogResultPending || unleashed.stages125.Stages125.current() >= 0) {
         return;
      }
      int level = unleashed.stages125.Stages125.takeStartRequest();
      if (level < 0 || !stages125Enter(level)) {
         return;
      }
      timeTrialMode = false;
      pendingMenuAction = MENU_ACTION_LOAD;
      deferredGameState = STATE_LEVEL;
      requestedLoadKind = LOAD_LEVEL;
   }

   /**
    * Starts playing extra level {@code level} (its data converted from the 240x320 jar): the stage
    * table gets its entry, the player the 240x320 build's physics, levelIndex becomes {@code level}.
    * The save keeps the final boss meanwhile (Stages125.savedLevel). False (nothing changed) if it can't.
    */
   private static boolean stages125Enter(int level) {
      if (!unleashed.stages125.Stages125.begin(level, unleashed.stages125.Stages125.storyBefore(level))) {
         return false;
      }
      unleashed.stages125.Stages125.approxDistanceImpl = Actor::approxDistance;
      stages125SavedFlags = stageTypeFlags;
      stageTypeFlags = unleashed.stages125.Stages125.stageTypeFlags(stageTypeFlags);
      Player.stages125Physics(true);
      Actor.stages125InPillar = false;
      levelIndex = level;
      return true;
   }

   /**
    * Stage intro (enter): the stage selection's MAZURI row (or ZONE1's ACT 3), or the story's turn for
    * it, sets levelIndex to 8 (9); the stage starts here. In story mode with "skip night stages", the
    * Werehog stage before it (Spagonia act 2; Chun-Nan act 2) is skipped to the stage after it (the final
    * boss; Apotos act 1) before this ({@code introLevel}: the level before that skip): the extra stage
    * still comes first. If the stage can't start (option off, jar gone), the stage after it.
    */
   private static void stages125IntroEnter(int introLevel) {
      stages125RestoreZone1(); // ZONE1's ACT 3 row is only in the stage selection
      if (unleashed.stages125.Stages125.current() >= 0 || timeTrialMode) {
         return;
      }
      for (int extra = unleashed.stages125.Stages125.MAZURI_1; unleashed.stages125.Stages125.isExtraLevel(extra); extra++) {
         if (introLevel <= unleashed.stages125.Stages125.storyAfter(extra) && levelIndex == unleashed.stages125.Stages125.storyBefore(extra)
            && introLevel != levelIndex && unleashed.stages125.Stages125.available(extra)) {
            System.out.println("stages125: story: level " + introLevel + " skipped, next: level " + extra);
            levelIndex = extra;
            stages125StoryProgress(extra);
            break;
         }
      }
      if (unleashed.stages125.Stages125.isExtraLevel(levelIndex) && !stages125Enter(levelIndex)) {
         levelIndex = unleashed.stages125.Stages125.storyBefore(levelIndex);
      }
      if (unleashed.stages125.Stages125.isExtraLevel(levelIndex)) {
         selectedStageGroup = unleashed.stages125.Stages125.zone(levelIndex);
      }
   }

   /**
    * Story mode reaches an extra stage: the stage after it (the final boss; Apotos act 1) is unlocked,
    * as it would be now without the stage (the game raises highestUnlockedLevel when it loads the next
    * stage: loadLevelStep, same conditions), so the save is the same with the option off and the extra
    * stage's row opens in the stage selection.
    */
   private static void stages125StoryProgress(int extra) {
      int next = unleashed.stages125.Stages125.storyBefore(extra);
      if (!timeTrialMode && !unleashed.port.Extras.unlockAllStages && highestUnlockedLevel < next) {
         highestUnlockedLevel = next;
      }
   }

   /**
    * advanceStageRoute (story): after Spagonia act 2 (and its emerald), Mazuri's intro; after Chun-Nan
    * act 2 (and its emerald), Chun-Nan act 3's; each only when that stage is available.
    */
   private static boolean stages125RouteToExtraStage() {
      int extra = timeTrialMode ? -1 : unleashed.stages125.Stages125.extraLevelAfter(levelIndex);
      if (extra < 0) {
         return false;
      }
      stages125StageGroups();
      stages125StoryProgress(extra);
      System.out.println("stages125: story: level " + levelIndex + " cleared, next: level " + extra);
      levelIndex = extra;
      selectedStageGroup = unleashed.stages125.Stages125.zone(extra);
      nextStageRoute = ROUTE_NEXT_STAGE;
      dispatchStageRoute();
      return true;
   }

   /** advanceStageRoute: after an extra stage's results, the stage is left and the next stage's intro comes. */
   private static boolean stages125RouteFromExtraStage() {
      if (!unleashed.stages125.Stages125.playing(levelIndex)) {
         return false;
      }
      int next = unleashed.stages125.Stages125.storyBefore(levelIndex);
      System.out.println("stages125: level " + levelIndex + " cleared, next: level " + next);
      stages125Leave();
      levelIndex = next;
      selectedStageGroup = getStageGroupForLevel(levelIndex);
      nextStageRoute = ROUTE_NEXT_STAGE;
      dispatchStageRoute();
      return true;
   }

   /** A fourth zone, MAZURI (act 1), when the stage is available; the game's three otherwise. */
   private static final int[] stages125ZoneTextIds = new int[]{162};

   private static void stages125StageGroups() {
      if (unleashed.stages125.Stages125.available(unleashed.stages125.Stages125.MAZURI_1)) {
         if (stageGroupTextIds.length == 3) {
            stageGroupTextIds = new int[][]{stageGroup0TextIds, stageGroup1TextIds, stageGroup2TextIds, stages125ZoneTextIds};
         }
      } else if (stageGroupTextIds.length != 3) {
         stageGroupTextIds = new int[][]{stageGroup0TextIds, stageGroup1TextIds, stageGroup2TextIds};
      }
      if (unleashed.stages125.Stages125.available(unleashed.stages125.Stages125.MAZURI_1)
         || unleashed.stages125.Stages125.available(unleashed.stages125.Stages125.CHUNNAN_3)) {
         // the stage lists ask isWerehogStage of every row (skip night stages)
         stageTypeFlags = unleashed.stages125.Stages125.stageTypeFlags(stageTypeFlags);
      }
   }

   /** Stage selection (enter): the zones; MAZURI's tab once the final boss is unlocked. */
   private static void stages125StageSelect() {
      stages125StageGroups();
      if (stageGroupTextIds.length > 3 && extrasHighestUnlockedLevel() >= unleashed.stages125.Stages125.STORY_BEFORE) {
         maxSelectableStageGroup = 3;
      }
   }

   /** initializeStageSelectionMenu: the highest level a row may show; Mazuri's row opens with the final boss. */
   private static int stages125HighestLevel(int highestLevel, int level) {
      if (gameState == STATE_STAGE_SELECT && level == unleashed.stages125.Stages125.MAZURI_1 && stageGroupTextIds.length > 3
         && highestLevel >= unleashed.stages125.Stages125.STORY_BEFORE) {
         return level;
      }
      return highestLevel;
   }

   /** ZONE1's rows with Chun-Nan act 3: ACT 1, ACT 2, ACT 3 (texts 162-164 of the 176x220 jar). */
   private static final int[] stages125Zone1TextIds = new int[]{162, 163, 164};

   /**
    * initializeStageSelectionMenu (Continue): ZONE1's rows get ACT 3 when Chun-Nan act 3 is available;
    * {@code rows} otherwise. Only the menu gets the row: the zone table stays the game's (two acts), so
    * every other level keeps its zone and row; getLevelIndexForGroupRow maps the row to level 9.
    */
   private static int[] stages125GroupRows(int[] rows) {
      if (selectedStageGroup == 0 && rows == stageGroup0TextIds
         && unleashed.stages125.Stages125.available(unleashed.stages125.Stages125.CHUNNAN_3)) {
         return stages125Zone1TextIds;
      }
      return rows;
   }

   /** getLevelIndexForGroupRow: true for ZONE1's ACT 3 row of the stage selection (Chun-Nan act 3). */
   private static boolean stages125IsChunNan3Row(int row) {
      return row == 2 && selectedStageGroup == 0 && gameState == STATE_STAGE_SELECT && menuSourceTextIds == stages125Zone1TextIds;
   }

   /** initializeStageSelectionMenu: ZONE1's ACT 3 row opens with Apotos act 1 (as Chun-Nan act 3 comes before it). */
   private static void stages125RemoveLockedRow(int highestLevel) {
      if (menuSourceTextIds == stages125Zone1TextIds
         && highestLevel < unleashed.stages125.Stages125.storyBefore(unleashed.stages125.Stages125.CHUNNAN_3)) {
         removeMenuItem(stages125Zone1TextIds[2], true);
      }
   }

   /** Stage intro (enter): the menu's ZONE1 rows are the game's again (getLevelIndexForGroupRow maps rows as the game does). */
   private static void stages125RestoreZone1() {
      if (menuSourceTextIds == stages125Zone1TextIds) {
         menuSourceTextIds = stageGroup0TextIds;
      }
   }

   /** Stage intro: the stage's title text (the game's table, or the extra stage's). */
   private static int stages125TitleTextId(int level) {
      return unleashed.stages125.Stages125.isExtraLevel(level) ? unleashed.stages125.Stages125.titleTextId(level) : levelTitleTextIds[level];
   }

   /** Checkpoint restart: the 3D dragon pillars (spawned with the level, removed with the actors after the player) come back. */
   private static void stages125RespawnPillars() {
      if (!unleashed.stages125.Stages125.playing(levelIndex)) {
         return;
      }
      for (int i = 0; i < levelActorParamCount; i++) {
         short[] record = levelActorParams[i];
         if (record != null && (record[REC_KIND] == 107 || record[REC_KIND] == 10 && unleashed.stages125.Stages125.scalesPlayer())) {
            record[REC_FLAGS] &= ~RECORD_SPAWNED;
            spawnLevelActor(record);
         }
      }
   }

   /** Main menu (enter): a 240x320 stage was left; the real level and stage table come back. */
   private static void stages125Leave() {
      if (unleashed.stages125.Stages125.current() < 0) {
         return;
      }
      levelIndex = unleashed.stages125.Stages125.end(levelIndex);
      Player.stages125Physics(false);
      Actor.stages125InPillar = false;
      unleashed.stages125.Pillar3D.clear();
      if (stages125SavedFlags != null) {
         stageTypeFlags = stages125SavedFlags;
         stages125SavedFlags = null;
      }
   }
}
