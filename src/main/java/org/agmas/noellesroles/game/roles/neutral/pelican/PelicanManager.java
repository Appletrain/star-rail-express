// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.pelican;
import io.wifi.starrailexpress.api.SwallowEvents;
import org.agmas.noellesroles.SwallowEconomyAudit;
import org.agmas.noellesroles.packet.PelicanStateS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import io.wifi.starrailexpress.api.SwallowEvents.SwallowPhase;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.infected.InfectedWinChecker;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.voice.NoellesrolesVoiceChatPlugin;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
public final class PelicanManager {
    private static final Map<UUID, UUID> pelicanByStashed = new ConcurrentHashMap<>();
    private static final Map<UUID, Deque<UUID>> stashedByPelican = new ConcurrentHashMap<>();
    private static final Map<UUID, GameType> stashedPreviousGameMode = new ConcurrentHashMap<>();
    private static final Set<UUID> stashedDead = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> pendingReleaseCleanup = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, GameType> pendingRestoreGameMode = new ConcurrentHashMap<>();
    // The local player's direct packet takes precedence over deferred host roster updates.
    private static volatile UUID clientCaptive;
    private static final Map<UUID, UUID> clientPelicanByStashed = new ConcurrentHashMap<>();
    private static final Map<UUID, Set<UUID>> clientStashedByPelican = new ConcurrentHashMap<>();
    private static boolean registered = false;
    private static int stashedStateSyncTicker = 0;
    private static final int STASHED_STATE_SYNC_INTERVAL_TICKS = 10;
    private PelicanManager() {
    }
    public static void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(PelicanManager::tick);
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayer sp && role != null
                    && role.identifier().equals(ModRoles.PELICAN.identifier())) {
                releaseAllForPelican(sp.getUUID(), sp.getServer());
            }
        });
        AllowOobImmunity.EVENT.register(PelicanManager::isStashed);
        AllowPlayerDeath.EVENT.register((victim, deathReason) ->
                !(isStashed(victim) && !canDieWhileStashed(deathReason)));
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) ->
                !(isStashed(victim) && !canDieWhileStashed(deathReason)));
        AfterShieldAllowPlayerDeath.EVENT.register((victim, deathReason) ->
                !(isStashed(victim) && !canDieWhileStashed(deathReason)));
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) ->
                !(isStashed(victim) && !canDieWhileStashed(deathReason)));
        OnKillPlayerTriggered.EVENT.register((victim, spawnBody, killer, deathReason, forceKill) -> {
            if (isStashed(victim) && !canDieWhileStashed(deathReason)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
        ServerDisconnect.round((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            UUID playerId = player.getUUID();
            if (stashedByPelican.containsKey(playerId)) {
                releaseAllForPelican(playerId, server);
            }
            if (pelicanByStashed.containsKey(playerId)) {
                pendingReleaseCleanup.add(playerId);
                GameType previousMode = stashedPreviousGameMode.get(playerId);
                if (previousMode != null) {
                    pendingRestoreGameMode.put(playerId, previousMode);
                }
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                if (gameWorld == null || !gameWorld.isRunning()) {
                    releasePlayer(player);
                } else {
                    UUID pelicanId = pelicanByStashed.get(playerId);
                    cleanupEffectsAndCamera(player);
                    if (pelicanId != null) {
                        syncPelicanComponentRemoval(server, pelicanId, playerId);
                    }
                }
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            UUID playerId = player.getUUID();
            boolean needsCleanup = pendingReleaseCleanup.remove(playerId);
            GameType restoreMode = pendingRestoreGameMode.remove(playerId);
            if (needsCleanup) {
                cleanupEffectsAndCamera(player);
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                if ((gameWorld == null || !gameWorld.isRunning())
                        && player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
                    GameType targetMode = (restoreMode == null || restoreMode == GameType.SPECTATOR)
                            ? GameType.ADVENTURE : restoreMode;
                    player.setGameMode(targetMode);
                }
            }
            if (stashedByPelican.containsKey(playerId)) {
                releaseAllForPelican(playerId, server);
            }
        });
    }
    public static boolean canDieWhileStashed(ResourceLocation deathReason) {
        if (deathReason == null) return false;
        return deathReason.equals(GameConstants.DeathReasons.PELICAN_EATEN)
                || deathReason.equals(GameConstants.DeathReasons.DISCONNECT)
                || deathReason.equals(GameConstants.DeathReasons.VOTED_OUT)
                || deathReason.equals(GameConstants.DeathReasons.GOD_COMMAND);
    }
    // Direct owner updates do not depend on tracking the pelican's entity or its deferred role sync.
    public static void syncClientCaptive(UUID playerId, UUID host) {
        clientCaptive = host == null ? null : playerId;
        if (host == null) clientPelicanByStashed.remove(playerId);
    }
    public static void syncClientBelly(UUID pelicanId, Collection<UUID> stashedIds) {
        if (pelicanId == null) return;
        Set<UUID> previous = clientStashedByPelican.remove(pelicanId);
        if (previous != null) {
            for (UUID prevId : previous) {
                clientPelicanByStashed.remove(prevId, pelicanId);
            }
        }
        if (stashedIds == null || stashedIds.isEmpty()) return;
        Set<UUID> next = ConcurrentHashMap.newKeySet();
        for (UUID id : stashedIds) {
            if (id != null) {
                next.add(id);
                clientPelicanByStashed.put(id, pelicanId);
            }
        }
        if (!next.isEmpty()) {
            clientStashedByPelican.put(pelicanId, next);
        }
    }
    public static boolean hasStashedForPelican(UUID pelicanId) {
        if (pelicanId == null) return false;
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        return belly != null && !belly.isEmpty();
    }
    private static void tick(ServerLevel world) {
        if (world.dimension() != Level.OVERWORLD)
            return;
        if (pelicanByStashed.isEmpty())
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning()) {
            releaseAllInWorld(world);
            return;
        }
        boolean syncCamera = false;
        if (stashedStateSyncTicker-- <= 0) {
            stashedStateSyncTicker = STASHED_STATE_SYNC_INTERVAL_TICKS;
            syncCamera = true;
        }
        MinecraftServer server = world.getServer();
        for (Map.Entry<UUID, UUID> entry : List.copyOf(pelicanByStashed.entrySet())) {
            UUID targetId = entry.getKey();
            UUID pelicanId = entry.getValue();
            ServerPlayer target = server.getPlayerList().getPlayer(targetId);
            ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
            if (target == null)
                continue;
            if (pelican == null || !gameWorld.isRole(pelican, ModRoles.PELICAN)
                    || !GameUtils.isPlayerAliveAndSurvival(pelican)) {
                releasePlayer(target);
                continue;
            }
            if (target.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) { target.setGameMode(GameType.SPECTATOR); }
            target.setInvisible(true);
            if (target.level() != pelican.level() || target.distanceToSqr(pelican) > 4.0D) {
                target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                        pelican.getYRot(), pelican.getXRot());
                syncCamera = true;
            }
            if (syncCamera) { target.connection.send(new ClientboundSetCameraPacket(pelican)); }
        }
    }
    public static void stashPlayer(ServerPlayer pelican, ServerPlayer target) {
        UUID pelicanId = pelican.getUUID();
        UUID targetId = target.getUUID();
        stashedDead.remove(targetId);
        pendingReleaseCleanup.remove(targetId);
        pendingRestoreGameMode.remove(targetId);
        stashedPreviousGameMode.put(targetId, target.gameMode.getGameModeForPlayer());
        pelicanByStashed.put(targetId, pelicanId);
        stashedByPelican.computeIfAbsent(pelicanId, id -> new ArrayDeque<>()).addLast(targetId);
        ServerPlayNetworking.send(target, new PelicanStateS2CPacket(true, pelicanId, pelican.getId()));
        SwallowEvents.SWALLOW_CHANGED.invoker().changed(target, pelicanId, SwallowPhase.ENTER);
        redirectExecutionerTargetsToPelican(targetId, pelican);
        target.stopRiding();
        target.setShiftKeyDown(false);
        target.setInvisible(true);
        target.setGameMode(GameType.SPECTATOR);
        target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                pelican.getYRot(), pelican.getXRot());
        target.connection.send(new ClientboundSetCameraPacket(pelican));
        try {
            DeathPenaltyComponent.KEY.get(target).setPenaltyWithCameraLimit(-1, pelican, true);
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed setting pelican camera penalty on {}", target.getScoreboardName(), e);
        }
        try {
            DefibrillatorComponent.KEY.get(target).init();
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed clearing defibrillator on {}", target.getScoreboardName(), e);
        }
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, Integer.MAX_VALUE, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, Integer.MAX_VALUE, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, Integer.MAX_VALUE, 0, false, false, false));
        SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(target);
        if (psychoComp.getPsychoTicks() > 0) { psychoComp.stopPsychoAndSync(); }
        SREPlayerPoisonComponent poisonComp = SREPlayerPoisonComponent.KEY.get(target);
        if (poisonComp.poisonTicks > 0) { poisonComp.init(); }
        cureInfectedOnSwallow(target, targetId);
        NoellesrolesVoiceChatPlugin.onPelicanStash(targetId, pelicanId);
    }
    private static void cureInfectedOnSwallow(ServerPlayer target, UUID targetId) {
        try {
            InfectedPlayerComponent infectedComp = ModComponents.INFECTED.getNullable(target);
            if (infectedComp != null && infectedComp.infectedTicks > 0) {
                infectedComp.cure();
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
            if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
                boolean hasOtherUnstashedInfected = false;
                for (ServerPlayer p : target.serverLevel().players()) {
                    if (!p.getUUID().equals(targetId) && gameWorld.isRole(p, ModRoles.INFECTED)
                            && GameUtils.isPlayerAliveAndSurvival(p) && !isStashed(p)) {
                        hasOtherUnstashedInfected = true;
                        break;
                    }
                }
                for (ServerPlayer p : target.serverLevel().players()) {
                    InfectedPlayerComponent otherInfected = ModComponents.INFECTED.getNullable(p);
                    if (otherInfected != null && otherInfected.infectedTicks > 0) {
                        if (!hasOtherUnstashedInfected || targetId.equals(otherInfected.infector)) {
                            otherInfected.cure();
                        }
                    }
                }
            }
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed handling Infected cure on pelican swallow for {}", target.getScoreboardName(), e);
        }
    }
    private static void redirectExecutionerTargetsToPelican(UUID stashedTargetId, ServerPlayer pelican) {
        SREGameWorldComponent pelicanWorld = SREGameWorldComponent.KEY.get(pelican.level());
        if (pelicanWorld == null || !pelicanWorld.isRole(pelican, ModRoles.PELICAN)
                || !GameUtils.isPlayerAliveAndSurvival(pelican) || PelicanManager.isStashed(pelican)) { return; }
        for (ServerPlayer candidate : pelican.getServer().getPlayerList().getPlayers()) {
            SREGameWorldComponent candidateWorld = SREGameWorldComponent.KEY.get(candidate.level());
            if (candidateWorld == null || !candidateWorld.isRole(candidate, ModRoles.EXECUTIONER)) { continue; }
            ExecutionerPlayerComponent executioner = ExecutionerPlayerComponent.KEY.get(candidate);
            if (stashedTargetId.equals(executioner.target)) {
                executioner.target = pelican.getUUID();
                executioner.targetSelected = true;
                executioner.sync();
            }
        }
    }
    private static void cleanupEffectsAndCamera(ServerPlayer target) {
        try {
            DeathPenaltyComponent penalty = DeathPenaltyComponent.KEY.getNullable(target);
            if (penalty != null) penalty.init();
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed clearing DeathPenalty on {}", target.getScoreboardName(), e);
        }
        try {
            DefibrillatorComponent defib = DefibrillatorComponent.KEY.getNullable(target);
            if (defib != null) defib.init();
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed clearing Defibrillator on {}", target.getScoreboardName(), e);
        }
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.USED_BANED);
        target.setInvisible(false);
        if (target.connection != null) {
            target.connection.send(new ClientboundSetCameraPacket(target));
        }
    }
    private static void syncPelicanComponentRemoval(MinecraftServer server, UUID pelicanId, UUID targetId) {
        if (server == null || pelicanId == null) return;
        ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
        if (pelican == null) return;
        PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.getNullable(pelican);
        if (comp == null) return;
        boolean changed = targetId == null ? !comp.bellyPlayerIds.isEmpty() : comp.bellyPlayerIds.remove(targetId);
        if (targetId == null) {
            comp.bellyPlayerIds.clear();
            comp.bellyNames.clear();
        } else if (changed) {
            comp.bellyNames.clear();
            for (UUID id : comp.bellyPlayerIds) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null) comp.bellyNames.add(p.getName().getString());
            }
        }
        if (changed) {
            comp.sync();
        }
    }
    private static void finishCaptivity(ServerPlayer target, UUID pelicanId, SwallowPhase phase) {
        if (pelicanId == null) return;
        ServerPlayNetworking.send(target, PelicanStateS2CPacket.clear());
        SwallowEvents.SWALLOW_CHANGED.invoker().changed(target, pelicanId, phase);
    }
    public static void releasePlayer(ServerPlayer target) {
        if (target == null) return;
        UUID targetId = target.getUUID();
        UUID pelicanId = pelicanByStashed.get(targetId);
        if (pelicanId != null) {
            SwallowEconomyAudit.beforeRelease(target, pelicanId);
            pelicanByStashed.remove(targetId);
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null) {
                belly.remove(targetId);
                if (belly.isEmpty())
                    stashedByPelican.remove(pelicanId);
            }
            syncPelicanComponentRemoval(target.getServer(), pelicanId, targetId);
        }
        GameType restoreMode = stashedPreviousGameMode.getOrDefault(targetId, GameType.ADVENTURE);
        stashedPreviousGameMode.remove(targetId);
        pendingReleaseCleanup.remove(targetId);
        pendingRestoreGameMode.remove(targetId);
        cleanupEffectsAndCamera(target);
        if (stashedDead.contains(targetId)) {
            stashedDead.remove(targetId);
            NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
            return;
        }
        target.setGameMode(restoreMode == GameType.SPECTATOR ? GameType.ADVENTURE : restoreMode);
        finishCaptivity(target, pelicanId, SwallowPhase.RELEASE);
        target.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot());
        try {
            InfectedPlayerComponent infectedComp = ModComponents.INFECTED.getNullable(target);
            if (infectedComp != null && infectedComp.infectedTicks > 0) {
                infectedComp.cure();
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
            if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
                InfectedWinChecker.onInfectedReleasedFromPelican((ServerLevel) target.level());
            }
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed updating Infected state on pelican release for {}", target.getScoreboardName(), e);
        }
        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
    }
    private static void releasePlayerFromTick(ServerPlayer target) { releasePlayer(target); }
    public static void releaseAllForPelican(UUID pelicanId, MinecraftServer server) {
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly == null || belly.isEmpty()) {
            syncPelicanComponentRemoval(server, pelicanId, null);
            return;
        }
        for (UUID targetId : new ArrayList<>(belly)) {
            ServerPlayer target = server.getPlayerList().getPlayer(targetId);
            if (target != null) {
                releasePlayer(target);
            } else {
                pelicanByStashed.remove(targetId);
                GameType prevMode = stashedPreviousGameMode.remove(targetId);
                stashedDead.remove(targetId);
                pendingReleaseCleanup.add(targetId);
                if (prevMode != null) {
                    pendingRestoreGameMode.put(targetId, prevMode);
                }
                belly.remove(targetId);
            }
        }
        if (belly.isEmpty())
            stashedByPelican.remove(pelicanId);
        syncPelicanComponentRemoval(server, pelicanId, null);
        ServerLevel overworld = server.overworld();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(overworld);
        if (gameWorld != null) {
            try {
                InfectedWinChecker.onInfectedReleasedFromPelican(overworld);
            } catch (Exception e) {
                Noellesroles.LOGGER.warn("Failed updating InfectedWinChecker after releasing all for pelican {}", pelicanId, e);
            }
        }
    }
    public static void releaseAllInWorld(ServerLevel world) {
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) { releaseAllForPelican(pelicanId, world.getServer()); }
    }
    public static boolean isStashed(Player player) {
        if (player == null) return false;
        if (player.level().isClientSide()) {
            return player.getUUID().equals(clientCaptive) || clientPelicanByStashed.containsKey(player.getUUID());
        }
        return pelicanByStashed.containsKey(player.getUUID());
    }
    public static boolean isStashed(UUID playerId) { return playerId != null && pelicanByStashed.containsKey(playerId); }
    public static UUID getPelicanForStashed(UUID playerId) { return pelicanByStashed.get(playerId); }
    public static Set<UUID> getBellyReceivers(UUID senderId) {
        if (senderId == null)
            return Set.of();
        UUID pelicanId = pelicanByStashed.get(senderId);
        if (pelicanId != null) {
            Set<UUID> receivers = ConcurrentHashMap.newKeySet();
            receivers.add(pelicanId);
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null)
                receivers.addAll(belly);
            receivers.remove(senderId);
            return receivers;
        }
        Deque<UUID> belly = stashedByPelican.get(senderId);
        if (belly == null || belly.isEmpty())
            return Set.of();
        return Set.copyOf(belly);
    }
    public static boolean shouldCancelVoice(UUID senderId, UUID receiverId) {
        if (senderId == null || receiverId == null || senderId.equals(receiverId))
            return false;
        UUID senderPelican = pelicanByStashed.get(senderId);
        if (senderPelican != null) {
            return !receiverId.equals(senderPelican) && !senderPelican.equals(pelicanByStashed.get(receiverId));
        }
        UUID receiverPelican = pelicanByStashed.get(receiverId);
        if (receiverPelican != null) { return !senderId.equals(receiverPelican); }
        return false;
    }
    public static void clearAll() {
        for (Map.Entry<UUID, UUID> entry : pelicanByStashed.entrySet()) {
            UUID targetId = entry.getKey();
            pendingReleaseCleanup.add(targetId);
            GameType prev = stashedPreviousGameMode.get(targetId);
            if (prev != null) pendingRestoreGameMode.put(targetId, prev);
        }
        pelicanByStashed.clear();
        stashedByPelican.clear();
        stashedPreviousGameMode.clear();
        stashedDead.clear();
        clientCaptive = null;
        clientPelicanByStashed.clear();
        clientStashedByPelican.clear();
    }
    public static void onMeetingStart(ServerLevel serverLevel) {
        if (serverLevel == null || serverLevel.getServer() == null) return;
        MinecraftServer server = serverLevel.getServer();
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) {
            ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly == null) continue;
            for (UUID targetId : new ArrayList<>(belly)) {
                ServerPlayer target = server.getPlayerList().getPlayer(targetId);
                if (target != null) {
                    try {
                        GameUtils.forceKillPlayer(target, false, pelican, GameConstants.DeathReasons.PELICAN_EATEN);
                    } catch (Exception e) {
                        Noellesroles.LOGGER.error("Failed digesting stashed player {} on meeting start", target.getScoreboardName(), e);
                    }
                    if (pelicanByStashed.containsKey(targetId)) {
                        onStashedPlayerDeath(target);
                    } else {
                        markStashedDead(targetId);
                    }
                } else {
                    pelicanByStashed.remove(targetId);
                    stashedPreviousGameMode.remove(targetId);
                    markStashedDead(targetId);
                    pendingReleaseCleanup.add(targetId);
                }
                belly.remove(targetId);
            }
            if (belly.isEmpty()) {
                stashedByPelican.remove(pelicanId);
            }
            if (pelican != null) {
                PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.getNullable(pelican);
                if (comp != null) {
                    comp.bellyPlayerIds.clear();
                    comp.bellyNames.clear();
                    for (UUID remainingId : belly) {
                        comp.bellyPlayerIds.add(remainingId);
                        ServerPlayer rem = server.getPlayerList().getPlayer(remainingId);
                        if (rem != null) comp.bellyNames.add(rem.getName().getString());
                    }
                    comp.sync();
                }
            }
        }
        try {
            InfectedWinChecker.onInfectedReleasedFromPelican(serverLevel);
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed updating InfectedWinChecker after pelican meeting start", e);
        }
    }
    public static void onStashedPlayerDeath(ServerPlayer target) {
        if (target == null) return;
        UUID targetId = target.getUUID();
        UUID pelicanId = pelicanByStashed.remove(targetId);
        if (pelicanId != null) {
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null) {
                belly.remove(targetId);
                if (belly.isEmpty())
                    stashedByPelican.remove(pelicanId);
            }
            syncPelicanComponentRemoval(target.getServer(), pelicanId, targetId);
        }
        stashedPreviousGameMode.remove(targetId);
        stashedDead.add(targetId);
        finishCaptivity(target, pelicanId, SwallowPhase.DIGESTED);
        cleanupEffectsAndCamera(target);
        try {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
            if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
                InfectedWinChecker.onInfectedReleasedFromPelican(target.serverLevel());
            }
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed updating Infected state on stashed death for {}", target.getScoreboardName(), e);
        }
        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
    }
    public static void onPelicanDeath(ServerPlayer pelican) {
        if (pelican == null) return;
        UUID pelicanId = pelican.getUUID();
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly == null || belly.isEmpty()) {
            syncPelicanComponentRemoval(pelican.getServer(), pelicanId, null);
            return;
        }
        for (UUID targetId : new ArrayList<>(belly)) {
            ServerPlayer target = pelican.getServer().getPlayerList().getPlayer(targetId);
            if (target != null) SwallowEconomyAudit.beforeRelease(target, pelicanId);
            pelicanByStashed.remove(targetId);
            GameType restoreMode = stashedPreviousGameMode.remove(targetId);
            boolean wasDead = stashedDead.remove(targetId);
            if (target != null) {
                pendingReleaseCleanup.remove(targetId);
                pendingRestoreGameMode.remove(targetId);
                cleanupEffectsAndCamera(target);
                if (wasDead) {
                    NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
                    target.displayClientMessage(Component.translatable("message.noellesroles.pelican.spat_out_dead"), true);
                } else {
                    GameType targetMode = (restoreMode == null || restoreMode == GameType.SPECTATOR)
                            ? GameType.ADVENTURE : restoreMode;
                    target.setGameMode(targetMode);
                    finishCaptivity(target, pelicanId, SwallowPhase.HOST_DEATH);
                    target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                            pelican.getYRot(), pelican.getXRot());
                    try {
                        InfectedPlayerComponent infectedComp = ModComponents.INFECTED.getNullable(target);
                        if (infectedComp != null && infectedComp.infectedTicks > 0) {
                            infectedComp.cure();
                        }
                    } catch (Exception e) {
                        Noellesroles.LOGGER.warn("Failed clearing Infected ticks on pelican death release for {}", target.getScoreboardName(), e);
                    }
                    NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
                }
            } else if (!wasDead) {
                pendingReleaseCleanup.add(targetId);
                if (restoreMode != null) {
                    pendingRestoreGameMode.put(targetId, restoreMode);
                }
            } else {
                pendingReleaseCleanup.add(targetId);
            }
            belly.remove(targetId);
        }
        stashedByPelican.remove(pelicanId);
        PelicanPlayerComponent pelicanComp = PelicanPlayerComponent.KEY.getNullable(pelican);
        if (pelicanComp != null) {
            pelicanComp.bellyPlayerIds.clear();
            pelicanComp.bellyNames.clear();
            pelicanComp.sync();
        }
        ServerLevel overworld = pelican.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(overworld);
        if (gameWorld != null) {
            try {
                InfectedWinChecker.onInfectedReleasedFromPelican(overworld);
            } catch (Exception e) {
                Noellesroles.LOGGER.warn("Failed updating InfectedWinChecker after pelican death", e);
            }
        }
    }
    public static void onLastStand(ServerLevel world) {
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) { releaseAllForPelican(pelicanId, world.getServer()); }
    }
    public static Map<UUID, Deque<UUID>> getStashedByPelican() { return Collections.unmodifiableMap(stashedByPelican); }
    public static void markStashedDead(UUID playerId) { stashedDead.add(playerId); }
}
