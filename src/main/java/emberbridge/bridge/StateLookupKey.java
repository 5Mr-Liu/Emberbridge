package emberbridge.bridge;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Temporary property map used while Forge builds one state's transition table. */
public final class StateLookupKey {
    private final Map<?, ?> properties;
    private final Map<Object, Object> scratch;
    private Object previousProperty;

    public StateLookupKey(Map<?, ?> properties, Map<?, ?> states) {
        this.properties = properties;
        // The vanilla index only reads the key during get(). A custom map may retain it.
        scratch = states.getClass() == LinkedHashMap.class ? new HashMap<>(properties) : null;
    }

    public Map<?, ?> withValue(Object property, Object value) {
        if (scratch == null) {
            Map<Object, Object> key = new HashMap<>(properties);
            key.put(property, value);
            return key;
        }
        if (previousProperty != null && previousProperty != property) {
            scratch.put(previousProperty, properties.get(previousProperty));
        }
        previousProperty = property;
        scratch.put(property, value);
        return scratch;
    }
}
