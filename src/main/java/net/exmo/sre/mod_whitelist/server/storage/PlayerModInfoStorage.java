// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server.storage;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.exmo.sre.mod_whitelist.common.ModInfo;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
public class PlayerModInfoStorage {
	private static final Path STORAGE_DIR = FabricLoader.getInstance().getConfigDir().resolve("mod_whitelist/player_mods");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	static final ExecutorService STORAGE_EXECUTOR = new java.util.concurrent.ThreadPoolExecutor(
			1, 1, 0L, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.ArrayBlockingQueue<>(128),
			new ThreadFactory() {
		private int index = 1;
		@Override public Thread newThread(Runnable runnable) {
			Thread thread = new Thread(runnable, "mw-storage-" + index++);
			thread.setDaemon(true);
			return thread;
		}
	}, (task, pool) -> MWLogger.LOGGER.warn("Whitelist storage backlog full, skipping audit write"));
	static {
		try {
			Files.createDirectories(STORAGE_DIR);
		} catch (IOException e) { MWLogger.LOGGER.error("Failed to create storage directory for player mod info", e); }
	}
	public static void storePlayerMods(UUID playerUUID, String playerName, List<ModInfo> mods, String ipAddress, String macAddress) {
		STORAGE_EXECUTOR.execute(() -> storePlayerModsSync(playerUUID, playerName, mods, ipAddress, macAddress));
	}
	private static void storePlayerModsSync(UUID playerUUID, String playerName, List<ModInfo> mods, String ipAddress, String macAddress) {
		try {
			Files.createDirectories(STORAGE_DIR);
			Path playerFile = STORAGE_DIR.resolve(playerUUID + ".json");
			JsonObject playerData;
			if (Files.exists(playerFile)) {
				String fileContent = Files.readString(playerFile);
				playerData = GSON.fromJson(fileContent, JsonObject.class);
				if (playerData == null) { playerData = new JsonObject(); }
			} else { playerData = new JsonObject(); }
			playerData.addProperty("uuid", playerUUID.toString());
			playerData.addProperty("name", playerName);
			playerData.addProperty("last_join", LocalDateTime.now().format(TIMESTAMP_FORMATTER));
			JsonObject sessionEntry = new JsonObject();
			sessionEntry.addProperty("timestamp", LocalDateTime.now().format(TIMESTAMP_FORMATTER));
			sessionEntry.addProperty("ip", ipAddress != null ? ipAddress : "unknown");
			sessionEntry.addProperty("mac", macAddress != null ? macAddress : "unknown");
			JsonArray modsArray = new JsonArray();
			for (ModInfo modInfo : mods) {
				JsonObject modObj = new JsonObject();
				modObj.addProperty("modId", modInfo.modId());
				modObj.addProperty("sha256", modInfo.sha256());
				modsArray.add(modObj);
			}
			sessionEntry.add("mods", modsArray);
			if (!playerData.has("sessions")) { playerData.add("sessions", new JsonArray()); }
			JsonArray sessions = playerData.getAsJsonArray("sessions");
			sessions.add(sessionEntry);
			if (sessions.size() > 100) {
				JsonArray newSessions = new JsonArray();
				for (int i = sessions.size() - 100; i < sessions.size(); i++) { newSessions.add(sessions.get(i)); }
				playerData.add("sessions", newSessions);
			}
			Files.writeString(playerFile, GSON.toJson(playerData));
			MWLogger.LOGGER.debug("Stored mod info for player {} (UUID: {}) from IP: {} MAC: {}",
					playerName, playerUUID, ipAddress, macAddress);
		} catch (IOException e) {
			MWLogger.LOGGER.error("Failed to store mod info for player {}", playerName, e);
		}
	}
	public static void storePlayerMods(UUID playerUUID, String playerName, List<ModInfo> mods) {
		storePlayerMods(playerUUID, playerName, mods, "unknown", "unknown");
	}
	public static List<ModInfo> getPlayerMods(UUID playerUUID) {
		try {
			Path playerFile = STORAGE_DIR.resolve(playerUUID + ".json");
			if (!Files.exists(playerFile)) { return new ArrayList<>(); }
			String fileContent = Files.readString(playerFile);
			JsonObject playerData = GSON.fromJson(fileContent, JsonObject.class);
			if (playerData == null || !playerData.has("sessions")) { return new ArrayList<>(); }
			JsonArray sessions = playerData.getAsJsonArray("sessions");
			if (sessions.isEmpty()) { return new ArrayList<>(); }
			JsonObject latestSession = sessions.get(sessions.size() - 1).getAsJsonObject();
			JsonArray modsArray = latestSession.getAsJsonArray("mods");
			List<ModInfo> mods = new ArrayList<>();
			for (int i = 0; i < modsArray.size(); i++) {
				JsonObject modObj = modsArray.get(i).getAsJsonObject();
				mods.add(new ModInfo(modObj.get("modId").getAsString(), modObj.get("sha256").getAsString()
				));
			}
			return mods;
		} catch (IOException e) {
			MWLogger.LOGGER.error("Failed to read mod info for player {}", playerUUID, e);
			return new ArrayList<>();
		}
	}
	public static List<Map<String, Object>> getPlayerSessions(UUID playerUUID) {
		try {
			Path playerFile = STORAGE_DIR.resolve(playerUUID + ".json");
			if (!Files.exists(playerFile)) { return new ArrayList<>(); }
			String fileContent = Files.readString(playerFile);
			JsonObject playerData = GSON.fromJson(fileContent, JsonObject.class);
			if (playerData == null || !playerData.has("sessions")) { return new ArrayList<>(); }
			JsonArray sessions = playerData.getAsJsonArray("sessions");
			List<Map<String, Object>> result = new ArrayList<>();
			for (int i = 0; i < sessions.size(); i++) {
				JsonObject session = sessions.get(i).getAsJsonObject();
				Map<String, Object> sessionMap = new HashMap<>();
				sessionMap.put("timestamp", session.get("timestamp").getAsString());
				sessionMap.put("modCount", session.getAsJsonArray("mods").size());
				result.add(sessionMap);
			}
			return result;
		} catch (IOException e) {
			MWLogger.LOGGER.error("Failed to read sessions for player {}", playerUUID, e);
			return new ArrayList<>();
		}
	}
	public static boolean compareWithLastSession(UUID playerUUID, List<ModInfo> currentMods) {
		List<ModInfo> lastMods = getPlayerMods(playerUUID);
		if (lastMods.size() != currentMods.size()) { return false; }
		lastMods.sort(Comparator.comparing(ModInfo::modId));
		List<ModInfo> sortedCurrent = new ArrayList<>(currentMods);
		sortedCurrent.sort(Comparator.comparing(ModInfo::modId));
		for (int i = 0; i < lastMods.size(); i++) {
			ModInfo last = lastMods.get(i);
			ModInfo current = sortedCurrent.get(i);
			if (!last.modId().equals(current.modId()) || !last.sha256().equals(current.sha256())) { return false; }
		}
		return true;
	}
}
