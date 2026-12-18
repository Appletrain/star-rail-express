// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.noise_maker;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.EarlyKillPlayer;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class NoiseMakerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<NoiseMakerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "noise_maker"), NoiseMakerPlayerComponent.class, NoiseMakerPlayerComponent::new);
    private final Player player;
    public boolean isActive = true;
    public int cooldown = 0;
    private static final long PUSH_KILL_CREDIT_MS = 8000L;
    private static final Map<UUID, PushCredit> PUSH_CREDITS = new ConcurrentHashMap<>();
    static {
        EarlyKillPlayer.FIND_KILLER_EVENT.register((victim, originalKiller, deathReason, force) -> {
            if (force || originalKiller != null) { return null; }
            if (!(victim instanceof ServerPlayer serverVictim)
                    || !GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) { return null; }
            PushCredit credit = PUSH_CREDITS.get(serverVictim.getUUID());
            if (credit == null || System.currentTimeMillis() - credit.timeMs > PUSH_KILL_CREDIT_MS) {
                PUSH_CREDITS.remove(serverVictim.getUUID());
                return null;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverVictim.level());
            if (!gameWorld.isRunning()) {
                PUSH_CREDITS.clear();
                return null;
            }
            PUSH_CREDITS.remove(serverVictim.getUUID());
            ServerPlayer pusher = serverVictim.serverLevel().getServer().getPlayerList().getPlayer(credit.pusherUuid);
            if (pusher == null || pusher.level() != serverVictim.level()
                    || !gameWorld.isRole(pusher, ModRoles.NOISEMAKER)
                    || !GameUtils.isPlayerAliveAndSurvival(pusher)) {
                return null;
            }
            return pusher;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            PUSH_CREDITS.entrySet().removeIf(e -> e.getKey().equals(id) || e.getValue().pusherUuid().equals(id));
        });
        OnGameEnd.EVENT.register((level, gameWorld) -> PUSH_CREDITS.clear());
        GameInitializeEvent.EVENT.register((level, gameWorld, readyPlayers) -> PUSH_CREDITS.clear());
    }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.isActive = true;
        this.cooldown = 0;
        if (this.player != null && !this.player.level().isClientSide()) {
            UUID id = this.player.getUUID();
            PUSH_CREDITS.entrySet().removeIf(e -> e.getKey().equals(id) || e.getValue().pusherUuid().equals(id));
        }
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public NoiseMakerPlayerComponent(Player player) { this.player = player; }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) { KEY.sync(this.player); }
    }
    public void clientTick() {
        if (this.cooldown > 1) {
            this.cooldown--;
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.NOISEMAKER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (!gameWorld.isRunning() && this.cooldown > 0) {
                this.cooldown = 0;
                sync();
            }
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            if (cooldown % 20 == 0 || cooldown == 0) { sync(); }
        }
    }
    private boolean canUseAbility(ServerPlayer serverPlayer) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        return gameWorldComponent.isRunning() && gameWorldComponent.isSkillAvailable
                && gameWorldComponent.isRole(serverPlayer, ModRoles.NOISEMAKER)
                && GameUtils.isPlayerAliveAndSurvival(serverPlayer);
    }
    public boolean tryUseAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !canUseAbility(serverPlayer)) return false;
        useAbility();
        return true;
    }
    public void useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !canUseAbility(serverPlayer)) return;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        serverPlayer.addEffect(new MobEffectInstance(MobEffects.LUCK, 120, 0, false, false, false));
        Component msg = Component.translatable("gui.noellesroles.noisemaker.ability").withStyle(ChatFormatting.AQUA,
                ChatFormatting.BOLD);
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        serverPlayer.level().playSound(null, serverPlayer.blockPosition(), SoundEvents.NOTE_BLOCK_HARP.value(),
                SoundSource.PLAYERS, 2F, 0F);
        for (ServerPlayer p : serverPlayer.serverLevel().players()) {
            if (p.isSpectator())
                continue;
            if (!p.getUUID().equals(player.getUUID())) {
                if (p.distanceTo(player) <= 15) {
                    if (gameWorldComponent.isRole(p, ModRoles.WIND_YAOSE))
                        continue;
                    p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, false, false, false));
                }
                p.displayClientMessage(msg, true);
            }
        }
        serverPlayer.displayClientMessage(msg, true);
        NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
        Vec3 lookFlat = new Vec3(serverPlayer.getLookAngle().x, 0, serverPlayer.getLookAngle().z);
        if (lookFlat.lengthSqr() > 1.0e-4) {
            lookFlat = lookFlat.normalize();
            double swRange = cfg.noisemakerShockwaveRange;
            int stunTicks = GameConstants.getInTicks(0, cfg.noisemakerStunSeconds);
            for (Player target : serverPlayer.serverLevel().players()) {
                if (target.equals(player) || !GameUtils.isPlayerAliveAndSurvival(target))
                    continue;
                if (Math.abs(target.getY() - serverPlayer.getY()) > 2 || !serverPlayer.hasLineOfSight(target)) continue;
                Vec3 to = new Vec3(target.getX() - serverPlayer.getX(), 0, target.getZ() - serverPlayer.getZ());
                double dist = to.length();
                if (dist > swRange || dist < 1.0e-4)
                    continue;
                if (lookFlat.dot(to.scale(1.0 / dist)) < 0.3D)
                    continue;
                if (PlayerRuleEvents.ALLOW_SHOCKWAVE_PUSH.invoker().allow(target)) {
                    double strength = cfg.noisemakerShockwaveKnockback;
                    target.push(to.x / dist * strength, 0.42D, to.z / dist * strength);
                    if (target instanceof ServerPlayer stp) {
                        markShockwavePushed(stp, serverPlayer);
                        stp.hurtMarked = true;
                        if (stp.connection != null && !stp.hasDisconnected()) {
                            stp.connection.send(new ClientboundSetEntityMotionPacket(stp.getId(), stp.getDeltaMovement()));
                        }
                    }
                }
                target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, stunTicks, 0, false, true, true));
                target.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, stunTicks, 0, false, true, true));
                target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, stunTicks, 0, false, true, true));
            }
        }
        serverPlayer.serverLevel().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.5F, 1.0F);
        sync();
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isActive", this.isActive);
        tag.putInt("cooldown", this.cooldown);
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isActive = !tag.contains("isActive") || tag.getBoolean("isActive");
        this.cooldown = tag.getInt("cooldown");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    public static void markShockwavePushed(ServerPlayer target, ServerPlayer pusher) {
        if (target == null || pusher == null || target.getUUID().equals(pusher.getUUID())) { return; }
        PUSH_CREDITS.put(target.getUUID(), new PushCredit(pusher.getUUID(), System.currentTimeMillis()));
    }
    private record PushCredit(UUID pusherUuid, long timeMs) {
    }
}
