// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.role.BounsRoles;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
import java.util.function.BiConsumer;
@Environment(EnvType.CLIENT)
public class NecromancerHud {
    public static void register() {
        BiConsumer<FakeGuiGraphics, DeltaTracker> necoConsumer = (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.level == null || client.player == null) {
                return;
            }
            var nc = NecromancerComponent.KEY.getNullable(client.level);
            var pc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
            if (nc == null || pc == null) {
                return;
            }
            if (pc.cooldown > 0) {
                int cdSeconds = (int) pc.getCooldownSeconds();
                Component cdText = Component.translatable("hud.necromancer.cooldown", cdSeconds);
                SKILLS.line(cdText, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.necromancer.available", nc.getAvailableRevives());
                SKILLS.line(readyText, CommonColors.GREEN);
            }
        };
        RoleHudRenderCallback.EVENT.register(BounsRoles.CAT_NECROMANCER.identifier(), necoConsumer);
        RoleHudRenderCallback.EVENT.register(SERoles.NECROMANCER.identifier(), necoConsumer);
    }
}
