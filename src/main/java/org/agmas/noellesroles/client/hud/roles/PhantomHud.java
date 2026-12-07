// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
public class PhantomHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PHANTOM_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            if (client.player.hasEffect(ModEffects.SKILL_BANED))
                return;
            var ability = SREAbilityPlayerComponent.KEY.get(client.player);
            int cooldownTicks = ability.cooldown;
            var font = client.font;
            int screenWidth = context.guiWidth();
            int screenHeight = context.guiHeight();
            Component skillName = Component.translatable("skill.noellesroles.phantom.invisibility");
            Component skillLine;
            int skillColor;
            if (cooldownTicks <= 0) {
                skillLine = skillName.copy().append(Component.literal("  ")).append(
                        Component.translatable("hud.sre.skill.ready"));
                skillColor = 0xFF55FF55;
            } else {
                skillLine = skillName.copy().append(Component.literal("  ")).append(
                        Component.translatable("hud.sre.skill.cooldown", String.format("%.1f", cooldownTicks / 20.0F)));
                skillColor = 0xFFFF7755;
            }
            int baseY = screenHeight - font.lineHeight - 12 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            context.drawString(font, skillLine, screenWidth - font.width(skillLine) - 12, baseY, skillColor);
            var invisibility = client.player.getEffect(MobEffects.INVISIBILITY);
            if (invisibility == null || invisibility.getDuration() <= 0) { return; }
            Component line = Component.translatable("tip.phantom.activing", invisibility.getDuration() / 20,
                    Component.keybind("key.noellesroles.ability"));
            int drawY = baseY - font.lineHeight - 2;
            context.drawString(font, line, context.guiWidth() - font.width(line) - 12, drawY, 0xFFAA4444);
        });
    }
}
