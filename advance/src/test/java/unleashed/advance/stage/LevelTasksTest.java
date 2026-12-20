package unleashed.advance.stage;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

/** The task reader on a hand-made script (no game data). */
public class LevelTasksTest {
    @Test
    public void readsDialogLinesAndSkipsEverythingElse() {
        byte[] task0 = {
            43, 0, 1,                    // event: block input
            11, 10, 0, 20, 0, 5,         // camera move
            21, 1, 0, 3, 0, 0, 0, 0, 2,  // sprite new
            43, 24, 7, 43, 26, (byte) 220, // Sonic says text 7, wait 220
            99,                          // unknown opcode: logged, read on
            43, 31, 8, 43, 26, 30,       // Chip says text 8, wait 30
            43, 27, 0,                   // dialog end
        };
        byte[] task1 = {42, 5};
        byte[] b = new byte[1 + 2 + task0.length + 2 + task1.length];
        int at = 1;
        b[at++] = (byte) task0.length; b[at++] = 0;
        System.arraycopy(task0, 0, b, at, task0.length); at += task0.length;
        b[at++] = (byte) task1.length; b[at++] = 0;
        System.arraycopy(task1, 0, b, at, task1.length);
        List<List<LevelTasks.Line>> t = LevelTasks.parse(b);
        assertEquals(2, t.size());
        assertEquals(2, t.get(0).size());
        assertEquals(LevelTasks.SONIC, t.get(0).get(0).speaker);
        assertEquals(7, t.get(0).get(0).textId);
        assertEquals(220, t.get(0).get(0).waitTicks);
        assertEquals(LevelTasks.CHIP, t.get(0).get(1).speaker);
        assertEquals(30, t.get(0).get(1).waitTicks);
        assertEquals(0, t.get(1).size());
    }
}
