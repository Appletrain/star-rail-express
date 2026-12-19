// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleSpawnDataTest {
    private static RoleFileDefinition.Spawn rule(String id) throws IOException {
        var role = ResourceLocation.parse(id);
        var file = Path.of("src/main/resources/data", role.getNamespace(), "sre_roles", role.getPath() + ".json");
        var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        return RoleFileDefinition.Spawn.CODEC.parse(JsonOps.INSTANCE, json.get("spawn")).getOrThrow();
    }

    @Test
    void drawWeightDefaultsIndependentlyOfPerRoundEnableChance() throws IOException {
        assertEquals(100, rule("noellesroles:poisoner").weight());
        assertEquals(12, rule("noellesroles:poisoner").minPlayers());
        assertEquals(0, rule("noellesroles:doctor").maxCount());
        assertEquals(100, rule("noellesroles:sheriff").maxCount());
        assertEquals(2, rule("noellesroles:elf").maxCount());
        assertEquals(2, rule("noellesroles:patroller").maxCount());
    }

    @Test
    void directionalPrioritiesWorkWithoutInitializingTheGameCatalog() {
        var first = new NormalRole(ResourceLocation.parse("test:first"), 0, false, true, SRERole.MoodType.FAKE, 20, false);
        var second = new NormalRole(ResourceLocation.parse("test:second"), 0, false, true, SRERole.MoodType.FAKE, 20, false);
        first.addOpposingRole(second);
        assertTrue(first.conflictsWith(second));
        assertFalse(second.conflictsWith(first));
        assertTrue(first.getOpposingRoles().contains(second));
        assertFalse(second.getOpposingRoles().contains(first));
    }

    @Test
    void bundledConflictsIncludeCrossNamespacePairsAndResolveToRealRoles() throws IOException {
        int pairs = 0;
        for (String source : new String[] {"noellesroles:infected", "noellesroles:lost_killer",
                "noellesroles:leather_pig", "noellesroles:pelican", "noellesroles:godfather",
                "th_misc:morichika_rinnosuke", "th_redhouse:koakuma"}) {
            var own = rule(source);
            for (var target : own.incompatible()) {
                assertNotEquals(source, target.toString());
                assertNotNull(rule(target.toString()));
                pairs++;
            }
        }
        assertEquals(12, pairs);
        assertTrue(rule("noellesroles:pelican").incompatible().contains(ResourceLocation.parse("stupid_express:initiate")));
    }
}
