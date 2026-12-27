// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
public class ProblemSetItem extends Item {
    public static Runnable openScreenCallback = null;
    public ProblemSetItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand){
        ItemStack stack = user.getItemInHand(hand);
        if (!GameUtils.isPlayerAliveAndSurvival(user)) { return InteractionResultHolder.fail(stack); }
        if (user instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            org.agmas.noellesroles.packet.MinigameSessions.open(serverPlayer, org.agmas.noellesroles.packet.MinigameChallenge.Kind.EXAM, net.minecraft.core.BlockPos.ZERO, null, 1);
        }
        return InteractionResultHolder.success(stack);
    }
}
