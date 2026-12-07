// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
@Environment(EnvType.CLIENT)
public interface AllowItemShowInHand {
    Event<AllowItemShowInHand> EVENT = createArrayBacked(AllowItemShowInHand.class,
            listeners -> (player, itemStack, mainHand) -> {
                for (AllowItemShowInHand listener : listeners) {
                    var a = listener.allowShowInHand(player, itemStack, mainHand);
                    if (a != null) { return a; }
                }
                return null;
            });
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    ItemStack allowShowInHand(Player player, ItemStack itemStack, boolean mainHand);
}
