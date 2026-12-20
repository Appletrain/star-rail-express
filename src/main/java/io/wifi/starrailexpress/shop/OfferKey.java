// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/** Price, position and display item are deliberately not components of a named offer's identity. */
public record OfferKey(ResourceLocation role, String id) {
    public static final int MAX_ID_LENGTH = 192;

    public OfferKey {
        Objects.requireNonNull(role, "role");
        requireId(id);
    }

    public static String requireId(String id) {
        if (id == null || id.isEmpty() || id.length() > MAX_ID_LENGTH || !ResourceLocation.isValidPath(id)) {
            throw new IllegalArgumentException("shop_catalog.offer_id: invalid " + id);
        }
        return id;
    }

    /** The compatibility adapter assigns this only to unambiguous single-item rows. */
    public static String itemId(ResourceLocation item) {
        return requireId("item/" + item.getNamespace() + "/" + item.getPath());
    }

    /** Preserve the existing item cooldown for legacy entries. Named offers get independent clocks. */
    public ResourceLocation cooldown(ResourceLocation item) {
        return id.equals(itemId(item)) ? item : ResourceLocation.fromNamespaceAndPath(role.getNamespace(),
                "offers/" + role.getPath().length() + "/" + role.getPath() + "/" + id);
    }
}
