package io.wifi.starrailexpress.api.registry;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import java.util.*;
import java.util.function.Predicate;
import org.slf4j.LoggerFactory;

public final class RoleDataPackReloadListener implements SimpleSynchronousResourceReloadListener {
    private static final Set<String> FIELDS = Set.of("$schema", "load_mode", "legacy_aliases", "faction",
            "spawn", "components", "skills", "state_slot", "win_predicate");
    private static final Set<String> SPAWN = Set.of("weight", "max_count", "min_players", "incompatible_roles");
    private static final Set<String> SKILL = Set.of("slot", "handler", "cooldown_ticks", "initial_charges", "show_on_hud");
    public static final String DIRECTORY = "sre_roles";
    public record Entry(ResourceLocation id, String status, List<String> lineage, String codeProvider,
                        String errorDetail, JsonObject data, RoleFileDefinition definition) {}

    @Override public ResourceLocation getFabricId() { return SreRoleRegistries.id("role_data_loader"); }
    @Override public void onResourceManagerReload(ResourceManager manager) {
        RolePacks.seal();
        Map<ResourceLocation, Entry> result = new TreeMap<>();
        var stacks = manager.listResourceStacks(DIRECTORY, path -> path.getPath().endsWith(".json"));
        stacks.forEach((path, resources) -> {
            var id = key(path);
            List<String> lineage = new ArrayList<>();
            JsonObject data = null;
            try {
                for (var resource : resources) {
                    lineage.add(resource.sourcePackId() + "/" + path);
                    try (var reader = resource.openAsReader()) {
                        var layer = JsonParser.parseReader(reader).getAsJsonObject();
                        String mode = mode(layer);
                        lineage.set(lineage.size() - 1, lineage.getLast() + " [" + mode + "]");
                        data = merge(data, layer);
                    }
                }
                if (data != null) resolveOptionalItems(data, BuiltInRegistries.ITEM::containsKey);
                result.put(id, parse(id, data, lineage));
            } catch (Exception failure) {
                result.put(id, invalid(id, lineage, failure));
            }
        });
        RolePacks.stage(Map.copyOf(result));
    }

    public static ResourceLocation key(ResourceLocation path) {
        return ResourceLocation.fromNamespaceAndPath(path.getNamespace(),
                path.getPath().substring(DIRECTORY.length() + 1, path.getPath().length() - 5));
    }

    private static void fields(JsonObject object, Set<String> allowed, String path) {
        for (var name : object.keySet()) if (!allowed.contains(name))
            throw new IllegalArgumentException(path + name + ": unknown field");
    }

    static String mode(JsonObject layer) {
        fields(layer, FIELDS, "");
        if (layer.has("spawn")) fields(layer.getAsJsonObject("spawn"), SPAWN, "spawn.");
        if (layer.has("skills")) {
            int index = 0;
            for (var skill : layer.getAsJsonArray("skills"))
                fields(skill.getAsJsonObject(), SKILL, "skills[" + index++ + "].");
        }
        return layer.has("load_mode") ? layer.get("load_mode").getAsString() : "replace";
    }

    /** Spawn merges field by field. A component value is atomic, including an explicit null tombstone. */
    public static JsonObject merge(JsonObject base, JsonObject layer) {
        switch (mode(layer)) {
            case "disabled": return null;
            case "replace": return layer.deepCopy();
            case "merge": break;
            default: throw new IllegalArgumentException("load_mode: " + layer.get("load_mode"));
        }
        if (base == null) throw new IllegalArgumentException("load_mode: merge without a base");
        JsonObject out = base.deepCopy();
        layer.entrySet().forEach(e -> {
            String key = e.getKey();
            if (key.equals("load_mode")) return;
            if (key.equals("components") || key.equals("spawn")) {
                JsonObject fields = out.has(key) ? out.getAsJsonObject(key) : new JsonObject();
                e.getValue().getAsJsonObject().entrySet().forEach(field -> {
                    if (key.equals("components") && field.getValue().isJsonNull()) fields.remove(field.getKey());
                    else fields.add(field.getKey(), field.getValue().deepCopy());
                });
                out.add(key, fields);
            } else out.add(key, e.getValue().deepCopy());
        });
        return out;
    }

    // Resolve the merged server data once so validation, purchase limits and the client snapshot share row indices.
    static void resolveOptionalItems(JsonObject data, Predicate<ResourceLocation> registered) {
        var components = data.getAsJsonObject("components");
        if (components == null) return;
        var shop = components.getAsJsonObject("starrailexpress:shop_catalog");
        if (shop == null || !shop.has("entries")) return;
        var rows = shop.getAsJsonArray("entries").iterator();
        while (rows.hasNext()) {
            var row = rows.next().getAsJsonObject();
            var optional = row.remove("optional");
            if (optional == null) continue;
            if (!optional.isJsonPrimitive() || !optional.getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException("shop_catalog.entries.optional must be a boolean");
            }
            if (optional.getAsBoolean()) {
                var entry = RoleComponents.Entry.CODEC.parse(JsonOps.INSTANCE, row).getOrThrow();
                if (!registered.test(entry.item())) rows.remove();
            }
        }
    }

    static Entry parse(ResourceLocation id, JsonObject data, List<String> lineage) {
        var source = RolePacks.provider(id);
        if (data == null) return new Entry(id, "DISABLED", List.copyOf(lineage), source, "", null, null);
        var definition = RoleFileDefinition.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow();
        definition.validate();
        return new Entry(id, lineage.size() > 1 ? "OVERRIDDEN" : "ACTIVE",
                List.copyOf(lineage), source, "", data, definition);
    }

    static Entry invalid(ResourceLocation id, List<String> lineage, Throwable error) {
        LoggerFactory.getLogger("sre/roles").error("INVALID {} {}: {}", id, lineage, error.toString());
        return new Entry(id, "INVALID", List.copyOf(lineage), RolePacks.provider(id), error.toString(), null, null);
    }
}
