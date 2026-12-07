package emberbridge.bridge;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.List;

public final class StateTables {
    private static final ClassValue<Field> TABLE = new ClassValue<>() {
        protected Field computeValue(Class<?> state) {
            try {
                Field field = state.getDeclaredField("field_177238_c");
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) { throw new IllegalStateException(e); }
        }
    };

    private static final ClassValue<MethodHandle> COMPACT = new ClassValue<>() {
        protected MethodHandle computeValue(Class<?> table) {
            try (InputStream in = StateTables.class.getResourceAsStream("/emberbridge/templates/state-table.bin")) {
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(table, MethodHandles.lookup());
                synchronized (table) {
                    Class<?> impl;
                    try { impl = lookup.findClass("com.google.common.collect.EmberStateTable"); }
                    catch (ClassNotFoundException absent) { impl = lookup.defineClass(in.readAllBytes()); }
                    return lookup.findStatic(impl, "compact", MethodType.methodType(void.class, List.class, Field.class));
                }
            } catch (IOException | ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }
    };

    public static void compact(List<?> states, Class<?> stateType) throws Throwable {
        if (states.size() < 2) return;
        for (Object state : states) if (state.getClass() != stateType) return;
        Field table = TABLE.get(stateType);
        COMPACT.get(table.getType()).invokeExact(states, table);
    }
}
