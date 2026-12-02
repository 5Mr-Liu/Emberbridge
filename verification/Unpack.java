import java.io.*;
import java.util.jar.JarOutputStream;

// The same Java 8 class calls the platform unpacker or the shipped EmberBridge bridge.
public final class Unpack {
    public static void main(String[] args) throws Exception {
        try (InputStream in = new FileInputStream(args[1]);
             JarOutputStream out = new JarOutputStream(new FileOutputStream(args[2]))) {
            if (args[0].equals("jdk8")) {
                java.util.jar.Pack200.newUnpacker().unpack(in, out);
            } else {
                Class.forName("emberbridge.bridge.Pack200Bridge")
                        .getMethod("unpack", InputStream.class, JarOutputStream.class).invoke(null, in, out);
            }
        }
    }
}
