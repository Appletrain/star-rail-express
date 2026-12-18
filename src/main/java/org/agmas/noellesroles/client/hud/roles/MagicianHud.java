// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.function.BiConsumer;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
public class MagicianHud {
    public static void register() {
        final BiConsumer<FakeGuiGraphics, DeltaTracker> magicianHud = (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (SREClient.isPlayerSpectator()) { return; }
            SRERole magicianRole = TMMRoles.ROLES.get(ModRoles.MAGICIAN_ID);
            if (magicianRole == null) { return; }
            var magicianComponent = ModComponents.MAGICIAN.getNullable(client.player);
            if (magicianComponent == null) { return; }
            ResourceLocation disguiseId = magicianComponent.getDisguiseRoleId();
            if (disguiseId == null) { return; }
            Component roleText = Component.translatable("announcement.star.role." + disguiseId.getPath());
            Component fullText = Component.translatable("message.magician.cosplay", roleText).withStyle(ChatFormatting.GOLD);
            SKILLS.line(fullText, 0xFFD700);
        };
        RoleHudRenderCallback.EVENT.register(THLostForestRoles.KAGUYA_ID, magicianHud);
        RoleHudRenderCallback.EVENT.register(ModRoles.MAGICIAN_ID, magicianHud);
    }
}
