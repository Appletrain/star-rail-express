// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;
import io.sre.client.events.ClientPlayerInfoUpdatePacketEvents;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public class ClientSkinCache {
    public static final Map<UUID, PlayerInfo> PLAYER_ENTRIES_CACHE = new HashMap<>();
    public static PlayerInfo getCachedPlayerInfo(UUID uid) {
        var recorded = io.wifi.starrailexpress.client.gui.ClientPresentation.active().replaySkin(uid);
        if (recorded != null) return recorded;
        if (uid == null)
            return null;
        PlayerInfo pf = PLAYER_ENTRIES_CACHE.getOrDefault(uid, null);
        if (pf == null) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getConnection() != null) {
                pf = mc.getConnection().getPlayerInfo(uid);
                if (pf != null && pf.getProfile() != null && pf.getSkin() != null) {
                    PLAYER_ENTRIES_CACHE.put(uid, pf);
                }
            }
        }
        return pf;
    }
    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((a, b, c) -> {
            ClientSkinCache.PLAYER_ENTRIES_CACHE.clear();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((a, client) -> {
            ClientSkinCache.PLAYER_ENTRIES_CACHE.clear();
            if (client.player == null)
                return;
            UUID localUuid = client.player.getUUID();
            SkinManager skinManager = client.getSkinManager();
            var cache = skinManager.skinCache;
            ArrayList<SkinManager.CacheKey> allKeys = new ArrayList<>(cache.asMap().keySet());
            for (SkinManager.CacheKey key : allKeys) {
                if (!key.profileId().equals(localUuid)) { cache.invalidate(key); }
            }
            cache.cleanUp();
            SRE.LOGGER.info("Skin caches cleared on disconnect.");
        });
        ClientPlayerInfoUpdatePacketEvents.UPDATE.register((action, playerinfo) -> {
            if (action.contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
                if (playerinfo.getProfile() != null && playerinfo.getSkin() != null) {
                    var id = playerinfo.getProfile().getId();
                    if (id == null)
                        return;
                    PLAYER_ENTRIES_CACHE.put(id, playerinfo);
                }
            }
        });
    }
}
