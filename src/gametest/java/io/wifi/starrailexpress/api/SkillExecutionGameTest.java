package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill.Phase;
import io.wifi.starrailexpress.api.SkillExecutionService.Result;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class SkillExecutionGameTest implements FabricGameTest {
    private static Result press(ServerPlayer actor) {
        return SkillExecutionService.execute(actor, null, 0, Phase.PRESS, false, false);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void restrictionsSeparatePossessionAndOneShotFailure(GameTestHelper helper) {
        var actor = FakePlayer.get(helper.getLevel());
        var game = SREGameWorldComponent.KEY.get(actor.level());
        var role = new NormalRole(SRE.id("restriction_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true);
        var before = new AtomicInteger();
        OnRoleSkillUse.BEFORE.register((player, current) -> {
            if (current == role) before.incrementAndGet();
            return true;
        });
        RoleSkill.register(role, RoleSkill.skill(SRE.id("handler_probe"), "probe", context -> true).build());
        game.setGameStatus(GameStatus.ACTIVE);
        game.isSkillAvailable = true;
        game.addRole(actor, role, false);
        try {
            actor.addEffect(new MobEffectInstance(ModEffects.SKILL_FREEZED, 20));
            helper.assertTrue(RoleSkill.blockForSpectator(actor, true), "Possession bypassed freeze");
            actor.removeEffect(ModEffects.SKILL_FREEZED);
            actor.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 20));
            helper.assertTrue(RoleSkill.blockForSpectator(actor) && !RoleSkill.blockForSpectator(actor, true), "Ban bypass");
            actor.removeEffect(ModEffects.SKILL_BANED);
            actor.addEffect(new MobEffectInstance(ModEffects.TIME_STOP, 20));
            helper.assertTrue(RoleSkill.blockForSpectator(actor, true), "Possession bypassed time stop");
            TimeStopEffect.canMovePlayers.add(actor.getUUID());
            helper.assertTrue(!RoleSkill.blockForSpectator(actor), "Time stop exemption ignored");
            actor.removeEffect(ModEffects.TIME_STOP);
            actor.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 20));
            helper.assertTrue(press(actor) == Result.BLOCKED && RoleSkill.beginUsePossessed(actor), "Safe time bypass");
            actor.addEffect(new MobEffectInstance(ModEffects.NEXT_SKILL_BANED, 20));
            helper.assertTrue(press(actor) == Result.BLOCKED && actor.hasEffect(ModEffects.NEXT_SKILL_BANED),
                    "Early denial consumed the pending failure");
            actor.removeEffect(ModEffects.SAFE_TIME);
            helper.assertTrue(press(actor) == Result.BLOCKED && !actor.hasEffect(ModEffects.NEXT_SKILL_BANED)
                    && actor.hasEffect(ModEffects.SKILL_BANED) && before.get() == 1, "Failure reached BEFORE");
            actor.removeEffect(ModEffects.SKILL_BANED);
            helper.assertTrue(press(actor) == Result.SUCCESS && before.get() == 2, "One-shot failure repeated");
        } finally {
            TimeStopEffect.canMovePlayers.remove(actor.getUUID());
            actor.removeEffect(ModEffects.TIME_STOP);
            actor.removeEffect(ModEffects.SKILL_FREEZED);
            actor.removeEffect(ModEffects.SKILL_BANED);
            actor.removeEffect(ModEffects.SAFE_TIME);
            actor.removeEffect(ModEffects.NEXT_SKILL_BANED);
            actor.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            RoleSkill.unregister(role.identifier());
            game.clearRoleMap(false);
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void onlyUnhandledMayDelegate(GameTestHelper helper) {
        var actor = FakePlayer.get(helper.getLevel());
        var game = SREGameWorldComponent.KEY.get(actor.level());
        var role = new NormalRole(SRE.id("skill_route"), 0, true, false, SRERole.MoodType.REAL, 100, true) {
            Result result = Result.REJECTED;
            int calls;
            @Override public Result onAbilityUseResult(ServerPlayer player) {
                calls++;
                return result;
            }
        };
        var successes = new AtomicInteger();
        OnRoleSkillUse.AFTER.register((player, current) -> {
            if (current == role) successes.incrementAndGet();
            return true;
        });
        game.setGameStatus(GameStatus.ACTIVE);
        game.isSkillAvailable = true;
        game.addRole(actor, role, false);
        try {
            helper.assertTrue(press(actor) == Result.REJECTED, "Explicit refusal fell through");
            role.result = Result.UNHANDLED;
            helper.assertTrue(press(actor) == Result.UNHANDLED, "Missing fallback reported success");
            role.result = Result.SUCCESS;
            RoleSkill.register(role, RoleSkill.skill(SRE.id("handler_probe"), "probe", context -> false).build());
            helper.assertTrue(press(actor) == Result.REJECTED && role.calls == 2, "Rejected handler delegated");
            RoleSkill.unregister(role.identifier());
            var calls = new AtomicInteger();
            RoleSkill.register(role, RoleSkill.skill(SRE.id("handler_probe"), "probe", context -> { calls.incrementAndGet(); return false; }).build());
            helper.assertTrue(press(actor) == Result.REJECTED && calls.get() == 1 && role.calls == 2
                    && successes.get() == 0, "Failed handler reported success or delegated");
            RoleSkill.unregister(role.identifier());
            helper.assertTrue(RoleSkill.beginUse(actor) && successes.get() == 1 && role.calls == 3,
                    "Role success was not delivered once");
        } finally {
            RoleSkill.unregister(role.identifier());
            game.clearRoleMap(false);
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void failedCastsNeverSpendOrAnnounce(GameTestHelper helper) {
        var actor = FakePlayer.get(helper.getLevel());
        var game = SREGameWorldComponent.KEY.get(actor.level());
        var ability = SREAbilityPlayerComponent.KEY.get(actor);
        var role = new NormalRole(SRE.id("skill_cost"), 0, true, false, SRERole.MoodType.REAL, 100, true);
        var id = SRE.id("cost_probe");
        var calls = new AtomicInteger();
        var announcements = new AtomicInteger();
        var permitted = new AtomicBoolean(false);
        var changeCooldown = new AtomicBoolean(false);
        OnRoleSkillUse.BEFORE.register((player, current) -> {
            if (current != role) return true;
            if (changeCooldown.getAndSet(false)) ability.setSkillCooldown(id, 10);
            return permitted.get();
        });
        RoleSkill.register(role, RoleSkill.skill(id, "probe", context -> {
            calls.incrementAndGet();
            return true;
        }).withTarget().cooldownTicks(40).charges(1).continuous(2)
                .customAnnounce(context -> { announcements.incrementAndGet(); }).build());
        game.setGameStatus(GameStatus.ACTIVE);
        game.isSkillAvailable = true;
        game.addRole(actor, role, false);
        try {
            helper.assertTrue(press(actor) == Result.BLOCKED, "Veto ignored");
            permitted.set(true);
            helper.assertTrue(SkillExecutionService.execute(actor, UUID.randomUUID(), 0, Phase.PRESS, false, false)
                    == Result.INVALID_TARGET && calls.get() == 0 && announcements.get() == 0, "Invalid target cast");
            changeCooldown.set(true);
            helper.assertTrue(press(actor) == Result.COOLDOWN && calls.get() == 0 && announcements.get() == 0,
                    "Cooldown set by BEFORE was ignored");
            ability.setSkillCooldown(id, 0);
            helper.assertTrue(press(actor) == Result.SUCCESS && press(actor) == Result.COOLDOWN, "Wrong cooldown");
            ability.setSkillCooldown(id, 0);
            helper.assertTrue(press(actor) == Result.INSUFFICIENT_RESOURCES && ability.getCastCount(id) == 1,
                    "Spent an extra charge");
            actor.addEffect(new MobEffectInstance(ModEffects.SKILL_FREEZED, 20));
            helper.assertTrue(!RoleSkill.beginUse(actor, null, 0, Phase.RELEASE, true)
                    && ability.getCastingSkill() == null, "Blocked release left the old cast running");
            helper.assertTrue(calls.get() == 1 && announcements.get() == 1, "Failed request reached the handler or announcement");
        } finally {
            actor.removeEffect(ModEffects.SKILL_FREEZED);
            RoleSkill.unregister(role.identifier());
            ability.init(false);
            game.clearRoleMap(false);
            game.isSkillAvailable = false;
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }
}
