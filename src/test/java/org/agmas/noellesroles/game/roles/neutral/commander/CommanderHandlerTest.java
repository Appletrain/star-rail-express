// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.commander;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommanderHandlerTest {
    private static final ResourceLocation MAGICIAN_ID =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "magician");
    private static final ResourceLocation THE_FOOL_ID =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "the_fool");

    private static SRERole role(ResourceLocation id, boolean innocent, boolean killer, boolean neutralForKiller) {
        return new NormalRole(id, 0xFFFFFF, innocent, killer, SRERole.MoodType.REAL, 200, false)
                .setNeutralForKiller(neutralForKiller);
    }

    @Test
    void magicianCanUseCommanderKillerChannelWithoutBecomingKillerNeutral() {
        SRERole magician = role(MAGICIAN_ID, true, false, false);

        assertFalse(magician.canUseKiller());
        assertFalse(magician.isNeutralForKiller());
        assertTrue(CommanderHandler.canUseKillerChannel(magician),
                "Magician must be allowed in the Commander killer channel");
    }

    @Test
    void killerAndKillerNeutralRemainAllowedWhileOtherInnocentsStayExcluded() {
        SRERole killer = role(ResourceLocation.fromNamespaceAndPath("test", "killer"), false, true, false);
        SRERole killerNeutral = role(ResourceLocation.fromNamespaceAndPath("test", "neutral_killer"), false, false, true);
        SRERole civilian = role(ResourceLocation.fromNamespaceAndPath("test", "civilian"), true, false, false);
        SRERole fool = role(THE_FOOL_ID, true, false, false);

        assertTrue(CommanderHandler.canUseKillerChannel(killer));
        assertTrue(CommanderHandler.canUseKillerChannel(killerNeutral));
        assertFalse(CommanderHandler.canUseKillerChannel(civilian));
        assertFalse(CommanderHandler.canUseKillerChannel(fool));
        assertFalse(CommanderHandler.canUseKillerChannel(null));
    }
}
