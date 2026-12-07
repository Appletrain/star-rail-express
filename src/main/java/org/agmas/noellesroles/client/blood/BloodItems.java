// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.blood;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.Set;
@Environment(EnvType.CLIENT)
public class BloodItems {
    private static final Set<ItemBlood> itemBloods = new HashSet<>();
    private static final Set<Item> items = new HashSet<>();
    public BloodItems() {
    }
    public static Set<ItemBlood> getBloods() { return itemBloods; }
    public static Set<Item> getItems() { return items; }
    public static void addItem(Item item, double strength, double directiveness, int minBlood, int maxBlood, Vec3 area) {
        itemBloods.add(new ItemBlood(item, strength, directiveness, minBlood, maxBlood, area));
        items.add(item);
    }
    @Environment(EnvType.CLIENT)
    public static class ItemBlood {
        public final Item item;
        public final double st;
        public final double dt;
        public final int minBlood;
        public final int maxBlood;
        public final Vec3 area;
        public ItemBlood(Item item, double strength, double directiveness, int minBlood, int maxBlood, Vec3 area) {
            this.item = item;
            this.st = strength;
            this.dt = directiveness;
            this.minBlood = minBlood;
            this.maxBlood = maxBlood;
            this.area = area;
        }
    }
}
