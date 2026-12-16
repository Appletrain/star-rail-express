// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.SREClientUtils;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.entity.NoteLineCodec;
import io.wifi.starrailexpress.event.AllowNameRender;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Crosshair target nameplate, faction tag, puppeteer body, and note inspection HUD.
 *
 * <p>Renders at crisp {@code 1.0f} integer-pixel scale inside compact {@link TrainHudChrome}
 * Midnight-Morocco &amp; Antique-Brass micro-plaques with zero {@code 0.6f} fractional CJK scaling.</p>
 */
public class RoleNameRenderer {
    private static TrainRole targetRoleType = TrainRole.BYSTANDER;
    private static SRERole targetRole;
    private static Component roleText1;
    public static Map<UUID, String> displayTags = new HashMap<>();

    private record TagLine(Component text, int color) {
    }

    public static float getPlayerRange(Player player) {
        if (player.getMainHandItem().is(Items.SPYGLASS)) {
            if (player.isUsingItem() && player.getUseItem().is(Items.SPYGLASS)) {
                return 16f;
            }
        }
        if (GameUtils.isPlayerSpectatingOrCreative(player)) {
            return 8f;
        }
        return 2f;
    }

    /** Returns the baseline Y coordinate below the crosshair for target inspection plaques. */
    public static int resolveCrosshairTagTopY(int guiHeight) {
        return Math.min(guiHeight / 2 + 12, Math.max(24, guiHeight - 64));
    }

    public static void renderHud(Font font, @NotNull LocalPlayer self, FakeGuiGraphics ctx, DeltaTracker tickCounter) {
        SREGameWorldComponent component = SREClient.gameComponent;
        if (component == null) {
            return;
        }
        if (component.isRunning()) {
            var result = OnRenderRoleName.RENDER_ALL.invoker().allowRender(self, ctx, tickCounter, font);
            if (result.equals(TrueFalseResult.FALSE)) {
                return;
            }
            if (result.equals(TrueFalseResult.PASS)) {
                if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(self)) {
                    var role = component.getRole(self);
                    if (role != null) {
                        if (!(SREClient.hasInstinctNightVision() && SREClient.isInstinctEnabled())) {
                            if (self.level().getBrightness(LightLayer.BLOCK, BlockPos.containing(self.getEyePosition())) < 3
                                    && self.level().getBrightness(LightLayer.SKY,
                                            BlockPos.containing(self.getEyePosition())) < 10) {
                                return;
                            }
                        }
                    }
                }
            }
        }

        Component nametag = Component.empty();
        final Component[] note = new Component[]{
                Component.empty(), Component.empty(), Component.empty(), Component.empty()
        };
        float range = getPlayerRange(self);
        if (component.isRunning()) {
            Optional<Float> result = OnRenderRoleName.RENDER_RANGE.invoker().getPlayerRange(self, range);
            range = result.orElse(range);
        }

        OnRenderRoleName.RENDER_START.invoker().render(self, range, ctx, tickCounter, font);

        int centerX = ctx.guiWidth() / 2;
        int startY = resolveCrosshairTagTopY(ctx.guiHeight());

