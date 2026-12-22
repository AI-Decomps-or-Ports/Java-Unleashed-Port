package unleashed.menus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OptionsPageTest {
    @Test
    public void theMainPageHasTheApprovedSectionsAndRows() {
        OptionsPage p = OptionsPage.main("TOUCH");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < p.count(); i++) {
            sb.append(p.kind(i) == OptionsPage.HEADER ? "[" + p.label(i) + "]" : p.label(i)).append(' ');
        }
        assertEquals("[SOUND] SOUND MUSIC EFFECTS [DISPLAY] HUD VERSION BG SCROLL SCREEN PIXELS [PLAY] STYLE RINGS DROWN TOUCH "
                + "[MENUS] MENU BG BG STAGE BG TIME BG LINE MENU FX [SAVE] RESET GAME ",
                sb.toString());
        assertEquals(OptionsPage.SOUND, p.selectedId());
        assertEquals(0, p.top());
        assertTrue(p.has(OptionsPage.TOUCH));
        assertFalse(OptionsPage.main(null).has(OptionsPage.TOUCH));
    }

    @Test
    public void quickOptionsHasOnlyWhatIsSafeMidStage() {
        OptionsPage q = OptionsPage.quick("TOUCH");
        for (int id : new int[] {OptionsPage.ART, OptionsPage.SCREEN, OptionsPage.PIXELS, OptionsPage.STYLE, OptionsPage.RESET}) {
            assertFalse(q.has(id));
        }
        for (int id : new int[] {OptionsPage.SOUND, OptionsPage.MUSIC, OptionsPage.EFFECTS, OptionsPage.HUD, OptionsPage.TOUCH}) {
            assertTrue(q.has(id));
        }
        assertFalse(OptionsPage.quick(null).has(OptionsPage.TOUCH));
    }

    @Test
    public void upAndDownSkipHeadersAndGreyedRowsAndWrap() {
        OptionsPage p = OptionsPage.main("TOUCH");
        p.setEnabled(OptionsPage.HUD, false);
        p.setEnabled(OptionsPage.ART, false);
        p.setEnabled(OptionsPage.RESET, false);
        p.setEnabled(OptionsPage.PIXELS, false);
        int[] down = {OptionsPage.MUSIC, OptionsPage.EFFECTS, OptionsPage.BG_SCROLL, OptionsPage.SCREEN, OptionsPage.STYLE, OptionsPage.RINGS,
            OptionsPage.DROWN, OptionsPage.TOUCH, OptionsPage.MENU_BG, OptionsPage.MENU_STAGE, OptionsPage.MENU_TIME,
            OptionsPage.MENU_LINE, OptionsPage.MENU_FX, OptionsPage.SOUND};
        for (int id : down) {
            assertTrue(p.move(1));
            assertEquals(id, p.selectedId());
        }
        assertTrue(p.move(-1));
        assertEquals(OptionsPage.MENU_FX, p.selectedId());
    }

    @Test
    public void aRowGreyedWhileSelectedMovesTheSelectionOn() {
        OptionsPage p = OptionsPage.main(null);
        p.select(OptionsPage.RESET);
        p.setEnabled(OptionsPage.RESET, false);
        assertEquals(OptionsPage.SOUND, p.selectedId());
        assertFalse(p.select(OptionsPage.RESET));
    }

    @Test
    public void theListScrollsToKeepTheSelectionAndItsHeaderOnScreen() {
        OptionsPage p = OptionsPage.main("TOUCH");
        assertTrue(p.moreBelow());
        assertFalse(p.moreAbove());
        // SOUND, MUSIC, EFFECTS, DISPLAY, HUD, VERSION, SCREEN fit at the top (PIXELS is just below)
        assertEquals(8, p.end());
        p.select(OptionsPage.RESET);
        assertTrue(p.moreAbove());
        assertFalse(p.moreBelow());
        assertTrue(p.top() > 0 && p.selected() < p.end());
        assertEquals("SAVE", p.label(p.selected() - 1));
        assertTrue(p.selected() - 1 >= p.top());
        // wrapping to the first row shows the list from its start again
        p.move(1);
        assertEquals(OptionsPage.SOUND, p.selectedId());
        assertEquals(0, p.top());
        // and up from the first row goes to the last, scrolled to the end
        p.move(-1);
        assertEquals(OptionsPage.RESET, p.selectedId());
        assertFalse(p.moreBelow());
    }

    @Test
    public void everyVisibleEntryFitsBetweenTheArrows() {
        OptionsPage p = OptionsPage.main("TOUCH");
        for (int step = 0; step < 20; step++) {
            int h = p.moreAbove() ? MenuStyle.SCROLLED_GAP : 0;
            for (int i = p.top(); i < p.end(); i++) {
                h += p.height(i);
            }
            assertTrue("height " + h, h <= MenuStyle.OPTIONS_BOTTOM - MenuStyle.OPTIONS_TOP);
            assertTrue(p.selected() >= p.top() && p.selected() < p.end());
            p.move(1);
        }
    }
}
