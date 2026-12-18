// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.neutral.voice_changer.VoiceChangerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class VoiceChangerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.VOICE_CHANGER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) { return; }
            VoiceChangerPlayerComponent vc = VoiceChangerPlayerComponent.KEY.getNullable(client.player);
            if (vc == null) return;
            MobEffect effect = VoiceChangerPlayerComponent.VOICE_EFFECTS.get(vc.currentVoiceType).value();
            int level = vc.currentVoiceLevel + 1;
            Component line = Component.translatable("tip.voice_changer",
                    Component.translatable(effect.getDescriptionId()), level);
            SKILLS.line(line, 0xADD8E6);
        });
    }
}
