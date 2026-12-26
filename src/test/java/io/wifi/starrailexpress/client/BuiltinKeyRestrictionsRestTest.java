// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuiltinKeyRestrictionsRestTest {

    @Test
    void restingSpectatorSkillKeyAllowanceRespectsRoleAndBlockingEffects() {
        // Resting spectator-capable role (e.g. dead Fool) with only rest-area SKILL_BANED is allowed.
        assertTrue(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(true, false, true, true));

        // Cross-dimension rest where client role cache is null defers authority to the server.
        assertTrue(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(true, false, false, false));

        // Known non-spectator-skill roles remain suppressed client-side while resting.
        assertFalse(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(true, false, true, false));

        // Non-resting players with SKILL_BANED remain suppressed.
        assertFalse(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(false, false, true, true));
        assertFalse(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(false, false, false, false));

        // Hard blocking effects (OTHERWORLD_AURA / TAROT_ASSEMBLY / GHOST_CURSE / SKILL_FREEZED) always suppress.
        assertFalse(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(true, true, true, true));
        assertFalse(BuiltinKeyRestrictions.shouldAllowRestingSpectatorSkillKey(true, true, false, false));
    }
}
