// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.packet.AmonFinaleS2CPacket;
import org.agmas.noellesroles.packet.AmonSkinS2CPacket;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
@Environment(EnvType.CLIENT)
public class ClientAmonState {
    private static final Map<UUID, UUID> skins = new ConcurrentHashMap<>();
    public static volatile boolean finaleActive = false;
    private static long finaleStartMs = 0L;
    private static final long FINALE_DURATION_MS = 80_000L;
    public static void register() {
        OnGettingPlayerSkin.EVENT.register((player, originalSkin) -> {
            if (player == null) { return PlayerSkinResult.SKIP; }
            UUID targetId = disguiseTargetFor(player.getUUID());
            if (targetId == null || targetId.equals(player.getUUID())) { return PlayerSkinResult.SKIP; }
            PlayerInfo info = ClientSkinCache.getCachedPlayerInfo(targetId);
            Minecraft client = Minecraft.getInstance();
            if (info == null && client != null && client.getConnection() != null) {
                info = client.getConnection().getPlayerInfo(targetId);
            }
            if (info != null && info.getSkin() != null) { return PlayerSkinResult.playerSkin(info.getSkin()); }
            return PlayerSkinResult.SKIP;
        });
        ClientPlayNetworking.registerGlobalReceiver(AmonSkinS2CPacket.ID, (payload, ctx) -> ctx.client().execute(() -> {
                    if (payload.amonId() == null) {
                        skins.clear();
                    } else if (payload.hostId() != null) {
                        skins.put(payload.amonId(), payload.hostId());
                    } else { skins.remove(payload.amonId()); }
                }));
        ClientPlayNetworking.registerGlobalReceiver(AmonFinaleS2CPacket.ID, (payload, ctx) -> ctx.client().execute(() -> {
                    finaleActive = payload.active();
                    finaleStartMs = System.currentTimeMillis();
                    if (!payload.active()) { StatusBarHUD.getInstance().removeStatusBar("AmonFinale"); }
                }));
    }
    public static float finaleProgress() {
        if (!finaleActive) return 0f;
        long elapsed = System.currentTimeMillis() - finaleStartMs;
        return Mth.clamp(1f - (float) elapsed / FINALE_DURATION_MS, 0f, 1f);
    }
    public static UUID disguiseTargetFor(UUID amonId) { return amonId == null ? null : skins.get(amonId); }
    public static void clearAll() {
        skins.clear();
        finaleActive = false;
        StatusBarHUD.getInstance().removeStatusBar("AmonFinale");
    }
}
