import java.lang.reflect.Field;
import java.util.Arrays;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.IEventListener;
import net.minecraftforge.fml.common.eventhandler.ListenerList;

/** Checks stored and in-flight Forge snapshots before any new event can rebuild them. */
public final class ListenerCacheProbe {
    private static IEventListener[] cached(ListenerList list, int bus) throws ReflectiveOperationException {
        Field slots = ListenerList.class.getDeclaredField("lists");
        slots.setAccessible(true);
        Object slot = ((Object[]) slots.get(list))[bus];
        Field listeners = slot.getClass().getDeclaredField("listeners");
        listeners.setAccessible(true);
        return (IEventListener[]) listeners.get(slot);
    }

    private static void expect(IEventListener[] actual, IEventListener... expected) {
        if (!Arrays.equals(actual, expected)) throw new AssertionError(Arrays.toString(actual));
    }

    public static void main(String[] args) throws Exception {
        ListenerList.resize(2);
        ListenerList parent = new ListenerList();
        ListenerList child = new ListenerList(parent);
        ListenerList grandchild = new ListenerList(child);
        ListenerList unused = new ListenerList(parent);
        StringBuilder calls = new StringBuilder();
        IEventListener last = event -> calls.append('L');
        IEventListener first = event -> {
            calls.append('F');
            parent.unregister(0, last);
        };
        parent.register(0, EventPriority.LOW, last);
        parent.register(1, EventPriority.NORMAL, last);
        child.register(0, EventPriority.HIGH, first);
        IEventListener[] dispatched = grandchild.getListeners(0);
        IEventListener[] otherBus = grandchild.getListeners(1);
        expect(dispatched, EventPriority.HIGH, first, EventPriority.LOW, last);
        parent.unregister(0, first); // Nothing removed from this list.
        if (cached(grandchild, 0) != dispatched) throw new AssertionError("no-op removal changed cache");
        for (IEventListener listener : dispatched) {
            if (!(listener instanceof EventPriority)) listener.invoke(null);
        }
        if (!calls.toString().equals("FL")) throw new AssertionError("in-flight dispatch changed");
        if (Boolean.parseBoolean(System.getProperty("emberbridge.listenerCache", "true"))) {
            expect(cached(parent, 0));
            expect(cached(child, 0), EventPriority.HIGH, first);
            expect(cached(grandchild, 0), EventPriority.HIGH, first);
        } else if (cached(grandchild, 0) != dispatched) {
            throw new AssertionError("disabled patch refreshed cache");
        }
        if (cached(unused, 0) != null) throw new AssertionError("unused child allocated a cache");
        if (cached(grandchild, 1) != otherBus) throw new AssertionError("other bus changed");
        expect(dispatched, EventPriority.HIGH, first, EventPriority.LOW, last);
        expect(otherBus, EventPriority.NORMAL, last);
        expect(grandchild.getListeners(0), EventPriority.HIGH, first);
        parent.register(0, EventPriority.LOW, last);
        expect(grandchild.getListeners(0), EventPriority.HIGH, first, EventPriority.LOW, last);
        grandchild.register(0, EventPriority.NORMAL, first);
        expect(grandchild.getListeners(0), EventPriority.HIGH, first, EventPriority.NORMAL, first, EventPriority.LOW, last);
        ListenerList.unregisterAll(0, first);
        expect(grandchild.getListeners(0), EventPriority.LOW, last);
        System.out.println("Listener cache checks passed");
    }
}
