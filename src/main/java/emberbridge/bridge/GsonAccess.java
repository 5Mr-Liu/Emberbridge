package emberbridge.bridge;

/** LibrarianLib selects this internal helper by Java version, but its name depends on Gson. */
public final class GsonAccess {
    public static Class<?> types(String preferredName, Class<?> gson) throws ClassNotFoundException {
        ClassLoader loader = gson.getClassLoader();
        try {
            return Class.forName(preferredName, true, loader);
        } catch (ClassNotFoundException missing) {
            String alternate = preferredName.endsWith(".$Gson$Types")
                    ? "com.google.gson.internal.GsonTypes" : "com.google.gson.internal.$Gson$Types";
            return Class.forName(alternate, true, loader);
        }
    }
}
