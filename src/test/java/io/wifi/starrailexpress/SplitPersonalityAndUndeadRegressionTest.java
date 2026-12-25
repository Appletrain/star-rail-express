// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.FireVerdict;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunFireContext;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.GunKind;
import io.wifi.starrailexpress.event.ShouldGiveKillerBalance;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordHandler;
import pro.fazeclan.river.stupid_express.modifier.split_personality.SplitPersonalityHandler;
import pro.fazeclan.river.stupid_express.modifier.split_personality.SplitPersonalityHandler.PersonalityOutcome;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SplitPersonalityAndUndeadRegressionTest {

    private static ClassNode readClass(String internalName) throws IOException {
        try (var stream = SplitPersonalityAndUndeadRegressionTest.class.getResourceAsStream("/" + internalName + ".class")) {
            assertNotNull(stream, "Missing class: " + internalName);
            var node = new ClassNode();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static List<String> callsInMethod(String internalName, String methodName) throws IOException {
        var node = readClass(internalName);
        List<String> calls = new ArrayList<>();
        boolean matched = false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals(methodName) && !method.name.startsWith("lambda$" + methodName + "$")) {
                continue;
            }
            matched = true;
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        assertTrue(matched, "Method not found: " + internalName + "#" + methodName);
        return calls;
    }

    private static boolean referencesTypeInMethod(String internalName, String methodName, String targetInternalName)
            throws IOException {
        var node = readClass(internalName);
        for (MethodNode method : node.methods) {
            if (!method.name.equals(methodName) && !method.name.startsWith("lambda$" + methodName + "$")) {
                continue;
            }
            for (var insn : method.instructions) {
                if (insn instanceof TypeInsnNode typeInsn && typeInsn.desc.equals(targetInternalName)) {
                    return true;
                }
                if (insn instanceof MethodInsnNode call && call.owner.equals(targetInternalName)) {
                    return true;
                }
                if (insn instanceof FieldInsnNode field && field.owner.equals(targetInternalName)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void builtinViewRulesFrozenDoesNotHijackSplitPersonalityInputFreeze() throws IOException {
        var frozenCalls = callsInMethod("org/agmas/noellesroles/client/rules/BuiltinViewRules", "frozen");
        assertFalse(frozenCalls.contains("RoleEquipment.inputFrozen"),
                "frozen() must remain TimeStop-only so LivingEntityMotionMixin.lerpTo and audio are not frozen for SplitPersonality observers");
        assertTrue(frozenCalls.contains("BuiltinViewRules.isTimeStopped"),
                "frozen() should delegate exclusively to isTimeStopped");
    }

    @Test
    void splitPersonalitySwitchAlignsPoseSyncsImmediatelyAndResendsCameraPackets() throws IOException {
        String comp = "pro/fazeclan/river/stupid_express/modifier/split_personality/cca/SplitPersonalityComponent";
        var switchCalls = callsInMethod(comp, "switchPersonality");
        assertTrue(switchCalls.contains("SplitPersonalityComponent.sync"),
                "switchPersonality must sync immediately so both clients switch control without tick lag");

        var updateCalls = callsInMethod(comp, "updateGameModes");
        assertTrue(updateCalls.contains("ServerPlayer.teleportTo"),
                "updateGameModes must teleport new active personality to outgoing active pose and orientation");
        assertTrue(updateCalls.contains("ServerPlayer.setYHeadRot"),
                "updateGameModes must align head yaw on personality switch");
        assertTrue(updateCalls.contains("SplitPersonalityComponent.requestCameraResync"),
                "updateGameModes must schedule camera packet resync after entity tracking updates");

        var normalCalls = callsInMethod(comp, "handleNormalMode");
        assertTrue(normalCalls.contains("ClientboundSetCameraPacket.<init>"),
                "handleNormalMode must resend ClientboundSetCameraPacket during grace/periodic window");
        assertTrue(normalCalls.contains("PlayerList.getPlayer"),
                "handleNormalMode should resolve active personality via PlayerList to handle cross-level sync safely");

        var clientCalls = callsInMethod("pro/fazeclan/river/stupid_express/client/StupidExpressClient", "onInitializeClient");
        assertTrue(clientCalls.contains("SplitPersonalityComponent.getCurrentActivePerson"),
                "StupidExpressClient must track currentActivePerson rather than only mainPersonality");
        assertTrue(clientCalls.contains("Minecraft.setCameraEntity"),
                "StupidExpressClient should enforce client-side camera entity attachment when active personality is loaded");
    }

    @Test
    void splitPersonalityResolveChoicesCoversNormalForcedDisconnectAndRefugee() {
        // Normal kill: all 4 choice pairs
        var bothSacrifice = SplitPersonalityHandler.resolveChoices(
                ChoiceType.SACRIFICE, ChoiceType.SACRIFICE, false, false, false);
        assertEquals(PersonalityOutcome.SURVIVE_TEMPORARY_60S, bothSacrifice.victimOutcome());
        assertEquals(PersonalityOutcome.SURVIVE_TEMPORARY_60S, bothSacrifice.partnerOutcome());
        assertEquals("msg.stupid_express.split_personality.reviveboth", bothSacrifice.victimMessageKey());
        assertEquals("msg.stupid_express.split_personality.reviveboth", bothSacrifice.partnerMessageKey());

        var bothBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.BETRAY, ChoiceType.BETRAY, false, false, false);
        assertEquals(PersonalityOutcome.DIE, bothBetray.victimOutcome());
        assertEquals(PersonalityOutcome.DIE, bothBetray.partnerOutcome());
        assertEquals("msg.stupid_express.split_personality.liebothdie", bothBetray.victimMessageKey());
        assertEquals(ChatFormatting.RED, bothBetray.partnerMessageColor());

        var victimBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.BETRAY, ChoiceType.SACRIFICE, false, false, false);
        assertEquals(PersonalityOutcome.SURVIVE_PERMANENT, victimBetray.victimOutcome());
        assertEquals(PersonalityOutcome.DIE, victimBetray.partnerOutcome());
        assertEquals("msg.stupid_express.split_personality.revive", victimBetray.victimMessageKey());
        assertEquals("msg.stupid_express.split_personality.donatedied", victimBetray.partnerMessageKey());

        var partnerBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.SACRIFICE, ChoiceType.BETRAY, false, false, false);
        assertEquals(PersonalityOutcome.DIE, partnerBetray.victimOutcome());
        assertEquals(PersonalityOutcome.SURVIVE_PERMANENT, partnerBetray.partnerOutcome());
        assertEquals("msg.stupid_express.split_personality.donatedied", partnerBetray.victimMessageKey());
        assertEquals("msg.stupid_express.split_personality.revive", partnerBetray.partnerMessageKey());

        // Forced kill: victim stays dead, partner follows the same choice semantics
        var forcedPartnerBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.SACRIFICE, ChoiceType.BETRAY, false, false, true);
        assertEquals(PersonalityOutcome.DIE, forcedPartnerBetray.victimOutcome());
        assertEquals(PersonalityOutcome.SURVIVE_PERMANENT, forcedPartnerBetray.partnerOutcome());

        var forcedBothSacrifice = SplitPersonalityHandler.resolveChoices(
                ChoiceType.SACRIFICE, ChoiceType.SACRIFICE, false, false, true);
        assertEquals(PersonalityOutcome.DIE, forcedBothSacrifice.victimOutcome());
        assertEquals(PersonalityOutcome.SURVIVE_TEMPORARY_60S, forcedBothSacrifice.partnerOutcome());
        assertNull(forcedBothSacrifice.victimMessageKey());
        assertEquals("msg.stupid_express.split_personality.reviveboth", forcedBothSacrifice.partnerMessageKey());

        var forcedVictimBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.BETRAY, ChoiceType.SACRIFICE, false, false, true);
        assertEquals(PersonalityOutcome.DIE, forcedVictimBetray.victimOutcome());
        assertEquals(PersonalityOutcome.DIE, forcedVictimBetray.partnerOutcome());
        assertNull(forcedVictimBetray.victimMessageKey());

        var forcedBothBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.BETRAY, ChoiceType.BETRAY, false, false, true);
        assertEquals(PersonalityOutcome.DIE, forcedBothBetray.victimOutcome());
        assertEquals(PersonalityOutcome.DIE, forcedBothBetray.partnerOutcome());

        // Disconnect overrides disconnected victim to SACRIFICE consistently for both sides
        var disconnectPartnerBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.BETRAY, ChoiceType.BETRAY, true, false, true);
        assertEquals(PersonalityOutcome.DIE, disconnectPartnerBetray.victimOutcome());
        assertEquals(PersonalityOutcome.SURVIVE_PERMANENT, disconnectPartnerBetray.partnerOutcome());

        var disconnectPartnerSacrifice = SplitPersonalityHandler.resolveChoices(
                ChoiceType.BETRAY, ChoiceType.SACRIFICE, true, false, true);
        assertEquals(PersonalityOutcome.DIE, disconnectPartnerSacrifice.victimOutcome());
        assertEquals(PersonalityOutcome.SURVIVE_TEMPORARY_60S, disconnectPartnerSacrifice.partnerOutcome());

        // Refugee moment: neither personality revives
        var refugeeBothSacrifice = SplitPersonalityHandler.resolveChoices(
                ChoiceType.SACRIFICE, ChoiceType.SACRIFICE, false, true, false);
        assertEquals(PersonalityOutcome.DIE, refugeeBothSacrifice.victimOutcome());
        assertEquals(PersonalityOutcome.DIE, refugeeBothSacrifice.partnerOutcome());
        var refugeePartnerBetray = SplitPersonalityHandler.resolveChoices(
                ChoiceType.SACRIFICE, ChoiceType.BETRAY, false, true, false);
        assertEquals(PersonalityOutcome.DIE, refugeePartnerBetray.victimOutcome());
        assertEquals(PersonalityOutcome.DIE, refugeePartnerBetray.partnerOutcome());
    }

    @Test
    void splitPersonalityDeathSeparationUsesLateAfterShieldPhaseFallbackAndGuards60sRevival() throws IOException {
        String handler = "pro/fazeclan/river/stupid_express/modifier/split_personality/SplitPersonalityHandler";
        var initCalls = callsInMethod(handler, "init");
        assertTrue(initCalls.contains("Event.addPhaseOrdering"),
                "SplitPersonalityHandler must order itself after default AfterShieldAllowPlayerDeathWithKiller listeners");
        assertTrue(referencesTypeInMethod(handler, "init",
                        "io/wifi/starrailexpress/event/AfterShieldAllowPlayerDeathWithKiller"),
                "SplitPersonalityHandler must hook AfterShieldAllowPlayerDeathWithKiller so shields and other roles run first");
        assertFalse(referencesTypeInMethod(handler, "init",
                        "io/wifi/starrailexpress/event/AllowPlayerDeath"),
                "SplitPersonalityHandler must not pre-empt shields/roles on AllowPlayerDeath");

        var resolveCalls = callsInMethod(handler, "resolveDeathSeparation");
        assertTrue(resolveCalls.contains("GameUtils.forceKillPlayer"),
                "Partner death during split separation must use forceKillPlayer so shields cannot leave a sacrificing partner alive");
        assertTrue(resolveCalls.contains("SplitPersonalityHandler.rollbackDefibrillatorIfTriggered"),
                "Cancelling death via SplitPersonality must roll back premature Defibrillator death/penalty state");
        assertTrue(resolveCalls.contains("SplitPersonalityHandler.ensureSpectatorVictimCanFinalizeDeath"),
                "Observer victim dying must switch out of spectator before returning true so GameMode.killPlayer runs OnPlayerDeath");

        var reviveCalls = callsInMethod(handler, "separateAndRevive");
        assertTrue(reviveCalls.contains("ServerPlayer.setGameMode"),
                "Every surviving personality (victim or partner) must explicitly switch to ADVENTURE");
        assertTrue(reviveCalls.contains("ServerPlayer.setCamera"),
                "Every surviving personality must explicitly reset server camera to self");
        assertTrue(reviveCalls.contains("SRERoleDataPlayerComponent.flushDirtySlots"),
                "Double-sacrifice 60s revival must flush sparse slot state immediately before sending SplitBackCamera");
        assertTrue(reviveCalls.contains("SplitPersonalityComponent.setCurrentActivePerson"),
                "Double-sacrifice 60s revival must make each surviving personality active for itself");

        var skinCalls = callsInMethod(handler, "clearOwnedSplitSkin");
        assertTrue(skinCalls.contains("SkinSplitPersonalityComponent.getSkinToAppearAs"),
                "Skin cleanup must verify partner ownership before clearing SkinSplitPersonalityComponent");

        var eventCalls = callsInMethod("pro/fazeclan/river/stupid_express/StupidEventRegister", "registerInitEvents");
        assertTrue(eventCalls.contains("SplitPersonalityHandler.onPostDeathFallback"),
                "OnPlayerDeath must invoke SplitPersonalityHandler.onPostDeathFallback for forceKillPlayer deaths");

        var tickCalls = callsInMethod(
                "pro/fazeclan/river/stupid_express/modifier/split_personality/cca/SplitPersonalityComponent", "serverTick");
        assertTrue(tickCalls.contains("GameUtils.forceKillPlayer"),
                "60s temporary revival expiry must use forceKillPlayer");
        assertTrue(tickCalls.contains("SplitPersonalityHandler.resetSplitComponent"),
                "60s temporary revival expiry must fully reset modifier and sparse slots");

        var inputFrozenCalls = callsInMethod("org/agmas/noellesroles/rules/BuiltinWorldRules", "activate");
        assertTrue(inputFrozenCalls.contains("SplitPersonalityComponent.getTemporaryRevivalStartTick"),
                "INPUT_FROZEN must exclude 60s temporary revival so former observer can move and act");

        var drawCalls = callsInMethod("org/agmas/noellesroles/client/rules/SrePlayerAppearanceService", "drawPlayer");
        assertTrue(drawCalls.contains("SplitPersonalityComponent.getTemporaryRevivalStartTick"),
                "drawPlayer must not hide former observer during 60s temporary revival");

        var handCalls = callsInMethod("org/agmas/noellesroles/client/rules/SrePlayerAppearanceService", "handSkin");
        assertTrue(handCalls.contains("SplitPersonalityComponent.getTemporaryRevivalStartTick"),
                "handSkin must exclude 60s temporary revival");

        var nameCalls = callsInMethod("org/agmas/noellesroles/client/rules/BuiltinViewRules", "hideName");
        assertTrue(nameCalls.contains("SplitPersonalityComponent.getTemporaryRevivalStartTick"),
                "hideName must exclude 60s temporary revival");
    }

    @Test
    void undeadLordPaysOnlyOnSuccessfulConversionNotOnInfectionHit() throws IOException {
        String comp = "org/agmas/noellesroles/game/roles/killer/undead_lord/UndeadLordPlayerComponent";
        var addInfectionCalls = callsInMethod(comp, "addInfection");
        assertFalse(addInfectionCalls.contains("SREPlayerShopComponent.award"),
                "addInfection must not award coins on mere touch or bone staff hit");
        assertFalse(addInfectionCalls.contains("SREPlayerShopComponent.addToBalance"),
                "addInfection must not award legacy coins on hit");

        var convertCalls = callsInMethod(comp, "convertToUndead");
        assertTrue(convertCalls.contains("UndeadLordPlayerComponent.spawnUndeadAt"));
        assertTrue(convertCalls.contains("UndeadLordPlayerComponent.awardConversionReward"));
        assertTrue(convertCalls.indexOf("UndeadLordPlayerComponent.spawnUndeadAt")
                        < convertCalls.indexOf("UndeadLordPlayerComponent.awardConversionReward"),
                "Conversion reward must only be issued after spawnUndeadAt succeeds");

        var rewardCalls = callsInMethod(comp, "awardConversionReward");
        assertTrue(rewardCalls.contains("GameConstants.getMoneyPerKill"));
        assertTrue(rewardCalls.contains("SREPlayerShopComponent.award"));

        // Verify Scheme A handler suppresses default kill bounty for UNDEAD_INFECTION to avoid double-paying
        // and prevent paying when undead cap is already full.
        var initCalls = callsInMethod("org/agmas/noellesroles/game/roles/killer/undead_lord/UndeadLordHandler", "init");
        assertTrue(initCalls.contains("Event.register"));
        UndeadLordHandler.init();
        assertEquals(TrueFalseResult.FALSE,
                ShouldGiveKillerBalance.EVENT.invoker().shouldGiveKillerBalance(
                        null, null, ResourceLocation.fromNamespaceAndPath("noellesroles", "undead_infection")),
                "Default kill bounty must be suppressed for UNDEAD_INFECTION so only successful conversions pay");
        assertEquals(TrueFalseResult.PASS,
                ShouldGiveKillerBalance.EVENT.invoker().shouldGiveKillerBalance(
                        null, null, ResourceLocation.fromNamespaceAndPath("starrailexpress", "knife_stab")),
                "Other death reasons must remain unaffected");
    }

    @Test
    void innocentUndeadShotWaivesCooldownWhilePreservingDurabilityConsumption() throws IOException {
        var ctx = new GunFireContext(null, null, null, null, null, null, null, 0L, GunKind.REVOLVER, 0.0);
        var waived = FireVerdict.Proceed.defaults(null).withCooldownMultiplier(0.0f);
        assertEquals(0.0f, waived.cooldownMultiplier());
        assertTrue(waived.consumeAmmoOrDurability(),
                "Cooldown waiver must keep consumeAmmoOrDurability=true so durability/ammo is still consumed");
        var shot = new ServerWeaponPipeline.Shot(ctx, waived);
        assertEquals(0, shot.cooldown(200), "Zero cooldown multiplier must resolve to 0 cooldown ticks");

        var hooks = callsInMethod("org/agmas/noellesroles/BuiltinCombatHooks", "install");
        assertTrue(hooks.contains("Event.register"));
        var gunFireCalls = callsInMethod("org/agmas/noellesroles/BuiltinCombatHooks", "gunFire");
        assertTrue(gunFireCalls.contains("UndeadEntity.shouldWaiveGunCooldown"));
        assertTrue(gunFireCalls.contains("WeaponCombatEvents$FireVerdict$Proceed.withCooldownMultiplier"));

        var hitEntityCalls = callsInMethod("org/agmas/noellesroles/BuiltinCombatHooks", "hitEntity");
        assertTrue(hitEntityCalls.contains("WeaponRaycastUtils.hasWeaponLineOfSight"),
                "UndeadEntity hitEntity check must use WeaponRaycastUtils.hasWeaponLineOfSight for consistency with pipeline");
    }

    @ParameterizedTest
    @CsvSource({
            "io/wifi/starrailexpress/content/item/RevolverItem, getGunTarget",
            "io/wifi/starrailexpress/content/item/StandardRevolverItem, getGunTarget",
            "org/agmas/noellesroles/content/item/PatrollerRevolverItem, getGunTarget",
            "org/agmas/noellesroles/content/item/SheriffRevolverItem, getGunTarget",
            "org/agmas/noellesroles/content/item/OnceRevolverItem, getGunTarget",
            "io/wifi/starrailexpress/content/item/SniperRifleItem, getGunTarget",
            "org/agmas/noellesroles/content/item/BanditRevolverItem, getGunTarget",
            "org/agmas/noellesroles/content/item/ZeroOneFiveGunItem, getGunTarget"
    })
    void gunsCanTargetUndeadEntities(String internalName, String methodName) throws IOException {
        assertTrue(referencesTypeInMethod(internalName, methodName,
                        "org/agmas/noellesroles/content/entity/UndeadEntity"),
                internalName + "#" + methodName + " must include UndeadEntity targeting");
    }

    @ParameterizedTest
    @CsvSource({
            "org/agmas/noellesroles/content/item/OnceRevolverItem, handleClientUse",
            "io/wifi/starrailexpress/content/item/SniperRifleItem, shoot",
            "org/agmas/noellesroles/content/item/ZeroOneFiveGunItem, handleClientUse"
    })
    void clientPreCooldownGunsRespectUndeadCooldownWaiver(String internalName, String methodName) throws IOException {
        var calls = callsInMethod(internalName, methodName);
        assertTrue(calls.contains("UndeadEntity.shouldWaiveGunCooldown"),
                internalName + "#" + methodName + " must skip client pre-cooldown when innocent shoots UndeadEntity");
    }
}
