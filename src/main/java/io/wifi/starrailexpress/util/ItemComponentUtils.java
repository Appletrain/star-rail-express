// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
public class ItemComponentUtils {
    public static void setCustomDataTagIntValue(ItemStack stack, String key, int value) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag;
        if (customData != null) {
            tag = customData.copyTag();
        } else { tag = new CompoundTag(); }
        tag.putInt(key, value);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
    public static int getCustomDataTagIntValue(ItemStack stack, String key) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains(key)) { return tag.getInt(key); }
        }
        return 0;
    }
}
