// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.block.LockableButtonBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.List;
public class AlarmTrapItem extends Item implements AdventureUsable {
    public AlarmTrapItem(Properties settings) { super(settings); }
    @Override public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level world = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = world.getBlockState(pos);
        if (player == null)
            return InteractionResult.PASS;
        boolean isLockable = false;
        BlockPos lowerPos = pos;
        if (state.getBlock() instanceof SmallDoorBlock) {
            lowerPos = state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            isLockable = true;
        } else if (state.getBlock() instanceof LockableButtonBlock) { isLockable = true; }
        if (isLockable) {
            if (world.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity doorEntity) {
                if ((state.getBlock() instanceof LockableButtonBlock)
                        || ReinforcementItem.getBaseKeyName(doorEntity.getKeyName()).isEmpty()) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.engineer.not_support_door")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.FAIL;
                }
                if (doorEntity.isBlasted()) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.engineer.already_broken")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.FAIL;
                }
                if (hasDoorAlarmTrap(doorEntity)) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.engineer.already_trapped")
                                        .withStyle(ChatFormatting.YELLOW), true);
                    }
                    return InteractionResult.FAIL;
                }
                setDoorAlarmTrap(doorEntity, true);
                if (!world.isClientSide) {
                    SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                    world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                            SoundEvents.TRIPWIRE_ATTACH, SoundSource.BLOCKS, 0.7f, 1.2f);
                    player.displayClientMessage(Component.translatable("message.noellesroles.engineer.trap_placed")
                            .withStyle(ChatFormatting.GREEN), true);
                }
                if (!player.isCreative()) { context.getItemInHand().shrink(1); }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }
    public static boolean hasDoorAlarmTrap(DoorBlockEntity doorEntity) {
        String keyName = doorEntity.getKeyName();
        return keyName != null && keyName.contains("alarmed:");
    }
    public static void setDoorAlarmTrap(DoorBlockEntity fatheDoorEntity, boolean trapped) {
        Vec3i offsets[] = { new Vec3i(0, 0, 0), new Vec3i(0, 0, -1), new Vec3i(0, 0, 1), new Vec3i(-1, 0, 0),
                new Vec3i(1, 0, 0) };
        Level level = fatheDoorEntity.getLevel();
        if (level == null) {
            return;
        }
        BlockPos clickPos = fatheDoorEntity.getBlockPos();
        for (int i = 0; i < offsets.length; i++) {
            BlockPos pos = clickPos.offset(offsets[i]);
            if (level.getBlockEntity(pos) instanceof SmallDoorBlockEntity doorEntity) {
                String currentKeyName = doorEntity.getKeyName();
                if (currentKeyName == null)
                    currentKeyName = "";
                if (trapped) {
                    if (doorEntity.getBlockState().getBlock() instanceof LockableButtonBlock
                            || ReinforcementItem.getBaseKeyName(currentKeyName).isEmpty()) {
                        continue;
                    }
                    if (!hasDoorAlarmTrap(doorEntity)) {
                        doorEntity.setKeyName("alarmed:" + currentKeyName);
                        if (!level.isClientSide) {
                            doorEntity.sync();
                        }
                    }
                } else {
                    if (hasDoorAlarmTrap(doorEntity)) {
                        int index = currentKeyName.indexOf("alarmed:");
                        if (index != -1) {
                            doorEntity.setKeyName(currentKeyName.substring(0, index) + currentKeyName.substring(index + 8));
                            if (!level.isClientSide) {
                                doorEntity.sync();
                            }
                        }
                    }
                }
            }
        }
    }
    public static boolean triggerAlarmTrap(DoorBlockEntity doorEntity, Level world) {
        if (hasDoorAlarmTrap(doorEntity)) {
            setDoorAlarmTrap(doorEntity, false);
            if (!world.isClientSide) {
                BlockPos pos = doorEntity.getBlockPos();
                world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                        SoundEvents.BELL_BLOCK, SoundSource.MASTER, 3.0f, 0.8f);
                world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                        SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 3.0f, 0.5f);
                world.playSound(null, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                        SoundEvents.WARDEN_ROAR, SoundSource.MASTER, 1.5f, 2.0f);
            }
            return true;
        }
        return false;
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.alarm_trap.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.alarm_trap.tooltip2").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }
}
