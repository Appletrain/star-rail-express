// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block.scene;
import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.content.block_entity.scene.ManholeBlockEntity;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.scene.ManholeRegistry;
import org.agmas.noellesroles.scene.SceneRoleAccess;
import org.jetbrains.annotations.Nullable;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public class ManholeBlock extends BaseEntityBlock implements TaskInstinctShowableInterface {
    public static final int TASK_INSTINCT_ID = 25;
    public static final double TRAVEL_RANGE = 48.0;
    private static final long MANHOLE_COOLDOWN_TICKS = 60 * 20;
    private static final Map<UUID, ManholeCooldown> manholeCooldownUntil = new HashMap<>();
    private static final long MANHOLE_CONFIRM_TICKS = 40;
    private static final Map<UUID, PendingManholeTeleport> pendingManholeTarget = new HashMap<>();
    private record ManholeCooldown(long untilTick, ResourceKey<Level> dimension, long roundStartTick) {
    }
    private record PendingManholeTeleport(BlockPos target, long expireTick, ResourceKey<Level> dimension, long roundStartTick) {
    }
    private static final VoxelShape TRAPDOOR_SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);
    public ManholeBlock(Properties settings) { super(settings); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return null; }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return TRAPDOOR_SHAPE;
    }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return TRAPDOOR_SHAPE;
    }
    private static boolean canUseManhole(Level level, Player player) {
        if (player == null || level == null || !GameUtils.isPlayerAliveAndSurvivalOrCreative(player)) {
            return false;
        }
        var role = SceneRoleAccess.roleOf(player);
        boolean hasRoleAccess = player.isCreative() || (role != null && role.canJumpManhole());
        if (!hasRoleAccess) {
            return false;
        }
        if (player.isCreative()) {
            return true;
        }
        return !player.hasEffect(ModEffects.MOVE_BANED)
                && !player.hasEffect(ModEffects.USED_BANED)
                && !player.hasEffect(ModEffects.SAFE_TIME)
                && (!player.hasEffect(ModEffects.TIME_STOP)
                        || TimeStopEffect.canMovePlayers.contains(player.getUUID()));
    }
    private static long currentRoundStartTick(Level level) {
        SREGameTimeComponent timeComp = SREGameTimeComponent.KEY.getNullable(level);
        return timeComp != null ? timeComp.getStartWorldTick() : 0L;
    }
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!canUseManhole(level, player)) { return InteractionResult.PASS; }
        if (level.isClientSide) { return InteractionResult.SUCCESS; }
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.CONSUME;
        }
        serverLevel.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 0.7F);
        pendingManholeTarget.remove(player.getUUID());
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverLevel);
        boolean gameRunning = gameWorld != null && gameWorld.isRunning();
        long roundStartTick = currentRoundStartTick(serverLevel);
        if (gameRunning && !sp.isCreative()) {
            ManholeCooldown cooldown = manholeCooldownUntil.get(player.getUUID());
            if (cooldown != null) {
                if (!cooldown.dimension().equals(serverLevel.dimension())
                        || cooldown.roundStartTick() != roundStartTick
                        || serverLevel.getGameTime() >= cooldown.untilTick()) {
                    manholeCooldownUntil.remove(player.getUUID());
                } else {
                    long diff = cooldown.untilTick() - serverLevel.getGameTime();
                    long remainingSec = Math.max(1L, (diff + 19L) / 20L);
                    sp.displayClientMessage(Component.translatable("message.noellesroles.manhole.cooldown", remainingSec), true);
                    return InteractionResult.CONSUME;
                }
            }
        }
        BlockPos target = ManholeRegistry.findInLookDirection(serverLevel, player, pos, TRAVEL_RANGE);
        if (target == null || !(serverLevel.getBlockState(target).getBlock() instanceof ManholeBlock)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.manhole.no_exit"), true);
            return InteractionResult.CONSUME;
        }
        pendingManholeTarget.put(player.getUUID(),
                new PendingManholeTeleport(target.immutable(), serverLevel.getGameTime() + MANHOLE_CONFIRM_TICKS,
                        serverLevel.dimension(), roundStartTick));
        sp.displayClientMessage(Component.translatable("message.noellesroles.manhole.press_pray",
                Component.keybind("key.noellesroles.fool_prayer")), true);
        return InteractionResult.CONSUME;
    }
    public static BlockPos consumePendingTarget(Player player) {
        if (player == null) { return null; }
        PendingManholeTeleport pending = pendingManholeTarget.remove(player.getUUID());
        if (pending == null) { return null; }
        Level level = player.level();
        if (level.getGameTime() > pending.expireTick()) { return null; }
        if (!level.dimension().equals(pending.dimension())) { return null; }
        if (pending.roundStartTick() != currentRoundStartTick(level)) { return null; }
        return pending.target();
    }
    public static void doTeleport(ServerPlayer player, BlockPos target, ServerLevel serverLevel) {
        if (!canUseManhole(serverLevel, player)) { return; }
        if (target == null || !ManholeRegistry.all(serverLevel).contains(target)
                || !(serverLevel.getBlockState(target).getBlock() instanceof ManholeBlock)) {
            player.displayClientMessage(Component.translatable("message.noellesroles.manhole.no_exit"), true);
            return;
        }
        if (!isManholeWithin2Blocks(serverLevel, player.blockPosition())) {
            player.displayClientMessage(Component.translatable("message.noellesroles.manhole.not_near"), true);
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverLevel);
        boolean gameRunning = gameWorld != null && gameWorld.isRunning();
        long roundStartTick = currentRoundStartTick(serverLevel);
        if (gameRunning && !player.isCreative()) {
            ManholeCooldown cooldown = manholeCooldownUntil.get(player.getUUID());
            if (cooldown != null && cooldown.dimension().equals(serverLevel.dimension())
                    && cooldown.roundStartTick() == roundStartTick
                    && serverLevel.getGameTime() < cooldown.untilTick()) {
                long diff = cooldown.untilTick() - serverLevel.getGameTime();
                long remainingSec = Math.max(1L, (diff + 19L) / 20L);
                player.displayClientMessage(Component.translatable("message.noellesroles.manhole.cooldown", remainingSec), true);
                return;
            }
            manholeCooldownUntil.put(player.getUUID(),
                    new ManholeCooldown(serverLevel.getGameTime() + MANHOLE_COOLDOWN_TICKS,
                            serverLevel.dimension(), roundStartTick));
        }
        double sx = player.getX();
        double sy = player.getY() + 1.0;
        double sz = player.getZ();
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, sx, sy, sz, 20, 0.3, 0.3, 0.3, 0.02);
        serverLevel.playSound(null, player.blockPosition(), SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE,
                SoundSource.BLOCKS, 0.9F, 1.2F);
        double tx = target.getX() + 0.5;
        double ty = target.getY() + 1.0;
        double tz = target.getZ() + 0.5;
        player.teleportTo(serverLevel, tx, ty, tz, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 12, 0, false, false, false));
        serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE, tx, ty, tz, 20, 0.3, 0.3, 0.3, 0.02);
        serverLevel.playSound(null, target, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundSource.BLOCKS, 0.9F, 0.9F);
    }
    private static boolean isManholeWithin2Blocks(ServerLevel level, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (level.getBlockState(center.offset(dx, dy, dz)).getBlock() instanceof ManholeBlock) { return true; }
                }
            }
        }
        return false;
    }
    @Nullable
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ManholeBlockEntity(pos, state); }
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        if (world.isClientSide) { return null; }
        return createTickerHelper(type, ModSceneBlocks.MANHOLE_ENTITY,
                (lvl, pos, s, be) -> ManholeBlockEntity.serverTick(lvl, pos, s, be));
    }
    @Override public int taskInstinctId() { return TASK_INSTINCT_ID; }
    @Override public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        if (player == null || player.isSpectator() || !player.isAlive()) { return false; }
        if (player.isCreative()) { return true; }
        SRERoleWorldComponent roleWorld = SRERoleWorldComponent.KEY.getNullable(player.level());
        SRERole role = roleWorld != null ? roleWorld.getRole(player) : null;
        return role != null && role.canJumpManhole();
    }
    @Override public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return new Color(0x35C7D6);
    }
}
