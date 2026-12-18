// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.amnesiac;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
public class RoleSelectionHandler {
    private static void clearAllKnives(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(TMMItems.KNIFE)) {
                player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }
    public static void init() {
        UseEntityCallback.EVENT.register(((player, level, interactionHand, entity, entityHitResult) -> {
            if (interactionHand != InteractionHand.MAIN_HAND) { return InteractionResult.PASS; }
            if (!(level instanceof ServerLevel serverLevel)) { return InteractionResult.PASS; }
            if (!(player instanceof ServerPlayer interacting)) { return InteractionResult.PASS; }
            if (!GameUtils.isPlayerAliveAndSurvival(interacting)) { return InteractionResult.PASS; }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(serverLevel);
            if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                    || !gameWorldComponent.isRole(interacting, SERoles.AMNESIAC)) {
                return InteractionResult.PASS;
            }
            if (!(entity instanceof PlayerBodyEntity victim)) { return InteractionResult.PASS; }
            PlayerBodyEntityComponent bodyComponent = PlayerBodyEntityComponent.KEY.getNullable(victim);
            if (bodyComponent == null || bodyComponent.isFakeBody) {
                player.displayClientMessage(Component.translatable("message.stupid_express.amnesiac.cannot_interact_fake_body")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (!gameWorldComponent.isSkillAvailable) {
                player.displayClientMessage(Component.translatable("message.stupid_express.generic.skill_not_available"), true);
                return InteractionResult.PASS;
            }
            var roleRes = bodyComponent.playerRole;
            if (roleRes == null) { return InteractionResult.PASS; }
            SRERole role = TMMRoles.ROLES.get(roleRes);
            if (role == null) { return InteractionResult.PASS; }
            if (!role.canBeRandomed()) {
                player.displayClientMessage(Component.translatable("msg.amnesiac.change_role.failed_not_support")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (role.identifier().equals(ModRoles.MA_CHEN_XU.identifier())) {
                player.displayClientMessage(Component.translatable("msg.amnesiac.change_role.failed_not_support")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (role.identifier().equals(TMMRoles.LOOSE_END.identifier())) {
                player.displayClientMessage(Component.translatable("msg.amnesiac.change_role.failed_not_support")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (role.identifier().equals(SERoles.INITIATE.identifier())) {
                player.displayClientMessage(Component.translatable("msg.amnesiac.change_role.failed_not_support")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (role.identifier().equals(org.agmas.noellesroles.role.TraitorAndModifiers.TRAITOR.identifier())) {
                player.displayClientMessage(Component.translatable("msg.amnesiac.change_role.failed_not_support")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (role.identifier().equals(SERoles.AMNESIAC.identifier())) {
                player.displayClientMessage(Component.translatable("msg.amnesiac.change_role.failed_not_support")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            clearAllKnives(interacting);
            SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(interacting);
            StupidRoleUtils.changeRole(interacting, role);
            interacting.level().playSound(null, interacting.blockPosition(),
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.MASTER, 2.0F, 1.0F);
            if (playerShopComponent.balance < 200) {
                playerShopComponent.replaceBalance(200, LedgerCategory.MODIFIER_EFFECT);
            }
            StupidRoleUtils.sendWelcomeAnnouncement(interacting);
            return InteractionResult.CONSUME;
        }));
    }
}
