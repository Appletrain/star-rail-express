// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.ayayaya;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import java.util.UUID;
public class AyayayaPlayerComponent implements RoleComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AyayayaPlayerComponent> KEY = ModComponents.AYAYAYA;
    private final Player player;
    public UUID deliveryTarget = null;
    public ItemStack putItem = ItemStack.EMPTY;
    public ItemStack targetItem = ItemStack.EMPTY;
    public boolean senderConfirmed = false;
    public boolean targetConfirmed = false;
    public String targetName = "";
    public boolean isReceiver = false;
    public AyayayaPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.deliveryTarget = null;
        this.putItem = ItemStack.EMPTY;
        this.targetItem = ItemStack.EMPTY;
        this.senderConfirmed = false;
        this.targetConfirmed = false;
        this.targetName = "";
        this.isReceiver = false;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void startDelivery(UUID targetUuid, String targetPlayerName) {
        this.deliveryTarget = targetUuid;
        this.targetName = targetPlayerName;
        this.isReceiver = false;
        this.putItem = ItemStack.EMPTY;
        this.targetItem = ItemStack.EMPTY;
        this.senderConfirmed = false;
        this.targetConfirmed = false;
        this.sync();
    }
    public void receiveDelivery(UUID senderUuid, String senderName) {
        this.deliveryTarget = senderUuid;
        this.targetName = senderName;
        this.isReceiver = true;
        this.putItem = ItemStack.EMPTY;
        this.targetItem = ItemStack.EMPTY;
        this.senderConfirmed = false;
        this.targetConfirmed = false;
        this.sync();
    }
    public void setItem(ItemStack item, boolean issender) {
        if (issender) {
            this.putItem = item.copy();
            this.senderConfirmed = false;
        } else {
            this.targetItem = item.copy();
            this.targetConfirmed = false;
        }
        this.sync();
    }
    public void confirm(boolean issender) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) return;
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        if (issender) {
            this.senderConfirmed = true;
        } else { this.targetConfirmed = true; }
        this.sync();
    }
    public void unconfirm(boolean issender) {
        if (issender) {
            this.senderConfirmed = false;
        } else { this.targetConfirmed = false; }
        this.sync();
    }
    public boolean isBothConfirmed() { return senderConfirmed && targetConfirmed; }
    public boolean isDeliveryActive() { return deliveryTarget != null; }
    public void sync() { ModComponents.AYAYAYA.sync(this.player); }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (deliveryTarget != null) { tag.putUUID("deliveryTarget", deliveryTarget); }
        if (!putItem.isEmpty()) {
            CompoundTag senderItemTag = new CompoundTag();
            putItem.save(registryLookup, senderItemTag);
            tag.put("senderItem", senderItemTag);
        }
        if (!targetItem.isEmpty()) {
            CompoundTag targetItemTag = new CompoundTag();
            targetItem.save(registryLookup, targetItemTag);
            tag.put("targetItem", targetItemTag);
        }
        tag.putBoolean("senderConfirmed", senderConfirmed);
        tag.putBoolean("targetConfirmed", targetConfirmed);
        tag.putString("targetName", targetName);
        tag.putBoolean("isReceiver", isReceiver);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.deliveryTarget = tag.hasUUID("deliveryTarget") ? tag.getUUID("deliveryTarget") : null;
        if (tag.contains("senderItem")) {
            this.putItem = ItemStack.parseOptional(registryLookup, tag.getCompound("senderItem"));
        } else { this.putItem = ItemStack.EMPTY; }
        if (tag.contains("targetItem")) {
            this.targetItem = ItemStack.parseOptional(registryLookup, tag.getCompound("targetItem"));
        } else { this.targetItem = ItemStack.EMPTY; }
        this.senderConfirmed = tag.getBoolean("senderConfirmed");
        this.targetConfirmed = tag.getBoolean("targetConfirmed");
        this.targetName = tag.getString("targetName");
        this.isReceiver = tag.getBoolean("isReceiver");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
