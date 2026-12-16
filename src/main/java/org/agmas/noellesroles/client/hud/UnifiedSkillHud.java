// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;

/**
 * Bottom-right unified role active skill &amp; passive trait plaque.
 *
 * <p>Uses {@link TrainHudChrome#drawChamferPlaque} and {@link TrainHudChrome#drawSafeString}
 * with 100% {@code FakeGuiGraphics} 20 TPS matrix-safe primitives and {@code F6} low-motion gating.</p>
 */
@Environment(EnvType.CLIENT)
public final class UnifiedSkillHud {
    private static final int PAD = 5;
    private static final int ROW_H = 13;
    private static final int ACCENT_W = 2;
    private static final int NAME_STATE_GAP = 12;

    private UnifiedSkillHud() {
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.screen != null || SREClient.gameComponent == null) {
                return;
            }
            var role = SREClient.getCachedPlayerRole();
            if (role != null && (role.identifier().equals(ModRoles.MA_CHEN_XU_ID)
                    || role.identifier().equals(ModRoles.EXAMPLER_ID)
                    || role.identifier().equals(ModRoles.RETURN_TRAVELER_ID))) {
                return;
            }
            List<RoleSkill.Definition> skills = RoleSkill.getDefinitions(role);
            List<RolePassive.Definition> passives = RolePassive.getDefinitions(role);
            if (skills.isEmpty() && passives.isEmpty()) {
                return;
            }
            int visibleCount = 0;
            for (int i = 0; i < skills.size(); i++) {
                if (skills.get(i).showOnHud()) {
                    visibleCount++;
                }
            }
            if (visibleCount == 0 && passives.isEmpty()) {
                return;
            }
            var ability = SREAbilityPlayerComponent.KEY.getNullable(client.player);
            if (ability == null) {
                return;
            }

            int brassHi = TrainHudChrome.activeBrassHi();
            int brass = TrainHudChrome.activeBrass();

            List<RoleSkill.Definition> selectable = RoleSkill.getSelectableDefinitions(role);
            RoleSkill.Definition selectedDef = selectable.isEmpty() ? null
                    : selectable.get(Mth.clamp(ability.getSelectedSkill(), 0, selectable.size() - 1));
            int rowCount = visibleCount + (passives.isEmpty() ? 0 : 1);
            Component[] names = new Component[rowCount];
            Component[] states = new Component[rowCount];
            int[] stateColors = new int[rowCount];
            float[] cooldownProgress = new float[rowCount];
            int selectedIdx = -1;
            int maxRowW = 0;
            int idx = 0;

