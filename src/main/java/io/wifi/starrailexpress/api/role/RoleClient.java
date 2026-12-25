// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import io.wifi.starrailexpress.api.registry.RoleComponents;
import io.wifi.starrailexpress.api.registry.RolePacks;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import org.jetbrains.annotations.Nullable;

/** Live client queries for role HUDs. Never retain the game component across a world change. */
@Environment(EnvType.CLIENT)
public final class RoleClient {
    private RoleClient() {}

    private static final Map<ResourceLocation, BooleanSupplier> WORLD_AUDIO = new HashMap<>();

    /** Room-wide signals are evaluated for every listener, including spectators. */
    public static void bindWorldAudio(ResourceLocation role, BooleanSupplier active) {
        if (WORLD_AUDIO.putIfAbsent(role, active) != null)
            throw new IllegalArgumentException("Duplicate world audio binding " + role);
    }

    public static boolean suppressesAmbience(ResourceLocation role, ResourceLocation sound) {
        var rule = RolePacks.components(role).get(RoleComponents.AUDIO);
        return rule != null && rule.suppressAmbienceIds().contains(sound);
    }

    public static boolean allowAmbience(ResourceLocation sound) {
        for (var entry : WORLD_AUDIO.entrySet()) {
            if (suppressesAmbience(entry.getKey(), sound) && entry.getValue().getAsBoolean()) return false;
        }
        var local = getCachedPlayerRole();
        return local == null || WORLD_AUDIO.containsKey(local.identifier()) || !suppressesAmbience(local.identifier(), sound);
    }

    public static @Nullable SREGameWorldComponent game() { return SREClient.gameComponent; }
    public static @Nullable org.agmas.harpymodloader.component.WorldModifierComponent modifiers() {
        return SREClient.modifierComponent;
    }
    public static @Nullable SRERole getCachedPlayerRole() { return SREClient.getCachedPlayerRole(); }
    public static boolean isRole(SRERole role) { return SREClient.isRole(role); }
    public static boolean isKiller() { return SREClient.isKiller(); }
    public static boolean isGameRunning() { return SREClient.isGameRunning(); }
    public static boolean isMeetingScreen(net.minecraft.client.gui.screens.Screen screen) {
        return net.exmo.sre.meeting.client.MeetingHud.shouldSuppressForScreen(screen);
    }
    public static boolean inLobby() { return SREClient.isInLobby; }
    /** UI checks also consider the time before the local player is attached to the world. */
    public static boolean inLobbyOrDisconnected() { return SREClient.isInLobby(); }
    public static boolean shouldRenderVanillaHud() { return SREClient.shouldRenderVanillaHud(); }
    public static boolean hasInstinctNightVision() { return SREClient.hasInstinctNightVision(); }
    public static String mapNameOr(String fallback) {
        var area = SREClient.areaComponent;
        var name = area == null ? null : area.mapName;
        return name == null || name.isBlank() ? fallback : name;
    }
    public static boolean isInstinctEnabled() { return SREClient.isInstinctEnabled(); }
    public static boolean isPlayerAliveAndInSurvival() { return SREClient.isPlayerAliveAndInSurvival(); }
    public static boolean isPlayerSpectatingOrCreative() { return SREClient.isPlayerSpectatingOrCreative(); }
    public static boolean isPlayerSpectator() { return SREClient.isPlayerSpectator(); }
    public static boolean getLooseEndPenalty() { return SREClient.getLooseEndPenalty(); }
    public static @Nullable SRERole publicSkinRole(@Nullable UUID player) {
        return SREClient.gameComponent == null || player == null ? null : SREClient.gameComponent.getPublicSkinRole(player);
    }
    public static boolean hasPublicFixedSkin(@Nullable UUID player) {
        return publicSkinRole(player) != null;
    }
    public static boolean isPublicLooseEndVisual(@Nullable UUID player) {
        return SREClient.gameComponent != null && player != null && SREClient.gameComponent.isPublicLooseEndVisual(player);
    }
    public static boolean localPsychoActive() { return SREClient.localPlayerPsychoActive; }
    public static boolean psychoActive(UUID player) {
        return Boolean.TRUE.equals(SREClient.PLAYER_PSYCHO_CACHE.get(player));
    }
    public static void invalidateHighlight(UUID entity) { SREClient.cachedHighLightMap.remove(entity); }
    public static void invalidateHighlights() { SREClient.cachedHighLightMap.clear(); }
    public static void spawn(HandParticle particle) { SREClient.handParticleManager.spawn(particle); }
    public static @Nullable KeyMapping skinsKey() { return SREClient.skinsKeybind; }
}
