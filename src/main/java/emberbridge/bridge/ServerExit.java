package emberbridge.bridge;

/** Carry a failed server initialization or crash through vanilla's save/shutdown finally block. */
public final class ServerExit {
    private static volatile int status;
    public static void failed() { status = 1; }
    public static int status() { return status; }
}
