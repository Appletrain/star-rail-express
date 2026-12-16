// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.jester;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.HudMoodRenderer;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(HudMoodRenderer.class)
public class JesterMoodRenderer {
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
    private static final ResourceLocation JESTER_MOOD = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
            "hud/mood_jester");

    @Inject(method = "renderKiller", at = @At("HEAD"), cancellable = true)
    private static void jesterMood(Font textRenderer, FakeGuiGraphics context, int color, SRERole role, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(mc.player.level());
        if (gameWorldComponent.isRole(mc.player, ModRoles.JESTER)
                || gameWorldComponent.isRole(mc.player, ModRoles.MONOKUMA)) {
            HudMoodRenderer.renderDisguisedRoleMoodGauge(textRenderer, context, ModRoles.JESTER.color(), role);
            ci.cancel();
        }
    }
}
