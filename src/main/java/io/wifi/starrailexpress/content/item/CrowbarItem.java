// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.DoorCustomOpenItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
public class CrowbarItem extends Item implements AdventureUsable, DoorCustomOpenItem {
    public CrowbarItem(Properties settings) { super(settings); }
    public static int getCooldownTicks(Player player) {
        int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.CROWBAR, 45 * 20);
        if (player == null) {
            return baseCooldown;
        }
        baseCooldown = ItemCooldownModifierApi.MODIFY_COOLDOWN.invoker().ticks(player, TMMItems.CROWBAR, baseCooldown);
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameWorldComponent != null) {
            if (gameWorldComponent.isRole(player, TMMRoles.LOOSE_END)) {
                return baseCooldown / 4;
            }
            if (gameWorldComponent.isRole(player, RedHouseRoles.FURANDORU)) {
                return baseCooldown / 6;
            }
        }
        return baseCooldown;
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        InteractionResult intercepted = BuiltinRoleModuleHooks.get().beforeCrowbarUse(context);
        if (intercepted != null) return intercepted;
        Level world = context.getLevel();
        BlockPos lowerPos = context.getClickedPos();
        BlockEntity entity = world.getBlockEntity(lowerPos);
        if (!(entity instanceof SmallDoorBlockEntity)) {
            lowerPos = lowerPos.below();
            entity = world.getBlockEntity(lowerPos);
            if (!(entity instanceof SmallDoorBlockEntity)) { return InteractionResult.PASS; }
        }
        BlockState state = world.getBlockState(lowerPos);
        Player player = context.getPlayer();
        if (entity instanceof SmallDoorBlockEntity door && !door.isBlasted() && player != null) {
            world.playSound(null, context.getClickedPos(), TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
            player.swing(InteractionHand.MAIN_HAND, true);
            if (!player.isCreative()) {
                if (SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                }
                player.getCooldowns().addCooldown(this, getCooldownTicks(player));
            }
            if (state.getBlock() instanceof SmallDoorBlock sb) {
                if (!sb.isOpen(state))
                    sb.open(state, world, door, lowerPos);
            }
            door.blast();
            if (!world.isClientSide && SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordDoorPry(player.getUUID(), context.getClickedPos());
            }
        }
        return super.useOn(context);
    }
}
