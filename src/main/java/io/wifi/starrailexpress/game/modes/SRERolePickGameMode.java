// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.SREConfig;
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
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SRERolePickGameMode extends SREMurderGameMode {
    private final List<UUID> participants = new ArrayList<>();
    private final Map<UUID, String> participantNames = new LinkedHashMap<>();
    private final Map<UUID, SRERole> selectedRoles = new LinkedHashMap<>();
    private final List<SRERole> selectableRoles = new ArrayList<>();
    private int selectTicksLeft = 0;
    private int matchResetTicks = 0;
    private Selection selection;

    public SRERolePickGameMode(ResourceLocation identifier) {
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

        participants.clear();
        participantNames.clear();
        selectedRoles.clear();
        selectableRoles.clear();
        matchResetTicks = SREGameTimeComponent.KEY.get(serverWorld).getResetTime();

        for (SRERole role : Noellesroles.getAllRolesSorted()) {
            if (role != null
                    && !role.isOtherModeRole()
                    && !SREDisableManager.isRoleDisabled(role)
                    && role != TMMRoles.DISCOVERY_CIVILIAN) {
                selectableRoles.add(role);
            }
        }
        if (selectableRoles.isEmpty()) {
            selectableRoles.add(TMMRoles.CIVILIAN);
            selectableRoles.add(TMMRoles.KILLER);
        }

        for (ServerPlayer player : players) {
            participants.add(player.getUUID());
            participantNames.put(player.getUUID(), player.getName().getString());
            gameWorldComponent.addRole(player, SpecialGameModeRoles.CUSTOM_PENDING, false);
            applyPickProtection(player, 1200);
        }
        gameWorldComponent.syncRoles();

        int forceSeconds = Math.max(8, SREConfig.instance().customRoleModeForceSelectTime);
        this.selectTicksLeft = forceSeconds * 20;
        selection = new Selection(serverWorld, this);

        syncPickState(serverWorld, true);
    }

    private static void applyPickProtection(ServerPlayer player, int ticks) {
        player.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, ticks, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks, 0, true, false, false));
    }

    public void handleSelectPacket(ServerPlayer player, String requestedRoleId) {
        if (player != null && GameLifecycleManager.runtime(player.level(), this) instanceof SRERolePickGameMode runtime
                && runtime != this) {
            runtime.handleSelectPacket(player, requestedRoleId);
            return;
        }
        if (selection == null || player == null || !(player.level() instanceof ServerLevel serverWorld)
                || !selection.accepts(serverWorld)) {
            return;
        }
        if (!participants.contains(player.getUUID()) || selectableRoles.isEmpty()) {
            return;
        }
        SRERole chosen = null;
        if ("random".equalsIgnoreCase(requestedRoleId)) {
            chosen = selectableRoles.get(serverWorld.random.nextInt(selectableRoles.size()));
        } else {
            ResourceLocation parsed = ResourceLocation.tryParse(requestedRoleId);
            if (parsed == null) {
                return;
            }
            for (SRERole candidate : selectableRoles) {
                if (candidate.identifier().equals(parsed)) {
                    chosen = candidate;
                    break;
                }
            }
        }
        if (chosen == null) {
            return;
        }
        selectedRoles.put(player.getUUID(), chosen);
        player.displayClientMessage(
                Component.translatable("gui.sre.role_rotation.selected", RoleUtils.getRoleName(chosen))
                        .withStyle(ChatFormatting.GREEN),
                false);

        if (allAliveParticipantsSelected(serverWorld)) {
            selection.commit(serverWorld, this::finishSelectionAndStartMatch);
        } else {
            syncPickState(serverWorld, false);
        }
    }

    private boolean allAliveParticipantsSelected(ServerLevel serverWorld) {
        for (UUID uuid : participants) {
            ServerPlayer sp = serverWorld.getServer().getPlayerList().getPlayer(uuid);
            if (sp != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp) && !selectedRoles.containsKey(uuid)) {
                return false;
            }
        }
        return true;
    }

    private void syncPickState(ServerLevel serverWorld, boolean forceOpen) {
        int remainingSec = Math.max(1, (selectTicksLeft + 19) / 20);
        List<String> candidateIds = selectableRoles.stream().map(r -> r.identifier().toString()).toList();

        for (int idx = 0; idx < participants.size(); idx++) {
            UUID targetUuid = participants.get(idx);
            ServerPlayer recipient = serverWorld.getServer().getPlayerList().getPlayer(targetUuid);
            if (recipient == null) {
                continue;
            }
            SRERole ownPick = selectedRoles.get(targetUuid);
            List<RoleDraftSyncS2CPayload.PlayerSlot> slots = new ArrayList<>(participants.size());
            for (UUID slotUuid : participants) {
                SRERole picked = selectedRoles.get(slotUuid);
                String visible = (picked != null && slotUuid.equals(targetUuid))
                        ? picked.identifier().toString()
                        : "";
                slots.add(new RoleDraftSyncS2CPayload.PlayerSlot(
                        slotUuid,
                        participantNames.getOrDefault(slotUuid, "Player"),
                        picked != null,
                        visible));
            }
            ServerPlayNetworking.send(recipient, new RoleDraftSyncS2CPayload(
                    "role_pick",
                    forceOpen && ownPick == null,
                    remainingSec,
                    -1,
                    idx,
                    false,
                    true,
                    slots,
                    candidateIds));
        }
    }

    private void finishSelectionAndStartMatch(ServerLevel serverWorld) {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverWorld);
        Selection pending = selection;
        if (pending == null || gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || gameWorldComponent.getModeRuntime() != this) return;

        List<ServerPlayer> activePlayers = new ArrayList<>();
        List<ServerPlayer> timedOutPlayers = new ArrayList<>();
        for (UUID uuid : participants) {
            ServerPlayer sp = serverWorld.getServer().getPlayerList().getPlayer(uuid);
            if (sp != null && sp.level() == serverWorld && !io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(sp)) {
                activePlayers.add(sp);
                if (!selectedRoles.containsKey(uuid)) {
                    SRERole auto = selectableRoles.get(serverWorld.random.nextInt(selectableRoles.size()));
                    selectedRoles.put(uuid, auto);
                    timedOutPlayers.add(sp);
                    sp.sendSystemMessage(Component.translatable("gui.sre.role_rotation.auto_assigned",
                            RoleUtils.getRoleName(auto)).withStyle(ChatFormatting.YELLOW));
                }
            } else {
                selectedRoles.remove(uuid);
            }
        }

        boolean hasHostile = selectedRoles.values().stream()
                .anyMatch(r -> r != null && (r.canUseKiller() || r == TMMRoles.LOOSE_END || !r.isInnocent()));
        if (!hasHostile && activePlayers.size() >= 2) {
            List<ServerPlayer> pool = timedOutPlayers.isEmpty() ? activePlayers : timedOutPlayers;
            ServerPlayer chosenKiller = pool.get(serverWorld.random.nextInt(pool.size()));
            SRERole killerRole = SREEvilWarGameMode.pickRandomEvilWarKillerRole(serverWorld);
            selectedRoles.put(chosenKiller.getUUID(), killerRole);
            chosenKiller.sendSystemMessage(Component.translatable("gui.sre.role_rotation.role_adjusted",
                    RoleUtils.getRoleName(killerRole)).withStyle(ChatFormatting.GOLD));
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
        selectTicksLeft = 0;
        matchResetTicks = 0;
        participants.clear();
        participantNames.clear();
        selectedRoles.clear();
        selectableRoles.clear();
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        if (GameLifecycleManager.runtime(serverWorld, this) instanceof SRERolePickGameMode runtime && runtime != this) {
            runtime.tickServerGameLoop(serverWorld, gameWorldComponent);
            return;
        }
        if (selection != null) {
            if (!selection.accepts(serverWorld)) return;
            if (matchResetTicks > 0) {
                SREGameTimeComponent.KEY.get(serverWorld).setTime(matchResetTicks);
            }
            for (UUID uuid : participants) {
                ServerPlayer p = serverWorld.getServer().getPlayerList().getPlayer(uuid);
                if (p != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)) {
                    applyPickProtection(p, 60);
                }
            }
            if (allAliveParticipantsSelected(serverWorld)) {
                selection.commit(serverWorld, this::finishSelectionAndStartMatch);
                return;
            }
            selectTicksLeft--;
            if (selectTicksLeft <= 0) {
                selection.commit(serverWorld, this::finishSelectionAndStartMatch);
            } else if (selectTicksLeft % 20 == 0) {
                syncPickState(serverWorld, false);
            }
            return;
        }
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
    }
}
