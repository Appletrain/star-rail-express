// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.killer.dream.DreamPlayerComponent;
public class DreamBoatItem extends Item implements AdventureUsable {
    public DreamBoatItem(Properties properties) { super(properties); }
    @Override public InteractionResult useOn(UseOnContext context) {
        Level world = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) { return InteractionResult.PASS; }
        if (player.getCooldowns().isOnCooldown(this)) { return InteractionResult.FAIL; }
        if (world.isClientSide) { return InteractionResult.SUCCESS; }
        if (!(player instanceof ServerPlayer sp)) { return InteractionResult.PASS; }
        BlockPos placePos = context.getClickedPos().relative(context.getClickedFace());
        Vec3 pos = DreamPlayerComponent.isVariant(sp) ? Vec3.atCenterOf(placePos) : Vec3.atBottomCenterOf(placePos);
        if (!DreamPlayerComponent.KEY.get(sp).placeBoat(sp, pos)) { return InteractionResult.FAIL; }
        player.getCooldowns().addCooldown(this, NoellesRolesConfig.HANDLER.instance().dreamBoatCooldownSeconds * 20);
        return InteractionResult.SUCCESS;
    }
}
