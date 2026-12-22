import java.io.ByteArrayInputStream;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.media.Manager;
import javax.microedition.media.control.VolumeControl;

/**
 * Base class of everything drawn with an animated {@link Sprite} (position, animation and
 * animation frame), plus two static subsystems the original library kept in the same class: the
 * sound channels (a small command queue per channel, run by {@link #updateSound()}) and the
 * scrolling tile layers ({@link #loadLayer}, {@link #drawLayer}).
 */
class Entity implements Runnable {
   // ---- Shared array layouts (see CONTRIBUTING.md, "Naming array slots"). Package-private: Actor
   // and Player inherit them; other classes write Entity.BOX_LEFT and so on. ----
   /**
    * Box layout (bbox, updateRect, bounds out-arrays...): left edge. Sprite.getAFrameBounds and
    * getFrameBounds fill this layout (smallest x and y, largest x + width and y + height).
    */
   static final int BOX_LEFT = 0;
   /** Box layout: top edge. */
   static final int BOX_TOP = 1;
   /** Box layout: right edge. */
   static final int BOX_RIGHT = 2;
   /** Box layout: bottom edge. */
   static final int BOX_BOTTOM = 3;
   /** Rect layout (Sprite.getAFrameRect / getFrameRect out-arrays, frame rects): x. */
   static final int RECT_X = 0;
   /** Rect layout: y. */
   static final int RECT_Y = 1;
   /** Rect layout: width. */
   static final int RECT_WIDTH = 2;
   /** Rect layout: height. */
   static final int RECT_HEIGHT = 3;
   /** Tile-map layer 0: background (tileset 0, wraps in x and y). */
   static final int MAP_LAYER_BACKGROUND = 0;
   /**
    * Tile-map layer 1: the level layer (no wrap; gives the map size and camera limits). getScrollX,
    * getScrollY, getLayerWidth and getLayerHeight always read this layer.
    */
   static final int MAP_LAYER_MAIN = 1;

   /** Commands per channel queue (a ring buffer). */
   private static final int SOUND_QUEUE_LENGTH = 7;
   /** Ints per queued sound command: type, sound, priority, volume, loops. */
   private static final int SOUND_COMMAND_INTS = 5;
   /**
    * Offset in a queued command: the command type (a SOUND_* value; 0 = cancelled). Offset 0, so
    * code that reads it straight from {@code soundQueue} writes {@code soundQueue[slot]}.
    */
   private static final int COMMAND_TYPE = 0;
   /** Offset in a queued command: the sound slot. */
   private static final int COMMAND_SOUND = 1;
   /** Offset in a queued command: the priority. */
   private static final int COMMAND_PRIORITY = 2;
   /** Offset in a queued command: the volume, 0 to 100. */
   private static final int COMMAND_VOLUME = 3;
   /** Offset in a queued command: the loop count (0 = loop forever). */
   private static final int COMMAND_LOOPS = 4;
   /** Sound command: create and prefetch the player for a sound. */
   private static final int SOUND_PREPARE = 1;
   /** Sound command: close the channel's player. */
   private static final int SOUND_RELEASE = 2;
   /** Sound command: play a sound. */
   private static final int SOUND_PLAY = 3;
   /** Sound command: stop the channel and close its player. */
   private static final int SOUND_STOP = 4;
   /** Sound command: pause the channel. */
   private static final int SOUND_PAUSE = 5;
   /** Sound command: resume a paused channel. */
   private static final int SOUND_RESUME = 6;
   /** Channel state: no player. */
   private static final int CHANNEL_EMPTY = 0;
   /** Channel state: player created and prefetched, not playing. */
   private static final int CHANNEL_READY = 1;
   /** Channel state: playing. */
   private static final int CHANNEL_PLAYING = 2;
   /** Channel state: paused. */
   private static final int CHANNEL_PAUSED = 3;

   /** Ints in {@code tilemapParams} (slots 3, 4, 6 and 7 hold nothing the code reads). */
   private static final int TILEMAP_PARAMS_SIZE = 8;
   /** Index in {@code tilemapParams}: view width in pixels. */
   private static final int TILEMAP_VIEW_WIDTH = 0;
   /** Index in {@code tilemapParams}: view height in pixels. */
   private static final int TILEMAP_VIEW_HEIGHT = 1;
   /** Index in {@code tilemapParams}: tile width in pixels. */
   private static final int TILEMAP_TILE_WIDTH = 2;
   /** Index in {@code tilemapParams}: tile height in pixels. */
   private static final int TILEMAP_TILE_HEIGHT = 5;
   /** Entries in {@code layerData[layer]}: the tile array and the flip-flag array. */
   private static final int LAYER_DATA_SIZE = 2;
   /** Index in {@code layerData[layer]}: the tiles, one byte per tile (a tileset frame or module; 255 = empty). */
   private static final int LAYER_DATA_TILES = 0;
   /** Index in {@code layerData[layer]}: per-tile TILE_FLIP_* bits, one byte per tile (may be null). */
   private static final int LAYER_DATA_FLIPS = 1;
   /** Ints in a {@code layerInfo} entry. */
   private static final int LAYER_INFO_SIZE = 15;
   /** Index in {@code layerInfo[layer]}: layer width in tiles. */
   private static final int LAYER_COLS = 2;
   /** Index in {@code layerInfo[layer]}: layer height in tiles. */
   private static final int LAYER_ROWS = 3;
   /** Index in {@code layerInfo[layer]}: layer width in pixels. */
   private static final int LAYER_WIDTH = 4;
   /** Index in {@code layerInfo[layer]}: layer height in pixels. */
   private static final int LAYER_HEIGHT = 5;
   /** Index in {@code layerInfo[layer]}: width of the off-screen tile buffer in pixels. */
   private static final int LAYER_BUFFER_WIDTH = 6;
   /** Index in {@code layerInfo[layer]}: height of the off-screen tile buffer in pixels. */
   private static final int LAYER_BUFFER_HEIGHT = 7;
   /** Index in {@code layerInfo[layer]}: first tile column now drawn in the buffer (-1 = none). */
   private static final int LAYER_BUFFERED_FIRST_COL = 8;
   /** Index in {@code layerInfo[layer]}: first tile row now drawn in the buffer (-1 = none). */
   private static final int LAYER_BUFFERED_FIRST_ROW = 9;
   /** Index in {@code layerInfo[layer]}: last tile column now drawn in the buffer (-1 = none). */
   private static final int LAYER_BUFFERED_LAST_COL = 10;
   /** Index in {@code layerInfo[layer]}: last tile row now drawn in the buffer (-1 = none). */
   private static final int LAYER_BUFFERED_LAST_ROW = 11;
   /** Index in {@code layerInfo[layer]}: horizontal scroll in pixels. */
   private static final int LAYER_SCROLL_X = 12;
   /** Index in {@code layerInfo[layer]}: vertical scroll in pixels (mirrored when LAYER_FLIP_Y is set). */
   private static final int LAYER_SCROLL_Y = 13;
   /** Index in {@code layerInfo[layer]}: the LAYER_* flag bits below. */
   private static final int LAYER_FLAGS = 14;
   /** Layer flag: the layer repeats horizontally. */
   private static final int LAYER_WRAP_X = 1;
   /** Layer flag: the layer repeats vertically. */
   private static final int LAYER_WRAP_Y = 2;
   /** Layer flag: tiles are drawn into an off-screen buffer that is then copied to the screen. */
   private static final int LAYER_BUFFERED = 4;
   /** Layer flag: the vertical scroll is measured from the bottom of the layer. Never set by the game. */
   private static final int LAYER_FLIP_Y = 8;
   /** Tile flag bit: the tile is flipped horizontally. */
   private static final int TILE_FLIP_X = 1;
   /** Tile flag bit: the tile is flipped vertically. */
   private static final int TILE_FLIP_Y = 2;

   int posX;
   int posY;
   int drawFlags;
   Sprite sprite;
   private int anim;
   private int aframe;
   public int aframeTimer;
   private boolean animDirty;

   /** PORT (stages125): copies this entity's drawing and animation state from another (Actor.stages125CopyState). */
   final void stages125CopyEntity(Entity from) {
      this.posX = from.posX;
      this.posY = from.posY;
      this.drawFlags = from.drawFlags;
      this.sprite = from.sprite;
      this.anim = from.anim;
      this.aframe = from.aframe;
      this.aframeTimer = from.aframeTimer;
      this.animDirty = from.animDirty;
   }
   private static int frameTimeUnitMs = 40;
   // ORIGINAL BEHAVIOR: set in the static initializer, not a compile-time constant, so reads stay field reads.
   private static final int SOUND_CHANNELS;
   static {
       SOUND_CHANNELS = 2;
   }

