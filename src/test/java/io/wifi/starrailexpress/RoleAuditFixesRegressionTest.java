// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent;
import org.agmas.noellesroles.handler.TouhouHandlers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class RoleAuditFixesRegressionTest {

    // Mirrors Minecraft's TranslatableContents.FORMAT_PATTERN plus printf precision specifiers (e.g. %.1f).
    private static final Pattern MC_FORMAT_PATTERN = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");
    private static final Pattern PRINTF_PRECISION_PATTERN = Pattern.compile("%\\.\\d+[A-Za-z]");

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void allLangFilesHaveNoBomOrIllegalPlaceholders() throws IOException {
        Path assetsRoot = Path.of("src/main/resources/assets");
        List<Path> langFiles;
        try (Stream<Path> stream = Files.walk(assetsRoot)) {
            langFiles = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getParent() != null && "lang".equals(p.getParent().getFileName().toString()))
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
        }
        assertTrue(langFiles.size() >= 30, "Expected at least 30 lang JSON files, found " + langFiles.size());

        List<String> violations = new ArrayList<>();
        for (Path file : langFiles) {
            byte[] raw = Files.readAllBytes(file);
            if (raw.length >= 3
                    && (raw[0] & 0xFF) == 0xEF
                    && (raw[1] & 0xFF) == 0xBB
                    && (raw[2] & 0xFF) == 0xBF) {
                violations.add(file + ": contains UTF-8 BOM");
                continue;
            }
            String text = new String(raw, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(text);
            assertTrue(parsed.isJsonObject(), file + " must parse as a JSON object");
            JsonObject obj = parsed.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                JsonElement val = entry.getValue();
                if (!val.isJsonPrimitive() || !val.getAsJsonPrimitive().isString()) {
                    violations.add(file + " [" + entry.getKey() + "]: non-string value");
                    continue;
                }
                String s = val.getAsString();
                Matcher fmt = MC_FORMAT_PATTERN.matcher(s);
                while (fmt.find()) {
                    String conv = fmt.group(2);
                    if (!"%".equals(conv) && !"s".equals(conv)) {
                        violations.add(file + " [" + entry.getKey() + "]: illegal format specifier '" + fmt.group() + "' in \"" + s + "\"");
                    }
                }
                Matcher pf = PRINTF_PRECISION_PATTERN.matcher(s);
                while (pf.find()) {
                    violations.add(file + " [" + entry.getKey() + "]: illegal printf precision specifier '" + pf.group() + "' in \"" + s + "\"");
                }
            }
        }
        assertTrue(violations.isEmpty(), "Lang violations:\n" + String.join("\n", violations));
    }

    @Test
    void voodooPlayerComponentSyncNbtPreservesDistinctTarget() {
        VoodooPlayerComponent writer = new VoodooPlayerComponent(null);
        UUID expectedTarget = UUID.randomUUID();
        writer.target = expectedTarget;

        CompoundTag tag = new CompoundTag();
        writer.writeToSyncNbt(tag, null);

        VoodooPlayerComponent reader = new VoodooPlayerComponent(null);
        reader.target = UUID.randomUUID();
        reader.readFromSyncNbt(tag, null);

        assertEquals(expectedTarget, reader.target);
    }

    @Test
    void fabricModJsonDoesNotDeclareRemovedMorticianBodyMaker() throws IOException {
        String fabricModJson = Files.readString(Path.of("src/main/resources/fabric.mod.json"), StandardCharsets.UTF_8);
        assertFalse(fabricModJson.contains("noellesroles:mortician_bodymaker"),
                "Stale noellesroles:mortician_bodymaker must remain removed from fabric.mod.json");
    }

    @Test
    void seComponentsAndReimuFlightPreloadSparseRoleSlotKeys() throws Exception {
        // Directly initialize noellesroles sparse keys (Noellesroles.<clinit> does not touch FabricLoader configDir)
        assertNotNull(TouhouHandlers.REIMU_FLIGHT_KEY);
        assertNotNull(GhostStateComponent.KEY);
        assertNotNull(FoodDrinkGlowComponent.KEY);
        assertNotNull(SilencerPlayerComponent.KEY);

        for (String id : List.of(
                "noellesroles:reimu_flight",
                "noellesroles:ghost_state",
                "noellesroles:food_drink",
                "noellesroles:silencer"
        )) {
            assertNotNull(SparseRoleSlotKey.byId(ResourceLocation.parse(id)),
                    "SparseRoleSlotKey.byId missing for " + id);
        }

        ClassLoader cl = getClass().getClassLoader();
        Class<?> modComponents = Class.forName("org.agmas.noellesroles.component.ModComponents", false, cl);
        for (String fieldName : List.of("GHOST_STATE", "FOOD_DRINK_GLOW", "SILENCER", "DOOMED_SINNER", "REIMU_FLIGHT")) {
            Field field = modComponents.getDeclaredField(fieldName);
            assertEquals(SparseRoleSlotKey.class, field.getType(), "ModComponents." + fieldName + " must be SparseRoleSlotKey");
        }
        Set<String> modCompInitRequires = collectRequiredFields(
                "org/agmas/noellesroles/component/ModComponents",
                "<init>",
                "org/agmas/noellesroles/component/ModComponents"
        );
        for (String fieldName : List.of("GHOST_STATE", "FOOD_DRINK_GLOW", "SILENCER", "DOOMED_SINNER", "REIMU_FLIGHT")) {
            assertTrue(modCompInitRequires.contains(fieldName),
                    "ModComponents.<init> must requireNonNull(" + fieldName + ") to guarantee client preloading");
        }

        // StupidExpress.<clinit> opens AutoConfig via FabricLoader#getConfigDir(), unavailable in bare JUnit,
        // so verify SEComponents field declarations + <clinit> requireNonNull + SparseRoleSlotKey.getOrCreate via bytecode.
        Class<?> seComponents = Class.forName("pro.fazeclan.river.stupid_express.constants.SEComponents", false, cl);
        List<String> seFields = List.of(
                "ALLERGIST", "CURSED", "KNIGHT", "LOVERS",
                "SECRETIVE", "SPLIT_PERSONALITY", "SKIN_SPLIT_PERSONALITY", "DOUSED"
        );
        for (String fieldName : seFields) {
            Field field = seComponents.getDeclaredField(fieldName);
            assertEquals(SparseRoleSlotKey.class, field.getType(), "SEComponents." + fieldName + " must be SparseRoleSlotKey");
        }
        Set<String> seRequired = collectRequiredFields(
                "pro/fazeclan/river/stupid_express/constants/SEComponents",
                "<clinit>",
                "pro/fazeclan/river/stupid_express/constants/SEComponents"
        );
        for (String fieldName : seFields) {
            assertTrue(seRequired.contains(fieldName),
                    "SEComponents.<clinit> must requireNonNull(" + fieldName + ") to preload sparse slot key");
        }
        for (String compClass : List.of(
                "pro/fazeclan/river/stupid_express/modifier/allergist/cca/AllergistComponent",
                "pro/fazeclan/river/stupid_express/modifier/cursed/cca/CursedComponent",
                "pro/fazeclan/river/stupid_express/modifier/knight/cca/KnightComponent",
                "pro/fazeclan/river/stupid_express/modifier/lovers/cca/LoversComponent",
                "pro/fazeclan/river/stupid_express/modifier/secretive/cca/SecretiveComponent",
                "pro/fazeclan/river/stupid_express/modifier/split_personality/cca/SplitPersonalityComponent",
                "pro/fazeclan/river/stupid_express/modifier/split_personality/cca/SkinSplitPersonalityComponent",
                "pro/fazeclan/river/stupid_express/role/arsonist/cca/DousedPlayerComponent",
                "org/agmas/noellesroles/game/roles/neutral/doomedsinner/DoomedSinnerPlayerComponent"
        )) {
            assertTrue(clinitCallsSparseGetOrCreate(compClass),
                    compClass + ".<clinit> must register SparseRoleSlotKey via getOrCreate");
        }
    }

    private static Set<String> collectRequiredFields(String internalClassName, String methodName, String ownerInternalName)
            throws IOException {
        Set<String> fields = new HashSet<>();
        try (InputStream in = RoleAuditFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!methodName.equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        String lastField;

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if (ownerInternalName.equals(owner)
                                    && (opcode == Opcodes.GETSTATIC || opcode == Opcodes.GETFIELD || opcode == Opcodes.PUTSTATIC)) {
                                lastField = fName;
                            } else {
                                lastField = null;
                            }
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if ("java/util/Objects".equals(owner) && "requireNonNull".equals(mName) && lastField != null) {
                                fields.add(lastField);
                            }
                            lastField = null;
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return fields;
    }

    private static boolean clinitCallsSparseGetOrCreate(String internalClassName) throws IOException {
        boolean[] found = {false};
        try (InputStream in = RoleAuditFixesRegressionTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"<clinit>".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if ("io/wifi/starrailexpress/api/SparseRoleSlotKey".equals(owner)
                                    && "getOrCreate".equals(mName)) {
                                found[0] = true;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return found[0];
    }

    @Test
    void missionaryIsDisabledOtherModeRole() throws IOException {
        try {
            assertTrue(org.agmas.noellesroles.role.ModMeetingRoles.MISSIONARY.isOtherModeRole(),
                    "ModMeetingRoles.MISSIONARY must be marked otherModeRole=true");
            assertEquals(0, org.agmas.noellesroles.role.ModMeetingRoles.MISSIONARY.defaultMaxCount,
                    "ModMeetingRoles.MISSIONARY must have defaultMaxCount=0");
            assertFalse(org.agmas.noellesroles.role.ModMeetingRoles.MISSIONARY.canBeRandomed(),
                    "ModMeetingRoles.MISSIONARY must not be randomable");
            return;
        } catch (Throwable ignored) {
            // Bare unit test classpath without Fabric runtime falls back to bytecode verification below.
        }

        List<String> missionaryCalls = new ArrayList<>();
        Set<String> putStaticTargets = new HashSet<>();
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/role/ModMeetingRoles.class")) {
            assertNotNull(in, "Missing ModMeetingRoles.class");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"<clinit>".equals(name)) {
                        return null;
                    }
                    final List<String> activeChain = new ArrayList<>();
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if ("io/wifi/starrailexpress/api/SRERole".equals(owner)
                                    || "io/wifi/starrailexpress/api/TMMRoles".equals(owner)) {
                                activeChain.add(mName + mDesc);
                            }
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if (opcode == Opcodes.PUTSTATIC && "org/agmas/noellesroles/role/ModMeetingRoles".equals(owner)) {
                                putStaticTargets.add(fName);
                                if ("MISSIONARY".equals(fName)) {
                                    missionaryCalls.addAll(activeChain);
                                }
                                activeChain.clear();
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(putStaticTargets.contains("MISSIONARY"), "ModMeetingRoles.<clinit> must assign MISSIONARY");
        assertTrue(missionaryCalls.contains("setOtherModeRole(Z)Lio/wifi/starrailexpress/api/SRERole;"),
                "MISSIONARY chain must call setOtherModeRole(true): " + missionaryCalls);
        assertTrue(missionaryCalls.contains("setDefaultMax(I)Lio/wifi/starrailexpress/api/SRERole;"),
                "MISSIONARY chain must call setDefaultMax(0): " + missionaryCalls);
        assertTrue(missionaryCalls.contains("setCanBeRandomedByOtherRoles(Z)Lio/wifi/starrailexpress/api/SRERole;"),
                "MISSIONARY chain must call setCanBeRandomedByOtherRoles(false): " + missionaryCalls);
    }

    @Test
    void roleAnnouncementTextsLookupDelegatesToGetFromId() throws IOException {
        List<String> seenMethods = new ArrayList<>();
        List<String> badDirectMapGets = new ArrayList<>();
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/client/gui/RoleAnnouncementTexts.class")) {
            assertNotNull(in, "Missing RoleAnnouncementTexts.class");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"getRoleAnnouncementText".equals(name)) {
                        return null;
                    }
                    seenMethods.add(descriptor);
                    boolean[] calledGetFromId = {false};
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if ("io/wifi/starrailexpress/client/gui/RoleAnnouncementTexts".equals(owner)
                                    && "getFromId".equals(mName)) {
                                calledGetFromId[0] = true;
                            }
                            if ("java/util/Map".equals(owner) && "get".equals(mName)) {
                                badDirectMapGets.add(descriptor + " directly invokes Map.get");
                            }
                        }

                        @Override
                        public void visitEnd() {
                            assertTrue(calledGetFromId[0], "getRoleAnnouncementText" + descriptor + " must delegate to getFromId");
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertEquals(2, seenMethods.size(), "Expected both getRoleAnnouncementText overloads");
        assertTrue(badDirectMapGets.isEmpty(), String.join("; ", badDirectMapGets));
    }
}
