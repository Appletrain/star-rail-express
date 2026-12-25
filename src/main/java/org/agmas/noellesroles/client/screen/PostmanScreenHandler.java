// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.ayayaya.AyayayaPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import java.util.UUID;
public class PostmanScreenHandler extends AbstractContainerMenu {
    private final Container tradeInventory;
    private final Player player;
    private final UUID targetPlayerUuid;
    public static final int TRADE_SLOT_INDEX = 0;
    public static final int HOTBAR_START = 1;
    public ItemStack takeTradeItem() { return this.tradeInventory.removeItemNoUpdate(TRADE_SLOT_INDEX); }
    public PostmanScreenHandler(int syncId, Inventory playerInventory, UUID targetPlayerUuid) {
        super(ModScreenHandlers.POSTMAN_SCREEN_HANDLER, syncId);
        this.player = playerInventory.player;
        this.targetPlayerUuid = targetPlayerUuid;
        this.tradeInventory = new SimpleContainer(1);
        AyayayaPlayerComponent component = ModComponents.AYAYAYA.get(player);
        if (component.isDeliveryActive()) {
            if (component.isReceiver) {
                this.tradeInventory.setItem(TRADE_SLOT_INDEX, component.targetItem.copy());
            } else { this.tradeInventory.setItem(TRADE_SLOT_INDEX, component.putItem.copy()); }
        }
        this.addSlot(new TradeSlot(this.tradeInventory, TRADE_SLOT_INDEX, 80, 35));
        for (int col = 0; col < 9; col++) { this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 95)); }
    }
    public PostmanScreenHandler(int syncId, Inventory playerInventory) { this(syncId, playerInventory, null); }
    @Override public void clicked(int i, int j, ClickType clickType, Player player) {
        if ((clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) && (j == 0 || j == 1)) {
            if (i == -999) {
                if (!this.getCarried().isEmpty()) { return; }
            }
        }
        if (clickType.equals(ClickType.THROW)) { return; }
        super.clicked(i, j, clickType, player);
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) {
        ItemStack stack = ItemStack.EMPTY;
        Slot clickedSlot = this.slots.get(slot);
        if (clickedSlot.hasItem()) {
            ItemStack slotStack = clickedSlot.getItem();
            stack = slotStack.copy();
            if (slot < HOTBAR_START) {
                if (!this.moveItemStackTo(slotStack, HOTBAR_START, this.slots.size(), true)) { return ItemStack.EMPTY; }
            } else {
                if (!this.moveItemStackTo(slotStack, TRADE_SLOT_INDEX, TRADE_SLOT_INDEX + 1, false)) { return ItemStack.EMPTY; }
            }
            if (slotStack.isEmpty()) {
                clickedSlot.setByPlayer(ItemStack.EMPTY);
            } else { clickedSlot.setChanged(); }
        }
        return stack;
    }
    @Override public boolean stillValid(Player player) {
        AyayayaPlayerComponent component = ModComponents.AYAYAYA.get(player);
        return component.isDeliveryActive();
    }
    @Override public void removed(Player player) {
        super.removed(player);
        if (player.level().isClientSide)
            return;
        AyayayaPlayerComponent component = ModComponents.AYAYAYA.get(player);
        if (!component.isDeliveryActive()) {
            this.tradeInventory.removeItemNoUpdate(TRADE_SLOT_INDEX);
            return;
        }
        ItemStack slotItem = this.tradeInventory.removeItemNoUpdate(TRADE_SLOT_INDEX);
        if (!slotItem.isEmpty()) { player.getInventory().placeItemBackInInventory(slotItem); }
        UUID targetUuid = component.deliveryTarget;
        component.init();
        if (targetUuid != null) {
            Player target = player.level().getPlayerByUUID(targetUuid);
            if (target != null) {
                AyayayaPlayerComponent targetComp = ModComponents.AYAYAYA.get(target);
                if (targetComp.isDeliveryActive() && player.getUUID().equals(targetComp.deliveryTarget)) {
                    if (target instanceof net.minecraft.server.level.ServerPlayer serverTarget) {
                        serverTarget.closeContainer();
                    }
                }
            }
        }
    }
    private class TradeSlot extends Slot {
        public TradeSlot(Container inventory, int index, int x, int y) { super(inventory, index, x, y); }
        @Override public boolean mayPlace(ItemStack stack) {
            if (stack.is(TMMItems.REVOLVER))
                return true;
            if (stack.is(ModItems.PATROLLER_REVOLVER))
                return true;
            if (stack.is(ModItems.ONCE_REVOLVER))
                return !io.wifi.starrailexpress.game.modes.SREGamblerGameMode.isStarterRevolver(stack);
            if (stack.is(ModItems.FAKE_REVOLVER))
                return true;
            if (stack.is(ModItems.FAKE_KNIFE))
                return true;
            if (stack.is(TMMItems.KNIFE))
                return true;
            if (stack.getItem() instanceof KnifeItem)
                return false;
            if (stack.getItem() instanceof TrainWeapon)
                return false;
            if (stack.is(Items.TRIDENT))
                return false;
            if (stack.is(TMMItemTags.GUNS))
                return false;
            if (stack.is(TMMItems.DERRINGER))
                return false;
            if (stack.is(ModItems.DELIVERY_BOX))
                return false;
            if (stack.is(Items.BUNDLE))
                return true;
            if (stack.is(Items.BOW))
                return false;
            if (stack.is(Items.CROSSBOW))
                return false;
            if (stack.is(Items.ARROW))
                return false;
            if (stack.is(Items.TIPPED_ARROW))
                return false;
            if (stack.is(Items.SPECTRAL_ARROW))
                return false;
            if (stack.is(SEItems.JERRY_CAN))
                return false;
            if (stack.is(SEItems.LIGHTER))
                return false;
            if (stack.is(TMMItems.BAT))
                return false;
            if (stack.is(TMMItems.LETTER))
                return false;
            if (stack.is(ModItems.LETTER_ITEM))
                return false;
            if (stack.is(ModItems.BOMB))
                return false;
            if (stack.is(ModItems.WRITTEN_NOTE))
                return false;
            if (stack.is(ModItems.CONSPIRACY_PAGE))
                return false;
            if (stack.is(ModItems.SIGNATURE_PAPER))
                return false;
            if (stack.is(ModItems.LIFE_AND_DEATH_SHAPE))
                return false;
            if (stack.is(ModItems.SIGNED_PAPER))
                return false;
            return true;
        }
        @Override public boolean mayPickup(Player playerEntity) { return true; }
        @Override public void setByPlayer(ItemStack stack) {
            super.setByPlayer(stack);
            syncSlotToComponents();
        }
        @Override public ItemStack remove(int amount) {
            ItemStack result = super.remove(amount);
            syncSlotToComponents();
            return result;
        }
        @Override public void setChanged() {
            super.setChanged();
            syncSlotToComponents();
        }
        private void syncSlotToComponents() {
            if (player.level().isClientSide)
                return;
            AyayayaPlayerComponent component = ModComponents.AYAYAYA.get(player);
            if (component.isDeliveryActive() && component.deliveryTarget != null) {
                ItemStack stack = this.getItem().copy();
                boolean isPostman = !component.isReceiver;
                Player target = player.level().getPlayerByUUID(component.deliveryTarget);
                AyayayaPlayerComponent targetComp = target != null ? ModComponents.AYAYAYA.get(target) : null;
                if (isPostman) {
                    component.putItem = stack;
                    component.senderConfirmed = false;
                    if (targetComp != null) {
                        targetComp.putItem = stack;
                        targetComp.senderConfirmed = false;
                    }
                } else {
                    component.targetItem = stack;
                    component.targetConfirmed = false;
                    if (targetComp != null) {
                        targetComp.targetItem = stack;
                        targetComp.targetConfirmed = false;
                    }
                }
                component.sync();
                if (targetComp != null) { targetComp.sync(); }
            }
        }
    }
    public UUID getTargetPlayerUuid() { return this.targetPlayerUuid; }
    public Container getTradeInventory() { return this.tradeInventory; }
}
