// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.constants;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.rules.CollisionRules;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.modifier.allergist.cca.AllergistComponent;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
public class SEModifiers {
    public static AttributeModifier TINY_MODIFIER = new AttributeModifier(
            StupidExpress.id("tiny_modifier"), -0.15, AttributeModifier.Operation.ADD_VALUE);
    public static AttributeModifier TALL_MODIFIER = new AttributeModifier(
            StupidExpress.id("tall_modifier"), 0.0763, AttributeModifier.Operation.ADD_VALUE);
    public static SREModifier LOVERS = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("lovers"), 0xf38aff,
            Set.of(THLostForestRoles.KAGUYA, THLostForestRoles.MOKOU), null, false, false)).setCanSetSpawnInfoInConfig(false);
    public static SREModifier REFUGEE = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("refugee"), 0x55ff55, null,
            null, false, false)).setDefaultEnableChance(1000).setDefaultEnableNeededPlayerCount(12).setHidden(true);
    public static SREModifier TINY = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("tiny"),
            new Color(255, 166, 0).getRGB(), Set.of(THMiscRoles.IBUKI_SUIKA), null, false,
            false)).setCanSetSpawnInfoInConfig(false);
    public static SREModifier TALL = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("tall"),
            new Color(0, 255, 0).getRGB(), Set.of(THMiscRoles.IBUKI_SUIKA), null, false,
            false)).setCanSetSpawnInfoInConfig(false);
    public static SREModifier FEATHER = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("feather"),
            new Color(255, 236, 161).getRGB(), null, null, false, false)).setCanSetSpawnInfoInConfig(false);
    public static SREModifier MAGNATE = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("magnate"),
            new Color(255, 255, 0).getRGB(), null, null, false, false)).setDefaultEnableChance(5000).setDefaultMax(2);
    public static SREModifier TASKMASTER = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("taskmaster"),
            new Color(255, 51, 153).getRGB(), null, null, false, false)).setCanSetSpawnInfoInConfig(false);
    public static SREModifier JEB_ = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("jeb_"),
            new Color(64, 224, 208).getRGB(), null, null, false, false)).setDefaultMax(1).setDefaultEnableChance(3000);
    public static SREModifier ALLERGIST = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("allergist"),
            new Color(112, 255, 162).getRGB(), null, null, false, false)).setDefaultEnableChance(2000).setDefaultMax(1);
    public static SREModifier CURSED = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("cursed"),
            new Color(75, 0, 130).getRGB(), null, null, false, false)).setDefaultEnableChance(3000)
            .setDefaultEnableNeededPlayerCount(12).setDefaultMax(1);
    public static SREModifier SECRETIVE = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("secretive"),
            new Color(50, 50, 50).getRGB(), null, null, false, false)).setCanSetSpawnInfoInConfig(false);
    public static SREModifier KNIGHT = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("knight"),
            new Color(192, 192, 192).getRGB(), null, null, false, false)).setDefaultEnableChance(1000)
            .setDefaultEnableNeededPlayerCount(12).setDefaultMax(1);
    public static SREModifier SPLIT_PERSONALITY = HMLModifiers.registerModifier(new SREModifier(
            StupidExpress.id("split_personality"), new Color(138, 43, 226).getRGB(), null, null, false, true))
            .setDefaultEnableChance(0).setDefaultEnableNeededPlayerCount(12);
    public static SREModifier VIGOROUS = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("vigorous"),
            new Color(80, 200, 120).getRGB(), null, null, false, false)).setDefaultEnableChance(8000).setDefaultMax(2);
    public static SREModifier UNYIELDING = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("unyielding"),
            new Color(200, 80, 80).getRGB(), new HashSet<>(List.of(ModRoles.PUPPETEER)), null, false, false))
            .setDefaultEnableChance(8000).setDefaultMax(2).setHidden(true);
    public static SREModifier BLACK_WHITE = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("black_white"),
            Color.BLACK.getRGB(), null, new HashSet<>(List.of(ModRoles.SHERIFF, TMMRoles.VIGILANTE)), false, true))
            .setDefaultMax(1).setDefaultEnableChance(1000).setDefaultEnableNeededPlayerCount(10).setHidden(true);
    public static Set<UUID> UNYIELDING_IMMUNITY_USED = ConcurrentHashMap.newKeySet();
    public static SREModifier PARANOID = HMLModifiers.registerModifier(new SREModifier(StupidExpress.id("paranoid"),
            new Color(180, 160, 220).getRGB(), null, null, false, false)).setDefaultEnableChance(1000).setDefaultMax(1);
    public static void init() {
        SPLIT_PERSONALITY.setDefaultMax(SREConfig.instance().splitPersonalityMax);
        SPLIT_PERSONALITY.civilianOnly = true;
        VIGOROUS.civilianOnly = true;
        assignModifierComponents();
        pro.fazeclan.river.stupid_express.modifier.magnate.MagnatePassiveIncomeHandler.init();
        pro.fazeclan.river.stupid_express.modifier.cursed.CursedHandler.init();
        pro.fazeclan.river.stupid_express.modifier.knight.KnightHandler.init();
        pro.fazeclan.river.stupid_express.modifier.split_personality.SplitPersonalityHandler.init();
        pro.fazeclan.river.stupid_express.modifier.paranoid.ParanoidHandler.init();
        CollisionRules.cantCollide.add(CollisionRules.cacheable(p -> {
            WorldModifierComponent modifiers = CollisionRuntimeCache.getWorldModifiers(p);
            return modifiers != null && modifiers.isModifier(p.getUUID(), FEATHER);
        }));
    }
    public static void assignModifierComponents() {
        ModifierRemoved.EVENT.register((player, modifier) -> {
            if (modifier.equals(SPLIT_PERSONALITY)) {
                var a = SplitPersonalityComponent.KEY.getNullable(player);
                if (a != null) { a.init(); }
                var b = SkinSplitPersonalityComponent.KEY.getNullable(player);
                if (b != null) { b.clear(); }
            }
        });
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!modifier.equals(BLACK_WHITE)) { return; }
            MonokumaPlayerComponent.KEY.get(player).init();
        });
        ModifierAssigned.EVENT.register(((player, modifier) -> {
            if (!modifier.equals(LOVERS)) { return; }
            if (!(player instanceof ServerPlayer lover)) { return; }
            var level = lover.serverLevel();
            ServerPlayer loverTwo = null;
            var arrs = new ArrayList<>(level.players());
            Collections.shuffle(arrs);
            WorldModifierComponent modifierCca = WorldModifierComponent.KEY.get(level);
            var loverComponentOne = LoversComponent.KEY.get(lover);
            if (loverComponentOne.isLover()) { return; }
            for (var can_i_love : arrs) {
                if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(can_i_love)) {
                    var can_i_love_role = RoleUtils.getPlayerRole(can_i_love);
                    if (can_i_love_role == null || LOVERS.cannotBeAppliedTo.contains(can_i_love_role)) { continue; }
                    var candidateLoverComp = LoversComponent.KEY.get(can_i_love);
                    if (candidateLoverComp != null && candidateLoverComp.isLover()) { continue; }
                    if (modifierCca.isModifier(can_i_love, SEModifiers.LOVERS)) { continue; }
                    if (!lover.equals(can_i_love)) {
                        loverTwo = can_i_love;
                        break;
                    }
                }
            }
            if (loverTwo == null) {
                WorldModifierComponent.KEY.get(player.level()).removeModifier(player.getUUID(), modifier);
                StupidExpress.LOGGER.info("{} couldn't find it's lover, remove it's modifier.", player.getScoreboardName());
                return;
            }
            loverComponentOne.setLover(loverTwo.getUUID());
            loverComponentOne.sync();
            var loverComponentTwo = LoversComponent.KEY.get(loverTwo);
            loverComponentTwo.setLover(lover.getUUID());
            loverComponentTwo.sync();
            var worldModifierComponent = WorldModifierComponent.KEY.get(level);
            worldModifierComponent.addModifier(loverTwo.getUUID(), LOVERS);
        }));
        ModifierAssigned.EVENT.register(((player, modifier) -> {
            if (!modifier.equals(SPLIT_PERSONALITY)) { return; }
            if (!(player instanceof ServerPlayer person)) { return; }
            var level = person.serverLevel();
            var existingComp = SplitPersonalityComponent.KEY.getNullable(person);
            if (existingComp != null && existingComp.getMainPersonality() != null
                    && existingComp.getSecondPersonality() != null) {
                return;
            }
            var worldModifierComponent = WorldModifierComponent.KEY.get(level);
            var gameComponent = SREGameWorldComponent.KEY.get(level);
            var fatherRole = gameComponent.getRole(player);
            int fatherRoleType = 0;
            if (fatherRole != null) {
                if (fatherRole.isInnocent()) {
                    fatherRoleType = 0;
                } else if (fatherRole.isNeutralForKiller() && fatherRole.isNeutrals()) {
                    fatherRoleType = 3;
                } else if (SREGameWorldComponent.isKillerTeamRoleStatic(fatherRole)) {
                    fatherRoleType = 2;
                } else { fatherRoleType = 1; }
            }
            ServerPlayer secondPersonality = null;
            var arrs = new ArrayList<>(level.players());
            Collections.shuffle(arrs);
            for (var candidate : arrs) {
                if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(candidate)) {
                    if (!person.equals(candidate) && !worldModifierComponent.isModifier(candidate, SPLIT_PERSONALITY)) {
                        if (gameComponent != null) {
                            var role = gameComponent.getRole(candidate);
                            if (role != null) {
                                if (fatherRoleType == 0) {
                                    if (role.isInnocent() && !role.isVigilanteTeam()) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                } else if (fatherRoleType == 1) {
                                    if ((!role.isInnocent() && !role.canUseKiller())
                                            || (role.isNeutrals()) && !role.isNeutralForKiller()) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                } else if (fatherRoleType == 3) {
                                    if ((role.isNeutrals() && role.isNeutralForKiller())) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                } else {
                                    if (!role.isInnocent() && role.canUseKiller() && !role.isNeutrals()) {
                                        secondPersonality = candidate;
                                        break;
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (secondPersonality == null) {
                worldModifierComponent.removeModifier(player.getUUID(), modifier);
                StupidExpress.LOGGER.info("{} couldn't find it's split personality, remove it's modifier.",
                        player.getScoreboardName());
                return;
            }
            worldModifierComponent.addModifier(secondPersonality.getUUID(), SPLIT_PERSONALITY);
            var componentOne = SplitPersonalityComponent.KEY.get(person);
            componentOne.setMainPersonality(person.getUUID());
            componentOne.setSecondPersonality(secondPersonality.getUUID());
            componentOne.setCurrentActivePerson(person.getUUID());
            componentOne.setMainPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentOne.setSecondPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentOne.sync();
            var componentTwo = SplitPersonalityComponent.KEY.get(secondPersonality);
            componentTwo.setMainPersonality(person.getUUID());
            componentTwo.setSecondPersonality(secondPersonality.getUUID());
            componentTwo.setMainPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentTwo.setSecondPersonalityChoice(SplitPersonalityComponent.ChoiceType.SACRIFICE);
            componentTwo.setCurrentActivePerson(person.getUUID());
            componentTwo.sync();
            final var skinSplitPersonalityComponent = SkinSplitPersonalityComponent.KEY.get(secondPersonality);
            skinSplitPersonalityComponent.setSkinToAppearAs(player.getUUID());
            skinSplitPersonalityComponent.sync();
        }));
        ModifierAssigned.EVENT.register(((player, modifier) -> {
            if (player == null) {
                return;
            }
            var worldModifierComponent = WorldModifierComponent.KEY.get(player.level());
            if (modifier.equals(TINY)) {
                if (worldModifierComponent.isModifier(player.getUUID(), TALL)) {
                    worldModifierComponent.removeModifier(player.getUUID(), TALL);
                    player.getAttribute(Attributes.SCALE).removeModifier(TALL_MODIFIER);
                }
                if (worldModifierComponent.isModifier(player.getUUID(), TraitorAndModifiers.DWARF)) {
                    worldModifierComponent.removeModifier(player.getUUID(), TraitorAndModifiers.DWARF);
                    player.getAttribute(Attributes.SCALE).removeModifier(TraitorAndModifiers.DWARF_MODIFIER);
                }
                player.getAttribute(Attributes.SCALE).removeModifier(TINY_MODIFIER);
            }
            if (modifier.equals(TALL)) {
                if (worldModifierComponent.isModifier(player.getUUID(), TINY)) {
                    worldModifierComponent.removeModifier(player.getUUID(), TINY);
                    player.getAttribute(Attributes.SCALE).removeModifier(TINY_MODIFIER);
                }
                if (worldModifierComponent.isModifier(player.getUUID(), TraitorAndModifiers.DWARF)) {
                    worldModifierComponent.removeModifier(player.getUUID(), TraitorAndModifiers.DWARF);
                    player.getAttribute(Attributes.SCALE).removeModifier(TraitorAndModifiers.DWARF_MODIFIER);
                }
                player.getAttribute(Attributes.SCALE).removeModifier(TALL_MODIFIER);
                player.getAttribute(Attributes.SCALE).addPermanentModifier(TALL_MODIFIER);
            }
            if (worldModifierComponent.isModifier(player.getUUID(), TINY)
                    && worldModifierComponent.isModifier(player.getUUID(), TALL)) {
                worldModifierComponent.removeModifier(player.getUUID(), TALL);
                player.getAttribute(Attributes.SCALE).removeModifier(TALL_MODIFIER);
            }
            if (modifier.equals(FEATHER)) {
            }
            if (modifier.equals(ALLERGIST)) {
                var allergistComponent = AllergistComponent.KEY.get(player);
                allergistComponent.setAllergist(player.getUUID());
                allergistComponent.sync();
            }
            if (modifier.equals(CURSED)) {
                var cursedComponent = pro.fazeclan.river.stupid_express.modifier.cursed.cca.CursedComponent.KEY.get(player);
                cursedComponent.setCursed(player.getUUID());
                cursedComponent.sync();
            }
            if (modifier.equals(SECRETIVE)) {
                var secretiveComponent = pro.fazeclan.river.stupid_express.modifier.secretive.cca.SecretiveComponent.KEY
                        .get(player);
                secretiveComponent.setSecretive(player.getUUID());
            }
            if (modifier.equals(KNIGHT)) {
                var knightComponent = pro.fazeclan.river.stupid_express.modifier.knight.cca.KnightComponent.KEY.get(player);
                knightComponent.setKnight(player.getUUID());
                knightComponent.sync();
            }
            if (modifier.equals(VIGOROUS)) {
                if (player instanceof ServerPlayer sp) {
                    sp.addEffect(new MobEffectInstance(ModEffects.STAMINA_BOOST, 10000000, 0, false, false, false));
                    sp.addEffect(new MobEffectInstance(ModEffects.STAMINA_RECOVERY, 10000000, 0, false, false, false));
                }
            }
            if (modifier.equals(UNYIELDING)) {
                UNYIELDING_IMMUNITY_USED.remove(player.getUUID());
                if (player instanceof ServerPlayer sp) {
                    var gameComponent = SREGameWorldComponent.KEY.get(sp.serverLevel());
                    if (gameComponent != null) {
                        var role = gameComponent.getRole(player);
                        if (role != null && role.isNeutrals()) {
                            sp.addEffect(new MobEffectInstance(ModEffects.STAMINA_BOOST, 10000000, 1, false, false, false));
                        }
                    }
                }
            }
        }));
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> {
            var refugeeC = RefugeeComponent.KEY.get(level);
            if (refugeeC != null) { refugeeC.reset(); }
            UNYIELDING_IMMUNITY_USED.clear();
        });
        OnGameEnd.EVENT.register((level, gameWorldComponent) -> {
            var refugeeC = RefugeeComponent.KEY.get(level);
            if (refugeeC != null) { refugeeC.reset(); }
            UNYIELDING_IMMUNITY_USED.clear();
        });
        ResetPlayerEvent.EVENT.register(player -> {
            var component = LoversComponent.KEY.getNullable(player);
            if (component != null) {
                component.reset();
                component.sync();
            }
            var allergistComponent = AllergistComponent.KEY.getNullable(player);
            if (allergistComponent != null) {
                allergistComponent.init();
                allergistComponent.sync();
            }
            var cursedComponent = pro.fazeclan.river.stupid_express.modifier.cursed.cca.CursedComponent.KEY.getNullable(player);
            if (cursedComponent != null) {
                cursedComponent.init();
                cursedComponent.sync();
            }
            var secretiveComponent = pro.fazeclan.river.stupid_express.modifier.secretive.cca.SecretiveComponent.KEY.getNullable(player);
            if (secretiveComponent != null) {
                secretiveComponent.reset();
            }
            var knightComponent = pro.fazeclan.river.stupid_express.modifier.knight.cca.KnightComponent.KEY.getNullable(player);
            if (knightComponent != null) {
                knightComponent.init();
                knightComponent.sync();
            }
            var splitPersonalityComponent = pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.KEY
                    .getNullable(player);
            if (splitPersonalityComponent != null) {
                splitPersonalityComponent.init();
                splitPersonalityComponent.sync();
            }
            SkinSplitPersonalityComponent skinSplitPersonalityComponent = SkinSplitPersonalityComponent.KEY.getNullable(player);
            if (skinSplitPersonalityComponent != null) {
                skinSplitPersonalityComponent.clear();
                skinSplitPersonalityComponent.sync();
            }
        });
    }
}
