import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import com.google.common.collect.ImmutableTable;
import java.lang.reflect.Field;

/** Run on the same SRG class path in separate JVMs to compare build allocations. */
public final class StateTableProbe {
    public static void main(String[] args) throws Exception {
        PropertyInteger a = PropertyInteger.func_177719_a("a", 0, 5);
        PropertyInteger b = PropertyInteger.func_177719_a("b", 0, 4);
        PropertyInteger c = PropertyInteger.func_177719_a("c", 0, 3);
        ThreadMXBean threads = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
        long bytes = 0;
        for (int round = 0; round < 24; round++) {
            long before = threads.getCurrentThreadAllocatedBytes();
            BlockStateContainer container = new BlockStateContainer(null, a, b, c);
            if (round >= 4) bytes += threads.getCurrentThreadAllocatedBytes() - before;
            IBlockState[][][] expected = new IBlockState[6][5][4];
            for (IBlockState s : container.func_177619_a()) {
                expected[s.func_177229_b(a)][s.func_177229_b(b)][s.func_177229_b(c)] = s;
            }
            for (IBlockState s : container.func_177619_a()) {
                int x = s.func_177229_b(a), y = s.func_177229_b(b), z = s.func_177229_b(c);
                for (int i = 0; i < 6; i++) check(s.func_177226_a(a, i), expected[i][y][z]);
                for (int i = 0; i < 5; i++) check(s.func_177226_a(b, i), expected[x][i][z]);
                for (int i = 0; i < 4; i++) check(s.func_177226_a(c, i), expected[x][y][i]);
            }
        }
        System.out.printf("PASS 120 states, 1800 transitions per build, allocated bytes over 20 builds = %d%n", bytes);
        checkViews(new BlockStateContainer(null, a, b, c), a, b, c);
    }

    @SafeVarargs
    private static void checkViews(BlockStateContainer container, PropertyInteger... properties) throws Exception {
        for (IBlockState state : container.func_177619_a()) {
            Field field = state.getClass().getDeclaredField("field_177238_c");
            field.setAccessible(true);
            ImmutableTable<?, ?, ?> actual = (ImmutableTable<?, ?, ?>) field.get(state);
            ImmutableTable.Builder<Object, Object, Object> builder = ImmutableTable.builder();
            for (PropertyInteger p : properties) {
                for (Integer v : p.func_177700_c()) {
                    if (state.func_177229_b(p) != v) builder.put(p, v, state.func_177226_a(p, v));
                }
            }
            ImmutableTable<?, ?, ?> expected = builder.build();
            if (!expected.cellSet().asList().equals(actual.cellSet().asList())
                    || !expected.values().asList().equals(actual.values().asList())
                    || !expected.rowMap().equals(actual.rowMap()) || !expected.columnMap().equals(actual.columnMap())) {
                throw new AssertionError("table view mismatch");
            }
        }
        System.out.println("PASS public table views and iteration order");
    }

    private static void check(IBlockState actual, IBlockState expected) {
        if (actual != expected) throw new AssertionError("incorrect target identity");
    }
}
