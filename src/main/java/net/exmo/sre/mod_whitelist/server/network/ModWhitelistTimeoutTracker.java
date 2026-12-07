// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server.network;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
public class ModWhitelistTimeoutTracker {
	private static final long TIMEOUT_MS = 7500;
	private static final Map<UUID, Long> PLAYER_TIMEOUT_MAP = new ConcurrentHashMap<>();
	public static boolean isExemptFakePlayer(ServerPlayer player) {
		if (player == null) { return true; }
		if (player instanceof net.fabricmc.fabric.api.entity.FakePlayer) { return true; }
		String clsName = player.getClass().getName();
		return clsName.contains("EntityPlayerMPFake") || clsName.contains("FakePlayer");
	}
	public static void registerPlayer(UUID playerUUID) { PLAYER_TIMEOUT_MAP.put(playerUUID, System.currentTimeMillis()); }
	public static void clearTimeout(UUID playerUUID) { PLAYER_TIMEOUT_MAP.remove(playerUUID); }
	public static void checkTimeouts(@NotNull List<ServerPlayer> players) {
		long currentTime = System.currentTimeMillis();
		List<UUID> timedOutPlayers = new ArrayList<>();
		for (Map.Entry<UUID, Long> entry : PLAYER_TIMEOUT_MAP.entrySet()) {
			if (currentTime - entry.getValue() > TIMEOUT_MS) { timedOutPlayers.add(entry.getKey()); }
		}
		for (UUID playerUUID : timedOutPlayers) {
			ServerPlayer player = null;
			for (ServerPlayer p : players) {
				if (p.getUUID().equals(playerUUID)) {
					player = p;
					break;
				}
			}
			if (player != null && !isExemptFakePlayer(player)) {
				Component reason = Component.literal("Mod whitelist verification timeout");
				player.connection.disconnect(reason);
				MWLogger.LOGGER.warn("Player {} disconnected due to mod whitelist timeout", player.getName().getString());
			}
			PLAYER_TIMEOUT_MAP.remove(playerUUID);
		}
	}
	public static void removePlayer(UUID playerUUID) { PLAYER_TIMEOUT_MAP.remove(playerUUID); }
	public static int getPendingCount() { return PLAYER_TIMEOUT_MAP.size(); }
}
