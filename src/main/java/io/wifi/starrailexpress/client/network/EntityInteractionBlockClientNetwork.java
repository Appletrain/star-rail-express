// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.network;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity;
import io.wifi.starrailexpress.network.EntityInteractionBlockPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.ArrayList;
import java.util.List;
public class EntityInteractionBlockClientNetwork {
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(EntityInteractionBlockPayload.SyncBlockEntity.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                var clientLevel = Minecraft.getInstance().level;
                if (clientLevel != null) {
                    BlockEntity be = clientLevel.getBlockEntity(payload.pos());
                    if (be instanceof EntityInteractionBlockEntity entity) {
                        CompoundTag data = payload.data();
                        entity.setTeleportPoint(data.getBoolean("IsTeleportPoint"));
                        entity.setTeleportPointId(data.getInt("TeleportPointId"));
                        List<EntityInteractionBlockEntity.TriggerCondition> conditions = new ArrayList<>();
                        if (data.contains("Conditions", ListTag.TAG_LIST)) {
                            var list = data.getList("Conditions", ListTag.TAG_COMPOUND);
                            for (int i = 0; i < list.size(); i++) {
                                conditions.add(EntityInteractionBlockEntity.TriggerCondition.fromNbt(list.getCompound(i)));
                            }
                        }
                        entity.getConditions().clear();
                        entity.getConditions().addAll(conditions);
                        List<EntityInteractionBlockEntity.TriggerAction> actions = new ArrayList<>();
                        if (data.contains("Actions", ListTag.TAG_LIST)) {
                            var list = data.getList("Actions", ListTag.TAG_COMPOUND);
                            for (int i = 0; i < list.size(); i++) {
                                actions.add(EntityInteractionBlockEntity.TriggerAction.fromNbt(list.getCompound(i)));
                            }
                        }
                        entity.getActions().clear();
                        entity.getActions().addAll(actions);
                        entity.setCooldownTicks(data.getInt("CooldownTicks"));
                        entity.setTaskMarker(data.getBoolean("IsTaskMarker"));
                        entity.setTaskMarkerColor(data.contains("TaskMarkerColor") ? data.getInt("TaskMarkerColor") : 0xFFFFFF);
                        if (data.contains("TaskHighlightCondition")) {
                            entity.setTaskHighlightCondition(EntityInteractionBlockEntity.TaskHighlightCondition.valueOf(data.getString("TaskHighlightCondition")));
                        }
                        entity.setTaskHighlightTaskType(data.getString("TaskHighlightTaskType"));
                        entity.setTaskHighlightCustomTaskId(data.getString("TaskHighlightCustomTaskId"));
                        entity.setTaskInstinctId(data.contains("TaskInstinctId") ? data.getInt("TaskInstinctId") : 100);
                        entity.setChanged();
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(EntityInteractionBlockPayload.OpenUI.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().level == null) return;
                var data = payload.data();
                var conditions = new ArrayList<EntityInteractionBlockEntity.TriggerCondition>();
                var actions = new ArrayList<EntityInteractionBlockEntity.TriggerAction>();
                if (data.contains("Conditions", ListTag.TAG_LIST)) {
                    var list = data.getList("Conditions", ListTag.TAG_COMPOUND);
                    for (int i = 0; i < list.size(); i++) {
                        conditions.add(EntityInteractionBlockEntity.TriggerCondition.fromNbt(list.getCompound(i)));
                    }
                }
                if (data.contains("Actions", ListTag.TAG_LIST)) {
                    var list = data.getList("Actions", ListTag.TAG_COMPOUND);
                    for (int i = 0; i < list.size(); i++) {
                        actions.add(EntityInteractionBlockEntity.TriggerAction.fromNbt(list.getCompound(i)));
                    }
                }
                int cooldown = data.getInt("CooldownTicks");
                boolean isTeleportPoint = data.getBoolean("IsTeleportPoint");
                int teleportPointId = data.getInt("TeleportPointId");
                boolean isTaskMarker = data.getBoolean("IsTaskMarker");
                int taskMarkerColor = data.contains("TaskMarkerColor") ? data.getInt("TaskMarkerColor") : 0xFFFFFF;
                EntityInteractionBlockEntity.TaskHighlightCondition taskHighlightCondition =
                        EntityInteractionBlockEntity.TaskHighlightCondition.NONE;
                if (data.contains("TaskHighlightCondition")) {
                    taskHighlightCondition = EntityInteractionBlockEntity.TaskHighlightCondition.valueOf(
                            data.getString("TaskHighlightCondition"));
                }
                String taskHighlightTaskType = data.getString("TaskHighlightTaskType");
                if (taskHighlightTaskType == null || taskHighlightTaskType.isEmpty()) taskHighlightTaskType = "*";
                String taskHighlightCustomTaskId = data.getString("TaskHighlightCustomTaskId");
                if (taskHighlightCustomTaskId == null) taskHighlightCustomTaskId = "";
                int taskInstinctId = data.contains("TaskInstinctId") ? data.getInt("TaskInstinctId") : 100;
                context.client().setScreen(new io.wifi.starrailexpress.client.gui.screen.EntityInteractionBlockScreen(
                        payload.pos(), conditions, actions, cooldown, isTeleportPoint, teleportPointId,
                        isTaskMarker, taskMarkerColor, taskHighlightCondition, taskHighlightTaskType, taskHighlightCustomTaskId, taskInstinctId));
            });
        });
    }
    public static void sendSaveConfig(BlockPos pos, List<EntityInteractionBlockEntity.TriggerCondition> conditions,
                                       List<EntityInteractionBlockEntity.TriggerAction> actions, int cooldown) {
        sendSaveConfig(pos, conditions, actions, cooldown, false, -1, false, 0xFFFFFF,
                EntityInteractionBlockEntity.TaskHighlightCondition.NONE, "*", "", 100);
    }
    public static void sendSaveConfig(BlockPos pos, List<EntityInteractionBlockEntity.TriggerCondition> conditions,
                                       List<EntityInteractionBlockEntity.TriggerAction> actions, int cooldown,
                                       boolean isTeleportPoint, int teleportPointId) {
        sendSaveConfig(pos, conditions, actions, cooldown, isTeleportPoint, teleportPointId, false, 0xFFFFFF,
                EntityInteractionBlockEntity.TaskHighlightCondition.NONE, "*", "", 100);
    }
    public static void sendSaveConfig(BlockPos pos, List<EntityInteractionBlockEntity.TriggerCondition> conditions,
                                       List<EntityInteractionBlockEntity.TriggerAction> actions, int cooldown,
                                       boolean isTeleportPoint, int teleportPointId, boolean isTaskMarker, int taskMarkerColor,
                                       EntityInteractionBlockEntity.TaskHighlightCondition taskHighlightCondition,
                                       String taskHighlightTaskType, String taskHighlightCustomTaskId, int taskInstinctId) {
        if (Minecraft.getInstance().getConnection() != null) {
            CompoundTag data = EntityInteractionBlockPayload.buildSaveConfigData(
                    pos, conditions, actions, cooldown, isTeleportPoint, teleportPointId,
                    isTaskMarker, taskMarkerColor, taskHighlightCondition, taskHighlightTaskType, taskHighlightCustomTaskId, taskInstinctId);
            ClientPlayNetworking.send(new EntityInteractionBlockPayload.SaveConfig(pos, data));
        }
    }
}
