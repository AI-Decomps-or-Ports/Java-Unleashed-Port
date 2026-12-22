import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * A 240x320 stage's background (Mazuri, Chun-Nan act 3: Entity.stages125BackgroundAt) in the frames drawn
 * between two updates (60 / 120 fps). That build's camera is the update's, while the ground of such a frame
 * is part of the way between two updates: placed from it the picture moved with the ground and jumped back on
 * every update (the owner's report: the background followed the camera up and down). Every frame is placed by
 * the jar's own rule now, from that build's camera as the frame is drawn; an update's own frame is as before.
 * No game files needed.
 */
public class Stages125BackgroundTest {
   // Mazuri act 1: its background layer 44 x 17 of 20 px, the ground 600 x 90
   private static final int COLS0 = 44, ROWS0 = 17, COLS1 = 600, ROWS1 = 90;

   /** The jar's rule on an update's own frame (g.b's clamp of x m * k / i, y n * l / j), as the port had it. */
   private static int[] jarRule(int scrollX, int scrollY, int camJX, int camJY) {
      int left = -Math.floorDiv(-scrollX * 5, 4), top = -Math.floorDiv(-scrollY * 5, 4);
      int sx = Math.max(0, Math.min(camJX * COLS0 / COLS1, COLS0 * 20 - 240)) + left - camJX;
      int sy = Math.max(0, Math.min(camJY * ROWS0 / ROWS1, ROWS0 * 20 - 320)) + top - camJY;
      return new int[] {sx, sy};
   }

   private static int lerp(int a, int b, int alpha) {
      return a + ((b - a) * alpha + 128 >> 8);
   }

   /**
    * The camera falling (and running) 16 px an update with three frames between updates: on every frame the
    * picture is where the jar's rule puts it for that frame's camera, never back where the previous update had it.
    */
   @Test
   public void framesBetweenUpdatesKeepTheRule() {
      int prevX = 400, prevY = 40;
      int[] prevAt = null;
      int jumpsBack = 0;
      for (int u = 1; u < 60; u++) {
         int x = 400 + 16 * u, y = 40 + 16 * u;
         // that build's camera: the middle of its screen is the picture's (22 px above, 20 to the left here)
         int camJX = -Math.floorDiv(-x * 5, 4) - 20, camJY = -Math.floorDiv(-y * 5, 4) - 22;
         int[] own = Entity.stages125BackgroundAt(x, y, x, y, camJX, camJY, COLS0, ROWS0, COLS1, ROWS1, false, 0);
         int[] want = jarRule(x, y, camJX, camJY);
         assertEquals("an update's own frame: x as before", want[0], own[0]);
         assertEquals("an update's own frame: y as before", want[1], own[1]);
         for (int alpha : new int[] {64, 128, 192}) {
            int sx = lerp(prevX, x, alpha), sy = lerp(prevY, y, alpha);
            int[] at = Entity.stages125BackgroundAt(sx, sy, x, y, camJX, camJY, COLS0, ROWS0, COLS1, ROWS1, false, 0);
            // the jar's rule from that build's camera moved with the frame's ground
            int dx = -Math.floorDiv(-sx * 5, 4) - -Math.floorDiv(-x * 5, 4), dy = -Math.floorDiv(-sy * 5, 4) - -Math.floorDiv(-y * 5, 4);
            int[] rule = jarRule(sx, sy, camJX + dx, camJY + dy);
            assertEquals("frame between updates " + u + " at " + alpha + "/256: x", rule[0], at[0]);
            assertEquals("frame between updates " + u + " at " + alpha + "/256: y", rule[1], at[1]);
            if (prevAt != null && (at[1] < Math.min(prevAt[1], own[1]) - 1 || at[1] > Math.max(prevAt[1], own[1]) + 1)) jumpsBack++;
         }
         prevX = x;
         prevY = y;
         prevAt = own;
      }
      assertEquals("frames whose picture leaves the way between two updates' places", 0, jumpsBack);
   }

   /** Down the stage past the first 106 px the 340 px layer is at its end (20 px): it stays put on the screen, as in the jar. */
   @Test
   public void theLayerStaysPutDownTheStage() {
      int[] a = Entity.stages125BackgroundAt(0, 400, 0, 400, 0, 478, COLS0, ROWS0, COLS1, ROWS1, false, 0);
      int[] b = Entity.stages125BackgroundAt(0, 412, 0, 416, 0, 498, COLS0, ROWS0, COLS1, ROWS1, false, 0);
      int[] c = Entity.stages125BackgroundAt(0, 416, 0, 416, 0, 498, COLS0, ROWS0, COLS1, ROWS1, false, 0);
      assertEquals(a[1], b[1]);
      assertEquals(a[1], c[1]);
      assertTrue(a[1] >= 20);
   }

   /** Widescreen across: from the picture's own camera (fix-bg 6bc9190), whatever the update's camera. */
   @Test
   public void widescreenAcrossIsFromThePicturesCamera() {
      int half = 528 * 5 / 8 - 120;
      for (int x = 0; x < 4000; x += 37) {
         int left = -Math.floorDiv(-x * 5, 4);
         int[] at = Entity.stages125BackgroundAt(x, 200, x + 9, 200, left + 500, 228, COLS0, ROWS0, COLS1, ROWS1, true, half);
         assertEquals(Math.max(0, Math.floorDiv((left + half) * COLS0, COLS1)) - half, at[0]);
      }
   }

   /**
    * BACKGROUND SCROLL: PARALLAX: down at the rate across (44 / 600) from the jar's place at the stage's start
    * camera; ORIGINAL (the default) as the jar. Frames between updates the same rule from the drawn camera.
    */
   @Test
   public void parallaxMovesDownAtTheRateAcrossFromTheStartsPlace() {
      int anchor = 1200; // that build's camera at the start
      int[] atStart = Entity.stages125BackgroundAt(0, 980, 0, 980, 0, anchor, COLS0, ROWS0, COLS1, ROWS1, false, 0, true, anchor);
      int[] original = Entity.stages125BackgroundAt(0, 980, 0, 980, 0, anchor, COLS0, ROWS0, COLS1, ROWS1, false, 0);
      assertEquals("at the start's camera the horizon is where ORIGINAL has it", original[1], atStart[1]);
      for (int cam = 0; cam < 1500; cam += 50) {
         int y = (cam + 22) * 4 / 5; // the game's scroll for that camera, so top - camJY stays about the same
         int top = -Math.floorDiv(-y * 5, 4);
         int[] p = Entity.stages125BackgroundAt(0, y, 0, y, 0, cam, COLS0, ROWS0, COLS1, ROWS1, false, 0, true, anchor);
         int layerRow = p[1] - (top - cam); // the layer's row at that build's screen top
         assertEquals("camera " + cam, Math.max(0, Math.min(anchor * ROWS0 / ROWS1, ROWS0 * 20 - 320)) + Math.floorDiv((cam - anchor) * COLS0, COLS1), layerRow);
         int[] o = Entity.stages125BackgroundAt(0, y, 0, y, 0, cam, COLS0, ROWS0, COLS1, ROWS1, false, 0, false, anchor);
         assertEquals("ORIGINAL ignores the anchor", jarRule(0, y, 0, cam)[1], o[1]);
      }
      // between two updates: the drawn camera, never back where the update had it
      int[] u0 = Entity.stages125BackgroundAt(0, 800, 0, 800, 0, 978, COLS0, ROWS0, COLS1, ROWS1, false, 0, true, anchor);
      int[] u1 = Entity.stages125BackgroundAt(0, 816, 0, 816, 0, 998, COLS0, ROWS0, COLS1, ROWS1, false, 0, true, anchor);
      for (int sy = 801; sy < 816; sy++) {
         int[] m = Entity.stages125BackgroundAt(0, sy, 0, 816, 0, 998, COLS0, ROWS0, COLS1, ROWS1, false, 0, true, anchor);
         assertTrue("between updates at scroll " + sy + ": " + m[1], m[1] >= Math.min(u0[1], u1[1]) - 1 && m[1] <= Math.max(u0[1], u1[1]) + 1);
      }
   }

   /** The 176x220 stages with MOBILE JAVA's picture: ORIGINAL's down rule is unchanged (MapObjects.coverScroll). */
   @Test
   public void originalCoverRuleUnchanged() {
      // the picture covers the view, proportional over the stage's height
      assertEquals(0, unleashed.hdart.MapObjects.coverScroll(0, 560, 208, 272));
      assertEquals(64, unleashed.hdart.MapObjects.coverScroll(352, 560, 208, 272));
      assertEquals(64, unleashed.hdart.MapObjects.coverScroll(900, 560, 208, 272));
      assertEquals("a view taller than the picture: its bottom at the view's bottom", -28, unleashed.hdart.MapObjects.coverScroll(100, 560, 300, 272));
   }
}
