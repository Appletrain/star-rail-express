// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block_entity.DevilRouletteTableEntity;
import org.agmas.noellesroles.content.entity.*;
public class ModEntities {
    public static final EntityType<RoleMineEntity> ROLE_MINE_ENTITY_ENTITY_TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "cube"),
            EntityType.Builder.of(RoleMineEntity::new, MobCategory.MISC).sized(0.75f, 0.75f).build(null));
    public static final EntityType<WheelchairEntity> WHEELCHAIR = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("wheelchair"), EntityType.Builder.of(WheelchairEntity::new, MobCategory.MISC).sized(0.8f, 1.6f)
                    .build(null));
    public static final EntityType<WheelchairFieldItemEntity> WHEELCHAIR_FIELD_ITEM = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("wheelchair_field_item"), EntityType.Builder
                    .<WheelchairFieldItemEntity>of(WheelchairFieldItemEntity::new, MobCategory.MISC).sized(0.25f, 0.25f)
                    .build(null));
    @SuppressWarnings("deprecation")
    public static final EntityType<SmokeGrenadeEntity> SMOKE_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "smoke_grenade"),
            FabricEntityTypeBuilder.<SmokeGrenadeEntity>create(MobCategory.MISC, SmokeGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<IncendiaryGrenadeEntity> INCENDIARY_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("incendiary_grenade"),
            FabricEntityTypeBuilder.<IncendiaryGrenadeEntity>create(MobCategory.MISC, IncendiaryGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<SlimeGrenadeEntity> SLIME_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("slime_grenade"),
            FabricEntityTypeBuilder.<SlimeGrenadeEntity>create(MobCategory.MISC, SlimeGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<WallBreakGrenadeEntity> WALL_BREAK_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("wall_break_grenade"),
            FabricEntityTypeBuilder.<WallBreakGrenadeEntity>create(MobCategory.MISC, WallBreakGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<ThrowingKnifeEntity> THROWING_KNIFE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "throwing_knife"),
            FabricEntityTypeBuilder.<ThrowingKnifeEntity>create(MobCategory.MISC, ThrowingKnifeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.2F, 0.2F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<FlyingAxeEntity> FLYING_AXE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "flying_axe"),
            FabricEntityTypeBuilder.<FlyingAxeEntity>create(MobCategory.MISC, FlyingAxeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4F, 0.4F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<DanmukuEntity> DANMUKU = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "danmuku"),
            FabricEntityTypeBuilder.<DanmukuEntity>create(MobCategory.MISC, DanmukuEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4F, 0.4F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<ChlorineBombEntity> CHLORINE_BOMB = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "chlorine_bomb"),
            FabricEntityTypeBuilder.<ChlorineBombEntity>create(MobCategory.MISC, ChlorineBombEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<PoisonGasTankEntity> POISON_GAS_TANK_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "poison_gas_tank"),
            FabricEntityTypeBuilder.<PoisonGasTankEntity>create(MobCategory.MISC, PoisonGasTankEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<PoisonGasCloudEntity> POISON_GAS_CLOUD_ENTITY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "poison_gas_cloud"),
            FabricEntityTypeBuilder.<PoisonGasCloudEntity>create(MobCategory.MISC, PoisonGasCloudEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.5F)).trackRangeBlocks(64).trackedUpdateRate(1).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<HurricaneEntity> HURRICANE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("hurricane"), FabricEntityTypeBuilder.<HurricaneEntity>create(MobCategory.MISC, HurricaneEntity::new)
                    .dimensions(EntityDimensions.fixed(2.5F, 6.0F)).trackRangeBlocks(96).trackedUpdateRate(1).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<MummyEntity> MUMMY = Registry.register(BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("mummy"),
            FabricEntityTypeBuilder.<MummyEntity>create(MobCategory.CREATURE, MummyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.95F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<PurifyBombEntity> PURIFY_BOMB = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "purify_bomb"),
            FabricEntityTypeBuilder.<PurifyBombEntity>create(MobCategory.MISC, PurifyBombEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<MudTrapEntity> MUD_TRAP = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "mud_trap"),
            FabricEntityTypeBuilder.<MudTrapEntity>create(MobCategory.MISC, MudTrapEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.1F)).trackRangeBlocks(32).trackedUpdateRate(20).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<TrapperNetEntity> TRAPPER_NET = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "trapper_net"),
            FabricEntityTypeBuilder.<TrapperNetEntity>create(MobCategory.MISC, TrapperNetEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 0.6F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<TripwireTrapEntity> TRIPWIRE_TRAP = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "tripwire_trap"),
            FabricEntityTypeBuilder.<TripwireTrapEntity>create(MobCategory.MISC, TripwireTrapEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.1F)).trackRangeBlocks(32).trackedUpdateRate(20).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<PigeonEntity> PIGEON = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "pigeon"),
            FabricEntityTypeBuilder.<PigeonEntity>create(MobCategory.MISC, PigeonEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.9F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<PuppeteerBodyEntity> PUPPETEER_BODY = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "puppeteer_body"),
            FabricEntityTypeBuilder.<PuppeteerBodyEntity>create(MobCategory.MISC, PuppeteerBodyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<SaltedFishBodyEntity> SALTED_FISH_BODY = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("salted_fish_body"), FabricEntityTypeBuilder
                    .<SaltedFishBodyEntity>create(MobCategory.MISC, SaltedFishBodyEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0F, 0.25F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<DoomedSinnerBodyEntity> DOOMED_SINNER_BODY = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("doomed_sinner_body"), FabricEntityTypeBuilder
                    .<DoomedSinnerBodyEntity>create(MobCategory.MISC, DoomedSinnerBodyEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0F, 0.25F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<UndeadEntity> UNDEAD = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("undead"), FabricEntityTypeBuilder.<UndeadEntity>create(MobCategory.MISC, UndeadEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<MorphlingKnifeDummyEntity> MORPHLING_KNIFE_DUMMY = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("morphling_knife_dummy"), FabricEntityTypeBuilder
                    .<MorphlingKnifeDummyEntity>create(MobCategory.MISC, MorphlingKnifeDummyEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6F, 1.8F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<LockEntity> LOCK_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "lock"),
            FabricEntityTypeBuilder.<LockEntity>create(MobCategory.MISC, LockEntity::new)
                    .dimensions(EntityDimensions.fixed(0.2F, 0.2F)).trackRangeBlocks(32).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<FlashGrenadeEntity> FLASH_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "flash_grenade"),
            FabricEntityTypeBuilder.<FlashGrenadeEntity>create(MobCategory.MISC, FlashGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<KuiXiPuppetEntity> KUIXI_PUPPET = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("kuixi_puppet"), FabricEntityTypeBuilder.create(MobCategory.MISC, KuiXiPuppetEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.8f)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<DecoyGrenadeEntity> DECOY_GRENADE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "decoy_grenade"),
            FabricEntityTypeBuilder.<DecoyGrenadeEntity>create(MobCategory.MISC, DecoyGrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<YouluAnchorEntity> YOULU_ANCHOR = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "youlu_anchor"),
            FabricEntityTypeBuilder.<YouluAnchorEntity>create(MobCategory.MISC, YouluAnchorEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.5F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<YouluSmokeWaveEntity> YOULU_SMOKE_WAVE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "youlu_smoke_wave"),
            FabricEntityTypeBuilder.<YouluSmokeWaveEntity>create(MobCategory.MISC, YouluSmokeWaveEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.5F)).trackRangeBlocks(64).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<YouluSmokeBallEntity> YOULU_SMOKE_BALL = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "youlu_smoke_ball"),
            FabricEntityTypeBuilder.<YouluSmokeBallEntity>create(MobCategory.MISC, YouluSmokeBallEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.5F)).trackRangeBlocks(64).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<SilenceTotemEntity> SILENCE_TOTEM = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "silence_totem"),
            FabricEntityTypeBuilder.<SilenceTotemEntity>create(MobCategory.MISC, SilenceTotemEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(32).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<FlareEntity> FLARE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "flare"),
            FabricEntityTypeBuilder.<FlareEntity>create(MobCategory.MISC, FlareEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeBlocks(4).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<io.wifi.starrailexpress.content.entity.NoteEntity> GIANT_NOTE = Registry.register(
                    BuiltInRegistries.ENTITY_TYPE, Noellesroles.id("giant_note"),
                    FabricEntityTypeBuilder.<io.wifi.starrailexpress.content.entity.NoteEntity>create(MobCategory.MISC,
                            io.wifi.starrailexpress.content.entity.NoteEntity::new)
                            .dimensions(EntityDimensions.fixed(2.5F, 2.5F)).trackRangeBlocks(128).trackedUpdateRate(10).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<DevilRouletteTableEntity.TableTextDisplay> TABLE_TEXT_DISpLAY = Registry.register(
                    BuiltInRegistries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
                            "table_text_display"), FabricEntityTypeBuilder.<DevilRouletteTableEntity.TableTextDisplay>create(
                            MobCategory.MISC, DevilRouletteTableEntity.TableTextDisplay::new).trackRangeBlocks(32).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<DevilRouletteTableEntity.TableItemDisplay> TABLE_ITEM_DISPLAY = Registry.register(
                    BuiltInRegistries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
                            "table_item_display"), FabricEntityTypeBuilder.<DevilRouletteTableEntity.TableItemDisplay>create(
                            MobCategory.MISC, DevilRouletteTableEntity.TableItemDisplay::new).trackRangeBlocks(32).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<RollingStoneEntity> ROLLING_STONE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("rolling_stone"),
            FabricEntityTypeBuilder.<RollingStoneEntity>create(MobCategory.MISC, RollingStoneEntity::new)
                    .dimensions(EntityDimensions.fixed(2.0F, 2.0F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<RollingLogEntity> ROLLING_LOG = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("rolling_log"),
            FabricEntityTypeBuilder.<RollingLogEntity>create(MobCategory.MISC, RollingLogEntity::new)
                    .dimensions(EntityDimensions.fixed(2.0F, 2.0F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<RainbowHorseEntity> RAINBOW_HORSE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("rainbow_horse"),
            FabricEntityTypeBuilder.<RainbowHorseEntity>create(MobCategory.MISC, RainbowHorseEntity::new)
                    .dimensions(EntityDimensions.fixed(1.4F, 1.6F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<CanyuesaHorseEntity> CANYUESA_HORSE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("canyuesa_horse"),
            FabricEntityTypeBuilder.<CanyuesaHorseEntity>create(MobCategory.MISC, CanyuesaHorseEntity::new)
                    .dimensions(EntityDimensions.fixed(1.4F, 1.6F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<SuperPigHorseEntity> SUPER_PIG_HORSE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("super_pig_horse"),
            FabricEntityTypeBuilder.<SuperPigHorseEntity>create(MobCategory.MISC, SuperPigHorseEntity::new)
                    .dimensions(EntityDimensions.fixed(1.8F, 2.0F)).trackRangeBlocks(128).trackedUpdateRate(2).build());
    @SuppressWarnings("deprecation")
    public static final EntityType<MovingPlatformEntity> MOVING_PLATFORM = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Noellesroles.id("moving_platform"), FabricEntityTypeBuilder
                    .<MovingPlatformEntity>create(MobCategory.MISC, MovingPlatformEntity::new)
                    .dimensions(EntityDimensions.fixed(1.0F, 0.2F)).trackRangeBlocks(64).trackedUpdateRate(1).build());
    public static void init() {
        FabricDefaultAttributeRegistry.register(WHEELCHAIR, WheelchairEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PUPPETEER_BODY, LivingEntity.createLivingAttributes());
        FabricDefaultAttributeRegistry.register(SALTED_FISH_BODY,
                io.wifi.starrailexpress.content.entity.PlayerBodyEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(DOOMED_SINNER_BODY,
                io.wifi.starrailexpress.content.entity.PlayerBodyEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(PIGEON, PigeonEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(KUIXI_PUPPET, KuiXiPuppetEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(MUMMY, net.minecraft.world.entity.monster.Husk.createAttributes());
        FabricDefaultAttributeRegistry.register(UNDEAD, UndeadEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(MORPHLING_KNIFE_DUMMY, MorphlingKnifeDummyEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(RAINBOW_HORSE, RainbowHorseEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(CANYUESA_HORSE, CanyuesaHorseEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SUPER_PIG_HORSE, SuperPigHorseEntity.createAttributes());
    }
}
