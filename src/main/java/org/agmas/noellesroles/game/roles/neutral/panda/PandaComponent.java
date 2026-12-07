// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.panda;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.component.ModComponents;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
public class PandaComponent implements RoleComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PandaComponent> KEY = ModComponents.panda;
    private static boolean eventsRegistered = false;
    public Player player;
    public boolean isPanda;
    @Override public Player getPlayer() { return player; }
    public PandaComponent(Player player) {
        this.player = player;
        if (player != null && !player.level().isClientSide()) {
            registerEvents();
        }
    }
    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            PandaComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null && comp.isPanda) {
                comp.clear();
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer instanceof ServerPlayer sp) {
                PandaComponent comp = KEY.getNullable(sp);
                if (comp != null && comp.isPanda) {
                    comp.clear();
                }
            }
        });
    }
    @Override public void init() {
        boolean wasPanda = isPanda;
        isPanda = false;
        if (this.player != null && this.player.level().isClientSide) {
            PandaClientBridge.removePanda(this.player.getUUID());
        } else if (wasPanda) {
            sync();
        }
    }
    @Override public void clear() {
        if (this.player != null && this.player.level().isClientSide) {
            PandaClientBridge.removePanda(this.player.getUUID());
        }
        if (isPanda) {
            isPanda = false;
            sync();
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return true; }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isPanda", isPanda);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        isPanda = tag.contains("isPanda") && tag.getBoolean("isPanda");
        if (!isPanda && this.player != null && this.player.level().isClientSide) {
            PandaClientBridge.removePanda(this.player.getUUID());
        }
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        isPanda = tag.contains("isPanda") && tag.getBoolean("isPanda");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isPanda", isPanda);
    }
    @Override public void clientTick() {
        if (this.player == null || !this.player.level().isClientSide) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gameWorld.isRunning()) {
            PandaClientBridge.clearAll();
            this.clear();
            return;
        }
        if (isPanda && this.player.isSpectator()) {
            this.clear();
            return;
        }
        PandaClientBridge.tickClient(this.player, isPanda);
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(player);
        }
    }
}