            for (int i = 0; i < skills.size(); i++) {
                RoleSkill.Definition skill = skills.get(i);
                if (!skill.showOnHud()) {
                    continue;
                }
                SREAbilityPlayerComponent.SkillState state = ability.getSkillState(skill.id());
                if (skill.equals(selectedDef)) {
                    selectedIdx = idx;
                }
                Component name = Component.translatable(skill.nameKey());
                if (state.maxCharges > 0) {
                    name = name.copy().append(Component.literal(" x" + Math.max(0, state.charges))
                            .withStyle(s -> s.withColor(brassHi & 0x00FFFFFF)));
                }
                Component stateText;
                int stateColor;
                float progress = -1.0F;
                if (state.cooldown > 0) {
                    stateText = Component.translatable(
                            "hud.sre.skill.cooldown", String.format("%.1f", state.cooldown / 20.0F));
                    stateColor = TrainHudChrome.STATE_FROZEN;
                    if (skill.cooldownTicks() > 0) {
                        progress = 1.0F - Mth.clamp(state.cooldown / (float) skill.cooldownTicks(), 0.0F, 1.0F);
                    }
                } else if (state.charges == 0) {
                    stateText = Component.translatable("hud.sre.skill.empty");
                    stateColor = TrainHudChrome.TEXT_MUTED;
                } else {
                    stateText = skill.shifted()
                            ? Component.translatable("hud.sre.skill.ready_shift",
                                    client.options.keyShift.getTranslatedKeyMessage(),
                                    NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
                            : Component.translatable("hud.sre.skill.ready");
                    stateColor = TrainHudChrome.STATE_SAFE;
                }
                names[idx] = name;
                states[idx] = stateText;
                stateColors[idx] = stateColor;
                cooldownProgress[idx] = progress;
                int rowW = client.font.width(name) + NAME_STATE_GAP + client.font.width(stateText);
                maxRowW = Math.max(maxRowW, rowW);
                idx++;
            }

            if (!passives.isEmpty()) {
                Component passiveLine = Component.translatable("hud.sre.passive_label");
                for (int i = 0; i < passives.size(); i++) {
                    passiveLine = passiveLine.copy().append(Component.translatable(passives.get(i).nameKey()));
                    if (i < passives.size() - 1) {
                        passiveLine = passiveLine.copy().append(Component.literal(" · "));
                    }
                }
                names[idx] = passiveLine;
                states[idx] = null;
                stateColors[idx] = TrainHudChrome.TEXT_MUTED;
                cooldownProgress[idx] = -1.0F;
                maxRowW = Math.max(maxRowW, client.font.width(passiveLine));
            }

            int panelW = maxRowW + PAD * 2 + ACCENT_W + 3;
            int panelH = rowCount * ROW_H + PAD * 2 + (passives.isEmpty() ? 0 : 2);
            int baseX = graphics.guiWidth() - panelW - 6;
            int baseY = graphics.guiHeight() - panelH - 20 - CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            int textX = baseX + PAD + ACCENT_W + 3;

            TrainHudChrome.drawChamferPlaque(
                    graphics, baseX, baseY, panelW, panelH,
                    TrainHudChrome.activeSurfaceSubTop(),
                    TrainHudChrome.activeSurfaceSubBottom(),
                    TrainHudChrome.activeBrassDim(),
                    brass);

            boolean lowMotion = SleeperModalChrome.isLowMotion();
            int unselectedNameCol = TrainHudChrome.lerpColor(
                    TrainHudChrome.TEXT_PRIMARY, TrainHudChrome.TEXT_MUTED, 0.35F);

            for (int r = 0; r < rowCount; r++) {
                boolean passiveRow = !passives.isEmpty() && r == rowCount - 1;
                int rowY = baseY + PAD + r * ROW_H + (passiveRow ? 2 : 0);
                if (passiveRow) {
                    graphics.fill(
                            baseX + PAD, rowY - 1, baseX + panelW - PAD, rowY,
                            TrainHudChrome.STATUS_STRIP_DIVIDER);
                }
                if (r == selectedIdx) {
                    float pulse = lowMotion
                            ? 1.0F
                            : (0.72F + 0.28F * Mth.sin((Util.getMillis() % 1600L) / 1600.0F * Mth.TWO_PI));
                    int accent = TrainHudChrome.withAlpha(brassHi, pulse);
                    graphics.fill(baseX + 2, rowY + 1, baseX + 2 + ACCENT_W, rowY + ROW_H - 2, accent);
                }
                int nameColor = passiveRow
                        ? TrainHudChrome.TEXT_MUTED
                        : (r == selectedIdx ? TrainHudChrome.TEXT_PRIMARY : unselectedNameCol);
                int textY = rowY + (ROW_H - client.font.lineHeight) / 2 + 1;
                TrainHudChrome.drawSafeString(graphics, client.font, names[r], textX, textY, nameColor, true);
                if (states[r] != null) {
                    int stateW = client.font.width(states[r]);
                    TrainHudChrome.drawSafeString(
                            graphics, client.font, states[r],
                            baseX + panelW - PAD - stateW, textY, stateColors[r], true);
                }
                if (cooldownProgress[r] >= 0.0F) {
                    int trackX0 = textX;
                    int trackX1 = baseX + panelW - PAD;
                    int trackY = rowY + ROW_H - 2;
                    graphics.fill(trackX0, trackY, trackX1, trackY + 1, TrainHudChrome.GROOVE_BG);
                    int fillX1 = trackX0 + Math.round((trackX1 - trackX0) * cooldownProgress[r]);
                    if (fillX1 > trackX0) {
                        graphics.fill(trackX0, trackY, fillX1, trackY + 1, brass);
                    }
                }
            }
        });
    }
}
