// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.vigilante.guard;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class GuardPlayerHandler {
    public static void register() { RoleSkill.registerLegacy(ModRoles.GUARD, GuardPlayerHandler::tryUseSkill); }
    public static void useSkill(RoleSkillContext context) { tryUseSkill(context); }
    private static boolean tryUseSkill(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || player.level().isClientSide) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.GUARD) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        ItemStack off = player.getOffhandItem();
        if (off != null && !off.isEmpty() && off.is(ModItems.RIOT_SHIELD)) {
            ItemStack copy = off.copy();
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            RoleUtils.giveOrDropItem(player, copy);
            player.containerMenu.broadcastChanges();
            return true;
        }
        ItemStack main = player.getMainHandItem();
        if (main != null && !main.isEmpty() && main.is(ModItems.RIOT_SHIELD)) {
            ItemStack previousOff = (off == null || off.isEmpty()) ? ItemStack.EMPTY : off.copy();
            if (main.getCount() == 1) {
                player.setItemInHand(InteractionHand.MAIN_HAND, previousOff);
                player.setItemInHand(InteractionHand.OFF_HAND, main.copy());
            } else {
                ItemStack one = main.copy();
                one.setCount(1);
                main.shrink(1);
                player.setItemInHand(InteractionHand.OFF_HAND, one);
                if (!previousOff.isEmpty()) {
                    RoleUtils.giveOrDropItem(player, previousOff);
                }
            }
            player.containerMenu.broadcastChanges();
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s != null && !s.isEmpty() && s.is(ModItems.RIOT_SHIELD)) {
                ItemStack previousOff = (off == null || off.isEmpty()) ? ItemStack.EMPTY : off.copy();
                ItemStack one = s.copy();
                one.setCount(1);
                s.shrink(1);
                if (s.isEmpty()) player.getInventory().setItem(i, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, one);
                if (!previousOff.isEmpty()) {
                    RoleUtils.giveOrDropItem(player, previousOff);
                }
                player.containerMenu.broadcastChanges();
                return true;
            }
        }
        return false;
    }
}
