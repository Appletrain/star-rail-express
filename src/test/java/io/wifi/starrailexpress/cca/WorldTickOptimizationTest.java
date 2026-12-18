package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SRETrackedMaps;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WorldTickOptimizationTest {

    @Test
    void sreGameWorldServerTickPreservesSetGameModeAnchorForRepairMixin() throws Exception {
        String resource = "io/wifi/starrailexpress/cca/SREGameWorldComponent.class";
        try (InputStream in = SREGameWorldComponent.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in);
            boolean[] foundSetGameMode = {false};
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("serverTick")) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if (owner.equals("net/minecraft/server/level/ServerPlayer")
                                    && mName.equals("setGameMode")
                                    && mDesc.equals("(Lnet/minecraft/world/level/GameType;)Z")) {
                                foundSetGameMode[0] = true;
                            }
                        }
                    };
                }
            }, 0);
            assertTrue(foundSetGameMode[0],
                    "SREGameWorldComponent.serverTick must keep direct ServerPlayer.setGameMode call for L2 SRERepairGameWorldTickMixin");
        }
    }

    @Test
    void sreAbilityComponentTicksUseReadOnlyModifierLookupWithoutAllocatingSets() throws Exception {
        String resource = "io/wifi/starrailexpress/cca/SREAbilityPlayerComponent.class";
        try (InputStream in = SREAbilityPlayerComponent.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in);
            List<String> mutatingLookups = new ArrayList<>();
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("serverTick") && !name.equals("clientTick")) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if (owner.equals("org/agmas/harpymodloader/component/WorldModifierComponent")
                                    && mName.equals("getModifiers")
                                    && mDesc.equals("(Lnet/minecraft/world/entity/player/Player;)Ljava/util/HashSet;")) {
                                mutatingLookups.add(name + " -> " + mName + mDesc);
                            }
                        }
                    };
                }
            }, 0);
            assertTrue(mutatingLookups.isEmpty(),
                    "SREAbilityPlayerComponent tick must peek modifiers map read-only: " + mutatingLookups);
        }
    }

    @Test
    void assignmentSequenceIsPlayerScopedAndNeverReusedAfterClearing() {
        var roles = new SRETrackedMaps.TrackedRoleMap<String>();
        UUID id = UUID.randomUUID();
        assertEquals(0L, roles.assignmentSequence(id));
        roles.put(id, "A");
        long first = roles.assignmentSequence(id);
        assertTrue(first > 0L);
        roles.put(UUID.randomUUID(), "B");
        roles.putIfAbsent(id, "B");
        assertEquals(first, roles.assignmentSequence(id));
        roles.put(id, "B");
        roles.put(id, "A");
        long second = roles.assignmentSequence(id);
        assertTrue(second > first);
        roles.put(id, "A");
        assertTrue(roles.assignmentSequence(id) > second);
        roles.remove(id);
        assertEquals(0L, roles.assignmentSequence(id));
        roles.putIfAbsent(id, "A");
        long third = roles.assignmentSequence(id);
        assertTrue(third > second);
        roles.clear();
        roles.put(id, "A");
        assertTrue(roles.assignmentSequence(id) > third);
    }

    @Test
    void roleWorldComponentUsesTrackedRoleMapAndBumpsEpochOnSameTickMutations() throws Exception {
        String resource = "io/wifi/starrailexpress/cca/SRERoleWorldComponent.class";
        try (InputStream in = SRERoleWorldComponent.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in);
            boolean[] usesTrackedRoleMap = {false};
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("<init>")) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            if (opcode == Opcodes.NEW
                                    && type.equals("io/wifi/starrailexpress/util/SRETrackedMaps$TrackedRoleMap")) {
                                usesTrackedRoleMap[0] = true;
                            }
                        }
                    };
                }
            }, 0);
            assertTrue(usesTrackedRoleMap[0], "SRERoleWorldComponent must back roles with TrackedRoleMap");
        }

        SRETrackedMaps.TrackedRoleMap<String> roleMap = new SRETrackedMaps.TrackedRoleMap<>();
        UUID player = UUID.randomUUID();

        int e0 = CollisionRuntimeCache.currentEpoch();
        roleMap.put(player, "civilian");
        int e1 = CollisionRuntimeCache.currentEpoch();
        assertTrue(e1 > e0, "addRole must bump CollisionRuntimeCache epoch for same-tick role swap coherence");

        roleMap.put(player, "killer");
        int e2 = CollisionRuntimeCache.currentEpoch();
        assertTrue(e2 > e1, "role replacement must bump epoch immediately");

        roleMap.remove(player);
        int e3 = CollisionRuntimeCache.currentEpoch();
        assertTrue(e3 > e2, "removeRole must bump epoch immediately");

        roleMap.put(player, "vigilante");
        int e4 = CollisionRuntimeCache.currentEpoch();
        roleMap.clear();
        int e5 = CollisionRuntimeCache.currentEpoch();
        assertTrue(e5 > e4, "clearRoleMap must bump epoch immediately");
    }
}
