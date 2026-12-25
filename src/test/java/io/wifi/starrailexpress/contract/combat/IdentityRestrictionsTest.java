package io.wifi.starrailexpress.contract.combat;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IdentityRestrictionsTest {
    private static final String FIRST = "test:first";
    private static final String SECOND = "test:second";

    @Test void releasesAreScopedToSourceAndDeathAndOnlySyncVisibilityChanges() {
        IdentityRestrictions.register(FIRST);
        IdentityRestrictions.register(SECOND);
        int[] syncs = {0};
        var flags = new IdentityRestrictions(() -> syncs[0]++);
        flags.set(FIRST, true, 1);
        flags.set(SECOND, true, 1);
        flags.set(FIRST, true, 2);
        flags.set(FIRST, false, 1);
        assertEquals(2, flags.deathNumber(FIRST));
        assertEquals(2, syncs[0]);
        flags.set(SECOND, false, 1);
        assertTrue(flags.hidden(false));
        flags.set(FIRST, false, 2);
        assertTrue(flags.hidden(true));
        assertFalse(flags.hidden(false));
        assertEquals(4, syncs[0]);
    }

    @Test void oldBooleanSnapshotsNeedNoServerDeathCounters() {
        IdentityRestrictions.register(FIRST);
        var flags = new IdentityRestrictions(() -> fail("reading a packet must not echo it"));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(FIRST, true);
        flags.read(tag);
        assertTrue(flags.includes(FIRST));
        assertEquals(0, flags.deathNumber(FIRST));
        flags.read(new CompoundTag());
        assertFalse(flags.hidden(false));
    }

    @Test void timedRestrictionsSyncRelativeRemainingAndExpireCleanly() {
        IdentityRestrictions.register(FIRST);
        IdentityRestrictions.register(SECOND);
        int[] syncs = {0};
        var server = new IdentityRestrictions(() -> syncs[0]++);
        server.set(FIRST, true, 1, 1300L);
        assertEquals(1, syncs[0]);
        assertTrue(server.hidden(false, 1000L));
        assertEquals(300L, server.remainingTicks(1000L));
        assertTrue(server.hidden(false, 1299L));
        assertFalse(server.hidden(false, 1300L));
        assertEquals(0L, server.remainingTicks(1300L));

        // Same death number and same expiry must not re-sync
        server.set(FIRST, true, 1, 1300L);
        assertEquals(1, syncs[0]);

        // Relative wire sync survives server/client gameTime skew
        CompoundTag packet = new CompoundTag();
        server.write(packet, 1000L);
        var client = new IdentityRestrictions(() -> fail("reading a packet must not echo it"));
        client.read(packet, 5000L);
        assertTrue(client.hidden(false, 5000L));
        assertEquals(300L, client.remainingTicks(5000L));
        assertTrue(client.hidden(false, 5299L));
        assertFalse(client.hidden(false, 5300L));
        assertEquals(0L, client.remainingTicks(5300L));

        // Indefinite source dominates timed source for display (-1)
        server.set(SECOND, true, 1);
        assertEquals(-1L, server.remainingTicks(1000L));

        // Clearing removes #remaining key cleanly
        server.set(FIRST, false, 1);
        server.set(SECOND, false, 1);
        CompoundTag cleared = new CompoundTag();
        server.write(cleared, 1000L);
        assertFalse(cleared.contains(FIRST + "#remaining"));
        assertFalse(cleared.getBoolean(FIRST));
        client.read(cleared, 5050L);
        assertFalse(client.hidden(false, 5050L));
    }
}
