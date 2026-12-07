package emberbridge.bridge;

import java.lang.invoke.MethodHandle;
import java.util.AbstractList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.RandomAccess;

/** Factors the original JEI stacks into private item/capability templates and immutable tag snapshots. */
public final class AnvilRecipes {
    private final MethodHandle copy, getTag, setTag, copyTag, same, factory;
    private final Map<Object, Object> tags = new HashMap<>();
    private Object lastBook, lastOutput;

    public AnvilRecipes(MethodHandle copy, MethodHandle getTag, MethodHandle setTag, MethodHandle copyTag,
                       MethodHandle same, MethodHandle factory) {
        this.copy = copy;
        this.getTag = getTag;
        this.setTag = setTag;
        this.copyTag = copyTag;
        this.same = same;
        this.factory = factory;
    }

    public static Object compact(Object factory, Object input, List<?> books, List<?> outputs,
                                 AnvilRecipes generation) throws Throwable {
        return generation.factory.invoke(factory, input, generation.freeze(books, true), generation.freeze(outputs, false));
    }

    private List<?> freeze(List<?> stacks, boolean books) throws Throwable {
        Entry[] entries = new Entry[stacks.size()];
        Object previous = books ? lastBook : lastOutput;
        for (int i = 0; i < entries.length; i++) {
            Object source = stacks.get(i);
            Object tag = getTag.invoke(source);
            Object frozen = tags.get(tag);
            if (tag != null && frozen == null) {
                frozen = copyTag.invoke(tag);
                tags.put(frozen, frozen);
            }
            Object base = copy.invoke(source);
            setTag.invoke(base, (Object) null);
            if (previous == null || !(boolean) same.invoke(previous, base)) previous = base;
            entries[i] = new Entry(previous, frozen);
        }
        if (books) lastBook = previous;
        else lastOutput = previous;
        return new Stacks(entries, copy, setTag, copyTag);
    }

    private record Entry(Object base, Object tag) {}

    private static final class Stacks extends AbstractList<Object> implements RandomAccess {
        private final Entry[] entries;
        private final MethodHandle copy, setTag, copyTag;

        Stacks(Entry[] entries, MethodHandle copy, MethodHandle setTag, MethodHandle copyTag) {
            this.entries = entries;
            this.copy = copy;
            this.setTag = setTag;
            this.copyTag = copyTag;
        }

        public int size() { return entries.length; }

        public Object get(int index) {
            Entry entry = entries[index];
            try {
                Object result = copy.invoke(entry.base);
                if (entry.tag != null) setTag.invoke(result, copyTag.invoke(entry.tag));
                return result;
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
