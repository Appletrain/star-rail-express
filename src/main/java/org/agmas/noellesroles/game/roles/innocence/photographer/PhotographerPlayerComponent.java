// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.photographer;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
public class PhotographerPlayerComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PhotographerPlayerComponent> KEY = ModComponents.PHOTOGRAPHER;
    private final Player player;
    private int framesBought = 0;
    public PhotographerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return p == this.player; }
    @Override public void init() { this.framesBought = 0; }
    @Override public void clear() { init(); }
    public boolean canBuyFrame() { return this.framesBought < NoellesRolesConfig.HANDLER.instance().photographerFrameMaxBuy; }
    public void recordFrameBought() { this.framesBought++; }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("framesBought", this.framesBought);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.framesBought = tag.getInt("framesBought");
    }
}
