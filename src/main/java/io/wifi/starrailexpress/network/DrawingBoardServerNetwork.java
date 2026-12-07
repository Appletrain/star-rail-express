// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.DrawingBoardItem;
import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.TimeStopClock;
import org.agmas.noellesroles.init.ModItems;
public class DrawingBoardServerNetwork {
    public static void register() {
        PayloadTypeRegistry.playC2S().register(DrawingBoardPayload.DrawBoardSavePayload.TYPE, DrawingBoardPayload.DrawBoardSavePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(DrawingBoardPayload.DrawBoardRecognizePayload.TYPE, DrawingBoardPayload.DrawBoardRecognizePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DrawingBoardPayload.DrawBoardSavePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ItemStack stack = findDrawingBoardInHands(player);
            if (stack.isEmpty()) return;
            byte[] data = payload.pixels();
            if (data == null || data.length < 256) return;
            byte[][] pixels = new byte[16][16];
            for (int i = 0; i < 256; i++) { pixels[i / 16][i % 16] = data[i]; }
            DrawingBoardItem.savePixelData(stack, pixels);
            DrawingBoardItem.setSelectedColor(stack, payload.selectedColor());
        });
        ServerPlayNetworking.registerGlobalReceiver(DrawingBoardPayload.DrawBoardRecognizePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!player.isCreative() && !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(player)) return;
            ItemStack stack = findDrawingBoardInHands(player);
            if (stack.isEmpty()) return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            int category = payload.category();
            if (!player.isCreative() && !(stack.getItem() instanceof io.wifi.starrailexpress.content.item.AdminDrawingBoardItem)) {
                byte[][] savedPixels = DrawingBoardItem.getPixelData(stack);
                DrawingBoardRecognizer recognizer = DrawingBoardRecognizer.getInstance();
                if (category != DrawingBoardRecognizer.UNKNOWN
                        && recognizer.recognize(savedPixels) != category
                        && recognizer.getClosestCategory(savedPixels) != category) {
                    category = DrawingBoardRecognizer.UNKNOWN;
                }
            }
            boolean recognized = category != DrawingBoardRecognizer.UNKNOWN;
            boolean alreadyDrawn = recognized && gameWorld != null && gameWorld.isRunning() && gameWorld.isCategoryDrawn(category);
            if (recognized && !alreadyDrawn) {
                Item item = DrawingBoardRecognizer.getItemForCategory(category);
                if (item != null) {
                    ItemStack itemStack = new ItemStack(item);
                    if (!player.getAbilities().instabuild) {
                        boolean hotbarFull = true;
                        for (int i = 0; i < 9; i++) {
                            if (player.getInventory().getItem(i).isEmpty()) {
                                hotbarFull = false;
                                break;
                            }
                        }
                        if (hotbarFull) {
                            context.player().displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                            "starrailexpress.drawing_board.recognize.inventory_full"
                                    ), true
                            );
                            return;
                        }
                        if (itemStack.getItem() == ModItems.TIME_STOP_CLOCK){
                            itemStack.setDamageValue(TimeStopClock.MAX_DURABILITY - 1);
                        }
                        player.getInventory().add(itemStack);
                        ItemStack boardToConsume = findDrawingBoardInHands(player);
                        if (boardToConsume.isEmpty()) return;
                        boardToConsume.shrink(1);
                    } else { player.getInventory().add(itemStack); }
                    if (gameWorld != null) { gameWorld.markCategoryDrawn(category); }
                    context.player().displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                    "starrailexpress.drawing_board.recognize.success_with", itemStack.getDisplayName()
                            ), true
                    );
                }
            } else if (alreadyDrawn) {
                context.player().displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                "starrailexpress.drawing_board.recognize.already_drawn"
                        ), true
                );
            } else {
                context.player().displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                "starrailexpress.drawing_board.recognize.fail"
                        ), true
                );
            }
        });
    }
    private static ItemStack findDrawingBoardInHands(ServerPlayer player) {
        ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (mainHand.getItem() instanceof DrawingBoardItem) { return mainHand; }
        ItemStack offHand = player.getItemInHand(InteractionHand.OFF_HAND);
        if (offHand.getItem() instanceof DrawingBoardItem) { return offHand; }
        return ItemStack.EMPTY;
    }
}
