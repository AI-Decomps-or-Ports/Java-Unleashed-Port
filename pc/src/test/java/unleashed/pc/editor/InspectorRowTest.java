package unleashed.pc.editor;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The inspector's FLIP / DELETE / PLAY HERE row: hidden with nothing selected. */
public class InspectorRowTest {
    @Test
    public void nothingSelectedHidesTheRow() {
        assertFalse(InspectorRow.row(0, false, false));
        assertFalse(InspectorRow.partButtons(0, false));
        assertFalse(InspectorRow.delete(0, false, false));
    }

    @Test
    public void onePartShowsAllThree() {
        assertTrue(InspectorRow.row(1, true, false));
        assertTrue(InspectorRow.partButtons(1, true));
        assertTrue(InspectorRow.delete(1, true, false));
        assertTrue("a part selected alone (not picked)", InspectorRow.partButtons(0, true));
    }

    @Test
    public void severalPartsOrABoxDeleteOnly() {
        assertTrue(InspectorRow.delete(3, true, false));
        assertFalse("FLIP and PLAY HERE act on one part", InspectorRow.partButtons(3, true));
        assertTrue(InspectorRow.delete(0, false, true));
        assertFalse(InspectorRow.partButtons(0, false));
        assertTrue(InspectorRow.row(0, false, true));
    }
}
