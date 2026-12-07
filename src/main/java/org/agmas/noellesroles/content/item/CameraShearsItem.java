// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.content.block.CameraBlock;
import io.wifi.starrailexpress.content.block_entity.CameraBlockEntity;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.List;
public class CameraShearsItem extends Item implements AdventureUsable {
    private static final int USE_COOLDOWN = 30 * 20;
    private static final int BROKEN_TIME = 90 * 20;
    public CameraShearsItem(Properties settings) { super(settings); }
    @Override public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) { return InteractionResult.PASS; }
        if (player.getCooldowns().isOnCooldown(this))
            return InteractionResult.PASS;
        BlockPos clickedPos = context.getClickedPos();
        BlockEntity be = level.getBlockEntity(clickedPos);
        if (!(be instanceof CameraBlockEntity cbe)) { return InteractionResult.PASS; }
        if (level.isClientSide) { return InteractionResult.SUCCESS; }
        if (cbe.isBroken()) {
            player.displayClientMessage(Component.translatable("item.noellesroles.camera_shears.use_failed_broken"), true);
            return InteractionResult.FAIL;
        }
        ItemStack stack = context.getItemInHand();
        stack.hurtAndBreak(1, player,
                context.getHand().equals(InteractionHand.MAIN_HAND) ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        if (stack.getDamageValue() < stack.getMaxDamage()) {
            if (!player.isCreative()) { player.getCooldowns().addCooldown(this, USE_COOLDOWN); }
        }
        cbe.setBroken(BROKEN_TIME);
        CameraBlock.sendTip(player, level, clickedPos);
        return InteractionResult.SUCCESS;
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.camera_shears.tooltip").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
