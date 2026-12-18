// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block_entity.PlateTrayBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMParticles;
import io.wifi.starrailexpress.internal.BuiltinRoleClientHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

final class RoleClientEffects implements BuiltinRoleClientHooks {
    @Override public int displayTime(int time) {
        var client = Minecraft.getInstance();
        return client != null && client.player != null && client.player.hasEffect(ModEffects.TIME_STOP)
                ? TimeStopEffect.freezeStatedTime : time;
    }

    @Override public boolean showTrayParticles(Level level, BlockPos pos, PlateTrayBlockEntity tray) {
        if (tray.getPoisoner() == null && tray.getArmorer() == null) return false;
        var viewer = Minecraft.getInstance().player;
        if (viewer == null || SREClient.gameComponent == null) return false;
        var role = SREClient.gameComponent.getRole(viewer);
        if (role == null) return false;
        String id = role.identifier().getPath();
        boolean bartender = id.equals(ModRoles.BARTENDER.identifier().getPath());
        if (tray.getPoisoner() != null && (bartender || id.equals(ModRoles.POISONER.identifier().getPath())
                || (SREGameWorldComponent.isKillerTeamRoleStatic(role) && hasLivingPoisoner(level)))) {
            level.addParticle(TMMParticles.POISON, true, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0.15, 0);
            return true;
        }
        if (tray.getArmorer() != null && bartender) {
            level.addParticle(ParticleTypes.EFFECT, true, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0.15, 0);
            return true;
        }
        return false;
    }

    private static boolean hasLivingPoisoner(Level level) {
        var players = level.players();
        for (int i = 0, n = players.size(); i < n; i++) {
            var player = players.get(i);
            if (GameUtils.isPlayerAliveAndSurvival(player)
                    && SREClient.gameComponent.isRole(player, ModRoles.POISONER)) return true;
        }
        return false;
    }
}
