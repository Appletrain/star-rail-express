// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;
public class AFKEventHandler {
    public static void register() {
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player != null) {
                SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
                if (afkComponent != null) {
                    afkComponent.updateActivity();
                    io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnItemUse(player, world, hand);
                }
            }
            return InteractionResultHolder.pass(ItemStack.EMPTY);
        });
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (player != null) {
                SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
                if (afkComponent != null) {
                    afkComponent.updateActivity();
                    return io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnUseBlock(player, world, hand, hitResult);
                }
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (player != null) {
                SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
                if (afkComponent != null) { afkComponent.updateActivity(); }
            }
            return InteractionResult.PASS;
        });
    }
}
