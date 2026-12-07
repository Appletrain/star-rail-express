// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.panda;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
@Environment(EnvType.CLIENT)
final class PandaClientBridge {
    private PandaClientBridge() {}
    static void removePanda(UUID playerId) {
        if (playerId == null) return;
        Panda removed = PandaClientHandle.pandaMap.remove(playerId);
        if (removed != null && !removed.isRemoved()) {
            removed.discard();
        }
    }
    static void clearAll() {
        PandaClientHandle.clearAll();
    }
    static void tickClient(Player player, boolean isPanda) {
        if (player == null || player.level() == null) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning()) {
            clearAll();
            return;
        }
        if (isPanda && !player.isSpectator() && player.level() instanceof ClientLevel clientLevel) {
            PandaClientHandle.getOrCreatePanda(player, clientLevel);
        } else {
            removePanda(player.getUUID());
        }
    }
}
