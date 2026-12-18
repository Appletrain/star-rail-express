// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Server-side permission checks for involuntary coin debits and transfers into portable storage.
 * Ordinary purchases, skill costs and income remain on the existing economy paths.
 */
public final class CoinOperationApi {
    private CoinOperationApi() {}

    public enum Operation {
        THEFT, LOOT, DEPOSIT, FORCED_DEBIT, FORCED_EXCHANGE
    }

    @FunctionalInterface
    public interface Blocker {
        /** The owner pays. The initiator caused the action and may receive denial feedback. */
        boolean blocks(Operation operation, Player owner, Player initiator);
    }

    @FunctionalInterface
    public interface Withdrawal {
        void afterWithdrawal(ServerPlayer owner, int amount);
    }

    public static final Event<Blocker> BEFORE_DEBIT = EventFactory.createArrayBacked(Blocker.class,
            listeners -> (operation, owner, initiator) -> {
                for (Blocker listener : listeners) {
                    if (listener.blocks(operation, owner, initiator)) return true;
                }
                return false;
            });

    /** Only emit after the owner's stored coins have been returned and the item consumed. */
    public static final Event<Withdrawal> AFTER_WITHDRAWAL = EventFactory.createArrayBacked(Withdrawal.class,
            listeners -> (owner, amount) -> {
                for (Withdrawal listener : listeners) listener.afterWithdrawal(owner, amount);
            });

    /** Call once after target validation and before any item, debit or credit side effect. */
    public static boolean isBlocked(Operation operation, Player owner, Player initiator) {
        return BEFORE_DEBIT.invoker().blocks(operation, owner, initiator);
    }
}
