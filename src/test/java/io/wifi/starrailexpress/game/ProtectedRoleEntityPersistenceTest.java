// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.WorldInteractionRules;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.horse.Horse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import sun.misc.Unsafe;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProtectedRoleEntityPersistenceTest {

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void serverLevelStillDeclaresShouldDiscardEntityAndMixinTargetsIt() throws Exception {
        Method vanilla = ServerLevel.class.getDeclaredMethod("shouldDiscardEntity", Entity.class);
        assertEquals(boolean.class, vanilla.getReturnType());

        List<String> targets = new ArrayList<>();
        try (InputStream in = ProtectedRoleEntityPersistenceTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/mixin/world/ServerLevelAudienceMixin.class")) {
            assertNotNull(in, "Missing ServerLevelAudienceMixin bytecode");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"sre$keepProtectedRoleEntities".equals(name)) {
                        return null;
                    }
                    assertEquals("(ZLnet/minecraft/world/entity/Entity;)Z", descriptor);
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                            if (!"Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;".equals(desc)) {
                                return null;
                            }
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public AnnotationVisitor visitArray(String arrayName) {
                                    if (!"method".equals(arrayName)) {
                                        return null;
                                    }
                                    return new AnnotationVisitor(Opcodes.ASM9) {
                                        @Override
                                        public void visit(String ignored, Object value) {
                                            if (value instanceof String target) {
                                                targets.add(target);
                                            }
                                        }
                                    };
                                }
                            };
                        }
                    };
                }
            }, 0);
        }
        assertTrue(targets.contains("shouldDiscardEntity"),
                "ServerLevelAudienceMixin must target ServerLevel#shouldDiscardEntity, found " + targets);
    }

    @Test
    void delayedResetChunkClearRespectsProtectedRoleEntitiesDuringActiveMatch() throws Exception {
        Pig pig = allocateWithTags(Pig.class);
        assertFalse(WorldInteractionRules.isProtectedRoleEntity(pig));
        assertTrue(GameUtils.shouldClearLoadedEntityDuringReset(pig, false));
        assertTrue(GameUtils.shouldClearLoadedEntityDuringReset(pig, true));

        WorldInteractionRules.protectRoleEntity(pig);
        assertTrue(WorldInteractionRules.isProtectedRoleEntity(pig));
        assertEquals("sre.protected_role_entity", WorldInteractionRules.PROTECTED_ROLE_ENTITY_TAG);
        assertTrue(GameUtils.shouldClearLoadedEntityDuringReset(pig, false),
                "Reset before game start must still discard leftover tagged mounts");
        assertFalse(GameUtils.shouldClearLoadedEntityDuringReset(pig, true),
                "Active match must not discard freshly summoned protected mounts in post-reset chunk window");

        Horse horse = allocateWithTags(Horse.class);
        assertFalse(GameUtils.shouldClearLoadedEntityDuringReset(horse, false));
        assertFalse(GameUtils.shouldClearLoadedEntityDuringReset(horse, true));
    }

    @Test
    void customMountsAndEasterEggPigTagThemselvesAsProtected() throws Exception {
        for (String className : List.of(
                "org/agmas/noellesroles/content/entity/RainbowHorseEntity",
                "org/agmas/noellesroles/content/entity/CanyuesaHorseEntity",
                "org/agmas/noellesroles/content/entity/SuperPigHorseEntity",
                "org/agmas/noellesroles/init/events/NRInteractionEvents"
        )) {
            assertTrue(callsProtectRoleEntity(className),
                    className + " must call WorldInteractionRules.protectRoleEntity");
        }
    }

    private static boolean callsProtectRoleEntity(String internalName) throws Exception {
        boolean[] found = {false};
        try (InputStream in = ProtectedRoleEntityPersistenceTest.class.getClassLoader()
                .getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, "Missing class bytecode for " + internalName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if ("io/wifi/starrailexpress/api/WorldInteractionRules".equals(owner)
                                    && "protectRoleEntity".equals(mName)) {
                                found[0] = true;
                            }
                        }
                    };
                }
            }, 0);
        }
        return found[0];
    }

    @SuppressWarnings("unchecked")
    private static <T extends Entity> T allocateWithTags(Class<T> type) throws Exception {
        Field theUnsafe = Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Unsafe unsafe = (Unsafe) theUnsafe.get(null);
        T instance = (T) unsafe.allocateInstance(type);
        Field tagsField = Entity.class.getDeclaredField("tags");
        tagsField.setAccessible(true);
        tagsField.set(instance, new HashSet<String>());
        return instance;
    }
}
