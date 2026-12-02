package emberbridge.bootstrap;

import java.net.URL;
import java.net.URLClassLoader;

/** The loader that owns LaunchWrapper in standalone mode. */
public final class LaunchPathLoader extends URLClassLoader {
    LaunchPathLoader(URL[] urls) {
        super("emberbridge-launch", urls, Bootstrap.class.getClassLoader());
    }

    public void appendLibrary(URL url) {
        super.addURL(url);
    }
}
