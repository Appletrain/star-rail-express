// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.player;

import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.WorldInteractionRules;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.MeleeActionKind;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.SkinUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerEntityMixin {
    @WrapOperation(method = "startSleepInBed", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;displayClientMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    public void tmm$disableSleepMessage(ServerPlayer instance, Component message, boolean overlay, Operation<Void> original) {
        if (SRE.isLobby) { original.call(instance, message, overlay); }
    }
    @WrapOperation(method = "startSleepInBed", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;setRespawnPosition(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/BlockPos;FZZ)V"))
    public void tmm$disableSetSpawnpoint(ServerPlayer instance, ResourceKey<Level> dimension, @Nullable BlockPos pos,
            float angle, boolean forced, boolean sendMessage, Operation<Void> original) {
        if (SRE.isLobby) { original.call(instance, dimension, pos, angle, forced, sendMessage); }
    }
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    public void attack(Entity ctarget, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.getMainHandItem().getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem) {
            ci.cancel();
            return;
        }
        if (!SRE.isLobby && !self.isCreative() && !self.isSpectator()
                && self.getMainHandItem().getItem() instanceof org.agmas.noellesroles.content.item.SPKnifeItem) {
            ci.cancel();
            return;
        }
        if (io.wifi.starrailexpress.api.registry.RoleWorldRules.get().blockAttack(self, ctarget)
                || !io.wifi.starrailexpress.contract.match.PlayerRuleEvents.ALLOW_ATTACK_ENTITY.invoker().allow(self, ctarget)) {
            ci.cancel();
            return;
        }
        if (SRE.isLobby) { return; }
        if (self.isSpectator()) { return; }
        Entity target = ctarget;
        if (!self.isCreative()) {
            if (target instanceof WheelchairEntity wc) {
                if (wc.getRider() != null) { target = wc.getRider(); }
            }
        }
        var mainhandItem = self.getMainHandItem();
        if (mainhandItem.is(TMMItems.BAT) && ServerWeaponPipeline.melee(self, net.minecraft.world.InteractionHand.MAIN_HAND,
                MeleeActionKind.BLUNT_STRIKE, target, 0) == null) {
            ci.cancel();
            return;
        }
        if (!self.getCooldowns().isOnCooldown(TMMItems.BAT) && mainhandItem.is(TMMItems.BAT)
                && self.getAttackStrengthScale(0.75F) >= 1f) {
            if (target instanceof ServerPlayer playerTarget) {
                GameUtils.killPlayer(playerTarget, true, self, GameConstants.DeathReasons.BAT);
            }
            if (target instanceof PuppeteerBodyEntity puppeteerBodyEntity) {
                puppeteerBodyEntity.playerHurt(self, GameConstants.DeathReasons.BAT);
            }
            CrosshairaddonsCompat.onAttack(target);
            self.level().playSound(null, self.blockPosition(), TMMSounds.ITEM_BAT_HIT, SoundSource.PLAYERS, 3f, 1f);
            ci.cancel();
            return;
        } else if (mainhandItem.getItem() instanceof SREItemProperties.LeftClickHurtable htit) {
            boolean original;
            if (target instanceof ServerPlayer playerTarget) {
                original = htit.onServerAttack(self, playerTarget, mainhandItem);
            } else {
                original = htit.onServerAttackEntity(self, target, mainhandItem);
            }
            if (original && target instanceof PuppeteerBodyEntity puppeteerBodyEntity) {
                puppeteerBodyEntity.playerHurt(self, SkinUtils.getItemTypeResourceLocation(mainhandItem));
            }
            CrosshairaddonsCompat.onAttack(target);
            if (!original) { ci.cancel(); }
            return;
        }
        if (mainhandItem.is(TMMItems.NUNCHUCK) && target instanceof ServerPlayer playerTarget
                && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(playerTarget) && self instanceof ServerPlayer spself) {
            boolean isShiftLeftClick = self.isShiftKeyDown();
            int direction = isShiftLeftClick ? 2 : 0;
            io.wifi.starrailexpress.network.original.NunchuckHitPayload.onHurt(spself, playerTarget, direction);
            CrosshairaddonsCompat.onAttack(target);
            ci.cancel();
            return;
        }
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void sre$routeExternalDeath(net.minecraft.world.damagesource.DamageSource source, CallbackInfo ci) {
        if (WorldInteractionRules.handleExternalDeath((ServerPlayer) (Object) this, source)) ci.cancel();
    }

    @Unique
    private Scheduler.ScheduledTask sre$poisonToiletTask = null;
    @Inject(method = "stopRiding", at = @At("HEAD"))
    public void sre$cancelToiletPoisonTask(CallbackInfo ci) {
        if (this.sre$poisonToiletTask != null) {
            this.sre$poisonToiletTask.cancel();
            this.sre$poisonToiletTask = null;
        }
    }

    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void sre$selectedDrop(boolean entire, CallbackInfoReturnable<Boolean> cir) {
        var player = (ServerPlayer) (Object) this;
        var selected = player.getInventory().getSelected();
        if (!player.isCreative() && io.wifi.starrailexpress.game.modes.SREGamblerGameMode.isStarterRevolver(selected)) {
            sre$resyncInventoryAfterRejectedDrop(player);
            cir.setReturnValue(false);
            return;
        }
        if (RoleEquipment.blockDrop(player, selected, true, entire, false)) {
            sre$resyncInventoryAfterRejectedDrop(player);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void sre$drop(ItemStack stack, boolean random, boolean retain, CallbackInfoReturnable<ItemEntity> cir) {
        var player = (ServerPlayer) (Object) this;
        if (!player.isCreative() && io.wifi.starrailexpress.game.modes.SREGamblerGameMode.isStarterRevolver(stack)) {
            cir.setReturnValue(null);
            return;
        }
        if (RoleEquipment.blockDrop(player, stack, false, random, retain)) cir.setReturnValue(null);
    }

    @Unique
    private static void sre$resyncInventoryAfterRejectedDrop(ServerPlayer player) {
        if (player.connection == null) return;
        player.containerMenu.sendAllDataToRemote();
        if (player.containerMenu != player.inventoryMenu) {
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    @Inject(method = "openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;",
            at = @At("HEAD"), cancellable = true)
    private void sre$guardOpenMenu(@Nullable net.minecraft.world.MenuProvider menu,
            CallbackInfoReturnable<java.util.OptionalInt> cir) {
        if (menu != null && !RoleBehaviorEvents.CAN_OPEN_CONTAINER.invoker().allow((ServerPlayer) (Object) this, menu)) {
            cir.setReturnValue(java.util.OptionalInt.empty());
        }
    }

    @Inject(method = "stopSleepInBed", at = @At("HEAD"), cancellable = true)
    private void sre$guardWake(CallbackInfo ci) {
        if (RoleBehaviorEvents.PREVENT_WAKE.invoker().matches((ServerPlayer) (Object) this)) ci.cancel();
    }
}
