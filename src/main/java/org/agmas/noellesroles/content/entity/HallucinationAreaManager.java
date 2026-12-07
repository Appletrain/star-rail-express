// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
public class HallucinationAreaManager {
    private static final List<HallucinationArea> activeAreas = new ArrayList<>();
    public static void createHallucinationArea(ServerLevel world, Vec3 position, double radius,
                                                int durationTicks, int triggerIntervalTicks, Player owner) {
        activeAreas.add(new HallucinationArea(world, position, radius, durationTicks, triggerIntervalTicks, owner));
    }
    public static void tick() {
        Iterator<HallucinationArea> iterator = activeAreas.iterator();
        while (iterator.hasNext()) {
            HallucinationArea area = iterator.next();
            if (area.tick()) { iterator.remove(); }
        }
    }
    public static void clearAll() { activeAreas.clear(); }
    public static void applyHallucinationToPlayer(ServerPlayer player) {
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        float yawOffset = (player.getRandom().nextFloat() - 0.5f) * 180f;
        float pitchOffset = (player.getRandom().nextFloat() - 0.5f) * 120f;
        float newYaw = player.getYRot() + yawOffset;
        float newPitch = Math.max(-90f, Math.min(90f, player.getXRot() + pitchOffset));
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), newYaw, newPitch
        );
        if (!player.hasEffect(MobEffects.CONFUSION)) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 60, 1, false, false, false
            ));
        }
    }
    private static class HallucinationArea {
        private final ServerLevel world;
        private final Vec3 center;
        private final double radius;
        private final int triggerInterval;
        private final Player owner;
        private int remainingTicks;
        private int tickCounter = 0;
        public HallucinationArea(ServerLevel world, Vec3 center, double radius,
                                 int durationTicks, int triggerIntervalTicks, Player owner) {
            this.world = world;
            this.center = center;
            this.radius = radius;
            this.remainingTicks = durationTicks;
            this.triggerInterval = triggerIntervalTicks;
            this.owner = owner;
        }
        public boolean tick() {
            remainingTicks--;
            tickCounter++;
            if (remainingTicks <= 0) { return true; }
            if (tickCounter % 3 == 0) { spawnHallucinationParticles(); }
            if (tickCounter % triggerInterval == 0) { applyHallucinationToPlayersInRadius(); }
            return false;
        }
        private void spawnHallucinationParticles() {
            for (int i = 0; i < 80; i++) {
                double offsetX = (world.random.nextDouble() - 0.5) * radius * 2;
                double offsetY = world.random.nextDouble() * 5;
                double offsetZ = (world.random.nextDouble() - 0.5) * radius * 2;
                world.sendParticles(ParticleTypes.DRAGON_BREATH, center.x + offsetX, center.y + offsetY, center.z + offsetZ,
                        1, 0.1, 0.1, 0.1, 0.02);
                if (i % 2 == 0) {
                    world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            center.x + offsetX, center.y + offsetY, center.z + offsetZ, 2, 0.15, 0.15, 0.15, 0.03);
                }
                if (i % 3 == 0) {
                    world.sendParticles(ParticleTypes.WITCH, center.x + offsetX, center.y + offsetY, center.z + offsetZ,
                            1, 0.1, 0.1, 0.1, 0.02);
                }
            }
        }
        private void applyHallucinationToPlayersInRadius() {
            AABB area = new AABB(center.x - radius, center.y - 5, center.z - radius,
                    center.x + radius, center.y + 10, center.z + radius
            );
            List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area,
                    player -> GameUtils.isPlayerAliveAndSurvival(player) && player != owner
            );
            for (ServerPlayer player : players) {
                double distance = player.position().distanceTo(center);
                if (distance <= radius) {
                    for (int i = 0; i < 3; i++) { applyHallucinationToPlayer(player); }
                }
            }
        }
    }
}
