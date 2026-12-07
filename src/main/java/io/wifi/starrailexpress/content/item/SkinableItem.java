// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import net.minecraft.world.item.Item;
public abstract class SkinableItem extends Item {
    public SkinableItem(Properties properties) { super(properties); }
    public abstract String getItemSkinType();
    public String getDefaultSkin() { return "default"; }
    public String[] getAvailableSkins() { return new String[] { "default" }; }
}
