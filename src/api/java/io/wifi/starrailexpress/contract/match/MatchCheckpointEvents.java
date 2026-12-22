// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract.match;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.UUID;

/** Server-thread lifecycle events for match-wide or scoped time-rollback checkpoints. */
public final class MatchCheckpointEvents {
    private static final Logger LOGGER = LoggerFactory.getLogger("starrailexpress|MatchCheckpointEvents");

    private MatchCheckpointEvents() {}

    public static final Event<BeforeCapture> BEFORE_CAPTURE = EventFactory.createArrayBacked(
            BeforeCapture.class,
            listeners -> (level, windowId) -> {
                for (BeforeCapture l : listeners) {
                    try { l.beforeCheckpointCapture(level, windowId); }
                    catch (Throwable t) { fail("BEFORE_CAPTURE", t); }
                }
            });

    public static final Event<Captured> CAPTURED = EventFactory.createArrayBacked(
            Captured.class,
            listeners -> (windowId, level) -> {
                for (Captured l : listeners) {
                    try { l.onCheckpointCaptured(windowId, level); }
                    catch (Throwable t) { fail("CAPTURED", t); }
                }
            });

    public static final Event<Restored> RESTORED = EventFactory.createArrayBacked(
            Restored.class,
            listeners -> (windowId, level, restoredPlayers) -> {
                Set<UUID> safe = restoredPlayers == null ? Set.of() : Set.copyOf(restoredPlayers);
                for (Restored l : listeners) {
                    try { l.onCheckpointRestored(windowId, level, safe); }
                    catch (Throwable t) { fail("RESTORED", t); }
                }
            });

    public static final Event<Discarded> DISCARDED = EventFactory.createArrayBacked(
            Discarded.class,
            listeners -> (windowId, level) -> {
                for (Discarded l : listeners) {
                    try { l.onCheckpointDiscarded(windowId, level); }
                    catch (Throwable t) { fail("DISCARDED", t); }
                }
            });

    @SuppressWarnings("removal")
    private static void fail(String phase, Throwable t) {
        if (t instanceof VirtualMachineError e) throw e;
        if (t instanceof ThreadDeath e) throw e;
        if (t instanceof LinkageError e) throw e;
        LOGGER.error("MatchCheckpointEvents.{} listener failed", phase, t);
    }

    @FunctionalInterface public interface BeforeCapture { void beforeCheckpointCapture(ServerLevel level, UUID windowId); }
    @FunctionalInterface public interface Captured { void onCheckpointCaptured(UUID windowId, ServerLevel level); }
    @FunctionalInterface public interface Restored { void onCheckpointRestored(UUID windowId, ServerLevel level, Set<UUID> restoredPlayers); }
    @FunctionalInterface public interface Discarded { void onCheckpointDiscarded(UUID windowId, @Nullable ServerLevel level); }
}
