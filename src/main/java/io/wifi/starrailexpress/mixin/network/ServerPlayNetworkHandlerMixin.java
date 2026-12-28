// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.PlayerActionRules;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("RETURN"))
    private void sre$afterSwing(ServerboundSwingPacket packet, CallbackInfo ci) {
        ServerPlayer actor = player;
        if (actor.getItemInHand(packet.getHand()).getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem) {
            if (!actor.isSpectator()) {
                actor.level().playSound(null, actor.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1.0F);
            }
            return;
        }
        PlayerActionRules.notify(actor, observer -> observer.swing(actor, packet.getHand()));
    }

    @Inject(method = "handleInteract", at = @At("RETURN"))
    private void sre$afterInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        ServerPlayer actor = player;
        PlayerActionRules.interact(actor, packet);
    }

    @Inject(method = "handleTeleportToEntityPacket", at = @At("HEAD"), cancellable = true)
    private void sre$guardSpectatorTeleport(CallbackInfo ci) {
        if (player.getServer().isSameThread() && (RoleWorldRules.get().frozen(player) || RoleEquipment.inputFrozen(player)
                || RoleBehaviorEvents.BLOCK_SPECTATOR_TELEPORT.invoker().matches(player))) ci.cancel();
    }

    @Unique
    private boolean sre$isAdditionalInventoryLocked() {
        return RoleEquipment.inputFrozen(player)
                || RoleBehaviorEvents.LOCK_CONTAINER_AND_VEHICLE.invoker().matches(player)
                || RoleBehaviorEvents.LOCK_INVENTORY.invoker().matches(player);
    }

    @Unique
    private void sre$resyncCarriedAndInventory(boolean syncCarried, boolean syncMenu) {
        if (syncCarried && player.connection != null) {
            player.connection.send(new ClientboundSetCarriedItemPacket(player.getInventory().selected));
        }
        if (syncMenu) {
            player.containerMenu.sendAllDataToRemote();
            if (player.containerMenu != player.inventoryMenu) {
                player.inventoryMenu.sendAllDataToRemote();
            }
        }
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void sre$guardDrop(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (!player.getServer().isSameThread()) return;
        var action = packet.getAction();
        boolean inventoryAction = action == ServerboundPlayerActionPacket.Action.DROP_ITEM
                || action == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS
                || action == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND;
        if (RoleWorldRules.get().frozen(player) || RoleEquipment.bodyLocked(player)) {
            if (inventoryAction) sre$resyncCarriedAndInventory(false, true);
            ci.cancel();
            return;
        }
        if (action == ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM) {
            ServerPlayer actor = player;
            if (!(actor.getUseItem().getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)) {
                PlayerActionRules.notify(actor, observer -> observer.release(actor));
            }
        }
        if (inventoryAction && sre$isAdditionalInventoryLocked()) {
            sre$resyncCarriedAndInventory(false, true);
            ci.cancel();
        }
    }

    @Inject(method = {"handleContainerClick", "handleContainerButtonClick"}, at = @At("HEAD"), cancellable = true)
    private void sre$guardInventory(CallbackInfo ci) {
        if (player.getServer().isSameThread()
                && (RoleWorldRules.get().frozen(player) || sre$isAdditionalInventoryLocked())) {
            sre$resyncCarriedAndInventory(false, true);
            ci.cancel();
        }
    }

    @Inject(method = "handleMoveVehicle", at = @At("HEAD"), cancellable = true)
    private void sre$guardVehicle(CallbackInfo ci) {
        if (player.getServer().isSameThread()
                && (RoleWorldRules.get().frozen(player) || sre$isAdditionalInventoryLocked())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleSetCreativeModeSlot", at = @At("HEAD"), cancellable = true)
    private void sre$guardCreativeSlot(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        if (player.getServer().isSameThread()
                && (RoleWorldRules.get().frozen(player) || sre$isAdditionalInventoryLocked())) {
            sre$resyncCarriedAndInventory(true, true);
            ci.cancel();
        }
    }

    @Inject(method = "handlePickItem", at = @At("HEAD"), cancellable = true)
    private void sre$guardPickItem(ServerboundPickItemPacket packet, CallbackInfo ci) {
        if (player.getServer().isSameThread()
                && (RoleWorldRules.get().frozen(player) || sre$isAdditionalInventoryLocked())) {
            sre$resyncCarriedAndInventory(true, true);
            ci.cancel();
        }
    }

    @WrapMethod(method = "handleSetCarriedItem")
    private void tmm$invalid(ServerboundSetCarriedItemPacket packet, @NotNull Operation<Void> original) {
        if (!player.getServer().isSameThread()) {
            original.call(packet);
            return;
        }
        if (RoleWorldRules.get().frozen(player) || sre$isAdditionalInventoryLocked()) {
            sre$resyncCarriedAndInventory(true, false);
            return;
        }
        int previous = player.getInventory().selected;
        int slot = packet.getSlot();
        if (!SRE.isLobby && slot >= 0 && slot < Inventory.getSelectionSize()) {
            SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.get(this.player);
            if (component.getPsychoTicks() > 0) {
                Item psychoItem = TMMItems.BAT;
                SRERole role = SRERoleWorldComponent.KEY.get(this.player.level()).getRole(player);
                if (role != null) { psychoItem = role.getPsychoItem(); }
                final Item lockItem = psychoItem;
                if (!this.player.getInventory().getItem(slot).is(psychoItem)
                        && this.player.getInventory().contains(stack -> stack.is(lockItem))) {
                    sre$resyncCarriedAndInventory(true, false);
                    return;
                }
            }
        }
        original.call(packet);
        if (slot >= 0 && slot < 9 && slot != previous && slot == player.getInventory().selected) {
            ServerPlayer actor = player;
            PlayerActionRules.notify(actor, observer -> observer.select(actor, slot));
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void sre$guardMovement(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (!player.getServer().isSameThread()) return;
        if (RoleWorldRules.get().frozen(player)) {
            RoleWorldRules.get().onFrozenMovePacket(player, packet);
            ci.cancel();
            return;
        }
        if (RoleEquipment.bodyLocked(player)) ci.cancel();
    }

    @Inject(method = {"handleUseItem", "handleUseItemOn"}, at = @At("HEAD"), cancellable = true)
    private void sre$guardUse(CallbackInfo ci) {
        if (player.getServer().isSameThread() && (RoleWorldRules.get().frozen(player)
                || RoleEquipment.bodyLocked(player))) ci.cancel();
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
    private void sre$guardUseItemRule(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (player.getServer().isSameThread()
                && !PlayerRuleEvents.ALLOW_USE_ITEM.invoker().allow(
                        player, packet.getHand(), player.getItemInHand(packet.getHand()))) {
            ci.cancel();
        }
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
    private void sre$guardUseItemOnRule(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (player.getServer().isSameThread()
                && !PlayerRuleEvents.ALLOW_USE_BLOCK.invoker().allow(
                        player, player.level(), packet.getHitResult().getBlockPos(), packet.getHand())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void sre$guardInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (!player.getServer().isSameThread()) return;
        if (RoleWorldRules.get().frozen(player) || RoleEquipment.bodyLocked(player)
                || RoleEquipment.preventAttack(player, packet)
                || RoleEquipment.preventInteractOrAttack(player, packet)) ci.cancel();
    }
}
