// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.shop.OfferKey;
import io.wifi.starrailexpress.shop.ShopPurchaseCooldownTracker;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShopRoundTest {
    private final ResourceLocation role = ResourceLocation.parse("alpha:watch");
    private final OfferKey first = new OfferKey(role, "refresh");
    private final OfferKey second = new OfferKey(role, "extend");

    @Test void duplicateExpiredOrWrongOwnerOrdersCannotExecute() {
        var quotes = new ShopRound.Quotes();
        var account = new ShopRound.Account();
        assertTrue(quotes.refresh(account, role, 7, 1));
        var original = quotes.current();
        assertFalse(quotes.refresh(account, role, 7, 2));
        assertFalse(quotes.consume(original, new ShopRound.Account(), role, 7, 2));
        assertFalse(quotes.consume(original, account, ResourceLocation.parse("beta:watch"), 7, 2));
        assertFalse(quotes.consume(original, account, role, 8, 2));
        assertTrue(quotes.consume(original, account, role, 7, 2));
        assertFalse(quotes.consume(original, account, role, 7, 2));
        assertTrue(quotes.refresh(account, role, 7, 2));
        assertNotEquals(original, quotes.current());
        assertFalse(quotes.consume(original, account, role, 7, 2));
        assertFalse(quotes.consume(quotes.current(), account, role, 7, 2 + ShopRound.Quotes.LIFETIME_TICKS));
        assertTrue(quotes.refresh(account, role, 7, 2 + ShopRound.Quotes.LIFETIME_TICKS));
        var token = quotes.current();
        assertTrue(quotes.refresh(account, role, 8, 3 + ShopRound.Quotes.LIFETIME_TICKS));
        assertFalse(quotes.consume(token, account, role, 8, 3 + ShopRound.Quotes.LIFETIME_TICKS));
    }

    @Test void roleChangeReorderReconnectAndNextMatchKeepCorrectAllowance() {
        var round = new ShopRound();
        UUID buyer = UUID.randomUUID();
        var account = round.account(buyer);
        assertTrue(account.enter());
        assertFalse(account.enter());
        account.commit(first);
        account.leave();
        assertTrue(account.enter());
        account.leave();
        assertFalse(round.account(buyer).available(first, 1));
        assertTrue(account.available(second, 1));
        assertTrue(account.available(new OfferKey(ResourceLocation.parse("beta:watch"), "refresh"), 1));
        assertTrue(round.account(UUID.randomUUID()).available(first, 1));
        assertTrue(new ShopRound().account(buyer).available(first, 1));
        account.requireReview(second);
        assertFalse(account.available(second, Integer.MAX_VALUE));
        assertTrue(account.available(first, 2));
    }

    @Test void restoreAndDowngradePreserveLegacyBalanceAndCooldownWithoutReusingATicket() {
        var old = new CompoundTag();
        old.putInt("Balance", -50);
        var cooldown = new ShopPurchaseCooldownTracker();
        var clock = ResourceLocation.parse("minecraft:clock");
        cooldown.addCooldown(clock, 100);
        cooldown.writeToNbt(old, "PurchaseCooldowns");
        var backup = old.copy();
        var account = new ShopRound.Account();
        account.disconnect(new ShopRound.Snapshot(role, 200, old.copy()));
        var restored = account.reconnect();
        assertNull(account.reconnect());
        var state = restored.values();
        assertEquals(-50, state.getInt("Balance"));
        cooldown.readFromNbt(state, "PurchaseCooldowns");
        cooldown.advance(220 - restored.tick());
        assertEquals(80, cooldown.getRemainingTicks(clock));
        cooldown.addCooldown(second.cooldown(clock), 300);
        cooldown.writeToNbt(state, "PurchaseCooldowns");
        assertFalse(state.contains("OfferTicket"));
        assertNotEquals(backup, state);
        assertEquals(backup, old);
        cooldown.readFromNbt(backup, "PurchaseCooldowns");
        assertEquals(100, cooldown.getRemainingTicks(clock));
        assertFalse(cooldown.isOnCooldown(second.cooldown(clock)));
    }

    @Test void replayOfferIsOneShotAndBoundToTheExistingScopedCall() {
        UUID buyer = UUID.randomUUID();
        try (var scope = SuccessfulShopEffectScope.begin(buyer)) {
            scope.expectStoreReplay(buyer, first);
            assertNull(SuccessfulShopEffectScope.consumeStoreReplay(UUID.randomUUID()));
            assertEquals(first, SuccessfulShopEffectScope.consumeStoreReplay(buyer));
            assertNull(SuccessfulShopEffectScope.consumeStoreReplay(buyer));
            scope.expectStoreReplay(buyer, second);
        }
        assertNull(SuccessfulShopEffectScope.consumeStoreReplay(buyer));
    }
}
