// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.awesome_binglus;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class AwesomePlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AwesomePlayerComponent> KEY = ModComponents.AWESOME;
    private final Player player;
    public int nearByDeathTime = 0;
    public static final int nearByDeathTimeRecordTime = 30 * 20;
    public int nearByDeathTime() { return nearByDeathTime; }
    public AwesomePlayerComponent(Player player) { this.player = player; }
    public static void registerEvents() {
        OnPlayerDeath.EVENT.register((victim, resourceLocation) -> {
            if (victim == null || victim.level().isClientSide()) {
                return;
            }
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(victim.level());
            if (gw == null || !gw.isRunning()) {
                return;
            }
            var players = victim.level().players();
            for (var player : players) {
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    if (player.distanceToSqr(victim) <= 25) {
                        AwesomePlayerComponent component = AwesomePlayerComponent.KEY.maybeGet(player).orElse(null);
                        if (component != null) { component.setNearByDeathTime(nearByDeathTimeRecordTime); }
                    }
                }
            }
        });
    }
    @Override public void init() {
        this.nearByDeathTime = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void setNearByDeathTime(int ticks) {
        this.nearByDeathTime = ticks;
        this.sync();
    }
    @Override public boolean shouldSyncWith(ServerPlayer sp) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        return gw != null && gw.isRole(sp, ModRoles.AWESOME_BINGLUS);
    }
    public void sync() { ModComponents.AWESOME.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw == null || !gw.isRunning()) {
            if (this.nearByDeathTime > 0) {
                this.nearByDeathTime = 0;
                this.sync();
            }
            return;
        }
        if (this.nearByDeathTime > 0) {
            this.nearByDeathTime--;
            if (this.nearByDeathTime % 100 == 0 || this.nearByDeathTime == 0) { this.sync(); }
        }
    }
    @Override public void clientTick() {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
        if (gw == null || !gw.isRunning()) {
            return;
        }
        if (this.nearByDeathTime > 0) { this.nearByDeathTime--; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("nearbydeathtime", this.nearByDeathTime);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.nearByDeathTime = tag.contains("nearbydeathtime") ? tag.getInt("nearbydeathtime") : 0;
    }
}
