// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.lovers;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
import java.util.OptionalInt;
import java.util.UUID;
public class LoversWinCheckEvent {
    public static void register() {
        AllowGameEnd.EVENT.register((serverWorld, winStatus, isLooseend) -> {
            if (isLooseend)
                return WinStatus.NOT_MODIFY;
            var remainingPlayers = serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival);
            var worldModifierComponent = WorldModifierComponent.KEY.get(serverWorld);
            for (ServerPlayer player : remainingPlayers) {
                if (worldModifierComponent.isModifier(player, SEModifiers.LOVERS)) {
                    var loversComponent = LoversComponent.KEY.get(player);
                    if (!loversComponent.isLover()) { continue; }
                    if (loversComponent.won()) {
                        UUID loverUuid = loversComponent.getLover();
                        GameUtils.requestEnd(serverWorld, new io.wifi.starrailexpress.game.RoundOutcome(
                                WinStatus.LOVERS, SEModifiers.LOVERS.identifier().toString(), SEModifiers.LOVERS.color(),
                                java.util.List.of(player.getUUID(), loverUuid), false));
                        return WinStatus.LOVERS;
                    }
                }
            }
            return WinStatus.NOT_MODIFY;
        });
    }
    public static boolean isLoversWin(ServerLevel serverWorld) {
        var remainingPlayers = serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvival);
        var worldModifierComponent = WorldModifierComponent.KEY.get(serverWorld);
        for (ServerPlayer player : remainingPlayers) {
            if (worldModifierComponent.isModifier(player, SEModifiers.LOVERS)) {
                var loversComponent = LoversComponent.KEY.get(player);
                if (!loversComponent.isLover()) { continue; }
                if (loversComponent.won()) { return true; }
            }
        }
        return false;
    }
}