   private static int soundVolume;
   static int soundSlotCount;
   private static boolean soundEnabled;
   private static byte[][] soundData;
   private static int[] soundMediaTypeIndex;
   private static javax.microedition.media.Player[] channelPlayer;
   private static int[] channelSound;
   private static int[] channelPriority;
   private static int[] channelState;
   private static int[] channelVolume;
   private static int[] channelLoops;
   private static int[] soundQueue;
   private static int[] soundQueueHead;
   private static int[] soundQueueLength;
   private static boolean tilemapReady = false;
   private static int LAYER_COUNT = 4;
   private static int[] tilemapParams;
   private static int[][] layerInfo;
   private static byte[][][] layerData;
   private static Image[][] layerBuffer;
   private static Graphics[][] layerBufferGraphics;
   private static Sprite[] layerTileset;

   /** Creates an entity with no sprite and no animation. */
   Entity() {
      this.reset();
   }

   /** Clears position, sprite, animation and draw flags. */
   final void reset() {
      this.posX = 0;
      this.posY = 0;
      this.anim = -1;
      this.aframe = 0;
      this.sprite = null;
      this.drawFlags = 0;
      this.aframeTimer = 0;
      this.animDirty = true;
   }

   /** Sets the screen position the sprite is drawn at. */
   final void setPosition(int x, int y) {
      this.posX = x;
      this.posY = y;
   }

   /** Starts animation {@code newAnim} from its first frame, unless it is already playing. */
   final void setAnim(int newAnim) {
      this.setAnim(newAnim, -1);
   }

   /**
    * Starts animation {@code newAnim} from its first frame, unless it is already playing (a reset
    * entity always restarts). {@code unused} is ignored here; subclasses may override.
    */
   void setAnim(int newAnim, int unused) {
      if (this.animDirty || newAnim != this.anim) {
         this.anim = newAnim;
         this.setAFrame(0);
         this.animDirty = false;
      }
   }

   /** Returns the current animation, or -1 for none. */
   final int getAnim() {
      return this.anim;
   }

   /**
    * Jumps to animation frame {@code frame} (wrapped down into the animation's length) and
    * restarts its timer. Returns the frame set, or -1 when there is no animation.
    */
   final int setAFrame(int frame) {
      if (this.anim < 0) {
         return -1;
      } else {
         int frameCount = this.getAFrameCount();

         while (frame > frameCount) {
            frame -= frameCount;
         }

         this.aframe = frame;
         this.aframeTimer = 0;
         return frame;
      }
   }

   /** Returns the current animation frame. */
   final int getAFrame() {
      return this.aframe;
   }

   /** Returns the number of frames in the current animation, or -1 for none. */
   final int getAFrameCount() {
      if (this.anim >= 0) {
          return this.sprite.getAFrameCount(this.anim);
      } else {
          return -1;
      }
   }

   /** Returns how long the current animation frame lasts, in milliseconds (0 with no animation). */
   final int getAFrameDurationMs() {
      if (this.anim >= 0) {
          return this.sprite.getAFrameDurationMs(this.anim, this.aframe, frameTimeUnitMs); // PORT (stages125): 240x320 sprites in 62 ms units
      } else {
          return 0;
      }
   }

   /** Draws the current animation frame at the entity's position into {@link GameLib#graphics}. */
   final void paint() {
      if (this.anim < 0) {
          return;
      }
      this.sprite.paintAFrame(GameLib.graphics, this.anim, this.aframe, this.posX, this.posY, this.drawFlags, 0, 0);
   }

   /** Wraps {@code index} into the range of a channel's command ring buffer. */
   private static int wrapQueueIndex(int index) {
      while (index >= SOUND_QUEUE_LENGTH) {
         index -= SOUND_QUEUE_LENGTH;
      }

      while (index < 0) {
         index += SOUND_QUEUE_LENGTH;
      }

      return index;
   }

   /** Returns where queue entry {@code index} of {@code channel} starts in {@code soundQueue}. */
   private static int soundQueueSlot(int channel, int index) {
      return channel * SOUND_QUEUE_LENGTH * SOUND_COMMAND_INTS + index * SOUND_COMMAND_INTS;
   }

   /** Returns field {@code field} (a COMMAND_* offset, 0 = type) of the command at the head of {@code channel}'s queue. */
   private static int soundQueueValue(int channel, int field) {
      return soundQueue[soundQueueSlot(channel, soundQueueHead[channel]) + field];
   }

   /**
    * Appends a command to {@code channel}'s queue. An earlier queued command of the same type is
    * cancelled (its type set to 0), except that a play or prepare command is only cancelled when
    * its priority is at least the new one's.
    */
   private static void queueSoundCommand(int channel, int command, int sound, int priority, int volume, int loops) {
      if (!soundEnabled) {
          return;
      }
      int head = soundQueueHead[channel];
      int length = soundQueueLength[channel];
      int tail = wrapQueueIndex(head + length);
      for (int i = 0; i < length; i++) {
            int index = wrapQueueIndex(tail - i - 1);
            int slot = soundQueueSlot(channel, index);
            // soundQueue[slot] is the command's COMMAND_TYPE (offset 0)
            if (soundQueue[slot] == command && (command != SOUND_PLAY && command != SOUND_PREPARE || soundQueue[slot + COMMAND_PRIORITY] >= priority)) {
               soundQueue[slot] = 0; // cancel: COMMAND_TYPE 0
            }
         }
      int newSlot = soundQueueSlot(channel, tail);
      soundQueue[newSlot] = command; // COMMAND_TYPE (offset 0)
      soundQueue[newSlot + COMMAND_SOUND] = sound;
      soundQueue[newSlot + COMMAND_PRIORITY] = priority;
      soundQueue[newSlot + COMMAND_VOLUME] = volume;
      soundQueue[newSlot + COMMAND_LOOPS] = loops;
      soundQueueLength[channel]++;
   }

   /**
    * Creates the sound channels and their command queues and 10 empty sound slots, and turns
    * sound on. Called once at startup. {@code unused} is ignored (the game passes 10).
    */
   static void initSound(int unused) {
      channelPlayer = new javax.microedition.media.Player[SOUND_CHANNELS];
      channelSound = new int[SOUND_CHANNELS];
      channelPriority = new int[SOUND_CHANNELS];
      channelState = new int[SOUND_CHANNELS];
      channelVolume = new int[SOUND_CHANNELS];
      channelLoops = new int[SOUND_CHANNELS];
      soundQueue = new int[SOUND_CHANNELS * SOUND_QUEUE_LENGTH * SOUND_COMMAND_INTS];
      soundQueueHead = new int[SOUND_CHANNELS];
      soundQueueLength = new int[SOUND_CHANNELS];

      for (int channel = 0; channel < SOUND_CHANNELS; channel++) {
         channelSound[channel] = -1;
         soundQueueHead[channel] = 0;
         soundQueueLength[channel] = 0;
      }

      soundData = new byte[soundSlotCount = 10][];
      soundMediaTypeIndex = new int[soundSlotCount];
      soundVolume = 100;
      soundEnabled = true;
   }

   /** Loads entry {@code index} of resource pack {@code packName} into sound slot {@code index}. */
   static void loadSound(String packName, int index) {
      loadSoundFromPack(packName, index, true);
   }

   /** Loads sound {@code index} from pack {@code packName}. Inlined by the original's optimizer. */
   private static void loadSoundFromPack(String packName, int index, boolean option) {
      ignoreOption(option);
      if (soundEnabled && index >= 0) {
         GameLib.openPack(packName);
         byte[] data = GameLib.readPackEntry(index);
         setSoundData(data, GameLib.packEntryFlags, index, true);
      }
   }

   /** Stores a loaded sound and its format in slot {@code index}. Inlined by the original's optimizer. */
   private static void setSoundData(byte[] data, int format, int index, boolean option) {
      ignoreOption(option);
      if (soundEnabled) {
         soundData[index] = data;
         soundMediaTypeIndex[index] = format;
      }
   }

   /**
    * MATCHING AID (not original code): does nothing. Gameloft's optimizer kept the unused
    * parameters here, but our ProGuard replay would delete them; passing them to this method keeps
    * them, so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static void ignoreOption(boolean option) {
   }

   /** Frees the data of sound slot {@code index}. */
   static void unloadSound(int index) {
      if (!soundEnabled) {
          return;
      }
      if (index < 0) {
          return;
      }
      soundData[index] = null;
      GameLib.gc();
   }

