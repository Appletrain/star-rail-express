// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.mod_whitelist.common.auth;
import net.exmo.sre.mod_whitelist.common.utils.MWLogger;
import net.exmo.sre.mod_whitelist.common.utils.SHA256Utils;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.jetbrains.annotations.Nullable;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import static io.wifi.starrailexpress.SRE.MOD_ID;
public final class JarAuthCore {
    public static final String KEY_FILE_NAME = "sre_auth_key.txt";
    private static final AtomicBoolean WARMUP_STARTED = new AtomicBoolean(false);
    private static volatile String cachedDigest;
    private static volatile String cachedKey;
    private static volatile boolean resolved;
    private JarAuthCore() {
    }
    public static boolean hasKey() {
        resolve();
        return cachedKey != null;
    }
    @Nullable
    public static String getOrComputeSelfDigest() {
        resolve();
        return cachedDigest;
    }
    public static void warmUpAsync() {
        if (resolved || !WARMUP_STARTED.compareAndSet(false, true)) { return; }
        Thread thread = new Thread(JarAuthCore::warmUp, "SRE-JarAuth-WarmUp");
        thread.setDaemon(true);
        thread.start();
    }
    @Nullable
    public static String computeResponse(String nonceHex, String modVersion) {
        resolve();
        if (cachedKey == null || cachedDigest == null) { return null; }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(cachedKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal((cachedDigest + "|" + nonceHex + "|" + modVersion).getBytes(StandardCharsets.UTF_8));
            return bytesToHex(out);
        } catch (Exception e) {
            MWLogger.LOGGER.error("[JarAuth] Failed to compute HMAC response", e);
            return null;
        }
    }
    public static boolean responsesEqual(@Nullable String a, @Nullable String b) {
        if (a == null || b == null) { return false; }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
    public static void warmUp() { resolve(); }
    private static synchronized void resolve() {
        if (resolved) { return; }
        resolved = true;
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(MOD_ID);
        if (container.isEmpty() || container.get().getRootPaths().isEmpty()) {
            MWLogger.LOGGER.warn("[JarAuth] Cannot locate own mod container; jar auth unavailable");
            return;
        }
        try {
            for (Path root : container.get().getRootPaths()) {
                Path keyPath = root.resolve(KEY_FILE_NAME);
                if (Files.isRegularFile(keyPath)) {
                    cachedKey = Files.readString(keyPath, StandardCharsets.UTF_8).trim();
                    break;
                }
            }
            if (cachedKey == null || cachedKey.isEmpty()) {
                cachedKey = null;
                MWLogger.LOGGER.info("[JarAuth] No embedded auth key ({}) — jar is unsigned", KEY_FILE_NAME);
            }
            cachedDigest = SHA256Utils.hashPaths(container.get().getRootPaths());
            MWLogger.LOGGER.info("[JarAuth] Self digest computed: {}", cachedDigest);
        } catch (Exception e) {
            cachedKey = null;
            cachedDigest = null;
            MWLogger.LOGGER.error("[JarAuth] Failed to resolve jar auth material", e);
        }
    }
    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
