// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import java.util.HashMap;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.SaltedFishBodyEntity;
import org.agmas.noellesroles.content.item.SignedPaperItem;
import org.agmas.noellesroles.game.roles.innocence.awesome_binglus.AwesomePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggData;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaEventHandler;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.wayfarer.WayfarerPlayerComponent;
import org.agmas.noellesroles.game.roles.special.better_vigilante.BetterVigilantePlayerComponent;
import org.agmas.noellesroles.game.roles.vigilante.ghost_eye.GhostEyePlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.event.client.RoleInstinctEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeModifiers;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.Color;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
public class RoleInstinctRegister {
    public static void registerInstinctEvents() {
        registerObserverHighlights();
        registerTargetHighlights();
        registerSpecialLogic();
        registerNormalLogic();
    }
    private static void registerObserverHighlights() {
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.CORONER_ID, (client, self, target, hasInstinct) -> {
                    long time = self.level().getGameTime();
                    if (time % 400 >= 100)
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof PlayerBodyEntity)
                        return TrueFalseAndCustomResult.custom(ModRoles.CORONER.color());
                    if (target instanceof Player targetPlayer) {
                        InsaneKillerPlayerComponent comp = InsaneKillerPlayerComponent.KEY.getNullable(targetPlayer);
                        if (comp != null && comp.isActive)
                            return TrueFalseAndCustomResult.custom(ModRoles.CORONER.color());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(SERoles.AMNESIAC.identifier(),
                (client, self, target, hasInstinct) -> {
                    if (SREClient.gameComponent == null || !(target instanceof PlayerBodyEntity))
                        return TrueFalseAndCustomResult.pass();
                    return TrueFalseAndCustomResult.custom(SERoles.AMNESIAC.color());
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.MORTICIAN_BODYMAKER_ID,
                (client, self, target, hasInstinct) -> {
                    if (SREClient.gameComponent == null)
                        return TrueFalseAndCustomResult.pass();
                    if (!SREClient.gameComponent.isRole(self, ModRoles.MORTICIAN_BODYMAKER))
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof PlayerBodyEntity) {
                        return TrueFalseAndCustomResult.custom(ModRoles.MORTICIAN_BODYMAKER.color());
                    }
                    if (!hasInstinct)
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer) {
                        if (isTargetInvisibleToInstinct(targetPlayer)) { return TrueFalseAndCustomResult.disallow(); }
                        return TrueFalseAndCustomResult.custom(ModRoles.MORTICIAN_BODYMAKER.color());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.CANDLE_BEARER_ID, (client, self, target, hasInstinct) -> {
                    if (!hasInstinct)
                        return TrueFalseAndCustomResult.pass();
                    CandleBearerPlayerComponent component = CandleBearerPlayerComponent.KEY.getNullable(self);
                    if (component == null) return TrueFalseAndCustomResult.pass();
                    if (target instanceof PlayerBodyEntity body) {
                        if (body.getPlayerUuid() != null && component.isCorpseCandleCompleted(body.getPlayerUuid())) {
                            return TrueFalseAndCustomResult.custom(Color.BLUE.getRGB());
                        }
                        if (body.getPlayerUuid() != null && component.isCandleLit(body.getPlayerUuid())) {
                            return TrueFalseAndCustomResult.custom(ModRoles.CANDLE_BEARER.color());
                        }
                        return TrueFalseAndCustomResult.custom(Color.GRAY.getRGB());
                    }
                    if (target instanceof Player targetPlayer) {
                        if (targetPlayer.distanceToSqr(self) > 40 * 40)
                            return TrueFalseAndCustomResult.disallow();
                        if (isTargetInvisibleToInstinct(targetPlayer)) { return TrueFalseAndCustomResult.disallow(); }
                        if (component.isCandleLit(targetPlayer.getUUID())) {
                            return TrueFalseAndCustomResult.custom(ModRoles.CANDLE_BEARER.color());
                        }
                        return TrueFalseAndCustomResult.custom(Color.GRAY.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.CUPID_ID, (client, self, target, hasInstinct) -> {
            {
                if (!hasInstinct)
                    return TrueFalseAndCustomResult.pass();
                if (target instanceof Player targetPlayer) {
                    if (WorldModifierComponent.KEY.get(targetPlayer.level()).isModifier(targetPlayer, SEModifiers.LOVERS)
                            || (LoversComponent.KEY.getNullable(targetPlayer) != null && LoversComponent.KEY.getNullable(targetPlayer).isLover()))
                        return TrueFalseAndCustomResult.custom(Color.ORANGE.getRGB());
                    return TrueFalseAndCustomResult.custom(ModRoles.CUPID.color());
                }
            }
            return TrueFalseAndCustomResult.pass();
        });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.INFECTED_ID, (client, self, target, hasInstinct) -> {
            {
                if (!hasInstinct)
                    return TrueFalseAndCustomResult.pass();
                if (target instanceof Player targetPlayer) {
                    if (isTargetInvisibleToInstinct(targetPlayer)) { return TrueFalseAndCustomResult.disallow(); }
                    InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.getNullable(targetPlayer);
                    if (infectedComponent != null && infectedComponent.infectedTicks > 0) {
                        return TrueFalseAndCustomResult.custom(Color.ORANGE.getRGB());
                    }
                    return TrueFalseAndCustomResult.custom(ModRoles.INFECTED.color());
                }
                return TrueFalseAndCustomResult.pass();
            }
        });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.MERCENARY_ID, (client, self, target, hasInstinct) -> {
                    var mercComp = ModComponents.MERCENARY.getNullable(self);
                    if (mercComp == null || !mercComp.contractActive)
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer && targetPlayer.getUUID().equals(mercComp.contractTargetUuid))
                        return TrueFalseAndCustomResult.custom(ModRoles.MERCENARY.color());
                    if (target instanceof PlayerBodyEntity body && body.getPlayerUuid() != null
                            && body.getPlayerUuid().equals(mercComp.contractTargetUuid))
                        return TrueFalseAndCustomResult.custom(ModRoles.MERCENARY.color());
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(SERoles.INITIATE.identifier(),
                (client, self, target, hasInstinct) -> {
                    if (SREItemUtils.countItem(self, TMMItems.KNIFE) <= 0)
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer && !targetPlayer.equals(self)
                            && (SREClient.gameComponent.isRole(targetPlayer, SERoles.INITIATE)
                                    || Integer.valueOf(SERoles.INITIATE.color()).equals(
                                            SREClient.gameComponent.getInstinctColorOverride(targetPlayer.getUUID()))))
                        return TrueFalseAndCustomResult.custom(SERoles.INITIATE.color());
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(SERoles.ARSONIST.identifier(),
                (client, self, target, hasInstinct) -> {
                    if (!hasInstinct)
                        return TrueFalseAndCustomResult.pass();
                    if (!(target instanceof Player targetPlayer)) { return TrueFalseAndCustomResult.pass(); }
                    if (targetPlayer.distanceToSqr(self) > 40 * 40)
                        return TrueFalseAndCustomResult.disallow();
                    var douse = DousedPlayerComponent.KEY.getNullable(targetPlayer);
                    return (douse != null && douse.getDoused()) ? TrueFalseAndCustomResult.custom(SERoles.ARSONIST.color())
                            : TrueFalseAndCustomResult.custom(Color.GRAY.getRGB());
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.REASONER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (GameUtils.isPlayerAliveAndSurvival(viewer) && target instanceof Player) {
                        return TrueFalseAndCustomResult.disallow();
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.CUCKOO_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (!GameUtils.isPlayerAliveAndSurvival(viewer))
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player) { return TrueFalseAndCustomResult.disallow(); }
                    if (target instanceof Display.BlockDisplay blockDisplay) {
                        if (!isInstinctEnabled)
                            return TrueFalseAndCustomResult.pass();
                        try {
                            if (CuckooEggData.isOwnEggClient(blockDisplay)) {
                                return TrueFalseAndCustomResult.custom(ModRoles.CUCKOO.color());
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.WAYFARER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                        var wayC = WayfarerPlayerComponent.KEY.getNullable(viewer);
                        if (wayC != null && wayC.phase == 1 && wayC.killer != null && targetPlayer.getUUID().equals(wayC.killer)) {
                            return TrueFalseAndCustomResult.custom(Color.RED.getRGB());
                        }
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.JOJO_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                        if (targetPlayer.distanceTo(viewer) <= 3) {
                            if (SREClient.gameComponent.isRole(targetPlayer, ModRoles.DIO)
                                    || Integer.valueOf(ModRoles.DIO.color()).equals(
                                            SREClient.gameComponent.getInstinctColorOverride(targetPlayer.getUUID()))) {
                                if (viewer.hasEffect(ModEffects.SKILL_BANED))
                                    return TrueFalseAndCustomResult.pass();
                                return TrueFalseAndCustomResult.custom(ModRoles.DIO.color());
                            }
                        }
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.BETTER_VIGILANTE_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    var betterC = BetterVigilantePlayerComponent.KEY.getNullable(viewer);
                    if (betterC != null && betterC.lastStandActivated) { return TrueFalseAndCustomResult.custom(Color.BLUE.getRGB()); }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(RedHouseRoles.PACHURI_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (viewer.hasEffect(ModEffects.SAFE_TIME))
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer && target.distanceToSqr(viewer) <= 25) {
                        Integer serverColor = SREClient.gameComponent.getInstinctColorOverride(targetPlayer.getUUID());
                        if (serverColor != null) {
                            return TrueFalseAndCustomResult.custom(serverColor);
                        }
                        if (SREClient.gameComponent.isRole(targetPlayer, RedHouseRoles.FURANDORU)) {
                            return TrueFalseAndCustomResult.custom(RedHouseRoles.FURANDORU.color());
                        }
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.CHEF_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (viewer.hasEffect(ModEffects.SAFE_TIME))
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer) {
                        var fdg = FoodDrinkGlowComponent.KEY.getNullable(viewer);
                        var gMap = fdg == null ? null : fdg.glowTicks.get(targetPlayer.getScoreboardName());
                        int t = gMap == null ? 0 : gMap.getOrDefault(1, 0);
                        if (t > 0)
                            return TrueFalseAndCustomResult.custom(Color.GREEN.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.BARTENDER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (viewer.hasEffect(ModEffects.SAFE_TIME))
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer) {
                        var armorComp = SREArmorPlayerComponent.KEY.get(targetPlayer);
                        var poisonComp = SREPlayerPoisonComponent.KEY.get(targetPlayer);
                        var weakArmorComp = io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent.KEY.get(targetPlayer);
                        boolean hasWeakArmor = weakArmorComp != null && weakArmorComp.getWeakArmor() > 0;
                        var targetRole = SREClient.gameComponent.getRole(targetPlayer);
                        if (armorComp.getArmor() > 0 && poisonComp.poisonTicks > 0)
                            return TrueFalseAndCustomResult.custom(new Color(186, 255, 65).getRGB());
                        if ((armorComp.getArmor() > 0 || hasWeakArmor) &&
                                (targetRole == null || !targetRole.identifier().equals(ModRoles.WATCHER_ID)))
                            return TrueFalseAndCustomResult.custom(Color.BLUE.getRGB());
                        if (poisonComp.poisonTicks > 0)
                            return TrueFalseAndCustomResult.custom(Color.RED.getRGB());
                        var fdg = FoodDrinkGlowComponent.KEY.getNullable(viewer);
                        var gMap = fdg == null ? null : fdg.glowTicks.get(targetPlayer.getScoreboardName());
                        int t = gMap == null ? 0 : gMap.getOrDefault(0, 0);
                        if (t > 0)
                            return TrueFalseAndCustomResult.custom(Color.GREEN.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.POISONER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer) {
                        if (SREPlayerPoisonComponent.KEY.get(targetPlayer).poisonTicks > 0)
                            return TrueFalseAndCustomResult.custom(Color.RED.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.EXECUTIONER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    ExecutionerPlayerComponent comp = ExecutionerPlayerComponent.KEY.getNullable(viewer);
                    if (comp != null && comp.target != null && target instanceof Player targetPlayer) {
                        if (comp.target.equals(targetPlayer.getUUID())
                                && !SREClient.gameComponent.isRole(targetPlayer, ModRoles.GHOST))
                            return TrueFalseAndCustomResult.custom(new Color(0, 254, 254).getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.MANIPULATOR_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(viewer);
                    if (comp != null && comp.target != null && target instanceof Player targetPlayer) {
                        if (comp.target.equals(targetPlayer.getUUID()))
                            return TrueFalseAndCustomResult.custom(Color.orange.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.ADMIRER_ID, (client, viewer, target, isInstinctEnabled) -> {
                    AdmirerPlayerComponent comp = AdmirerPlayerComponent.KEY.getNullable(viewer);
                    if (comp != null && comp.getBoundTarget() != null && target instanceof Player targetPlayer) {
                        if (comp.getBoundTarget().getUUID().equals(targetPlayer.getUUID())) {
                            if (isInstinctEnabled) { return TrueFalseAndCustomResult.custom(Color.CYAN.getRGB()); }
                            return TrueFalseAndCustomResult.custom(Color.PINK.getRGB());
                        }
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.MONITOR_ID, (client, viewer, target, isInstinctEnabled) -> {
                    MonitorPlayerComponent comp = MonitorPlayerComponent.KEY.getNullable(viewer);
                    if (comp != null && comp.getMarkedTarget() != null && target instanceof Player targetPlayer) {
                        if (comp.getMarkedTarget().equals(targetPlayer.getUUID()))
                            return TrueFalseAndCustomResult.custom(Color.CYAN.getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.PELICAN_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (!isInstinctEnabled)
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer) {
                        double distSq = targetPlayer.distanceToSqr(viewer);
                        if (distSq > PelicanPlayerComponent.INSTINCT_RANGE * PelicanPlayerComponent.INSTINCT_RANGE)
                            return TrueFalseAndCustomResult.disallow();
                        PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.getNullable(viewer);
                        if (comp != null && comp.bellyPlayerIds.contains(targetPlayer.getUUID()))
                            return TrueFalseAndCustomResult.custom(Color.ORANGE.getRGB());
                        return TrueFalseAndCustomResult.custom(ModRoles.PELICAN.color());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(RedHouseRoles.FURANDORU_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer) {
                        Integer serverColor = SREClient.gameComponent.getInstinctColorOverride(targetPlayer.getUUID());
                        if (serverColor != null) {
                            return TrueFalseAndCustomResult.custom(serverColor);
                        }
                        var targetRole = SREClient.gameComponent.getRole(targetPlayer);
                        if (RoleUtils.compareRole(targetRole, RedHouseRoles.PACHURI))
                            return TrueFalseAndCustomResult.custom(new Color(2, 224, 2).getRGB());
                        if (isInstinctEnabled)
                            return TrueFalseAndCustomResult.custom(new Color(2, 224, 2).getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.PUPPETEER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    var comp = ModComponents.PUPPETEER.getNullable(viewer);
                    if (comp == null) return TrueFalseAndCustomResult.pass();
                    if (comp.isControllingPuppet && SREClient.isPlayerAliveAndInSurvivalIgnoreShitSplit())
                        return TrueFalseAndCustomResult.custom(ModRoles.PUPPETEER.color());
                    if (comp.isPuppeteerMarked && SREClient.isPlayerAliveAndInSurvivalIgnoreShitSplit() && comp.phase >= 1)
                        return TrueFalseAndCustomResult.pass();
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.RECORDER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (!isInstinctEnabled)
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer) {
                        if (targetPlayer.distanceToSqr(viewer) > 20 * 20 || targetPlayer == viewer)
                            return TrueFalseAndCustomResult.disallow();
                        var recorder = ModComponents.RECORDER.getNullable(viewer);
                        if (recorder != null && recorder.getGuesses().containsKey(targetPlayer.getUUID()))
                            return TrueFalseAndCustomResult.custom(0xFFFF55);
                        return TrueFalseAndCustomResult.custom(0x0000AA);
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        for (var familyRole : ModRoles.getAllMafiaRoles()) { registerFamilyInstinct(familyRole); }
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.LEATHER_PIG_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (!(target instanceof Player targetPlayer))
                        return TrueFalseAndCustomResult.pass();
                    var comp = LeatherPigPlayerComponent.KEY.maybePeek(viewer).orElse(null);
                    if (comp == null || !comp.isFrenzyActive())
                        return TrueFalseAndCustomResult.pass();
                    if (targetPlayer == viewer)
                        return TrueFalseAndCustomResult.pass();
                    if (isTargetInvisibleToInstinct(targetPlayer))
                        return TrueFalseAndCustomResult.disallow();
                    if (targetPlayer.distanceToSqr(viewer) > LeatherPigPlayerComponent.INSTINCT_RANGE
                            * LeatherPigPlayerComponent.INSTINCT_RANGE)
                        return TrueFalseAndCustomResult.pass();
                    return TrueFalseAndCustomResult.custom(Color.RED.getRGB());
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.GHOST_EYE_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (!(target instanceof Player targetPlayer))
                        return TrueFalseAndCustomResult.pass();
                    if (!isGhostEyeRole(viewer) || !isGhostEyeScanActive(viewer))
                        return TrueFalseAndCustomResult.pass();
                    if (targetPlayer == viewer)
                        return TrueFalseAndCustomResult.pass();
                    if (targetPlayer.distanceToSqr(viewer) > GhostEyePlayerComponent.SCAN_RADIUS
                            * GhostEyePlayerComponent.SCAN_RADIUS)
                        return TrueFalseAndCustomResult.pass();
                    return TrueFalseAndCustomResult.custom(Color.WHITE.getRGB());
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.RAVEN_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (!(target instanceof Player) || !isInstinctEnabled)
                        return TrueFalseAndCustomResult.pass();
                    var raven = ModComponents.RAVEN.getNullable(viewer);
                    if (raven != null && raven.isHunting())
                        return TrueFalseAndCustomResult.custom(Color.WHITE.getRGB());
                    if (viewer.distanceTo(target) <= 10.0)
                        return TrueFalseAndCustomResult.custom(Color.WHITE.getRGB());
                    return TrueFalseAndCustomResult.disallow();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.AWESOME_BINGLUS_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (!(target instanceof Player targetPlayer))
                        return TrueFalseAndCustomResult.pass();
                    if (targetPlayer.isInvisibleTo(viewer))
                        return TrueFalseAndCustomResult.pass();
                    if (targetPlayer.distanceTo(viewer) <= 5) {
                        var awpc = AwesomePlayerComponent.KEY.getNullable(targetPlayer);
                        if (awpc == null || awpc.nearByDeathTime <= 1)
                            return TrueFalseAndCustomResult.pass();
                        int redDepth = (int) (255 * ((float) awpc.nearByDeathTime
                                / (float) AwesomePlayerComponent.nearByDeathTimeRecordTime));
                        redDepth = Math.clamp(redDepth, 0, 255);
                        return TrueFalseAndCustomResult.custom(new Color(redDepth, 0, 0).getRGB());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.AGENT_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (!(target instanceof Player targetPlayer))
                        return TrueFalseAndCustomResult.pass();
                    if (!SREClient.gameComponent.isRole(targetPlayer, ModRoles.CONSPIRATOR))
                        return TrueFalseAndCustomResult.pass();
                    var awpc = AgentPlayerComponent.KEY.getNullable(viewer);
                    if (awpc == null || awpc.conspiratorInstinctTime <= 0)
                        return TrueFalseAndCustomResult.pass();
                    return TrueFalseAndCustomResult.custom(ModRoles.AGENT.color());
                });
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.THE_FOOL_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (!(target instanceof Player targetPlayer))
                        return TrueFalseAndCustomResult.pass();
                    var comp = FoolPlayerComponent.KEY.getNullable(viewer);
                    if (comp == null || comp.hereticTarget == null || !comp.hereticTarget.equals(targetPlayer.getUUID()))
                        return TrueFalseAndCustomResult.pass();
                    return TrueFalseAndCustomResult.custom(0xF2C56A);
                });
    }
    public static void registerFamilyInstinct(SRERole familyRole) {
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(familyRole.getIdentifier(),
                (client, viewer, target, isInstinctEnabled) -> {
                    if (!SREClient.isPlayerAliveAndInSurvival())
                        return TrueFalseAndCustomResult.pass();
                    if (!isInstinctEnabled)
                        return TrueFalseAndCustomResult.pass();
                    var selfRole = SREClient.gameComponent.getRole(viewer);
                    if (selfRole == null || !selfRole.isMafiaTeam())
                        return TrueFalseAndCustomResult.pass();
                    if (target instanceof Player targetPlayer) {
                        var targetRole = SREClient.gameComponent.getRole(targetPlayer);
                        if (targetRole != null && targetRole.isMafiaTeam()) {
                            if (SREClient.gameComponent.isRole(targetPlayer, ModRoles.GODFATHER))
                                return TrueFalseAndCustomResult.custom(new Color(135, 206, 235).getRGB());
                            return TrueFalseAndCustomResult.custom(new Color(139, 69, 19).getRGB());
                        }
                        if (viewer.distanceTo(targetPlayer) > 20.0D)
                            return TrueFalseAndCustomResult.disallow();
                    }
                    return TrueFalseAndCustomResult.pass();
                });
    }
    private static void registerTargetHighlights() {
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.MERCENARY_ID, (client, self, target, hasInstinct) -> {
                    if (SREClient.gameComponent.isKillerTeam(self)) { return TrueFalseAndCustomResult.disallow(); }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.SUPERSTAR_ID, (client, self, target, hasInstinct) -> {
                    if (!(target instanceof Player targetPlayer) || targetPlayer == self)
                        return TrueFalseAndCustomResult.pass();
                    if (self.distanceToSqr(targetPlayer) <= SignedPaperItem.HIGHLIGHT_RANGE_SQR
                            && SignedPaperItem.hasMatchingSignedPaper(self, targetPlayer)) {
                        return TrueFalseAndCustomResult.custom(SignedPaperItem.HIGHLIGHT_COLOR);
                    }
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.GHOST_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (SREClient.gameComponent != null && SREClient.gameComponent.isKillerTeam(viewer)
                            && SREClient.isPlayerAliveAndInSurvival())
                        return TrueFalseAndCustomResult.disallow();
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.CANDLE_BEARER_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (SREClient.gameComponent != null && SREClient.gameComponent.isKillerTeam(viewer)
                            && SREClient.isPlayerAliveAndInSurvival())
                        return TrueFalseAndCustomResult.disallow();
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.NOSTALGIST_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer && targetPlayer.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                            && SREClient.gameComponent != null && SREClient.gameComponent.isKillerTeam(viewer)
                            && SREClient.isPlayerAliveAndInSurvival())
                        return TrueFalseAndCustomResult.disallow();
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.MONOKUMA_ID, (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer && MonokumaEventHandler.isMonokumaBearForm(targetPlayer)
                            && SREClient.isPlayerAliveAndInSurvival())
                        return TrueFalseAndCustomResult.disallow();
                    return TrueFalseAndCustomResult.pass();
                });
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.SALTED_FISH_ID,
                (client, viewer, target, isInstinctEnabled) -> {
                    if (target instanceof Player targetPlayer && targetPlayer.isInvisible())
                        return TrueFalseAndCustomResult.disallow();
                    return TrueFalseAndCustomResult.pass();
                });
    }
    public static void registerNormalLogic() {
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, hasInstinct) -> {
            if (target == null)
                return TrueFalseAndCustomResult.pass();
            if (target instanceof SaltedFishBodyEntity)
                return TrueFalseAndCustomResult.disallow();
            if (target instanceof Player targetPlayer && isTargetInvisibleToInstinct(targetPlayer))
                return TrueFalseAndCustomResult.disallow();
            if (target instanceof Player targetPlayer && targetPlayer != self) {
                if (SREClient.gameComponent != null
                        && self.distanceToSqr(targetPlayer) <= SignedPaperItem.HIGHLIGHT_RANGE_SQR
                        && SignedPaperItem.hasMatchingSignedPaper(self, targetPlayer)) {
                    boolean matchesStar = SREClient.gameComponent.isRole(targetPlayer, ModRoles.SUPERSTAR)
                            || Integer.valueOf(SignedPaperItem.HIGHLIGHT_COLOR)
                                    .equals(SREClient.gameComponent.getInstinctColorOverride(targetPlayer.getUUID()));
                    if (matchesStar) {
                        return TrueFalseAndCustomResult.custom(SignedPaperItem.HIGHLIGHT_COLOR);
                    }
                }
                if (SREClient.gameComponent.isRole(targetPlayer, ModRoles.WRAITH_ASSASSIN)) {
                    SRERole selfRole = SREClient.gameComponent != null ? SREClient.gameComponent.getRole(self) : null;
                    if (selfRole != null && !selfRole.isKiller()) {
                        int viewerSan = Math.round(SREPlayerMoodComponent.KEY.get(self).getMood() * 100.0f);
                        if (viewerSan < 40) { return TrueFalseAndCustomResult.custom(0xAA66FF); }
                    }
                }
            }
            if (SREClient.gameComponent != null && SREClient.gameComponent.isRole(self, ModRoles.MORTICIAN)) {
                if (target instanceof ItemEntity itemEntity) {
                    double dx = self.getX() - itemEntity.getX();
                    double dz = self.getZ() - itemEntity.getZ();
                    double dy = self.getY() - itemEntity.getY();
                    if (Math.sqrt(dx * dx + dz * dz) <= 10.0 && Math.abs(dy) <= 3.0)
                        return TrueFalseAndCustomResult.custom(getGradientColor(itemEntity.getId()));
                }
            }
            if (SREClient.gameComponent != null && SREClient.gameComponent.isRole(self, ModRoles.AWESOME_BINGLUS)) {
                if (target instanceof io.wifi.starrailexpress.content.entity.NoteEntity note)
                    return TrueFalseAndCustomResult.custom(getGradientColor(note.getId()));
            }
            return TrueFalseAndCustomResult.pass();
        });
        CommonInstinctEvents.SPECTATOR_COMMON_EVENT.register((self, target, hasInstinct) -> {
            if (!hasInstinct)
                return TrueFalseAndCustomResult.pass();
            if (target instanceof Player player && RoleUtils.isPlayerTheModifier(player, SpecialGameModeModifiers.TNT_TAGGED))
                return TrueFalseAndCustomResult.custom(Color.RED.getRGB());
            return TrueFalseAndCustomResult.pass();
        });
    }
    public static void registerSpecialLogic() {
        TouhouInstincts.registerEvents();
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, hasInstinct) -> {
            if (!(target instanceof Player targetPlayer) || SREClient.gameComponent == null)
                return TrueFalseAndCustomResult.pass();
            WorldModifierComponent mods = WorldModifierComponent.KEY.get(targetPlayer.level());
            if (mods != null && mods.isModifier(targetPlayer.getUUID(), TraitorAndModifiers.SNEAKY)) {
                if (self.distanceTo(targetPlayer) <= 8.0)
                    return TrueFalseAndCustomResult.disallow();
            }
            return TrueFalseAndCustomResult.pass();
        });
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, hasInstinct) -> {
            return TrueFalseAndCustomResult.pass();
        });
        CommonInstinctEvents.ALIVE_COMMON_MIDDLE_EVENT.register((self, target, hasInstinct) -> {
            if (!(target instanceof Player) || !WorldModifierComponent.KEY.get(self.level()).isModifier(self, SEModifiers.LOVERS))
                return TrueFalseAndCustomResult.pass();
            var lc = LoversComponent.KEY.getNullable(self);
            if (lc != null && lc.getLover() != null && lc.getLover().equals(target.getUUID()))
                return TrueFalseAndCustomResult.custom(SEModifiers.LOVERS.color());
            return TrueFalseAndCustomResult.pass();
        });
    }
    private static boolean isGhostEyeRole(Player self) {
        if (self == null || SREClient.gameComponent == null)
            return false;
        SRERole role = SREClient.gameComponent.getRole(self);
        return role != null && role.identifier().equals(ModRoles.GHOST_EYE_ID);
    }
    private static boolean isGhostEyeScanActive(Player self) {
        if (self == null || self.level() == null)
            return false;
        GhostEyePlayerComponent comp = GhostEyePlayerComponent.KEY.maybePeek(self).orElse(null);
        if (comp != null && comp.revealTicks > 0)
            return true;
        int intervalTicks = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeScanInterval);
        if (intervalTicks <= 0)
            return false;
        return self.level().getGameTime() % intervalTicks < GhostEyePlayerComponent.REVEAL_TICKS;
    }
    public static boolean isTargetInvisibleToInstinct(Player target) {
        if (SREClient.gameComponent == null || target == null)
            return false;
        if (SREClient.gameComponent.isInstinctHidden(target.getUUID()))
            return true;
        return SREClient.gameComponent.isRole(target, ModRoles.GHOST)
                || SREClient.gameComponent.isRole(target, ModRoles.CANDLE_BEARER)
                || SREClient.gameComponent.isRole(target, ModRoles.PRANKSTER)
                || SREClient.gameComponent.isRole(target, ModRoles.GAMBLER);
    }
    private static final int[] GRADIENT_COLORS = {
            new Color(255, 0, 0).getRGB(), new Color(255, 85, 0).getRGB(), new Color(255, 170, 0).getRGB(),
            new Color(255, 255, 0).getRGB(), new Color(255, 170, 0).getRGB(), new Color(255, 85, 0).getRGB(),
    };
    private static final int GRADIENT_CYCLE = 60;
    public static int getGradientColor(int tickOffset) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null)
            return GRADIENT_COLORS[0];
        long worldTime = client.level.getGameTime();
        int cyclePosition = (int) ((worldTime + tickOffset) % GRADIENT_CYCLE);
        float progress = (float) cyclePosition / GRADIENT_CYCLE * GRADIENT_COLORS.length;
        int colorIndex = (int) progress;
        float blend = progress - colorIndex;
        int currentColor = GRADIENT_COLORS[colorIndex % GRADIENT_COLORS.length];
        int nextColor = GRADIENT_COLORS[(colorIndex + 1) % GRADIENT_COLORS.length];
        return blendColors(currentColor, nextColor, blend);
    }
    public static int blendColors(int color1, int color2, float blend) {
        int r1 = (color1 >> 16) & 0xFF, g1 = (color1 >> 8) & 0xFF, b1 = color1 & 0xFF;
        int r2 = (color2 >> 16) & 0xFF, g2 = (color2 >> 8) & 0xFF, b2 = color2 & 0xFF;
        int r = (int) (r1 + (r2 - r1) * blend);
        int g = (int) (g1 + (g2 - g1) * blend);
        int b = (int) (b1 + (b2 - b1) * blend);
        return (r << 16) | (g << 8) | b;
    }
}
