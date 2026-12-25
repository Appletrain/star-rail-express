// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.network;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.api.PlayerActionRules;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
@Mixin(ServerGamePacketListenerImpl.class)
public class ServerPlayNetworkHandlerMixin {
    @Inject(method = "handleAnimate", at = @At("RETURN"))
    private void sre$afterSwing(net.minecraft.network.protocol.game.ServerboundSwingPacket packet, CallbackInfo ci) {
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

    @Shadow
    public ServerPlayer player;
    @Inject(method = "handleTeleportToEntityPacket", at = @At("HEAD"), cancellable = true)
    private void sre$guardSpectatorTeleport(CallbackInfo ci) {
        if (player.getServer().isSameThread() && (RoleWorldRules.get().frozen(player) || RoleEquipment.inputFrozen(player)
                || RoleBehaviorEvents.BLOCK_SPECTATOR_TELEPORT.invoker().matches(player))) ci.cancel();
    }
    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void sre$guardDrop(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (player.getServer().isSameThread() && (RoleWorldRules.get().frozen(player) || RoleEquipment.bodyLocked(player))) {
            ci.cancel();
            return;
        }
        if (packet.getAction() == ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM && player.getServer().isSameThread()) {
            ServerPlayer actor = player;
            if (!(actor.getUseItem().getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)) {
                PlayerActionRules.notify(actor, observer -> observer.release(actor));
            }
        }
        if (packet.getAction() == ServerboundPlayerActionPacket.Action.DROP_ITEM
                || packet.getAction() == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS) sre$checkInventoryLock(ci);
    }
    @Inject(method = {"handleContainerClick", "handleContainerButtonClick", "handleMoveVehicle"}, at = @At("HEAD"), cancellable = true)
    private void sre$guardInventory(CallbackInfo ci) {
        if (player.getServer().isSameThread() && (RoleWorldRules.get().frozen(player) || RoleEquipment.inputFrozen(player)
                || RoleBehaviorEvents.LOCK_CONTAINER_AND_VEHICLE.invoker().matches(player))) {
            ci.cancel();
            return;
        }
        sre$checkInventoryLock(ci);
    }
    @org.spongepowered.asm.mixin.Unique
    private void sre$checkInventoryLock(CallbackInfo ci) {
        if (player.getServer().isSameThread() && RoleBehaviorEvents.LOCK_INVENTORY.invoker().matches(player)) {
            player.containerMenu.sendAllDataToRemote();
            ci.cancel();
        }
    }
    @WrapMethod(method = "handleSetCarriedItem")
    private void tmm$invalid(ServerboundSetCarriedItemPacket packet, @NotNull Operation<Void> original) {
        if (!player.getServer().isSameThread()) {
            original.call(packet);
            return;
        }
        if (RoleWorldRules.get().frozen(player) || RoleEquipment.inputFrozen(player)
                || RoleBehaviorEvents.LOCK_CONTAINER_AND_VEHICLE.invoker().matches(player)) return;
        int previous = player.getInventory().selected;
        if (!SRE.isLobby) {
            SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.get(this.player);
            if (component.getPsychoTicks() > 0) {
                Item psychoItem = TMMItems.BAT;
                SRERole role = SRERoleWorldComponent.KEY.get(this.player.level()).getRole(player);
                if (role != null) { psychoItem = role.getPsychoItem(); }
                final Item lockItem = psychoItem;
                if (!this.player.getInventory().getItem(packet.getSlot()).is(psychoItem)
                        && this.player.getInventory().contains(stack -> stack.is(lockItem)))
                    return;
            }
        }
        original.call(packet);
        int slot = packet.getSlot();
        if (slot >= 0 && slot < 9 && slot != previous && slot == player.getInventory().selected) {
            ServerPlayer actor = player;
            PlayerActionRules.notify(actor, observer -> observer.select(actor, slot));
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void sre$guardMovement(net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet, CallbackInfo ci) {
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

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void sre$guardInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (!player.getServer().isSameThread()) return;
        if (RoleWorldRules.get().frozen(player) || RoleEquipment.bodyLocked(player)
                || RoleEquipment.preventAttack(player, packet)) ci.cancel();
    }
}
