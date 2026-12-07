// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.register;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.killer.dio.DIOPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class RiceEventRegister {
    public static void registerPuppeteerBodyCollect() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide())
                return net.minecraft.world.InteractionResult.PASS;
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                return net.minecraft.world.InteractionResult.PASS;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
            if (gameWorld.isRole(player, ModRoles.CANDLE_BEARER)) {
                ItemStack held = player.getItemInHand(hand);
                if (held.is(Items.CANDLE)) {
                    var candleBearer = org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent.KEY.get(player);
                    if (entity instanceof Player targetPlayer) {
                        if (candleBearer.candleLivingPlayer(targetPlayer)) {
                            return net.minecraft.world.InteractionResult.SUCCESS;
                        }
                        return net.minecraft.world.InteractionResult.PASS;
                    }
                    if (entity instanceof PlayerBodyEntity targetBody) {
                        if (candleBearer.candleCorpse(targetBody)) { return net.minecraft.world.InteractionResult.SUCCESS; }
                        return net.minecraft.world.InteractionResult.PASS;
                    }
                }
            }
            if (!(entity instanceof PlayerBodyEntity body))
                return net.minecraft.world.InteractionResult.PASS;
            if (org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(body))
                return net.minecraft.world.InteractionResult.PASS;
            if (gameWorld.isRole(player, ModRoles.DIO)) {
                DIOPlayerComponent dioPlayerComponent = DIOPlayerComponent.KEY.get(player);
                boolean success = dioPlayerComponent.feedOnCorpse(body);
                if (success) {
                    dioPlayerComponent.sync();
                    if (dioPlayerComponent.isFinalCarnivalActive) {
                        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                        dioPlayerComponent.extendTempLife();
                    }
                }
            }
            if (!gameWorld.isRole(player, ModRoles.PUPPETEER))
                return net.minecraft.world.InteractionResult.PASS;
            PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.get(player);
            if (!puppeteerComp.canCollectBody())
                return net.minecraft.world.InteractionResult.PASS;
            java.util.UUID bodyOwnerUuid = body.getPlayerUuid();
            int totalPlayers = 1;
            if (world instanceof net.minecraft.server.level.ServerLevel serverWorld) {
                totalPlayers = serverWorld.players().size();
            }
            if (puppeteerComp.collectBody(bodyOwnerUuid, totalPlayers)) {
                body.discard();
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
    }
}
