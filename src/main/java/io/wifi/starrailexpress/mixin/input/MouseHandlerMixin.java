// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.input;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.original.SniperShootPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    public void TMM$turnPlayer(double d, CallbackInfo ci) {
        if (SecurityMonitorBlock.isInSecurityMode()) { ci.cancel(); }
    }
    @Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
    public void TMM$onMove(long window, double x, double y, CallbackInfo ci) {
        if (SecurityMonitorBlock.isInSecurityMode()) {
            double yOffset = y;
            SecurityMonitorBlock.onPlayerRotated(yOffset);
            ci.cancel();
        }
    }
    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    public void TMM$onPress(long window, int button, int action, int mods, CallbackInfo ci) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && action == GLFW.GLFW_PRESS) {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null) { return; }
            if (client.screen != null) { return; }
            LocalPlayer player = client.player;
            ItemStack mainHandStack = player.getMainHandItem();
            if (!mainHandStack.is(TMMItems.SNIPER_RIFLE)) { return; }
            boolean isShiftKeyDown = player.isShiftKeyDown();
            if (player.getCooldowns().isOnCooldown(TMMItems.SNIPER_RIFLE)) { return; }
            if (isShiftKeyDown) {
                if (SniperRifleItem.hasScopeAttached(mainHandStack)) {
                    ClientPlayNetworking.send(new SniperShootPayload(SniperShootPayload.Action.UNINSTALL_SCOPE, player.getId()));
                    player.getCooldowns().addCooldown(TMMItems.SNIPER_RIFLE, 20);
                    ci.cancel();
                } else {
                    boolean hasScope = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        if (player.getInventory().getItem(i).is(TMMItems.SCOPE)) {
                            hasScope = true;
                            break;
                        }
                    }
                    if (hasScope) {
                        ClientPlayNetworking.send(new SniperShootPayload(SniperShootPayload.Action.INSTALL_SCOPE, player.getId()));
                        player.getCooldowns().addCooldown(TMMItems.SNIPER_RIFLE, 20);
                        ci.cancel();
                    }
                }
            } else {
                SniperRifleItem.tryShootFromKeybind(player);
                ci.cancel();
            }
        }
    }
}
