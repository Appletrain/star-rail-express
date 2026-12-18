// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.necromancer;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
import java.util.UUID;
import static io.wifi.starrailexpress.compat.TrainVoicePlugin.SERVER_API;
public class RevivalSelectionHandler {
    private static boolean registered = false;
    public static void removeVoice(@NotNull UUID player) {
        if (SERVER_API == null) { return; }
        VoicechatConnection connection = SERVER_API.getConnectionOf(player);
        if (connection != null) { connection.setGroup(null); }
    }
    public static void init() {
        if (registered) { return; }
        registered = true;
        UseEntityCallback.EVENT.register((player, level, interactionHand, entity, entityHitResult) ->
                handleRevive(player, level, interactionHand, entity, BounsRoles.CAT_NECROMANCER, BounsRoles.CAT_KILLER,
                        120 * 20, true));
        UseEntityCallback.EVENT.register((player, level, interactionHand, entity, entityHitResult) ->
                handleRevive(player, level, interactionHand, entity, SERoles.NECROMANCER, TMMRoles.KILLER,
                        3 * 60 * 20, false));
    }

    private static InteractionResult handleRevive(Player player, Level level, InteractionHand hand, Entity entity,
            SRERole requiredRole, SRERole selectedRole, int cooldownTicks, boolean startPsycho) {
        if (hand != InteractionHand.MAIN_HAND) { return InteractionResult.PASS; }
        if (!(level instanceof ServerLevel serverLevel)) { return InteractionResult.PASS; }
        if (!(player instanceof ServerPlayer interacting)) { return InteractionResult.PASS; }
        if (!GameUtils.isPlayerAliveAndSurvival(interacting)) { return InteractionResult.PASS; }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(serverLevel);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(interacting, requiredRole)) {
            return InteractionResult.PASS;
        }
        if (!(entity instanceof PlayerBodyEntity body)) { return InteractionResult.PASS; }
        PlayerBodyEntityComponent bodyComp = PlayerBodyEntityComponent.KEY.getNullable(body);
        if (bodyComp == null || bodyComp.isFakeBody) {
            interacting.displayClientMessage(Component.translatable("message.stupid_express.necromancer.cannot_revive_fake_body")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.PASS;
        }
        if (!gameWorldComponent.isSkillAvailable) {
            interacting.displayClientMessage(Component.translatable("message.stupid_express.generic.skill_not_available")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.PASS;
        }
        Player targetPlayer = serverLevel.getPlayerByUUID(body.getPlayerUuid());
        if (!(targetPlayer instanceof ServerPlayer) && serverLevel.getServer() != null) {
            targetPlayer = serverLevel.getServer().getPlayerList().getPlayer(body.getPlayerUuid());
        }
        if (!(targetPlayer instanceof ServerPlayer revived)) {
            return InteractionResult.PASS;
        }
        if (!GameUtils.isPlayerSpectator(revived)) { return InteractionResult.PASS; }
        NecromancerComponent nc = NecromancerComponent.KEY.getNullable(serverLevel);
        if (nc == null || nc.getAvailableRevives() < 1) { return InteractionResult.PASS; }
        SREAbilityPlayerComponent cooldown = SREAbilityPlayerComponent.KEY.getNullable(interacting);
        if (cooldown == null || cooldown.hasCooldown()) { return InteractionResult.PASS; }
        cooldown.setCooldown(cooldownTicks);
        nc.decreaseAvailableRevives();
        nc.markRevived(revived.getUUID());
        nc.sync();
        SRERole actualRevivedRole = selectedRole;
        if (requiredRole == SERoles.NECROMANCER
                && gameWorldComponent.getGameMode() == io.wifi.starrailexpress.api.SREGameModes.EVIL_WAR) {
            actualRevivedRole = io.wifi.starrailexpress.game.modes.SREEvilWarGameMode.pickRandomEvilWarKillerRole(serverLevel);
        }
        final SRERole announcedRole = actualRevivedRole;
        serverLevel.players().forEach(a -> {
            a.playNotifySound(SoundEvents.TOTEM_USE, revived.getSoundSource(), 1.2f, 1.5f);
            a.displayClientMessage(Component.translatable("hud.stupid_express.necromancer.revived_player",
                            RoleUtils.getRoleOrModifierNameWithColor(requiredRole),
                            RoleUtils.getRoleOrModifierNameWithColor(announcedRole))
                    .withStyle(ChatFormatting.DARK_RED), true);
        });
        revived.getInventory().clearContent();
        StupidRoleUtils.changeRole(revived, actualRevivedRole);
        GameUtils.revivePlayer(revived, body.getX(), body.getY(), body.getZ());
        removeVoice(revived.getUUID());
        body.remove(Entity.RemovalReason.DISCARDED);
        SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(revived);
        playerShopComponent.replaceBalance(200, LedgerCategory.MODIFIER_EFFECT);
        StupidRoleUtils.sendWelcomeAnnouncement(revived);
        if (startPsycho) {
            var psychoCCA = SREPlayerPsychoComponent.KEY.get(revived);
            psychoCCA.startPsycho();
            psychoCCA.setPsychoTicks((int) ((double) GameConstants.getPsychoTimer() * 1.1));
        }
        return InteractionResult.CONSUME;
    }
}
