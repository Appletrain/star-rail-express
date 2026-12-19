package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleAssetsTest {
    private static final ResourceLocation ROLE = ResourceLocation.parse("example:porter");

    private static RoleAssets parse(String text) {
        return RoleAssets.decode(ROLE, JsonParser.parseString(text).getAsJsonObject(), "file/test.zip");
    }

    @Test void allBuiltInResourcesDecodeUsingTheRuntimeParser() throws Exception {
        Path assets = Path.of("src/main/resources/assets");
        try (var paths = Files.walk(assets)) {
            var files = paths.map(assets::relativize)
                    .filter(p -> p.getNameCount() > 2 && p.getName(1).toString().equals("sre_roles"))
                    .filter(p -> p.toString().endsWith(".json")).toList();
            assertFalse(files.isEmpty());
            for (var file : files) {
                String path = file.subpath(2, file.getNameCount()).toString().replace('\\', '/');
                var id = ResourceLocation.fromNamespaceAndPath(file.getName(0).toString(), path.substring(0, path.length() - 5));
                var json = JsonParser.parseString(Files.readString(assets.resolve(file))).getAsJsonObject();
                assertDoesNotThrow(() -> RoleAssets.decode(id, json, "builtin"), file.toString());
            }
        }
    }

    @Test void assetsDecodeWithoutAClientOrBootstrap() {
        var asset = parse("""
                {"theme":{"primary_color":"#bBaA54","ticket_stamp_angle_deg":6.5,"brass_border_variant":"VIGILANTE_GOLD"},
                 "textures":{"portrait":"example:portrait.png","badge_icon":"example:badge.png"},
                 "sounds":{"reveal_stinger":"example:reveal","skill_activate":"example:activate"},
                 "hud_widget":"example:porter_hud","fog_override":[0.1, 0.3, 0.5],"post_shader":"example:mist"}
                """);
        assertEquals("file/test.zip", asset.sourcePack());
        assertEquals(0xBBAA54, asset.color());
        assertEquals(6.5F, asset.ticketStampAngleDeg());
        assertEquals(RoleAssets.BrassBorderVariant.VIGILANTE_GOLD, asset.brassBorderVariant());
        assertEquals("example:portrait.png", asset.portrait().toString());
        assertEquals("example:badge.png", asset.badge().toString());
        assertEquals("example:reveal", asset.revealStinger().toString());
        assertEquals("example:activate", asset.skillActivate().toString());
        assertEquals("example:porter_hud", asset.hud().toString());
        assertEquals(new RoleAssets.Fog(0.1F, 0.3F, 0.5F), asset.fogOverride());
        assertEquals("example:mist", asset.postShader().toString());
    }

    @Test void defaultsAndValidationFollowTheClientSchema() {
        var asset = parse("{}");
        assertEquals(-11.0F, asset.ticketStampAngleDeg());
        assertEquals(RoleAssets.BrassBorderVariant.STANDARD_BRASS, asset.brassBorderVariant());
        assertEquals("role.example.porter.name", asset.name());
        assertNull(asset.revealStinger());
        assertTrue(RoleAssets.audit(ROLE).isEmpty());
        assertThrows(JsonParseException.class, () -> parse("{\"sounds\":{\"skill_activate\":\"unnamed\"}}"));
        assertThrows(JsonParseException.class, () -> parse("{\"theme\":{\"ticket_stamp_angle_deg\":\"7\"}}"));
        assertThrows(JsonParseException.class, () -> parse("{\"theme\":{\"brass_border_variant\":\"INVALID\"}}"));
        assertThrows(JsonParseException.class, () -> parse("{\"server_only\":true}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"fog_override\":[1,1,2]}"));
    }
}
