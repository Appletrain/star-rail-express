// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.blood.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BloodParticleSurfaceTest {
    @Test
    void preservesOriginalRotationWindingOffsetAndUvOnAllFiveSurfaces() {
        float[] wallDegrees = {0, 180, 0, -90, 90};
        for (int dir = 0; dir <= 4; dir++) {
            var surface = dir == 0 ? BloodParticle.Surface.FLOOR : BloodParticle.Surface.wall(dir);
            var rotation = dir == 0 ? new Quaternionf().rotationX((float) Math.PI / 2)
                    : new Quaternionf().rotationY((float) Math.toRadians(wallDegrees[dir]));
            var out = new Capture();
            surface.draw(out, 3, -2, 1, 1.25F, .1F, .3F, .4F, .8F, .5F, 0, 0, 1, 15728880);
            assertEquals(4, out.size);
            for (int i = 0; i < 4; i++) {
                Vector3f point = new Vector3f(i < 2 ? -1 : 1, i == 1 || i == 2 ? 1 : -1, 0)
                        .rotate(rotation).mul(1.25F).add(3, -2, 1);
                switch (dir) {
                    case 0 -> point.y += .001F;
                    case 1 -> point.z -= .0635F;
                    case 2 -> point.z += .0635F;
                    case 3 -> point.x -= .0635F;
                    case 4 -> point.x += .0635F;
                }
                assertArrayEquals(new float[]{point.x, point.y, point.z, i < 2 ? .3F : .1F,
                        i == 1 || i == 2 ? .4F : .8F}, out.vertices[i], 1e-6F);
            }
        }
    }

    private static final class Capture implements VertexConsumer {
        final float[][] vertices = new float[4][];
        int size;
        public VertexConsumer addVertex(float x, float y, float z) {
            vertices[size++] = new float[]{x, y, z, 0, 0};
            return this;
        }
        public VertexConsumer setUv(float u, float v) {
            vertices[size - 1][3] = u;
            vertices[size - 1][4] = v;
            return this;
        }
        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
