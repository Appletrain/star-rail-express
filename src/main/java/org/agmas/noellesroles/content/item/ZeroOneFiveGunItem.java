// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.util.WeaponRaycastUtils;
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
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public class ZeroOneFiveGunItem extends SkinableItem {
    public static final int HIT_MARK_DURATION = 3 * 20;
    public static final int SHOT_INTERVAL_TICKS = 10;
    private static final float RANGE = 30.0f;
    private static final int COOLDOWN = 15 * 20;
    private static final Map<UUID, Map<UUID, Integer>> HIT_MARKS = new HashMap<>();
    private static final Map<UUID, Integer> SECOND_SHOT_WINDOWS = new HashMap<>();
    public ZeroOneFiveGunItem(Item.Properties settings) { super(settings); }
    public static void clearRuntimeState() { HIT_MARKS.clear(); SECOND_SHOT_WINDOWS.clear(); }
    public static void register() { ServerTickEvents.END_SERVER_TICK.register(ZeroOneFiveGunItem::onServerTick); }
    private static void onServerTick(MinecraftServer server) {
        tickCleanup();
        List<UUID> expiredShooters = tickWindowExpirations();
        if (!expiredShooters.isEmpty() && server != null && server.getPlayerList() != null) {
            for (UUID shooterId : expiredShooters) {
                ServerPlayer shooter = server.getPlayerList().getPlayer(shooterId);
                if (shooter != null && !shooter.isRemoved() && !shooter.isCreative()
                        && GameUtils.isPlayerAliveAndSurvival(shooter)) {
                    shooter.getCooldowns().addCooldown(ModItems.ZERO_ONE_FIVE_GUN, COOLDOWN);
                }
            }
        }
    }
    static boolean isShooterAllowed(Player shooter, Level world) {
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
        Entity target = null;
        if (collision instanceof EntityHitResult entityHitResult) {
            target = entityHitResult.getEntity();
            ClientPlayNetworking.send(new ZeroOneFiveShootPayload(target.getId(), false));
            CrosshairaddonsCompat.arrowHit();
        } else { ClientPlayNetworking.send(new ZeroOneFiveShootPayload(-1, false)); }
        user.setXRot(user.getXRot() - 4.0F);
        spawnHandParticle();
        if (!user.isCreative() && !org.agmas.noellesroles.content.entity.UndeadEntity
                .shouldWaiveGunCooldown(gameComponent, user, target)) {
            user.getCooldowns().addCooldown(ModItems.ZERO_ONE_FIVE_GUN, SHOT_INTERVAL_TICKS);
        }
        return true;
    }
    /**
     * Advances the shooter's manual 2-shot magazine state and returns the cooldown (in ticks) to apply:
     * shot 1 enters a short chamber interval ({@link #SHOT_INTERVAL_TICKS}) with a 3-second follow-up window;
     * shot 2 ends the burst and triggers the full {@link #COOLDOWN}.
     */
    public static int consumeShotSlot(UUID shooterUUID) {
        if (shooterUUID == null) {
            return COOLDOWN;
        }
        if (SECOND_SHOT_WINDOWS.remove(shooterUUID) != null) {
            return COOLDOWN;
        }
        SECOND_SHOT_WINDOWS.put(shooterUUID, HIT_MARK_DURATION);
        return SHOT_INTERVAL_TICKS;
    }
    public static boolean hasPendingSecondShot(UUID shooterUUID) {
        return shooterUUID != null && SECOND_SHOT_WINDOWS.containsKey(shooterUUID);
    }
    static boolean recordTargetHit(UUID shooterUUID, UUID targetUUID) {
        Map<UUID, Integer> shooterMarks = HIT_MARKS.computeIfAbsent(shooterUUID, k -> new HashMap<>());
        if (shooterMarks.remove(targetUUID) != null) {
            if (shooterMarks.isEmpty()) {
                HIT_MARKS.remove(shooterUUID);
            }
            return true;
        }
        shooterMarks.put(targetUUID, HIT_MARK_DURATION);
        return false;
    }
    public static void onHit(ServerPlayer shooter, ServerPlayer target) {
        if (shooter == null || target == null || shooter == target
                || shooter.isRemoved() || target.isRemoved()
                || shooter.level() != target.level()
                || target.hasEffect(ModEffects.SAFE_TIME)
                || shooter.distanceToSqr(target) > RANGE * RANGE) {
            return;
        }
        if (recordTargetHit(shooter.getUUID(), target.getUUID())) {
            GameUtils.killPlayer(target, true, shooter, GameConstants.DeathReasons.ZERO_ONE_FIVE);
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HIT_MARK_DURATION, 1, false, false));
            target.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, target.getX(), target.getY() + 1, target.getZ(),
                    5, 0.2, 0.2, 0.2, 0.35);
        }
    }
    public static int getCooldown() { return COOLDOWN; }
    public static int getShotIntervalTicks() { return SHOT_INTERVAL_TICKS; }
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
    static List<UUID> tickWindowExpirations() {
        if (SECOND_SHOT_WINDOWS.isEmpty()) {
            return List.of();
        }
        List<UUID> expired = null;
        Iterator<Map.Entry<UUID, Integer>> it = SECOND_SHOT_WINDOWS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int remaining = entry.getValue() - 1;
            if (remaining <= 0) {
                if (expired == null) {
                    expired = new ArrayList<>();
                }
                expired.add(entry.getKey());
                it.remove();
            } else {
                entry.setValue(remaining);
            }
        }
        return expired != null ? expired : List.of();
    }
    public static void clearPlayerData(UUID playerUUID) {
        HIT_MARKS.remove(playerUUID);
        for (Map<UUID, Integer> marks : HIT_MARKS.values()) { marks.remove(playerUUID); }
        SECOND_SHOT_WINDOWS.remove(playerUUID);
    }
    public static HitResult getGunTarget(Player user) {
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(user, entity -> {
            if (entity instanceof Player player) { return player != user && GameUtils.isPlayerAliveAndSurvival(player); }
            return false;
        }, RANGE);
        if (!(hit instanceof EntityHitResult)) {
            HitResult undead = ProjectileUtil.getHitResultOnViewVector(user,
                    entity -> entity instanceof org.agmas.noellesroles.content.entity.UndeadEntity && !entity.isRemoved(), RANGE);
            if (undead instanceof EntityHitResult) { hit = undead; }
        }
        return WeaponRaycastUtils.includeExtraTargets(user, hit, 30, false);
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
