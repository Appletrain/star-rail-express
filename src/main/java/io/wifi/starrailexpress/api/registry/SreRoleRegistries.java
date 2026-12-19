package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.registry.RoleBootstrap.*;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class SreRoleRegistries {
    public static final Registry<DataComponentType<?>> ROLE_COMPONENT_TYPE = create("role_component_type");
    public static final Registry<RoleSkillHandler> ROLE_SKILL_HANDLER = create("role_skill_handler");
    public static final Registry<RoleWinPredicate> WIN_PREDICATE = create("win_predicate");
    private static final Map<ResourceKey<?>, String> SOURCES = new HashMap<>();
    // Minecraft registry entries cannot be removed safely. A partially written provider is inert.
    private static final Set<ResourceKey<?>> QUARANTINED = new HashSet<>();

    static void quarantine(ResourceKey<?> key, String source) {
        QUARANTINED.add(key);
        SOURCES.putIfAbsent(key, source);
    }

    static <T> T resolve(Registry<T> registry, ResourceLocation id) {
        return QUARANTINED.contains(ResourceKey.create(registry.key(), id)) ? null : registry.get(id);
    }

    private SreRoleRegistries() {}
    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("starrailexpress", path); }

    private static <T> Registry<T> create(String name) {
        ResourceKey<Registry<T>> key = ResourceKey.createRegistryKey(id(name));
        return FabricRegistryBuilder.createSimple(key).attribute(RegistryAttribute.SYNCED).buildAndRegister();
    }

    static <T> void add(Registry<T> registry, ResourceLocation id, T value, String source) {
        if (registry.containsKey(id)) throw new IllegalArgumentException("Duplicate " + registry.key() + " " + id);
        Registry.register(registry, id, value);
        SOURCES.put(ResourceKey.create(registry.key(), id), source + " / " + value.getClass().getName().split("/")[0]);
    }

    public static <T> String provenanceOf(Registry<T> registry, ResourceLocation id) {
        var key = ResourceKey.create(registry.key(), id);
        return QUARANTINED.contains(key) ? "QUARANTINED " + SOURCES.get(key) : SOURCES.get(key);
    }
}
