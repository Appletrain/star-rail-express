// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.rules.ChatHudRules;
import io.wifi.starrailexpress.rules.ReplayRules;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.role.BounsRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.cursed.cca.CursedComponent;
import pro.fazeclan.river.stupid_express.modifier.lovers.LoversWinCheckEvent;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.PlayerStatsBeforeRefugee;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.SplitPersonalityHandler;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistWinChecker;
import pro.fazeclan.river.stupid_express.role.initiate.SEInitiateEventHandler;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
public class StupidEventRegister {
    private static boolean initRegistered = false;
    private static boolean registered = false;
    public static void registerInitEvents() {
        if (initRegistered) { return; }
        initRegistered = true;
        GameInitializeEvent.EVENT.register((ServerLevel, gameWorldComponent, serverPlayers) -> {
            var refugeeC = RefugeeComponent.KEY.getNullable(ServerLevel);
            if (refugeeC != null) { refugeeC.reset(); }
            var nc = NecromancerComponent.KEY.getNullable(ServerLevel);
            if (nc != null) { nc.reset(); }
        });
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            var nc = NecromancerComponent.KEY.getNullable(serverLevel);
            if (nc != null) { nc.reset(); }
        });
        register();
        LoversWinCheckEvent.register();
        io.wifi.starrailexpress.event.OnDeathWithBody.EVENT.register((victim, killer, deathReason, body) -> {
            if (body == null || !(victim instanceof net.minecraft.server.level.ServerPlayer sp)) { return; }
            var worldModifier = WorldModifierComponent.KEY.getNullable(sp.level());
            if (worldModifier == null || !worldModifier.isModifier(sp, SEModifiers.SECRETIVE)) { return; }
            var secretiveComponent = pro.fazeclan.river.stupid_express.modifier.secretive.cca.SecretiveComponent.KEY
                    .getNullable(sp);
            if (secretiveComponent != null && secretiveComponent.isSecretive()) {
                body.setCustomName(net.minecraft.network.chat.Component.literal("???"));
                body.setCustomNameVisible(true);
            }
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            var gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            var modifierComponent = WorldModifierComponent.KEY.get(victim.level());
            if (gameWorldComponent != null) {
                SRERole role = gameWorldComponent.getRole(victim);
                if (role != null) {
                    if (role.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())) {
                        var refugeeComponent = RefugeeComponent.KEY.get(victim.level());
                        refugeeComponent.onLooseEndDeath(victim, deathReason);
                    }
                }
            }
            if (modifierComponent != null && victim instanceof net.minecraft.server.level.ServerPlayer serverVictim) {
                if (modifierComponent.isModifier(serverVictim, SEModifiers.SPLIT_PERSONALITY)) {
                    SplitPersonalityHandler.onPostDeathFallback(serverVictim, deathReason);
                }
            }
        });
        GameInitializeEvent.EVENT.register((ServerLevel, gameWorldComponent, serverPlayers) -> {
            serverPlayers.forEach(serverPlayer -> {
                RemoveStatusBarPayload payload = new RemoveStatusBarPayload("loose_end");
                ServerPlayNetworking.send(serverPlayer, payload);
            });
        });
        ReplayRules.cantSendReplay.add((player -> {
                    WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(player.level());
                    return modifierComponent.isModifier(player, SEModifiers.SPLIT_PERSONALITY);
                }));
        ChatHudRules.cantUseChatHud.add((player -> {
                    WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(player.level());
                    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(player.level());
                    var role = gameComponent.getRole(player);
                    return role != null && !ChatHudRules.matchesCanUseChatHud(role)
                            && modifierComponent.isModifier(player, SEModifiers.SPLIT_PERSONALITY);
                }));
        PlayerStatsBeforeRefugee.RegisterDeathEvent();
    }
    public static void register() {
        if (registered) { return; }
        registered = true;
        ArsonistWinChecker.registerEvent();
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim.level() instanceof ServerLevel serverLevel)) { return; }
            var component = SREGameWorldComponent.KEY.getNullable(serverLevel);
            if (component == null || !component.isRunning()) { return; }
            if (component.isRole(victim, BounsRoles.CAT_KILLER)) {
                // 猫娘杀手狂暴时间到自然死亡不返还复活次数，仅在被他人击杀时返还
                if (io.wifi.starrailexpress.SRE.wifiId("cat_killer").equals(deathReason)
                        || killer == null
                        || killer.getUUID().equals(victim.getUUID())) {
                    return;
                }
            }
            if (component.canUseKillerFeatures(victim)) {
                var nc = NecromancerComponent.KEY.getNullable(serverLevel);
                if (nc != null) {
                    nc.increaseAvailableRevives();
                    nc.sync();
                }
            }
        });
        SEInitiateEventHandler.register();
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            var gwc = SREGameWorldComponent.KEY.getNullable(victim.level());
            if (gwc == null || !gwc.isRunning()) { return; }
            LoversComponent component = LoversComponent.KEY.getNullable(victim);
            if (component == null || !component.isLover()) { return; }
            var level = victim.level();
            var lover = level.getPlayerByUUID(component.getLover());
            if (lover != null) {
                if (GameUtils.isPlayerAliveAndSurvival(lover)) {
                    GameUtils.forceKillPlayer(lover, true, victim, GameConstants.DeathReasons.BROKEN_HEART);
                }
            }
        });
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            var gwc = SREGameWorldComponent.KEY.getNullable(victim.level());
            if (gwc == null || !gwc.isRunning()) { return; }
            CursedComponent cursedComponent = CursedComponent.KEY.getNullable(victim);
            if (cursedComponent != null && cursedComponent.isCursed() && killer != null && killer != victim) {
                cursedComponent.init();
                WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.getNullable(victim.level());
                if (worldModifierComponent == null) { return; }
                worldModifierComponent.removeModifier(victim.getUUID(), SEModifiers.CURSED);
                CursedComponent killerCursedComponent = CursedComponent.KEY.get(killer);
                killerCursedComponent.setCursed(killer.getUUID());
                killerCursedComponent.sync();
                worldModifierComponent.addModifier(killer.getUUID(), SEModifiers.CURSED);
            }
        });
    }
}
