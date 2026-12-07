package emberbridge.agent;

import emberbridge.patch.forge2864.ForgePatches;
import emberbridge.patch.forge2864.LazyLight;
import java.lang.instrument.Instrumentation;

public final class EmberAgent {
    public static Instrumentation instrumentation;

    public static void premain(String options, Instrumentation inst) {
        instrumentation = inst;
        install(ClassLoader.getSystemClassLoader(), false);
        System.out.printf("[EmberBridge] client agent java=%s arch=%s%n",
                Runtime.version(), System.getProperty("os.arch"));
    }

    public static void agentmain(String options, Instrumentation inst) {
        instrumentation = inst;
    }

    public static void install(ClassLoader loader, boolean dedicated) {
        instrumentation.addTransformer(new ForgePatches(loader, dedicated));
        if (Boolean.parseBoolean(System.getProperty("emberbridge.lazyLight", "true"))) {
            instrumentation.addTransformer(new LazyLight(loader));
        }
    }
}
