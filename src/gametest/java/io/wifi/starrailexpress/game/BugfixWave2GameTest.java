// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.SwallowEvents;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.RoleChangeGuard;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.FlyingAxeEntity;
import org.agmas.noellesroles.content.item.BombItem;
import org.agmas.noellesroles.content.item.DefibrillatorItem;
import org.agmas.noellesroles.content.item.ThrowingAxeItem;
import org.agmas.noellesroles.game.roles.innocence.clock_maker.ClockmakerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mafia.GodfatherComponent;
import org.agmas.noellesroles.game.roles.neutral.mafia.MafiaManager;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.MafiaActionC2SPacket;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.internal.base.ComponentUpdatePayload;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class BugfixWave2GameTest implements FabricGameTest {

    private static final java.util.concurrent.atomic.AtomicReference<UUID> BLOCKED_MINIGAME_KILLER =
            new java.util.concurrent.atomic.AtomicReference<>();
    private static boolean killerMinigameTestGateRegistered = false;

    @GameTest(template = EMPTY_STRUCTURE)
    public void onlyKillerTasksPayEveryKillerOnce(GameTestHelper helper) {
        if (!killerMinigameTestGateRegistered) {
            killerMinigameTestGateRegistered = true;
            io.wifi.starrailexpress.contract.economy.QuestEvents.ALLOW_KILLER_MINIGAME_REWARD.register(player -> {
                UUID blocked = BLOCKED_MINIGAME_KILLER.get();
                return blocked == null || player == null || !blocked.equals(player.getUUID());
            });
        }
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(world);
        var config = SREConfig.instance();
        int previousIncome = config.killerTaskIncome;
        int previousPersonalReward = config.civilianTaskReward;
        boolean previousRotationMode = config.minigameTaskRotationMode;
        int previousRotationBonus = config.minigameRotationCoinBonus;
        boolean previousMinigameEnabled = areas.areasSettings.minigameQuestEnabled;
        var previousStatus = game.getGameStatus();
        try (var first = new TestPlayer(world, "quest_killer1");
             var second = new TestPlayer(world, "quest_killer2");
             var killerNeutral = new TestPlayer(world, "quest_killer_neutral");
             var deadKiller = new TestPlayer(world, "quest_killer_dead");
             var deadKillerNeutral = new TestPlayer(world, "quest_kneutral_dead");
             var civilian = new TestPlayer(world, "quest_civilian");
             var soloNeutral = new TestPlayer(world, "quest_solo_neutral")) {
            config.killerTaskIncome = 5;
            config.civilianTaskReward = 50;
            game.setGameStatus(GameStatus.ACTIVE);
            first.setGameMode(GameType.ADVENTURE);
            second.setGameMode(GameType.ADVENTURE);
            killerNeutral.setGameMode(GameType.ADVENTURE);
            deadKiller.setGameMode(GameType.SPECTATOR);
            deadKillerNeutral.setGameMode(GameType.SPECTATOR);
            civilian.setGameMode(GameType.ADVENTURE);
            soloNeutral.setGameMode(GameType.ADVENTURE);
            game.addRole(first, TMMRoles.KILLER, false);
            game.addRole(second, TMMRoles.KILLER, false);
            game.addRole(killerNeutral, ModRoles.COMMANDER, false);
            game.addRole(deadKiller, TMMRoles.KILLER, false);
            game.addRole(deadKillerNeutral, ModRoles.VULTURE, false);
            game.addRole(civilian, TMMRoles.CIVILIAN, false);
            game.addRole(soloNeutral, ModRoles.PELICAN, false);
            var shops = List.of(first, second, killerNeutral, deadKiller, deadKillerNeutral, civilian, soloNeutral).stream()
                    .map(SREPlayerShopComponent.KEY::get).toList();
            shops.forEach(shop -> shop.initializeBalance(0));
            int personal = config.civilianTaskReward;

            RoleMethodDispatcher.callOnFinishQuest(first, "sleep", 3, false);
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(5, 5, 0, 0, 0, 0, 0)),
                    "Only alive pure killers must each get five coins without a streak bonus or paying killer neutrals");
            RoleMethodDispatcher.callOnFinishQuest(civilian, "sleep");
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(5, 5, 0, 0, 0, personal, 0)),
                    "Civilian task must pay only the civilian");
            RoleMethodDispatcher.callOnFinishQuest(soloNeutral, "sleep");
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(5, 5, 0, 0, 0, personal, personal)),
                    "Independent neutral task must pay only the independent neutral");
            RoleMethodDispatcher.callOnFinishQuest(killerNeutral, "sleep");
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(5, 5, personal, 0, 0, personal, personal)),
                    "Killer neutral must earn fifty personally without receiving or triggering killer shared five");
            RoleMethodDispatcher.callOnFinishQuest(second, "sleep", 0, true);
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(10, 10, personal, 0, 0, personal, personal)),
                    "Parallel killer task must pay all alive pure killers once and skip dead members and killer neutrals");

            areas.areasSettings.minigameQuestEnabled = true;
            config.minigameTaskRotationMode = true;
            config.minigameRotationCoinBonus = 50;
            var minigame = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(first);
            minigame.init();
            minigame.pendingMinigameTasks = 1;
            minigame.targetMinigameId = "test_minigame";
            BlockPos taskPos = first.blockPosition();
            minigame.beginQuestSession(first, taskPos, "test_minigame", false);
            long prevTime = world.getGameTime();
            try {
                var f = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.class.getDeclaredField("activeSessionOpenedAt");
                f.setAccessible(true);
                f.setLong(minigame, prevTime - io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.MIN_COMPLETION_TICKS - 1L);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            helper.assertTrue(minigame.onMinigameBlockCompleted(first, taskPos, 1, "test_minigame"),
                    "Killer minigame completion should settle");
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(15, 15, personal, 0, 0, personal, personal)),
                    "Killer minigame completion must also pay every alive pure killer five coins and skip dead members and killer neutrals");

            var neutralMg = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(killerNeutral);
            neutralMg.init();
            neutralMg.pendingMinigameTasks = 1;
            neutralMg.targetMinigameId = "test_minigame";
            BlockPos neutralPos = killerNeutral.blockPosition();
            neutralMg.beginQuestSession(killerNeutral, neutralPos, "test_minigame", false);
            try {
                var f = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.class.getDeclaredField("activeSessionOpenedAt");
                f.setAccessible(true);
                f.setLong(neutralMg, prevTime - io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.MIN_COMPLETION_TICKS - 1L);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            helper.assertTrue(neutralMg.onMinigameBlockCompleted(killerNeutral, neutralPos, 1, "test_minigame"),
                    "Killer-neutral minigame completion should settle");
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(15, 15, personal + 50, 0, 0, personal, personal)),
                    "Killer-neutral minigame must pay only the configured personal bonus to the completer");

            // Blocked killer (e.g. Mime Killer via ALLOW_KILLER_MINIGAME_REWARD): nobody receives coins
            BLOCKED_MINIGAME_KILLER.set(second.getUUID());
            var blockedMg = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(second);
            blockedMg.init();
            blockedMg.pendingMinigameTasks = 1;
            blockedMg.targetMinigameId = "test_minigame";
            BlockPos blockedPos = second.blockPosition();
            blockedMg.beginQuestSession(second, blockedPos, "test_minigame", false);
            try {
                var f = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.class.getDeclaredField("activeSessionOpenedAt");
                f.setAccessible(true);
                f.setLong(blockedMg, prevTime - io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.MIN_COMPLETION_TICKS - 1L);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            helper.assertTrue(blockedMg.onMinigameBlockCompleted(second, blockedPos, 1, "test_minigame"),
                    "Blocked killer minigame completion should still settle");
            helper.assertTrue(shops.stream().map(shop -> shop.balance).toList().equals(List.of(15, 15, personal + 50, 0, 0, personal, personal)),
                    "When ALLOW_KILLER_MINIGAME_REWARD blocks a killer (Mime Killer), no killer may gain coins");
        } finally {
            BLOCKED_MINIGAME_KILLER.set(null);
            config.killerTaskIncome = previousIncome;
            config.civilianTaskReward = previousPersonalReward;
            config.minigameTaskRotationMode = previousRotationMode;
            config.minigameRotationCoinBonus = previousRotationBonus;
            areas.areasSettings.minigameQuestEnabled = previousMinigameEnabled;
            game.setGameStatus(previousStatus);
            game.clearRoleMap(false);
        }
        helper.succeed();
    }

    private static final class RoleViewCapture extends ChannelOutboundHandlerAdapter {
        final SRERoleWorldComponent client = new SRERoleWorldComponent(null);
        final NecromancerComponent charges = new NecromancerComponent(null);
        final TestPlayer player;

        RoleViewCapture(TestPlayer player) {
            this.player = player;
            player.channel.pipeline().addLast(this);
        }

        @Override public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof ComponentUpdatePayload<?> update) {
                if (update.componentKeyId().equals(SRERoleWorldComponent.KEY.getId())) {
                    client.applySyncPacket(new RegistryFriendlyByteBuf(update.buf().duplicate(), player.registryAccess()));
                } else if (update.componentKeyId().equals(NecromancerComponent.KEY.getId())) {
                    charges.applySyncPacket(new RegistryFriendlyByteBuf(update.buf().duplicate(), player.registryAccess()));
                }
            }
            super.write(context, packet, promise);
        }

        int revives() {
            player.channel.runPendingTasks();
            return charges.getAvailableRevives();
        }

        SRERoleWorldComponent view() {
            player.channel.runPendingTasks();
            return client;
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void necromancerAndCatKillerReviveRefundRules(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        boolean prevSkills = game.isSkillAvailable;
        var nc = NecromancerComponent.KEY.get(world);
        try (var caster = new TestPlayer(world, "necro_caster");
             var target = new TestPlayer(world, "necro_target");
             var sheriff = new TestPlayer(world, "necro_sheriff")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            var wire = new RoleViewCapture(caster);
            nc.reset();
            nc.increaseAvailableRevives();
            game.addRole(caster, SERoles.NECROMANCER, false);
            game.addRole(target, TMMRoles.CIVILIAN, false);
            game.addRole(sheriff, TMMRoles.VIGILANTE, false);
            caster.setGameMode(GameType.ADVENTURE);
            target.setGameMode(GameType.SPECTATOR);
            sheriff.setGameMode(GameType.ADVENTURE);
            var ability = SREAbilityPlayerComponent.KEY.get(caster);

            // Reuse the same UUID. A prior revival must not exclude the next death.
            for (int i = 0; i < 2; i++) {
                reviveFromBody(helper, caster, target, TMMRoles.KILLER);
                GameUtils.killPlayer(target, true, sheriff, GameConstants.DeathReasons.KNIFE);
                helper.assertTrue(target.isSpectator() && nc.getAvailableRevives() == 1
                        && wire.revives() == 1 && ability.hasCooldown(), "Missing regular killer refund during cooldown");
            }

            game.addRole(caster, BounsRoles.CAT_NECROMANCER, false);
            reviveFromBody(helper, caster, target, BounsRoles.CAT_KILLER);
            var psycho = SREPlayerPsychoComponent.KEY.get(target);
            helper.assertTrue(psycho.getPsychoTicks() > 0, "Cat revival did not start psycho mode");
            psycho.setArmour(1);
            GameUtils.killPlayer(target, true, sheriff, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(!target.isSpectator() && psycho.getArmour() == 0 && psycho.getPsychoTicks() > 0
                    && nc.getAvailableRevives() == 0, "Shielded attack stopped psycho mode or refunded a charge");

            var targetId = target.getUUID();
            record Death(UUID killer, ResourceLocation cause) {}
            var deaths = new ArrayList<Death>();
            OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
                if (targetId.equals(victim.getUUID())) {
                    deaths.add(new Death(killer == null ? null : killer.getUUID(), reason));
                }
            });
            boolean[] veto = {true};
            AfterShieldAllowPlayerDeathWithKiller.EVENT.register((victim, killer, reason) ->
                    !veto[0] || !targetId.equals(victim.getUUID()));
            GameUtils.killPlayer(target, true, sheriff, GameConstants.DeathReasons.KNIFE);
            veto[0] = false;
            helper.assertTrue(!target.isSpectator() && psycho.getPsychoTicks() > 0
                    && nc.getAvailableRevives() == 0, "Vetoed death stopped psycho mode or refunded a charge");

            GameUtils.killPlayer(target, true, sheriff, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(deaths.equals(List.of(new Death(sheriff.getUUID(), GameConstants.DeathReasons.KNIFE))),
                    "Cat death lost its original killer or cause: " + deaths);
            helper.assertTrue(target.isSpectator() && psycho.getPsychoTicks() <= 0 && ability.hasCooldown()
                    && nc.getAvailableRevives() == 1 && wire.revives() == 1, "Slain cat must refund exactly once");

            reviveFromBody(helper, caster, target, BounsRoles.CAT_KILLER);
            psycho.setPsychoTicks(1);
            psycho.serverTick();
            helper.assertTrue(deaths.size() == 2 && deaths.getLast().equals(new Death(null, GameConstants.DeathReasons.CAT_KILLER)),
                    "Unexpected cat timeout attribution: " + deaths);
            helper.assertTrue(target.isSpectator() && nc.getAvailableRevives() == 0 && wire.revives() == 0,
                    "Cat psycho timeout must not refund");
            game.setGameStatus(GameStatus.INACTIVE);
        } finally {
            nc.reset();
            game.gameMode = prevMode;
            game.isSkillAvailable = prevSkills;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    private static void reviveFromBody(GameTestHelper helper, TestPlayer caster, TestPlayer target, SRERole expected) {
        var world = helper.getLevel();
        var body = TMMEntities.PLAYER_BODY.create(world);
        body.setPlayerUuid(target.getUUID());
        body.setPos(caster.position());
        SREAbilityPlayerComponent.KEY.get(caster).setCooldown(0);
        var result = UseEntityCallback.EVENT.invoker().interact(caster, world, InteractionHand.MAIN_HAND, body, null);
        var nc = NecromancerComponent.KEY.get(world);
        helper.assertTrue(result == InteractionResult.CONSUME && body.isRemoved() && target.level() == world
                && !target.isSpectator() && SREGameWorldComponent.KEY.get(world).getRole(target) == expected
                && nc.hasRevived(target.getUUID()) && nc.getAvailableRevives() == 0, "Failed revival as " + expected.identifier());
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void necromancerRestAreaRevival(GameTestHelper helper) {
        var world = helper.getLevel();
        var rest = world.getServer().getLevel(Level.NETHER);
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        boolean prevSkills = game.isSkillAvailable;
        var nc = NecromancerComponent.KEY.get(world);
        try (var caster = new TestPlayer(world, "rest_caster");
             var target = new TestPlayer(world, "rest_target");
             var sheriff = new TestPlayer(world, "rest_sheriff")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            game.addRole(caster, SERoles.NECROMANCER, false);
            game.addRole(target, TMMRoles.CIVILIAN, false);
            game.addRole(sheriff, TMMRoles.VIGILANTE, false);
            caster.setGameMode(GameType.ADVENTURE);
            target.setGameMode(GameType.ADVENTURE);
            sheriff.setGameMode(GameType.ADVENTURE);
            nc.reset();
            nc.increaseAvailableRevives();

            // Simulate Core's rest area without depending on the downstream mod.
            var targetId = target.getUUID();
            PlayerEliminationEvents.IS_RESTING.register(p -> targetId.equals(p.getUUID()) && p.level().dimension() == Level.NETHER);
            PlayerEliminationEvents.BEFORE_REVIVE.register(p -> {
                if (!targetId.equals(p.getUUID())) return;
                p.teleportTo(p.getServer().overworld(), 0, 70, 0, 0, 0);
                p.getInventory().add(Items.APPLE.getDefaultInstance());
            });
            target.teleportTo(rest, 0, 70, 0, 0, 0);
            helper.assertTrue(target.level() == rest, "Target did not enter the rest area");
            var ability = SREAbilityPlayerComponent.KEY.get(caster);
            ability.setCooldown(0);
            boolean[] deny = {true};
            RoleChangeGuard.BEFORE_CHANGE.register(request -> deny[0] && targetId.equals(request.player().getUUID())
                    ? "Test revival denied" : null);
            var body = TMMEntities.PLAYER_BODY.create(world);
            body.setPlayerUuid(targetId);
            body.setPos(caster.position());
            UseEntityCallback.EVENT.invoker().interact(caster, world, InteractionHand.MAIN_HAND, body, null);
            deny[0] = false;
            helper.assertTrue(!body.isRemoved() && !ability.hasCooldown() && nc.getAvailableRevives() == 1
                    && !nc.hasRevived(targetId) && target.level() == rest, "Rejected revival consumed resources or moved target");

            reviveFromBody(helper, caster, target, TMMRoles.KILLER);
            helper.assertTrue(SREGameWorldComponent.KEY.get(rest).getRole(targetId) == null
                    && target.getInventory().countItem(Items.APPLE) == 0, "Role or items leaked across dimensions");
            GameUtils.killPlayer(target, true, sheriff, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(target.isSpectator() && nc.getAvailableRevives() == 1, "Cross-world revival lost refund");
            game.setGameStatus(GameStatus.INACTIVE);
        } finally {
            nc.reset();
            game.gameMode = prevMode;
            game.isSkillAvailable = prevSkills;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void recruitsShareAnonymousInstinctUntilFamilyDisbands(GameTestHelper helper) throws Exception {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        boolean prevSkill = game.isSkillAvailable;
        var service = RoleVisibilityService.get(world);
        try (var boss = new TestPlayer(world, "gf_boss");
             var first = new TestPlayer(world, "gf_first");
             var second = new TestPlayer(world, "gf_second")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            MafiaManager.clearAll();
            RefugeeComponent.KEY.get(world).clear();
            var origin = helper.absolutePos(new BlockPos(2, 2, 2));
            var bossWire = new RoleViewCapture(boss);
            var firstWire = new RoleViewCapture(first);
            var secondWire = new RoleViewCapture(second);
            boss.setGameMode(GameType.ADVENTURE);
            boss.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            RoleUtils.changeRole(boss, ModRoles.GODFATHER, false, false, true);
            var recruit = MafiaManager.class.getDeclaredMethod(
                    "handleAction", ServerPlayer.class, int.class, UUID.class, String.class);
            recruit.setAccessible(true);
            for (var member : List.of(first, second)) {
                member.setGameMode(GameType.ADVENTURE);
                member.teleportTo(boss.getX() + 2, boss.getY(), boss.getZ());
                RoleUtils.changeRole(member, ModRoles.GUARD, false, false, true);
                GodfatherComponent.KEY.get(boss).recruitCooldownUntil = 0;
                var role = member == first ? ModRoles.PARASOL : ModRoles.MAFIOSO;
                recruit.invoke(null, boss, MafiaActionC2SPacket.RECRUIT_ROLE, member.getUUID(), role.identifier().toString());
                helper.assertTrue(game.isRole(member, role), "Recruit failed: " + role.identifier());
                member.teleportTo(boss.getX() + (member == first ? 25 : -25), boss.getY(), boss.getZ());
            }
            service.markInstinctDirty();
            service.tick();
            for (var viewer : List.of(bossWire, firstWire, secondWire)) {
                for (var target : List.of(boss, first, second)) {
                    if (target == viewer.player) continue;
                    Integer expected = viewer.player == boss || target == boss ? 0xFF87CEEB : 0xFF8B4513;
                    helper.assertTrue(viewer.view().getRole(target.getUUID()) == null, "Family leaked role ID");
                    helper.assertTrue(expected.equals(viewer.view().getInstinctColorOverride(target.getUUID())),
                            "Wrong family color for " + viewer.player.getScoreboardName() + " -> " + target.getScoreboardName());
                }
            }
            MafiaManager.onGodfatherDeath(boss);
            service.tick();
            helper.assertTrue(firstWire.view().getInstinctColorOverride(second.getUUID()) == null
                    && secondWire.view().getInstinctColorOverride(boss.getUUID()) == null
                    && bossWire.view().getInstinctColorOverride(first.getUUID()) == null, "Stale family color");
        } finally {
            MafiaManager.clearAll();
            game.gameMode = prevMode;
            game.isSkillAvailable = prevSkill;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void godfatherRecruitAndDeathPreservesGuardStateWithoutRegrantingItems(GameTestHelper helper) throws Exception {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        boolean prevSkill = game.isSkillAvailable;
        var refugee = RefugeeComponent.KEY.get(world);
        try (var godfather = new TestPlayer(world, "gf_actor");
             var guard = new TestPlayer(world, "gf_guard")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            MafiaManager.clearAll();
            refugee.clear();

            BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
            godfather.setGameMode(GameType.ADVENTURE);
            guard.setGameMode(GameType.ADVENTURE);
            godfather.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            guard.teleportTo(origin.getX() + 2.5, origin.getY() + 0.5, origin.getZ() + 0.5);

            RoleUtils.changeRole(godfather, ModRoles.GODFATHER, false, false, true);
            RoleUtils.changeRole(guard, ModRoles.GUARD, false, false, true);

            helper.assertTrue(guard.getInventory().countItem(ModItems.RIOT_SHIELD) == 1
                    && guard.getInventory().countItem(ModItems.BATON) == 1,
                    "Guard must start with 1 riot shield and 1 baton");

            // Simulate Guard having already consumed riot shield, modified coins, active ability cooldown,
            // and already holding 1 personal smoke grenade before being recruited.
            RoleUtils.clearAllSatisfiedItems(guard, ModItems.RIOT_SHIELD);
            guard.getInventory().add(ModItems.SMOKE_GRENADE.getDefaultInstance());
            SREPlayerShopComponent.KEY.get(guard).setBalance(500);
            var guardAbility = SREAbilityPlayerComponent.KEY.get(guard);
            guardAbility.cooldown = 240;
            guardAbility.sync();

            // Recruit Guard into Parasol via MafiaManager#handleAction
            Method handleAction = MafiaManager.class.getDeclaredMethod(
                    "handleAction", ServerPlayer.class, int.class, UUID.class, String.class);
            handleAction.setAccessible(true);
            handleAction.invoke(null, godfather, MafiaActionC2SPacket.RECRUIT_ROLE,
                    guard.getUUID(), ModRoles.PARASOL.identifier().toString());

            helper.assertTrue(game.isRole(guard, ModRoles.PARASOL), "Guard must become Parasol on recruit");
            helper.assertTrue(GodfatherComponent.KEY.get(godfather).familyMembers.contains(guard.getUUID()),
                    "Godfather familyMembers must track recruited guard");

            // Buy a Smoke Grenade (stackable) from Parasol shop: must NOT merge with / wipe original pre-recruit smoke grenade
            SREPlayerShopComponent.KEY.get(guard).tryBuy(1);
            helper.assertTrue(guard.getInventory().countItem(ModItems.SMOKE_GRENADE) == 2,
                    "Recruited Parasol must hold 1 original + 1 mafia-shop smoke grenade, got "
                            + guard.getInventory().countItem(ModItems.SMOKE_GRENADE));

            // Godfather death during Loose-End moment must NOT clear family mappings
            refugee.isAnyRevivals = true;
            MafiaManager.onGodfatherDeath(godfather);
            helper.assertTrue(game.isRole(guard, ModRoles.PARASOL)
                    && GodfatherComponent.KEY.get(godfather).familyMembers.contains(guard.getUUID()),
                    "Loose-end moment godfather death must preserve family state");

            // Real Godfather death restores Guard without re-granting Riot Shield/Baton, removing ONLY mafia-shop smoke grenade
            refugee.isAnyRevivals = false;
            MafiaManager.onGodfatherDeath(godfather);
            helper.assertTrue(game.isRole(guard, ModRoles.GUARD), "Parasol must revert to Guard on godfather death");
            helper.assertTrue(guard.getInventory().countItem(ModItems.RIOT_SHIELD) == 0,
                    "Reverted Guard must NOT receive a fresh Riot Shield, got "
                            + guard.getInventory().countItem(ModItems.RIOT_SHIELD));
            helper.assertTrue(guard.getInventory().countItem(ModItems.BATON) == 1,
                    "Reverted Guard must retain existing 1 Baton without duplication, got "
                            + guard.getInventory().countItem(ModItems.BATON));
            helper.assertTrue(guard.getInventory().countItem(ModItems.SMOKE_GRENADE) == 1,
                    "Reverted Guard must keep the 1 original smoke grenade and forfeit only the mafia-shop one, got "
                            + guard.getInventory().countItem(ModItems.SMOKE_GRENADE));
            helper.assertTrue(SREPlayerShopComponent.KEY.get(guard).balance == 325,
                    "Reverted Guard balance must reflect spent shop coins without reset, got "
                            + SREPlayerShopComponent.KEY.get(guard).balance);
            helper.assertTrue(SREAbilityPlayerComponent.KEY.get(guard).cooldown == 240,
                    "Reverted Guard ability cooldown must be restored, got "
                            + SREAbilityPlayerComponent.KEY.get(guard).cooldown);
        } finally {
            MafiaManager.clearAll();
            refugee.clear();
            game.gameMode = prevMode;
            game.isSkillAvailable = prevSkill;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void refugeeRollbackRestoresRoleCooldownAndInventoryWithoutRegrantingItems(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        var refugee = RefugeeComponent.KEY.get(world);
        try (var guard = new TestPlayer(world, "ref_guard");
             var looseEnd = new TestPlayer(world, "ref_loose_end")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            refugee.clear();

            BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
            guard.setGameMode(GameType.ADVENTURE);
            looseEnd.setGameMode(GameType.ADVENTURE);
            guard.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            looseEnd.teleportTo(origin.getX() + 3.5, origin.getY() + 0.5, origin.getZ() + 0.5);

            RoleUtils.changeRole(guard, ModRoles.GUARD, false, false, true);
            game.addRole(looseEnd, TMMRoles.LOOSE_END, false);

            // Guard already used riot shield before Loose-End moment; set custom cooldown, item cooldown, and carried cursor item
            RoleUtils.clearAllSatisfiedItems(guard, ModItems.RIOT_SHIELD);
            guard.containerMenu.setCarried(TMMItems.LOCKPICK.getDefaultInstance());
            SREAbilityPlayerComponent.KEY.get(guard).cooldown = 180;
            guard.getCooldowns().addCooldown(ModItems.BATON, 120);

            refugee.SavePlayersStats();
            refugee.isAnyRevivals = true;

            // During Loose-End moment: role changes and cooldowns/inventory are disturbed
            RoleUtils.changeRole(guard, TMMRoles.CIVILIAN, false, false, false, true);
            SREAbilityPlayerComponent.KEY.get(guard).cooldown = 0;
            guard.getCooldowns().removeCooldown(ModItems.BATON);
            guard.containerMenu.setCarried(ItemStack.EMPTY);
            guard.getInventory().clearContent();

            refugee.LoadPlayersStats();
            helper.assertTrue(game.isRole(guard, ModRoles.GUARD), "Rollback must restore Guard role");
            helper.assertTrue(guard.getInventory().countItem(ModItems.RIOT_SHIELD) == 0
                    && guard.getInventory().countItem(ModItems.BATON) == 1,
                    "Rollback must restore pre-moment inventory without re-granting consumed initial items");
            helper.assertTrue(guard.getInventory().countItem(TMMItems.LOCKPICK) == 1,
                    "Rollback must preserve item carried on cursor at snapshot time");
            helper.assertTrue(SREAbilityPlayerComponent.KEY.get(guard).cooldown == 180,
                    "Rollback must restore ability cooldown, got " + SREAbilityPlayerComponent.KEY.get(guard).cooldown);
            helper.assertTrue(guard.getCooldowns().isOnCooldown(ModItems.BATON),
                    "Rollback must restore baton item cooldown");
            // Verify GrantedStack ownership survived inventory.save/load across rollback
            org.agmas.noellesroles.init.RoleInitialItems.reclaimInitialItems(guard, ModRoles.GUARD);
            helper.assertTrue(guard.getInventory().countItem(ModItems.BATON) == 0,
                    "GrantedStack ownership must survive refugee inventory save/load so reclaimInitialItems still works");
        } finally {
            refugee.clear();
            game.gameMode = prevMode;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void bomberGets100GuaranteeOnDetonationPlusKillerKillReward(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        try (var bomber = new TestPlayer(world, "bomb_owner");
             var shieldedVictim = new TestPlayer(world, "bomb_shielded");
             var unshieldedVictim = new TestPlayer(world, "bomb_victim")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            for (var p : List.of(bomber, shieldedVictim, unshieldedVictim)) {
                p.setGameMode(GameType.ADVENTURE);
            }
            game.addRole(bomber, ModRoles.BOMBER, false);
            game.addRole(shieldedVictim, TMMRoles.CIVILIAN, false);
            game.addRole(unshieldedVictim, TMMRoles.CIVILIAN, false);

            var shop = SREPlayerShopComponent.KEY.get(bomber);
            shop.setBalance(0);

            // Case 1: target has shield so detonation does NOT kill -> still grants 100 guarantee
            SREArmorPlayerComponent.KEY.get(shieldedVictim).setArmor(1);
            ItemStack bomb1 = ModItems.BOMB.getDefaultInstance();
            CompoundTag tag1 = new CompoundTag();
            tag1.putUUID("owner", bomber.getUUID());
            bomb1.set(DataComponents.CUSTOM_DATA, CustomData.of(tag1));
            BombItem.explode(shieldedVictim, bomb1);
            helper.assertTrue(GameUtils.isPlayerAliveAndSurvival(shieldedVictim), "Shielded victim should survive bomb");
            helper.assertTrue(shop.balance == BombItem.EXPLOSION_GUARANTEE_REWARD,
                    "Bomber must receive 100-coin guarantee even without kill, got " + shop.balance);

            // Case 2: unshielded target dies -> receives 100 guarantee + standard killer kill balance
            shop.setBalance(0);
            ItemStack bomb2 = ModItems.BOMB.getDefaultInstance();
            CompoundTag tag2 = new CompoundTag();
            tag2.putUUID("owner", bomber.getUUID());
            bomb2.set(DataComponents.CUSTOM_DATA, CustomData.of(tag2));
            BombItem.explode(unshieldedVictim, bomb2);
            int expected = BombItem.EXPLOSION_GUARANTEE_REWARD + GameConstants.getMoneyPerKill();
            helper.assertTrue(unshieldedVictim.isSpectator(), "Unshielded victim must be eliminated by bomb");
            helper.assertTrue(shop.balance == expected,
                    "Bomber kill detonation should grant guarantee + killer reward (" + expected + "), got " + shop.balance);
        } finally {
            game.gameMode = prevMode;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void swallowedWraithKeepsWalletAndEnergyThroughPelicanDeath(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        try (var host = new TestPlayer(world, "belly_host");
             var ghost = new TestPlayer(world, "belly_ghost");
             var civilian = new TestPlayer(world, "belly_civilian")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            var pos = helper.absolutePos(new BlockPos(2, 2, 2));
            for (var player : List.of(host, ghost, civilian)) {
                player.setGameMode(GameType.ADVENTURE);
                player.teleportTo(pos.getX(), pos.getY(), pos.getZ());
            }
            game.addRole(host, ModRoles.PELICAN, false);
            game.addRole(ghost, ModRoles.WRAITH_ASSASSIN, false);
            game.addRole(civilian, TMMRoles.CIVILIAN, false);
            var wraith = ModComponents.WRAITH_ASSASSIN.getOrCreate(ghost);
            var wallet = SREPlayerShopComponent.KEY.get(ghost);
            var mood = SREPlayerMoodComponent.KEY.get(civilian);
            wallet.initializeBalance(231);
            wraith.energy = 37;
            mood.setMood(0.75f);
            try {
                PelicanManager.stashPlayer(host, ghost);
                helper.assertTrue(SwallowEvents.isSwallowed(ghost) && ghost.isSpectator(), "Missing captivity");
                wallet.tryBuy(0);
                helper.assertTrue(!wraith.buyDrain(ghost), "Paid drain succeeded while captive");
                for (int tick = 0; tick < 400; tick++) wraith.serverTick();
                helper.assertTrue(wraith.energy == 37 && mood.getMood() == 0.75f && wallet.balance == 231,
                        "Captive drained SAN, spent coins or reset energy");
                wallet.award(5, LedgerCategory.NATURAL_PASSIVE_INCOME);
                PelicanManager.onPelicanDeath(host);
                helper.assertTrue(!SwallowEvents.isSwallowed(ghost) && !ghost.isSpectator()
                        && wallet.balance == 236 && wraith.energy == 37, "Release changed wallet or stored energy");

                PelicanManager.stashPlayer(host, civilian);
                mood.addMood(-0.2f);
                for (int tick = 0; tick < 200; tick++) wraith.serverTick();
                helper.assertTrue(wraith.energy == 37 && mood.getMood() == 0.75f, "Drained fake or captive SAN");
                PelicanManager.releasePlayer(civilian);
                for (int tick = 0; tick < 200; tick++) wraith.serverTick();
                helper.assertTrue(wraith.energy == 43 && Math.round(mood.getMood() * 100) == 69,
                        "Expected one real drain after release");
            } finally {
                PelicanManager.releaseAllForPelican(host.getUUID(), world.getServer());
            }
        } finally {
            game.gameMode = previous;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void doctorDefibrillatorAppliesProtectionToFreshTarget(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        try (var doctor = new TestPlayer(world, "doc_actor");
             var patient = new TestPlayer(world, "doc_patient")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
            doctor.setGameMode(GameType.ADVENTURE);
            patient.setGameMode(GameType.ADVENTURE);
            doctor.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            patient.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 2.0);
            doctor.setYRot(0.0F);
            doctor.setXRot(0.0F);

            game.addRole(doctor, ModRoles.DOCTOR, false);
            game.addRole(patient, TMMRoles.CIVILIAN, false);
            helper.assertTrue(ModComponents.DEFIBRILLATOR.getNullable(patient) == null,
                    "Fresh target should start without a pre-allocated sparse Defibrillator slot");

            ItemStack defib = ModItems.DEFIBRILLATOR.getDefaultInstance();
            doctor.setItemInHand(InteractionHand.MAIN_HAND, defib);
            ((DefibrillatorItem) ModItems.DEFIBRILLATOR).releaseUsing(defib, world, doctor, 72000 - 15);

            DefibrillatorComponent comp = ModComponents.DEFIBRILLATOR.getNullable(patient);
            helper.assertTrue(comp != null && comp.hasProtection() && comp.defibrillatorMark,
                    "Defibrillator must allocate sparse slot, enable protection, and set defibrillatorMark");
            helper.assertTrue(defib.isEmpty(), "Defibrillator item must be consumed on successful use");
        } finally {
            game.gameMode = prevMode;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void clockmakerReducesGameTimeWithoutTouchingOtherCooldowns(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var clock = SREGameTimeComponent.KEY.get(world);
        var prevMode = game.gameMode;
        boolean prevSkill = game.isSkillAvailable;
        int prevTime = clock.getTime();
        try (var clockmaker = new TestPlayer(world, "cm_actor");
             var bystander = new TestPlayer(world, "cm_other")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            clockmaker.setGameMode(GameType.ADVENTURE);
            bystander.setGameMode(GameType.ADVENTURE);
            game.addRole(clockmaker, ModRoles.CLOCKMAKER, false);
            game.addRole(bystander, TMMRoles.KILLER, false);

            clock.setTime(4000);
            SREPlayerShopComponent.KEY.get(clockmaker).setBalance(ClockmakerPlayerComponent.SKILL_COST);
            var bystanderAbility = SREAbilityPlayerComponent.KEY.get(bystander);
            bystanderAbility.cooldown = 1200;
            bystander.getCooldowns().addCooldown(TMMItems.KNIFE, 1200);

            boolean used = ClockmakerPlayerComponent.KEY.get(clockmaker).useSkill();
            helper.assertTrue(used, "Clockmaker skill should succeed");
            helper.assertTrue(clock.getTime() == 4000 - ClockmakerPlayerComponent.TIME_REDUCTION_TICKS,
                    "Game time must decrease by 45s (900 ticks), got " + clock.getTime());
            helper.assertTrue(bystanderAbility.cooldown == 1200,
                    "Other player's ability cooldown must remain unchanged, got " + bystanderAbility.cooldown);
            helper.assertTrue(bystander.getCooldowns().isOnCooldown(TMMItems.KNIFE),
                    "Other player's item cooldown must remain active");
        } finally {
            clock.setTime(prevTime);
            game.gameMode = prevMode;
            game.isSkillAvailable = prevSkill;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void banditThrowingAxeHitsPointBlankTargetUnderTwoBlockCeiling(GameTestHelper helper) {
        var world = helper.getLevel();
        var server = world.getServer();
        var game = SREGameWorldComponent.KEY.get(world);
        var prevMode = game.gameMode;
        boolean prevPvp = server.isPvpAllowed();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        // Build a 2-block-tall train corridor floor and ceiling
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 3; dz++) {
                world.setBlockAndUpdate(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                world.setBlockAndUpdate(origin.offset(dx, 0, dz), Blocks.AIR.defaultBlockState());
                world.setBlockAndUpdate(origin.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
                world.setBlockAndUpdate(origin.offset(dx, 2, dz), Blocks.STONE.defaultBlockState());
            }
        }
        try (var bandit = new TestPlayer(world, "axe_bandit");
             var victim1 = new TestPlayer(world, "axe_victim_stand");
             var victim2 = new TestPlayer(world, "axe_victim_jump")) {
            server.setPvpAllowed(true);
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            bandit.setGameMode(GameType.ADVENTURE);
            victim1.setGameMode(GameType.ADVENTURE);
            victim2.setGameMode(GameType.ADVENTURE);
            game.addRole(bandit, ModRoles.BANDIT, false);
            game.addRole(victim1, TMMRoles.CIVILIAN, false);
            game.addRole(victim2, TMMRoles.CIVILIAN, false);

            // Case 1: Standing point-blank under 2-block ceiling, aiming slightly upward (-6 deg)
            bandit.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
            victim1.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 1.35);
            victim2.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 10.0);
            bandit.setYRot(0.0F);
            bandit.setXRot(-6.0F);

            ItemStack axeStack1 = ModItems.THROWING_AXE.getDefaultInstance();
            bandit.setItemInHand(InteractionHand.MAIN_HAND, axeStack1);
            ((ThrowingAxeItem) ModItems.THROWING_AXE).releaseUsing(axeStack1, world, bandit, 72000 - ThrowingAxeItem.CHARGE_TICKS);

            AABB search = new AABB(origin).inflate(5.0);
            List<FlyingAxeEntity> axes1 = world.getEntitiesOfClass(FlyingAxeEntity.class, search);
            helper.assertTrue(axes1.size() == 1, "Expected 1 spawned FlyingAxeEntity, got " + axes1.size());
            FlyingAxeEntity axe1 = axes1.getFirst();
            helper.assertTrue(axe1.getBoundingBox().maxY < origin.getY() + 2.0,
                    "FlyingAxe spawn hitbox must stay clear of 2-block ceiling, maxY=" + axe1.getBoundingBox().maxY);

            axe1.tick();
            helper.assertTrue(victim1.isSpectator() && !axe1.isStuck(),
                    "Point-blank FlyingAxe under 2-block ceiling must hit target instead of ceiling block (stuck="
                            + axe1.isStuck() + ", pos=" + axe1.position() + ")");
            axe1.discard();

            // Case 2: Mid-jump point-blank under 2-block ceiling (upward player velocity must not deflect axe into ceiling)
            bandit.getCooldowns().removeCooldown(ModItems.THROWING_AXE);
            bandit.teleportTo(origin.getX() + 0.5, origin.getY() + 0.2, origin.getZ() + 0.5);
            bandit.setDeltaMovement(0.0, 0.42, 0.0);
            victim2.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 1.35);
            bandit.setYRot(0.0F);
            bandit.setXRot(0.0F);

            ItemStack axeStack2 = ModItems.THROWING_AXE.getDefaultInstance();
            bandit.setItemInHand(InteractionHand.MAIN_HAND, axeStack2);
            ((ThrowingAxeItem) ModItems.THROWING_AXE).releaseUsing(axeStack2, world, bandit, 72000 - ThrowingAxeItem.CHARGE_TICKS);

            List<FlyingAxeEntity> axes2 = world.getEntitiesOfClass(FlyingAxeEntity.class, search);
            helper.assertTrue(axes2.size() == 1, "Expected 1 spawned FlyingAxeEntity for jump case, got " + axes2.size());
            FlyingAxeEntity axe2 = axes2.getFirst();
            helper.assertTrue(Math.abs(axe2.getDeltaMovement().y) < 1e-4,
                    "Mid-jump horizontal throw must not inherit upward jump velocity, dy=" + axe2.getDeltaMovement().y);

            axe2.tick();
            helper.assertTrue(victim2.isSpectator() && !axe2.isStuck(),
                    "Mid-jump point-blank FlyingAxe under 2-block ceiling must hit target instead of ceiling block");
            axe2.discard();
        } finally {
            server.setPvpAllowed(prevPvp);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 3; dz++) {
                    world.setBlockAndUpdate(origin.offset(dx, -1, dz), Blocks.AIR.defaultBlockState());
                    world.setBlockAndUpdate(origin.offset(dx, 2, dz), Blocks.AIR.defaultBlockState());
                }
            }
            game.gameMode = prevMode;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void furandoruAndPachuriServerInstinctOverridesSyncUnderRoleViewV2(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var clock = SREGameTimeComponent.KEY.get(world);
        var prevMode = game.gameMode;
        int prevTime = clock.getTime();
        var service = RoleVisibilityService.get(world);
        try (var furan = new TestPlayer(world, "instinct_furan");
             var secondFuran = new TestPlayer(world, "instinct_furan2");
             var pachuri = new TestPlayer(world, "instinct_pachuri")) {
            var furanWire = new RoleViewCapture(furan);
            var secondFuranWire = new RoleViewCapture(secondFuran);
            var pachuriWire = new RoleViewCapture(pachuri);
            BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
            furan.setGameMode(GameType.ADVENTURE);
            secondFuran.setGameMode(GameType.ADVENTURE);
            pachuri.setGameMode(GameType.ADVENTURE);
            furan.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            secondFuran.teleportTo(origin.getX() + 6.5, origin.getY() + 0.5, origin.getZ() + 0.5);
            pachuri.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 3.5);

            game.gameMode = SREGameModes.MURDER;
            game.addRole(furan, RedHouseRoles.FURANDORU, false);
            game.addRole(secondFuran, RedHouseRoles.FURANDORU, false);
            game.addRole(pachuri, RedHouseRoles.PACHURI, false);
            game.setGameStatus(GameStatus.ACTIVE);

            // Check inside furandoru safe time: Furandoru must STILL see another Furandoru in pink (not hidden)
            clock.setTime(GameConstants.getFurandoruSafeLine());
            service.markInstinctDirty();
            service.tick();

            // 1. Furandoru sees Pachuri with green instinct override (0xFF02E002)
            Integer furanToPachuri = furanWire.view().getInstinctColorOverride(pachuri.getUUID());
            helper.assertTrue(Integer.valueOf(0xFF02E002).equals(furanToPachuri),
                    "Furandoru must receive green instinct override for Pachuri, got " + furanToPachuri);

            // 2. Two Furandorus always see each other in pink (0xFFFFAFAF), even during safe time
            helper.assertTrue(!furanWire.view().isInstinctHidden(secondFuran.getUUID())
                            && Integer.valueOf(0xFFFFAFAF).equals(furanWire.view().getInstinctColorOverride(secondFuran.getUUID())),
                    "Furandoru must see another Furandoru in pink during safe time without hiding");
            helper.assertTrue(!secondFuranWire.view().isInstinctHidden(furan.getUUID())
                            && Integer.valueOf(0xFFFFAFAF).equals(secondFuranWire.view().getInstinctColorOverride(furan.getUUID())),
                    "Second Furandoru must see first Furandoru in pink during safe time without hiding");

            // 3. Pachuri within 5 blocks sees Furandoru override
            Integer pachuriToFuranNear = pachuriWire.view().getInstinctColorOverride(furan.getUUID());
            helper.assertTrue(Integer.valueOf(RedHouseRoles.FURANDORU.color()).equals(pachuriToFuranNear),
                    "Pachuri within 5 blocks must receive Furandoru instinct override, got " + pachuriToFuranNear);

            // 4. Past safe line and > 5 blocks away: Furandoru keeps green for Pachuri and pink for second Furandoru
            clock.setTime(GameConstants.getFurandoruSafeLine() - 1);
            pachuri.teleportTo(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 12.5);
            service.markInstinctDirty();
            service.tick();
            helper.assertTrue(Integer.valueOf(0xFF02E002).equals(furanWire.view().getInstinctColorOverride(pachuri.getUUID())),
                    "Furandoru must keep persistent green override for Pachuri at any distance");
            helper.assertTrue(Integer.valueOf(0xFFFFAFAF).equals(furanWire.view().getInstinctColorOverride(secondFuran.getUUID())),
                    "Furandoru must keep persistent pink override for another Furandoru after safe time");
            helper.assertTrue(pachuriWire.view().getInstinctColorOverride(furan.getUUID()) == null,
                    "Pachuri beyond 5 blocks should not keep proximity Furandoru override");
        } finally {
            clock.setTime(prevTime);
            game.gameMode = prevMode;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }
}
