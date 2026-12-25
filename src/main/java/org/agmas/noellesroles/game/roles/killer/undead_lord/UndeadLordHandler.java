// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.undead_lord;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.ShouldGiveKillerBalance;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
public class UndeadLordHandler {
    private static final ResourceLocation UNDEAD_INFECTION_ID =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "undead_infection");
    private static boolean initialized = false;
    public static void init() {
        if (initialized) { return; }
        initialized = true;
        ShouldGiveKillerBalance.EVENT.register((victim, killer, deathReason) -> {
            if (UNDEAD_INFECTION_ID.equals(deathReason)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            UndeadLordPlayerComponent comp = UndeadLordPlayerComponent.KEY.getNullable(victim);
            if (comp != null) { comp.cleanupOnExit(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.UNDEAD_LORD)) {
                UndeadLordPlayerComponent comp = UndeadLordPlayerComponent.KEY.getNullable(player);
                if (comp != null) { comp.cleanupOnExit(); }
            }
        });
        ServerDisconnect.round((handler, server) -> {
            UndeadLordPlayerComponent comp = UndeadLordPlayerComponent.KEY.getNullable(handler.getPlayer());
            if (comp != null) { comp.cleanupOnExit(); }
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide() || hand != InteractionHand.MAIN_HAND) { return InteractionResult.PASS; }
            if (!(player instanceof ServerPlayer serverPlayer)) { return InteractionResult.PASS; }
            if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return InteractionResult.PASS; }
            if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                    || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                    || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
                return InteractionResult.PASS;
            }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(level);
            if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                    || !gameWorldComponent.isSkillAvailable
                    || !gameWorldComponent.isRole(serverPlayer, ModRoles.UNDEAD_LORD)) {
                return InteractionResult.PASS;
            }
            if (!(entity instanceof PlayerBodyEntity body)) { return InteractionResult.PASS; }
            if (PlayerBodyEntityComponent.KEY.get(body).isFakeBody) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.fake_body")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            UndeadLordPlayerComponent comp = UndeadLordPlayerComponent.KEY.getNullable(serverPlayer);
            if (comp == null) { return InteractionResult.PASS; }
            if (!comp.canRaiseFromCorpse()) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.max_reached",
                                comp.maxActiveUndead()).withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            SREAbilityPlayerComponent cooldown = SREAbilityPlayerComponent.KEY.get(serverPlayer);
            if (cooldown.hasCooldown()) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.cooldown",
                                cooldown.getCooldown() / 20).withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            ServerLevel serverLevel = (ServerLevel) level;
            boolean ok = comp.spawnUndeadAt(serverLevel, body.position(), body.getPlayerUuid(),
                    org.agmas.noellesroles.content.entity.UndeadEntity.DEFAULT_LIFETIME);
            if (!ok) { return InteractionResult.PASS; }
            cooldown.setCooldown(NoellesRolesConfig.HANDLER.instance().undeadLordReviveCooldownSeconds * 20);
            body.remove(Entity.RemovalReason.DISCARDED);
            serverLevel.playSound(null, serverPlayer.blockPosition(), SoundEvents.SOUL_ESCAPE.value(),
                    SoundSource.HOSTILE, 1.0f, 0.6f);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.raised")
                            .withStyle(ChatFormatting.DARK_PURPLE), true);
            return InteractionResult.CONSUME;
        });
    }
}
