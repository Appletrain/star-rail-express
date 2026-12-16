// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.arsonist;
import io.wifi.starrailexpress.api.RolePassive;
import pro.fazeclan.river.stupid_express.StupidExpress;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
public class OilDousingHandler {
    public static void init() {
        RolePassive.register(SERoles.ARSONIST, RolePassive.passive(StupidExpress.id("doused_progress"),
                "hud.stupid_express.arsonist.ignition_ready", 10, DousedPlayerComponent::refreshHud));
        UseEntityCallback.EVENT.register(((player, level, interactionHand, entity, entityHitResult) -> {
            if (!(level instanceof ServerLevel serverLevel)) { return InteractionResult.PASS; }
            if (!(player instanceof ServerPlayer interacting)) { return InteractionResult.PASS; }
            if (!GameUtils.isPlayerAliveAndSurvival(interacting)) { return InteractionResult.PASS; }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(serverLevel);
            if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                    || !gameWorldComponent.isRole(interacting, SERoles.ARSONIST)) {
                return InteractionResult.PASS;
            }
            if (!(entity instanceof ServerPlayer victim) || victim == interacting
                    || victim.level() != serverLevel || !GameUtils.isPlayerAliveAndSurvival(victim)) {
                return InteractionResult.PASS;
            }
            var item = interacting.getItemInHand(interactionHand);
            if (!item.is(SEItems.JERRY_CAN)) { return InteractionResult.PASS; }
            if (interacting.getCooldowns().isOnCooldown(item.getItem())) { return InteractionResult.PASS; }
            if (!gameWorldComponent.isSkillAvailable) {
                interacting.displayClientMessage(
                        Component.translatable("message.stupid_express.generic.skill_not_available").withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.PASS;
            }
            DousedPlayerComponent doused = DousedPlayerComponent.KEY.getNullable(victim);
            if (doused == null) { return InteractionResult.PASS; }
            boolean wasDoused = doused.getDoused();
            if (wasDoused) { return InteractionResult.PASS; }
            doused.setDoused(true);
            var alivePlayers = serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival);
            int playerCount = alivePlayers.size();
            var counts = DousedPlayerComponent.KEY.get(interacting);
            counts.refreshCounts(alivePlayers);
            double cd = playerCount > 15 ? 20.0 : 45.0 - (5.0 / 3.0) * (double) playerCount;
            interacting.getCooldowns().addCooldown(item.getItem(), (int) (cd * 20));
            if (counts.dousedCount >= counts.requiredCount) {
                interacting.getCooldowns().addCooldown(SEItems.LIGHTER, (int) (cd * 20));
            }
            interacting.playNotifySound(SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0f, 1.0f);
            return InteractionResult.CONSUME;
        }));
    }
}
