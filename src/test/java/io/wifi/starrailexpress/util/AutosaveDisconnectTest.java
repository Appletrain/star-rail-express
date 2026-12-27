// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AutosaveDisconnectTest {
    private static void disconnect(Runnable save) {
        AutosaveBatch.closedConnection(() -> AutosaveBatch.departingPlayer(save));
    }

    @Test void outsideNetworkPassOrWhileConnectionIsLiveSavesAreImmediate() {
        var calls = new AtomicInteger();
        Runnable ordinary = () -> {
            assertNull(AutosaveBatch.current());
            calls.incrementAndGet();
        };
        disconnect(ordinary);
        assertEquals(1, calls.get());
        AutosaveBatch.networkPass(() -> {
            AutosaveBatch.departingPlayer(ordinary);
            assertEquals(2, calls.get());
            disconnect(() -> assertNotNull(AutosaveBatch.current()));
            AutosaveBatch.departingPlayer(ordinary);
            assertEquals(3, calls.get());
        }, Runnable::run);
        disconnect(ordinary);
        assertEquals(4, calls.get());
    }

    @Test void fortyDeparturesShareABatchAndAllFilesAreCompleteBeforeReturn(@TempDir Path dir) throws Exception {
        var first = new AtomicReference<AutosaveBatch>();
        try (var workers = Executors.newFixedThreadPool(3)) {
            AutosaveBatch.networkPass(() -> {
                for (int i = 0; i < 40; i++) {
                    var path = dir.resolve(i + ".dat");
                    disconnect(() -> {
                        var batch = AutosaveBatch.current();
                        assertNotNull(batch);
                        first.compareAndSet(null, batch);
                        assertSame(first.get(), batch);
                        batch.write(path, () -> Files.writeString(path, "saved"));
                    });
                    assertNull(AutosaveBatch.current());
                }
            }, workers);
            for (int i = 0; i < 40; i++) assertEquals("saved", Files.readString(dir.resolve(i + ".dat")));
        }
    }

    @Test void liveConnectionFlushesAndNestedPassRestoresTheOuterContext() {
        var calls = new AtomicInteger();
        var first = new AtomicReference<AutosaveBatch>();
        try (var workers = Executors.newFixedThreadPool(3)) {
            AutosaveBatch.networkPass(() -> {
                disconnect(() -> {
                    first.set(AutosaveBatch.current());
                    first.get().write(Path.of("one.dat"), calls::incrementAndGet);
                });
                AutosaveBatch.flushDisconnects();
                assertEquals(1, calls.get());
                disconnect(() -> {
                    assertNotSame(first.get(), AutosaveBatch.current());
                    AutosaveBatch.current().write(Path.of("two.dat"), calls::incrementAndGet);
                });
                AutosaveBatch.networkPass(() -> {
                    assertEquals(2, calls.get());
                    disconnect(() -> AutosaveBatch.current().write(Path.of("three.dat"), calls::incrementAndGet));
                }, workers);
                assertEquals(3, calls.get());
                disconnect(() -> AutosaveBatch.current().write(Path.of("four.dat"), calls::incrementAndGet));
            }, workers);
            assertEquals(4, calls.get());
        }
    }

    @Test void nestedRunBetweenDisconnectsClosesTheEarlierBatchBeforeStartingAnother() {
        var first = new AtomicReference<AutosaveBatch>();
        var calls = new AtomicInteger();
        try (var workers = Executors.newFixedThreadPool(3)) {
            AutosaveBatch.networkPass(() -> {
                disconnect(() -> {
                    first.set(AutosaveBatch.current());
                    first.get().write(Path.of("one.dat"), calls::incrementAndGet);
                });
                assertNull(AutosaveBatch.current());
                AutosaveBatch.run(() -> {
                    assertEquals(1, calls.get());
                    assertNotSame(first.get(), AutosaveBatch.current());
                    AutosaveBatch.current().write(Path.of("one.dat"), calls::incrementAndGet);
                }, workers);
                assertEquals(2, calls.get());
                assertNull(AutosaveBatch.current());
                disconnect(() -> {
                    assertNotSame(first.get(), AutosaveBatch.current());
                    AutosaveBatch.current().write(Path.of("one.dat"), calls::incrementAndGet);
                });
            }, workers);
            assertEquals(3, calls.get());
        }
    }

    @Test void nestedSynchronousSaveDrainsBeforeReadingAndRestoresBatchAfterFailure() {
        var calls = new AtomicInteger();
        try (var workers = Executors.newFixedThreadPool(3)) {
            AutosaveBatch.networkPass(() -> disconnect(() -> {
                var batch = AutosaveBatch.current();
                batch.write(Path.of("one.dat"), calls::incrementAndGet);
                assertThrows(IllegalArgumentException.class, () -> AutosaveBatch.synchronous(() -> {
                    assertEquals(1, calls.get());
                    assertNull(AutosaveBatch.current());
                    AutosaveBatch.departingPlayer(() -> assertNull(AutosaveBatch.current()));
                    disconnect(() -> assertNull(AutosaveBatch.current()));
                    AutosaveBatch.synchronous(() -> assertNull(AutosaveBatch.current()));
                    throw new IllegalArgumentException();
                }));
                assertSame(batch, AutosaveBatch.current());
                batch.write(Path.of("one.dat"), calls::incrementAndGet);
            }), workers);
            assertEquals(2, calls.get());
            assertNull(AutosaveBatch.current());
        }
    }

    @Test void exceptionalDisconnectStillDrainsWritesAndClearsThreadLocals() {
        var calls = new AtomicInteger();
        var failure = new IllegalStateException("disconnect interrupted");
        try (var workers = Executors.newFixedThreadPool(3)) {
            assertSame(failure, assertThrows(IllegalStateException.class, () ->
                    AutosaveBatch.networkPass(() -> disconnect(() -> {
                        AutosaveBatch.current().write(Path.of("one.dat"), calls::incrementAndGet);
                        throw failure;
                    }), workers)));
            assertEquals(1, calls.get());
            assertNull(AutosaveBatch.current());
            disconnect(() -> assertNull(AutosaveBatch.current()));
        }
    }
}
