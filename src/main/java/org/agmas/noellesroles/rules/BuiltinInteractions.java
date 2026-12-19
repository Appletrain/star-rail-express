// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.rules;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks.Interaction;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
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
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

final class BuiltinInteractions {
    private BuiltinInteractions() {}

    private interface ServerAttack extends Interaction {
        @Override boolean serverAttack(ServerPlayer player, Entity target);
    }
    private interface Attack extends Interaction {
        @Override boolean attack(Player player, Entity target);
    }

    static Map<ResourceLocation, Interaction> handlers() {
        return Map.of(
                ModRoles.STALKER.identifier(), (ServerAttack) BuiltinInteractions::stalker,
                ModRoles.MA_CHEN_XU.identifier(), (ServerAttack) BuiltinInteractions::machenxu,
                ModRoles.RAVEN.identifier(), (ServerAttack) BuiltinInteractions::raven,
                ModRoles.MAGICIAN.identifier(), (Attack) BuiltinInteractions::magician,
                ModRoles.AWESOME_BINGLUS.identifier(), new NoteInteractions(),
                ModRoles.PHOTOGRAPHER.identifier(), new PhotoInteractions(),
                ModRoles.JESTER.identifier(), new Interaction() {
                    @Override public boolean blockPickup(Player player) { return !player.isCreative(); }
                },
                ModRoles.PAINTER.identifier(), new Interaction() {
                    @Override public void pickedUp(Player player, ItemEntity itemEntity) {
                        if (!(player instanceof ServerPlayer) || !GameUtils.isPlayerAliveAndSurvival(player)) return;
                        if (!SREGameWorldComponent.KEY.get(player.level()).isRunning()) return;
                        ItemStack itemStack = itemEntity.getItem();
                        if (itemStack.isEmpty()) return;
                        var painter = ModComponents.PAINTER.getNullable(player);
                        if (painter != null) {
                            painter.onItemPickup(BuiltInRegistries.ITEM.getKey(itemStack.getItem()).toString());
                        }
                    }
                });
    }

    private static boolean magician(Player player, Entity target) {
        if (player.getMainHandItem().is(ModItems.FAKE_BAT) &&
                target instanceof Player) {
            if (player.getCooldowns().isOnCooldown(ModItems.FAKE_BAT)) {
                return true;
            }
            player.getCooldowns().addCooldown(ModItems.FAKE_BAT, 20);
            Player targetPlayer = (Player) target;
            double knockbackStrength = 0.3;
            double dx = targetPlayer.getX() - player.getX();
            double dy = targetPlayer.getY() - player.getY();
            double dz = targetPlayer.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 0) {
                dx /= distance;
                dy /= distance;
                dz /= distance;
                targetPlayer.setDeltaMovement(targetPlayer.getDeltaMovement().x() + dx * knockbackStrength,
                        targetPlayer.getDeltaMovement().y() + dy * knockbackStrength + 0.2,
                        targetPlayer.getDeltaMovement().z() + dz * knockbackStrength
                );
                targetPlayer.hurtMarked = true;
            }
            return true;
        }
        return false;
    }

    private static boolean stalker(ServerPlayer attacker, Entity target) {
        if (SRE.isLobby)
            return false;
        if (!(target instanceof Player targetPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning())
            return false;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(attacker))
            return false;
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED))
            return false;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(targetPlayer))
            return false;
        StalkerPlayerComponent stalkerComp = ModComponents.STALKER.getNullable(attacker);
        if (stalkerComp == null || !stalkerComp.isActiveStalker())
            return false;
        if (stalkerComp.phase < 2)
            return false;
        ItemStack mainHand = attacker.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(mainHand.getItem() instanceof StalkerKnifeItem))
            return false;
        if (stalkerComp.phase == 3 && stalkerComp.dashModeActive) {
            return true;
        }
        if (attacker.getCooldowns().isOnCooldown(mainHand.getItem())) {
            return true;
        }
        StalkerKnifeItem.performDashOnHit(attacker.level(), attacker, targetPlayer);
        GameUtils.killPlayer(targetPlayer, true, attacker, GameConstants.DeathReasons.KNIFE);
        attacker.getCooldowns().addCooldown(mainHand.getItem(), GameConstants.ITEM_COOLDOWNS.get(TMMItems.KNIFE) / 3);
        attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 127, false, false, false));
        attacker.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 10, 127, false, false, false));
        return true;
    }

    private static boolean machenxu(ServerPlayer attacker, Entity target) {
        if (SRE.isLobby)
            return false;
        if (!(target instanceof Player targetPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning())
            return false;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(attacker))
            return false;
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED))
            return false;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(targetPlayer))
            return false;
        var mcxpc = MaChenXuPlayerComponent.KEY.getNullable(attacker);
        if (mcxpc == null) return false;
        if (mcxpc.otherworldActive) {
            if (mcxpc.markPlayer(targetPlayer)) { return true; }
        } else {
            if (mcxpc.soulDevour(targetPlayer)) { return true; }
        }
        return false;
    }

    private static boolean raven(ServerPlayer attacker, Entity target) {
        if (SRE.isLobby) { return false; }
        if (attacker.isSpectator() || attacker.isCreative()) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(attacker.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(attacker)) { return false; }
        RavenPlayerComponent raven = ModComponents.RAVEN.getNullable(attacker);
        if (raven == null || !raven.isHunting()) { return false; }
        if (attacker.hasEffect(ModEffects.SAFE_TIME) || attacker.hasEffect(ModEffects.USED_BANED)
                || PelicanManager.isStashed(attacker)) {
            return true;
        }
        if (attacker.getMainHandItem().is(TMMItems.KNIFE)) {
            return true;
        }
        if (target instanceof PlayerBodyEntity || target instanceof PuppeteerBodyEntity) {
            return true;
        }
        if (target instanceof Player victim) {
            if (victim == attacker || !GameUtils.isPlayerAliveAndSurvival(victim)
                    || PelicanManager.isStashed(victim) || !raven.canKill(victim)) {
                return true;
            }
        }
        return false;
    }
}
