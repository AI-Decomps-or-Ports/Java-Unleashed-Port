package unleashed.menus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.After;
import org.junit.Test;
import unleashed.port.MenuLook;

/** MENU BACKGROUND and MENU EFFECTS' switches: the original look by default, set from the stored names. */
public class MenuLookTest {
    @After
    public void tearDown() {
        MenuLook.reset();
    }

    @Test
    public void defaultsAreTheOriginalMenus() {
        MenuLook.reset();
        assertEquals(MenuLook.ORIGINAL, MenuLook.background);
        assertEquals(MenuLook.OFF, MenuLook.effects);
        assertEquals(MenuLook.CYCLE, MenuLook.stage);
        assertEquals("DAY when STAGE is first picked", MenuLook.DAY, MenuLook.stageStyle);
        assertTrue(MenuLook.isDefault());
        MenuLook.set("nonsense", null, "also nonsense", null, "");
        assertTrue("unknown names: the defaults", MenuLook.isDefault());
    }

    @Test
    public void storedNamesSetTheSwitches() {
        MenuLook.set("stage", "spagonia", "split", "straight", "blue_mosaic");
        assertEquals(MenuLook.STAGE, MenuLook.background);
        assertEquals(MenuLook.SPAGONIA, MenuLook.stage);
        assertEquals(MenuLook.SPLIT, MenuLook.stageStyle);
        assertEquals(MenuLook.STRAIGHT, MenuLook.splitLine);
        assertEquals(MenuLook.BLUE_MOSAIC, MenuLook.effects);
        MenuLook.reset();
        MenuLook.configure("background=day_night,split=straight,effects=pattern,pick=7");
        assertEquals(MenuLook.DAY_NIGHT, MenuLook.background);
        assertEquals(MenuLook.STRAIGHT, MenuLook.splitLine);
        assertEquals(MenuLook.PATTERN, MenuLook.effects);
        assertEquals(7, MenuLook.cyclePick);
    }

    @Test
    public void cyclePicksAgainEachTimeTheGameStarts() {
        Set<Integer> picks = new HashSet<Integer>();
        for (int i = 0; i < 20; i++) {
            MenuLook.set("stage", "cycle", null, null, null);
            picks.add(MenuLook.cyclePick % 3);
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        assertTrue("more than one stage over 20 starts: " + picks, picks.size() > 1);
    }
}
