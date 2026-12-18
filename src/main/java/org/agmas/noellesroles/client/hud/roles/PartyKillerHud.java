// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.killer.party.PartyPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
public class PartyKillerHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PARTY_KILLER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator())
                return;
            if (!SREClient.isPlayerAliveAndInSurvival()) return;
            PartyPlayerComponent partyComponent = PartyPlayerComponent.KEY.getNullable(client.player);
            if (partyComponent == null) return;
            int threshold = partyComponent.getThreshold();
            int currentCount = partyComponent.getCount();
            Component countText = Component.translatable("hud.noellesroles.party_killer.count", currentCount, threshold);
            int countColor = currentCount >= threshold ? CommonColors.GREEN : CommonColors.YELLOW;
            SKILLS.line(countText, countColor);
        });
    }
}
