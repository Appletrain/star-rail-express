// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block.scene;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.scene.SceneParticles;
import java.util.List;
public class DrippingStalactiteBlock extends Block {
    public static final BooleanProperty DRIPPING = BooleanProperty.create("dripping");
    public static final int WARN_DELAY = 15;
    private static final int MAX_DEPTH = 32;
    private static boolean restoring = false;
    public DrippingStalactiteBlock(Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any().setValue(DRIPPING, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DRIPPING);
    }
    private static int nextInterval(RandomSource random) { return 100 + random.nextInt(200); }
    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !restoring && !oldState.is(this) && !level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, 40);
        }
    }
    @Override public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) { level.scheduleTick(pos, this, nextInterval(random)); }
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(DRIPPING)) {
            level.setBlock(pos, state.setValue(DRIPPING, true), Block.UPDATE_CLIENTS);
            SceneParticles.column(level, pos.below(), ParticleTypes.DRIPPING_DRIPSTONE_WATER, 1.0, 0.0);
            level.playSound(null, pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.9F, 0.6F);
            level.scheduleTick(pos, this, WARN_DELAY);
        } else {
            level.setBlock(pos, state.setValue(DRIPPING, false), Block.UPDATE_CLIENTS);
            drop(level, pos);
            level.scheduleTick(pos, this, nextInterval(random));
        }
    }
    public static void drop(ServerLevel level, BlockPos pos) {
        BlockState self = level.getBlockState(pos);
        BlockState spike = Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                .setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP);
        FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, spike);
        falling.setHurtsEntities(8.0F, 40);
        falling.dropItem = false;
        restoring = true;
        level.setBlock(pos, self, Block.UPDATE_CLIENTS);
        restoring = false;
        level.playSound(null, pos, SoundEvents.STONE_FALL, SoundSource.BLOCKS, 1.0F, 0.9F);
        int floorY = pos.getY() - MAX_DEPTH;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int dy = 1; dy <= MAX_DEPTH; dy++) {
            cursor.set(pos.getX(), pos.getY() - dy, pos.getZ());
            BlockState below = level.getBlockState(cursor);
            if (!below.getCollisionShape(level, cursor).isEmpty()) {
                floorY = pos.getY() - dy + 1;
                break;
            }
        }
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
        SceneParticles.columnDown(level, Vec3.atCenterOf(pos), dust, pos.getY() - floorY, 0.0);
        level.sendParticles(dust, pos.getX() + 0.5, floorY + 0.2, pos.getZ() + 0.5, 40, 0.4, 0.2, 0.4, 0.15);
        level.playSound(null, new BlockPos(pos.getX(), floorY, pos.getZ()),
                SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.BLOCKS, 1.2F, 1.0F);
        AABB column = new AABB(pos.getX(), floorY, pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
        List<Player> victims = level.getEntitiesOfClass(Player.class, column,
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
        for (Player victim : victims) {
            GameUtils.forceKillPlayer(victim, true, null, GameConstants.DeathReasons.STALACTITE_IMPALE);
        }
    }
}
