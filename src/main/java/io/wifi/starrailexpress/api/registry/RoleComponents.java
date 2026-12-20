package io.wifi.starrailexpress.api.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.Optional;

/** Immutable role component values. Persistent codecs also supply the registry-aware wire codecs. */
public final class RoleComponents {
    private RoleComponents() {}

    public record Policy(boolean lockedWhileAlive,
            List<String> immuneReasons,
            ResourceLocation vetoPredicate) {
        public static final Codec<Policy> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("locked_while_alive", false).forGetter(Policy::lockedWhileAlive),
                Codec.STRING.listOf().optionalFieldOf("immune_reasons", List.of()).forGetter(Policy::immuneReasons),
                ResourceLocation.CODEC.optionalFieldOf("veto_predicate").forGetter((Policy row) -> Optional.ofNullable(row.vetoPredicate()))).apply(i, (lockedWhileAlive, immuneReasons, vetoPredicate) -> new Policy(lockedWhileAlive, immuneReasons, vetoPredicate.orElse(null))));
    }

    public static final DataComponentType<Policy> POLICY = DataComponentType.<Policy>builder().persistent(Policy.CODEC).build();

    public record Modifier(ResourceLocation item,
            ResourceLocation itemTag,
            float multiplier) {
        public static final Codec<Modifier> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("item").forGetter((Modifier row) -> Optional.ofNullable(row.item())),
                ResourceLocation.CODEC.optionalFieldOf("item_tag").forGetter((Modifier row) -> Optional.ofNullable(row.itemTag())),
                Codec.floatRange(0, Float.MAX_VALUE).fieldOf("multiplier").forGetter(Modifier::multiplier)).apply(i, (item, itemTag, multiplier) -> new Modifier(item.orElse(null), itemTag.orElse(null), multiplier)));
    }

    public record Cooldown(List<Modifier> modifiers) {
        public static final Codec<Cooldown> CODEC = RecordCodecBuilder.create(i -> i.group(
                Modifier.CODEC.listOf().optionalFieldOf("modifiers", List.of()).forGetter(Cooldown::modifiers)).apply(i, Cooldown::new));
    }

    public static final DataComponentType<Cooldown> COOLDOWN = DataComponentType.<Cooldown>builder().persistent(Cooldown.CODEC).build();

    public record Movement(float speedMultiplier,
            float jumpMultiplier,
            boolean allowSprint,
            boolean allowContainerWalk,
            boolean respectDynamicFreezeFlag) {
        public static final Codec<Movement> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("speed_multiplier", 1.0f).forGetter(Movement::speedMultiplier),
                Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("jump_multiplier", 1.0f).forGetter(Movement::jumpMultiplier),
                Codec.BOOL.optionalFieldOf("allow_sprint", true).forGetter(Movement::allowSprint),
                Codec.BOOL.optionalFieldOf("allow_container_walk", false).forGetter(Movement::allowContainerWalk),
                Codec.BOOL.optionalFieldOf("respect_dynamic_freeze_flag", true).forGetter(Movement::respectDynamicFreezeFlag)).apply(i, Movement::new));
    }

    public static final DataComponentType<Movement> MOVEMENT = DataComponentType.<Movement>builder().persistent(Movement.CODEC).build();

    public record Interaction(boolean captureAcceptedItemUse,
            boolean ignoreFakePlayers,
            ResourceLocation onAcceptedUseHandler,
            ResourceLocation onFishingRetrieveHandler) {
        public static final Codec<Interaction> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("capture_accepted_item_use", false).forGetter(Interaction::captureAcceptedItemUse),
                Codec.BOOL.optionalFieldOf("ignore_fake_players", true).forGetter(Interaction::ignoreFakePlayers),
                ResourceLocation.CODEC.optionalFieldOf("on_accepted_use_handler").forGetter((Interaction row) -> Optional.ofNullable(row.onAcceptedUseHandler())),
                ResourceLocation.CODEC.optionalFieldOf("on_fishing_retrieve_handler").forGetter((Interaction row) -> Optional.ofNullable(row.onFishingRetrieveHandler()))).apply(i, (captureAcceptedItemUse, ignoreFakePlayers, onAcceptedUseHandler, onFishingRetrieveHandler) -> new Interaction(captureAcceptedItemUse, ignoreFakePlayers, onAcceptedUseHandler.orElse(null), onFishingRetrieveHandler.orElse(null))));
    }

    public static final DataComponentType<Interaction> AUDIT = DataComponentType.<Interaction>builder().persistent(Interaction.CODEC).build();

    public record Combat(float outgoingDamageMultiplier,
            float incomingDamageMultiplier,
            boolean canBreakLockedDoors,
            ResourceLocation deathGuardHandler) {
        public static final Codec<Combat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("outgoing_damage_multiplier", 1.0f).forGetter(Combat::outgoingDamageMultiplier),
                Codec.floatRange(0, Float.MAX_VALUE).optionalFieldOf("incoming_damage_multiplier", 1.0f).forGetter(Combat::incomingDamageMultiplier),
                Codec.BOOL.optionalFieldOf("can_break_locked_doors", false).forGetter(Combat::canBreakLockedDoors),
                ResourceLocation.CODEC.optionalFieldOf("death_guard_handler").forGetter((Combat row) -> Optional.ofNullable(row.deathGuardHandler()))).apply(i, (outgoingDamageMultiplier, incomingDamageMultiplier, canBreakLockedDoors, deathGuardHandler) -> new Combat(outgoingDamageMultiplier, incomingDamageMultiplier, canBreakLockedDoors, deathGuardHandler.orElse(null))));
    }

    public static final DataComponentType<Combat> COMBAT = DataComponentType.<Combat>builder().persistent(Combat.CODEC).build();

    public record Entry(ResourceLocation item,
            int cost,
            int maxPurchases,
            String offerId) {
        public Entry(ResourceLocation item, int cost, int maxPurchases) {
            this(item, cost, maxPurchases, null);
        }

        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Entry::item),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("cost").forGetter(Entry::cost),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("max_purchases", Integer.MAX_VALUE).forGetter(Entry::maxPurchases),
                Codec.STRING.optionalFieldOf("offer_id").forGetter((Entry row) -> Optional.ofNullable(row.offerId())))
                .apply(i, (item, cost, limit, id) -> new Entry(item, cost, limit, id.orElse(null))));
    }

    public record Shop(int initialCoins,
            List<Entry> entries) {
        public Shop { entries = List.copyOf(entries); }
        public static final Codec<Shop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("initial_coins", -1).forGetter(Shop::initialCoins),
                Entry.CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(Shop::entries)).apply(i, Shop::new));
    }

    public static final DataComponentType<Shop> SHOP = DataComponentType.<Shop>builder().persistent(Shop.CODEC).build();

    public record Container(int maxHotbarWeapons,
            List<ResourceLocation> restrictedItemTags,
            ResourceLocation customSlotHandler) {
        public static final Codec<Container> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("max_hotbar_weapons", -1).forGetter(Container::maxHotbarWeapons),
                ResourceLocation.CODEC.listOf().optionalFieldOf("restricted_item_tags", List.of()).forGetter(Container::restrictedItemTags),
                ResourceLocation.CODEC.optionalFieldOf("custom_slot_handler").forGetter((Container row) -> Optional.ofNullable(row.customSlotHandler()))).apply(i, (maxHotbarWeapons, restrictedItemTags, customSlotHandler) -> new Container(maxHotbarWeapons, restrictedItemTags, customSlotHandler.orElse(null))));
    }

    public static final DataComponentType<Container> CONTAINER = DataComponentType.<Container>builder().persistent(Container.CODEC).build();

    public record Audio(String voiceChannelPolicy,
            boolean audibleToGhostsOnly,
            List<ResourceLocation> suppressAmbienceIds) {
        public static final Codec<Audio> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("voice_channel_policy", "").forGetter(Audio::voiceChannelPolicy),
                Codec.BOOL.optionalFieldOf("audible_to_ghosts_only", false).forGetter(Audio::audibleToGhostsOnly),
                ResourceLocation.CODEC.listOf().optionalFieldOf("suppress_ambience_ids", List.of()).forGetter(Audio::suppressAmbienceIds)).apply(i, Audio::new));
    }

    public static final DataComponentType<Audio> AUDIO = DataComponentType.<Audio>builder().persistent(Audio.CODEC).build();

    public record Perception(ResourceLocation profileId,
            ResourceLocation ownerOnlyDisplayTag) {
        public static final Codec<Perception> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("profile_id").forGetter((Perception row) -> Optional.ofNullable(row.profileId())),
                ResourceLocation.CODEC.optionalFieldOf("owner_only_display_tag").forGetter((Perception row) -> Optional.ofNullable(row.ownerOnlyDisplayTag()))).apply(i, (profileId, ownerOnlyDisplayTag) -> new Perception(profileId.orElse(null), ownerOnlyDisplayTag.orElse(null))));
    }

    public static final DataComponentType<Perception> PERCEPTION = DataComponentType.<Perception>builder().persistent(Perception.CODEC).build();

    public record Visibility(boolean showInIntroduceScreen,
            String requiredConfigFlag,
            int sortWeight) {
        public static final Codec<Visibility> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("show_in_introduce_screen", true).forGetter(Visibility::showInIntroduceScreen),
                Codec.STRING.optionalFieldOf("required_config_flag", "").forGetter(Visibility::requiredConfigFlag),
                Codec.INT.optionalFieldOf("sort_weight", 100).forGetter(Visibility::sortWeight)).apply(i, Visibility::new));
    }

    public static final DataComponentType<Visibility> VISIBILITY = DataComponentType.<Visibility>builder().persistent(Visibility.CODEC).build();

    static void bootstrap(RoleBootstrap.Context context) {
        context.registerComponentType(SreRoleRegistries.id("role_change_policy"), POLICY);
        context.registerComponentType(SreRoleRegistries.id("cooldown_rule"), COOLDOWN);
        context.registerComponentType(SreRoleRegistries.id("movement_input_rule"), MOVEMENT);
        context.registerComponentType(SreRoleRegistries.id("interaction_audit"), AUDIT);
        context.registerComponentType(SreRoleRegistries.id("combat_rule"), COMBAT);
        context.registerComponentType(SreRoleRegistries.id("shop_catalog"), SHOP);
        context.registerComponentType(SreRoleRegistries.id("container_policy"), CONTAINER);
        context.registerComponentType(SreRoleRegistries.id("voice_and_audio_rule"), AUDIO);
        context.registerComponentType(SreRoleRegistries.id("client_perception"), PERCEPTION);
        context.registerComponentType(SreRoleRegistries.id("catalog_visibility"), VISIBILITY);
    }
}
