// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.rules;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks.Interaction;
import io.wifi.starrailexpress.cca.SREPlayerNoteComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.index.TMMEntities;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.role.ModRoles;

final class NoteInteractions implements Interaction {
    @Override public InteractionResult useNote(Player actor, LivingEntity target, ItemStack stack) {
        if (!(actor instanceof ServerPlayer player)) return InteractionResult.PASS;
        var wallet = SREPlayerShopComponent.KEY.get(player);
        if (wallet.balance < 50) {
            player.displayClientMessage(Component.translatable("message.note.not_enough_money", 50)
                    .withColor(Mth.hsvToRgb(0, 1, 0.6f)), true);
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        var component = SREPlayerNoteComponent.KEY.get(player);
        if (!component.written) {
            player.displayClientMessage(Component.translatable("message.note.write_sth")
                    .withColor(Mth.hsvToRgb(0, 1, 0.6f)), true);
            return InteractionResult.PASS;
        }
        var note = TMMEntities.NOTE.create(player.level());
        if (note == null) return InteractionResult.PASS;
        wallet.award(-50, LedgerCategory.MODIFIER_EFFECT);
        note.setAttached(ModRoles.ENTITY_NOTE_MAKER, target.getUUID().toString());
        note.setYRot(target.getYHeadRot());
        note.setPos(target.getX(), target.getY() + 1, target.getZ());
        note.setDirection(Direction.EAST);
        note.setLines(component.text);
        player.displayClientMessage(Component.translatable("message.note.put_back", target.getName())
                .withColor(Mth.hsvToRgb(0, 1, 0.6f)), true);
        player.level().addFreshEntity(note);
        if (!player.isCreative()) {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(stack.getItem()));
            }
            stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}
