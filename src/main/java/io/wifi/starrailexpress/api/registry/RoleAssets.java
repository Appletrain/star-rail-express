package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;

/** Presentation values supplied exclusively by the client resource listener. */
public record RoleAssets(int color, String name, String intro, String announcement, ResourceLocation hud,
                         ResourceLocation badge, ResourceLocation portrait, Fog fogOverride, ResourceLocation postShader,
                         float ticketStampAngleDeg, BrassBorderVariant brassBorderVariant,
                         ResourceLocation revealStinger, ResourceLocation skillActivate, String sourcePack) {
    public enum BrassBorderVariant { STANDARD_BRASS, CRIMSON_KILLER, VELVET_NEUTRAL, VIGILANTE_GOLD }

    public record Fog(float red, float green, float blue) {
        public Fog {
            if (!valid(red) || !valid(green) || !valid(blue)) throw new IllegalArgumentException("fog_override");
        }
        private static boolean valid(float channel) { return channel >= 0.0F && channel <= 1.0F; }
    }
    private record Snapshot(Map<ResourceLocation, RoleAssets> values, Map<ResourceLocation, List<String>> issues) {}
    private static volatile Snapshot snapshot;

    public static void apply(Map<ResourceLocation, RoleAssets> next, Map<ResourceLocation, List<String>> diagnostics) {
        var issues = new HashMap<ResourceLocation, List<String>>();
        diagnostics.forEach((id, warnings) -> issues.put(id, List.copyOf(warnings)));
        snapshot = new Snapshot(Map.copyOf(next), Map.copyOf(issues));
    }

    public static RoleAssets get(ResourceLocation id) {
        var current = snapshot;
        return current == null || id == null ? null : current.values.get(id);
    }

    /** An unloaded client and a dedicated server have no local asset diagnostics. */
    public static List<String> audit(ResourceLocation id) {
        var current = snapshot;
        if (current == null || id == null) return List.of();
        var issues = current.issues.get(id);
        if (issues != null) return issues;
        return current.values.containsKey(id) ? List.of()
                : List.of("Missing assets/" + id.getNamespace() + "/sre_roles/" + id.getPath() + ".json");
    }

    private static final Set<String> ROOT = Set.of("$schema", "theme", "textures", "sounds", "localization",
            "hud_widget", "fog_override", "post_shader");

    /** Shared with the headless schema tests. A rejected resource never changes gameplay data. */
    public static RoleAssets decode(ResourceLocation id, JsonObject data, String sourcePack) {
        for (var key : data.keySet()) if (!ROOT.contains(key)) throw new JsonParseException("Unknown field " + key);
        var theme = section(data, "theme", Set.of("primary_color", "ticket_stamp_angle_deg", "brass_border_variant"));
        var textures = section(data, "textures", Set.of("badge_icon", "portrait"));
        var sounds = section(data, "sounds", Set.of("reveal_stinger", "skill_activate"));
        var localization = section(data, "localization", Set.of("name_key", "intro_key", "announcement_key"));
        String k = id.getNamespace() + "." + id.getPath();
        String color = text(theme, "primary_color", null);
        if (color != null && !color.matches("#[0-9a-fA-F]{6}")) throw new JsonParseException("theme.primary_color");
        float angle = -11.0F;
        if (theme.has("ticket_stamp_angle_deg")) {
            var number = theme.get("ticket_stamp_angle_deg");
            if (!number.isJsonPrimitive() || !number.getAsJsonPrimitive().isNumber()
                    || !Float.isFinite(angle = number.getAsFloat())) throw new JsonParseException("theme.ticket_stamp_angle_deg");
        }
        BrassBorderVariant border;
        try {
            border = BrassBorderVariant.valueOf(text(theme, "brass_border_variant", "STANDARD_BRASS"));
        } catch (IllegalArgumentException e) {
            throw new JsonParseException("theme.brass_border_variant", e);
        }
        Fog fog = null;
        if (data.has("fog_override")) {
            var rgb = data.getAsJsonArray("fog_override");
            if (rgb.size() != 3) throw new JsonParseException("fog_override must contain three color channels");
            for (var channel : rgb) {
                if (!channel.isJsonPrimitive() || !channel.getAsJsonPrimitive().isNumber())
                    throw new JsonParseException("fog_override");
            }
            fog = new Fog(rgb.get(0).getAsFloat(), rgb.get(1).getAsFloat(), rgb.get(2).getAsFloat());
        }
        return new RoleAssets(color == null ? -1 : Integer.parseInt(color.substring(1), 16),
                text(localization, "name_key", "role." + k + ".name"),
                text(localization, "intro_key", "role." + k + ".intro"),
                text(localization, "announcement_key", "announcement.sre.role." + k),
                ref(data, "hud_widget"), ref(textures, "badge_icon"), ref(textures, "portrait"), fog,
                ref(data, "post_shader"), angle, border, ref(sounds, "reveal_stinger"),
                ref(sounds, "skill_activate"), sourcePack);
    }

    private static JsonObject section(JsonObject data, String key, Set<String> fields) {
        if (!data.has(key)) return new JsonObject();
        if (!data.get(key).isJsonObject()) throw new JsonParseException(key);
        var section = data.getAsJsonObject(key);
        for (var field : section.keySet()) {
            if (!fields.contains(field)) throw new JsonParseException("Unknown field " + key + "." + field);
        }
        return section;
    }

    private static String text(JsonObject section, String key, String fallback) {
        if (!section.has(key)) return fallback;
        var value = section.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new JsonParseException(key);
        return value.getAsString();
    }

    private static ResourceLocation ref(JsonObject section, String key) {
        String raw = text(section, key, null);
        if (raw == null) return null;
        var id = ResourceLocation.tryParse(raw);
        if (id == null || raw.indexOf(':') < 1 || id.getPath().isEmpty()) throw new JsonParseException(key + "=" + raw);
        return id;
    }


    public static boolean usesShader(ResourceLocation role, ResourceLocation shader) {
        var asset = get(role);
        return asset != null && shader.equals(asset.postShader);
    }

    public static int color(ResourceLocation id, int original) {
        var style = get(id);
        return style == null || style.color == -1 ? original : style.color | (original & 0xff000000);
    }

    public static String key(ResourceLocation id, String type) {
        var style = get(id);
        String name = id.getNamespace() + "." + id.getPath();
        String preferred = switch (type) {
            case "intro" -> style == null ? "role." + name + ".intro" : style.intro;
            case "announcement" -> style == null ? "announcement.sre.role." + name : style.announcement;
            default -> style == null ? "role." + name + ".name" : style.name;
        };
        if (Language.getInstance().has(preferred)) return preferred;
        return (type.equals("intro") ? "info.screen.roleid." : "announcement.star.role.") + id.getPath();
    }
}
