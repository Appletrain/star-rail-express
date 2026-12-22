// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import org.agmas.noellesroles.content.entity.ThrowingKnifeEntity;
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

class BugfixRegressionContractTest {

    private record Call(String owner, String name, String desc) {}

    private static List<Call> collectCalls(String internalClassName, String methodName) throws IOException {
        List<Call> calls = new ArrayList<>();
        boolean[] found = {false};
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!methodName.equals(name) || (access & Opcodes.ACC_BRIDGE) != 0) {
                        return null;
                    }
                    found[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String callName, String callDesc, boolean isInterface) {
                            calls.add(new Call(owner, callName, callDesc));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(found[0], "Method not found: " + internalClassName + "#" + methodName);
        return calls;
    }

    @Test
    void doorKeyNormalizationStripsRuntimePrefixesWithoutBreakingColons() {
        assertEquals("", DoorBlockEntity.normalizeKeyName(null));
        assertEquals("", DoorBlockEntity.normalizeKeyName(""));
        assertEquals("", DoorBlockEntity.normalizeKeyName("locked:"));
        assertEquals("Room 101", DoorBlockEntity.normalizeKeyName("locked:alarmed:reinforced:Room 101"));
        assertEquals("Room 101", DoorBlockEntity.normalizeKeyName("reinforced:locked:Room 101"));
        assertEquals("cabin:2A", DoorBlockEntity.normalizeKeyName("locked:cabin:2A"));
    }

