package io.wifi.starrailexpress.register;

import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlayerConnectionHooksTest {

    @Test
    void disconnectForceKillOnlyAppliesDuringActiveStatus() {
        assertTrue(PlayerConnectionHooks.shouldForceKillOnDisconnect(GameStatus.ACTIVE));
        assertFalse(PlayerConnectionHooks.shouldForceKillOnDisconnect(GameStatus.INACTIVE));
        assertFalse(PlayerConnectionHooks.shouldForceKillOnDisconnect(GameStatus.STARTING));
        assertFalse(PlayerConnectionHooks.shouldForceKillOnDisconnect(GameStatus.INITIATING));
        assertFalse(PlayerConnectionHooks.shouldForceKillOnDisconnect(GameStatus.STOPPING));
        assertFalse(PlayerConnectionHooks.shouldForceKillOnDisconnect(null));
    }

    @Test
    void disconnectRoundHookGatesKillOnGameStatusInsteadOfIsRunning() throws IOException {
        ClassNode owner = new ClassNode();
        try (var stream = PlayerConnectionHooks.class.getResourceAsStream("PlayerConnectionHooks.class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(owner, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        List<String> disconnectCalls = new ArrayList<>();
        for (var method : owner.methods) {
            if (!method.name.startsWith("lambda$register$")) continue;
            List<String> calls = new ArrayList<>();
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
            if (calls.contains("GameUtils.forceKillPlayer")) {
                disconnectCalls.addAll(calls);
            }
        }
        assertFalse(disconnectCalls.isEmpty(), "Expected disconnect round lambda calling GameUtils.forceKillPlayer");
        assertTrue(disconnectCalls.contains("SREGameWorldComponent.getGameStatus"),
                "Disconnect hook must inspect GameStatus directly: " + disconnectCalls);
        assertTrue(disconnectCalls.contains("PlayerConnectionHooks.shouldForceKillOnDisconnect"),
                "Disconnect hook must gate forceKillPlayer through shouldForceKillOnDisconnect: " + disconnectCalls);
        assertFalse(disconnectCalls.contains("SREGameWorldComponent.isRunning"),
                "Disconnect hook must not treat STOPPING/INITIATING as active via isRunning(): " + disconnectCalls);
    }
}