        if (ProjectileUtil.getHitResultOnViewVector(self, entity -> entity instanceof Player, range)
                instanceof EntityHitResult entityHitResult && entityHitResult.getEntity() instanceof Player target) {
            {
                var result = OnRenderRoleName.RENDER_PLAYER.invoker().allowRender(self, target, ctx, tickCounter, font);
                if (result == TrueFalseResult.FALSE) {
                    targetRoleType = TrainRole.BYSTANDER;
                    targetRole = null;
                    return;
                } else if (result == TrueFalseResult.PASS) {
                    if (!AllowNameRender.EVENT.invoker().allowRenderName(target)) {
                        targetRoleType = TrainRole.BYSTANDER;
                        targetRole = null;
                        return;
                    } else if (target.isInvisibleTo(self) && !GameUtils.isPlayerSpectatingOrCreative(self)) {
                        targetRoleType = TrainRole.BYSTANDER;
                        targetRole = null;
                        return;
                    }
                }
            }

            {
                var result = OnRenderRoleName.RENDER_PLAYER_NAME.invoker().allowRender(self, target, ctx, tickCounter, font);
                if (result.isFalse()) {
                    nametag = Component.empty();
                } else if (result.isCustom()) {
                    nametag = result.getContent().orElse(Component.empty());
                } else {
                    nametag = getDisplayName(target);
                }
            }

            if (SREClient.modifierComponent != null) {
                Component modifierText;
                boolean shouldRender;
                var result = OnRenderRoleName.RENDER_PLAYER_MODIFIER.invoker().allowRender(
                        self, target, ctx, tickCounter, font);
                if (result.isFalse()) {
                    modifierText = Component.empty();
                    shouldRender = false;
                } else if (result.isCustom()) {
                    modifierText = result.getContent().orElse(Component.empty());
                    shouldRender = true;
                } else {
                    shouldRender = GameUtils.isPlayerSpectatingOrCreative(self);
                    MutableComponent temp = Component.literal("");
                    var modifiers = SREClient.modifierComponent.getModifiers(target);
                    for (SREModifier modifier : modifiers) {
                        int liftedModCol = NocturnalUiMotion.liftColorHsl(modifier.color, 0.62f, 0.35f, 0.85f);
                        temp = temp.append(Component.translatable(" [%s]", modifier.getName()).withColor(liftedModCol));
                    }
                    modifierText = temp;
                }
                if (shouldRender && !modifierText.getString().isEmpty()) {
                    nametag = nametag.copy().append(modifierText);
                }
            }

            if (component.isVisibleTeammate(target.getUUID()) || component.canUseKillerFeatures(target)) {
                targetRoleType = TrainRole.KILLER;
            } else if (component.isNeutralForKiller(target)) {
                targetRoleType = TrainRole.KILLER;
            } else {
                targetRoleType = TrainRole.BYSTANDER;
            }
            targetRole = component.getVisibleRole(target.getUUID());

            List<TagLine> lines = new ArrayList<>(4);
            if (!nametag.getString().isEmpty()) {
                lines.add(new TagLine(nametag, TrainHudChrome.TEXT_PRIMARY));
            }
            if (!component.isRunning() && !SREClient.isInLobby()
                    && !ParticipationComponent.KEY.get(self.level()).isParticipating(target)) {
                lines.add(new TagLine(
                        Component.translatable("hud.sre.participation.not_participating"),
                        TrainHudChrome.STATE_WARN));
            }

            TrainRole selfRoleType = TrainRole.BYSTANDER;
            if (component.canUseKillerFeatures(self) || component.isNeutralForKiller(self)) {
                selfRoleType = TrainRole.KILLER;
            }

            int borderAccent = TrainHudChrome.activeBrassDim();
            if (targetRole != null) {
                boolean allowRenderRole = true;
                var result = OnRenderRoleName.RENDER_PLAYER_ROLE.invoker().allowRender(
                        self, target, ctx, tickCounter, font);
                if (result.isFalse()) {
                    roleText1 = null;
                    allowRenderRole = false;
                } else if (result.isCustom()) {
                    roleText1 = result.getContent().orElse(Component.empty());
                } else {
                    allowRenderRole = component.isInspected(target.getUUID())
                            || (targetRoleType.equals(TrainRole.KILLER) && selfRoleType.equals(TrainRole.KILLER)
                                    && component.canSeeKillerTeammate(self) && SREClient.isPlayerAliveAndInSurvival());
                    roleText1 = RoleUtils.getRoleName(targetRole.identifier());
                }
                if (allowRenderRole && roleText1 != null && !roleText1.getString().isEmpty()) {
                    int roleCol = targetRoleType == TrainRole.KILLER
                            ? TrainHudChrome.STATE_DANGER_TEXT
                            : NocturnalUiMotion.liftColorHsl(targetRole.color(), 0.64f, 0.35f, 0.85f);
                    lines.add(new TagLine(roleText1, roleCol));
                    if (targetRoleType == TrainRole.KILLER) {
                        borderAccent = TrainHudChrome.STATE_DANGER;
                    }
                }
            }

            {
                Component cohortText = Component.translatable("game.tip.cohort");
                boolean allowRenderCohort = true;
                var result = OnRenderRoleName.RENDER_PLAYER_COHORT.invoker().allowRender(
                        self, target, ctx, tickCounter, font);
                if (result.isFalse()) {
                    allowRenderCohort = false;
                } else if (result.isCustom()) {
                    cohortText = result.getContent().orElse(cohortText);
                } else {
                    allowRenderCohort = component.isVisibleTeammate(target.getUUID())
                            || (selfRoleType == TrainRole.KILLER && targetRoleType == TrainRole.KILLER
                                    && component.canSeeKillerTeammate(self) && SREClient.isPlayerAliveAndInSurvival());
                }
                if (allowRenderCohort && !cohortText.getString().isEmpty()) {
                    lines.add(new TagLine(cohortText, TrainHudChrome.STATE_DANGER_TEXT));
                    borderAccent = TrainHudChrome.STATE_DANGER;
                }
            }

            if (SREClient.isPlayerSpectatingOrCreative() && targetRole != null) {
                MutableComponent specRoleName = RoleUtils.getRoleName(targetRole);
                int liftedRoleCol = NocturnalUiMotion.liftColorHsl(targetRole.color(), 0.65f, 0.38f, 0.88f);
                lines.add(new TagLine(specRoleName, liftedRoleCol));
            }

            int bottomAfterPlaque = renderTagStackPlaque(ctx, font, centerX, startY, lines, borderAccent);

            // Preserve 1.0f integer origin at (centerX, bottomAfterPlaque - 14) for RENDER_PLAYER_EXTRA listeners
            ctx.pose().pushPose();
            ctx.pose().translate(centerX, Math.max(startY, bottomAfterPlaque - 14), 0.0f);
            OnRenderRoleName.RENDER_PLAYER_EXTRA.invoker().renderExtra(self, target, ctx, tickCounter, font);
            ctx.pose().popPose();
        }

