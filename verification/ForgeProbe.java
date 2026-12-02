import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.nio.file.*;
import java.util.Arrays;
import java.util.List;

/** Optional integration probe, loaded only in the separate verification run. */
public final class ForgeProbe {
    enum Sample {
        ORIGINAL(17);
        final int code;
        Sample(int code) { this.code = code; }
    }

    public static void premain(String marker, Instrumentation inst) {
        Thread worker = new Thread(() -> {
            try {
                // The test driver creates the marker after the dedicated server emits Done.
                while (!Files.exists(Path.of(marker))) Thread.sleep(100);
                inspect(inst);
            } catch (Throwable problem) {
                problem.printStackTrace();
            }
        }, "EmberBridge verification");
        worker.setDaemon(true);
        worker.start();
    }

    private static void inspect(Instrumentation inst) throws Exception {
        Class<?> launch = Arrays.stream(inst.getAllLoadedClasses())
                .filter(c -> c.getName().equals("net.minecraft.launchwrapper.Launch")).findFirst().orElseThrow();
        ClassLoader game = (ClassLoader) launch.getField("classLoader").get(null);
        ClassLoader host = launch.getClassLoader();
        Class<?> contract = host.loadClass("net.minecraft.launchwrapper.ITweaker");
        Class<?> tweaker = game.loadClass("net.minecraftforge.fml.common.launcher.FMLServerTweaker");
        for (Class<?> c : List.of(launch, contract, game.getClass(), tweaker)) {
            System.out.println("[probe] " + c.getName() + " loader=" + c.getClassLoader()
                    + " source=" + c.getProtectionDomain().getCodeSource().getLocation());
        }
        if (game.loadClass(contract.getName()) != contract || !contract.isAssignableFrom(tweaker)) {
            throw new AssertionError("Split ITweaker identity");
        }
        List<?> urls = (List<?>) game.getClass().getMethod("getSources").invoke(game);
        URL bridge = game.loadClass("emberbridge.bridge.Pack200Bridge").getProtectionDomain().getCodeSource().getLocation();
        if (urls.contains(bridge)) throw new AssertionError("Distribution JAR visible to old scanner");
        System.out.println("[probe] sources=" + urls.size() + " binpatch=" + game.getResource("binpatches.pack.lzma"));

        Sample.valueOf("ORIGINAL");
        Sample.class.getEnumConstants();
        Class<?> helper = game.loadClass("net.minecraftforge.common.util.EnumHelper");
        Sample added = (Sample) helper.getMethod("addEnum", Class.class, String.class, Class[].class, Object[].class)
                .invoke(null, Sample.class, "ADDED", new Class<?>[]{int.class}, new Object[]{29});
        if (added.ordinal() != 1 || added.code != 29 || Sample.values()[1] != added
                || Sample.valueOf("ADDED") != added || Sample.class.getEnumConstants()[1] != added) {
            throw new AssertionError("EnumHelper cache or constructor mismatch");
        }
        System.out.println("[probe] PASS shared ITweaker; scanner isolation; Forge EnumHelper constructor/ordinal/values/valueOf");
    }
}
