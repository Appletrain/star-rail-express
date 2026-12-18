// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class NostalgistHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.NOSTALGIST_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            if (client.player == null)
                return;
            final var comp = NostalgistPlayerComponent.KEY.getNullable(client.player);
            if (comp == null)
                return;
            MutableComponent content;
            if (comp.inBackWorld && !comp.converted) {
                content = Component.translatable("hud.noellesroles.nostalgist.back_world", comp.aliveKillerCount);
            } else { content = Component.translatable("hud.noellesroles.nostalgist.manifest"); }
            SKILLS.line(content, ModRoles.NOSTALGIST.color());
        });
    }
}
