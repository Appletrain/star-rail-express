// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.AllowOobImmunity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.CloseUiPayload;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
public class TarotAssemblyManager {
    private record PendingReturn(ResourceKey<Level> dimension, double x, double y, double z,
            float yaw, float pitch, boolean useFallback) {
    }
    public static boolean havingMeeting = false;
    public static final int COOLDOWN_ALIVE_TICKS = 6 * 60 * 20;
    public static final int COOLDOWN_DEAD_TICKS = 8 * 60 * 20;
    public static final int MEETING_DURATION_TICKS = 60 * 20;
    public static final int VOTE_DURATION_TICKS = 15 * 20;
    public static final int HERETIC_DURATION_TICKS = 60 * 20;
    public static final double MEETING_Y = 200;
    public static final double MEETING_X = 0.0;
    public static final double MEETING_Z = 20000.0;
    private static final int MEETING_EFFECT_TICKS = MEETING_DURATION_TICKS + VOTE_DURATION_TICKS + 60;
    /** Kept strictly above vanilla's 200-tick night-vision flicker threshold while staying short-lived if ever orphaned. */
    static final int MEETING_VISION_REFRESH_TICKS = 260;
    private static final int MEETING_VISION_RENEW_THRESHOLD_TICKS = 220;
    private static final int MANUAL_ADVANCE_LOCK_TICKS = 20;
    @SuppressWarnings("unused")
    private static final int LEAST_MEMBER_REQUIRED = 1;
    private static UUID activeFoolUuid = null;
    private static boolean activeFoolStartedAlive = false;
    private static final Set<UUID> meetingVisionGrantedUuids = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> meetingVisionExpiresAt = new ConcurrentHashMap<>();
    private static long activeMeetingEndTick = 0L;
    private static final Map<UUID, double[]> activeOriginalPositions = new LinkedHashMap<>();
    private static final Map<UUID, Integer> activePuppetIds = new HashMap<>();
    private static final Set<UUID> activeParticipantUuids = new LinkedHashSet<>();
    private static final Map<UUID, PendingReturn> pendingOfflineReturns = new ConcurrentHashMap<>();
    private static volatile boolean eventsRegistered = false;
    static {
        registerEvents();
    }
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        AllowOobImmunity.EVENT.register(player -> {
            if (player == null) { return false; }
            UUID uuid = player.getUUID();
            if (havingMeeting && (activeParticipantUuids.contains(uuid)
                    || activeOriginalPositions.containsKey(uuid)
                    || isInsideMeetingHall(player))) {
                return true;
            }
            return pendingOfflineReturns.containsKey(uuid) && isInsideMeetingHall(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null) { return; }
            PendingReturn pending = pendingOfflineReturns.remove(player.getUUID());
            boolean inHall = isInsideMeetingHall(player);
            if (pending == null && !inHall) { return; }
            clearMeetingEffects(player);
            syncParticipantMeetingState(player, false, 0, false, 0);
            ServerLevel targetLevel = resolveReturnLevel(player, pending);
            if (inHall) {
                double[] targetPos = resolvePendingOrFallbackPos(player, targetLevel, pending);
                player.teleportTo(targetLevel, targetPos[0], targetPos[1], targetPos[2],
                        Set.of(), (float) targetPos[3], (float) targetPos[4]);
                player.setDeltaMovement(0.0D, 0.0D, 0.0D);
                player.fallDistance = 0.0F;
            }
            reapplyActiveBlackoutOnReturn(player, targetLevel);
        });
        ServerDisconnect.round((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player == null || !(player.level() instanceof ServerLevel serverLevel)) { return; }
            UUID uuid = player.getUUID();
            SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
            ServerPlayer fool = activeFoolUuid != null
                    ? server.getPlayerList().getPlayer(activeFoolUuid)
                    : findFoolPlayer(serverLevel, gameComponent);
            FoolPlayerComponent foolComp = fool != null ? FoolPlayerComponent.KEY.getNullable(fool) : null;
            boolean trackedInMeeting = activeParticipantUuids.contains(uuid)
                    || activeOriginalPositions.containsKey(uuid)
                    || isInsideMeetingHall(player)
                    || (foolComp != null && foolComp.meetingOriginalPositions.containsKey(uuid));
            if (!trackedInMeeting) { return; }
            clearMeetingEffects(player);
            recordPendingOfflineReturn(uuid, serverLevel, foolComp);
            discardPlayerPuppet(serverLevel, uuid, foolComp);
            activeParticipantUuids.remove(uuid);
            syncParticipantMeetingState(player, false, 0, false, 0);
            if (uuid.equals(activeFoolUuid) || (fool != null && uuid.equals(fool.getUUID()))) {
                forceReleaseMeeting(serverLevel);
            } else if (foolComp != null && foolComp.inMeeting) {
                foolComp.meetingVotes.remove(uuid);
                refreshVoteParticipants(serverLevel, foolComp);
                foolComp.sync();
            }
        });
    }
    public static boolean isParticipant(Player player) {
        return player != null && activeParticipantUuids.contains(player.getUUID());
    }
    public static boolean isInTarotMeeting(Player player) {
        if (player == null) { return false; }
        UUID uuid = player.getUUID();
        return activeParticipantUuids.contains(uuid)
                || activeOriginalPositions.containsKey(uuid)
                || isInsideMeetingHall(player);
    }
    public static void startAssembly(ServerPlayer fool) {
        tryStartAssembly(fool);
    }
    public static boolean canStartAssemblyInLevel(ServerPlayer fool, ServerLevel serverLevel, boolean notifyFailure) {
        if (fool == null || serverLevel == null) { return false; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning() || !gameComponent.isRole(fool, ModRoles.THE_FOOL)) {
            return false;
        }
        if (net.exmo.sre.meeting.MeetingManager.isActive()) { return false; }
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        if (comp.inMeeting) { return false; }
        return canStartNewAssembly(fool, comp, serverLevel.getGameTime(), notifyFailure);
    }
    private static boolean canStartNewAssembly(ServerPlayer fool, FoolPlayerComponent comp,
            long currentTick, boolean notifyFailure) {
        if (havingMeeting) {
            if (notifyFailure) {
                fool.displayClientMessage(Component.translatable("message.noellesroles.fool.meeting_already_active")
                        .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        if (comp.tarotMembers.isEmpty()) {
            if (notifyFailure) {
                fool.displayClientMessage(Component.translatable("message.noellesroles.fool.tarot_not_enough_members")
                        .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        if (currentTick < comp.tarotCooldownEndTick) {
            if (notifyFailure) {
                long remaining = (comp.tarotCooldownEndTick - currentTick) / 20;
                fool.displayClientMessage(Component.translatable("message.noellesroles.fool.tarot_cooldown", remaining)
                        .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        return true;
    }
    public static boolean tryStartAssembly(ServerPlayer fool) {
        if (fool == null || !(fool.level() instanceof ServerLevel serverLevel)) { return false; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning() || !gameComponent.isRole(fool, ModRoles.THE_FOOL)) {
            return false;
        }
        if (net.exmo.sre.meeting.MeetingManager.isActive()) { return false; }
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        long currentTick = serverLevel.getGameTime();
        if (comp.inMeeting) {
            if (currentTick < comp.meetingStartTick + MANUAL_ADVANCE_LOCK_TICKS) { return false; }
            finalizeVotingAndEndMeeting(fool);
            return true;
        }
        if (!canStartNewAssembly(fool, comp, currentTick, true)) {
            return false;
        }
        boolean isAlive = GameUtils.isPlayerAliveAndSurvival(fool);
        if (!GameLifecycleEvents.ALLOW_MEETING_START.invoker().allow(serverLevel, fool)) return false;
        int cooldownTicks = isAlive ? COOLDOWN_ALIVE_TICKS : COOLDOWN_DEAD_TICKS;
        comp.tarotCooldownEndTick = currentTick + cooldownTicks;
        havingMeeting = true;
        activeFoolUuid = fool.getUUID();
        activeFoolStartedAlive = isAlive;
        activeMeetingEndTick = currentTick + MEETING_DURATION_TICKS;
        activeOriginalPositions.clear();
        activePuppetIds.clear();
        activeParticipantUuids.clear();
        comp.inMeeting = true;
        comp.meetingStartTick = currentTick;
        comp.voteInProgress = false;
        comp.meetingEndTick = currentTick + MEETING_DURATION_TICKS;
        comp.voteEndTick = 0;
        comp.meetingOriginalPositions.clear();
        comp.meetingPuppetIds.clear();
        comp.voteEligibleParticipants.clear();
        comp.meetingVotes.clear();
        ensureMeetingScene(serverLevel);
        for (UUID memberUuid : comp.tarotMembers) {
            ServerPlayer member = serverLevel.getServer().getPlayerList().getPlayer(memberUuid);
            if (member != null && member.level() == serverLevel) { sendTarotInvitation(member); }
        }
        teleportToMeeting(fool, comp, serverLevel);
        clearEntitiesInArea(serverLevel);
        comp.voteInProgress = true;
        comp.voteEndTick = comp.meetingEndTick;
        refreshVoteParticipants(serverLevel, comp);
        comp.sync();
        fool.displayClientMessage(
                Component.translatable("message.noellesroles.fool.tarot_started").withStyle(ChatFormatting.GOLD), true);
        return true;
    }
    private static void sendTarotInvitation(ServerPlayer player) {
        Component title = Component.translatable("message.noellesroles.fool.tarot_invite_title")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component subtitle = Component.translatable("message.noellesroles.fool.tarot_invite_subtitle")
                .withStyle(ChatFormatting.YELLOW);
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
        player.displayClientMessage(Component.translatable("message.noellesroles.fool.tarot_invite_chat")
                        .withStyle(ChatFormatting.GOLD), true);
    }
    public static void memberJoinMeeting(ServerPlayer member) {
        if (member == null || !(member.level() instanceof ServerLevel serverLevel)) { return; }
        if (!havingMeeting) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning() || !GameUtils.isPlayerAliveAndSurvival(member)) {
            return;
        }
        ServerPlayer fool = findFoolPlayer(serverLevel, gameComponent);
        if (fool == null || fool.level() != serverLevel)
            return;
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        long currentTick = serverLevel.getGameTime();
        if (!comp.inMeeting)
            return;
        if (currentTick >= comp.meetingEndTick)
            return;
        if (!comp.isTarotMember(member.getUUID()))
            return;
        if (comp.meetingOriginalPositions.containsKey(member.getUUID()))
            return;
        teleportToMeeting(member, comp, serverLevel);
        refreshVoteParticipants(serverLevel, comp);
        comp.sync();
    }
    private static void teleportToMeeting(ServerPlayer player, FoolPlayerComponent foolComp, ServerLevel serverLevel) {
        pendingOfflineReturns.remove(player.getUUID());
        player.stopSleeping();
        player.stopRiding();
        player.setCamera(player);
        double[] originalPos = new double[] { player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot() };
        foolComp.meetingOriginalPositions.put(player.getUUID(), originalPos);
        activeOriginalPositions.put(player.getUUID(), originalPos);
        activeParticipantUuids.add(player.getUUID());
        syncParticipantMeetingState(player, true, foolComp.meetingEndTick, foolComp.voteInProgress, foolComp.voteEndTick);
        if (GameUtils.isPlayerAliveAndSurvival(player)) { spawnMeetingPuppet(player, foolComp, serverLevel); }
        int index = Math.max(0, foolComp.meetingOriginalPositions.size() - 1);
        double angle = (Math.PI * 2.0D * index) / 8.0D;
        double radius = 5.0D + (index / 8) * 2.0D;
        double targetX = MEETING_X + Math.cos(angle) * radius;
        double targetZ = MEETING_Z + Math.sin(angle) * radius;
        float yaw = (float) (Math.atan2(MEETING_Z - targetZ, MEETING_X - targetX) * 180.0D / Math.PI) - 90.0F;
        player.teleportTo(serverLevel, targetX, MEETING_Y + 1.0D, targetZ, Set.of(), yaw, 0.0F);
        player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        player.fallDistance = 0.0F;
        if (!foolComp.getPlayer().getUUID().equals(player.getUUID())) {
            player.addEffect(new MobEffectInstance(ModEffects.TAROT_ASSEMBLY, MEETING_EFFECT_TICKS, 0, false, false, false));
        } else {
            grantMeetingVision(player);
        }
        ServerPlayNetworking.send(player, new CloseUiPayload());
        player.displayClientMessage(Component.translatable("message.noellesroles.fool.entered_meeting")
                        .withStyle(ChatFormatting.GOLD), true);
    }
    private static void grantMeetingVision(ServerPlayer fool) {
        if (fool == null || !isInsideMeetingHall(fool)) { return; }
        UUID uuid = fool.getUUID();
        MobEffectInstance current = fool.getEffect(MobEffects.NIGHT_VISION);
        if (current != null) {
            if (!meetingVisionGrantedUuids.contains(uuid)) { return; }
            if (current.isInfiniteDuration() || current.getAmplifier() != 0
                    || current.getDuration() > MEETING_VISION_REFRESH_TICKS + 2) {
                meetingVisionGrantedUuids.remove(uuid);
                meetingVisionExpiresAt.remove(uuid);
                return;
            }
            if (current.getDuration() > MEETING_VISION_RENEW_THRESHOLD_TICKS) { return; }
        }
        var vision = new MobEffectInstance(MobEffects.NIGHT_VISION, MEETING_VISION_REFRESH_TICKS, 0, false, false, false);
        if (fool.addEffect(vision)) {
            meetingVisionGrantedUuids.add(uuid);
            meetingVisionExpiresAt.put(uuid, fool.level().getGameTime() + MEETING_VISION_REFRESH_TICKS);
        }
    }

    private static void clearMeetingEffects(ServerPlayer player) {
        player.removeEffect(ModEffects.TAROT_ASSEMBLY);
        UUID uuid = player.getUUID();
        boolean grantedByMeeting = meetingVisionGrantedUuids.remove(uuid);
        Long expiresAt = meetingVisionExpiresAt.remove(uuid);
        if (!grantedByMeeting) { return; }
        var vision = player.getEffect(MobEffects.NIGHT_VISION);
        if (shouldClearMeetingVision(vision, expiresAt, player.level().getGameTime())) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    static boolean shouldClearMeetingVision(@Nullable MobEffectInstance vision, @Nullable Long expiresAt, long currentGameTime) {
        if (vision == null || vision.getAmplifier() != 0 || vision.isInfiniteDuration()) { return false; }
        if (vision.getDuration() > MEETING_VISION_REFRESH_TICKS + 2) { return false; }
        if (expiresAt == null) { return true; }
        long remainingCap = Math.max(MEETING_VISION_REFRESH_TICKS, expiresAt - currentGameTime) + 2;
        return vision.getDuration() <= remainingCap;
    }

    private static void reapplyActiveBlackoutOnReturn(ServerPlayer player, ServerLevel serverLevel) {
        if (player == null || serverLevel == null) { return; }
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.getNullable(serverLevel);
        if (blackout != null && blackout.isBlackoutActive()) {
            blackout.applyActiveBlackoutToPlayer(player, true);
            blackout.sync();
        }
    }

    public static void memberLeaveMeeting(ServerPlayer member) {
        if (member == null || !(member.level() instanceof ServerLevel serverLevel)) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        ServerPlayer fool = findFoolPlayer(serverLevel, gameComponent);
        FoolPlayerComponent comp = fool != null ? FoolPlayerComponent.KEY.getNullable(fool) : null;
        if (fool == null || comp == null || !comp.inMeeting) {
            if (activeOriginalPositions.containsKey(member.getUUID())
                    || activeParticipantUuids.contains(member.getUUID())
                    || isInsideMeetingHall(member)) {
                teleportBack(member, comp, serverLevel);
                if (activeParticipantUuids.isEmpty()) {
                    forceReleaseMeeting(serverLevel);
                }
            }
            return;
        }
        if (member.getUUID().equals(fool.getUUID())) {
            finalizeVotingAndEndMeeting(fool);
            return;
        }
        boolean isActiveParticipant = comp.meetingOriginalPositions.containsKey(member.getUUID())
                || activeOriginalPositions.containsKey(member.getUUID())
                || activeParticipantUuids.contains(member.getUUID())
                || isInsideMeetingHall(member);
        if (!isActiveParticipant) {
            return;
        }
        comp.meetingVotes.remove(member.getUUID());
        teleportBack(member, comp, serverLevel);
        refreshVoteParticipants(serverLevel, comp);
        comp.sync();
    }
    public static void endMeeting(ServerPlayer fool) {
        if (fool == null || !(fool.level() instanceof ServerLevel serverLevel)) { return; }
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        if (!comp.inMeeting && !havingMeeting && activeParticipantUuids.isEmpty() && activeOriginalPositions.isEmpty())
            return;
        PlayerList playerList = serverLevel.getServer().getPlayerList();
        Set<UUID> toRelease = new LinkedHashSet<>(comp.meetingOriginalPositions.keySet());
        toRelease.addAll(activeOriginalPositions.keySet());
        toRelease.addAll(activeParticipantUuids);
        for (UUID participantUuid : toRelease) {
            ServerPlayer participant = playerList.getPlayer(participantUuid);
            if (participant != null) {
                teleportBack(participant, comp, serverLevel);
            } else {
                recordPendingOfflineReturn(participantUuid, serverLevel, comp);
            }
        }
        discardAllTrackedPuppets(serverLevel, comp);
        clearStaticMeetingState();
        comp.inMeeting = false;
        comp.meetingStartTick = 0;
        comp.voteInProgress = false;
        comp.meetingEndTick = 0;
        comp.voteEndTick = 0;
        comp.meetingOriginalPositions.clear();
        comp.meetingPuppetIds.clear();
        comp.voteEligibleParticipants.clear();
        comp.meetingVotes.clear();
        comp.sync();
    }
    private static void teleportBack(ServerPlayer player, @Nullable FoolPlayerComponent foolComp, ServerLevel serverLevel) {
        pendingOfflineReturns.remove(player.getUUID());
        double[] pos = foolComp != null ? foolComp.meetingOriginalPositions.remove(player.getUUID()) : null;
        double[] activePos = activeOriginalPositions.remove(player.getUUID());
        if (pos == null) { pos = activePos; }
        activeParticipantUuids.remove(player.getUUID());
        if (pos == null || isPosInsideMeetingHall(pos)) {
            if (isInsideMeetingHall(player)) {
                pos = resolveSafeFallbackPos(player, serverLevel);
            }
        }
        if (pos != null) {
            player.teleportTo(serverLevel, pos[0], pos[1], pos[2], Set.of(), (float) pos[3], (float) pos[4]);
            player.setDeltaMovement(0.0D, 0.0D, 0.0D);
            player.fallDistance = 0.0F;
        }
        syncParticipantMeetingState(player, false, 0, false, 0);
        discardPlayerPuppet(serverLevel, player.getUUID(), foolComp);
        clearMeetingEffects(player);
        reapplyActiveBlackoutOnReturn(player, serverLevel);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.fool.left_meeting").withStyle(ChatFormatting.GRAY), true);
    }
    @SuppressWarnings("unused")
    public static void processVoteResults(ServerPlayer fool, Map<UUID, UUID> votes, Set<UUID> eligibleVoters) {
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        ServerLevel serverLevel = (ServerLevel) fool.level();
        long currentTick = serverLevel.getGameTime();
        Set<UUID> candidateTargets = collectVoteTargets(serverLevel, fool.getUUID());
        Map<UUID, Integer> voteCount = new HashMap<>();
        for (Map.Entry<UUID, UUID> entry : votes.entrySet()) {
            UUID voter = entry.getKey();
            UUID votedFor = entry.getValue();
            if (!eligibleVoters.contains(voter))
                continue;
            if (!candidateTargets.contains(votedFor))
                continue;
            if (voter.equals(votedFor))
                continue;
            voteCount.merge(votedFor, 1, Integer::sum);
        }
        UUID hereticUuid = null;
        int maxVotes = 0;
        boolean tie = false;
        for (Map.Entry<UUID, Integer> entry : voteCount.entrySet()) {
            if (entry.getValue() > maxVotes) {
                maxVotes = entry.getValue();
                hereticUuid = entry.getKey();
                tie = false;
            } else if (entry.getValue() == maxVotes) { tie = true; }
        }
        ServerPlayer targetPlayer = hereticUuid != null
                ? serverLevel.getServer().getPlayerList().getPlayer(hereticUuid)
                : null;
        if (tie || voteCount.isEmpty() || targetPlayer == null || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
            giveOnceRevolverReward(fool);
        } else if (hereticUuid != null) {
            comp.setHeretic(hereticUuid, 0);
            comp.setProtection(hereticUuid);
            ExecutionerGunItem.ensureExecutionerGun(fool);
            comp.executionerBullets = 1;
            fool.displayClientMessage(Component.translatable("message.noellesroles.fool.vote_target_locked",
                            targetPlayer.getName().getString(), maxVotes).withStyle(ChatFormatting.RED), true);
        }
        comp.sync();
    }
    public static ServerPlayer findFoolPlayer(ServerLevel level, SREGameWorldComponent gameComponent) {
        if (level == null || gameComponent == null) { return null; }
        for (ServerPlayer player : level.players()) {
            if (gameComponent.isRole(player, ModRoles.THE_FOOL)) { return player; }
        }
        return null;
    }
    public static void serverTick(ServerPlayer player, SREGameWorldComponent gameComponent) {
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(player);
        long currentTick = player.level().getGameTime();
        if (SREGameTimeComponent.KEY.get(player.level()).timeFrozen) {
            if (comp.cloakEndTick > 0)
                comp.cloakEndTick++;
            if (comp.hereticEndTick > 0)
                comp.hereticEndTick++;
        }
        if (comp.cloakActive && currentTick >= comp.cloakEndTick) {
            comp.cloakActive = false;
            comp.sync();
        }
        if (havingMeeting && currentTick % 40 == 0) {
            var items = player.serverLevel().getEntities(EntityTypeTest.forExactClass(ItemEntity.class),
                    (e) -> (e.getZ() >= 19000));
            for (ItemEntity item : items) { item.discard(); }
        }
    }
    public static void serverLevelTick(ServerLevel serverLevel) {
        boolean anyTrackedMeeting = havingMeeting || activeFoolUuid != null
                || !activeOriginalPositions.isEmpty() || !activeParticipantUuids.isEmpty() || !activePuppetIds.isEmpty();
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (anyTrackedMeeting) {
            if (gameComponent == null || !gameComponent.isRunning() || !havingMeeting) {
                forceReleaseMeeting(serverLevel);
                return;
            }
            ServerPlayer fool = activeFoolUuid != null
                    ? serverLevel.getServer().getPlayerList().getPlayer(activeFoolUuid)
                    : findFoolPlayer(serverLevel, gameComponent);
            if (fool == null || fool.hasDisconnected() || !gameComponent.isRole(fool, ModRoles.THE_FOOL)) {
                forceReleaseMeeting(serverLevel);
                return;
            }
            FoolPlayerComponent comp = FoolPlayerComponent.KEY.getNullable(fool);
            if (comp == null || !comp.inMeeting
                    || (activeFoolStartedAlive && !GameUtils.isPlayerAliveAndSurvival(fool))) {
                forceReleaseMeeting(serverLevel);
                return;
            }
            grantMeetingVision(fool);
            tickMeetingState(fool, serverLevel);
            return;
        }
        ServerPlayer fool = findFoolPlayer(serverLevel, gameComponent);
        if (fool == null) { return; }
        tickMeetingState(fool, serverLevel);
    }
    public static void forceReleaseMeeting(ServerLevel serverLevel) {
        if (serverLevel == null) { return; }
        PlayerList playerList = serverLevel.getServer().getPlayerList();
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        FoolPlayerComponent foolComp = null;
        ServerPlayer activeFool = activeFoolUuid != null
                ? playerList.getPlayer(activeFoolUuid)
                : findFoolPlayer(serverLevel, gameComponent);
        if (activeFool != null) {
            foolComp = FoolPlayerComponent.KEY.getNullable(activeFool);
        }
        Set<UUID> toRelease = new LinkedHashSet<>(activeOriginalPositions.keySet());
        toRelease.addAll(activeParticipantUuids);
        if (foolComp != null) {
            toRelease.addAll(foolComp.meetingOriginalPositions.keySet());
        }
        for (ServerPlayer online : playerList.getPlayers()) {
            if (online.level() != serverLevel) { continue; }
            FoolPlayerComponent pComp = FoolPlayerComponent.KEY.getNullable(online);
            if ((pComp != null && pComp.inMeeting) || isInsideMeetingHall(online)) {
                toRelease.add(online.getUUID());
            }
        }
        for (UUID participantUuid : toRelease) {
            ServerPlayer participant = playerList.getPlayer(participantUuid);
            if (participant != null) {
                teleportBack(participant, foolComp, serverLevel);
            } else {
                recordPendingOfflineReturn(participantUuid, serverLevel, foolComp);
            }
        }
        discardAllTrackedPuppets(serverLevel, foolComp);
        if (foolComp != null) {
            foolComp.inMeeting = false;
            foolComp.meetingStartTick = 0;
            foolComp.voteInProgress = false;
            foolComp.meetingEndTick = 0;
            foolComp.voteEndTick = 0;
            foolComp.meetingOriginalPositions.clear();
            foolComp.meetingPuppetIds.clear();
            foolComp.voteEligibleParticipants.clear();
            foolComp.meetingVotes.clear();
            foolComp.sync();
        }
        clearStaticMeetingState();
    }
    public static void onMeetingPuppetKilled(ServerLevel level, PuppeteerBodyEntity body) {
        if (level == null || body == null) { return; }
        UUID ownerUuid = body.getOwnerUuid().orElse(null);
        if (ownerUuid == null) {
            for (Map.Entry<UUID, Integer> entry : activePuppetIds.entrySet()) {
                if (Objects.equals(entry.getValue(), body.getId())) {
                    ownerUuid = entry.getKey();
                    break;
                }
            }
        }
        boolean isMeetingPuppet = body.getTags().contains("fool_meeting_puppet")
                || (ownerUuid != null && Objects.equals(activePuppetIds.get(ownerUuid), body.getId()));
        if (!isMeetingPuppet) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(level);
        ServerPlayer fool = activeFoolUuid != null
                ? level.getServer().getPlayerList().getPlayer(activeFoolUuid)
                : findFoolPlayer(level, gameComponent);
        FoolPlayerComponent foolComp = fool != null ? FoolPlayerComponent.KEY.getNullable(fool) : null;
        if (ownerUuid != null) {
            activePuppetIds.remove(ownerUuid);
            if (foolComp != null) {
                foolComp.meetingPuppetIds.remove(ownerUuid);
            }
        }
        if (!havingMeeting && activeParticipantUuids.isEmpty() && activeOriginalPositions.isEmpty()) {
            return;
        }
        if (ownerUuid == null) { return; }
        if (ownerUuid.equals(activeFoolUuid) || (fool != null && ownerUuid.equals(fool.getUUID()))) {
            forceReleaseMeeting(level);
            return;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner != null) {
            boolean inMeeting = activeParticipantUuids.contains(ownerUuid)
                    || activeOriginalPositions.containsKey(ownerUuid)
                    || (foolComp != null && foolComp.meetingOriginalPositions.containsKey(ownerUuid))
                    || isInsideMeetingHall(owner);
            if (inMeeting) {
                teleportBack(owner, foolComp, level);
                if (foolComp != null) {
                    refreshVoteParticipants(level, foolComp);
                    foolComp.sync();
                }
            }
        } else {
            recordPendingOfflineReturn(ownerUuid, level, foolComp);
            activeParticipantUuids.remove(ownerUuid);
            if (foolComp != null) {
                foolComp.meetingVotes.remove(ownerUuid);
                refreshVoteParticipants(level, foolComp);
                foolComp.sync();
            }
        }
    }
    private static void recordPendingOfflineReturn(UUID uuid, ServerLevel serverLevel,
            @Nullable FoolPlayerComponent foolComp) {
        if (uuid == null || serverLevel == null) { return; }
        double[] pos = foolComp != null ? foolComp.meetingOriginalPositions.remove(uuid) : null;
        double[] activePos = activeOriginalPositions.remove(uuid);
        if (pos == null) { pos = activePos; }
        boolean useFallback = pos == null || isPosInsideMeetingHall(pos);
        if (useFallback) {
            pendingOfflineReturns.put(uuid,
                    new PendingReturn(serverLevel.dimension(), 0.0D, 0.0D, 0.0D, 0.0F, 0.0F, true));
        } else {
            pendingOfflineReturns.put(uuid,
                    new PendingReturn(serverLevel.dimension(), pos[0], pos[1], pos[2],
                            (float) pos[3], (float) pos[4], false));
        }
    }
    private static ServerLevel resolveReturnLevel(ServerPlayer player, @Nullable PendingReturn pending) {
        if (pending != null && player.getServer() != null) {
            ServerLevel resolved = player.getServer().getLevel(pending.dimension());
            if (resolved != null) { return resolved; }
        }
        return player.serverLevel();
    }
    private static double[] resolvePendingOrFallbackPos(ServerPlayer player, ServerLevel targetLevel,
            @Nullable PendingReturn pending) {
        if (pending != null && !pending.useFallback()) {
            double[] candidate = new double[] { pending.x(), pending.y(), pending.z(), pending.yaw(), pending.pitch() };
            if (!isPosInsideMeetingHall(candidate)) { return candidate; }
        }
        return resolveSafeFallbackPos(player, targetLevel);
    }
    private static void discardPlayerPuppet(ServerLevel serverLevel, UUID uuid, @Nullable FoolPlayerComponent foolComp) {
        Integer puppetId = foolComp != null ? foolComp.meetingPuppetIds.remove(uuid) : null;
        Integer activePuppetId = activePuppetIds.remove(uuid);
        if (puppetId != null) {
            Entity entity = serverLevel.getEntity(puppetId);
            if (entity != null) { entity.discard(); }
        }
        if (activePuppetId != null && !activePuppetId.equals(puppetId)) {
            Entity entity = serverLevel.getEntity(activePuppetId);
            if (entity != null) { entity.discard(); }
        }
    }
    private static void clearStaticMeetingState() {
        havingMeeting = false;
        activeFoolUuid = null;
        meetingVisionGrantedUuids.removeIf(uuid -> !pendingOfflineReturns.containsKey(uuid));
        meetingVisionExpiresAt.keySet().removeIf(uuid -> !pendingOfflineReturns.containsKey(uuid));
        activeFoolStartedAlive = false;
        activeMeetingEndTick = 0L;
        activeOriginalPositions.clear();
        activePuppetIds.clear();
        activeParticipantUuids.clear();
    }
    private static void discardAllTrackedPuppets(ServerLevel serverLevel, @Nullable FoolPlayerComponent foolComp) {
        if (foolComp != null) {
            for (Integer puppetId : foolComp.meetingPuppetIds.values()) {
                if (puppetId != null) {
                    Entity entity = serverLevel.getEntity(puppetId);
                    if (entity != null) { entity.discard(); }
                }
            }
            foolComp.meetingPuppetIds.clear();
        }
        for (Integer puppetId : activePuppetIds.values()) {
            if (puppetId != null) {
                Entity entity = serverLevel.getEntity(puppetId);
                if (entity != null) { entity.discard(); }
            }
        }
        activePuppetIds.clear();
    }
    private static boolean isInsideMeetingHall(Entity entity) {
        return Math.abs(entity.getX() - MEETING_X) <= 80.0D
                && Math.abs(entity.getZ() - MEETING_Z) <= 80.0D
                && entity.getY() >= MEETING_Y - 40.0D
                && entity.getY() <= MEETING_Y + 60.0D;
    }
    private static boolean isPosInsideMeetingHall(double[] pos) {
        return Math.abs(pos[0] - MEETING_X) <= 80.0D
                && Math.abs(pos[2] - MEETING_Z) <= 80.0D
                && pos[1] >= MEETING_Y - 40.0D
                && pos[1] <= MEETING_Y + 60.0D;
    }
    private static double[] resolveSafeFallbackPos(ServerPlayer player, ServerLevel serverLevel) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverLevel);
        if (player.isSpectator() && areas.getSpectatorSpawnPos() != null && areas.getSpectatorSpawnPos().pos != null) {
            var sp = areas.getSpectatorSpawnPos();
            return new double[] { sp.pos.x(), sp.pos.y(), sp.pos.z(), sp.yaw, sp.pitch };
        }
        Integer room = GameUtils.roomToPlayer.get(player.getUUID());
        if (room != null) {
            Vec3 roomPos = GameUtils.getSpawnPos(areas, room);
            if (roomPos != null) {
                return new double[] { roomPos.x, roomPos.y, roomPos.z, player.getYRot(), player.getXRot() };
            }
        }
        if (areas.getSpawnPos() != null && areas.getSpawnPos().pos != null) {
            var sp = areas.getSpawnPos();
            return new double[] { sp.pos.x(), sp.pos.y(), sp.pos.z(), sp.yaw, sp.pitch };
        }
        BlockPos shared = serverLevel.getSharedSpawnPos();
        return new double[] { shared.getX() + 0.5D, shared.getY() + 1.0D, shared.getZ() + 0.5D,
                player.getYRot(), player.getXRot() };
    }
    private static void tickMeetingState(ServerPlayer fool, ServerLevel serverLevel) {
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        if (!comp.inMeeting) { return; }
        long currentTick = serverLevel.getGameTime();
        if (currentTick % 10 == 0) {
            serverLevel.sendParticles(ParticleTypes.CLOUD, MEETING_X, MEETING_Y + 2.5D, MEETING_Z, 18, 7.0D, 1.5D, 7.0D, 0.01D);
        }
        if (currentTick >= comp.meetingEndTick) { finalizeVotingAndEndMeeting(fool); }
    }
    public static void submitVote(ServerPlayer player, UUID votedFor) {
        if (player == null || votedFor == null || !(player.level() instanceof ServerLevel serverLevel)) { return; }
        if (!havingMeeting) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning()) { return; }
        ServerPlayer fool = findFoolPlayer(serverLevel, gameComponent);
        if (fool == null || fool.level() != serverLevel)
            return;
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        if (!comp.inMeeting || !comp.voteInProgress)
            return;
        if (!comp.meetingOriginalPositions.containsKey(player.getUUID()) || !comp.canVote(player.getUUID()))
            return;
        if (!player.getUUID().equals(fool.getUUID()) && !GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (player.getUUID().equals(votedFor) || votedFor.equals(fool.getUUID()))
            return;
        ServerPlayer targetPlayer = serverLevel.getServer().getPlayerList().getPlayer(votedFor);
        if (targetPlayer == null || targetPlayer.level() != serverLevel || !GameUtils.isPlayerAliveAndSurvival(targetPlayer))
            return;
        if (!collectVoteTargets(serverLevel, fool.getUUID()).contains(votedFor))
            return;
        comp.meetingVotes.put(player.getUUID(), votedFor);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.fool.vote_cast").withStyle(ChatFormatting.GREEN), true);
        comp.sync();
    }
    public static void requestVoteScreen(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel serverLevel)) { return; }
        if (!havingMeeting) { return; }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameComponent == null || !gameComponent.isRunning()) { return; }
        ServerPlayer fool = findFoolPlayer(serverLevel, gameComponent);
        if (fool == null || fool.level() != serverLevel)
            return;
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        long currentTick = serverLevel.getGameTime();
        if (!comp.inMeeting)
            return;
        if (currentTick >= comp.meetingEndTick)
            return;
        if (!comp.meetingOriginalPositions.containsKey(player.getUUID()))
            return;
        openVoteScreenForPlayer(player, comp, currentTick);
    }
    private static void finalizeVotingAndEndMeeting(ServerPlayer fool) {
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        Set<UUID> eligibleVoters = new HashSet<>(comp.voteEligibleParticipants);
        Map<UUID, UUID> votes = new HashMap<>(comp.meetingVotes);
        processVoteResults(fool, votes, eligibleVoters);
        endMeeting(fool);
    }
    private static Set<UUID> collectMeetingParticipants(FoolPlayerComponent comp) {
        Set<UUID> participants = new HashSet<>();
        for (UUID participantUuid : comp.meetingOriginalPositions.keySet()) { participants.add(participantUuid); }
        return participants;
    }
    private static void refreshVoteParticipants(ServerLevel serverLevel, FoolPlayerComponent comp) {
        Set<UUID> participants = collectMeetingParticipants(comp);
        comp.voteEligibleParticipants.clear();
        comp.voteEligibleParticipants.addAll(participants);
        Set<UUID> candidateTargets = collectVoteTargets(serverLevel, comp.getPlayer().getUUID());
        comp.meetingVotes.entrySet().removeIf(
                entry -> !participants.contains(entry.getKey()) || !candidateTargets.contains(entry.getValue()));
    }
    private static void openVoteScreenForPlayer(ServerPlayer voter, FoolPlayerComponent comp, long currentTick) {
        if (!comp.canVote(voter.getUUID()))
            return;
        ServerLevel serverLevel = (ServerLevel) voter.level();
        Map<UUID, Integer> voteCount = buildVoteCount(comp.meetingVotes, comp.voteEligibleParticipants,
                collectVoteTargets(serverLevel, comp.getPlayer().getUUID()));
        List<FoolOpenTarotVoteS2CPacket.CandidateEntry> candidates = buildCandidateEntries(serverLevel,
                comp.getPlayer().getUUID(), voter.getUUID(), voteCount);
        if (candidates.isEmpty())
            return;
        int remainingSeconds = Math.max(1, (int) Math.ceil((comp.meetingEndTick - currentTick) / 20.0D));
        ServerPlayNetworking.send(voter, new FoolOpenTarotVoteS2CPacket(candidates, remainingSeconds));
        voter.displayClientMessage(Component.translatable("message.noellesroles.fool.vote_started")
                        .withStyle(ChatFormatting.GOLD), true);
    }
    private static Set<UUID> collectVoteTargets(ServerLevel serverLevel, UUID foolUuid) {
        Set<UUID> targets = new HashSet<>();
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() != serverLevel) { continue; }
            if (player.getUUID().equals(foolUuid)) { continue; }
            if (gameComponent.getRole(player) == null) { continue; }
            targets.add(player.getUUID());
        }
        return targets;
    }
    private static Map<UUID, Integer> buildVoteCount(Map<UUID, UUID> votes, Set<UUID> eligibleVoters,
            Set<UUID> candidateTargets) {
        Map<UUID, Integer> voteCount = new HashMap<>();
        for (Map.Entry<UUID, UUID> entry : votes.entrySet()) {
            UUID voter = entry.getKey();
            UUID votedFor = entry.getValue();
            if (!eligibleVoters.contains(voter) || !candidateTargets.contains(votedFor)) { continue; }
            if (voter.equals(votedFor)) { continue; }
            voteCount.merge(votedFor, 1, Integer::sum);
        }
        return voteCount;
    }
    private static List<FoolOpenTarotVoteS2CPacket.CandidateEntry> buildCandidateEntries(ServerLevel serverLevel,
            UUID foolUuid, UUID voterUuid, Map<UUID, Integer> voteCount) {
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        List<FoolOpenTarotVoteS2CPacket.CandidateEntry> candidates = new ArrayList<>();
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (player.level() != serverLevel) { continue; }
            if (player.getUUID().equals(foolUuid) || player.getUUID().equals(voterUuid)) { continue; }
            if (gameComponent.getRole(player) == null) { continue; }
            candidates.add(new FoolOpenTarotVoteS2CPacket.CandidateEntry(player.getUUID(),
                    voteCount.getOrDefault(player.getUUID(), 0), GameUtils.isPlayerAliveAndSurvival(player)));
        }
        candidates.sort(Comparator.comparingInt(FoolOpenTarotVoteS2CPacket.CandidateEntry::voteCount).reversed()
                .thenComparing(entry -> {
                    ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(entry.candidateId());
                    return player != null ? player.getName().getString() : entry.candidateId().toString();
                }, String.CASE_INSENSITIVE_ORDER));
        return candidates;
    }
    private static void giveOnceRevolverReward(ServerPlayer fool) {
        if (!GameUtils.isPlayerAliveAndSurvival(fool)) { return; }
        net.minecraft.world.item.ItemStack onceRevolver = new net.minecraft.world.item.ItemStack(ModItems.ONCE_REVOLVER);
        RoleUtils.giveOrDropItem(fool, onceRevolver);
        fool.displayClientMessage(Component.translatable("message.noellesroles.fool.vote_no_heretic")
                        .withStyle(ChatFormatting.YELLOW), true);
    }
    public static void clearTrackedTarget(ServerLevel serverLevel, UUID targetUuid) {
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
        ServerPlayer fool = findFoolPlayer(serverLevel, gameComponent);
        if (fool == null) { return; }
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
        boolean changed = false;
        if (targetUuid.equals(comp.hereticTarget)) {
            comp.hereticTarget = null;
            comp.hereticEndTick = 0;
            changed = true;
        }
        if (targetUuid.equals(comp.protectionSource)) {
            comp.protectionSource = null;
            changed = true;
        }
        if (changed) { comp.sync(); }
    }
    private static void syncParticipantMeetingState(ServerPlayer player, boolean inMeeting, long meetingEndTick,
            boolean voteInProgress, long voteEndTick) {
        FoolPlayerComponent participantComp = inMeeting
                ? FoolPlayerComponent.KEY.get(player)
                : FoolPlayerComponent.KEY.getNullable(player);
        if (participantComp == null) { return; }
        participantComp.inMeeting = inMeeting;
        participantComp.meetingEndTick = meetingEndTick;
        participantComp.voteInProgress = voteInProgress;
        participantComp.voteEndTick = voteEndTick;
        if (!inMeeting) { participantComp.meetingStartTick = 0; }
        participantComp.sync();
    }
    private static void spawnMeetingPuppet(ServerPlayer player, FoolPlayerComponent foolComp, ServerLevel serverLevel) {
        PuppeteerBodyEntity puppet = new PuppeteerBodyEntity(ModEntities.PUPPETEER_BODY, serverLevel);
        puppet.setPos(player.getX(), player.getY(), player.getZ());
        puppet.setYRot(player.getYRot());
        puppet.setCustomNameVisible(false);
        puppet.setOwner(player);
        puppet.addTag("fool_meeting_puppet");
        puppet.addTag("puppet_owner_" + player.getUUID());
        serverLevel.addFreshEntity(puppet);
        foolComp.meetingPuppetIds.put(player.getUUID(), puppet.getId());
        activePuppetIds.put(player.getUUID(), puppet.getId());
    }
    private static void ensureMeetingScene(ServerLevel serverLevel) {
        new TarotAssemblySceneBuilder(serverLevel).build(new BlockPos((int) MEETING_X, (int) MEETING_Y, (int) MEETING_Z));
    }
    private static void clearEntitiesInArea(ServerLevel serverLevel) {
        int radius = 30;
        BlockPos center = new BlockPos((int) MEETING_X, (int) MEETING_Y, (int) MEETING_Z);
        var entities = serverLevel.getEntities((Entity) null,
                net.minecraft.world.phys.AABB.ofSize(center.getCenter(), radius * 2, 50, radius * 2), entity -> true);
        for (var entity : entities) {
            if (entity instanceof ServerPlayer) { continue; }
            entity.discard();
        }
    }
}
