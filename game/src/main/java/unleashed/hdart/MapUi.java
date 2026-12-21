package unleashed.hdart;

/**
 * AREA (c): HUD, menus, title, splash, fonts and portraits (packs 5 and 2, and 7/22 trick buttons).
 *
 * <p>No blur (owner): screen art is drawn at its own pixel size like the rest (scale 4/5 = 1:1 on
 * the MOBILE JAVA 5/4 screen; nearest-neighbour 4/5 on a plain screen). v1.2.5 lays it out for a
 * 240x320 screen, but the v1.2.9 code still places everything (text, clips, meters), so each piece
 * is lined up with the Classic piece it stands for (Binding.align: centres, or the edge the layout
 * hangs from). Pieces wider than the game's screen (the full-width bars, the title picture) are
 * centred and their sides cut off. Pieces whose v1.2.5 layout differs from the v1.2.9 code's (the HUD
 * bars, the scroll arrows) stay Classic; the 240x320 HUD as a whole is the HUD setting (MobileHud).
 * See docs/ART.md.
 */
final class MapUi implements AreaMap {
    private static final int C = Binding.CLASSIC;

    @Override
    public Binding bind(String pack, int entry) {
        if ("5".equals(pack)) {
            switch (entry) {
                case 0: // splash logos (Gameloft, SEGA): same two frames, centred by the v1.2.9 code
                    return Binding.to("5", 0).framesByIndex().alignFrames(Binding.ALIGN_CENTER);
                case 1: return title();
                case 2: return hud();
                case 3: return menus();
                default:
                    return null;
            }
        }
        if ("2".equals(pack)) {
            // The font stays Classic. v1.2.5's main font (2/0) has the same glyph set, frame numbers
            // and 7 palettes, but its advances are 10 px for capitals (v1.2.9: 6): 7.3 px at 11/15,
            // so every v1.2.9 layout (which keeps v1.2.9's advances) would overlap; scaled to fit
            // (3/5) it is unreadable. Its second font (2/1) fits (7 px, 5.6 at 4/5) but has only 5
            // palettes, none yellow, red or outlined grey, and its 1-pixel strokes break when
            // scaled down (O and N lose columns). Measured and shown in docs/ART.md.
            return null;
        }
        if ("7".equals(pack) && entry == 22) {
            // Trick / QTE buttons, the digits of the score board, HOLD and HIT: same 41 anims and
            // roles; world art, drawn like the other gameplay sprites.
            return Binding.to("7", 22).note("trick buttons: anims by number");
        }
        return null;
    }

    /**
     * 5/1 title. v1.2.9: anim 0 = the picture with the logo (frame 1), anim 1 = without (frame 0),
     * anim 2 = the logo alone. v1.2.5 has the same three anims (frames 4, 5, 6: a new painted
     * 240x320 picture, 176x235 at 11/15, so 7 rows go off the top and bottom of the 220-row screen).
     * Its frames 0-3 (two 240x180 pictures, each with and without the logo) are never asked for
     * by the v1.2.9 code.
     */
    private static Binding title() {
        return Binding.to("5", 1)
                .frames(5, 4, 6)
                .alignAll(Binding.ALIGN_CENTER).alignFrames(Binding.ALIGN_CENTER)
                // F-ART4: the 240x320 picture is taller than the screen: the logo keeps a margin at the
                // top (moved down 11), and its bottom line, "(c) 2009 Gameloft", is drawn again at the
                // screen's bottom, as on the original and in Classic
                .animOffset(0, 0, 11).animOffset(1, 0, 4)
                .bottomStrip(0, 309, 320)
                .note("title: new painted picture and logo");
    }

    /**
     * 5/2 HUD. The v1.2.9 HUD is two full-width bars (lives and timer on top, rings, speed and boost
     * meters below) whose numbers, erase rectangles and meter clips are placed by the game code at
     * fixed pixels. The v1.2.5 HUD is a different layout (compact pieces in the left corners, other
     * meter shapes), so those bars stay Classic. The countdown gauge (anims 3 and 4: frame and fill,
     * clipped from x 0) has a same-sized v1.2.5 counterpart (anims 6 and 7, the fill animated).
     */
    private static Binding hud() {
        int[] anims = new int[19];
        java.util.Arrays.fill(anims, C);
        anims[3] = 6;
        anims[4] = 7;
        return Binding.to("5", 2).anims(anims).noFrames()
                .align(3, Binding.ALIGN_LEFT | Binding.ALIGN_VCENTER).align(4, Binding.ALIGN_LEFT | Binding.ALIGN_VCENTER)
                .note("HUD: countdown gauge only");
    }

    /**
     * 5/3 menu bars, boxes and buttons: the same 23 anims in the same roles (bars, soft-key tabs,
     * buttons selected / normal / disabled, the slider, the panel lines, the small and wide
     * buttons). v1.2.5 hangs them at 240x320 positions, so each anim is moved to the Classic box:
     * top bars by their top edge, bottom bars by their bottom edge, the rest by their centre.
     */
    private static Binding menus() {
        return Binding.to("5", 3)
                .alignAll(Binding.ALIGN_CENTER)                        // buttons, boxes, panel lines
                .align(0, Binding.ALIGN_TOP | Binding.ALIGN_HCENTER)      // title bar
                .align(1, Binding.ALIGN_BOTTOM | Binding.ALIGN_HCENTER)   // bottom bar (the screen's bottom)
                .align(2, Binding.ALIGN_TOP | Binding.ALIGN_HCENTER)      // panel top bar
                .align(3, Binding.ALIGN_BOTTOM | Binding.ALIGN_HCENTER)   // panel bottom bar
                .align(4, Binding.ALIGN_LEFT | Binding.ALIGN_BOTTOM)   // soft-key tab, bottom left
                .align(5, Binding.ALIGN_RIGHT | Binding.ALIGN_BOTTOM)  // soft-key tab, bottom right
                .align(18, Binding.ALIGN_TOP | Binding.ALIGN_HCENTER)     // top bar
                .note("menus: anims by number, moved to the Classic boxes");
    }
}