        if (ProjectileUtil.getHitResultOnViewVector(self, entity -> entity instanceof PuppeteerBodyEntity, range)
                instanceof EntityHitResult entityHitResult
                && entityHitResult.getEntity() instanceof PuppeteerBodyEntity pbe) {
            TrueFalseResult result = OnRenderRoleName.RENDER_PUPPETEER.invoker().allowRender(
                    self, pbe, ctx, tickCounter, font);
            if (result.isPass()) {
                if (!GameUtils.isPlayerSpectatingOrCreative(self)) {
                    return;
                }
            } else if (result.isFalse()) {
                return;
            }
            UUID uid = pbe.getOwnerUuid().orElse(null);
            String ownerName = SREClientUtils.getPlayerNameByUid(uid);
            List<TagLine> puppetLines = new ArrayList<>(2);
            puppetLines.add(new TagLine(
                    Component.translatable("entity.noellesroles.puppeteer_body"),
                    TrainHudChrome.TEXT_SECONDARY));
            if (ownerName != null && !ownerName.isEmpty()) {
                puppetLines.add(new TagLine(Component.literal(ownerName), TrainHudChrome.TEXT_PRIMARY));
            }
            renderTagStackPlaque(ctx, font, centerX, startY, puppetLines, TrainHudChrome.activeBrassDim());
        }

        if (ProjectileUtil.getHitResultOnViewVector(self, entity -> entity instanceof NoteEntity, range)
                instanceof EntityHitResult entityHitResult
                && entityHitResult.getEntity() instanceof NoteEntity notee) {
            TrueFalseResult result = OnRenderRoleName.RENDER_NOTE.invoker().allowRender(
                    self, notee, ctx, tickCounter, font);
            if (result.isFalse()) {
                return;
            }
            String[] rawLines = notee.getLines();
            List<TagLine> noteLines = new ArrayList<>(4);
            for (int i = 0; i < note.length && i < rawLines.length; i++) {
                note[i] = NoteLineCodec.resolveLineComponent(rawLines[i]);
                if (!note[i].getString().trim().isEmpty()) {
                    noteLines.add(new TagLine(note[i], TrainHudChrome.TEXT_PRIMARY));
                }
            }
            if (!noteLines.isEmpty()) {
                renderTagStackPlaque(ctx, font, centerX, startY, noteLines, TrainHudChrome.activeBrass());
            }
        }

        ctx.pose().pushPose();
        OnRenderRoleName.RENDER_END.invoker().render(self, range, ctx, tickCounter, font);
        ctx.pose().popPose();
    }

    private static int renderTagStackPlaque(
            FakeGuiGraphics g,
            Font font,
            int centerX,
            int topY,
            List<TagLine> lines,
            int borderColor) {
        if (lines.isEmpty()) {
            return topY;
        }
        int maxW = 0;
        for (TagLine line : lines) {
            maxW = Math.max(maxW, font.width(line.text()));
        }
        int padX = 6;
        int padY = 3;
        int lineStep = font.lineHeight + 2;
        int plaqueW = Math.max(32, maxW + padX * 2);
        int plaqueH = padY * 2 + lines.size() * font.lineHeight + (lines.size() - 1) * 2;
        int plaqueX = centerX - plaqueW / 2;

        TrainHudChrome.drawChamferPlaque(
                g, plaqueX, topY, plaqueW, plaqueH,
                TrainHudChrome.activeSurfaceSubTop(),
                TrainHudChrome.activeSurfaceSubBottom(),
                borderColor,
                TrainHudChrome.activeBrass());

        int cy = topY + padY;
        for (TagLine line : lines) {
            int lw = font.width(line.text());
            TrainHudChrome.drawSafeString(g, font, line.text(), centerX - lw / 2, cy, line.color(), true);
            cy += lineStep;
        }
        return topY + plaqueH + 3;
    }

    private static Component getDisplayName(Player target) {
        return target.getDisplayName();
    }

    public enum TrainRole {
        KILLER, BYSTANDER
    }
}
