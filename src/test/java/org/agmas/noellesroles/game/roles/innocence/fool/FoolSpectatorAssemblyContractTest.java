// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoolSpectatorAssemblyContractTest {

    private static ClassNode readClass(String internalName) throws IOException {
        var node = new ClassNode();
        try (var in = FoolSpectatorAssemblyContractTest.class.getResourceAsStream("/" + internalName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalName);
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return node;
    }

    @Test
    void teleportToMeetingResetsSpectatorCameraBeforeTeleport() throws IOException {
        var node = readClass("org/agmas/noellesroles/game/roles/innocence/fool/TarotAssemblyManager");
        var method = node.methods.stream()
                .filter(m -> m.name.equals("teleportToMeeting"))
                .findFirst()
                .orElseThrow();
        List<String> calls = new ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof MethodInsnNode call) {
                calls.add(call.name);
            }
        }
        int setCameraIdx = calls.indexOf("setCamera");
        int teleportIdx = calls.indexOf("teleportTo");
        assertTrue(setCameraIdx >= 0, "teleportToMeeting must call setCamera(player): " + calls);
        assertTrue(teleportIdx > setCameraIdx,
                "teleportToMeeting must detach spectator camera before teleportTo: " + calls);
    }

    @Test
    void skillExecutionServiceReturnsRestingPlayerBeforeSpectatorBlock() throws IOException {
        var node = readClass("io/wifi/starrailexpress/api/SkillExecutionService");
        var method = node.methods.stream()
                .filter(m -> m.name.equals("execute"))
                .findFirst()
                .orElseThrow();
        List<String> eventsAndCalls = new ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof FieldInsnNode field && field.owner.endsWith("/PlayerEliminationEvents")) {
                eventsAndCalls.add("EVENT:" + field.name);
            } else if (insn instanceof MethodInsnNode call && call.name.equals("blockForSpectator")) {
                eventsAndCalls.add("CALL:" + call.name);
            }
        }
        int restingIdx = eventsAndCalls.indexOf("EVENT:IS_RESTING");
        int returnIdx = eventsAndCalls.indexOf("EVENT:RETURN_FROM_REST_FOR_SKILL");
        int blockIdx = eventsAndCalls.indexOf("CALL:blockForSpectator");
        assertTrue(restingIdx >= 0, "execute must check PlayerEliminationEvents.IS_RESTING: " + eventsAndCalls);
        assertTrue(returnIdx > restingIdx, "execute must dispatch RETURN_FROM_REST_FOR_SKILL when resting: " + eventsAndCalls);
        assertTrue(blockIdx > returnIdx, "Rest auto-return must happen before RoleSkill.blockForSpectator: " + eventsAndCalls);
    }

    @Test
    void deathPenaltySuspendsEnforcementDuringTarotMeeting() throws IOException {
        var node = readClass("org/agmas/noellesroles/component/DeathPenaltyComponent");
        var serverTick = node.methods.stream()
                .filter(m -> m.name.equals("serverTick"))
                .findFirst()
                .orElseThrow();
        boolean serverChecksTarot = false;
        for (var insn : serverTick.instructions) {
            if (insn instanceof MethodInsnNode call
                    && call.owner.endsWith("/TarotAssemblyManager")
                    && call.name.equals("isInTarotMeeting")) {
                serverChecksTarot = true;
                break;
            }
        }
        assertTrue(serverChecksTarot, "DeathPenaltyComponent.serverTick must suspend lock/pullback during Tarot meeting");

        var clientTick = node.methods.stream()
                .filter(m -> m.name.equals("clientTick"))
                .findFirst()
                .orElseThrow();
        boolean clientChecksTarot = false;
        for (var insn : clientTick.instructions) {
            if (insn instanceof MethodInsnNode call && call.name.equals("isTarotMeetingClientActive")) {
                clientChecksTarot = true;
                break;
            }
        }
        assertTrue(clientChecksTarot, "DeathPenaltyComponent.clientTick must suspend position pullback during Tarot meeting");
    }
}
