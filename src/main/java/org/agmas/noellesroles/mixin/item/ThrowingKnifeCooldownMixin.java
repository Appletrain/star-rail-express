// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static org.agmas.noellesroles.content.item.StalkerKnifeItem.performDashOnHit;
@Mixin(KnifeStabPayload.Receiver.class)
public class ThrowingKnifeCooldownMixin {
    @Inject(method = "receive", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemCooldowns;addCooldown(Lnet/minecraft/world/item/Item;I)V"))
    private void receive(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600);
        player.getCooldowns().addCooldown(ModItems.THROWING_KNIFE, baseCooldown);
        Item mainItem = player.getMainHandItem().getItem();
        if (mainItem == ModItems.STALKER_KNIFE_OFFHAND || mainItem == ModItems.STALKER_KNIFE) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
            StalkerPlayerComponent stalker = StalkerPlayerComponent.KEY.getNullable(player);
            boolean isThirdPhase = gameWorld != null && gameWorld.isRole(player, ModRoles.STALKER)
                    && stalker != null && stalker.phase == 3;
            int stalkerCooldown = isThirdPhase ? baseCooldown : Math.max(1, baseCooldown - 200);
            player.getCooldowns().addCooldown(mainItem, stalkerCooldown);
            player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 15, 0));
            ServerLevel serverLevel = player.serverLevel();
            performDashOnHit(serverLevel, player, serverLevel.getEntity(payload.target()));
        }
    }
}
