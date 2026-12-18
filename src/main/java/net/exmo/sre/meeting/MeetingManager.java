// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.meeting;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.MountableBlock;
import io.wifi.starrailexpress.content.block.entity.SeatEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.VoteSession;
import io.wifi.starrailexpress.content.vote.VoteSession.VoteResultOption;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.MeetingEndEvent;
import io.wifi.starrailexpress.event.MeetingStartEvent;
import io.wifi.starrailexpress.event.MeetingVoteOutEvent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import net.exmo.sre.meeting.network.MeetingSkipStateS2CPayload;
import net.exmo.sre.meeting.network.MeetingStateS2CPayload;
import net.exmo.sre.meeting.network.MeetingVoteResultS2CPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
public final class MeetingManager {
    public static ResourceLocation DATA_STORAGE_ID = SRE.id("meeting_vote_results");
    public static final int INTRO_TICKS = 70;
    public static final int PHASE_NONE = 0;
    public static final int PHASE_INTRO = 1;
    public static final int PHASE_DISCUSS = 2;
    public static final int PHASE_VOTE = 3;
    public static final int VOTE_DURATION_SECONDS = 30;
    private record ReturnPos(double x, double y, double z, float yaw, float pitch) {
    }
    private static ServerLevel level;
    private static int phase = PHASE_NONE;
    private static long phaseEndTick;
    private static Vec3 center = Vec3.ZERO;
    private static String reporterName = "";
    private static String victimName = "";
    private static final Map<UUID, ReturnPos> participants = new LinkedHashMap<>();
    private static final List<Integer> seatEntityIds = new ArrayList<>();
    private static final Set<UUID> manualSpeakers = new LinkedHashSet<>();
    private static volatile Set<UUID> voiceMuted = Set.of();
    private static final Map<UUID, Long> speakCooldownUntil = new HashMap<>();
    private static List<UUID> lastSyncedSpeakers = List.of();
    private static long cooldownUntilTick;
    private static long bellCooldownUntilTick;
    private static final Set<UUID> reportedBodies = new HashSet<>();
    private static final Set<UUID> skipVoters = new HashSet<>();
    private static final Map<UUID, Integer> voteWeightOverrides = new HashMap<>();
    private static final Map<UUID, Double> receivedVoteMultipliers = new HashMap<>();
    private static boolean registered;
    private MeetingManager() {
    }
    public static void register() {
        if (registered) { return; }
        registered = true;
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) { return InteractionResult.PASS; }
            BlockState state = world.getBlockState(hitResult.getBlockPos());
            if (!state.is(Blocks.BELL)) { return InteractionResult.PASS; }
            tryBellMeeting(serverPlayer);
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(MeetingManager::tick);
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            endMeeting(true);
            reportedBodies.clear();
            cooldownUntilTick = 0;
            bellCooldownUntilTick = 0;
            speakCooldownUntil.clear();
            resetAllVoteWeights();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID uuid = handler.player.getUUID();
            participants.remove(uuid);
            manualSpeakers.remove(uuid);
            refreshVoiceMuted();
        });
        AllowPlayerDeath.EVENT.register((player, deathReason) -> !isActive());
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> !isActive());
    }
    public static boolean isActive() { return phase != PHASE_NONE; }
    public static boolean isParticipant(UUID uuid) { return participants.containsKey(uuid); }
    public static long getCooldownUntilTick() { return cooldownUntilTick; }
    public static Set<UUID> getReportedBodies() { return Set.copyOf(reportedBodies); }
    public static boolean tryReportBody(ServerPlayer reporter, PlayerBodyEntity body) {
        ServerLevel serverLevel = reporter.serverLevel();
        AreasSettings settings = settings(serverLevel);
        if (settings == null || !settings.meetingEnabled) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(reporter)) { return false; }
        if (reportedBodies.contains(body.getUUID())) { return false; }
        String victim = body.getComponent().getOwnerName();
        if (victim == null || victim.isBlank()) { victim = body.getName().getString(); }
        UUID owner = body.getPlayerUuid();
        if (owner != null) {
            ServerPlayer ownerPlayer = reporter.server.getPlayerList().getPlayer(owner);
            if (ownerPlayer != null) { victim = ownerPlayer.getGameProfile().getName(); }
        }
        if (!startMeeting(serverLevel, reporter, victim)) { return false; }
        reportedBodies.add(body.getUUID());
        return true;
    }
    public static boolean tryBellMeeting(ServerPlayer ringer) {
        ServerLevel serverLevel = ringer.serverLevel();
        AreasSettings settings = settings(serverLevel);
        if (settings == null || !settings.meetingEnabled || !settings.bellMeetingEnabled) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(ringer)) { return false; }
        long now = serverLevel.getGameTime();
        if (bellCooldownUntilTick == 0) { bellCooldownUntilTick = now + settings.bellMeetingStartCooldown * 20L; }
        if (now < bellCooldownUntilTick) { return false; }
        if (!startMeeting(serverLevel, ringer, null, true)) { return false; }
        bellCooldownUntilTick = now + settings.bellMeetingCooldown * 20L;
        return true;
    }
    public static boolean startMeeting(ServerLevel serverLevel, ServerPlayer reporter, @Nullable String victim) {
        return startMeeting(serverLevel, reporter, victim, false);
    }
    public static boolean startMeeting(ServerLevel serverLevel, ServerPlayer reporter, @Nullable String victim,
            boolean emergency) {
        if (!GameLifecycleEvents.ALLOW_MEETING_START.invoker().allow(serverLevel, reporter)) return false;
        if (RefugeeComponent.KEY.get(serverLevel).isAnyRevivals || SREGameWorldComponent.getInstance(serverLevel).isPsychoActive()
                || !SREGameWorldComponent.getInstance(serverLevel).isSkillAvailable) {
            reporter.displayClientMessage(
                    Component.translatable("meeting.sre.report_failed").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (TarotAssemblyManager.havingMeeting) {
            final var gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
            ServerPlayer fool = TarotAssemblyManager.findFoolPlayer(serverLevel, gameComponent);
            TarotAssemblyManager.forceReleaseMeeting(serverLevel);
            if (fool != null) {
                FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(fool);
                comp.tarotCooldownEndTick = 0;
                comp.sync();
            }
        }
        if (!SREGameWorldComponent.KEY.get(serverLevel).getGameMode().canHaveMeeting()) { return false; }
        skipVoters.clear();
        AreasSettings settings = settings(serverLevel);
        if (settings == null || !settings.meetingEnabled || isActive()) { return false; }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(serverLevel);
        if (game == null || !game.isRunning()) { return false; }
        long now = serverLevel.getGameTime();
        if (!emergency && now < cooldownUntilTick) { return false; }
        if (settings.meetingStartCooldown > 0) {
            SREGameTimeComponent timeComponent = SREGameTimeComponent.KEY.get(serverLevel);
            if (timeComponent != null) {
                long elapsed = Math.max(0, serverLevel.getGameTime() - timeComponent.getStartWorldTick());
                if (!emergency && elapsed < settings.meetingStartCooldown * 20L) { return false; }
            }
        }
        level = serverLevel;
        phase = PHASE_INTRO;
        phaseEndTick = now + INTRO_TICKS;
        center = new Vec3(settings.meetingPosition.x, settings.meetingPosition.y, settings.meetingPosition.z);
        if (settings.meetingNoReporter) {
            reporterName = "meeting.sre.subtitle.a_player";
        } else { reporterName = reporter.getGameProfile().getName(); }
        victimName = victim == null ? "" : victim;
        participants.clear();
        seatEntityIds.clear();
        manualSpeakers.clear();
        speakCooldownUntil.clear();
        lastSyncedSpeakers = List.of();
        List<ServerPlayer> alive = new ArrayList<>(serverLevel.getServer().getPlayerList().getPlayers()).stream()
                .filter(GameUtils::isPlayerAliveAndSurvival).toList();
        List<BlockPos> chairs = scanChairs(serverLevel, settings);
        int index = 0;
        for (ServerPlayer participant : alive) {
            participants.put(participant.getUUID(), new ReturnPos(participant.getX(), participant.getY(), participant.getZ(),
                    participant.getYRot(), participant.getXRot()));
            participant.stopSleeping();
            participant.stopRiding();
            if (index < chairs.size() && seatOnChair(serverLevel, participant, chairs.get(index))) {
            } else {
                int standIndex = index - chairs.size();
                double angle = Math.PI * 2.0 * standIndex / Math.max(1, alive.size() - chairs.size());
                double x = center.x + Math.cos(angle) * 3.5;
                double z = center.z + Math.sin(angle) * 3.5;
                float yaw = (float) (Math.atan2(center.z - z, center.x - x) * 180.0 / Math.PI) - 90.0F;
                participant.teleportTo(serverLevel, x, center.y, z, Set.of(), yaw, 10.0F);
            }
            participant.setDeltaMovement(Vec3.ZERO);
            participant.fallDistance = 0.0F;
            participant.removeEffect(MobEffects.INVISIBILITY);
            participant.removeEffect(MobEffects.GLOWING);
            participant.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, -1, 0, false, false, false));
            participant.addEffect(new MobEffectInstance(ModEffects.USED_BANED, -1, 0, false, false, false));
            participant.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, -1, 0, false, false, false));
            participant.addEffect(new MobEffectInstance(ModEffects.SKILL_FREEZED, -1, 0, false, false, false));
            participant.addEffect(new MobEffectInstance(ModEffects.CCA_FREEZED, -1, 0, false, false, false));
            index++;
        }
        MeetingVoice.joinAll(participants.keySet(), serverLevel.getServer());
        final var timecca = SREGameTimeComponent.KEY.get(serverLevel);
        timecca.setTimeFrozen(true, true);
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.MASTER, 1.0F, 0.8F);
        }
        broadcastState(serverLevel);
        broadcastSkipState(serverLevel);
        MeetingStartEvent.EVENT.invoker().onMeetingStart(serverLevel, reporter);
        return true;
    }
    public static void endMeeting(boolean silent) {
        if (!isActive() || level == null) { return; }
        ServerLevel serverLevel = level;
        phase = PHASE_NONE;
        AreasSettings settings = settings(serverLevel);
        cooldownUntilTick = serverLevel.getGameTime()
                + (settings != null ? settings.meetingCooldownSeconds : 60) * 20L;
        for (Map.Entry<UUID, ReturnPos> entry : participants.entrySet()) {
            ServerPlayer participant = serverLevel.getServer().getPlayerList().getPlayer(entry.getKey());
            if (participant == null) { continue; }
            participant.stopRiding();
            participant.removeEffect(ModEffects.MOVE_BANED);
            participant.removeEffect(ModEffects.USED_BANED);
            participant.removeEffect(ModEffects.SKILL_BANED);
            participant.removeEffect(ModEffects.SKILL_FREEZED);
            participant.removeEffect(ModEffects.CCA_FREEZED);
            if (!participant.isSpectator()) {
                ReturnPos pos = entry.getValue();
                participant.teleportTo(serverLevel, pos.x(), pos.y(), pos.z(), Set.of(), pos.yaw(), pos.pitch());
                participant.setDeltaMovement(Vec3.ZERO);
                participant.fallDistance = 0.0F;
            }
        }
        final var timecca = SREGameTimeComponent.KEY.get(serverLevel);
        timecca.setTimeFrozen(false, true);
        for (int entityId : seatEntityIds) {
            var entity = serverLevel.getEntity(entityId);
            if (entity instanceof SeatEntity) {
                entity.ejectPassengers();
                entity.discard();
            }
        }
        MeetingVoice.leaveAll(participants.keySet(), serverLevel.getServer());
        participants.clear();
        seatEntityIds.clear();
        manualSpeakers.clear();
        skipVoters.clear();
        lastSyncedSpeakers = List.of();
        if (!silent) {
            for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
                player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.MASTER, 0.8F, 1.2F);
            }
        }
        broadcastState(serverLevel);
        MeetingEndEvent.EVENT.invoker().onMeetingEnd(serverLevel);
        level = null;
    }
    public static void setSkipVote(ServerPlayer player, boolean skip) {
        if (!isActive() || level == null) { return; }
        if (phase != PHASE_INTRO && phase != PHASE_DISCUSS) { return; }
        UUID uuid = player.getUUID();
        if (!participants.containsKey(uuid)) { return; }
        if (skip) {
            skipVoters.add(uuid);
        } else { skipVoters.remove(uuid); }
        ServerLevel serverLevel = level;
        broadcastSkipState(serverLevel);
        long alive = new ArrayList<>(serverLevel.getServer().getPlayerList().getPlayers()).stream()
                .filter(GameUtils::isPlayerAliveAndSurvival).count();
        if (alive > 0 && skipVoters.size() > alive / 2) { skipMeeting(serverLevel); }
    }
    private static void skipMeeting(ServerLevel serverLevel) {
        skipVoters.clear();
        AreasSettings settings = settings(serverLevel);
        if (settings != null && settings.meetingVoteEnabled) {
            startVotingPhase(serverLevel);
        } else { endMeeting(false); }
    }
    private static void broadcastSkipState(ServerLevel serverLevel) {
        long alive = new ArrayList<>(serverLevel.getServer().getPlayerList().getPlayers()).stream()
                .filter(GameUtils::isPlayerAliveAndSurvival).count();
        MeetingSkipStateS2CPayload payload = new MeetingSkipStateS2CPayload(skipVoters.size(), (int) alive);
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }
    public static void setManualSpeaking(ServerPlayer player, boolean speaking) {
        if (!isActive() || phase != PHASE_DISCUSS || !participants.containsKey(player.getUUID())) { return; }
        UUID uuid = player.getUUID();
        if (speaking) {
            if (manualSpeakers.contains(uuid)) { return; }
            long now = player.level().getGameTime();
            long until = speakCooldownUntil.getOrDefault(uuid, 0L);
            if (now < until) {
                int remainSeconds = (int) Math.ceil((until - now) / 20.0);
                player.displayClientMessage(Component.translatable("meeting.speak.cooldown", remainSeconds)
                                .withStyle(ChatFormatting.GRAY), true);
                return;
            }
            manualSpeakers.add(uuid);
            AreasSettings settings = settings(player.serverLevel());
            int cooldownSeconds = settings != null ? settings.meetingSpeakCooldownSeconds : 5;
            if (cooldownSeconds > 0) { speakCooldownUntil.put(uuid, now + cooldownSeconds * 20L); }
        } else { manualSpeakers.remove(uuid); }
        refreshVoiceMuted();
    }
    private static void refreshVoiceMuted() {
        if (phase != PHASE_DISCUSS) {
            voiceMuted = Set.of();
            return;
        }
        Set<UUID> muted = new HashSet<>(participants.keySet());
        muted.removeAll(manualSpeakers);
        voiceMuted = Set.copyOf(muted);
    }
    public static boolean isVoiceMuted(UUID uuid) { return voiceMuted.contains(uuid); }
    private static void tick(MinecraftServer server) {
        if (!isActive() || level == null) { return; }
        ServerLevel serverLevel = level;
        long now = serverLevel.getGameTime();
        if (phase == PHASE_INTRO && now >= phaseEndTick) {
            AreasSettings settings = settings(serverLevel);
            phase = PHASE_DISCUSS;
            phaseEndTick = now + (settings != null ? settings.meetingDiscussSeconds : 60) * 20L;
            broadcastState(serverLevel);
            return;
        }
        if (phase == PHASE_DISCUSS) {
            List<UUID> speakers = currentSpeakers();
            if (!speakers.equals(lastSyncedSpeakers) && now % 3 == 0) {
                lastSyncedSpeakers = speakers;
                broadcastState(serverLevel);
            }
            if (now >= phaseEndTick) {
                AreasSettings s = settings(serverLevel);
                if (s != null && s.meetingVoteEnabled) {
                    startVotingPhase(serverLevel);
                } else { endMeeting(false); }
            }
        }
        if (phase == PHASE_VOTE) {
            if (VoteManager.getCurrentSession() == null && now >= phaseEndTick) { endMeeting(false); }
        }
    }
    private static List<UUID> currentSpeakers() { return List.copyOf(manualSpeakers); }
    private static List<BlockPos> scanChairs(ServerLevel serverLevel, AreasSettings settings) {
        AABB scanBox = settings.meetingChairScanBox.toAABB();
        BlockPos centerPos = BlockPos.containing(settings.meetingPosition.x, settings.meetingPosition.y,
                settings.meetingPosition.z);
        List<BlockPos> chairs = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(centerPos.offset((int) scanBox.minX, (int) scanBox.minY, (int) scanBox.minZ),
                centerPos.offset((int) scanBox.maxX, (int) scanBox.maxY, (int) scanBox.maxZ))) {
            BlockState state = serverLevel.getBlockState(pos);
            if ((state.getBlock()) instanceof MountableBlock) { chairs.add(pos.immutable()); }
        }
        chairs.sort(Comparator.comparingDouble(pos -> pos.distSqr(centerPos)));
        return chairs;
    }
    private static boolean seatOnChair(ServerLevel serverLevel, ServerPlayer participant, BlockPos chairPos) {
        BlockState state = serverLevel.getBlockState(chairPos);
        if (!(state.getBlock() instanceof MountableBlock mountable)) { return false; }
        Vec3 chairCenter = chairPos.getCenter();
        float yaw = (float) (Math.atan2(center.z - chairCenter.z, center.x - chairCenter.x) * 180.0 / Math.PI)
                - 90.0F;
        participant.teleportTo(serverLevel, chairCenter.x, chairCenter.y + 0.6, chairCenter.z, Set.of(), yaw, 10.0F);
        SeatEntity seat = TMMEntities.SEAT.create(serverLevel);
        if (seat == null) { return false; }
        Vec3 sitPos = mountable.getSitPos(serverLevel, state, chairPos);
        Vec3 vec3d = Vec3.atLowerCornerOf(chairPos).add(sitPos);
        seat.moveTo(vec3d.x, vec3d.y, vec3d.z, 0, 0);
        seat.setSeatPos(chairPos);
        serverLevel.addFreshEntity(seat);
        participant.startRiding(seat, true);
        seatEntityIds.add(seat.getId());
        return true;
    }
    private static void broadcastState(ServerLevel serverLevel) {
        refreshVoiceMuted();
        MeetingStateS2CPayload payload = new MeetingStateS2CPayload(phase, center.x, center.y, center.z, phaseEndTick,
                reporterName, victimName, List.copyOf(participants.keySet()),
                phase == PHASE_DISCUSS ? currentSpeakers() : List.of());
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }
    @Nullable
    private static AreasSettings settings(ServerLevel serverLevel) {
        AreasWorldComponent component = AreasWorldComponent.KEY.get(serverLevel);
        return component == null ? null : component.areasSettings;
    }
    private static final String SKIP_RESULT_ID = "meeting_skip";
    private static CompoundTag getVoteOptionCompoundTag(VoteResultOption optresult, ServerLevel serverWorld) {
        var ttag = new CompoundTag();
        var opt = optresult.option();
        ttag.putInt("id", optresult.id());
        ttag.putInt("count", optresult.count());
        ttag.putString("rid", opt.resultId());
        ttag.putString("display", Component.Serializer.toJson(opt.display(), serverWorld.registryAccess()));
        ttag.putString("type", opt.typeId().toString());
        if (opt.isItem() && opt instanceof VoteOption.ItemOption ito) {
            ttag.put("item", ito.stack().save(serverWorld.registryAccess()));
        } else if (opt.isPlayer() && opt instanceof VoteOption.PlayerOption ito) {
            var player_info_tag = new CompoundTag();
            player_info_tag.putUUID("id", ito.uuid());
            player_info_tag.putString("display_name", ito.display().getString());
            ttag.put("player", player_info_tag);
        }
        return ttag;
    }
    private static void startVotingPhase(ServerLevel serverLevel) {
        phase = PHASE_VOTE;
        phaseEndTick = serverLevel.getGameTime() + VOTE_DURATION_SECONDS * 20L;
        List<ServerPlayer> alive = new ArrayList<>(serverLevel.getServer().getPlayerList().getPlayers()).stream()
                .filter(GameUtils::isPlayerAliveAndSurvival).toList();
        if (alive.size() <= 1) {
            endMeeting(false);
            return;
        }
        List<VoteOption> options = new ArrayList<>();
        options.add(VoteOption.text(Component.translatable("meeting.vote.skip"), SKIP_RESULT_ID));
        for (ServerPlayer p : alive) { options.add(new VoteOption.PlayerOption(p.getName(), p.getUUID())); }
        Set<UUID> targetPlayers = new HashSet<>();
        for (ServerPlayer p : alive)
            targetPlayers.add(p.getUUID());
        Consumer<VoteSession> callback = session -> {
            String expelledName = "";
            var results = session.getResults();
            Map<String, Double> effectiveVotes = new HashMap<>();
            double maxVotes = 0;
            for (var entry : results.entrySet()) {
                double effective = entry.getValue().count();
                if (entry.getValue().option() instanceof VoteOption.PlayerOption po) {
                    effective *= getReceivedVoteMultiplier(po.uuid());
                }
                effectiveVotes.put(entry.getKey(), effective);
                maxVotes = Math.max(maxVotes, effective);
            }
            List<String> topResultIds = new ArrayList<>();
            for (var entry : effectiveVotes.entrySet()) {
                if (maxVotes > 1.0E-6 && Math.abs(entry.getValue() - maxVotes) < 1.0E-6) { topResultIds.add(entry.getKey()); }
            }
            endMeeting(false);
            if (topResultIds.size() == 1 && !topResultIds.get(0).equals(SKIP_RESULT_ID)) {
                String resultId = topResultIds.get(0);
                for (VoteOption opt : session.getOptions()) {
                    if (opt.resultId().equals(resultId) && opt instanceof VoteOption.PlayerOption po) {
                        UUID votedOut = po.uuid();
                        ServerPlayer target = serverLevel.getServer().getPlayerList().getPlayer(votedOut);
                        if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                            final var areaCCA = AreasWorldComponent.getInstance(serverLevel);
                            final AreasSettings areasSettings = areaCCA.areasSettings;
                            if (MeetingVoteOutEvent.EVENT.invoker().onVoteOut(serverLevel, target)) {
                                switch (areasSettings.meetingVoteProcessor) {
                                    case FUNCTION: {
                                        var tag = new CompoundTag();
                                        var tag_results = new CompoundTag();
                                        var tag_top_results = new CompoundTag();
                                        {
                                            for (var entry : session.getResults().entrySet()) {
                                                tag_results.put(entry.getKey(),
                                                        getVoteOptionCompoundTag(entry.getValue(), serverLevel));
                                            }
                                        }
                                        {
                                            var tag_top_result_entries = new ListTag();
                                            for (var entry : session.getTopResults()) {
                                                tag_top_result_entries
                                                        .add(getVoteOptionCompoundTag(entry.getValue(), serverLevel));
                                            }
                                            tag_top_results.put("entries", tag_top_result_entries);
                                        }
                                        {
                                            tag.put("results", tag_results);
                                            tag.put("tops", tag_top_results);
                                        }
                                        serverLevel.getServer().getCommandStorage().set(DATA_STORAGE_ID, tag);
                                        if (areasSettings.meetingVoteProcessorFunction != null
                                                && !areasSettings.meetingVoteProcessorFunction.isBlank())
                                            GameUtils.executeFunction(serverLevel.getServer(),
                                                    SREConfig.instance().meetingVoteProcessorFunctionPermission,
                                                    areasSettings.meetingVoteProcessorFunction);
                                    }
                                        break;
                                    case GLOWING:
                                        target.addEffect(ModEffects.of(MobEffects.GLOWING,
                                                areasSettings.meetingVoteProcessorGlowingTime * 20, 1, false, true, true));
                                        break;
                                    case KILL:
                                        GameUtils.killPlayer(target, false, null, GameConstants.DeathReasons.VOTED_OUT);
                                        break;
                                    case FORCE_KILL:
                                        GameUtils.forceKillPlayer(target, false, null, GameConstants.DeathReasons.VOTED_OUT);
                                        break;
                                    default:
                                        break;
                                }
                                expelledName = target.getGameProfile().getName();
                            }
                        }
                        break;
                    }
                }
            }
            List<MeetingVoteResultS2CPayload.VoteEntry> entries = new ArrayList<>();
            for (var entry : results.entrySet()) {
                String playerName = entry.getValue().option().display().getString();
                int count = entry.getValue().count();
                entries.add(new MeetingVoteResultS2CPayload.VoteEntry(playerName, count));
            }
            MeetingVoteResultS2CPayload resultPayload = new MeetingVoteResultS2CPayload(expelledName, entries);
            for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(player, resultPayload);
            }
        };
        VoteManager.builder(Component.translatable("meeting.vote.title"))
                .options(options).duration(VOTE_DURATION_SECONDS * 20).allowReVote(true)
                .showResults(true).syncInterval(20).targetPlayerUUIDs(targetPlayers)
                .maxSelect(1).type("meeting").callback(callback).start();
        broadcastState(serverLevel);
    }
    public static void setVoteWeight(ServerPlayer player, int weight) { voteWeightOverrides.put(player.getUUID(), weight); }
    public static void addVoteWeight(ServerPlayer player, int addedWeight) { addVoterWeight(player.getUUID(), addedWeight); }
    public static void addVoterWeight(UUID uuid, int addedWeight) {
        int current = voteWeightOverrides.getOrDefault(uuid, 1);
        voteWeightOverrides.put(uuid, current + addedWeight);
    }
    public static int getVoteWeight(ServerPlayer player) { return getVoterWeight(player.getUUID()); }
    public static int getVoterWeight(UUID uuid) {
        int weight = voteWeightOverrides.getOrDefault(uuid, 1);
        if (weight >= 2 && level != null) {
            long alive = level.getServer().getPlayerList().getPlayers().stream()
                    .filter(GameUtils::isPlayerAliveAndSurvival).count();
            if (alive > 24)
                weight = Math.max(weight, 3);
        }
        return weight;
    }
    public static void resetVoteWeight(ServerPlayer player) { voteWeightOverrides.remove(player.getUUID()); }
    public static void resetVoterWeight(UUID uuid) { voteWeightOverrides.remove(uuid); }
    public static void resetAllVoteWeights() {
        voteWeightOverrides.clear();
        receivedVoteMultipliers.clear();
    }
    public static void setReceivedVoteMultiplier(ServerPlayer player, double multiplier) {
        receivedVoteMultipliers.put(player.getUUID(), multiplier);
    }
    public static double getReceivedVoteMultiplier(UUID uuid) { return receivedVoteMultipliers.getOrDefault(uuid, 1.0); }
    public static void resetReceivedVoteMultiplier(ServerPlayer player) { receivedVoteMultipliers.remove(player.getUUID()); }
}
