// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.component;

import io.wifi.starrailexpress.api.RoundRules.ModifierRound;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.agmas.harpymodloader.component.ModifierSources.*;
import static org.junit.jupiter.api.Assertions.*;

class ModifierSourcesTest {
    private final UUID player = UUID.randomUUID();
    private final ModifierRound round = new ModifierRound(UUID.randomUUID(), 1, "minecraft:overworld");
    private final Key key = new Key(round, player, ResourceLocation.parse("western_cowboy:gigantism"));
    private final Grant role = new Grant(ResourceLocation.parse("cheeserolepack:otaku"), UUID.randomUUID());
    private final ModifierSources sources = new ModifierSources();

    @Test void roleFirstThenAdminOnlyChangesTheEffectiveStateTwice() {
        assertTrue(sources.claim(key, role, false));
        assertFalse(sources.claim(key, ADMIN, true));
        assertFalse(sources.release(key, role, true));
        assertFalse(sources.release(key, role, true));
        assertTrue(sources.release(key, ADMIN, true));
        assertFalse(sources.release(key, ADMIN, false));
    }

    @Test void externalFirstAndRepeatedRoleClaimsRemainIndependent() {
        for (Grant grant : new Grant[]{LEGACY, ADMIN, RANDOM}) {
            assertTrue(sources.claim(key, grant, false));
            assertFalse(sources.claim(key, role, true));
            assertFalse(sources.claim(key, role, true));
            assertFalse(sources.release(key, grant, true));
            assertTrue(sources.release(key, role, true));
            assertFalse(sources.release(key, role, false));
        }
    }

    @Test void oldNbtAndDistinctGrantsSurviveOneRelease() {
        assertFalse(sources.claim(key, role, true));
        var second = new Grant(role.provider(), UUID.randomUUID());
        assertFalse(sources.claim(key, second, true));
        assertFalse(sources.release(key, role, true));
        assertFalse(sources.release(key, second, true));
        assertTrue(sources.release(key, LEGACY, true));
    }

    @Test void openingRollOnlyReplacesTheRandomGrantInTheCurrentRound() {
        sources.claim(key, role, false);
        sources.claim(key, RANDOM, true);
        assertTrue(sources.keepForAssignment(key));
        assertFalse(sources.has(key, RANDOM));
        assertTrue(sources.has(key, role));
        sources.discardPreviousRounds(new ModifierRound(round.serverId(), 2, round.dimension()));
        assertFalse(sources.keepForAssignment(key));
    }

    @Test void fullClearRevokesClaimsAndOldRoundCannotReleaseTheNewOne() {
        sources.claim(key, role, false);
        sources.claim(key, RANDOM, true);
        sources.clear(key);
        assertFalse(sources.has(key, role));
        var next = new Key(new ModifierRound(round.serverId(), 2, round.dimension()), player, key.modifier());
        assertTrue(sources.claim(next, role, false));
        assertFalse(sources.release(key, role, false));
        assertTrue(sources.release(next, role, true));
    }
}
