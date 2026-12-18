// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.contract.record.ReplayTelemetryEvents;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.packet.CreateClientSmokeAreaPacket;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
public class ServerSmokeAreaManager {
    private static final List<SmokeArea> activeAreas = new ArrayList<>();
    private static final int BLINDNESS_DURATION = 60;
    public static void createSmokeArea(ServerLevel world, Vec3 position, double radius, int durationTicks) {
        ReplayTelemetryEvents.EVENT.invoker().smoke(world, position, radius, durationTicks);
        for (ServerPlayer player : world.players()) {
            ServerPlayNetworking.send(player, new CreateClientSmokeAreaPacket(position, radius, durationTicks));
        }
        activeAreas.add(new SmokeArea(world, position, radius, durationTicks));
    }
    public static void tick() {
        Iterator<SmokeArea> iterator = activeAreas.iterator();
        while (iterator.hasNext()) {
            SmokeArea area = iterator.next();
            if (area.tick()) { iterator.remove(); }
        }
    }
    public static void clearAll() { activeAreas.clear(); }
    private static class SmokeArea {
        private final ServerLevel world;
        private final Vec3 center;
        private final double radius;
        private int remainingTicks;
        private int tickCounter = 0;
        public SmokeArea(ServerLevel world, Vec3 center, double radius, int durationTicks) {
            this.world = world;
            this.center = center;
            this.radius = radius;
            this.remainingTicks = durationTicks;
        }
        public boolean tick() {
            remainingTicks--;
            tickCounter++;
            if (remainingTicks <= 0) { return true; }
            if (tickCounter % 20 == 1) { applyBlindnessToPlayers(); }
            return false;
        }
        private void applyBlindnessToPlayers() {
            AABB area = new AABB(center.x - radius, center.y - 1, center.z - radius,
                    center.x + radius, center.y + 4, center.z + radius
            );
            List<ServerPlayer> players = world.getEntitiesOfClass(ServerPlayer.class, area, GameUtils::isPlayerAliveAndSurvival
            );
            for (ServerPlayer player : players) {
                double distance = player.position().distanceTo(center);
                if (distance <= radius) {
                    player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS_DURATION, 0, false, false
                    ));
                }
            }
        }
    }
}
