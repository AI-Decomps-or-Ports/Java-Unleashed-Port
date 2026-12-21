package unleashed.hdart;

/**
 * One area's mapping table (characters and effects; objects, enemies, bosses and backgrounds; HUD,
 * menus, title and fonts). Each area lives in its own file so the areas can be worked on apart.
 */
public interface AreaMap {
    /**
     * The binding for Classic sprite {@code entry} of v1.2.9 pack {@code pack} ("2", "5", "7",
     * "8".."10"), or null if this area doesn't own it (or it stays Classic).
     */
    Binding bind(String pack, int entry);
}
