// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.RoleNameRenderer;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Coroner, Vulture, Dio, and Spectator corpse inspection crosshair HUD.
 *
 * <p>Renders at {@code 1.0f} integer-pixel scale inside compact {@link TrainHudChrome}
 * Midnight-Morocco &amp; Antique-Brass inspection plaques (zero {@code 0.6f} fractional scaling).</p>
 */
@Environment(EnvType.CLIENT)
public class PlayerBodyHud {
    public static PlayerBodyEntity targetBody;
    public static Player targetFakeBody;
    public static Player hudTarget;
    private static boolean coronerWasShowingWarning = false;
    private static int lastCorpsePlaqueBottomY = -1;

    private record CorpseLine(Component text, int color) {
    }

    public static void clear() {
        targetBody = null;
        targetFakeBody = null;
        hudTarget = null;
        coronerWasShowingWarning = false;
        lastCorpsePlaqueBottomY = -1;
    }

    /** Returns the next clean Y coordinate below the active corpse inspection plaque for role action hints. */
    public static int resolveNextHintTopY(int guiHeight) {
        if (lastCorpsePlaqueBottomY > 0) {
            return Math.min(guiHeight - 40, lastCorpsePlaqueBottomY);
        }
        return RoleNameRenderer.resolveCrosshairTagTopY(guiHeight) + 18;
    }

    private static boolean shouldShowSanityWarning(SREPlayerMoodComponent moodComponent, boolean playerAlive) {
        if (!playerAlive) {
            return false;
        }
        float mood = moodComponent.getMood();
        if (mood < 0.50f) {
            coronerWasShowingWarning = true;
            return true;
        }
        if (mood >= 0.60f) {
            coronerWasShowingWarning = false;
            return false;
        }
        return coronerWasShowingWarning;
    }

    private static void renderCoronerHud(Font renderer, Player player, FakeGuiGraphics context, DeltaTracker tickCounter) {
        if (player == null || player.level() == null) {
            return;
        }
        var localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null || localPlayer.level() == null) {
            return;
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameWorldComponent == null) {
            return;
        }

        int centerX = context.guiWidth() / 2;
        int startY = RoleNameRenderer.resolveCrosshairTagTopY(context.guiHeight());

        if (targetFakeBody != null) {
            // Target is an alive player feigning death — stack below RoleNameRenderer's nametag
            int fakeTopY = startY + 20;
            SRERole selfrole = SREClient.getCachedPlayerRole();
            boolean canSeeBody = selfrole != null && selfrole.canSeeBodyDeathReason(SREClient.cached_player);
            if (canSeeBody || SREClient.isPlayerSpectatingOrCreative()) {
                boolean hasPenalty = org.agmas.noellesroles.component.DeathPenaltyComponent.hasPenalty(localPlayer);
                final var worldModifierComponent = WorldModifierComponent.KEY.getNullable(player.level());
                if (worldModifierComponent != null
                        && worldModifierComponent.isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
                    var splitComponent = SplitPersonalityComponent.KEY.getNullable(player);
                    if (splitComponent != null && player.isSpectator() && !splitComponent.isDeath()) {
                        hasPenalty = true;
                    }
                }
                SREPlayerMoodComponent moodComponent = SREPlayerMoodComponent.KEY.getNullable(localPlayer);
                if (moodComponent != null && shouldShowSanityWarning(moodComponent, SREClient.isPlayerAliveAndInSurvival())) {
                    Component warn = Component.translatable("hud.coroner.sanity_requirements");
                    lastCorpsePlaqueBottomY = TrainHudChrome.drawCenteredMicroTag(
                            context, renderer, centerX, fakeTopY, warn,
                            TrainHudChrome.STATE_WARN, TrainHudChrome.STATE_WARN);
                    return;
                }
                SRERole role = gameWorldComponent.getRole(targetFakeBody);
                if (role == null) {
                    role = TMMRoles.CIVILIAN;
                }
                Component roleInfo;
                int textCol = TrainHudChrome.TEXT_PRIMARY;
                if (hasPenalty) {
                    roleInfo = Component.translatable("message.noellesroles.penalty.limit")
                            .withStyle(ChatFormatting.ITALIC);
                    textCol = TrainHudChrome.TEXT_SECONDARY;
                } else {
                    int liftedRole = NocturnalUiMotion.liftColorHsl(role.color(), 0.64f, 0.35f, 0.86f);
                    roleInfo = Component.translatable("hud.coroner.role_info")
                            .withColor(TrainHudChrome.STATE_DANGER_TEXT)
                            .append(RoleUtils.getRoleName(role.identifier()).copy().withColor(liftedRole));
                }
                lastCorpsePlaqueBottomY = TrainHudChrome.drawCenteredMicroTag(
                        context, renderer, centerX, fakeTopY, roleInfo,
                        textCol, TrainHudChrome.activeBrassDim());
                return;
            }
        }

