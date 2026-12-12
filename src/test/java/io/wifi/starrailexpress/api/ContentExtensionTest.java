package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.api.SkillExecutionService.Result;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ContentExtensionTest {
    @Test
    void requiredEntriesFailEarlyAndCannotBeReplaced() {
        var registry = new ExtensionRegistry<String>();
        var id = ResourceLocation.parse("probe:first");
        assertThrows(IllegalStateException.class, () -> registry.require(id));
        assertThrows(NullPointerException.class, () -> registry.register(id, null));
        registry.register(id, "original");
        registry.require(id);
        assertThrows(IllegalArgumentException.class, () -> registry.register(id, "replacement"));
        registry.register(ResourceLocation.parse("probe:second"), "other");
        assertEquals(List.of("original", "other"), List.copyOf(registry.ordered()));
    }

    @Test
    void targetIsRoleScopedAndFallbackStopsOnAnUnconfirmedResult() {
        var role = ResourceLocation.parse("probe:target");
        var target = UUID.randomUUID();
        assertEquals(Result.UNHANDLED, SkillExtensions.targeted(role, null, target));
        SkillExtensions.registerTarget(role, (player, uuid) -> Result.handled(uuid.equals(target)));
        assertEquals(Result.SUCCESS, SkillExtensions.targeted(role, null, target));
        assertEquals(Result.REJECTED, SkillExtensions.targeted(role, null, UUID.randomUUID()));
        var calls = new ArrayList<Result>();
        for (var result : List.of(Result.UNHANDLED, Result.UNCONFIRMED, Result.SUCCESS)) {
            SkillExtensions.registerFallback(ResourceLocation.parse("probe:" + result.ordinal()), player -> {
                calls.add(result);
                return result;
            });
        }
        assertEquals(Result.UNCONFIRMED, SkillExtensions.fallback(null));
        assertEquals(List.of(Result.UNHANDLED, Result.UNCONFIRMED), calls);
    }

    @Test
    void coreDoesNotLinkTheMigratedRoleImplementations() throws IOException {
        for (var name : List.of("api/RoleSkill", "api/SkillExecutionService", "api/SkillExtensions",
                "api/RoundCleanup", "game/GameUtils", "cca/SREGameWorldComponent")) {
            try (var stream = getClass().getResourceAsStream("/io/wifi/starrailexpress/" + name + ".class")) {
                assertNotNull(stream);
                var constants = new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
                assertFalse(constants.contains("SingerPlayerComponent"), name);
                if (name.startsWith("api/")) assertFalse(constants.contains("org/agmas/noellesroles/"), name);
            }
        }
    }
}
