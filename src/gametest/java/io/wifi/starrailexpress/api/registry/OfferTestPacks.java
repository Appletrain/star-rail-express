// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.api.registry.RoleDataPackReloadListener.Entry;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Exercise the real merge, validation, publication and round lock without changing a world on disk. */
public final class OfferTestPacks implements AutoCloseable {
    private final Map<ResourceLocation, Entry> original = RolePacks.diagnostics();

    public List<RoleComponents.Entry> packaged(ResourceLocation role) {
        return RolePacks.packagedShop(role).entries();
    }

    public void override(ResourceLocation role, List<RoleComponents.Entry> rows) {
        var source = original.get(role);
        var lineage = new ArrayList<>(source.lineage());
        lineage.add("offer_probe/" + role.getNamespace() + ":sre_roles/" + role.getPath() + ".json [merge]");
        var updated = new TreeMap<>(original);
        var layer = new JsonObject();
        layer.addProperty("load_mode", "merge");
        var shop = new RoleComponents.Shop(RolePacks.packagedShop(role).initialCoins(), rows);
        var components = new JsonObject();
        components.add("starrailexpress:shop_catalog", RoleComponents.Shop.CODEC.encodeStart(JsonOps.INSTANCE, shop).getOrThrow());
        layer.add("components", components);
        try {
            var data = RoleDataPackReloadListener.merge(source.data(), layer);
            updated.put(role, RoleDataPackReloadListener.parse(role, data, lineage));
        } catch (RuntimeException ex) {
            updated.put(role, RoleDataPackReloadListener.invalid(role, lineage, ex));
        }
        load(updated);
    }

    public boolean rejected(ResourceLocation role, String detail) {
        var report = RolePacks.pending();
        var entry = report == null ? null : report.get(role);
        return entry != null && "INVALID".equals(entry.status())
                && entry.lineage().getLast().contains("sre_roles/" + role.getPath() + ".json")
                && entry.errorDetail().contains("offer_id") && entry.errorDetail().contains(detail);
    }

    private static void load(Map<ResourceLocation, Entry> entries) {
        RolePacks.stage(entries);
        RolePacks.acceptPrepared();
    }

    @Override public void close() {
        load(original);
        if (!RolePacks.diagnostics().equals(original)) throw new AssertionError("Failed to restore original role catalog");
    }
}
