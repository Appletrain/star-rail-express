// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.roster;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.network.RoleRosterSyncPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.modifiers.SREModifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public final class RoleRosterManager {
    public static final UUID CONFIG_UUID = new UUID(0L, 0x5_2_0_5_7_E_4_1L);
    public static final String PART = "role_roster";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long SAVE_TIMEOUT_MS = 4_000L;
    private static final Path LOCAL_FILE = FabricLoader.getInstance().getConfigDir().resolve("sre_role_roster.json");
    private static volatile RoleRosterState state = RoleRosterState.createDefault();
    private static volatile MinecraftServer server;
    private static boolean loaded, dirty;
    private RoleRosterManager() {
    }
    public static void registerEvents() {
        ServerLifecycleEvents.SERVER_STARTED.register(RoleRosterManager::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> flushBlocking());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { server = null; loaded = dirty = false; });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, srv) -> {
            if (SREConfig.instance().enableRoster)
                sendTo(handler.getPlayer());
        });
    }
    public static RoleRosterState getState() {
        if (!SREConfig.instance().enableRoster)
            return RoleRosterState.DISABLE;
        return state;
    }
    public static boolean isRoleEnabled(SRERole role) {
        if (!SREConfig.instance().enableRoster || !state.enabled)
            return true;
        return state.roleCounts.getOrDefault(role.identifier().toString(), 1) > 0;
    }
    public static boolean isModifierEnabled(SREModifier modifier) {
        if (!SREConfig.instance().enableRoster || !state.enabled)
            return true;
        return state.modifierCounts.getOrDefault(modifier.identifier().toString(), 1) > 0;
    }
    public static boolean isEnabled() { return SREConfig.instance().enableRoster && state.enabled; }
    private static void onServerStarted(MinecraftServer startedServer) {
        loaded = dirty = false;
        state = RoleRosterState.createDefault();
        if (!SREConfig.instance().enableRoster) return;
        server = startedServer;
        RoleRosterState local = readLocalFile();
        if (local != null) { state = local.normalized(); loaded = true; }
        broadcast();
    }
    public static void setFromJson(String json) {
        if (!SREConfig.instance().enableRoster) { return; }
        RoleRosterState incoming = fromJson(json);
        boolean enabled = incoming.enabled;
        incoming.normalized();
        state.roleCounts = incoming.roleCounts;
        state.modifierCounts = incoming.modifierCounts;
        state.enabled = enabled;
        afterMutated();
    }
    public static void setEnabled(boolean enabled) {
        if (!SREConfig.instance().enableRoster) { return; }
        if (state.enabled == enabled) { return; }
        state.enabled = enabled;
        afterMutated();
    }
    public static void setCount(String roleId, int count) {
        if (count <= 0) {
            state.roleCounts.remove(roleId);
        } else { state.roleCounts.put(roleId, count); }
        afterMutated();
    }
    public static void clear() {
        state.roleCounts.clear();
        state.modifierCounts.clear();
        afterMutated();
    }
    private static void afterMutated() {
        state.version = Math.max(System.currentTimeMillis(), state.version + 1L);
        state.normalized();
        dirty = true;
        writeLocalFile();
        saveToDatabase();
        broadcast();
    }
    private static void broadcast() {
        if (!SREConfig.instance().enableRoster)
            return;
        MinecraftServer srv = server;
        if (srv == null) { return; }
        String json = toJson(state);
        for (ServerPlayer player : srv.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, new RoleRosterSyncPayload(json));
        }
    }
    private static void sendTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, new RoleRosterSyncPayload(toJson(state)));
    }
    private static boolean isDatabaseEnabled() { return false; }
    private static void saveToDatabase() {}
    private static void flushBlocking() {
        writeLocalFile();
        if (!isDatabaseEnabled()) { return; }
    }
    private static RoleRosterState readLocalFile() {
        try {
            if (Files.notExists(LOCAL_FILE)) return RoleRosterState.createDefault();
            String json = Files.readString(LOCAL_FILE, StandardCharsets.UTF_8);
            return GSON.fromJson(json, RoleRosterState.class);
        } catch (Exception exception) {
            SRE.LOGGER.warn("[RoleRoster] 读取本地职业轮换配置失败", exception);
            return null;
        }
    }
    private static void writeLocalFile() {
        if (!loaded || !dirty || !SREConfig.instance().enableRoster) return;
        try {
            Files.createDirectories(LOCAL_FILE.getParent());
            Files.writeString(LOCAL_FILE, toJson(state), StandardCharsets.UTF_8);
            dirty = false;
        } catch (Exception exception) { SRE.LOGGER.warn("[RoleRoster] 写入本地职业轮换配置失败", exception); }
    }
    private static RoleRosterState fromJson(String json) {
        try {
            RoleRosterState parsed = GSON.fromJson(json, RoleRosterState.class);
            return parsed == null ? RoleRosterState.createDefault() : parsed.normalized();
        } catch (RuntimeException exception) { return RoleRosterState.createDefault(); }
    }
    private static String toJson(RoleRosterState value) { return GSON.toJson(value); }
}
