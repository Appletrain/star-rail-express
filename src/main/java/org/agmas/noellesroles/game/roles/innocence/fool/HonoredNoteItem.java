// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerNoteComponent;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.entity.NoteLineCodec;
import io.wifi.starrailexpress.content.item.NoteItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public class HonoredNoteItem extends NoteItem {
    public HonoredNoteItem(Properties settings) { super(settings); }
    @Override public InteractionResult useOn(@NotNull UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) return InteractionResult.PASS;
        Level world = context.getLevel();
        if (!world.isClientSide) {
            ServerLevel serverWorld = (ServerLevel) world;
            SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
            if (!gameComponent.isRole(player, ModRoles.THE_FOOL)) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.fool.not_fool").withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            SREPlayerNoteComponent component = SREPlayerNoteComponent.KEY.get(player);
            component.setNote(
                    NoteLineCodec.translatableLine("item.noellesroles.honored_note.line1"),
                    NoteLineCodec.translatableLine("item.noellesroles.honored_note.line2"),
                    NoteLineCodec.translatableLine("item.noellesroles.honored_note.line3"),
                    NoteLineCodec.translatableLine("item.noellesroles.honored_note.line4")
            );
        }
        return super.useOn(context);
    }
    @Override protected NoteEntity createNoteEntity(Level world) {
        HonoredNoteEntity honoredNoteEntity = new HonoredNoteEntity(world);
        honoredNoteEntity.setGlowingTag(true);
        return honoredNoteEntity;
    }
    public static class HonoredNoteEntity extends NoteEntity {
        public HonoredNoteEntity(Level world) { super(io.wifi.starrailexpress.index.TMMEntities.NOTE, world); }
        @Override public boolean isPushable() { return false; }
        @Override public boolean isInvulnerable() { return true; }
        @Override public boolean fireImmune() { return true; }
    }
}
