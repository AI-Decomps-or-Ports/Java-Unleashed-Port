import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * A sprite file: modules (rectangles of palette-indexed pixels, or simple shapes), frames (lists
 * of placed modules, or of other frames), and animations (timed lists of frames). Decodes module
 * pixels with the current palette into images, optionally cached, and draws frames and
 * animation frames with flips. A sprite can also be a bitmap font: one frame per character, with
 * text measuring, wrapping and drawing.
 */
public final class Sprite {
   /** Image cache pool 0: the font (Game creates it with 40 slots). Package-private, shared with Game. */
   static final int CACHE_POOL_FONT = 0;
   /** Image cache pool 1: sprites loaded without a prebuilt cache (50 slots; 25 on Werehog stages). */
   static final int CACHE_POOL_SPRITES = 1;
   /** Number of image cache pools (the size of the cache* tables). */
   private static final int CACHE_POOL_COUNT = 2;
   /** Image cache key: the palette is stored above this many bits. */
   private static final int CACHE_KEY_PALETTE_SHIFT = 10;
   /** Image cache key: the module number, in the low 10 bits. */
   private static final int CACHE_KEY_MODULE_MASK = 1023;

   /** Arc shape data (moduleShapeData, MODULE_ARC / MODULE_FILL_ARC): start angle in degrees, passed to Graphics.drawArc / fillArc. */
   private static final int ARC_START_ANGLE = 0;
   /** Arc shape data: arc angle in degrees, passed to Graphics.drawArc / fillArc. */
   private static final int ARC_ANGLE = 1;
   /** Shorts of shape data per arc. */
   private static final int ARC_DATA_LENGTH = 2;
   /** Triangle shape data (MODULE_TRIANGLE / MODULE_FILL_TRIANGLE): x of the second corner, relative to the first (the module position). */
   private static final int TRIANGLE_DX2 = 0;
   /** Triangle shape data: y of the second corner, relative to the first. */
   private static final int TRIANGLE_DY2 = 1;
   /** Triangle shape data: x of the third corner, relative to the first. */
   private static final int TRIANGLE_DX3 = 2;
   /** Triangle shape data: y of the third corner, relative to the first. */
   private static final int TRIANGLE_DY3 = 3;
   /** Shorts of shape data per triangle. */
   private static final int TRIANGLE_DATA_LENGTH = 4;
   /**
    * {@code moduleShapeIndex} holds (module, data start) pairs: offset 0 is the module number
    * (read as {@code moduleShapeIndex[i]}); this offset holds where its data starts in moduleShapeData.
    */
   private static final int SHAPE_INDEX_DATA = 1;

   /**
    * {@code charMap[bucket]} holds (character, frame) pairs; offset in a pair: the character.
    * Offset 0, so a pair at index i is read as {@code charMap[bucket][i]}.
    */
   private static final int CHARMAP_CHAR = 0;
   /** Offset in a {@code charMap[bucket]} pair: the font frame of the character. */
   private static final int CHARMAP_FRAME = 1;
   /** Shorts per (character, frame) pair. */
   private static final int CHARMAP_PAIR_SIZE = 2;
   /** Where a bucket's extra pairs (other characters in the same bucket) start: after its first pair. */
   private static final int CHARMAP_EXTRA_PAIRS = 2;
   /** setCharMap's table: slot 0 holds the bucket count. */
   private static final int CHARMAP_TABLE_BUCKET_COUNT = 0;
   /** setCharMap's table: the first bucket's (character, frame) pair starts here. */
   private static final int CHARMAP_TABLE_FIRST_PAIR = 1;
   /** Font metrics are module y offsets of frame 0: module 0 holds minus the height above the pen y (fontTop). */
   private static final int FONT_MODULE_TOP = 0;
   /** Font metrics: frame 0's module 1 holds the baseline (fontBaseline). */
   private static final int FONT_MODULE_BASELINE = 1;
   /** Font metrics: frame 0's module 2 holds the baseline plus the extra space between lines (lineSpacing = this - baseline). */
   private static final int FONT_MODULE_LINE_END = 2;

   /** {@code lineBreaks} slot 0: the number of lines. */
   private static final int LINE_BREAKS_COUNT = 0;
   /** {@code lineBreaks}: line n's end index (exclusive) is at (n << 1) + LINE_BREAK_END. */
   private static final int LINE_BREAK_END = 1;
   /** {@code lineBreaks}: line n's width in pixels is at (n << 1) + LINE_BREAK_WIDTH (written in order, never read by index). */
   private static final int LINE_BREAK_WIDTH = 2;
   /**
    * findSeparators' bounds: slot 0 holds start - 1, as if a separator stood before the first
    * segment; slot n holds the n-th separator and the last slot the end.
    */
   private static final int SEPARATORS_BEFORE_FIRST = 0;

   /** Sprite flag: the module table stores image x, y positions. */
   private static final int FLAG_MODULE_POSITIONS = 32;
   /** Sprite flag: module widths and heights are shorts, not bytes. */
   private static final int FLAG_MODULE_SIZE_SHORT = 16;
   /** Sprite flag: each frame module has a palette byte. */
   private static final int FLAG_FMODULE_PALETTE = 16384;
   /** Sprite flag: frames have collision / bounding rectangles. */
   private static final int FLAG_FRAME_RECTS = 32768;
   /** Sprite flag: frame rectangles and frame bounds are shorts, not bytes. */
   private static final int FLAG_RECTS_SHORT = 1024;
   /** Sprite flag: module pixel data sizes are ints, not shorts. */
   private static final int FLAG_MODULE_DATA_INT_SIZE = 128;
   /** Sprite flag: palettes and module pixel data follow the tables. */
   private static final int FLAG_HAS_IMAGE_DATA = 16777216;
   /** Module type: palette-indexed pixels. */
   private static final int MODULE_IMAGE = 0;
   /** Module type: rectangle outline in the module color. */
   private static final int MODULE_RECT = 1;
   /** Module type: filled rectangle in the module color. */
   private static final int MODULE_FILL_RECT = 2;
   /** Module type: arc outline (start angle and arc angle stored as shape data). */
   private static final int MODULE_ARC = 3;
   /** Module type: filled arc. */
   private static final int MODULE_FILL_ARC = 4;
   /** Module type: a size with nothing to draw. */
   private static final int MODULE_SIZE_ONLY = 5;
   /** Module type: triangle outline (two corner offsets stored as shape data). */
   private static final int MODULE_TRIANGLE = 6;
   /** Module type: filled triangle. */
   private static final int MODULE_FILL_TRIANGLE = 7;
   /** Flip flag: mirrored horizontally. */
   private static final int FLIP_X = 1;
   /** Flip flag: mirrored vertically. */
   private static final int FLIP_Y = 2;
   /** Flip flag: rotated 90 degrees (width and height swap). */
   private static final int ROTATE_90 = 4;
   /** The flip bits of a frame module's or animation frame's flags. */
   private static final int FLIP_BITS = 15;
   /** Frame module flag: the entry places a whole frame, not a module. */
   private static final int FMODULE_IS_FRAME = 16;
   /** Animation frame flags: bits 8 and 9 of the frame index (shifted left by 2). */
   private static final int AFRAME_FRAME_HIGH_BITS = 192;
   /** Palette format: 32-bit ARGB 8888. */
   private static final short PALETTE_ARGB8888 = (short) 0x8888;
   /** Palette format: 16-bit ARGB 4444. */
   private static final short PALETTE_ARGB4444 = 0x4444;
   /** Palette format: 16-bit ARGB 1555. */
   private static final short PALETTE_ARGB1555 = 0x5515;
   /** Palette format: 16-bit RGB 565 (magenta meant to be transparent; see loadImageData). */
   private static final short PALETTE_RGB565 = 0x6505;
   /** Pixel encoding: run-length bytes, color index in the low bits and run length above them. */
   private static final short PIXELS_RLE_PACKED = 0x64F0;
   /** Pixel encoding: a byte over 127 is a run of (byte - 128) pixels of the next byte's color; else one pixel. */
   private static final short PIXELS_RLE = 0x27F1;
   /** Pixel encoding: a byte over 127 is followed by (byte - 128) single pixels; else the next color repeats byte times. */
   private static final short PIXELS_RLE_LITERALS = 0x56F2;
   /** Pixel encoding: 4 bits per pixel. */
   private static final short PIXELS_4BPP = 0x1600;
   /** Pixel encoding: 2 bits per pixel. */
   private static final short PIXELS_2BPP = 0x0400;
   /** Pixel encoding: 1 bit per pixel. */
   private static final short PIXELS_1BPP = 0x0200;
   /** Pixel encoding: 8 bits per pixel. */
   private static final short PIXELS_8BPP = 0x5602;
   /** {@code boundsMode}: paintModule only grows the bounds box, drawing nothing. */
   private static final int BOUNDS_MEASURE = 1;
   /** Text control character: the next character selects a palette (255 = back to the saved one). */
   private static final int TEXT_SET_PALETTE = 1;
   /** Text control character: the next character is a raw frame index. */
   private static final int TEXT_RAW_FRAME = 2;

   private static byte[] PNG_SIGNATURE = new byte[]{-119, 80, 78, 71, 13, 10, 26, 10};
   private static byte[] PNG_IHDR = new byte[]{73, 72, 68, 82};
   private static byte[] PNG_PLTE = new byte[]{80, 76, 84, 69};
   private static byte[] PNG_TRNS = new byte[]{116, 82, 78, 83};
   private static byte[] PNG_IDAT = new byte[]{73, 68, 65, 84};
   /** Chunk type "IEND"; unused, so the original's optimizer removed the field. */
   private static byte[] PNG_IEND_TYPE = new byte[]{73, 69, 78, 68};
   /** IHDR tail for 8-bit RGBA images; unused, so the original's optimizer removed the field. */
   private static byte[] PNG_IHDR_TAIL_RGBA = new byte[]{8, 6, 0, 0, 0};
   private static byte[] PNG_IHDR_TAIL = new byte[]{8, 3, 0, 0, 0};
   private static byte[] PNG_IEND = new byte[]{0, 0, 0, 0, 73, 69, 78, 68, -82, 66, 96, -126};
   private static byte[] ZLIB_HEADER = new byte[]{120, -100, 1};
   private static int[] crcTable = new int[256];
   private int cachePool = -1;
   private static short[][] cacheSlotKeys;
   private static int[] cacheNextSlot;
   private static int[] cacheSlotCount;
   private static Sprite[][] cacheSlotOwners;
   private static int textWidth;
   private static int textHeight;
   private byte[] unusedData = null;
   private short[][] charMap;
   private short charMapBuckets;
   private int lineSpacing;
   /**
    * PORT (BUTTON PROMPTS, docs/GAME-CHANGES.md): true for the trick signs' sprite (7/22), whose first
    * modules are the key numbers {@link #KEY_HINT_DIGITS}; with YOUR CONTROLS they show the player's control.
    */
   boolean keyHintDigits;
   /** PORT (BUTTON PROMPTS): the keys of the trick signs' first modules, in order. */
   static final String KEY_HINT_DIGITS = "134567890#*2";
   private int lineHeight;
   private int fontTop;
   private int fontBaseline;
   private int spaceWidth;
   private boolean underlineMode = false;
   private boolean boldMode = false;
   private int[] unusedRect = new int[4];
   private static short[] lineBreaks;
   private static int substringStart = -1;
   private static int substringEnd = -1;
   private int savedPalette;
   private static int unusedI = -1;
   private static int unusedJ = -1;
   private static int boundsMode = 0;
   private static int[] pixelBuffer;
   private int moduleCount;
   private short[] moduleImageX;
   private short[] moduleImageY;
   private short[] moduleWidth;
   private short[] moduleHeight;
   private short[] moduleShapeData;
   private short[] moduleShapeIndex;
   private byte[] frameModuleCount;
   private short[] frameFirstModule;
   private byte[] frameRects;
   private short[] frameRectsShort;
   private short[] frameFirstRect;
   private byte[] fmoduleModule;
   private byte[] fmoduleX;
   private byte[] fmoduleY;
   private byte[] fmodulePalette;
   private byte[] fmoduleFlags;
   private byte[] animFrameCount;
   short[] animFirstAFrame;
   private byte[] aframeFrame;
   private byte[] aframeTime;
   byte[] aframeX;
   byte[] aframeY;
   private byte[] aframeFlags;
   private short[][] moduleRemaps;
   private int currentRemap;
   private byte[] moduleData;
   private int[] moduleDataOffset;
   private int flags;
   private int[][] palettes;
   private int paletteCount;
   private int colorsPerPalette;
   private int currentPalette;
   private boolean hasTransparency;
   private short pixelFormat;
   private int pixelMask;
   private int bitsPerPixel;
   private Image[][] imageCache;
   private static int[] FLIP_TO_TRANSFORM = new int[]{0, 2, 1, 3, 5, 7, 4, 6};
   private byte[] moduleType;
   private int[] moduleColor;
   private static int boundsMinX;
   private static int boundsMinY;
   private static int boundsMaxX;
   private static int boundsMaxY;
   private static int[] tempRect = new int[4];

