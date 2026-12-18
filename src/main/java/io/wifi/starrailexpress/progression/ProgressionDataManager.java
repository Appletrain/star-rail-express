// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.progression;

import io.wifi.starrailexpress.contract.record.RoleCardProviderSpi;
import io.wifi.starrailexpress.contract.economy.QuestEvents;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.BackpackManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;
public final class ProgressionDataManager {
    public static final String PART = "progression";
    private static final ProgressionState EMPTY = ProgressionState.createDefault();
    private ProgressionDataManager() {}
    public static void registerEvents() {}
    public static ProgressionState get(ServerPlayer player) { return EMPTY; }
    public static void onRoleAssigned(ServerPlayer player, SRERole role) {}
    public static void onRoleAssigned(Player player, SRERole role) {
        if (player instanceof ServerPlayer sp) onRoleAssigned(sp, role);
    }
    public static void onRoundQuestFinished(ServerPlayer player, String questName) {
        QuestEvents.ROUND_QUEST.invoker().accept(player, questName);
    }
    public static void onRoundQuestFinished(Player player, String questName) {
        if (player instanceof ServerPlayer sp) onRoundQuestFinished(sp, questName);
    }
    public static void onPlayerKill(ServerPlayer player) {}
    public static void onPlayerKillDifferentTeam(ServerPlayer player) {}
    public static void onRoundSettled(ServerPlayer player, SRERole role, boolean isWinner) {
        ROUND_SETTLED.invoker().settled(player, role, isWinner);
    }
    public interface RoundSettled { void settled(ServerPlayer player, SRERole role, boolean winner); }
    public static final net.fabricmc.fabric.api.event.Event<RoundSettled> ROUND_SETTLED =
            net.fabricmc.fabric.api.event.EventFactory.createArrayBacked(RoundSettled.class, listeners -> (player, role, won) -> {
                for (var listener : listeners) listener.settled(player, role, won);
            });
    public static void onItemUsed(ServerPlayer player, String itemId) {}
    public static void onPickupItem(ServerPlayer player, String itemId) {}
    public static void addFactionCard(ServerPlayer player, ProgressionState.FactionCardType type, int count) {
        if (player != null && type != null && type != ProgressionState.FactionCardType.NONE && count > 0
                && RoleCardProviderSpi.EVENT.invoker().refund(player, type.name(), count)) return;
        BackpackManager.addCard(player, type, count);
    }
    public static void addFactionCard(Player player, ProgressionState.FactionCardType type, int count) {
        if (player instanceof ServerPlayer sp) addFactionCard(sp, type, count);
    }
    public static boolean activateFactionCard(ServerPlayer player, ProgressionState.FactionCardType type) {
        return BackpackManager.activateCard(player, type);
    }
    public static void markFactionCardsCleared(ServerPlayer player) {}
    public static boolean isLoaded(UUID playerUuid) { return true; }
    public static boolean flushBlocking(UUID playerUuid) { return false; }
}
