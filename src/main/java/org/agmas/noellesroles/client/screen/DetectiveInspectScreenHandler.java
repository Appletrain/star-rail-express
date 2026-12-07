// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import java.util.UUID;
public class DetectiveInspectScreenHandler extends AbstractContainerMenu {
    private final Container displayInventory;
    public final Player viewer;
    private final UUID targetPlayerUuid;
    public static final int ROWS = 4;
    public static final int COLUMNS = 9;
    public static final int SLOT_COUNT = ROWS * COLUMNS;
    public DetectiveInspectScreenHandler(int syncId, Inventory playerInventory, ServerPlayer targetPlayer) {
        super(ModScreenHandlers.DETECTIVE_INSPECT_SCREEN_HANDLER, syncId);
        this.viewer = playerInventory.player;
        this.targetPlayerUuid = targetPlayer.getUUID();
        this.displayInventory = new SimpleContainer(SLOT_COUNT);
        for (int i = 0; i < Math.min(SLOT_COUNT, targetPlayer.getInventory().getContainerSize()); i++) {
            this.displayInventory.setItem(i, targetPlayer.getInventory().getItem(i).copy());
        }
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                int slotIndex = row * COLUMNS + col;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                this.addSlot(new ReadOnlySlot(this.displayInventory, slotIndex, x, y));
            }
        }
    }
    public DetectiveInspectScreenHandler(int syncId, Inventory playerInventory, UUID targetUuid) {
        super(ModScreenHandlers.DETECTIVE_INSPECT_SCREEN_HANDLER, syncId);
        this.viewer = playerInventory.player;
        this.targetPlayerUuid = targetUuid;
        this.displayInventory = new SimpleContainer(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) { this.displayInventory.setItem(i, ItemStack.EMPTY); }
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                int slotIndex = row * COLUMNS + col;
                int x = 8 + col * 18;
                int y = 18 + row * 18;
                this.addSlot(new ReadOnlySlot(this.displayInventory, slotIndex, x, y));
            }
        }
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) {
        AgentPlayerComponent component = ModComponents.AGENT.get(player);
        return component.isInspecting();
    }
    @Override public void removed(Player player) {
        super.removed(player);
        AgentPlayerComponent component = ModComponents.AGENT.get(player);
        component.stopInspecting();
    }
    public UUID getTargetPlayerUuid() { return this.targetPlayerUuid; }
    public Container getDisplayInventory() { return this.displayInventory; }
    private static class ReadOnlySlot extends Slot {
        public ReadOnlySlot(Container inventory, int index, int x, int y) { super(inventory, index, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player playerEntity) { return false; }
        @Override public ItemStack remove(int amount) { return ItemStack.EMPTY; }
        @Override public void setByPlayer(ItemStack stack) { super.setByPlayer(stack); }
        @Override public void set(ItemStack stack) { super.set(stack); }
    }
}
