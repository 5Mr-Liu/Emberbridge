package emberbridge.bootstrap;

import emberbridge.agent.EmberAgent;
import emberbridge.patch.forge2864.ForgePatches;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarFile;

public final class Bootstrap {
    public static void main(String[] args) throws Throwable {
        if (args.length == 0 || !(args[0].equals("server") || (args[0].equals("client") && args.length >= 2))) {
            throw new IllegalArgumentException("Usage: java -jar emberbridge.jar server | client|server <classpath.txt> [game arguments]");
        }
        boolean quickServer = args.length == 1;
        Path profile = Path.of(quickServer ? "classpath.txt" : args[1]).toAbsolutePath();
        List<URL> urls = new ArrayList<>();
        if (quickServer && Files.notExists(profile)) {
            urls.addAll(installedServerClasspath(profile.getParent()));
        } else {
            for (String line : Files.readAllLines(profile)) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    urls.add(profile.resolveSibling(line.strip()).toUri().toURL());
                }
            }
        }
        LaunchPathLoader loader = new LaunchPathLoader(urls.toArray(URL[]::new));
        EmberAgent.instrumentation.addTransformer(new ForgePatches(loader, args[0].equals("server")));
        System.out.printf("[EmberBridge] %s java=%s arch=%s home=%s%n", args[0],
                Runtime.version(), System.getProperty("os.arch"), System.getProperty("java.home"));
        List<String> gameArgs = new ArrayList<>();
        String entry = "net.minecraftforge.fml.relauncher.ServerLaunchWrapper";
        if (args[0].equals("client")) {
            entry = "net.minecraft.launchwrapper.Launch";
            gameArgs.add("--tweakClass");
            gameArgs.add("net.minecraftforge.fml.common.launcher.FMLTweaker");
        }
        if (quickServer) gameArgs.add("nogui");
        else gameArgs.addAll(Arrays.asList(args).subList(2, args.length));
        try {
            Class.forName(entry, true, loader).getMethod("main", String[].class)
                    .invoke(null, (Object) gameArgs.toArray(String[]::new));
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    private static List<URL> installedServerClasspath(Path directory) throws java.io.IOException {
        // Match the installed Forge JAR, including the universal distribution but excluding the installer.
        List<Path> candidates;
        try (var files = Files.list(directory)) {
            candidates = files.filter(path -> path.getFileName().toString()
                    .matches("(?i)forge(?:-1\\.12\\.2-[0-9.]+(?:-universal)?)?\\.jar"))
                    .filter(Files::isRegularFile).sorted().toList();
        }
        if (candidates.size() != 1) {
            throw new java.io.IOException("Expected one Forge 1.12.2 server JAR in " + directory
                    + ", found " + candidates.size() + ". For a custom installation, use server <classpath.txt> nogui.");
        }
        Path forge = candidates.getFirst();
        List<URL> urls = new ArrayList<>();
        urls.add(forge.toUri().toURL());
        try (JarFile jar = new JarFile(forge.toFile())) {
            var manifest = jar.getManifest();
            String libraries = manifest == null ? null : manifest.getMainAttributes().getValue(Attributes.Name.CLASS_PATH);
            if (libraries == null || libraries.isBlank()) {
                throw new java.io.IOException("Missing manifest Class-Path in " + forge.getFileName());
            }
            for (String entry : libraries.strip().split("\\s+")) {
                urls.add(forge.toUri().resolve(entry).toURL());
            }
        }
        return urls;
    }
}
