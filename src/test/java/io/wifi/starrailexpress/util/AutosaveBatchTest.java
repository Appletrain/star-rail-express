// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.UncheckedIOException;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AutosaveBatchTest {
    @Test void ordersWritesAndFinishesBeforeReturning(@TempDir Path dir) throws Exception {
        try (var pool = Executors.newFixedThreadPool(3)) {
            var count = new AtomicInteger();
            AutosaveBatch.run(() -> {
                var batch = AutosaveBatch.current();
                for (int i = 0; i < 100; i++) {
                    int step = i;
                    batch.write(dir.resolve(step % 2 == 0 ? "stats/one.json" : "playerdata/one.dat"), () -> {
                        assertNull(AutosaveBatch.current());
                        assertEquals(step, count.getAndIncrement());
                    });
                }
                AutosaveBatch.synchronous(() -> {
                    assertEquals(100, count.get());
                    assertNull(AutosaveBatch.current());
                });
                assertSame(batch, AutosaveBatch.current());
                try (var out = batch.writer(dir.resolve("progress"), StandardCharsets.UTF_8,
                        new java.nio.file.OpenOption[0])) {
                    out.write("测试");
                } catch (IOException e) { throw new UncheckedIOException(e); }
            }, pool);
            assertEquals(100, count.get());
            assertEquals("测试", Files.readString(dir.resolve("progress")));
            assertNull(AutosaveBatch.current());
        }
    }

    @Test void nestedSaveWaitsForEarlierWritesAndRestoresOuterBatch() {
        try (var pool = Executors.newFixedThreadPool(3)) {
            var count = new AtomicInteger();
            AutosaveBatch.run(() -> {
                var batch = AutosaveBatch.current();
                batch.write(Path.of("one.dat"), count::incrementAndGet);
                AutosaveBatch.run(() -> {
                    assertEquals(1, count.get());
                    assertNotSame(batch, AutosaveBatch.current());
                    AutosaveBatch.current().write(Path.of("one.dat"), count::incrementAndGet);
                }, pool);
                assertSame(batch, AutosaveBatch.current());
                assertEquals(2, count.get());
            }, pool);
        }
    }

    @Test void drainsOnFailureAndHandlesStoppedExecutor() {
        var count = new AtomicInteger();
        assertThrows(IllegalArgumentException.class, () -> AutosaveBatch.run(() -> {
            AutosaveBatch.current().write(Path.of("dummy"), count::incrementAndGet);
            throw new IllegalArgumentException();
        }, task -> { throw new RejectedExecutionException(); }));
        assertEquals(1, count.get());
        assertNull(AutosaveBatch.current());
    }
}
