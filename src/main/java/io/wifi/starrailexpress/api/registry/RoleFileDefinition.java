package io.wifi.starrailexpress.api.registry;

import com.google.gson.*;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Decode after resolving the complete low-to-high resource stack. */
public record RoleFileDefinition(ResourceLocation faction, List<ResourceLocation> aliases, Spawn spawn,
                                 List<Skill> skills, Optional<ResourceLocation> stateSlot,
                                 Optional<ResourceLocation> winPredicate, DataComponentMap components) {
    private static final Codec<Integer> COUNT = Codec.intRange(0, Integer.MAX_VALUE);
    public record Spawn(int weight, int minPlayers, int maxCount, List<ResourceLocation> incompatible) {
        static final Spawn EMPTY = new Spawn(100, 4, 1, List.of());
        static final Codec<Spawn> CODEC = RecordCodecBuilder.create(i -> i.group(
                COUNT.optionalFieldOf("weight", 100).forGetter(Spawn::weight),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("min_players", 4).forGetter(Spawn::minPlayers),
                COUNT.optionalFieldOf("max_count", 1).forGetter(Spawn::maxCount),
                ResourceLocation.CODEC.listOf().optionalFieldOf("incompatible_roles", List.of()).forGetter(Spawn::incompatible)
        ).apply(i, Spawn::new));
    }

    public record Skill(String slot, ResourceLocation handler, int cooldown, int charges, boolean hud) {
        static final Set<String> SLOTS = Set.of("primary_g", "secondary_shift_g", "passive_tick",
                "on_kill", "on_death", "on_task_complete");
        static final Codec<Skill> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.validate(s -> SLOTS.contains(s) ? DataResult.success(s)
                        : DataResult.error(() -> "skills.slot: " + s)).fieldOf("slot").forGetter(Skill::slot),
                ResourceLocation.CODEC.fieldOf("handler").forGetter(Skill::handler),
                COUNT.optionalFieldOf("cooldown_ticks", 0).forGetter(Skill::cooldown),
                Codec.intRange(-1, Integer.MAX_VALUE).optionalFieldOf("initial_charges", -1).forGetter(Skill::charges),
                Codec.BOOL.optionalFieldOf("show_on_hud", true).forGetter(Skill::hud)
        ).apply(i, Skill::new));
    }

    private static Codec<DataComponentMap> componentsCodec(java.util.function.Function<ResourceLocation, DataComponentType<?>> types) {
        return Codec.unboundedMap(ResourceLocation.CODEC, Codec.PASSTHROUGH).comapFlatMap(raw -> {
            var values = DataComponentMap.builder();
            for (var entry : raw.entrySet()) {
                var type = types.apply(entry.getKey());
                String path = "components." + entry.getKey();
                if (type == null || type.codec() == null) return DataResult.error(() -> path + ": unknown component");
                try {
                    decode(values, type, entry.getValue());
                } catch (RuntimeException ex) {
                    return DataResult.error(() -> path + ": " + ex.getMessage());
                }
            }
            return DataResult.success(values.build());
        }, RoleFileDefinition::encodeComponents);
    }

    private static <T> void decode(DataComponentMap.Builder out, DataComponentType<T> type, Dynamic<?> value) {
        out.set(type, type.codecOrThrow().parse(value).getOrThrow());
    }

    private static Map<ResourceLocation, Dynamic<?>> encodeComponents(DataComponentMap map) {
        Map<ResourceLocation, Dynamic<?>> out = new TreeMap<>();
        for (var component : map) {
            out.put(SreRoleRegistries.ROLE_COMPONENT_TYPE.getKey(component.type()),
                    new Dynamic<>(JsonOps.INSTANCE, component.encodeValue(JsonOps.INSTANCE).getOrThrow()));
        }
        return out;
    }

    public static final Codec<RoleFileDefinition> CODEC = codec(id ->
            SreRoleRegistries.resolve(SreRoleRegistries.ROLE_COMPONENT_TYPE, id));

    static Codec<RoleFileDefinition> codec(java.util.function.Function<ResourceLocation, DataComponentType<?>> types) {
        return RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("faction").forGetter(RoleFileDefinition::faction),
            ResourceLocation.CODEC.listOf().optionalFieldOf("legacy_aliases", List.of()).forGetter(RoleFileDefinition::aliases),
            Spawn.CODEC.optionalFieldOf("spawn", Spawn.EMPTY).forGetter(RoleFileDefinition::spawn),
            Skill.CODEC.listOf().optionalFieldOf("skills", List.of()).forGetter(RoleFileDefinition::skills),
            ResourceLocation.CODEC.optionalFieldOf("state_slot").forGetter(RoleFileDefinition::stateSlot),
            ResourceLocation.CODEC.optionalFieldOf("win_predicate").forGetter(RoleFileDefinition::winPredicate),
            componentsCodec(types).optionalFieldOf("components", DataComponentMap.EMPTY).forGetter(RoleFileDefinition::components)
        ).apply(i, RoleFileDefinition::new));
    }

    /** The remaining handler, item and slot references may be bound by later Fabric entrypoints. */
    void validateStructure() {
        require(faction.getNamespace().equals("starrailexpress")
                && Set.of("civilian", "vigilante", "killer", "loose_end").contains(faction.getPath()), "faction", faction);
        var seen = new HashSet<ResourceLocation>();
        var shop = components.get(RoleComponents.SHOP);
        if (shop != null) {
            var ids = new HashSet<String>();
            for (int i = 0; i < shop.entries().size(); i++) {
                String id = shop.entries().get(i).offerId();
                if (id == null) continue;
                io.wifi.starrailexpress.shop.OfferKey.requireId(id);
                require(ids.add(id), "components.shop_catalog.entries[" + i + "].offer_id", id);
            }
        }
        for (int i = 0; i < skills.size(); i++) {
            var id = skills.get(i).handler();
            require(seen.add(id), "skills[" + i + "].handler", id);
        }
    }

    void validate() {
        validateStructure();
        for (int i = 0; i < skills.size(); i++) {
            var id = skills.get(i).handler();
            require(SreRoleRegistries.resolve(SreRoleRegistries.ROLE_SKILL_HANDLER, id) != null, "skills[" + i + "].handler", id);
        }
        winPredicate.ifPresent(id -> require(SreRoleRegistries.resolve(SreRoleRegistries.WIN_PREDICATE, id) != null, "win_predicate", id));
        stateSlot.ifPresent(id -> require(io.wifi.starrailexpress.api.SparseRoleSlotKey.byId(id) != null, "state_slot", id));
        var policy = components.get(RoleComponents.POLICY);
        if (policy != null && policy.vetoPredicate() != null) {
            require(io.wifi.starrailexpress.event.RoleChangeGuard.veto(policy.vetoPredicate()) != null,
                    "components.role_change_policy.veto_predicate", policy.vetoPredicate());
        }
        var shop = components.get(RoleComponents.SHOP);
        if (shop != null) for (int i = 0; i < shop.entries().size(); i++) {
            var id = shop.entries().get(i).item();
            require(BuiltInRegistries.ITEM.containsKey(id), "components.shop_catalog.entries[" + i + "].item", id);
        }
        var cooldown = components.get(RoleComponents.COOLDOWN);
        if (cooldown != null) for (var m : cooldown.modifiers()) {
            require((m.item() == null) != (m.itemTag() == null), "components.cooldown_rule.modifiers", m);
            if (m.item() != null) require(BuiltInRegistries.ITEM.containsKey(m.item()), "cooldown_rule.item", m.item());
        }
        var container = components.get(RoleComponents.CONTAINER);
        if (container != null && container.customSlotHandler() != null) {
            require(RoleEquipment.hasRules(container.customSlotHandler()),
                    "container_policy.custom_slot_handler", container.customSlotHandler());
        }
        var audit = components.get(RoleComponents.AUDIT);
        if (audit != null) {
            if (audit.onAcceptedUseHandler() != null) require(RoleInteractions.hasUse(audit.onAcceptedUseHandler()),
                    "interaction_audit.on_accepted_use_handler", audit.onAcceptedUseHandler());
            if (audit.onFishingRetrieveHandler() != null) require(RoleInteractions.hasFishing(audit.onFishingRetrieveHandler()),
                    "interaction_audit.on_fishing_retrieve_handler", audit.onFishingRetrieveHandler());
        }
    }

    private static void require(boolean ok, String path, Object value) {
        if (!ok) throw new IllegalArgumentException(path + ": unknown or conflicting value " + value);
    }
}
