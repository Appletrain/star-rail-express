package io.wifi.starrailexpress.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SuccessfulShopEffectScopeTest {
    @Test
    void multipleEffectsFinalizeInOrderWithoutOverwriting() {
        Object buyer = new Object();
        var calls = new java.util.ArrayList<Integer>();
        var scope = SuccessfulShopEffectScope.begin(buyer);
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> calls.add(1));
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> calls.add(2));
        assertTrue(calls.isEmpty());
        scope.close();
        scope.close();
        assertEquals(java.util.List.of(1, 2), calls);
    }

    @Test
    void failingEffectCannotSkipOtherCompletionsOrLeakThreadState() {
        Object buyer = new Object();
        int[] calls = {0};
        var scope = SuccessfulShopEffectScope.begin(buyer);
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> { throw new IllegalStateException("first"); });
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> calls[0]++);
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> { throw new IllegalArgumentException("second"); });
        var error = assertThrows(IllegalStateException.class, scope::close);
        assertEquals(1, error.getSuppressed().length);
        assertEquals(1, calls[0]);
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> calls[0]++);
        assertEquals(2, calls[0]);
    }

    @Test
    void successfulEffectFinalizesAfterUpstreamCallbacksOverwriteTheCooldown() {
        Object buyer = new Object();
        int[] cooldown = { 0 };
        int[] finalizations = { 0 };
        try (var scope = SuccessfulShopEffectScope.begin(buyer)) {
            cooldown[0] = 3600;
            SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> {
                cooldown[0] = 900;
                finalizations[0]++;
            });
            cooldown[0] = 980;
            assertEquals(0, finalizations[0]);
        }
        assertEquals(900, cooldown[0]);
        assertEquals(1, finalizations[0]);
    }

    @Test
    void failedOrBlockedPurchaseDoesNotChangeCooldowns() {
        int[] cooldown = { 600 };
        try (var scope = SuccessfulShopEffectScope.begin(new Object())) {
            // No successful activation was recorded.
        }
        assertEquals(600, cooldown[0]);
    }

    @Test
    void activationOutsideTheShopFinishesImmediately() {
        int[] cooldown = { 5500 };
        SuccessfulShopEffectScope.completeSuccessfulEffect(new Object(), () -> cooldown[0] = 1800);
        assertEquals(1800, cooldown[0]);
    }

    @Test
    void anotherPlayersCooldownIsNotDeferredIntoTheBuyersPurchase() {
        int[] cooldown = { 0 };
        try (var scope = SuccessfulShopEffectScope.begin(new Object())) {
            SuccessfulShopEffectScope.completeSuccessfulEffect(new Object(), () -> cooldown[0] = 980);
            assertEquals(980, cooldown[0]);
        }
    }

    @Test
    void nestedPurchasesRestoreTheOuterScope() {
        Object buyer = new Object();
        int[] completions = { 0 };
        try (var outer = SuccessfulShopEffectScope.begin(buyer)) {
            try (var inner = SuccessfulShopEffectScope.begin(new Object())) {}
            SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> completions[0]++);
            assertEquals(0, completions[0]);
        }
        assertEquals(1, completions[0]);
    }

    @Test
    void exceptionalPurchaseStillRestoresThreadState() {
        Object buyer = new Object();
        assertThrows(IllegalStateException.class, () -> {
            try (var scope = SuccessfulShopEffectScope.begin(buyer)) {
                throw new IllegalStateException("failed callback");
            }
        });
        int[] completions = { 0 };
        SuccessfulShopEffectScope.completeSuccessfulEffect(buyer, () -> completions[0]++);
        assertEquals(1, completions[0]);
    }
}
