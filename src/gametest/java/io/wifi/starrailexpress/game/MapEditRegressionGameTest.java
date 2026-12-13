package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.content.block.VentHatchBlock;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.MapScanner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MapEditRegressionGameTest implements FabricGameTest {
    private static final class Fixture implements AutoCloseable {
        final ServerLevel world;
        final AreasWorldComponent areas;
        final AreasWorldComponent saved;
        final BlockPos src;
        final BlockPos dst;
        final Map<BlockPos, BlockState> original = new LinkedHashMap<>();

        Fixture(GameTestHelper helper, String name) {
            world = helper.getLevel();
            areas = AreasWorldComponent.KEY.get(world);
            saved = new AreasWorldComponent(world);
            saved.copyMapFrom(areas);
            src = helper.absolutePos(new BlockPos(1, 1, 1));
            dst = src.above(16);
            for (var pos : new BlockPos[]{src, src.east(), dst, dst.east()}) original.put(pos, world.getBlockState(pos));
            areas.mapName = "edit_test_" + name;
            areas.areasSettings = new AreasSettings();
            areas.areasSettings.noReset = false;
            areas.setResetTemplateArea(new AABB(src.getX(), src.getY(), src.getZ(), src.getX() + 1, src.getY(), src.getZ()));
            areas.setResetPasteArea(areas.getResetTemplateArea().move(0, 16, 0));
            MapContentVersion.markMapEdited(world, areas.mapName);
            world.setBlockAndUpdate(src, Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(src.east(), Blocks.STONE.defaultBlockState());
        }

        ServerTaskInfoClasses.FullTrainResetTask full() {
            return new ServerTaskInfoClasses.FullTrainResetTask(areas, world, null, 100, false);
        }

        void run(ServerTaskInfoClasses.ServerTaskInfo task) {
            try {
                for (int i = 0; i < 100; i++) {
                    if (task.onTick(world.getServer())) {
                        task.finished = true;
                        task.onFinished();
                        return;
                    }
                }
                throw new AssertionError("Reset did not finish");
            } finally {
                task.onCleanup();
            }
        }

        void command(String command) {
            var server = world.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(world), command);
        }

        String coords(BlockPos pos) {
            return pos.getX() + " " + pos.getY() + " " + pos.getZ();
        }

        @Override public void close() {
            GameUtils.resetServerState();
            original.forEach(world::setBlockAndUpdate);
            areas.copyMapFrom(saved);
        }
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "map_edit_lease")
    public void editedLeaseCannotPublishAnEmptyIndexForNewTemplate(GameTestHelper helper) {
        try (var f = new Fixture(helper, "lease")) {
            f.run(f.full());
            var stale = f.full();
            helper.assertTrue(stale.wasTemplateCacheHit(), "Expected a pinned cache hit");
            f.world.setBlockAndUpdate(f.src, Blocks.NOTE_BLOCK.defaultBlockState());
            f.world.setBlockAndUpdate(f.dst, Blocks.GOLD_BLOCK.defaultBlockState());
            MapContentVersion.markMapEdited(f.world, f.areas.mapName);
            GameUtils.serverTaskQueue.add(stale);
            GameUtils.tickResetQueue(f.world.getServer());
            helper.assertTrue(f.world.getBlockState(f.dst).is(Blocks.GOLD_BLOCK), "Stale lease wrote to the world");
            helper.assertTrue(GameUtils.serverTaskQueue.size() == 1 && !GameUtils.serverTaskQueue.contains(stale),
                    "Expected a single fresh retry");
            for (int i = 0; i < 100 && !GameUtils.serverTaskQueue.isEmpty(); i++) GameUtils.tickResetQueue(f.world.getServer());
            helper.assertTrue(GameUtils.serverTaskQueue.isEmpty(), "Stale reset never recovered");
            f.run(f.full());
            var cached = GameUtils.taskBlocks.get(f.dst);
            MapScanner.scanAllTaskBlocks(f.world);
            helper.assertTrue(f.world.getBlockState(f.dst).is(Blocks.NOTE_BLOCK) && cached != null
                    && cached.equals(GameUtils.taskBlocks.get(f.dst)), "New task index differs from a fresh scan");
            helper.assertTrue(ChunkSectionPaletteResetEngine.getCacheStats().pinnedEntries() == 0, "Leaked template lease");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "map_edit_publish")
    public void lateEditRetriesTheOwnedStartWithoutPublishingStalePoints(GameTestHelper helper) {
        try (var f = new Fixture(helper, "publish")) {
            var mode = new SREMurderGameMode(SRE.id("edit_retry"), 100, 0);
            var game = SREGameWorldComponent.KEY.get(f.world);
            GameUtils.setForcedReadyPlayers(List.of(UUID.randomUUID()));
            GameUtils.beginStart(f.world, mode, 100);
            var pending = new ServerTaskInfoClasses.FullTrainResetTask(f.areas, f.world, mode, 100);
            GameUtils.queueResetTask(null, pending);
            for (int i = 0; i < 100 && !pending.finished; i++) pending.finished = pending.onTick(f.world.getServer());
            helper.assertTrue(pending.finished, "Initial reset did not reach the publication boundary");
            f.world.setBlockAndUpdate(f.src, Blocks.NOTE_BLOCK.defaultBlockState());
            MapContentVersion.markMapEdited(f.world, f.areas.mapName);
            pending.onFinished();
            GameUtils.serverTaskQueue.remove(pending);
            helper.assertTrue(GameUtils.serverTaskQueue.size() == 1
                    && GameUtils.serverTaskQueue.getFirst() instanceof ServerTaskInfoClasses.FullTrainResetTask retry
                    && GameUtils.ownsStartTask(retry), "Stale completion must transfer ownership to one full retry");
            try {
                for (int i = 0; i < 100 && game.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE; i++) {
                    GameUtils.tickResetQueue(f.world.getServer());
                }
                helper.assertTrue(game.getGameStatus() == SREGameWorldComponent.GameStatus.STARTING
                        && GameUtils.taskBlocks.containsKey(f.dst), "Start must use the updated task index");
            } finally {
                GameUtils.stopGame(f.world);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "map_edit_command")
    public void setBlockSurvivesSameMapReload(GameTestHelper helper) {
        try (var f = new Fixture(helper, "command")) {
            var spawn = new AreasWorldComponent.PosWithOrientation(0, 40, 0, 0, 0);
            f.areas.setSpawnPos(spawn);
            f.areas.setSpectatorSpawnPos(spawn);
            f.areas.setReadyArea(new AABB(f.dst));
            f.areas.setPlayArea(new AABB(f.dst));
            f.areas.setPlayAreaOffset(Vec3.ZERO);
            helper.assertTrue(MapManager.saveCurrentMap(f.world, f.areas.mapName, true), "Save failed");
            f.run(f.full());
            String before = MapContentVersion.resolveVersion(f.world, f.areas.mapName);
            f.command("setblock " + f.coords(f.src) + " minecraft:note_block");
            helper.assertTrue(f.world.getBlockState(f.src).is(Blocks.NOTE_BLOCK), "Command failed");
            helper.assertTrue(MapManager.loadMap(f.world, f.areas.mapName), "Reload failed");
            helper.assertFalse(before.equals(MapContentVersion.resolveVersion(f.world, f.areas.mapName)), "Version unchanged");
            var reset = f.full();
            f.run(reset);
            helper.assertFalse(reset.wasTemplateCacheHit(), "Reused old template");
            helper.assertTrue(f.world.getBlockState(f.dst).is(Blocks.NOTE_BLOCK), "Old block restored");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "map_edit_batch")
    public void fillAndCloneInvalidateOncePerCommand(GameTestHelper helper) {
        try (var f = new Fixture(helper, "batch")) {
            f.run(f.full());
            int[] edits = {0};
            MapContentVersion.EditListener counter = (level, name) -> {
                if (level == f.world && name.equals(f.areas.mapName)) edits[0]++;
            };
            MapContentVersion.registerEditListener(counter);
            try {
                f.command("fill " + f.coords(f.src) + " " + f.coords(f.src.east()) + " gold_block");
                helper.assertTrue(edits[0] == 1 && f.world.getBlockState(f.src.east()).is(Blocks.GOLD_BLOCK),
                        "Fill must invalidate once");
                f.command("clone " + f.coords(f.dst) + " " + f.coords(f.dst.east()) + " " + f.coords(f.src));
                helper.assertTrue(edits[0] == 2 && f.world.getBlockState(f.src).is(Blocks.STONE),
                        "Clone must invalidate once");
                f.run(f.full());
                helper.assertTrue(edits[0] == 2, "Reset must not invalidate its own template");
            } finally {
                MapContentVersion.unregisterEditListener(counter);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "map_edit_points")
    public void partialResetRejectsStalePointsAndIncludesNewVent(GameTestHelper helper) {
        try (var f = new Fixture(helper, "points")) {
            var vent = TMMBlocks.STAINLESS_STEEL_VENT_HATCH.defaultBlockState().setValue(VentHatchBlock.OPEN, true);
            f.world.setBlockAndUpdate(f.src, vent);
            f.run(f.full());
            MapResetManager.loadArea(f.world);
            helper.assertTrue(GameUtils.resetPoints.contains(f.dst), "Valid disk cache did not load");
            var paste = f.areas.getResetPasteArea();
            f.areas.setResetPasteArea(paste.move(0, 1, 0));
            MapResetManager.loadArea(f.world);
            helper.assertTrue(GameUtils.resetPoints.isEmpty(), "Reused points with different bounds");
            f.areas.setResetPasteArea(paste);
            f.world.setBlockAndUpdate(f.src.east(), vent);
            f.world.setBlockAndUpdate(f.dst.east(), vent);
            MapContentVersion.markMapEdited(f.world, f.areas.mapName);
            MapResetManager.loadArea(f.world);
            helper.assertTrue(GameUtils.resetPoints.isEmpty(), "Reused previous map version");
            f.run(f.full());
            MapResetManager.loadArea(f.world);
            helper.assertTrue(GameUtils.resetPoints.contains(f.dst.east()), "Missing new reset point");
            var partial = new ServerTaskInfoClasses.OnlySomeBlockResetTask(GameUtils.resetPoints, f.world, null, 100, f.areas);
            partial.shouldStartGame = false;
            f.run(partial);
            for (BlockPos pos : new BlockPos[]{f.dst, f.dst.east()}) {
                helper.assertFalse(f.world.getBlockState(pos).getValue(VentHatchBlock.OPEN), "Vent still open at " + pos);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "map_edit_partial")
    public void stalePartialOnlyRetriesForItsOriginalStart(GameTestHelper helper) {
        try (var f = new Fixture(helper, "partial")) {
            var vent = TMMBlocks.STAINLESS_STEEL_VENT_HATCH.defaultBlockState().setValue(VentHatchBlock.OPEN, true);
            var mode = new SREMurderGameMode(SRE.id("partial_retry"), 100, 0);
            f.world.setBlockAndUpdate(f.dst, vent);
            var manual = new ServerTaskInfoClasses.OnlySomeBlockResetTask(
                    new ArrayList<>(List.of(f.dst)), f.world, mode, 100, f.areas);
            manual.shouldStartGame = false;
            GameUtils.serverTaskQueue.add(manual);
            MapContentVersion.markMapEdited(f.world, f.areas.mapName);
            GameUtils.tickResetQueue(f.world.getServer());
            helper.assertTrue(GameUtils.serverTaskQueue.isEmpty() && f.world.getBlockState(f.dst).equals(vent),
                    "A stale manual partial reset must not write or escalate to a full copy");

            GameUtils.beginStart(f.world, mode, 100);
            var owned = new ServerTaskInfoClasses.OnlySomeBlockResetTask(
                    new ArrayList<>(List.of(f.dst)), f.world, mode, 100, f.areas);
            GameUtils.queueResetTask(null, owned);
            MapContentVersion.markMapEdited(f.world, f.areas.mapName);
            GameUtils.tickResetQueue(f.world.getServer());
            helper.assertTrue(GameUtils.serverTaskQueue.size() == 1
                    && GameUtils.serverTaskQueue.getFirst() instanceof ServerTaskInfoClasses.FullTrainResetTask retry
                    && GameUtils.ownsStartTask(retry), "Only the active start may retry a full copy");
            f.areas.setResetPasteArea(f.areas.getResetPasteArea().move(0, 1, 0));
            GameUtils.tickResetQueue(f.world.getServer());
            helper.assertTrue(GameUtils.serverTaskQueue.isEmpty() && !GameUtils.isStartingGame
                    && f.world.getBlockState(f.dst).equals(vent), "A moved area must cancel the original start");
        }
        helper.succeed();
    }
}
