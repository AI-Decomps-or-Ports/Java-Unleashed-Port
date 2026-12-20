/**
 * PORT (enhancements): not original code. Optional changes to how the game plays, all off by
 * default; with an option off the game does exactly what the original does. See
 * docs/GAME-CHANGES.md, "Enhancements".
 *
 * <h3>Faster spin dash</h3>
 * In the original, crouching from standing and then holding down charges a spin dash
 * (Player.ANIM_SPIN_DASH_CHARGE); letting go launches Sonic at {@code SPIN_DASH_SPEED} (4076/256
 * px per update), however long it was charged. With {@link #setFasterSpinDash} on, the launch speed
 * grows with the time charged: each update the charge is held adds {@link #SPIN_DASH_STEP}, up to
 * {@link #SPIN_DASH_MAX} (5824/256, the boost's top running speed) after six updates (about 0.4 s).
 * A quick tap still gives the original speed. The cap keeps the speed inside the game's own range,
 * where its ground friction and top-speed rules work as usual.
 *
 * <p>Set from the platform by reflection, like FrameRate ({@code Class.forName("Enhancements")
 * .getMethod("setFasterSpinDash", boolean.class).invoke(null, true)}), or with the system property
 * {@code unleashed.fastspindash=true} read when the class loads (desktop and FreeJ2ME runs).
 */
public final class Enhancements {
   /** Speed added per update of charge (8.8 fixed point, pixels per update). */
   static final int SPIN_DASH_STEP = 292;
   /** Highest launch speed with the option on: Player.MAX_SPEED_BOOST. */
   static final int SPIN_DASH_MAX = 5824;

   private static volatile boolean fasterSpinDash = "true".equals(property("unleashed.fastspindash"));
   /** Updates the current spin dash charge has been held (only counted with the option on). */
   private static int spinDashChargeUpdates;

   private Enhancements() {
   }

   private static String property(String name) {
      try {
         return System.getProperty(name);
      } catch (RuntimeException e) {
         return null;
      }
   }

   /** Turns the faster spin dash on or off (any thread; used from the next spin dash on). */
   public static void setFasterSpinDash(boolean on) {
      fasterSpinDash = on;
   }

   public static boolean isFasterSpinDash() {
      return fasterSpinDash;
   }

   /** Player hook: a spin dash charge has begun. */
   static void spinDashChargeStarted() {
      spinDashChargeUpdates = 0;
   }

   /** Player hook: an update of the charge with the crouch key still held. */
   static void spinDashCharging() {
      if (fasterSpinDash && spinDashChargeUpdates < 1000) {
         spinDashChargeUpdates++;
      }
   }

   /**
    * Player hook: the launch speed of a spin dash being let go, given the original's
    * ({@code originalSpeed}); that same value when the option is off.
    */
   static int spinDashSpeed(int originalSpeed) {
      int updates = spinDashChargeUpdates;
      spinDashChargeUpdates = 0;
      if (!fasterSpinDash) {
         return originalSpeed;
      }
      return Math.min(SPIN_DASH_MAX, originalSpeed + updates * SPIN_DASH_STEP);
   }
}
