import static org.junit.Assert.assertEquals;

import org.junit.Test;
import unleashed.port.Extras;

/** Which sound effects ExtrasHooks.detectEvents hears between two updates (docs/EXTRAS.md). */
public class ExtrasEventsTest {
   // Player states and stateArg bits (Player.java)
   static final int GROUND = 0, AIR = 16, HURT = 19, DEAD = 20;
   static final int JUMPED = 1, JUMP_HELD = 512, HOMING_READY = 1024, HOMING = 2048;
   static final int RUN = 3, SPIN = 6, CHARGE = 7;

   /** Events for: before (rings, state, arg, anim), after (rings, state, arg, anim), counters unchanged. */
   static int events(int r0, int s0, int a0, int n0, int r1, int s1, int a1, int n1, int velY) {
      return ExtrasHooks.detectEvents(r0, s0, a0, n0, 0, 0, false, r1, s1, a1, n1, 0, 0, false, velY);
   }

   static int bit(int sfx) {
      return 1 << sfx;
   }

   @Test
   public void nothingHappensNothingPlays() {
      assertEquals(0, events(5, GROUND, 0, RUN, 5, GROUND, 0, RUN, 0));
      assertEquals(0, events(5, AIR, JUMP_HELD | JUMPED, 8, 5, AIR, JUMP_HELD | JUMPED, 8, -100));
   }

   @Test
   public void ringsUpIsAPickup() {
      assertEquals(bit(Extras.SFX_RING), events(5, GROUND, 0, RUN, 6, GROUND, 0, RUN, 0));
      assertEquals(bit(Extras.SFX_RING), events(5, GROUND, 0, RUN, 10, GROUND, 0, RUN, 0));
   }

   @Test
   public void hurtWithRingsLosesThem() {
      assertEquals(bit(Extras.SFX_RING_LOSS), events(12, GROUND, 0, RUN, 0, HURT, 0, 79, -1000));
      // no rings (a shield took the hit, or none held): just hurt
      assertEquals(bit(Extras.SFX_HURT), events(0, GROUND, 0, RUN, 0, HURT, 0, 79, -1000));
      // still hurt the next update: nothing new
      assertEquals(0, events(0, HURT, 0, 79, 0, HURT, 0, 79, 0));
   }

   @Test
   public void deathOnce() {
      assertEquals(bit(Extras.SFX_DEATH), events(0, HURT, 0, 79, 0, DEAD, 0, 80, 0));
      assertEquals(0, events(0, DEAD, 0, 80, 0, DEAD, 0, 80, 0));
   }

   @Test
   public void jumpOnTheUpdateItStarts() {
      assertEquals(bit(Extras.SFX_JUMP), events(0, GROUND, 0, RUN, 0, AIR, HOMING_READY | JUMP_HELD | JUMPED, SPIN, -5152));
      // falling off a ledge is no jump
      assertEquals(0, events(0, GROUND, 0, RUN, 0, AIR, 0, 9, 0));
   }

   @Test
   public void homingStartAndHit() {
      assertEquals(bit(Extras.SFX_HOMING), events(0, AIR, HOMING_READY, SPIN, 0, AIR, HOMING, SPIN, 2000));
      // the attack ends in a bounce up: a hit
      assertEquals(bit(Extras.SFX_HOMING_HIT), events(0, AIR, HOMING, SPIN, 0, AIR, 0, SPIN, -3000));
      // it ends falling (missed): no hit
      assertEquals(0, events(0, AIR, HOMING, SPIN, 0, AIR, 0, SPIN, 500));
   }

   @Test
   public void countersAndBoost() {
      assertEquals(bit(Extras.SFX_ENEMY), ExtrasHooks.detectEvents(0, GROUND, 0, RUN, 3, 1, false, 0, GROUND, 0, RUN, 4, 1, false, 0));
      assertEquals(bit(Extras.SFX_ITEM), ExtrasHooks.detectEvents(0, GROUND, 0, RUN, 3, 1, false, 0, GROUND, 0, RUN, 3, 2, false, 0));
      assertEquals(bit(Extras.SFX_BOOST), ExtrasHooks.detectEvents(0, GROUND, 0, RUN, 0, 0, false, 0, GROUND, 0, RUN, 0, 0, true, 0));
      assertEquals(0, ExtrasHooks.detectEvents(0, GROUND, 0, RUN, 0, 0, true, 0, GROUND, 0, RUN, 0, 0, true, 0));
   }

   @Test
   public void spinDashOnRelease() {
      assertEquals(0, events(0, GROUND, 0, 15, 0, GROUND, 0, CHARGE, 0));
      assertEquals(bit(Extras.SFX_SPIN_DASH), events(0, GROUND, 0, CHARGE, 0, GROUND, 0, SPIN, 0));
   }
}
