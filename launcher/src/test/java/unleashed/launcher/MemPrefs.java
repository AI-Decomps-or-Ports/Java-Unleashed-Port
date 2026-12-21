package unleashed.launcher;

import java.util.HashMap;
import java.util.Map;

/** Prefs in memory. */
final class MemPrefs implements Prefs {
    final Map<String, String> m = new HashMap<String, String>();

    private static String k(String f, String k) { return f + "/" + k; }
    @Override public String getString(String f, String k, String d) { String v = m.get(k(f, k)); return v == null ? d : v; }
    @Override public int getInt(String f, String k, int d) { String v = m.get(k(f, k)); return v == null ? d : Integer.parseInt(v); }
    @Override public boolean getBoolean(String f, String k, boolean d) { String v = m.get(k(f, k)); return v == null ? d : Boolean.parseBoolean(v); }
    @Override public boolean contains(String f, String k) { return m.containsKey(k(f, k)); }
    @Override public boolean putString(String f, String k, String v) { m.put(k(f, k), v); return true; }
    @Override public boolean putInt(String f, String k, int v) { m.put(k(f, k), String.valueOf(v)); return true; }
    @Override public boolean putBoolean(String f, String k, boolean v) { m.put(k(f, k), String.valueOf(v)); return true; }
    @Override public boolean remove(String f, String k) { m.remove(k(f, k)); return true; }
}
