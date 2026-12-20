// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.registry.RoleComponents.Entry;
import io.wifi.starrailexpress.shop.OfferKey;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/** Resolves menu rows to code, without invoking a purchase or inspecting a stack's display name. */
final class OfferBindings {
    record Source(ResourceLocation item, int price, String id) {}
    record Binding(String id, int source) {}

    private OfferBindings() {}

    static List<Binding> bind(List<Entry> rows, List<Entry> packaged, List<Source> callbacks) {
        var byId = new HashMap<String, Integer>();
        var originalItems = new HashSet<ResourceLocation>();
        var ambiguous = new HashSet<ResourceLocation>();
        for (int i = 0; i < callbacks.size(); i++) {
            Source source = callbacks.get(i);
            if (!originalItems.add(source.item())) ambiguous.add(source.item());
            String id = source.id() == null ? OfferKey.itemId(source.item()) : OfferKey.requireId(source.id());
            if (byId.putIfAbsent(id, i) != null && source.id() != null) {
                throw invalid(i, "duplicate callback " + id);
            }
        }
        markRepeated(packaged, ambiguous);
        markRepeated(rows, ambiguous);
        var seen = new HashSet<String>();
        var result = new ArrayList<Binding>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            Entry row = rows.get(i);
            String id = row.offerId();
            String itemId = OfferKey.itemId(row.item());
            if (id == null && ambiguous.contains(row.item())) {
                // Old third-party packages can be used only in their original, fully verified order.
                if (!matchesOriginal(rows, packaged)) throw invalid(i, "ambiguous legacy item " + row.item());
                id = packaged.get(i).offerId();
                if (id == null) {
                    if (!matchesCallbacks(packaged, callbacks)) {
                        throw invalid(i, "unverified legacy callback for " + row.item());
                    }
                    id = "legacy/slot_" + i;
                    if (!seen.add(id)) throw invalid(i, "duplicate " + id);
                    result.add(new Binding(id, i));
                    continue;
                }
            }
            if (id == null) id = itemId;
            OfferKey.requireId(id);
            if (!seen.add(id)) throw invalid(i, "duplicate " + id);
            int source = byId.getOrDefault(id, -1);
            if (source < 0) {
                if (!id.equals(itemId) || originalItems.contains(row.item())) {
                    throw invalid(i, "unknown callback " + id + " for " + row.item());
                }
                // An ordinary item added by a pack has the standard inventory grant.
            } else {
                var binding = callbacks.get(source);
                if (!binding.item().equals(row.item()) || (binding.id() == null && ambiguous.contains(row.item()))) {
                    throw invalid(i, "callback mismatch for " + id + " / " + row.item());
                }
            }
            result.add(new Binding(id, source));
        }
        return List.copyOf(result);
    }

    private static void markRepeated(List<Entry> rows, Set<ResourceLocation> ambiguous) {
        var items = new HashSet<ResourceLocation>();
        for (var row : rows) if (!items.add(row.item())) ambiguous.add(row.item());
    }

    private static boolean matchesOriginal(List<Entry> rows, List<Entry> packaged) {
        if (rows.size() != packaged.size()) return false;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            var original = packaged.get(i);
            if (!original.item().equals(row.item()) || original.cost() != row.cost()
                    || original.maxPurchases() != row.maxPurchases()
                    || row.offerId() != null && !row.offerId().equals(original.offerId())) return false;
        }
        return true;
    }

    private static boolean matchesCallbacks(List<Entry> packaged, List<Source> callbacks) {
        if (packaged.size() != callbacks.size()) return false;
        for (int i = 0; i < packaged.size(); i++) {
            Entry row = packaged.get(i);
            Source source = callbacks.get(i);
            if (!row.item().equals(source.item()) || row.cost() != source.price()
                    || !Objects.equals(row.offerId(), source.id())) return false;
        }
        return true;
    }

    private static IllegalArgumentException invalid(int index, String detail) {
        return new IllegalArgumentException("components.shop_catalog.entries[" + index + "].offer_id: " + detail);
    }
}
