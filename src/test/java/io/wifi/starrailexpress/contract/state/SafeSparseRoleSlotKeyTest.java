// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract.state;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@Isolated("Temporarily replaces the process-wide slot backend")
class SafeSparseRoleSlotKeyTest {
    private static final ResourceLocation ID = ResourceLocation.parse("probe:read_only");
    private record State(int ticks) {}

    private static final class Storage implements SafeSparseRoleSlotKey.SlotStorageBackend {
        final Map<ResourceLocation, Object> slots = new HashMap<>();

        @Override public <V> V peekSlot(Player player, ResourceLocation id, Class<V> type) {
            return type.cast(slots.get(id));
        }

        @Override public <V> V getOrCreateServerSlot(ServerPlayer player, ResourceLocation id, Supplier<V> factory) {
            return fail("Read attempted to allocate a slot");
        }

        @Override public void removeServerSlot(ServerPlayer player, ResourceLocation id) {
            fail("Read attempted to remove a slot");
        }
    }

    private final State fallback = new State(0);
    private final SafeSparseRoleSlotKey<State> key = SafeSparseRoleSlotKey.create(
            ID, State.class, () -> fail("Read invoked the default factory"), fallback);

    @Test
    void repeatedHudReadsNeverAllocateAndObserveSubsequentSync() throws ReflectiveOperationException {
        var field = SafeSparseRoleSlotKey.class.getDeclaredField("backend");
        field.setAccessible(true);
        Object previous = field.get(null);
        var storage = new Storage();
        try {
            SafeSparseRoleSlotKey.installBackend(storage);
            // Single-player test backend indexes by slot ID alone.
            for (int frame = 0; frame < 120; frame++) {
                assertNull(key.peek(null));
                assertTrue(key.peekOptional(null).isEmpty());
                assertSame(fallback, key.getOrDefault(null));
            }
            assertTrue(storage.slots.isEmpty());
            var bound = SafeSparseRoleSlotKey.forRegistered(ID, State.class);
            assertNull(bound.peek(null));
            assertThrows(IllegalStateException.class, () -> bound.getOrDefault(null));
            assertTrue(storage.slots.isEmpty());
            var synced = new State(37);
            storage.slots.put(ID, synced);
            assertSame(synced, bound.peek(null));
            assertSame(synced, key.peek(null));
            assertSame(synced, key.peekOptional(null).orElseThrow());
            assertSame(synced, key.getOrDefault(null));
            storage.slots.clear();
            assertSame(fallback, key.getOrDefault(null));
        } finally {
            field.set(null, previous);
        }
    }

    @ParameterizedTest
    @CsvSource({"getOrCreate, getOrCreateServerSlot", "clear, removeServerSlot"})
    void bothWritesCheckThePlayersServerBeforeTouchingStorage(String operation, String mutation) throws Exception {
        var owner = Thread.currentThread();
        var server = new BlockableEventLoop<Runnable>("slot-owner") {
            @Override protected Runnable wrapRunnable(Runnable task) { return task; }
            @Override protected boolean shouldRun(Runnable task) { return true; }
            @Override protected Thread getRunningThread() { return owner; }
        };
        assertDoesNotThrow(() -> key.requireServerThread(server, operation));
        assertThrows(IllegalStateException.class, () -> key.requireServerThread(null, operation));
        var task = new FutureTask<>(() -> assertThrows(IllegalStateException.class,
                () -> key.requireServerThread(server, operation)));
        Thread.ofPlatform().name("slot-reader").start(task);
        var failure = task.get(5, TimeUnit.SECONDS);
        assertTrue(failure.getMessage().contains(ID.toString()));
        assertTrue(failure.getMessage().contains("slot-reader"));

        // Bind the exercised guard to both public entry points without constructing a game world.
        var node = new ClassNode();
        try (var stream = SafeSparseRoleSlotKey.class.getResourceAsStream("SafeSparseRoleSlotKey.class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        var calls = new ArrayList<String>();
        var method = node.methods.stream().filter(m -> operation.equals(m.name)).findFirst().orElseThrow();
        for (var op : method.instructions) {
            if (op instanceof MethodInsnNode call && (call.name.equals("getServer")
                    || call.name.equals("requireServerThread") || call.name.equals(mutation))) calls.add(call.name);
        }
        assertEquals(List.of("getServer", "requireServerThread", mutation), calls);
    }
}
