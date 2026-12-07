// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import java.util.List;
public class BoneStaffItem extends Item implements SREItemProperties.LeftClickHurtable {
    public BoneStaffItem(Properties settings) { super(settings); }
    public static int maxDurability() {
        return Math.max(1, NoellesRolesConfig.HANDLER.instance().undeadLordBoneStaffDurability);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        return InteractionResultHolder.pass(user.getItemInHand(hand));
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (level.isClientSide() || !(entity instanceof Player player)) { return; }
        if (stack.getDamageValue() >= maxDurability() && !player.getCooldowns().isOnCooldown(this)) { stack.setDamageValue(0); }
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        int max = maxDurability();
        tooltip.add(Component.translatable("item.noellesroles.bone_staff.tooltip.durability",
                max - stack.getDamageValue(), max).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.bone_staff.tooltip.infection",
                (int) config.undeadLordBoneStaffInfection).withStyle(ChatFormatting.DARK_PURPLE));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
