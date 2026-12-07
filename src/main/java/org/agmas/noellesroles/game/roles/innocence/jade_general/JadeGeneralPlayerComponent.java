// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.jade_general;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.TrainDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.event.AllowPlayerOpenLockedDoor;
import io.wifi.starrailexpress.event.DisallowPlayerOpenDoor;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.content.item.ReinforcementItem;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class JadeGeneralPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<JadeGeneralPlayerComponent> KEY = ModComponents.JADE_GENERAL;
    private static final int DASH_TICKS = 5;
    private static final double TARGET_RANGE = 2.5D;
    private static final double KNOCKBACK_PER_BLOCK = 0.5D;
    private static final int MAX_SLOW_LEVEL = 3;
    private static final int OLD_MAX_PERCENT = 8;
    private final Player player;
    public int kickHitCount = 0;
    private int dashTicks = 0;
    private boolean hitThisDash = false;
    public JadeGeneralPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return p == player; }
    public void sync() { KEY.sync(player); }
    @Override public void init() { kickHitCount = 0; dashTicks = 0; hitThisDash = false; sync(); }
    @Override public void clear() { init(); }
    public boolean useSkill() {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.JADE_GENERAL)) return false;
        this.dashTicks = DASH_TICKS;
        this.hitThisDash = false;
        sp.swing(InteractionHand.MAIN_HAND, true);
        Player pointBlank = findTargetInFront(sp);
        if (pointBlank != null) {
            performKick(sp, pointBlank);
            this.hitThisDash = true;
            this.dashTicks = 0;
        } else { applyDashVelocity(sp); }
        sp.setSprinting(false);
        if (player instanceof PlayerStaminaGetter stamina) { stamina.starrailexpress$setStamina(0f); }
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.8f);
        return true;
    }
    @Override public void serverTick() {
        if (dashTicks <= 0) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!(player instanceof ServerPlayer sp) || gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(sp, ModRoles.JADE_GENERAL) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            dashTicks = 0;
            return;
        }
        applyDashVelocity(sp);
        kickOpenNearbyDoors(sp);
        if (!hitThisDash) {
            Player target = findTargetInFront(sp);
            if (target != null) {
                performKick(sp, target);
                hitThisDash = true;
                dashTicks = 0;
                Vec3 v = sp.getDeltaMovement();
                Vec3 stopped = new Vec3(0, v.y, 0);
                sp.setDeltaMovement(stopped);
                sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), stopped));
                return;
            }
        }
        dashTicks--;
    }
    private void applyDashVelocity(ServerPlayer sp) {
        float yawRad = (float) Math.toRadians(sp.getYRot());
        double dirX = -Math.sin(yawRad);
        double dirZ = Math.cos(yawRad);
        double perTick = (double) NoellesRolesConfig.HANDLER.instance().jadeGeneralDashBlocks / DASH_TICKS;
        Vec3 motion = new Vec3(dirX * perTick, Math.max(sp.getDeltaMovement().y, 0.05D), dirZ * perTick);
        sp.setDeltaMovement(motion);
        sp.hurtMarked = true;
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), motion));
    }
    private Player findTargetInFront(ServerPlayer sp) {
        Vec3 selfPos = sp.position();
        float yawRad = (float) Math.toRadians(sp.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
        Player best = null;
        double bestDist = Double.MAX_VALUE;
        for (Player p : sp.level().players()) {
            if (p == sp || !GameUtils.isPlayerAliveAndSurvival(p)) continue;
            Vec3 to = flatten(p.position().subtract(selfPos));
            double dist = to.length();
            if (dist > TARGET_RANGE) continue;
            if (Math.abs(p.getY() - selfPos.y) > 2.0) continue;
            if (dist > 1.0e-4 && forward.dot(to.normalize()) < 0.3D) continue;
            if (!sp.hasLineOfSight(p)) continue;
            if (dist < bestDist) { bestDist = dist; best = p; }
        }
        return best;
    }
    private void performKick(ServerPlayer sp, Player target) {
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        Vec3 dir = flatten(target.position().subtract(sp.position()));
        if (dir.lengthSqr() < 1.0e-4) dir = flatten(sp.getLookAngle());
        dir = dir.normalize();
        double strength = config.jadeGeneralKnockbackBlocks * KNOCKBACK_PER_BLOCK;
        target.push(dir.x * strength, 0.168D, dir.z * strength);
        if (target instanceof ServerPlayer stp) {
            stp.hurtMarked = true;
            stp.connection.send(new ClientboundSetEntityMotionPacket(stp.getId(), stp.getDeltaMovement()));
        }
        target.setLastHurtByMob(sp);
        target.setLastHurtByPlayer(sp);
        boolean willCollide = knockbackHitsWall(target, dir, config.jadeGeneralKnockbackBlocks);
        int stunSeconds = willCollide ? config.jadeGeneralStunCollideSeconds : config.jadeGeneralStunSeconds;
        target.addEffect(new MobEffectInstance(org.agmas.noellesroles.init.ModEffects.MOVE_BANED,
                GameConstants.getInTicks(0, stunSeconds), 0, false, true, true));
        kickHitCount++;
        sync();
        int chancePercent = Math.min(OLD_MAX_PERCENT, 1 << Math.min(Math.max(0, kickHitCount - 1), 30));
        tryApplyPermaSlow(target, chancePercent);
        sp.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 1.0f);
        sp.displayClientMessage(
                Component.translatable("message.noellesroles.jade_general.kick_hit").withStyle(ChatFormatting.GREEN), true);
    }
    private void tryApplyPermaSlow(Player target, int chancePercent) {
        if (target.getRandom().nextInt(100) >= chancePercent) return;
        MobEffectInstance existing = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        int newLevel = 0;
        if (existing != null && !existing.showIcon() && existing.getDuration() == MobEffectInstance.INFINITE_DURATION) {
            newLevel = Math.min(MAX_SLOW_LEVEL - 1, existing.getAmplifier() + 1);
        }
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                MobEffectInstance.INFINITE_DURATION, newLevel, false, false, false));
        if (target instanceof ServerPlayer stp) {
            stp.displayClientMessage(Component.translatable("message.noellesroles.jade_general.slow_" + (newLevel + 1))
                            .withStyle(ChatFormatting.RED), true);
        }
    }
    private boolean knockbackHitsWall(Player target, Vec3 dir, int blocks) {
        Vec3 from = target.position().add(0, 0.5D, 0);
        Vec3 to = from.add(dir.scale(blocks));
        BlockHitResult hit = target.level().clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        return hit.getType() == HitResult.Type.BLOCK;
    }
    private void kickOpenNearbyDoors(ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) return;
        BlockPos base = sp.blockPosition();
        BlockPos.MutableBlockPos scanPos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    scanPos.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
                    openBlock(sp, level, scanPos);
                }
            }
        }
    }
    private static void openBlock(ServerPlayer sp, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof SmallDoorBlock doorBlock)) return;
        BlockPos lowerPos = doorBlock.getLowerHalfPos(state, pos);
        BlockState lowerState = level.getBlockState(lowerPos);
        if (!(lowerState.getBlock() instanceof SmallDoorBlock)) return;
        if (!(level.getBlockEntity(lowerPos) instanceof SmallDoorBlockEntity doorEntity)) return;
        if (!canKickOpenDoor(sp, level, doorBlock, lowerState, lowerPos, doorEntity)) return;
        Direction facing = lowerState.getValue(SmallDoorBlock.FACING);
        BlockPos neighborPos = lowerPos.relative(facing.getCounterClockWise());
        BlockState neighborState = level.getBlockState(neighborPos);
        if (neighborState.is(lowerState.getBlock()) && neighborState.getValue(SmallDoorBlock.FACING).getOpposite() == facing
                && level.getBlockEntity(neighborPos) instanceof SmallDoorBlockEntity neighborEntity
                && !canKickOpenDoor(sp, level, (SmallDoorBlock) neighborState.getBlock(), neighborState, neighborPos, neighborEntity)) {
            return;
        }
        SmallDoorBlock.toggleDoorStatic(lowerState, level, doorEntity, lowerPos);
    }
    private static boolean canKickOpenDoor(ServerPlayer sp, ServerLevel level, SmallDoorBlock doorBlock,
            BlockState lowerState, BlockPos lowerPos, SmallDoorBlockEntity doorEntity) {
        if (doorEntity.isOpen() || lowerState.getOptionalValue(BlockStateProperties.OPEN).orElse(false)) return false;
        if (doorEntity.isInCooldown() || doorEntity.isBlasted() || doorEntity.isJammed()) return false;
        if (!sp.isCreative() && DisallowPlayerOpenDoor.EVENT.invoker().cantOpen(sp)) return false;
        if (LockEntityManager.isDoorLocked(doorEntity)
                || LockEntityManager.getInstance().getNearByLockPos(lowerPos.above(), level) != null) {
            return false;
        }
        if (sp.isCreative() || AllowPlayerOpenLockedDoor.EVENT.invoker().allowOpen(sp)) {
            return true;
        }
        if (doorBlock instanceof TrainDoorBlock) {
            return false;
        }
        String keyName = doorEntity.getKeyName();
        if (keyName == null || keyName.isEmpty()) {
            return true;
        }
        if (keyName.contains("reinforced:") || keyName.contains("locked:")) {
            return false;
        }
        String baseKey = ReinforcementItem.getBaseKeyName(keyName);
        if (baseKey.isEmpty()) {
            return true;
        }
        Integer room = GameUtils.roomToPlayer.get(sp.getUUID());
        if (room != null && String.valueOf(room).equals(baseKey)) {
            return true;
        }
        return hasMatchingDoorKey(sp, baseKey);
    }
    private static boolean hasMatchingDoorKey(ServerPlayer sp, String baseKey) {
        for (ItemStack stack : sp.getInventory().items) {
            if (isMatchingKeyStack(stack, baseKey)) return true;
        }
        for (ItemStack stack : sp.getInventory().offhand) {
            if (isMatchingKeyStack(stack, baseKey)) return true;
        }
        return false;
    }
    private static boolean isMatchingKeyStack(ItemStack stack, String baseKey) {
        if (!stack.is(TMMItems.KEY)) return false;
        ItemLore lore = stack.get(DataComponents.LORE);
        return lore != null && !lore.lines().isEmpty() && lore.lines().getFirst().getString().equals(baseKey);
    }
    private static Vec3 flatten(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putInt("kickHitCount", kickHitCount);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        kickHitCount = tag.getInt("kickHitCount");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider p) {}
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider p) {}
}
