// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.LockableButtonBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
public class ReinforcementItem extends Item implements AdventureUsable {
    public ReinforcementItem(Properties settings) { super(settings); }
    @Override public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level world = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = world.getBlockState(pos);
        if (player == null)
            return InteractionResult.PASS;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        boolean isEngineer = gameWorld.isRole(player, ModRoles.ENGINEER);
        boolean isLockSmith = gameWorld.isRole(player, ModRoles.LOCKSMITH);
        boolean isLockable = false;
        BlockPos lowerPos = pos;
        if (state.getBlock() instanceof SmallDoorBlock) {
            lowerPos = state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            isLockable = true;
        } else if (state.getBlock() instanceof LockableButtonBlock) { isLockable = true; }
        if (isLockable) {
            if (world.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity doorEntity) {
                if (player.isShiftKeyDown()) {
                    if (doorEntity.isJammed()) {
                        doorEntity.setJammed(0);
                        if (!world.isClientSide) {
                            world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                                    SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0f, 1.2f);
                            player.displayClientMessage(Component.translatable("message.noellesroles.engineer.unjammed")
                                    .withStyle(ChatFormatting.GREEN), true);
                        }
                        return InteractionResult.SUCCESS;
                    }
                    if (isEngineer || isLockSmith) {
                        if (isDoorReinforced(doorEntity)) {
                            setDoorReinforced(doorEntity, false);
                            if (!world.isClientSide) {
                                world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                                        SoundEvents.ANVIL_HIT, SoundSource.BLOCKS, 0.5f, 1.2f);
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.engineer.removed_reinforcement")
                                                .withStyle(ChatFormatting.GREEN), true);
                                if (isLockSmith) {
                                    player.drop(new ItemStack(ModItems.REINFORCEMENT), true);
                                } else if (isEngineer) { giveOrDrop(player, new ItemStack(ModItems.REINFORCEMENT)); }
                            }
                            return InteractionResult.SUCCESS;
                        }
                        if (AlarmTrapItem.hasDoorAlarmTrap(doorEntity)) {
                            AlarmTrapItem.setDoorAlarmTrap(doorEntity, false);
                            if (!world.isClientSide) {
                                world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                                        SoundEvents.TRIPWIRE_DETACH, SoundSource.BLOCKS, 0.7f, 1.2f);
                                player.displayClientMessage(Component.translatable("message.noellesroles.engineer.removed_alarm")
                                                .withStyle(ChatFormatting.GREEN), true);
                                if (isLockSmith) {
                                    player.drop(new ItemStack(ModItems.ALARM_TRAP), true);
                                } else if (isEngineer) { giveOrDrop(player, new ItemStack(ModItems.ALARM_TRAP)); }
                            }
                            return InteractionResult.SUCCESS;
                        }
                        BlockPos lockPos = LockEntityManager.getInstance().getNearByLockPos(lowerPos.above(), world);
                        if (lockPos != null) {
                            LockEntity lockEntity = LockEntityManager.getInstance().getLockEntity(lockPos);
                            if (!world.isClientSide && lockEntity != null) {
                                world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                                        TMMSounds.BLOCK_DOOR_LOCKED, SoundSource.BLOCKS, 0.7f, 1.2f);
                                player.displayClientMessage(Component.translatable("message.noellesroles.engineer.removed_lock")
                                                .withStyle(ChatFormatting.GREEN), true);
                                ItemStack itemStack = new ItemStack(ModItems.LOCK_ITEM);
                                if (itemStack.getItem() instanceof LockItem lockItem) {
                                    lockItem.setLength(lockEntity.getLength());
                                    lockItem.setResistance(lockEntity.getResistance());
                                }
                                LockEntityManager.getInstance().removeLockEntity(lockPos, lockEntity);
                                if (isLockSmith) {
                                    player.drop(itemStack, true);
                                } else if (isEngineer) { giveOrDrop(player, itemStack); }
                                LockEntityManager.lockNearByDoors(doorEntity, world, false);
                            }
                            return InteractionResult.SUCCESS;
                        }
                        if (!world.isClientSide) {
                            player.displayClientMessage(Component.translatable("message.noellesroles.engineer.nothing_to_remove")
                                            .withStyle(ChatFormatting.YELLOW), true);
                        }
                        return InteractionResult.FAIL;
                    } else {
                        if (!world.isClientSide) {
                            player.displayClientMessage(Component.translatable("message.noellesroles.engineer.not_jammed")
                                            .withStyle(ChatFormatting.YELLOW), true);
                        }
                        return InteractionResult.FAIL;
                    }
                }
                if (doorEntity.isBlasted()) {
                    if (isLockSmith) {
                        if (player.getCooldowns().isOnCooldown(context.getItemInHand().getItem()))
                            return InteractionResult.FAIL;
                        player.getCooldowns().addCooldown(context.getItemInHand().getItem(), 20 * 30);
                        world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                                TMMSounds.BLOCK_DOOR_TOGGLE, SoundSource.BLOCKS, 0.7f, 1.5f);
                        if (!world.isClientSide) {
                            doorEntity.setBlasted(false);
                            doorEntity.setChanged();
                            player.displayClientMessage(Component.translatable("message.noellesroles.locksmith.fix")
                                            .withStyle(ChatFormatting.GREEN), true);
                        }
                        return InteractionResult.SUCCESS;
                    } else {
                        if (!world.isClientSide) {
                            player.displayClientMessage(Component.translatable("message.noellesroles.engineer.already_broken")
                                            .withStyle(ChatFormatting.RED), true);
                        }
                    }
                    return InteractionResult.FAIL;
                }
                if ((state.getBlock() instanceof LockableButtonBlock) || getBaseKeyName(doorEntity.getKeyName()).isEmpty()) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.engineer.not_support_door")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return InteractionResult.FAIL;
                }
                if (isDoorReinforced(doorEntity)) {
                    if (!world.isClientSide) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.engineer.already_reinforced")
                                        .withStyle(ChatFormatting.YELLOW), true);
                    }
                    return InteractionResult.FAIL;
                }
                setDoorReinforced(doorEntity, true);
                if (world instanceof ServerLevel) {
                    SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                }
                if (world.isClientSide) {
                    world.playSound(null, lowerPos.getX() + 0.5, lowerPos.getY() + 1, lowerPos.getZ() + 0.5,
                            SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5f, 1.5f);
                } else {
                    player.displayClientMessage(Component.translatable("message.noellesroles.engineer.reinforced")
                            .withStyle(ChatFormatting.GREEN), true);
                }
                if (!player.isCreative()) { context.getItemInHand().shrink(1); }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }
    private static void giveOrDrop(Player player, ItemStack stack) {
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
    }
    public static String getBaseKeyName(String keyName) {
        if (keyName == null) {
            return "";
        }
        return keyName.replace("alarmed:", "").replace("reinforced:", "").replace("locked:", "");
    }
    public static boolean isDoorReinforced(DoorBlockEntity doorEntity) {
        String keyName = doorEntity.getKeyName();
        return keyName != null && keyName.contains("reinforced:");
    }
    public static void setDoorReinforced(DoorBlockEntity fatheDoorEntity, boolean reinforced) {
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
                if (reinforced) {
                    if (doorEntity.getBlockState().getBlock() instanceof LockableButtonBlock
                            || getBaseKeyName(currentKeyName).isEmpty()) {
                        continue;
                    }
                    if (!isDoorReinforced(doorEntity)) {
                        doorEntity.setKeyName("reinforced:" + currentKeyName);
                        if (!level.isClientSide) {
                            doorEntity.sync();
                        }
                    }
                } else {
                    if (isDoorReinforced(doorEntity)) {
                        int index = currentKeyName.indexOf("reinforced:");
                        if (index != -1) {
                            doorEntity.setKeyName(currentKeyName.substring(0, index) + currentKeyName.substring(index + 11));
                            if (!level.isClientSide) {
                                doorEntity.sync();
                            }
                        }
                    }
                }
            }
        }
    }
    public static boolean consumeReinforcement(DoorBlockEntity doorEntity) {
        if (isDoorReinforced(doorEntity)) {
            setDoorReinforced(doorEntity, false);
            return true;
        }
        return false;
    }
    public static void unJamNearBy(UseOnContext context) {
        Level world = context.getLevel();
        BlockPos clickpos = context.getClickedPos();
        Vec3i offsets[] = { new Vec3i(0, 0, -1), new Vec3i(0, 0, 1), new Vec3i(-1, 0, 0), new Vec3i(1, 0, 0) };
        for (int i = 0; i < offsets.length; i++) {
            BlockPos pos = clickpos.offset(offsets[i]);
            BlockState state = world.getBlockState(pos);
            if (state.getBlock() instanceof SmallDoorBlock) {
                BlockPos lowerPos = state.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
                if (world.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity entity) { entity.setJammed(0); }
            }
        }
    }
}
