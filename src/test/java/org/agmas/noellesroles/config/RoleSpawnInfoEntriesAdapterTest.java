// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.config;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoleSpawnInfoEntriesAdapterTest {
    private static final ResourceLocation OLD = ResourceLocation.parse("old:role");
    private static final ResourceLocation NEW = ResourceLocation.parse("addon:role");
    private static final String LEGACY = """
            {"key":"old:role","value":{"maxSpawn":0,"map":["night"]}}
            """;
    private static final String CURRENT = """
            {"key":"addon:role","value":{"maxSpawn":3}}
            """;

    private static void load(Map<ResourceLocation, SpawnInfo> roles, String entries) {
        RoleSpawnInfoEntriesAdapter.applyEntries(JsonParser.parseString("[" + entries + "]").getAsJsonArray(),
                roles, Map.of(OLD, NEW), new Gson()::fromJson);
    }

    @Test
    void migrateOnlyUnclaimedLegacyIdsToInstalledRoles() {
        var roles = new HashMap<ResourceLocation, SpawnInfo>();
        load(roles, LEGACY);
        assertEquals(0, roles.size());
        roles.put(NEW, new SpawnInfo());
        load(roles, LEGACY);
        assertEquals(0, roles.get(NEW).maxSpawn);
        assertEquals("night", roles.get(NEW).map.getFirst());
        assertEquals(1, roles.size());
        roles.put(OLD, new SpawnInfo());
        roles.put(NEW, new SpawnInfo());
        load(roles, LEGACY);
        assertEquals(0, roles.get(OLD).maxSpawn);
        assertEquals(1, roles.get(NEW).maxSpawn);
    }

    @Test
    void explicitSettingsWinInEitherOrder() {
        var roles = new HashMap<ResourceLocation, SpawnInfo>();
        roles.put(NEW, new SpawnInfo());
        load(roles, LEGACY + "," + CURRENT);
        assertEquals(3, roles.get(NEW).maxSpawn);
        load(roles, CURRENT + "," + LEGACY);
        assertEquals(3, roles.get(NEW).maxSpawn);
    }
}
