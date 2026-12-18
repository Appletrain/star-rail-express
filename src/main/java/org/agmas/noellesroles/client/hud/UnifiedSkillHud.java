// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;

import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;

/** Supplies automatic skill and passive rows to the same panel as role-specific details. */
@Environment(EnvType.CLIENT)
public final class UnifiedSkillHud {
    private UnifiedSkillHud() {
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, deltaTracker) -> {
            if (HudVisibilityGate.suppressed(HudVisibilityGate.Layer.SKILLS)) return;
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
            var ability = SREAbilityPlayerComponent.KEY.getNullable(client.player);
            if (ability == null) {
                return;
            }

            int brassHi = TrainHudChrome.activeBrassHi();

            List<RoleSkill.Definition> selectable = RoleSkill.getSelectableDefinitions(role);
            RoleSkill.Definition selectedDef = selectable.isEmpty() ? null
                    : selectable.get(Mth.clamp(ability.getSelectedSkill(), 0, selectable.size() - 1));
            for (int i = 0; i < skills.size(); i++) {
                RoleSkill.Definition skill = skills.get(i);
                if (!visible(skill.id(), skill.showOnHud())) {
                    continue;
                }
                SREAbilityPlayerComponent.SkillState state = ability.getSkillState(skill.id());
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
                SKILLS.skill(name, stateText, stateColor, skill.equals(selectedDef), progress);
            }

            if (!passives.isEmpty()) {
                Component passiveLine = Component.translatable("hud.sre.passive_label");
                for (int i = 0; i < passives.size(); i++) {
                    passiveLine = passiveLine.copy().append(Component.translatable(passives.get(i).nameKey()));
                    if (i < passives.size() - 1) {
                        passiveLine = passiveLine.copy().append(Component.literal(" · "));
                    }
                }
                SKILLS.passive(passiveLine);
            }
        });
    }

    private static final java.util.List<java.util.function.BiPredicate<net.minecraft.resources.ResourceLocation, Boolean>> filters = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerSkillFilter(java.util.function.BiPredicate<net.minecraft.resources.ResourceLocation, Boolean> filter) {
        filters.add(filter);
    }
    private static boolean visible(net.minecraft.resources.ResourceLocation id, boolean original) {
        for (var filter : filters) original = filter.test(id, original);
        return original;
    }
}
