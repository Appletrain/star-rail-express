// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.scene;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.block.scene.StatueBlock;
import java.util.*;
public final class SceneTaskManager {
    private SceneTaskManager() {
    }
    @FunctionalInterface
    public interface SceneTaskCompletionCallback {
        void onSceneTaskCompleted(ServerPlayer player, Type type);
    }
    private static final List<SceneTaskCompletionCallback> COMPLETION_CALLBACKS = new ArrayList<>();
    public static void registerCompletionCallback(SceneTaskCompletionCallback callback) { COMPLETION_CALLBACKS.add(callback); }
    public static void unregisterCompletionCallback(SceneTaskCompletionCallback callback) {
        COMPLETION_CALLBACKS.remove(callback);
    }
    public enum Type {
        LIGHT_STOVE, CLEAN_DUST, BE_ALONE, TRANSPORT, PRAY, PRUNE_BUSH, HARVEST_CROP
    }
    private static final int STOVE_TICKS = 100;
    private static final int PRAY_TICKS = 100;
    private static final int ALONE_TICKS = 120;
    private static final double ALONE_RADIUS = 4.0;
    private static final double STOVE_RADIUS = 4.0;
    private static final int CROP_BOUNCES = 4;
    private static final int DUST_STROKES = 4;
    private static final class State {
        Type type;
        int timer;
        int counter;
        boolean carrying;
        BlockPos anchor;
    }
    private static final Map<UUID, State> ACTIVE = new HashMap<>();
    public static void assign(ServerPlayer player, Type type) {
        State s = new State();
        s.type = type;
        ACTIVE.put(player.getUUID(), s);
    }
    public static void clear(Player player) { ACTIVE.remove(player.getUUID()); }
    public static void clear(UUID playerId) {
        if (playerId != null) { ACTIVE.remove(playerId); }
    }
    public static void clearAll() { ACTIVE.clear(); }
    public static int activeCountForTest() { return ACTIVE.size(); }
    public static void clear(Player player, Type type) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == type) { ACTIVE.remove(player.getUUID()); }
    }
    public static Type getType(Player player) {
        State s = ACTIVE.get(player.getUUID());
        return s == null ? null : s.type;
    }
    public static boolean hasTransportTask(Player player) { return getType(player) == Type.TRANSPORT; }
    private static boolean has(Player player, Type type) {
        State s = ACTIVE.get(player.getUUID());
        return s != null && s.type == type;
    }
    public static void reportStoveLit(Player player, BlockPos stove) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == Type.LIGHT_STOVE) { s.anchor = stove.immutable(); }
    }
    public static void reportDustStroke(ServerPlayer player, boolean blockCleaned) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == Type.CLEAN_DUST) {
            s.counter++;
            if (blockCleaned || s.counter >= DUST_STROKES) {
                net.minecraft.world.entity.player.Inventory inv = player.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    if (inv.getItem(i).is(net.minecraft.world.item.Items.BRUSH)) {
                        inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                    }
                }
                complete(player);
            }
        } else if (blockCleaned && hasSceneTask(player, Type.CLEAN_DUST)) {
            removeInventoryItem(player, net.minecraft.world.item.Items.BRUSH);
            notifyTaskComponent(player, Type.CLEAN_DUST);
        }
    }
    public static void reportTransportPickup(ServerPlayer player) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == Type.TRANSPORT) {
            s.carrying = true;
            player.displayClientMessage(Component.translatable("message.noellesroles.scene_task.transport_pickup"), true);
        }
    }
    public static void reportTransportDeliver(ServerPlayer player) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == Type.TRANSPORT && s.carrying) { complete(player); }
    }
    public static void reportBushPruned(ServerPlayer player) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == Type.PRUNE_BUSH) {
            net.minecraft.world.entity.player.Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i).is(net.minecraft.world.item.Items.SHEARS)) {
                    inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                }
            }
            complete(player);
        } else if (hasSceneTask(player, Type.PRUNE_BUSH)) {
            removeInventoryItem(player, net.minecraft.world.item.Items.SHEARS);
            notifyTaskComponent(player, Type.PRUNE_BUSH);
        }
    }
    public static void reportCropBounce(ServerPlayer player) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null && s.type == Type.HARVEST_CROP) {
            s.counter++;
            if (s.counter >= CROP_BOUNCES) { complete(player); }
        } else if (hasSceneTask(player, Type.HARVEST_CROP)) { notifyTaskComponent(player, Type.HARVEST_CROP); }
    }
    public static void tick(ServerLevel level) {
        if (ACTIVE.isEmpty()) { return; }
        Iterator<Map.Entry<UUID, State>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, State> e = it.next();
            Player p = level.getPlayerByUUID(e.getKey());
            if (!(p instanceof ServerPlayer player)) { continue; }
            State s = e.getValue();
            switch (s.type) {
                case LIGHT_STOVE -> tickStove(level, player, s, it);
                case PRAY -> tickPray(level, player, s, it);
                case BE_ALONE -> tickAlone(level, player, s, it);
                default -> {
                }
            }
        }
    }
    private static void tickStove(ServerLevel level, ServerPlayer player, State s, Iterator<Map.Entry<UUID, State>> it) {
        if (s.anchor == null) { return; }
        var state = level.getBlockState(s.anchor);
        boolean lit = state.getBlock() instanceof org.agmas.noellesroles.content.block.scene.StoveBlock
                && state.getValue(org.agmas.noellesroles.content.block.scene.StoveBlock.LIT);
        if (lit && player.distanceToSqr(s.anchor.getX() + 0.5, s.anchor.getY() + 0.5,
                s.anchor.getZ() + 0.5) <= STOVE_RADIUS * STOVE_RADIUS) {
            if (++s.timer >= STOVE_TICKS) {
                it.remove();
                completeNoRemove(player, s.type);
            }
        } else { s.timer = 0; }
    }
    private static void tickPray(ServerLevel level, ServerPlayer player, State s, Iterator<Map.Entry<UUID, State>> it) {
        HitResult hit = player.pick(6.0, 1.0F, false);
        boolean looking = hit instanceof BlockHitResult bhr
                && level.getBlockState(bhr.getBlockPos()).getBlock() instanceof StatueBlock;
        if (looking) {
            if (++s.timer >= PRAY_TICKS) {
                it.remove();
                completeNoRemove(player, s.type);
            }
        } else { s.timer = 0; }
    }
    private static void tickAlone(ServerLevel level, ServerPlayer player, State s, Iterator<Map.Entry<UUID, State>> it) {
        AABB selfBox = player.getBoundingBox();
        double minX = selfBox.minX - ALONE_RADIUS;
        double minY = selfBox.minY - ALONE_RADIUS;
        double minZ = selfBox.minZ - ALONE_RADIUS;
        double maxX = selfBox.maxX + ALONE_RADIUS;
        double maxY = selfBox.maxY + ALONE_RADIUS;
        double maxZ = selfBox.maxZ + ALONE_RADIUS;
        boolean someoneNear = false;
        List<ServerPlayer> players = level.players();
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer other = players.get(i);
            if (other != player && other.isAlive() && !other.isSpectator()
                    && other.getBoundingBox().intersects(minX, minY, minZ, maxX, maxY, maxZ)) {
                someoneNear = true;
                break;
            }
        }
        if (!someoneNear) {
            if (++s.timer >= ALONE_TICKS) {
                it.remove();
                completeNoRemove(player, s.type);
            }
        } else { s.timer = 0; }
    }
    public static void complete(ServerPlayer player) {
        State s = ACTIVE.get(player.getUUID());
        if (s != null) {
            Type completedType = s.type;
            ACTIVE.remove(player.getUUID());
            completeNoRemove(player, completedType);
        }
    }
    private static void completeNoRemove(ServerPlayer player, Type completedType) {
        if (!hasSceneTask(player, completedType)) { RoleMethodDispatcher.callOnFinishQuest(player, "scene_task", 0, false); }
        notifyTaskComponent(player, completedType);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.6, 0.4, 0.0);
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.scene_task.complete"), true);
    }
    private static void notifyTaskComponent(ServerPlayer player, Type completedType) {
        if (!COMPLETION_CALLBACKS.isEmpty()) {
            for (SceneTaskCompletionCallback callback : COMPLETION_CALLBACKS) {
                callback.onSceneTaskCompleted(player, completedType);
            }
        }
    }
    private static boolean hasSceneTask(ServerPlayer player, Type type) {
        SREPlayerTaskComponent.Task taskType = switch (type) {
            case LIGHT_STOVE -> SREPlayerTaskComponent.Task.LIGHT_STOVE;
            case CLEAN_DUST -> SREPlayerTaskComponent.Task.CLEAN_DUST;
            case TRANSPORT -> SREPlayerTaskComponent.Task.TRANSPORT;
            case PRAY -> SREPlayerTaskComponent.Task.PRAY;
            case PRUNE_BUSH -> SREPlayerTaskComponent.Task.PRUNE_BUSH;
            case HARVEST_CROP -> SREPlayerTaskComponent.Task.HARVEST_CROP;
            case BE_ALONE -> SREPlayerTaskComponent.Task.BE_ALONE;
        };
        SREPlayerTaskComponent comp = SREPlayerTaskComponent.KEY.get(player);
        return comp != null && comp.tasks.get(taskType) instanceof SREPlayerTaskComponent.SceneTriggeredTask;
    }
    private static void removeInventoryItem(ServerPlayer player, net.minecraft.world.item.Item item) {
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) {
                inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                return;
            }
        }
    }
}
