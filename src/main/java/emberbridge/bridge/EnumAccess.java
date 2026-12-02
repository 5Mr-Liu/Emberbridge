package emberbridge.bridge;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Called from Forge's EnumHelper after it locates the enum values array. */
public final class EnumAccess {
    public static Object getConstructorAccessor(Class<?> type, Class<?>[] extraTypes)
            throws ReflectiveOperationException {
        MethodType signature = MethodType.methodType(void.class, String.class, int.class)
                .appendParameterTypes(extraTypes);
        return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).findConstructor(type, signature);
    }

    public static Enum<?> makeEnum(Class<?> type, String name, int ordinal, Class<?>[] types, Object[] values)
            throws Throwable {
        MethodHandle constructor = (MethodHandle) getConstructorAccessor(type, types);
        List<Object> args = new ArrayList<>();
        args.add(name);
        args.add(ordinal);
        if (values != null) args.addAll(Arrays.asList(values));
        return (Enum<?>) constructor.invokeWithArguments(args);
    }

    public static void cleanEnumCache(Class<?> type) throws ReflectiveOperationException {
        HolderFields.clearClassCache(type, "enumConstants");
        HolderFields.clearClassCache(type, "enumConstantDirectory");
    }
}
