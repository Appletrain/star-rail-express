// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.warlock;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AllowOobImmunity;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModEffects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class WarlockDomainManager {
    public static final double DOMAIN_X = 0.5D;
    public static final double DOMAIN_Y = 200.0D;
    public static final double DOMAIN_Z = -20000.5D;
    public static final int DURATION_TICKS = 25 * 20;
    public static final int MAX_VICTIMS = 1;
    private static final int BOUND_RADIUS = 15;
    private static final int BOUND_HEIGHT = 10;
    private static final Map<UUID, ActiveDomain> ACTIVE = new HashMap<>();
    private static final Map<UUID, OfflineReturn> PENDING_OFFLINE_RETURNS = new ConcurrentHashMap<>();
    private static boolean hooksRegistered;
    private WarlockDomainManager() {
    }
    private record ReturnPos(double x, double y, double z, float yaw, float pitch) {
    }
    private record OfflineReturn(ResourceKey<Level> dimension, double x, double y, double z, float yaw, float pitch) {
    }
    private static final class ActiveDomain {
        final UUID warlock;
        final ServerLevel level;
        final long endTick;
        final Map<UUID, ReturnPos> returnPositions = new HashMap<>();
        final Set<UUID> victims = new LinkedHashSet<>();
        ActiveDomain(UUID warlock, ServerLevel level, long endTick) {
            this.warlock = warlock;
            this.level = level;
            this.endTick = endTick;
        }
    }
    public static void register() {
        if (hooksRegistered)
            return;
        hooksRegistered = true;
        ServerTickEvents.END_SERVER_TICK.register(WarlockDomainManager::tickAll);
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            for (UUID warlock : new ArrayList<>(ACTIVE.keySet())) { forceEnd(warlock, serverLevel.getServer()); }
        });
        AllowOobImmunity.EVENT.register(player -> {
            if (player == null)
                return false;
            UUID uuid = player.getUUID();
            if (isInDomain(uuid))
                return true;
            return PENDING_OFFLINE_RETURNS.containsKey(uuid) && isInsideDomainBounds(player);
        });
        ServerDisconnect.round((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null)
                return;
            UUID uuid = sp.getUUID();
            for (ActiveDomain domain : ACTIVE.values()) {
                ReturnPos pos = domain.returnPositions.get(uuid);
                if (pos != null) {
                    PENDING_OFFLINE_RETURNS.put(uuid, new OfflineReturn(
                            domain.level.dimension(), pos.x(), pos.y(), pos.z(), pos.yaw(), pos.pitch()));
                    removeDomainEffects(sp);
                }
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null)
                return;
            OfflineReturn pending = PENDING_OFFLINE_RETURNS.remove(player.getUUID());
            boolean inBounds = isInsideDomainBounds(player);
            if (pending == null && !inBounds)
                return;
            removeDomainEffects(player);
            if (pending != null && inBounds && !player.isSpectator()) {
                ServerLevel targetLevel = server.getLevel(pending.dimension());
                if (targetLevel == null) { targetLevel = player.serverLevel(); }
                player.teleportTo(targetLevel, pending.x(), pending.y(), pending.z(),
                        Set.of(), pending.yaw(), pending.pitch());
                player.setDeltaMovement(0.0D, 0.0D, 0.0D);
                player.fallDistance = 0.0F;
                player.displayClientMessage(Component.translatable("message.noellesroles.warlock.domain_end")
                        .withStyle(ChatFormatting.GRAY), true);
            }
        });
    }
    public static boolean open(ServerPlayer warlock, WarlockPlayerComponent comp, ServerPlayer victim) {
        if (!ACTIVE.isEmpty() || isInDomain(warlock.getUUID())
                || (victim != null && isInDomain(victim.getUUID()))) {
            warlock.displayClientMessage(Component.translatable("message.noellesroles.warlock.domain_busy")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (victim == null || !GameUtils.isPlayerAliveAndSurvival(victim)) {
            warlock.displayClientMessage(Component.translatable("message.noellesroles.warlock.domain_no_victims")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerLevel level = warlock.serverLevel();
        WarlockDomainSceneBuilder.buildOnce(level, BlockPos.containing(DOMAIN_X, DOMAIN_Y, DOMAIN_Z));
        ActiveDomain domain = new ActiveDomain(warlock.getUUID(), level, level.getGameTime() + DURATION_TICKS);
        domain.returnPositions.put(warlock.getUUID(), new ReturnPos(
                warlock.getX(), warlock.getY(), warlock.getZ(), warlock.getYRot(), warlock.getXRot()));
        domain.returnPositions.put(victim.getUUID(), new ReturnPos(
                victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), victim.getXRot()));
        domain.victims.add(victim.getUUID());
        // Register active domain membership before teleporting so any synchronous OOB hook already sees immunity.
        ACTIVE.put(warlock.getUUID(), domain);
        try {
            pullIn(domain, warlock, DOMAIN_X, DOMAIN_Z, true);
            pullIn(domain, victim, DOMAIN_X + 8.0D, DOMAIN_Z, false);
        } catch (RuntimeException failure) {
            ACTIVE.remove(warlock.getUUID());
            throw failure;
        }
        // 保留诅咒标记直至领域结束（并确保至少持续到领域结束），以便域内击杀触发咒杀赏金
        comp.cursedPlayers.merge(victim.getUUID(), domain.endTick, Math::max);
        comp.essences.remove(victim.getUUID());
        comp.domainOpen = true;
        comp.domainEndTick = domain.endTick;
        comp.sync();
        level.playSound(null, BlockPos.containing(DOMAIN_X, DOMAIN_Y, DOMAIN_Z),
                SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0F, 0.5F);
        warlock.displayClientMessage(Component.translatable("message.noellesroles.warlock.domain_open")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        return true;
    }
    private static void pullIn(ActiveDomain domain, ServerPlayer player, double x, double z, boolean isWarlock) {
        player.stopSleeping();
        player.stopRiding();
        domain.returnPositions.put(player.getUUID(), new ReturnPos(
                player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        float yaw = (float) (Math.atan2(DOMAIN_Z - z, DOMAIN_X - x) * 180.0D / Math.PI) - 90.0F;
        player.teleportTo(domain.level, x, DOMAIN_Y + 1.0D, z, Set.of(), yaw, 0.0F);
        player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        player.fallDistance = 0.0F;
        player.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 20, 0, false, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.NOSTALGIST_BACKWORLD, DURATION_TICKS + 40, 0, false, false, false));
        if (isWarlock) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION_TICKS, 0, false, false, false));
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, DURATION_TICKS, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, DURATION_TICKS, 0, false, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, DURATION_TICKS, 0, false, false, true));
            sendDomainTitle(player);
        }
    }
    private static void sendDomainTitle(ServerPlayer player) {
        Component title = Component.translatable("message.noellesroles.warlock.domain_title")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
        Component subtitle = Component.translatable("message.noellesroles.warlock.domain_subtitle")
                .withStyle(ChatFormatting.GRAY);
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
    }
    private static void tickAll(MinecraftServer server) {
        if (ACTIVE.isEmpty())
            return;
        for (UUID warlockUuid : new ArrayList<>(ACTIVE.keySet())) {
            ActiveDomain domain = ACTIVE.get(warlockUuid);
            if (domain == null)
                continue;
            tick(domain, server);
        }
    }
    private static void tick(ActiveDomain domain, MinecraftServer server) {
        ServerLevel level = domain.level;
        long gameTime = level.getGameTime();
        ServerPlayer warlock = server.getPlayerList().getPlayer(domain.warlock);
        boolean warlockDown = warlock == null || !GameUtils.isPlayerAliveAndSurvival(warlock);
        boolean victimsGone = domain.victims.stream().map(uuid -> server.getPlayerList().getPlayer(uuid))
                .noneMatch(p -> p != null && GameUtils.isPlayerAliveAndSurvival(p));
        if (gameTime >= domain.endTick || warlockDown || victimsGone) {
            end(domain, server, warlockDown);
            return;
        }
        AABB bounds = domainBounds();
        for (UUID uuid : domain.returnPositions.keySet()) {
            ServerPlayer participant = server.getPlayerList().getPlayer(uuid);
            if (participant != null && GameUtils.isPlayerAliveAndSurvival(participant)) {
                GameUtils.limitPlayerToBox(participant, bounds);
            }
        }
        if (gameTime % 10 == 0) {
            level.sendParticles(ParticleTypes.ASH, DOMAIN_X, DOMAIN_Y + 3.0D, DOMAIN_Z, 30, 10.0D, 2.5D, 10.0D, 0.01D);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, DOMAIN_X, DOMAIN_Y + 1.2D, DOMAIN_Z, 2, 6.0D, 0.4D, 6.0D, 0.0D);
        }
    }
    private static void removeDomainEffects(ServerPlayer player) {
        player.removeEffect(ModEffects.NOSTALGIST_BACKWORLD);
        player.removeEffect(MobEffects.DARKNESS);
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(ModEffects.SKILL_BANED);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
    }
    private static void end(ActiveDomain domain, MinecraftServer server, boolean brokenByDeath) {
        ServerLevel level = domain.level;
        try {
            for (Map.Entry<UUID, ReturnPos> entry : domain.returnPositions.entrySet()) {
                UUID participantUuid = entry.getKey();
                ServerPlayer participant = server.getPlayerList().getPlayer(participantUuid);
                ReturnPos pos = entry.getValue();
                if (participant == null || participant.hasDisconnected()) {
                    PENDING_OFFLINE_RETURNS.put(participantUuid, new OfflineReturn(
                            level.dimension(), pos.x(), pos.y(), pos.z(), pos.yaw(), pos.pitch()));
                    continue;
                }
                PENDING_OFFLINE_RETURNS.remove(participantUuid);
                removeDomainEffects(participant);
                if (!participant.isSpectator()) {
                    participant.teleportTo(level, pos.x(), pos.y(), pos.z(), Set.of(), pos.yaw(), pos.pitch());
                    participant.setDeltaMovement(0.0D, 0.0D, 0.0D);
                    participant.fallDistance = 0.0F;
                    participant.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 15, 0, false, false, false));
                    participant.displayClientMessage(Component.translatable(brokenByDeath
                                    ? "message.noellesroles.warlock.domain_broken"
                                    : "message.noellesroles.warlock.domain_end").withStyle(ChatFormatting.GRAY), true);
                }
            }
            for (PlayerBodyEntity body : level.getEntities(TMMEntities.PLAYER_BODY, domainBounds().inflate(8.0D), e -> true)) {
                UUID owner = body.getPlayerUuid();
                ReturnPos pos = owner == null ? null : domain.returnPositions.get(owner);
                if (pos != null) { body.teleportTo(pos.x(), pos.y(), pos.z()); }
            }
            ServerPlayer warlock = server.getPlayerList().getPlayer(domain.warlock);
            if (warlock != null) {
                WarlockPlayerComponent comp = WarlockPlayerComponent.KEY.getNullable(warlock);
                if (comp != null) {
                    for (UUID victimUuid : domain.victims) {
                        comp.cursedPlayers.remove(victimUuid);
                    }
                    comp.domainOpen = false;
                    comp.domainEndTick = 0;
                    comp.sync();
                }
            }
        } finally {
            ACTIVE.remove(domain.warlock);
        }
    }
    public static void forceEnd(UUID warlockUuid, MinecraftServer server) {
        ActiveDomain domain = ACTIVE.get(warlockUuid);
        if (domain != null) { end(domain, server, false); }
    }
    public static boolean isInDomain(UUID playerUuid) {
        for (ActiveDomain domain : ACTIVE.values()) {
            if (domain.returnPositions.containsKey(playerUuid))
                return true;
        }
        return false;
    }
    private static boolean isInsideDomainBounds(Player player) {
        return player != null && domainBounds().inflate(4.0D).contains(player.position());
    }
    private static AABB domainBounds() {
        return new AABB(DOMAIN_X - BOUND_RADIUS, DOMAIN_Y - 2, DOMAIN_Z - BOUND_RADIUS,
                DOMAIN_X + BOUND_RADIUS, DOMAIN_Y + BOUND_HEIGHT, DOMAIN_Z + BOUND_RADIUS);
    }
}
