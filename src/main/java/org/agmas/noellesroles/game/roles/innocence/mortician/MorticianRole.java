// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.mortician;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.gui.PlayerBodyEntityContainer;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.UUID;
public class MorticianRole extends NormalRole {
    public MorticianRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public boolean canSeeBodyItems(Player player, PlayerBodyEntity body) {
        if (!(player instanceof ServerPlayer serverPlayer) || body == null)
            return false;
        var cca = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (cca == null || cca.gameMode == null || !cca.isRunning()) { return false; }
        if (!cca.isRole(serverPlayer, ModRoles.MORTICIAN)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
        var morticianComponent = org.agmas.noellesroles.component.ModComponents.MORTICIAN.get(serverPlayer);
        if (!morticianComponent.isCooldownReady()) { return false; }
        if (morticianComponent.hasOpenedCorpse(body.getUUID())) { return false; }
        double dx = serverPlayer.getX() - body.getX();
        double dy = serverPlayer.getY() - body.getY();
        double dz = serverPlayer.getZ() - body.getZ();
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        return horizontalDist <= 10.0 && Math.abs(dy) <= 3.0;
    }
    @Override
    public void onClosedPlayerBodyChest(Player player, PlayerBodyEntity corpseEntity, PlayerBodyEntityContainer container) {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        MorticianPlayerComponent mortician = ModComponents.MORTICIAN.getNullable(serverPlayer);
        if (mortician != null) {
            if (corpseEntity != null) {
                UUID corpseUuid = corpseEntity.getUUID();
                mortician.onCorpseOpened(corpseUuid);
                int itemsTaken = mortician.morticianItemsTaken;
                if (itemsTaken > 0) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.mortician.items_taken", itemsTaken)
                                    .withStyle(net.minecraft.ChatFormatting.GOLD), true);
                }
            }
            mortician.morticianLooting = false;
            mortician.morticianItemsTaken = 0;
        }
    }
    @Override public boolean playerBodyQuickMoveStack(Player player, int index) { return false; }
    @Override public boolean canGetBodyContent(int slotId, int button, ClickType clickType, Player player,
            PlayerBodyEntityContainer container, int rows, NonNullList<Slot> slots) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        SREGameWorldComponent cca = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (cca == null || !cca.isRunning() || !cca.isRole(serverPlayer, ModRoles.MORTICIAN)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        MorticianPlayerComponent mortician = ModComponents.MORTICIAN.getNullable(serverPlayer);
        if (mortician == null || !mortician.isCooldownReady()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.mortician.on_cooldown")
                            .withStyle(net.minecraft.ChatFormatting.RED), true);
            return false;
        }
        if (!canMorticianTakeMore(serverPlayer)) {
            serverPlayer.closeContainer();
            return false;
        }
        if (clickType == ClickType.THROW || clickType == ClickType.PICKUP_ALL
                || clickType == ClickType.QUICK_CRAFT || clickType == ClickType.CLONE) {
            return false;
        }
        if (slotId < 0 || slotId >= rows * 9 || slotId >= slots.size()) {
            return false;
        }
        if (clickType != ClickType.PICKUP && clickType != ClickType.QUICK_MOVE && clickType != ClickType.SWAP) {
            return false;
        }
        Slot slot = slots.get(slotId);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            if (isDerringer(stack) || isCommandBlock(stack)) { return false; }
            if (isRevolver(stack) && morticianHasRevolver(serverPlayer)) { return false; }
            ItemStack taken = stack.copy();
            slot.set(ItemStack.EMPTY);
            slot.setChanged();
            if (container != null) {
                container.setChanged();
            }
            morticianTookItem(serverPlayer);
            RoleUtils.giveOrDropItem(serverPlayer, taken);
            serverPlayer.containerMenu.broadcastChanges();
            if (!canMorticianTakeMore(serverPlayer)) {
                serverPlayer.closeContainer();
            }
        }
        return false;
    }
    private boolean isCommandBlock(ItemStack stack) {
        if (stack.isEmpty()) { return false; }
        return stack.is(Items.COMMAND_BLOCK) || stack.is(Items.REPEATING_COMMAND_BLOCK) || stack.is(Items.CHAIN_COMMAND_BLOCK);
    }
    private boolean isDerringer(ItemStack stack) {
        return !stack.isEmpty() && stack.is(io.wifi.starrailexpress.index.TMMItems.DERRINGER);
    }
    private boolean isRevolver(ItemStack stack) {
        if (stack.isEmpty())
            return false;
        return stack.is(TMMItemTags.GUNS);
    }
    private boolean morticianHasRevolver(Player player) {
        for (var list : player.getInventory().compartments) {
            for (var stack : list) {
                if (isRevolver(stack))
                    return true;
            }
        }
        return false;
    }
    public MorticianPlayerComponent MoCCA(Player player) { return MorticianPlayerComponent.KEY.get(player); }
    public void morticianTookItem(Player player) { MoCCA(player).morticianItemsTaken++; }
    public int getMorticianItemsTaken(Player player) { return MoCCA(player).morticianItemsTaken; }
    public boolean canMorticianTakeMore(Player player) { return MoCCA(player).morticianItemsTaken < 1; }
    @Override public void startOpenPlayerBody(Player player) {
        MoCCA(player).morticianLooting = true;
        MoCCA(player).morticianItemsTaken = 0;
    }
    @Override public boolean canTakePlayerBodyItem(Player player, Container container, int slot, ItemStack stack) {
        if (MoCCA(player).morticianItemsTaken >= 1) { return false; }
        if (isCommandBlock(stack)) { return false; }
        if (isDerringer(stack)) { return false; }
        if (isRevolver(stack) && hasRevolverInInventory(player)) { return false; }
        return true;
    }
    @Override public void stopOpenPlayerBody(Player player) {
        MoCCA(player).morticianLooting = false;
        MoCCA(player).morticianItemsTaken = 0;
    }
    private boolean hasRevolverInInventory(Player player) {
        for (var list : player.getInventory().compartments) {
            for (var stack : list) {
                if (isRevolver(stack))
                    return true;
            }
        }
        return false;
    }
}
