// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.data;
import io.wifi.starrailexpress.api.PlushApi;
import net.minecraft.world.item.Item;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
public final class ClientSponsorCache {
    private static volatile List<Item> plushItems = List.of();
    private static volatile Set<Item> plushItemSet = Set.of();
    private ClientSponsorCache() {
    }
    public static void update(List<String> names) {
        List<Item> items = new ArrayList<>();
        Set<Item> set = new LinkedHashSet<>();
        if (names != null) {
            for (String name : names) {
                PlushApi.getPlushForSkin(name).ifPresent(item -> {
                    if (set.add(item)) { items.add(item); }
                });
            }
        }
        plushItems = List.copyOf(items);
        plushItemSet = Set.copyOf(set);
    }
    public static List<Item> getPlushItems() { return plushItems; }
    public static boolean isSponsorPlush(Item item) { return plushItemSet.contains(item); }
    public static boolean isEmpty() { return plushItems.isEmpty(); }
    public static void clear() {
        plushItems = List.of();
        plushItemSet = Set.of();
    }
}
