// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;
import io.wifi.starrailexpress.client.RoleClientAssets;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import io.wifi.starrailexpress.contract.client.RoleViewEvents;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import io.wifi.starrailexpress.contract.client.PlayerDimensionsAndRenderApi;
import net.minecraft.world.entity.player.Player;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(Minecraft.class)
public class MinecraftClientMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void sre$guardScreen(Screen screen, CallbackInfo ci) {
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.blockScreen(screen)) {
                ci.cancel();
                return;
            }
        }
        if (screen != null && RoleViewEvents.BLOCK_SCREEN.invoker().blocked(screen)) ci.cancel();
    }
    @Shadow
    @Nullable
    public LocalPlayer player;
    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    public boolean tmm$hasInstinctOutline(boolean original, @Local(argsOnly = true) Entity entity) {
        for (var controller : RoleClientAssets.controllers()) {
            var glow = controller.glow(entity);
            if (glow != null) return glow;
        }
        if (SRE.isLobby)
            return original;
        if (entity instanceof Player target && PlayerDimensionsAndRenderApi.GLOW_PLAYER.invoker().test(target)) return true;
        var color = com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()
                ? SREClient.getCachedInstinctHighlight(entity)
                : SREClient.getCachedInstinctHighlightReadOnly(entity);
        if (!color.isEmpty()) { return true; }
        return original;
    }
    @WrapWithCondition(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;itemUsed(Lnet/minecraft/world/InteractionHand;)V"))
    private boolean tmm$cancelRevolverUpdateAnimation(ItemInHandRenderer instance, InteractionHand hand) {
        if (SRE.isLobby)
            return true;
        return !Minecraft.getInstance().player.getItemInHand(hand).is(TMMItemTags.HELD_LIKE_GUNS_ITEMS);
    }
    @WrapOperation(method = "handleKeybinds", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Inventory;selected:I"))
    private void tmm$invalid(@NotNull Inventory instance, int value, Operation<Void> original) {
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(instance.player.level());
        if (gameComponent.gameStatus == SREGameWorldComponent.GameStatus.ACTIVE) {
            original.call(instance, value);
            return;
        }
        int oldSlot = instance.selected;
        SREPlayerPsychoComponent component = SREPlayerPsychoComponent.KEY.get(instance.player);
        if (component.getPsychoTicks() > 0) {
            Item psychoItem = TMMItems.BAT;
            SRERole role = SREClient.gameComponent.getRole(player);
            if (role != null) { psychoItem = role.getPsychoItem(); }
            if ((instance.getItem(oldSlot).is(psychoItem)) && (!instance.getItem(value).is(psychoItem)))
                return;
        }
        original.call(instance, value);
    }

    @Shadow private int rightClickDelay;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void sre$startAttack(CallbackInfoReturnable<Boolean> cir) {
        for (var controller : RoleClientAssets.controllers()) {
            var decision = controller.startAttack();
            if (decision != null) {
                cir.setReturnValue(decision);
                return;
            }
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void sre$continueAttack(boolean attacking, CallbackInfo ci) {
        if (!attacking) return;
        for (var controller : RoleClientAssets.controllers()) {
            if (controller.blockAttack()) {
                ci.cancel();
                return;
            }
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void sre$useItem(CallbackInfo ci) {
        for (var controller : RoleClientAssets.controllers()) {
            var delay = controller.useItemDelay();
            if (delay != null) rightClickDelay = Math.max(delay, 0);
            if (delay != null || controller.blockAttack()) {
                ci.cancel();
                return;
            }
        }
    }
}
