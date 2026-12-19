// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleHandlerCodecTest {
    private static final ResourceLocation FIRST = ResourceLocation.parse("example:first");
    private static final ResourceLocation SECOND = ResourceLocation.parse("example:second");

    @Test
    void decodeAndEncodeResolveByIdentityEvenWhenHandlersCompareEqual() {
        record Handler() {}
        var first = new Handler();
        var second = new Handler();
        var codec = RoleInteractionHooks.handlerCodec(Map.of(FIRST, first, SECOND, second));
        var json = JsonParser.parseString("""
                {"handler":"example:second"}
                """);
        assertSame(second, codec.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertEquals(json, codec.encodeStart(JsonOps.INSTANCE, second).getOrThrow());
        assertTrue(codec.encodeStart(JsonOps.INSTANCE, new Handler()).error().isPresent());
    }

    @Test
    void missingOrUnknownIdsAndAmbiguousRegistrationsFail() {
        var handler = new Object();
        var codec = RoleInteractionHooks.handlerCodec(Map.of(FIRST, handler));
        assertTrue(codec.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).error().isPresent());
        var unknown = JsonParser.parseString("""
                {"handler":"example:unknown"}
                """);
        assertTrue(codec.parse(JsonOps.INSTANCE, unknown).error().isPresent());
        assertThrows(IllegalArgumentException.class,
                () -> RoleInteractionHooks.handlerCodec(Map.of(FIRST, handler, SECOND, handler)));
    }
}
