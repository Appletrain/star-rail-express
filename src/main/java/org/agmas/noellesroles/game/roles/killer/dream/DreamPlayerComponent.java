// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.dream;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class DreamPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DreamPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "dream"), DreamPlayerComponent.class, DreamPlayerComponent::new);
    public static final ResourceLocation DEATH_REASON_DREAM_AXE = Noellesroles.id("dream_axe");
    private static final ResourceLocation BERSERK_REACH_ID = Noellesroles.id("dream_berserk_reach");
    private static final DustParticleOptions BLOOD_DUST = new DustParticleOptions(new Vector3f(0.8f, 0.05f, 0.05f), 1.4f);
    private static final int FEAR_EFFECT_TICKS = 4 * 20;
    private static final int BOAT_MAX_RIDES = 2;
    static {
        OnPlayerDeathWithKiller.EVENT.register(DreamPlayerComponent::onKillFeedback);
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim instanceof ServerPlayer sp && !sp.level().isClientSide()) {
                DreamPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null) {
                    comp.discardOwnedBoat(sp.serverLevel());
                    comp.removeBerserkReach();
                }
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer instanceof ServerPlayer sp && !sp.level().isClientSide() && oldRole == ModRoles.DREAM) {
                DreamPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null) {
                    comp.discardOwnedBoat(sp.serverLevel());
                    comp.removeBerserkReach();
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp != null) {
                DreamPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null) {
                    comp.discardOwnedBoat(sp.serverLevel());
                    comp.removeBerserkReach();
                }
            }
        });
    }
    private final Player player;
    @Nullable
    private UUID boatUuid;
    private long boatEndTick;
    private int boatRideCount;
    public DreamPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public void sync() { KEY.sync(player); }
    @Override public void init() {
        boatUuid = null;
        boatEndTick = 0;
        boatRideCount = 0;
        removeBerserkReach();
        sync();
    }
    private void discardOwnedBoat(@Nullable ServerLevel level) {
        if (boatUuid != null && level != null) {
            Entity boat = level.getEntity(boatUuid);
            if (boat != null && !boat.isRemoved()) {
                boat.discard();
            }
        }
        boatUuid = null;
        boatEndTick = 0;
        boatRideCount = 0;
    }
    @Override public void clear() {
        if (player instanceof ServerPlayer sp) {
            discardOwnedBoat(sp.serverLevel());
        }
        init();
    }
    private static final java.util.Map<ResourceLocation, Float> VARIANTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Variants share Dream's mask, boat, audio and kill feedback. Damage is added before attack charge. */
    public static void registerVariant(ResourceLocation id, float berserkSwordBonus) {
        VARIANTS.put(id, berserkSwordBonus);
    }

    public static boolean isDreamRole(ResourceLocation id) {
        return id != null && (ModRoles.DREAM_ID.equals(id) || VARIANTS.containsKey(id));
    }

    public static boolean isVariant(Player player) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        return role != null && VARIANTS.containsKey(role.identifier());
    }

    public static float swordBonus(ServerPlayer attacker) {
        if (!isBerserk(attacker)) return 0;
        var role = SREGameWorldComponent.KEY.get(attacker.level()).getRole(attacker);
        return role == null ? 0 : VARIANTS.getOrDefault(role.identifier(), 0f);
    }

    public boolean isActiveDream() {
        if (player == null || player.level().isClientSide()) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning() && (gameWorld.isRole(player, ModRoles.DREAM) || isVariant(player));
    }
    public static boolean isBerserk(Player p) {
        return io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY.get(p).getPsychoTicks() > 0;
    }
    public boolean isBerserk() { return isBerserk(player); }
    public static boolean activateMaskBerserk(ServerPlayer sp) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !(gameWorld.isRole(sp, ModRoles.DREAM) || isVariant(sp))
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        if (sp.getCooldowns().isOnCooldown(org.agmas.noellesroles.init.ModItems.DREAM_MASK)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.dream.mask_cooldown_simple")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY.get(sp).startPsycho()) { return false; }
        sp.getCooldowns().addCooldown(org.agmas.noellesroles.init.ModItems.DREAM_MASK,
                NoellesRolesConfig.HANDLER.instance().dreamMaskCooldownSeconds * 20);
        DreamPlayerComponent.KEY.get(sp).applyBerserkReach();
        ServerLevel level = sp.serverLevel();
        level.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 1.5f, 0.8f);
        level.sendParticles(BLOOD_DUST, sp.getX(), sp.getY() + 1.2d, sp.getZ(), 30, 0.5d, 0.7d, 0.5d, 0.02d);
        sp.displayClientMessage(Component.translatable("message.noellesroles.dream.berserk_start")
                .withStyle(ChatFormatting.DARK_RED), true);
        return true;
    }
    private void applyBerserkReach() {
        AttributeInstance attribute = player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (attribute != null && !attribute.hasModifier(BERSERK_REACH_ID)) {
            attribute.addTransientModifier(new AttributeModifier(BERSERK_REACH_ID, 1.0d, AttributeModifier.Operation.ADD_VALUE));
        }
    }
    private void removeBerserkReach() {
        AttributeInstance attribute = player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (attribute != null) { attribute.removeModifier(BERSERK_REACH_ID); }
    }
    public boolean placeBoat(ServerPlayer sp, Vec3 pos) {
        if (!isActiveDream() || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        ServerLevel level = sp.serverLevel();
        discardOwnedBoat(level);
        Boat boat = new Boat(net.minecraft.world.entity.EntityType.BOAT, level);
        boat.setVariant(Boat.Type.OAK);
        boat.setPos(pos.x, pos.y, pos.z);
        boat.setYRot(sp.getYRot());
        boat.addTag("sre.dream");
        if (!level.addFreshEntity(boat)) { return false; }
        boatUuid = boat.getUUID();
        boatRideCount = 0;
        boatEndTick = level.getGameTime() + NoellesRolesConfig.HANDLER.instance().dreamBoatDurationSeconds * 20L;
        level.playSound(null, boat.blockPosition(), SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 1.0f, 0.8f);
        return true;
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !isActiveDream()
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            discardOwnedBoat(sp.serverLevel());
            removeBerserkReach();
            return;
        }
        long gameTime = sp.level().getGameTime();
        tickBoat(sp, gameWorld, gameTime);
        if (isBerserk()) {
            applyBerserkReach();
            if (gameTime % 10 == 0) { tickFearAura(sp, gameWorld); }
        } else { removeBerserkReach(); }
    }
    private void tickFearAura(ServerPlayer sp, SREGameWorldComponent gameWorld) {
        var config = NoellesRolesConfig.HANDLER.instance();
        double maxDistance = config.dreamFearSightDistance;
        double tolerance = config.dreamFearSightRadius;
        for (ServerPlayer target : sp.serverLevel().players()) {
            if (target == sp || !GameUtils.isPlayerAliveAndSurvival(target) || gameWorld.isKillerTeam(target)) { continue; }
            if (sp.distanceToSqr(target) > maxDistance * maxDistance) { continue; }
            if (!canSee(target, sp, maxDistance, tolerance)) { continue; }
            target.addEffect(new MobEffectInstance(ModEffects.VISION_FOG, FEAR_EFFECT_TICKS, 2, false, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FEAR_EFFECT_TICKS, 0, false, false, false));
            target.addEffect(new MobEffectInstance(ModEffects.TREMBLE, FEAR_EFFECT_TICKS, 0, false, false, false));
        }
    }
    private static boolean canSee(ServerPlayer viewer, ServerPlayer target, double maxDistance, double toleranceRadius) {
        Vec3 eyePos = viewer.getEyePosition();
        Vec3 targetPos = target.getEyePosition();
        Vec3 toTarget = targetPos.subtract(eyePos);
        double distSqr = toTarget.lengthSqr();
        if (distSqr > maxDistance * maxDistance) { return false; }
        if (distSqr > 1.0e-4d) {
            Vec3 lookDir = viewer.getViewVector(1.0f).normalize();
            double along = toTarget.dot(lookDir);
            if (along <= 0.0d) { return false; }
            double perpSqr = distSqr - along * along;
            if (perpSqr > toleranceRadius * toleranceRadius) { return false; }
        }
        ClipContext context = new ClipContext(eyePos, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer);
        return viewer.level().clip(context).getType() == HitResult.Type.MISS;
    }
    private void tickBoat(ServerPlayer sp, SREGameWorldComponent gameWorld, long gameTime) {
        if (boatUuid == null) { return; }
        ServerLevel level = sp.serverLevel();
        Entity entity = level.getEntity(boatUuid);
        if (entity == null || entity.isRemoved() || gameTime >= boatEndTick) {
            if (entity != null && !entity.isRemoved()) { entity.discard(); }
            boatUuid = null;
            boatEndTick = 0;
            boatRideCount = 0;
            return;
        }
        double radius = NoellesRolesConfig.HANDLER.instance().dreamBoatRadius;
        for (ServerPlayer target : level.players()) {
            if (target == sp || !GameUtils.isPlayerAliveAndSurvival(target)) { continue; }
            if (target.getVehicle() == entity) {
                target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 15, 0, false, false, false));
                continue;
            }
            if (gameWorld.isKillerTeam(target)) { continue; }
            if (target.isPassenger()) { continue; }
            if (boatRideCount >= BOAT_MAX_RIDES || entity.getPassengers().size() >= 2) { continue; }
            if (target.distanceToSqr(entity) > radius * radius) { continue; }
            target.teleportTo(entity.getX(), entity.getY(), entity.getZ());
            if (target.startRiding(entity, true)) { boatRideCount++; }
        }
    }
    private static void onKillFeedback(Player victim, @Nullable Player killer, ResourceLocation deathReason) {
        if (!(victim instanceof ServerPlayer sv) || !(killer instanceof ServerPlayer sk) || sv == sk) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sv.level());
        if (!gameWorld.isRunning() || !(gameWorld.isRole(sk, ModRoles.DREAM) || isVariant(sk))) { return; }
        ServerLevel level = sv.serverLevel();
        level.sendParticles(BLOOD_DUST, sv.getX(), sv.getY() + 1.0d, sv.getZ(), 40, 0.4d, 0.6d, 0.4d, 0.05d);
        level.playSound(null, sv.blockPosition(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, SoundSource.PLAYERS, 2.0f, 0.8f);
        if (gameWorld.isRole(sv, ModRoles.LEATHER_PIG)) {
            int reward = NoellesRolesConfig.HANDLER.instance().dreamLeatherPigReward;
            SREPlayerShopComponent.KEY.get(sk).award(reward, LedgerCategory.KILL_BOUNTY);
            sk.displayClientMessage(Component.translatable("message.noellesroles.dream.leather_pig_reward", reward)
                    .withStyle(ChatFormatting.GOLD), false);
        }
    }
    public static void applyStun(ServerPlayer target, int ticks, int visionFogAmplifier) {
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, ticks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ticks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, ticks, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.VISION_FOG, ticks, visionFogAmplifier, false, false, false));
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
}
