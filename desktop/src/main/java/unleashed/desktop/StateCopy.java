package unleashed.desktop;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deep copies of a running {@code AdvanceStage} for search tools (desktop only): everything in the
 * runner and the physics packages is copied (objects, lists, arrays), the stage data (the
 * converted stage, sprites, tuning, images) is shared, as nothing changes it while a stage runs.
 */
final class StateCopy {
    private final Map<Object, Object> done = new IdentityHashMap<>();
    private static final Map<Class<?>, Field[]> FIELDS = new java.util.HashMap<>();

    private StateCopy() {}

    @SuppressWarnings("unchecked")
    static <T> T of(T root) {
        return (T) new StateCopy().copy(root);
    }

    private static boolean copied(Class<?> c) {
        String n = c.getName();
        return n.startsWith("unleashed.advance.game.") || n.startsWith("unleashed.advance.physics.");
    }

    private static boolean shared(Class<?> c) {
        if (c.isEnum() || c.isSynthetic() || c.getName().contains("$$Lambda")) return true;
        if (c == unleashed.advance.physics.Tuning.class) return true;
        // the sprite art and its caches: read only while a stage runs
        if (c.getName().equals("unleashed.advance.game.Art") || c.getName().equals("unleashed.advance.game.Hud")) return true;
        return false;
    }

    private Object copy(Object o) {
        if (o == null) return null;
        Object d = done.get(o);
        if (d != null) return d;
        Class<?> c = o.getClass();
        if (c.isArray()) {
            int n = Array.getLength(o);
            Object a = Array.newInstance(c.getComponentType(), n);
            done.put(o, a);
            if (c.getComponentType().isPrimitive()) {
                System.arraycopy(o, 0, a, 0, n);
            } else {
                for (int i = 0; i < n; i++) Array.set(a, i, copy(Array.get(o, i)));
            }
            return a;
        }
        if (c == ArrayList.class) {
            List<?> src = (List<?>) o;
            ArrayList<Object> l = new ArrayList<>(src.size());
            done.put(o, l);
            for (Object e : src) l.add(copy(e));
            return l;
        }
        if (!copied(c) || shared(c)) return o;
        try {
            Object n = allocate(c);
            done.put(o, n);
            for (Field f : fields(c)) {
                Object v = f.get(o);
                if (f.getType().isPrimitive()) f.set(n, v);
                else f.set(n, copy(v));
            }
            return n;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot copy " + c, e);
        }
    }

    private static Field[] fields(Class<?> c) {
        Field[] fs = FIELDS.get(c);
        if (fs != null) return fs;
        List<Field> l = new ArrayList<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                l.add(f);
            }
        }
        fs = l.toArray(new Field[0]);
        FIELDS.put(c, fs);
        return fs;
    }

    private static sun.misc.Unsafe unsafe;

    private static Object allocate(Class<?> c) throws ReflectiveOperationException {
        if (unsafe == null) {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            unsafe = (sun.misc.Unsafe) f.get(null);
        }
        return unsafe.allocateInstance(c);
    }
}
