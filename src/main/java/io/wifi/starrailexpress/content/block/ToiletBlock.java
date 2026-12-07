// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.block;
import io.wifi.starrailexpress.content.block.entity.SeatEntity;
import io.wifi.starrailexpress.content.block_entity.ToiletBlockEntity;
import io.wifi.starrailexpress.index.TMMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
public class ToiletBlock extends CouchBlock implements EntityBlock {
    public static final VoxelShape SHAPE = Blocks.CHEST.defaultBlockState().getCollisionShape(null, null);
    public ToiletBlock(Properties settings) { super(settings); }
    @Override public Vec3 getNorthFacingSitPos(Level world, BlockState state, BlockPos pos) {
        return new Vec3(0.5f, -0.15f, 0.5f);
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isCreative()) {
            ItemStack mainHandItem = player.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack offHandItem = player.getItemInHand(InteractionHand.OFF_HAND);
            ItemStack poisonItem = null;
            if (mainHandItem.is(org.agmas.noellesroles.init.ModItems.TOILET_POISON)) {
                poisonItem = mainHandItem;
            } else if (offHandItem.is(org.agmas.noellesroles.init.ModItems.TOILET_POISON)) { poisonItem = offHandItem; }
            if (poisonItem != null && world.getBlockEntity(pos) instanceof ToiletBlockEntity blockEntity) {
                if (!blockEntity.hasPoison()) {
                    blockEntity.setHasPoison(true, player.getUUID());
                    poisonItem.shrink(1);
                    player.playNotifySound(SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.5F, 1.0F);
                    return InteractionResult.SUCCESS;
                }
                return InteractionResult.SUCCESS;
            }
        }
        float radius = 1;
        if (!player.isShiftKeyDown() && (player.position().subtract(pos.getCenter()).length() <= 1.4f
                        || player.position().add(0, 1d, 0).subtract(pos.getCenter()).length() <= 1.4f)
                && !(player.getMainHandItem().getItem() instanceof BlockItem blockItem
                        && blockItem.getBlock() instanceof MountableBlock)
                && world.getEntitiesOfClass(SeatEntity.class, AABB.ofSize(pos.getCenter(), radius, radius, radius),
                        entity -> entity.isAlive()).isEmpty()) {
            if (world.isClientSide) { return InteractionResult.sidedSuccess(true); }
            if (world.getBlockEntity(pos) instanceof ToiletBlockEntity toiletEntity && toiletEntity.hasPoison()) {
                io.wifi.starrailexpress.util.Scheduler.schedule(() -> {
                    if (player.isAlive() && player.getVehicle() instanceof io.wifi.starrailexpress.content.block.entity.SeatEntity seat) {
                        BlockPos seatPos = seat.getSeatPos();
                        if (seatPos != null && seatPos.equals(pos)) {
                            if (world.getBlockEntity(pos) instanceof io.wifi.starrailexpress.content.block_entity.ToiletBlockEntity currentToilet &&
                                currentToilet.hasPoison()) {
                                io.wifi.starrailexpress.util.PoisonComponentUtils.toiletPoison((net.minecraft.server.level.ServerPlayer) player, currentToilet, false);
                                player.displayClientMessage(
                                    net.minecraft.network.chat.Component.translatable("game.player.toilet_poisoned").withStyle(net.minecraft.ChatFormatting.RED),
                                    true
                                );
                            }
                        }
                    }
                }, 40);
            }
            return super.useWithoutItem(state, world, pos, player, hit);
        }
        return InteractionResult.PASS;
    }
    @Nullable
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ToiletBlockEntity(TMMBlockEntities.TOILET, pos, state);
    }
    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        if (!world.isClientSide || !type.equals(TMMBlockEntities.TOILET)) { return null; }
        return ToiletBlockEntity::clientTick;
    }
}
