package emberbridge.verification;

import java.lang.instrument.Instrumentation;
import java.lang.instrument.ClassFileTransformer;
import java.lang.classfile.*;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.*;
import java.security.ProtectionDomain;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import javax.management.ObjectName;

/** Runs in a copy of a client instance. Pass an output directory with ready and world-name markers. */
public class JeiAnvilProbe {
    private static ClassLoader loader;
    private static Object mc;
    private static Path out;
    private static Object registry, category;
    private static Method ingredients, inputs, outputs, nbt, focus, query;
    private static Class<?> stackType, modeType;

    private static Class<?> type(String n) throws Exception { return Class.forName(n, false, loader); }
    private static Object call(Object o, String name) throws Exception { return o.getClass().getMethod(name).invoke(o); }
    private static Object field(Object o, String name) throws Exception { return o.getClass().getField(name).get(o); }
    private static <T> T client(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        mc.getClass().getMethod("func_152344_a", Runnable.class).invoke(mc, task);
        return task.get(12, TimeUnit.MINUTES);
    }

    public static void premain(String arg, Instrumentation instrumentation) {
        out = Path.of(arg);
        instrumentation.addTransformer(new ClassFileTransformer() {
            public byte[] transform(ClassLoader cl, String name, Class<?> old, ProtectionDomain domain, byte[] bytes) {
                if (!"emberbridge/bridge/AnvilRecipes".equals(name)) return null;
                ClassFile cf = ClassFile.of();
                return cf.transformClass(cf.parse(bytes), ClassTransform.transformingMethodBodies(
                        method -> method.methodName().equalsString("compact"), (b, e) -> {
                            if (e instanceof ReturnInstruction) {
                                b.dup().aload(2).aload(3).invokestatic(ClassDesc.of("emberbridge.verification.JeiAnvilProbe"),
                                        "reference", MethodTypeDesc.ofDescriptor("(Ljava/lang/Object;Ljava/util/List;Ljava/util/List;)V"));
                            }
                            b.with(e);
                        }));
            }
        });
        var memory = ManagementFactory.getMemoryMXBean();
        var peak = new java.util.concurrent.atomic.AtomicLong();
        Thread sampler = new Thread(() -> {
            try {
                while (!Thread.interrupted()) {
                    peak.accumulateAndGet(memory.getHeapMemoryUsage().getUsed(), Math::max);
                    Thread.sleep(25);
                }
            } catch (InterruptedException done) { Thread.currentThread().interrupt(); }
        });
        sampler.setDaemon(true);
        sampler.start();
        Thread observer = new Thread(() -> {
            try {
                while (!Files.exists(out.resolve("ready"))) Thread.sleep(100);
                Class<?> minecraft = Arrays.stream(instrumentation.getAllLoadedClasses())
                        .filter(c -> c.getName().equals("net.minecraft.client.Minecraft")).findFirst().orElseThrow();
                mc = minecraft.getMethod("func_71410_x").invoke(null);
                loader = minecraft.getClassLoader();
                while (!client(() -> {
                    Object screen = field(mc, "field_71462_r");
                    return screen != null && (screen.getClass().getName().endsWith("GuiCustom")
                            || screen.getClass().getName().endsWith("GuiMainMenu"));
                })) Thread.sleep(100);
                Thread.sleep(4000);
                sampler.interrupt();
                System.out.println("ANVIL menu " + peak.get());
                while (!Files.exists(out.resolve("sampled"))) Thread.sleep(25);
                String histogram = (String) ManagementFactory.getPlatformMBeanServer().invoke(
                        new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
                        new Object[]{new String[0]}, new String[]{"[Ljava.lang.String;"});
                System.out.println("ANVIL live " + memory.getHeapMemoryUsage().getUsed());
                Files.writeString(out.resolve("histogram.txt"), histogram);
                client(() -> {
                    Object settings = field(mc, "field_71474_y");
                    settings.getClass().getField("field_82881_y").setBoolean(settings, false);
                    minecraft.getMethod("func_71371_a", String.class, String.class, type("net.minecraft.world.WorldSettings"))
                            .invoke(mc, Files.readString(out.resolve("world-name")).strip(),
                                    Files.readString(out.resolve("world-name")).strip(), null);
                    return null;
                });
                while (!client(() -> field(mc, "field_71439_g") != null)) Thread.sleep(100);
                Thread.sleep(4000);
                client(() -> { compare(); return null; });
                Thread.sleep(1500);
                System.out.println("ANVIL screen " + client(() -> field(mc, "field_71462_r").getClass().getName()));
                minecraft.getMethod("func_71400_g").invoke(mc);
            } catch (Throwable failure) { failure.printStackTrace(); System.err.flush(); Runtime.getRuntime().halt(3); }
        }, "JEI comparison");
        observer.setDaemon(true);
        observer.start();
    }