    @Test
    void statefulMapResetSyncsDoorsAndButtonsToClients() throws IOException {
        List<Call> calls = collectCalls(
                "io/wifi/starrailexpress/game/ChunkSectionPaletteResetEngine",
                "resetStatefulPointInLoadedChunk");
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("resetForNewRound")),
                "Door/button reset must invoke DoorBlockEntity#resetForNewRound");
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("sync") && c.desc().equals("()V")),
                "Door/button reset must sync BlockEntity changes to clients");
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("syncBlockEvent") && c.desc().equals("(II)V")),
                "Door reset must send door close block event so client AnimationState resets");
    }

    @Test
    void projectileUtilMixinPreservesExactHitPositionAndCurrentAim() throws IOException {
        List<Call> entityHitCalls = collectCalls(
                "io/wifi/starrailexpress/mixin/entity/ProjectileUtilMixin",
                "onGetEntityHitResult");
        assertTrue(entityHitCalls.stream().anyMatch(c ->
                        c.owner().equals("net/minecraft/world/phys/EntityHitResult")
                                && c.name().equals("<init>")
                                && c.desc().equals("(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)V")),
                "ProjectileUtilMixin must construct EntityHitResult with exact hit position");
        assertFalse(entityHitCalls.stream().anyMatch(c ->
                        c.owner().equals("net/minecraft/world/phys/EntityHitResult")
                                && c.name().equals("<init>")
                                && c.desc().equals("(Lnet/minecraft/world/entity/Entity;)V")),
                "ProjectileUtilMixin must not discard hit position via 1-arg EntityHitResult constructor");

        List<Call> viewVecCalls = collectCalls(
                "io/wifi/starrailexpress/mixin/entity/ProjectileUtilMixin",
                "sre$useCurrentViewVector");
        assertTrue(viewVecCalls.stream().anyMatch(c -> c.name().equals("call")),
                "ProjectileUtilMixin must wrap Entity.getViewVector inside getHitResultOnViewVector");
    }

    @Test
    void throwingKnifeOverridesFindHitEntityWithTightMargin() throws IOException {
        assertTrue(ThrowingKnifeEntity.HIT_MARGIN > 0.0F && ThrowingKnifeEntity.HIT_MARGIN <= 0.12F,
                "ThrowingKnifeEntity.HIT_MARGIN should stay tight to avoid inflated arrow ghost hits");
        List<Call> calls = collectCalls(
                "org/agmas/noellesroles/content/entity/ThrowingKnifeEntity",
                "findHitEntity");
        assertTrue(calls.stream().anyMatch(c ->
                        c.owner().equals("net/minecraft/world/entity/projectile/ProjectileUtil")
                                && c.name().equals("getEntityHitResult")
                                && c.desc().endsWith("F)Lnet/minecraft/world/phys/EntityHitResult;")),
                "ThrowingKnifeEntity#findHitEntity must call 7-arg ProjectileUtil.getEntityHitResult with custom margin");
    }

    @ParameterizedTest
    @CsvSource({
            "io/wifi/starrailexpress/network/original/GunShootPayload$Receiver, receive",
            "org/agmas/noellesroles/packet/BanditRevolverShootPayload, extracted",
            "io/wifi/starrailexpress/network/original/SniperShootPayload$Receiver, receive",
            "org/agmas/noellesroles/game/roles/innocence/fool/FoolExecutionerGunShootC2SPacket$Receiver, receive",
            "org/agmas/noellesroles/content/item/ZeroOneFiveShootPayload$Receiver, receive"
    })
    void gunPayloadsUseSharedWeaponLineOfSightInsteadOfVanillaEyeOnlyCheck(String cls, String method) throws IOException {
        List<Call> calls = collectCalls(cls, method);
        assertTrue(calls.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/util/WeaponRaycastUtils")
                                && c.name().equals("hasWeaponLineOfSight")),
                cls + "#" + method + " must validate line of sight via WeaponRaycastUtils.hasWeaponLineOfSight");
        assertFalse(calls.stream().anyMatch(c -> c.name().equals("hasLineOfSight")),
                cls + "#" + method + " must not use vanilla eye-only/128m-capped LivingEntity.hasLineOfSight");
    }

    @Test
    void candleBearerResonateSoundUsesRegistryHolderAtRecipientCoordinates() throws IOException {
        List<Call> calls = collectCalls(
                "org/agmas/noellesroles/game/roles/neutral/candlebearer/CandleBearerPlayerComponent",
                "broadcastCandleResonateSound");
        assertTrue(calls.stream().anyMatch(c -> c.name().equals("wrapAsHolder")),
                "CandleBearer resonate sound must use BuiltInRegistries.SOUND_EVENT.wrapAsHolder");
        assertFalse(calls.stream().anyMatch(c -> c.owner().equals("net/minecraft/core/Holder") && c.name().equals("direct")),
                "CandleBearer resonate sound must not construct unregistered Holder.direct");
        assertFalse(calls.stream().anyMatch(c -> c.name().equals("isSpectator")),
                "CandleBearer resonate sound should be audible to spectators as well");
    }

    @Test
    void fakeBodyRendererDoesNotGateOnInsaneKillerRole() throws IOException {
        List<Call> calls = collectCalls(
                "org/agmas/noellesroles/client/rules/SrePlayerAppearanceService",
                "drawFakeBody");
        assertTrue(calls.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/cca/SREGameWorldComponent")
                                && c.name().equals("isRunning")),
                "Fake body renderer must gate on SREGameWorldComponent#isRunning");
        assertFalse(calls.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/cca/SREGameWorldComponent")
                                && c.name().equals("isRole")),
                "Fake body renderer must not gate on client-side isRole(INSANE_KILLER) so Concussion and hidden-role fake bodies render");
    }

    @Test
    void neutralEndChecksRunBeforeCuckooCanCommitAnEnding() throws IOException {
        var loop = collectCalls("io/wifi/starrailexpress/game/modes/SREMurderGameMode", "tickServerGameLoop")
                .stream().map(Call::name).toList();
        int claim = loop.indexOf("choose");
        assertTrue(loop.indexOf("allowGameEnd") >= 0 && loop.indexOf("allowGameEnd") < claim);
        assertTrue(claim < loop.indexOf("submit"));
        assertTrue(collectCalls("io/wifi/starrailexpress/game/EndEvaluation", "submit").stream()
                .anyMatch(call -> call.name().equals("requestEnd")));
        assertFalse(loop.contains("setRoundEndData") || loop.contains("stopGame") || loop.contains("checkCuckooVictory"));
        var registration = collectCalls("org/agmas/noellesroles/CustomWinnerClass", "registerCustomWinners");
        assertTrue(registration.stream().anyMatch(call -> call.name().equals("registerClaim")));
    }

    @Test
    void rejectedMountDoesNotSpendTheSummon() throws IOException {
        for (String type : List.of("Rainbow", "SuperPig", "Canyuesa")) {
            var use = collectCalls("org/agmas/noellesroles/content/item/" + type + "HorseshoeItem", "use")
                    .stream().map(Call::name).toList();
            int spawn = use.indexOf("addFreshEntity");
            int fail = use.indexOf("fail");
            assertTrue(spawn >= 0 && spawn < fail && fail < use.indexOf("shrink") && fail < use.indexOf("addCooldown"), type);
        }
    }

    @Test
    void fakeKnifeReleaseUsingDoesNotBroadcastStabSound() throws IOException {
        var calls = collectCalls("org/agmas/noellesroles/content/item/FakeKnifeItem", "releaseUsing");
        assertTrue(calls.isEmpty(), "FakeKnifeItem#releaseUsing must not emit stab/death sound or perform side effects");
    }

    @Test
    void utsuhoUsesDefaultKillerInstinctWithoutTeammateOnlyLocks() throws IOException {
        var ctor = collectCalls("org/agmas/noellesroles/role/touhou/roles/THUtsuhoRole", "<init>");
        assertFalse(ctor.stream().anyMatch(c -> c.name().equals("setToggledOnInstinctType")),
                "THUtsuhoRole must not restrict instinct to killer teammates only");
        var touhouInstincts = collectCalls("org/agmas/noellesroles/client/TouhouInstincts", "registerEvents");
        assertFalse(touhouInstincts.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/event/client/CommonInstinctEvents")
                                || c.name().equals("getDefaultKillerAliveInstinct")),
                "TouhouInstincts must not register REIUJI_UTSUHO teammate-only instinct overrides");
    }

    @Test
    void saltedFishRestraintsDoNotApplyTurnBan() throws IOException {
        List<String> fields = new ArrayList<>();
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/game/roles/innocence/salted_fish/SaltedFishPlayerComponent.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"applyRestraints".equals(name) && !"clearRestraints".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                            fields.add(name + ":" + fieldName);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertFalse(fields.stream().anyMatch(f -> f.endsWith(":TURN_BANED")),
                "SaltedFish must not apply or strip TURN_BANED so the player can rotate camera while lying down");
    }

    @Test
    void veteranShopUsesSaberAndCleanerShopIncludesGrenade() throws IOException {
        try (var vetIn = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("data/noellesroles/sre_roles/veteran.json");
             var cleanIn = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("data/noellesroles/sre_roles/cleaner.json")) {
            assertNotNull(vetIn, "Missing veteran.json");
            assertNotNull(cleanIn, "Missing cleaner.json");
            String vetJson = new String(vetIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            String cleanJson = new String(cleanIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(vetJson.contains("\"noellesroles:sp_knife\""), "Veteran shop catalog must sell noellesroles:sp_knife");
            assertFalse(vetJson.contains("\"trainmurdermystery:knife\""), "Veteran shop catalog must not sell plain knife");
            assertTrue(cleanJson.contains("\"trainmurdermystery:grenade\"") && cleanJson.contains("500"),
                    "Cleaner shop catalog must include 500-coin grenade");
        }
    }

    @Test
    void grenadeCooldownConvertsSecondsToTicksAndTooltipsMatchActualDefaults() throws IOException {
        boolean[] sawMul20 = {false};
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/content/item/GrenadeItem.class")) {
            assertNotNull(in, "Missing GrenadeItem.class");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"addGrenadeCooldown".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        boolean saw20;

                        @Override
                        public void visitIntInsn(int opcode, int operand) {
                            if (opcode == Opcodes.BIPUSH && operand == 20) {
                                saw20 = true;
                            }
                        }

                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.IMUL && saw20) {
                                sawMul20[0] = true;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(sawMul20[0], "GrenadeItem#addGrenadeCooldown must multiply grenadeCooldown seconds by 20 ticks");

        try (var zhIn = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("assets/starrailexpress/lang/zh_cn.json")) {
            assertNotNull(zhIn, "Missing starrailexpress zh_cn.json");
            String zh = new String(zhIn.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(zh.contains("购买冷却30秒，投掷后有5分钟使用冷却"), "Grenade tooltip must match 30s shop / 5m use cooldown");
            assertTrue(zh.contains("默认3分钟个人冷却（部分职业不同）"), "Blackout tooltip must match 3m default personal cooldown");
            assertTrue(zh.contains("默认4分35秒冷却（部分职业不同，如仇杀客1分30秒）"), "Psycho tooltip must match 4m35s default / role overrides");
        }
    }
}
