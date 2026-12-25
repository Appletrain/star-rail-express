package io.wifi.starrailexpress.register;

import io.wifi.starrailexpress.PlayerJoinUtils;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.ServerDisconnect;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;

public final class PlayerConnectionHooks {
    private PlayerConnectionHooks() {}

    static boolean shouldForceKillOnDisconnect(SREGameWorldComponent.GameStatus status) {
        return status == SREGameWorldComponent.GameStatus.ACTIVE;
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (SRE.isLobby) return;
            var player = handler.player;
            MCItemsUtils.clearItem(player);
            if (!player.getActiveEffects().isEmpty()) RoleUtils.removeAllEffects(player);
            RoleUtils.removeAllPlayerAttributes(player);
            PlayerJoinUtils.onPlayerJoin(player);
        });
        ServerDisconnect.connection((handler, server) -> PlayerRoleWeightManager.clearWeight(handler.player.getUUID()));
        ServerDisconnect.round((handler, server) -> {
            var player = handler.player;
            var game = SREGameWorldComponent.KEY.get(player.level());
            if (shouldForceKillOnDisconnect(game.getGameStatus()) && GameUtils.isPlayerAliveAndSurvival(player))
                GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.DISCONNECT);
            SRERoleDataPlayerComponent.KEY.maybeGet(player).ifPresent(SRERoleDataPlayerComponent::clearForDiscard);
        });
    }
}
