package emberbridge.bridge;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import sun.misc.Unsafe;

/** Forge 2864 discovers holders by their static final modifiers before registry injection. */
public final class HolderFields {
    private static final Unsafe MEMORY = memory();

    private static Unsafe memory() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    static void clearClassCache(Class<?> type, String name) throws NoSuchFieldException {
        long offset = MEMORY.objectFieldOffset(Class.class.getDeclaredField(name));
        MEMORY.putObjectVolatile(type, offset, null);
    }

    public static Field makeWritable(Field field) {
        field.setAccessible(true);
        return field;
    }

    public static void setField(Field field, Object owner, Object value) throws IllegalAccessException {
        field.setAccessible(true);
        if (!Modifier.isStatic(field.getModifiers()) || !Modifier.isFinal(field.getModifiers())) {
            field.set(owner, value);
            return;
        }
        // Field.set initializes the declaring class. A raw write before <clinit>
        // would later be overwritten by a mod's static initializer.
        Class<?> declaring = field.getDeclaringClass();
        try {
            Class.forName(declaring.getName(), true, declaring.getClassLoader());
        } catch (ClassNotFoundException missing) {
            throw new IllegalStateException(missing);
        }
        Object checked = field.getType().cast(value);
        Object base = MEMORY.staticFieldBase(field);
        MEMORY.putObjectVolatile(base, MEMORY.staticFieldOffset(field), checked);
    }
}
