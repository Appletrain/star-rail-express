// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.dream.client;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.killer.dream.DreamPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
@Environment(EnvType.CLIENT)
public class DreamClientHandler {
    private static final int BAR_WIDTH = 60;
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var player = client.player;
            if (player == null || client.isPaused() || !player.isAlive() || player.isSpectator()
                    || !player.hasEffect(ModEffects.TREMBLE)) {
                return;
            }
            float t = player.tickCount;
            float yawDrift = (Mth.sin(t * 0.11f) + 0.6f * Mth.sin(t * 0.23f + 1.7f)) * 0.35f;
            float pitchDrift = (Mth.cos(t * 0.13f + 0.5f) + 0.6f * Mth.sin(t * 0.19f)) * 0.22f;
            player.turn(yawDrift / 0.15f, pitchDrift / 0.15f);
        });
        OnRenderRoleName.RENDER_PLAYER_EXTRA.register((self, target, context, tickCounter, renderer) -> {
            if (self == null || target == null || self.level() == null || target.isSpectator()) { return; }
            long gameTime = self.level().getGameTime();
            DreamHealthComponent health = DreamHealthComponent.KEY.getNullable(target);
            if (health == null || !health.shouldShowBar(gameTime)) { return; }
            int current = health.getEffectiveHealth(gameTime);
            int max = DreamHealthComponent.maxHealth();
            float ratio = Mth.clamp(current / (float) max, 0f, 1f);
            context.pose().translate(0, 20, 0);
            int y = 0;
            int half = BAR_WIDTH / 2;
            context.fill(-half - 1, y - 1, half + 1, y + 4, 0xAA000000);
            context.fill(-half, y, -half + (int) (BAR_WIDTH * ratio), y + 3, 0xFFD32F2F);
            Component text = Component.literal(current + " / " + max);
            context.drawString(renderer, text, -renderer.width(text) / 2, y + 6, 0xFFFF6B6B);
            context.pose().translate(0, 16, 0);
        });
    }
    public static boolean isAnyDreamBerserk() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || io.wifi.starrailexpress.client.SREClient.gameComponent == null
                || !io.wifi.starrailexpress.client.SREClient.gameComponent.isRunning()) {
            return false;
        }
        for (Player p : client.level.players()) {
            if (io.wifi.starrailexpress.client.SREClient.gameComponent.isRole(p, org.agmas.noellesroles.role.ModRoles.DREAM)
                    && io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(p)
                    && DreamPlayerComponent.isBerserk(p)) {
                return true;
            }
        }
        return false;
    }
}