    private static void compare() throws Exception {
        var runtime = type("mezz.jei.Internal").getMethod("getRuntime").invoke(null);
        registry = call(runtime, "getRecipeRegistry");
        stackType = type("net.minecraft.item.ItemStack");
        Class<?> recipe = type("mezz.jei.api.recipe.IRecipeWrapper");
        Class<?> cat = type("mezz.jei.api.recipe.IRecipeCategory");
        Class<?> focusType = type("mezz.jei.api.recipe.IFocus");
        modeType = type("mezz.jei.api.recipe.IFocus$Mode");
        category = registry.getClass().getMethod("getRecipeCategory", String.class)
                .invoke(registry, type("mezz.jei.api.recipe.VanillaRecipeCategoryUid").getField("ANVIL").get(null));
        ingredients = registry.getClass().getMethod("getIngredients", recipe);
        Class<?> ing = ingredients.getReturnType();
        inputs = ing.getMethod("getInputs", Class.class);
        outputs = ing.getMethod("getOutputs", Class.class);
        nbt = stackType.getMethod("serializeNBT");
        focus = registry.getClass().getMethod("createFocus", modeType, Object.class);
        query = registry.getClass().getMethod("getRecipeWrappers", cat, focusType);
        List<?> all = (List<?>)registry.getClass().getMethod("getRecipeWrappers", cat).invoke(registry, category);
        Map<String,Object> examples = new LinkedHashMap<>();
        long ordered = 1, sum = 0;
        var byValue = new IdentityHashMap<Object,Long>();
        for (Object entry : all) {
            Object data = ingredients.invoke(registry, entry);
            List<?> left = (List<?>)inputs.invoke(data, stackType);
            List<?> right = (List<?>)outputs.invoke(data, stackType);
            long h = contents(contents(1, left), right);
            ordered = ordered * 31 + h;
            sum += h;
            byValue.put(entry, h);
            if (left.size() == 2 && !((List<?>)left.get(0)).isEmpty() && !((List<?>)left.get(1)).isEmpty()
                    && !right.isEmpty() && !((List<?>)right.get(0)).isEmpty() && examples.size() < 6) {
                Object book = ((List<?>)left.get(1)).get(0);
                Object item = ((List<?>)left.get(0)).get(0);
                String id = call(call(item, "func_77973_b"), "getRegistryName").toString();
                if (id.equals("minecraft:diamond_sword") || !id.startsWith("minecraft:")) {
                    if (call(call(book, "func_77973_b"), "getRegistryName").toString().equals("minecraft:enchanted_book")) {
                        String key = id.equals("minecraft:diamond_sword") ? "sword" : "mod";
                        examples.putIfAbsent(key + "-input", item);
                        examples.putIfAbsent(key + "-book", book);
                        examples.putIfAbsent(key + "-output", ((List<?>)right.get(0)).get(0));
                    }
                }
            }
        }
        System.out.println("ANVIL recipes " + all.size() + " ordered=" + ordered + " sum=" + sum);
        if (!out.getFileName().toString().equals("old")) verifyOriginal(all);
        if (examples.isEmpty()) throw new AssertionError("No book recipes");
        Object lastFocus = null;
        for (var example : examples.entrySet()) {
            String mode = example.getKey().endsWith("-output") ? "OUTPUT" : "INPUT";
            lastFocus = focus.invoke(registry, modeType.getField(mode).get(null), example.getValue());
            List<?> hits = (List<?>)query.invoke(registry, category, lastFocus);
            if (hits.isEmpty()) throw new AssertionError(example.getKey());
            long digest = 1;
            for (Object hit : hits) digest = digest * 31 + byValue.get(hit);
            System.out.println("ANVIL query " + example.getKey() + " " + hits.size() + " " + digest);
        }
        Object screen = call(runtime, "getRecipesGui");
        screen.getClass().getMethod("show", focusType).invoke(screen, lastFocus);
        screen.getClass().getMethod("showCategories", List.class).invoke(screen, List.of(call(category, "getUid")));
        var logicField = screen.getClass().getDeclaredField("logic");
        logicField.setAccessible(true);
        Object logic = logicField.get(screen);
        String first = call(logic, "getPageString").toString();
        call(logic, "nextPage");
        String second = call(logic, "getPageString").toString();
        if (first.equals(second)) throw new AssertionError("page " + first);
        System.out.println("ANVIL pages " + first + " -> " + second);
    }

