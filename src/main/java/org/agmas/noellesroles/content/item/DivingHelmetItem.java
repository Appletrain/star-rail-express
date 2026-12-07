// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModItems;
public class DivingHelmetItem extends ArmorItem {
    @Override public Holder<SoundEvent> getEquipSound() { return SoundEvents.ARMOR_EQUIP_DIAMOND; }
    public DivingHelmetItem(Holder<ArmorMaterial> holder, Type type, Properties properties) { super(holder, type, properties); }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean bl) {
        if (entity instanceof Player pl) {
            ItemStack headItem = pl.getSlot(103).get();
            if (headItem.equals(itemStack) && itemStack.is(ModItems.DIVING_HELMET)) {
                pl.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 50, 0, true, false, false
                ));
                pl.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 50, 0, true, false, false
                ));
            }
        }
    }
}
