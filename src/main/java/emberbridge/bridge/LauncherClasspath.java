package emberbridge.bridge;

import emberbridge.agent.EmberAgent;
import emberbridge.bootstrap.LaunchPathLoader;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

public final class LauncherClasspath {
    public static void appendJar(Class<?> launchType, File file) throws IOException {
        appendJar(launchType.getClassLoader(), file);
    }

    public static void appendURL(ClassLoader loader, URL url) throws Exception {
        appendJar(loader, new File(url.toURI()));
    }

    private static void appendJar(ClassLoader parent, File file) throws IOException {
        if (parent instanceof LaunchPathLoader loader) {
            loader.appendLibrary(file.toURI().toURL());
            return;
        }
        try (JarFile jar = new JarFile(file)) {
            EmberAgent.instrumentation.appendToSystemClassLoaderSearch(jar);
        } catch (IllegalArgumentException rejectedPath) {
            // On Windows the native agent API can reject a valid Unicode path. Pass
            // the Java string directly to the same loader's instrumentation hook.
            try {
                appendApplicationPath(parent, file.getCanonicalPath());
            } catch (ReflectiveOperationException failure) {
                failure.addSuppressed(rejectedPath);
                throw new IOException("Could not append " + file + " to the application class path", failure);
            }
        }
    }

    private static void appendApplicationPath(ClassLoader loader, String path) throws ReflectiveOperationException {
        Class<?> type = loader.getClass();
        Method append = type.getDeclaredMethod("appendToClassPathForInstrumentation", String.class);
        Module bridge = LauncherClasspath.class.getModule();
        if (!type.getModule().isOpen(type.getPackageName(), bridge)) {
            EmberAgent.instrumentation.redefineModule(type.getModule(), Set.of(), Map.of(),
                    Map.of(type.getPackageName(), Set.of(bridge)), Set.of(), Map.of());
        }
        append.setAccessible(true);
        append.invoke(loader, path);
    }

    public static Map<String, Package> definedPackages(ClassLoader loader) {
        Map<String, Package> packages = new java.util.HashMap<>();
        for (Package entry : loader.getDefinedPackages()) packages.put(entry.getName(), entry);
        return packages;
    }

    public static URL[] urls() throws MalformedURLException {
        String[] entries = System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator), -1);
        URL[] urls = new URL[entries.length];
        for (int i = 0; i < entries.length; i++) {
            urls[i] = Path.of(entries[i]).toAbsolutePath().toUri().toURL();
        }
        return urls;
    }
}
