// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class ImitatorHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.IMITATOR_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            if (SREClient.isPlayerSpectator()) return;
            if (!SREClient.isPlayerAliveAndInSurvival()) return;
            ImitatorPlayerComponent comp = ImitatorPlayerComponent.KEY.getNullable(client.player);
            if (comp == null) return;
            Component toggleText = Component.translatable("hud.imitator.toggle_slot",
                    NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage());
            SKILLS.line(toggleText, 0xAAAAAA);
            Component title = Component.translatable("role.noellesroles.imitator")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
            SKILLS.line(title, 0xAA0000);
            if (comp.isCopyMode) {
                if (comp.copyActionCooldown > 0) {
                    Component cdText = Component.translatable("hud.noellesroles.imitator.copy_mode_cooldown",
                            String.format("%.0f", comp.copyActionCooldown / 20.0f));
                    SKILLS.line(cdText, CommonColors.RED);
                } else {
                    Component modeText = Component.translatable("hud.noellesroles.imitator.copy_mode_ready");
                    SKILLS.line(modeText, 0xFFFF55);
                }
            } else {
                Component readyText = Component.translatable("hud.noellesroles.imitator.ready",
                        NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
                SKILLS.line(readyText, CommonColors.GREEN);
            }
            if (comp.isCharging) {
                int pct = (int) ((float) comp.chargeTicks / ImitatorPlayerComponent.MAX_CHARGE_TICKS * 100);
                Component chargeText = Component.translatable("hud.noellesroles.imitator.charging", pct);
                SKILLS.line(chargeText, 0xFFAA00);
            }
            if (comp.imitBoxerInvulnTicks > 0) {
                Component boxerText = Component.translatable("hud.noellesroles.imitator.boxer_shield",
                        String.format("%.1f", comp.imitBoxerInvulnTicks / 20.0f));
                SKILLS.line(boxerText, 0xFFD700);
            }
            if (comp.tempCopiedRoleId != null) {
                String roleName = Component.translatable("announcement.star.role." + comp.tempCopiedRoleId.getPath()).getString();
                int tempCd = comp.tempSkillCooldown;
                String cdStr = tempCd > 0 ? " [" + ((tempCd + 19) / 20) + "s]" : "";
                boolean isTempActive = comp.useTemp;
                String prefix = isTempActive ? "▶ " : "  ";
                Component tempText = Component.translatable("hud.noellesroles.imitator.temp_ability",
                        prefix + roleName, comp.tempCopiedUsesRemaining + cdStr);
                SKILLS.line(tempText, isTempActive ? 0x55FF55 : 0xAAFFAA);
            }
            if (comp.imitRecallerPlaced) {
                Component recText = Component.translatable("hud.noellesroles.imitator.recaller_marked");
                SKILLS.line(recText, 0x87CEEB);
            }
            Component slotTitle = Component.translatable("hud.noellesroles.imitator.slots").withStyle(ChatFormatting.GRAY);
            SKILLS.line(slotTitle, 0xAAAAAA);
            if (comp.isCopyMode) {
                SKILLS.line(Component.translatable("hud.noellesroles.imitator.copy_mode_slot"), 0xFFFF55);
            } else {
                SKILLS.line(Component.translatable("hud.noellesroles.imitator.copy_mode_slot_inactive"), 0x777755);
            }
            for (int i = 0; i < ImitatorPlayerComponent.MAX_SLOTS; i++) {
                ResourceLocation slotRole = comp.getSlotRoleId(i);
                boolean isActiveSlot = !comp.useTemp && (i == comp.activeSlotIndex);
                int color;
                Component slotText;
                if (slotRole != null) {
                    String name = Component.translatable("announcement.star.role." + slotRole.getPath()).getString();
                    int cd = comp.getSlotCooldown(i);
                    String cdStr = cd > 0 ? " [" + ((cd + 19) / 20) + "s]" : "";
                    String slotPrefix = isActiveSlot ? "> " : "  ";
                    slotText = Component.literal(slotPrefix + (i + 1) + ": " + name + " [∞]" + cdStr);
                    color = isActiveSlot ? (cd > 0 ? 0xFFAA00 : 0x55FF55) : 0xCCCCCC;
                } else {
                    String slotPrefix = isActiveSlot ? "> " : "  ";
                    slotText = Component.translatable("hud.noellesroles.imitator.slot_empty_short", slotPrefix + (i + 1));
                    color = isActiveSlot ? 0x888888 : 0x555555;
                }
                SKILLS.line(slotText, color);
            }
        });
    }
}
