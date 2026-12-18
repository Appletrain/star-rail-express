// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import org.jetbrains.annotations.Nullable;

/** Live client queries for role HUDs. Never retain the game component across a world change. */
@Environment(EnvType.CLIENT)
public final class RoleClient {
    private RoleClient() {}

    public static @Nullable SREGameWorldComponent game() { return SREClient.gameComponent; }
    public static @Nullable SRERole getCachedPlayerRole() { return SREClient.getCachedPlayerRole(); }
    public static boolean isRole(SRERole role) { return SREClient.isRole(role); }
    public static boolean isKiller() { return SREClient.isKiller(); }
    public static boolean isGameRunning() { return SREClient.isGameRunning(); }
    public static boolean inLobby() { return SREClient.isInLobby; }
    public static boolean isInstinctEnabled() { return SREClient.isInstinctEnabled(); }
    public static boolean isPlayerAliveAndInSurvival() { return SREClient.isPlayerAliveAndInSurvival(); }
    public static boolean isPlayerSpectatingOrCreative() { return SREClient.isPlayerSpectatingOrCreative(); }
    public static boolean isPlayerSpectator() { return SREClient.isPlayerSpectator(); }
    public static boolean getLooseEndPenalty() { return SREClient.getLooseEndPenalty(); }
    public static boolean localPsychoActive() { return SREClient.localPlayerPsychoActive; }
    public static boolean psychoActive(UUID player) {
        return Boolean.TRUE.equals(SREClient.PLAYER_PSYCHO_CACHE.get(player));
    }
    public static void invalidateHighlight(UUID entity) { SREClient.cachedHighLightMap.remove(entity); }
    public static void spawn(HandParticle particle) { SREClient.handParticleManager.spawn(particle); }
    public static @Nullable KeyMapping skinsKey() { return SREClient.skinsKeybind; }
}
