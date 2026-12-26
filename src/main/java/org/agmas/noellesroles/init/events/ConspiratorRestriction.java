// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init.events;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.combat.IdentityRestrictions;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.rules.ReplayRules;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

/** Owns only identity visibility. Camera, movement and other sources have separate lifetimes. */
public final class ConspiratorRestriction {
    private static final String SOURCE = "noellesroles:conspirator_identity_hidden";

    private ConspiratorRestriction() {}

    static void register() {
        IdentityRestrictions.register(SOURCE);
        PlayerEliminationEvents.AFTER_REVIVE.register(player -> {
            // A rollback revives players one by one. Never release observers midway through a batch.
            apply(player, false);
            if (SREGameWorldComponent.KEY.get(player.level()).isRole(player.getUUID(), ModRoles.CONSPIRATOR)) {
                refresh(player.serverLevel());
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(ConspiratorRestriction::refresh);
        // Role packets can be built during joins, world transfers or silent role changes, before the next tick.
        ReplayRules.cantSendReplay.add(viewer -> GameUtils.isPlayerSpectator(viewer)
                && active(viewer.serverLevel()));
    }

    static boolean active(ServerLevel level) {
        var game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || game.getGameStatus() == SREGameWorldComponent.GameStatus.STOPPING) return false;
        var refugee = RefugeeComponent.KEY.get(level);
        var online = level.getServer().getPlayerList();
        if (!refugee.players_stats.isEmpty()) {
            // The saved entries outlive isAnyRevivals until the last player has actually been restored.
            for (var entry : refugee.players_stats.entrySet()) {
                var saved = entry.getValue();
                if (saved.isAlive() && ModRoles.CONSPIRATOR.identifier().equals(saved.roleId())
                        && online.getPlayer(entry.getKey()) != null) return true;
            }
        }
        // A victim in /rest may temporarily be in a different dimension from the match.
        for (var entry : game.roleView().entrySet()) {
            if (entry.getValue() != ModRoles.CONSPIRATOR) continue;
            var player = online.getPlayer(entry.getKey());
            if (player == null) continue;
            if (player.level() == level && GameUtils.isPlayerAliveAndSurvival(player)) return true;
            if (player.level() != level && !PlayerEliminationEvents.IS_RESTING.invoker().matches(player)) continue;
            var defib = DefibrillatorComponent.KEY.getNullable(player);
            if (defib != null && defib.isDead && GameUtils.isPlayerSpectator(player)) return true;
            if (PlayerEliminationEvents.CAN_REVIVE_IN_ROLE.invoker().matches(player)) return true;
        }
        return false;
    }

    public static void refresh(ServerLevel level) {
        boolean hidden = active(level);
        for (var player : level.players()) {
            apply(player, hidden && GameUtils.isPlayerSpectator(player));
        }
    }

    static void apply(ServerPlayer viewer, boolean hidden) {
        var penalty = DeathPenaltyComponent.KEY.getNullable(viewer);
        if (penalty == null) {
            if (!hidden) return;
            penalty = DeathPenaltyComponent.KEY.getOrCreate(viewer);
        }
        if (penalty.identityRestrictions.includes(SOURCE) == hidden) return;
        penalty.identityRestrictions.set(SOURCE, hidden);
        if (hidden) {
            var message = Component.translatable("message.noellesroles.penalty.limit.god_job_couple")
                    .withStyle(ChatFormatting.RED);
            viewer.sendSystemMessage(message);
            viewer.displayClientMessage(message, true);
        } else if (GameUtils.isPlayerSpectator(viewer) && !penalty.hasPenalty()
                && SREGameWorldComponent.KEY.get(viewer.level()).isRunning()) {
            viewer.displayClientMessage(Component.translatable("message.noellesroles.penalty.unlimit")
                    .withStyle(ChatFormatting.GREEN), true);
        }
    }
}
