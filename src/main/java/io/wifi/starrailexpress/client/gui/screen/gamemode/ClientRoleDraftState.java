// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.gamemode;

import io.wifi.starrailexpress.network.gamemode.RoleDraftSyncS2CPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class ClientRoleDraftState {
    private static volatile RoleDraftSyncS2CPayload latestState = null;

    private ClientRoleDraftState() {
    }

    public static RoleDraftSyncS2CPayload getLatestState() {
        return latestState;
    }

    public static boolean isDraftActive() {
        RoleDraftSyncS2CPayload state = latestState;
        return state != null && ("role_rotation".equals(state.modePath()) || "role_pick".equals(state.modePath()));
    }

    public static void clear() {
        latestState = null;
    }

    public static void handleSync(Minecraft client, RoleDraftSyncS2CPayload payload) {
        if (payload == null || "close".equals(payload.modePath()) || payload.modePath().isBlank()) {
            latestState = null;
            if (client.screen instanceof RoleDraftScreen) {
                client.setScreen(null);
            }
            return;
        }
        latestState = payload;
        if (client.screen instanceof RoleDraftScreen draftScreen) {
            draftScreen.applySync(payload);
        } else if (payload.forceOpen()) {
            client.setScreen(new RoleDraftScreen(payload));
        }
    }

    public static boolean tryReopenScreen(Minecraft client) {
        RoleDraftSyncS2CPayload state = latestState;
        if (state == null || !isDraftActive()) {
            return false;
        }
        if (client.screen instanceof RoleDraftScreen) {
            client.setScreen(null);
            return true;
        }
        if (client.screen == null) {
            client.setScreen(new RoleDraftScreen(state));
            return true;
        }
        return false;
    }
}
