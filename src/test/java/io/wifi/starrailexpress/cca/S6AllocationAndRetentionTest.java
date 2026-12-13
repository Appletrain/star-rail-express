package io.wifi.starrailexpress.cca;

import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.init.SyncedEffectTracker;
import org.agmas.noellesroles.init.SyncedEffectTracker.Category;
import org.agmas.noellesroles.scene.SceneTaskManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class S6AllocationAndRetentionTest {

    @AfterEach
    void cleanup() {
        SceneTaskManager.clearAll();
    }

    @Test
    void taskTickHotpathsAvoidPerTickAabbAndBlockPosAllocations() throws Exception {
        assertMethodDoesNotCall(
                "io/wifi/starrailexpress/cca/SREPlayerTaskComponent$BeAloneTask.class",
                "tick",
                "net/minecraft/world/phys/AABB",
                "inflate");
        assertMethodDoesNotCall(
                "io/wifi/starrailexpress/cca/SREPlayerTaskComponent$ExerciseTask.class",
                "tick",
                "net/minecraft/core/BlockPos",
                "offset");
        assertMethodDoesNotCall(
                "io/wifi/starrailexpress/cca/SREPlayerTaskComponent$BatheTask.class",
                "tick",
                "net/minecraft/core/BlockPos",
                "above");
        assertMethodDoesNotCall(
                "org/agmas/noellesroles/scene/SceneTaskManager.class",
                "tickAlone",
                "net/minecraft/world/phys/AABB",
                "inflate");
        assertMethodDoesNotCall(
                "org/agmas/noellesroles/scene/SceneTaskManager.class",
                "tickAlone",
                "net/minecraft/server/level/ServerLevel",
                "getEntitiesOfClass");
    }

    @Test
    void gameWorldEnvironmentDetectionAvoidsPerTickBlockPosAndEyeVecAllocations() throws Exception {
        for (String method : List.of(
                "checkPlayerDarknessInternal",
                "checkPlayerIsInDeepWaterNoSafeTime",
                "checkPlayerIsSwimingNoSafeTime")) {
            assertMethodDoesNotCall(
                    "io/wifi/starrailexpress/cca/SREGameWorldComponent.class",
                    method,
                    "net/minecraft/core/BlockPos",
                    "containing");
            assertMethodDoesNotCall(
                    "io/wifi/starrailexpress/cca/SREGameWorldComponent.class",
                    method,
                    "net/minecraft/server/level/ServerPlayer",
                    "getEyePosition");
        }
    }

    @Test
    void syncedPlayerEffectServiceTickReusesScratchWithoutPerPlayerEmitterAllocation() throws Exception {
        String resource = "org/agmas/noellesroles/init/SyncedPlayerEffectService.class";
        List<String> forbiddenNewTypes = new ArrayList<>();
        try (InputStream in = S6AllocationAndRetentionTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("onServerTick")) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitTypeInsn(int opcode, String type) {
                            if (opcode == Opcodes.NEW && (type.equals("java/util/HashSet")
                                    || type.startsWith("org/agmas/noellesroles/init/SyncedPlayerEffectService$"))) {
                                forbiddenNewTypes.add(type);
                            }
                        }

                        @Override
                        public void visitIntInsn(int opcode, int operand) {
                            if (opcode == Opcodes.NEWARRAY && operand == Opcodes.T_INT) {
                                forbiddenNewTypes.add("new int[]");
                            }
                        }
                    };
                }
            }, 0);
        }
        assertTrue(forbiddenNewTypes.isEmpty(),
                "SyncedPlayerEffectService.onServerTick must reuse scratch buffers/emitter: " + forbiddenNewTypes);
    }

    @Test
    void clientDisconnectHooksDispatchToClientMainThreadAndWireSessionCleanup() throws Exception {
        assertClassCallsMethod(
                "io/wifi/starrailexpress/client/mirror/MirrorReflectionManager.class",
                "net/minecraft/client/Minecraft",
                "isSameThread");
        assertClassCallsMethod(
                "io/wifi/starrailexpress/client/mirror/MirrorReflectionManager.class",
                "net/minecraft/client/Minecraft",
                "execute");
        assertClassCallsMethod(
                "org/agmas/noellesroles/client/blood/BloodMain.class",
                "net/minecraft/client/Minecraft",
                "isSameThread");
        assertClassCallsMethod(
                "org/agmas/noellesroles/client/blood/BloodMain.class",
                "net/minecraft/client/Minecraft",
                "execute");
        assertMethodCalls(
                "org/agmas/noellesroles/client/ClientSessionCleanup.class",
                "onDisconnect",
                "io/wifi/starrailexpress/client/mirror/MirrorReflectionManager",
                "resetSession");
        assertMethodCalls(
                "org/agmas/noellesroles/client/ClientSessionCleanup.class",
                "onDisconnect",
                "org/agmas/noellesroles/client/blood/BloodMain",
                "onDisconnect");
    }

    @Test
    void sceneTriggeredTaskCachesEnumTypeAndPreservesNbtContract() {
        String[][] cases = {
                {"light_stove", "LIGHT_STOVE"},
                {"clean_dust", "CLEAN_DUST"},
                {"transport", "TRANSPORT"},
                {"pray", "PRAY"},
                {"prune_bush", "PRUNE_BUSH"},
                {"harvest_crop", "HARVEST_CROP"}
        };
        for (String[] c : cases) {
            SREPlayerTaskComponent.SceneTriggeredTask task = new SREPlayerTaskComponent.SceneTriggeredTask(c[0]);
            SREPlayerTaskComponent.Task expected = SREPlayerTaskComponent.Task.valueOf(c[1]);
            assertEquals(expected, task.getType());
            assertEquals(c[0], task.getName());
            assertFalse(task.isFulfilled(null));
            task.setFulfilled(true);
            assertTrue(task.isFulfilled(null));
            CompoundTag nbt = task.toNbt();
            assertEquals(expected.ordinal(), nbt.getInt("type"));
            assertEquals(c[0], nbt.getString("name"));
            assertTrue(nbt.getBoolean("fulfilled"));
        }
    }

    @Test
    void tenConsecutiveRoundsLeaveZeroRetainedPlayersInSyncedEffectTrackerAndSceneTaskManager() {
        Category[] categories = new Category[SyncedEffectTracker.SLOT_COUNT];
        for (int i = 0; i < 14; i++) categories[i] = Category.VOICE;
        categories[14] = Category.DISGUISE;
        categories[15] = Category.FOOTSTEP_VANISH;
        categories[16] = Category.NOSTALGIST_BACKWORLD;
        categories[17] = Category.BACKWORLD_OUTLINE;
        categories[18] = Category.WRAITH_DIMENSION;
        categories[19] = Category.WRAITH_DIMENSION;

        SyncedEffectTracker tracker = new SyncedEffectTracker(categories, 14);
        int[] regIds = new int[SyncedEffectTracker.SLOT_COUNT];
        for (int i = 0; i < regIds.length; i++) regIds[i] = i + 1;
        int[] amps = new int[SyncedEffectTracker.SLOT_COUNT];
        AtomicInteger steadyEmits = new AtomicInteger();

        long tick = 1L;
        for (int round = 0; round < 10; round++) {
            List<UUID> players = new ArrayList<>(40);
            for (int p = 0; p < 40; p++) {
                UUID id = UUID.randomUUID();
                players.add(id);
                int mask = (1 << (p % 14)) | (p % 5 == 0 ? (1 << 14) : 0);
                tracker.reconcilePlayer(id, p + 1, tick, mask, amps, regIds, new SyncedEffectTracker.PacketEmitter() {
                    @Override public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) { return 39; }
                    @Override public int emitRemove(int slot) { return 39; }
                });
            }
            // Steady-state ticks must emit zero packets
            for (int step = 1; step <= 20; step++) {
                tick++;
                for (int p = 0; p < 40; p++) {
                    UUID id = players.get(p);
                    int mask = (1 << (p % 14)) | (p % 5 == 0 ? (1 << 14) : 0);
                    tracker.reconcilePlayer(id, p + 1, tick, mask, amps, regIds, new SyncedEffectTracker.PacketEmitter() {
                        @Override public int emitUpdate(int slot, int amplifier, int durationTicks, boolean renewal) {
                            steadyEmits.incrementAndGet();
                            return 39;
                        }
                        @Override public int emitRemove(int slot) {
                            steadyEmits.incrementAndGet();
                            return 39;
                        }
                    });
                }
            }
            // End-of-round removal + disconnect pruning
            Set<UUID> remaining = new HashSet<>(players.subList(0, 20));
            tracker.pruneMissingPlayers(remaining);
            for (UUID id : remaining) {
                tracker.removePlayer(id);
            }
            assertTrue(tracker.isEmpty(), "Tracker must retain 0 players after round " + round);
            SceneTaskManager.clearAll();
            assertEquals(0, SceneTaskManager.activeCountForTest());
            tick += 5;
        }
        assertEquals(0, steadyEmits.get(), "Steady-state ticks across 10 rounds must emit 0 redundant effect packets");
    }

    private static void assertMethodDoesNotCall(String classResource, String methodName,
                                                String forbiddenOwner, String forbiddenMethod) throws Exception {
        List<String> hits = new ArrayList<>();
        try (InputStream in = S6AllocationAndRetentionTest.class.getClassLoader().getResourceAsStream(classResource)) {
            assertNotNull(in, "Missing class resource: " + classResource);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals(methodName)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if (owner.equals(forbiddenOwner) && mName.equals(forbiddenMethod)) {
                                hits.add(owner + "#" + mName + mDesc);
                            }
                        }
                    };
                }
            }, 0);
        }
        assertTrue(hits.isEmpty(), classResource + "#" + methodName + " must not call "
                + forbiddenOwner + "#" + forbiddenMethod + ", found: " + hits);
    }

    private static void assertMethodCalls(String classResource, String methodName,
                                          String expectedOwner, String expectedMethod) throws Exception {
        boolean[] found = {false};
        try (InputStream in = S6AllocationAndRetentionTest.class.getClassLoader().getResourceAsStream(classResource)) {
            assertNotNull(in, "Missing class resource: " + classResource);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals(methodName)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if (owner.equals(expectedOwner) && mName.equals(expectedMethod)) {
                                found[0] = true;
                            }
                        }
                    };
                }
            }, 0);
        }
        assertTrue(found[0], classResource + "#" + methodName + " must call " + expectedOwner + "#" + expectedMethod);
    }

    private static void assertClassCallsMethod(String classResource, String expectedOwner, String expectedMethod) throws Exception {
        boolean[] found = {false};
        try (InputStream in = S6AllocationAndRetentionTest.class.getClassLoader().getResourceAsStream(classResource)) {
            assertNotNull(in, "Missing class resource: " + classResource);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if (owner.equals(expectedOwner) && mName.equals(expectedMethod)) {
                                found[0] = true;
                            }
                        }
                    };
                }
            }, 0);
        }
        assertTrue(found[0], classResource + " must call " + expectedOwner + "#" + expectedMethod);
    }
}
