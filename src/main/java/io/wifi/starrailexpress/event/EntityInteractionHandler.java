// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.content.command.EntityDataCommand;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
public class EntityInteractionHandler {
    private static String replacePlaceholders(String customData, Player player, Entity entity) {
        customData = customData.replaceAll("%target", entity.getUUID().toString());
        customData = customData.replaceAll("%player", player.getUUID().toString());
        customData = customData.replaceAll("%name_player", player.getName().getString());
        customData = customData.replaceAll("%x", String.valueOf((int) entity.getX()));
        customData = customData.replaceAll("%y", String.valueOf((int) entity.getY()));
        customData = customData.replaceAll("%z", String.valueOf((int) entity.getZ()));
        customData = customData.replaceAll("%player_x", String.valueOf((int) player.getX()));
        customData = customData.replaceAll("%player_y", String.valueOf((int) player.getY()));
        customData = customData.replaceAll("%player_z", String.valueOf((int) player.getZ()));
        customData = customData.replaceAll("%world", entity.level().dimension().location().toString());
        double distance = player.distanceTo(entity);
        customData = customData.replaceAll("%distance", String.valueOf((int) distance));
        return customData;
    }
    public static void register() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (hitResult == null) { return InteractionResult.PASS; }
            if (world.isClientSide) { return InteractionResult.PASS; }
            if (!hand.equals(InteractionHand.OFF_HAND) && hitResult != null) {
                if (hitResult.getEntity() != null) {
                    InteractionResult result = io.wifi.starrailexpress.api.RoleMethodDispatcher.callRightClickEntity(player,
                            hitResult.getEntity());
                    if (result != InteractionResult.PASS) { return result; }
                    String customData = entity.getAttached(EntityDataCommand.ENTITY_CUSTOM_DATA_COMMAND);
                    if (customData != null) { customData = replacePlaceholders(customData, player, entity); }
                    if (customData != null && !customData.isEmpty()) {
                        executeCustomFunction(player, entity, customData);
                        return InteractionResult.SUCCESS;
                    }
                }
            }
            return InteractionResult.PASS;
        });
    }
    private static void executeCustomFunction(Player player, Entity entity, String customData) {
        if (customData.isEmpty())
            return;
        if (player.isCreative()) { player.sendSystemMessage(Component.literal("执行自定义指令: " + customData)); }
        executeCommand(player, entity, customData);
    }
    private static void executeCommand(Player player, Entity entity, String command) {
        player.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(SREConfig.instance().entityInteractionBlockEntityPlayerPermission),
                command);
    }
}
