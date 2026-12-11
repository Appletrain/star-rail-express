// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.client.network;
import io.wifi.starrailexpress.SRE;
import net.exmo.sre.mod_whitelist.client.ClientModCache;
import net.exmo.sre.mod_whitelist.client.ModWhitelistClient;
import net.exmo.sre.mod_whitelist.common.ModInfo;
import net.exmo.sre.mod_whitelist.common.ResourcePackInfo;
import net.exmo.sre.mod_whitelist.common.ShaderPackInfo;
import net.exmo.sre.mod_whitelist.common.auth.JarAuthCore;
import net.exmo.sre.mod_whitelist.common.network.ModWhitelistConfigPayload;
import net.exmo.sre.mod_whitelist.common.network.ModWhitelistPayload;
import net.exmo.sre.mod_whitelist.common.network.ResourcePackWhitelistPayload;
import net.exmo.sre.mod_whitelist.common.network.ShaderPackWhitelistPayload;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.exmo.sre.mod_whitelist.common.utils.SHA256Utils;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.irisshaders.iris.Iris;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.packs.repository.PackRepository;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
public class ModWhitelistClientNetworkHandler {
	private static volatile boolean serverSyncHashValues = false;
	private static final ConcurrentHashMap<String, String> MOD_HASH_CACHE = new ConcurrentHashMap<>();
	private static final ExecutorService WORK_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "sre-mod-whitelist-client");
		thread.setDaemon(true);
		return thread;
	});
	public static void handleModWhitelistConfigPayload(ModWhitelistConfigPayload payload, ClientPlayNetworking.Context context) {
		serverSyncHashValues = payload.syncHashValues();
		MWLogger.LOGGER.debug("Received mod whitelist config from server (sync hashes: {})", serverSyncHashValues);
	}
	public static void sendModWhitelistPayload() {
		try {
			Minecraft mc = Minecraft.getInstance();
			ClientPacketListener expectedConnection = mc != null ? mc.getConnection() : null;
			if (expectedConnection == null) { return; }
			boolean includeHashes = serverSyncHashValues;
			List<String> modIds = snapshotClientModIds();
			List<String> enabledPackIds = snapshotEnabledResourcePackIds(mc);
			Optional<String> currentShaderPack = getCurrentShaderPackName();
			WORK_EXECUTOR.execute(() -> {
				try {
					List<ModInfo> modInfoList = generateModInfoList(includeHashes, modIds, ModWhitelistClientNetworkHandler::getModHash);
					List<ResourcePackInfo> resourcePackInfoList = buildResourcePackInfoList(enabledPackIds, includeHashes);
					List<ShaderPackInfo> shaderPackInfoList = buildShaderPackInfoList(currentShaderPack, includeHashes);
					ModWhitelistPayload payload = new ModWhitelistPayload(modInfoList, includeHashes, resourcePackInfoList,
							shaderPackInfoList);
					mc.execute(() -> {
						if (mc.getConnection() == expectedConnection && canSend(ModWhitelistPayload.ID)) {
							ClientPlayNetworking.send(payload);
							MWLogger.LOGGER.info(
									"Sent mod whitelist payload to server with {} mods, {} resource packs, {} shader packs (hashes: {})",
									modInfoList.size(), resourcePackInfoList.size(), shaderPackInfoList.size(),
									includeHashes ? "included" : "excluded");
						}
					});
					ClientModCache.saveCacheTemplate(modInfoList);
				} catch (Exception e) { MWLogger.LOGGER.error("Failed to send mod whitelist payload", e); }
			});
		} catch (Exception e) { MWLogger.LOGGER.error("Failed to schedule mod whitelist payload", e); }
	}
	public static void sendResourcePackWhitelistPayload() {
		try {
			Minecraft mc = Minecraft.getInstance();
			ClientPacketListener expectedConnection = mc != null ? mc.getConnection() : null;
			if (expectedConnection == null || !canSend(ResourcePackWhitelistPayload.ID)) { return; }
			boolean includeHashes = serverSyncHashValues;
			List<String> enabledPackIds = snapshotEnabledResourcePackIds(mc);
			WORK_EXECUTOR.execute(() -> {
				try {
					List<ResourcePackInfo> resourcePackInfoList = buildResourcePackInfoList(enabledPackIds, includeHashes);
					ResourcePackWhitelistPayload payload = new ResourcePackWhitelistPayload(resourcePackInfoList, includeHashes);
					mc.execute(() -> {
						if (mc.getConnection() == expectedConnection && canSend(ResourcePackWhitelistPayload.ID)) {
							ClientPlayNetworking.send(payload);
							MWLogger.LOGGER.info("Sent resource pack whitelist payload to server with {} packs (hashes: {})",
									resourcePackInfoList.size(), includeHashes ? "included" : "excluded");
						}
					});
				} catch (Exception e) { MWLogger.LOGGER.error("Failed to send resource pack whitelist payload", e); }
			});
		} catch (Exception e) { MWLogger.LOGGER.error("Failed to schedule resource pack whitelist payload", e); }
	}
	public static void sendShaderPackWhitelistPayload() {
		try {
			Minecraft mc = Minecraft.getInstance();
			ClientPacketListener expectedConnection = mc != null ? mc.getConnection() : null;
			if (expectedConnection == null || !canSend(ShaderPackWhitelistPayload.ID)) { return; }
			boolean includeHashes = serverSyncHashValues;
			Optional<String> currentShaderPack = getCurrentShaderPackName();
			WORK_EXECUTOR.execute(() -> {
				try {
					List<ShaderPackInfo> shaderPackInfoList = buildShaderPackInfoList(currentShaderPack, includeHashes);
					ShaderPackWhitelistPayload payload = new ShaderPackWhitelistPayload(shaderPackInfoList, includeHashes);
					mc.execute(() -> {
						if (mc.getConnection() == expectedConnection && canSend(ShaderPackWhitelistPayload.ID)) {
							ClientPlayNetworking.send(payload);
							MWLogger.LOGGER.info("Sent shader pack whitelist payload to server with {} packs (hashes: {})",
									shaderPackInfoList.size(), includeHashes ? "included" : "excluded");
						}
					});
				} catch (Exception e) { MWLogger.LOGGER.error("Failed to send shader pack whitelist payload", e); }
			});
		} catch (Exception e) { MWLogger.LOGGER.error("Failed to schedule shader pack whitelist payload", e); }
	}
	private static boolean canSend(CustomPacketPayload.Type<?> type) {
		Minecraft mc = Minecraft.getInstance();
		return mc != null && mc.getConnection() != null && ClientPlayNetworking.canSend(type);
	}
	private static List<String> snapshotClientModIds() {
		if (!ModWhitelistClient.mods.isEmpty()) { return List.copyOf(ModWhitelistClient.mods); }
		List<String> modIds = new ArrayList<>();
		FabricLoader.getInstance().getAllMods().forEach(mod -> modIds.add(mod.getMetadata().getId()));
		modIds.sort(String::compareTo);
		return modIds;
	}
	private static List<String> snapshotEnabledResourcePackIds(Minecraft mc) {
		if (mc == null) { return List.of(); }
		PackRepository resourcePacks = mc.getResourcePackRepository();
		if (resourcePacks == null) { return List.of(); }
		Collection<String> enabledPacks = resourcePacks.getSelectedIds();
		return enabledPacks == null ? List.of() : List.copyOf(enabledPacks);
	}
	public static List<ModInfo> generateModInfoList() { return generateModInfoList(true); }
	public static List<ModInfo> generateModInfoList(boolean includeHashes) {
		return generateModInfoList(includeHashes, snapshotClientModIds(), ModWhitelistClientNetworkHandler::getModHash);
	}
	static List<ModInfo> generateModInfoList(boolean includeHashes, Collection<String> modIds,
											 Function<String, String> hashResolver) {
		List<ModInfo> modInfoList = new ArrayList<>(modIds.size());
		for (String modId : modIds) {
			String sha256Hash = includeHashes ? hashResolver.apply(modId) : "excluded";
			modInfoList.add(new ModInfo(modId, sha256Hash));
		}
		return modInfoList;
	}
	public static List<ResourcePackInfo> generateResourcePackInfoList(boolean includeHashes) {
		return buildResourcePackInfoList(snapshotEnabledResourcePackIds(Minecraft.getInstance()), includeHashes);
	}
	private static List<ResourcePackInfo> buildResourcePackInfoList(Collection<String> enabledPacks, boolean includeHashes) {
		List<ResourcePackInfo> resourcePackInfoList = new ArrayList<>();
		try {
			for (String packId : enabledPacks) {
				Path packPath = resolveResourcePackPath(packId);
				if (packPath == null) { continue; }
				String sha256Hash = includeHashes ? SHA256Utils.hash(packPath) : "excluded";
				resourcePackInfoList.add(new ResourcePackInfo(packId, sha256Hash));
			}
		} catch (Exception e) {
			MWLogger.LOGGER.warn("Failed to collect resource pack info: {}", e.getMessage());
		}
		return resourcePackInfoList;
	}
	public static List<ShaderPackInfo> generateShaderPackInfoList(boolean includeHashes) {
		return buildShaderPackInfoList(getCurrentShaderPackName(), includeHashes);
	}
	private static List<ShaderPackInfo> buildShaderPackInfoList(Optional<String> currentShaderPack, boolean includeHashes) {
		List<ShaderPackInfo> shaderPackInfoList = new ArrayList<>();
		try {
			if (currentShaderPack.isPresent()) {
				String packName = currentShaderPack.get();
				Path shaderPackPath = resolveShaderPackPath(packName);
				String sha256Hash;
				if (includeHashes && shaderPackPath != null) {
					sha256Hash = SHA256Utils.hash(shaderPackPath);
				} else if (includeHashes) {
					sha256Hash = SHA256Utils.hash(packName);
				} else { sha256Hash = "excluded"; }
				shaderPackInfoList.add(new ShaderPackInfo(packName, sha256Hash));
			}
		} catch (Exception e) {
			MWLogger.LOGGER.warn("Failed to collect shader pack info: {}", e.getMessage());
		}
		return shaderPackInfoList;
	}
	private static String getModHash(String modId) {
		return MOD_HASH_CACHE.computeIfAbsent(modId, ModWhitelistClientNetworkHandler::computeModHash);
	}
	private static String computeModHash(String modId) {
		if (SRE.MOD_ID.equals(modId)) {
			String selfDigest = JarAuthCore.getOrComputeSelfDigest();
			if (selfDigest != null && !selfDigest.isEmpty()) { return selfDigest; }
		}
		try {
			Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(modId);
			if (container.isPresent() && !container.get().getRootPaths().isEmpty()) {
				return SHA256Utils.hashPaths(container.get().getRootPaths());
			}
		} catch (Exception e) {
			MWLogger.LOGGER.warn("Failed to hash mod {} from root paths: {}", modId, e.getMessage());
		}
		String modInfo = modId + ":" + getModVersion(modId);
		return SHA256Utils.hash(modInfo);
	}
	private static Path resolveResourcePackPath(String packId) {
		if (packId == null || packId.isBlank()) { return null; }
		String fileName = packId;
		if (fileName.startsWith("file/")) {
			fileName = fileName.substring("file/".length());
		} else if (!fileName.endsWith(".zip")) { return null; }
		fileName = URLDecoder.decode(fileName, StandardCharsets.UTF_8);
		Path resourcePackDir = FabricLoader.getInstance().getGameDir().resolve("resourcepacks").normalize();
		Path path = resourcePackDir.resolve(fileName).normalize();
		if (!path.startsWith(resourcePackDir) || !Files.exists(path)) { return null; }
		return path;
	}
	private static Optional<String> getCurrentShaderPackName() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) { return Optional.empty(); }
		try {
			return Iris.getIrisConfig().getShaderPackName().filter(name -> !name.isBlank()).filter(name -> !"OFF".equalsIgnoreCase(name));
		} catch (Throwable throwable) {
			MWLogger.LOGGER.warn("Failed to read Iris shader pack config: {}", throwable.getMessage());
			return Optional.empty();
		}
	}
	private static Path resolveShaderPackPath(String packName) {
		Path shaderPackDir = FabricLoader.getInstance().getGameDir().resolve("shaderpacks").normalize();
		Path path = shaderPackDir.resolve(packName).normalize();
		if (path.startsWith(shaderPackDir) && Files.exists(path)) { return path; }
		Path zipPath = shaderPackDir.resolve(packName + ".zip").normalize();
		if (zipPath.startsWith(shaderPackDir) && Files.exists(zipPath)) { return zipPath; }
		return null;
	}
	private static String getModVersion(String modId) {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(modId)
				.map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
	}
}
