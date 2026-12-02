package emberbridge.bridge;

public final class CallerClasses {
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    public static Class<?> getCallerClass(int depth) {
        return WALKER.walk(frames -> frames.skip(depth).findFirst()
                .map(StackWalker.StackFrame::getDeclaringClass).orElse(null));
    }
}
