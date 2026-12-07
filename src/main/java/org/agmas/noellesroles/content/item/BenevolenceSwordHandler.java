// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
public class BenevolenceSwordHandler {
    private static final float SAN_DRAIN_RATIO = 0.2f;
    public static void register() { AttackEntityCallback.EVENT.register(BenevolenceSwordHandler::onEntityDamaged); }
    private static InteractionResult onEntityDamaged(Player attacker, Level level, InteractionHand hand, Entity entity,
            EntityHitResult hitResult) {
        if (level.isClientSide || attacker == null) return InteractionResult.PASS;
        if (!(entity instanceof Player victim) || victim == attacker) return InteractionResult.PASS;
        if (!GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(victim)) return InteractionResult.PASS;
        if (attacker.hasEffect(ModEffects.SAFE_TIME)
                || attacker.hasEffect(ModEffects.USED_BANED)
                || (attacker.hasEffect(ModEffects.TIME_STOP)
                        && !TimeStopEffect.canMovePlayers.contains(attacker.getUUID()))
                || victim.hasEffect(ModEffects.SAFE_TIME)) {
            return InteractionResult.PASS;
        }
        ItemStack main = attacker.getItemInHand(hand);
        if (!main.is(ModItems.BENEVOLENCE_SWORD)) return InteractionResult.PASS;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.getNullable(level);
        if (game == null || !game.isRunning()) return InteractionResult.PASS;
        victim.hurt(attacker.damageSources().playerAttack(attacker), 1.0F);
        SRERole victimRole = game.getRole(victim);
        if (victimRole == null || victimRole.getMoodType() != SRERole.MoodType.FAKE) {
            SREPlayerMoodComponent victimMood = SREPlayerMoodComponent.KEY.getNullable(victim);
            if (victimMood != null) {
                float currentMood = victimMood.getMood();
                victimMood.setMood(currentMood - SAN_DRAIN_RATIO);
            }
        }
        if (!attacker.isCreative()) {
            final InteractionHand usedHand = hand;
            main.hurtAndBreak(1, attacker, usedHand == InteractionHand.MAIN_HAND ?
                            net.minecraft.world.entity.EquipmentSlot.MAINHAND :
                            net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        }
        return InteractionResult.SUCCESS;
    }
}
