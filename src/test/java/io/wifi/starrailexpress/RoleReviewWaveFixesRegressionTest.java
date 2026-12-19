// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.api.OriginalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class RoleReviewWaveFixesRegressionTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void sreRoleOccupationClearMafiaCacheAndZeroChanceBehaveSafely() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test_review", "dummy_role");
        ResourceLocation occ1Id = ResourceLocation.fromNamespaceAndPath("test_review", "occ1");
        ResourceLocation occ2Id = ResourceLocation.fromNamespaceAndPath("test_review", "occ2");

        SRERole main = new OriginalRole(id, 0xFFFFFF, true, false, SRERole.MoodType.REAL, -1, false);
        SRERole occ1 = new OriginalRole(occ1Id, 0xFF0000, false, true, SRERole.MoodType.FAKE, -1, true);
        SRERole occ2 = new OriginalRole(occ2Id, 0x00FF00, true, false, SRERole.MoodType.REAL, -1, false);

        main.addOccupationRole(occ1, occ2);
        assertEquals(2, main.occupationRoles.size());
        assertDoesNotThrow(main::clearOccupationRole);
        assertTrue(main.occupationRoles.isEmpty());
        assertFalse(occ1.occupationedRoles.contains(main));
        assertFalse(occ2.occupationedRoles.contains(main));

        try {
            main.setMafiaTeam(true);
            main.setMafiaTeam(true);
            long count = TMMRoles.CACHE.MAFIA_ROLES.stream().filter(r -> r == main).count();
            assertEquals(1, count, "setMafiaTeam(true) must deduplicate MAFIA_ROLES cache");
            main.setMafiaTeam(false);
            assertFalse(TMMRoles.CACHE.MAFIA_ROLES.contains(main), "setMafiaTeam(false) must remove from MAFIA_ROLES");
        } finally {
            TMMRoles.CACHE.MAFIA_ROLES.remove(main);
        }

        main.spawnInfo.maxSpawn = 1;
        main.spawnInfo.enableChance = 0;
        for (int i = 0; i < 50; i++) {
            assertEquals(0, main.getRoundMaxCount(null, null, List.of(), "test"),
                    "chance == 0 must never spawn a role");
        }
    }

    @Test
    void roleSkillUnregisterPurgesSkillRegistryAndAbilityBoundsAreClamped() throws Exception {
        ResourceLocation roleId = ResourceLocation.fromNamespaceAndPath("test_review", "skill_role");
        ResourceLocation skillId = ResourceLocation.fromNamespaceAndPath("test_review", "skill_action");
        RoleSkill.Definition def = RoleSkill.skill(skillId, "skill.test_review.action", ctx -> true)
                .charges(3)
                .cooldownTicks(40)
                .build();

        try {
            RoleSkill.register(roleId, def);
            assertTrue(RoleSkill.getSkillEntry(skillId).isPresent());
            assertTrue(RoleSkill.unregister(roleId));
            assertTrue(RoleSkill.getSkillEntry(skillId).isEmpty(), "unregister must purge SKILL_REGISTRY entries");
            assertFalse(RoleSkill.isRegistered(roleId));
        } finally {
            RoleSkill.unregister(roleId);
        }

        // Verify SREAbilityPlayerComponent fixes in bytecode (without booting CCA ComponentRegistry)
        AtomicBoolean addChargesUsesMathMin = new AtomicBoolean(false);
        AtomicBoolean getSelectedUsesFloorMod = new AtomicBoolean(false);
        AtomicBoolean mirrorUsesFloorMod = new AtomicBoolean(false);
        AtomicBoolean readNbtClearsTargetUuid = new AtomicBoolean(false);
        AtomicBoolean serverTickChecksRunning = new AtomicBoolean(false);

        try (InputStream in = RoleReviewWaveFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/cca/SREAbilityPlayerComponent.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        boolean pushedNull = false;

                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.ACONST_NULL) {
                                pushedNull = true;
                            } else {
                                if (opcode != Opcodes.ALOAD) {
                                    pushedNull = false;
                                }
                            }
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if ("readFromSyncNbt".equals(name) && opcode == Opcodes.PUTFIELD
                                    && "targetUUID".equals(fName) && pushedNull) {
                                readNbtClearsTargetUuid.set(true);
                            }
                            pushedNull = false;
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            pushedNull = false;
                            if ("addSkillCharges".equals(name) && "java/lang/Math".equals(owner) && "min".equals(mName)) {
                                addChargesUsesMathMin.set(true);
                            }
                            if ("getSelectedSkillState".equals(name) && "java/lang/Math".equals(owner) && "floorMod".equals(mName)) {
                                getSelectedUsesFloorMod.set(true);
                            }
                            if ("mirrorSelectedSkill".equals(name) && "java/lang/Math".equals(owner) && "floorMod".equals(mName)) {
                                mirrorUsesFloorMod.set(true);
                            }
                            if ("serverTick".equals(name) && "isRunning".equals(mName)) {
                                serverTickChecksRunning.set(true);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(addChargesUsesMathMin.get(), "addSkillCharges must clamp against maxCharges via Math.min");
        assertTrue(getSelectedUsesFloorMod.get(), "getSelectedSkillState must clamp selectedSkill via Math.floorMod");
        assertTrue(mirrorUsesFloorMod.get(), "mirrorSelectedSkill must clamp selectedSkill via Math.floorMod");
        assertTrue(readNbtClearsTargetUuid.get(), "readFromSyncNbt must reset targetUUID = null when absent");
        assertTrue(serverTickChecksRunning.get(), "serverTick must check gameWorld.isRunning()");
    }

    @Test
    void bloodTrackWetDistanceDoesNotMultiplyByTwenty() throws IOException {
        AtomicBoolean sawField = new AtomicBoolean(false);
        AtomicBoolean sawMul = new AtomicBoolean(false);
        try (InputStream in = RoleReviewWaveFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/game/GameConstants.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    if (!"getBloodTrackWetDistance".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if ("bloodTrackWetDistance".equals(fName)) {
                                sawField.set(true);
                            }
                        }

                        @Override
                        public void visitInsn(int opcode) {
                            if (opcode == Opcodes.IMUL) {
                                sawMul.set(true);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(sawField.get(), "getBloodTrackWetDistance must read SREConfig.bloodTrackWetDistance");
        assertFalse(sawMul.get(), "getBloodTrackWetDistance must not multiply block distance by 20 ticks");
    }

    @Test
    void allWave1AndWave2KeysExistCleanlyAcrossCoreLangFiles() throws IOException {
        List<String> expectedKeys = List.of(
                // Wave 1: 11 skill keys
                "skill.noellesroles.infected.infect",
                "skill.noellesroles.pelican.eat",
                "skill.noellesroles.pelican.release",
                "skill.noellesroles.builder.ability",
                "skill.noellesroles.builder.toggle_mode",
                "skill.noellesroles.mortician_bodymaker.ability",
                "skill.noellesroles.mortician_bodymaker.toggle_mode",
                "skill.noellesroles.trapper.ability",
                "skill.noellesroles.trapper.toggle_mode",
                "skill.noellesroles.imitator.ability",
                "skill.noellesroles.imitator.toggle_slot",
                // Wave 2: 27 new message/item/potion keys
                "message.noellesroles.fool.meeting_already_active",
                "item.noellesroles.honored_note.line1",
                "item.noellesroles.honored_note.line2",
                "item.noellesroles.honored_note.line3",
                "item.noellesroles.honored_note.line4",
                "message.noellesroles.diviner.time_minutes_seconds",
                "message.noellesroles.diviner.time_seconds",
                "message.noellesroles.boxer.death_type.knife",
                "message.noellesroles.boxer.death_type.blunt",
                "message.noellesroles.boxer.death_type.gunshot",
                "message.noellesroles.boxer.death_type.poison",
                "message.noellesroles.boxer.death_type.fall",
                "message.noellesroles.boxer.death_type.fire",
                "message.noellesroles.boxer.death_type.explosion",
                "message.noellesroles.boxer.death_type.projectile",
                "message.noellesroles.boxer.death_type.unknown",
                "potion.noellesroles.unknown",
                "message.noellesroles.ma_chen_xu.echo.no_safe_spot",
                "message.noellesroles.imitator.copy_mode_switch_cd",
                "message.noellesroles.imitator.copy_mode_switch_ready",
                "message.noellesroles.imitator.slot_switch_temp_cd",
                "message.noellesroles.imitator.slot_none",
                "message.noellesroles.imitator.slot_switch_cd",
                "message.noellesroles.swapper.target_blocked",
                "message.noellesroles.trapper.inventory_full",
                "message.noellesroles.warlock.domain_busy",
                "message.noellesroles.watcher.on_cooldown"
        );

        Path langDir = Path.of("src/main/resources/assets/noellesroles/lang");
        for (String file : List.of("zh_cn.json", "zh_tw.json", "en_us.json")) {
            byte[] raw = Files.readAllBytes(langDir.resolve(file));
            assertFalse(raw.length >= 3 && (raw[0] & 0xFF) == 0xEF
                    && (raw[1] & 0xFF) == 0xBB && (raw[2] & 0xFF) == 0xBF, file + " must not contain BOM");
            JsonObject json = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String key : expectedKeys) {
                assertTrue(json.has(key), file + " missing key: " + key);
                String val = json.get(key).getAsString();
                assertFalse(val.contains("%d") || val.contains("%.1f"), file + " key has illegal printf format: " + key);
            }
        }
    }

    @Test
    void dedicatedServerBoundaryAndTickTaskAndLoggerContractsHoldInBytecode() throws IOException {
        Path mainClasses = Path.of("build/classes/java/main");
        assertTrue(Files.isDirectory(mainClasses), "Compiled classes directory must exist");

        List<String> tickTaskCallers = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(mainClasses)) {
            List<Path> classFiles = walk.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".class"))
                    .toList();
            for (Path cf : classFiles) {
                try (InputStream in = Files.newInputStream(cf)) {
                    new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                        String clsName = mainClasses.relativize(cf).toString();
                        @Override
                        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                            return new MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                    if ("net/minecraft/server/TickTask".equals(owner)) {
                                        tickTaskCallers.add(clsName + "#" + name);
                                    }
                                }
                            };
                        }
                    }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
            }
        }
        assertTrue(tickTaskCallers.isEmpty(), "TickTask (broken 0-1t timing in MC 1.21) still used in: " + tickTaskCallers);

        // Class-level @Environment(EnvType.CLIENT) on client-only helpers
        for (String clientCls : List.of(
                "org/agmas/noellesroles/client/blood/BloodMain",
                "org/agmas/noellesroles/game/roles/neutral/commander/CommanderHudRender",
                "org/agmas/noellesroles/game/roles/neutral/panda/PandaClientHandle")) {
            assertTrue(hasClassEnvironmentAnnotation(clientCls), clientCls + " must carry @Environment(EnvType.CLIENT)");
        }

        // Common / server classes must not contain unguarded client descriptors or references
        for (String serverCls : List.of(
                "org/agmas/noellesroles/content/item/StalkerKnifeItem",
                "io/wifi/starrailexpress/api/SRERole",
                "org/agmas/noellesroles/game/roles/killer/ma_chen_xu/MaChenXuPlayerComponent",
                "org/agmas/noellesroles/game/roles/neutral/pelican/PelicanPlayerComponent",
                "org/agmas/noellesroles/game/roles/vigilante/ghost_eye/GhostEyePlayerComponent",
                "org/agmas/noellesroles/game/roles/neutral/panda/PandaComponent",
                "org/agmas/noellesroles/Noellesroles",
                "org/agmas/noellesroles/init/ModParticles")) {
            assertTrue(findUnguardedClientCode(serverCls).isEmpty(),
                    serverCls + " has unguarded client reference: " + findUnguardedClientCode(serverCls));
        }

        // ModPacketsReciever must use LOGGER, not Throwable.printStackTrace()
        List<String> printStackSites = new ArrayList<>();
        try (InputStream in = RoleReviewWaveFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/init/ModPacketsReciever.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if ("printStackTrace".equals(mName)) {
                                printStackSites.add(name + desc);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(printStackSites.isEmpty(), "ModPacketsReciever must not call printStackTrace: " + printStackSites);
    }

    @Test
    void forceDeathMixinsAndCleanupMixinsJsonAreConsistent() throws IOException {
        JsonObject nrm = JsonParser.parseString(Files.readString(Path.of("src/main/resources/starrailexpress.mixins.json")))
                .getAsJsonObject();
        Set<String> declared = new HashSet<>();
        for (String section : List.of("mixins", "client", "server")) {
            if (nrm.has(section)) {
                JsonArray arr = nrm.getAsJsonArray(section);
                for (JsonElement el : arr) {
                    declared.add(el.getAsString());
                }
            }
        }
        for (String deleted : List.of(
                "roles.insanekiller.PlayerNoBoxMixin",
                "roles.insanekiller.ProjectileUtilMixin",
                "roles.thief.DelayedCoinDisplayMixin",
                "roles.thief.ThiefsHonorMixin",
                "client.roles.manipulator.CameraMixin",
                "client.roles.manipulator.KeyBindingMixin",
                "client.roles.manipulator.ManipulatorControllerInputMixin",
                "client.roles.manipulator.ManipulatorUseSuppressMixin",
                "roles.manipulator.PlayerControlMixin",
                "client.roles.morphling.SPClientTick")) {
            assertFalse(declared.contains(deleted), "Dead stub mixin still listed in starrailexpress.mixins.json: " + deleted);
        }

        String hooks = "org/agmas/noellesroles/init/events/RoleEliminationHooks.class";
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(hooks)) {
            assertNotNull(in);
            var type = new org.objectweb.asm.tree.ClassNode();
            new ClassReader(in).accept(type, ClassReader.SKIP_DEBUG);
            var method = type.methods.stream().filter(m -> m.name.equals("allowKill")).findFirst().orElseThrow();
            List<String> calls = new java.util.ArrayList<>();
            for (var instruction : method.instructions) {
                if (instruction instanceof org.objectweb.asm.tree.MethodInsnNode call) calls.add(call.name);
            }
            assertTrue(calls.contains("forced"));
            for (String guarded : List.of("blockEnvironmentalDeath", "isInDomain",
                    "blockHazardDeathIfControlled", "isContractTarget")) {
                assertTrue(calls.indexOf(guarded) > calls.indexOf("forced"), guarded);
            }
        }
    }

    private static boolean hasClassEnvironmentAnnotation(String internalName) throws IOException {
        AtomicBoolean found = new AtomicBoolean(false);
        try (InputStream in = RoleReviewWaveFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, "Missing class: " + internalName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                    if ("Lnet/fabricmc/api/Environment;".equals(desc)) {
                        found.set(true);
                    }
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return found.get();
    }

    private static List<String> findUnguardedClientCode(String internalName) throws IOException {
        List<String> unguarded = new ArrayList<>();
        try (InputStream in = RoleReviewWaveFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, "Missing class: " + internalName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        boolean hasEnv = false;
                        boolean refsClient = isClientOwnerOrDesc(desc);

                        @Override
                        public AnnotationVisitor visitAnnotation(String aDesc, boolean visible) {
                            if ("Lnet/fabricmc/api/Environment;".equals(aDesc)) {
                                hasEnv = true;
                            }
                            return null;
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if (isClientOwnerOrDesc(owner) || isClientOwnerOrDesc(fDesc)) {
                                refsClient = true;
                            }
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if (isClientOwnerOrDesc(owner) || isClientOwnerOrDesc(mDesc)) {
                                refsClient = true;
                            }
                        }

                        @Override
                        public void visitEnd() {
                            if (refsClient && !hasEnv) {
                                unguarded.add(name + desc);
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return unguarded;
    }

    private static boolean isClientOwnerOrDesc(String s) {
        return s.contains("net/minecraft/client/")
                || s.contains("com/mojang/blaze3d/")
                || s.contains("org/lwjgl/")
                || s.contains("NoellesrolesClient")
                || s.contains("SREClient")
                || s.contains("BloodMain");
    }
}
