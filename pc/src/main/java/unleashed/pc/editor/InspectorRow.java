package unleashed.pc.editor;

/**
 * Which of the inspector's part buttons show (FLIP / FACE LEFT, DELETE, PLAY HERE): none with nothing
 * selected (the inspector then shows the stage at a glance), DELETE alone for a box or several parts, all
 * three for one part.
 */
final class InspectorRow {
    private InspectorRow() {}

    /** FLIP and PLAY HERE: one part in the inspector. */
    static boolean partButtons(int partsPicked, boolean onePartShown) {
        return onePartShown && partsPicked < 2;
    }

    /** DELETE: something to delete (a part, several, or a box of tiles). */
    static boolean delete(int partsPicked, boolean onePartShown, boolean box) {
        return onePartShown || partsPicked > 0 || box;
    }

    /** The row at all: any of its buttons. */
    static boolean row(int partsPicked, boolean onePartShown, boolean box) {
        return delete(partsPicked, onePartShown, box);
    }
}
