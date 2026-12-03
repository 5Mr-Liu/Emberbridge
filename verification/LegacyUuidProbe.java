import java.util.UUID;

/** Compile for Java 8. Compare the output on stock Java 8 and Java 25 with the distribution agent. */
public final class LegacyUuidProbe {
    private static final String TEXT = "01234567-9876-4321-a510-2abcdef123456";

    private static final class Modifier {
        static final UUID ID = UUID.fromString(TEXT);
    }

    private static UUID choose(boolean useArgument, String argument) {
        return UUID.fromString(useArgument ? argument : TEXT);
    }

    private static void expectRejected(Runnable call) {
        try {
            call.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected UUID parsing to fail");
    }

    public static void main(String[] args) {
        System.out.print("original text=");
        System.out.println(TEXT);
        System.out.println("modifier=" + Modifier.ID);
        System.out.println("other class=" + choose(false, null));
        System.out.println("original modifier=" + UUID.fromString("e6123481-134f-4c54-a535-29c3a241c7a22"));
        System.out.println("different literal=" + UUID.fromString("DEADBEEF-abcdef-10000-0000-123456789abcd"));
        System.out.println("short overflow=" + UUID.fromString("1-10000-0-0-0"));
        System.out.println("trailing separator=" + UUID.fromString("1-2-3-4-5-"));
        System.out.println("standard=" + UUID.fromString("00000000-0000-0000-0000-000000000001"));
        expectRejected(() -> UUID.fromString("00000000-0000-0000-0000-xyz"));
        expectRejected(() -> UUID.fromString("00000000-0000-0000-0000-8000000000000000"));
        if (args.length != 0) {
            // The dynamic branch shares the very same invokestatic as a patched literal.
            expectRejected(() -> choose(true, args[0]));
        }
    }
}
