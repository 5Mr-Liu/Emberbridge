package emberbridge.agent;

import emberbridge.patch.forge2864.ForgePatches;
import java.lang.instrument.Instrumentation;

public final class EmberAgent {
    public static Instrumentation instrumentation;

    public static void premain(String options, Instrumentation inst) {
        instrumentation = inst;
        inst.addTransformer(new ForgePatches(ClassLoader.getSystemClassLoader(), false));
        System.out.printf("[EmberBridge] client agent java=%s arch=%s%n",
                Runtime.version(), System.getProperty("os.arch"));
    }

    public static void agentmain(String options, Instrumentation inst) {
        instrumentation = inst;
    }
}
