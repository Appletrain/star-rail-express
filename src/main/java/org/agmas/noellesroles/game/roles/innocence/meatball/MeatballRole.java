// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.meatball;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.ExtraEffectRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
public class MeatballRole extends ExtraEffectRole {
    public MeatballRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
                        SRERole.MoodType moodType, int maxSprintTime, boolean hideOnScoreboard) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, hideOnScoreboard);
    }
    @Override public void onFinishQuest(Player player, String quest) {
        if (player == null || player.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.MEATBALL)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        MeatballPlayerComponent component = ModComponents.MEATBALL.getNullable(player);
        if (component != null) {
            component.addBounty();
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                    Component.translatable("message.noellesroles.meatball.bounty_increased", component.getBounty())
                        .withStyle(ChatFormatting.GOLD), true
                );
            }
        }
    }
    @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                                  ResourceLocation deathReason, boolean forceDeath) {
        if (victim == null || victim.level().isClientSide()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(victim, ModRoles.MEATBALL)) { return; }
        MeatballPlayerComponent meatballComponent = ModComponents.MEATBALL.getNullable(victim);
        if (meatballComponent == null) { return; }
        int bounty = meatballComponent.collectBounty();
        if (killer != null && !killer.equals(victim) && !gameWorld.isInnocent(killer) && bounty > 0) {
            SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(killer);
            if (shopComponent != null) {
                shopComponent.award(bounty, LedgerCategory.KILL_BOUNTY);
                if (killer instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.meatball.killer_reward", bounty)
                            .withStyle(ChatFormatting.GOLD), true
                    );
                }
            }
        }
    }
}
