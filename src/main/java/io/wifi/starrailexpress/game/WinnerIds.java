package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.registry.RolePacks;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Optional;

/** Only the legacy boundary accepts a path without a namespace. Never use the first matching role. */
public final class WinnerIds {
    private WinnerIds() {}
    private static final EnumMap<GameUtils.WinStatus, ResourceLocation> special =
            new EnumMap<>(GameUtils.WinStatus.class);

    public static void bind(GameUtils.WinStatus status, ResourceLocation role) {
        var previous = special.putIfAbsent(status, role);
        if (previous != null && !previous.equals(role)) throw new IllegalStateException("Duplicate winner for " + status);
    }

    public static boolean matches(ResourceLocation role, GameUtils.WinStatus status) {
        return role != null && role.equals(special.get(status));
    }

    public static Optional<ResourceLocation> resolve(String key, Collection<ResourceLocation> roles) {
        if (key == null || key.isBlank()) return Optional.empty();
        if (key.indexOf(':') >= 0) return Optional.ofNullable(ResourceLocation.tryParse(key));
        ResourceLocation match = null;
        for (var id : roles) {
            if (!id.getPath().equals(key)) continue;
            if (match != null && !match.equals(id)) {
                LoggerFactory.getLogger("starrailexpress/settlement").warn(
                        "Ambiguous legacy winner '{}': {} and {}. Preserve the source and supply a qualified ID.",
                        key, match, id);
                return Optional.empty();
            }
            match = id;
        }
        return Optional.ofNullable(match);
    }

    /** Unresolved labels remain available for display and historical inspection, never for role equality. */
    public static String canonical(String key) {
        if (key == null || key.isBlank()) return "";
        return storedTeam(key);
    }

    /** Preserve faction enums, nulls and unknown historical labels. Do not rewrite data on disk. */
    public static String storedTeam(String key) {
        if (key == null || key.indexOf(':') >= 0 || !ResourceLocation.isValidPath(key)) return key;
        return resolve(key, RolePacks.view().keySet()).map(ResourceLocation::toString).orElse(key);
    }

    public static boolean matches(ResourceLocation role, String key) {
        return role != null && role.toString().equals(canonical(key));
    }

    /** A legacy callback only knows a path. Dropping a namespace must be reversible in this registry. */
    static Optional<String> legacyPath(String key, Collection<ResourceLocation> roles) {
        if (key == null || key.isBlank()) return Optional.empty();
        if (key.indexOf(':') < 0) return resolve(key, roles).map(ResourceLocation::getPath);
        var id = ResourceLocation.tryParse(key);
        if (id == null) return Optional.empty();
        boolean found = false;
        for (var role : roles) {
            if (!role.getPath().equals(id.getPath())) continue;
            if (!role.equals(id)) return Optional.empty();
            found = true;
        }
        return found ? Optional.of(id.getPath()) : Optional.empty();
    }

    public static String translationKey(String prefix, String key) {
        if (key == null || key.isBlank()) return prefix + "unknown";
        if (key.indexOf(':') < 0) return prefix + key;
        String qualified = prefix + key.replace(':', '.');
        if (net.minecraft.locale.Language.getInstance().has(qualified)) return qualified;
        return legacyPath(key, RolePacks.view().keySet()).map(path -> prefix + path).orElse(qualified);
    }
}
