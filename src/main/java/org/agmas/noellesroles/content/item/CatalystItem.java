// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
public class CatalystItem extends Item {
    public CatalystItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
        ItemStack itemStack = player.getItemInHand(usedHand);
        if (!level.isClientSide) {
            if (player.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(itemStack); }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(level);
            for (Player target : level.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(target)) {
                    var targetRole = gameWorldComponent.getRole(target);
                    boolean isKillerSide = targetRole != null && (targetRole.isKillerTeam() || targetRole.isKiller());
                    SREPlayerPoisonComponent poisonComponent = SREPlayerPoisonComponent.KEY.get(target);
                    if (poisonComponent.poisonTicks > 0) {
                        if (!isKillerSide) {
                            if (poisonComponent.fakePoison) { poisonComponent.fakePoison = false; }
                            poisonComponent.setPoisonTicks(1, player.getUUID());
                        } else {
                            poisonComponent.init();
                            poisonComponent.sync();
                        }
                    }
                    InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.get(target);
                    if (infectedComponent.infectedTicks > 0) {
                        if (!isKillerSide) {
                            infectedComponent.infectedTicks = 1;
                            if (targetRole == null || !targetRole.isKillerTeam()) {
                                GameUtils.killPlayer(target, true, player, InfectedPlayerComponent.INFECTION_DEATH_REASON);
                            }
                        } else { infectedComponent.cure(); }
                    }
                }
            }
            if (!player.isCreative()) {
                itemStack.shrink(1);
                player.getCooldowns().addCooldown(ModItems.CATALYST, GameConstants.getInTicks(1, 15));
            }
            return InteractionResultHolder.success(itemStack);
        }
        return InteractionResultHolder.consume(itemStack);
    }
}
