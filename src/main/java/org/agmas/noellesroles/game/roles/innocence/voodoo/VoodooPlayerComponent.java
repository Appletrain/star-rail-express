// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.voodoo;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import java.util.UUID;
public class VoodooPlayerComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<VoodooPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "voodoo"), VoodooPlayerComponent.class, VoodooPlayerComponent::new);
    private final Player player;
    public UUID target;
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.target = player.getUUID();
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public VoodooPlayerComponent(Player player) { this.player = player; }
    public void sync() { KEY.sync(this.player); }
    public void setTarget(UUID target) {
        this.target = target;
        this.sync();
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.target != null) { tag.putUUID("target", this.target); }
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.target = tag.hasUUID("target") ? tag.getUUID("target") : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
