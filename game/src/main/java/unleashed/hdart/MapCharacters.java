package unleashed.hdart;

/**
 * AREA (a): player characters and their effects (boost, homing), Classic pack 7.
 * Only this file changes for this area (plus the boost aura hooks in Player.drawActor and
 * AdvanceStage, which call {@link HdArt#boostAura}).
 *
 * <p>Checked side by side on the extracted frames of both builds (desktop hd-art):
 * <ul>
 * <li>7/0 Sonic: 171 animations (v1.2.9) / 173 (v1.2.5) in the same order, so by number. v1.2.5 often
 * has more frames, and for some states it has its own art where v1.2.9 shows the ball: 7-9 (spin
 * dash, falling pose), 69-77 (the path-flag-512 state, rolling along grind segments such as the vines:
 * v1.2.5 shows a grind pose with sparks at the feet), 82-133 (turned
 * poses). Where v1.2.5 has an empty frame (134-159, 162-164) the Classic ball is drawn; where the
 * Classic frame is empty (165-170) nothing is drawn. 43-51 (spin on slopes) and 80 (death) are lined
 * up with the Classic frame (Binding.align).</li>
 * <li>7/19 the Werehog: 252 = 252, by number (it has 279 modules: v1.2.5 stores module numbers
 * above 255 in the frame flags, which Sprite.paintFrameModule now reads). Death (80) and the hanging
 * pose (175) are lined up with the Classic frame. 190-196, 199-201, 228 reach further forward in
 * v1.2.5 (feet on the same line); 239-240 sit 14 px lower: to check in play.</li>
 * <li>7/17 the Werehog's claw swipes: 11 / 8; 8-10 (tiny effects) stay Classic.</li>
 * <li>7/13 shield bubble, 7/35 lock-on reticles (v1.2.5's lock-on turns red), 7/41: by number.</li>
 * <li>7/2 BOOST AURA: only in v1.2.5. One animation per Sonic animation (161): the run, dash, slope
 * and boost ones have the blue blast. Drawn behind Sonic while boosting, in place of the Classic
 * lightning streak (7/3; v1.2.5's 7/3 draws nothing while boosting).</li>
 * </ul>
 */
final class MapCharacters implements AreaMap {
    /** v1.2.5's boost aura (7/2), one animation per Sonic animation. */
    private static final Binding AURA = HdArt.keep(Binding.to("7", 2).note("boost aura, only in 240x320"));

    /** v1.2.5's protection sparkles (7/40), one animation per Sonic animation; drawn on its 240x320 stages only. */
    private static final Binding SPARKLE = HdArt.keep(Binding.to("7", 40).note("protection sparkles, only in 240x320"));

    /** See {@link HdArt#sparkleFrames}. */
    static int sparkleFrames(int sonicAnim) {
        SpriteView h = SPARKLE.hd();
        return h == null || sonicAnim < 0 || sonicAnim >= h.animCount() ? 0 : h.aframeCount(sonicAnim);
    }

    /** See {@link HdArt#sparkle}. */
    static boolean paintSparkle(javax.microedition.lcdui.Graphics g, int sonicAnim, int aframe, int x, int y, int flip) {
        // that build takes the frame by its place in the sprite's list of animation frames (the animation's first
        // plus the frame): one past the animation's last is the next animation's first (Sonic's run has 4 to 10
        // frames, its sparkle animation 3)
        SpriteView h = SPARKLE.hd();
        if (h == null) {
            return false;
        }
        while (sonicAnim >= 0 && sonicAnim + 1 < h.animCount() && aframe >= h.aframeCount(sonicAnim)) {
            aframe -= h.aframeCount(sonicAnim);
            sonicAnim++;
        }
        return SPARKLE.paintHd(g, sonicAnim, aframe, x, y, flip & 3, 0);
    }

    /** See {@link HdArt#boostAura}. */
    static boolean paintBoostAura(javax.microedition.lcdui.Graphics g, int sonicAnim, int tick, int x, int y, int flip) {
        SpriteView h = AURA.hd();
        if (h == null || sonicAnim < 0 || sonicAnim >= h.animCount()) {
            return false;
        }
        // the aura goes round Sonic where he is drawn: Sonic's v1.2.5 frames are moved to line up with
        // the Classic ones (F-ART7), so the aura moves the same way (it sat high above him otherwise)
        Binding sonic = HdArt.binding("7", 0);
        int[] shift = sonic != null ? sonic.shiftOf(sonicAnim) : new int[] {0, 0};
        return AURA.paintHd(g, sonicAnim, tick, x, y, flip, 0, shift[0], shift[1]);
    }

    @Override
    public Binding bind(String pack, int entry) {
        if (!"7".equals(pack)) {
            return null;
        }
        switch (entry) {
            case 0: {
                Binding b = Binding.to("7", 0)
                        // F-ART3: walk, run, dash and their slope variants play all of v1.2.5's frames at
                        // its own pace (Classic shows 2 of 4 frames; stretched, v1.2.5's 10 looked rushed)
                        .ownTime(2, 3, 4).ownTimeRange(16, 42)
                        // the spin ball on slopes (43-51) and the death fall (80): v1.2.5 draws them
                        // from another anchor; lined up with the Classic frame so they don't jump
                        .align(80, Binding.ALIGN_CENTER)
                        .note("Sonic: by number");
                b.align(6, Binding.ALIGN_CENTER).align(8, Binding.ALIGN_CENTER).align(9, Binding.ALIGN_CENTER); // the ball in the air
                for (int a = 43; a <= 51; a++) {
                    b.align(a, Binding.ALIGN_CENTER);
                }
                // F-ART7: standing, walking, running and on slopes the feet stay where Classic's are
                // (v1.2.5's own offsets sat 2 px high on flat ground and 3-10 px off on slopes)
                for (int a = 0; a <= 42; a++) {
                    if (a != 6 && a != 8 && a != 9) { // 6, 8, 9: the ball in the air
                        b.align(a, Binding.ALIGN_FEET);
                    }
                }
                // springs (52-59) and boost rings (62-67): airborne, lined up by the body's centre
                for (int a = 52; a <= 67; a++) {
                    if (a < 60 || a > 61) {
                        b.align(a, Binding.ALIGN_CENTER);
                    }
                }
                // F-ART9: on a sloped grind segment (vines: 70-77) Classic shows the ball; v1.2.5 has its
                // grind pose there only on flat ones (69, kept) and the ball on steep ones: the ball
                for (int a = 70; a <= 77; a++) {
                    b.anim(a, a - 26).align(a, Binding.ALIGN_CENTER);
                }
                return b;
            }
            case 19:
                // death (80) and the hanging pose (175) are drawn from another anchor in v1.2.5: lined up;
                // 239-240 (hanging from a bar) by the top; walk and run on v1.2.5's own clock
                return Binding.to("7", 19).align(80, Binding.ALIGN_CENTER).align(175, Binding.ALIGN_CENTER)
                        .align(239, Binding.ALIGN_TOP | Binding.ALIGN_HCENTER).align(240, Binding.ALIGN_TOP | Binding.ALIGN_HCENTER)
                        .ownTime(2, 3)
                        .note("Werehog: by number");
            case 17:
                return Binding.to("7", 17).note("Werehog claws: 0-7 by number, 8-10 Classic");
            case 13: // shield bubble
            case 35: // lock-on reticles
            case 41:
                return Binding.to("7", entry);
            default:
                return null; // 7/3 (lightning streak): Classic; the aura replaces it while boosting
        }
    }
}
