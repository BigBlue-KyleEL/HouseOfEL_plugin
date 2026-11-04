package com.houseofel.weapons.engine;

import java.util.List;
import java.util.Map;

/** Read-only view of the plugin config (Bukkit's FileConfiguration in game, a Map in tests). */
public interface ConfigSource {
    Object get(String path);

    default double getDouble(String path, double def) {
        return get(path) instanceof Number n ? n.doubleValue() : def;
    }

    default long getLong(String path, long def) {
        return get(path) instanceof Number n ? n.longValue() : def;
    }

    default int getInt(String path, int def) {
        return get(path) instanceof Number n ? n.intValue() : def;
    }

    default boolean getBoolean(String path, boolean def) {
        return get(path) instanceof Boolean b ? b : def;
    }

    default String getString(String path, String def) {
        Object v = get(path);
        return v == null ? def : v.toString();
    }

    @SuppressWarnings("unchecked")
    default List<String> getStringList(String path, List<String> def) {
        return get(path) instanceof List<?> l ? l.stream().map(String::valueOf).toList() : def;
    }

    @SuppressWarnings("unchecked")
    default List<Map<String, Object>> getMapList(String path) {
        if (!(get(path) instanceof List<?> l)) return List.of();
        return l.stream().filter(Map.class::isInstance).map(m -> (Map<String, Object>) m).toList();
    }

    /** Nested map lookup ("a.b.c") over plain maps - used by tests and for map-list entries. */
    static ConfigSource of(Map<String, Object> root) {
        return path -> {
            Object cur = root;
            for (String part : path.split("[.]")) {
                if (!(cur instanceof Map<?, ?> m)) return null;
                cur = m.get(part);
            }
            return cur;
        };
    }
}
