// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block.scene;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import org.agmas.noellesroles.content.block_entity.scene.BreakingBridgeBlockEntity;
import org.agmas.noellesroles.init.ModSceneBlocks;
import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.index.DevItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
public class BreakingBridgeBlock extends SlabBlock implements EntityBlock {
    public static final BooleanProperty BROKEN = BooleanProperty.create("broken");
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");
    public static final MapCodec<BreakingBridgeBlock> CODEC = simpleCodec(BreakingBridgeBlock::new);
    protected final ThreadLocal<Boolean> recursionLock = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> redstonePropagationLock = ThreadLocal.withInitial(() -> false);
    @Override public MapCodec<? extends BreakingBridgeBlock> codec() { return CODEC; }
    @Override protected VoxelShape getVisualShape(BlockState blockState, BlockGetter blockGetter, BlockPos blockPos,
            CollisionContext collisionContext) {
        if (recursionLock.get()) { return Shapes.empty(); }
        recursionLock.set(true);
        try {
            if (!blockState.getValue(BROKEN)) {
                BlockEntity blockEntity = blockGetter.getBlockEntity(blockPos);
                if (blockEntity instanceof BreakingBridgeBlockEntity bbbe) {
                    if (bbbe.displayState != null) {
                        return bbbe.displayState.getVisualShape(blockGetter, blockPos, collisionContext);
                    }
                }
            }
            return Shapes.empty();
        } finally { recursionLock.set(false); }
    }
    @Override protected float getShadeBrightness(BlockState blockState, BlockGetter blockGetter, BlockPos blockPos) {
        if (recursionLock.get()) { return 1.0F; }
        recursionLock.set(true);
        try {
            if (!blockState.getValue(BROKEN)) {
                BlockEntity blockEntity = blockGetter.getBlockEntity(blockPos);
                if (blockEntity instanceof BreakingBridgeBlockEntity bbbe) {
                    if (bbbe.displayState != null) { return bbbe.displayState.getShadeBrightness(blockGetter, blockPos); }
                }
            }
            return 1.0F;
        } finally { recursionLock.set(false); }
    }
    @Override protected boolean propagatesSkylightDown(BlockState blockState, BlockGetter blockGetter, BlockPos blockPos) {
        if (recursionLock.get()) { return true; }
        recursionLock.set(true);
        try {
            if (!blockState.getValue(BROKEN)) {
                BlockEntity blockEntity = blockGetter.getBlockEntity(blockPos);
                if (blockEntity instanceof BreakingBridgeBlockEntity bbbe) {
                    if (bbbe.displayState != null) { return bbbe.displayState.propagatesSkylightDown(blockGetter, blockPos); }
                }
            }
            return true;
        } finally { recursionLock.set(false); }
    }
    @Override protected boolean skipRendering(BlockState blockState, BlockState blockState2, Direction direction) {
        return blockState2.is(this) ? true : super.skipRendering(blockState, blockState2, direction);
    }
    public BreakingBridgeBlock(Properties settings) {
        super(settings);
        this.registerDefaultState(this.defaultBlockState().setValue(BROKEN, false).setValue(POWERED, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BROKEN, POWERED);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(POWERED, false);
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext ecc) {
            if (ecc.getEntity() instanceof Player player) {
                if (ecc.isHoldingItem(DevItems.BREAKING_BRIDGE_TOOL)) { return Shapes.block(); }
                if (player.isCreative()) { return super.getShape(state, world, pos, context); }
            }
        }
        if (recursionLock.get()) {
            return state.getValue(BROKEN)
                    ? (context.isHoldingItem(ModSceneBlocks.BREAKING_BRIDGE.asItem()) ? Shapes.block() : Shapes.empty())
                    : super.getShape(state, world, pos, context);
        }
        recursionLock.set(true);
        try {
            if (!state.getValue(BROKEN)) {
                BlockEntity blockEntity = world.getBlockEntity(pos);
                if (blockEntity instanceof BreakingBridgeBlockEntity bbbe) {
                    if (bbbe.displayState != null) {
                        var t = bbbe.displayState.getShape(world, pos, context);
                        if (t != Shapes.empty())
                            return t;
                    }
                }
            }
            return state.getValue(BROKEN)
                    ? (context.isHoldingItem(ModSceneBlocks.BREAKING_BRIDGE.asItem()) ? Shapes.block() : Shapes.empty())
                    : super.getShape(state, world, pos, context);
        } finally { recursionLock.set(false); }
    }
    @Override public VoxelShape getCollisionShape(BlockState blockState, BlockGetter blockGetter, BlockPos blockPos,
            CollisionContext context) {
        if (recursionLock.get()) {
            return blockState.getValue(BROKEN) ? Shapes.empty()
                    : super.getCollisionShape(blockState, blockGetter, blockPos, context);
        }
        recursionLock.set(true);
        try {
            if (!blockState.getValue(BROKEN)) {
                BlockEntity blockEntity = blockGetter.getBlockEntity(blockPos);
                if (blockEntity instanceof BreakingBridgeBlockEntity bbbe) {
                    if (bbbe.displayState != null) {
                        var t = bbbe.displayState.getCollisionShape(blockGetter, blockPos, context);
                        if (t != Shapes.empty()) {
                            if (t.max(Axis.Y) < 0.375) {
                                var aabb = t.bounds();
                                t = Shapes.box(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, 0.375, aabb.maxZ);
                            }
                            return t;
                        }
                    }
                }
            }
            return blockState.getValue(BROKEN) ? Shapes.empty()
                    : super.getCollisionShape(blockState, blockGetter, blockPos, context);
        } finally { recursionLock.set(false); }
    }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
            BlockPos neighborPos, boolean moved) {
        if (level.isClientSide)
            return;
        if (redstonePropagationLock.get())
            return;
        boolean hasSignal = level.hasNeighborSignal(pos);
        boolean currentlyPowered = state.getValue(POWERED);
        if (hasSignal && !currentlyPowered) {
            redstonePropagationLock.set(true);
            try {
                int maxDist = 16;
                Queue<BlockPos> posQueue = new ArrayDeque<>();
                Queue<Integer> distQueue = new ArrayDeque<>();
                Set<BlockPos> visited = new HashSet<>();
                posQueue.add(pos);
                distQueue.add(0);
                visited.add(pos);
                while (!posQueue.isEmpty()) {
                    BlockPos current = posQueue.poll();
                    int dist = distQueue.poll();
                    BlockState currentState = level.getBlockState(current);
                    if (currentState.is(ModSceneBlocks.BREAKING_BRIDGE)) {
                        level.setBlock(current, currentState.setValue(POWERED, true), Block.UPDATE_CLIENTS);
                        if (level instanceof ServerLevel serverLevel) { startBreaking(currentState, serverLevel, current); }
                    }
                    if (dist >= maxDist)
                        continue;
                    for (Direction direction : Direction.values()) {
                        BlockPos neighbor = current.relative(direction);
                        if (visited.contains(neighbor))
                            continue;
                        BlockState neighborState = level.getBlockState(neighbor);
                        if (neighborState.is(ModSceneBlocks.BREAKING_BRIDGE)) {
                            visited.add(neighbor);
                            posQueue.add(neighbor);
                            distQueue.add(dist + 1);
                        }
                    }
                }
            } finally { redstonePropagationLock.set(false); }
        } else if (!hasSignal && currentlyPowered) {
            level.setBlock(pos, state.setValue(POWERED, false), Block.UPDATE_CLIENTS);
        }
    }
    @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!level.isClientSide && !state.getValue(BROKEN) && entity instanceof Player && level instanceof ServerLevel serverLevel
                && !serverLevel.getBlockTicks().hasScheduledTick(pos, this)) { startBreaking(state, serverLevel, pos); }
        super.stepOn(level, pos, state, entity);
    }
    public void startBreaking(BlockState state, ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof BreakingBridgeBlockEntity bbbe) {
            if (bbbe.nowTime < 0)
                bbbe.startBreaking(level, state, pos);
        }
    }
    public void startRecovery(BlockState state, ServerLevel level, BlockPos pos, int time) {
        level.scheduleTick(pos, this, time);
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlock(pos, state.setValue(BROKEN, false), Block.UPDATE_ALL);
        var entity = level.getBlockEntity(pos);
        if (entity instanceof BreakingBridgeBlockEntity bbbe) { bbbe.recoveried(level, state, pos, random); }
    }
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof BreakingBridgeBlockEntity) { level.removeBlockEntity(pos); }
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BreakingBridgeBlockEntity(pos, state);
    }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    @Override public ItemInteractionResult useItemOn(ItemStack itemStack, BlockState blockState, Level level, BlockPos blockPos,
            Player player, InteractionHand interactionHand, BlockHitResult blockHitResult) {
        if (!player.isCreative() || itemStack.isEmpty())
            return super.useItemOn(itemStack, blockState, level, blockPos, player, interactionHand, blockHitResult);
        if (itemStack.is(ModSceneBlocks.BREAKING_BRIDGE.asItem()) || itemStack.is(ModSceneBlocks.FAKE_BLOCK.asItem()))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var entity = level.getBlockEntity(blockPos);
        if (!(entity instanceof BreakingBridgeBlockEntity bbbe))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (bbbe.displayState != null) {
            if (!player.getOffhandItem().is(Items.DEBUG_STICK))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide)
            return ItemInteractionResult.SUCCESS;
        if (!itemStack.isEmpty()) {
            var diState = getBlockStateFromItem(player, interactionHand, blockHitResult, itemStack,
                    blockState.getOptionalValue(TYPE));
            if (diState == null) { return ItemInteractionResult.FAIL; }
            bbbe.setDisplayState(diState);
            player.displayClientMessage(Component.translatable("block.noellesroles.breaking_bridge.set_to",
                    diState.getBlock().getName()), true);
        }
        return ItemInteractionResult.SUCCESS;
    }
    @Override public InteractionResult useWithoutItem(BlockState blockState, Level level, BlockPos blockPos, Player player,
            BlockHitResult blockHitResult) {
        if (player.isCreative()) {
            ItemStack mainhand = player.getMainHandItem();
            if (mainhand.isEmpty()) {
                if (!level.isClientSide) {
                    if (player.isShiftKeyDown()) {
                        BlockEntity entity = level.getBlockEntity(blockPos);
                        if (entity instanceof BreakingBridgeBlockEntity bbbe) {
                            bbbe.addBreakingStage();
                            int b = bbbe.breakingStage;
                            player.displayClientMessage(
                                    Component.translatable("block.noellesroles.breaking_bridge.tip", getName(),b), true);
                            return InteractionResult.SUCCESS;
                        }
                    } else {
                        BlockEntity entity = level.getBlockEntity(blockPos);
                        if (entity instanceof BreakingBridgeBlockEntity bbbe) {
                            player.displayClientMessage(
                                    Component.translatable("block.noellesroles.breaking_bridge.info_tool",getName(),
                                            bbbe.displayState == null ? getName()
                                                    : bbbe.displayState.getBlock().getName(),
                                            bbbe.breakingStage, bbbe.breakingTime, bbbe.restoringTime), true);
                        }
                    }
                }
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }
    public static BlockState getBlockStateFromItem(Player player, InteractionHand interactionHand,
            BlockHitResult blockHitResult, ItemStack stack, Optional<SlabType> slabType) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) { return null; }
        BlockState state = blockItem.getBlock().defaultBlockState();
        try {
            var tstate = blockItem.getBlock().getStateForPlacement(
                            new BlockPlaceContext(player, interactionHand, stack, blockHitResult));
            if (tstate != null)
                state = tstate;
        } catch (Exception e) {
        }
        if (state == null)
            return Blocks.AIR.defaultBlockState();
        BlockItemStateProperties tag = stack.get(DataComponents.BLOCK_STATE);
        if (tag != null) {
            for (var entry : tag.properties().entrySet()) {
                String key = entry.getKey();
                Property<?> property = state.getBlock().getStateDefinition().getProperty(key);
                if (property != null) {
                    String value = entry.getValue();
                    state = setPropertyValue(state, property, value);
                }
            }
        } else {
            var slabTypeValue = slabType.orElse(null);
            if (state.hasProperty(TYPE)) { state = state.setValue(TYPE, slabTypeValue); }
            if (state.hasProperty(BlockStateProperties.HALF)) {
                if (slabTypeValue == SlabType.TOP) { state = state.setValue(BlockStateProperties.HALF, Half.TOP); }
            }
        }
        return state;
    }
    private static <T extends Comparable<T>> BlockState setPropertyValue(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(val -> state.setValue(property, val)).orElse(state);
    }
    @Override protected boolean triggerEvent(BlockState blockState, Level level, BlockPos blockPos, int i, int j) {
        super.triggerEvent(blockState, level, blockPos, i, j);
        BlockEntity blockEntity = level.getBlockEntity(blockPos);
        return blockEntity == null ? false : blockEntity.triggerEvent(i, j);
    }
    @Override protected MenuProvider getMenuProvider(BlockState blockState, Level level, BlockPos blockPos) {
        BlockEntity blockEntity = level.getBlockEntity(blockPos);
        return blockEntity instanceof MenuProvider ? (MenuProvider) blockEntity : null;
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState blockState,
            BlockEntityType<T> blockEntityType) {
        return createTickerHelper(blockEntityType, ModSceneBlocks.BREAKING_BRIDGE_ENTITY, (l, b, s, t) -> {
                    if (t instanceof BreakingBridgeBlockEntity d) { BreakingBridgeBlockEntity.tick(l, b, s, d); }
                });
    }
    protected static <E extends BlockEntity, A extends BlockEntity> BlockEntityTicker<A> createTickerHelper(
            BlockEntityType<A> blockEntityType, BlockEntityType<E> blockEntityType2, BlockEntityTicker<A> blockEntityTicker) {
        return blockEntityType2 == blockEntityType ? blockEntityTicker : null;
    }
}
