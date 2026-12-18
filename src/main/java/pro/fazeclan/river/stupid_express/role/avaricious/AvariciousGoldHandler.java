// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.avaricious;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.noellesroles.init.ModEffects;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class AvariciousGoldHandler {
    public static long gameStartTime = -1;
    private static final Map<UUID, Long> PLAYER_START_TIMES = new ConcurrentHashMap<>();
    private static boolean registered = false;
    public static int TIMER_TICKS = GameConstants.getInTicks(0, 60);
    public static double MAX_DISTANCE = 8.0;
    public static int BASE_PAYOUT_PER_PLAYER = 25;
    public static double DISTANCE_MULTIPLIER = 1.5;
    public static int calculatePayout(int totalPlayerCount, int nearbyPlayers, double avgDistance) {
        double originalResult = 0;
        if (totalPlayerCount <= 6) {
            originalResult = (50 * (1 + (nearbyPlayers * 0.1)));
        } else if (totalPlayerCount >= 20) {
            originalResult = (20 * (1 + (nearbyPlayers * 0.15)));
        } else {
            double base = 120.0 * Math.exp(-0.09 * totalPlayerCount) + 15;
            double nearbyBonus = 1 + (nearbyPlayers * 0.12);
            double distanceBonus = 1 + ((MAX_DISTANCE - avgDistance) / MAX_DISTANCE) * 0.3;
            originalResult = (base * nearbyBonus * distanceBonus);
        }
        return (int) Math.round((originalResult) * 0.75);
    }
    public static void registerEvents() {
        if (registered)
            return;
        registered = true;
        OnGameStarted.EVENT.register(serverLevel -> {
            gameStartTime = -1;
            PLAYER_START_TIMES.clear();
        });
        OnGameTrueStarted.EVENT.register(serverLevel -> {
            gameStartTime = -1;
            PLAYER_START_TIMES.clear();
        });
        OnGameEnd.EVENT.register((level, gameWorldComponent) -> {
            gameStartTime = -1;
            PLAYER_START_TIMES.clear();
        });
        ResetPlayerEvent.EVENT.register(player -> PLAYER_START_TIMES.remove(player.getUUID()));
    }
    public static void playerServerTick(ServerPlayer player, SREGameWorldComponent gameWorldComponent) {
        if (player == null || gameWorldComponent == null || !gameWorldComponent.isRunning())
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
        var serverWorld = player.serverLevel();
        long time = serverWorld.getGameTime();
        UUID uuid = player.getUUID();
        Long playerStartTime = PLAYER_START_TIMES.get(uuid);
        if (playerStartTime == null || time < playerStartTime) {
            PLAYER_START_TIMES.put(uuid, time);
            if (gameStartTime == -1) { gameStartTime = time; }
            return;
        }
        long elapsed = time - playerStartTime;
        if (elapsed <= 0)
            return;
        long timeinterval = elapsed % TIMER_TICKS;
        if (timeinterval != 0) {
            if (elapsed % 20 == 0) {
                player.sendSystemMessage(Component.translatable("hud.stupid_express.avaricious.payout_timer",
                                ((TIMER_TICKS - timeinterval) / 20))
                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            }
            return;
        }
        int totalAlivePlayers = 0;
        int nearbyPlayers = 0;
        double totalDistance = 0.0;
        for (ServerPlayer other : serverWorld.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(other))
                continue;
            totalAlivePlayers++;
            if (other == player)
                continue;
            double distance = other.distanceTo(player);
            if (distance <= MAX_DISTANCE) {
                nearbyPlayers++;
                totalDistance += distance;
            }
        }
        if (nearbyPlayers > 0) {
            double avgDistance = totalDistance / nearbyPlayers;
            int payoutPerPlayer = calculatePayout(totalAlivePlayers, nearbyPlayers, avgDistance);
            int totalPayout = Math.min(nearbyPlayers * payoutPerPlayer, 150);
            SREPlayerShopComponent.KEY.get(player).award(totalPayout, LedgerCategory.ROLE_PASSIVE_INCOME);
            player.playNotifySound(TMMSounds.UI_SHOP_BUY, SoundSource.PLAYERS, 10.0f, 0.5f);
        }
    }
}
