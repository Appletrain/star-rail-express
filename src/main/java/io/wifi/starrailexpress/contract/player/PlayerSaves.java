// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract.player;

import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.util.AutosaveBatch;

/** Synchronous vanilla player, stats and advancements save. Callers must verify critical receipts. */
public final class PlayerSaves {
    private PlayerSaves() {}

    public static void save(ServerPlayer player) {
        var server = player.getServer();
        if (server == null || !server.isSameThread() || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            throw new IllegalStateException("Expected the current player on its server thread");
        }
        AutosaveBatch.synchronous(() -> server.getPlayerList().save(player));
    }
}
