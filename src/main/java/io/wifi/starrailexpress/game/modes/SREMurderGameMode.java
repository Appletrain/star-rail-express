// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.contract.record.RoleCardProviderSpi;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.game.EndEvaluation;
import io.wifi.starrailexpress.game.RoundOutcome;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;

import io.wifi.starrailexpress.api.RoleCatalog;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.RoleWeightedUtil;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.harpymodloader.modded_murder.PlayerRoleAssigner;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import java.util.*;
import java.util.stream.Collectors;
public class SREMurderGameMode extends GameMode {
    public enum PassiveIncomeTier { NONE, STANDARD, CIVILIAN }
    public static PassiveIncomeTier resolvePassiveIncomeTier(@Nullable SRERole role, boolean converted) {
        if (role == null || role.isPassiveIncomeDisabled()) {
            return PassiveIncomeTier.NONE;
        }
        if (role.canAutoAddMoney()) {
            return PassiveIncomeTier.STANDARD;
        }
        if (!converted && role.isInnocent() && !role.isVigilanteTeam() && !role.isNeutrals()) {
            return PassiveIncomeTier.CIVILIAN;
        }
        return PassiveIncomeTier.NONE;
    }
    public SREMurderGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 6);
    }
    @Override public boolean shouldRecordPlayerStats() { return true; }
    void recordSelectedRoles(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> participants) {
        HashMap<UUID, SRERole> roles = new HashMap<>();
        ArrayList<ServerPlayer> assigned = new ArrayList<>();
        for (ServerPlayer player : participants) {
            SRERole role = game.getRole(player);
            if (role != null) {
                roles.put(player.getUUID(), role);
                assigned.add(player);
            }
        }
        SRE.REPLAY_MANAGER.updateReplayInitialRoles(assigned, roles);
        recordPlayerStats(world, game, assigned);
    }
    public SREMurderGameMode(ResourceLocation identifier, int defaultStartTime, int minPlayerCount) {
        super(identifier, defaultStartTime, minPlayerCount);
    }
    @Override public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:end_game");
        MurderTimeEventComponent.KEY.get(serverWorld).clear();
        removePlayersFromTeam(serverWorld.getServer().createCommandSourceStack(), "harpymodloader_game");
        super.finalizeGame(serverWorld, gameWorldComponent);
    }
    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(serverWorld);
        Harpymodloader.refreshRoles();
        gameWorldComponent.clearRoleMap();
        addPlayersToTeam(serverWorld.getServer().createCommandSourceStack(), players, "harpymodloader_game");
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:start_game");
        if (!current.getAsBoolean()) return;
        MurderTimeEventComponent.KEY.get(serverWorld).initializeDefaults();
        assignRole(serverWorld, gameWorldComponent, players);
    }
    public static void assignRole(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(serverWorld);
        if (!current.getAsBoolean()) return;
        beforeAssignment.accept(serverWorld, players);
        var cards = RoleCardProviderSpi.EVENT.invoker();
        try {
            cards.beforeAssignment(players);
            assignWithReservations(serverWorld, gameWorldComponent, players, current);
        } finally {
            cards.afterAssignment();
        }
    }

    private static void assignWithReservations(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
                                               List<ServerPlayer> players, java.util.function.BooleanSupplier current) {
        Map<Player, SRERole> roleAssignments = assignRolesToPlayers(serverWorld, players);
        if (!current.getAsBoolean()) return;
        OnGamePlayerRolesConfirm.EVENT.invoker().beforeAssignRole(serverWorld, roleAssignments);
        if (!current.getAsBoolean()) return;
        long killCount = roleAssignments.values().stream()
                .filter(role -> role != null && role != RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN) && role.isKiller()).count();
        for (Map.Entry<Player, SRERole> entry : roleAssignments.entrySet()) {
            final var key = entry.getKey();
            final var value = entry.getValue();
            if (value != null) {
                gameWorldComponent.addRole(key, value, false);
                Harpymodloader.LOGGER.debug("Assigned role " + value.getIdentifier() + " to " + key.getName());
                if (value.canUseKiller()) {
                    SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(key);
                    if (playerShopComponent.balance < GameConstants.getMoneyStart())
                        playerShopComponent.initializeBalance(GameConstants.getMoneyStart());
                }
            } else {
                gameWorldComponent.addRole(key, RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN), false);
                Harpymodloader.LOGGER.debug("Assigned role " + RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN).getIdentifier() + " to " + key.getName());
            }
        }
        gameWorldComponent.syncRoles();
        int announcedKillers = (int) killCount
                + (int) players.stream().filter(p -> gameWorldComponent.isRole(p, ModRoles.MAGICIAN)).count();
        for (ServerPlayer player : players) {
            var role = gameWorldComponent.getRole(player);
            var roleType = PlayerRoleWeightManager.getRoleType(role);
            PlayerRoleWeightManager.addWeight(player, roleType, 1);
            if (!GameLifecycleEvents.KEEP_START_POSITION.invoker().test(player)) {
                ServerPlayNetworking.send(player, new AnnounceWelcomePayload(role.getIdentifier().toString(), announcedKillers,
                        (int) (players.size() - killCount)));
            }
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
            if (!current.getAsBoolean()) return;
        }
        int modifierRoleCount = (int) ((float) players.size()
                * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierRoleCount, serverWorld, gameWorldComponent, players);
        if (!current.getAsBoolean()) return;
        Harpymodloader.FORCED_MODDED_ROLE.clear();
        Harpymodloader.FORCED_MODDED_ROLE_FLIP.clear();
        Harpymodloader.FORCED_MODDED_MODIFIER.clear();
        PlayerRoleWeightManager.ForcePlayerTeam.clear();
    }
    public void executeFunction(CommandSourceStack source, String function) {
        try {
            source.getServer().getCommands().performPrefixedCommand(source, "function " + function);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to execute function: " + function + ", error: " + e.getMessage());
        }
    }
    public void addPlayersToTeam(CommandSourceStack source, List<ServerPlayer> players, String teamName) {
        var scoreboard = source.getServer().getScoreboard();
        var team = scoreboard.getPlayerTeam(teamName);
        if (team == null) team = scoreboard.addPlayerTeam(teamName);
        team.setSeeFriendlyInvisibles(false);
        for (ServerPlayer p : players) {
            if (!io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(p)) {
                scoreboard.addPlayerToTeam(p.getScoreboardName(), team);
            }
        }
    }
    public void removePlayersFromTeam(CommandSourceStack source, String teamName) {
        var scoreboard = source.getServer().getScoreboard();
        var team = scoreboard.getPlayerTeam(teamName);
        if (team != null) scoreboard.removePlayerTeam(team);
    }
    public static void assignModifiers(int desiredModifierCount, ServerLevel serverWorld,
            SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(serverWorld);
        if (!current.getAsBoolean()) return;
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverWorld);
        worldModifierComponent.beginRandomAssignment();
        Map<UUID, List<SREModifier>> tempModifierAssignments = new HashMap<>();
        int maxModifiersPerPlayer = Math.max(0, HarpyModLoaderConfig.HANDLER.instance().modifierMaximum);
        var allModifiers = new ArrayList<>(HMLModifiers.MODIFIERS);
        int killerMods = (int) allModifiers.stream().filter(modifier -> modifier.killerOnly).count();
        Collections.shuffle(allModifiers);
        ArrayList<ServerPlayer> shuffledPlayers = new ArrayList<>(players);
        for (var mod : allModifiers) {
            Collections.shuffle(shuffledPlayers);
            Collections.shuffle(shuffledPlayers);
            int playersAssigned = 0;
            int specificDesiredRoleCount = desiredModifierCount;
            if (mod.killerOnly) {
                specificDesiredRoleCount = (int) Math.floor(Math.floor((double) players.size() / 7) / killerMods);
                specificDesiredRoleCount = Math.max(specificDesiredRoleCount, 1);
            }
            if (Harpymodloader.FORCED_MODDED_MODIFIER.containsKey(mod)) {
                for (ServerPlayer player : shuffledPlayers) {
                    if (Harpymodloader.FORCED_MODDED_MODIFIER.get(mod).contains(player.getUUID())) {
                        if (getAssignedModifierCount(tempModifierAssignments, player.getUUID()) >= maxModifiersPerPlayer) {
                            continue;
                        }
                        if (addModifierAssignment(tempModifierAssignments, player.getUUID(), mod)) { playersAssigned++; }
                    }
                }
            }
            if (SREDisableManager.isModifierDisabled(mod)) { continue; }
            int m_max = Harpymodloader.MODIFIER_MAX.getOrDefault(mod.identifier(), 1);
            int targetAssignments = specificDesiredRoleCount;
            if (m_max == -1 || m_max == 0)
                continue;
            if (m_max != -2) { targetAssignments = Math.min(targetAssignments, m_max); }
            if (playersAssigned >= targetAssignments) { continue; }
            List<ServerPlayer> candidates = new ArrayList<>(shuffledPlayers);
            candidates.removeIf(player -> !canAssignModifierToPlayer(mod, player, gameWorldComponent,
                    tempModifierAssignments, maxModifiersPerPlayer));
            Collections.shuffle(candidates);
            candidates.sort(Comparator.comparingInt(
                    player -> getAssignedModifierCount(tempModifierAssignments, player.getUUID())));
            for (ServerPlayer player : candidates) {
                if (playersAssigned >= targetAssignments) { break; }
                if (addModifierAssignment(tempModifierAssignments, player.getUUID(), mod)) { playersAssigned++; }
            }
        }
        for (Map.Entry<UUID, List<SREModifier>> entry : tempModifierAssignments.entrySet()) {
            UUID playerUuid = entry.getKey();
            for (SREModifier mod : entry.getValue()) {
                Player p = serverWorld.getPlayerByUUID(playerUuid);
                if (p == null) {
                    p = serverWorld.getServer().getPlayerList().getPlayer(playerUuid);
                }
                if (p == null) {
                    continue;
                }
                worldModifierComponent.assignRandomModifier(playerUuid, mod);
                ModifierAssigned.EVENT.invoker().assignModifier(p, mod);
                if (!current.getAsBoolean()) return;
            }
        }
        worldModifierComponent.sync();
        for (ServerPlayer player : players) {
            var modifiers = worldModifierComponent.getDisplayableModifiers(player);
            if (!modifiers.isEmpty()) {
                MutableComponent modifiersText = Component.translatable("announcement.star.modifier")
                        .withStyle(ChatFormatting.GRAY).append(ComponentUtils.formatList(modifiers, Component.literal(", "),
                                modifier -> modifier.getName(false).withColor(modifier.color)));
                player.displayClientMessage(modifiersText, true);
            } else {
                if (!HMLModifiers.MODIFIERS.isEmpty()) {
                    player.displayClientMessage(Component.translatable("announcement.star.no_modifiers")
                                    .withStyle(ChatFormatting.DARK_GRAY), true);
                }
            }
        }
    }
    private static boolean addModifierAssignment(Map<UUID, List<SREModifier>> modifierAssignments, UUID playerUuid,
            SREModifier modifier) {
        List<SREModifier> playerModifiers = modifierAssignments.computeIfAbsent(playerUuid, k -> new ArrayList<>());
        if (playerModifiers.contains(modifier)) { return false; }
        playerModifiers.add(modifier);
        return true;
    }
    private static boolean canAssignModifierToPlayer(SREModifier modifier, ServerPlayer player,
            SREGameWorldComponent gameWorldComponent, Map<UUID, List<SREModifier>> modifierAssignments,
            int maxModifiersPerPlayer) {
        UUID playerUuid = player.getUUID();
        if (getAssignedModifierCount(modifierAssignments, playerUuid) >= maxModifiersPerPlayer) { return false; }
        List<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        if (playerModifiers != null) {
            if (playerModifiers.contains(modifier)) { return false; }
        }
        var role = gameWorldComponent.getRole(player);
        if (modifier.canOnlyBeAppliedTo != null && !modifier.canOnlyBeAppliedTo.isEmpty() && role != null
                && !modifier.canOnlyBeAppliedTo.contains(role)) { return false; }
        if (modifier.cannotBeAppliedTo != null && role != null && modifier.cannotBeAppliedTo.contains(role)) { return false; }
        if (modifier.killerOnly && (role == null || !role.canUseKiller())) { return false; }
        if (modifier.civilianOnly && !gameWorldComponent.isInnocent(player)) { return false; }
        if (modifier.notVigilante && gameWorldComponent.isVigilanteTeam(player)) { return false; }
        return true;
    }
    private static int getAssignedModifierCount(Map<UUID, List<SREModifier>> modifierAssignments, UUID playerUuid) {
        List<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        return playerModifiers == null ? 0 : playerModifiers.size();
    }
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize) {
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        boolean enableCivilianInPool = config.enableCivilianInPool;
        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) && !role.isOtherModeRole() &&
                        !role.isNeutrals() && !role.isNeutralForKiller() && role.canUseKiller() && !role.isInnocent() &&
                        role != RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN));
        RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("Vigilante",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) && role.isVigilanteTeam() && !role.isOtherModeRole());
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> (!Harpymodloader.VANNILA_ROLES.contains(role) && !role.isOtherModeRole() && ((!role.canUseKiller() &&
                                !role.isInnocent()) || role.isNeutrals()) && role != RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN)));
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) && !role.isOtherModeRole() && !role.isVigilanteTeam() &&
                        !role.canUseKiller() && !role.isNeutrals() && role.isInnocent() &&
                        (enableCivilianInPool || role != RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN)));
        if (enableCivilianInPool) { Harpymodloader.setRoleMaximum(RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN).getIdentifier(), 1); }
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, true);
    }
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, 10);
    }
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles, int maxDepth) {
        if (playerSize - forcedRoleSize <= 0)
            return List.of();
        List<SRERole> assignedKillers = killerPool.selectRoles(killerCount);
        List<SRERole> assignedVigilantes = vigilantePool.selectRoles(vigilanteCount);
        List<SRERole> assignedNatures = neutralsPool.selectRoles(neutralsCount);
        long zeroKillers = assignedKillers.stream().filter(r -> r.getOccupiedRoleCount() <= 0).count();
        long zeroVigilantes = assignedVigilantes.stream().filter(r -> r.getOccupiedRoleCount() <= 0).count();
        long zeroNeutrals = assignedNatures.stream().filter(r -> r.getOccupiedRoleCount() <= 0).count();
        if (zeroKillers > 0) { assignedKillers.addAll(killerPool.selectRoles((int) zeroKillers)); }
        if (zeroVigilantes > 0) { assignedVigilantes.addAll(vigilantePool.selectRoles((int) zeroVigilantes)); }
        if (zeroNeutrals > 0) { assignedNatures.addAll(neutralsPool.selectRoles((int) zeroNeutrals)); }
        int assignedSpecialCount = assignedKillers.size() + assignedVigilantes.size() + assignedNatures.size();
        int civilianCount = playerSize - assignedSpecialCount - forcedRoleSize;
        civilianPool.setIgnoreRoleOccupiedCount(true);
        List<SRERole> assignedCivilians = civilianPool.selectRoles(civilianCount);
        for (SRERole civilian : assignedCivilians) {
            if (!civilian.isVigilanteTeam() && civilian.getOccupiedRoleCount() <= 0) { civilian.setOccupiedRoleCount(1); }
        }
        List<SRERole> allRoles = new ArrayList<>();
        allRoles.addAll(assignedKillers);
        allRoles.addAll(assignedVigilantes);
        allRoles.addAll(assignedNatures);
        allRoles.addAll(assignedCivilians);
        List<RoleInstance> roleInstantList = new ArrayList<>();
        for (SRERole role : allRoles) { roleInstantList.add(new RoleInstance(UUID.randomUUID(), role)); }
        List<RoleInstance> newRoleInstantList = RoleAssignmentManager.removeOpposingJobs(roleInstantList, killerPool,
                neutralsPool, vigilantePool, civilianPool, false, maxDepth);
        List<RoleInstance> resultRoleInstances = newRoleInstantList;
        if (haveOccupationRoles) { resultRoleInstances = RoleAssignmentManager.expandWithCompanionRoles(newRoleInstantList); }
        int needCivilian = (playerSize - forcedRoleSize) - resultRoleInstances.size();
        for (int i = 0; i < needCivilian; i++)
            resultRoleInstances.add(new RoleInstance(UUID.randomUUID(), RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN)));
        if (haveOccupationRoles) io.wifi.starrailexpress.api.RoleSelectionRules.adjust(resultRoleInstances);
        return resultRoleInstances;
    }
    private static Map<Player, SRERole> assignRolesToPlayers(ServerLevel serverWorld, List<ServerPlayer> players) {
        Map<Player, SRERole> roleAssignments = new HashMap<>();
        for (Player player : players) { roleAssignments.put(player, null); }
        Map<UUID, SRERole> forcedRoles = new HashMap<>(Harpymodloader.FORCED_MODDED_ROLE_FLIP);
        int killerCount = RoleCountManager.getKillerCount(players.size());
        int vigilanteCount = RoleCatalog.active().vigilanteCount(players.size(), RoleCountManager.getVigilanteCount(players.size()));
        int neutralsCount = RoleCountManager.getNeutralCount(players.size());
        for (Map.Entry<UUID, SRERole> entry : forcedRoles.entrySet()) {
            Player player = serverWorld.getPlayerByUUID(entry.getKey());
            if (player != null) {
                SRERole role = entry.getValue();
                if (role != null) {
                    roleAssignments.put(player, role);
                    if (role.isKiller()) {
                        killerCount--;
                    } else if (role.isVigilanteTeam()) {
                        vigilanteCount--;
                    } else if (role.isNeutrals() || !role.isInnocent()) { neutralsCount--; }
                }
            }
        }
        killerCount = Math.max(0, killerCount);
        vigilanteCount = Math.max(0, vigilanteCount);
        neutralsCount = Math.max(0, neutralsCount);
        List<RoleInstance> expandedRoles = getAllRoles(killerCount, vigilanteCount, neutralsCount, players.size(),
                forcedRoles.size());
        RandomSource random = serverWorld.random;
        List<ServerPlayer> unassignedPlayers = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (roleAssignments.get(player) == null) { unassignedPlayers.add(player); }
        }
        for (var p : players) {
            if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(p.getUUID()))
                continue;
            var manager = PlayerRoleWeightManager.playerWeights.get(p.getUUID());
            if (manager != null) {
                if (manager.getStreakCount() >= random.nextInt(4, 7)) {
                    int highestWeightType = PlayerRoleWeightManager.getHighestScoredType(p.getUUID());
                    if (highestWeightType == manager.getLastAssignedFactionGroup())
                        continue;
                    PlayerRoleWeightManager.forceTeam(p.getUUID(), highestWeightType);
                }
            }
        }
        List<Map.Entry<RoleInstance, Float>> roleWeights = new ArrayList<>();
        for (var role : expandedRoles) {
            roleWeights.add(new AbstractMap.SimpleEntry<>(role,
                    HarpyModLoaderConfig.HANDLER.instance().roleWeights.getOrDefault(role.role().identifier(), 1f)));
        }
        Collections.shuffle(roleWeights);
        final var collect = roleWeights.stream().collect(Collectors.toMap(a -> a.getKey(), a -> a.getValue(),
                        (existing, replacement) -> existing, LinkedHashMap::new));
        var hashMap = new LinkedHashMap<>(collect);
        {
            var roleSelectors = new HashMap<Integer, RoleWeightedUtil>();
            {
                var roleIdToRoleMaps = new HashMap<Integer, HashMap<RoleInstance, Float>>();
                for (var entry : hashMap.entrySet()) {
                    var role = entry.getKey();
                    Float roleWeight = entry.getValue();
                    int roleType = PlayerRoleWeightManager.getRoleType(role.role());
                    if (!roleIdToRoleMaps.containsKey(roleType)) { roleIdToRoleMaps.put(roleType, new HashMap<>()); }
                    roleIdToRoleMaps.get(roleType).put(role, roleWeight);
                }
                for (var entry : roleIdToRoleMaps.entrySet()) {
                    roleSelectors.putIfAbsent(entry.getKey(), new RoleWeightedUtil(entry.getValue()));
                }
            }
            {
                for (var entry : PlayerRoleWeightManager.ForcePlayerTeam.entrySet()) {
                    UUID playerUid = entry.getKey();
                    var selectedPlayer = unassignedPlayers.stream().filter((p) -> p.getUUID().equals(playerUid))
                            .findFirst().orElse(null);
                    if (selectedPlayer == null)
                        continue;
                    int roleType = entry.getValue();
                    var roleSelector = roleSelectors.get(roleType);
                    if (roleSelector == null)
                        continue;
                    RoleInstance roleInstant = roleSelector.selectRandomKeyBasedOnWeightsAndRemoved();
                    SRERole selectedRole = null;
                    if (roleInstant != null) {
                        hashMap.remove(roleInstant);
                        selectedRole = roleInstant.role();
                        roleAssignments.put(selectedPlayer, selectedRole);
                        unassignedPlayers.remove(selectedPlayer);
                        Harpymodloader.LOGGER.debug("Assign player [{}] to {} ({})",
                                playerUid, selectedRole.getIdentifier().toString(), roleType);
                    } else {
                        PlayerRoleWeightManager.boostKillerSideAfterForceFailure(playerUid);
                        Harpymodloader.LOGGER.warn(
                                "Couldn't force player [{}]'s role to {} because there are no roles available for him.",
                                playerUid, roleType);
                        FactionCardType cardType = FactionCardType.fromRoleType(roleType);
                        if (cardType != FactionCardType.NONE) {
                            ProgressionDataManager.addFactionCard((ServerPlayer) selectedPlayer, cardType, 1);
                            BroadcastCommand.BroadcastMessage(selectedPlayer,
                                    Component.translatable("message.sre.pass.faction.assign_failed")
                                            .withStyle(ChatFormatting.RED));
                        }
                    }
                }
            }
        }
        RoleWeightedUtil roleSelector = new RoleWeightedUtil(hashMap);
        Collections.shuffle(unassignedPlayers);
        while (unassignedPlayers.size() > 0 && roleSelector.size() > 0) {
            RoleInstance roleInstant = roleSelector.selectRandomKeyBasedOnWeightsAndRemoved();
            SRERole selectedRole = null;
            if (roleInstant != null) { selectedRole = roleInstant.role(); }
            if (selectedRole != null) {
                int selectedRoleType = PlayerRoleWeightManager.getRoleType(selectedRole);
                Player selectedPlayer = pickPlayerWithProgressBias(serverWorld, unassignedPlayers, selectedRoleType);
                if (selectedPlayer != null) {
                    unassignedPlayers.remove(selectedPlayer);
                    roleAssignments.put(selectedPlayer, selectedRole);
                    ProgressionDataManager.onRoleAssigned((ServerPlayer) selectedPlayer, selectedRole);
                }
            }
        }
        for (var up : unassignedPlayers) {
            roleAssignments.put(up, RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN));
            ProgressionDataManager.onRoleAssigned((ServerPlayer) up, RoleCatalog.active().resolveOrOriginal(TMMRoles.CIVILIAN));
        }
        return roleAssignments;
    }
    public static Player pickPlayerWithProgressBias(ServerLevel serverWorld, List<ServerPlayer> unassignedPlayers,
            int selectedRoleType) { return PlayerRoleAssigner.pickByInverseWeight(unassignedPlayers, selectedRoleType); }
    @Override public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        GameUtils.WinStatus winStatus = GameUtils.WinStatus.NONE;
        boolean civilianAlive = false;
        boolean killerAlive = false;
        boolean anyAlive = false;
        long gameTime = serverWorld.getGameTime();
        int passiveBalanceToAdd = GameConstants.getPassiveMoneyForTick(gameTime);
        int civilianPassiveBalanceToAdd = GameConstants.getCivilianPassiveMoneyForTick(gameTime);
        boolean payTick = passiveBalanceToAdd > 0 || civilianPassiveBalanceToAdd > 0;
        var worldModifiers = org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(serverWorld);
        List<ServerPlayer> levelPlayers = serverWorld.players();
        for (int i = 0, n = levelPlayers.size(); i < n; i++) {
            ServerPlayer player = levelPlayers.get(i);
            SRERole role = gameWorldComponent.getRole(player);
            PassiveIncomeTier tier = payTick
                    ? resolvePassiveIncomeTier(role, gameWorldComponent.isConverted(player.getUUID()))
                    : PassiveIncomeTier.NONE;
            boolean payFast = passiveBalanceToAdd > 0 && tier == PassiveIncomeTier.STANDARD;
            boolean payCivilian = civilianPassiveBalanceToAdd > 0 && tier == PassiveIncomeTier.CIVILIAN;
            // Core can keep eliminated players in adventure mode in the same dimension (/rest).
            boolean counts = PlayerRuleEvents.WIN_POPULATION.invoker().counts(player);
            if (role != null && (!civilianAlive || !killerAlive || payFast || payCivilian)) {
                boolean eliminated = GameUtils.isPlayerEliminated(player);
                if ((payFast || payCivilian) && (!eliminated || GameUtils.canReceiveSwallowedIncome(player))
                        && !io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)) {
                    var shop = SREPlayerShopComponent.KEY.get(player);
                    if (payFast) {
                        shop.award(passiveBalanceToAdd, LedgerCategory.NATURAL_PASSIVE_INCOME);
                    } else {
                        shop.award(civilianPassiveBalanceToAdd, LedgerCategory.NATURAL_PASSIVE_INCOME);
                    }
                }
                if (!eliminated && counts && !civilianAlive) civilianAlive = gameWorldComponent.canIncreaseSurvivingInnocents(player);
                if (!eliminated && counts && !killerAlive) killerAlive = gameWorldComponent.canIncreaseSurvivingKillers(player);
            }
            if (counts && !anyAlive && GameUtils.isPlayerAliveAndSurvival(player, worldModifiers)) {
                anyAlive = true;
            }
            if (!payTick && civilianAlive && killerAlive && anyAlive) {
                break;
            }
        }
        if (!anyAlive) {
            winStatus = GameUtils.WinStatus.NO_PLAYER;
        } else if (!civilianAlive) {
            boolean onlyConverted = false;
            for (var survivor : levelPlayers) {
                if (GameUtils.isPlayerEliminated(survivor)) continue;
                onlyConverted = gameWorldComponent.isConverted(survivor.getUUID());
                if (!onlyConverted) break;
            }
            winStatus = onlyConverted ? GameUtils.WinStatus.PASSENGERS : GameUtils.WinStatus.KILLERS;
        } else if (!killerAlive) { winStatus = GameUtils.WinStatus.PASSENGERS; }
        ServerPlayer looseEndWinnerPlayer = null;
        if (winStatus != GameUtils.WinStatus.NONE) {
            boolean hasLooseEndAlive = false;
            ServerPlayer lastLooseEnd = null;
            int looseEndCount = 0;
            for (ServerPlayer player : serverWorld.players()) {
                if (gameWorldComponent.isRole(player, RoleCatalog.active().resolveOrOriginal(TMMRoles.LOOSE_END)) && !GameUtils.isPlayerEliminated(player)) {
                    hasLooseEndAlive = true;
                    looseEndCount++;
                    lastLooseEnd = player;
                }
            }
            if (hasLooseEndAlive && looseEndCount == 1 && lastLooseEnd != null) {
                boolean hasOtherAlive = false;
                for (ServerPlayer player : serverWorld.players()) {
                    if (!gameWorldComponent.isRole(player, RoleCatalog.active().resolveOrOriginal(TMMRoles.LOOSE_END)) && !GameUtils.isPlayerEliminated(player)) {
                        hasOtherAlive = true;
                        break;
                    }
                }
                if (!hasOtherAlive) {
                    winStatus = GameUtils.WinStatus.LOOSE_END;
                    looseEndWinnerPlayer = lastLooseEnd;
                } else { winStatus = GameUtils.WinStatus.NONE; }
            } else if (hasLooseEndAlive) { winStatus = GameUtils.WinStatus.NONE; }
        }
        if (!SREGameTimeComponent.KEY.get(serverWorld).hasTime())
            winStatus = GameUtils.WinStatus.TIME;
        RoundOutcome outcome;
        var evaluation = EndEvaluation.begin(serverWorld);
        try (evaluation) {
            if (evaluation == null) return;
            boolean looseEnds = isLooseEndMode();
            var modified = allowGameEnd(serverWorld, winStatus, looseEnds, gameWorldComponent);
            if (modified != GameUtils.WinStatus.NOT_MODIFY) winStatus = modified;
            if (gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
            RoundOutcome fallback = winStatus == GameUtils.WinStatus.NONE ? null : RoundOutcome.faction(winStatus);
            if (winStatus == GameUtils.WinStatus.LOOSE_END) {
                if (looseEndWinnerPlayer == null) {
                    for (ServerPlayer player : serverWorld.players()) {
                        if (gameWorldComponent.isRole(player, RoleCatalog.active().resolveOrOriginal(TMMRoles.LOOSE_END)) && !GameUtils.isPlayerEliminated(player)) {
                            looseEndWinnerPlayer = player;
                            break;
                        }
                    }
                }
                if (looseEndWinnerPlayer != null) fallback = RoundOutcome.looseEnd(looseEndWinnerPlayer);
            }
            outcome = evaluation.choose(winStatus, looseEnds, fallback);
        }
        evaluation.submit(outcome);
    }
    public GameUtils.WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus,
            boolean isLooseEndsMode, SREGameWorldComponent gameWorldComponent) {
        if (!GameLifecycleEvents.ALLOW_GAME_END.invoker().allow(serverWorld, winStatus.name(), isLooseEndsMode)) {
            return GameUtils.WinStatus.NONE;
        }
        return AllowGameEnd.EVENT.invoker().allowGameEnd(serverWorld, winStatus, isLooseEndsMode);
    }
    @Override public boolean canHaveMeeting() { return true; }

    private static java.util.function.BiConsumer<ServerLevel, List<ServerPlayer>> beforeAssignment = (level, roster) -> {};
    public static void registerBeforeAssignment(java.util.function.BiConsumer<ServerLevel, List<ServerPlayer>> handler) {
        beforeAssignment = beforeAssignment.andThen(handler);
    }
}
