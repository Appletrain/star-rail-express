// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.blood.particle;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
@Environment(EnvType.CLIENT)
public class BloodParticle extends TextureSheetParticle {
    public static final float GRAVITY = 0.04F;
    private int state = 0;
    private int wallDirection = 0;
    private float impactScale = 1.5F;
    private static final Set<BloodParticle> ALL_PARTICLES =
        Collections.newSetFromMap(new WeakHashMap<>());
    protected BloodParticle(ClientLevel world, double x, double y, double z, double vx, double vy, double vz, float scale) {
        super(world, x, y, z, vx, vy, vz);
        this.lifetime = 24000;
        this.quadSize = scale;
        this.setParticleSpeed(vx, vy, vz);
        this.rCol = 0.5F;
        this.gCol = 0.0F;
        this.bCol = 0.0F;
        this.alpha = 1.0F;
        this.state = 0;
        ALL_PARTICLES.add(this);
    }
    public static boolean hasParticles() {
        return !ALL_PARTICLES.isEmpty();
    }
    public static void clearParticles() {
        if (ALL_PARTICLES.isEmpty()) {
            return;
        }
        var var_114514 = ALL_PARTICLES.iterator();
        while (var_114514.hasNext()) {
            BloodParticle particle = (BloodParticle) var_114514.next();
            if (particle.isAlive()) { particle.remove(); }
        }
        ALL_PARTICLES.clear();
    }
    public static void clearParticlesInRange(double centerX, double centerY, double centerZ, double range) {
        double rangeSq = range * range;
        var iterator = ALL_PARTICLES.iterator();
        while (iterator.hasNext()) {
            BloodParticle particle = (BloodParticle) iterator.next();
            if (particle.isAlive()) {
                double dx = particle.x - centerX;
                double dy = particle.y - centerY;
                double dz = particle.z - centerZ;
                if (dx * dx + dy * dy + dz * dz <= rangeSq) {
                    particle.remove();
                    iterator.remove();
                }
            }
        }
    }
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    protected int getLightColor(float tint) { return 15728880; }
    public void render(VertexConsumer vertexConsumer, Camera camera, float tickDelta) {
        if (this.state == 0) {
            super.render(vertexConsumer, camera, tickDelta);
        } else {
            Vec3 cameraPos = camera.getPosition();
            float x = (float) (Mth.lerp((double) tickDelta, this.xo, this.x) - cameraPos.x());
            float y = (float) (Mth.lerp((double) tickDelta, this.yo, this.y) - cameraPos.y());
            float z = (float) (Mth.lerp((double) tickDelta, this.zo, this.z) - cameraPos.z());
            Quaternionf quaternion = new Quaternionf();
            if (this.state == 1) {
                quaternion.rotationX((float) Math.toRadians(90.0));
                y += 0.001F;
            } else if (this.state == 2) {
                switch (this.wallDirection) {
                    case 1:
                        quaternion.rotationY((float) Math.toRadians(180.0));
                        z -= 0.0635F;
                        break;
                    case 2:
                        quaternion.rotationY((float) Math.toRadians(0.0));
                        z += 0.0635F;
                        break;
                    case 3:
                        quaternion.rotationY((float) Math.toRadians(-90.0));
                        x -= 0.0635F;
                        break;
                    case 4:
                        quaternion.rotationY((float) Math.toRadians(90.0));
                        x += 0.0635F;
                }
            }
            Vector3f[] vertices = new Vector3f[] {
                new Vector3f(-1.0F, -1.0F, 0.0F), new Vector3f(-1.0F, 1.0F, 0.0F), new Vector3f(1.0F, 1.0F, 0.0F),
                new Vector3f(1.0F, -1.0F, 0.0F)
            };
            float scale = this.getQuadSize(tickDelta) * this.impactScale;
            for (int i = 0; i < 4; ++i) {
                Vector3f vertex = vertices[i];
                vertex.rotate(quaternion);
                vertex.mul(scale);
                vertex.add(x, y, z);
            }
            float minU = this.getU0();
            float maxU = this.getU1();
            float minV = this.getV0();
            float maxV = this.getV1();
            int light = this.getLightColor(tickDelta);
            vertexConsumer.addVertex(vertices[0].x(), vertices[0].y(), vertices[0].z()).setUv(maxU, maxV)
                .setColor(this.rCol, this.gCol, this.bCol, this.alpha).setLight(light);
            vertexConsumer.addVertex(vertices[1].x(), vertices[1].y(), vertices[1].z()).setUv(maxU, minV)
                .setColor(this.rCol, this.gCol, this.bCol, this.alpha).setLight(light);
            vertexConsumer.addVertex(vertices[2].x(), vertices[2].y(), vertices[2].z()).setUv(minU, minV)
                .setColor(this.rCol, this.gCol, this.bCol, this.alpha).setLight(light);
            vertexConsumer.addVertex(vertices[3].x(), vertices[3].y(), vertices[3].z()).setUv(minU, maxV)
                .setColor(this.rCol, this.gCol, this.bCol, this.alpha).setLight(light);
        }
    }
    public void tick() {
        double prevVelX = this.xd;
        double prevVelY = this.yd;
        double prevVelZ = this.zd;
        if (this.state == 0) { this.yd -= 0.03999999910593033; }
        if (this.state == 1 || this.state == 2) {
            this.xd = 0.0;
            this.yd = 0.0;
            this.zd = 0.0;
        }
        super.tick();
        if (this.state == 0) {
            if (this.onGround) {
                this.state = 1;
                double impactVelocity = Math.sqrt(prevVelX * prevVelX + prevVelY * prevVelY + prevVelZ * prevVelZ);
                this.impactScale = 1.0F + (float) Math.min(impactVelocity * 1.5, 2.0);
                this.level.playLocalSound(this.x, this.y, this.z, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER,
                        SoundSource.AMBIENT, (float) impactVelocity * 2.0F, 2.0F, true);
            } else if (this.hasPhysics) {
                boolean xStopped = Math.abs(prevVelX) > 0.01 && Math.abs(this.xd) < 0.001;
                boolean zStopped = Math.abs(prevVelZ) > 0.01 && Math.abs(this.zd) < 0.001;
                if (xStopped || zStopped) {
                    this.state = 2;
                    double impactVelocity = Math.sqrt(prevVelX * prevVelX + prevVelY * prevVelY + prevVelZ * prevVelZ);
                    this.impactScale = 1.0F + (float) Math.min(impactVelocity * 1.0, 2.0);
                    if (xStopped && !zStopped) {
                        this.wallDirection = prevVelX > 0.0 ? 4 : 3;
                    } else if (zStopped && !xStopped) {
                        this.wallDirection = prevVelZ > 0.0 ? 2 : 1;
                    } else if (xStopped && zStopped) {
                        if (Math.abs(prevVelX) > Math.abs(prevVelZ)) {
                            this.wallDirection = prevVelX > 0.0 ? 4 : 3;
                        } else { this.wallDirection = prevVelZ > 0.0 ? 2 : 1; }
                    }
                }
            }
        }
        this.rCol = 0.5F - (float) this.age / (float) (this.lifetime * 4);
    }
    @Environment(EnvType.CLIENT)
    public static class Factory implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        public Factory(SpriteSet sprites) { this.sprites = sprites; }
        public Particle createParticle(SimpleParticleType type, ClientLevel world, double x, double y, double z,
                double vx, double vy, double vz) {
            BloodParticle particle = new BloodParticle(world, x, y, z, vx, vy, vz, 0.5F);
            particle.pickSprite(this.sprites);
            return particle;
        }
    }
}