   /** Loads the sprite from sprite file {@code data} (a pack entry). {@code unused} is ignored (the game passes 0). */
   final void load(byte[] data, int unused) {
      this.hdGameScale = false; // PORT (stages125): a reused sprite object starts as the game's own again
      this.loadFromBytes(data, getDataStart(), getDefaultPaletteMask(), true, null);
      // PORT (ART: MOBILE JAVA, docs/GAME-CHANGES.md): find the 240x320 art for this sprite, if any
      if (!this.hdLoading) {
         HdArtBridge.touch();
         this.hdBinding = unleashed.hdart.HdArt.bindClassic(data);
         this.hdView = null;
         // PORT (stages125, docs/STAGES125.md): a 240x320 sprite the game uses itself while a 240x320
         // stage is played (null otherwise: nothing changes)
         if (this.hdBinding == null) {
            unleashed.hdart.Binding own = unleashed.stages125.Stages125.gameSpriteBinding(data);
            if (own != null) {
               this.hdUseAsGameSprite(own);
            }
         }
      }
   }

   /** Parses a whole sprite file starting at {@code offset}. Inlined by the original's optimizer. */
   private void loadFromBytes(byte[] data, int offset, int paletteMask, boolean loadImages, Object unused) {
      ignoreArgument(unused);
      try {
         if (data == null) {
            return;
         }

         System.gc();
         // Skip the 2-byte version, then read the FLAG_* bits
         offset++;
         offset++;
         this.flags = (data[offset++] & 255) + ((data[offset++] & 255) << 8) + ((data[offset++] & 255) << 16) + ((data[offset++] & 255) << 24);
         offset = this.loadModules(offset, data);
         offset = this.loadFModules(offset, data);
         offset = this.loadFrames(offset, data);
         offset = this.loadAFrames(offset, data);
         offset = this.loadAnims(offset, data);
         if (this.moduleCount <= 0) {
            System.gc();
            return;
         }

         if ((this.flags & FLAG_HAS_IMAGE_DATA) != 0) {
            offset = this.loadImageData(offset, data, paletteMask, loadImages);
         }

         this.moduleRemaps = new short[16][];
         this.currentRemap = -1;
         System.gc();
      } catch (Exception e) {
      }
   }

   /**
    * MATCHING AID (not original code): returns the constant 0. Our ProGuard replay would fold the
    * constant into the inlined code earlier than Gameloft's optimizer did; going through this
    * method keeps the original's shape. Behavior is unaffected and the optimizer removes the call.
    */
   private static int getDataStart() {
      return 0;
   }

   /**
    * MATCHING AID (not original code): returns the constant 0xFFFFFF. Our ProGuard replay would
    * fold the constant into the inlined code earlier than Gameloft's optimizer did; going through
    * this method keeps the original's shape. Behavior is unaffected and the optimizer removes the
    * call.
    */
   private static int getDefaultPaletteMask() {
      return 16777215;
   }

   /**
    * MATCHING AID (not original code): does nothing. Gameloft's optimizer kept the unused
    * parameters here, but our ProGuard replay would delete them; passing them to this method keeps
    * them, so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static void ignoreArgument(Object argument) {
   }

   /**
    * MATCHING AID (not original code): does nothing. Gameloft's optimizer kept the unused
    * parameters here, but our ProGuard replay would delete them; passing them to this method keeps
    * them, so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static void ignoreImageOptions(int paletteMask, boolean loadImages) {
   }

   /** Reads the module table. Inlined by the original's optimizer. */
   private int loadModules(int offset, byte[] data) {
      this.moduleCount = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
      if (this.moduleCount > 0) {
         // 34 = FLAG_MODULE_POSITIONS (32) or 2 (meaning unknown)
         if ((this.flags & 34) != 0) {
            this.moduleImageX = new short[this.moduleCount];
            this.moduleImageY = new short[this.moduleCount];
         }

         this.moduleWidth = new short[this.moduleCount];
         this.moduleHeight = new short[this.moduleCount];
         int shapeCount = 0;
         int shapeDataLength = 0;
         short[][] shapes = null;
         this.moduleType = new byte[this.moduleCount];
         this.moduleColor = new int[this.moduleCount];
         boolean hasColor = false;
         boolean hasImagePos = false;
         boolean hasSize = false;
         boolean hasArc = false;
         boolean hasTriangle = false;

         for (int i = 0; i < this.moduleCount; i++) {
            hasArc = false;
            hasTriangle = false;
            // A leading marker byte gives the module type and which fields follow
            if ((data[offset] & 255) == 0) {
               offset++;
               this.moduleType[i] = MODULE_IMAGE;
               hasColor = false;
               hasImagePos = true;
               hasSize = true;
            } else if ((data[offset] & 255) == 255) {
               offset++;
               this.moduleType[i] = MODULE_RECT;
               hasColor = true;
               hasImagePos = false;
               hasSize = true;
            } else if ((data[offset] & 255) == 254) {
               offset++;
               this.moduleType[i] = MODULE_FILL_RECT;
               hasColor = true;
               hasImagePos = false;
               hasSize = true;
            } else if ((data[offset] & 255) == 253) {
               offset++;
               this.moduleType[i] = MODULE_SIZE_ONLY;
               hasColor = false;
               hasImagePos = false;
               hasSize = true;
            } else if ((data[offset] & 255) == 252) {
               offset++;
               this.moduleType[i] = MODULE_ARC;
               hasColor = true;
               hasImagePos = false;
               hasSize = true;
               hasArc = true;
            } else if ((data[offset] & 255) == 251) {
               offset++;
               this.moduleType[i] = MODULE_FILL_ARC;
               hasColor = true;
               hasImagePos = false;
               hasSize = true;
               hasArc = true;
            } else if ((data[offset] & 255) == 250) {
               offset++;
               this.moduleType[i] = MODULE_TRIANGLE;
               hasColor = true;
               hasImagePos = false;
               hasSize = false;
               hasTriangle = true;
            } else if ((data[offset] & 255) == 249) {
               offset++;
               this.moduleType[i] = MODULE_FILL_TRIANGLE;
               hasColor = true;
               hasImagePos = false;
               hasSize = false;
               hasTriangle = true;
            }

            if (hasColor) {
               this.moduleColor[i] = (data[offset++] & 255)
                  + ((data[offset++] & 255) << 8)
                  + ((data[offset++] & 255) << 16)
                  + ((data[offset++] & 255) << 24);
            }

            if (hasImagePos && (this.flags & FLAG_MODULE_POSITIONS) != 0) {
               this.moduleImageX[i] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               this.moduleImageY[i] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
            }

            if (hasSize) {
               if ((this.flags & FLAG_MODULE_SIZE_SHORT) == 0) {
                  this.moduleWidth[i] = (short)(data[offset++] & 255);
                  this.moduleHeight[i] = (short)(data[offset++] & 255);
               } else {
                  this.moduleWidth[i] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
                  this.moduleHeight[i] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               }
            }

            if (hasArc) {
               if (shapes == null) {
                  shapes = new short[this.moduleCount][];
               }

               short[] arc;
               (arc = new short[ARC_DATA_LENGTH])[ARC_START_ANGLE] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               arc[ARC_ANGLE] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               shapes[i] = arc;
               shapeCount++;
               shapeDataLength += ARC_DATA_LENGTH;
            }

            if (hasTriangle) {
               if (shapes == null) {
                  shapes = new short[this.moduleCount][];
               }

               // Offsets of the second and third corners from the first
               short[] triangle;
               (triangle = new short[TRIANGLE_DATA_LENGTH])[TRIANGLE_DX2] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               triangle[TRIANGLE_DY2] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               triangle[TRIANGLE_DX3] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               triangle[TRIANGLE_DY3] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               shapes[i] = triangle;
               shapeCount++;
               shapeDataLength += TRIANGLE_DATA_LENGTH;
            }
         }

         // Pack the shape data into one array, indexed by (module, data start) pairs
         if (shapeCount > 0) {
            this.moduleShapeData = new short[shapeDataLength];
            this.moduleShapeIndex = new short[shapeCount << 1];
            int shapeIndex = 0;
            short dataIndex = 0;

            for (short m = 0; m < this.moduleCount; m++) {
               byte length;
               if (this.moduleType[m] == MODULE_ARC || this.moduleType[m] == MODULE_FILL_ARC) {
                  length = ARC_DATA_LENGTH;
               } else if (this.moduleType[m] == MODULE_TRIANGLE || this.moduleType[m] == MODULE_FILL_TRIANGLE) {
                  length = TRIANGLE_DATA_LENGTH;
               } else {
                  length = -1;
               }

               if (length > 0) {
                  this.moduleShapeIndex[shapeIndex << 1] = m; // module number (offset 0)
                  this.moduleShapeIndex[(shapeIndex << 1) + SHAPE_INDEX_DATA] = dataIndex;

                  for (int j = 0; j < length; j++) {
                     this.moduleShapeData[dataIndex] = shapes[m][j];
                     dataIndex++;
                  }

                  shapes[m] = null;
                  shapeIndex++;
               }
            }
         }
      }

      return offset;
   }

