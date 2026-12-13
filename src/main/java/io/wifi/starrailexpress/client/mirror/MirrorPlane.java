// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.mirror;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.phys.Vec3;
public record MirrorPlane(Direction facing, int boundary) {
    public static MirrorPlane of(BlockPos mirrorPos, Direction facing) {
        int layer = coord(mirrorPos, facing.getAxis());
        boolean positive = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return new MirrorPlane(facing, positive ? layer + 1 : layer);
    }
    public static int coord(BlockPos pos, Direction.Axis axis) { return axis.choose(pos.getX(), pos.getY(), pos.getZ()); }
    public Direction.Axis axis() { return facing.getAxis(); }
    public boolean positive() { return facing.getAxisDirection() == Direction.AxisDirection.POSITIVE; }
    public int mirrorLayer() { return positive() ? boundary - 1 : boundary; }
    public int sourceCoord(int k) { return positive() ? boundary + k : boundary - 1 - k; }
    public int reflectBlockCoord(int v) { return 2 * boundary - 1 - v; }
    public double reflectEntityCoord(double v) { return 2.0D * boundary - v; }
    public BlockPos reflect(BlockPos pos) {
        return switch (axis()) {
            case X -> new BlockPos(reflectBlockCoord(pos.getX()), pos.getY(), pos.getZ());
            case Y -> new BlockPos(pos.getX(), reflectBlockCoord(pos.getY()), pos.getZ());
            case Z -> new BlockPos(pos.getX(), pos.getY(), reflectBlockCoord(pos.getZ()));
        };
    }
    public void reflectInto(int x, int y, int z, BlockPos.MutableBlockPos out) {
        switch (axis()) {
            case X -> out.set(reflectBlockCoord(x), y, z);
            case Y -> out.set(x, reflectBlockCoord(y), z);
            case Z -> out.set(x, y, reflectBlockCoord(z));
        }
    }
    public void reflectInto(BlockPos pos, BlockPos.MutableBlockPos out) {
        reflectInto(pos.getX(), pos.getY(), pos.getZ(), out);
    }
    public double reflectX(double x) { return axis() == Direction.Axis.X ? reflectEntityCoord(x) : x; }
    public double reflectY(double y) { return axis() == Direction.Axis.Y ? reflectEntityCoord(y) : y; }
    public double reflectZ(double z) { return axis() == Direction.Axis.Z ? reflectEntityCoord(z) : z; }
    public Vec3 reflect(Vec3 v) {
        return switch (axis()) {
            case X -> new Vec3(reflectEntityCoord(v.x), v.y, v.z);
            case Y -> new Vec3(v.x, reflectEntityCoord(v.y), v.z);
            case Z -> new Vec3(v.x, v.y, reflectEntityCoord(v.z));
        };
    }
    public Mirror blockMirror() { return axis() == Direction.Axis.X ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT; }
    public float reflectYaw(float yaw) { return axis() == Direction.Axis.X ? -yaw : 180.0F - yaw; }
    public boolean inFront(double x, double y, double z) {
        double c = axis().choose(x, y, z);
        return positive() ? c >= boundary : c <= boundary;
    }
    public boolean inFront(Vec3 point) {
        return inFront(point.x, point.y, point.z);
    }
}
