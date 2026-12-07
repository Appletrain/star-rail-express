// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
@Environment(EnvType.CLIENT)
public class ClientSmokeAreaManager {
    private static final List<SmokeArea> activeAreas = new ArrayList<>();
    public static void createSmokeArea(ClientLevel world, Vec3 position, double radius, int durationTicks) {
        if (position == null || durationTicks <= 0) return;
        activeAreas.add(new SmokeArea(position, radius, durationTicks));
    }
    public static void tick() {
        if (activeAreas.isEmpty()) return;
        Iterator<SmokeArea> iterator = activeAreas.iterator();
        while (iterator.hasNext()) {
            SmokeArea area = iterator.next();
            if (area.tick()) { iterator.remove(); }
        }
    }
    public static void clearAll() { activeAreas.clear(); }
    private static class SmokeArea {
        private final Vec3 center;
        private final double radius;
        private int remainingTicks;
        private int tickCounter = 0;
        public SmokeArea(Vec3 center, double radius, int durationTicks) {
            this.center = center;
            this.radius = radius;
            this.remainingTicks = durationTicks;
        }
        public boolean tick() {
            remainingTicks--;
            tickCounter++;
            if (remainingTicks <= 0) { return true; }
            if (tickCounter % 3 == 0) { spawnSmokeParticles(); }
            return false;
        }
        final int DISPLAY_LIMIT = 24;
        private void spawnSmokeParticles() {
            var client = Minecraft.getInstance();
            if (client == null || client.player == null || client.level == null)
                return;
            ClientLevel world = client.level;
            if (center.distanceToSqr(client.player.position()) >= DISPLAY_LIMIT * DISPLAY_LIMIT) { return; }
            for (int i = 0; i < 250; i++) {
                double offsetX = (world.random.nextDouble() - 0.5) * radius * 2;
                double offsetY = -1d + world.random.nextDouble() * 4.5;
                double offsetZ = (world.random.nextDouble() - 0.5) * radius * 2;
                int motionX = world.random.nextBoolean() ? -1 : 1;
                int motionY = world.random.nextBoolean() ? -1 : 1;
                int motionZ = world.random.nextBoolean() ? -1 : 1;
                world.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, center.x + offsetX,
                        center.y + offsetY, center.z + offsetZ, 0.1 * motionX, 0.1 * motionY, 0.1 * motionZ);
                if (i % 3 == 0) {
                    world.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, center.x + offsetX,
                            center.y + offsetY, center.z + offsetZ, 0.15 * motionX, 0.15 * motionY, 0.15 * motionZ);
                }
                if (i % 5 == 0) {
                    world.addAlwaysVisibleParticle(ParticleTypes.SMOKE, true, center.x + offsetX, center.y + offsetY,
                            center.z + offsetZ, 0.12 * motionX, 0.12 * motionY, 0.12 * motionZ);
                }
            }
        }
    }
}
