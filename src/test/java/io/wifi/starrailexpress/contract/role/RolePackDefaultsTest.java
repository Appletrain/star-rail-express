package io.wifi.starrailexpress.contract.role;

import io.wifi.starrailexpress.contract.role.RolePackDefaults.Team;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RolePackDefaultsTest {
    @Test void omittedMinimumRespectsOnlyNativeSentinels() {
        assertEquals(-1, RolePackDefaults.minimum(4, false, -1));
        assertEquals(0, RolePackDefaults.minimum(4, false, 0));
        assertEquals(4, RolePackDefaults.minimum(4, false, 7));
        assertEquals(4, RolePackDefaults.minimum(4, true, -1));
    }

    @Test void preserveVariantsUntilFactionChanges() {
        Team ally = new Team(false, false, false, true, true, true);
        assertSame(ally, new RolePackDefaults(1, 4, -1, "killer").resolve(ally));
        Team vigilante = new RolePackDefaults(1, 4, -1, "vigilante").resolve(ally);
        assertEquals(new Team(true, false, true, false, false, false), vigilante);
        Team neutral = new RolePackDefaults(1, 4, -1, "loose_end").resolve(vigilante);
        assertEquals(new Team(false, false, false, true, false, false), neutral);
    }
}
