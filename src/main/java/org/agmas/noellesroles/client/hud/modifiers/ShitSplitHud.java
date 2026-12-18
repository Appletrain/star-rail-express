// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.modifiers;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
public class ShitSplitHud {
    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, deltaTracker) -> splitPersonalityHud(Minecraft.getInstance().player));
    }
    private static void splitPersonalityHud(LocalPlayer clientPlayer) {
        if (clientPlayer == null)
            return;
        var component = SplitPersonalityComponent.KEY.getNullable(clientPlayer);
        if (component == null || component.getMainPersonality() == null || component.getSecondPersonality() == null) { return; }
        if (SREClient.isPlayerSpectatingOrCreative() && component.isDeath()) { return; }
        SKILLS.line(Component.translatable("announcement.star.modifier.stupid_express.split_personality"), 0xFFFF55);
        renderPersonalityStatus(component);
        renderSwitchTimer(component);
        renderRevivalTimer(component);
        renderOtherPersonalityInfo(component, clientPlayer);
        renderChoiceStatus(component);
    }
    private static void renderPersonalityStatus(SplitPersonalityComponent component) {
        MutableComponent statusText;
        int color;
        if (component.isCurrentlyActive()) {
            statusText = Component.translatable("hud.stupid_express.split_personality.status", Component
                    .translatable("hud.stupid_express.split_personality.incontrol").withStyle(ChatFormatting.AQUA));
            color = 0xFFFF55;
        } else {
            statusText = Component.translatable("hud.stupid_express.split_personality.status", Component
                    .translatable("hud.stupid_express.split_personality.spec").withStyle(ChatFormatting.DARK_GRAY));
            color = 0x888888;
        }
        SKILLS.line(statusText, color);
    }
    private static void renderSwitchTimer(SplitPersonalityComponent component) {
        long remaining = component.canSwitch() ? 0 : (1200 - (component.getBaseTickCounter())) / 20;
        if (remaining < 0)
            remaining = 0;
        if (remaining > 0) {
            MutableComponent timerText = Component
                    .translatable("hud.stupid_express.split_personality.switch_cooldown", remaining,
                            Component.keybind("key.stupid_express.switch_personality").withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.BLUE);
            SKILLS.line(timerText, 0x99BBFF);
        }
    }
    private static void renderRevivalTimer(SplitPersonalityComponent component) {
        if (component.getTemporaryRevivalStartTick() <= 0)
            return;
        long remaining = (component.getTemporaryRevivalStartTick()) / 20;
        if (remaining < 0)
            remaining = 0;
        MutableComponent timerText = Component.translatable("hud.stupid_express.split_personality.death_countdown",
                        Component.literal(remaining + "").withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GREEN);
        SKILLS.line(timerText, 0x55FF55);
    }
    private static void renderOtherPersonalityInfo(SplitPersonalityComponent component, LocalPlayer currentPlayer) {
        var clientLevel = currentPlayer.level();
        Player otherPersonality = component.isMainPersonality()
                ? clientLevel.getPlayerByUUID(component.getSecondPersonality())
                : clientLevel.getPlayerByUUID(component.getMainPersonality());
        if (otherPersonality != null) {
            MutableComponent otherStatus = component.isCurrentlyActive()
                    ? Component.translatable("hud.stupid_express.split_personality.spec").withStyle(ChatFormatting.DARK_GRAY)
                    : Component.translatable("hud.stupid_express.split_personality.incontrol").withStyle(ChatFormatting.YELLOW);
            MutableComponent otherText = Component.translatable("hud.stupid_express.split_personality.partner_with_argu",
                    otherPersonality.getName(), otherStatus.withStyle(ChatFormatting.GRAY));
            SKILLS.line(otherText, 0xAAAAAA);
        }
    }
    private static void renderChoiceStatus(SplitPersonalityComponent component) {
        MutableComponent choiceText;
        int choiceColor;
        if (component.isMainPersonality()) {
            choiceText = component.getMainPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                            ? Component.translatable("hud.stupid_express.split_personality.choice_now", Component
                                            .translatable("hud.stupid_express.split_personality.sacrifice")
                                            .withStyle(ChatFormatting.DARK_GREEN)).withStyle(ChatFormatting.WHITE)
                            : Component.translatable("hud.stupid_express.split_personality.choice_now", Component.translatable(
                                            "hud.stupid_express.split_personality.betray").withStyle(ChatFormatting.DARK_RED))
                                    .withStyle(ChatFormatting.WHITE);
            choiceColor = component.getMainPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                            ? 0x00FF00
                            : 0xFF0000;
        } else {
            choiceText = component.getSecondPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                            ? Component.translatable("hud.stupid_express.split_personality.choice_now", Component
                                            .translatable("hud.stupid_express.split_personality.sacrifice")
                                            .withStyle(ChatFormatting.DARK_GREEN)).withStyle(ChatFormatting.WHITE)
                            : Component.translatable("hud.stupid_express.split_personality.choice_now", Component.translatable(
                                            "hud.stupid_express.split_personality.betray").withStyle(ChatFormatting.DARK_RED))
                                    .withStyle(ChatFormatting.WHITE);
            choiceColor = component.getSecondPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                            ? 0x00FF00
                            : 0xFF0000;
        }
        SKILLS.line(choiceText, choiceColor);
    }
}
