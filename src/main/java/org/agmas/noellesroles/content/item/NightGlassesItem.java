// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModItems;
public class NightGlassesItem extends ArmorItem {
    @Override public Holder<SoundEvent> getEquipSound() { return SoundEvents.ARMOR_EQUIP_WOLF; }
    public NightGlassesItem(Holder<ArmorMaterial> holder, Type type, Properties properties) { super(holder, type, properties); }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean bl) {
        if (level.isClientSide) { return; }
        if (entity instanceof Player pl) {
            ItemStack headItem = pl.getItemBySlot(EquipmentSlot.HEAD);
            if (headItem == itemStack && itemStack.is(ModItems.NIGHT_VISION_GLASSES)) {
                if (pl.tickCount % 20 == 0) {
                    if (itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
                        pl.removeEffect(MobEffects.NIGHT_VISION);
                        return;
                    }
                    if (!pl.isCreative() && !pl.isSpectator()) { itemStack.setDamageValue(itemStack.getDamageValue() + 1); }
                    if (itemStack.getDamageValue() >= itemStack.getMaxDamage()) {
                        pl.removeEffect(MobEffects.NIGHT_VISION);
                        return;
                    }
                    pl.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, false, false, false));
                }
            }
        }
    }
}