   /** Queues closing {@code channel}'s player. */
   static final void releaseChannel(int channel) {
      queueSoundCommand(channel, SOUND_RELEASE, -1, -1, -1, -1);
   }

   /**
    * Queues playing sound slot {@code sound} on {@code channel} once at full volume, with
    * {@code priority}. {@code loops} and {@code volume} are ignored (always 1 and 100).
    */
   static void playSound(int channel, int sound, int loops, int volume, int priority) {
      if (sound < 0) {
          return;
      }
      queueSoundCommand(channel, SOUND_PLAY, sound, priority, 100, 1);
   }

   /** Queues stopping {@code channel}. */
   // Matches the retail bytecode in the 1-pass ProGuard replay: the retail game keeps the
   // command value 4 in a local that is never read, a leftover of the optimizer inlining
   // queueChannelCommand in its last pass, and a single pass reproduces that leftover.
   static final void stopChannel(int channel) {
      queueChannelCommand(channel, SOUND_STOP);
   }

   /** Queues sound command {@code command} for {@code channel} with no arguments. Inlined by the original's optimizer. */
   private static void queueChannelCommand(int channel, int command) {
      queueSoundCommand(channel, command, -1, -1, -1, -1);
   }

   /**
    * Runs a prepare (or the first step of a play) command: unless the channel is busy with a
    * higher-priority sound or already holds this sound, replaces its player with a new,
    * prefetched one for the queued sound.
    */
   private static void prepareChannel(int channel) throws Exception {
      int sound = soundQueueValue(channel, COMMAND_SOUND);
      int priority = soundQueueValue(channel, COMMAND_PRIORITY);
      if (!(channelState[channel] != CHANNEL_PLAYING || channelPriority[channel] >= priority)) {
          return;
      }
      if (!(channelSound[channel] != sound || channelState[channel] == CHANNEL_EMPTY)) {
          return;
      }
      releasePlayer(channel);
      channelPlayer[channel] = Manager.createPlayer(new ByteArrayInputStream(soundData[sound]), GameLib.getString(soundMediaTypeIndex[sound]));
      if (channelPlayer[channel] == null) {
          return;
      }
      channelPlayer[channel].realize();
      channelPlayer[channel].prefetch();
      channelState[channel] = CHANNEL_READY;
      channelSound[channel] = sound;
   }

   /** Sets the master volume (0 to 100) and applies it to every channel that has a player. */
   static void setSoundVolume(int volume) {
       if (!soundEnabled) {
           return;
       }
       soundVolume = volume;
       try {
           for (int channel = 0; channel < SOUND_CHANNELS; channel++) {
               if (channelPlayer[channel] != null && channelPlayer[channel] != null) {
                   ((VolumeControl) channelPlayer[channel].getControl("VolumeControl")).setLevel(channelVolume[channel] * soundVolume * 100 / 10000);
               }
           }
           return;
       } catch (Exception e) {
       }
   }

   /**
    * Called every frame: marks channels whose sound has ended as ready, then runs every queued
    * command of every channel.
    */
   static void updateSound() {
      if (soundEnabled) {
         for (int channel = 0; channel < SOUND_CHANNELS; channel++) {
            // A channel that was playing but whose player stopped is ready again
            if (soundQueueLength[channel] > 0 && channelState[channel] == CHANNEL_PLAYING) {
               boolean playing;
               try {
                  playing = isChannelPlaying(channel);
               } catch (Exception e) {
                  playing = false;
               }

               if (!playing) {
                  channelState[channel] = CHANNEL_READY;
               }
            }

            // Run the queued commands (cancelled ones have type 0 and do nothing)
            while (soundQueueLength[channel] > 0) {
               try {
                  switch (soundQueueValue(channel, COMMAND_TYPE)) {
                     case SOUND_PREPARE:
                        prepareChannel(channel);
                        break;
                     case SOUND_RELEASE:
                        releasePlayer(channel);
                        break;
                     case SOUND_PLAY:
                        startQueuedSound(channel);
                        break;
                     case SOUND_STOP:
                        stopQueuedSound(channel);
                        break;
                     case SOUND_PAUSE:
                        pauseQueuedSound(channel);
                        break;
                     case SOUND_RESUME:
                        resumeQueuedSound(channel);
                  }
               } catch (Exception e) {
               }

               popSoundQueue(channel);
            }
         }
      }
   }

   /** Starts the sound at the head of {@code channel}'s queue. Inlined by the original's optimizer. */
   private static void startQueuedSound(int channel) throws Exception {
      prepareChannel(channel);
      if (channelState[channel] != CHANNEL_READY || channelPlayer[channel] == null) {
         return;
      }

      int sound = soundQueueValue(channel, COMMAND_SOUND);
      int priority = soundQueueValue(channel, COMMAND_PRIORITY);
      int loops = soundQueueValue(channel, COMMAND_LOOPS);
      int volume = soundQueueValue(channel, COMMAND_VOLUME);
      if (loops == 0) {
         channelPlayer[channel].setLoopCount(-1);
      } else {
         channelPlayer[channel].setLoopCount(loops);
      }

      ((VolumeControl)channelPlayer[channel].getControl("VolumeControl")).setLevel(volume * soundVolume * 100 / 10000);
      channelPlayer[channel].start();
      channelState[channel] = CHANNEL_PLAYING;
      channelVolume[channel] = volume;
      channelLoops[channel] = loops;
      channelPriority[channel] = priority;
      channelSound[channel] = sound;
   }

   /** Stops {@code channel} and releases its player. Inlined by the original's optimizer. */
   private static void stopQueuedSound(int channel) throws Exception {
      if (channelPlayer[channel] != null) {
         channelPlayer[channel].stop();
         channelState[channel] = CHANNEL_READY;
         releasePlayer(channel);
      }
   }

   /** Pauses {@code channel} if it is playing. Inlined by the original's optimizer. */
   private static void pauseQueuedSound(int channel) throws Exception {
      if (channelState[channel] == CHANNEL_PLAYING && channelPlayer[channel] != null) {
         channelPlayer[channel].stop();
         channelState[channel] = CHANNEL_PAUSED;
      }
   }

   /** Resumes {@code channel} if it is paused. Inlined by the original's optimizer. */
   private static void resumeQueuedSound(int channel) throws Exception {
      if (channelState[channel] == CHANNEL_PAUSED && channelPlayer[channel] != null) {
         channelPlayer[channel].start();
         channelState[channel] = CHANNEL_PLAYING;
      }
   }

   /** Drops the command at the head of {@code channel}'s queue. Inlined by the original's optimizer. */
   private static void popSoundQueue(int channel) {
      soundQueueHead[channel] = wrapQueueIndex(soundQueueHead[channel] + 1);
      soundQueueLength[channel]--;
   }

   /** Does nothing; the class implements {@link Runnable} but no thread runs it. */
   public void run() {
   }

   /** Returns whether {@code channel}'s player exists and is in the STARTED state. */
   protected static boolean isChannelPlaying(int channel) {
       if (!soundEnabled) {
           return false;
       } else {
           if (channelPlayer[channel] == null) {
               return false;
           } else {
               if (channelPlayer[channel].getState() != javax.microedition.media.Player.STARTED) {
                   return false;
               } else {
                   return true;
               }
           }
       }
   }

   /** Stops, deallocates and closes {@code channel}'s player and marks the channel empty. */
   private static void releasePlayer(int channel) throws Exception {
      if (!soundEnabled) {
          return;
      }
      if (channelPlayer[channel] != null) {
            channelPlayer[channel].stop();
            channelPlayer[channel].deallocate();
            channelPlayer[channel].close();
            channelPlayer[channel] = null;
            GameLib.gc();
         }
      channelState[channel] = CHANNEL_EMPTY;
   }

   /** Stops every channel at once (queues a stop on each and runs the queues). */
   static void stopAllSounds() {
      for (int channel = 0; channel < SOUND_CHANNELS; channel++) {
         stopChannel(channel);
      }

      updateSound();
   }

