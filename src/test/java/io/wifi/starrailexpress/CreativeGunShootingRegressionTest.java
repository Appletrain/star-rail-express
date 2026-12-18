// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import io.wifi.starrailexpress.game.GameUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CreativeGunShootingRegressionTest {

    private static final String GAME_UTILS = "io/wifi/starrailexpress/game/GameUtils";
    private static final String PLAYER_DESC = "(Lnet/minecraft/world/entity/player/Player;)Z";

    private record MethodCall(String owner, String name, String desc) {}

    private static List<MethodCall> collectCalls(String internalClassName, String targetMethodName) throws IOException {
        List<MethodCall> calls = new ArrayList<>();
        boolean[] found = {false};
        try (var in = CreativeGunShootingRegressionTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!targetMethodName.equals(name) || (access & Opcodes.ACC_BRIDGE) != 0) {
                        return null;
                    }
                    found[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String callName, String callDesc, boolean isInterface) {
                            calls.add(new MethodCall(owner, callName, callDesc));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(found[0], "Method not found: " + internalClassName + "#" + targetMethodName);
        return calls;
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "PuppeteerBodyEntity", "MorphlingKnifeDummyEntity", "PigeonEntity", "TripwireTrapEntity", "UndeadEntity"
    })
    void specialTargetsShareTheCreativeShooterGuard(String target) throws IOException {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var stream = getClass().getResourceAsStream("/org/agmas/noellesroles/BuiltinCombatHooks.class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG);
        }
        var method = node.methods.stream().filter(m -> m.name.equals("hitEntity")).findFirst().orElseThrow();
        boolean guard = false;
        for (var op : method.instructions) {
            if (op instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals(GAME_UTILS)
                    && call.name.equals("isPlayerAliveAndSurvivalOrCreative")) guard = true;
            if (op instanceof org.objectweb.asm.tree.TypeInsnNode check && check.getOpcode() == Opcodes.INSTANCEOF
                    && check.desc.equals("org/agmas/noellesroles/content/entity/" + target)) {
                assertTrue(guard, target);
                return;
            }
        }
        fail("Missing special target " + target);
    }

    @Test
    void helperRejectsNullAndPreservesAliveSpectatorChecks() throws IOException {
        assertFalse(GameUtils.isPlayerAliveAndSurvivalOrCreative(null));

        List<MethodCall> calls = collectCalls(GAME_UTILS, "isPlayerAliveAndSurvivalOrCreative");
        assertTrue(calls.contains(new MethodCall(GAME_UTILS, "isPlayerAliveAndSurvival", PLAYER_DESC)),
                "Helper must delegate to GameUtils.isPlayerAliveAndSurvival");
        assertTrue(calls.contains(new MethodCall(GAME_UTILS, "isPlayerSpectator", PLAYER_DESC)),
                "Helper must exclude spectators (including rest-area wrapped spectators)");
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("isCreative") && c.desc().equals("()Z")),
                "Helper must allow creative players");
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("isAlive") && c.desc().equals("()Z")),
                "Helper must still require creative players to be alive");
    }

    @ParameterizedTest
    @CsvSource({
            "io/wifi/starrailexpress/network/original/GunShootPayload$Receiver, receive",
            "io/wifi/starrailexpress/network/original/SniperShootPayload$Receiver, receive",
            "org/agmas/noellesroles/packet/BanditRevolverShootPayload, extracted",
            "org/agmas/noellesroles/content/item/ZeroOneFiveShootPayload$Receiver, receive",
            "org/agmas/noellesroles/content/item/ZeroOneFiveGunItem, isShooterAllowed",
            "org/agmas/noellesroles/game/roles/innocence/fool/FoolExecutionerGunShootC2SPacket$Receiver, receive",
            "org/agmas/noellesroles/content/item/TrapperNetGunItem, use",
            "org/agmas/noellesroles/BuiltinCombatHooks, hitEntity"
    })
    void gunShooterGuardsAllowCreativeMode(String internalClassName, String methodName) throws IOException {
        List<MethodCall> calls = collectCalls(internalClassName, methodName);
        assertTrue(calls.contains(new MethodCall(GAME_UTILS, "isPlayerAliveAndSurvivalOrCreative", PLAYER_DESC)),
                internalClassName + "#" + methodName + " must allow alive creative shooters");
        assertFalse(calls.contains(new MethodCall(GAME_UTILS, "isPlayerAliveAndSurvival", PLAYER_DESC)),
                internalClassName + "#" + methodName + " must not reject creative shooters via isPlayerAliveAndSurvival");
    }

    @ParameterizedTest
    @CsvSource({
            "io/wifi/starrailexpress/network/original/GunShootPayload$Receiver, receive",
            "io/wifi/starrailexpress/network/original/SniperShootPayload$Receiver, receive",
            "org/agmas/noellesroles/packet/BanditRevolverShootPayload, extracted",
            "org/agmas/noellesroles/game/roles/innocence/fool/FoolExecutionerGunShootC2SPacket$Receiver, receive"
    })
    void existingCreativeConvenienceGuardsArePreserved(String internalClassName, String methodName) throws IOException {
        List<MethodCall> calls = collectCalls(internalClassName, methodName);
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("isCreative") && c.desc().equals("()Z")),
                internalClassName + "#" + methodName + " should preserve existing !isCreative() branches");
    }
}
