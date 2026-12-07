// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.pilot;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class PilotPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PilotPlayerComponent> KEY = ModComponents.PILOT;
    private final Player player;
    public PilotPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() { this.sync(); }
    @Override public void clear() { this.init(); }
    public boolean removeJetpack() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.PILOT)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        boolean removedSomething = false;
        StringBuilder messageBuilder = new StringBuilder();
        ItemStack chestplate = serverPlayer.getInventory().getArmor(2);
        if (chestplate.is(ModItems.JETPACK)) {
            ItemStack jetpack = chestplate.copy();
            serverPlayer.getInventory().armor.set(2, ItemStack.EMPTY);
            if (!RoleUtils.insertStackInFreeSlot(serverPlayer, jetpack)) {
                serverPlayer.getInventory().armor.set(2, jetpack);
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.pilot.inventory_full"), true);
                return false;
            }
            removedSomething = true;
            messageBuilder.append(Component.translatable("message.noellesroles.pilot.jetpack_removed").getString());
        }
        ItemStack currentChest = serverPlayer.getInventory().getArmor(2);
        if (currentChest.is(net.minecraft.world.item.Items.ELYTRA)) {
            ItemStack elytra = currentChest.copy();
            serverPlayer.getInventory().armor.set(2, ItemStack.EMPTY);
            if (!RoleUtils.insertStackInFreeSlot(serverPlayer, elytra)) {
                serverPlayer.getInventory().armor.set(2, elytra);
                serverPlayer.containerMenu.broadcastChanges();
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.pilot.inventory_full"), true);
                return false;
            }
            if (removedSomething) { messageBuilder.append(", "); }
            messageBuilder.append(Component.translatable("message.noellesroles.pilot.elytra_removed").getString());
            removedSomething = true;
        }
        if (!removedSomething) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.pilot.no_jetpack"), true);
            return false;
        }
        serverPlayer.containerMenu.broadcastChanges();
        serverPlayer.displayClientMessage(Component.literal(messageBuilder.toString()), true);
        this.sync();
        return true;
    }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) { ModComponents.PILOT.sync(this.player); }
    }
    @Override public void serverTick() {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
