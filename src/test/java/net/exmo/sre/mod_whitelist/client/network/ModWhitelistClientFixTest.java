// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.client.network;

import net.exmo.sre.mod_whitelist.common.ModInfo;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModWhitelistClientFixTest {

    @Test
    void generateModInfoListSkipsAllHashingWhenIncludeHashesIsFalse() {
        List<String> modIds = List.of(
                "starrailexpress",
                "noellesroles",
                "stupid_express",
                "harpymodloader",
                "fabric-api"
        );
        AtomicInteger resolverCalls = new AtomicInteger();
        List<ModInfo> result = ModWhitelistClientNetworkHandler.generateModInfoList(
                false, modIds, id -> {
                    resolverCalls.incrementAndGet();
                    return "hash-" + id;
                });

        assertEquals(0, resolverCalls.get(), "Hash resolver must not be called when includeHashes is false");
        assertEquals(modIds.size(), result.size());
        for (ModInfo info : result) {
            assertEquals("excluded", info.sha256());
        }
    }

    @Test
    void generateModInfoListComputesHashesWhenIncludeHashesIsTrue() {
        List<String> modIds = List.of("starrailexpress", "fabric-api");
        AtomicInteger resolverCalls = new AtomicInteger();
        List<ModInfo> result = ModWhitelistClientNetworkHandler.generateModInfoList(
                true, modIds, id -> {
                    resolverCalls.incrementAndGet();
                    return "hash-" + id;
                });

        assertEquals(2, resolverCalls.get());
        assertEquals("hash-starrailexpress", result.get(0).sha256());
        assertEquals("hash-fabric-api", result.get(1).sha256());
    }

    @Test
    void sendModWhitelistPayloadDoesNotDoubleSendSecondaryPackPayloadsAndJarAuthWarmsUp() throws IOException {
        List<String> calledFromSend = new ArrayList<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(
                "net/exmo/sre/mod_whitelist/client/network/ModWhitelistClientNetworkHandler.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("sendModWhitelistPayload") && !name.startsWith("lambda$sendModWhitelistPayload$")) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            calledFromSend.add(mName);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertFalse(calledFromSend.contains("sendResourcePackWhitelistPayload"),
                "sendModWhitelistPayload must not redundantly send ResourcePackWhitelistPayload");
        assertFalse(calledFromSend.contains("sendShaderPackWhitelistPayload"),
                "sendModWhitelistPayload must not redundantly send ShaderPackWhitelistPayload");

        List<String> jarAuthRegisterCalls = new ArrayList<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(
                "net/exmo/sre/mod_whitelist/client/network/JarAuthClientHandler.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("register")) { return null; }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            jarAuthRegisterCalls.add(owner + "#" + mName);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(jarAuthRegisterCalls.contains("net/exmo/sre/mod_whitelist/common/auth/JarAuthCore#warmUpAsync"),
                "JarAuthClientHandler.register() must warm up JarAuthCore asynchronously on client startup");
    }
}
