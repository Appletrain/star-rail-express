package io.wifi.starrailexpress.content.block_entity;

import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ActionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ComparisonType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.ConditionType;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.LogicOperator;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerAction;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.TriggerCondition;
import io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.WorldTimeType;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class EntityInteractionQueryPlannerTest {

    private static final double MAX = EntityInteractionBlockEntity.MAX_RANGE;

    private static final class StubWorld implements EntityInteractionQueryPlanner.WorldSnapshot {
        boolean gameRunning = true;
        int psychosActive = 0;
        boolean blackout = false;
        boolean monitorBroken = false;
        long dayTime = 1000L;
        int playerCount = 10;
        int aliveCount = 8;
        boolean validClick = false;
        boolean validClickTriggerOnce = false;
        boolean redstone = false;
        final AtomicInteger aliveQueries = new AtomicInteger();

        @Override public boolean isGameRunning() { return gameRunning; }
        @Override public int getPsychosActive() { return psychosActive; }
        @Override public boolean isBlackoutActive() { return blackout; }
        @Override public boolean isMonitorBroken() { return monitorBroken; }
        @Override public long getDayTime() { return dayTime; }
        @Override public int getPlayerCount() { return playerCount; }
        @Override public int getAlivePlayerCount() {
            aliveQueries.incrementAndGet();
            return aliveCount;
        }
        @Override public boolean hasAnyValidRightClick(boolean triggerOnce) {
            return triggerOnce ? validClickTriggerOnce : validClick;
        }
        @Override public boolean isReceivedRedstoneSignal() { return redstone; }
    }

    private static TriggerCondition cond(ConditionType type, double value, LogicOperator op) {
        TriggerCondition c = new TriggerCondition();
        c.type = type;
        c.value = value;
        c.logicOperator = op;
        return c;
    }

    private static TriggerCondition cond(ConditionType type, LogicOperator op) {
        return cond(type, 0.0, op);
    }

    private static TriggerAction action(ActionType type) {
        TriggerAction a = new TriggerAction();
        a.type = type;
        return a;
    }

    @Test
    void skipsEmptyConditionsAndAlwaysFalseTickConditions() {
        StubWorld world = new StubWorld();
        assertFalse(EntityInteractionQueryPlanner.planTick(List.of(), 0, 1200, 1, MAX, world, null).canTriggerAnyPlayer());

        for (ConditionType eventOnly : List.of(ConditionType.DEATH, ConditionType.USE_ITEM, ConditionType.SPEAK)) {
            var plan = EntityInteractionQueryPlanner.planTick(
                    List.of(cond(eventOnly, LogicOperator.AND)), 0, 1200, 1, MAX, world, null);
            assertFalse(plan.canTriggerAnyPlayer(), eventOnly + " alone must skip search in tick");
        }
    }

    @Test
    void narrowsSpatialConditionsAndRespectsNegativeOrNaNBounds() {
        StubWorld world = new StubWorld();

        assertEquals(0.0, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PASS_THROUGH, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
        assertEquals(4.5, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PROXIMITY_SPHERE, 4.5, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
        assertEquals(7.0, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PROXIMITY_LINE, 7.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
        assertEquals(6.0, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.LOOKING_AT, 5.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
        assertEquals(3.0, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.STANDING_ON_BLOCK, 3.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
        assertEquals(8.0, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PLAYER_DAMAGED_BY_PLAYER, 8.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
        assertEquals(9.0, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PLAYER_DAMAGED_BY_NON_PLAYER, 9.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());

        // Distance-based conditions with negative radius can never match
        assertFalse(EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PROXIMITY_SPHERE, -1.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).canTriggerAnyPlayer());
        assertFalse(EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.LOOKING_AT, Double.NaN, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).canTriggerAnyPlayer());

        // Box-inflate conditions with negative radius fall back safely to MAX
        assertEquals(MAX, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.STANDING_ON_BLOCK, -0.5, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());

        // Radii larger than MAX clamp to MAX
        assertEquals(MAX, EntityInteractionQueryPlanner.planTick(
                List.of(cond(ConditionType.PROXIMITY_SPHERE, 250.0, LogicOperator.AND)), 0, 1200, 1, MAX, world, null).trueRange());
    }

    @Test
    void skipsTimerRedstoneAndClickWhenInactiveAndNarrowsWhenActive() {
        StubWorld world = new StubWorld();

        // TIMER(2.0s = 40 ticks) AND PROXIMITY_SPHERE(5.0)
        List<TriggerCondition> timerSphere = List.of(
                cond(ConditionType.TIMER, 2.0, LogicOperator.AND),
                cond(ConditionType.PROXIMITY_SPHERE, 5.0, LogicOperator.AND));
        byte[] cache = new byte[2];
        assertFalse(EntityInteractionQueryPlanner.planTick(timerSphere, 0, 1200, 39, MAX, world, cache).canTriggerAnyPlayer());
        assertEquals(1, cache[0], "false TIMER must be cached as 1");

        var onTick = EntityInteractionQueryPlanner.planTick(timerSphere, 0, 1200, 40, MAX, world, cache);
        assertTrue(onTick.canTriggerAnyPlayer());
        assertEquals(5.0, onTick.trueRange());
        assertEquals(2, cache[0], "true TIMER must be cached as 2");

        // REDSTONE_SIGNAL AND PASS_THROUGH
        List<TriggerCondition> redstonePass = List.of(
                cond(ConditionType.REDSTONE_SIGNAL, LogicOperator.AND),
                cond(ConditionType.PASS_THROUGH, LogicOperator.AND));
        world.redstone = false;
        assertFalse(EntityInteractionQueryPlanner.planTick(redstonePass, 0, 1200, 1, MAX, world, null).canTriggerAnyPlayer());
        world.redstone = true;
        assertEquals(0.0, EntityInteractionQueryPlanner.planTick(redstonePass, 0, 1200, 1, MAX, world, null).trueRange());

        // CLICK_BLOCK (triggerOnce=true) AND PROBABILITY(50%)
        TriggerCondition clickOnce = cond(ConditionType.CLICK_BLOCK, LogicOperator.AND);
        clickOnce.triggerOnce = true;
        List<TriggerCondition> clickProb = List.of(clickOnce, cond(ConditionType.PROBABILITY, 50.0, LogicOperator.AND));
        world.validClick = true;
        world.validClickTriggerOnce = false;
        var skippedClick = EntityInteractionQueryPlanner.planTick(clickProb, 0, 1200, 1, MAX, world, null);
        assertFalse(skippedClick.canTriggerAnyPlayer());
        assertTrue(skippedClick.hasClickBlockTriggerOnce());

        world.validClickTriggerOnce = true;
        var activeClick = EntityInteractionQueryPlanner.planTick(clickProb, 0, 1200, 1, MAX, world, null);
        assertTrue(activeClick.canTriggerAnyPlayer());
        assertEquals(2.0, activeClick.trueRange());
    }

    private record AtomSpec(String name, TriggerCondition condition, double maxValidDist, boolean canBeTrue, boolean canBeFalse) {
        boolean evalAt(double dist, boolean coinFlip) {
            if (!canBeTrue) return false;
            if (!canBeFalse) return true;
            if (dist > maxValidDist) return false;
            return coinFlip;
        }
    }

    @Test
    void handlesComplexBooleanChainsEquivalentlyToBruteForceReference() {
        // Exhaustively verify AND / OR / NAND / NOR left-associative soundness across 3-condition chains.

        StubWorld world = new StubWorld();
        world.gameRunning = true;
        world.blackout = false;
        world.redstone = false;
        world.validClick = true;

        TriggerCondition cPass = cond(ConditionType.PASS_THROUGH, LogicOperator.AND);
        TriggerCondition cSphere5 = cond(ConditionType.PROXIMITY_SPHERE, 5.0, LogicOperator.AND);
        TriggerCondition cClick = cond(ConditionType.CLICK_BLOCK, LogicOperator.AND);
        TriggerCondition cProb = cond(ConditionType.PROBABILITY, 50.0, LogicOperator.AND);
        TriggerCondition cTimerTrue = cond(ConditionType.TIMER, 1.0, LogicOperator.AND); // tick=20 -> true
        TriggerCondition cTimerFalse = cond(ConditionType.TIMER, 2.0, LogicOperator.AND); // tick=20 -> false
        TriggerCondition cRunning = cond(ConditionType.GAME_RUNNING, LogicOperator.AND); // true
        TriggerCondition cBlackout = cond(ConditionType.IS_BLACKOUT, LogicOperator.AND); // false
        TriggerCondition cDeath = cond(ConditionType.DEATH, LogicOperator.AND); // false

        List<AtomSpec> atoms = List.of(
                new AtomSpec("PASS", cPass, 0.0, true, true),
                new AtomSpec("SPHERE5", cSphere5, 5.0, true, true),
                new AtomSpec("CLICK", cClick, 2.0, true, true),
                new AtomSpec("PROB", cProb, MAX, true, true),
                new AtomSpec("TIMER_T", cTimerTrue, MAX, true, false),
                new AtomSpec("TIMER_F", cTimerFalse, MAX, false, true),
                new AtomSpec("RUN_T", cRunning, MAX, true, false),
                new AtomSpec("BLK_F", cBlackout, MAX, false, true),
                new AtomSpec("DEATH_F", cDeath, MAX, false, true)
        );
        double[] sampleDistances = {0.0, 1.5, 2.0, 3.5, 5.0, 12.0, 80.0, 100.0};
        LogicOperator[] ops = LogicOperator.values();

        int verifiedChains = 0;
        for (AtomSpec a0 : atoms) {
            for (AtomSpec a1 : atoms) {
                for (LogicOperator op0 : ops) {
                    // 2-condition chain
                    verifyChainSoundness(List.of(a0, a1), List.of(op0), world, 20, sampleDistances);
                    verifiedChains++;
                    // Representative 3-condition chains covering all ops
                    for (LogicOperator op1 : ops) {
                        verifyChainSoundness(List.of(a0, a1, atoms.get((verifiedChains) % atoms.size())),
                                List.of(op0, op1), world, 20, sampleDistances);
                        verifiedChains++;
                    }
                }
            }
        }
        assertTrue(verifiedChains > 1000);

        // Specifically verify double-NOR deduction: !(!(PASS || PASS) || SPHERE5) == PASS && !SPHERE5 -> trueRange == 0.0
        List<TriggerCondition> doubleNor = List.of(
                cond(ConditionType.PASS_THROUGH, LogicOperator.NOR),
                cond(ConditionType.PASS_THROUGH, LogicOperator.NOR),
                cond(ConditionType.PROXIMITY_SPHERE, 5.0, LogicOperator.AND));
        assertEquals(0.0, EntityInteractionQueryPlanner.planTick(doubleNor, 0, 1200, 20, MAX, world, null).trueRange());

        // Verify NAND does NOT drop distant players: !(PASS && TIMER_T) is TRUE for distant players
        List<TriggerCondition> passNandTimer = List.of(
                cond(ConditionType.PASS_THROUGH, LogicOperator.NAND),
                cond(ConditionType.TIMER, 1.0, LogicOperator.AND));
        assertEquals(MAX, EntityInteractionQueryPlanner.planTick(passNandTimer, 0, 1200, 20, MAX, world, null).trueRange());

        // Verify OR with non-spatial condition keeps MAX range
        List<TriggerCondition> passOrProb = List.of(
                cond(ConditionType.PASS_THROUGH, LogicOperator.OR),
                cond(ConditionType.PROBABILITY, 10.0, LogicOperator.AND));
        assertEquals(MAX, EntityInteractionQueryPlanner.planTick(passOrProb, 0, 1200, 20, MAX, world, null).trueRange());

        // Verify NOR with constant TRUE skips completely: !(PASS || RUNNING_TRUE) == false
        List<TriggerCondition> passNorRunning = List.of(
                cond(ConditionType.PASS_THROUGH, LogicOperator.NOR),
                cond(ConditionType.GAME_RUNNING, LogicOperator.AND));
        assertFalse(EntityInteractionQueryPlanner.planTick(passNorRunning, 0, 1200, 20, MAX, world, null).canTriggerAnyPlayer());
    }

    private static void verifyChainSoundness(
            List<AtomSpec> specs,
            List<LogicOperator> ops,
            StubWorld world,
            int timerTick,
            double[] distances) {
        List<TriggerCondition> chain = new ArrayList<>(specs.size());
        for (int i = 0; i < specs.size(); i++) {
            TriggerCondition src = specs.get(i).condition();
            TriggerCondition copy = new TriggerCondition();
            copy.type = src.type;
            copy.value = src.value;
            copy.triggerOnce = src.triggerOnce;
            copy.logicOperator = i < ops.size() ? ops.get(i) : LogicOperator.AND;
            chain.add(copy);
        }
        var plan = EntityInteractionQueryPlanner.planTick(chain, 0, 1200, timerTick, MAX, world, null);

        int combinations = 1 << specs.size();
        for (double dist : distances) {
            for (int mask = 0; mask < combinations; mask++) {
                boolean acc = specs.get(0).evalAt(dist, (mask & 1) != 0);
                for (int i = 1; i < specs.size(); i++) {
                    boolean cur = specs.get(i).evalAt(dist, ((mask >> i) & 1) != 0);
                    acc = switch (ops.get(i - 1)) {
                        case AND -> acc && cur;
                        case OR -> acc || cur;
                        case NAND -> !(acc && cur);
                        case NOR -> !(acc || cur);
                    };
                }
                if (acc) {
                    assertTrue(plan.canTriggerAnyPlayer(),
                            "Planner falsely skipped satisfiable chain at dist=" + dist + " ops=" + ops);
                    assertTrue(dist <= plan.trueRange() + 1e-9,
                            "Planner range " + plan.trueRange() + " missed satisfiable player at dist=" + dist + " ops=" + ops);
                }
            }
        }
    }

    @Test
    void detectsWhenFirstPlayerActionCanAlterEnvironmentForLaterPlayers() {
        TriggerAction selfTeleport = action(ActionType.TELEPORT);
        selfTeleport.teleportTarget = 0;
        TriggerAction allTeleport = action(ActionType.TELEPORT);
        allTeleport.teleportTarget = 2;

        assertFalse(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(action(ActionType.COIN_CHANGE), selfTeleport), false));
        assertTrue(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(allTeleport), false));
        assertTrue(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(action(ActionType.RESURRECT)), false));
        assertTrue(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(action(ActionType.EXECUTE_COMMAND)), false));

        // World-mutating action only expands when a mutable world condition is present
        assertFalse(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(action(ActionType.BLACKOUT)), false));
        assertTrue(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(action(ActionType.BLACKOUT)), true));
        assertTrue(EntityInteractionQueryPlanner.actionsRequireMidTickExpansion(
                List.of(action(ActionType.FORCE_KILL)), true));
    }

    @Test
    void cachesWorldConditionsAndComparesTimeAndAliveCountAccurately() {
        StubWorld world = new StubWorld();
        world.aliveCount = 6;
        world.dayTime = 6000L; // NOON

        TriggerCondition aliveGe5 = cond(ConditionType.ALIVE_PLAYERS, 5.0, LogicOperator.AND);
        aliveGe5.comparison = ComparisonType.GREATER_EQUAL;
        TriggerCondition noon = cond(ConditionType.WORLD_TIME, 0.0, LogicOperator.AND);
        noon.worldTimeType = WorldTimeType.NOON;
        TriggerCondition elapsedGe2Min = cond(ConditionType.ELAPSED_TIME, 2.0, LogicOperator.AND);
        elapsedGe2Min.comparison = ComparisonType.GREATER_EQUAL;

        byte[] cache = new byte[3];
        var plan = EntityInteractionQueryPlanner.planTick(
                List.of(aliveGe5, noon, elapsedGe2Min), 2400L, 1200L, 1, MAX, world, cache);
        assertTrue(plan.canTriggerAnyPlayer());
        assertTrue(plan.hasMutableWorldCondition());
        assertEquals(2, cache[0]);
        assertEquals(2, cache[1]);
        assertEquals(2, cache[2]);
        assertEquals(1, world.aliveQueries.get(), "ALIVE_PLAYERS must be computed once during planning");
    }

    @Test
    void bytecodeRegressionNoFullRangeGetEntitiesOfClassOrStreamsInTick() throws Exception {
        String resource = "io/wifi/starrailexpress/content/block_entity/EntityInteractionBlockEntity.class";
        try (InputStream in = EntityInteractionBlockEntity.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "Compiled class must be on test classpath");
            List<String> offendingCalls = new ArrayList<>();
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!name.equals("tick") && !name.equals("checkSingleCondition")) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                            if (name.equals("tick") && mName.equals("getEntitiesOfClass")) {
                                offendingCalls.add(name + " -> " + owner + "." + mName);
                            }
                            if (owner.equals("java/util/stream/Stream")) {
                                offendingCalls.add(name + " -> Stream." + mName);
                            }
                        }
                    };
                }
            }, 0);
            assertTrue(offendingCalls.isEmpty(),
                    "Hot tick/condition methods must not call getEntitiesOfClass or Stream ops: " + offendingCalls);
        }
    }
}
