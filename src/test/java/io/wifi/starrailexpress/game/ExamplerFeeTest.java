// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExamplerFeeTest {
    private static SRERole role(String id, boolean innocent, boolean canUseKiller) {
        return new NormalRole(ResourceLocation.parse("test:" + id), 0, innocent, canUseKiller,
                SRERole.MoodType.FAKE, 200, false);
    }

    @Test void modifiedExamplerChargesKillerAndKillerNeutralFiftyAndOthersTwoHundred() {
        SRERole pureKiller = role("pure_killer", false, true);
        SRERole killerNeutralNoShop = role("killer_neutral_no_shop", false, false)
                .setNeutrals(true).setNeutralForKiller(true);
        SRERole killerNeutralWithShop = role("killer_neutral_shop", false, true)
                .setNeutrals(true).setNeutralForKiller(true);
        SRERole magician = role("magician", true, false)
                .setNeutrals(false).setNeutralForKiller(true);
        SRERole soloNeutral = role("solo_neutral", false, false)
                .setNeutrals(true).setNeutralForKiller(false);
        SRERole civilian = role("civilian", true, false);
        SRERole vigilante = role("vigilante", true, false).setVigilanteTeam(true);

        assertEquals(50, ProductionBalance.examFeeFor(true, pureKiller, false));
        assertEquals(50, ProductionBalance.examFeeFor(true, killerNeutralNoShop, false));
        assertEquals(50, ProductionBalance.examFeeFor(true, killerNeutralWithShop, false));
        assertEquals(50, ProductionBalance.examFeeFor(true, civilian, true));

        assertEquals(200, ProductionBalance.examFeeFor(true, magician, false));
        assertEquals(200, ProductionBalance.examFeeFor(true, soloNeutral, false));
        assertEquals(200, ProductionBalance.examFeeFor(true, civilian, false));
        assertEquals(200, ProductionBalance.examFeeFor(true, vigilante, false));
        assertEquals(200, ProductionBalance.examFeeFor(true, null, false));
    }

    @Test void classicExamplerKeepsFlatHundredCoinFee() {
        SRERole pureKiller = role("classic_killer", false, true);
        SRERole civilian = role("classic_civilian", true, false);
        assertEquals(100, ProductionBalance.examFeeFor(false, pureKiller, false));
        assertEquals(100, ProductionBalance.examFeeFor(false, civilian, false));
    }
}
