package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static io.wifi.starrailexpress.api.registry.RoleDataPackReloadListener.*;
import static org.junit.jupiter.api.Assertions.*;

final class RolePackTest {
    private static JsonObject json(String input) { return JsonParser.parseString(input).getAsJsonObject(); }

    @Test void mergeIsPerComponentAndPreservesTheLowerLayer() {
        var base = json("""
                {"faction":"starrailexpress:civilian","spawn":{"weight":50,"min_players":8},
                 "components":{"x:shop":{"price":5,"item":"x:a"},"x:sight":{},"x:audio":{}}}
                """);
        var before = base.deepCopy();
        var merged = merge(base, json("""
                {"load_mode":"merge","spawn":{"weight":20},"components":{"x:shop":{"price":7},"x:sight":null}}
                """));
        assertEquals(before, base);
        assertEquals(json("""
                {"faction":"starrailexpress:civilian","spawn":{"weight":20,"min_players":8},
                 "components":{"x:shop":{"price":7},"x:audio":{}}}
                """), merged);
    }

    @Test void disabledCanBeReplacedButCannotReceiveAnOrphanPatch() {
        var role = json("{\"faction\":\"starrailexpress:killer\"}");
        var removed = merge(role, json("{\"load_mode\":\"disabled\"}"));
        assertNull(removed);
        assertThrows(IllegalArgumentException.class, () -> merge(removed, json("{\"load_mode\":\"merge\"}")));
        assertEquals(role, merge(removed, role));
        assertThrows(IllegalArgumentException.class, () -> merge(role, json("{\"load_mode\":\"modifiy\"}")));
        assertEquals(ResourceLocation.parse("example:one/two"), key(ResourceLocation.parse("example:sre_roles/one/two.json")));
    }

    @Test void defaultsAndInvalidFieldsAreDecodedWithoutFabric() {
        var codec = RoleFileDefinition.CODEC;
        var good = json("{\"faction\":\"starrailexpress:civilian\"}");
        var def = codec.parse(JsonOps.INSTANCE, good).getOrThrow();
        assertEquals(100, def.spawn().weight());
        assertEquals(4, def.spawn().minPlayers());
        assertEquals(1, def.spawn().maxCount());
        assertTrue(codec.parse(JsonOps.INSTANCE, json("{}")).error().isPresent());
        for (var bad : new String[]{"{\"spawn\":{\"weight\":-1}}", "{\"spawn\":{\"min_players\":0}}",
                "{\"skills\":[{\"slot\":\"wrong\",\"handler\":\"example:heal\"}]}"}) {
            var malformed = json(bad);
            malformed.add("faction", good.get("faction"));
            assertTrue(codec.parse(JsonOps.INSTANCE, malformed).error().isPresent(), bad);
        }
    }
}
