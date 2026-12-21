import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The stage order with "skip night stages" (docs/EXTRAS.md). */
public class ExtrasHooksTest {
   /** Game.stageTypeFlags: tileset in the low byte, 256 = Werehog (night), 512 = boss. */
   private static final int[] STAGES = {0, 256, 1, 1, 512 | 1, 2, 256 | 2, 512 | 2};
   private static final int NIGHT = 256;

   @Test
   public void dayStagesStay() {
      for (int level : new int[] {0, 2, 3, 4, 5, 7}) {
         assertEquals(level, ExtrasHooks.firstDayStageFrom(level, STAGES, NIGHT));
      }
   }

   @Test
   public void nightStagesGoToTheNextDayStage() {
      assertEquals(2, ExtrasHooks.firstDayStageFrom(1, STAGES, NIGHT)); // Chun-Nan night -> Apotos act 1
      assertEquals(7, ExtrasHooks.firstDayStageFrom(6, STAGES, NIGHT)); // Spagonia night -> final boss
   }

   @Test
   public void storyOrderWithoutNightStages() {
      // what story mode plays, from a new game, with the option on
      StringBuilder order = new StringBuilder();
      for (int level = ExtrasHooks.firstDayStageFrom(0, STAGES, NIGHT); ; level = ExtrasHooks.firstDayStageFrom(level + 1, STAGES, NIGHT)) {
         order.append(level);
         if (level == STAGES.length - 1) {
            break;
         }
      }
      assertEquals("023457", order.toString());
   }

   @Test
   public void aNightStageAtTheEndCannotBeSkipped() {
      int[] stages = {0, 256, 256};
      assertEquals(2, ExtrasHooks.firstDayStageFrom(1, stages, NIGHT));
   }
}
