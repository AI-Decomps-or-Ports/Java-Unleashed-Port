package unleashed.menus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** The test-play's way back to the editor: RETURN TO EDITOR in the pause menu and the notice at the start. */
public class TestPlayMenuTest {
    /** Game's pauseMenuTextIds: RESUME, RESTART, SOUND OFF, HELP, MAIN MENU, EXIT. */
    private static final int[] PAUSE = {92, 93, 223, 73, 68, 77};
    private static final int MAIN_MENU = 68;

    @After
    public void reset() {
        TestPlayMenu.reset();
    }

    @Test
    public void outsideATestPlayThePauseMenuIsTheOriginals() {
        assertSame("the game's own rows, untouched", PAUSE, TestPlayMenu.pauseItems(PAUSE, MAIN_MENU, false));
        assertArrayEquals(new int[] {92, 93, 223, 73, 68, 77}, PAUSE);
    }

    @Test
    public void aTestPlayHasReturnToEditorInPlaceOfMainMenu() {
        int[] items = TestPlayMenu.pauseItems(PAUSE, MAIN_MENU, true);
        assertArrayEquals("same rows and places (SOUND is found by its place), MAIN MENU replaced",
                new int[] {92, 93, 223, 73, TestPlayMenu.RETURN_TO_EDITOR, 77}, items);
        assertArrayEquals("the game's own array is never changed", new int[] {92, 93, 223, 73, 68, 77}, PAUSE);
        assertSame("made once, not every time the pause menu opens", items, TestPlayMenu.pauseItems(PAUSE, MAIN_MENU, true));
        assertTrue("in the first five rows: shown when the menu opens", indexOf(items, TestPlayMenu.RETURN_TO_EDITOR) < 5);
        assertEquals("kept whole by Game's MENU_TEXT_ID_MASK", TestPlayMenu.RETURN_TO_EDITOR, TestPlayMenu.RETURN_TO_EDITOR & 0x0FFFFFFF);
    }

    @Test
    public void itsTextIsThePortsOwnAndNoGameTextChanges() {
        assertEquals("RETURN TO EDITOR", TestPlayMenu.text(TestPlayMenu.RETURN_TO_EDITOR));
        for (int id = 0; id < 4096; id++) assertNull("game text " + id + " is the game's", TestPlayMenu.text(id));
    }

    @Test
    public void theNoticeShowsAtTheStartOfATestPlayOnce() {
        assertFalse("never outside a test-play", TestPlayMenu.hintShown(false, 0));
        assertTrue(TestPlayMenu.hintShown(true, 0));
        assertTrue(TestPlayMenu.hintShown(true, 2000));
        assertFalse("blinks before it goes", TestPlayMenu.hintShown(true, TestPlayMenu.HINT_MS - 700));
        assertTrue(TestPlayMenu.hintShown(true, TestPlayMenu.HINT_MS - 800));
        assertFalse("gone after HINT_MS", TestPlayMenu.hintShown(true, TestPlayMenu.HINT_MS));
        assertFalse("a restart (level time from 0 again) doesn't bring it back", TestPlayMenu.hintShown(true, 0));
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }
}
