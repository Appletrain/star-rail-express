// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.effects;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TimeStopFreezeRegressionTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ClassNode readClass(String internalName) throws IOException {
        try (var stream = TimeStopFreezeRegressionTest.class.getResourceAsStream("/" + internalName + ".class")) {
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

    private static List<String> fieldsInMethod(String internalName, String methodName) throws IOException {
        var node = readClass(internalName);
        List<String> fields = new ArrayList<>();
        boolean matched = false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals(methodName) && !method.name.startsWith("lambda$" + methodName + "$")) {
                continue;
            }
            matched = true;
            for (var insn : method.instructions) {
                if (insn instanceof FieldInsnNode field) {
                    fields.add(field.owner.substring(field.owner.lastIndexOf('/') + 1) + "." + field.name);
                }
            }
        }
        assertTrue(matched, "Method not found: " + internalName + "#" + methodName);
        return fields;
    }

    private static JsonObject readLangJson(String resourcePath) throws IOException {
        try (var stream = TimeStopFreezeRegressionTest.class.getResourceAsStream(resourcePath)) {
            assertNotNull(stream, "Missing lang resource: " + resourcePath);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    @Test
    void onlyClockmakerAndMaidSakuyaArePassivelyImmuneToTimeStop() {
        assertTrue(TimeStopEffect.isRoleImmuneToTimeStop(
                ResourceLocation.fromNamespaceAndPath("th_redhouse", "maid_sakuya")));
        assertTrue(TimeStopEffect.isRoleImmuneToTimeStop(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "clockmaker")));

        assertFalse(TimeStopEffect.isRoleImmuneToTimeStop(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "jojo")),
                "Jotaro (JOJO) must NOT move during another player's time stop");
        assertFalse(TimeStopEffect.isRoleImmuneToTimeStop(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "dio")),
                "DIO must NOT move during another player's time stop");
        assertFalse(TimeStopEffect.isRoleImmuneToTimeStop(
                ResourceLocation.fromNamespaceAndPath("trainmurdermystery", "civilian")));
        assertFalse(TimeStopEffect.isRoleImmuneToTimeStop((ResourceLocation) null));
    }

    @Test
    void timeStopLifecycleGuardsAgainstPrematureClearReentryAndPacketOrderingRace() throws IOException {
        String effectClass = "org/agmas/noellesroles/content/effects/TimeStopEffect";

        var removeCalls = callsInMethod(effectClass, "removeAttributeModifiers");
        assertFalse(removeCalls.contains("List.clear"),
                "removeAttributeModifiers must not clear global canMovePlayers when an individual player loses TIME_STOP");
        assertFalse(removeCalls.contains("Map.clear"),
                "removeAttributeModifiers must not clear global clientPositions when an individual player loses TIME_STOP");

        var tryTriggerFields = fieldsInMethod(effectClass, "tryTriggerStart");
        assertTrue(tryTriggerFields.contains("TimeStopEffect.freezeTime"),
                "tryTriggerStart must guard against re-entry while freezeTime > 0");

        var triggerCalls = callsInMethod(effectClass, "triggerStart");
        int sendIdx = triggerCalls.lastIndexOf("ServerPlayNetworking.send");
        int addEffectIdx = triggerCalls.lastIndexOf("ServerPlayer.addEffect");
        assertTrue(sendIdx >= 0 && addEffectIdx >= 0 && sendIdx < addEffectIdx,
                "triggerStart must send CanMoveInTimeStopS2CPacket before applying TIME_STOP effect");
        assertTrue(triggerCalls.contains("TimeStopEffect.isRoleImmuneToTimeStop"),
                "triggerStart must delegate passive immunity checks to isRoleImmuneToTimeStop");

        var triggerFields = fieldsInMethod(effectClass, "triggerStart");
        assertFalse(triggerFields.contains("ModRoles.JOJO"),
                "triggerStart must not hardcode ModRoles.JOJO into canMovePlayers");
        assertFalse(triggerFields.contains("ModRoles.DIO"),
                "triggerStart must not hardcode ModRoles.DIO into canMovePlayers");

        var finishCalls = callsInMethod(effectClass, "finishTimeStop");
        assertTrue(finishCalls.contains("CanMoveInTimeStopS2CPacket.<init>"),
                "finishTimeStop must broadcast an empty CanMoveInTimeStopS2CPacket to clear stale client whitelists");
        assertTrue(finishCalls.contains("ServerTickRateManager.setFrozen"),
                "finishTimeStop must unfreeze ServerTickRateManager");

        var forceStopCalls = callsInMethod(effectClass, "forceStop");
        assertTrue(forceStopCalls.contains("CanMoveInTimeStopS2CPacket.<init>"),
                "forceStop must broadcast an empty CanMoveInTimeStopS2CPacket");
        assertTrue(forceStopCalls.contains("ServerTickRateManager.setFrozen"),
                "forceStop must unfreeze ServerTickRateManager");
    }

    @Test
    void serverAndClientFreezeGuardsCoverMovementPacketsDioTickInputAndLazySnapshots() throws IOException {
        String netMixin = "io/wifi/starrailexpress/mixin/network/ServerPlayNetworkHandlerMixin";
        for (String method : List.of(
                "sre$guardMovement", "sre$guardDrop", "sre$guardInventory",
                "tmm$invalid", "sre$guardUse", "sre$guardInteract")) {
            var calls = callsInMethod(netMixin, method);
            assertTrue(calls.contains("RoleWorldRules.frozen"),
                    netMixin + "#" + method + " must guard against time-stop frozen players");
        }
        assertTrue(callsInMethod(netMixin, "sre$guardMovement").contains("RoleWorldRules.onFrozenMovePacket"),
                "sre$guardMovement must snap drifting frozen clients back to their server anchor");

        assertTrue(callsInMethod("org/agmas/noellesroles/game/roles/killer/dio/DIOPlayerComponent", "serverTick")
                        .contains("TimeStopEffect.isPlayerFrozen"),
                "DIOPlayerComponent.serverTick must pause while DIO is frozen by another player's time stop");

        assertTrue(callsInMethod("io/wifi/starrailexpress/client/roles/RoleClientInput", "update")
                        .contains("RoleViewRules.frozen"),
                "RoleClientInput.update must zero movement inputs when local player is time-stop frozen");

        assertTrue(callsInMethod("org/agmas/noellesroles/client/rules/SrePlayerAppearanceService", "updateFrozenPose")
                        .contains("NoellesrolesClient.captureFrozenPlayerSnapshotIfAbsent"),
                "updateFrozenPose must lazily capture snapshots for players entering client view mid-timestop");

        assertTrue(fieldsInMethod("io/wifi/starrailexpress/client/BuiltinKeyRestrictions", "timestop$shouldSuppressKey")
                        .contains("Options.keySprint"),
                "timestop$shouldSuppressKey must also suppress sprint key");
    }

    @Test
    void roleIntroTextsMatchUpdatedTimeStopImmunityRule() throws IOException {
        JsonObject zhCn = readLangJson("/assets/role_modifier_intro/lang/zh_cn.json");
        assertFalse(zhCn.get("info.screen.roleid.jojo").getAsString().contains("其他角色发动时停时，你也能行动"));
        assertFalse(zhCn.get("info.screen.roleid.maid_sakuya").getAsString().contains("期间仅自身、承太郎、钟表匠"));

        JsonObject zhTw = readLangJson("/assets/role_modifier_intro/lang/zh_tw.json");
        assertFalse(zhTw.get("info.screen.roleid.jojo").getAsString().contains("其他角色發動時停時，你也能行動"));
        assertFalse(zhTw.get("info.screen.roleid.maid_sakuya").getAsString().contains("期間僅自身、承太郎、鐘錶匠"));

        JsonObject enUs = readLangJson("/assets/role_modifier_intro/lang/en_us.json");
        assertFalse(enUs.get("info.screen.roleid.jojo").getAsString().contains("another character stops time"));
        assertFalse(enUs.get("info.screen.roleid.jojo.simple").getAsString().contains("another character"));
        assertFalse(enUs.get("info.screen.roleid.maid_sakuya").getAsString().contains("Jotaro can move during stopped time"));
        assertFalse(enUs.get("info.screen.roleid.maid_sakuya.simple").getAsString().contains("Jotaro can move during stopped time"));
    }
}
