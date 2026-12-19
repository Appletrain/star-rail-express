// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.SREConfig.AutoPresetInfo;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.api.registry.RoleFileDefinition.Spawn;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modifiers.EggModifier;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.harpymodloader.modifiers.TouhouModifier;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
public class InitModRolesMax {
    public static Random random = new Random();
    public static boolean isEggEnabled = false;
    public static boolean isTouhouEnabled = false;
    public static void autoChangePresent() {
        io.wifi.starrailexpress.SREConfig sreConfig = io.wifi.starrailexpress.SREConfig.instance();
        if (sreConfig.enableRoundBasedAutoPreset) {
            sreConfig.roundBasedCurrentRound++;
            int round = sreConfig.roundBasedCurrentRound;
            int need = 0;
            AutoPresetInfo selectedInfo = null;
            for (AutoPresetInfo info : SREConfig.instance().roundBasedPreset) {
                need += info.advanceCount;
                if (round >= need) {
                    selectedInfo = info;
                    break;
                }
            }
            String nextPreset;
            if (selectedInfo != null) {
                nextPreset = selectedInfo.presetName;
            } else {
                nextPreset = sreConfig.roundBasedPresetAllRoles;
                sreConfig.enableRoundBasedAutoPreset = false;
                SREConfig.HANDLER.save();
                org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
            }
            org.agmas.harpymodloader.config.HarpyModLoaderConfig hml = org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER
                    .instance();
            if (nextPreset == null || nextPreset.isBlank()) {
                hml.getDisabled().clear();
                hml.disabledModifiers.clear();
                sreConfig.enableRoundBasedAutoPreset = false;
                SREConfig.HANDLER.save();
                org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
                SRE.LOGGER.info("[AutoPreset] 第{}局结束，已启用全部职业", round);
            } else {
                boolean applied = org.agmas.noellesroles.commands.PresetCommand.applyPresetByName(nextPreset);
                if (applied) {
                    SRE.LOGGER.info("[AutoPreset] 第{}局结束，已自动应用预设: {}", round, nextPreset);
                } else {
                    SRE.LOGGER.warn("[AutoPreset] 第{}局结束，未找到预设 '{}'，跳过自动切换", round, nextPreset);
                }
            }
            sreConfig.roundBasedCurrentPreset = (nextPreset != null) ? nextPreset : "";
            io.wifi.starrailexpress.SREConfig.HANDLER.save();
        }
    }
    public static int SPLIT_PERSONALITY_CHANCE = 10;
    public static int REFUGEE_CHANCE = 10;
    public static int EGGS_CHANCE = 10;
    public static int TOUHOU_CHANCE = 10;
    public static void registerStatics() {
        Harpymodloader.addOccupationRole(ModRoles.ENGINEER, ModRoles.LOCKSMITH);
        Harpymodloader.addOccupationRole(RedHouseRoles.FURANDORU, RedHouseRoles.PACHURI);
        Harpymodloader.addOccupationRole(ModRoles.MA_CHEN_XU, ModRoles.GUEST_GHOST);
        Harpymodloader.addOccupationRole(ModRoles.GANGSTERS, ModRoles.FITTER);
        RoleAssignmentManager.addOccupationRole(ModRoles.POISONER, ModRoles.DOCTOR);
        RoleAssignmentManager.addOccupationRole(ModRoles.INFECTED, ModRoles.DOCTOR);
        RoleAssignmentManager.addOccupationRole(RedHouseRoles.BAKA, ModRoles.EXAMPLER);
        RoleAssignmentManager.addOccupationRole(ModRoles.DIO, ModRoles.JOJO);
        RoleAssignmentManager.addOccupationRole(ModRoles.WATER_GHOST, ModRoles.DIVER);
        RoleAssignmentManager.addOccupationRole(ModRoles.SHADOW_FALCON, ModRoles.PILOT);
        RoleAssignmentManager.addOccupationRole(ModRoles.HUNTER, ModRoles.TAMER);
    }
    public static void registerDynamic() {
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> {
            applyRoleChanceFromConfig();
            autoRoleMaxCount(serverLevel, gameWorldComponent, players);
            autoModifierMaxCount(serverLevel, gameWorldComponent, players);
            autoChangePresent();
            String currentMap = "unknown";
            if (serverLevel.getServer() != null) {
                var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(serverLevel);
                if (areas != null && areas.mapName != null) { currentMap = areas.mapName; }
            }
            final int players_count = serverLevel.getServer().getPlayerCount();
            initModifiersCount(players_count);
            if (players_count >= NoellesRolesConfig.instance().minPlayerForEggRoles && random.nextInt(0, 100) <= EGGS_CHANCE) {
                isEggEnabled = true;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof EggRole) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) { Harpymodloader.setRoleMaximum(a, max); }
                    }
                }
                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof EggModifier) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) { Harpymodloader.MODIFIER_MAX.put(a.identifier(), max); }
                    }
                }
            } else {
                isEggEnabled = false;
                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof EggModifier) { Harpymodloader.MODIFIER_MAX.put(a.identifier(), 0); }
                }
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof EggRole) { Harpymodloader.setRoleMaximum(a, 0); }
                }
            }
            {
                var neutralRoles = new ArrayList<SRERole>(TMMRoles.ROLES.values());
                neutralRoles.removeIf((r) -> {
                    if (r.isOtherModeRole())
                        return true;
                    if (r.isNeutrals() && r.isNeutralForKiller() && (r.spawnInfo.enableChance < 0) && r.spawnInfo.maxSpawn < 0)
                        return false;
                    return true;
                });
                Collections.shuffle(neutralRoles);
                for (var r : neutralRoles) { Harpymodloader.setRoleMaximum(r, 0); }
                int neutralForKillers = 0;
                neutralForKillers = players_count / 6;
                neutralForKillers -= (int) TMMRoles.ROLES.values().stream()
                        .filter(r -> !r.isOtherModeRole() && r.isNeutrals() && r.isNeutralForKiller()
                                && (r.spawnInfo.enableChance >= 0 || r.defaultMaxCount > 0))
                        .count();
                neutralForKillers = Math.max(0, neutralForKillers);
                for (int i = 0; i < neutralForKillers && i < neutralRoles.size(); i++) {
                    Harpymodloader.setRoleMaximum(neutralRoles.get(i), 1);
                }
            }
            Random random = new Random();
            NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
            if (players_count >= config.minPlayerForTouhouRoles && random.nextInt(0, 100) < TOUHOU_CHANCE) {
                isTouhouEnabled = true;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof TouhouRole) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) { Harpymodloader.setRoleMaximum(a, max); }
                    }
                }
                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof TouhouModifier) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) { Harpymodloader.MODIFIER_MAX.put(a.identifier(), max); }
                    }
                }
            } else {
                isTouhouEnabled = false;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof TouhouRole) { Harpymodloader.setRoleMaximum(a, 0); }
                }
                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof TouhouModifier) { Harpymodloader.setModifierMaximum(a, 0); }
                }
            }
            applySpecialMapRoles(serverLevel, currentMap, config);
            applySpecialVigilanteRoles(serverLevel, players_count, config, random, currentMap);
        });
    }
    private static void applySpecialMapRoles(ServerLevel serverLevel, String currentMap, NoellesRolesConfig config) {
        for (var role : TMMRoles.ROLES.values()) {
            if (!role.isSpecialMapRole()) { continue; }
            if (role.isOtherModeRole() || (role instanceof TouhouRole && !isTouhouEnabled)
                    || (role instanceof EggRole && !isEggEnabled)) {
                Harpymodloader.setRoleMaximum(role, 0);
                continue;
            }
            // Only restrict the round draw. A permitted map must not re-enable a failed player or chance check.
            if (!isSpecialMapRoleEnabled(serverLevel, role, currentMap, config)) {
                Harpymodloader.setRoleMaximum(role, 0);
            }
        }
    }
    private static void applySpecialVigilanteRoles(ServerLevel serverLevel, int playersCount,
            NoellesRolesConfig config, Random random, String currentMap) {
        int limit = getSpecialVigilanteLimit(playersCount, config);
        ArrayList<SRERole> specialVigilantes = new ArrayList<>();
        var roleMaxBackup = new HashMap<>(Harpymodloader.ROLE_MAX);
        for (var role : TMMRoles.ROLES.values()) {
            if (!role.isOtherModeRole() && role.isSpecialVigilante()
                    && roleMaxBackup.getOrDefault(role.identifier(), 0) > 0) {
                specialVigilantes.add(role);
                Harpymodloader.setRoleMaximum(role, 0);
            }
        }
        if (limit <= 0) { return; }
        Collections.shuffle(specialVigilantes);
        ArrayList<SRERole> selected = new ArrayList<>();
        for (var role : specialVigilantes) {
            if (role.isOtherModeRole()) { continue; }
            if (!isSpecialMapRoleEnabled(serverLevel, role, currentMap, config)) { continue; }
            int chance = role.spawnInfo.enableChance;
            if (chance < 0 || random.nextInt(0, 10000) < chance) {
                selected.add(role);
                if (role.canRefreshableSpecialVigilante() && role.spawnInfo.maxSpawn > 1) {
                    int secondChance = role.getRefreshableSpecialVigilanteChance();
                    if (secondChance >= 0 && random.nextInt(0, 10000) < secondChance) { selected.add(role); }
                }
            }
        }
        while (selected.size() > limit) { selected.remove(random.nextInt(selected.size())); }
        for (var role : selected) {
            Harpymodloader.setRoleMaximum(role, Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 0) + 1);
        }
    }
    private static int getSpecialVigilanteLimit(int playersCount, NoellesRolesConfig config) {
        if (playersCount >= config.minPlayerForSpecialPolice5) { return 5; }
        if (playersCount >= config.minPlayerForSpecialPolice4) { return 4; }
        if (playersCount >= config.minPlayerForSpecialPolice3) { return 3; }
        if (playersCount >= config.minPlayerForSpecialPolice2) { return 2; }
        if (playersCount >= config.minPlayerForSpecialPolice1) { return 1; }
        return 0;
    }
    private static boolean isSpecialMapRoleEnabled(ServerLevel serverLevel, SRERole role, String currentMap,
            NoellesRolesConfig config) {
        return switch (role.getSpecialMapRole()) {
            case ALL -> true;
            case QIYUCUN -> config.maChenXuMaps.contains(currentMap);
            case BIGMAP -> config.swastMaps.contains(currentMap);
            case UNDERWATER -> config.underwaterRolesMaps.contains(currentMap);
            case FLY -> config.airRolesMaps.contains(currentMap);
            case TRAP -> config.trapRolesMaps.contains(currentMap);
            case CAN_JUMP -> {
                var areas = AreasWorldComponent.KEY.get(serverLevel);
                yield areas != null && areas.areasSettings.canJump;
            }
            case MEETING -> {
                var areas = AreasWorldComponent.KEY.get(serverLevel);
                yield areas != null && areas.areasSettings.meetingEnabled;
            }
            case MEETING_VOTE -> {
                var areas = AreasWorldComponent.KEY.get(serverLevel);
                yield areas != null && areas.areasSettings.meetingEnabled && areas.areasSettings.meetingVoteEnabled;
            }
            case MINIGAME_QUEST -> {
                var areas = AreasWorldComponent.KEY.get(serverLevel);
                yield areas != null && areas.areasSettings.minigameQuestEnabled;
            }
            case MAP_STATUS_BAR -> {
                var areas = AreasWorldComponent.KEY.get(serverLevel);
                yield areas != null && areas.areasSettings.mapStatusBar != MapStatusBarType.NONE;
            }
            case HORSE -> config.horseRolesMaps.contains(currentMap);
        };
    }
    private static void autoRoleMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        var areacca = AreasWorldComponent.KEY.get(serverLevel);
        var mapName = areacca.mapName;
        for (var entry : TMMRoles.ROLES.entrySet()) {
            if (entry.getValue() instanceof TouhouRole)
                continue;
            if (entry.getValue() instanceof EggRole)
                continue;
            if (entry.getValue().isOtherModeRole())
                continue;
            ResourceLocation name = entry.getKey();
            SRERole role = entry.getValue();
            int count = role.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
            if (count >= 0) { Harpymodloader.setRoleMaximum(name, count); }
        }
    }
    private static void autoModifierMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        var areacca = AreasWorldComponent.KEY.get(serverLevel);
        var mapName = areacca.mapName;
        for (SREModifier modifier : HMLModifiers.MODIFIERS) {
            if (modifier instanceof TouhouModifier)
                continue;
            if (modifier instanceof EggModifier)
                continue;
            int count = modifier.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
            if (count >= 0 || count == -2) { Harpymodloader.MODIFIER_MAX.put(modifier.identifier(), count); }
        }
    }
    private static void applyRoleChanceFromConfig() {
        SpawnInfoConfig config = SpawnInfoConfig.instance();
        for (var entry : HMLModifiers.MODIFIERS) {
            SpawnInfo spinfo = config.modifierDetails.getSpawnInfo(entry);
            if (spinfo != null && entry.canSetSpawnInfoInConfig())
                entry.setSpawnInfo(spinfo);
        }
        for (var role : TMMRoles.ROLES.values()) {
            var configured = role.canSetSpawnInfoInConfig() ? config.roleDetails.getSpawnInfo(role) : null;
            if (configured == null) {
                configured = new SpawnInfo(role.defaultEnableNeedPlayerCount, role.defaultEnableMaxPlayerCount,
                        role.defaultEnableChance, role.defaultMaxCount, role.defaultSpawnMaps);
            }
            var info = roundSettings(configured, RolePacks.baseSpawn(role.identifier()),
                    role.defaultEnableNeedPlayerCount, role.defaultMaxCount);
            if (!role.isOtherModeRole() && info.enableChance < 0 && role.isNeutralForKiller()) {
                info.enableChance = 7500;
            }
            role.setSpawnInfo(info);
        }
    }

    /** Reapply data pack changes to untouched defaults without rewriting the admin configuration. */
    static SpawnInfo roundSettings(SpawnInfo configured, Spawn base, int minimum, int maximum) {
        // RolePacks resolves omitted minima to the original role's sentinel when appropriate.
        int min = configured.minEnabledPlayer;
        int cap = configured.maxSpawn;
        if (base != null) {
            min = min == base.minPlayers() ? minimum : Math.max(min, minimum);
            cap = cap < 0 || cap == base.maxCount() ? maximum : Math.min(cap, maximum);
        }
        return new SpawnInfo(min, configured.maxEnabledPlayer, configured.enableChance, cap, configured.map);
    }
    public static void initModifiersCount(int players) {
        Random random = new Random();
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        EGGS_CHANCE = config.chanceOfEggRoles;
        if (EGGS_CHANCE < 0) { EGGS_CHANCE = 0; }
        TOUHOU_CHANCE = config.chanceOfTouhouRoles;
        Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("tiny"), players / random.nextInt(4, 18));
        Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("tall"), players / random.nextInt(4, 18));
        Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("feather"), players / random.nextInt(8, 32));
        if (random.nextInt(0, 100) < config.chanceOfTaskmaster) {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("taskmaster"), players / random.nextInt(8, 24));
        } else { Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("taskmaster"), 0); }
        if (players >= config.minPlayerForSecretive && random.nextInt(0, 100) < config.chanceOfSecretive) {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("secretive"), players / random.nextInt(8, 24));
        } else { Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("secretive"), 0); }
        if (Harpymodloader.MODIFIER_MAX.getOrDefault(SEModifiers.SPLIT_PERSONALITY.identifier(), 0) > 0) {
        } else {
            if (players >= config.minPlayerForLovers && random.nextInt(0, 100) <= config.chanceOfModifierLovers) {
                StupidExpress.LOGGER.info("Modifier [Lovers] enabled in this round!");
                Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("lovers"), 1);
            } else { Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("lovers"), 0); }
        }
    }
}
