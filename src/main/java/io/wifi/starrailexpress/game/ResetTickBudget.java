// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import java.util.function.LongSupplier;

/**
 * Shared main-thread soft time budget for map-reset phases running within a single server tick.
 *
 * <p>Individual phases (template bake, diff restore, stateful block reset) each apply their own
 * soft budget capped by the remaining shared tick budget so chained or co-scheduled reset steps
 * cannot stack into a multi-phase tick spike.</p>
 */
public final class ResetTickBudget {
    public static final long DEFAULT_SHARED_TICK_BUDGET_NS = 5_000_000L;
    public static final long DEFAULT_BAKE_BUDGET_NS = 2_500_000L;
    public static final long DEFAULT_RESTORE_BUDGET_NS = 4_000_000L;
    public static final long DEFAULT_STATEFUL_RESET_BUDGET_NS = 2_000_000L;

    private static volatile LongSupplier nanoTimeSource = System::nanoTime;
    private static volatile long sharedTickBudgetNs = DEFAULT_SHARED_TICK_BUDGET_NS;
    private static volatile long bakeBudgetNs = DEFAULT_BAKE_BUDGET_NS;
    private static volatile long restoreBudgetNs = DEFAULT_RESTORE_BUDGET_NS;
    private static volatile long statefulResetBudgetNs = DEFAULT_STATEFUL_RESET_BUDGET_NS;

    private static final ThreadLocal<TickSlice> CURRENT_TICK = new ThreadLocal<>();

    private ResetTickBudget() {}

    public static final class TickSlice {
        final long startNs;
        final long deadlineNs;
        int depth;

        TickSlice(long startNs, long budgetNs) {
            this.startNs = startNs;
            this.deadlineNs = startNs + Math.max(1L, budgetNs);
            this.depth = 1;
        }

        public long deadlineNs() {
            return deadlineNs;
        }

        public long remainingNs() {
            return deadlineNs - nanoTime();
        }

        public boolean hasRemaining() {
            return remainingNs() > 0L;
        }

        public long elapsedNs() {
            return Math.max(0L, nanoTime() - startNs);
        }
    }

    public static long nanoTime() {
        return nanoTimeSource.getAsLong();
    }

    public static TickSlice beginTick() {
        TickSlice existing = CURRENT_TICK.get();
        if (existing != null) {
            existing.depth++;
            return existing;
        }
        TickSlice created = new TickSlice(nanoTime(), sharedTickBudgetNs);
        CURRENT_TICK.set(created);
        return created;
    }

    public static void endTick() {
        TickSlice existing = CURRENT_TICK.get();
        if (existing == null) {
            return;
        }
        if (--existing.depth <= 0) {
            CURRENT_TICK.remove();
        }
    }

    public static TickSlice currentTick() {
        return CURRENT_TICK.get();
    }

    /**
     * Computes the effective deadline for a phase starting now: the earlier of
     * {@code now + phaseBudgetNs} and the active shared tick deadline (if any).
     */
    public static long phaseDeadlineNs(long phaseBudgetNs) {
        long now = nanoTime();
        long phaseDeadline = now + Math.max(1L, phaseBudgetNs);
        TickSlice slice = CURRENT_TICK.get();
        if (slice == null) {
            return phaseDeadline;
        }
        return Math.min(phaseDeadline, slice.deadlineNs);
    }

    public static boolean hasSharedRemaining() {
        TickSlice slice = CURRENT_TICK.get();
        return slice == null || slice.hasRemaining();
    }

    public static long sharedTickBudgetNs() {
        return sharedTickBudgetNs;
    }

    public static long bakeBudgetNs() {
        return bakeBudgetNs;
    }

    public static long restoreBudgetNs() {
        return restoreBudgetNs;
    }

    public static long statefulResetBudgetNs() {
        return statefulResetBudgetNs;
    }

    /** Package-private hook for deterministic unit tests. */
    static void configureForTesting(LongSupplier clock, long sharedNs, long bakeNs, long restoreNs, long statefulNs) {
        nanoTimeSource = clock != null ? clock : System::nanoTime;
        sharedTickBudgetNs = Math.max(1L, sharedNs);
        bakeBudgetNs = Math.max(1L, bakeNs);
        restoreBudgetNs = Math.max(1L, restoreNs);
        statefulResetBudgetNs = Math.max(1L, statefulNs);
    }

    static void resetDefaultsForTesting() {
        CURRENT_TICK.remove();
        nanoTimeSource = System::nanoTime;
        sharedTickBudgetNs = DEFAULT_SHARED_TICK_BUDGET_NS;
        bakeBudgetNs = DEFAULT_BAKE_BUDGET_NS;
        restoreBudgetNs = DEFAULT_RESTORE_BUDGET_NS;
        statefulResetBudgetNs = DEFAULT_STATEFUL_RESET_BUDGET_NS;
    }
}
