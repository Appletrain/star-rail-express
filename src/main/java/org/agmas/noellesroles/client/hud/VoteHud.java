// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;
import io.wifi.starrailexpress.client.InputHandler;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
public class VoteHud {
    public static void register() {
        CommonHudRenderCallback.EVENT.register((guiGraphics, deltaTracker)->{
            if(!ClientVoteCache.isActive()){ return; }
            int bgWidth = 300;
            int x = (guiGraphics.guiWidth() - bgWidth) / 2;
            int y = 50;
            final var client = Minecraft.getInstance();
            final var font = client.font;
            String keyBindName = InputHandler.getOpenVotingScreenKeybind().getTranslatedKeyMessage().getString();
            Component subtitle = Component.translatable("gui.sre.vote.subtitle", keyBindName);
            int titleWidth = font.width(subtitle);
            int titleX = x + (bgWidth - titleWidth) / 2;
            int titleY = y + 5;
            guiGraphics.drawString(font, subtitle, titleX, titleY, 0xFFFFFFFF, false);
            int remaing = ClientVoteCache.getRemainingSeconds();
            Component timerText = Component.translatable("gui.sre.vote.remaing_time", remaing);
            int timerWidth = font.width(timerText);
            int timerX = x + (bgWidth - timerWidth) / 2;
            int timerY = y + 20;
            guiGraphics.drawString(font, timerText, timerX, timerY, 0xFFFFFF00, false);
            Component presetText = Component.translatable("gui.sre.vote.title", ClientVoteCache.getTitle());
            int presetWidth = font.width(presetText);
            int presetX = x + (bgWidth - presetWidth) / 2;
            int presetY = y + 35;
            guiGraphics.drawString(font, presetText, presetX, presetY, 0xFFFFA500, false);
        });
    }
}
