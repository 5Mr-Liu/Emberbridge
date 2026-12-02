import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.fml.common.launcher.FMLTweaker;
import net.minecraftforge.fml.relauncher.CoreModManager;

/** Run with -javaagent and Forge 2864 on the application class path. */
public final class CascadingTweakProbe {
    public static void main(String[] args) throws Exception {
        Path folder = Files.createDirectories(Path.of(args[0]).toAbsolutePath());
        File file = folder.resolve("[薪桥] cascading tweak.jar").toFile();
        String marker = "emberbridge-test/cascading-tweak.txt";
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(file.toPath()))) {
            out.putNextEntry(new JarEntry(marker));
            out.write(25);
        }

        List<String> queued = new ArrayList<>();
        Launch.blackboard = new HashMap<>();
        Launch.blackboard.put("TweakClasses", queued);
        Field tweaker = CoreModManager.class.getDeclaredField("tweaker");
        tweaker.setAccessible(true);
        tweaker.set(null, new FMLTweaker());
        Field sorting = CoreModManager.class.getDeclaredField("tweakSorting");
        sorting.setAccessible(true);
        Method cascade = CoreModManager.class.getDeclaredMethod("handleCascadingTweak", File.class,
                JarFile.class, String.class, LaunchClassLoader.class, Integer.class);
        cascade.setAccessible(true);

        String name = "example.TestTweaker";
        try (LaunchClassLoader game = new LaunchClassLoader(new URL[0]); JarFile jar = new JarFile(file)) {
            cascade.invoke(null, file, jar, name, game, 37);
            URL viaParent = Launch.class.getClassLoader().getResource(marker);
            URL viaGame = game.findResource(marker);
            if (!fromJar(viaParent, file) || !fromJar(viaGame, file) || !game.getSources().contains(file.toURI().toURL())) {
                throw new AssertionError("Expected the same JAR in both loaders: " + viaParent + ", " + viaGame);
            }
            Map<?, ?> order = (Map<?, ?>) sorting.get(null);
            if (!queued.equals(List.of(name)) || !Integer.valueOf(37).equals(order.get(name))) {
                throw new AssertionError("Forge did not register the tweak and its sort index");
            }
            System.out.println("PASS parent and game resource=" + viaParent + ", queued=" + queued + ", sortIndex=37");
        }
    }

    private static boolean fromJar(URL resource, File expected) throws Exception {
        if (resource == null) return false;
        URL jar = ((JarURLConnection) resource.openConnection()).getJarFileURL();
        return Files.isSameFile(Path.of(jar.toURI()), expected.toPath());
    }
}
