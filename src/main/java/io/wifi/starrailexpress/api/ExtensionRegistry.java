package io.wifi.starrailexpress.api;

import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

final class ExtensionRegistry<Handler> {
    private final Map<ResourceLocation, Handler> handlers = new LinkedHashMap<>();
    private final Collection<Handler> ordered = Collections.unmodifiableCollection(handlers.values());

    void register(ResourceLocation id, Handler handler) {
        if (handlers.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(handler)) != null) {
            throw new IllegalArgumentException("Duplicate extension: " + id);
        }
    }

    void require(ResourceLocation id) {
        if (!handlers.containsKey(id)) throw new IllegalStateException("Missing required extension: " + id);
    }

    Handler get(ResourceLocation id) { return handlers.get(id); }
    Collection<Handler> ordered() { return ordered; }
}
