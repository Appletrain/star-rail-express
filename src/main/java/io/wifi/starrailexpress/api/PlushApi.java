// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
public final class PlushApi {
    public static final String PLUSH_NAMESPACE = Noellesroles.MOD_ID;
    public static final String PLUSH_SUFFIX = "_plush";
    private PlushApi() {
    }
    private static String toPlushPath(String skinName) {
        String name = skinName.toLowerCase(Locale.ROOT).trim();
        if (name.isEmpty()) { return null; }
        return name.endsWith(PLUSH_SUFFIX) ? name : name + PLUSH_SUFFIX;
    }
    public static Optional<Item> getPlushForSkin(String skinName) {
        if (skinName == null) { return Optional.empty(); }
        String path = toPlushPath(skinName);
        if (path == null) { return Optional.empty(); }
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(PLUSH_NAMESPACE, path));
    }
    public static boolean hasPlush(String skinName) { return getPlushForSkin(skinName).isPresent(); }
    public static ItemStack createPlushStack(String skinName) {
        return getPlushForSkin(skinName).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }
    public static List<String> availableSkinNames() {
        List<String> names = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (id.getNamespace().equals(PLUSH_NAMESPACE) && id.getPath().endsWith(PLUSH_SUFFIX)) {
                String path = id.getPath();
                names.add(path.substring(0, path.length() - PLUSH_SUFFIX.length()));
            }
        }
        names.sort(null);
        return names;
    }
}
