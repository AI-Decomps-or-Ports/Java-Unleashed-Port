/**
 * Shared constant tables. In the retail game this interface holds only two small arrays of
 * screen positions; {@link Game} implements it to use them without a prefix.
 */
interface Constants {
   /** Y position (pixels) of the heading text 52 on the settings menu ({@code Game.drawSettingsMenu}). */
   int[] soundOptionLabelYPositions = new int[]{40};
   /** Y positions (pixels) of the two option lines on the settings menu ({@code Game.drawSettingsMenu}). */
   int[] settingsOptionYPositions = new int[]{65, 170};
}
