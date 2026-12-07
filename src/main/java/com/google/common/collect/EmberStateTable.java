package com.google.common.collect;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

/** Defined beside the instance's ImmutableTable so Forge's field and public views retain their types. */
public final class EmberStateTable extends ImmutableTable<Object, Object, Object> {
    private final ImmutableTable<Object, Object, Integer> slots;
    private final Object[] targets;
    private final int[] order;
    private transient volatile ImmutableTable<Object, Object, Object> view;

    @SuppressWarnings("unchecked")
    public static void compact(List<?> states, Field field) throws IllegalAccessException {
        Table<Object, Object, Boolean> union = HashBasedTable.create();
        for (Object state : states) {
            ImmutableTable<?, ?, ?> table = (ImmutableTable<?, ?, ?>) field.get(state);
            if (table == null || table.size() < 2) return;
            for (Cell<?, ?, ?> cell : table.cellSet()) union.put(cell.getRowKey(), cell.getColumnKey(), true);
        }
        // Assign slot numbers in the same cell order the immutable index will expose.
        ImmutableTable.Builder<Object, Object, Integer> builder = ImmutableTable.builder();
        int slot = 0;
        for (Cell<?, ?, ?> cell : union.cellSet()) builder.put(cell.getRowKey(), cell.getColumnKey(), slot++);
        ImmutableTable<Object, Object, Integer> slots = builder.build();
        for (Object state : states) {
            ImmutableTable<Object, Object, Object> table = (ImmutableTable<Object, Object, Object>) field.get(state);
            field.set(state, new EmberStateTable(slots, table));
        }
    }

    private EmberStateTable(ImmutableTable<Object, Object, Integer> slots, ImmutableTable<Object, Object, Object> original) {
        this.slots = slots;
        targets = new Object[slots.size()];
        order = new int[original.size()];
        int i = 0;
        for (Cell<Object, Object, Object> cell : original.cellSet()) {
            int slot = slots.get(cell.getRowKey(), cell.getColumnKey());
            targets[slot] = cell.getValue();
            order[i++] = slot;
        }
    }

    @Override public Object get(Object row, Object column) {
        Integer slot = slots.get(row, column);
        return slot == null ? null : targets[slot];
    }

    @Override public int size() { return order.length; }

    private ImmutableTable<Object, Object, Object> view() {
        ImmutableTable<Object, Object, Object> result = view;
        if (result == null) {
            ImmutableTable.Builder<Object, Object, Object> builder = ImmutableTable.builder();
            ImmutableList<Cell<Object, Object, Integer>> keys = slots.cellSet().asList();
            for (int slot : order) {
                Cell<Object, Object, Integer> key = keys.get(slot);
                builder.put(key.getRowKey(), key.getColumnKey(), targets[slot]);
            }
            view = result = builder.build();
        }
        return result;
    }

    @Override public ImmutableMap<Object, Map<Object, Object>> rowMap() { return view().rowMap(); }
    @Override public ImmutableMap<Object, Map<Object, Object>> columnMap() { return view().columnMap(); }
    @Override ImmutableSet<Cell<Object, Object, Object>> createCellSet() { return view().cellSet(); }
    @Override ImmutableCollection<Object> createValues() { return view().values(); }
    @Override SerializedForm createSerializedForm() { return view().createSerializedForm(); }
}
