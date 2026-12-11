// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server.network;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModWhitelistAndJarAuthFixTest {

    @AfterEach
    void tearDown() {
        ModWhitelistTimeoutTracker.clearAll();
    }

    @Test
    void shouldSkipVerificationHonorsFilterSwitchAndOpExemption() {
        assertTrue(ModWhitelistServerNetworkHandler.shouldSkipVerification(false, false, false));
        assertTrue(ModWhitelistServerNetworkHandler.shouldSkipVerification(false, false, true));
        assertTrue(ModWhitelistServerNetworkHandler.shouldSkipVerification(false, true, false));
        assertTrue(ModWhitelistServerNetworkHandler.shouldSkipVerification(false, true, true));

        assertTrue(ModWhitelistServerNetworkHandler.shouldSkipVerification(true, true, true));
        assertFalse(ModWhitelistServerNetworkHandler.shouldSkipVerification(true, true, false));
        assertFalse(ModWhitelistServerNetworkHandler.shouldSkipVerification(true, false, true));
        assertFalse(ModWhitelistServerNetworkHandler.shouldSkipVerification(true, false, false));
    }

    @Test
    void timeoutTrackerUsesGenerousDefaultAndRespectsBoundsAndClear() {
        assertEquals(45_000L, ModWhitelistTimeoutTracker.DEFAULT_TIMEOUT_MS);
        assertEquals(30_000L, JarAuthServerHandler.DEFAULT_RESPONSE_TIMEOUT_MS);

        UUID id = UUID.randomUUID();
        long start = 1_000_000L;
        ModWhitelistTimeoutTracker.registerPlayer(id, start);
        assertEquals(1, ModWhitelistTimeoutTracker.getPendingCount());

        // 7.5s must no longer time out under the 45s default window
        assertTrue(ModWhitelistTimeoutTracker.collectTimedOut(start + 7_500L, ModWhitelistTimeoutTracker.DEFAULT_TIMEOUT_MS).isEmpty());
        assertTrue(ModWhitelistTimeoutTracker.collectTimedOut(start + 45_000L, ModWhitelistTimeoutTracker.DEFAULT_TIMEOUT_MS).isEmpty());
        assertEquals(List.of(id), ModWhitelistTimeoutTracker.collectTimedOut(start + 45_001L, ModWhitelistTimeoutTracker.DEFAULT_TIMEOUT_MS));

        // Values below MIN_TIMEOUT_MS clamp safely to 5s
        assertTrue(ModWhitelistTimeoutTracker.collectTimedOut(start + 4_999L, 1_000L).isEmpty());
        assertEquals(List.of(id), ModWhitelistTimeoutTracker.collectTimedOut(start + 5_001L, 1_000L));

        ModWhitelistTimeoutTracker.clearTimeout(id);
        assertEquals(0, ModWhitelistTimeoutTracker.getPendingCount());
    }

    @Test
    void serverAndCommonWhitelistClassesHaveNoClientLeaks() throws IOException {
        List<String> classes = List.of(
                "net/exmo/sre/mod_whitelist/server/network/ModWhitelistTimeoutTracker.class",
                "net/exmo/sre/mod_whitelist/server/network/ModWhitelistServerNetworkHandler.class",
                "net/exmo/sre/mod_whitelist/server/network/JarAuthServerHandler.class",
                "net/exmo/sre/mod_whitelist/common/auth/JarAuthCore.class"
        );
        for (String cls : classes) {
            List<String> leaks = new ArrayList<>();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(cls)) {
                assertNotNull(in, "Missing class " + cls);
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (owner.startsWith("net/minecraft/client/") || owner.contains("/client/")) {
                                    leaks.add(cls + "#" + name + " -> " + owner + "." + mName);
                                }
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            assertTrue(leaks.isEmpty(), "Client leak found in dedicated-server class: " + leaks);
        }
    }
}
