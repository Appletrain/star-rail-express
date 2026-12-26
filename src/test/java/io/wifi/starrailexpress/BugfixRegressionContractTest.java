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
            assertTrue(zh.contains("购买和投掷冷却均为30秒"), "Grenade tooltip must cover both cooldowns");
            assertTrue(zh.contains("默认3分钟个人冷却，触发后其他杀手熄灯冷却变为70秒（部分职业不同）"),
                    "Blackout tooltip must match 3m personal and 70s shared cooldown");
            assertTrue(zh.contains("默认冷却3分50秒，未在冷却的其他杀手自动进入15秒冷却（部分职业不同）"),
                    "Psycho tooltip must match 3m50s default and 15s shared cooldown");
        }
    }

    @Test
    void defaultShopCooldownsAndMigrationsMatchCurrentBalance() throws IOException {
        var configNode = new org.objectweb.asm.tree.ClassNode();
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/SREConfig.class")) {
            assertNotNull(in, "Missing SREConfig.class");
            new ClassReader(in).accept(configNode, 0);
        }
        var ctor = configNode.methods.stream()
                .filter(m -> "<init>".equals(m.name) && "()V".equals(m.desc))
                .findFirst()
                .orElseThrow();
        var intDefaults = new java.util.HashMap<String, Integer>();
        org.objectweb.asm.tree.AbstractInsnNode prev = null;
        for (var insn : ctor.instructions) {
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                    && field.getOpcode() == Opcodes.PUTFIELD
                    && "io/wifi/starrailexpress/SREConfig".equals(field.owner)
                    && "I".equals(field.desc)
                    && prev instanceof org.objectweb.asm.tree.IntInsnNode intInsn
                    && (intInsn.getOpcode() == Opcodes.BIPUSH || intInsn.getOpcode() == Opcodes.SIPUSH)) {
                intDefaults.put(field.name, intInsn.operand);
            }
            if (insn.getOpcode() != -1) prev = insn;
        }
        assertEquals(230, intDefaults.get("psychoModeCooldown"), "psychoModeCooldown default must be 230s (3m50s)");
        assertEquals(15, intDefaults.get("psychoGlobalCooldown"), "psychoGlobalCooldown default must be 15s");
        assertEquals(180, intDefaults.get("blackoutCooldown"), "blackoutCooldown default must be 180s");
        assertEquals(70, intDefaults.get("blackoutCooldownGlobal"), "blackoutCooldownGlobal default must be 70s");
        assertEquals(30, intDefaults.get("grenadePurchaseCooldown"), "grenadePurchaseCooldown default must be 30s");
        assertEquals(30, intDefaults.get("grenadeCooldown"), "grenadeCooldown default must be 30s");

        assertTrue(configNode.fields.stream().anyMatch(f -> "migratedCooldownDefaultsV2".equals(f.name) && "Z".equals(f.desc)),
                "SREConfig must declare migratedCooldownDefaultsV2");
        var migrate = configNode.methods.stream()
                .filter(m -> "applyMigrations".equals(m.name))
                .findFirst()
                .orElseThrow();
        var migratedTargets = new java.util.HashMap<String, Integer>();
        prev = null;
        for (var insn : migrate.instructions) {
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                    && field.getOpcode() == Opcodes.PUTFIELD
                    && "io/wifi/starrailexpress/SREConfig".equals(field.owner)
                    && "I".equals(field.desc)
                    && prev instanceof org.objectweb.asm.tree.IntInsnNode intInsn
                    && (intInsn.getOpcode() == Opcodes.BIPUSH || intInsn.getOpcode() == Opcodes.SIPUSH)) {
                migratedTargets.put(field.name, intInsn.operand);
            }
            if (insn.getOpcode() != -1) prev = insn;
        }
        assertEquals(230, migratedTargets.get("psychoModeCooldown"));
        assertEquals(15, migratedTargets.get("psychoGlobalCooldown"));
        assertEquals(70, migratedTargets.get("blackoutCooldownGlobal"));
        assertEquals(30, migratedTargets.get("grenadeCooldown"));

        var psychoTimeCalls = collectCalls("io/wifi/starrailexpress/cca/SREPlayerShopComponent", "usePsychoMode_time");
        assertTrue(psychoTimeCalls.stream().anyMatch(c -> "addGlobalPsychoCooldown".equals(c.name())),
                "usePsychoMode_time must trigger addGlobalPsychoCooldown");

        var configSetCalls = collectCalls("io/wifi/starrailexpress/content/command/ConfigCommand", "changeConfigEntry");
        assertTrue(configSetCalls.stream().anyMatch(c -> "initConstants".equals(c.name())),
                "ConfigCommand#changeConfigEntry must refresh GameConstants.ITEM_COOLDOWNS");
    }

    @Test
    void chatReplayDefaultsAndMigrationEnableBothChatFeeds() throws IOException {
        var configNode = new org.objectweb.asm.tree.ClassNode();
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/SREConfig.class")) {
            assertNotNull(in, "Missing SREConfig.class");
            new ClassReader(in).accept(configNode, 0);
        }
        assertTrue(configNode.fields.stream().anyMatch(f -> "migratedChatReplayDefaults".equals(f.name) && "Z".equals(f.desc)),
                "SREConfig must declare migratedChatReplayDefaults");

        var ctor = configNode.methods.stream()
                .filter(m -> "<init>".equals(m.name) && "()V".equals(m.desc))
                .findFirst()
                .orElseThrow();
        var boolDefaults = new java.util.HashMap<String, Integer>();
        org.objectweb.asm.tree.AbstractInsnNode prev = null;
        for (var insn : ctor.instructions) {
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                    && field.getOpcode() == Opcodes.PUTFIELD
                    && "io/wifi/starrailexpress/SREConfig".equals(field.owner)
                    && "Z".equals(field.desc)
                    && prev != null
                    && (prev.getOpcode() == Opcodes.ICONST_0 || prev.getOpcode() == Opcodes.ICONST_1)) {
                boolDefaults.put(field.name, prev.getOpcode() == Opcodes.ICONST_1 ? 1 : 0);
            }
            if (insn.getOpcode() != -1) prev = insn;
        }
        assertEquals(1, boolDefaults.get("sendChatReplayOnGameEnd"), "sendChatReplayOnGameEnd must default to true");
        assertEquals(1, boolDefaults.get("sendSpectatorReplayEventsToChat"),
                "sendSpectatorReplayEventsToChat must default to true");

        var migrate = configNode.methods.stream()
                .filter(m -> "applyMigrations".equals(m.name))
                .findFirst()
                .orElseThrow();
        var migratedBoolTargets = new java.util.HashMap<String, Integer>();
        boolean readsMigrationFlag = false;
        prev = null;
        for (var insn : migrate.instructions) {
            if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field
                    && "io/wifi/starrailexpress/SREConfig".equals(field.owner)
                    && "Z".equals(field.desc)) {
                if (field.getOpcode() == Opcodes.GETFIELD && "migratedChatReplayDefaults".equals(field.name)) {
                    readsMigrationFlag = true;
                } else if (field.getOpcode() == Opcodes.PUTFIELD
                        && prev != null
                        && (prev.getOpcode() == Opcodes.ICONST_0 || prev.getOpcode() == Opcodes.ICONST_1)) {
                    migratedBoolTargets.put(field.name, prev.getOpcode() == Opcodes.ICONST_1 ? 1 : 0);
                }
            }
            if (insn.getOpcode() != -1) prev = insn;
        }
        assertTrue(readsMigrationFlag, "applyMigrations must guard chat replay migration with migratedChatReplayDefaults");
        assertEquals(1, migratedBoolTargets.get("sendChatReplayOnGameEnd"));
        assertEquals(1, migratedBoolTargets.get("sendSpectatorReplayEventsToChat"));
        assertEquals(1, migratedBoolTargets.get("migratedChatReplayDefaults"));
    }

    @Test
    void recorderUsesOneSecondCooldownAndNoAttemptedLock() throws IOException {
        assertEquals(20, org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent.GUESS_COOLDOWN_TICKS);
        var addGuessCalls = collectCalls(
                "org/agmas/noellesroles/game/roles/neutral/recorder/RecorderPlayerComponent", "addGuess");
        assertFalse(addGuessCalls.stream().anyMatch(c -> "getPlayerCount".equals(c.name())),
                "RecorderPlayerComponent#addGuess must use fixed 1s cooldown instead of player-count scaling");
        var historyNode = new org.objectweb.asm.tree.ClassNode();
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/game/roles/neutral/recorder/RecorderPlayerComponent$GuessHistory.class")) {
            assertNotNull(in, "Missing GuessHistory.class");
            new ClassReader(in).accept(historyNode, 0);
        }
        assertFalse(historyNode.fields.stream().anyMatch(f -> "attempted".equals(f.name)),
                "GuessHistory must not lock wrongly-guessed targets in an attempted set");
    }

    @Test
    void convertedTeammateInstinctGivesKillerVisionAndMutualRedOutline() throws IOException {
        var civilian = new io.wifi.starrailexpress.api.NormalRole(
                net.minecraft.resources.ResourceLocation.parse("starrailexpress:test_civ"),
                0x00FF00, true, false, io.wifi.starrailexpress.api.SRERole.MoodType.REAL, 200, false);
        assertFalse(org.agmas.noellesroles.client.utils.InstinctManager.shouldUseDefaultKillerInstinct(true, civilian));

        var convertedDisplay = new io.wifi.starrailexpress.api.NormalRole(
                net.minecraft.resources.ResourceLocation.parse("starrailexpress:test_civ"),
                0x00FF00, false, false, io.wifi.starrailexpress.api.SRERole.MoodType.FAKE, Integer.MAX_VALUE, false);
        convertedDisplay.setNeutralForKiller(true);
        convertedDisplay.setCanUseInstinctAndNightVision(true);
        assertTrue(org.agmas.noellesroles.client.utils.InstinctManager.shouldUseDefaultKillerInstinct(true, convertedDisplay));
        assertFalse(org.agmas.noellesroles.client.utils.InstinctManager.shouldUseDefaultKillerInstinct(false, convertedDisplay));

        var commonCalls = collectCalls(
                "org/agmas/noellesroles/client/utils/InstinctManager", "getCommonAliveInstinct");
        assertTrue(commonCalls.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/cca/SREGameWorldComponent")
                                && "getDisplayRole".equals(c.name())),
                "InstinctManager#getCommonAliveInstinct must inspect getDisplayRole for converted players");
        assertTrue(commonCalls.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/cca/SREGameWorldComponent")
                                && "isConverted".equals(c.name())),
                "InstinctManager#getCommonAliveInstinct must check isConverted for converted players");

        var killerCalls = collectCalls(
                "org/agmas/noellesroles/client/utils/InstinctManager", "getDefaultKillerAliveInstinct");
        assertTrue(killerCalls.stream().anyMatch(c ->
                        c.owner().equals("io/wifi/starrailexpress/cca/SREGameWorldComponent")
                                && "isConverted".equals(c.name())),
                "InstinctManager#getDefaultKillerAliveInstinct must highlight converted teammates in red");

        var registerNode = new org.objectweb.asm.tree.ClassNode();
        try (var in = BugfixRegressionContractTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/client/RoleInstinctRegister.class")) {
            assertNotNull(in, "Missing RoleInstinctRegister.class");
            new ClassReader(in).accept(registerNode, 0);
        }
        assertFalse(registerNode.methods.stream().anyMatch(m -> "isKillerTeam".equals(m.name)),
                "RoleInstinctRegister target-hide rules must use SREGameWorldComponent#isKillerTeam(Player) instead of role-only helper");
    }

    @Test
    void looseEndPublicFixedSkinSyncsIndependentlyOfRoleVisibility() throws IOException {
        var looseEnd = new io.wifi.starrailexpress.api.NormalRole(
                net.minecraft.resources.ResourceLocation.parse("starrailexpress:loose_end"),
                0x9F0000, false, false, io.wifi.starrailexpress.api.SRERole.MoodType.NONE, -1, false);
        var superLooseEnd = new io.wifi.starrailexpress.api.NormalRole(
                net.minecraft.resources.ResourceLocation.parse("xiao_hei_hand:super_loose_end"),
                0xFF77AA, false, false, io.wifi.starrailexpress.api.SRERole.MoodType.NONE, -1, true);
        var civilian = new io.wifi.starrailexpress.api.NormalRole(
                net.minecraft.resources.ResourceLocation.parse("starrailexpress:test_civ"),
                0x36E51B, true, false, io.wifi.starrailexpress.api.SRERole.MoodType.REAL, 200, false);
        var customNormalSkinRole = new io.wifi.starrailexpress.api.NormalRole(
                net.minecraft.resources.ResourceLocation.parse("starrailexpress:test_fixed_skin"),
                0xFFFFFF, false, false, io.wifi.starrailexpress.api.SRERole.MoodType.NONE, -1, false) {
            @Override
            public net.minecraft.resources.ResourceLocation getNormalSkin(
                    net.minecraft.world.entity.player.Player player, boolean isSlim) {
                return net.minecraft.resources.ResourceLocation.parse("starrailexpress:textures/entity/test_fixed.png");
            }
        };

        assertTrue(io.wifi.starrailexpress.api.RoleVisibilityService.isLooseEndRole(looseEnd));
        assertTrue(io.wifi.starrailexpress.api.RoleVisibilityService.isLooseEndRole(superLooseEnd));
        assertFalse(io.wifi.starrailexpress.api.RoleVisibilityService.isLooseEndRole(civilian));
        assertTrue(io.wifi.starrailexpress.api.RoleVisibilityService.hasPublicFixedSkin(looseEnd, null));
        assertTrue(io.wifi.starrailexpress.api.RoleVisibilityService.hasPublicFixedSkin(superLooseEnd, null));
        assertTrue(io.wifi.starrailexpress.api.RoleVisibilityService.hasPublicFixedSkin(customNormalSkinRole, null));
        assertFalse(io.wifi.starrailexpress.api.RoleVisibilityService.hasPublicFixedSkin(civilian, null));

        var roleCompWrite = collectCalls("io/wifi/starrailexpress/cca/SRERoleWorldComponent", "writeSyncPacket");
        assertTrue(roleCompWrite.stream().anyMatch(c -> "writePublicSkinRoles".equals(c.name())),
                "SRERoleWorldComponent#writeSyncPacket must serialize publicSkinRoles");
        var roleCompApply = collectCalls("io/wifi/starrailexpress/cca/SRERoleWorldComponent", "applyView");
        assertTrue(roleCompApply.stream().anyMatch(c -> "readPublicSkinRoles".equals(c.name())),
                "SRERoleWorldComponent#applyView must decode publicSkinRoles");

        var stupidCalls = collectCalls("pro/fazeclan/river/stupid_express/client/StupidExpressClient", "isLooseEndVisual");
        assertTrue(stupidCalls.stream().anyMatch(c -> "isPublicLooseEndVisual".equals(c.name())),
                "StupidExpressClient#isLooseEndVisual must query isPublicLooseEndVisual");
        var disguiseSyncCalls = collectCalls("org/agmas/noellesroles/client/ClientDisguiseSkinSync", "isLooseEndVisual");
        assertTrue(disguiseSyncCalls.stream().anyMatch(c -> "isPublicLooseEndVisual".equals(c.name())),
                "ClientDisguiseSkinSync#isLooseEndVisual must query isPublicLooseEndVisual");
        var disguiseInputsCalls = collectCalls("org/agmas/noellesroles/client/ClientDisguiseSkinSync", "collectInputs");
        assertTrue(disguiseInputsCalls.stream().anyMatch(c -> "getPublicSkinRole".equals(c.name())),
                "ClientDisguiseSkinSync#collectInputs must fall back to getPublicSkinRole");
        var appearanceCalls = collectCalls("org/agmas/noellesroles/client/rules/SrePlayerAppearanceService", "roleTexture");
        assertTrue(appearanceCalls.stream().anyMatch(c -> "isLooseEndVisual".equals(c.name())),
                "SrePlayerAppearanceService#roleTexture must apply loose-end skin via isLooseEndVisual");
        assertTrue(appearanceCalls.stream().anyMatch(c -> "getPublicSkinRole".equals(c.name())),
                "SrePlayerAppearanceService#roleTexture must fall back to getPublicSkinRole");
        var hatCalls = collectCalls("io/wifi/starrailexpress/hat/HatEquipmentApi", "isConcealedByFixedSkin");
        assertTrue(hatCalls.stream().anyMatch(c -> "isPublicLooseEndVisual".equals(c.name())),
                "HatEquipmentApi#isConcealedByFixedSkin must check isPublicLooseEndVisual");
        assertTrue(hatCalls.stream().anyMatch(c -> "getPublicSkinRole".equals(c.name())),
                "HatEquipmentApi#isConcealedByFixedSkin must check getPublicSkinRole");
    }

    @Test
    void elfPoisonArrowKillsInstantlyAndRestrictsNonSpecialRoles() throws IOException {
        int poisonAllowedHandlers = 0;
        int instantKillArrowHandlers = 0;
        for (int idx = 1; idx <= 8; idx++) {
            String inner = "org/agmas/noellesroles/rules/BuiltinProjectiles$" + idx;
            try (var in = BugfixRegressionContractTest.class.getClassLoader().getResourceAsStream(inner + ".class")) {
                if (in == null) break;
                var node = new org.objectweb.asm.tree.ClassNode();
                new ClassReader(in).accept(node, 0);
                for (var method : node.methods) {
                    if ("canUsePoisonArrow".equals(method.name) && "()Z".equals(method.desc)) {
                        for (var insn : method.instructions) {
                            if (insn.getOpcode() == Opcodes.ICONST_1) {
                                poisonAllowedHandlers++;
                                break;
                            }
                        }
                    }
                    if ("arrowHit".equals(method.name)) {
                        var calls = collectCalls(inner, "arrowHit");
                        assertFalse(calls.stream().anyMatch(c -> "setPoisonTicks".equals(c.name())),
                                inner + "#arrowHit must NOT inflict delayed poison ticks instead of instant kill");
                        if (calls.stream().anyMatch(c ->
                                "io/wifi/starrailexpress/game/GameUtils".equals(c.owner())
                                        && "killPlayer".equals(c.name()))) {
                            instantKillArrowHandlers++;
                        }
                    }
                }
            }
        }
        assertEquals(2, poisonAllowedHandlers,
                "Exactly two built-in projectile rules (ELF and HUNTER) must allow poison arrows");
        assertEquals(2, instantKillArrowHandlers,
                "Both ELF and HUNTER arrowHit handlers must kill directly via GameUtils#killPlayer");

        var hitCalls = collectCalls("org/agmas/noellesroles/rules/BuiltinProjectiles", "hit");
        assertTrue(hitCalls.stream().anyMatch(c -> "canUsePoisonArrow".equals(c.name())),
                "BuiltinProjectiles#hit must gate poison arrows by canUsePoisonArrow");
        assertTrue(hitCalls.stream().anyMatch(c -> "isPoisonArrow".equals(c.name())),
                "BuiltinProjectiles#hit must intercept unhandled poison arrows before vanilla handling");

        var playerAmmoCalls = collectCalls(
                "io/wifi/starrailexpress/mixin/entity/player/PlayerEntityMixin", "sre$filterRestrictedAmmo");
        assertTrue(playerAmmoCalls.stream().anyMatch(c -> "allowProjectileAmmo".equals(c.name())),
                "PlayerEntityMixin#sre$filterRestrictedAmmo must check allowProjectileAmmo");
        assertTrue(playerAmmoCalls.stream().anyMatch(c -> "findAllowedProjectileAmmo".equals(c.name())),
                "PlayerEntityMixin#sre$filterRestrictedAmmo must fall back to findAllowedProjectileAmmo");

        var useItemCalls = collectCalls(
                "io/wifi/starrailexpress/mixin/role/AcceptedItemUseMixin", "sre$use");
        assertTrue(useItemCalls.stream().anyMatch(c -> "blockRestrictedWeaponUse".equals(c.name())),
                "AcceptedItemUseMixin#sre$use must guard restricted bow/crossbow usage");
    }

    @Test
    void initiateDeathTransformBroadcastsGlobalConduitSound() throws IOException {
        String handlerClass = "pro/fazeclan/river/stupid_express/role/initiate/SEInitiateEventHandler";

        var broadcastCalls = collectCalls(handlerClass, "broadcastInitiateTransformSound");
        assertTrue(broadcastCalls.stream().anyMatch(c -> "wrapAsHolder".equals(c.name())),
                "Initiate transform sound must use BuiltInRegistries.SOUND_EVENT.wrapAsHolder");
        assertTrue(broadcastCalls.stream().anyMatch(c ->
                        "net/minecraft/network/protocol/game/ClientboundSoundPacket".equals(c.owner())
                                && "<init>".equals(c.name())),
                "Initiate transform sound must dispatch ClientboundSoundPacket per recipient");
        assertFalse(broadcastCalls.stream().anyMatch(c ->
                        "net/minecraft/core/Holder".equals(c.owner()) && "direct".equals(c.name())),
                "Initiate transform sound must not construct unregistered Holder.direct");
        assertFalse(broadcastCalls.stream().anyMatch(c -> "isSpectator".equals(c.name())),
                "Initiate transform sound must remain audible to spectators");

        for (String method : List.of(
                "handleInitiateDeadByOtherRolesPlayers",
                "handleInitiateKillInitiate",
                "handleInitiateKillWrongPlayers")) {
            var calls = collectCalls(handlerClass, method);
            assertTrue(calls.stream().anyMatch(c ->
                            handlerClass.equals(c.owner())
                                    && "broadcastInitiateTransformSound".equals(c.name())),
                    method + " must broadcast the global initiate transform sound");
            assertFalse(calls.stream().anyMatch(c -> "playSound".equals(c.name())),
                    method + " must not use positional Level#playSound with limited range");
        }
    }
}
