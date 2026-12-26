// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.effects;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.CanMoveInTimeStopS2CPacket;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.awt.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class TimeStopEffect extends MobEffect {
    public record FrozenAnchor(Vec3 pos, float yRot, float xRot) {}

    // Server thread only. Passive time-stop immunity does not confer ownership.
    private record KnifeReturn(ResourceKey<Level> dimension, Vec3 position) {}
    private static UUID initiator;
    private static KnifeReturn lastKnifeKill;

    public static List<UUID> canMovePlayers = new CopyOnWriteArrayList<>();
    public static Map<UUID, Vec3> clientPositions = new ConcurrentHashMap<>();
    private static final Map<UUID, FrozenAnchor> SERVER_FROZEN_ANCHORS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SNAP_BACK_TICK = new ConcurrentHashMap<>();
    private static final double MOVE_DRIFT_EPSILON_SQR = 1.0E-4;
    private static final double PACKET_DRIFT_EPSILON_SQR = 2.5E-3;
    private static final long SNAP_BACK_COOLDOWN_TICKS = 4L;

    private static final ResourceLocation MAID_SAKUYA_ROLE_ID =
            ResourceLocation.fromNamespaceAndPath("th_redhouse", "maid_sakuya");
    private static final ResourceLocation CLOCKMAKER_ROLE_ID =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "clockmaker");

    public static int freezeTime = 0;
    public static int freezeStatedTime = 0;
    public static int freezeMaxTime = 0;

    public TimeStopEffect() { super(MobEffectCategory.NEUTRAL, Color.white.getRGB()); }

    @Override public boolean isEnabled(FeatureFlagSet featureFlagSet) { return true; }

    /**
     * 判定角色是否在他人发动的时停中拥有被动免疫移动权（当前仅女仆咲夜与钟表匠）。
     */
    public static boolean isRoleImmuneToTimeStop(SRERole role) {
        return role != null && isRoleImmuneToTimeStop(role.identifier());
    }

    public static boolean isRoleImmuneToTimeStop(ResourceLocation roleId) {
        return roleId != null
                && (MAID_SAKUYA_ROLE_ID.equals(roleId) || CLOCKMAKER_ROLE_ID.equals(roleId));
    }

    public static boolean isPlayerFrozen(Player player) {
        return player != null && player.hasEffect(ModEffects.TIME_STOP)
                && !canMovePlayers.contains(player.getUUID());
    }

    private static void addCanMovePlayer(UUID uuid) {
        if (uuid != null && !canMovePlayers.contains(uuid)) {
            canMovePlayers.add(uuid);
        }
    }

    public static boolean tryTriggerStart(ServerPlayer serverPlayer, int time, Component displaySkillTitle) {
        if (serverPlayer == null || time <= 0 || freezeTime > 0 || serverPlayer.hasEffect(ModEffects.TIME_STOP))
            return false;
        triggerStart(serverPlayer, time, displaySkillTitle);
        return true;
    }

    public static void triggerStart(ServerPlayer serverPlayer, int time, Component displaySkillTitle) {
        canMovePlayers.clear();
        SERVER_FROZEN_ANCHORS.clear();
        LAST_SNAP_BACK_TICK.clear();
        initiator = serverPlayer.getUUID();
        lastKnifeKill = null;
        addCanMovePlayer(initiator);
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        var broadcastMessage = displaySkillTitle;
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverPlayer.level());
        gameTimeComponent.setTime(gameTimeComponent.time + time);
        ServerPlayNetworking.send(serverPlayer, new TriggerStatusBarPayload("Time_Stop"));
        serverPlayer.serverLevel().players().forEach(player -> {
            player.stopUsingItem();
            if (player.isSleeping()) { player.stopSleeping(); }
            player.playNotifySound(NRSounds.TIME_STOP, SoundSource.PLAYERS, 1.0F, 1.0F);
            BroadcastCommand.BroadcastMessage(player, broadcastMessage);
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                if (!WorldModifierComponent.KEY.get(player.level()).isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
                    addCanMovePlayer(player.getUUID());
                }
            } else if (isRoleImmuneToTimeStop(gameWorldComponent.getRole(player))) {
                addCanMovePlayer(player.getUUID());
            }
        });
        List<UUID> canMoveSnapshot = List.copyOf(canMovePlayers);
        serverPlayer.serverLevel().players().forEach(player -> {
            if (!canMovePlayers.contains(player.getUUID())) {
                SERVER_FROZEN_ANCHORS.put(player.getUUID(),
                        new FrozenAnchor(player.position(), player.getYRot(), player.getXRot()));
                player.setSprinting(false);
                player.setDeltaMovement(Vec3.ZERO);
                player.hurtMarked = true;
            }
            // 先下发本次白名单快照，再施加 TIME_STOP 效果，避免客户端在窗口期内读取到上一次残留白名单。
            ServerPlayNetworking.send(player, new CanMoveInTimeStopS2CPacket(canMoveSnapshot, time));
            player.addEffect(new MobEffectInstance((ModEffects.TIME_STOP), time, 0, false, false, false));
        });
        MinecraftServer server = serverPlayer.getServer();
        ServerTickRateManager serverTickRateManager = server.tickRateManager();
        freezeTime = time;
        serverTickRateManager.setFrozen(true);
    }

    public static void tickServerFreeze(MinecraftServer server) {
        if (server == null || freezeTime <= 0) {
            return;
        }
        freezeTime--;
        if (freezeTime > 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (!isPlayerFrozen(player)) {
                    continue;
                }
                player.setSprinting(false);
                if (player.getDeltaMovement().lengthSqr() > 1.0E-7) {
                    player.setDeltaMovement(Vec3.ZERO);
                    player.hurtMarked = true;
                }
                if (player.isPassenger()) {
                    continue;
                }
                FrozenAnchor anchor = SERVER_FROZEN_ANCHORS.computeIfAbsent(player.getUUID(),
                        id -> new FrozenAnchor(player.position(), player.getYRot(), player.getXRot()));
                if (player.position().distanceToSqr(anchor.pos()) > MOVE_DRIFT_EPSILON_SQR) {
                    snapToAnchor(player, anchor);
                }
            }
            return;
        }
        finishTimeStop(server, true);
    }

    public static void onFrozenMovePacket(ServerPlayer player, ServerboundMovePlayerPacket packet) {
        if (!isPlayerFrozen(player)) {
            return;
        }
        player.setSprinting(false);
        if (player.getDeltaMovement().lengthSqr() > 1.0E-7) {
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
        }
        if (player.isPassenger()) {
            return;
        }
        FrozenAnchor anchor = SERVER_FROZEN_ANCHORS.computeIfAbsent(player.getUUID(),
                id -> new FrozenAnchor(player.position(), player.getYRot(), player.getXRot()));
        boolean packetDrifted = false;
        if (packet != null && packet.hasPosition()) {
            double dx = packet.getX(anchor.pos().x) - anchor.pos().x;
            double dy = packet.getY(anchor.pos().y) - anchor.pos().y;
            double dz = packet.getZ(anchor.pos().z) - anchor.pos().z;
            packetDrifted = (dx * dx + dy * dy + dz * dz) > PACKET_DRIFT_EPSILON_SQR;
        }
        boolean serverDrifted = player.position().distanceToSqr(anchor.pos()) > MOVE_DRIFT_EPSILON_SQR;
        if (packetDrifted || serverDrifted) {
            long now = player.level().getGameTime();
            Long last = LAST_SNAP_BACK_TICK.get(player.getUUID());
            if (serverDrifted || last == null || now - last >= SNAP_BACK_COOLDOWN_TICKS) {
                snapToAnchor(player, anchor);
            }
        }
    }

    private static void snapToAnchor(ServerPlayer player, FrozenAnchor anchor) {
        player.connection.teleport(anchor.pos().x, anchor.pos().y, anchor.pos().z, anchor.yRot(), anchor.xRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        LAST_SNAP_BACK_TICK.put(player.getUUID(), player.level().getGameTime());
    }

    public static void onPlayerDeath(Player victim, Player killer, ResourceLocation reason) {
        if (freezeTime <= 0 || initiator == null) return;
        if (initiator.equals(victim.getUUID())) {
            clearKnifeReturn();
        } else if (killer instanceof ServerPlayer player && initiator.equals(player.getUUID())
                && GameConstants.DeathReasons.KNIFE.equals(reason) && GameUtils.isPlayerAliveAndSurvival(player)) {
            lastKnifeKill = new KnifeReturn(player.level().dimension(), player.position());
        }
    }

    private static void clearKnifeReturn() {
        initiator = null;
        lastKnifeKill = null;
    }

    private static void finishTimeStop(MinecraftServer server, boolean applyEndInvisibility) {
        UUID owner = initiator;
        KnifeReturn destination = lastKnifeKill;
        clearKnifeReturn();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (destination != null && player.getUUID().equals(owner)
                    && player.level().dimension().equals(destination.dimension())
                    && GameUtils.isPlayerAliveAndSurvival(player)) {
                Vec3 pos = destination.position();
                if (player.isPassenger()) player.stopRiding();
                player.connection.teleport(pos.x, pos.y, pos.z, player.getYRot(), player.getXRot());
                player.setDeltaMovement(Vec3.ZERO);
                player.resetFallDistance();
                player.hurtMarked = true;
            }
            if (applyEndInvisibility && canMovePlayers.contains(player.getUUID())) {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 5, 0, false, false, false));
            }
            ServerPlayNetworking.send(player, new RemoveStatusBarPayload("Time_Stop"));
            ServerPlayNetworking.send(player, new CanMoveInTimeStopS2CPacket(List.of(), 0));
        }
        canMovePlayers.clear();
        SERVER_FROZEN_ANCHORS.clear();
        LAST_SNAP_BACK_TICK.clear();
        server.tickRateManager().setFrozen(false);
    }

    public static void forceStop(MinecraftServer server) {
        clearKnifeReturn();
        freezeTime = 0;
        freezeStatedTime = 0;
        freezeMaxTime = 0;
        effectStatedTime = 0;
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                player.removeEffect(ModEffects.TIME_STOP);
                ServerPlayNetworking.send(player, new RemoveStatusBarPayload("Time_Stop"));
                ServerPlayNetworking.send(player, new CanMoveInTimeStopS2CPacket(List.of(), 0));
            }
            server.tickRateManager().setFrozen(false);
        }
        canMovePlayers.clear();
        SERVER_FROZEN_ANCHORS.clear();
        LAST_SNAP_BACK_TICK.clear();
        clientPositions.clear();
    }

    public static void resetServerState(MinecraftServer server) {
        forceStop(server);
    }

    @Override public boolean applyEffectTick(LivingEntity livingEntity, int i) {
        return super.applyEffectTick(livingEntity, i);
    }

    @Override public void removeAttributeModifiers(AttributeMap attributeMap) {
        // 不在此处清空全局静态状态：时停期间任意玩家死亡或效果被清除时都会触发该方法，
        // 若清空会导致全局 canMovePlayers / clientPositions 在时停尚未结束时被破坏。
        super.removeAttributeModifiers(attributeMap);
    }

    public static int effectStatedTime = 0;

    @Override public void onEffectStarted(LivingEntity livingEntity, int i) { super.onEffectStarted(livingEntity, i); }
}
