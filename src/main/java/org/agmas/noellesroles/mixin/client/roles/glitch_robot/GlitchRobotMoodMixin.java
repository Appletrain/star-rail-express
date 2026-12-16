// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.glitch_robot;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(HudMoodRenderer.class)
public class GlitchRobotMoodMixin {
    @Shadow
    public static float moodOffset;
    @Shadow
    public static float moodTextWidth;
    @Shadow
    public static float moodRender;
    @Shadow
    public static float moodAlpha;
    @Shadow
    public static Random random;

    @Unique
    private static final ResourceLocation CIVILIAN_MOOD = HudMoodRenderer.MOOD_HAPPY;

    @Inject(method = "renderKiller", at = @At("HEAD"), cancellable = true)
    private static void glitchRobotMood(Font textRenderer, FakeGuiGraphics context, int color, SRERole role, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(mc.player.level());
        if (gameWorldComponent.isRole(mc.player, ModRoles.GLITCH_ROBOT)) {
            HudMoodRenderer.renderDisguisedRoleMoodGauge(textRenderer, context, ModRoles.GLITCH_ROBOT.color(), role);
            ci.cancel();
        }
    }
}
