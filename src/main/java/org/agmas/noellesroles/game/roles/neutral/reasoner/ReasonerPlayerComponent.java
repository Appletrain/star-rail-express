// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.reasoner;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.ReasonerOpenScreenS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
public class ReasonerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ReasonerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            Noellesroles.id("reasoner"), ReasonerPlayerComponent.class, ReasonerPlayerComponent::new);
    public static final int GIVE_COMPASS_TICKS = 2 * 60 * 20;
    public static final int KILLER_QUESTION_TICKS = 3 * 60 * 20;
    private static final int MAX_TARGET_PICK_ATTEMPTS = 8;
    private final Player player;
    private boolean compassGiven;
    private long compassStartWorldTick = -1;
    private UUID roleQuestionTarget;
    private UUID bodyQuestionTarget;
    private UUID taskQuestionTarget;
    private boolean solvedAliveCount;
    private boolean solvedRole;
    private boolean solvedDeathReason;
    private boolean solvedTask;
    private boolean solvedKillerCount;
    public ReasonerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        compassGiven = false;
        compassStartWorldTick = (player != null && !player.level().isClientSide())
                ? player.level().getGameTime() : -1L;
        roleQuestionTarget = null;
        bodyQuestionTarget = null;
        taskQuestionTarget = null;
        solvedAliveCount = false;
        solvedRole = false;
        solvedDeathReason = false;
        solvedTask = false;
        solvedKillerCount = false;
        sync();
    }
    @Override public void clear() { init(); }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(player);
        }
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRole(player, ModRoles.REASONER)) { return; }
        if (!game.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        ServerLevel serverLevel = serverPlayer.serverLevel();
        boolean changed = false;
        if (!compassGiven) {
            if (compassStartWorldTick < 0) {
                compassStartWorldTick = serverLevel.getGameTime();
                changed = true;
            }
            long elapsed = serverLevel.getGameTime() - compassStartWorldTick;
            if (elapsed >= GIVE_COMPASS_TICKS && (elapsed == GIVE_COMPASS_TICKS || elapsed % 20 == 0)) {
                if (giveCompass(serverPlayer)) {
                    compassGiven = true;
                    changed = true;
                }
            }
        }
        if (serverLevel.getGameTime() % 20 == 0 && solvedAliveCount && solvedRole && solvedDeathReason && !solvedTask
                && solvedKillerCount) {
            checkWin(serverLevel);
        }
        if (changed) { sync(); }
    }
    private ReasonerOpenScreenS2CPacket buildOpenScreenPacket(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        refreshQuestionTargets(level);
        String roleTargetName = getRoleQuestionTargetName(level);
        String bodyTargetName = getBodyQuestionTargetName(level);
        String taskTargetName = getTaskQuestionTargetName(level);
        boolean deathAvailable = deadPlayerCount(level) >= 3 && bodyQuestionTarget != null && !"?".equals(bodyTargetName);
        boolean hideRole = solvedRole || "?".equals(roleTargetName);
        boolean hideTask = solvedTask || getRemainingTaskTargets(level).isEmpty() || "?".equals(taskTargetName);
        int vanillaCooldown = serverPlayer.getCooldowns().isOnCooldown(ModItems.REASONER_COMPASS) ? 1 : 0;
        return new ReasonerOpenScreenS2CPacket(roleTargetName, bodyTargetName, taskTargetName, deathAvailable,
                getElapsedTicks() >= KILLER_QUESTION_TICKS, solvedAliveCount, hideRole, solvedDeathReason, hideTask,
                solvedKillerCount, vanillaCooldown);
    }
    public void openCompass(ServerPlayer serverPlayer) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!game.isRole(serverPlayer, ModRoles.REASONER) || !game.isRunning()
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer) || !compassGiven || !hasCompass(serverPlayer)) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.reasoner.unavailable").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (serverPlayer.getCooldowns().isOnCooldown(ModItems.REASONER_COMPASS)) { return; }
        ServerPlayNetworking.send(serverPlayer, buildOpenScreenPacket(serverPlayer));
    }
    public void submitAnswer(ServerPlayer serverPlayer, int question, String answer) {
        if (serverPlayer == null || answer == null) { return; }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!game.isRole(serverPlayer, ModRoles.REASONER) || !game.isRunning()
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer) || !game.isSkillAvailable) {
            return;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME) || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
        }
        if (!compassGiven || !hasCompass(serverPlayer)) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.reasoner.unavailable").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (question < 1 || question > 5) { return; }
        if (serverPlayer.getCooldowns().isOnCooldown(ModItems.REASONER_COMPASS)) { return; }
        if (isSolved(question)) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.reasoner.already_solved").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        ServerLevel level = serverPlayer.serverLevel();
        if (!isQuestionTargetStillValid(level, question)) {
            refreshQuestionTargets(level);
            if (question == 4 && getRemainingTaskTargets(level).isEmpty()) {
                checkWin(level);
                return;
            }
            if ((question == 3 && (deadPlayerCount(level) < 3 || bodyQuestionTarget == null))
                    || (question == 5 && getElapsedTicks() < KILLER_QUESTION_TICKS)) {
                serverPlayer.displayClientMessage(Component.translatable(
                        "message.noellesroles.reasoner.unavailable").withStyle(ChatFormatting.RED), true);
                return;
            }
            ServerPlayNetworking.send(serverPlayer, buildOpenScreenPacket(serverPlayer));
            return;
        }
        boolean correct = switch (question) {
            case 1 -> checkAliveCount(answer);
            case 2 -> checkRoleAnswer(level, answer);
            case 3 -> checkDeathReasonAnswer(level, answer);
            case 4 -> checkTaskAnswer(level, answer);
            case 5 -> checkKillerCountAnswer(level, answer);
            default -> false;
        };
        serverPlayer.getCooldowns().addCooldown(ModItems.REASONER_COMPASS, 35 * 20);
        if (correct) {
            markSolved(question);
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.reasoner.correct", solvedCount(), 5).withStyle(ChatFormatting.GREEN), true);
            checkWin(level);
        } else {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.reasoner.incorrect").withStyle(ChatFormatting.RED), true);
        }
        sync();
    }
    private boolean isQuestionTargetStillValid(ServerLevel level, int question) {
        return switch (question) {
            case 1 -> true;
            case 2 -> {
                if (roleQuestionTarget == null) { yield false; }
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(roleQuestionTarget);
                yield target != null && !target.getUUID().equals(player.getUUID())
                        && GameUtils.isPlayerAliveAndSurvival(target);
            }
            case 3 -> deadPlayerCount(level) >= 3 && bodyQuestionTarget != null
                    && findBody(level, bodyQuestionTarget) != null
                    && !"?".equals(getBodyQuestionTargetName(level));
            case 4 -> {
                if (taskQuestionTarget == null) { yield false; }
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(taskQuestionTarget);
                yield target != null && !target.getUUID().equals(player.getUUID())
                        && GameUtils.isPlayerAliveAndSurvival(target) && isInnocentNonNeutral(target)
                        && !SREPlayerTaskComponent.KEY.get(target).tasks.isEmpty();
            }
            case 5 -> getElapsedTicks() >= KILLER_QUESTION_TICKS;
            default -> false;
        };
    }
    private boolean giveCompass(ServerPlayer serverPlayer) {
        if (hasCompass(serverPlayer)) { return true; }
        if (RoleUtils.insertStackInFreeSlot(serverPlayer, ModItems.REASONER_COMPASS.getDefaultInstance())) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.reasoner.compass_given").withStyle(ChatFormatting.GOLD), false);
            return true;
        }
        return false;
    }
    private boolean hasCompass(ServerPlayer serverPlayer) {
        return SREItemUtils.hasItem(serverPlayer, ModItems.REASONER_COMPASS);
    }
    private int getElapsedTicks() {
        if (player.level() instanceof ServerLevel sl) {
            long startWorldTick = SREGameTimeComponent.KEY.get(sl).getStartWorldTick();
            if (startWorldTick > 0) { return (int) Math.max(0L, sl.getGameTime() - startWorldTick); }
            if (compassStartWorldTick >= 0) { return (int) Math.max(0L, sl.getGameTime() - compassStartWorldTick); }
        }
        return 0;
    }
    private void refreshQuestionTargets(ServerLevel level) {
        UUID self = player.getUUID();
        List<ServerPlayer> alive = alivePlayers(level);
        List<ServerPlayer> roleCandidates = alive.stream()
                .filter(p -> !p.getUUID().equals(self)
                        && level.getServer().getPlayerList().getPlayer(p.getUUID()) != null)
                .toList();
        if (roleQuestionTarget == null || roleCandidates.stream().noneMatch(p -> p.getUUID().equals(roleQuestionTarget))) {
            roleQuestionTarget = pickValidPlayerUuid(level, roleCandidates);
        }
        List<PlayerBodyEntity> bodies = getBodyTargets(level).stream().filter(b -> b.getPlayerUuid() != null
                        && !b.getPlayerUuid().equals(self)
                        && level.getServer().getPlayerList().getPlayer(b.getPlayerUuid()) != null
                        && !GameUtils.isPlayerAliveAndSurvival(level.getServer().getPlayerList().getPlayer(b.getPlayerUuid())))
                .toList();
        if (bodyQuestionTarget == null || bodies.stream().noneMatch(b -> b.getPlayerUuid() != null && b.getPlayerUuid().equals(bodyQuestionTarget))
                || "?".equals(getBodyQuestionTargetName(level))) {
            bodyQuestionTarget = pickValidBodyOwner(level, bodies);
        }
        List<ServerPlayer> taskTargets = getRemainingTaskTargets(level).stream()
                .filter(p -> level.getServer().getPlayerList().getPlayer(p.getUUID()) != null)
                .toList();
        if (taskQuestionTarget == null || taskTargets.stream().noneMatch(p -> p.getUUID().equals(taskQuestionTarget))) {
            taskQuestionTarget = pickValidPlayerUuid(level, taskTargets);
        }
    }
    private UUID pickValidPlayerUuid(ServerLevel level, List<ServerPlayer> candidates) {
        if (candidates.isEmpty()) { return null; }
        int attempts = Math.min(MAX_TARGET_PICK_ATTEMPTS, candidates.size());
        for (int i = 0; i < attempts; i++) {
            UUID picked = pickRandomUuid(candidates);
            if (picked != null && level.getServer().getPlayerList().getPlayer(picked) != null) {
                return picked;
            }
        }
        for (ServerPlayer candidate : candidates) {
            if (level.getServer().getPlayerList().getPlayer(candidate.getUUID()) != null) {
                return candidate.getUUID();
            }
        }
        return null;
    }
    private UUID pickValidBodyOwner(ServerLevel level, List<PlayerBodyEntity> bodies) {
        if (bodies.isEmpty()) { return null; }
        int attempts = Math.min(MAX_TARGET_PICK_ATTEMPTS, bodies.size());
        for (int i = 0; i < attempts; i++) {
            UUID picked = pickRandomBodyOwner(bodies);
            if (picked != null && level.getServer().getPlayerList().getPlayer(picked) != null
                    && findBody(level, picked) != null) {
                return picked;
            }
        }
        for (PlayerBodyEntity body : bodies) {
            UUID owner = body.getPlayerUuid();
            if (owner != null && level.getServer().getPlayerList().getPlayer(owner) != null) {
                return owner;
            }
        }
        return null;
    }
    private boolean checkAliveCount(String answer) {
        Integer guessed = parseNonNegativeInt(answer);
        return guessed != null && guessed == alivePlayers((ServerLevel) player.level()).size();
    }
    private boolean checkRoleAnswer(ServerLevel level, String answer) {
        if (solvedRole || roleQuestionTarget == null) { return false; }
        Player target = level.getServer().getPlayerList().getPlayer(roleQuestionTarget);
        if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
        SRERole role = SREGameWorldComponent.KEY.get(level).getRole(target);
        return role != null && role.identifier().toString().equals(answer);
    }
    private boolean checkDeathReasonAnswer(ServerLevel level, String answer) {
        if (solvedDeathReason || deadPlayerCount(level) < 3 || bodyQuestionTarget == null) { return false; }
        PlayerBodyEntity body = findBody(level, bodyQuestionTarget);
        return body != null && answer.equals(body.getDeathReason());
    }
    private boolean checkTaskAnswer(ServerLevel level, String answer) {
        if (solvedTask || taskQuestionTarget == null) { return false; }
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(taskQuestionTarget);
        if (target == null || !GameUtils.isPlayerAliveAndSurvival(target) || !isInnocentNonNeutral(target)) { return false; }
        try {
            SREPlayerTaskComponent.Task task = SREPlayerTaskComponent.Task.valueOf(answer);
            return SREPlayerTaskComponent.KEY.get(target).tasks.containsKey(task);
        } catch (IllegalArgumentException ignored) { return false; }
    }
    private boolean checkKillerCountAnswer(ServerLevel level, String answer) {
        if (solvedKillerCount || getElapsedTicks() < KILLER_QUESTION_TICKS) { return false; }
        Integer guessed = parseNonNegativeInt(answer);
        return guessed != null && guessed == aliveKillerCount(level);
    }
    private int aliveKillerCount(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        List<UUID> killerTeam = game.getAllKillerTeamPlayers();
        int count = 0;
        for (ServerPlayer p : alivePlayers(level)) {
            SRERole role = game.getRole(p);
            if (role != null && (role.canUseKiller() || killerTeam.contains(p.getUUID()))) { count++; }
        }
        return count;
    }
    private int deadPlayerCount(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        List<ServerPlayer> players = level.players();
        int count = 0;
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer p = players.get(i);
            if (game.getRole(p) != null && !GameUtils.isPlayerAliveAndSurvival(p)) {
                count++;
            }
        }
        return count;
    }
    private boolean isInnocentNonNeutral(ServerPlayer target) {
        SRERole role = SREGameWorldComponent.KEY.get(target.level()).getRole(target);
        return role != null && role.isInnocent() && !role.canUseKiller() && !role.isNeutrals();
    }
    private List<ServerPlayer> getRemainingTaskTargets(ServerLevel level) {
        UUID self = player.getUUID();
        return alivePlayers(level).stream()
                .filter(p -> !p.getUUID().equals(self))
                .filter(this::isInnocentNonNeutral)
                .filter(p -> !SREPlayerTaskComponent.KEY.get(p).tasks.isEmpty())
                .toList();
    }
    private List<ServerPlayer> alivePlayers(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        List<ServerPlayer> players = level.players();
        List<ServerPlayer> alive = new java.util.ArrayList<>(players.size());
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer p = players.get(i);
            if (game.getRole(p) != null && GameUtils.isPlayerAliveAndSurvival(p)) {
                alive.add(p);
            }
        }
        return alive;
    }
    private static boolean isRealBody(PlayerBodyEntity body) {
        if (org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(body)) {
            return false;
        }
        var bodyComp = io.wifi.starrailexpress.cca.PlayerBodyEntityComponent.KEY.getNullable(body);
        return bodyComp == null || !bodyComp.isFakeBody;
    }
    @SuppressWarnings("unchecked")
    private List<PlayerBodyEntity> getBodyTargets(ServerLevel level) {
        return (List<PlayerBodyEntity>) level.getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(PlayerBodyEntity.class),
                body -> body.getPlayerUuid() != null && isRealBody(body));
    }
    private PlayerBodyEntity findBody(ServerLevel level, UUID owner) {
        List<? extends PlayerBodyEntity> matched = level.getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(PlayerBodyEntity.class),
                body -> owner.equals(body.getPlayerUuid()) && isRealBody(body));
        return matched.isEmpty() ? null : matched.getFirst();
    }
    private UUID pickRandomUuid(List<ServerPlayer> players) {
        if (players.isEmpty()) { return null; }
        return players.get(player.level().random.nextInt(players.size())).getUUID();
    }
    private UUID pickRandomBodyOwner(List<PlayerBodyEntity> bodies) {
        if (bodies.isEmpty()) { return null; }
        return bodies.get(player.level().random.nextInt(bodies.size())).getPlayerUuid();
    }
    private String getRoleQuestionTargetName(ServerLevel level) {
        ServerPlayer target = roleQuestionTarget == null ? null : level.getServer().getPlayerList().getPlayer(roleQuestionTarget);
        return target == null ? "?" : target.getGameProfile().getName();
    }
    private String getBodyQuestionTargetName(ServerLevel level) {
        PlayerBodyEntity body = bodyQuestionTarget == null ? null : findBody(level, bodyQuestionTarget);
        if (body == null || body.getPlayerUuid() == null) { return "?"; }
        ServerPlayer target = level.getServer().getPlayerList().getPlayer(body.getPlayerUuid());
        if (target != null) { return target.getGameProfile().getName(); }
        return "?";
    }
    private String getTaskQuestionTargetName(ServerLevel level) {
        ServerPlayer target = taskQuestionTarget == null ? null : level.getServer().getPlayerList().getPlayer(taskQuestionTarget);
        return target == null ? "?" : target.getGameProfile().getName();
    }
    private void markSolved(int question) {
        switch (question) {
            case 1 -> solvedAliveCount = true;
            case 2 -> solvedRole = true;
            case 3 -> solvedDeathReason = true;
            case 4 -> solvedTask = true;
            case 5 -> solvedKillerCount = true;
            default -> {
            }
        }
    }
    private boolean isSolved(int question) {
        return switch (question) {
            case 1 -> solvedAliveCount;
            case 2 -> solvedRole;
            case 3 -> solvedDeathReason;
            case 4 -> solvedTask;
            case 5 -> solvedKillerCount;
            default -> false;
        };
    }
    public int getSolvedCount() { return solvedCount(); }
    public boolean isCompassGiven() { return compassGiven; }
    public int getCompassRemainingTicks() {
        if (compassGiven || compassStartWorldTick < 0 || player == null || player.level() == null) { return 0; }
        long elapsed = player.level().getGameTime() - compassStartWorldTick;
        return (int) Math.max(0L, GIVE_COMPASS_TICKS - elapsed);
    }
    private int solvedCount() {
        int count = 0;
        if (solvedAliveCount) count++;
        if (solvedRole) count++;
        if (solvedDeathReason) count++;
        if (solvedTask) count++;
        if (solvedKillerCount) count++;
        return count;
    }
    private boolean isVictoryReady(ServerLevel level) {
        return solvedAliveCount && solvedRole && solvedDeathReason && solvedKillerCount
                && (solvedTask || getRemainingTaskTargets(level).isEmpty());
    }
    private void checkWin(ServerLevel level) {
        if (!solvedTask && getRemainingTaskTargets(level).isEmpty()) {
            solvedTask = true;
            sync();
        }
        if (isVictoryReady(level)) {
            RoleUtils.customWinnerWin(level, GameUtils.WinStatus.CUSTOM,
                    ModRoles.REASONER_ID.toString(), OptionalInt.of(ModRoles.REASONER.color()));
        }
    }
    public static boolean checkReasonerVictory(ServerLevel level) {
        if (level == null) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (!gameWorld.isRunning()) { return false; }
        for (ServerPlayer sp : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(sp) || PelicanManager.isStashed(sp)) { continue; }
            if (!gameWorld.isRole(sp, ModRoles.REASONER)) { continue; }
            ReasonerPlayerComponent comp = KEY.getNullable(sp);
            if (comp != null && comp.isVictoryReady(level)) {
                RoleUtils.customWinnerWin(level, GameUtils.WinStatus.CUSTOM,
                        ModRoles.REASONER_ID.toString(), OptionalInt.of(ModRoles.REASONER.color()));
                return true;
            }
        }
        return false;
    }
    private Integer parseNonNegativeInt(String answer) {
        try {
            int value = Integer.parseInt(answer.trim());
            return value >= 0 ? value : null;
        } catch (NumberFormatException ignored) { return null; }
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("compassGiven", compassGiven);
        tag.putLong("compassStartWorldTick", compassStartWorldTick);
        tag.putBoolean("solvedAliveCount", solvedAliveCount);
        tag.putBoolean("solvedRole", solvedRole);
        tag.putBoolean("solvedDeathReason", solvedDeathReason);
        tag.putBoolean("solvedTask", solvedTask);
        tag.putBoolean("solvedKillerCount", solvedKillerCount);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        compassGiven = tag.getBoolean("compassGiven");
        compassStartWorldTick = tag.getLong("compassStartWorldTick");
        solvedAliveCount = tag.getBoolean("solvedAliveCount");
        solvedRole = tag.getBoolean("solvedRole");
        solvedDeathReason = tag.getBoolean("solvedDeathReason");
        solvedTask = tag.getBoolean("solvedTask");
        solvedKillerCount = tag.getBoolean("solvedKillerCount");
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        writeToSyncNbt(tag, registryLookup);
        if (roleQuestionTarget != null) tag.putUUID("roleQuestionTarget", roleQuestionTarget);
        if (bodyQuestionTarget != null) tag.putUUID("bodyQuestionTarget", bodyQuestionTarget);
        if (taskQuestionTarget != null) tag.putUUID("taskQuestionTarget", taskQuestionTarget);
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        readFromSyncNbt(tag, registryLookup);
        roleQuestionTarget = tag.hasUUID("roleQuestionTarget") ? tag.getUUID("roleQuestionTarget") : null;
        bodyQuestionTarget = tag.hasUUID("bodyQuestionTarget") ? tag.getUUID("bodyQuestionTarget") : null;
        taskQuestionTarget = tag.hasUUID("taskQuestionTarget") ? tag.getUUID("taskQuestionTarget") : null;
    }
}