        if (targetBody != null) {
            int curY = ForensicHud.renderCorpseAndReturnNextY(
                    renderer, player, targetBody, context, tickCounter, startY);
            lastCorpsePlaqueBottomY = curY;

            SRERole selfrole = SREClient.getCachedPlayerRole();
            boolean canSeeBody = selfrole != null && selfrole.canSeeBodyDeathReason(SREClient.cached_player);
            if (canSeeBody || SREClient.isPlayerSpectatingOrCreative()) {
                var deathPenalty = ModComponents.DEATH_PENALTY.getNullable(localPlayer);
                boolean hasPenalty = deathPenalty != null && deathPenalty.hasPenalty();
                final var worldModifierComponent = WorldModifierComponent.KEY.getNullable(player.level());
                if (worldModifierComponent != null
                        && worldModifierComponent.isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
                    var splitComponent = SplitPersonalityComponent.KEY.getNullable(player);
                    if (splitComponent != null && player.isSpectator() && !splitComponent.isDeath()) {
                        hasPenalty = true;
                    }
                }
                SREPlayerMoodComponent moodComponent = SREPlayerMoodComponent.KEY.getNullable(localPlayer);
                if (moodComponent != null && shouldShowSanityWarning(moodComponent, SREClient.isPlayerAliveAndInSurvival())) {
                    Component warn = Component.translatable("hud.coroner.sanity_requirements");
                    lastCorpsePlaqueBottomY = TrainHudChrome.drawCenteredMicroTag(
                            context, renderer, centerX, curY, warn,
                            TrainHudChrome.STATE_WARN, TrainHudChrome.STATE_WARN);
                    return;
                }
                PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY.getNullable(targetBody);
                if (bodyDeathReasonComponent == null) {
                    return;
                }
                if (bodyDeathReasonComponent.isFakeBody) {
                    int fakeCol = NocturnalUiMotion.liftColorHsl(ModRoles.MORTICIAN_BODYMAKER.color(), 0.64f, 0.35f, 0.85f);
                    Component fakeBodyName = Component.translatable("hud.coroner.fake_body");
                    lastCorpsePlaqueBottomY = TrainHudChrome.drawCenteredMicroTag(
                            context, renderer, centerX, curY, fakeBodyName,
                            fakeCol, TrainHudChrome.STATE_DANGER);
                    return;
                }

                String deathReasonStr = targetBody.getDeathReason();
                if (deathReasonStr == null || deathReasonStr.isBlank()) {
                    deathReasonStr = GameConstants.DeathReasons.GENERIC.toString();
                }
                ResourceLocation deathReason = ResourceLocation.tryParse(deathReasonStr);
                if (deathReason == null) {
                    deathReason = GameConstants.DeathReasons.GENERIC;
                }
                Component deathText = Component.translatable("death_reason." + deathReason.toLanguageKey());
                if (BuiltInRegistries.ITEM.containsKey(deathReason)) {
                    var it = BuiltInRegistries.ITEM.get(deathReason);
                    if (it != null) {
                        deathText = it.getDescription();
                    }
                }

                String victimName = bodyDeathReasonComponent.getOwnerName();
                MutableComponent nameMessage = (victimName != null && !victimName.isBlank())
                        ? Component.translatable("hud.coroner.death_info.name", victimName)
                        : Component.empty();
                MutableComponent deathMessage = Component.translatable(
                        "hud.coroner.death_info.new", targetBody.tickCount / 20, deathText);

                boolean vultured = bodyDeathReasonComponent.vultured;
                final var worldModifiers = WorldModifierComponent.KEY.getNullable(localPlayer.level());
                if (worldModifiers != null
                        && worldModifiers.isModifier(targetBody.getPlayerUuid(), SEModifiers.SECRETIVE)) {
                    vultured = true;
                }
                if (vultured) {
                    nameMessage = Component.empty();
                    deathMessage = Component.literal("????????????").withStyle(ChatFormatting.OBFUSCATED);
                }
                if (hasPenalty) {
                    nameMessage = Component.empty();
                    deathMessage = Component.translatable("message.noellesroles.penalty.limit.death");
                }

                List<CorpseLine> lines = new ArrayList<>(5);
                boolean canSeeBodyName = SREClient.isPlayerSpectatingOrCreative()
                        || (selfrole != null && selfrole.canSeeBodyName());
                if (canSeeBodyName && !nameMessage.getString().isEmpty()) {
                    lines.add(new CorpseLine(nameMessage, TrainHudChrome.TEXT_PRIMARY));
                }
                lines.add(new CorpseLine(
                        deathMessage,
                        hasPenalty ? TrainHudChrome.TEXT_SECONDARY : TrainHudChrome.STATE_DANGER_TEXT));

                SRERole foundRole = TMMRoles.CIVILIAN;
                for (SRERole role : TMMRoles.ROLES.values()) {
                    if (role.identifier().equals(bodyDeathReasonComponent.playerRole)) {
                        foundRole = role;
                    }
                }
                if ((SREClient.isPlayerSpectatingOrCreative()
                        || (selfrole != null && selfrole.canSeeBodyRoleInfo(SREClient.cached_player)))
                        && !vultured) {
                    Component roleInfo;
                    int roleLineCol = TrainHudChrome.TEXT_PRIMARY;
                    if (hasPenalty) {
                        roleInfo = Component.translatable("message.noellesroles.penalty.limit.role");
                        roleLineCol = TrainHudChrome.TEXT_SECONDARY;
                    } else {
                        int liftedRole = NocturnalUiMotion.liftColorHsl(foundRole.color(), 0.64f, 0.35f, 0.86f);
                        roleInfo = Component.translatable("hud.coroner.role_info")
                                .withColor(TrainHudChrome.TEXT_SECONDARY)
                                .append(RoleUtils.getRoleName(bodyDeathReasonComponent.playerRole).copy()
                                        .withColor(liftedRole));
                    }
                    lines.add(new CorpseLine(roleInfo, roleLineCol));
                }

                boolean showBodyKiller = SREClient.isPlayerSpectatingOrCreative()
                        || (selfrole != null && selfrole.canSeeBodyKiller());
                if (showBodyKiller && !hasPenalty) {
                    Component killerName = Component.translatable("sre.general.unknown");
                    UUID killerId = targetBody.getKillerUuid();
                    if (killerId != null) {
                        var b = ClientSkinCache.getCachedPlayerInfo(killerId);
                        if (b != null) {
                            killerName = Component.literal(b.getProfile().getName());
                        }
                    }
                    Component killerInfo = killerId != null
                            ? Component.translatable("hud.coroner.body.killer", killerName)
                            : Component.translatable("hud.coroner.body.no_killer");
                    lines.add(new CorpseLine(killerInfo, TrainHudChrome.STATE_DANGER_TEXT));
                }

                UUID conspiratorEvidenceId = bodyDeathReasonComponent.getConspiratorEvidenceUuid();
                if (conspiratorEvidenceId != null && !bodyDeathReasonComponent.vultured && !hasPenalty) {
                    Component conspiratorName = Component.translatable("sre.general.unknown");
                    var playerInfo = ClientSkinCache.getCachedPlayerInfo(conspiratorEvidenceId);
                    if (playerInfo != null) {
                        conspiratorName = Component.literal(playerInfo.getProfile().getName());
                    }
                    int liftedConsp = NocturnalUiMotion.liftColorHsl(ModRoles.CONSPIRATOR.color(), 0.64f, 0.35f, 0.86f);
                    lines.add(new CorpseLine(
                            Component.translatable("hud.coroner.body.conspirator_evidence", conspiratorName),
                            liftedConsp));
                }

                if (SREClient.isRole(ModRoles.VULTURE)) {
                    if (bodyDeathReasonComponent.vultured) {
                        int liftedVul = NocturnalUiMotion.liftColorHsl(ModRoles.VULTURE.color(), 0.62f, 0.32f, 0.85f);
                        lines.add(new CorpseLine(Component.translatable("hud.vulture.already_consumed"), liftedVul));
                    } else {
                        SREAbilityPlayerComponent abilityComp = SREAbilityPlayerComponent.KEY.getNullable(player);
                        if (abilityComp != null && abilityComp.cooldown <= 0 && SREClient.isPlayerAliveAndInSurvival()) {
                            lines.add(new CorpseLine(
                                    Component.translatable("hud.vulture.eat",
                                            NoellesrolesClient.abilityBind.getTranslatedKeyMessage()),
                                    TrainHudChrome.STATE_WARN));
                        }
                    }
                }

                if (SREClient.isRole(ModRoles.DIO)) {
                    if (bodyDeathReasonComponent.vultured) {
                        int liftedVul = NocturnalUiMotion.liftColorHsl(ModRoles.VULTURE.color(), 0.62f, 0.32f, 0.85f);
                        lines.add(new CorpseLine(Component.translatable("hud.vulture.already_consumed"), liftedVul));
                    } else {
                        lines.add(new CorpseLine(Component.translatable("hud.dio.eat"), TrainHudChrome.STATE_DANGER_TEXT));
                    }
                }

                lastCorpsePlaqueBottomY = renderCorpsePlaque(context, renderer, centerX, curY, lines);
            }
        }
    }

    private static int renderCorpsePlaque(
            FakeGuiGraphics g, Font font, int centerX, int topY, List<CorpseLine> lines) {
        if (lines.isEmpty()) {
            return topY;
        }
        int maxW = 0;
        for (CorpseLine line : lines) {
            maxW = Math.max(maxW, font.width(line.text()));
        }
        int padX = 6;
        int padY = 3;
        int lineStep = font.lineHeight + 2;
        int plaqueW = Math.max(40, maxW + padX * 2);
        int plaqueH = padY * 2 + lines.size() * font.lineHeight + (lines.size() - 1) * 2;
        int clampedTopY = Math.min(topY, Math.max(24, g.guiHeight() - 32 - plaqueH));
        int plaqueX = centerX - plaqueW / 2;

        TrainHudChrome.drawChamferPlaque(
                g, plaqueX, clampedTopY, plaqueW, plaqueH,
                TrainHudChrome.activeSurfaceTop(),
                TrainHudChrome.activeSurfaceBottom(),
                TrainHudChrome.STATE_DANGER,
                TrainHudChrome.activeBrass());

        int cy = clampedTopY + padY;
        for (CorpseLine line : lines) {
            int lw = font.width(line.text());
            TrainHudChrome.drawSafeString(g, font, line.text(), centerX - lw / 2, cy, line.color(), true);
            cy += lineStep;
        }
        return clampedTopY + plaqueH + 2;
    }

    public static void registerEvents() {
        OnRenderRoleName.RENDER_END.register((player, range, context, tickCounter, font) -> {
            lastCorpsePlaqueBottomY = -1;
            HitResult line = ProjectileUtil.getHitResultOnViewVector(player,
                    entity -> entity instanceof PlayerBodyEntity || entity instanceof Player, range);
            NoellesrolesClient.targetBody = null;
            NoellesrolesClient.targetPlayer = null;
            targetBody = null;
            targetFakeBody = null;
            if (line instanceof EntityHitResult ehr) {
                if (ehr.getEntity() instanceof PlayerBodyEntity playerBodyEntity) {
                    targetBody = playerBodyEntity;
                    NoellesrolesClient.targetBody = targetBody;
                } else if (ehr.getEntity() instanceof Player targetPlayer) {
                    NoellesrolesClient.targetPlayer = targetPlayer;
                    InsaneKillerPlayerComponent component = InsaneKillerPlayerComponent.KEY.getNullable(targetPlayer);
                    if (component != null && component.isActive) {
                        targetFakeBody = targetPlayer;
                    }
                }
            }
            if (targetBody != null || targetFakeBody != null) {
                renderCoronerHud(font, player, context, tickCounter);
            }
        });
    }
}
