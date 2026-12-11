// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.server.network;
import net.exmo.sre.mod_whitelist.ModWhitelist;
import net.exmo.sre.mod_whitelist.common.auth.JarAuthCore;
import net.exmo.sre.mod_whitelist.common.network.JarAuthChallengePayload;
import net.exmo.sre.mod_whitelist.common.network.JarAuthResponsePayload;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.exmo.sre.mod_whitelist.server.config.MWServerConfig;
import net.exmo.sre.mod_whitelist.server.config.MismatchType;
import net.exmo.sre.mod_whitelist.server.storage.ViolationRecordStorage;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.apache.commons.lang3.tuple.Pair;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class JarAuthServerHandler {
    public static final long DEFAULT_RESPONSE_TIMEOUT_MS = 30_000L;
    public static final long MIN_RESPONSE_TIMEOUT_MS = 5_000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private record Pending(String nonce, long deadlineMillis) {
    }
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();
    private static boolean warnedUnsignedServer;
    private JarAuthServerHandler() {
    }
    public static long getConfiguredTimeoutMs() {
        Long configured = MWServerConfig.JAR_AUTH_TIMEOUT_MS.value();
        return configured == null ? DEFAULT_RESPONSE_TIMEOUT_MS : Math.max(MIN_RESPONSE_TIMEOUT_MS, configured);
    }
    public static void initialize() {
        ServerPlayNetworking.registerGlobalReceiver(JarAuthResponsePayload.ID, JarAuthServerHandler::handleResponse);
        if (MWServerConfig.ENABLE_JAR_KEY_AUTH.value()) { JarAuthCore.warmUpAsync(); }
    }
    public static void onPlayerJoin(ServerPlayer player) {
        if (ModWhitelistTimeoutTracker.isExemptFakePlayer(player)) { return; }
        if (!MWServerConfig.ENABLE_JAR_KEY_AUTH.value()) { return; }
        if (MWServerConfig.SKIP_VERIFICATION_FOR_OPS.value() && player.hasPermissions(2)) { return; }
        if (!JarAuthCore.hasKey()) {
            if (!warnedUnsignedServer) {
                warnedUnsignedServer = true;
                MWLogger.LOGGER.warn("[JarAuth] ENABLE_JAR_KEY_AUTH is on but the SERVER jar is unsigned "
                        + "(missing {}). Sign the jar with tools/sign_sre_jar.py — skipping enforcement.",
                        JarAuthCore.KEY_FILE_NAME);
            }
            return;
        }
        byte[] nonceBytes = new byte[16];
        RANDOM.nextBytes(nonceBytes);
        StringBuilder nonce = new StringBuilder(32);
        for (byte b : nonceBytes) {
            nonce.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        PENDING.put(player.getUUID(), new Pending(nonce.toString(), System.currentTimeMillis() + getConfiguredTimeoutMs()));
        ServerPlayNetworking.send(player, new JarAuthChallengePayload(nonce.toString()));
        MWLogger.LOGGER.debug("[JarAuth] Sent challenge to {}", player.getName().getString());
    }
    public static void onPlayerDisconnect(UUID uuid) { PENDING.remove(uuid); }
    public static void checkTimeouts(MinecraftServer server) {
        if (PENDING.isEmpty()) { return; }
        if (!MWServerConfig.ENABLE_JAR_KEY_AUTH.value()) {
            PENDING.clear();
            return;
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Pending> entry : PENDING.entrySet()) {
            if (now < entry.getValue().deadlineMillis()) { continue; }
            PENDING.remove(entry.getKey());
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                MWLogger.LOGGER.warn("[JarAuth] Player {} timed out without a jar auth response", player.getName().getString());
                disconnectWithViolation(player, "JarAuth: response timeout");
            }
        }
    }
    private static void handleResponse(JarAuthResponsePayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        Pending pending = PENDING.remove(player.getUUID());
        if (!MWServerConfig.ENABLE_JAR_KEY_AUTH.value() || pending == null) { return; }
        if (!payload.hasKey()) {
            MWLogger.LOGGER.warn("[JarAuth] Player {} runs an UNSIGNED jar", player.getName().getString());
            disconnectWithViolation(player, "JarAuth: unsigned client jar");
            return;
        }
        if (!ModWhitelist.MOD_VERSION.equals(payload.version())) {
            MWLogger.LOGGER.warn("[JarAuth] Player {} version mismatch: client={}, server={}",
                    player.getName().getString(), payload.version(), ModWhitelist.MOD_VERSION);
            disconnectWithViolation(player, "JarAuth: version mismatch " + payload.version());
            return;
        }
        String expected = JarAuthCore.computeResponse(pending.nonce(), ModWhitelist.MOD_VERSION);
        if (expected == null || !JarAuthCore.responsesEqual(expected, payload.response())) {
            MWLogger.LOGGER.warn("[JarAuth] Player {} failed jar auth (modified client jar?)", player.getName().getString());
            disconnectWithViolation(player, "JarAuth: HMAC mismatch");
            return;
        }
        MWLogger.LOGGER.info("[JarAuth] Player {} passed jar key authentication", player.getName().getString());
    }
    private static void disconnectWithViolation(ServerPlayer player, String detail) {
        List<Pair<String, MismatchType>> mismatches = List.of(Pair.of(detail, MismatchType.INSTALLED_BUT_SHOULD_NOT_INSTALL));
        ViolationRecordStorage.recordViolation(player.getName().getString(), player.getUUID(),
                PlayerNetworkInfoUtil.getPlayerIP(player), PlayerNetworkInfoUtil.getPlayerMACAddress(player), mismatches);
        player.connection.disconnect(Component.literal("客户端认证失败：请使用本服务器发布的官方签名客户端（版本需一致）\n"
                        + "Client authentication failed: please use the official signed client jar for this server."));
    }
}
