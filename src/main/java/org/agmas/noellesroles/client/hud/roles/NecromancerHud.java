// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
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
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 10;
            int y = screenHeight - 20 - org.agmas.noellesroles.client.hud.CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;
            Font textRenderer = client.font;
            if (pc.cooldown > 0) {
                int cdSeconds = (int) pc.getCooldownSeconds();
                Component cdText = Component.translatable("hud.necromancer.cooldown", cdSeconds);
                context.drawString(textRenderer, cdText, x - textRenderer.width(cdText), y, CommonColors.RED);
            } else {
                Component readyText = Component.translatable("hud.necromancer.available", nc.getAvailableRevives());
                context.drawString(textRenderer, readyText, x - textRenderer.width(readyText), y, CommonColors.GREEN);
            }
        };
        RoleHudRenderCallback.EVENT.register(BounsRoles.CAT_NECROMANCER.identifier(), necoConsumer);
        RoleHudRenderCallback.EVENT.register(SERoles.NECROMANCER.identifier(), necoConsumer);
    }
}
