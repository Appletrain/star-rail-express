// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.agmas.noellesroles.packet.HurricaneBurst;
import org.agmas.noellesroles.packet.HurricaneS2CPacket;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public class HurricaneEntity extends Entity {
    private static final int DEFAULT_MAX_AGE = 20 * 20;
    private static final double BASE_RADIUS = 1.2D;
    private static final double DEFAULT_HEIGHT = 8.0D;
    public static final DustParticleOptions PARTICLE =
            new DustParticleOptions(new Vector3f(0.72F, 0.86F, 0.95F), 1.35F);
    private final Map<UUID, Integer> caughtPlayers = new HashMap<>();
    private int age;
    private int maxAge = DEFAULT_MAX_AGE;
    private double height = DEFAULT_HEIGHT;
    private double homeX;
    private double homeY;
    private double homeZ;
    private int roamRadius;
    private double targetX;
    private double targetZ;
    public HurricaneEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }
    public void setMaxAgeSeconds(int seconds) { this.maxAge = Math.max(20, seconds * 20); }
    public void setHeight(double height) { this.height = Math.clamp(height, 2.0D, 325.0D); }
    public void setupRoaming(BlockPos home, int radius) {
        this.homeX = home.getX() + 0.5D;
        this.homeY = home.getY() + 1.0D;
        this.homeZ = home.getZ() + 0.5D;
        this.roamRadius = Math.max(1, radius);
        pickRoamTarget();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }
    @Override public void tick() {
        super.tick();
        age++;
        if (age > maxAge) {
            discard();
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel)) { return; }
        tickRoaming();
        spawnParticles(serverLevel);
        pullPlayers(serverLevel);
    }
    private void tickRoaming() {
        if (roamRadius <= 0) { return; }
        if (age % 80 == 1 || distanceToSqr(targetX, getY(), targetZ) < 0.5D) { pickRoamTarget(); }
        Vec3 toTarget = new Vec3(targetX - getX(), 0.0D, targetZ - getZ());
        if (toTarget.lengthSqr() > 0.001D) {
            Vec3 step = toTarget.normalize().scale(0.045D);
            setPos(getX() + step.x, homeY, getZ() + step.z);
        }
    }
    private void pickRoamTarget() {
        double angle = random.nextDouble() * Math.PI * 2.0D;
        double dist = Math.sqrt(random.nextDouble()) * roamRadius;
        this.targetX = homeX + Math.cos(angle) * dist;
        this.targetZ = homeZ + Math.sin(angle) * dist;
    }
    private void pullPlayers(ServerLevel level) {
        Vec3 center = position();
        double topSpread = height * 0.28D + 0.5D;
        double catchRadius = Math.max(3.2D, topSpread + 2.0D);
        AABB box = new AABB(center.x - catchRadius, center.y - 0.5D, center.z - catchRadius,
                center.x + catchRadius, center.y + height + 1.0D, center.z + catchRadius);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, box, GameUtils::isPlayerAliveAndSurvival)) {
            double dx = player.getX() - getX();
            double dz = player.getZ() - getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz < 0.01D) {
                dx = 0.01D;
                dz = 0.0D;
                horiz = 0.01D;
            }
            double y = Math.max(0.0D, player.getY() - getY());
            double visualRadius = 0.5D + y * 0.28D;
            if (horiz > visualRadius + 2.0D) { continue; }
            int caughtTicks = caughtPlayers.getOrDefault(player.getUUID(), 0) + 1;
            caughtPlayers.put(player.getUUID(), caughtTicks);
            double rx = dx / horiz;
            double rz = dz / horiz;
            double tx = -rz;
            double tz = rx;
            double orbitRadius = Math.max(1.2D, visualRadius * 0.9D);
            double radialForce = (horiz - orbitRadius) * 0.4D;
            double orbitSpeed = 1.8D + (1.0D - Mth.clamp(horiz / Math.max(orbitRadius, 1.0D), 0.0D, 1.0D)) * 2.0D;
            double tangentialForce = orbitRadius * orbitSpeed * 0.15D;
            double heightRatio = Mth.clamp(y / height, 0.0D, 1.0D);
            double upwardBase = 0.24D - heightRatio * 0.14D;
            double upwardOscillation = Math.sin(caughtTicks * 0.2D) * 0.05D;
            double upward = upwardBase + upwardOscillation;
            double vx = -rx * radialForce + tx * tangentialForce;
            double vz = -rz * radialForce + tz * tangentialForce;
            int maxCaughtTicks = (int) Math.clamp(height * 10, 80, 400);
            if (player.getY() >= getY() + height - 0.35D || caughtTicks >= maxCaughtTicks) {
                player.setDeltaMovement(rx * 1.5D, 0.7D, rz * 1.5D);
                caughtPlayers.remove(player.getUUID());
            } else {
                player.setDeltaMovement(vx, upward, vz);
                player.fallDistance = 0.0F;
            }
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        caughtPlayers.keySet().removeIf(uuid -> level.getPlayerByUUID(uuid) == null);
    }
    private void spawnParticles(ServerLevel level) {
        if (level.players().isEmpty()) return;
        var burst = new HurricaneBurst(getX(), getY(), getZ(), height, age, ThreadLocalRandom.current().nextLong());
        var audience = burst.audience();
        var shared = new ClientboundCustomPayloadPacket(new HurricaneS2CPacket(burst));
        var legacy = new ArrayList<ServerPlayer>();
        for (ServerPlayer player : level.players()) {
            if (player.level() != level) continue;
            var pos = player.blockPosition();
            var visible = audience.near(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
            if (visible == null) continue;
            if (ServerPlayNetworking.canSend(player, HurricaneS2CPacket.ID)) {
                player.connection.send(visible == burst ? shared :
                        new ClientboundCustomPayloadPacket(new HurricaneS2CPacket(visible)));
            } else {
                legacy.add(player);
            }
        }
        if (legacy.isEmpty()) return;
        if (legacy.size() == level.players().size()) {
            audience.forEachPoint((x, y, z) -> level.sendParticles(PARTICLE, x, y, z, 1, .02, .02, .02, 0));
            return;
        }
        // Mixed lobby: mirror vanilla's per-point distance test and share the same packet
        // across legacy recipients. Batch-capable players already got their subset above.
        audience.forEachPoint((x, y, z) -> {
            var center = new Vec3(x, y, z);
            ClientboundLevelParticlesPacket packet = null;
            for (ServerPlayer player : legacy) {
                if (player.level() != level || !player.blockPosition().closerToCenterThan(center, 32.0D)) continue;
                if (packet == null) packet = new ClientboundLevelParticlesPacket(
                        PARTICLE, false, x, y, z, .02F, .02F, .02F, 0F, 1);
                player.connection.send(packet);
            }
        });
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        tag.putInt("MaxAge", maxAge);
        tag.putDouble("Height", height);
        tag.putDouble("HomeX", homeX);
        tag.putDouble("HomeY", homeY);
        tag.putDouble("HomeZ", homeZ);
        tag.putInt("RoamRadius", roamRadius);
        tag.putDouble("TargetX", targetX);
        tag.putDouble("TargetZ", targetZ);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        maxAge = tag.contains("MaxAge") ? tag.getInt("MaxAge") : DEFAULT_MAX_AGE;
        height = tag.contains("Height") ? tag.getDouble("Height") : DEFAULT_HEIGHT;
        homeX = tag.getDouble("HomeX");
        homeY = tag.getDouble("HomeY");
        homeZ = tag.getDouble("HomeZ");
        roamRadius = tag.getInt("RoamRadius");
        targetX = tag.getDouble("TargetX");
        targetZ = tag.getDouble("TargetZ");
    }
}
