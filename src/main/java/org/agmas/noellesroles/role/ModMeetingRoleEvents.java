// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;
import io.wifi.starrailexpress.event.MeetingStartEvent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.MeetingVoteOutEvent;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.meeting.MeetingApi;
import net.exmo.sre.meeting.MeetingManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
public class ModMeetingRoleEvents {
    private static boolean registered;
    public static void register() {
        if (registered) return;
        registered = true;
        OnPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (!(player instanceof ServerPlayer sp)) return;
            var game = SREGameWorldComponent.KEY.getNullable(sp.serverLevel());
            if (game == null || !game.isRunning()) return;
            if (!game.isRole(sp, ModMeetingRoles.CANADA_GOOSE)) return;
            var refugee = RefugeeComponent.KEY.getNullable(sp.serverLevel());
            if (refugee != null && refugee.isAnyRevivals) return;
            if (!(killer instanceof ServerPlayer reporter) || reporter.getUUID().equals(sp.getUUID())) return;
            MeetingApi.startMeeting(sp.serverLevel(), reporter, sp.getGameProfile().getName(), true);
        });
        MeetingVoteOutEvent.EVENT.register((level, player) -> {
            var game = SREGameWorldComponent.KEY.getNullable(level);
            if (game != null && game.isRole(player, ModMeetingRoles.DUMMY_BIRD)) {
                RoleUtils.customWinnerWin(level, GameUtils.WinStatus.CUSTOM,
                        ModMeetingRoles.DUMMY_BIRD.identifier().toString(), java.util.OptionalInt.of(ModMeetingRoles.DUMMY_BIRD.color()));
                return false;
            }
            return true;
        });
        MeetingVoteOutEvent.EVENT.register((level, player) -> {
            var game = SREGameWorldComponent.KEY.getNullable(level);
            if (game != null && game.isRole(player, ModMeetingRoles.POLITICIAN)) { return false; }
            return true;
        });
        OnGameTrueStarted.EVENT.register(ModMeetingRoleEvents::refreshAllMeetingRoleModifiers);
        MeetingStartEvent.EVENT.register((level, reporter) -> {
            var game = SREGameWorldComponent.KEY.get(level);
            int weight = politicianWeight(countAlive(level));
            for (ServerPlayer voter : level.players()) {
                if (game.isRole(voter, ModMeetingRoles.POLITICIAN) && GameUtils.isPlayerAliveAndSurvival(voter)) {
                    MeetingManager.setVoteWeight(voter, weight);
                }
            }
        });
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (player == null || role == null) return;
            applyRoleModifiers(player, role, countAlive(player.serverLevel()));
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (!(player instanceof ServerPlayer sp) || role == null) return;
            clearRoleModifiers(sp, role);
        });
        ResetPlayerEvent.EVENT.register(player -> {
            if (player instanceof ServerPlayer sp) {
                MeetingManager.resetVoteWeight(sp);
                MeetingManager.resetReceivedVoteMultiplier(sp);
            }
        });
    }

    static int politicianWeight(long alive) { return alive >= 25 ? 3 : 2; }

    private static long countAlive(ServerLevel level) {
        return level.players().stream().filter(GameUtils::isPlayerAliveAndSurvival).count();
    }

    private static void applyRoleModifiers(ServerPlayer player, SRERole role, long alive) {
        if (role.equals(ModMeetingRoles.POLITICIAN)) {
            MeetingManager.setVoteWeight(player, politicianWeight(alive));
        } else if (role.equals(ModMeetingRoles.DUMMY_BIRD)) {
            MeetingManager.setReceivedVoteMultiplier(player, 1.5);
        }
    }

    private static void clearRoleModifiers(ServerPlayer player, SRERole role) {
        if (role.equals(ModMeetingRoles.POLITICIAN)) {
            MeetingManager.resetVoteWeight(player);
        } else if (role.equals(ModMeetingRoles.DUMMY_BIRD)) {
            MeetingManager.resetReceivedVoteMultiplier(player);
        }
    }

    private static void refreshAllMeetingRoleModifiers(ServerLevel level) {
        var game = SREGameWorldComponent.KEY.getNullable(level);
        if (game == null) return;
        long alive = countAlive(level);
        for (ServerPlayer p : level.players()) {
            SRERole role = game.getRole(p);
            if (role == null) continue;
            applyRoleModifiers(p, role, alive);
        }
    }
}
