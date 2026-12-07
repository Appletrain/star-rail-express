// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import dev.doctor4t.ratatouille.util.registrar.ItemRegistrar;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.*;
public class FunnyItems {
    public static final ItemRegistrar registrar = new ItemRegistrar(Noellesroles.MOD_ID);
    public static final Item HOT_POTATO = register(new HotPotatoItem(new Item.Properties().stacksTo(1)), "hot_potato");
    public static final Item BOWEN_BADGE = register(new BowenBadgeItem(new Item.Properties().stacksTo(1)), "bowen_badge");
    public static final Item SHISIYE = register(new ShisiyeItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)),
            "shisiye");
    public static final Item SUIKA_GOURD = register(
            new SuikaGourdItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)), "suika_gourd");
    public static final Item SUIKA_PILL = register(new SuikaPillItem(new Item.Properties().stacksTo(1).food(Foods.BEEF)),
            "suika_pill");
    public static final Item PROBLEM_SET = register(new ProblemSetItem(new Item.Properties().stacksTo(1)), "problem_set");
    public static final Item RAINBOW_HORSESHOE = register(new RainbowHorseshoeItem(new Item.Properties().stacksTo(1)),
            "rainbow_horseshoe");
    public static final Item CANYUESA_HORSESHOE = register(new CanyuesaHorseshoeItem(new Item.Properties().stacksTo(1)),
            "canyuesa_horseshoe");
    public static final Item SUPER_PIG_HORSESHOE = register(new SuperPigHorseshoeItem(new Item.Properties().stacksTo(1)),
            "super_pig_horseshoe");
    @SuppressWarnings("unchecked")
    public static Item register(Item item, String id) {
        var registeredItem = registrar.create(id, item,
                new ResourceKey[] { TMMItems.FUNNY_ITEMS_GROUP, TMMItems.NOELLESROLES_ALL_GROUP });
        TMMDescItems.introItems.add(registeredItem);
        return registeredItem;
    }
    public static void init() { registrar.registerEntries(); }
}
