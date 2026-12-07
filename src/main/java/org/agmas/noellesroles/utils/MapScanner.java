// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.*;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.BeveragePlateBlockEntity;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.event.OnTrainAreaHaveReseted;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.agmas.noellesroles.content.block.VendingMachinesBlock;
import org.agmas.noellesroles.content.block.scene.TransportPointBlock;
import org.agmas.noellesroles.init.ModBlocks;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.packet.ScanAllTaskPointsPayload;
import java.util.HashMap;
import java.util.HashSet;
public class MapScanner {
    public static void registerMapScanEvent() {
        OnTrainAreaHaveReseted.EVENT.register(serverLevel -> {
            var areas = AreasWorldComponent.KEY.get(serverLevel);
            MapScannerManager.loadOrScanAndSaveScannerArea(serverLevel, areas);
            if (GameUtils.taskBlocks == null || GameUtils.taskBlocks.isEmpty()) {
                MapScannerManager.scanAndSaveScannerArea(serverLevel, areas);
            }
            ScanAllTaskPointsPayload payload = new ScanAllTaskPointsPayload(GameUtils.taskBlocks);
            for (var player : serverLevel.players()) { ServerPlayNetworking.send(player, payload); }
        });
    }
    public static void scanAllTaskBlocks(ServerLevel serverLevel) {
        if (GameUtils.taskBlocks == null) GameUtils.taskBlocks = new HashMap<>();
        GameUtils.taskBlocks.clear();
        var areas = AreasWorldComponent.KEY.get(serverLevel);
        HashSet<String> collectedMinigameIds = new HashSet<>();
        HashSet<String> sabotageMinigameIds = new HashSet<>();
        BlockPos backupMin = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
        BlockPos backupMax = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
        BoundingBox backupBox = BoundingBox.fromCorners(backupMin, backupMax);
        BlockPos trainMin = BlockPos.containing(areas.getResetPasteArea().getMinPosition());
        BoundingBox trainBox = BoundingBox.fromCorners(trainMin, trainMin.offset(backupBox.getLength()));
        int minCx = trainBox.minX() >> 4, maxCx = trainBox.maxX() >> 4;
        int minCz = trainBox.minZ() >> 4, maxCz = trainBox.maxZ() >> 4;
        int minY = Math.max(serverLevel.getMinBuildHeight(), trainBox.minY());
        int maxY = Math.min(serverLevel.getMaxBuildHeight() - 1, trainBox.maxY());
        BlockPos.MutableBlockPos mPos = new BlockPos.MutableBlockPos();
        for (int cx = minCx; cx <= maxCx; cx++) {
            int x0 = Math.max(trainBox.minX(), cx << 4), x1 = Math.min(trainBox.maxX(), (cx << 4) + 15);
            for (int cz = minCz; cz <= maxCz; cz++) {
                int z0 = Math.max(trainBox.minZ(), cz << 4), z1 = Math.min(trainBox.maxZ(), (cz << 4) + 15);
                LevelChunk chunk = serverLevel.getChunk(cx, cz);
                for (int sy = (minY >> 4); sy <= (maxY >> 4); sy++) {
                    int secIdx = chunk.getSectionIndex(sy << 4);
                    if (secIdx < 0 || secIdx >= chunk.getSections().length) continue;
                    LevelChunkSection sec = chunk.getSection(secIdx);
                    if (sec.hasOnlyAir()) continue;
                    int y0 = Math.max(minY, sy << 4), y1 = Math.min(maxY, (sy << 4) + 15);
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                BlockState state = sec.getBlockState(x & 15, y & 15, z & 15);
                                if (state.isAir()) continue;
                                mPos.set(x, y, z);
                                classifyState(sabotageMinigameIds, collectedMinigameIds, serverLevel, state, mPos, null);
                            }
                        }
                    }
                }
            }
        }
        collectedMinigameIds.removeAll(sabotageMinigameIds);
        areas.availableMinigameIds.clear();
        areas.availableMinigameIds.addAll(collectedMinigameIds);
        areas.sabotageMinigameIds.clear();
        areas.sabotageMinigameIds.addAll(sabotageMinigameIds);
        areas.sync();
        SRE.LOGGER.info("Scanned task points: total={}, minigames={}, sabotage={}",
                GameUtils.taskBlocks.size(), collectedMinigameIds.size(), sabotageMinigameIds.size());
    }
    public static void testTaskBlocksAndAddToGameUtils(HashSet<String> sabotageMinigameIds, HashSet<String> collectedMinigameIds,
            ServerLevel level, BlockPos checkPos, BlockPos savePos) {
        BlockState state = level.getBlockState(checkPos);
        if (!state.isAir()) classifyState(sabotageMinigameIds, collectedMinigameIds, level, state, checkPos, savePos);
    }
    private static void classifyState(HashSet<String> sabotageMinigameIds, HashSet<String> collectedMinigameIds,
            ServerLevel level, BlockState blockState, BlockPos checkPos, BlockPos explicitSavePos) {
        int code = -1;
        if (blockState.is(ModBlocks.VENDING_MACHINES_BLOCK) && blockState.getValue(VendingMachinesBlock.HALF) == DoubleBlockHalf.LOWER) {
            code = 11;
        } else if (blockState.is(ModBlocks.LOTTERY_MACHINE_BLOCK)) {
            code = 23;
        } else if (blockState.is(ModBlocks.SUPPLY_CRATE_BLOCK)) {
            code = 12;
        } else if (blockState.is(Blocks.NOTE_BLOCK)) {
            code = 10;
        } else if (blockState.is(Blocks.BLACK_CONCRETE)) {
            BlockState above = level.getBlockState(checkPos.above());
            if (above.is(BlockTags.WOOL_CARPETS) || above.is(BlockTags.AIR)) code = 5;
        } else if (blockState.getBlock() instanceof TrimmedBedBlock && blockState.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
            code = 4;
        } else if (blockState.getBlock() instanceof ToiletBlock) {
            code = 8;
        } else if (blockState.getBlock() instanceof MountableBlock) {
            code = 9;
        } else if (blockState.getBlock() instanceof SmallDoorBlock && blockState.getValue(SmallDoorBlock.HALF) == DoubleBlockHalf.LOWER) {
            if (level.getBlockEntity(checkPos) instanceof SmallDoorBlockEntity entity
                    && entity.getKeyName() != null && !entity.getKeyName().isEmpty()) { code = 7; }
        } else if (blockState.getBlock() instanceof FoodPlatterBlock) {
            if (level.getBlockEntity(checkPos) instanceof BeveragePlateBlockEntity entity && !entity.getStoredItems().isEmpty()) {
                ItemStack item0 = entity.getStoredItems().get(0);
                Item item = item0.getItem();
                if (item instanceof CocktailItem || (item instanceof PotionItem && !(item instanceof ThrowablePotionItem)) || item instanceof HoneyBottleItem) {
                    code = 2;
                } else if (item0.get(DataComponents.FOOD) != null) { code = 1; }
            }
        } else if (blockState.getBlock() instanceof LecternBlock && blockState.getValue(LecternBlock.HAS_BOOK)) {
            code = 6;
        } else if (blockState.getBlock() instanceof SprinklerBlock) {
            code = 3;
        } else if (blockState.getBlock() instanceof TaskInstinctShowableInterface it) {
            code = it.taskInstinctId();
            if ((code == 14 || code == 15) && level.getBlockEntity(checkPos) instanceof MinigameQuestBlockEntity questBe) {
                String mgId = questBe.getMinigameId();
                if (mgId != null && !mgId.isEmpty()) {
                    if (questBe.isSabotageTrigger()) sabotageMinigameIds.add(mgId);
                    else collectedMinigameIds.add(mgId);
                }
            }
        }
        if (blockState.is(ModSceneBlocks.STOVE)) code = 16;
        else if (blockState.is(ModSceneBlocks.DUST)) code = 17;
        else if (blockState.is(ModSceneBlocks.TRANSPORT_POINT)) code = blockState.getValue(TransportPointBlock.END) ? 19 : 18;
        else if (blockState.is(ModSceneBlocks.STATUE)) code = 20;
        else if (blockState.is(ModSceneBlocks.BUSH)) code = 21;
        else if (blockState.is(ModSceneBlocks.CROP)) code = 22;
        else if (blockState.is(Blocks.BELL)) code = 24;
        if (code >= 0) { GameUtils.taskBlocks.put(explicitSavePos != null ? explicitSavePos : checkPos.immutable(), code); }
    }
}
