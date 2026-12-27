// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.locksmith_inspiration.LocksmithInspirationComponent;
import org.agmas.noellesroles.packet.OpenKeyForgeGuiS2CPacket;
public class KeyBlankItem extends Item {
    public KeyBlankItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!world.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (!player.isCreative() && !io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(world)
                    .isRole(player, org.agmas.noellesroles.role.ModRoles.LOCKSMITH)) return InteractionResultHolder.fail(stack);
            LocksmithInspirationComponent component = ModComponents.LOCKSMITH_INSPIRATION.get(serverPlayer);
            org.agmas.noellesroles.packet.MinigameSessions.open(serverPlayer, org.agmas.noellesroles.packet.MinigameChallenge.Kind.FORGE, net.minecraft.core.BlockPos.ZERO, null, 1);
            ServerPlayNetworking.send(serverPlayer, new OpenKeyForgeGuiS2CPacket(component.getInspirationPoints()));
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide());
    }
}
