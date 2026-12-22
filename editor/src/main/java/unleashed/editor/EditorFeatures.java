package unleashed.editor;

/**
 * The editor's one switch for its Unleashed Advance 2 side. The Java port's editor edits the Java
 * port's own stages; everything made for Advance 2 (the .uastage file and its menus, the Redux / SA2
 * export words and budget checks, the layer-switch part the Java game has no record for, the quick
 * test-play on the Advance gameplay runner) stays in the code but is not shown while this is false.
 * Off in every build; a developer can turn it on with {@code -Dunleashed.editor.advance=true}.
 */
public final class EditorFeatures {
    private EditorFeatures() {}

    /** True: the editor also shows its Advance 2 side. False (default): the Java port's side only. */
    public static final boolean ADVANCE = Boolean.getBoolean("unleashed.editor.advance");
}
