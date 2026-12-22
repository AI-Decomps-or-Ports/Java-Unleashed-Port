import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.After;
import org.junit.Test;

/**
 * The item box's timed protection (Actor REWARD_TIMED_PROTECTION, player params[25] = 200 updates): a
 * patrolling enemy (65542) met while it lasts is hit itself and the player loses no rings and is not hurt.
 * That is all it does, in the original game and in the 240x320 build (its n.a(e, int): b[25] > 0 and the
 * source an enemy, 65542 or 67, hits the source and returns; every other hurt goes on), so a hazard
 * still hurts. No game files needed: the actors are made bare (no sprites).
 */
public class TimedProtectionTest {
   private static final int TYPE_ENEMY = 65542;
   private static final int TYPE_TOUCH_HAZARD = 54;
   private static final int P_RINGS = 13, P_HURT_COOLDOWN = 17, P_TIMED_PROTECTION = 25;
   private static final int STATE_HURT = 19;
   private static final int ENEMY_PARAMS = 30;

   private static Player player(int protection) {
      Player p = new Player();
      p.type = 196608; // TYPE_PLAYER
      p.params = new int[31];
      p.params[P_RINGS] = 10;
      p.params[P_TIMED_PROTECTION] = protection;
      Actor.player = p;
      return p;
   }

   private static Actor enemy() {
      Actor e = new Actor();
      e.type = TYPE_ENEMY;
      e.params = new int[ENEMY_PARAMS];
      return e;
   }

   @After
   public void tearDown() {
      Actor.player = null;
   }

   @Test
   public void anEnemyMetDuringTheProtectionIsHitAndThePlayerIsNot() {
      Player p = player(150);
      Actor e = enemy();
      e.params[18] = 1;
      try {
         p.onActorInteraction(e, 0);
      } catch (NullPointerException ignored) {
         // the bare enemy has no sprite for its hit animation; its hit has been taken by then
      }
      assertEquals("no rings lost", 10, p.params[P_RINGS]);
      assertEquals("no hurt cooldown", 0, p.params[P_HURT_COOLDOWN]);
      assertNotEquals("not hurt", STATE_HURT, p.state);
      assertEquals("the enemy takes the hit (its hits left go to 0)", 0, e.params[18]);
   }

   @Test
   public void withoutTheProtectionTheSameEnemyHurts() {
      Player p = player(0);
      Actor e = enemy();
      e.params[18] = 1;
      try {
         p.onActorInteraction(e, 0);
      } catch (RuntimeException ignored) {
         // the ring scatter needs a running level; the hurt has begun by then
      }
      assertNotEquals("the hurt starts (cooldown set)", 0, p.params[P_HURT_COOLDOWN]);
      assertEquals("the enemy is untouched", 1, e.params[18]);
   }

   @Test
   public void aHazardStillHurtsDuringTheProtection() {
      Player p = player(150);
      Actor spikes = new Actor();
      spikes.type = TYPE_TOUCH_HAZARD;
      spikes.params = new int[ENEMY_PARAMS];
      try {
         p.onActorInteraction(spikes, 0);
      } catch (RuntimeException ignored) {
         // as above
      }
      assertNotEquals("the hurt starts (cooldown set)", 0, p.params[P_HURT_COOLDOWN]);
   }
}