   /**
    * Sets up the tile layer tables for a view of {@code viewWidth} x {@code viewHeight} pixels.
    * Tiles are always 16 x 16: {@code tileWidth} and {@code tileHeight} are ignored (the game
    * passes 16, 16).
    */
   static void initTilemap(int viewWidth, int viewHeight, int tileWidth, int tileHeight) {
      tilemapParams = new int[TILEMAP_PARAMS_SIZE];
      layerInfo = new int[LAYER_COUNT][LAYER_INFO_SIZE];
      layerData = new byte[LAYER_COUNT][LAYER_DATA_SIZE][];
      layerBuffer = new Image[LAYER_COUNT][1];
      layerBufferGraphics = new Graphics[LAYER_COUNT][1];
      layerTileset = new Sprite[LAYER_COUNT];
      tilemapParams[TILEMAP_VIEW_WIDTH] = viewWidth;
      tilemapParams[TILEMAP_VIEW_HEIGHT] = viewHeight;
      tilemapParams[TILEMAP_TILE_WIDTH] = 16;
      tilemapParams[4] = 0; // TODO-SLOT: written 0 here, never read (slots 2..4 and 5..7 may be x and y triplets)
      tilemapParams[TILEMAP_TILE_HEIGHT] = 16;
      tilemapParams[7] = 0; // TODO-SLOT: written 0 here, never read (slots 2..4 and 5..7 may be x and y triplets)
      tilemapReady = true;
   }

   /** Returns whether {@code layer} has any of the LAYER_* flag bits in {@code flag}. */
   private static final boolean hasLayerFlag(int layer, int flag) {
      if ((layerInfo[layer][LAYER_FLAGS] & flag) != 0) {
          return true;
      } else {
          return false;
      }
   }

   /** Sets or clears the LAYER_* flag bits {@code flag} of {@code layer}. */
   private static final void setLayerFlag(int layer, int flag, boolean on) {
       if (on) {
           layerInfo[layer][LAYER_FLAGS] |= flag;
           return;
       } else {
           layerInfo[layer][LAYER_FLAGS] &= ~flag;
       }
   }

