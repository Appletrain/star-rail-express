// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
public class WreathItem extends ArmorItem {
    @Override public Holder<SoundEvent> getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
    public WreathItem(Holder<ArmorMaterial> holder, Type type, Properties properties) { super(holder, type, properties); }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean bl) {
        if (!(entity instanceof Player pl)) { return; }
        ItemStack headItem = pl.getSlot(103).get();
        if (!headItem.equals(itemStack) || !itemStack.is(ModItems.WREATH)) { return; }
        if (itemStack.isDamageableItem() && itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
            pl.removeEffect(ModEffects.MOOD_REGENERATION);
            return;
        }
        pl.addEffect(new MobEffectInstance(ModEffects.MOOD_REGENERATION, 50, 0, true, false, true
        ));
        if (!level.isClientSide() && itemStack.isDamageableItem() && !pl.isCreative() && !pl.isSpectator()
                && level.getGameTime() % 20 == 0) { itemStack.setDamageValue(itemStack.getDamageValue() + 1); }
    }
}
