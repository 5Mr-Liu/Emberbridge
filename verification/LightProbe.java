import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.stream.IntStream;
import net.minecraft.world.chunk.NibbleArray;

/** Run with the 1.12.2 SRG game jar on the class path and the EmberBridge Java agent. */
public final class LightProbe {
    public static void main(String[] args) throws Exception {
        boolean lazy = Boolean.parseBoolean(System.getProperty("emberbridge.lazyLight", "true"));
        Field backing = NibbleArray.class.getDeclaredField("field_76585_a");
        backing.setAccessible(true);
        NibbleArray[] light = new NibbleArray[8192];
        int arrays = 0;
        for (int i = 0; i < light.length; i++) {
            NibbleArray section = light[i] = new NibbleArray();
            section.func_177482_a(4095, 16); // only the low four bits are stored
            if (section.func_177480_a(4095) != 0) throw new AssertionError("zero");
            if ((i & 3) == 0) section.func_177482_a(1, 7);
            if (backing.get(section) != null) arrays++;
        }
        if (arrays != (lazy ? 2048 : 8192)) throw new AssertionError("backing arrays: " + arrays);

        NibbleArray section = light[1];
        byte[][] exposed = new byte[64][];
        IntStream.range(0, exposed.length).parallel().forEach(i -> exposed[i] = section.func_177481_a());
        for (byte[] bytes : exposed) if (bytes != exposed[0]) throw new AssertionError("unstable backing");
        byte[] saved = exposed[0];
        for (int i = 0; i < 4096; i++) section.func_177482_a(i, i);
        for (int i = 0; i < 4096; i++) {
            if (section.func_177480_a(i) != (i & 15)) throw new AssertionError("index " + i);
        }
        NibbleArray reloaded = new NibbleArray(saved);
        if (reloaded.func_177481_a() != saved) throw new AssertionError("lost alias");
        Arrays.fill(saved, (byte) 0xa3);
        if (section.func_177480_a(0) != 3 || reloaded.func_177480_a(1) != 10) throw new AssertionError("alias");
        for (int index : new int[] {-1, 4096}) {
            try {
                new NibbleArray().func_177480_a(index);
                throw new AssertionError("read bounds");
            } catch (ArrayIndexOutOfBoundsException expected) {}
            try {
                new NibbleArray().func_177482_a(index, 0);
                throw new AssertionError("write bounds");
            } catch (ArrayIndexOutOfBoundsException expected) {}
        }
        System.out.printf("PASS lazy=%s sections=%d arrays=%d payload=%d bytes%n",
                lazy, light.length, arrays, arrays * 2048);
    }
}
