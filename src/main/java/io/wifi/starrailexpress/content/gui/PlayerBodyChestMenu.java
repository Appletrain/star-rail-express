// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.gui;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.utils.RoleUtils;
public class PlayerBodyChestMenu extends AbstractContainerMenu implements CustomInventoryMenu {
    private final PlayerBodyEntityContainer container;
    private final int rows;
    private PlayerBodyEntity corpseEntity;
    public PlayerBodyChestMenu(int containerId, Inventory playerInventory, PlayerBodyEntityContainer container) {
        this(containerId, playerInventory, container, false);
    }
    public PlayerBodyChestMenu(int containerId, Inventory playerInventory, PlayerBodyEntityContainer container,
            boolean isWideRows) {
        super(isWideRows ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, containerId);
        this.container = container;
        this.rows = isWideRows ? 6 : 3;
        container.startOpen(playerInventory.player);
        int i = (rows - 4) * 18;
        for (int row = 0; row < rows; ++row) {
            for (int col = 0; col < 9; ++col) { this.addSlot(new Slot(container, col + row * 9, 8 + col * 18, 18 + row * 18)); }
        }
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 103 + row * 18 + i));
            }
        }
        for (int col = 0; col < 9; ++col) { this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 161 + i)); }
    }
    public void setCorpseEntity(PlayerBodyEntity entity) { this.corpseEntity = entity; }
    @Override public boolean stillValid(Player player) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) return container.stillValid(player);
        return corpseEntity != null && container.currentUser == player && corpseEntity.canViewInventory(serverPlayer)
                && corpseEntity.getComponent().getCorpseInventory() == container && container.stillValid(player);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || !container.canGetBodyContent(player))
            return ItemStack.EMPTY;
        if (!container.quickMoveStack(player, index))
            return ItemStack.EMPTY;
        ItemStack itemStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            itemStack = slotStack.copy();
            if (index < this.rows * 9) {
                if (!this.moveItemStackTo(slotStack, this.rows * 9, this.slots.size(), true)) { return ItemStack.EMPTY; }
            } else {
                if (!this.moveItemStackTo(slotStack, 0, this.rows * 9, false)) { return ItemStack.EMPTY; }
            }
            if (slotStack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else { slot.setChanged(); }
        }
        return itemStack;
    }
    @Override public void removed(Player player) {
        var role = RoleUtils.getPlayerRole(player);
        if (role != null) { role.onClosedPlayerBodyChest(player, corpseEntity, container); }
        super.removed(player);
        container.stopOpen(player);
    }
    public Container getContainer() { return container; }
    @Override public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!stillValid(player)) return;
        if (!container.canClickedBodyContent(slotId, button, clickType, player, container, rows, this.slots))
            return;
        super.clicked(slotId, button, clickType, player);
    }
}
