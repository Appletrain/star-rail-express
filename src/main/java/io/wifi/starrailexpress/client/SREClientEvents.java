// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.content.item.DisguiseEffectSync;
import io.wifi.starrailexpress.event.client.OnGameStartedClient;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.event.client.OnRenderRoleName.RenderPlayerNameInterface;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.ClientAmonState;
import org.agmas.noellesroles.client.ClientEmbalmerState;
import org.agmas.noellesroles.client.ClientSkincrawlerState;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.hud.ForensicHud;
import org.agmas.noellesroles.client.hud.PlayerBodyHud;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.wayfarer.WayfarerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.RoleShopHandler;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
import java.util.UUID;
public class SREClientEvents {
    private static Component getDisplayName(PlayerInfo playerInfo) {
        MutableComponent mutableComponent = PlayerTeam.formatNameForTeam(playerInfo.getTeam(),
                Component.literal(playerInfo.getProfile().getName()));
        return mutableComponent;
    }
    private static boolean hasActiveJebModifier(Player player) {
        if (player == null || player.level() == null || SRE.isLobby || SREClient.isInLobby) {
            return false;
        }
        var worldModifiers = WorldModifierComponent.KEY.getNullable(player.level());
        return worldModifiers != null && worldModifiers.isModifier(player, SEModifiers.JEB_);
    }
    private static UUID getShuffledTarget(Player player) {
        if (player == null || player.level() == null || SRE.isLobby || SREClient.isInLobby) { return null; }
        var worldModifiers = WorldModifierComponent.KEY.getNullable(player.level());
        if (worldModifiers != null && worldModifiers.isModifier(player, SEModifiers.JEB_)) {
            return NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.get(player.getUUID());
        }
        if (SREClient.moodComponent == null) { return null; }
        if (!NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.containsKey(player.getUUID())) { return null; }
        var configWorld = ConfigWorldComponent.KEY.getNullable(player.level());
        if (configWorld != null && configWorld.insaneSeesMorphs && SREClient.moodComponent.isLowerThanDepressed()) {
            return NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.get(player.getUUID());
        }
        return null;
    }
    public static void registerClientEvents() {
        registerRoleNameRendererEvents();
        OnGameStartedClient.EVENT.register(() -> {
            if (!Minecraft.getInstance().isLocalServer()) {
                SRE.LOGGER.info("[CLIENT] Re-register shop entries.");
                RoleShopHandler.shopRegister();
            }
        });
    }
    public static void registerRoleNameRendererEvents() {
        PlayerBodyHud.registerEvents();
        ForensicHud.registerEvents();
        OnRenderRoleName.RENDER_PLAYER_ROLE.register((player, target, context, tickCounter, renderer) -> {
            if (target == null)
                return null;
            if (SREClient.gameComponent != null) {
                var selfRole = SREClient.gameComponent.getRole(player);
                if (SREClient.gameComponent.isRole(target, ModRoles.MAGICIAN)
                        || SREClient.gameComponent.isRole(target, THLostForestRoles.KAGUYA)) {
                    var magC = MagicianPlayerComponent.KEY.getNullable(target);
                    var roleR = magC == null ? null : magC.getDisguiseRoleId();
                    if (roleR == null) return TrueFalseAndCustomResult.pass();
                    if (SREClient.isPlayerSpectatingOrCreative()) {
                        return TrueFalseAndCustomResult.custom(Component.translatable("message.magician.magician_are_playing_as",
                                RoleUtils.getRoleNameWithColor(roleR)));
                    }
                    if (SREGameWorldComponent.isKillerTeamRoleStatic(selfRole) && selfRole.canSeeTeammateKillerRole()) {
                        return TrueFalseAndCustomResult.custom(RoleUtils.getRoleName(roleR));
                    }
                }
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_PLAYER_COHORT.register((player, target, context, tickCounter, renderer) -> {
            if (target == null)
                return null;
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRole(player, THLostForestRoles.KAGUYA)) {
                    if (SREClient.gameComponent.isKillerTeam(target)) { return TrueFalseAndCustomResult.allow(); }
                } else if (SREClient.gameComponent.isKillerTeam(player)) {
                    if (SREClient.gameComponent.isRole(target, ModRoles.MAGICIAN)
                            || SREClient.gameComponent.isRole(target, THLostForestRoles.KAGUYA)) {
                        return TrueFalseAndCustomResult.allow();
                    }
                }
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_ALL.register((player, context, d, font) -> {
            if (DeathPenaltyComponent.hasPenalty(player))
                return TrueFalseResult.FALSE;
            if (SREClient.modifierComponent != null) {
                if (SREClient.modifierComponent.isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
                    var splitComponent = SplitPersonalityComponent.KEY.getNullable(player);
                    if (splitComponent != null && !splitComponent.isDeath()) { return TrueFalseResult.FALSE; }
                }
            }
            if (RoleUtils.isPlayerTheJob(player, TMMRoles.LOOSE_END)
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) { return TrueFalseResult.FALSE; }
            if (PelicanManager.isStashed(player))
                return TrueFalseResult.FALSE;
            return TrueFalseResult.PASS;
        });
        OnRenderRoleName.RENDER_PLAYER_NAME.register((player, target, c, d, f) -> {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                if (SREPlayerMoodComponent.KEY.get(player).getMood() <= 0.4) { return TrueFalseAndCustomResult.disallow(); }
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_PLAYER_NAME.register((player, target, c, d, f) -> {
            boolean shouldObfuscate = SREPlayerPsychoComponent.KEY.get(target).getPsychoTicks() > 0;
            if (shouldObfuscate) {
                return TrueFalseAndCustomResult.custom(Component.literal("urscrewed" + "X".repeat(player.getRandom().nextInt(8)))
                                .withStyle(style -> style.applyFormats(ChatFormatting.OBFUSCATED, ChatFormatting.DARK_RED)));
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_PLAYER.register((player, target, context, delta, font) -> {
            if (!GameUtils.isPlayerSpectatingOrCreative(player)) {
                var disguise = target.getEffect(ModEffects.DISGUISE);
                if (disguise != null && disguise.getAmplifier() == 3) {
                    return TrueFalseResult.FALSE;
                }
            }
            return TrueFalseResult.PASS;
        });
        {
            RenderPlayerNameInterface hideRoleInfoWhenSeen = (player, target, c, d, f) -> {
                var role = SREClient.gameComponent.getRole(target);
                if (role != null && role.isHideRoleInfoWhenSeen()) { return TrueFalseAndCustomResult.disallow(); }
                return TrueFalseAndCustomResult.pass();
            };
            OnRenderRoleName.RENDER_PLAYER_ROLE.register(hideRoleInfoWhenSeen);
            OnRenderRoleName.RENDER_PLAYER_COHORT.register(hideRoleInfoWhenSeen);
        }
        OnRenderRoleName.RENDER_PLAYER_EXTRA.register((player, target, context, delta, font) -> {
            SREGameWorldComponent component = SREClient.gameComponent;
            if (component.isRole(target, ModRoles.MEATBALL) && component.canUseKillerFeatures(player)) {
                context.pose().translate(0, 20 + font.lineHeight, 0);
                MutableComponent meatballTip = Component.translatable("game.tip.meatball_role");
                int meatballTipWidth = font.width(meatballTip);
                context.drawString(font, meatballTip, -meatballTipWidth / 2, 0,
                        Mth.color(1f, 0.5f, 0f) | ((int) (1 * 255) << 24));
                boolean nearbyPlayers = false;
                for (Player nearbyPlayer : player.level().players()) {
                    if (nearbyPlayer != null && nearbyPlayer != target && nearbyPlayer.distanceTo(target) <= 4.0D) {
                        nearbyPlayers = true;
                        break;
                    }
                }
                if (nearbyPlayers) {
                    context.pose().translate(0, 20 + font.lineHeight, 0);
                    MutableComponent crowdTip = Component.translatable("game.tip.meatball_cannot_attack_in_crowd");
                    int crowdTipWidth = font.width(crowdTip);
                    context.drawString(font, crowdTip, -crowdTipWidth / 2, 0, Mth.color(1f, 0f, 0f) | ((int) (1 * 255) << 24));
                }
            }
        });
        OnRenderRoleName.RENDER_PLAYER_NAME.register((___player, target, ctx, delta, font) -> {
            if (hasActiveJebModifier(target)) {
                return TrueFalseAndCustomResult.custom(Component.literal("??!?!").withStyle(ChatFormatting.OBFUSCATED));
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_PLAYER_NAME.register((___player, target, ctx, delta, font) -> {
            UUID disguiseTarget = ClientAmonState.disguiseTargetFor(target.getUUID());
            if (disguiseTarget != null) {
                PlayerInfo targetInfo = ClientSkinCache.getCachedPlayerInfo(disguiseTarget);
                if (targetInfo != null && targetInfo.getProfile() != null && targetInfo.getProfile().getId() != null) {
                    return TrueFalseAndCustomResult.custom(getDisplayName(targetInfo));
                }
                if (disguiseTarget.equals(target.getUUID())) {
                    return TrueFalseAndCustomResult.custom(target.getDisplayName());
                }
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_PLAYER_NAME.register((___player, target, ctx, delta, font) -> {
            UUID stolenTarget = ClientSkincrawlerState.stolenSkinFor(target.getUUID());
            if (stolenTarget != null) {
                PlayerInfo targetInfo = ClientSkinCache.getCachedPlayerInfo(stolenTarget);
                if (targetInfo != null && targetInfo.getProfile() != null && targetInfo.getProfile().getId() != null) {
                    return TrueFalseAndCustomResult.custom(getDisplayName(targetInfo));
                }
                if (stolenTarget.equals(target.getUUID())) { return TrueFalseAndCustomResult.custom(target.getDisplayName()); }
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_PLAYER_NAME.register((___player, target, ctx, delta, font) -> {
            if (hasActiveJebModifier(target) || getShuffledTarget(target) != null) {
                return TrueFalseAndCustomResult.custom(Component.literal("??!?!").withStyle(ChatFormatting.OBFUSCATED));
            }
            UUID embalmerTarget = ClientEmbalmerState.replacement(target.getUUID());
            if (embalmerTarget != null && ClientEmbalmerState.isActive()) {
                PlayerInfo targetInfo = ClientSkinCache.getCachedPlayerInfo(embalmerTarget);
                if (targetInfo != null && targetInfo.getProfile() != null && targetInfo.getProfile().getId() != null) {
                    return TrueFalseAndCustomResult.custom(getDisplayName(targetInfo));
                }
            }
            var mocca = MorphlingPlayerComponent.KEY.getNullable(target);
            if (mocca != null && mocca.getMorphTicks() > 0) {
                PlayerInfo targetInfo = ClientSkinCache.getCachedPlayerInfo(mocca.disguise);
                if (targetInfo != null && targetInfo.getProfile() != null && targetInfo.getProfile().getId() != null) {
                    return TrueFalseAndCustomResult.custom(getDisplayName(targetInfo));
                } else {
                }
                if (mocca.disguise != null && mocca.disguise.equals(target.getUUID())) {
                    return TrueFalseAndCustomResult.custom(target.getDisplayName());
                }
            }
            return TrueFalseAndCustomResult.pass();
        });
        OnRenderRoleName.RENDER_END.register((player, range, context, tickCounter, font) -> {
            if (NoellesrolesClient.targetPlayer == null || SREClient.isPlayerSpectatingOrCreative()) {
                return;
            }
            if (SREClient.isRole(SERoles.ARSONIST)) {
                DousedPlayerComponent component = DousedPlayerComponent.KEY.getNullable(NoellesrolesClient.targetPlayer);
                boolean isDoused = component != null && component.getDoused();
                Component status = Component.translatable("hud.stupid_express.arsonist.doused." + isDoused);
                int topY = io.wifi.starrailexpress.client.gui.RoleNameRenderer.resolveCrosshairTagTopY(context.guiHeight()) + 18;
                int col = isDoused
                        ? io.wifi.starrailexpress.client.gui.TrainHudChrome.STATE_WARN
                        : io.wifi.starrailexpress.client.gui.TrainHudChrome.TEXT_MUTED;
                int border = isDoused
                        ? io.wifi.starrailexpress.client.gui.TrainHudChrome.STATE_WARN
                        : io.wifi.starrailexpress.client.gui.TrainHudChrome.activeBrassDim();
                io.wifi.starrailexpress.client.gui.TrainHudChrome.drawCenteredMicroTag(
                        context, font, context.guiWidth() / 2, topY, status, col, border);
            }
        });
        OnRenderRoleName.RENDER_END.register((player, range, context, tickCounter, font) -> {
            if (NoellesrolesClient.targetBody == null || SREClient.isPlayerSpectatingOrCreative()) {
                return;
            }
            int hintY = org.agmas.noellesroles.client.hud.PlayerBodyHud.resolveNextHintTopY(context.guiHeight());
            if (SREClient.isRole(ModRoles.WAYFARER)) {
                var wayC = WayfarerPlayerComponent.KEY.getNullable(player);
                if (wayC != null && wayC.phase != 0) {
                    return;
                }
                Component status = Component.translatable("hud.noellesroles.wayfarer.select");
                io.wifi.starrailexpress.client.gui.TrainHudChrome.drawCenteredMicroTag(
                        context, font, context.guiWidth() / 2, hintY, status,
                        0xFFB88EFF, io.wifi.starrailexpress.client.gui.TrainHudChrome.activeBrassDim());
            } else if (SREClient.isRole(SERoles.AMNESIAC)) {
                Component status = Component.translatable("hud.stupid_express.amnesiac.select_body");
                io.wifi.starrailexpress.client.gui.TrainHudChrome.drawCenteredMicroTag(
                        context, font, context.guiWidth() / 2, hintY, status,
                        io.wifi.starrailexpress.client.gui.TrainHudChrome.TEXT_SECONDARY,
                        io.wifi.starrailexpress.client.gui.TrainHudChrome.activeBrassDim());
            } else if (SREClient.isRole(SERoles.NECROMANCER) || SREClient.isRole(BounsRoles.CAT_NECROMANCER)) {
                Component status = Component.translatable("hud.stupid_express.necromancer.possible_revive");
                NecromancerComponent nc = NecromancerComponent.KEY.get(player.level());
                if (nc.getAvailableRevives() < 1) {
                    status = Component.translatable("hud.stupid_express.necromancer.no_possible_revive");
                }
                SREAbilityPlayerComponent cooldown = SREAbilityPlayerComponent.KEY.get(player);
                if (cooldown.hasCooldown()) {
                    status = Component.translatable("hud.stupid_express.necromancer.cooldown", cooldown.getCooldown() / 20);
                }
                io.wifi.starrailexpress.client.gui.TrainHudChrome.drawCenteredMicroTag(
                        context, font, context.guiWidth() / 2, hintY, status,
                        0xFFB88EFF, io.wifi.starrailexpress.client.gui.TrainHudChrome.activeBrassDim());
            }
        });
    }
}
