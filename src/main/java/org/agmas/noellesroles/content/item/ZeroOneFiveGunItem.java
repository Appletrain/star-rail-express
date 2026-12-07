// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import io.wifi.starrailexpress.client.render.TMMRenderLayers;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
record DelayedShotTask(long executeTick, ServerPlayer shooter, ServerPlayer target, boolean needsCooldown) {}
public class ZeroOneFiveGunItem extends SkinableItem {
    private static final int HIT_MARK_DURATION = 3 * 20;
    private static final float RANGE = 30.0f;
    private static final int COOLDOWN = 15 * 20;
    private static final Map<UUID, Map<UUID, Integer>> HIT_MARKS = new HashMap<>();
    private static final java.util.List<DelayedShotTask> DELAYED_SHOTS = new java.util.ArrayList<>();
    public ZeroOneFiveGunItem(Item.Properties settings) { super(settings); }
    public static void clearRuntimeState() { HIT_MARKS.clear(); DELAYED_SHOTS.clear(); }
    public static void register() { ServerTickEvents.END_SERVER_TICK.register(ZeroOneFiveGunItem::onServerTick); }
    private static void onServerTick(MinecraftServer server) {
        processDelayedShots(server.getTickCount());
        tickCleanup();
    }
    private static boolean isShooterAllowed(Player shooter, Level world) {
        if (shooter == null || !GameUtils.isPlayerAliveAndSurvivalOrCreative(shooter)) {
            return false;
        }
        if (shooter.isCreative()) {
            return true;
        }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.getNullable(world);
        if (gameComponent == null || !gameComponent.isRunning()) {
            return false;
        }
        if (shooter.hasEffect(ModEffects.SAFE_TIME)
                || shooter.hasEffect(ModEffects.USED_BANED)
                || (shooter.hasEffect(ModEffects.TIME_STOP)
                        && !TimeStopEffect.canMovePlayers.contains(shooter.getUUID()))) {
            return false;
        }
        SRERole role = gameComponent.getRole(shooter);
        return role == null || role.onUseGun(shooter);
    }
    @Override public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user,
            @NotNull InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(user)) { return InteractionResultHolder.pass(stack); }
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
        if (world.isClientSide) {
            if (!handleClientUse(world, user)) { return InteractionResultHolder.fail(stack); }
        } else {
            if (!isShooterAllowed(user, world)) { return InteractionResultHolder.fail(stack); }
        }
        return InteractionResultHolder.consume(stack);
    }
    @Environment(EnvType.CLIENT)
    private static boolean handleClientUse(Level world, Player user) {
        SREGameWorldComponent gameComponent = SREClient.gameComponent;
        if (!user.isCreative()) {
            if (gameComponent == null || !gameComponent.isRunning()) { return false; }
            if (user.hasEffect(ModEffects.SAFE_TIME)
                    || user.hasEffect(ModEffects.USED_BANED)
                    || (user.hasEffect(ModEffects.TIME_STOP)
                            && !TimeStopEffect.canMovePlayers.contains(user.getUUID()))) {
                return false;
            }
            SRERole role = gameComponent.getRole(user);
            if (role != null && !role.onUseGun(user)) { return false; }
        } else if (gameComponent != null) {
            SRERole role = gameComponent.getRole(user);
            if (role != null && !role.onUseGun(user)) { return false; }
        }
        HitResult collision = getGunTarget(user);
        if (collision instanceof EntityHitResult entityHitResult) {
            Entity target = entityHitResult.getEntity();
            ClientPlayNetworking.send(new ZeroOneFiveShootPayload(target.getId(), false));
            CrosshairaddonsCompat.arrowHit();
        } else { ClientPlayNetworking.send(new ZeroOneFiveShootPayload(-1, false)); }
        user.setXRot(user.getXRot() - 4.0F);
        spawnHandParticle();
        world.playSound(user, user.getX(), user.getY(), user.getZ(),
                TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }
    public static void onHit(ServerPlayer shooter, ServerPlayer target) {
        if (shooter == null || target == null || shooter == target
                || shooter.isRemoved() || target.isRemoved()
                || shooter.level() != target.level()
                || target.hasEffect(ModEffects.SAFE_TIME)
                || shooter.distanceToSqr(target) > RANGE * RANGE) {
            return;
        }
        UUID shooterUUID = shooter.getUUID();
        UUID targetUUID = target.getUUID();
        Map<UUID, Integer> shooterMarks = HIT_MARKS.computeIfAbsent(shooterUUID, k -> new HashMap<>());
        if (shooterMarks.containsKey(targetUUID)) {
            GameUtils.killPlayer(target, true, shooter, GameConstants.DeathReasons.ZERO_ONE_FIVE);
            shooterMarks.remove(targetUUID);
            DELAYED_SHOTS.removeIf(task -> task.shooter().getUUID().equals(shooterUUID)
                    && task.target().getUUID().equals(targetUUID));
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HIT_MARK_DURATION, 1, false, false));
            target.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, target.getX(), target.getY()+1, target.getZ(),
                    5,0.2,0.2,0.2,0.35
            );
            shooterMarks.put(targetUUID, HIT_MARK_DURATION);
            long currentTick = shooter.server.getTickCount();
            DELAYED_SHOTS.add(new DelayedShotTask(currentTick + 9, shooter, target, true));
        }
    }
    public static int getCooldown() { return COOLDOWN; }
    private static void shootSecondShot(ServerPlayer shooter, ServerPlayer target) {
        if (shooter.distanceToSqr(target) > RANGE * RANGE) { return; }
        Vec3 startPos = shooter.getEyePosition(1.0F);
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        Vec3 targetEye = target.getEyePosition(1.0F);
        BlockHitResult centerHit = shooter.level().clip(new ClipContext(
                startPos, targetCenter, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        BlockHitResult eyeHit = shooter.level().clip(new ClipContext(
                startPos, targetEye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        boolean blocked = centerHit.getType() == HitResult.Type.BLOCK && eyeHit.getType() == HitResult.Type.BLOCK;
        Vec3 hitPos = !blocked ? targetCenter : centerHit.getLocation();
        shooter.level().playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
        org.agmas.noellesroles.gunfx.GunTracers.broadcast(shooter, !blocked ? target : null, RANGE);
        for (ServerPlayer tracking : PlayerLookup.tracking(shooter)) {
            PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(shooter.getId()));
        }
        PacketTracker.sendToClient(shooter, new ShootMuzzleS2CPayload(shooter.getId()));
        spawnBulletTrail(shooter, hitPos);
        if (!blocked && !target.hasEffect(ModEffects.SAFE_TIME) && GameUtils.isPlayerAliveAndSurvival(target)) {
            GameUtils.killPlayer(target, true, shooter, GameConstants.DeathReasons.ZERO_ONE_FIVE);
            UUID shooterUUID = shooter.getUUID();
            UUID targetUUID = target.getUUID();
            Map<UUID, Integer> shooterMarks = HIT_MARKS.get(shooterUUID);
            if (shooterMarks != null) { shooterMarks.remove(targetUUID); }
        }
    }
    private static void spawnBulletTrail(ServerPlayer shooter, Vec3 hitPos) {
        Vec3 startPos = shooter.getEyePosition(1.0F);
        Vec3 direction = hitPos.subtract(startPos);
        double distance = direction.length();
        if (distance <= 0) return;
        direction = direction.normalize();
        double stepSize = 0.5;
        int particleCount = (int) (distance / stepSize);
        for (int i = 0; i < particleCount; i++) {
            double ratio = (double) i / particleCount;
            Vec3 particlePos = startPos.add(direction.x * distance * ratio, direction.y * distance * ratio,
                    direction.z * distance * ratio);
            double offsetX = (shooter.level().getRandom().nextFloat() - 0.5) * 0.2;
            double offsetY = (shooter.level().getRandom().nextFloat() - 0.5) * 0.2;
            double offsetZ = (shooter.level().getRandom().nextFloat() - 0.5) * 0.2;
            ((ServerLevel) shooter.level()).sendParticles(ParticleTypes.SMOKE, particlePos.x + offsetX, particlePos.y + offsetY,
                    particlePos.z + offsetZ, 1, 0, 0.02, 0, 0.01);
        }
    }
    public static void tickCleanup() {
        HIT_MARKS.entrySet().removeIf(entry -> {
            entry.getValue().entrySet().removeIf(mark -> {
                int remaining = mark.getValue() - 1;
                if (remaining <= 0) { return true; }
                mark.setValue(remaining);
                return false;
            });
            return entry.getValue().isEmpty();
        });
    }
    public static void processDelayedShots(long currentTick) {
        Iterator<DelayedShotTask> iterator = DELAYED_SHOTS.iterator();
        while (iterator.hasNext()) {
            DelayedShotTask task = iterator.next();
            if (currentTick >= task.executeTick()) {
                iterator.remove();
                ServerPlayer shooter = task.shooter();
                ServerPlayer target = task.target();
                if (shooter == null || shooter.isRemoved() || !GameUtils.isPlayerAliveAndSurvivalOrCreative(shooter)) {
                    continue;
                }
                if (!shooter.isCreative()) {
                    SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(shooter.serverLevel());
                    if (gameWorld == null || !gameWorld.isRunning()
                            || shooter.hasEffect(ModEffects.SAFE_TIME)
                            || shooter.hasEffect(ModEffects.USED_BANED)
                            || (shooter.hasEffect(ModEffects.TIME_STOP)
                                    && !TimeStopEffect.canMovePlayers.contains(shooter.getUUID()))) {
                        continue;
                    }
                    SRERole role = gameWorld.getRole(shooter);
                    if (role != null && !role.onUseGun(shooter)) {
                        continue;
                    }
                }
                ItemStack mainHand = shooter.getMainHandItem();
                ItemStack offHand = shooter.getOffhandItem();
                if (!mainHand.is(ModItems.ZERO_ONE_FIVE_GUN) && !offHand.is(ModItems.ZERO_ONE_FIVE_GUN)) { continue; }
                if (target == null || target.isRemoved() || !target.isAlive()
                        || target.level() != shooter.level() || GameUtils.isPlayerSpectator(target)
                        || target.hasEffect(ModEffects.SAFE_TIME)
                        || shooter.distanceToSqr(target) > RANGE * RANGE) {
                    continue;
                }
                Map<UUID, Integer> shooterMarks = HIT_MARKS.get(shooter.getUUID());
                if (shooterMarks == null || !shooterMarks.containsKey(target.getUUID())) { continue; }
                shootSecondShot(shooter, target);
            }
        }
    }
    public static void clearPlayerData(UUID playerUUID) {
        HIT_MARKS.remove(playerUUID);
        for (Map<UUID, Integer> marks : HIT_MARKS.values()) { marks.remove(playerUUID); }
        DELAYED_SHOTS.removeIf(task -> task.shooter().getUUID().equals(playerUUID)
                || task.target().getUUID().equals(playerUUID));
    }
    public static HitResult getGunTarget(Player user) {
        return ProjectileUtil.getHitResultOnViewVector(user, entity -> {
            if (entity instanceof Player player) { return player != user && GameUtils.isPlayerAliveAndSurvival(player); }
            return false;
        }, RANGE);
    }
    @Environment(EnvType.CLIENT)
    public static void spawnHandParticle() {
        HandParticle handParticle = (new HandParticle()).setTexture(StarRailExpressID.watheId("textures/particle/gunshot.png"))
                .setPos(0.1F, 0.275F, -0.2F).setMaxAge(3.0F).setSize(0.5F).setVelocity(0.0F, 0.0F, 0.0F)
                .setLight(15, 15).setAlpha(new float[] { 1.0F, 0.1F }).setRenderLayer(TMMRenderLayers::additive);
        SREClient.handParticleManager.spawn(handParticle);
    }
    @Override public String getItemSkinType() { return "revolver"; }
}