   /**
    * Sets up tile layer {@code layer}: {@code header} holds its width and height in tiles (two
    * little-endian shorts), {@code tiles} one tileset frame or module per tile (255 = empty) and
    * {@code tileFlags} per-tile flip bits (may be null). Also makes the off-screen buffer, which
    * all layers share. {@code wrapX} / {@code wrapY} are 1 for a layer that repeats.
    * {@code unusedX} and {@code unusedY} are ignored (the game passes 0, 16).
    */
   static void loadLayer(int layer, byte[] header, byte[] tiles, byte[] tileFlags, Sprite tileset, int unusedX, int unusedY, int wrapX, int wrapY) {
      if (!tilemapReady) {
          return;
      }
      resetLayer(layer, false);
      layerData[layer][LAYER_DATA_TILES] = tiles;
      layerData[layer][LAYER_DATA_FLIPS] = tileFlags;
      layerInfo[layer][LAYER_COLS] = GameLib.readShortLE(header, 0);
      layerInfo[layer][LAYER_ROWS] = GameLib.readShortLE(header, 2);
      layerInfo[layer][LAYER_WIDTH] = layerInfo[layer][LAYER_COLS] * tilemapParams[TILEMAP_TILE_WIDTH];
      layerInfo[layer][LAYER_HEIGHT] = layerInfo[layer][LAYER_ROWS] * tilemapParams[TILEMAP_TILE_HEIGHT];
      layerTileset[layer] = tileset;
      try {
            // The buffer covers the view rounded up to whole tiles, plus one tile
            int extraX = tilemapParams[TILEMAP_VIEW_WIDTH] % tilemapParams[TILEMAP_TILE_WIDTH];
            int spareCols = 1 + (extraX != 0 ? 1 : 0);
            layerInfo[layer][LAYER_BUFFER_WIDTH] = tilemapParams[TILEMAP_VIEW_WIDTH] - extraX + spareCols * tilemapParams[TILEMAP_TILE_WIDTH];
            int extraY = tilemapParams[TILEMAP_VIEW_HEIGHT] % tilemapParams[TILEMAP_TILE_HEIGHT];
            int spareRows = 1 + (extraY != 0 ? 1 : 0);
            layerInfo[layer][LAYER_BUFFER_HEIGHT] = tilemapParams[TILEMAP_VIEW_HEIGHT] - extraY + spareRows * tilemapParams[TILEMAP_TILE_HEIGHT];
            // The first layer (the background) makes the buffer; the other layers share it
            if (MAP_LAYER_BACKGROUND == layer) {
               if (layerBuffer[layer][0] == null
                  || layerBuffer[layer][0].getWidth() != layerInfo[layer][LAYER_BUFFER_WIDTH]
                  || layerBuffer[layer][0].getHeight() != layerInfo[layer][LAYER_BUFFER_HEIGHT]) {
                  layerBuffer[layer][0] = Image.createImage(layerInfo[layer][LAYER_BUFFER_WIDTH], layerInfo[layer][LAYER_BUFFER_HEIGHT]);
                  layerBufferGraphics[layer][0] = layerBuffer[layer][0].getGraphics();
               }
            } else {
               layerBuffer[layer][0] = layerBuffer[MAP_LAYER_BACKGROUND][0];
               layerBufferGraphics[layer][0] = layerBufferGraphics[MAP_LAYER_BACKGROUND][0];
            }

            setLayerFlag(layer, LAYER_BUFFERED, true);
         } catch (Exception e) {
         }
      layerInfo[layer][LAYER_BUFFERED_FIRST_COL] = -1;
      layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] = -1;
      layerInfo[layer][LAYER_BUFFERED_LAST_COL] = -1;
      layerInfo[layer][LAYER_BUFFERED_LAST_ROW] = -1;
      // Entries 0 and 1 must both be 1 for drawLayer to draw the layer. Nothing sets one without
      // the other, so which is which (perhaps "enabled" and "visible") cannot be told.
      layerInfo[layer][0] = 1; // TODO-SLOT: draw gate; 1 here, 0 after resetLayer; drawLayer needs slots 0 and 1 both 1
      layerInfo[layer][1] = 1; // TODO-SLOT: draw gate; 1 here, 0 after resetLayer; drawLayer needs slots 0 and 1 both 1
      layerInfo[layer][LAYER_SCROLL_X] = 0;
      layerInfo[layer][LAYER_SCROLL_Y] = 0;
      setLayerFlag(layer, LAYER_WRAP_X, wrapX == 1);
      setLayerFlag(layer, LAYER_WRAP_Y, wrapY == 1);
      setLayerFlag(layer, LAYER_FLIP_Y, false);
   }

   /** Clears tile layer {@code layer} and drops its buffer references. */
   static void clearLayer(int layer) {
      resetLayer(layer, true);
   }

   /** Clears {@code layer}'s info, tile data and tileset, and its buffer references when {@code clearBuffer}. */
   private static void resetLayer(int layer, boolean clearBuffer) {
      if (!tilemapReady) {
          return;
      }
      layerInfo[layer] = new int[LAYER_INFO_SIZE];
      if (clearBuffer) {
            layerBuffer[layer] = new Image[1];
            layerBufferGraphics[layer] = new Graphics[1];
         }
      layerData[layer] = new byte[LAYER_DATA_SIZE][];
      layerTileset[layer] = null;
   }

   /**
    * Draws tile layer {@code layer} (or every layer when it is -1) at its scroll position, shifted
    * down by {@code offsetY}; {@code offsetX} is ignored. A buffered layer first redraws the
    * tile columns and rows that scrolled into its wrap-around buffer, then copies the buffer to
    * {@code g} in up to four pieces. With a null {@code g} only the buffer is updated.
    */
   // ORIGINAL BEHAVIOR (not byte-identical): Everything matches except one spot:
   //   blitLayerBuffer(..., y + 0), where the retail bytecode keeps 'ILOAD y; ICONST_0; IADD'. Our
   //   ProGuard 4.2 replay folds the '+ 0' away in every source form tried (literal, local, static
   //   field, getter). Behavior is identical.
   static void drawLayer(Graphics g, int offsetX, int offsetY, int layer) {
      if (tilemapReady) {
         int clipX = 0;
         int clipY = 0;
         int clipWidth = 0;
         int clipHeight = 0;
         if (g != null) {
            clipX = g.getClipX();
            clipY = g.getClipY();
            clipWidth = g.getClipWidth();
            clipHeight = g.getClipHeight();
         }

         int viewWidth = tilemapParams[TILEMAP_VIEW_WIDTH];
         int viewHeight = tilemapParams[TILEMAP_VIEW_HEIGHT];
         if (layer == -1) {
            for (int i = 0; i < LAYER_COUNT; i++) {
               drawLayer(g, 0, 0, i);
            }
         } else if (layerInfo[layer][0] == 1 && layerInfo[layer][1] == 1) { // TODO-SLOT: draw gate slots 0 and 1, set together by loadLayer
            int scrollX = layerInfo[layer][LAYER_SCROLL_X];
            int scrollY = layerInfo[layer][LAYER_SCROLL_Y];
            // PORT (HUD = MOBILE): the stage also fills the rows above and below the view, under the
            // 240x320 HUD (bandTop / bandBottom, set by Game only while that HUD is on)
            if (g != null && (bandTop | bandBottom) != 0 && (layer == 0 || layer == 1)) {
               if (!(unleashed.hdart.HdArt.active() && drawHdLayer(g, layer, scrollX, scrollY, offsetY, viewWidth, viewHeight))) {
                  drawLayerDirect(g, layer, scrollX, scrollY, offsetY, viewWidth, viewHeight);
               }
               g.setClip(clipX, clipY, clipWidth, clipHeight);
               return;
            }
            // PORT (art): MOBILE JAVA draws v1.2.5's painted background in place of layer 0 (see drawHdLayer)
            if (g != null && unleashed.hdart.HdArt.active() && drawHdLayer(g, layer, scrollX, scrollY, offsetY, viewWidth, viewHeight)) {
               return;
            }
            if (hasLayerFlag(layer, LAYER_BUFFERED)) {
               // Visible tile range (rounding negative scrolls down)
               int floorX = scrollX;
               int floorY = scrollY;
               if (floorX < 0) {
                  floorX -= tilemapParams[TILEMAP_TILE_WIDTH];
               }

               if (floorY < 0) {
                  floorY -= tilemapParams[TILEMAP_TILE_HEIGHT];
               }

               int firstCol = floorX / tilemapParams[TILEMAP_TILE_WIDTH];
               int firstRow = floorY / tilemapParams[TILEMAP_TILE_HEIGHT];
               int lastCol = firstCol + layerInfo[layer][LAYER_BUFFER_WIDTH] / tilemapParams[TILEMAP_TILE_WIDTH] - 1;
               int lastRow = firstRow + layerInfo[layer][LAYER_BUFFER_HEIGHT] / tilemapParams[TILEMAP_TILE_HEIGHT] - 1;
               // Redraw the columns that came into view
               if (layerInfo[layer][LAYER_BUFFERED_FIRST_COL] != firstCol || layerInfo[layer][LAYER_BUFFERED_LAST_COL] != lastCol) {
                  int fromCol;
                  int toCol;
                  if (layerInfo[layer][LAYER_BUFFERED_FIRST_COL] >= firstCol && layerInfo[layer][LAYER_BUFFERED_LAST_COL] >= lastCol) {
                     if (layerInfo[layer][LAYER_BUFFERED_FIRST_COL] > lastCol) {
                        fromCol = firstCol;
                        toCol = lastCol;
                     } else {
                        fromCol = firstCol;
                        toCol = layerInfo[layer][LAYER_BUFFERED_FIRST_COL] - 1;
                     }
                  } else if (layerInfo[layer][LAYER_BUFFERED_LAST_COL] < firstCol) {
                     fromCol = firstCol;
                     toCol = lastCol;
                  } else {
                     fromCol = layerInfo[layer][LAYER_BUFFERED_LAST_COL] + 1;
                     toCol = lastCol;
                  }

                  drawLayerTiles(layerBufferGraphics[layer][0], layer, fromCol, firstRow, toCol - fromCol, lastRow - firstRow, 0, 0);
                  layerInfo[layer][LAYER_BUFFERED_FIRST_COL] = firstCol;
                  layerInfo[layer][LAYER_BUFFERED_LAST_COL] = lastCol;
               }

               // Redraw the rows that came into view
               if (layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] != firstRow || layerInfo[layer][LAYER_BUFFERED_LAST_ROW] != lastRow) {
                  int fromRow;
                  int toRow;
                  if (layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] >= firstRow && layerInfo[layer][LAYER_BUFFERED_LAST_ROW] >= lastRow) {
                     if (layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] > lastRow) {
                        fromRow = firstRow;
                        toRow = lastRow;
                     } else {
                        fromRow = firstRow;
                        toRow = layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] - 1;
                     }
                  } else if (layerInfo[layer][LAYER_BUFFERED_LAST_ROW] < firstRow) {
                     fromRow = firstRow;
                     toRow = lastRow;
                  } else {
                     fromRow = layerInfo[layer][LAYER_BUFFERED_LAST_ROW] + 1;
                     toRow = lastRow;
                  }

                  drawLayerTiles(layerBufferGraphics[layer][0], layer, firstCol, fromRow, lastCol - firstCol, toRow - fromRow, 0, 0);
                  layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] = firstRow;
                  layerInfo[layer][LAYER_BUFFERED_LAST_ROW] = lastRow;
               }

               // Copy the wrap-around buffer to the screen: 1, 2 or 4 pieces
               if (g != null) {
                  while (scrollX < 0) {
                     scrollX += layerInfo[layer][LAYER_BUFFER_WIDTH];
                  }

                  while (scrollY < 0) {
                     scrollY += layerInfo[layer][LAYER_BUFFER_HEIGHT];
                  }

                  int srcX = scrollX % layerInfo[layer][LAYER_BUFFER_WIDTH];
                  int srcY = scrollY % layerInfo[layer][LAYER_BUFFER_HEIGHT];
                  int srcEndX = (scrollX + viewWidth) % layerInfo[layer][LAYER_BUFFER_WIDTH];
                  int srcEndY = (scrollY + viewHeight) % layerInfo[layer][LAYER_BUFFER_HEIGHT];
                  if (srcEndX > srcX) {
                     if (srcEndY > srcY) {
                        blitLayerBuffer(g, layer, srcX, srcY, viewWidth, viewHeight, 0, offsetY + 0);
                     } else {
                        blitLayerBuffer(g, layer, srcX, srcY, viewWidth, viewHeight - srcEndY, 0, offsetY + 0);
                        blitLayerBuffer(g, layer, srcX, 0, viewWidth, srcEndY, 0, viewHeight - srcEndY + offsetY);
                     }
                  } else if (srcEndY > srcY) {
                     blitLayerBuffer(g, layer, srcX, srcY, viewWidth - srcEndX, viewHeight, 0, offsetY + 0);
                     blitLayerBuffer(g, layer, 0, srcY, srcEndX, viewHeight, viewWidth - srcEndX, offsetY + 0);
                  } else {
                     blitLayerBuffer(g, layer, srcX, srcY, viewWidth - srcEndX, viewHeight - srcEndY, 0, offsetY + 0);
                     blitLayerBuffer(g, layer, srcX, 0, viewWidth - srcEndX, srcEndY, 0, viewHeight - srcEndY + offsetY);
                     blitLayerBuffer(g, layer, 0, srcY, srcEndX, viewHeight - srcEndY, viewWidth - srcEndX, offsetY + 0);
                     blitLayerBuffer(g, layer, 0, 0, srcEndX, srcEndY, viewWidth - srcEndX, viewHeight - srcEndY + offsetY);
                  }
               }
            } else {
               // Unbuffered: draw the visible tiles straight to g
               int floorX = scrollX;
               int floorY = scrollY;
               if (floorX < 0) {
                  floorX -= tilemapParams[TILEMAP_TILE_WIDTH];
               }

               if (floorY < 0) {
                  floorY -= tilemapParams[TILEMAP_TILE_HEIGHT];
               }

               int firstCol = floorX / tilemapParams[TILEMAP_TILE_WIDTH];
               int firstRow = floorY / tilemapParams[TILEMAP_TILE_HEIGHT];
               int colCount;
               if ((colCount = viewWidth / tilemapParams[TILEMAP_TILE_WIDTH]) * tilemapParams[TILEMAP_TILE_WIDTH] < viewWidth) {
                  colCount++;
               }

               int rowCount;
               if ((rowCount = viewHeight / tilemapParams[TILEMAP_TILE_HEIGHT]) * tilemapParams[TILEMAP_TILE_HEIGHT] < viewHeight) {
                  rowCount++;
               }

               int drawX = firstCol * tilemapParams[TILEMAP_TILE_WIDTH] - scrollX;
               int drawY = firstRow * tilemapParams[TILEMAP_TILE_HEIGHT] - scrollY;
               drawLayerTiles(g, layer, firstCol, firstRow, colCount, rowCount, drawX, drawY + offsetY);
            }

            if (g != null) {
               g.setClip(clipX, clipY, clipWidth, clipHeight);
            }
         }
      }
   }

   /** PORT (art): layer 0 was drawn as the MOBILE JAVA background this frame (layer 1 then skips the buffer). */
   private static boolean hdBackgroundDrawn;

   /**
    * PORT (HUD = MOBILE): rows above ({@code bandTop}) and below ({@code bandBottom}) the level view
    * that layers 0 and 1 also fill, so the stage shows under the 240x320 HUD as on that build. Set by
    * Game around the level drawing while the MOBILE HUD is on; 0 otherwise (the original drawing).
    */
   static int bandTop;
   static int bandBottom;

   /**
    * PORT (HUD = MOBILE): whether tile row {@code row} of {@code layer} is one the original camera can
    * ever show (rows outside that, e.g. a filler row above the top, stay undrawn in the bands).
    */
   private static boolean rowReachable(int layer, int row, int viewHeight) {
      int tileHeight = tilemapParams[TILEMAP_TILE_HEIGHT];
      int maxScroll = Math.max(0, layerInfo[layer][LAYER_HEIGHT] - viewHeight);
      int a = Math.max(0, Math.min(maxScroll, toLayerScrollY(layer, Game.cameraMinY)));
      int b = Math.max(0, Math.min(maxScroll, toLayerScrollY(layer, Math.max(Game.cameraMinY, Game.cameraMaxY))));
      return row >= Math.min(a, b) / tileHeight && row <= (Math.max(a, b) + viewHeight - 1) / tileHeight;
   }

   /**
    * PORT (HUD = MOBILE): draws the reachable rows {@code firstRow}..{@code firstRow + rowCount} of {@code layer} straight to {@code g}.
    * Below the ground layer's last row (the camera at the stage's bottom: the original's bottom HUD bar covered
    * what is past the map), that row carries on down into the bottom band, so the floor reaches the screen's edge.
    */
   private static void drawReachableRows(Graphics g, int layer, int firstCol, int firstRow, int colCount, int rowCount, int scrollX, int scrollY, int offsetY, int viewHeight) {
      int tileWidth = tilemapParams[TILEMAP_TILE_WIDTH];
      int tileHeight = tilemapParams[TILEMAP_TILE_HEIGHT];
      int rows = layerInfo[layer][LAYER_ROWS];
      boolean carryOn = layer == MAP_LAYER_MAIN && bandBottom > 0 && rows > 0 && !hasLayerFlag(layer, LAYER_WRAP_Y)
         && rowReachable(layer, rows - 1, viewHeight);
      for (int r = firstRow; r <= firstRow + rowCount; r++) {
         if (r >= 0 && r < rows && rowReachable(layer, r, viewHeight)) {
            drawLayerTiles(g, layer, firstCol, r, colCount, 0, firstCol * tileWidth - scrollX, r * tileHeight - scrollY + offsetY);
         } else if (carryOn && r >= rows) {
            drawLayerTiles(g, layer, firstCol, rows - 1, colCount, 0, firstCol * tileWidth - scrollX, r * tileHeight - scrollY + offsetY);
         }
      }
   }

   /**
    * PORT (HUD = MOBILE): draws layer {@code layer}'s tiles straight to {@code g} (the original's
    * unbuffered path) over the view and the bands around it, at the same screen places as the view's
    * own drawing. The buffer is marked out of date, so the buffered path redraws it whole if it takes
    * over again.
    */
   private static void drawLayerDirect(Graphics g, int layer, int scrollX, int scrollY, int offsetY, int viewWidth, int viewHeight) {
      int tileWidth = tilemapParams[TILEMAP_TILE_WIDTH];
      int tileHeight = tilemapParams[TILEMAP_TILE_HEIGHT];
      int top = scrollY - bandTop;
      int firstCol = (scrollX < 0 ? scrollX - tileWidth : scrollX) / tileWidth;
      int firstRow = (top < 0 ? top - tileHeight : top) / tileHeight;
      int colCount = (viewWidth + tileWidth - 1) / tileWidth;
      int rowCount = (viewHeight + bandTop + bandBottom + tileHeight - 1) / tileHeight;
      boolean buffered = hasLayerFlag(layer, LAYER_BUFFERED);
      setLayerFlag(layer, LAYER_BUFFERED, false);
      try {
         g.setClip(0, offsetY - bandTop, viewWidth, viewHeight + bandTop + bandBottom);
         int rows = layerInfo[layer][LAYER_ROWS];
         if (layer == 0 && !hasLayerFlag(layer, LAYER_WRAP_Y) && rows > 0) {
            // the background is only stretched from the rows the view itself shows: the row at the
            // view's top carries on up into the top band, the row at its bottom down into the bottom one
            int minRow = Math.max(0, (Math.max(0, scrollY) + tileHeight - 1) / tileHeight); // first whole row in view
            int maxRow = Math.min(rows - 1, (scrollY + viewHeight) / tileHeight - 1); // last whole row in view
            if (maxRow < minRow) {
               maxRow = minRow;
            }
            for (int r = firstRow; r <= firstRow + rowCount; r++) {
               int src = r < minRow ? minRow : (r > maxRow ? maxRow : r);
               drawLayerTiles(g, layer, firstCol, src, colCount, 0, firstCol * tileWidth - scrollX, r * tileHeight - scrollY + offsetY);
            }
         } else {
            drawReachableRows(g, layer, firstCol, firstRow, colCount, rowCount, scrollX, scrollY, offsetY, viewHeight);
         }
      } finally {
         setLayerFlag(layer, LAYER_BUFFERED, buffered);
      }
      layerInfo[layer][LAYER_BUFFERED_FIRST_COL] = -1;
      layerInfo[layer][LAYER_BUFFERED_FIRST_ROW] = -1;
      layerInfo[layer][LAYER_BUFFERED_LAST_COL] = -1;
      layerInfo[layer][LAYER_BUFFERED_LAST_ROW] = -1;
   }

   /**
    * PORT (widescreen, Game.drawArenaWalls): draws tile ({@code col}, {@code row}) of {@code layer}
    * at screen position ({@code x}, {@code y}), straight to {@code g} (the layer buffer is
    * untouched).
    */
   static boolean hasTile(int layer, int col, int row) {
      int cols = layerInfo[layer][LAYER_COLS];
      if (!tilemapReady || col < 0 || row < 0 || col >= cols || row >= layerInfo[layer][LAYER_ROWS]) {
         return false;
      }
      return (layerData[layer][LAYER_DATA_TILES][col + row * cols] & 0xFF) != 255;
   }

   /** PORT (widescreen, Game.drawArenaWalls): see drawTileAt. */
   static void drawTileAt(Graphics g, int layer, int col, int row, int x, int y) {
      if (!tilemapReady) {
         return;
      }
      boolean buffered = hasLayerFlag(layer, LAYER_BUFFERED);
      setLayerFlag(layer, LAYER_BUFFERED, false);
      try {
         drawLayerTiles(g, layer, col, row, 0, 0, x, y);
      } finally {
         setLayerFlag(layer, LAYER_BUFFERED, buffered);
      }
   }

   /**
    * PORT (art): MOBILE JAVA. Layers 0 and 1 share one opaque buffer, so layer 1's tiles can't be
    * put over a picture that scrolls at its own speed through it. Layer 0: draws v1.2.5's painted
    * background (unleashed.hdart.MapObjects.drawBackground). Layer 1 after it: draws its tiles
    * straight to {@code g}, as the original's unbuffered path does. The buffer is marked out of
    * date, so JAVA CLASSIC redraws it whole when it takes over again. False: draw as the original.
    */
   /** PORT (stages125): a layer scroll kept as the 240x320 build keeps it: 0 if below, else at most {@code max}. */
   private static int stages125LayerScroll(int v, int max) {
      return v < 0 ? 0 : v > max ? max : v;
   }

   /**
    * PORT (stages125, docs/STAGES125.md): where a 240x320 stage's background picture is drawn from: {x, y} of the
    * picture (that build's pixels) at the view's top-left, for a frame drawn with the layer scroll
    * ({@code scrollX}, {@code scrollY}) (game pixels) whose update had ({@code updX}, {@code updY}) and that build's
    * camera ({@code camJX}, {@code camJY}). That build scrolls its background layer at its size against the
    * ground's (columns and rows), from its camera, kept within the layer less its screen (240 x 320) as it keeps
    * every layer's scroll (towards the end of Chun-Nan act 3 the picture stops; vertically the 340 px layer moves
    * at most 20 px, so it stays put on the screen as in the jar); the picture shown is the middle of its screen.
    *
    * <p>A frame drawn between two updates (60 / 120 fps) moves the ground part of the way, but that build's
    * camera is the update's: placed from it, the picture moved with the ground in those frames and jumped back
    * on each update (the background followed the camera up and down while it moved; across the same at the
    * original screen size). That camera is moved with the picture as drawn ({@code scroll - upd}), so every frame
    * is placed by the same rule. On an update's own frame ({@code scroll == upd}) nothing changes.
    *
    * <p>BACKGROUND SCROLL: PARALLAX (unleashed.port.GameOptions.backgroundParallax): down, the layer moves at the
    * rate it moves across (columns / columns: the same depth both ways; Mazuri 44 / 600, Chun-Nan act 3 48 / 720,
    * about 1 px in 14), from where the jar's rule has it at {@code anchorJY} (that build's camera when the stage
    * started), so its horizon is where ORIGINAL has it there. Not kept within the layer: past it the picture's
    * top and bottom rows go on (MapObjects.drawBackgroundAt).
    *
    * @param wide widescreen, @param half then half the wider picture's extra width in that build's pixels
    */
   static int[] stages125BackgroundAt(int scrollX, int scrollY, int updX, int updY, int camJX, int camJY, int cols0, int rows0, int cols1, int rows1,
         boolean wide, int half) {
      return stages125BackgroundAt(scrollX, scrollY, updX, updY, camJX, camJY, cols0, rows0, cols1, rows1, wide, half, false, 0);
   }

   static int[] stages125BackgroundAt(int scrollX, int scrollY, int updX, int updY, int camJX, int camJY, int cols0, int rows0, int cols1, int rows1,
         boolean wide, int half, boolean parallax, int anchorJY) {
      // against the ground and the actors, which are drawn at their 240x320 pixel less the screen's own (its
      // scroll x 5/4 rounded up: Game.stages125DrawExact); rounded down here it sat a pixel off them
      int left = -Math.floorDiv(-scrollX * 5, 4), top = -Math.floorDiv(-scrollY * 5, 4);
      // that build's camera as this frame is drawn
      camJX += left + Math.floorDiv(-updX * 5, 4);
      camJY += top + Math.floorDiv(-updY * 5, 4);
      int sx = cols1 > 0 ? stages125LayerScroll(camJX * cols0 / cols1, cols0 * 20 - 240) : 0;
      int sy = rows1 > 0 ? stages125LayerScroll(camJY * rows0 / rows1, rows0 * 20 - 320) : 0;
      if (parallax && rows1 > 0 && cols1 > 0) {
         sy = stages125LayerScroll(anchorJY * rows0 / rows1, rows0 * 20 - 320) + Math.floorDiv((camJY - anchorJY) * cols0, cols1);
      }
      sx += left - camJX;
      sy += top - camJY;
      if (wide && cols1 > 0) {
         // widescreen: the wider picture's camera leads ahead of that build's (which is centred on the
         // player), so placed from that build's camera the layer moved with the player as the lead changed
         // (and at the layer's end it stopped). The same rule from the picture's own camera: that build's
         // camera centred where the picture is, the layer at its rate, repeating on past its end
         sx = Math.max(0, Math.floorDiv((left + half) * cols0, cols1)) - half;
      }
      return new int[] {sx, sy};
   }

   private static boolean drawHdLayer(Graphics g, int layer, int scrollX, int scrollY, int offsetY, int viewWidth, int viewHeight) {
      if (layer == 0 && unleashed.stages125.Stages125.current() >= 0) {
         // PORT (stages125, docs/STAGES125.md): that build's own rule for its background layer (stages125BackgroundAt)
         int cols0 = layerInfo[MAP_LAYER_BACKGROUND][LAYER_COLS], rows0 = layerInfo[MAP_LAYER_BACKGROUND][LAYER_ROWS], cols1 = layerInfo[MAP_LAYER_MAIN][LAYER_COLS], rows1 = layerInfo[MAP_LAYER_MAIN][LAYER_ROWS];
         // BACKGROUND SCROLL: the anchor is that build's camera when the stage started (taken on an update's frame)
         int anchor = unleashed.hdart.MapObjects.parallaxAnchor(Game.levelIndex, Game.stages125CameraJY);
         boolean parallax = unleashed.port.GameOptions.backgroundParallax;
         int[] at = stages125BackgroundAt(scrollX, scrollY, FrameRate.updateScroll(layer << 1, scrollX), FrameRate.updateScroll((layer << 1) + 1, scrollY),
               Game.stages125CameraJX, Game.stages125CameraJY, cols0, rows0, cols1, rows1, Game.wideExtra() > 0, viewWidth * 5 / 8 - 120, parallax, anchor);
         int sx = at[0], sy = at[1];
         hdBackgroundDrawn = unleashed.hdart.MapObjects.drawBackgroundAt(g, Game.levelIndex, sx, sy, 0, offsetY, viewWidth, viewHeight, bandTop, bandBottom,
               parallax);
      } else if (layer == 0) {
         hdBackgroundDrawn = unleashed.hdart.MapObjects.drawBackground(g, Game.levelIndex, scrollX, scrollY, 0, offsetY, viewWidth, viewHeight,
            layerInfo[MAP_LAYER_MAIN][LAYER_WIDTH], layerInfo[MAP_LAYER_MAIN][LAYER_HEIGHT], bandTop, bandBottom);
      } else if (layer != 1 || !hdBackgroundDrawn) {
         return false;
      } else {
         hdBackgroundDrawn = false;
         int tileWidth = tilemapParams[TILEMAP_TILE_WIDTH];
         int tileHeight = tilemapParams[TILEMAP_TILE_HEIGHT];
         int top = scrollY - bandTop; // PORT (HUD = MOBILE): also the rows of the bands; 0 otherwise
         int firstCol = (scrollX < 0 ? scrollX - tileWidth : scrollX) / tileWidth;
         int firstRow = (top < 0 ? top - tileHeight : top) / tileHeight;
         int colCount = (viewWidth + tileWidth - 1) / tileWidth;
         int rowCount = (viewHeight + bandTop + bandBottom + tileHeight - 1) / tileHeight;
         int clipX = g.getClipX(), clipY = g.getClipY(), clipWidth = g.getClipWidth(), clipHeight = g.getClipHeight();
         boolean buffered = hasLayerFlag(1, LAYER_BUFFERED);
         setLayerFlag(1, LAYER_BUFFERED, false);
         try {
            // PORT (stages125): a 240x320 stage's ground is drawn from its own 240x320 tileset at its own pixels
            if (unleashed.stages125.Stages125.drawGround(g, layerData[MAP_LAYER_MAIN][LAYER_DATA_TILES], layerData[MAP_LAYER_MAIN][LAYER_DATA_FLIPS], layerInfo[MAP_LAYER_MAIN][LAYER_COLS], layerInfo[MAP_LAYER_MAIN][LAYER_ROWS],
                  firstCol, firstRow, colCount, rowCount, scrollX, scrollY, offsetY)) {
               // drawn
            } else if ((bandTop | bandBottom) != 0) {
               drawReachableRows(g, 1, firstCol, firstRow, colCount, rowCount, scrollX, scrollY, offsetY, viewHeight);
            } else {
               drawLayerTiles(g, 1, firstCol, firstRow, colCount, rowCount, firstCol * tileWidth - scrollX, firstRow * tileHeight - scrollY + offsetY);
            }
         } finally {
            setLayerFlag(1, LAYER_BUFFERED, buffered);
            g.setClip(clipX, clipY, clipWidth, clipHeight);
         }
      }
      if (hdBackgroundDrawn || layer == 1) {
         for (int l = 0; l < 2; l++) {
            layerInfo[l][LAYER_BUFFERED_FIRST_COL] = -1;
            layerInfo[l][LAYER_BUFFERED_FIRST_ROW] = -1;
            layerInfo[l][LAYER_BUFFERED_LAST_COL] = -1;
            layerInfo[l][LAYER_BUFFERED_LAST_ROW] = -1;
         }
         return true;
      }
      return false;
   }

   /**
    * Copies the {@code width} x {@code height} area at ({@code srcX}, {@code srcY}) of
    * {@code layer}'s buffer to ({@code destX}, {@code destY}) on {@code g}, by clipping.
    */
   private static void blitLayerBuffer(Graphics g, int layer, int srcX, int srcY, int width, int height, int destX, int destY) {
      g.setClip(destX, destY, width, height);
      g.drawImage(layerBuffer[layer][0], destX - srcX, destY - srcY, 0);
   }

   /**
    * Draws tiles of {@code layer} from column {@code col}, row {@code row} onwards
    * ({@code cols} + 1 columns by {@code rows} + 1 rows) to {@code g}, the first one at
    * ({@code x}, {@code y}). Tile positions wrap for a repeating layer and are clamped to the
    * layer otherwise; drawing into the layer buffer wraps at the buffer's edges.
    */
   // ORIGINAL BEHAVIOR (not byte-identical): The retail bytecode decrements a loop counter as
   //   'ILOAD; DUP; ICONST_1; ISUB; ISTORE' (no IINC). javac always uses IINC for an int local,
   //   and our ProGuard turns 'x = x - 1' back into IINC; no setting tried (javac 8, ProGuard 4.0
   //   to 4.4, 1 or 3 passes) produces it. The rest of the method is fixable. Behavior is
   //   identical.
   private static void drawLayerTiles(Graphics g, int layer, int col, int row, int cols, int rows, int x, int y) {
      boolean buffered = hasLayerFlag(layer, LAYER_BUFFERED);
      boolean wrapX = hasLayerFlag(layer, LAYER_WRAP_X);
      boolean wrapY = hasLayerFlag(layer, LAYER_WRAP_Y);
      int layerCols = layerInfo[layer][LAYER_COLS];
      int layerRows = layerInfo[layer][LAYER_ROWS];
      byte[] tiles = layerData[layer][LAYER_DATA_TILES];
      byte[] tileFlags = layerData[layer][LAYER_DATA_FLIPS];
      int tileWidth = tilemapParams[TILEMAP_TILE_WIDTH];
      int tileHeight = tilemapParams[TILEMAP_TILE_HEIGHT];
      int rowStartX;
      int drawY;
      if (buffered) {
         rowStartX = col * tilemapParams[TILEMAP_TILE_WIDTH] % layerInfo[layer][LAYER_BUFFER_WIDTH] + x;
         drawY = row * tilemapParams[TILEMAP_TILE_HEIGHT] % layerInfo[layer][LAYER_BUFFER_HEIGHT] + y;
         if (rowStartX < 0) {
            rowStartX += layerInfo[layer][LAYER_BUFFER_WIDTH];
         }

         if (drawY < 0) {
            drawY += layerInfo[layer][LAYER_BUFFER_HEIGHT];
         }
      } else {
         rowStartX = x;
         drawY = y;
      }

      // Clamp or wrap the column range
      if (!wrapX) {
         if (col < 0) {
            cols += col;
            col = 0;
         }

         if (col + cols >= layerCols) {
            cols = layerCols - col;
         }
      } else {
         while (col < 0) {
            col += layerCols;
         }

         while (col >= layerCols) {
            col -= layerCols;
         }
      }

      // Clamp or wrap the row range
      if (!wrapY) {
         if (row < 0) {
            rows += row;
            row = 0;
         }

         if (row + rows >= layerRows && (rows = layerRows - row) == 0) {
            return;
         }
      } else {
         while (row < 0) {
            row += layerRows;
         }

         while (row >= layerRows) {
            row -= layerRows;
         }
      }

      while (rows-- >= 0) {
         int drawX = rowStartX;
         int colsLeft = cols;
         int tileCol = col;

         while (colsLeft-- >= 0) {
            int tileIndex;
            int tile;
            if ((tileIndex = tileCol + row * layerCols) < tiles.length && (tile = tiles[tileIndex] & 255) != 255) {
               int flip;
               if (tileFlags == null) {
                  flip = 0;
               } else {
                  flip = tileFlags[tileIndex] & 255;
               }

               if (layerTileset[layer].getFrameCount() == 0) {
                  // The tileset has no frames: tiles are modules
                  layerTileset[layer].paintModule(g, tile, drawX, drawY, flip);
               } else {
                  // Tiles are frames, whose flipped origin is at the far edge
                  int frameX = drawX;
                  int frameY = drawY;
                  if ((flip & TILE_FLIP_X) != 0) {
                     frameX += tilemapParams[TILEMAP_TILE_WIDTH];
                  }

                  if ((flip & TILE_FLIP_Y) != 0) {
                     frameY += tilemapParams[TILEMAP_TILE_HEIGHT];
                  }

                  layerTileset[layer].paintFrame(g, tile, frameX, frameY, flip);
               }
            }

            if (++tileCol >= layerCols) {
               if (!wrapX) {
                  break;
               }

               tileCol = 0;
            }

            drawX += tileWidth;
            if (buffered && drawX >= layerInfo[layer][LAYER_BUFFER_WIDTH]) {
               drawX = 0;
            }
         }

         if (++row >= layerRows) {
            if (!wrapY) {
               break;
            }

            row = 0;
         }

         drawY += tileHeight;
         if (buffered && drawY >= layerInfo[layer][LAYER_BUFFER_HEIGHT]) {
            drawY = 0;
         }
      }
   }

   /** Returns the vertical scroll to store for {@code y}, mirrored when {@code layer} has {@code LAYER_FLIP_Y}. Inlined by the original's optimizer. */
   private static int toLayerScrollY(int layer, int y) {
      return hasLayerFlag(layer, LAYER_FLIP_Y) ? layerInfo[layer][LAYER_HEIGHT] - tilemapParams[TILEMAP_VIEW_HEIGHT] - y : y;
   }

   /**
    * Scrolls {@code layer} to ({@code x}, {@code y}); a layer that does not repeat is kept
    * inside its edges. Called every frame with the camera position.
    */
   static final void setLayerScroll(int layer, int x, int y) {
      layerInfo[layer][LAYER_SCROLL_X] = x;
      layerInfo[layer][LAYER_SCROLL_Y] = toLayerScrollY(layer, y);
      if (!hasLayerFlag(layer, LAYER_WRAP_X)) {
         if (layerInfo[layer][LAYER_SCROLL_X] < 0) {
            layerInfo[layer][LAYER_SCROLL_X] = 0;
         } else if (layerInfo[layer][LAYER_SCROLL_X] + tilemapParams[TILEMAP_VIEW_WIDTH] > layerInfo[layer][LAYER_WIDTH]) {
            layerInfo[layer][LAYER_SCROLL_X] = layerInfo[layer][LAYER_WIDTH] - tilemapParams[TILEMAP_VIEW_WIDTH];
         }
      }

      if (!hasLayerFlag(layer, LAYER_WRAP_Y)) {
         if (layerInfo[layer][LAYER_SCROLL_Y] < 0) {
            layerInfo[layer][LAYER_SCROLL_Y] = 0;
            return;
         }

         if (layerInfo[layer][LAYER_SCROLL_Y] + tilemapParams[TILEMAP_VIEW_HEIGHT] > layerInfo[layer][LAYER_HEIGHT]) {
            layerInfo[layer][LAYER_SCROLL_Y] = layerInfo[layer][LAYER_HEIGHT] - tilemapParams[TILEMAP_VIEW_HEIGHT];
         }
      }
   }

   /** Returns the main layer's ({@link #MAP_LAYER_MAIN}) horizontal scroll; {@code layer} is ignored. */
   static final int getScrollX(int layer) {
      return layerInfo[MAP_LAYER_MAIN][LAYER_SCROLL_X];
   }

   /** Returns the main layer's vertical scroll (un-mirrored); {@code layer} is ignored. */
   static final int getScrollY(int layer) {
      if (hasLayerFlag(MAP_LAYER_MAIN, LAYER_FLIP_Y)) {
          return layerInfo[MAP_LAYER_MAIN][LAYER_HEIGHT] - tilemapParams[TILEMAP_VIEW_HEIGHT] - layerInfo[MAP_LAYER_MAIN][LAYER_SCROLL_Y];
      } else {
          return layerInfo[MAP_LAYER_MAIN][LAYER_SCROLL_Y];
      }
   }

   /** Returns the main layer's width in pixels; {@code layer} is ignored. */
   static final int getLayerWidth(int layer) {
      return layerInfo[MAP_LAYER_MAIN][LAYER_WIDTH];
   }

   /** Returns the main layer's height in pixels; {@code layer} is ignored. */
   static final int getLayerHeight(int layer) {
      return layerInfo[MAP_LAYER_MAIN][LAYER_HEIGHT];
   }

   /** PORT (frame rate): copies layers 0 and 1's stored scroll (x, y, x, y) into {@code out}. */
   static void saveLayerScroll(int[] out) {
      if (layerInfo == null) {
         return;
      }
      for (int layer = 0; layer < 2; layer++) {
         out[layer << 1] = layerInfo[layer][LAYER_SCROLL_X];
         out[(layer << 1) + 1] = layerInfo[layer][LAYER_SCROLL_Y];
      }
   }

   /** PORT (frame rate): sets layers 0 and 1's stored scroll from {@code in} (see saveLayerScroll). */
   static void restoreLayerScroll(int[] in) {
      if (layerInfo == null) {
         return;
      }
      for (int layer = 0; layer < 2; layer++) {
         layerInfo[layer][LAYER_SCROLL_X] = in[layer << 1];
         layerInfo[layer][LAYER_SCROLL_Y] = in[(layer << 1) + 1];
      }
   }
}
