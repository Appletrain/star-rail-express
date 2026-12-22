// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.ExtraSlotComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.List;
import java.util.UUID;

public class MatchCheckpointRollbackGameTest implements FabricGameTest {

    private static List<ItemEntity> itemsInBox(ServerLevel level, AABB box) {
        return List.copyOf(level.getEntities(EntityType.ITEM, e -> !e.isRemoved() && box.contains(e.position())));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void restoresInitialDropsAndClearsMomentDrops(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AABB prevPlay = areas.getPlayArea();
        AABB prevReady = areas.getReadyArea();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos chestPos = origin.offset(2, 0, 0);
        BlockPos lobbyPos = origin.offset(80, 0, 80);

        AABB playBox = new AABB(origin.getX() - 10, origin.getY() - 5, origin.getZ() - 10,
                origin.getX() + 10, origin.getY() + 10, origin.getZ() + 10);
        AABB readyBox = new AABB(lobbyPos.getX() - 5, lobbyPos.getY() - 5, lobbyPos.getZ() - 5,
                lobbyPos.getX() + 5, lobbyPos.getY() + 5, lobbyPos.getZ() + 5);
        AABB scanAll = new AABB(origin.getX() - 25, origin.getY() - 10, origin.getZ() - 25,
                origin.getX() + 25, origin.getY() + 20, origin.getZ() + 25);

        try (var player = new LifecycleGameTest.TestPlayer(level, "cp_tester")) {
            areas.setPlayArea(playBox);
            areas.setReadyArea(readyBox);
            level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
            ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
            helper.assertTrue(chest != null, "Chest block entity should exist");
            chest.clearContent();

            // Pre-clean any stray item entities around test area
            for (ItemEntity stray : itemsInBox(level, scanAll)) stray.discard();
            for (ItemEntity stray : itemsInBox(level, readyBox)) stray.discard();

            UUID ownerId = UUID.randomUUID();
            ItemEntity initialDrop = new ItemEntity(level, origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                    new ItemStack(Items.SPYGLASS));
            initialDrop.setTarget(ownerId);
            initialDrop.setPickUpDelay(35);
            UUID originalDropUuid = initialDrop.getUUID();
            level.addFreshEntity(initialDrop);

            ItemEntity lobbyDrop = new ItemEntity(level, lobbyPos.getX() + 0.5, lobbyPos.getY() + 0.5, lobbyPos.getZ() + 0.5,
                    new ItemStack(Items.APPLE));
            level.addFreshEntity(lobbyDrop);

            // Capture at start of moment
            UUID windowId = MatchCheckpointApi.capture(level);
            helper.assertTrue(MatchCheckpointApi.capturedItemCount(windowId) >= 1, "Initial drop should be captured");

            // During moment:
            // 1) Initial drop is picked up / removed
            initialDrop.discard();
            // 2) Two new drops are created (one inside playArea, one slightly outside playArea)
            ItemEntity momentDropInside = new ItemEntity(level, origin.getX() + 3.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                    new ItemStack(TMMItems.REVOLVER));
            level.addFreshEntity(momentDropInside);
            ItemEntity momentDropOverflow = new ItemEntity(level, origin.getX() + 14.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                    new ItemStack(TMMItems.KNIFE));
            level.addFreshEntity(momentDropOverflow);
            // 3) Player smuggles items into chest, cursor carried stack, and 2x2 crafting grid
            chest.setItem(0, new ItemStack(TMMItems.REVOLVER));
            player.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            player.inventoryMenu.setCarried(new ItemStack(Items.GOLD_INGOT));
            player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.DIAMOND));

            // Restore at end of moment
            helper.assertTrue(MatchCheckpointApi.restore(windowId, level.getServer()), "Restore must succeed");

            // Verify temporal invariants:
            List<ItemEntity> remaining = itemsInBox(level, scanAll);
            helper.assertTrue(remaining.size() == 1,
                    "Expected exactly 1 restored initial drop, found " + remaining.size());
            ItemEntity restored = remaining.get(0);
            helper.assertTrue(restored.getItem().is(Items.SPYGLASS), "Initial drop item must be Spyglass");
            helper.assertTrue(!restored.getUUID().equals(originalDropUuid), "Restored drop must receive a fresh UUID");
            helper.assertTrue(restored.position().distanceTo(new Vec3(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5)) < 0.25,
                    "Restored drop must return to original position");

            // Moment drops must be cleared
            helper.assertTrue(momentDropInside.isRemoved(), "Moment drop inside playArea must be discarded");
            helper.assertTrue(momentDropOverflow.isRemoved(), "Moment drop outside playArea must be discarded");

            // Lobby drop must remain untouched
            helper.assertTrue(!lobbyDrop.isRemoved(), "Disjoint readyArea lobby drop must remain intact");

            // Chest, cursor, and 2x2 crafting slots must be restored/cleared
            helper.assertTrue(chest.getItem(0).isEmpty(), "Chest must be restored to empty");
            helper.assertTrue(player.inventoryMenu.getCarried().isEmpty(), "Cursor carried item must be cleared");
            helper.assertTrue(player.inventoryMenu.getCraftSlots().getItem(0).isEmpty(), "2x2 crafting slot must be cleared");

            lobbyDrop.discard();
            restored.discard();
        } finally {
            areas.setPlayArea(prevPlay);
            areas.setReadyArea(prevReady);
            level.setBlockAndUpdate(chestPos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void refugeeMomentRollsBackDropsAndExtraSlots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AABB prevPlay = areas.getPlayArea();
        AABB prevReady = areas.getReadyArea();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        AABB playBox = new AABB(origin.getX() - 12, origin.getY() - 5, origin.getZ() - 12,
                origin.getX() + 12, origin.getY() + 10, origin.getZ() + 12);
        AABB readyBox = new AABB(origin.getX() + 90, origin.getY() - 5, origin.getZ() + 90,
                origin.getX() + 100, origin.getY() + 10, origin.getZ() + 100);

        ResourceLocation extraKey = ResourceLocation.fromNamespaceAndPath("test", "extra_badge");
        try (var sheriff = new LifecycleGameTest.TestPlayer(level, "refugee_sheriff");
             var looseEnd = new LifecycleGameTest.TestPlayer(level, "refugee_loose_end")) {
            areas.setPlayArea(playBox);
            areas.setReadyArea(readyBox);
            for (ItemEntity stray : itemsInBox(level, playBox)) stray.discard();

            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
            game.addRole(sheriff, TMMRoles.VIGILANTE);
            game.addRole(looseEnd, TMMRoles.LOOSE_END);
            sheriff.setGameMode(GameType.ADVENTURE);
            looseEnd.setGameMode(GameType.ADVENTURE);
            sheriff.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            looseEnd.teleportTo(origin.getX() + 4.5, origin.getY() + 0.5, origin.getZ() + 0.5);

            sheriff.getInventory().clearContent();
            sheriff.getInventory().setItem(0, new ItemStack(TMMItems.REVOLVER));
            ExtraSlotComponent.setSlot(sheriff, extraKey, new ItemStack(Items.COMPASS));

            // Pre-moment ground drop
            ItemEntity preDrop = new ItemEntity(level, origin.getX() + 2.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                    new ItemStack(Items.SPYGLASS));
            level.addFreshEntity(preDrop);

            RefugeeComponent refugee = RefugeeComponent.KEY.get(level);
            refugee.clear();
            refugee.SavePlayersStats();
            refugee.isAnyRevivals = true;

            // During Refugee moment:
            // Sheriff picks up Spyglass (preDrop removed), drops Revolver onto ground, loses extra slot item
            preDrop.discard();
            sheriff.getInventory().setItem(0, ItemStack.EMPTY);
            sheriff.getInventory().setItem(1, new ItemStack(Items.SPYGLASS));
            ExtraSlotComponent.clear(sheriff);
            ItemEntity droppedRevolver = new ItemEntity(level, origin.getX() + 1.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                    new ItemStack(TMMItems.REVOLVER));
            level.addFreshEntity(droppedRevolver);

            // LooseEnd dies -> onLooseEndDeath defers restore; simulate death drop happening right after OnPlayerDeath
            refugee.onLooseEndDeath(looseEnd, GameConstants.DeathReasons.GENERIC);
            ItemEntity looseEndDeathDrop = new ItemEntity(level, origin.getX() + 4.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                    new ItemStack(TMMItems.REVOLVER));
            level.addFreshEntity(looseEndDeathDrop);

            // Server tick commits deferred Refugee restoration
            refugee.serverTick();

            // Verify: ONLY the pre-moment Spyglass exists on the ground; both moment revolvers are gone!
            List<ItemEntity> dropsAfter = itemsInBox(level, playBox);
            helper.assertTrue(dropsAfter.size() == 1 && dropsAfter.get(0).getItem().is(Items.SPYGLASS),
                    "Only pre-moment Spyglass should remain on ground; got " + dropsAfter.size());
            helper.assertTrue(droppedRevolver.isRemoved() && looseEndDeathDrop.isRemoved(),
                    "Moment-created drops and death drops must be cleared");
            helper.assertTrue(sheriff.getInventory().getItem(0).is(TMMItems.REVOLVER),
                    "Sheriff must regain Revolver");
            helper.assertTrue(sheriff.getInventory().getItem(1).isEmpty(),
                    "Sheriff must not keep picked-up Spyglass");
            helper.assertTrue(ExtraSlotComponent.getSlot(sheriff, extraKey).is(Items.COMPASS),
                    "ExtraSlotComponent must be restored");

            for (ItemEntity e : dropsAfter) e.discard();
            refugee.clear();
        } finally {
            areas.setPlayArea(prevPlay);
            areas.setReadyArea(prevReady);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void deferredRestoreAndScopedOverrideWorkCleanly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        AABB localBox = new AABB(origin.getX() - 4, origin.getY() - 2, origin.getZ() - 4,
                origin.getX() + 4, origin.getY() + 4, origin.getZ() + 4);
        AABB outerBox = new AABB(origin.getX() - 15, origin.getY() - 5, origin.getZ() - 15,
                origin.getX() + 15, origin.getY() + 10, origin.getZ() + 15);
        for (ItemEntity stray : itemsInBox(level, outerBox)) stray.discard();

        ItemEntity insideBefore = new ItemEntity(level, origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                new ItemStack(Items.CLOCK));
        level.addFreshEntity(insideBefore);
        ItemEntity outsideDrop = new ItemEntity(level, origin.getX() + 10.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                new ItemStack(Items.EMERALD));
        level.addFreshEntity(outsideDrop);

        UUID windowId = MatchCheckpointApi.capture(level, MatchCheckpointApi.CaptureOptions.defaults()
                .withAreaOverride(localBox)
                .withFireBeforeCaptureEvents(false)
                .withEmitLifecycleEvents(false));

        insideBefore.discard();

        // Schedule deferred restore (as if triggered during OnPlayerDeath), then spawn a post-event death drop
        boolean[] callbackRan = {false};
        helper.assertTrue(MatchCheckpointApi.restoreAfterCurrentTick(
                windowId,
                level.getServer(),
                MatchCheckpointApi.RestoreOptions.defaults(),
                () -> callbackRan[0] = true), "Deferred restore should schedule");

        ItemEntity postDeathDrop = new ItemEntity(level, origin.getX() + 1.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                new ItemStack(TMMItems.REVOLVER));
        level.addFreshEntity(postDeathDrop);

        // Drain via service tick (same as END_SERVER_TICK / START_SERVER_TICK)
        MatchCheckpointService.tick(level.getServer());

        helper.assertTrue(callbackRan[0], "afterWorldRestore callback must execute");
        helper.assertTrue(postDeathDrop.isRemoved(), "Post-OnPlayerDeath drop inside scope must be cleared");
        helper.assertTrue(!outsideDrop.isRemoved(), "Drop outside local areaOverride must remain untouched");

        List<ItemEntity> insideAfter = itemsInBox(level, localBox);
        helper.assertTrue(insideAfter.size() == 1 && insideAfter.get(0).getItem().is(Items.CLOCK),
                "Pre-window Clock inside local scope must be restored");

        for (ItemEntity e : itemsInBox(level, outerBox)) e.discard();
        helper.succeed();
    }
}
