// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.game.roles.innocence.fool.ExecutionerGunItem;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
public abstract class FoolHud {
    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            LocalPlayer player = client.player;
            if (player == null || client.level == null) return;
            if (SREClient.isPlayerSpectator()) return;
            if (SREClient.gameComponent != null && SREClient.gameComponent.isRole(player, ModRoles.THE_FOOL)) return;
            if (!player.hasEffect(ModEffects.TAROT_ASSEMBLY)) return;
            FoolPlayerComponent comp = FoolPlayerComponent.KEY.getNullable(player);
            if (comp == null || !comp.voteInProgress || comp.voteEndTick <= 0) return;
            long remainingTicks = Math.max(0, comp.voteEndTick - client.level.getGameTime());
            Component meetingText = Component.translatable("hud.noellesroles.fool.member_meeting_active", remainingTicks / 20);
            Component hintText = Component.translatable("hud.noellesroles.fool.member_vote_hint");
            Font renderer = client.font;
            int x = 10;
            int y = context.guiHeight() - 62;
            context.drawString(renderer, meetingText, x, y, 0xFFD700);
            context.drawString(renderer, hintText, x, y + 12, 0xFFF2A8);
        });
        RoleHudRenderCallback.EVENT.register(ModRoles.THE_FOOL_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            final LocalPlayer player = client.player;
            if (player == null) return;
            FoolPlayerComponent comp = FoolPlayerComponent.KEY.getNullable(player);
            if (comp == null) return;
            boolean hasGun = ExecutionerGunItem.hasExecutionerGun(player);
            boolean active = comp.hasActiveHeretic(player.level().getGameTime())
                    && player.connection.getPlayerInfo(comp.hereticTarget) != null;
            String status = !hasGun ? "hud.noellesroles.fool.gun_missing"
                    : active ? "hud.noellesroles.fool.gun_ready" : "hud.noellesroles.fool.gun_inactive";
            Component bulletText = Component.translatable("hud.noellesroles.fool.gun", Component.translatable(status));
            SKILLS.line(bulletText, !hasGun ? 0xFF5555 : active ? 0x55FF55 : 0xFFAA00);
            Component memberText = Component.translatable("hud.noellesroles.fool.tarot_members", comp.tarotMembers.size());
            SKILLS.line(memberText, 0xFFAA00);
            if (active) {
                var info = client.player.connection.getPlayerInfo(comp.hereticTarget);
                String name = info != null ? info.getProfile().getName() : "???";
                Component hereticText = Component.translatable("hud.noellesroles.fool.heretic", name);
                SKILLS.line(hereticText, 0xFF0000);
            }
            if (comp.inMeeting) {
                long gameTime = client.level != null ? client.level.getGameTime() : 0;
                long remainingTicks = Math.max(0, comp.meetingEndTick - gameTime);
                Component meetingText = Component.translatable("hud.noellesroles.fool.meeting_active", remainingTicks / 20);
                SKILLS.line(meetingText, 0xFFD700);
                if (comp.voteInProgress && comp.voteEndTick > 0 && comp.voteEndTick != comp.meetingEndTick) {
                    long voteRemainingTicks = Math.max(0, comp.voteEndTick - gameTime);
                    Component voteText = Component.translatable("hud.noellesroles.fool.vote_active", voteRemainingTicks / 20);
                    SKILLS.line(voteText, 0xFFAA55);
                }
            }
            if (comp.tarotCooldownEndTick > 0) {
                long gameTime = client.level != null ? client.level.getGameTime() : 0;
                long remaining = Math.max(0, (comp.tarotCooldownEndTick - gameTime) / 20);
                if (remaining > 0) {
                    Component cdText = Component.translatable("hud.noellesroles.fool.cooldown", remaining);
                    SKILLS.line(cdText, 0xAAAAAA);
                }
            }
            if (comp.protectionSource != null) {
                var info = client.player.connection.getPlayerInfo(comp.protectionSource);
                String name = info != null ? info.getProfile().getName() : "???";
                Component protText = Component.translatable("hud.noellesroles.fool.protection", name);
                SKILLS.line(protText, 0x55FF55);
            }
        });
    }
}
