// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;

import java.util.List;

public final class TimeStopReturnGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void skillsAndClockReturnToLatestKnifeKill(GameTestHelper helper) {
        for (var role : List.of(ModRoles.DIO, ModRoles.JOJO, RedHouseRoles.MAID_SAKUYA, TMMRoles.KILLER)) {
            runScenario(helper, role, true);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void shieldGunPassiveImmunityAndForcedStopCannotTriggerReturn(GameTestHelper helper) {
        runScenario(helper, TMMRoles.KILLER, false);
        helper.succeed();
    }

    private static void runScenario(GameTestHelper helper, SRERole role, boolean knifeKills) {
        var world = helper.getLevel();
        var server = world.getServer();
        var game = SREGameWorldComponent.KEY.get(world);
        var timer = SREGameTimeComponent.KEY.get(world);
        int previousTime = timer.time;
        var previousMode = game.gameMode;
        var previousStatus = game.getGameStatus();
        boolean skills = game.isSkillAvailable;
        try (var owner = new TestPlayer(world, "stop_owner");
             var first = new TestPlayer(world, "stop_first");
             var second = new TestPlayer(world, "stop_second");
             var immune = new TestPlayer(world, "stop_immune")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(SREGameWorldComponent.GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            var origin = helper.absolutePos(new BlockPos(2, 2, 2));
            for (var player : List.of(owner, first, second, immune)) {
                player.setGameMode(GameType.ADVENTURE);
                player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
            }
            // Innocent attackers die for killing civilians. Give each attacker a valid opposing target.
            var targetRole = role.isKillerTeam() ? TMMRoles.CIVILIAN : TMMRoles.KILLER;
            game.addRole(owner, role, false);
            game.addRole(immune, RedHouseRoles.MAID_SAKUYA, false);
            game.addRole(first, targetRole, false);
            game.addRole(second, knifeKills ? targetRole : TMMRoles.KILLER, false);
            SREAbilityPlayerComponent.KEY.get(owner).init(false);
            if (role == TMMRoles.KILLER) {
                owner.setItemInHand(InteractionHand.MAIN_HAND, ModItems.TIME_STOP_CLOCK.getDefaultInstance());
                ModItems.TIME_STOP_CLOCK.use(world, owner, InteractionHand.MAIN_HAND);
            } else {
                if (role == ModRoles.DIO) ModComponents.DIO.get(owner).timeStopCharges = 1;
                helper.assertTrue(RoleSkill.beginUse(owner, null, 0, RoleSkill.Phase.PRESS),
                        "Time stop cast failed: " + role.identifier());
            }
            int duration = TimeStopEffect.freezeTime;
            helper.assertTrue(duration > 1 && TimeStopEffect.isPlayerFrozen(first)
                    && !TimeStopEffect.isPlayerFrozen(immune), "Invalid freeze state for " + role.identifier());

            owner.teleportTo(owner.getX() + 1.25, owner.getY(), owner.getZ());
            if (knifeKills) {
                GameUtils.killPlayer(first, false, owner, GameConstants.DeathReasons.KNIFE);
            } else {
                SREArmorPlayerComponent.KEY.get(first).setArmor(1);
                GameUtils.killPlayer(first, false, owner, GameConstants.DeathReasons.KNIFE);
                helper.assertTrue(!first.isSpectator() && SREArmorPlayerComponent.KEY.get(first).getArmor() == 0,
                        "Shield did not absorb knife");
                GameUtils.killPlayer(first, false, owner, GameConstants.DeathReasons.REVOLVER);
            }
            owner.teleportTo(owner.getX(), owner.getY(), owner.getZ() + 1.75);
            Vec3 lastKill = owner.position();
            GameUtils.killPlayer(second, false, knifeKills ? owner : immune, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(first.isSpectator() && second.isSpectator(), "Missing confirmed deaths");
            helper.assertTrue(!owner.isSpectator() && !immune.isSpectator(), "Attacker died during setup");
            owner.teleportTo(owner.getX() + 4, owner.getY(), owner.getZ());
            immune.teleportTo(immune.getX() - 2, immune.getY(), immune.getZ());
            Vec3 moved = owner.position();
            Vec3 passive = immune.position();
            for (int tick = 1; tick < duration; tick++) TimeStopEffect.tickServerFreeze(server);
            helper.assertTrue(owner.position().equals(moved), "Returned before time resumed");
            owner.setDeltaMovement(1, -1, 0);
            owner.fallDistance = 5;
            TimeStopEffect.tickServerFreeze(server);
            helper.assertTrue(owner.position().equals(knifeKills ? lastKill : moved)
                    && immune.position().equals(passive), "Incorrect return position for " + role.identifier());
            if (knifeKills) {
                helper.assertTrue(owner.getDeltaMovement().equals(Vec3.ZERO) && owner.fallDistance == 0,
                        "Return retained velocity or fall distance");
            } else {
                // The manual clock advances the server freeze, not individual effect durations.
                TimeStopEffect.forceStop(server);
                helper.assertTrue(TimeStopEffect.tryTriggerStart(owner, 2, Component.empty()), "Restart failed");
                GameUtils.killPlayer(immune, false, owner, GameConstants.DeathReasons.KNIFE);
                helper.assertTrue(immune.isSpectator(), "Missing knife kill before reset");
                owner.teleportTo(owner.getX() + 3, owner.getY(), owner.getZ());
                Vec3 beforeReset = owner.position();
                TimeStopEffect.resetServerState(server);
                helper.assertTrue(owner.position().equals(beforeReset), "Forced stop teleported owner");
                helper.assertTrue(TimeStopEffect.tryTriggerStart(owner, 1, Component.empty()), "Next freeze failed");
                TimeStopEffect.tickServerFreeze(server);
                helper.assertTrue(owner.position().equals(beforeReset), "Previous kill leaked into next freeze");
            }
        } finally {
            TimeStopEffect.forceStop(server);
            timer.setTime(previousTime);
            game.gameMode = previousMode;
            game.isSkillAvailable = skills;
            game.clearRoleMap(false);
            game.setGameStatus(previousStatus);
        }
    }
}
