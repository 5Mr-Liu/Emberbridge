package emberbridge.bridge;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;

public final class MixinBooterClasspath {
    public static void append(Class<?> plugin, Class<?> launch) throws IOException, URISyntaxException {
        URL source = plugin.getProtectionDomain().getCodeSource().getLocation();
        if (source.getProtocol().equals("jar")) {
            source = ((JarURLConnection) source.openConnection()).getJarFileURL();
        }
        LauncherClasspath.appendJar(launch, Path.of(source.toURI()).toFile());
    }
}
