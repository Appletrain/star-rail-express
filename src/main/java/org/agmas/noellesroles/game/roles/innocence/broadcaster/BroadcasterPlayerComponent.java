// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.broadcaster;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
public class BroadcasterPlayerComponent implements RoleComponent {
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public String getStoredStr() { return this.stored_message; }
    public void setStoredStr(String new_msg) {
        if (new_msg == null) {
            this.stored_message = "";
        } else {
            this.stored_message = new_msg.length() > MAX_MESSAGE_LENGTH ? new_msg.substring(0, MAX_MESSAGE_LENGTH) : new_msg;
        }
        this.sync();
    }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BroadcasterPlayerComponent> KEY = ModComponents.BROADCASTER;
    public static final int MAX_MESSAGE_LENGTH = 200;
    public static final int MAX_USES = 6;
    private final Player player;
    public int remainingUses = MAX_USES;
    public String stored_message = "";
    public BroadcasterPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.stored_message = "";
        this.remainingUses = MAX_USES;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void sync() { KEY.sync(this.player); }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putString("stored_message", this.stored_message);
        tag.putInt("remaining_use", this.remainingUses);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.stored_message = tag.getString("stored_message");
        this.remainingUses = Math.max(0, tag.getInt("remaining_use"));
    }
}
