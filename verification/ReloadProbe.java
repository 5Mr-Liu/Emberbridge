package emberbridge.verification;

import java.lang.instrument.Instrumentation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32;
import java.nio.ByteBuffer;

/** Verification-only agent. Run a resource reload and read back the atlas on the render thread. */
public final class ReloadProbe {
    public static void premain(String options, Instrumentation inst) {
        Thread worker = new Thread(() -> {
            try {
                // Some coremods resolve Minecraft's method types while installing their transformers.
                // Let the launcher signal that mod loading has finished before reflecting on that class.
                String marker = System.getProperty("emberbridge.probeReady");
                if (marker != null) while (!java.nio.file.Files.exists(java.nio.file.Path.of(marker))) Thread.sleep(250);
                Class<?> mc = null;
                while (mc == null) {
                    Thread.sleep(500);
                    mc = Arrays.stream(inst.getAllLoadedClasses()).filter(c -> c.getName().equals("net.minecraft.client.Minecraft"))
                            .findFirst().orElse(null);
                }
                Object client;
                do {
                    Thread.sleep(300);
                    client = mc.getMethod("func_71410_x").invoke(null);
                } while (client == null || mc.getField("field_71462_r").get(client) == null);
                final Object game = client;
                final Method reload = mc.getMethod("func_110436_a");
                Method schedule = mc.getMethod("func_152344_a", Runnable.class);
                int rounds = options == null ? 3 : Integer.parseInt(options);
                for (int round = 0; round < rounds; round++) {
                    ((Future<?>) schedule.invoke(game, (Runnable) () -> measure(game, reload))).get();
                }
                mc.getMethod("func_71400_g").invoke(game);
            } catch (Throwable e) {
                e.printStackTrace();
                System.exit(2);
            }
        }, "reload verification");
        worker.setDaemon(true);
        worker.start();
    }

    private static long used() { return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed(); }

    private static void measure(Object game, Method reload) {
        try {
            System.gc();
            AtomicLong peak = new AtomicLong(used());
            Thread sampler = Thread.ofPlatform().daemon().start(() -> {
                try {
                    while (!Thread.currentThread().isInterrupted()) {
                        peak.accumulateAndGet(used(), Math::max);
                        Thread.sleep(3);
                    }
                } catch (InterruptedException done) { }
            });
            long start = System.nanoTime();
            try { reload.invoke(game); }
            finally { sampler.interrupt(); sampler.join(); }
            long millis = (System.nanoTime() - start) / 1_000_000;
            System.gc();
            long live = used();
            Object atlas = game.getClass().getMethod("func_147117_R").invoke(game);
            Class<?> gl = game.getClass().getClassLoader().loadClass("org.lwjgl.opengl.GL11");
            int id = (int) atlas.getClass().getMethod("func_110552_b").invoke(atlas);
            Method bind = gl.getMethod("glBindTexture", int.class, int.class);
            int previous = (int) gl.getMethod("glGetInteger", int.class).invoke(null, 32873);
            bind.invoke(null, 3553, id);
            Method dimension = gl.getMethod("glGetTexLevelParameteri", int.class, int.class, int.class);
            int w = (int) dimension.invoke(null, 3553, 0, 4096);
            int h = (int) dimension.invoke(null, 3553, 0, 4097);
            ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4);
            gl.getMethod("glGetTexImage", int.class, int.class, int.class, int.class, ByteBuffer.class)
                    .invoke(null, 3553, 0, 6408, 5121, pixels);
            bind.invoke(null, 3553, previous);
            CRC32 crc = new CRC32();
            crc.update(pixels);
            System.out.printf("RELOAD peak=%d live=%d ms=%d atlas=%dx%d crc=%08x%n", peak.get(), live, millis, w, h, crc.getValue());
        } catch (ReflectiveOperationException | InterruptedException e) { throw new IllegalStateException(e); }
    }
}
