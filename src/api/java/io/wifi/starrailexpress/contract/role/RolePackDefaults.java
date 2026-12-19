package io.wifi.starrailexpress.contract.role;

import java.util.Objects;

/** Pack-owned defaults used by both the native role and immutable catalog projections. */
public record RolePackDefaults(int maxCount, int minPlayers, int initialCoins, String faction) {
    public RolePackDefaults {
        Objects.requireNonNull(faction);
    }

    /** An omitted JSON minimum preserves the native unrestricted sentinel. */
    public static int minimum(int decoded, boolean explicit, int nativeMinimum) {
        return !explicit && nativeMinimum <= 0 ? nativeMinimum : decoded;
    }

    public record Team(boolean innocent, boolean canUseKiller, boolean vigilanteTeam,
                       boolean neutral, boolean neutralForKiller, boolean neutralForInnocent) {
        private String faction() {
            return vigilanteTeam ? "vigilante" : innocent ? "civilian"
                    : neutralForKiller || canUseKiller ? "killer" : "loose_end";
        }
    }

    /** Same-faction variants retain their native or MODIFY-specific flags. */
    public Team resolve(Team requested) {
        if (faction.equals(requested.faction())) return requested;
        boolean vigilante = faction.equals("vigilante");
        return new Team(vigilante || faction.equals("civilian"), faction.equals("killer"),
                vigilante, faction.equals("loose_end"), false, false);
    }
}
