// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.item;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.cca.MurderTimeEventComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void sre$protectItem(net.minecraft.world.damagesource.DamageSource source, float amount,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (io.wifi.starrailexpress.api.PlayerActionRules.protectsItem(source)) cir.setReturnValue(false);
    }

    @Shadow
    public abstract @Nullable Entity getOwner();
    @Shadow
    private @Nullable UUID thrower;
    @Shadow
    public abstract ItemStack getItem();
    @WrapMethod(method = "playerTouch")
    public void tmm$preventGunPickup(Player player, Operation<Void> original) {
        if (!PlayerRuleEvents.ALLOW_PICKUP.invoker().allow(player, getItem())) return;
        if (PlayerRuleEvents.HANDLE_PICKUP.invoker().handle(player, (ItemEntity) (Object) this)) return;
        if (BrokenGunDropUtils.isBrokenGun(this.getItem())) { return; }
        int murderGoldAmount = MurderTimeEventComponent.getMurderGoldAmount(this.getItem());
        if (murderGoldAmount > 0) {
            if (!GameUtils.isGameRunning(player)) {
                original.call(player);
                return;
            }
            if (player instanceof ServerPlayer serverPlayer && GameUtils.isGameRunning(player)) {
                SREPlayerShopComponent.KEY.get(player).award(murderGoldAmount, LedgerCategory.GOLD_INGOT_PICKUP);
                serverPlayer.displayClientMessage(Component.translatable("message.starrailexpress.murder_gold.pickup",
                        murderGoldAmount).withStyle(ChatFormatting.GOLD), true);
                ((ItemEntity) (Object) this).discard();
            }
            return;
        }
        if (player.isCreative() || SRE.isLobby) {
            original.call(player);
            return;
        }
        if (!GameUtils.isGameRunning(player)) {
            original.call(player);
            return;
        }
        InteractionResult result = RoleMethodDispatcher.callOnPickupItem(player, this.getItem());
        if (result == InteractionResult.CONSUME || result == InteractionResult.FAIL
                || result == InteractionResult.CONSUME_PARTIAL) {
            return;
        } else if (result == InteractionResult.SUCCESS || result == InteractionResult.SUCCESS_NO_ITEM_USED) {
            original.call(player);
            return;
        }
        if (!MCItemsUtils.hasHotbarFreeSlot(player)) { return; }
        if (!this.getItem().is(TMMItemTags.GUNS)) {
            original.call(player);
            return;
        }
        if ((SREGameWorldComponent.KEY.get(player.level()).canPickUpRevolver(player) && !player.equals(this.getOwner()))) {
            if (SREItemUtils.countItem(player, TMMItemTags.GUNS) > 0) { return; }
            original.call(player);
        }
    }
    @Inject(method = "tick", at = @At("TAIL"))
    private void tmm$tickBrokenGunEffects(CallbackInfo ci) {
        if (!BrokenGunDropUtils.isBrokenGun(this.getItem())) { return; }
        ItemEntity item = (ItemEntity) (Object) this;
        if (!(item.level() instanceof ServerLevel serverLevel)) { return; }
        if (item.tickCount >= BrokenGunDropUtils.DESPAWN_TICKS) {
            item.discard();
            return;
        }
        if (item.onGround() && item.tickCount % 8 == 0) { tmm$spawnBrokenGunParticles(serverLevel, item); }
    }
    @Unique
    private void tmm$spawnBrokenGunParticles(ServerLevel level, ItemEntity item) {
        level.sendParticles(ParticleTypes.SMOKE, item.getX(), item.getY() + 0.15D, item.getZ(), 2, 0.08D, 0.05D, 0.08D, 0.01D);
        level.sendParticles(ParticleTypes.CRIT, item.getX(), item.getY() + 0.1D, item.getZ(), 1, 0.05D, 0.03D, 0.05D, 0.02D);
    }

    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void sre$filterPickup(Player player, CallbackInfo ci) {
        if (RoleInteractionHooks.of(player).blockPickup(player)) ci.cancel();
    }

    @Inject(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onItemPickup(Lnet/minecraft/world/entity/item/ItemEntity;)V"))
    private void sre$pickedUp(Player player, CallbackInfo ci) {
        RoleInteractionHooks.of(player).pickedUp(player, (ItemEntity) (Object) this);
    }
}
