// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleCatalog;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.ArgumentTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.commands.ModColorArgument;
import org.agmas.noellesroles.commands.PresetCommand;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.game.presets.Preset;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.init.ModEventsRegister;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.register.NRCommandRegister;
import org.agmas.noellesroles.register.NREventRegister;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RightClickBlockManager;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.ServerManager;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.StupidExpress;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
public class Noellesroles implements ModInitializer {
    public static final String MOD_ID = "noellesroles";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final ArrayList<SRERole> VANNILA_ROLES = new ArrayList<>();
    public static final ArrayList<ResourceLocation> VANNILA_ROLE_IDS = new ArrayList<>();
    public static final String fuckMojang = Decode("4075a514cc856d7e4bdf11132a9178b9337997a6955635e5c56e07ff089b3a7a");
    public static boolean checkMJVerify() {
        if (FabricLoader.getInstance().isDevelopmentEnvironment()) { return true; }
        if (Noellesroles.isOnlineMode == null || !Harpymodloader.officialVerify) {
            Noellesroles.isOnlineMode = ServerManager.onlineCheck(NoellesRolesConfig.HANDLER.instance().credit);
        }
        if (!Noellesroles.isOnlineMode.equals(Noellesroles.fuckMojang)) {
            return false;
        } else { return true; }
    }
    public static boolean gunsCooled = false;
    public static String isOnlineMode = null;
    public static List<SRERole> getAllRoles() {
        ArrayList<SRERole> clone = new ArrayList<>(TMMRoles.ROLES.values());
        return clone;
    }
    public static List<SRERole> getEnableAndAvailableRoles(boolean removeNonThisRoundRoles) {
        List<SRERole> clone = (StupidExpress.getEnableRoles(removeNonThisRoundRoles));
        return clone;
    }
    public static int getRoleType$Int(SRERole role) { return PlayerRoleWeightManager.getRoleType(role); }
    public static List<SRERole> getAllRolesSorted() { return getAllRolesSorted(false); }
    public static boolean isModifierDisabled(SREModifier modifier) { return SREDisableManager.isModifierDisabled(modifier); }
    public static boolean isRoleDisabled(SRERole role) { return SREDisableManager.isRoleDisabled(role); }
    public static void sortRoles(ArrayList<SRERole> clone, boolean killerFirst) { sortRoles(clone, killerFirst, true); }
    private static volatile net.minecraft.locale.Language cachedSortLanguage;
    private static final java.util.Map<ResourceLocation, java.text.CollationKey> ROLE_COLLATION_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static java.text.CollationKey roleCollationKey(Collator collator, SRERole role) {
        net.minecraft.locale.Language lang = net.minecraft.locale.Language.getInstance();
        if (lang != cachedSortLanguage) {
            cachedSortLanguage = lang;
            ROLE_COLLATION_CACHE.clear();
        }
        return ROLE_COLLATION_CACHE.computeIfAbsent(
                role.identifier(), ignored -> collator.getCollationKey(RoleUtils.getRoleName(role).getString()));
    }
    public static void sortRoles(ArrayList<SRERole> clone, boolean killerFirst, boolean considerDisabled) {
        Collator collator = Collator.getInstance();
        clone.sort((a, b) -> {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;
            if (considerDisabled) {
                boolean ad = isRoleDisabled(a), bd = isRoleDisabled(b);
                if (ad != bd) return ad ? 1 : -1;
            }
            int rtA = getRoleType$Int(a), rtB = getRoleType$Int(b);
            if (rtA != rtB) return (rtA > rtB) ? (killerFirst ? -1 : 1) : (killerFirst ? 1 : -1);
            String nsA = a.identifier().getNamespace(), nsB = b.identifier().getNamespace();
            if (!nsA.equals(nsB)) return nsA.compareTo(nsB);
            return roleCollationKey(collator, a).compareTo(roleCollationKey(collator, b));
        });
    }
    public static List<SRERole> getAllRolesSorted(boolean killerFirst) {
        ArrayList<SRERole> clone = new ArrayList<>(TMMRoles.ROLES.values());
        sortRoles(clone, killerFirst, true);
        return RoleCatalog.active().visible(clone);
    }
    private static String Decode(String string) { return "ad636239a06098ecbc3176df6c0e1a3aaaecb1db2f6a71180ec5a26940bd4c8b"; }
    public static List<SRERole> getEnableKillerRoles() {
        List<SRERole> clone = StupidExpress.getEnableKillerRoles();
        return clone;
    }
    public static @NotNull ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, name); }
    @Override public void onInitialize() {
        org.agmas.noellesroles.init.events.RoleEliminationHooks.register();
        ModItems.init();
        BuiltinEconomyHooks.install();
        RightClickBlockManager.init();
        org.agmas.noellesroles.content.item.ZeroOneFiveGunItem.register();
        ArgumentTypeRegistry.registerArgumentType(Noellesroles.id("color"), ModColorArgument.class,
                SingletonArgumentInfo.contextFree(ModColorArgument::color)
        );
        HSRConstants.init();
        ModRoles.init();
        io.wifi.starrailexpress.api.registry.RolePacks.initialize();
        org.agmas.noellesroles.game.roles.innocence.magician.MagicianPlayerComponent.registerVisibility();
        org.agmas.noellesroles.init.NRInstinctVisibility.register();
        SingerPlayerComponent.registerCleanup();
        AbilityHandler.registerExtensions();
        NRModifiers.init();
        RoleInitialItems.initializeInitialItems();
        initializeVanillaRoles();
        RicesRoleRhapsody.onInitialize1();
        NRSounds.initialize();
        registerMaxRoleCount();
        NREventRegister.registerWorldSystemsAndEvents();
        NRCommandRegister.registerCommands();
        Preset.PresetManager.loadPresets();
        PresetCommand.register();
        ModPackets.registerPackets();
        ModPacketsReciever.registerPackets();
        RoleShopHandler.shopRegister();
        ModEventsRegister.registerPredicate();
        ModBlocks.initialize();
        SREFumoBlocks.initialize();
        org.agmas.noellesroles.init.ModSceneBlocks.initialize();
        org.agmas.noellesroles.scene.SceneServerEvents.register();
        ModParticles.register();
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || killer == null || victim.level().isClientSide()) {
                return;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorld != null && gameWorld.isRunning()
                    && gameWorld.isRole(victim, ModRoles.CONDUCTOR)
                    && !gameWorld.isInnocent(killer)) {
                SREPlayerShopComponent.KEY.get(killer).award(100, LedgerCategory.KILL_BOUNTY);
            }
        });
        ModEffects.init();
    }
    private void initializeVanillaRoles() {
        VANNILA_ROLES.add(TMMRoles.KILLER);
        VANNILA_ROLES.add(TMMRoles.VIGILANTE);
        VANNILA_ROLES.add(TMMRoles.DISCOVERY_CIVILIAN);
        VANNILA_ROLES.add(TMMRoles.CIVILIAN);
        VANNILA_ROLES.add(TMMRoles.LOOSE_END);
        VANNILA_ROLE_IDS.add(TMMRoles.LOOSE_END.identifier());
        VANNILA_ROLE_IDS.add(TMMRoles.DISCOVERY_CIVILIAN.identifier());
        VANNILA_ROLE_IDS.add(TMMRoles.VIGILANTE.identifier());
        VANNILA_ROLE_IDS.add(TMMRoles.CIVILIAN.identifier());
        VANNILA_ROLE_IDS.add(TMMRoles.KILLER.identifier());
    }
    private void registerMaxRoleCount() {
        InitModRolesMax.registerStatics();
        InitModRolesMax.registerDynamic();
    }
}
