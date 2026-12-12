// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.agmas.noellesroles.utils.MapScannerManager;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
public class ServerTaskInfoClasses {
    public static abstract class ServerTaskInfo {
        final GameSession.Tasks owner = GameLifecycleManager.taskOwner();
        public boolean finished = false;
        public boolean cancelled = false;
        boolean canRun() { return !cancelled && (owner == null || !owner.cancelled()); }
        public boolean onTick(MinecraftServer server) { return true; }
        public void onFinished() {}
    }
    public static class FullTrainResetTask extends ServerTaskInfo {
        int progress = 0;
        private final AreasWorldComponent area;
        int count = 0;
        private final ServerLevel serverWorld;
        public boolean shouldStartGame = true;
        private final GameMode gameMode;
        private final int time;
        private static final int SECTIONS_PER_TICK = 32;
        BlockPos backupMinPos;
        BlockPos backupMaxPos;
        BoundingBox backupTrainBox;
        BlockPos trainMinPos;
        BlockPos trainMaxPos;
        BoundingBox trainBox;
        int totalProgress = 0;
        BlockPos offsetBlockPos;
        private final List<ChunkSectionPaletteResetEngine.SubBoxSnapshot> sectionSnapshots;
        private final Set<BlockPos> collectedResetPoints = new LinkedHashSet<>();
        public FullTrainResetTask(AreasWorldComponent areas, ServerLevel world, GameMode gameMode, int gameStartTime, boolean shouldStartGame) {
            this(areas, world, gameMode, gameStartTime);
            this.shouldStartGame = shouldStartGame;
        }
        public FullTrainResetTask(AreasWorldComponent areas, ServerLevel world, GameMode gameMode, int gameStartTime) {
            if (SREConfig.instance().verboseTrainResetLogs) SRE.LOGGER.info("Resetting train {}", areas.mapName);
            GameUtils.resetPoints.clear();
            this.backupMinPos = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
            this.backupMaxPos = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
            this.backupTrainBox = BoundingBox.fromCorners(backupMinPos, backupMaxPos);
            this.trainMinPos = BlockPos.containing(areas.getResetPasteArea().getMinPosition());
            this.trainMaxPos = trainMinPos.offset(backupTrainBox.getLength());
            this.trainBox = BoundingBox.fromCorners(trainMinPos, trainMaxPos);
            this.offsetBlockPos = new BlockPos(trainBox.minX() - backupTrainBox.minX(), trainBox.minY() - backupTrainBox.minY(),
                    trainBox.minZ() - backupTrainBox.minZ());
            this.area = areas;
            this.serverWorld = world;
            this.gameMode = gameMode;
            this.time = gameStartTime;
            this.sectionSnapshots = areas.areasSettings.noReset
                    ? List.of()
                    : ChunkSectionPaletteResetEngine.getOrBakeTemplate(world, backupTrainBox, offsetBlockPos);
            this.totalProgress = this.sectionSnapshots.size();
        }
        public void resetBlock() {
            int processedNonAir = 0;
            while (this.progress < this.totalProgress && processedNonAir < SECTIONS_PER_TICK) {
                ChunkSectionPaletteResetEngine.SubBoxSnapshot snap = sectionSnapshots.get(this.progress++);
                ChunkSectionPaletteResetEngine.applySubBoxDiff(serverWorld, snap);
                if (!snap.resetPoints.isEmpty()) collectedResetPoints.addAll(snap.resetPoints);
                if (!snap.allAir) processedNonAir++;
            }
        }
        @Override public boolean onTick(MinecraftServer server) {
            count++;
            if (area.areasSettings.noReset || this.progress >= this.totalProgress) return true;
            if (count % 10 == 1) {
                int pct = Math.round((this.progress / (float) Math.max(1, this.totalProgress)) * 100f);
                Component msg = Component.translatable("message.sre.reseting", Integer.toString(pct)).withStyle(ChatFormatting.YELLOW);
                for (var p : this.serverWorld.players()) p.displayClientMessage(msg, true);
            }
            this.resetBlock();
            return this.progress >= this.totalProgress;
        }
        @Override public void onFinished() {
            if (shouldStartGame && !GameUtils.ownsStartTask(this)) return;
            GameUtils.resetPoints = new ArrayList<>(collectedResetPoints);
            Component doneMsg = Component.translatable("message.sre.reseting", "100").withStyle(ChatFormatting.YELLOW);
            for (var p : this.serverWorld.players()) p.displayClientMessage(doneMsg, true);
            MapScannerManager.loadOrScanAndSaveScannerArea(serverWorld, area);
            if (shouldStartGame) {
                GameUtils.queueResetTask(this, new OnlySomeBlockResetTask(GameUtils.resetPoints, serverWorld, gameMode, time, this.area));
            }
            MapResetManager.saveArea(serverWorld);
        }
    }
    public static class OnlySomeBlockResetTask extends ServerTaskInfo {
        ArrayList<BlockPos> blocks;
        int progress = 0;
        int totalProgress = 0;
        int count = 0;
        private final ServerLevel world;
        public boolean shouldStartGame = true;
        private static final int MAX_RESET_PER = 2048;
        BlockPos backupMinPos;
        BlockPos backupMaxPos;
        BoundingBox backupTrainBox;
        BlockPos trainMinPos;
        BlockPos trainMaxPos;
        BoundingBox trainBox;
        BlockPos offsetBlockPos;
        public OnlySomeBlockResetTask(ArrayList<BlockPos> points, ServerLevel world, GameMode gameMode, int gameStartTime, AreasWorldComponent areas) {
            this.blocks = new ArrayList<>(points);
            this.totalProgress = this.blocks.size();
            this.world = world;
            this.backupMinPos = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
            this.backupMaxPos = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
            this.backupTrainBox = BoundingBox.fromCorners(backupMinPos, backupMaxPos);
            this.trainMinPos = BlockPos.containing(areas.getResetPasteArea().getMinPosition());
            this.trainMaxPos = trainMinPos.offset(backupTrainBox.getLength());
            this.trainBox = BoundingBox.fromCorners(trainMinPos, trainMaxPos);
            this.offsetBlockPos = new BlockPos(trainBox.minX() - backupTrainBox.minX(), trainBox.minY() - backupTrainBox.minY(),
                    trainBox.minZ() - backupTrainBox.minZ());
        }
        public void resetBlock() {
            this.progress += ChunkSectionPaletteResetEngine.resetStatefulPointsInPlace(this.world, this.blocks, this.progress, MAX_RESET_PER);
        }
        @Override public boolean onTick(MinecraftServer server) {
            count++;
            if (this.progress >= this.totalProgress) return true;
            this.resetBlock();
            if (count % 10 == 1) {
                int pct = Math.round((this.progress / (float) Math.max(1, this.totalProgress)) * 100f);
                Component msg = Component.translatable("message.sre.reseting", Integer.toString(pct)).withStyle(ChatFormatting.GOLD);
                for (var p : this.world.players()) p.displayClientMessage(msg, true);
            }
            return this.progress >= this.totalProgress;
        }
        @SuppressWarnings("deprecation")
        @Override public void onFinished() {
            if (shouldStartGame && !GameUtils.ownsStartTask(this)) return;
            GameUtils.chunksToClearEntities.clear();
            if (!world.hasChunksAt(trainMinPos, trainMaxPos)) {
                int cMinX = trainMinPos.getX() >> 4, cMinZ = trainMinPos.getZ() >> 4;
                int cMaxX = trainMaxPos.getX() >> 4, cMaxZ = trainMaxPos.getZ() >> 4;
                for (int x = cMinX; x <= cMaxX; x++) {
                    for (int z = cMinZ; z <= cMaxZ; z++) {
                        GameUtils.chunksToClearEntities.add(new ChunkPos(x, z));
                        world.getChunk(x, z);
                    }
                }
                GameUtils.chunksToClearEntitiesDeadline = world.getGameTime() + 100;
            }
            GameUtils.resetEntities(world);
            if (shouldStartGame) {
                SREWorldBlackoutComponent.KEY.get(this.world).reset();
                GameUtils.queueResetTask(this, GameUtils.startConfirmationTask());
                Component startingMsg = Component.translatable("message.sre.starting").withStyle(ChatFormatting.GREEN);
                for (var p : this.world.players()) p.displayClientMessage(startingMsg, true);
            } else {
                Component doneMsg = Component.translatable("message.sre.reseting", "100").withStyle(ChatFormatting.GOLD);
                for (var p : this.world.players()) p.displayClientMessage(doneMsg, true);
            }
        }
    }
    public static class SchedulerTask extends ServerTaskInfo {
        public int timeleft;
        public Runnable func;
        public SchedulerTask(int time, Runnable task) {
            this.timeleft = time;
            this.func = task;
        }
        @Override public boolean onTick(MinecraftServer server) {
            if (timeleft > 0) { timeleft--; return false; }
            return true;
        }
        @Override public void onFinished() { if (canRun()) func.run(); }
    }
}
