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
}
