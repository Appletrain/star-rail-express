package io.wifi.starrailexpress;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode.PassiveIncomeTier;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NaturalPassiveIncomeTest {

    private static SRERole role(String id, boolean innocent, boolean canUseKiller) {
        return new NormalRole(ResourceLocation.parse("test:" + id), 0, innocent, canUseKiller,
                SRERole.MoodType.REAL, 200, false);
    }

    private static ClassNode readClass(String internalName) throws IOException {
        ClassNode node = new ClassNode();
        try (var in = NaturalPassiveIncomeTest.class.getResourceAsStream("/" + internalName + ".class")) {
            assertNotNull(in, "Missing class: " + internalName);
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }

    private static Integer pushIntValue(AbstractInsnNode insn) {
        if (insn == null) return null;
        int op = insn.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) return op - Opcodes.ICONST_0;
        if (insn instanceof IntInsnNode i && (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH)) return i.operand;
        return null;
    }

    @Test
    void defaultConfigUses30sForKillerAndVigilanteAnd60sForCivilian() throws IOException {
        ClassNode config = readClass("io/wifi/starrailexpress/SREConfig");
        MethodNode ctor = config.methods.stream()
                .filter(m -> "<init>".equals(m.name) && "()V".equals(m.desc))
                .findFirst()
                .orElseThrow();

        Map<String, Integer> intDefaults = new HashMap<>();
        AbstractInsnNode prev = null;
        for (AbstractInsnNode insn : ctor.instructions) {
            if (insn instanceof FieldInsnNode field
                    && field.getOpcode() == Opcodes.PUTFIELD
                    && "io/wifi/starrailexpress/SREConfig".equals(field.owner)
                    && "I".equals(field.desc)) {
                Integer val = pushIntValue(prev);
                if (val != null) intDefaults.put(field.name, val);
            }
            if (insn.getOpcode() != -1) prev = insn;
        }
        assertEquals(5, intDefaults.get("passiveMoneyAmount"));
        assertEquals(30, intDefaults.get("passiveMoneyInterval"));
        assertEquals(5, intDefaults.get("civilianPassiveMoneyAmount"));
        assertEquals(60, intDefaults.get("civilianPassiveMoneyInterval"));
    }

    @Test
    void configMigrationUpdatesLegacy15sDefaultOnce() throws IOException {
        ClassNode config = readClass("io/wifi/starrailexpress/SREConfig");
        assertTrue(config.fields.stream().anyMatch(f -> "migratedPassiveMoneyInterval".equals(f.name) && "Z".equals(f.desc)),
                "SREConfig must declare migratedPassiveMoneyInterval");
        MethodNode migrate = config.methods.stream()
                .filter(m -> "applyMigrations".equals(m.name))
                .findFirst()
                .orElseThrow();

        boolean readsFlag = false;
        boolean writesFlag = false;
        boolean checksLegacy15 = false;
        boolean writesDefault30 = false;
        AbstractInsnNode prev = null;
        for (AbstractInsnNode insn : migrate.instructions) {
            if (insn instanceof FieldInsnNode field && "io/wifi/starrailexpress/SREConfig".equals(field.owner)) {
                if ("migratedPassiveMoneyInterval".equals(field.name)) {
                    if (field.getOpcode() == Opcodes.GETFIELD) readsFlag = true;
                    if (field.getOpcode() == Opcodes.PUTFIELD) writesFlag = true;
                }
                if ("passiveMoneyInterval".equals(field.name) && field.getOpcode() == Opcodes.PUTFIELD) {
                    if (Integer.valueOf(30).equals(pushIntValue(prev))) writesDefault30 = true;
                }
            }
            if (Integer.valueOf(15).equals(pushIntValue(insn))) checksLegacy15 = true;
            if (insn.getOpcode() != -1) prev = insn;
        }
        assertTrue(readsFlag && writesFlag, "applyMigrations must read and persist migratedPassiveMoneyInterval");
        assertTrue(checksLegacy15 && writesDefault30, "applyMigrations must migrate legacy passiveMoneyInterval 15 -> 30");
    }

    @Test
    void passiveMoneyTickerScheduleAndNonPositiveGuardsWork() {
        // 30s -> 600 ticks, 5 coins
        assertEquals(5, GameConstants.getPassiveMoneyAmount(0L, 30, 5));
        assertEquals(0, GameConstants.getPassiveMoneyAmount(300L, 30, 5));
        assertEquals(5, GameConstants.getPassiveMoneyAmount(600L, 30, 5));
        assertEquals(5, GameConstants.getPassiveMoneyAmount(1200L, 30, 5));

        // 60s -> 1200 ticks, 5 coins
        assertEquals(5, GameConstants.getPassiveMoneyAmount(0L, 60, 5));
        assertEquals(0, GameConstants.getPassiveMoneyAmount(600L, 60, 5));
        assertEquals(5, GameConstants.getPassiveMoneyAmount(1200L, 60, 5));

        // Zero or negative interval/amount must never throw ArithmeticException
        assertEquals(0, GameConstants.getPassiveMoneyAmount(600L, 0, 5));
        assertEquals(0, GameConstants.getPassiveMoneyAmount(600L, -10, 5));
        assertEquals(0, GameConstants.getPassiveMoneyAmount(600L, 30, 0));
        assertEquals(0, GameConstants.getPassiveMoneyAmount(600L, 30, -5));
    }

    @Test
    void roleTiersClassifyKillersVigilantesCiviliansNeutralsAndExplicitOverrides() {
        SRERole killer = role("killer", false, true);
        SRERole vigilante = role("vigilante", true, false).setVigilanteTeam(true);
        SRERole civilian = role("civilian", true, false);
        SRERole avaricious = role("avaricious", false, true).setPassiveIncome(false);
        SRERole jester = role("jester", false, false).setNeutralForKiller(true).setPassiveIncome(true);
        SRERole taotie = role("taotie", false, false).setNeutrals(true).setCanHavePassiveIncome(true);
        SRERole neutral = role("arsonist", false, false).setNeutrals(true);
        SRERole neutralForKiller = role("wind_yaose", false, false).setNeutralForKiller(true);
        SRERole neutralForInnocent = role("amnesiac", false, false).setNeutralForInnocent(true).setPassiveIncome(false);

        assertEquals(PassiveIncomeTier.STANDARD, SREMurderGameMode.resolvePassiveIncomeTier(killer, false));
        assertEquals(PassiveIncomeTier.STANDARD, SREMurderGameMode.resolvePassiveIncomeTier(vigilante, false));
        assertEquals(PassiveIncomeTier.CIVILIAN, SREMurderGameMode.resolvePassiveIncomeTier(civilian, false));

        // Explicit opt-outs and opt-ins
        assertTrue(avaricious.isPassiveIncomeDisabled());
        assertFalse(avaricious.canAutoAddMoney());
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(avaricious, false));
        assertEquals(PassiveIncomeTier.STANDARD, SREMurderGameMode.resolvePassiveIncomeTier(jester, false));
        assertEquals(PassiveIncomeTier.STANDARD, SREMurderGameMode.resolvePassiveIncomeTier(taotie, false));

        // Ordinary neutrals receive no natural passive income
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(neutral, false));
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(neutralForKiller, false));
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(neutralForInnocent, false));

        // Converted civilian loses civilian natural income
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(civilian, true));
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(null, false));
    }

    @Test
    void dynamicFactionMutationsAndPackCheckpointSyncPassiveIncome() {
        // Simulates vanilla-override promoting Mercenary from neutral to killer
        SRERole mercenary = role("mercenary", false, false).setNeutrals(true);
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(mercenary, false));
        Runnable restore = mercenary.checkpointPackDefaults();
        mercenary.setCanUseKiller(true);
        assertTrue(mercenary.canAutoAddMoney());
        assertEquals(PassiveIncomeTier.STANDARD, SREMurderGameMode.resolvePassiveIncomeTier(mercenary, false));
        restore.run();
        assertFalse(mercenary.canAutoAddMoney());
        assertEquals(PassiveIncomeTier.NONE, SREMurderGameMode.resolvePassiveIncomeTier(mercenary, false));

        // Simulates RolePack changing a killer role into civilian
        SRERole reassigned = role("reassigned", false, true);
        assertEquals(PassiveIncomeTier.STANDARD, SREMurderGameMode.resolvePassiveIncomeTier(reassigned, false));
        reassigned.setCanUseKiller(false).setInnocent(true);
        assertFalse(reassigned.canAutoAddMoney());
        assertEquals(PassiveIncomeTier.CIVILIAN, SREMurderGameMode.resolvePassiveIncomeTier(reassigned, false));
    }

    @Test
    void murderGameModeLoopUsesOnlyNaturalPassiveIncomeWithEliminationAndExclusionGuards() throws IOException {
        ClassNode node = new ClassNode();
        try (var in = getClass().getResourceAsStream("/io/wifi/starrailexpress/game/modes/SREMurderGameMode.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(node, 0);
        }
        MethodNode loop = node.methods.stream()
                .filter(m -> "tickServerGameLoop".equals(m.name))
                .findFirst()
                .orElseThrow();

        int awardCalls = 0;
        boolean checksExcluded = false;
        boolean checksEliminated = false;
        boolean checksSwallowedIncome = false;
        boolean resolvesTier = false;
        List<String> ledgerCategories = new ArrayList<>();
        for (var insn : loop.instructions) {
            if (insn instanceof MethodInsnNode call) {
                if ("io/wifi/starrailexpress/cca/SREPlayerShopComponent".equals(call.owner)
                        && "award".equals(call.name)
                        && "(ILio/wifi/starrailexpress/contract/economy/EconomyEvents$LedgerCategory;)V".equals(call.desc)) {
                    awardCalls++;
                }
                if ("io/wifi/starrailexpress/api/PlayerParticipationFilter".equals(call.owner)
                        && "isExcluded".equals(call.name)) {
                    checksExcluded = true;
                }
                if ("io/wifi/starrailexpress/game/GameUtils".equals(call.owner)
                        && "isPlayerEliminated".equals(call.name)) {
                    checksEliminated = true;
                }
                if ("io/wifi/starrailexpress/game/GameUtils".equals(call.owner)
                        && "canReceiveSwallowedIncome".equals(call.name)) {
                    checksSwallowedIncome = true;
                }
                if ("io/wifi/starrailexpress/game/modes/SREMurderGameMode".equals(call.owner)
                        && "resolvePassiveIncomeTier".equals(call.name)) {
                    resolvesTier = true;
                }
            } else if (insn instanceof FieldInsnNode field
                    && "io/wifi/starrailexpress/contract/economy/EconomyEvents$LedgerCategory".equals(field.owner)) {
                ledgerCategories.add(field.name);
            }
        }
        assertEquals(2, awardCalls, "Fast and civilian passive income branches must each call shop.award");
        assertEquals(List.of("NATURAL_PASSIVE_INCOME", "NATURAL_PASSIVE_INCOME"), ledgerCategories,
                "All natural economy payouts must be booked under NATURAL_PASSIVE_INCOME");
        assertTrue(checksExcluded, "Natural passive income must skip excluded players");
        assertTrue(checksSwallowedIncome, "Taotie captives must retain their original passive income tier");
        assertTrue(checksEliminated, "Natural passive income must skip eliminated players");
        assertTrue(resolvesTier, "tickServerGameLoop must delegate tier classification to resolvePassiveIncomeTier");
    }

    @Test
    void superLooseEndGuardsAliveBeforePassiveAwardAndLangsMatch30s() throws IOException {
        ClassNode loose = readClass("io/wifi/starrailexpress/game/modes/SRESuperLooseEndGameMode");
        MethodNode loop = loose.methods.stream()
                .filter(m -> "tickServerGameLoop".equals(m.name))
                .findFirst()
                .orElseThrow();
        int aliveIdx = -1;
        int awardIdx = -1;
        int idx = 0;
        for (var insn : loop.instructions) {
            if (insn instanceof MethodInsnNode call) {
                if ("isPlayerAliveAndSurvivalIgnoreShitSplit".equals(call.name) && aliveIdx < 0) aliveIdx = idx;
                if ("award".equals(call.name) && awardIdx < 0) awardIdx = idx;
            }
            idx++;
        }
        assertTrue(aliveIdx >= 0 && awardIdx > aliveIdx,
                "SRESuperLooseEndGameMode must check player survival before awarding passive income");

        try (var zhIn = getClass().getResourceAsStream("/assets/role_modifier_intro/lang/zh_cn.json");
             var enIn = getClass().getResourceAsStream("/assets/role_modifier_intro/lang/en_us.json")) {
            assertNotNull(zhIn);
            assertNotNull(enIn);
            String zh = new String(zhIn.readAllBytes(), StandardCharsets.UTF_8);
            String en = new String(enIn.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(zh.contains("每 30 秒被动获 5 金币"));
            assertFalse(zh.contains("每 15 秒被动获 5 金币"));
            assertTrue(en.contains("Earn 5 coins every 30s while alive."));
            assertFalse(en.contains("Earn 5 coins every 15s while alive."));
        }
    }
}
