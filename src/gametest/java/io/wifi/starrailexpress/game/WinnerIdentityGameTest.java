package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import net.exmo.sre.record.MatchRecord;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

public final class WinnerIdentityGameTest implements FabricGameTest {
    private static SREMurderGameMode start(ServerLevel world, ServerPlayer a, ServerPlayer b, String first) {
        var mode = new SREMurderGameMode(SRE.id("winner_identity_probe"), 100, 2) {
            @Override public void beforeInitializeGame(ServerLevel w, SREGameWorldComponent g, List<ServerPlayer> roster) {}
            @Override public void initializeGame(ServerLevel w, SREGameWorldComponent g, List<ServerPlayer> roster) {
                g.addRole(a, TMMRoles.getRole(ResourceLocation.parse(first)), false);
                g.addRole(b, TMMRoles.getRole(ResourceLocation.parse("beta:watch")), false);
            }
        };
        GameUtils.setForcedReadyPlayers(List.of(a.getUUID(), b.getUUID()));
        GameUtils.trueStartGame(world, mode, 100);
        GameUtils.initializeGame(world);
        return mode;
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void roundTripAndLegacyCredit(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var round = SREGameRoundEndComponent.KEY.get(world);
        try (var a = new LifecycleGameTest.TestPlayer(world, "watch_a");
             var b = new LifecycleGameTest.TestPlayer(world, "watch_b")) {
            start(world, a, b, "alpha:watch");
            RoleUtils.customWinnerWin(world, "alpha:watch", 123);
            var tag = new CompoundTag();
            round.writeToNbt(tag, world.registryAccess());
            var copy = new SREGameRoundEndComponent(world);
            copy.readFromNbt(tag, world.registryAccess());
            helper.assertTrue("alpha:watch".equals(copy.CustomWinnerID), "Winner ID lost in CCA");
            GameUtils.finalizeGame(world);
            var expected = Map.of(a.getUUID(), true, b.getUUID(), false);
            var saved = SRE.REPLAY_MANAGER.loadReplay();
            helper.assertTrue(saved != null && "alpha:watch".equals(saved.getWinningTeam())
                    && expected.equals(saved.getPlayerResults()) && round.didWin(a.getUUID()) && !round.didWin(b.getUUID()),
                    "Role with the same path was credited");
            if (Boolean.getBoolean("sre.testLotteryRecords")) LifecycleGameTest.verifySavedMatch(helper, expected);

            var seen = new ArrayList<String>();
            Predicate<Map.Entry<Player, String>> legacy = entry -> {
                if (entry.getKey() != b) return false;
                seen.add(entry.getValue());
                return true;
            };
            GameUtils.CustomWinnersPredicates.add(legacy);
            try {
                int wins = PlayerStatsManager.get(b).getTotalWins();
                start(world, a, b, "alpha:watch");
                RoleUtils.customWinnerWin(world, "watch", 123);
                GameUtils.finalizeGame(world);
                helper.assertTrue(seen.isEmpty() && !round.didWin(b.getUUID())
                        && PlayerStatsManager.get(b).getTotalWins() == wins, "Ambiguous predicate granted a win");
                start(world, a, b, "alpha:blood");
                RoleUtils.customWinnerWin(world, "blood", 123);
                GameUtils.finalizeGame(world);
                helper.assertTrue(!seen.isEmpty() && seen.stream().allMatch("blood"::equals)
                        && round.didWin(b.getUUID()) && PlayerStatsManager.get(b).getTotalWins() == wins + 1,
                        "Unique legacy co-winner lost or credited twice");
            } finally {
                GameUtils.CustomWinnersPredicates.remove(legacy);
            }
            String old = "{\"winningTeam\":\"blood\"}";
            helper.assertTrue("alpha:blood".equals(MatchRecord.fromJson(old).winningTeam)
                    && "alpha:blood".equals(MatchRecord.summaryFromJson(old).winningTeam)
                    && "alpha:blood".equals(MatchRecord.summaryListFromJson("[" + old + "]").getFirst().winningTeam)
                    && "watch".equals(MatchRecord.fromJson("{\"winningTeam\":\"watch\"}").winningTeam),
                    "Legacy summary, list and record readers disagree");
        } finally {
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void legacyPublisherRespectsVeto(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var enabled = new AtomicBoolean();
        var keys = new ArrayList<String>();
        var writes = new AtomicInteger();
        AllowGameEnd.EVENT.register((level, status, loose) -> {
            if (!enabled.get()) return WinStatus.NOT_MODIFY;
            GameUtils.stopWithWinner(level, "alpha:blood", writes::incrementAndGet);
            return WinStatus.CUSTOM;
        });
        GameLifecycleEvents.ALLOW_STOP.register((level, key) -> {
            if (!enabled.get()) return true;
            keys.add(key);
            return key == null;
        });
        try (var a = new LifecycleGameTest.TestPlayer(world, "veto_a");
             var b = new LifecycleGameTest.TestPlayer(world, "veto_b")) {
            var mode = start(world, a, b, "alpha:blood");
            enabled.set(true);
            mode.tickServerGameLoop(world, game);
            helper.assertTrue(keys.equals(List.of("alpha:blood")) && writes.get() == 0
                    && game.getGameStatus() == GameStatus.ACTIVE
                    && SREGameRoundEndComponent.KEY.get(world).getWinStatus() == WinStatus.NONE,
                    "Legacy stop bypassed veto " + keys);
        } finally {
            enabled.set(false);
            if (game.getGameStatus() != GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
        helper.succeed();
    }
}
