// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.BitSet;
import java.util.Random;

/** One deterministic tick of dust. The mask is empty on the wire when every point is visible. */
public final class HurricaneBurst {
    public interface Point { void accept(double x, double y, double z); }
    public interface Filter { boolean includes(double x, double y, double z); }
    private final double x, y, z, height;
    private final int age, count;
    private final long seed;
    private final BitSet mask;

    public HurricaneBurst(double x, double y, double z, double height, int age, long seed) {
        this(x, y, z, height, age, seed, null);
    }

    private HurricaneBurst(double x, double y, double z, double height, int age, long seed, BitSet mask) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.height = height;
        this.age = age;
        this.seed = seed;
        this.count = (int) Math.clamp(height * 15, 120, 800);
        this.mask = mask;
    }

    public int size() { return mask == null ? count : mask.cardinality(); }

    // Strict replay compatibility: changing the generator requires a new channel and event kind.
    private void sample(Point point, Filter filter, BitSet visible) {
        var random = new Random(seed);
        for (int i = 0; i < count; i++) {
            double h = random.nextDouble() * height;
            double radius = 0.25D + h * 0.28D;
            double angle = age * 0.34D + h * 1.4D + i * 0.42D;
            double px = x + StrictMath.cos(angle) * radius + random.nextGaussian() * 0.05D;
            double pz = z + StrictMath.sin(angle) * radius + random.nextGaussian() * 0.05D;
            if (mask != null && !mask.get(i)) continue;
            if (filter != null) {
                if (filter.includes(px, y + h, pz)) visible.set(i);
            } else point.accept(px, y + h, pz);
        }
    }

    public HurricaneBurst clipped(Filter filter) {
        BitSet visible = new BitSet(count);
        sample(null, filter, visible);
        return subset(visible);
    }

    private HurricaneBurst subset(BitSet visible) {
        if (visible.isEmpty()) return null;
        if (visible.cardinality() == size()) return this;
        return new HurricaneBurst(x, y, z, height, age, seed, visible);
    }

    /** Compute the points only once on the server, including for tall or moving storms. */
    public final class Audience {
        private final double[] points = new double[3 * count];
        private int end;
        private double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        private double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;

        private Audience() {
            sample((px, py, pz) -> {
                minX = Math.min(minX, px); maxX = Math.max(maxX, px);
                minY = Math.min(minY, py); maxY = Math.max(maxY, py);
                minZ = Math.min(minZ, pz); maxZ = Math.max(maxZ, pz);
                points[end++] = px; points[end++] = py; points[end++] = pz;
            }, null, null);
        }

        /** Visit the cached, unmasked centers once for vanilla particle broadcasts. */
        public void forEachPoint(Point point) {
            for (int i = 0; i < end; i += 3) point.accept(points[i], points[i + 1], points[i + 2]);
        }

        public HurricaneBurst near(double px, double py, double pz) {
            if (px < minX - 32 || px > maxX + 32 || py < minY - 32 || py > maxY + 32
                    || pz < minZ - 32 || pz > maxZ + 32) return null;
            double dx = Math.max(maxX - px, px - minX);
            double dy = Math.max(maxY - py, py - minY);
            double dz = Math.max(maxZ - pz, pz - minZ);
            if (dx * dx + dy * dy + dz * dz < 1024) return HurricaneBurst.this;
            BitSet visible = new BitSet(count);
            for (int i = 0; i < end; i += 3) {
                dx = points[i] - px; dy = points[i+1] - py; dz = points[i+2] - pz;
                if (dx * dx + dy * dy + dz * dz < 1024) visible.set(i / 3);
            }
            return subset(visible);
        }
    }

    public Audience audience() {
        if (mask != null) throw new IllegalStateException("Audience must be computed on the original burst");
        return new Audience();
    }

    public void emit(Point point) { sample(point, null, null); }

    public void dust(Point point) {
        Random jitter = new Random(~seed);
        emit((px, py, pz) -> point.accept(px + jitter.nextGaussian() * .02,
                py + jitter.nextGaussian() * .02, pz + jitter.nextGaussian() * .02));
    }

    public void write(DataOutput out) throws IOException {
        out.writeDouble(x); out.writeDouble(y); out.writeDouble(z); out.writeDouble(height);
        out.writeInt(age); out.writeLong(seed);
        if (mask == null) out.writeByte(0);
        else {
            byte[] bytes = mask.toByteArray();
            out.writeByte(bytes.length);
            out.write(bytes);
        }
    }

    public static HurricaneBurst read(DataInput in) throws IOException {
        double x = in.readDouble(), y = in.readDouble(), z = in.readDouble(), height = in.readDouble();
        int age = in.readInt();
        long seed = in.readLong();
        int length = in.readUnsignedByte();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !(height >= 2 && height <= 325) || length > 100) throw new IOException("Invalid hurricane");
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        BitSet mask = length == 0 ? null : BitSet.valueOf(bytes);
        var burst = new HurricaneBurst(x, y, z, height, age, seed, mask);
        if (mask != null && (mask.isEmpty() || mask.length() > burst.count)) throw new IOException("Invalid dust mask");
        return burst;
    }
}
