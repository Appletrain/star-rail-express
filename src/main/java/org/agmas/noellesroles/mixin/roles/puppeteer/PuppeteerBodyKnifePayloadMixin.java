// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.puppeteer;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(KnifeStabPayload.Receiver.class)
public class PuppeteerBodyKnifePayloadMixin {
    @Inject(method = "receive", at = @At("HEAD"), cancellable = true)
    private void handlePuppeteerBodyTarget(KnifeStabPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        if (!GameUtils.isPlayerAliveAndSurvival(player)) return;
        if (player.hasEffect(ModEffects.SAFE_TIME)
                || player.hasEffect(ModEffects.USED_BANED)
                || (player.hasEffect(ModEffects.TIME_STOP)
                    && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.serverLevel());
        if (game == null || !game.isRunning()) return;
        var knife = player.getMainHandItem();
        if (knife.getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem) return;
        if (knife.getItem() instanceof org.agmas.noellesroles.content.item.NinjaKnifeItem) return;
        if (!(knife.getItem() instanceof io.wifi.starrailexpress.content.item.KnifeItem) && !knife.is(TMMItems.KNIFE)) return;
        if (player.getCooldowns().isOnCooldown(knife.getItem()) || player.getCooldowns().isOnCooldown(TMMItems.KNIFE)) return;
        boolean durabilityKnife = KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                && KillerKnifeDurability.isMarkedKnife(knife);
        if (durabilityKnife && KillerKnifeDurability.isDepleted(knife)) {
            player.displayClientMessage(
                    Component.translatable("message.sre.knife.depleted").withStyle(ChatFormatting.DARK_RED), true);
            return;
        }
        var role = game.getRole(player);
        if (role == null || !role.onUseKnife(player)) return;
        if (player.serverLevel().getEntity(payload.target()) instanceof PuppeteerBodyEntity bodyEntity
                && !bodyEntity.isRemoved()) {
            if (bodyEntity.distanceTo(player) > 4.25 || !player.hasLineOfSight(bodyEntity)) return;
            bodyEntity.playerHurt(player, GameConstants.DeathReasons.PUPPETEER_KNIFE);
            bodyEntity.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
            if (durabilityKnife && KillerKnifeDurability.consumeOne(knife, player)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.knife.broken").withStyle(ChatFormatting.DARK_RED), true);
            }
            player.swing(InteractionHand.MAIN_HAND);
            if (!player.isCreative()
                    && !game.isRole(player, TMMRoles.LOOSE_END)
                    && !game.isRole(player, SpecialGameModeRoles.SUPER_LOOSE_END)) {
                int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600);
                int cooldown = baseCooldown;
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.getNullable(player.serverLevel());
                if (modifiers != null
                        && modifiers.isModifier(player.getUUID(), TraitorAndModifiers.DESPERATE_FAITH)
                        && TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.contains(player.getUUID())) {
                    cooldown = Math.max(1, cooldown / 2);
                }
                player.getCooldowns().addCooldown(TMMItems.KNIFE, cooldown);
                if (knife.getItem() == ModItems.THROWING_KNIFE) {
                    player.getCooldowns().addCooldown(ModItems.THROWING_KNIFE, baseCooldown);
                } else if (knife.getItem() == ModItems.STALKER_KNIFE || knife.getItem() == ModItems.STALKER_KNIFE_OFFHAND) {
                    StalkerPlayerComponent stalkerComp = StalkerPlayerComponent.KEY.getNullable(player);
                    boolean isThirdPhase = game.isRole(player, ModRoles.STALKER)
                            && stalkerComp != null && stalkerComp.phase == 3;
                    player.getCooldowns().addCooldown(knife.getItem(),
                            isThirdPhase ? baseCooldown : Math.max(1, baseCooldown - 200));
                }
            }
            ci.cancel();
        }
    }
}
