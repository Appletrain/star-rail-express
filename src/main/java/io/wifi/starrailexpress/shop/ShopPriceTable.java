// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import java.util.*;
public final class ShopPriceTable {
    public record Entry(String itemId, int price) {
    }
    private final Map<String, List<Entry>> shops;
    private byte[] cachedBytes;
    private String cachedHash;
    public ShopPriceTable(Map<String, List<Entry>> shops) { this.shops = shops; }
    public List<Entry> get(String roleId) { return shops.get(roleId); }
    public Map<String, List<Entry>> shops() { return shops; }
    public static ShopPriceTable build() {
        Map<String, List<Entry>> shops = new LinkedHashMap<>();
        for (var roleEntry : TMMRoles.ROLES.entrySet()) {
            SRERole role = roleEntry.getValue();
            if (role == null) { continue; }
            List<ShopEntry> resolved = resolveEntries(role);
            if (resolved.isEmpty()) { continue; }
            List<Entry> entries = new ArrayList<>(resolved.size());
            for (ShopEntry entry : resolved) {
                String itemId = BuiltInRegistries.ITEM.getKey(entry.stack().getItem()).toString();
                entries.add(new Entry(itemId, entry.price()));
            }
            shops.put(roleEntry.getKey().toString(), entries);
        }
        return new ShopPriceTable(shops);
    }
    private static List<ShopEntry> resolveEntries(SRERole role) {
        List<ShopEntry> entries = ShopContent.getShopEntries(role.getIdentifier());
        if (entries != null && !entries.isEmpty()) { return entries; }
        return List.of();
    }
    public byte[] toBytes() {
        if (cachedBytes != null) { return cachedBytes; }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            List<String> roleIds = new ArrayList<>(shops.keySet());
            Collections.sort(roleIds);
            buf.writeVarInt(roleIds.size());
            for (String roleId : roleIds) {
                buf.writeUtf(roleId);
                List<Entry> entries = shops.get(roleId);
                buf.writeVarInt(entries.size());
                for (Entry entry : entries) {
                    buf.writeUtf(entry.itemId());
                    buf.writeVarInt(entry.price());
                }
            }
            byte[] out = new byte[buf.readableBytes()];
            buf.readBytes(out);
            cachedBytes = out;
            return out;
        } finally { buf.release(); }
    }
    public static ShopPriceTable fromBytes(byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            int roleCount = buf.readVarInt();
            Map<String, List<Entry>> shops = new LinkedHashMap<>();
            for (int i = 0; i < roleCount; i++) {
                String roleId = buf.readUtf();
                int entryCount = buf.readVarInt();
                List<Entry> entries = new ArrayList<>(entryCount);
                for (int j = 0; j < entryCount; j++) {
                    String itemId = buf.readUtf();
                    int price = buf.readVarInt();
                    entries.add(new Entry(itemId, price));
                }
                shops.put(roleId, entries);
            }
            ShopPriceTable table = new ShopPriceTable(shops);
            table.cachedBytes = data;
            return table;
        } finally { buf.release(); }
    }
    public String hash() {
        if (cachedHash == null) { cachedHash = sha256(toBytes()); }
        return cachedHash;
    }
    public static boolean isValidHash(String hash) {
        if (hash == null || hash.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = hash.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        return true;
    }
    public static String sha256(byte[] data) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(data);
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