   /** Reads the frame-module table. Inlined by the original's optimizer. */
   private int loadFModules(int offset, byte[] data) {
      short count;
      if ((count = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8))) > 0) {
         this.fmoduleModule = new byte[count];
         this.fmoduleX = new byte[count];
         this.fmoduleY = new byte[count];
         this.fmoduleFlags = new byte[count];
         if ((this.flags & FLAG_FMODULE_PALETTE) != 0) {
            this.fmodulePalette = new byte[count];
         }

         for (int i = 0; i < count; i++) {
            this.fmoduleModule[i] = data[offset++];
            this.fmoduleX[i] = data[offset++];
            this.fmoduleY[i] = data[offset++];
            if ((this.flags & FLAG_FMODULE_PALETTE) != 0) {
               this.fmodulePalette[i] = data[offset++];
            }

            this.fmoduleFlags[i] = data[offset++];
         }
      }

      return offset;
   }

   /** Reads the frame rectangles and the frame table. Inlined by the original's optimizer. */
   private int loadFrames(int offset, byte[] data) {
      if ((this.flags & FLAG_FRAME_RECTS) != 0) {
         short rectCount = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
         if ((this.flags & FLAG_RECTS_SHORT) == 0) {
            this.frameRects = new byte[rectCount << 2];
            System.arraycopy(data, offset, this.frameRects, 0, rectCount << 2);
            offset += rectCount << 2;
         } else {
            this.frameRectsShort = new short[rectCount << 2];
            offset = readShorts(data, offset, this.frameRectsShort, 0, rectCount << 2, false);
         }
      }

      short count;
      if ((count = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8))) > 0) {
         this.frameModuleCount = new byte[count];
         this.frameFirstModule = new short[count];
         if ((this.flags & FLAG_FRAME_RECTS) != 0) {
            this.frameFirstRect = new short[count + 1];
         }

         short rectIndex = 0;

         for (int i = 0; i < count; i++) {
            this.frameModuleCount[i] = data[offset++];
            offset++;
            this.frameFirstModule[i] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
            if ((this.flags & FLAG_FRAME_RECTS) != 0 && (this.flags & FLAG_FRAME_RECTS) != 0) {
               this.frameFirstRect[i] = rectIndex;
               rectIndex = (short)(rectIndex + data[offset++]);
            }
         }

         if ((this.flags & FLAG_FRAME_RECTS) != 0) {
            this.frameFirstRect[this.frameFirstRect.length - 1] = rectIndex;
         }

         // Skip the stored frame bounds (4 bytes or 4 shorts per frame)
         if ((this.flags & FLAG_RECTS_SHORT) == 0) {
            offset += count << 2;
         } else {
            offset += count << 3;
         }
      }

      return offset;
   }

   /** Reads the animation-frame table. Inlined by the original's optimizer. */
   private int loadAFrames(int offset, byte[] data) {
      short count;
      if ((count = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8))) > 0) {
         this.aframeFrame = new byte[count];
         this.aframeTime = new byte[count];
         this.aframeX = new byte[count];
         this.aframeY = new byte[count];
         this.aframeFlags = new byte[count];

         for (int i = 0; i < count; i++) {
            this.aframeFrame[i] = data[offset++];
            this.aframeTime[i] = data[offset++];
            this.aframeX[i] = data[offset++];
            this.aframeY[i] = data[offset++];
            this.aframeFlags[i] = data[offset++];
         }
      }

      return offset;
   }

   /** Reads the animation table. Inlined by the original's optimizer. */
   private int loadAnims(int offset, byte[] data) {
      short count;
      if ((count = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8))) > 0) {
         this.animFrameCount = new byte[count];
         this.animFirstAFrame = new short[count];

         for (int i = 0; i < count; i++) {
            this.animFrameCount[i] = data[offset++];
            offset++;
            this.animFirstAFrame[i] = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
         }
      }

      return offset;
   }

   /** Reads the palettes and the module pixel data. Inlined by the original's optimizer. */
   private int loadImageData(int offset, byte[] data, int paletteMask, boolean loadImages) {
      ignoreImageOptions(paletteMask, loadImages);
      if ((this.flags & FLAG_HAS_IMAGE_DATA) != 0 && offset < data.length) {
         // Palettes, converted to ARGB 8888
         short format = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
         this.paletteCount = data[offset++] & 255;
         this.colorsPerPalette = data[offset++] & 255;
         if (this.colorsPerPalette == 0) {
            this.colorsPerPalette = 256;
         }

         if (this.palettes == null) {
            this.palettes = new int[16][];
         }

         paletteLoop:
         for (int p = 0; p < this.paletteCount; p++) {
            this.palettes[p] = new int[this.colorsPerPalette];
            if (format == PALETTE_ARGB8888) {
               for (int c = 0; ; c++) {
                  if (c >= this.colorsPerPalette) {
                     continue paletteLoop;
                  }

                  int color;
                  if ((
                        (
                              color = (data[offset++] & 255)
                                 + ((data[offset++] & 255) << 8)
                                 + ((data[offset++] & 255) << 16)
                                 + ((data[offset++] & 255) << 24)
                           )
                           & 0xFF000000
                     )
                     != 0xFF000000) {
                     this.hasTransparency = true;
                  }

                  this.palettes[p][c] = color;
               }
            } else if (format == PALETTE_ARGB4444) {
               for (int c = 0; ; c++) {
                  if (c >= this.colorsPerPalette) {
                     continue paletteLoop;
                  }

                  short color;
                  if (((color = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8))) & 0xF000) != 0xF000) {
                     this.hasTransparency = true;
                  }

                  this.palettes[p][c] = (color & 0xF000) << 16
                     | (color & 0xF000) << 12
                     | (color & 0x0F00) << 12
                     | (color & 0x0F00) << 8
                     | (color & 0x00F0) << 8
                     | (color & 0x00F0) << 4
                     | (color & 0x000F) << 4
                     | color & 0x000F;
               }
            } else if (format == PALETTE_ARGB1555) {
               for (int c = 0; ; c++) {
                  if (c >= this.colorsPerPalette) {
                     continue paletteLoop;
                  }

                  short color = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
                  int alpha = 0xFF000000;
                  if ((color & 0x8000) != 0x8000) {
                     alpha = 0;
                     this.hasTransparency = true;
                  }

                  this.palettes[p][c] = alpha | (color & 0x7C00) << 9 | (color & 0x03E0) << 6 | (color & 0x001F) << 3;
               }
            } else if (format == PALETTE_RGB565) {
               for (int c = 0; c < this.colorsPerPalette; c++) {
                  short color = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
                  int alpha = 0xFF000000;
                  // Note (bug in the original): never true. color is a sign-extended short and
                  // 0xF81F (magenta) is the int 63519, so magenta stays opaque.
                  if (color == 0xF81F) {
                     alpha = 0;
                     this.hasTransparency = true;
                  }

                  this.palettes[p][c] = alpha | (color & 0xF800) << 8 | (color & 0x07E0) << 5 | (color & 0x001F) << 3;
               }
            }
         }

         // Pixel encoding; the packed run-length one needs the bits per color index
         this.pixelFormat = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
         if (this.pixelFormat == PIXELS_RLE_PACKED) {
            int rest = this.colorsPerPalette - 1;
            this.pixelMask = 1;

            for (this.bitsPerPixel = 0; rest != 0; this.bitsPerPixel++) {
               rest >>= 1;
               this.pixelMask <<= 1;
            }

            this.pixelMask--;
         }

         // Module pixel data: one pass for the offsets and total size, one to copy
         if (this.moduleCount > 0) {
            this.moduleDataOffset = new int[this.moduleCount];
            int total = 0;
            int start = offset;

            for (int m = 0; m < this.moduleCount; m++) {
               int size;
               if ((this.flags & FLAG_MODULE_DATA_INT_SIZE) != 0) {
                  size = (data[offset++] & 255) + ((data[offset++] & 255) << 8) + ((data[offset++] & 255) << 16) + ((data[offset++] & 255) << 24);
               } else {
                  size = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               }

               this.moduleDataOffset[m] = total;
               total += size;
               offset += size;
            }

            offset = start;
            this.moduleData = new byte[total];

            for (int m = 0; m < this.moduleCount; m++) {
               int size;
               if ((this.flags & FLAG_MODULE_DATA_INT_SIZE) != 0) {
                  size = (data[offset++] & 255) + ((data[offset++] & 255) << 8) + ((data[offset++] & 255) << 16) + ((data[offset++] & 255) << 24);
               } else {
                  size = (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
               }

               System.arraycopy(data, offset, this.moduleData, this.getModuleDataOffset(m), size);
               offset += size;
            }
         }
      }

      return offset;
   }

   /** Returns how long frame {@code aframe} of animation {@code anim} lasts, in frame-time units. */
   final int getAFrameTime(int anim, int aframe) {
      return this.aframeTime[this.animFirstAFrame[anim] + aframe] & 0xFF;
   }

   /**
    * PORT (stages125): a frame's duration in ms: its time x {@code unitMs}; for a 240x320 sprite used as the
    * game's own, its 240x320 time x 62 ms (so a frame lasts exactly as many updates as in that build; the
    * converted time in 40 ms units, rounded, can't say 1.55).
    */
   final int getAFrameDurationMs(int anim, int aframe, int unitMs) {
      if (this.hdGameScale && this.hdAFrameTime125 != null) {
         return (this.hdAFrameTime125[this.animFirstAFrame[anim] + aframe] & 0xFF) * 62;
      }
      return this.getAFrameTime(anim, aframe) * unitMs;
   }

   /** Returns the number of frames in animation {@code anim}. */
   final int getAFrameCount(int anim) {
      return this.animFrameCount[anim] & 0xFF;
   }

   /** Returns the width of module {@code module}. */
   private int getModuleWidth(int module) {
      return this.moduleWidth[module] & 65535;
   }

   /** Returns the height of module {@code module}. */
   private int getModuleHeight(int module) {
      return this.moduleHeight[module] & 65535;
   }

   /** Returns the width of the area frame {@code frame} covers. */
   final int getFrameWidth(int frame) {
      this.getFrameBounds(tempRect, frame, 0, 0, 0);
      return tempRect[Entity.BOX_RIGHT] - tempRect[Entity.BOX_LEFT];
   }

   /** Returns the height of the area frame {@code frame} covers. */
   final int getFrameHeight(int frame) {
      this.getFrameBounds(tempRect, frame, 0, 0, 0);
      return tempRect[Entity.BOX_BOTTOM] - tempRect[Entity.BOX_TOP];
   }

   /**
    * Returns the x offset of the first module of frame {@code frame}. Fonts store each
    * character's advance width there. {@code unused} is ignored.
    */
   private int getFrameFirstModuleX(int frame, int unused) {
      return this.getModuleX(this.frameFirstModule[frame]);
   }

   /**
    * Returns the y offset of module {@code index} of frame 0. Fonts store their metrics there.
    * {@code unused} is ignored (callers pass 0).
    */
   private int getFrame0ModuleY(int unused, int index) {
      return this.getModuleY(this.frameFirstModule[0] + index);
   }

   /** X offset of frame module {@code index}. Inlined by the original's optimizer. */
   private int getModuleX(int index) {
      return this.fmoduleX[index];
   }

   /** Y offset of frame module {@code index}. Inlined by the original's optimizer. */
   private int getModuleY(int index) {
      return this.fmoduleY[index];
   }

   /** Returns the frame shown by frame {@code aframe} of animation {@code anim}. */
   final int getAFrameFrame(int anim, int aframe) {
      int index = this.animFirstAFrame[anim] + aframe;
      return this.aframeFrame[index] & 0xFF | (this.aframeFlags[index] & AFRAME_FRAME_HIGH_BITS) << 2;
   }

   /**
    * Stores in {@code out} the box (min x, min y, max x, max y) that frame {@code aframe} of
    * animation {@code anim} covers when drawn at 0, 0 with {@code flipFlags}, by "drawing" it in
    * measuring mode. {@code unusedX} and {@code unusedY} are ignored.
    */
   final void getAFrameBounds(int[] out, int anim, int aframe, int unusedX, int unusedY, int flipFlags) {
      boundsMinX = Integer.MAX_VALUE;
      boundsMinY = Integer.MAX_VALUE;
      boundsMaxX = Integer.MIN_VALUE;
      boundsMaxY = Integer.MIN_VALUE;
      boundsMode = BOUNDS_MEASURE;
      byte[] gameX = this.aframeX, gameY = this.aframeY;
      if (this.hdGameScale) { // PORT (stages125): measured at the 240x320 size, then scaled
         this.aframeX = this.hdAFrameX125;
         this.aframeY = this.hdAFrameY125;
      }
      try {
         this.paintAFrameAt(null, anim, aframe, getBoundsOrigin(), getBoundsOrigin(), flipFlags);
      } finally {
         this.aframeX = gameX;
         this.aframeY = gameY;
      }
      boundsMode = 0;
      out[Entity.BOX_LEFT] = boundsMinX;
      out[Entity.BOX_TOP] = boundsMinY;
      out[Entity.BOX_RIGHT] = boundsMaxX;
      out[Entity.BOX_BOTTOM] = boundsMaxY;
      this.hdScaleBounds(out);
   }

   /** Paints frame {@code frame} of animation {@code anim} at x, y. Inlined by the original's optimizer. */
   private void paintAFrameAt(Graphics g, int anim, int frame, int x, int y, int flipFlags) {
      this.paintAFrame(g, anim, frame, x, y, flipFlags, 0, 0);
   }

   /**
    * MATCHING AID (not original code): returns the constant 0. Our ProGuard replay would fold the
    * constant into the inlined code earlier than Gameloft's optimizer did; going through this
    * method keeps the original's shape. Behavior is unaffected and the optimizer removes the call.
    */
   private static int getBoundsOrigin() {
      return 0;
   }

   /**
    * Stores in {@code out} the box (min x, min y, max x, max y) that frame {@code frame} covers
    * when drawn unflipped at 0, 0. The other arguments are ignored.
    */
   private void getFrameBounds(int[] out, int frame, int unusedX, int unusedY, int unusedFlags) {
      boundsMinX = Integer.MAX_VALUE;
      boundsMinY = Integer.MAX_VALUE;
      boundsMaxX = Integer.MIN_VALUE;
      boundsMaxY = Integer.MIN_VALUE;
      boundsMode = BOUNDS_MEASURE;
      this.paintFrame((Graphics)null, frame, 0, 0, 0);
      boundsMode = 0;
      out[Entity.BOX_LEFT] = boundsMinX;
      out[Entity.BOX_TOP] = boundsMinY;
      out[Entity.BOX_RIGHT] = boundsMaxX;
      out[Entity.BOX_BOTTOM] = boundsMaxY;
      this.hdScaleBounds(out); // PORT (stages125): nothing for the game's own sprites
   }

   /** Returns the number of frames. */
   final int getFrameCount() {
      if (this.frameModuleCount == null) {
          return 0;
      } else {
          return this.frameModuleCount.length;
      }
   }

   /** Returns the number of rectangles of frame {@code frame} (0 if the sprite has none). */
   final int getFrameRectCount(int frame) {
      if (this.frameFirstRect != null) {
          return this.frameFirstRect[frame + 1] - this.frameFirstRect[frame];
      } else {
          return 0;
      }
   }

   /**
    * Stores in {@code out} (x, y, width, height) rectangle {@code rect} of the frame shown by
    * frame {@code aframe} of animation {@code anim}, flipped by {@code flipFlags} and the
    * animation frame's own flips. Used for actor collision boxes.
    */
   final void getAFrameRect(int anim, int aframe, int rect, int[] out, int flipFlags) {
      int index = this.animFirstAFrame[anim] + aframe;
      int frame = this.aframeFrame[index] & 255 | (this.aframeFlags[index] & AFRAME_FRAME_HIGH_BITS) << 2;
      this.getFrameRect(frame, rect, out, flipFlags ^ this.aframeFlags[index] & FLIP_BITS);
   }

   /** Copies rectangle {@code rect} of frame {@code frame}, flipped by {@code flipFlags}, into {@code out}. Inlined by the original's optimizer. */
   private void getFrameRect(int frame, int rect, int[] out, int flipFlags) {
      if (this.frameFirstRect != null && out != null) {
         short first = this.frameFirstRect[frame];
         short end;
         int count;
         int offset;
         if ((count = (end = this.frameFirstRect[frame + 1]) - first) > 0 && rect < count) {
            offset = first + rect << 2;
            // Note: with FLAG_RECTS_SHORT (frameRectsShort) out is left as it was
            if (this.frameRects != null) {
               // A frame rect is 4 bytes in the Entity.RECT_* layout; frameRects[offset] is its RECT_X
               out[Entity.RECT_X] = this.frameRects[offset];
               out[Entity.RECT_Y] = this.frameRects[offset + Entity.RECT_Y];
               out[Entity.RECT_WIDTH] = this.frameRects[offset + Entity.RECT_WIDTH] & 255;
               out[Entity.RECT_HEIGHT] = this.frameRects[offset + Entity.RECT_HEIGHT] & 255;
            }

            if ((flipFlags & FLIP_X) != 0) {
               out[Entity.RECT_X] = -out[Entity.RECT_X] - out[Entity.RECT_WIDTH];
            }

            if ((flipFlags & FLIP_Y) != 0) {
               out[Entity.RECT_Y] = -out[Entity.RECT_Y] - out[Entity.RECT_HEIGHT];
            }
         } else {
            out[Entity.RECT_X] = 0;
            out[Entity.RECT_Y] = 0;
            out[Entity.RECT_WIDTH] = 0;
            out[Entity.RECT_HEIGHT] = 0;
         }
      }
   }

   /**
    * Draws frame {@code aframe} of animation {@code anim} at ({@code x}, {@code y}) with
    * {@code flipFlags}, applying the animation frame's offset (mirrored by the flips) and its
    * own flips. {@code unusedX} and {@code unusedY} are ignored (callers pass 0).
    */
   final void paintAFrame(Graphics g, int anim, int aframe, int x, int y, int flipFlags, int unusedX, int unusedY) {
      // PORT (ART: MOBILE JAVA): draw the 240x320 art instead when it is chosen and mapped
      if (this.hdBinding != null && g != null && unleashed.hdart.HdArt.active()
            && this.hdBinding.paintAFrame(g, this.hdView(), anim, aframe, x, y, flipFlags, this.currentPalette)) {
         return;
      }
      int index = this.animFirstAFrame[anim] + aframe;
      int frame = this.aframeFrame[index] & 255 | (this.aframeFlags[index] & AFRAME_FRAME_HIGH_BITS) << 2;
      int offsetX;
      if ((flipFlags & FLIP_X) != 0) {
         offsetX = 0 + this.getAFrameX(index);
      } else {
         offsetX = 0 - this.getAFrameX(index);
      }

      int offsetY;
      if ((flipFlags & FLIP_Y) != 0) {
         offsetY = 0 + this.getAFrameY(index);
      } else {
         offsetY = 0 - this.getAFrameY(index);
      }

      this.paintFrameAt(g, frame, x - offsetX, y - offsetY, flipFlags ^ this.aframeFlags[index] & FLIP_BITS, offsetX, offsetY);
   }

   /**
    * PORT (stage editor): the offset (x, y) of frame {@code aframe} of animation {@code anim} (the original's Actor adds it to a
    * collision rect, Actor.updateBoundingBox; paintAFrame draws the frame moved by it). Read only.
    */
   final void getAFrameOffset(int anim, int aframe, int[] out2) {
      int index = this.animFirstAFrame[anim] + aframe;
      out2[0] = this.getAFrameX(index);
      out2[1] = this.getAFrameY(index);
   }

   /** X offset of animation frame {@code index}. Inlined by the original's optimizer. */
   private int getAFrameX(int index) {
      return this.aframeX[index];
   }

   /** Y offset of animation frame {@code index}. Inlined by the original's optimizer. */
   private int getAFrameY(int index) {
      return this.aframeY[index];
   }

   /** Draws frame {@code frame} at ({@code x}, {@code y}) with {@code flipFlags}. */
   final void paintFrame(Graphics g, int frame, int x, int y, int flipFlags) {
      // PORT (ART: MOBILE JAVA): draw the 240x320 art instead when it is chosen and mapped
      if (this.hdBinding != null && g != null && unleashed.hdart.HdArt.active()
            && this.hdBinding.paintFrame(g, this.hdView(), frame, x, y, flipFlags, this.currentPalette)) {
         return;
      }
      this.paintFrameAt(g, frame, x, y, flipFlags, 0, 0);
   }

   /**
    * Draws every module of frame {@code frame} at ({@code x}, {@code y}) with {@code flipFlags}.
    * {@code offsetX} and {@code offsetY} are only passed along, never used.
    */
   private void paintFrameAt(Graphics g, int frame, int x, int y, int flipFlags, int offsetX, int offsetY) {
      int count = this.frameModuleCount[frame] & 255;

      for (int i = 0; i < count; i++) {
         this.paintFrameModule(g, frame, i, x, y, flipFlags, offsetX, offsetY);
      }
   }

   /** Paints module {@code index} of frame {@code frame}. Inlined by the original's optimizer. */
   private void paintFrameModule(Graphics g, int frame, int index, int x, int y, int flipFlags, int offsetX, int offsetY) {
      int fmodule = this.frameFirstModule[frame] + index;
      int moduleFlags = this.fmoduleFlags[fmodule] & 255;
      int module = this.fmoduleModule[fmodule] & 255;
      // PORT (ART: MOBILE JAVA): the 240x320 build has sprites with more than 256 modules / frames;
      // bits 6-7 of the flags are bits 8-9 of the index (as for animation frames). v1.2.9's sprites
      // never have that many, so Classic is unchanged.
      if ((moduleFlags & FMODULE_IS_FRAME) != 0 ? this.frameModuleCount.length > 256 : this.moduleCount > 256) {
         module |= (moduleFlags & 0xC0) << 2;
      }
      if ((this.flags & FLAG_FMODULE_PALETTE) != 0) {
         this.currentPalette = this.fmodulePalette[fmodule] & 255;
      }

      // Position: a flipped module is placed from its far edge (a nested frame flips itself)
      if ((moduleFlags & FMODULE_IS_FRAME) != 0) {
         if ((flipFlags & FLIP_X) != 0) {
            x -= this.getModuleX(fmodule);
         } else {
            x += this.getModuleX(fmodule);
         }

         if ((flipFlags & FLIP_Y) != 0) {
            y -= this.getModuleY(fmodule);
         } else {
            y += this.getModuleY(fmodule);
         }
      } else {
         if ((flipFlags & FLIP_X) != 0) {
            x -= this.getModuleX(fmodule) + this.getModuleWidth(module);
         } else {
            x += this.getModuleX(fmodule);
         }

         if ((flipFlags & FLIP_Y) != 0) {
            y -= this.getModuleY(fmodule) + this.getModuleHeight(module);
         } else {
            y += this.getModuleY(fmodule);
         }
      }

      if ((moduleFlags & FMODULE_IS_FRAME) != 0) {
         this.paintFrameAt(g, module, x, y, flipFlags ^ moduleFlags & FLIP_BITS, offsetX, offsetY);
      } else if (this.keyHintDigits && g != null && module < KEY_HINT_DIGITS.length() // (g null: only measuring bounds)
            && unleashed.port.KeyPrompts.drawSignKey(g, KEY_HINT_DIGITS.charAt(module), x, y, this.getModuleWidth(module), this.getModuleHeight(module))) {
         // PORT (BUTTON PROMPTS): a trick sign's key number shows the player's own control instead
      } else {
         this.paintModule(g, module, x, y, flipFlags ^ moduleFlags & FLIP_BITS);
      }
   }

   /**
    * Decodes every image module with palette {@code palette} into images and keeps them in the
    * image cache, so drawing does not decode them again. The other arguments are ignored (the
    * game passes 0, -1, -1).
    */
   final void buildImageCache(int palette, int unusedA, int unusedB, int unusedC) {
      if (this.imageCache == null) {
         this.imageCache = new Image[this.paletteCount][];
      }

      if (this.moduleCount == 0) {
          return;
      }
      int lastModule = this.moduleCount - 1;
      if ((this.flags & FLAG_HAS_IMAGE_DATA) != 0) {
            if (this.imageCache[palette] == null) {
               this.imageCache[palette] = new Image[this.moduleCount];
            }

            int oldPalette = this.currentPalette;
            this.currentPalette = palette;
            System.gc();

            for (int module = 0; module <= lastModule; module++) {
               if (this.moduleType[module] == MODULE_IMAGE) {
                  int width = this.getModuleWidth(module);
                  int height = this.getModuleHeight(module);
                  int[] pixels;
                  if (width > 0 && height > 0 && (pixels = this.decodeModule(module)) != null) {
                     // Use alpha only if some pixel is not fully opaque
                     boolean hasAlpha = false;
                     int pixelCount = width * height;

                     for (int i = 0; i < pixelCount; i++) {
                        if ((pixels[i] & 0xFF000000) != 0xFF000000) {
                           hasAlpha = true;
                           break;
                        }
                     }

                     this.imageCache[palette][module] = Image.createRGBImage(pixels, width, height, hasAlpha);
                  }
               }
            }

            System.gc();
            this.currentPalette = oldPalette;
         }
      System.gc();
   }

   /** Drops the encoded module pixel data (after the image cache is built). */
   final void freeModuleData() {
      this.moduleData = null;
      this.moduleDataOffset = null;
      System.gc();
   }

   /** Returns where module {@code module}'s shape data starts in {@code moduleShapeData}, or -1. */
   private int findModuleShape(int module) {
       if (this.moduleShapeIndex != null) {
           for (int i = 0; i < this.moduleShapeIndex.length; i += 2) {
               if (this.moduleShapeIndex[i] == module) { // the pair's module number (offset 0)
                   return this.moduleShapeIndex[i + SHAPE_INDEX_DATA];
               }
           }
       }
       return -1;
   }

   /**
    * Draws module {@code module} at ({@code x}, {@code y}) with {@code flipFlags}: a shape in
    * its color, or its pixels as an image (from the image cache, else decoded now). In
    * measuring mode ({@code boundsMode}) it only grows the bounds box.
    */
   final void paintModule(Graphics g, int module, int x, int y, int flipFlags) {
      if (this.currentRemap >= 0) {
         module = this.moduleRemaps[this.currentRemap][module];
      }

      if (this.moduleType[module] != MODULE_IMAGE && g != null) {
         // Shape modules
         g.setColor(this.moduleColor[module]);
         switch(this.moduleType[module]) {
             case MODULE_FILL_RECT:
                 g.fillRect(x, y, this.getModuleWidth(module), this.getModuleHeight(module));
                 return;
             case MODULE_RECT:
                 g.drawRect(x, y, this.getModuleWidth(module), this.getModuleHeight(module));
                 return;
             case MODULE_ARC:
             case MODULE_FILL_ARC:
                 int arcShape;
                 if ((arcShape = this.findModuleShape(module)) != -1) {
                     short startAngle = this.moduleShapeData[arcShape]; // ARC_START_ANGLE (offset 0)
                     short arcAngle = this.moduleShapeData[arcShape + ARC_ANGLE];
                     if (this.moduleType[module] == MODULE_ARC) {
                         g.drawArc(x, y, this.getModuleWidth(module), this.getModuleHeight(module), startAngle, arcAngle);
                         return;
                     }
                     g.fillArc(x, y, this.getModuleWidth(module), this.getModuleHeight(module), startAngle, arcAngle);
                     return;
                 }
                 break;
             case MODULE_TRIANGLE:
             case MODULE_FILL_TRIANGLE:
                 int triangleShape;
                 if ((triangleShape = this.findModuleShape(module)) != -1) {
                     short dx2 = this.moduleShapeData[triangleShape]; // TRIANGLE_DX2 (offset 0)
                     short dy2 = this.moduleShapeData[triangleShape + TRIANGLE_DY2];
                     short dx3 = this.moduleShapeData[triangleShape + TRIANGLE_DX3];
                     short dy3 = this.moduleShapeData[triangleShape + TRIANGLE_DY3];
                     if (this.moduleType[module] == MODULE_TRIANGLE) {
                         g.drawLine(x, y, x + dx2, y + dy2);
                         g.drawLine(x + dx2, y + dy2, x + dx3, y + dy3);
                         g.drawLine(x, y, x + dx3, y + dy3);
                         return;
                     }
                     g.fillTriangle(x, y, x + dx2, y + dy2, x + dx3, y + dy3);
                 }
             }
         return;
      } else {
         // Image modules (and any module when measuring)
         int width = this.getModuleWidth(module);
         int height = this.getModuleHeight(module);
         if (boundsMode == BOUNDS_MEASURE) {
            if (x < boundsMinX) {
               boundsMinX = x;
            }

            if (y < boundsMinY) {
               boundsMinY = y;
            }

            if (x + width > boundsMaxX) {
               boundsMaxX = x + width;
            }

            if (y + height > boundsMaxY) {
               boundsMaxY = y + height;
            }
            return;
         }

         if (width <= 0 || height <= 0) {
            return;
         }

         // Skip modules outside the clip
         if (g != null) {
            int clipX = g.getClipX();
            int clipY = g.getClipY();
            int clipWidth = g.getClipWidth();
            int clipHeight = g.getClipHeight();
            if ((flipFlags & ROTATE_90) != 0) {
               int swap = width;
               width = height;
               height = swap;
            }

            if (x + width < clipX || y + height < clipY || x >= clipX + clipWidth || y >= clipY + clipHeight) {
               return;
            }
         }

         Image image = null;
         if ((this.flags & FLAG_HAS_IMAGE_DATA) != 0 && (this.flags & FLAG_HAS_IMAGE_DATA) != 0) {
            if (this.imageCache != null && this.imageCache[this.currentPalette] != null) {
               image = this.imageCache[this.currentPalette][module];
            }

            if (image == null) {
               int[] pixels;
               if ((pixels = this.decodeModule(module)) == null) {
                  return;
               }

               // PORT (stages125, docs/STAGES125.md): a module's picture has the module's own size (for a module
               // turned a quarter the size above is the turned one); a 240x320 stage's own sprites only
               boolean own = unleashed.hdart.HdArt.renderingTurnedExact;
               image = Image.createRGBImage(pixels, own ? this.getModuleWidth(module) : width, own ? this.getModuleHeight(module) : height,
                     this.hasTransparency);
            }

            int imageWidth = image.getWidth();
            int imageHeight = image.getHeight();
            this.cacheModuleImage(module, image);
            if (isDrawable(this, image, x, y, imageWidth, imageHeight, FLIP_TO_TRANSFORM[flipFlags & 7], 0, 0)) {
               if (FLIP_TO_TRANSFORM[flipFlags & 7] == 0) {
                  g.drawImage(image, x, y, 0);
                  return;
               }

               g.drawRegion(image, 0, 0, imageWidth, imageHeight, FLIP_TO_TRANSFORM[flipFlags & 7], x, y, 0);
            }
         }
      }
   }

   /** Stores {@code image} as the cached image of {@code module} when an image cache pool is in use. Inlined by the original's optimizer. */
   private void cacheModuleImage(int module, Object image) {
      if (this.cachePool >= 0 && this.imageCache[this.currentPalette][module] == null) {
         // Evict the image in the pool's next slot (round robin) from its owner
         int slot = cacheNextSlot[this.cachePool];
         short oldKey;
         int oldPalette = (oldKey = cacheSlotKeys[this.cachePool][slot]) >> CACHE_KEY_PALETTE_SHIFT;
         int oldModule = oldKey & CACHE_KEY_MODULE_MASK;
         Sprite owner;
         if (oldKey >= 0 && (owner = cacheSlotOwners[this.cachePool][slot]) != null) {
            owner.imageCache[oldPalette][oldModule] = null;
         }

         // Key: palette in the high bits, module in the low 10
         short key = (short)((module & CACHE_KEY_MODULE_MASK) + (this.currentPalette << CACHE_KEY_PALETTE_SHIFT));
         cacheSlotKeys[this.cachePool][slot] = key;
         cacheSlotOwners[this.cachePool][slot] = this;
         cacheNextSlot[this.cachePool] = (cacheNextSlot[this.cachePool] + 1) % cacheSlotCount[this.cachePool];
         this.imageCache[this.currentPalette][module] = (Image)image;
      }
   }

   /** Returns whether {@code image} can be drawn; the region arguments are not checked. Inlined by the original's optimizer. */
   private static boolean isDrawable(Sprite sprite, Image image, int x, int y, int width, int height, int transform, int anchorX, int anchorY) {
      ignoreRegion(sprite, x, y, width, height, transform, anchorX, anchorY);
      if (image == null) {
         return false;
      }
      return true;
   }

   /**
    * MATCHING AID (not original code): does nothing. Gameloft's optimizer kept the unused
    * parameters here, but our ProGuard replay would delete them; passing them to this method keeps
    * them, so the bytecode matches. Behavior is unaffected and the optimizer removes the call.
    */
   private static void ignoreRegion(Sprite sprite, int x, int y, int width, int height, int transform, int anchorX, int anchorY) {
   }

   /**
    * Creates the tables for two image cache pools (shared, size-limited sets of decoded module
    * images). {@code unused} is ignored (the game passes 2).
    */
   public static void initImageCachePools(int unused) {
      cacheSlotKeys = new short[CACHE_POOL_COUNT][];
      cacheSlotOwners = new Sprite[CACHE_POOL_COUNT][];
      cacheNextSlot = new int[CACHE_POOL_COUNT];
      cacheSlotCount = new int[CACHE_POOL_COUNT];
   }

   /** Gives image cache pool {@code pool} room for {@code size} images, all empty. */
   public static void createImageCachePool(int pool, int size) {
      cacheSlotCount[pool] = size;
      cacheSlotKeys[pool] = new short[size];
      cacheSlotOwners[pool] = new Sprite[size];

      for (int i = 0; i < cacheSlotKeys[pool].length; i++) {
         cacheSlotKeys[pool][i] = -1;
      }
   }

   /** Empties image cache pool 1, {@link #CACHE_POOL_SPRITES} (its tables are dropped). {@code unused} is ignored. */
   public static void clearImageCachePool1(int unused) {
      cacheSlotKeys[CACHE_POOL_SPRITES] = null;
      cacheSlotOwners[CACHE_POOL_SPRITES] = null;
      cacheNextSlot[CACHE_POOL_SPRITES] = 0;
      cacheSlotCount[CACHE_POOL_SPRITES] = 0;
   }

   /** Makes this sprite keep the images it decodes in image cache pool {@code pool}. */
   public final void useImageCachePool(int pool) {
      this.cachePool = pool;
      if (this.imageCache == null) {
         this.imageCache = new Image[this.paletteCount][];

         for (int palette = 0; palette < this.paletteCount; palette++) {
            this.imageCache[palette] = new Image[this.moduleCount];
         }
      }
   }

   /** Decodes module {@code module} with the current palette into {@code pixelBuffer} (ARGB), or returns null without pixel data. */
   private int[] decodeModule(int module) {
      if (this.moduleDataOffset == null) {
         return null;
      } else if (this.moduleData == null) {
         return null;
      } else {
         this.decodePixels(this.moduleData, this.getModuleDataOffset(module), this.getModuleWidth(module), this.getModuleHeight(module));
         return pixelBuffer;
      }
   }

   /** Where module {@code index}'s pixel data starts. Inlined by the original's optimizer. */
   private int getModuleDataOffset(int index) {
      return this.moduleDataOffset[index];
   }

   /**
    * Decodes {@code width} x {@code height} pixels at {@code offset} of {@code data}, in the
    * sprite's pixel encoding, through the current palette into {@code pixelBuffer} (3000 pixels;
    * larger modules would overflow it).
    */
   // ORIGINAL BEHAVIOR (not byte-identical): The retail bytecode decrements counters as 'ILOAD;
   //   DUP; ICONST_1; ISUB; ISTORE' (no IINC), which no compiler or ProGuard setting tried
   //   produces (javac 8, ProGuard 4.0 to 4.4); a dead 'int color = 0' store also remains.
   //   Behavior is identical.
   private void decodePixels(byte[] data, int offset, int width, int height) {
      int pos = 0;
      int pixelCount = width * height;
      if (pixelBuffer == null) {
         pixelBuffer = new int[3000];
      }
      // PORT (ART: MOBILE JAVA): the 240x320 build has modules bigger than 3000 pixels
      if (pixelBuffer.length < pixelCount + 8) {
         pixelBuffer = new int[pixelCount + 8];
      }

      if (this.palettes != null) {
         int[] palette = this.palettes[this.currentPalette];
         if (this.pixelFormat != PIXELS_RLE_PACKED) {
            if (this.pixelFormat == PIXELS_RLE) {
               while (pos < pixelCount) {
                  int code;
                  if ((code = data[offset++] & 255) > 127) {
                     int colorIndex = data[offset++] & 255;
                     int color = palette[colorIndex];
                     code -= 128;

                     while (code-- > 0) {
                        pixelBuffer[pos++] = color;
                     }
                  } else {
                     pixelBuffer[pos++] = palette[code];
                  }
               }
            } else if (this.pixelFormat == PIXELS_RLE_LITERALS) {
               while (pos < pixelCount) {
                  int code;
                  if ((code = data[offset++] & 255) > 127) {
                     code -= 128;

                     while (code-- > 0) {
                        pixelBuffer[pos++] = palette[data[offset++] & 255];
                     }
                  } else {
                     int color = palette[data[offset++] & 255];

                     while (code-- > 0) {
                        pixelBuffer[pos++] = color;
                     }
                  }
               }
            } else if (this.pixelFormat == PIXELS_4BPP) {
               while (pos < pixelCount) {
                  byte packed = data[offset++];
                  pixelBuffer[pos++] = palette[packed >> 4 & 15];
                  pixelBuffer[pos++] = palette[packed & 15];
               }
            } else if (this.pixelFormat == PIXELS_2BPP) {
               while (pos < pixelCount) {
                  byte packed = data[offset++];
                  pixelBuffer[pos++] = palette[packed >> 6 & 3];
                  pixelBuffer[pos++] = palette[packed >> 4 & 3];
                  pixelBuffer[pos++] = palette[packed >> 2 & 3];
                  pixelBuffer[pos++] = palette[packed & 3];
               }
            } else if (this.pixelFormat == PIXELS_1BPP) {
               while (pos < pixelCount) {
                  byte packed = data[offset++];
                  pixelBuffer[pos++] = palette[packed >> 7 & 1];
                  pixelBuffer[pos++] = palette[packed >> 6 & 1];
                  pixelBuffer[pos++] = palette[packed >> 5 & 1];
                  pixelBuffer[pos++] = palette[packed >> 4 & 1];
                  pixelBuffer[pos++] = palette[packed >> 3 & 1];
                  pixelBuffer[pos++] = palette[packed >> 2 & 1];
                  pixelBuffer[pos++] = palette[packed >> 1 & 1];
                  pixelBuffer[pos++] = palette[packed & 1];
               }
            } else if (this.pixelFormat == PIXELS_8BPP) {
               while (pos < pixelCount) {
                  pixelBuffer[pos++] = palette[data[offset++] & 255];
               }
            }
         } else {
            // PIXELS_RLE_PACKED: color index in the low bits, (run length - 1) above them
            while (pos < pixelCount) {
               int code = data[offset++] & 255;
               int color = palette[code & this.pixelMask];
               int run = code >> this.bitsPerPixel;

               while (run-- >= 0) {
                  pixelBuffer[pos++] = color;
               }
            }
         }
      }
   }

   /** Returns the height of the text last measured by measureText (or drawn). */
   static int getTextHeight() {
      return textHeight;
   }

   /**
    * Makes this sprite a font: loads the character-to-frame hash table from {@code table}
    * (bucket count, then a (char, frame) pair per bucket, then for each bucket with collisions
    * its index, the number of extra pairs and the pairs), and reads the font metrics from
    * frame 0's module offsets and the space width from the frame of ' '.
    */
   final void setCharMap(short[] table) {
      this.charMapBuckets = table[CHARMAP_TABLE_BUCKET_COUNT];
      this.charMap = new short[this.charMapBuckets][];
      int index = CHARMAP_TABLE_FIRST_PAIR;

      for (int bucket = 0; bucket < this.charMapBuckets; bucket++) {
         this.charMap[bucket] = new short[CHARMAP_PAIR_SIZE];
         this.charMap[bucket][CHARMAP_CHAR] = table[index++];
         this.charMap[bucket][CHARMAP_FRAME] = table[index++];
      }

      int pos = index;

      while (pos < table.length) {
         short bucket = table[pos++];
         short extraCount;
         short[] pairs;
         // The bucket's first pair, then its extra pairs
         (pairs = new short[((extraCount = table[pos++]) << 1) + CHARMAP_EXTRA_PAIRS])[CHARMAP_CHAR] = this.charMap[bucket][CHARMAP_CHAR];
         pairs[CHARMAP_FRAME] = this.charMap[bucket][CHARMAP_FRAME];

         for (int i = 0; i < extraCount; i++) {
            pairs[(i << 1) + CHARMAP_EXTRA_PAIRS] = table[pos++]; // CHARMAP_CHAR (offset 0)
            pairs[(i << 1) + (CHARMAP_EXTRA_PAIRS + CHARMAP_FRAME)] = table[pos++];
         }

         this.charMap[bucket] = pairs;
      }

      // (font, font2 and font3 are copies of this left by the original's inlining)
      Sprite font;
      (font = this).fontTop = -font.getFrame0ModuleY(0, FONT_MODULE_TOP);
      font.fontBaseline = font.getFrame0ModuleY(0, FONT_MODULE_BASELINE);
      Sprite font2;
      (font2 = font).lineSpacing = font2.getFrame0ModuleY(0, FONT_MODULE_LINE_END) - font2.getFrame0ModuleY(0, FONT_MODULE_BASELINE);
      font.lineHeight = font.fontTop + font.fontBaseline;
      Sprite font3;
      (font3 = font).spaceWidth = font3.getFrameFirstModuleX(font3.getCharFrame(32), 0);
   }

   /** Returns the font frame for character {@code ch}, or frame 1 if it has none. */
   private int getCharFrame(int ch) {
       int bucket = ch % this.charMapBuckets;
       if (this.charMap[bucket][CHARMAP_CHAR] == ch) {
           return this.charMap[bucket][CHARMAP_FRAME];
       } else {
           int i = CHARMAP_EXTRA_PAIRS;
           int length = this.charMap[bucket].length;
           while (i < length && this.charMap[bucket][i] != ch) { // the pair's CHARMAP_CHAR (offset 0)
               i += CHARMAP_PAIR_SIZE;
           }
           if (i >= length) {
               return 1;
           } else {
               return this.charMap[bucket][i + CHARMAP_FRAME];
           }
       }
   }

   /** Returns the extra space between lines. */
   final int getLineSpacing() {
      return this.lineSpacing;
   }

   /** Sets the extra space between lines. */
   final void setLineSpacing(int spacing) {
      this.lineSpacing = spacing;
   }

   /** Returns the height of one line of text. */
   final int getLineHeight() {
      return this.lineHeight;
   }

   /** Returns {@code text} with line breaks inserted so no line is wider than {@code maxWidth}. */
   final String wrapText(String text, int maxWidth) {
      String result = "";
      short lineStart = 0;
      short[] breaks = this.computeLineBreaks(text, maxWidth);

      for (int line = 0; line < breaks[LINE_BREAKS_COUNT]; line++) {
         if (lineStart != 0 && text.charAt(lineStart) != '\n') {
            result = result + "\n";
         }

         result = result + text.substring(lineStart, breaks[(line << 1) + LINE_BREAK_END]);
         lineStart = breaks[(line << 1) + LINE_BREAK_END];
      }

      return result;
   }

   /** Fills {@code lineBreaks} with the line breaks of {@code text} and returns it. Inlined by the original's optimizer. */
   private short[] computeLineBreaks(String text, int maxWidth) {
      // lineBreaks[LINE_BREAKS_COUNT] = line count, then per line: end index, width
      if (lineBreaks == null) {
         lineBreaks = new short[100];
      }

      int length = text.length();
      short lineWidth = 0;
      short out = LINE_BREAK_END; // line 0's end index slot
      short lastSpace = 0;
      boolean canBreak = false;
      short wordWidth = 0;
      boolean bold = this.boldMode;

      // (A loop that does nothing, kept from the original.)
      for (int i = 0; i < length; i++) {
         text.charAt(i);
         int unused = 0;
      }

      for (int i = 0; i < length; i++) {
         char ch;
         if ((ch = text.charAt(i)) == ' ') {
            lineWidth = (short)(lineWidth + this.spaceWidth);
            lastSpace = (short)i;
            canBreak = true;
            wordWidth = 0;
            if (lineWidth > maxWidth) {
               // A space overflows: break here, dropping the run of spaces
               canBreak = false;

               for (int back = lastSpace; back >= 0 && text.charAt(back) == ' '; lineWidth = (short)(lineWidth - this.spaceWidth)) {
                  back--;
               }

               while (lastSpace < length && text.charAt(lastSpace) == ' ') {
                  lastSpace++;
               }

               i = --lastSpace;
               lineBreaks[out++] = (short)(lastSpace + 1);
               lineBreaks[out++] = (short)(lineWidth - wordWidth);
               lineWidth = 0;
            }
         } else if (ch == '\\') {
            // Escape: "\^" toggles bold (one pixel wider per character)
            i++;
            if (text.charAt(i) == '^') {
               bold = !bold;
            }
         } else if (ch == '\n') {
            lineBreaks[out++] = (short)i;
            lineBreaks[out++] = lineWidth;
            lineWidth = 0;
            wordWidth = 0;
         } else {
            int charWidth;
            if (unleashed.port.KeyPrompts.isGlyph(ch)) {
               // PORT (BUTTON PROMPTS): a prompt's glyph is as wide as its picture
               charWidth = unleashed.port.PromptArt.advance(ch);
            } else {
            int frame;
            if (ch < ' ') {
               if (ch == TEXT_SET_PALETTE) {
                  i++;
                  continue;
               }

               if (ch != TEXT_RAW_FRAME) {
                  continue;
               }

               i++;
               frame = text.charAt(i);
            } else {
               frame = this.getCharFrame((short)ch);
            }

            if (frame > this.getFrameCount()) {
               frame = 0;
            }

            charWidth = adjustWidth(this.getFrameFirstModuleX(frame, 0), this);
            if (bold) {
               charWidth++;
            }
            }

            wordWidth = (short)(wordWidth + charWidth);
            if ((lineWidth = (short)(lineWidth + charWidth)) > maxWidth && canBreak) {
               // The word overflows: break at the last space and lay the word out again
               canBreak = false;

               for (int back = lastSpace; back >= 0 && text.charAt(back) == ' '; lineWidth = (short)(lineWidth - this.spaceWidth)) {
                  back--;
               }

               lineBreaks[out++] = (short)(lastSpace + 1);
               lineBreaks[out++] = (short)(lineWidth - wordWidth);
               lineWidth = 0;
               i = lastSpace;
            }
         }
      }

      if (lineWidth != 0) {
         lineBreaks[out++] = (short)length;
         lineBreaks[out++] = lineWidth;
      }

      lineBreaks[LINE_BREAKS_COUNT] = (short)(out / 2);
      return lineBreaks;
   }

   /** Measures {@code text} into {@code textWidth} and {@code textHeight}. */
   final void measureText(String text) {
      this.measureText(text, null);
   }

   /**
    * Measures {@code text} (or {@code chars} when it is null), limited to
    * [substringStart, substringEnd) when those are set, into {@code textWidth} (widest line) and
    * {@code textHeight}.
    */
   private void measureText(String text, char[] chars) {
      if (text == null && chars == null) {
         return;
      }
      {
         textWidth = 0;
         textHeight = (this).lineHeight;
         int lineWidth = 0;
         boolean isString = text != null;
         int start = substringStart >= 0 ? substringStart : 0;
         int end;
         if (isString) {
            end = substringEnd >= 0 ? substringEnd : text.length();
         } else {
            end = substringEnd >= 0 ? substringEnd : chars.length;
         }

         boolean bold = this.boldMode;

         for (int i = start; i < end; i++) {
            char ch;
            if ((ch = isString ? text.charAt(i) : chars[i]) == '\\') {
               i++;
               if ((isString ? text.charAt(i) : chars[i]) == '^') {
                  bold = !bold;
               }
            } else {
               if (unleashed.port.KeyPrompts.isGlyph(ch)) { // PORT (BUTTON PROMPTS)
                  lineWidth += unleashed.port.PromptArt.advance(ch);
                  continue;
               }
               int frame;
               if (ch > ' ') {
                  frame = this.getCharFrame(ch);
               } else {
                  if (ch == ' ') {
                     lineWidth += (this).spaceWidth;
                     continue;
                  }

                  if (ch == '\n') {
                     if (lineWidth > textWidth) {
                        textWidth = lineWidth;
                     }

                     lineWidth = 0;
                     textHeight = textHeight + ((this).lineSpacing + (this).lineHeight);
                     continue;
                  }

                  if (ch == TEXT_SET_PALETTE) {
                     i++;
                     continue;
                  }

                  if (ch != TEXT_RAW_FRAME) {
                     continue;
                  }

                  i++;
                  frame = isString ? text.charAt(i) : chars[i];
               }

               lineWidth += this.getFrameFirstModuleX(frame, 0);
               if (bold) {
                  lineWidth++;
               }
            }
         }

         if (lineWidth > textWidth) {
            textWidth = lineWidth;
         }

         if (textWidth > 0) {
            textWidth = adjustWidth(textWidth, this);
         }
      }
   }

   /** Returns a text width for {@code font}; the width is unchanged. Inlined by the original's optimizer. */
   private static int adjustWidth(int width, Sprite font) {
      return adjustWidthForFont(font, width);
   }

   /**
    * MATCHING AID (not original code): returns {@code width} unchanged. It keeps the font argument
    * that Gameloft's optimizer kept and our ProGuard replay would delete, so the bytecode matches.
    * Behavior is unaffected and the optimizer removes the call.
    */
   private static int adjustWidthForFont(Sprite font, int width) {
      return width;
   }

   /**
    * Draws {@code text} at ({@code x}, {@code y}) with a {@link Graphics} anchor (HCENTER,
    * VCENTER, RIGHT and BOTTOM are honored), restoring the palette afterwards.
    */
   final void drawString(Graphics g, String text, int x, int y, int anchor) {
      this.drawString(g, text, x, y, anchor, true);
   }

   /** Draws {@code text} like drawString; restores the palette afterwards only when {@code keepPalette}. */
   private void drawString(Graphics g, String text, int x, int y, int anchor, boolean keepPalette) {
      this.drawText(g, text, null, x, y, anchor, keepPalette);
   }

   /** Draws {@code text} (or {@code chars} when it is null) at x, y with the given anchor. Inlined by the original's optimizer. */
   private void drawText(Graphics g, String text, char[] chars, int x, int y, int anchor, boolean keepPalette) {
      if (text != null) {
         y += this.fontTop;
         boolean isString = text != null;
         this.measureText(text, chars);
         if ((anchor & (Graphics.HCENTER | Graphics.VCENTER | Graphics.RIGHT | Graphics.BOTTOM)) != 0) {
            if ((anchor & Graphics.RIGHT) != 0) {
               x -= textWidth;
            } else if ((anchor & Graphics.HCENTER) != 0) {
               x -= textWidth >> 1;
            }

            if ((anchor & Graphics.BOTTOM) != 0) {
               y -= textHeight;
            } else if ((anchor & Graphics.VCENTER) != 0) {
               y -= textHeight >> 1;
            }
         }

         int penX = x;
         int penY = y;
         if (keepPalette) {
            this.savedPalette = this.currentPalette;
         }

         int start = substringStart >= 0 ? substringStart : 0;
         int end;
         if (isString) {
            end = substringEnd >= 0 ? substringEnd : text.length();
         } else {
            end = substringEnd >= 0 ? substringEnd : chars.length;
         }

         for (int i = start; i < end; i++) {
            char ch;
            if ((ch = isString ? text.charAt(i) : chars[i]) == '\\') {
               // Escapes: "\_" underline, "\^" bold, "\<digit>" palette
               i++;
               char escaped;
               if ((escaped = isString ? text.charAt(i) : chars[i]) == '_') {
                  this.underlineMode = !this.underlineMode;
               } else if (escaped == '^') {
                  this.boldMode = !this.boldMode;
               } else {
                  int digit = escaped & 255;
                  this.setPalette(digit - 48);
               }
            } else {
               if (unleashed.port.KeyPrompts.isGlyph(ch)) { // PORT (BUTTON PROMPTS): the prompt's picture
                  penX += unleashed.port.PromptArt.draw(g, ch, penX, penY - this.fontTop, (this).lineHeight); // the line's box: fontTop above the pen
                  continue;
               }
               int frame;
               if (ch > ' ') {
                  frame = this.getCharFrame(ch);
               } else {
                  if (ch == ' ') {
                     if (this.underlineMode) {
                        int underscoreFrame = this.getCharFrame(95);
                        int underscoreX = penX + ((this).spaceWidth - this.getFrameFirstModuleX(underscoreFrame, 0) >> 1);
                        this.paintFrame(g, underscoreFrame, underscoreX, penY, 0);
                     }

                     penX += (this).spaceWidth;
                     continue;
                  }

                  if (ch == '\n') {
                     penX = x;
                     penY += (this).lineSpacing + (this).lineHeight;
                     continue;
                  }

                  if (ch == TEXT_SET_PALETTE) {
                     i++;
                     char palette;
                     if ((palette = isString ? text.charAt(i) : chars[i]) < this.paletteCount) {
                        this.currentPalette = palette;
                     }

                     if (palette == 255) {
                        this.currentPalette = this.savedPalette;
                     }
                     continue;
                  }

                  if (ch != TEXT_RAW_FRAME) {
                     continue;
                  }

                  i++;
                  frame = isString ? text.charAt(i) : chars[i];
               }

               this.paintFrame(g, frame, penX, penY, 0);
               if (this.underlineMode) {
                  int underscoreFrame = this.getCharFrame(95);
                  int underscoreX = penX + (this.getFrameFirstModuleX(frame, 0) - this.getFrameFirstModuleX(underscoreFrame, 0) >> 1);
                  this.paintFrame(g, underscoreFrame, underscoreX, penY, 0);
               }

               // Bold: draw the character again one pixel to the right
               if (this.boldMode) {
                  penX++;
                  this.paintFrame(g, frame, penX, penY, 0);
               }

               penX += adjustWidth(this.getFrameFirstModuleX(frame, 0), this);
            }
         }

         if (keepPalette) {
            this.currentPalette = this.savedPalette;
         }
      }
   }

   /** Draws {@code text}, which may hold '\n', line by line; the anchor applies to the whole block. */
   final void drawMultilineString(Graphics g, String text, int x, int y, int anchor) {
      this.drawLines(g, text, x, y, anchor, 0, text.length());
   }

   /** Draws the lines of {@code text[start, end)} one below the other. Inlined by the original's optimizer. */
   private void drawLines(Graphics g, String text, int x, int y, int anchor, int start, int end) {
      int[] lineBounds = new int[100];
      int lineCount = findSeparators(text, start, end, '\n', lineBounds);
      int lineStep = (this).lineSpacing + (this).lineHeight;
      if ((anchor & Graphics.BOTTOM) != 0) {
         y -= lineStep * (lineCount - 1);
      } else if ((anchor & Graphics.VCENTER) != 0) {
         y -= lineStep * (lineCount - 1) >> 1;
      }

      for (int i = 0; i < lineCount; i++) {
         substringStart = lineBounds[i] + 1;
         substringEnd = lineBounds[i + 1];
         this.drawString(g, text, x, y + i * lineStep, anchor, false);
      }

      substringStart = -1;
      substringEnd = -1;
   }

   /** Records the segment bounds of {@code text[start, end)} split at {@code separator}; returns the segment count. Inlined by the original's optimizer. */
   private static int findSeparators(String text, int start, int end, char separator, int[] bounds) {
      int count = 0;
      bounds[SEPARATORS_BEFORE_FIRST] = start - 1;

      for (int i = start; i < end; i++) {
         if (text.charAt(i) == separator) {
            bounds[++count] = i;
         }
      }

      bounds[++count] = end;
      return count;
   }

   /** Selects palette {@code palette} for drawing, if the sprite has it. */
   final void setPalette(int palette) {
      if (palette < this.paletteCount) {
         this.currentPalette = palette;
      }
   }

   /**
    * Reads {@code count} values from {@code data} at {@code offset} into the start of
    * {@code out}: signed bytes when {@code bytes}, else little-endian shorts. Returns the offset
    * after them. Note: {@code unusedOutOffset} is ignored.
    */
   private static int readShorts(byte[] data, int offset, short[] out, int unusedOutOffset, int count, boolean bytes) {
      for (int i = 0; i < count; i++) {
         out[i] = bytes ? data[offset++] : (short)((data[offset++] & 255) + ((data[offset++] & 255) << 8));
      }

      return offset;
   }

   /** Creates an empty sprite; call {@link #load} to fill it. */
   Sprite() {
   }

   // ---- PORT (ART: MOBILE JAVA, docs/GAME-CHANGES.md): read-only helpers for HdArtBridge ----

   /** True while HdArtBridge loads a v1.2.5 sprite (it gets no binding of its own). */
   boolean hdLoading;
   /** How this sprite is drawn with the 240x320 art (null: Classic art only). */
   unleashed.hdart.Binding hdBinding;
   private unleashed.hdart.SpriteView hdView;

   private unleashed.hdart.SpriteView hdView() {
      if (this.hdView == null) {
         this.hdView = HdArtBridge.view(this);
      }
      return this.hdView;
   }

   int hdModuleCount() {
      return this.moduleCount;
   }

   // HUD = MOBILE: the 240x320 font's character frames and advances (after setCharMap)
   int hdCharFrame(int ch) {
      return this.getCharFrame(ch);
   }

   int hdCharAdvance(int frame) {
      return this.getFrameFirstModuleX(frame, 0);
   }

   int hdSpaceWidth() {
      return this.spaceWidth;
   }

   int hdAnimCount() {
      return this.animFrameCount == null ? 0 : this.animFrameCount.length;
   }

   int hdPaletteCount() {
      return this.paletteCount;
   }

   int hdAFrameX(int anim, int aframe) {
      return this.aframeX[this.animFirstAFrame[anim] + aframe];
   }

   int hdAFrameY(int anim, int aframe) {
      return this.aframeY[this.animFirstAFrame[anim] + aframe];
   }

   int hdAFrameFlags(int anim, int aframe) {
      return this.aframeFlags[this.animFirstAFrame[anim] + aframe] & 255;
   }

   /** True if a module of {@code frame} (or a nested frame) is drawn turned 90 degrees. */
   boolean hdHasRotatedModules(int frame) {
      int count = this.frameModuleCount[frame] & 255;
      for (int i = 0; i < count; i++) {
         int f = this.frameFirstModule[frame] + i;
         if ((this.fmoduleFlags[f] & ROTATE_90) != 0) {
            return true;
         }
         int nested = this.fmoduleModule[f] & 255;
         if (this.frameModuleCount.length > 256) {
            nested |= (this.fmoduleFlags[f] & 0xC0) << 2;
         }
         if ((this.fmoduleFlags[f] & FMODULE_IS_FRAME) != 0 && nested != frame && this.hdHasRotatedModules(nested)) {
            return true;
         }
      }
      return false;
   }

   /** Box (min x, min y, max x, max y) of {@code frame} drawn at (x, y) with {@code flipFlags}, or null. */
   int[] hdFrameBounds(int frame, int x, int y, int flipFlags) {
      boundsMinX = Integer.MAX_VALUE;
      boundsMinY = Integer.MAX_VALUE;
      boundsMaxX = Integer.MIN_VALUE;
      boundsMaxY = Integer.MIN_VALUE;
      boundsMode = BOUNDS_MEASURE;
      try {
         this.paintFrameAt(null, frame, x, y, flipFlags, 0, 0);
      } finally {
         boundsMode = 0;
      }
      if (boundsMaxX < boundsMinX) {
         return null;
      }
      return new int[] {boundsMinX, boundsMinY, boundsMaxX, boundsMaxY};
   }

   /** Draws {@code frame} with palette {@code palette} (the classic paintFrame, without the art switch). */
   /** PORT (stages125): the number of modules (nested frames included) frame {@code frame} draws. */
   int hdFrameModuleCount(int frame) {
      return frame >= 0 && frame < this.frameModuleCount.length ? this.frameModuleCount[frame] & 255 : 0;
   }

   /** PORT (stages125): as hdFrameBounds, for module {@code index} of frame {@code frame} alone. */
   int[] hdFrameModuleBounds(int frame, int index, int x, int y, int flipFlags) {
      boundsMinX = Integer.MAX_VALUE;
      boundsMinY = Integer.MAX_VALUE;
      boundsMaxX = Integer.MIN_VALUE;
      boundsMaxY = Integer.MIN_VALUE;
      boundsMode = BOUNDS_MEASURE;
      try {
         this.paintFrameModule(null, frame, index, x, y, flipFlags, 0, 0);
      } finally {
         boundsMode = 0;
      }
      if (boundsMaxX < boundsMinX) {
         return null;
      }
      return new int[] {boundsMinX, boundsMinY, boundsMaxX, boundsMaxY};
   }

   /** PORT (stages125): as hdPaintFrame, module {@code index} of frame {@code frame} alone. */
   void hdPaintFrameModule(Graphics g, int frame, int index, int x, int y, int flipFlags, int palette) {
      int old = this.currentPalette;
      this.currentPalette = palette < this.paletteCount ? palette : 0;
      try {
         this.paintFrameModule(g, frame, index, x, y, flipFlags, 0, 0);
      } finally {
         this.currentPalette = old;
      }
   }

   void hdPaintFrame(Graphics g, int frame, int x, int y, int flipFlags, int palette) {
      int old = this.currentPalette;
      this.currentPalette = palette < this.paletteCount ? palette : 0;
      try {
         this.paintFrameAt(g, frame, x, y, flipFlags, 0, 0);
      } finally {
         this.currentPalette = old;
      }
   }

   // ---- PORT (stages125, docs/STAGES125.md): a 240x320 sprite used as the game's own sprite ----

   /**
    * True for a 240x320 sprite the game uses itself while a 240x320 stage is played: its geometry
    * (animation offsets, collision rectangles, measured bounds) is in game pixels (4/5 of its own), its
    * animation times in the game's 40 ms units (the 240x320 build plays a unit in 62 ms), and its
    * pictures are drawn by {@link #hdBinding} at their own pixels. False for every other sprite.
    */
   boolean hdGameScale;
   private byte[] hdAFrameX125, hdAFrameY125;
   /** PORT (stages125): a game-scale 240x320 sprite's collision rectangles at its own size (before {@link #hdUseAsGameSprite}). */
   private byte[] hdFrameRects125;
   private short[] hdFrameRectsShort125;

   /**
    * PORT (stages125, docs/STAGES125.md): the drawn bounds of a frame (as getAFrameBounds) in game pixels,
    * 8.8 fixed point: for a game-scale 240x320 sprite exactly 4/5 of its own pixels (getAFrameBoundsFixed125),
    * as the 240x320 build tests contacts in its own whole pixels; otherwise the game's whole pixels.
    */
   final void getAFrameBoundsFixed(int[] out, int anim, int aframe, int flipFlags) {
      if (this.getAFrameBoundsFixed125(out, anim, aframe, flipFlags)) {
         return;
      }
      this.getAFrameBounds(out, anim, aframe, 0, 0, flipFlags);
      for (int i = 0; i < 4; i++) {
         out[i] <<= 8;
      }
   }

   /**
    * PORT (stages125): for a game-scale 240x320 sprite ({@link #hdGameScale}), stores in {@code out}
    * the box (left, top, right, bottom) of rectangle {@code rect} of the frame that {@code aframe} of
    * {@code anim} shows, in game 8.8 fixed point and exactly 4/5 of its own pixels (the rounded
    * rectangles of getAFrameRect are up to half a game pixel off), and returns true. Returns false,
    * leaving {@code out} alone, for any other sprite or a frame without that rectangle.
    */
   final boolean getAFrameBox125(int anim, int aframe, int rect, int[] out, int flipFlags) {
      return this.hdRectFixed(anim, aframe, rect, out, flipFlags, false);
   }

   /**
    * PORT (stages125, docs/STAGES125.md): as {@link #getAFrameBox125}, moved by the frame's own offset
    * (flipped as an actor with {@code drawFlags} draws it) in the 240x320 build's pixels before the 4/5
    * when {@code withOffset}: the box the game puts at the frame offset, exactly.
    */
   final boolean hdRectFixed(int anim, int aframe, int rect, int[] out, int drawFlags, boolean withOffset) {
      if (!this.hdGameScale || this.hdAFrameX125 == null || this.frameFirstRect == null || this.hdFrameRects125 == null && this.hdFrameRectsShort125 == null) {
         return false;
      }
      int index = this.animFirstAFrame[anim] + aframe;
      int frame = this.aframeFrame[index] & 255 | (this.aframeFlags[index] & AFRAME_FRAME_HIGH_BITS) << 2;
      int flip = drawFlags ^ this.aframeFlags[index] & FLIP_BITS;
      int first = this.frameFirstRect[frame];
      if (rect < 0 || rect >= this.frameFirstRect[frame + 1] - first) {
         return false;
      }
      int offset = first + rect << 2;
      int x, y, w, h;
      if (this.hdFrameRects125 != null) {
         x = this.hdFrameRects125[offset];
         y = this.hdFrameRects125[offset + 1];
         w = this.hdFrameRects125[offset + 2] & 255;
         h = this.hdFrameRects125[offset + 3] & 255;
      } else {
         x = this.hdFrameRectsShort125[offset];
         y = this.hdFrameRectsShort125[offset + 1];
         w = this.hdFrameRectsShort125[offset + 2];
         h = this.hdFrameRectsShort125[offset + 3];
      }
      if ((flip & FLIP_X) != 0) {
         x = -x - w;
      }
      if ((flip & FLIP_Y) != 0) {
         y = -y - h;
      }
      if (withOffset) {
         x += (drawFlags & FLIP_X) != 0 ? -this.hdAFrameX125[index] : this.hdAFrameX125[index];
         y += (drawFlags & FLIP_Y) != 0 ? -this.hdAFrameY125[index] : this.hdAFrameY125[index];
      }
      out[Entity.BOX_LEFT] = box125(x);
      out[Entity.BOX_TOP] = box125(y);
      out[Entity.BOX_RIGHT] = box125(x + w);
      out[Entity.BOX_BOTTOM] = box125(y + h);
      return true;
   }

   /** 4/5 of a 240x320 pixel coordinate in 8.8, rounded to the nearest (as the exact positions are). */
   private static int box125(int v) {
      return Math.round(v * 1024f / 5f);
   }
   /** The 240x320 frame times (its units: one per 62 ms update), for {@link #getAFrameDurationMs}. */
   private byte[] hdAFrameTime125;

   /** Makes this (240x320) sprite the game's own: see {@link #hdGameScale}. */
   void hdUseAsGameSprite(unleashed.hdart.Binding binding) {
      if (this.aframeX != null) {
         this.hdAFrameX125 = this.aframeX.clone();
         this.hdAFrameY125 = this.aframeY.clone();
         this.hdAFrameTime125 = this.aframeTime.clone();
         for (int i = 0; i < this.aframeX.length; i++) {
            this.aframeX[i] = (byte) unleashed.stages125.LevelConvert.pos(this.aframeX[i]);
            this.aframeY[i] = (byte) unleashed.stages125.LevelConvert.pos(this.aframeY[i]);
            this.aframeTime[i] = (byte) unleashed.stages125.LevelConvert.animTime(this.aframeTime[i] & 255);
         }
      }
      this.hdFrameRects125 = this.frameRects != null ? this.frameRects.clone() : null;
      this.hdFrameRectsShort125 = this.frameRectsShort != null ? this.frameRectsShort.clone() : null;
      if (this.frameRects != null) {
         for (int r = 0; r + 3 < this.frameRects.length; r += 4) {
            int x0 = this.frameRects[r], y0 = this.frameRects[r + 1];
            int x1 = x0 + (this.frameRects[r + 2] & 255), y1 = y0 + (this.frameRects[r + 3] & 255);
            int nx0 = unleashed.stages125.LevelConvert.pos(x0), ny0 = unleashed.stages125.LevelConvert.pos(y0);
            this.frameRects[r] = (byte) nx0;
            this.frameRects[r + 1] = (byte) ny0;
            this.frameRects[r + 2] = (byte) (unleashed.stages125.LevelConvert.pos(x1) - nx0);
            this.frameRects[r + 3] = (byte) (unleashed.stages125.LevelConvert.pos(y1) - ny0);
         }
      }
      if (this.frameRectsShort != null) {
         for (int r = 0; r + 3 < this.frameRectsShort.length; r += 4) {
            int x0 = this.frameRectsShort[r], y0 = this.frameRectsShort[r + 1];
            int x1 = x0 + this.frameRectsShort[r + 2], y1 = y0 + this.frameRectsShort[r + 3];
            int nx0 = unleashed.stages125.LevelConvert.pos(x0), ny0 = unleashed.stages125.LevelConvert.pos(y0);
            this.frameRectsShort[r] = (short) nx0;
            this.frameRectsShort[r + 1] = (short) ny0;
            this.frameRectsShort[r + 2] = (short) (unleashed.stages125.LevelConvert.pos(x1) - nx0);
            this.frameRectsShort[r + 3] = (short) (unleashed.stages125.LevelConvert.pos(y1) - ny0);
         }
      }
      this.hdGameScale = true;
      this.hdBinding = binding;
      this.hdView = null;
   }

   /**
    * PORT (stages125): the bounds of a game-scale 240x320 sprite's frame (as getAFrameBounds) in 8.8 and
    * exactly 4/5 of its own pixels; false (out untouched) for any other sprite.
    */
   final boolean getAFrameBoundsFixed125(int[] out, int anim, int aframe, int flipFlags) {
      if (!this.hdGameScale) {
         return false;
      }
      boundsMinX = Integer.MAX_VALUE;
      boundsMinY = Integer.MAX_VALUE;
      boundsMaxX = Integer.MIN_VALUE;
      boundsMaxY = Integer.MIN_VALUE;
      boundsMode = BOUNDS_MEASURE;
      byte[] gameX = this.aframeX, gameY = this.aframeY;
      this.aframeX = this.hdAFrameX125;
      this.aframeY = this.hdAFrameY125;
      try {
         this.paintAFrameAt(null, anim, aframe, getBoundsOrigin(), getBoundsOrigin(), flipFlags);
      } finally {
         this.aframeX = gameX;
         this.aframeY = gameY;
      }
      boundsMode = 0;
      if (boundsMaxX < boundsMinX) {
         return false;
      }
      out[Entity.BOX_LEFT] = box125(boundsMinX);
      out[Entity.BOX_TOP] = box125(boundsMinY);
      out[Entity.BOX_RIGHT] = box125(boundsMaxX);
      out[Entity.BOX_BOTTOM] = box125(boundsMaxY);
      return true;
   }

   /** Measured bounds (min x, min y, max x, max y) of a game-scale 240x320 sprite in game pixels; others unchanged. */
   private void hdScaleBounds(int[] out) {
      if (this.hdGameScale && out[Entity.BOX_RIGHT] >= out[Entity.BOX_LEFT]) {
         for (int i = 0; i < 4; i++) {
            out[i] = unleashed.stages125.LevelConvert.pos(out[i]);
         }
      }
   }
}
