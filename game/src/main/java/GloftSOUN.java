import javax.microedition.lcdui.Display;
import javax.microedition.midlet.MIDlet;

/**
 * The MIDlet: the entry point the phone starts. It keeps its original name because the jar's
 * manifest names it as the class to launch ({@code MIDlet-1: SonicUnleashed, /icon.png, GloftSOUN}).
 *
 * <p>All it does is create the {@link Game} (which is also the screen) on first start, resume
 * it when the phone brings the game back, and forward pause and quit requests. A port replaces
 * this class with its platform's app entry point and makes the same three calls.
 */
public final class GloftSOUN extends MIDlet {
   /** The game; created on the first {@link #startApp()}. */
   private static Game game = null;
   /** The running MIDlet, for code that needs it (for example {@code Display.getDisplay}). */
   public static GloftSOUN instance;

   public GloftSOUN() {
      instance = this;
   }

   /**
    * Called by the phone on launch and whenever the game returns to the foreground: creates
    * the game and starts its loop the first time, then resumes it.
    */
   public final void startApp() {
      if (game == null) {
         (game = new Game(this, Display.getDisplay(this))).startGameLoop();
      }

      game.resume();
   }

   /** Called when the phone interrupts the game (a call, for example): pauses the game loop. */
   public final void pauseApp() {
      GameLib.pause();
   }

   /**
    * Called when the phone closes the game: asks the game loop to stop. The loop then releases
    * its resources and calls {@code notifyDestroyed()}.
    *
    * @param unconditional whether the phone insists on closing (not used)
    */
   public final void destroyApp(boolean unconditional) {
      if (game != null) {
         GameLib.requestExit();
      }
   }
}
