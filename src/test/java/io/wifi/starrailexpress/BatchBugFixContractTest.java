// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.client.SharedReloadKeySupport;
import io.wifi.starrailexpress.client.audio.PositionalStereoSoundSupport;
import io.wifi.starrailexpress.content.entity.NoteLineCodec;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.client.JebBuiltInSkins;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Contract tests covering fixes for issues #1, #3, #5, #6, #8b, #8c, and #9 in L1 star-rail-express.
 */
class BatchBugFixContractTest {

    private record MethodCall(String owner, String name, String desc) {}

    private static List<MethodCall> collectCalls(String internalClass, String targetMethod, String targetDesc) throws IOException {
        List<MethodCall> calls = new ArrayList<>();
        boolean[] found = {false};
        try (var in = BatchBugFixContractTest.class.getClassLoader().getResourceAsStream(internalClass + ".class")) {
            assertNotNull(in, "Missing class: " + internalClass);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    if (!targetMethod.equals(name) || (targetDesc != null && !targetDesc.equals(desc))) {
                        return null;
                    }
                    found[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String callName, String callDesc, boolean itf) {
                            calls.add(new MethodCall(owner, callName, callDesc));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(found[0], "Method not found: " + internalClass + "#" + targetMethod);
        return calls;
    }

    @Test
    void jebBuiltInSkinsProvideImmediateRotatingLocalSkinsWithoutNetwork() {
        JebBuiltInSkins.clear();
        List<PlayerSkin> pool = JebBuiltInSkins.getAvailableSkins();
        assertTrue(pool.size() >= 23, "Built-in JEB pool should include 18 vanilla + 5 SRE disguise skins");

        UUID player = UUID.randomUUID();
        PlayerSkin initial = JebBuiltInSkins.getOrAssign(player);
        assertNotNull(initial);
        assertNotNull(initial.texture());
        assertNull(initial.capeTexture(), "Built-in JEB skin must not carry a personal cape");
        assertTrue(JebBuiltInSkins.hasEntry(player));

        PlayerSkin rotated = JebBuiltInSkins.rotate(player, RandomSource.create(42L));
        assertNotNull(rotated);
        assertNotEquals(initial.texture(), rotated.texture(), "Rotating JEB built-in skin should switch texture");

        JebBuiltInSkins.retainOnly(Set.of());
        assertFalse(JebBuiltInSkins.hasEntry(player));
    }

    @Test
    void progressionDataManagerPlayerOverloadForwardsToServerPlayer() throws IOException {
        List<MethodCall> calls = collectCalls(
                "io/wifi/starrailexpress/progression/ProgressionDataManager",
                "onRoundQuestFinished",
                "(Lnet/minecraft/world/entity/player/Player;Ljava/lang/String;)V"
        );
        assertTrue(calls.contains(new MethodCall(
                        "io/wifi/starrailexpress/progression/ProgressionDataManager",
                        "onRoundQuestFinished",
                        "(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;)V")),
                "onRoundQuestFinished(Player, String) must forward to onRoundQuestFinished(ServerPlayer, String)");
    }

    @Test
    void positionalStereoDownmixProducesDirectMonoPcmAndClampsLegacyVolumes() {
        assertTrue(PositionalStereoSoundSupport.shouldDownmixToMono(
                ResourceLocation.fromNamespaceAndPath("wathe", "sounds/item/revolver_shoot.ogg")));
        assertTrue(PositionalStereoSoundSupport.shouldDownmixToMono(
                ResourceLocation.fromNamespaceAndPath("starrailexpress", "sounds/item/sniper_rifle_shoot.ogg")));
        assertTrue(PositionalStereoSoundSupport.shouldDownmixToMono(
                ResourceLocation.fromNamespaceAndPath("noellesroles", "sounds/party_skill.ogg")));
        assertFalse(PositionalStereoSoundSupport.shouldDownmixToMono(
                ResourceLocation.fromNamespaceAndPath("habitrain_skins", "sounds/usp_s_shoot.ogg")));

        ByteBuffer stereo = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        stereo.putShort((short) 1000).putShort((short) 3000);   // avg = 2000
        stereo.putShort((short) -4000).putShort((short) 2000);  // avg = -1000
        stereo.flip();

        ByteBuffer mono = PositionalStereoSoundSupport.downmixStereo16BitPcmToMono(stereo, false);
        assertTrue(mono.isDirect(), "OpenAL alBufferData requires a direct ByteBuffer");
        assertEquals(4, mono.remaining());
        assertEquals((short) 2000, mono.getShort());
        assertEquals((short) -1000, mono.getShort());

        ResourceLocation rev = ResourceLocation.fromNamespaceAndPath("starrailexpress", "item.revolver.shoot");
        ResourceLocation sniper = ResourceLocation.fromNamespaceAndPath("starrailexpress", "item.sniper_rifle.shoot");
        ResourceLocation party = ResourceLocation.fromNamespaceAndPath("noellesroles", "noellesroles.party_skill");
        assertEquals(PositionalStereoSoundSupport.MAX_REVOLVER_VOLUME,
                PositionalStereoSoundSupport.clampPositionalVolume(rev, 5.0F, SoundInstance.Attenuation.LINEAR, false), 1e-6F);
        assertEquals(PositionalStereoSoundSupport.MAX_SNIPER_VOLUME,
                PositionalStereoSoundSupport.clampPositionalVolume(sniper, 10.0F, SoundInstance.Attenuation.LINEAR, false), 1e-6F);
        assertEquals(PositionalStereoSoundSupport.MAX_PARTY_SKILL_VOLUME,
                PositionalStereoSoundSupport.clampPositionalVolume(party, 2.0F, SoundInstance.Attenuation.LINEAR, false), 1e-6F);
        // Non-attenuated / relative sounds remain unchanged
        assertEquals(5.0F,
                PositionalStereoSoundSupport.clampPositionalVolume(rev, 5.0F, SoundInstance.Attenuation.NONE, false), 1e-6F);
    }

    @Test
    void sharedReloadKeySupportCoordinatesAllReloadKeysAndMixinsRegistered() throws IOException {
        assertTrue(SharedReloadKeySupport.isSharedReloadKey("key.starrailexpress.sniper_reload"));
        assertTrue(SharedReloadKeySupport.isSharedReloadKey("key.qihai.reload"));
        assertTrue(SharedReloadKeySupport.isSharedReloadKey("key.habitrain_skins.pistol_reload"));
        assertTrue(SharedReloadKeySupport.areCooperatingReloadKeys(
                "key.starrailexpress.sniper_reload", "key.habitrain_skins.pistol_reload"));
        assertTrue(SharedReloadKeySupport.areCooperatingReloadKeys(
                "key.starrailexpress.sniper_reload", "key.qihai.reload"));
        assertFalse(SharedReloadKeySupport.areCooperatingReloadKeys(
                "key.starrailexpress.sniper_reload", "key.starrailexpress.sniper_reload"));

        JsonObject mixinJson = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/starrailexpress.mixins.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray clientMixins = mixinJson.getAsJsonArray("client");
        Set<String> registered = new HashSet<>();
        clientMixins.forEach(el -> registered.add(el.getAsString()));
        assertTrue(registered.contains("client.SreKeybindAdapterMixin"));
        assertTrue(registered.contains("client.PositionalStereoSoundBufferMixin"));
        assertTrue(registered.contains("client.PositionalSoundRangeMixin"));
        assertFalse(registered.contains("client.SoundBufferAccessor"));
        String aw = Files.readString(Path.of("src/main/resources/StarRailExpress.accesswidener"));
        assertTrue(aw.contains("accessible field com/mojang/blaze3d/audio/SoundBuffer data Ljava/nio/ByteBuffer;"));
        assertTrue(aw.contains("accessible field com/mojang/blaze3d/audio/SoundBuffer format Ljavax/sound/sampled/AudioFormat;"));
    }

    @Test
    void honoredNoteUsesClientTranslatableMarkersAndConsistentKKeyLang() throws IOException {
        String encoded = NoteLineCodec.translatableLine("item.noellesroles.honored_note.line1");
        Component resolved = NoteLineCodec.resolveLineComponent(encoded);
        assertInstanceOf(TranslatableContents.class, resolved.getContents());
        assertEquals("item.noellesroles.honored_note.line1", ((TranslatableContents) resolved.getContents()).getKey());

        Component plain = NoteLineCodec.resolveLineComponent("plain player note");
        assertInstanceOf(PlainTextContents.class, plain.getContents());

        List<MethodCall> useOnCalls = collectCalls(
                "org/agmas/noellesroles/game/roles/innocence/fool/HonoredNoteItem",
                "useOn",
                null
        );
        assertTrue(useOnCalls.contains(new MethodCall(
                        "io/wifi/starrailexpress/content/entity/NoteLineCodec",
                        "translatableLine",
                        "(Ljava/lang/String;)Ljava/lang/String;")),
                "HonoredNoteItem#useOn must encode translation keys via NoteLineCodec.translatableLine");
        assertFalse(useOnCalls.stream().anyMatch(c -> "getString".equals(c.name())),
                "HonoredNoteItem#useOn must not resolve Component.translatable().getString() server-side");

        for (String lang : List.of("zh_cn.json", "en_us.json", "zh_tw.json")) {
            JsonObject json = JsonParser.parseString(Files.readString(
                    Path.of("src/main/resources/assets/noellesroles/lang", lang), StandardCharsets.UTF_8)).getAsJsonObject();
            String line1 = json.get("item.noellesroles.honored_note.line1").getAsString();
            assertTrue(line1.contains("K"), lang + " honored_note.line1 must reference K key: " + line1);
            assertFalse(line1.contains("J"), lang + " honored_note.line1 must not reference outdated J key: " + line1);
        }
    }
}
