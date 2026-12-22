package unleashed.advance.game;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;

/**
 * The original game's graphics the runner draws with, read at run time from the player's own
 * files: Sonic and the stage objects (sprite pack "/7", entry = record kind), the HUD (pack "/5"
 * entry 2) and the font (pack "/2" entries 0 and 1, as Game's boot load reads them).
 */
final class Art {
    /** Sprite pack "/7" entry of Sonic (the player record's kind 0). */
    static final int SONIC = 0;

    private final Pack objects;
    private final Map<Integer, OriginalSprite> cache = new HashMap<Integer, OriginalSprite>();
    final OriginalSprite hud;
    final OriginalSprite font;

    Art() throws IOException {
        objects = Pack.open("/7");
        // The HUD and its font: the 176x220 game's (the runner's HUD is laid out for its sprite), also on a
        // 240x320 stage when those files are here too (the editor's test-play); else that build's own font
        // (two fonts in entries 0 and 1, the charmap in entry 2) and no HUD sprite (Hud draws the numbers only)
        unleashed.advance.stage.GameVariant classic = unleashed.advance.stage.GameVariant.CLASSIC;
        boolean own = unleashed.advance.stage.GameVariant.current() == classic;
        boolean haveClassic = own || unleashed.advance.stage.GameData.available(classic);
        Pack hp = haveClassic ? Pack.open("/5", own ? null : classic) : null;
        hud = hp != null ? OriginalSprite.load(hp.entry(2), 1) : null;
        Pack fp = haveClassic ? Pack.open("/2", own ? null : classic) : Pack.open("/2");
        // the game builds palettes 0, 1 and 2 of the font (mask 7): white, yellow, ...
        font = OriginalSprite.loadFont(fp.entry(0), fp.entry(haveClassic ? 1 : 2), 7 | 16);
    }

    /** The sprite of record kind {@code kind} (palette 0), or null if it has none. */
    OriginalSprite sprite(int kind) {
        Integer k = kind;
        if (cache.containsKey(k)) {
            return cache.get(k);
        }
        OriginalSprite s = null;
        if (kind >= 0 && kind < objects.size()) {
            byte[] data = objects.entry(kind);
            if (data.length > 0) {
                try {
                    s = OriginalSprite.load(data, 1);
                    s.setPalette(0);
                } catch (RuntimeException e) {
                    s = null;
                }
            }
        }
        cache.put(k, s);
        return s;
    }

    /** Number of animations of a sprite (cached; 0 if none). */
    int animCount(int kind) {
        Integer k = 1000 + kind;
        Integer n = counts.get(k);
        if (n == null) {
            OriginalSprite s = sprite(kind);
            n = s == null ? 0 : s.animCount();
            counts.put(k, n);
        }
        return n;
    }

    private final Map<Integer, Integer> counts = new HashMap<Integer, Integer>();
}
