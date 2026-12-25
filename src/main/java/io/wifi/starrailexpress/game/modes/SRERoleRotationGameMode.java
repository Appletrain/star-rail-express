// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleSelectionRules;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.MurderTimeEventComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameLifecycleManager.Selection;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.gamemode.RoleDraftSyncS2CPayload;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SRERoleRotationGameMode extends SREMurderGameMode {
    private final List<UUID> draftOrder = new ArrayList<>();
    private final Map<UUID, String> playerNames = new LinkedHashMap<>();
    private final Map<UUID, SRERole> selectedRoles = new LinkedHashMap<>();
    private final List<SRERole> remainingCandidates = new ArrayList<>();
    private int currentTurnIndex = 0;
    private int turnDurationTicks = 200;
    private int turnTicksLeft = 0;
    private int matchResetTicks = 0;
    private Selection selection;

    public SRERoleRotationGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 2);
    }

    @Override
    public boolean autoTriggerGameTrueStarted() {
        return false;
    }

    @Override
    public boolean isRoleSelectionPending() { return selection != null || GameLifecycleManager.selectionPending(this); }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        Harpymodloader.refreshRoles();
        gameWorldComponent.clearRoleMap();
        addPlayersToTeam(serverWorld.getServer().createCommandSourceStack(), players, "harpymodloader_game");
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:start_game");

        draftOrder.clear();
        playerNames.clear();
        selectedRoles.clear();
        remainingCandidates.clear();
        currentTurnIndex = 0;
        matchResetTicks = SREGameTimeComponent.KEY.get(serverWorld).getResetTime();

        List<ServerPlayer> shuffledPlayers = new ArrayList<>(players);
        Collections.shuffle(shuffledPlayers, new java.util.Random(serverWorld.random.nextLong()));
        for (ServerPlayer player : shuffledPlayers) {
            draftOrder.add(player.getUUID());
            playerNames.put(player.getUUID(), player.getName().getString());
            gameWorldComponent.addRole(player, SpecialGameModeRoles.CUSTOM_PENDING, false);
            applyDraftProtection(player, 1200);
        }
        gameWorldComponent.syncRoles();

        buildCandidatePool(serverWorld, players.size());
        int perRoleSeconds = Math.max(2, SREConfig.instance().roleRotationPerPlayerPerRoleTime);
        int turnSeconds = Math.max(10, Math.min(35, perRoleSeconds * 4));
        this.turnDurationTicks = turnSeconds * 20;
        this.turnTicksLeft = this.turnDurationTicks;
        selection = new Selection(serverWorld, this);

        syncDraftState(serverWorld, true);
    }

    private void buildCandidatePool(ServerLevel serverWorld, int playerCount) {
        int extraChoices = SREConfig.instance().roleRotationForceRoleSettings ? 0 : Math.max(3, playerCount / 2 + 2);
        int poolTarget = playerCount + extraChoices;
        int killerCount = Math.max(1, RoleCountManager.getKillerCount(poolTarget));
        int vigilanteCount = Math.max(1, RoleCountManager.getVigilanteCount(poolTarget));
        int neutralCount = RoleCountManager.getNeutralCount(poolTarget);

        List<RoleInstance> generated = getAllRoles(killerCount, vigilanteCount, neutralCount, poolTarget, 0);
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        for (RoleInstance instance : generated) {
            SRERole role = instance.role();
            if (isSelectableInRotation(role) && seen.add(role.identifier())) {
                remainingCandidates.add(role);
            }
        }

        while (remainingCandidates.size() < poolTarget) {
            // Companions and duplicate draws may leave gaps. Use the same eligible pool for every extra pick.
            var extra = RoleSelectionRules.drawAdditional(remainingCandidates, role ->
                    !seen.contains(role.identifier()) && !role.getFlags().contains("inner.role_rotation.hidden"));
            if (extra == null || !seen.add(extra.identifier())) break;
            remainingCandidates.add(extra);
        }
        while (remainingCandidates.size() < playerCount) {
            remainingCandidates.add(TMMRoles.CIVILIAN);
        }
        Collections.shuffle(remainingCandidates, new java.util.Random(serverWorld.random.nextLong()));
    }

    private static boolean isSelectableInRotation(SRERole role) {
        return role != null
                && RoleSelectionRules.roundMaximum(role) > 0
                && !role.isOtherModeRole()
                && !SREDisableManager.isRoleDisabled(role)
                && !Harpymodloader.VANNILA_ROLES.contains(role)
                && !role.getFlags().contains("inner.role_rotation.hidden");
    }

    private static void applyDraftProtection(ServerPlayer player, int ticks) {
        player.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, ticks, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks, 0, true, false, false));
    }

    public void handleSelectPacket(ServerPlayer player, String requestedRoleId) {
        if (player != null && GameLifecycleManager.runtime(player.level(), this) instanceof SRERoleRotationGameMode runtime
                && runtime != this) {
            runtime.handleSelectPacket(player, requestedRoleId);
            return;
        }
        if (selection == null || player == null || !(player.level() instanceof ServerLevel serverWorld)
                || !selection.accepts(serverWorld)) {
            return;
        }
        if (currentTurnIndex < 0 || currentTurnIndex >= draftOrder.size()) {
            return;
        }
        UUID activeDrafter = draftOrder.get(currentTurnIndex);
        if (!activeDrafter.equals(player.getUUID()) || selectedRoles.containsKey(player.getUUID())) {
            return;
        }
        boolean allowRandom = !SREConfig.instance().hideRandomRoleInRoleRotation;
        SRERole chosen = null;
        if ("random".equalsIgnoreCase(requestedRoleId)) {
            if (!allowRandom || remainingCandidates.isEmpty()) {
                return;
            }
            chosen = remainingCandidates.remove(serverWorld.random.nextInt(remainingCandidates.size()));
        } else {
            ResourceLocation parsed = ResourceLocation.tryParse(requestedRoleId);
            if (parsed == null) {
                return;
            }
            for (int i = 0; i < remainingCandidates.size(); i++) {
                if (remainingCandidates.get(i).identifier().equals(parsed)) {
                    chosen = remainingCandidates.remove(i);
                    break;
                }
            }
        }
        if (chosen == null) {
            return;
        }
        selectedRoles.put(player.getUUID(), chosen);
        Component msg = SREConfig.instance().roleRotationForceRoleSettings
                ? Component.translatable("gui.sre.role_rotation.selected_adjust", RoleUtils.getRoleName(chosen))
                : Component.translatable("gui.sre.role_rotation.selected", RoleUtils.getRoleName(chosen));
        player.displayClientMessage(msg.copy().withStyle(ChatFormatting.GREEN), false);
        advanceTurn(serverWorld);
    }

    private void advanceTurn(ServerLevel serverWorld) {
        currentTurnIndex++;
        while (currentTurnIndex < draftOrder.size()) {
            UUID nextUuid = draftOrder.get(currentTurnIndex);
            ServerPlayer nextPlayer = serverWorld.getServer().getPlayerList().getPlayer(nextUuid);
            if (nextPlayer == null || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(nextPlayer)) {
                if (!remainingCandidates.isEmpty()) {
                    SRERole fallback = remainingCandidates.remove(serverWorld.random.nextInt(remainingCandidates.size()));
                    selectedRoles.put(nextUuid, fallback);
                } else {
                    selectedRoles.put(nextUuid, TMMRoles.CIVILIAN);
                }
                currentTurnIndex++;
                continue;
            }
            break;
        }

        if (currentTurnIndex >= draftOrder.size()) {
            selection.commit(serverWorld, this::finishDraftAndStartMatch);
        } else {
            this.turnTicksLeft = this.turnDurationTicks;
            syncDraftState(serverWorld, true);
        }
    }

    private void syncDraftState(ServerLevel serverWorld, boolean forceOpenForActive) {
        int remainingSec = Math.max(1, (turnTicksLeft + 19) / 20);
        boolean allowRandom = !SREConfig.instance().hideRandomRoleInRoleRotation;
        List<String> candidateIds = remainingCandidates.stream().map(r -> r.identifier().toString()).toList();

        for (int idx = 0; idx < draftOrder.size(); idx++) {
            UUID targetUuid = draftOrder.get(idx);
            ServerPlayer recipient = serverWorld.getServer().getPlayerList().getPlayer(targetUuid);
            if (recipient == null) {
                continue;
            }
            List<RoleDraftSyncS2CPayload.PlayerSlot> slots = new ArrayList<>(draftOrder.size());
            for (UUID slotUuid : draftOrder) {
                SRERole picked = selectedRoles.get(slotUuid);
                String visibleRoleId = (picked != null && slotUuid.equals(targetUuid))
                        ? picked.identifier().toString()
                        : "";
                slots.add(new RoleDraftSyncS2CPayload.PlayerSlot(
                        slotUuid,
                        playerNames.getOrDefault(slotUuid, "Player"),
                        picked != null,
                        visibleRoleId));
            }
            boolean forceOpen = forceOpenForActive && (idx == currentTurnIndex || currentTurnIndex == 0);
            ServerPlayNetworking.send(recipient, new RoleDraftSyncS2CPayload(
                    "role_rotation",
                    forceOpen,
                    remainingSec,
                    currentTurnIndex,
                    idx,
                    false,
                    allowRandom,
                    slots,
                    candidateIds));
        }
    }

    private void finishDraftAndStartMatch(ServerLevel serverWorld) {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverWorld);
        Selection pending = selection;
        if (pending == null || gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || gameWorldComponent.getModeRuntime() != this) return;

        List<ServerPlayer> activePlayers = new ArrayList<>();
        for (UUID uuid : draftOrder) {
            ServerPlayer sp = serverWorld.getServer().getPlayerList().getPlayer(uuid);
            if (sp != null && sp.level() == serverWorld && !io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(sp)) {
                activePlayers.add(sp);
            } else {
                selectedRoles.remove(uuid);
            }
        }

        boolean hasKillerSide = selectedRoles.values().stream()
                .anyMatch(r -> r != null && (r.canUseKiller() || r == TMMRoles.LOOSE_END));
        if (!hasKillerSide && activePlayers.size() >= 2) {
            ServerPlayer adjustedPlayer = activePlayers.get(serverWorld.random.nextInt(activePlayers.size()));
            SRERole killerFallback = remainingCandidates.stream()
                    .filter(SRERole::canUseKiller)
                    .findFirst()
                    .orElseGet(() -> {
                        var extra = RoleSelectionRules.drawAdditional(selectedRoles.values(),
                                role -> role.isKiller() && !role.getFlags().contains("inner.role_rotation.hidden"));
                        return extra != null ? extra : TMMRoles.KILLER;
                    });
            selectedRoles.put(adjustedPlayer.getUUID(), killerFallback);
            adjustedPlayer.sendSystemMessage(Component.translatable("gui.sre.role_rotation.role_adjusted",
                    RoleUtils.getRoleName(killerFallback)).withStyle(ChatFormatting.GOLD));
        }

        long killerCount = selectedRoles.values().stream().filter(r -> r != null && r.isKiller()).count();
        for (ServerPlayer player : activePlayers) {
            ServerPlayNetworking.send(player, RoleDraftSyncS2CPayload.close());
            SRERole role = selectedRoles.getOrDefault(player.getUUID(), TMMRoles.CIVILIAN);
            gameWorldComponent.addRole(player, role, false);
            if (role.canUseKiller()) {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                if (shop.balance < GameConstants.getMoneyStart()) {
                    shop.initializeBalance(GameConstants.getMoneyStart());
                }
            }
        }
        gameWorldComponent.resetRole(SpecialGameModeRoles.CUSTOM_PENDING);

        for (ServerPlayer player : activePlayers) {
            SRERole role = gameWorldComponent.getRole(player);
            PlayerRoleWeightManager.addWeight(player, PlayerRoleWeightManager.getRoleType(role), 1);
            ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                    role.identifier().toString(), (int) killerCount, (int) (activePlayers.size() - killerCount)));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
            if (selection != pending || !pending.isCurrent(serverWorld)) return;
        }

        int modifierRoleCount = (int) (activePlayers.size() * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierRoleCount, serverWorld, gameWorldComponent, activePlayers);
        if (selection != pending || !pending.complete(activePlayers)) return;
        selection = null;
        recordSelectedRoles(serverWorld, gameWorldComponent, activePlayers);
        if (!pending.isCurrent(serverWorld)) return;
        MurderTimeEventComponent.KEY.get(serverWorld).initializeDefaults();
        if (matchResetTicks > 0) {
            SREGameTimeComponent.KEY.get(serverWorld).setTime(matchResetTicks);
        }

        int safeCooldown = Math.max(20, SREConfig.instance().safeTimeCooldown * 20);
        this.safeTimeStarted = serverWorld.getGameTime();
        for (ServerPlayer player : activePlayers) {
            SREPlayerTaskComponent.KEY.get(player).init();
            SREPlayerMinigameTaskComponent.KEY.get(player).init();
        }
        GameUtils.addItemCooldowns(serverWorld, safeCooldown);
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        resetServerState();
        for (ServerPlayer player : serverWorld.players()) {
            ServerPlayNetworking.send(player, RoleDraftSyncS2CPayload.close());
        }
        super.finalizeGame(serverWorld, gameWorldComponent);
    }

    @Override
    public void resetServerState() {
        super.resetServerState();
        selection = null;
        currentTurnIndex = 0;
        turnTicksLeft = 0;
        matchResetTicks = 0;
        draftOrder.clear();
        playerNames.clear();
        selectedRoles.clear();
        remainingCandidates.clear();
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        if (GameLifecycleManager.runtime(serverWorld, this) instanceof SRERoleRotationGameMode runtime && runtime != this) {
            runtime.tickServerGameLoop(serverWorld, gameWorldComponent);
            return;
        }
        if (selection != null) {
            if (!selection.accepts(serverWorld)) return;
            if (matchResetTicks > 0) {
                SREGameTimeComponent.KEY.get(serverWorld).setTime(matchResetTicks);
            }
            for (UUID uuid : draftOrder) {
                ServerPlayer p = serverWorld.getServer().getPlayerList().getPlayer(uuid);
                if (p != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)) {
                    applyDraftProtection(p, 60);
                }
            }
            if (currentTurnIndex >= draftOrder.size()) {
                selection.commit(serverWorld, this::finishDraftAndStartMatch);
                return;
            }
            UUID currentUuid = draftOrder.get(currentTurnIndex);
            ServerPlayer activePlayer = serverWorld.getServer().getPlayerList().getPlayer(currentUuid);
            if (activePlayer == null || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(activePlayer)) {
                advanceTurn(serverWorld);
                return;
            }

            turnTicksLeft--;
            if (turnTicksLeft <= 0) {
                SRERole autoRole = remainingCandidates.isEmpty()
                        ? TMMRoles.CIVILIAN
                        : remainingCandidates.remove(serverWorld.random.nextInt(remainingCandidates.size()));
                selectedRoles.put(currentUuid, autoRole);
                activePlayer.sendSystemMessage(Component.translatable(
                        "gui.sre.role_rotation.selection_timeout",
                        turnDurationTicks / 20,
                        RoleUtils.getRoleName(autoRole)).withStyle(ChatFormatting.YELLOW));
                advanceTurn(serverWorld);
            } else if (turnTicksLeft % 20 == 0) {
                syncDraftState(serverWorld, false);
            }
            return;
        }
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
    }
}
