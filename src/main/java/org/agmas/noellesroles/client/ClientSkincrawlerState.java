// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.agmas.noellesroles.packet.SkincrawlerSkinS2CPacket;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
@Environment(EnvType.CLIENT)
public class ClientSkincrawlerState {
    private static final Map<UUID, UUID> skins = new ConcurrentHashMap<>();
    public static void register() {
        OnGettingPlayerSkin.EVENT.register((player, originalSkin) -> {
            if (player == null)
                return PlayerSkinResult.SKIP;
            java.util.UUID targetId = ClientEmbalmerState.replacement(player.getUUID());
            if (targetId == null)
                targetId = ClientSkincrawlerState.stolenSkinFor(player.getUUID());
            if (targetId == null || targetId.equals(player.getUUID()))
                return PlayerSkinResult.SKIP;
            PlayerInfo info = ClientSkinCache.getCachedPlayerInfo(targetId);
            Minecraft client = Minecraft.getInstance();
            if (info == null && client != null && client.getConnection() != null) {
                info = client.getConnection().getPlayerInfo(targetId);
            }
            if (info != null && info.getSkin() != null) { return PlayerSkinResult.playerSkin(info.getSkin()); }
            return PlayerSkinResult.SKIP;
        });
        ClientPlayNetworking.registerGlobalReceiver(SkincrawlerSkinS2CPacket.ID, (payload, ctx) -> ctx.client().execute(() -> {
                    if (payload.skincrawlerId() == null) {
                        skins.clear();
                    } else if (payload.stolenSkinId() != null)
                        skins.put(payload.skincrawlerId(), payload.stolenSkinId());
                    else
                        skins.remove(payload.skincrawlerId());
                }));
    }
    public static UUID stolenSkinFor(UUID playerId) { return playerId == null ? null : skins.get(playerId); }
    public static void clearAll() { skins.clear(); }
}
