// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoundCleanup;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.ArgumentTypeRegistry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.commands.*;
import org.agmas.harpymodloader.commands.argument.ModifierArgumentType;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.harpymodloader.modded_murder.ModdedWeights;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.utils.RoleUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
public class Harpymodloader implements ModInitializer {
    public static boolean officialVerify = true;
    public static HashMap<ResourceLocation, Integer> ROLE_MAX = new HashMap<>();
    public static HashMap<ResourceLocation, Integer> MODIFIER_MAX = new HashMap<>();
    public static HashMap<SRERole, List<UUID>> FORCED_MODDED_ROLE = new HashMap<>();
    public static HashMap<UUID, SRERole> FORCED_MODDED_ROLE_FLIP = new HashMap<>();
    public static HashMap<SREModifier, List<UUID>> FORCED_MODDED_MODIFIER = new HashMap<>();
    public static ArrayList<SRERole> VANNILA_ROLES = new ArrayList<>();
    public static ArrayList<SRERole> SPECIAL_ROLES = new ArrayList<>();
    public static ArrayList<SRERole> OVERWRITE_ROLES = new ArrayList<>();
    public static String MOD_ID = "harpymodloader";
    public static GameMode MODDED_GAMEMODE;
    public static boolean wantsToStartVannila = false;
    public static final Logger LOGGER = LoggerFactory.getLogger("HarpyModLoader");
    @Override public void onInitialize() {
        VANNILA_ROLES.add(TMMRoles.LOOSE_END);
        VANNILA_ROLES.add(TMMRoles.CIVILIAN);
        VANNILA_ROLES.add(TMMRoles.KILLER);
        VANNILA_ROLES.add(TMMRoles.VIGILANTE);
        VANNILA_ROLES.add(TMMRoles.DISCOVERY_CIVILIAN);
        SPECIAL_ROLES.add(TMMRoles.LOOSE_END);
        SPECIAL_ROLES.add(TMMRoles.DISCOVERY_CIVILIAN);
        SPECIAL_ROLES.add(TMMRoles.CIVILIAN);
        OVERWRITE_ROLES.add(TMMRoles.CIVILIAN);
        OVERWRITE_ROLES.add(TMMRoles.KILLER);
        ModdedWeights.init();
        registerCommands();
        HMLModifiers.init();
        MODDED_GAMEMODE = SREGameModes.MURDER;
        RoundCleanup.register(ResourceLocation.fromNamespaceAndPath(MOD_ID, "modifiers"), (world, stage) -> {
            if (stage != RoundCleanup.Stage.FINISH_WORLD) return;
            var modifiers = WorldModifierComponent.KEY.get(world);
            modifiers.clearForRound();
        });
        ServerLifecycleEvents.SERVER_STARTED.register((minecraftServer -> {
            refreshRoles();
        }));
    }
    public static void refreshRoles() {
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (SPECIAL_ROLES.contains(role))
                continue;
            ModdedWeights.roleRounds.computeIfAbsent(role, ignored -> new HashMap<>());
        }
    }
    public static void addToForcedModifiers(SREModifier modifier, Player player) {
        if (!FORCED_MODDED_MODIFIER.containsKey(modifier))
            FORCED_MODDED_MODIFIER.put(modifier, new ArrayList<>());
        FORCED_MODDED_MODIFIER.get(modifier).add(player.getUUID());
    }
    public static void addToForcedRoles(SRERole role, Player player) {
        if (!FORCED_MODDED_ROLE.containsKey(role))
            FORCED_MODDED_ROLE.put(role, new ArrayList<>());
        FORCED_MODDED_ROLE.get(role).add(player.getUUID());
        FORCED_MODDED_ROLE_FLIP.put(player.getUUID(), role);
    }
    public static void setModifierMaximum(SREModifier modifier, Integer max) {
        if (modifier != null)
            setModifierMaximum(modifier.identifier(), max);
    }
    public static void setModifierMaximum(ResourceLocation modifier, Integer max) { MODIFIER_MAX.put(modifier, max); }
    public static void setRoleMaximum(ResourceLocation role, Integer max) { ROLE_MAX.put(role, max); }
    public static void setRoleMaximum(SRERole role, Integer max) { setRoleMaximum(role.identifier(), max); }
    public void registerCommands() {
        ArgumentTypeRegistry.registerArgumentType(ResourceLocation.fromNamespaceAndPath(MOD_ID, "role"), RoleArgumentType.class,
                new RoleArgumentType.Serializer());
        ArgumentTypeRegistry.registerArgumentType(ResourceLocation.fromNamespaceAndPath(MOD_ID, "modifier"),
                ModifierArgumentType.class, SingletonArgumentInfo.contextFree(ModifierArgumentType::create));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            ForceRoleCommand.register(dispatcher);
            SetEnabledRoleCommand.register(dispatcher);
            ListRolesCommand.register(dispatcher);
            ForceModifierCommand.register(dispatcher);
            SetEnabledModifierCommand.register(dispatcher);
            RoleCountManager.registerCommands(dispatcher);
            SetRoleWeightCommand.register(dispatcher);
            SetPlayerWeightCommand.register(dispatcher);
            ToggleCustomRoleWeightsCommand.register(dispatcher);
            ChangeRoleCommand.register(dispatcher);
            ChangeModifierCommand.register(dispatcher);
            SetOccupationRoleCommand.register(dispatcher);
        });
    }
    public static MutableComponent getRoleName(SRERole role) { return RoleUtils.getRoleName(role); }
    public static void addOccupationRole(SRERole mainRole, SRERole companionRole) {
        mainRole.addOccupationRoleOnce(companionRole);
        LOGGER.debug("Added occupation relation: " + mainRole.getIdentifier() + " -> " + companionRole.getIdentifier());
    }
    public static void clearOccupationRole(SRERole mainRole, SRERole companionRole) {
        mainRole.removeOccupationRole(mainRole, companionRole);
        LOGGER.debug("Removed occupation relation for: " + mainRole.getIdentifier());
    }
    public static void clearOccupationRole(SRERole mainRole) {
        mainRole.clearOccupationRole();
        LOGGER.debug("Cleared occupation relation for: " + mainRole.getIdentifier());
    }
    public static ArrayList<SRERole> getOccupationRoles(SRERole role) { return role.getoccupationRoles(); }
    public static boolean hasOccupationRole(SRERole role) { return role.hasOccupationRole(); }
}
