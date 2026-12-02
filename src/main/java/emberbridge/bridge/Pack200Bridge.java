package emberbridge.bridge;

import java.io.IOException;
import java.io.InputStream;
import java.util.jar.JarOutputStream;
import org.glavo.pack200.Pack200;

public final class Pack200Bridge {
    public static void unpack(InputStream input, JarOutputStream output) throws IOException {
        Pack200.newUnpacker().unpack(input, output);
    }
}
