// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.impl;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
public class SimpleRoleData implements RoleData {
    final protected RoleDataContext ctx;
    final protected Player player;
    public SimpleRoleData(RoleDataContext context) {
        this.ctx = context;
        this.player = ctx.player();
    }
    @Override public Player getPlayer() { return ctx.player(); }
    @Override public void writeToSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
    public void sync() { ctx.sync(); }
    public void clientTick() {
    }
    public void serverTick() {
    }
    public void init() {
    }
    public void clear() {
    }
}
