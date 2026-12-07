// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.client.AgentListenStepHandler;
import org.joml.Vector3f;
import static org.agmas.noellesroles.client.AgentListenStepHandler.*;
public class DetectivePassiveHud {
    public static void register() {
        HudRenderCallback.EVENT.register((guiGraphics, deltaTracker) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null)
                return;
            if (!AgentListenStepHandler.canUseListenPassive(mc.player))
                return;
            if (SREClient.isPlayerSpectator())
                return;
            var playerPos = mc.player.getPosition(deltaTracker.getGameTimeDeltaPartialTick(true));
            int frameIndex = (tick / FRAME_DURATION) % FRAME_COUNT;
            float minScale = 0.1f;
            float maxScale = 1f;
            double maxDis = 25;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            PoseStack poseStack = guiGraphics.pose();
            for (int i = soundInfos.size() - 1; i >= 0; i--) {
                AgentListenStepHandler.SoundInfo info = soundInfos.get(i);
                Vector3f screen = worldToScreen(info.pos.x, info.pos.y, info.pos.z);
                if (Float.isNaN(screen.x))
                    continue;
                poseStack.pushPose();
                int x = (int) screen.x;
                int y = (int) screen.y;
                int drawX = -FRAME_WIDTH / 2;
                int drawY = -FRAME_HEIGHT / 2;
                double distance = playerPos.distanceTo(info.pos);
                float dynamicScale;
                if (distance <= 0.1d) {
                    dynamicScale = maxScale;
                } else { dynamicScale = minScale + (maxScale - minScale) * (float) Math.pow(1 - distance / maxDis, 2); }
                poseStack.translate(x, y, 0);
                poseStack.scale(dynamicScale, dynamicScale, 1.0f);
                guiGraphics.blit(ECHO_TEX, drawX, drawY, frameIndex * FRAME_WIDTH, 0, FRAME_WIDTH, FRAME_HEIGHT,
                        FRAME_WIDTH * FRAME_COUNT, FRAME_HEIGHT);
                poseStack.popPose();
                if (mc.level.getGameTime() - info.time > 20) { soundInfoPool.push(soundInfos.remove(i)); }
            }
            RenderSystem.disableBlend();
            tick++;
        });
    }
}
