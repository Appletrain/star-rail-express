package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.shop.OfferKey;
import java.util.UUID;

/** Finalizes a successful skill's personal cooldown after the complete purchase callback. */
public final class SuccessfulShopEffectScope implements AutoCloseable {
    private static final ThreadLocal<SuccessfulShopEffectScope> CURRENT = new ThreadLocal<>();

    private boolean closed;
    private final Object buyer;
    private final SuccessfulShopEffectScope previous;
    private final java.util.List<Runnable> completions = new java.util.ArrayList<>();
    private UUID replayBuyer;
    private OfferKey replayOffer;

    private SuccessfulShopEffectScope(Object buyer) {
        this.buyer = buyer;
        previous = CURRENT.get();
        CURRENT.set(this);
    }

    public static SuccessfulShopEffectScope begin(Object buyer) {
        return new SuccessfulShopEffectScope(buyer);
    }

    /** Retain the original replay call descriptor used by existing accounting integrations. */
    public void expectStoreReplay(UUID player, OfferKey key) {
        replayBuyer = player;
        replayOffer = key;
    }

    public static OfferKey consumeStoreReplay(UUID player) {
        var scope = CURRENT.get();
        if (scope == null || player == null || !player.equals(scope.replayBuyer)) return null;
        var key = scope.replayOffer;
        scope.replayOffer = null;
        return key;
    }

    public void discardPendingEffects() { completions.clear(); }

    public static void completeSuccessfulEffect(Object actor, Runnable completion) {
        SuccessfulShopEffectScope scope = CURRENT.get();
        if (scope != null && scope.buyer == actor) {
            scope.completions.add(completion);
        } else {
            completion.run();
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
        RuntimeException failure = null;
        for (Runnable completion : completions) {
            try { completion.run(); }
            catch (RuntimeException error) {
                if (failure == null) failure = error; else failure.addSuppressed(error);
            }
        }
        completions.clear();
        if (failure != null) throw failure;
    }
}
