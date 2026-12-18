// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.leather_pig;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.EarlyKillPlayer;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class LeatherPigPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<LeatherPigPlayerComponent> KEY = ModComponents.LEATHER_PIG;
    public static final ResourceLocation SKILL_ID = Noellesroles.id("leather_pig_frenzy");
    public static final float PIG_EYE_HEIGHT = EntityType.PIG.getDimensions().eyeHeight();
    public static final int FRENZY_COST = 150;
    public static final int FRENZY_TICKS = 30 * 20;
    public static final int COOLDOWN_SECONDS = 45;
    public static final double INSTINCT_RANGE = 40.0;
    private static final int HEARTBEAT_INTERVAL = 40;
    private static final int DISGUISE_RESYNC_INTERVAL = 20;
    private static final int DISGUISE_RESYNC_WINDOW = 100;
    private static final int FRENZY_RESYNC_INTERVAL = 200;
    private static final double PUSH_RANGE = 2;
    private static final double PUSH_STRENGTH = 0.9;
    private static final int PUSH_ATTRIBUTION_TICKS = 100;
    private static final Map<UUID, PushRecord> PUSHED = new ConcurrentHashMap<>();
    private static boolean eventsRegistered = false;
    private record PushRecord(UUID pusher, long expiryGameTime) {
    }
    private final Player player;
    public boolean disguised;
    public int frenzyTicks;
    private int disguiseResyncTicks;
    public LeatherPigPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public void sync() { KEY.sync(player); }
    private void syncSelf() {
        if (player instanceof ServerPlayer sp) { KEY.syncWith(sp, sp.asComponentProvider(), this, this); }
    }
    @Override public void init() {
        boolean dirty = disguised || frenzyTicks > 0;
        setDisguised(false);
        frenzyTicks = 0;
        disguiseResyncTicks = 0;
        if (this.player != null) {
            UUID selfId = this.player.getUUID();
            PUSHED.entrySet().removeIf(e -> e.getKey().equals(selfId) || e.getValue().pusher().equals(selfId));
        }
        if (dirty) { sync(); }
    }
    @Override public void clear() { init(); }
    public boolean isDisguised() { return disguised; }
    private void setDisguised(boolean value) {
        if (disguised == value) { return; }
        disguised = value;
        player.refreshDimensions();
    }
    public static boolean isDisguised(Player player) {
        if (player == null) { return false; }
        LeatherPigPlayerComponent component = KEY.getNullable(player);
        return component != null && component.disguised;
    }
    public boolean isFrenzyActive() { return frenzyTicks > 0; }
    public boolean useSkill(ServerPlayer sp) {
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRole(sp, ModRoles.LEATHER_PIG)) { return false; }
        if (frenzyTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.leather_pig.already_active")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance < FRENZY_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds_money", FRENZY_COST)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        shop.award(-FRENZY_COST, LedgerCategory.MODIFIER_EFFECT);
        frenzyTicks = FRENZY_TICKS;
        syncSelf();
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.7f, 0.8f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.leather_pig.frenzy_start")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        return true;
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        boolean shouldDisguise = gameWorld.isRunning() && gameWorld.isRole(sp, ModRoles.LEATHER_PIG)
                && GameUtils.isPlayerAliveAndSurvival(sp);
        if (shouldDisguise != disguised) {
            setDisguised(shouldDisguise);
            disguiseResyncTicks = DISGUISE_RESYNC_WINDOW;
            sync();
        } else if (disguiseResyncTicks > 0) {
            disguiseResyncTicks--;
            if (disguiseResyncTicks % DISGUISE_RESYNC_INTERVAL == 0) { sync(); }
        }
        if (frenzyTicks <= 0) { return; }
        if (!shouldDisguise) {
            frenzyTicks = 0;
            syncSelf();
            return;
        }
        frenzyTicks--;
        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 10, 2, true, false, true));
        sp.addEffect(new MobEffectInstance(ModEffects.INFINITE_STAMINA, 10, 2, true, false, true));
        pushPlayersOnPath(sp);
        int elapsed = FRENZY_TICKS - frenzyTicks;
        if (elapsed % HEARTBEAT_INTERVAL == 0) {
            sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0f, 1.1f);
        }
        sp.serverLevel().sendParticles(ParticleTypes.CLOUD, sp.getX(), sp.getY() + 0.25, sp.getZ(), 2, 0.1, 0.1, 0.1, 0.1);
        if (frenzyTicks == 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.leather_pig.frenzy_end")
                    .withStyle(ChatFormatting.AQUA), true);
            syncSelf();
            return;
        }
        if (frenzyTicks % FRENZY_RESYNC_INTERVAL == 0) { syncSelf(); }
    }
    @Override public void clientTick() {
        if (frenzyTicks > 0) { frenzyTicks--; }
    }
    private void pushPlayersOnPath(ServerPlayer sp) {
        long now = sp.level().getGameTime();
        for (ServerPlayer target : sp.serverLevel().getEntitiesOfClass(ServerPlayer.class,
                sp.getBoundingBox().inflate(PUSH_RANGE), p -> p != sp && GameUtils.isPlayerAliveAndSurvival(p))) {
            double dx = target.getX() - sp.getX();
            double dz = target.getZ() - sp.getZ();
            double lenSq = dx * dx + dz * dz;
            if (lenSq < 1.0e-4) {
                float yawRad = sp.getYRot() * Mth.DEG_TO_RAD;
                dx = -Mth.sin(yawRad);
                dz = Mth.cos(yawRad);
                lenSq = 1.0;
            }
            double inv = 1.0 / Math.sqrt(lenSq);
            double vy = target.onGround() ? 0.42 : target.getDeltaMovement().y;
            target.setDeltaMovement(dx * inv * PUSH_STRENGTH, vy, dz * inv * PUSH_STRENGTH);
            target.hurtMarked = true;
            PUSHED.put(target.getUUID(), new PushRecord(sp.getUUID(), now + PUSH_ATTRIBUTION_TICKS));
        }
    }
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        EarlyKillPlayer.FIND_KILLER_EVENT.register((victim, originalKiller, reason, force) -> {
            if (force)
                return null;
            if (originalKiller != null) { return null; }
            if (!GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)) { return null; }
            if (!(victim instanceof ServerPlayer serverVictim)) { return null; }
            PushRecord record = PUSHED.get(serverVictim.getUUID());
            if (record == null) { return null; }
            if (serverVictim.level().getGameTime() > record.expiryGameTime()) {
                PUSHED.remove(serverVictim.getUUID());
                return null;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverVictim.level());
            if (!gameWorld.isRunning()) { return null; }
            SRERole victimRole = gameWorld.getRole(serverVictim);
            if (victimRole == null || !victimRole.isInnocent()) { return null; }
            Player pusher = serverVictim.level().getPlayerByUUID(record.pusher());
            if (!(pusher instanceof ServerPlayer)) { return null; }
            if (!gameWorld.isRole(pusher, ModRoles.LEATHER_PIG) || !GameUtils.isPlayerAliveAndSurvival(pusher)) { return null; }
            PUSHED.remove(serverVictim.getUUID());
            return pusher;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            PUSHED.entrySet().removeIf(e -> e.getKey().equals(id) || e.getValue().pusher().equals(id));
        });
        OnGameEnd.EVENT.register((level, gameWorld) -> PUSHED.clear());
        GameInitializeEvent.EVENT.register((level, gameWorld, readyPlayers) -> PUSHED.clear());
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return true; }
    @Override
    public void writeToSyncNbtWithPlayer(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup, ServerPlayer recipient) {
        tag.putBoolean("disguised", disguised);
        if (recipient == this.player) { tag.putInt("frenzyTicks", frenzyTicks); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("disguised", disguised);
        tag.putInt("frenzyTicks", frenzyTicks);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        setDisguised(tag.getBoolean("disguised"));
        frenzyTicks = tag.getInt("frenzyTicks");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
