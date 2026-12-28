// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.roles;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import io.wifi.starrailexpress.client.RoleClientAssets;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;

public final class RoleClientInput {
    private RoleClientInput() {}

    public static void update(LocalPlayer player, Input input, boolean sneaking, float sneakSpeed) {
        var client = Minecraft.getInstance();
        if (client.screen instanceof AbstractContainerScreen<?> container && client.isWindowActive()
                && !(container.getFocused() instanceof EditBox)) {
            var rule = RoleEquipment.movement(player);
            if (rule != null && rule.allowContainerWalk()) {
                var keys = client.options;
                long window = client.getWindow().getWindow();
                input.up = held(window, keys.keyUp);
                input.down = held(window, keys.keyDown);
                input.left = held(window, keys.keyLeft);
                input.right = held(window, keys.keyRight);
                float scale = sneaking ? sneakSpeed : 1;
                input.forwardImpulse = ((input.up ? 1 : 0) - (input.down ? 1 : 0)) * scale;
                input.leftImpulse = ((input.left ? 1 : 0) - (input.right ? 1 : 0)) * scale;
            }
        }
        for (var controller : RoleClientAssets.controllers()) controller.movement(input);
        if (RoleEquipment.inputFrozen(player) || RoleViewRules.get().frozen()) {
            input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
            input.leftImpulse = input.forwardImpulse = 0;
        } else {
            if (io.wifi.starrailexpress.contract.match.PlayerRuleEvents.LOCK_MOVEMENT_INPUT.invoker().test(player)) {
                input.up = input.down = input.left = input.right = false;
                input.leftImpulse = input.forwardImpulse = 0;
            }
            if (io.wifi.starrailexpress.contract.match.PlayerRuleEvents.LOCK_JUMP_INPUT.invoker().test(player)) {
                input.jumping = false;
            }
            if (io.wifi.starrailexpress.contract.match.PlayerRuleEvents.LOCK_SNEAK_INPUT.invoker().test(player)) {
                input.shiftKeyDown = false;
            }
        }
    }

    private static boolean held(long window, KeyMapping mapping) {
        var key = KeyBindingHelper.getBoundKeyOf(mapping);
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() != InputConstants.UNKNOWN.getValue()
                ? InputConstants.isKeyDown(window, key.getValue()) : mapping.isDown();
    }
}
