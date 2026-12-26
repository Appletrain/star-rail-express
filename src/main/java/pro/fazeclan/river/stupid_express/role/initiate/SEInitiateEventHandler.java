// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.initiate;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.role.BounsRoles;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
import java.util.ArrayList;
import java.util.Collections;
public class SEInitiateEventHandler {
    private static boolean registered = false;
    public static void register() {
        if (registered) { return; }
        registered = true;
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (handleInitiateKillInitiate(victim, killer, deathReason)) { return; }
            if (handleInitiateKillWrongPlayers(victim, killer, deathReason)) { return; }
            if (handleInitiateDeadByOtherRolesPlayers(victim, killer, deathReason)) { return; }
        });
    }
    public static void broadcastInitiateTransformSound(ServerLevel level) {
        var soundHolder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.CONDUIT_ATTACK_TARGET);
        long seed = level.getRandom().nextLong();
        for (ServerPlayer sp : level.players()) {
            if (sp.connection == null) { continue; }
            sp.connection.send(new ClientboundSoundPacket(
                    soundHolder, SoundSource.MASTER,
                    sp.getX(), sp.getY(), sp.getZ(), 1.0F, 1.0F, seed));
        }
    }
    private static boolean isCommonExcludedInitiateRole(SRERole role) {
        ResourceLocation id = role.identifier();
        return id.equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "magician"))
                || id.equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "doctor"))
                || id.equals(BounsRoles.BEST_VIGILANTE_ID)
                || id.equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "better_vigilante"));
    }
    private static boolean handleInitiateDeadByOtherRolesPlayers(Player victim, Player killer, ResourceLocation deathReason) {
        if (!(victim.level() instanceof ServerLevel level)) { return false; }
        var gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) { return false; }
        if (!gameWorldComponent.isRole(victim, SERoles.INITIATE))
            return false;
        if (!InitiateUtils.canTransform(level, gameWorldComponent)) {
            victim.displayClientMessage(Component.translatable("message.stupid_express.generic.skill_not_available"), true);
            return false;
        }
        SRERole newInitiateRole;
        if (killer == null) {
            newInitiateRole = SERoles.AMNESIAC;
        } else if (gameWorldComponent.isRole(killer, SERoles.INITIATE)) {
            return false;
        } else {
            SRERole killerRole = gameWorldComponent.getRole(killer);
            if (killerRole == null) {
                newInitiateRole = SERoles.AMNESIAC;
            } else if (gameWorldComponent.isKillerTeamRole(killerRole)) {
                var shuffledKillerRoles = new ArrayList<>(StupidExpress.getEnableRoles());
                shuffledKillerRoles.removeIf(role -> role.identifier().getPath().equals("jojo")
                        || gameWorldComponent.isKillerTeamRole(role)
                        || role.isNeutrals()
                        || isCommonExcludedInitiateRole(role));
                if (shuffledKillerRoles.isEmpty())
                    shuffledKillerRoles.add(TMMRoles.CIVILIAN);
                Collections.shuffle(shuffledKillerRoles);
                newInitiateRole = shuffledKillerRoles.getFirst();
            } else if (killerRole.isNeutrals()) {
                var shuffledKillerRoles = new ArrayList<>(StupidExpress.getEnableRoles());
                shuffledKillerRoles.removeIf(role -> role.isNeutralForKiller() || !role.isNeutrals());
                if (shuffledKillerRoles.isEmpty())
                    shuffledKillerRoles.add(SERoles.AMNESIAC);
                Collections.shuffle(shuffledKillerRoles);
                newInitiateRole = shuffledKillerRoles.getFirst();
            } else {
                var shuffledKillerRoles = new ArrayList<>(StupidExpress.getEnableRoles());
                shuffledKillerRoles.removeIf(role -> role.identifier().getPath().equals("dio")
                        || role.identifier().equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "water_ghost"))
                        || !gameWorldComponent.isKillerTeamRole(role)
                        || role.isNeutrals()
                        || role.identifier().equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "poisoner"))
                        || isCommonExcludedInitiateRole(role));
                if (shuffledKillerRoles.isEmpty())
                    shuffledKillerRoles.add(TMMRoles.KILLER);
                Collections.shuffle(shuffledKillerRoles);
                newInitiateRole = shuffledKillerRoles.getFirst();
            }
        }
        boolean converted = false;
        for (ServerPlayer player : level.getPlayers(
                p -> p != victim && GameUtils.isPlayerAliveAndSurvival(p)
                        && gameWorldComponent.isRole(p, SERoles.INITIATE))) {
            clearAllKnives(player);
            StupidRoleUtils.changeRole(player, newInitiateRole);
            if (newInitiateRole.canUseKiller()) {
                var sc = SREPlayerShopComponent.KEY.get(player);
                if (sc.balance < 120) { sc.replaceBalance(120, LedgerCategory.MODIFIER_EFFECT); }
            }
            StupidRoleUtils.sendWelcomeAnnouncement(player);
            converted = true;
        }
        if (converted) {
            broadcastInitiateTransformSound(level);
        }
        return true;
    }
    private static void clearAllKnives(Player player) { SREItemUtils.clearItem(player, TMMItems.KNIFE); }
    public static boolean handleInitiateKillInitiate(Player victim, Player killer, ResourceLocation deathReason) {
        if (!(victim.level() instanceof ServerLevel level)) { return false; }
        var gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) { return false; }
        if (!gameWorldComponent.isRole(victim, SERoles.INITIATE)) { return false; }
        if (killer == null || killer == victim)
            return false;
        if (gameWorldComponent.isRole(killer, SERoles.INITIATE)) {
            if (!InitiateUtils.canTransform(level, gameWorldComponent)) { return false; }
            var shuffledKillerRoles = new ArrayList<>(StupidExpress.getEnableRoles());
            shuffledKillerRoles.removeIf(role -> Harpymodloader.VANNILA_ROLES.contains(role) || !role.canUseKiller()
                    || HarpyModLoaderConfig.HANDLER.instance().getDisabled().contains(role.identifier().getPath())
                    || role.identifier().equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "water_ghost"))
                    || role.identifier().equals(ResourceLocation.fromNamespaceAndPath("noellesroles", "poisoner"))
                    || role.identifier().getPath().equals("dio")
                    || isCommonExcludedInitiateRole(role));
            if (shuffledKillerRoles.isEmpty())
                shuffledKillerRoles.add(TMMRoles.KILLER);
            Collections.shuffle(shuffledKillerRoles);
            var role = shuffledKillerRoles.getFirst();
            clearAllKnives(killer);
            clearAllKnives(victim);
            StupidRoleUtils.changeRole(killer, role, true);
            StupidRoleUtils.changeRole(victim, SERoles.AMNESIAC, true);
            if (role.canUseKiller()) {
                var sc = SREPlayerShopComponent.KEY.get(killer);
                if (sc.balance < 120) { sc.replaceBalance(120, LedgerCategory.MODIFIER_EFFECT); }
            }
            if (killer instanceof ServerPlayer spKiller) {
                StupidRoleUtils.sendWelcomeAnnouncement(spKiller);
            }
            broadcastInitiateTransformSound(level);
            return true;
        }
        return false;
    }
    private static boolean handleInitiateKillWrongPlayers(Player victim, Player killer, ResourceLocation deathReason) {
        if (!(victim.level() instanceof ServerLevel level)) { return false; }
        var gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) { return false; }
        if (killer == null)
            return false;
        if (!gameWorldComponent.isRole(killer, SERoles.INITIATE))
            return false;
        if (!gameWorldComponent.isRole(victim, SERoles.INITIATE)) {
            clearAllKnives(killer);
            boolean shouldConvert = InitiateUtils.canTransform(level, gameWorldComponent);
            GameUtils.killPlayer(killer, true, null, StupidExpress.id("failed_initiation"));
            if (shouldConvert && !GameUtils.isPlayerAliveAndSurvival(killer)) {
                boolean converted = false;
                for (ServerPlayer player : level.getPlayers(
                        p -> p != killer && GameUtils.isPlayerAliveAndSurvival(p)
                                && gameWorldComponent.isRole(p, SERoles.INITIATE))) {
                    clearAllKnives(player);
                    StupidRoleUtils.changeRole(player, SERoles.AMNESIAC, true);
                    StupidRoleUtils.sendWelcomeAnnouncement(player);
                    converted = true;
                }
                if (converted) {
                    broadcastInitiateTransformSound(level);
                }
            }
            return true;
        }
        return false;
    }
}
