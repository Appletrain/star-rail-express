// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.initiate;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.role.RoleRuntime;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEffects;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
import java.util.List;
public class InitiateUtils {
    private static final int FIVE_SECONDS_TICKS = GameConstants.getInTicks(0, 5);
    private static boolean registered = false;
    private static void clearModItems(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var item = player.getInventory().getItem(i);
            if (item.is(TMMItems.KNIFE) || item.is(SEItems.JERRY_CAN) || item.is(SEItems.LIGHTER)) {
                player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }
    static boolean canTransform(ServerLevel level, SREGameWorldComponent game) {
        return game.isSkillAvailable && !RoleRuntime.inRevivalTransition(level);
    }

    public static void InitiateChange() {
        if (registered) { return; }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register((MinecraftServer server) -> {
            for (ServerLevel level : server.getAllLevels()) {
                var gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level);
                if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                        || !canTransform(level, gameWorldComponent)) {
                    continue;
                }
                var gameTimeComponent = SREGameTimeComponent.KEY.getNullable(level);
                if (gameTimeComponent == null || gameTimeComponent.time % FIVE_SECONDS_TICKS != 0) {
                    continue;
                }
                List<ServerPlayer> initiates = level.getPlayers(p -> GameUtils.isPlayerAliveAndSurvival(p)
                        && gameWorldComponent.isRole(p, SERoles.INITIATE));
                if (initiates.size() == 1) {
                    if (initiates.stream().anyMatch(p -> p.hasEffect(ModEffects.SAFE_TIME))) { continue; }
                    SRE.LOGGER.info("change_count:" + initiates.size());
                    ServerPlayer initiate = initiates.getFirst();
                    clearModItems(initiate);
                    StupidRoleUtils.changeRole(initiate, SERoles.AMNESIAC);
                    initiate.level().playSound(null, initiate.blockPosition(),
                            SoundEvents.CONDUIT_ATTACK_TARGET, SoundSource.MASTER, 5.0F, 1.0F);
                    StupidRoleUtils.sendWelcomeAnnouncement(initiate);
                }
            }
        });
    }
}
