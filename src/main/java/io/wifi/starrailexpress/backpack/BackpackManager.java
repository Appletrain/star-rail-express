// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.backpack;
import io.wifi.starrailexpress.contract.record.RoleCardProviderSpi;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class BackpackManager {
    public static final String PART = "backpack";
    private static final Gson GSON = new GsonBuilder().create();
    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();
    private BackpackManager() {}
    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            Entry entry = getEntry(player.getUUID());
            entry.loaded = true;
            send(player, entry);
        });
        ServerDisconnect.connection((handler, server) -> ENTRIES.remove(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ENTRIES.clear());
    }
    public static Map<FactionCardType, Integer> getCards(ServerPlayer player) {
        return new HashMap<>(getEntry(player.getUUID()).state.cards);
    }
    public static int getCardCount(ServerPlayer player, FactionCardType type) {
        return getEntry(player.getUUID()).state.cards.getOrDefault(type, 0);
    }
    public static void addCard(ServerPlayer player, FactionCardType type, int count) {
        if (type == FactionCardType.NONE || count == 0) return;
        Entry entry = getEntry(player.getUUID());
        int current = entry.state.cards.getOrDefault(type, 0);
        entry.state.cards.put(type, Math.max(0, current + count));
        markDirty(player, entry);
        RoleCardProviderSpi.EVENT.invoker().changed(player, type.name(), entry.state.cards.get(type) - current);
    }
    public static boolean activateCard(ServerPlayer player, FactionCardType type) {
        var decision = RoleCardProviderSpi.EVENT.invoker().activate(player, type.name());
        if (decision != RoleCardProviderSpi.Result.PASS) return decision == RoleCardProviderSpi.Result.ACCEPT;
        Entry entry = getEntry(player.getUUID());
        int current = entry.state.cards.getOrDefault(type, 0);
        if (type == FactionCardType.NONE || current < 1
                || PlayerRoleWeightManager.ForcePlayerTeam.containsKey(player.getUUID())) { return false; }
        PlayerRoleWeightManager.ForcePlayerTeam.put(player.getUUID(), type.getTypeRoleId());
        entry.state.cards.put(type, current - 1);
        markDirty(player, entry);
        RoleCardProviderSpi.EVENT.invoker().changed(player, type.name(), -1);
        Component message = Component.translatable("message.sre.progression.faction_card_activated",
                Component.translatable(type.displayName));
        player.sendSystemMessage(message);
        player.displayClientMessage(message, true);
        return true;
    }
    public static void resend(ServerPlayer player) { send(player, getEntry(player.getUUID())); }
    public static boolean isLoaded(UUID playerUuid) { Entry e = ENTRIES.get(playerUuid); return e != null && e.loaded; }
    public static boolean flushBlocking(UUID playerUuid) {
        return RoleCardProviderSpi.EVENT.invoker().flush(playerUuid) == RoleCardProviderSpi.Result.ACCEPT;
    }
    public static void migrateIfNeeded(ServerPlayer player) {}
    private static Entry getEntry(UUID uuid) { return ENTRIES.computeIfAbsent(uuid, ignored -> new Entry()); }
    private static void markDirty(ServerPlayer player, Entry entry) {
        entry.updatedAt = Math.max(System.currentTimeMillis(), entry.updatedAt + 1L);
        entry.state.version = entry.updatedAt;
        send(player, entry);
    }
    private static void send(ServerPlayer player, Entry entry) {
        entry.state.version = entry.updatedAt;
        ServerPlayNetworking.send(player, new PlayerDataPartSyncPayload(
                player.getUUID(), PART, GSON.toJson(entry.state.normalized()), entry.updatedAt));
    }
    public static final class Entry {
        private BackpackState state = BackpackState.createDefault();
        private volatile boolean loaded = true;
        private volatile long updatedAt;
    }
}
