// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;

import java.util.UUID;

public final class PoisonRules {
    private PoisonRules() {}

    /** Only a positive countdown expires on the server. Zero is reserved for cleared poison. */
    public static int accelerate(int remaining, int reduction, int ceiling) {
        return Math.clamp((long) remaining - reduction, 1, ceiling);
    }

    /** Return the existing poisoner's override, or null to keep the original damage source. */
    public static UUID attribution(UUID poisoner, int remaining, boolean fake, UUID attacker, boolean poisonDamage) {
        if (fake || remaining <= 0 || poisoner == null) return null;
        if (attacker != null && (poisonDamage || poisoner.equals(attacker))) return null;
        return poisoner;
    }
}
