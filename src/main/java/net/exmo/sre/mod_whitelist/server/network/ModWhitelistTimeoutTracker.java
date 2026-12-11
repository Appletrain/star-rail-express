// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server.network;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.exmo.sre.mod_whitelist.server.config.MWServerConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
public class ModWhitelistTimeoutTracker {
	public static final long DEFAULT_TIMEOUT_MS = 45_000L;
	public static final long MIN_TIMEOUT_MS = 5_000L;
	private static final Map<UUID, Long> PLAYER_TIMEOUT_MAP = new ConcurrentHashMap<>();
	public static boolean isExemptFakePlayer(ServerPlayer player) {
		if (player == null) { return true; }
		if (player instanceof net.fabricmc.fabric.api.entity.FakePlayer) { return true; }
		String clsName = player.getClass().getName();
		return clsName.contains("EntityPlayerMPFake") || clsName.contains("FakePlayer");
	}
	public static long getConfiguredTimeoutMs() {
		Long configured = MWServerConfig.VERIFICATION_TIMEOUT_MS.value();
		return configured == null ? DEFAULT_TIMEOUT_MS : Math.max(MIN_TIMEOUT_MS, configured);
	}
	public static void registerPlayer(UUID playerUUID) { registerPlayer(playerUUID, System.currentTimeMillis()); }
	static void registerPlayer(UUID playerUUID, long nowMillis) { PLAYER_TIMEOUT_MAP.put(playerUUID, nowMillis); }
	public static void clearTimeout(UUID playerUUID) { PLAYER_TIMEOUT_MAP.remove(playerUUID); }
	public static void clearAll() { PLAYER_TIMEOUT_MAP.clear(); }
	static List<UUID> collectTimedOut(long currentTime, long timeoutMs) {
		long effectiveTimeout = Math.max(MIN_TIMEOUT_MS, timeoutMs);
		List<UUID> timedOutPlayers = new ArrayList<>();
		for (Map.Entry<UUID, Long> entry : PLAYER_TIMEOUT_MAP.entrySet()) {
			if (currentTime - entry.getValue() > effectiveTimeout) { timedOutPlayers.add(entry.getKey()); }
		}
		return timedOutPlayers;
	}
	public static void checkTimeouts(@NotNull List<ServerPlayer> players) {
		checkTimeouts(players, System.currentTimeMillis(), getConfiguredTimeoutMs());
	}
	static void checkTimeouts(@NotNull List<ServerPlayer> players, long currentTime, long timeoutMs) {
		if (PLAYER_TIMEOUT_MAP.isEmpty()) { return; }
		List<UUID> timedOutPlayers = collectTimedOut(currentTime, timeoutMs);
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
