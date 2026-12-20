// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop.client;
import io.wifi.starrailexpress.api.registry.RolePacks;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.shop.ShopPriceTable;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
@Environment(EnvType.CLIENT)
public final class ShopPriceClientCache {
    public static final int MAX_FILES = 5;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("sre_shop_cache");
    private static final Path INDEX_FILE = ROOT.resolve("index.json");
    private static volatile ShopPriceTable applied;
    private static volatile String appliedHash;
    private static CacheIndex index;
    private static boolean initialized;
    private ShopPriceClientCache() {
    }
    private static final class CacheIndex { private Map<String, Long> entries = new HashMap<>(); }
    private static synchronized void ensureInit() {
        if (initialized) { return; }
        initialized = true;
        try {
            Files.createDirectories(ROOT);
        } catch (IOException e) { SRE.LOGGER.warn("[ShopPriceCache] failed to create cache dir", e); }
        index = loadIndex();
    }
    public static synchronized boolean handleHandshake(String hash) {
        ensureInit();
        if (hash == null || !ShopPriceTable.isValidHash(hash)) { return false; }
        if (hash.equals(appliedHash)) { return true; }
        Path file = cachePath(hash);
        if (!Files.isRegularFile(file)) { return false; }
        try {
            byte[] data = Files.readAllBytes(file);
            if (!ShopPriceTable.sha256(data).equals(hash)) {
                Files.deleteIfExists(file);
                index.entries.remove(hash);
                saveIndex();
                return false;
            }
            apply(hash, ShopPriceTable.fromBytes(data));
            touch(hash);
            return true;
        } catch (Exception e) {
            SRE.LOGGER.warn("[ShopPriceCache] failed to load cached table {}", hash, e);
            return false;
        }
    }
    public static synchronized void handleData(String hash, byte[] data) {
        ensureInit();
        if (data == null) { return; }
        ShopPriceTable table;
        try {
            table = ShopPriceTable.fromBytes(data);
        } catch (Exception e) {
            SRE.LOGGER.warn("[ShopPriceCache] failed to parse synced table", e);
            return;
        }
        apply(hash, table);
        if (hash != null && ShopPriceTable.isValidHash(hash) && ShopPriceTable.sha256(data).equals(hash)) {
            try {
                Files.createDirectories(ROOT);
                Files.write(cachePath(hash), data);
                touch(hash);
                enforceLimit(hash);
            } catch (IOException e) {
                SRE.LOGGER.warn("[ShopPriceCache] failed to persist synced table {}", hash, e);
            }
        }
    }
    private static void apply(String hash, ShopPriceTable table) {
        applied = table;
        appliedHash = hash;
    }
    public static int overrideBasePrice(ResourceLocation roleId, int index, ItemStack stack, int fallback) {
        // The synced role catalog projects the server price onto this exact offer.
        // The old disk table has no identity and may be from an earlier order.
        if (RolePacks.loaded()) return fallback;
        ShopPriceTable table = applied;
        if (table == null || roleId == null || stack == null) { return fallback; }
        List<ShopPriceTable.Entry> entries = table.get(roleId.toString());
        if (entries == null || index < 0 || index >= entries.size()) { return fallback; }
        ShopPriceTable.Entry entry = entries.get(index);
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (!entry.itemId().equals(itemId)) { return fallback; }
        return entry.price();
    }
    public static int overrideBasePrice(int index, ItemStack stack, int fallback) {
        Minecraft mc = Minecraft.getInstance();
        var gameComponent = SREClient.gameComponent;
        if (mc.player == null || gameComponent == null) { return fallback; }
        var role = gameComponent.getRole(mc.player);
        if (role == null) { return fallback; }
        return overrideBasePrice(role.getIdentifier(), index, stack, fallback);
    }
    private static Path cachePath(String hash) { return ROOT.resolve(hash + ".dat"); }
    private static void touch(String hash) {
        index.entries.put(hash, System.currentTimeMillis());
        saveIndex();
    }
    private static void enforceLimit(String keepHash) {
        if (index.entries.size() <= MAX_FILES) { return; }
        List<Map.Entry<String, Long>> candidates = new ArrayList<>(index.entries.entrySet());
        candidates.removeIf(e -> e.getKey().equals(keepHash));
        candidates.sort(Comparator.comparingLong(Map.Entry::getValue));
        for (Map.Entry<String, Long> e : candidates) {
            if (index.entries.size() <= MAX_FILES) { break; }
            try {
                Files.deleteIfExists(cachePath(e.getKey()));
            } catch (IOException ignored) {
            }
            index.entries.remove(e.getKey());
        }
        saveIndex();
    }
    private static CacheIndex loadIndex() {
        try {
            if (Files.isRegularFile(INDEX_FILE)) {
                CacheIndex loaded = GSON.fromJson(Files.readString(INDEX_FILE), CacheIndex.class);
                if (loaded != null && loaded.entries != null) { return loaded; }
            }
        } catch (Exception e) { SRE.LOGGER.warn("[ShopPriceCache] failed to load index", e); }
        return new CacheIndex();
    }
    private static void saveIndex() {
        try {
            Files.createDirectories(ROOT);
            Files.writeString(INDEX_FILE, GSON.toJson(index));
        } catch (IOException e) { SRE.LOGGER.warn("[ShopPriceCache] failed to save index", e); }
    }
}
