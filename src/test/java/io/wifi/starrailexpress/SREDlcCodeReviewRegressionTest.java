// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.wifi.starrailexpress.network.DrawingBoardPayload;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.agmas.noellesroles.packet.ChefCookC2SPacket;
import org.agmas.noellesroles.packet.CourierMailReplyC2SPacket;
import org.agmas.noellesroles.packet.CourierMailSendC2SPacket;
import org.agmas.noellesroles.packet.SupplyCrateSaveConfigC2SPacket;
import org.agmas.noellesroles.packet.TrashCanConfigC2SPacket;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SREDlcCodeReviewRegressionTest {

    @Test
    void resourceJsonsContainZeroBomAndParseCleanly() throws IOException {
        Path resRoot = Path.of("src/main/resources");
        assertTrue(Files.isDirectory(resRoot));
        assertFalse(Files.exists(resRoot.resolve("assets/wifi_rhythm")), "Dead wifi_rhythm assets must be removed");

        List<String> bomFiles = new ArrayList<>();
        try (var stream = Files.walk(resRoot)) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".json") || p.toString().endsWith(".mcmeta"))
                    .forEach(p -> {
                        try {
                            byte[] bytes = Files.readAllBytes(p);
                            if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                                    && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
                                bomFiles.add(resRoot.relativize(p).toString());
                            }
                            JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
                            assertNotNull(parsed, "Failed to parse JSON: " + p);
                        } catch (IOException e) {
                            fail(e);
                        }
                    });
        }
        assertTrue(bomFiles.isEmpty(), "Files with illegal UTF-8 BOM: " + bomFiles);
    }

    @Test
    void fabricModJsonAndMixinsSeparateServerAndClientSides() throws IOException {
        JsonObject fmj = JsonParser.parseString(Files.readString(Path.of("src/main/resources/fabric.mod.json"))).getAsJsonObject();
        var datagen = fmj.getAsJsonObject("entrypoints").getAsJsonArray("fabric-datagen");
        for (JsonElement el : datagen) {
            assertNotEquals("io.wifi.starrailexpress.datagen.TMMDatagen", el.getAsString());
        }

        JsonObject nrm = JsonParser.parseString(Files.readString(Path.of("src/main/resources/starrailexpress.mixins.json"))).getAsJsonObject();
        List<String> commonMixins = new ArrayList<>();
        nrm.getAsJsonArray("mixins").forEach(e -> commonMixins.add(e.getAsString()));
        List<String> clientMixins = new ArrayList<>();
        nrm.getAsJsonArray("client").forEach(e -> clientMixins.add(e.getAsString()));

        assertFalse(commonMixins.contains("TextureCacheAccessor"), "Client TextureCacheAccessor must not be in common mixins");
        assertFalse(commonMixins.contains("SkinManagerAccessor"), "Client SkinManagerAccessor must not be in common mixins");
        assertFalse(clientMixins.contains("TextureCacheAccessor"));
        assertFalse(clientMixins.contains("SkinManagerAccessor"));
        String aw = Files.readString(Path.of("src/main/resources/StarRailExpress.accesswidener"));
        assertTrue(aw.contains("accessible field net/minecraft/client/resources/SkinManager skinCache Lcom/google/common/cache/LoadingCache;"));
        assertFalse(commonMixins.contains("game.PelicanAliveCheckMixin"));
        String hooks = "org/agmas/noellesroles/init/events/RoleEliminationHooks";
        assertTrue(findUnguardedClientMethodsInBytecode(hooks).isEmpty());
        try (var in = getClass().getResourceAsStream("/" + hooks + ".class")) {
            assertNotNull(in);
            var constants = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
            assertTrue(constants.contains("PelicanManager"));
            assertTrue(constants.contains("IS_STASHED"));
            assertTrue(constants.contains("canDieWhileStashed"));
        }
    }

    private static List<String> findUnguardedClientMethodsInBytecode(String internalClassName) throws IOException {
        List<String> unguarded = new ArrayList<>();
        try (var in = SREDlcCodeReviewRegressionTest.class.getClassLoader().getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    boolean refsClient = descriptor.contains("Lnet/minecraft/client/")
                            || descriptor.contains("Lcom/mojang/blaze3d/")
                            || descriptor.contains("Lorg/lwjgl/")
                            || name.equals("registerFactories");
                    if (!refsClient) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        boolean hasEnvAnnotation = false;
                        @Override
                        public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                            if ("Lnet/fabricmc/api/Environment;".equals(desc)) hasEnvAnnotation = true;
                            return null;
                        }
                        @Override
                        public void visitEnd() {
                            if (!hasEnvAnnotation) unguarded.add(name + descriptor);
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return unguarded;
    }

    @Test
    void dedicatedServerClassesIsolateClientMethodDescriptors() throws Exception {
        assertTrue(findUnguardedClientMethodsInBytecode("io/wifi/starrailexpress/index/TMMParticles").isEmpty());
        assertTrue(findUnguardedClientMethodsInBytecode("io/wifi/starrailexpress/content/block/SecurityMonitorBlock").isEmpty());
        assertTrue(findUnguardedClientMethodsInBytecode("org/agmas/noellesroles/voice/VoiceEffectsOpenALPlugin").isEmpty());
        assertTrue(findUnguardedClientMethodsInBytecode("org/agmas/noellesroles/voice/VoiceExtraEffectsPlugin").isEmpty());
    }

    @Test
    void c2sPacketDecodersEnforceBoundsAndSanitizeChefDurations() {
        // 1. SupplyCrateSaveConfigC2SPacket rejects excessive size before allocation
        RegistryFriendlyByteBuf badSupplyBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
        badSupplyBuf.writeBlockPos(BlockPos.ZERO);
        badSupplyBuf.writeVarInt(100_000);
        assertThrows(DecoderException.class, () -> SupplyCrateSaveConfigC2SPacket.decode(badSupplyBuf));

        // 2. TrashCanConfigC2SPacket rejects excessive list size before OOM allocation
        FriendlyByteBuf badTrashBuf = new FriendlyByteBuf(Unpooled.buffer());
        badTrashBuf.writeBlockPos(BlockPos.ZERO);
        badTrashBuf.writeBoolean(true);
        badTrashBuf.writeVarInt(1_000_000);
        assertThrows(DecoderException.class, () -> TrashCanConfigC2SPacket.STREAM_CODEC.decode(badTrashBuf));

        // 3. DrawBoardSavePayload rejects >256 pixel payloads
        FriendlyByteBuf badBoardBuf = new FriendlyByteBuf(Unpooled.buffer());
        badBoardBuf.writeByte(0);
        badBoardBuf.writeByteArray(new byte[1024]);
        assertThrows(DecoderException.class, () -> DrawingBoardPayload.DrawBoardSavePayload.decode(badBoardBuf));

        // 4. CourierMailSendC2SPacket & Reply cap message byte arrays at 4096 bytes
        FriendlyByteBuf badMailBuf = new FriendlyByteBuf(Unpooled.buffer());
        badMailBuf.writeBoolean(true);
        badMailBuf.writeUUID(UUID.randomUUID());
        badMailBuf.writeByteArray(new byte[8192]);
        badMailBuf.writeInt(0);
        badMailBuf.writeInt(-1);
        assertThrows(DecoderException.class, () -> CourierMailSendC2SPacket.STREAM_CODEC.decode(badMailBuf));

        FriendlyByteBuf badReplyBuf = new FriendlyByteBuf(Unpooled.buffer());
        badReplyBuf.writeBoolean(true);
        badReplyBuf.writeByteArray(new byte[8192]);
        badReplyBuf.writeInt(-1);
        assertThrows(DecoderException.class, () -> CourierMailReplyC2SPacket.STREAM_CODEC.decode(badReplyBuf));

        // 5. ChefCookC2SPacket clamps durations to [0.5, 120.0] and drops negative/invalid keys
        FriendlyByteBuf chefBuf = new FriendlyByteBuf(Unpooled.buffer());
        chefBuf.writeUtf("{\"4\": -0.06, \"7\": 99999.0, \"99\": 10.0, \"1\": 15.0}");
        ChefCookC2SPacket cooked = ChefCookC2SPacket.read(chefBuf);
        assertEquals(0.5f, cooked.cookInfo().get(4), 1e-4f, "Negative duration (-1 tick infinite potion exploit) must be clamped");
        assertEquals(120.0f, cooked.cookInfo().get(7), 1e-4f, "Excessive duration/gold must be clamped to 120");
        assertFalse(cooked.cookInfo().containsKey(99), "Unknown effect key must be dropped");
        assertEquals(15.0f, cooked.cookInfo().get(1), 1e-4f);
    }

    @Test
    void psychoModuleHookEventsAndPacketVersionMatch500() throws Exception {
        assertEquals("5.0.0", io.wifi.StarRailExpressID.modPacketVersion);
        assertTrue(io.wifi.starrailexpress.event.AllowPlayerMarked.EVENT.invoker().allowMarked(null, null));
        assertTrue(io.wifi.starrailexpress.event.AllowPlayerDevoured.EVENT.invoker().allowDevoured(null, null));

        try (var in = SREDlcCodeReviewRegressionTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/cca/SREPlayerShopComponent.class")) {
            assertNotNull(in);
            List<String> calls = new ArrayList<>();
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"usePsychoMode".equals(name) || !"(Lnet/minecraft/world/entity/player/Player;DI)Z".equals(descriptor)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                            if (owner.equals("io/wifi/starrailexpress/internal/BuiltinRoleModuleHooks") || name.equals("startPsycho")) {
                                calls.add(name);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            assertEquals(List.of("startPsycho", "get", "psychoStarted"), calls);
        }
    }
}
