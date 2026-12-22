package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * The BUILD view's parts palette (the Mario Maker side): every palette entry under one of eight
 * big-icon categories, and a quick bar with the last {@link #RECENT} parts used. Works for both
 * builds (the entries come from {@link Palettes#objects()} of the current build).
 */
public final class BuildParts {
    /** The BUILD view's categories, in tab order. */
    public enum Group {
        RINGS("RINGS"),
        SPRINGS("SPRINGS"),
        ENEMIES("ENEMIES"),
        PLATFORMS("PLATFORMS"),
        HAZARDS("HAZARDS"),
        GOAL("START & GOAL"),
        SCENERY("SCENERY"),
        TOOLS("SONIC TOOLS");

        public final String title;

        Group(String title) {
            this.title = title;
        }
    }

    /** Parts kept in the quick bar. */
    public static final int RECENT = 8;

    private final List<String> recent = new ArrayList<String>();

    /** The BUILD group of a palette entry. */
    public static Group group(Palettes.ObjectEntry e) {
        return group(e.category, e.template);
    }

    static Group group(Palettes.Category c, DocObject o) {
        switch (c) {
            case RINGS: return Group.RINGS;
            case LAUNCHERS: return Group.SPRINGS;
            case ENEMIES: return Group.ENEMIES;
            case PLATFORMS: return Group.PLATFORMS;
            case HAZARDS: return Group.HAZARDS;
            case PLAYER:
            case GOAL: return Group.GOAL;
            case DECORATION: return Group.SCENERY;
            case TRIGGERS:
            default: return Group.TOOLS;
        }
    }

    /** The entries of a group, in palette order. */
    public static List<Palettes.ObjectEntry> parts(Group g) {
        List<Palettes.ObjectEntry> out = new ArrayList<Palettes.ObjectEntry>();
        for (Palettes.ObjectEntry e : Palettes.objects()) if (group(e) == g) out.add(e);
        return out;
    }

    /** The groups that have at least one part in the current build. */
    public static List<Group> groups() {
        List<Group> out = new ArrayList<Group>();
        for (Group g : Group.values()) if (!parts(g).isEmpty()) out.add(g);
        return out;
    }

    /** Puts a part at the front of the quick bar (it moves there if it is already in it). */
    public void used(Palettes.ObjectEntry e) {
        if (e == null) return;
        recent.remove(e.name);
        recent.add(0, e.name);
        while (recent.size() > RECENT) recent.remove(recent.size() - 1);
    }

    /** The quick bar, newest first (names the current build doesn't have are left out). */
    public List<Palettes.ObjectEntry> recent() {
        List<Palettes.ObjectEntry> out = new ArrayList<Palettes.ObjectEntry>();
        for (String n : recent) {
            Palettes.ObjectEntry e = entry(n);
            if (e != null) out.add(e);
        }
        return out;
    }

    /** The quick bar as one line (names joined by '|'), to keep between runs. */
    public String save() {
        StringBuilder b = new StringBuilder();
        for (String n : recent) {
            if (b.length() > 0) b.append('|');
            b.append(n);
        }
        return b.toString();
    }

    /** Reads {@link #save()}'s line back. */
    public void load(String line) {
        recent.clear();
        if (line == null || line.isEmpty()) return;
        for (String n : line.split("\\|")) if (!n.isEmpty() && !recent.contains(n) && recent.size() < RECENT) recent.add(n);
    }

    /** The palette entry with this name, or null. */
    public static Palettes.ObjectEntry entry(String name) {
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals(name)) return e;
        return null;
    }
}
