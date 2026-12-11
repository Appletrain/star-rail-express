// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.client.network;
import net.exmo.sre.mod_whitelist.ModWhitelist;
import net.exmo.sre.mod_whitelist.common.auth.JarAuthCore;
import net.exmo.sre.mod_whitelist.common.network.JarAuthChallengePayload;
import net.exmo.sre.mod_whitelist.common.network.JarAuthResponsePayload;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientPacketListener;
import java.util.concurrent.CompletableFuture;
@Environment(EnvType.CLIENT)
public final class JarAuthClientHandler {
    private JarAuthClientHandler() {
    }
    public static void register() {
        JarAuthCore.warmUpAsync();
        ClientPlayNetworking.registerGlobalReceiver(JarAuthChallengePayload.ID, (payload, context) -> {
            String nonce = payload.nonce();
            ClientPacketListener expectedConnection = context.client().getConnection();
            CompletableFuture.runAsync(() -> {
                String response = JarAuthCore.computeResponse(nonce, ModWhitelist.MOD_VERSION);
                boolean hasKey = JarAuthCore.hasKey() && response != null;
                JarAuthResponsePayload reply = new JarAuthResponsePayload(
                        hasKey, hasKey ? response : "", ModWhitelist.MOD_VERSION);
                context.client().execute(() -> {
                    if (context.client().getConnection() == expectedConnection
                            && ClientPlayNetworking.canSend(JarAuthResponsePayload.ID)) {
                        ClientPlayNetworking.send(reply);
                    }
                });
            }).exceptionally(e -> {
                MWLogger.LOGGER.error("[JarAuth] Failed to answer challenge", e);
                return null;
            });
        });
    }
}
