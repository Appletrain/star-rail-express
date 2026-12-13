package io.wifi.starrailexpress.client.mirror;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MirrorClientOptimizationTest {

    @Test
    void mirrorBlockIndexHandlesChunkAndBlockEntityUpdatesAndIdempotency() {
        MirrorBlockIndex index = new MirrorBlockIndex();
        assertTrue(index.isEmpty());
        long v0 = index.topologyVersion();

        BlockPos p1 = new BlockPos(4, 65, 10);
        BlockPos p2 = new BlockPos(5, 65, 10);
        assertTrue(index.addMirror(p1));
        assertFalse(index.addMirror(p1), "Duplicate add must be a no-op");
        long v1 = index.topologyVersion();
        assertTrue(v1 > v0);

        // Replacing same chunk with identical positions must not bump topologyVersion
        assertFalse(index.replaceChunk(0, 0, List.of(p1)));
        assertEquals(v1, index.topologyVersion());

        // Adding p2 in same chunk bumps version
        assertTrue(index.replaceChunk(0, 0, List.of(p1, p2)));
        long v2 = index.topologyVersion();
        assertTrue(v2 > v1);
        assertEquals(2, index.size());

        // Metadata update on tracked mirror bumps version; unknown pos does not
        index.markMetadataChanged(new BlockPos(99, 65, 99));
        assertEquals(v2, index.topologyVersion());
        index.markMetadataChanged(p1);
        assertTrue(index.topologyVersion() > v2);

        // Unloading chunk removes all mirrors in that chunk
        assertTrue(index.removeChunk(0, 0));
        assertTrue(index.isEmpty());
        assertFalse(index.removeChunk(0, 0), "Removing already-empty chunk is a no-op");
    }

    @Test
    void groupsCoplanarMirrorsAndRespondsImmediatelyToViewpointSwitchAndRemoval() {
        MirrorBlockIndex index = new MirrorBlockIndex();
        Map<BlockPos, MirrorBlockIndex.MirrorNode> world = new HashMap<>();

        // Mirror A: 2x2 facing SOUTH (positive Z) at z = 10, x = 0..1, y = 64..65
        for (int x = 0; x <= 1; x++) {
            for (int y = 64; y <= 65; y++) {
                BlockPos pos = new BlockPos(x, y, 10);
                index.addMirror(pos);
                world.put(pos, new MirrorBlockIndex.MirrorNode(Direction.SOUTH, x == 1 ? 24 : 16, 4));
            }
        }
        // Mirror B: 1x1 facing EAST (positive X) at x = 50, y = 65, z = 10 (different room)
        BlockPos farMirror = new BlockPos(50, 65, 10);
        index.addMirror(farMirror);
        world.put(farMirror, new MirrorBlockIndex.MirrorNode(Direction.EAST, 12, 2));

        List<MirrorBlockIndex.SurfaceGroup> groups = MirrorBlockIndex.buildGroups(index.positions(), world::get);
        assertEquals(2, groups.size());

        MirrorBlockIndex.SurfaceGroup groupA = groups.stream()
                .filter(g -> g.anchor().equals(new BlockPos(0, 64, 10)))
                .findFirst().orElseThrow();
        assertEquals(0, groupA.surface().uMin());
        assertEquals(1, groupA.surface().uMax());
        assertEquals(64, groupA.surface().vMin());
        assertEquals(65, groupA.surface().vMax());
        assertEquals(24, groupA.surface().depth(), "Group takes max depth across connected mirror blocks");
        assertEquals(4, groupA.surface().margin());

        // Viewer in front of Mirror A -> only Mirror A active
        Map<BlockPos, MirrorReflection.Surface> frontA =
                MirrorBlockIndex.selectActiveSurfaces(groups, new Vec3(1.0, 65.0, 15.0), 32.0);
        assertEquals(Set.of(new BlockPos(0, 64, 10)), frontA.keySet());

        // Viewer behind Mirror A (z < boundary=11) -> Mirror A deactivated
        Map<BlockPos, MirrorReflection.Surface> behindA =
                MirrorBlockIndex.selectActiveSurfaces(groups, new Vec3(1.0, 65.0, 5.0), 32.0);
        assertTrue(behindA.isEmpty());

        // Viewpoint switches to spectator camera in front of Mirror B (x > 51) -> Mirror A dropped, Mirror B active
        Map<BlockPos, MirrorReflection.Surface> frontB =
                MirrorBlockIndex.selectActiveSurfaces(groups, new Vec3(56.0, 65.5, 10.5), 32.0);
        assertEquals(Set.of(farMirror), frontB.keySet());

        // Removing Mirror B immediately clears it from topology
        assertTrue(index.removeMirror(farMirror));
        world.remove(farMirror);
        List<MirrorBlockIndex.SurfaceGroup> afterRemoval = MirrorBlockIndex.buildGroups(index.positions(), world::get);
        assertEquals(1, afterRemoval.size());
        assertTrue(MirrorBlockIndex.selectActiveSurfaces(afterRemoval, new Vec3(56.0, 65.5, 10.5), 32.0).isEmpty());
    }

    @Test
    void mirrorPlanePrimitiveHelpersMatchBoxedReflectAndInFrontAcrossAllHorizontals() {
        BlockPos mirrorPos = new BlockPos(12, 68, -7);
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (Direction facing : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
            MirrorPlane plane = MirrorPlane.of(mirrorPos, facing);
            BlockPos sample = new BlockPos(15, 70, -3);
            plane.reflectInto(sample, mutable);
            assertEquals(plane.reflect(sample), mutable.immutable(), "reflectInto mismatch for " + facing);

            Vec3 point = new Vec3(15.25, 70.5, -3.75);
            Vec3 expected = plane.reflect(point);
            assertEquals(expected.x, plane.reflectX(point.x), 1e-9);
            assertEquals(expected.y, plane.reflectY(point.y), 1e-9);
            assertEquals(expected.z, plane.reflectZ(point.z), 1e-9);
            assertEquals(plane.inFront(point), plane.inFront(point.x, point.y, point.z));
        }
    }

    @Test
    void volumeBoundsCoversExactSourceTargetAndChunkOverlapsForXAndZPlanes() {
        // SOUTH (Z+, boundary=11): source k=1..3 -> z=12..14, target z=9..7
        MirrorPlane south = MirrorPlane.of(new BlockPos(0, 64, 10), Direction.SOUTH);
        MirrorReflection.VolumeBounds zb = MirrorReflection.VolumeBounds.of(south, 0, 2, 64, 66, 4);
        assertTrue(zb.hasBlocks());
        assertTrue(zb.containsSource(1, 65, 12));
        assertTrue(zb.containsSource(1, 65, 14));
        assertFalse(zb.containsSource(1, 65, 11)); // k=0 is skipped in block sync
        assertFalse(zb.containsSource(1, 65, 15)); // k=4 out of depth
        assertTrue(zb.containsTarget(1, 65, 9));
        assertTrue(zb.containsTarget(1, 65, 7));
        assertFalse(zb.containsTarget(1, 65, 10));
        assertTrue(zb.overlapsChunk(0, 0));
        assertFalse(zb.overlapsChunk(5, 5));

        // WEST (X-, boundary=20): source k=1..2 -> x=18..17, target x=21..22
        MirrorPlane west = MirrorPlane.of(new BlockPos(20, 64, 0), Direction.WEST);
        MirrorReflection.VolumeBounds xb = MirrorReflection.VolumeBounds.of(west, 64, 66, -2, 2, 3);
        assertTrue(xb.hasBlocks());
        assertTrue(xb.containsSource(18, 65, 0));
        assertTrue(xb.containsSource(17, 65, 0));
        assertFalse(xb.containsSource(19, 65, 0));
        assertTrue(xb.containsTarget(21, 65, 0));
        assertTrue(xb.containsTarget(22, 65, 0));
        assertTrue(xb.overlapsChunk(1, 0));
        assertTrue(xb.overlapsChunk(1, -1));

        // depth <= 1 has no block volume
        MirrorReflection.VolumeBounds empty = MirrorReflection.VolumeBounds.of(south, 0, 2, 64, 66, 1);
        assertFalse(empty.hasBlocks());
        assertFalse(empty.containsSource(1, 65, 12));
        assertFalse(empty.overlapsChunk(0, 0));
    }

    @Test
    void staggerOffsetsSpreadMultipleMirrorsAcrossVerifyInterval() {
        Set<Integer> slots = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            int offset = MirrorBlockIndex.staggerOffsetFor(new BlockPos(i * 7, 65, i * 3), MirrorReflection.VERIFY_INTERVAL);
            assertTrue(offset >= 0 && offset < MirrorReflection.VERIFY_INTERVAL);
            slots.add(offset);
        }
        assertTrue(slots.size() >= 8, "12 distinct mirror anchors should spread across stagger slots, got " + slots.size());
    }

    @Test
    void mirrorClientMixinRegisteredAndMirrorBlockEntityRemainsServerSafe() throws Exception {
        try (InputStream in = MirrorClientOptimizationTest.class.getClassLoader()
                .getResourceAsStream("starrailexpress.mixins.json")) {
            assertNotNull(in, "starrailexpress.mixins.json must be on test classpath");
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(json.contains("\"client.MirrorClientLevelMixin\""),
                    "MirrorClientLevelMixin must be registered in starrailexpress.mixins.json");
        }

        // Verify MirrorBlockEntity has zero direct client class references (Dedicated Server isolation)
        ClassNode node = new ClassNode();
        try (InputStream in = MirrorClientOptimizationTest.class.getClassLoader()
                .getResourceAsStream("io/wifi/starrailexpress/content/block_entity/MirrorBlockEntity.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        for (MethodNode m : node.methods) {
            for (var insn : m.instructions) {
                if (insn instanceof MethodInsnNode mi) {
                    assertFalse(mi.owner.startsWith("net/minecraft/client/")
                            || mi.owner.startsWith("io/wifi/starrailexpress/client/"),
                            "MirrorBlockEntity must not reference client class " + mi.owner);
                } else if (insn instanceof FieldInsnNode fi) {
                    assertFalse(fi.owner.startsWith("net/minecraft/client/")
                            || fi.owner.startsWith("io/wifi/starrailexpress/client/"),
                            "MirrorBlockEntity must not reference client field " + fi.owner);
                } else if (insn instanceof TypeInsnNode ti) {
                    assertFalse(ti.desc.startsWith("net/minecraft/client/")
                            || ti.desc.startsWith("io/wifi/starrailexpress/client/"),
                            "MirrorBlockEntity must not reference client type " + ti.desc);
                }
            }
        }
    }
}
