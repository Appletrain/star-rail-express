// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.stalker;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class RoleServerPlayerMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void onStalkerKnifeAttack(Entity target, CallbackInfo ci) {
        if (SRE.isLobby)
            return;
        ServerPlayer attacker = (ServerPlayer) (Object) this;
        if (io.wifi.starrailexpress.game.ProductionBalance.stalkerAttack(attacker, target)) {
            ci.cancel();
            return;
        }
        if (!(target instanceof Player targetPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(attacker, ModRoles.STALKER))
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(attacker))
            return;
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED))
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(targetPlayer))
            return;
        StalkerPlayerComponent stalkerComp = ModComponents.STALKER.getNullable(attacker);
        if (stalkerComp == null || !stalkerComp.isActiveStalker())
            return;
        if (stalkerComp.phase < 2)
            return;
        ItemStack mainHand = attacker.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(mainHand.getItem() instanceof StalkerKnifeItem))
            return;
        if (stalkerComp.phase == 3 && stalkerComp.dashModeActive) {
            ci.cancel();
            return;
        }
        if (attacker.getCooldowns().isOnCooldown(mainHand.getItem())) {
            ci.cancel();
            return;
        }
        StalkerKnifeItem.performDashOnHit(attacker.level(), attacker, targetPlayer);
        GameUtils.killPlayer(targetPlayer, true, attacker, GameConstants.DeathReasons.KNIFE);
        attacker.getCooldowns().addCooldown(mainHand.getItem(), GameConstants.ITEM_COOLDOWNS.get(TMMItems.KNIFE) / 3);
        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 127, false, false, false));
        attacker.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 10, 127, false, false, false));
        ci.cancel();
    }
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void onMaChenXuKnifeAttack(Entity target, CallbackInfo ci) {
        if (SRE.isLobby)
            return;
        ServerPlayer attacker = (ServerPlayer) (Object) this;
        if (!(target instanceof Player targetPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(attacker, ModRoles.MA_CHEN_XU))
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(attacker))
            return;
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED))
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(targetPlayer))
            return;
        var mcxpc = MaChenXuPlayerComponent.KEY.get(attacker);
        if (mcxpc.otherworldActive) {
            if (mcxpc.markPlayer(targetPlayer)) { ci.cancel(); }
        } else {
            if (mcxpc.soulDevour(targetPlayer)) { ci.cancel(); }
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void noellesroles$cancelRavenKnifeAttack(Entity target, CallbackInfo ci) {
        if (SRE.isLobby) { return; }
        ServerPlayer attacker = (ServerPlayer) (Object) this;
        if (attacker.isSpectator() || attacker.isCreative()) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(attacker)) { return; }
        if (!gameWorld.isRole(attacker, ModRoles.RAVEN)) { return; }
        RavenPlayerComponent raven = ModComponents.RAVEN.getNullable(attacker);
        if (raven == null || !raven.isHunting()) { return; }
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED)
                || PelicanManager.isStashed(attacker)) {
            ci.cancel();
            return;
        }
        if (attacker.getMainHandItem().is(TMMItems.KNIFE)) {
            ci.cancel();
            return;
        }
        if (target instanceof PlayerBodyEntity || target instanceof PuppeteerBodyEntity) {
            ci.cancel();
            return;
        }
        if (target instanceof Player victim) {
            if (victim == attacker || !GameUtils.isPlayerAliveAndSurvival(victim)
                    || PelicanManager.isStashed(victim) || !raven.canKill(victim)) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void onCannotKnifeAttack(Entity target, CallbackInfo ci) {
        ServerPlayer attacker = (ServerPlayer) (Object) this;
        if (!(target instanceof Player targetPlayer)) return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(targetPlayer)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        SRERole role = gameWorld.getRole(attacker);
        if (role == null || !role.cannotKnifeLeftClick()) return;
        ItemStack mainHand = attacker.getItemInHand(InteractionHand.MAIN_HAND);
        if (mainHand.is(TMMItems.KNIFE)) { ci.cancel(); }
    }
}
