// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.shop.network.ShopPriceDataS2CPayload;
import io.wifi.starrailexpress.shop.network.ShopPriceHandshakeS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
public final class ShopPriceSyncServer {
    private static volatile ShopPriceTable current;
    private static long revision;
    private ShopPriceSyncServer() {
    }
    public static synchronized ShopPriceTable current() {
        if (current == null || revision != RolePacks.revision()) {
            current = ShopPriceTable.build();
            revision = RolePacks.revision();
        }
        return current;
    }
    public static synchronized void invalidate() { current = null; }
    public static void syncTo(ServerPlayer player) {
        if (player == null) { return; }
        ServerPlayNetworking.send(player, new ShopPriceHandshakeS2CPayload(current().hash()));
    }
    public static void resyncAll(MinecraftServer server) {
        invalidate();
        if (server == null) { return; }
        ShopPriceHandshakeS2CPayload payload = new ShopPriceHandshakeS2CPayload(current().hash());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) { ServerPlayNetworking.send(player, payload); }
    }
    public static void handleRequest(ServerPlayer player, String requestedHash) {
        if (player == null) { return; }
        ShopPriceTable table = current();
        ServerPlayNetworking.send(player, new ShopPriceDataS2CPayload(table.hash(), table.toBytes()));
    }
}
