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
            Surface surface = this.state == 1 ? Surface.FLOOR : Surface.wall(wallDirection);
            surface.draw(vertexConsumer, x, y, z, getQuadSize(tickDelta) * impactScale,
                    getU0(), getU1(), getV0(), getV1(), rCol, gCol, bCol, alpha, getLightColor(tickDelta));
        }
    }

    // The particle is stationary after impact. The five planes share immutable corner directions.
    enum Surface {
        FLOOR(0, .001F, 0, 1, 0, 0, 0, 0, 1),
        NORTH(0, 0, -.0635F, -1, 0, 0, 0, 1, 0),
        SOUTH(0, 0, .0635F, 1, 0, 0, 0, 1, 0),
        WEST(-.0635F, 0, 0, 0, 0, 1, 0, 1, 0),
        EAST(.0635F, 0, 0, 0, 0, -1, 0, 1, 0);

        private final float dx, dy, dz, ux, uy, uz, vx, vy, vz;

        Surface(float dx, float dy, float dz, float ux, float uy, float uz, float vx, float vy, float vz) {
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.ux = ux;
            this.uy = uy;
            this.uz = uz;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
        }

        static Surface wall(int direction) {
            return switch (direction) {
                case 1 -> NORTH;
                case 2 -> SOUTH;
                case 3 -> WEST;
                case 4 -> EAST;
                default -> throw new IllegalArgumentException("Unexpected wall direction " + direction);
            };
        }

        void draw(VertexConsumer out, float x, float y, float z, float scale,
                  float minU, float maxU, float minV, float maxV, float red, float green, float blue, float alpha, int light) {
            x += dx;
            y += dy;
            z += dz;
            for (int i = 0; i < 4; i++) {
                float u = i < 2 ? -scale : scale;
                float v = i == 0 || i == 3 ? -scale : scale;
                out.addVertex(x + u * ux + v * vx, y + u * uy + v * vy, z + u * uz + v * vz)
                        .setUv(i < 2 ? maxU : minU, i == 0 || i == 3 ? maxV : minV)
                        .setColor(red, green, blue, alpha).setLight(light);
            }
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
