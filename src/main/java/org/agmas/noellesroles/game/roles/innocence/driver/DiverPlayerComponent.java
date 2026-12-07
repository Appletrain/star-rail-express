// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.driver;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class DiverPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DiverPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "diver"), DiverPlayerComponent.class, DiverPlayerComponent::new);
    private final Player player;
    public DiverPlayerComponent(Player player) { this.player = player; }
    @Override public void init() { this.sync(); }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        if (!gameWorld.isRole(player, ModRoles.DIVER)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void sync() { ModComponents.DIVER.sync(this.player); }
    @Override public Player getPlayer() { return player; }
    @Override public void clientTick() {
        var gameComp = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
        if (gameComp == null) { return; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