    private record Saved(List<?> actual, int index, Object expected) {}
    private static final List<Saved> samples = new ArrayList<>();
    private static long generated, compared;
    private static boolean auditing;
    private static java.lang.reflect.Field wrappedInputs, wrappedOutputs;
    private static Method serialize;

    // Test instrumentation calls this before the original JEI stacks go out of scope.
    public static void reference(Object wrapper, List<?> books, List<?> results) throws Exception {
        if (!auditing && generated++ % 20000 != 0) return;
        if (wrappedInputs == null) {
            wrappedInputs = wrapper.getClass().getDeclaredField("inputs");
            wrappedOutputs = wrapper.getClass().getDeclaredField("output");
            wrappedInputs.setAccessible(true);
            wrappedOutputs.setAccessible(true);
            serialize = books.get(0).getClass().getMethod("serializeNBT");
        }
        checkSlots(books, (List<?>)((List<?>)wrappedInputs.get(wrapper)).get(1));
        checkSlots(results, (List<?>)((List<?>)wrappedOutputs.get(wrapper)).get(0));
        if (auditing) compared++;
    }

    private static void checkSlots(List<?> originals, List<?> actual) throws Exception {
        if (originals.size() != actual.size()) throw new AssertionError("different level counts");
        for (int i = 0; i < originals.size(); i++) {
            Object expected = serialize.invoke(originals.get(i));
            if (!expected.equals(serialize.invoke(actual.get(i)))) throw new AssertionError("slot " + i + " expected " + expected
                    + " got " + serialize.invoke(actual.get(i)));
            if (!auditing) samples.add(new Saved(actual, i, expected));
        }
    }

    private static void verifyOriginal(List<?> all) throws Exception {
        for (Saved s : samples) {
            if (!s.expected.equals(serialize.invoke(s.actual.get(s.index)))) throw new AssertionError("world remap " + s.expected);
        }
        long actual = all.stream().filter(w -> {
            if (wrappedOutputs == null || !wrappedOutputs.getDeclaringClass().isInstance(w)) return false;
            try {
                return ((List<?>)wrappedOutputs.get(w)).get(0).getClass().getName().equals("emberbridge.bridge.AnvilRecipes$Stacks");
            } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }).count();
        if (actual > 0) {
            Method generate = type("mezz.jei.plugins.vanilla.anvil.AnvilRecipeMaker").getDeclaredMethod("getBookEnchantmentRecipes",
                    List.class, type("mezz.jei.api.recipe.IVanillaRecipeFactory"), type("mezz.jei.api.ingredients.IIngredientRegistry"));
            generate.setAccessible(true);
            List<Object> discard = new AbstractList<>() {
                public int size() { return 0; }
                public Object get(int n) { throw new IndexOutOfBoundsException(n); }
                public boolean add(Object e) { return true; }
            };
            auditing = true;
            generate.invoke(null, discard, type("mezz.jei.plugins.vanilla.VanillaRecipeFactory").getConstructor().newInstance(),
                    type("mezz.jei.Internal").getMethod("getIngredientRegistry").invoke(null));
            auditing = false;
        }
        if (compared != actual) throw new AssertionError("in registry " + actual + " generated " + compared);
        System.out.println("ANVIL identical " + compared + " acrossWorldSlots " + samples.size());
    }

    private static long contents(long h, List<?> slots) throws Exception {
        h = h * 31 + slots.size();
        for (Object row : slots) {
            List<?> stacks = (List<?>)row;
            h = h * 31 + stacks.size();
            for (Object stack : stacks) h = h * 31 + nbt.invoke(stack).hashCode();
        }
        return h;
    }
}
