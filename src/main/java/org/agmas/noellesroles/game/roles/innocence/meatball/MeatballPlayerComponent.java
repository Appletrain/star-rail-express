// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.meatball;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class MeatballPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private static final int BOUNTY_INCREASE_PER_TASK = 40;
    private final Player player;
    private int bounty = 0;
    public MeatballPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.bounty = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.MEATBALL)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.bounty = tag.contains("bounty") ? Math.max(0, tag.getInt("bounty")) : 0;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("bounty", this.bounty);
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) { ModComponents.MEATBALL.sync(this.player); }
    }
    @Override public Player getPlayer() { return player; }
    @Override public void clientTick() {
        @Nullable var gameComp = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameComp == null) { return; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    public void addBounty() {
        if (this.player == null || this.player.level().isClientSide()) { return; }
        this.bounty += BOUNTY_INCREASE_PER_TASK;
        this.sync();
    }
    public int getBounty() { return this.bounty; }
    public int collectBounty() {
        if (this.player == null || this.player.level().isClientSide()) { return 0; }
        int collected = this.bounty;
        if (collected > 0) {
            this.bounty = 0;
            this.sync();
        }
        return collected;
    }
}
