package io.wifi.starrailexpress.contract;

import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.*;
import io.wifi.starrailexpress.contract.economy.EconomyEvents;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.*;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CombatEconomyContractTest {
    @Test
    void restrictionsRunBeforeModifiersAndLedgerSeesTheFinalAmountOnce() {
        var ctx = new BalanceMutationContext(null, 10, -50, -100, LedgerCategory.ROLE_SKILL_COST,
                ResourceLocation.parse("probe:transaction"), null);
        var calls = new ArrayList<String>();
        EconomyEvents.MODIFY_BALANCE_MUTATION.register(EconomyEvents.PHASE_MODIFIER, (context, plan) -> {
            if (context != ctx) return plan;
            calls.add("modifier");
            assertEquals(-20, plan.minBalanceFloor());
            return plan.withDelta(plan.adjustedDelta() / 2);
        });
        EconomyEvents.MODIFY_BALANCE_MUTATION.register(EconomyEvents.PHASE_RESTRICTION, (context, plan) -> {
            if (context != ctx) return plan;
            calls.add("restriction");
            return plan.withMinFloor(-20);
        });
        EconomyEvents.BALANCE_COMMITTED.register(EconomyEvents.PHASE_LEDGER_AUDIT, (context, applied, balance) -> {
            if (context != ctx) return;
            calls.add("audit");
            assertEquals(-25, applied);
            assertEquals(-15, balance);
        });
        var plan = EconomyEvents.MODIFY_BALANCE_MUTATION.invoker().modifyMutation(ctx,
                new BalanceMutationPlan(ctx.requestedDelta(), ctx.defaultMinBalanceFloor()));
        int next = plan.applyTo(ctx.oldBalance());
        EconomyEvents.BALANCE_COMMITTED.invoker().onBalanceCommitted(ctx, next - ctx.oldBalance(), next);
        assertEquals(List.of("restriction", "modifier", "audit"), calls);
        assertEquals(-20, plan.withDelta(-500).applyTo(10));
        assertEquals(Integer.MAX_VALUE, plan.withDelta(20).applyTo(Integer.MAX_VALUE - 1));
    }

    @Test
    void gunGuardShortCircuitsAndAcceptedShotsCarryAllSuppressionFlags() {
        var denied = new GunFireContext(null, null, null, null, null, null, null, 0, GunKind.SNIPER, 0);
        var allowed = new GunFireContext(null, null, null, null, null, null, null, 1, GunKind.REVOLVER, 0);
        var calls = new ArrayList<String>();
        WeaponCombatEvents.BEFORE_GUN_FIRE.register(WeaponCombatEvents.PHASE_ROLE_MECHANIC, (ctx, verdict) -> {
            if (ctx != denied && ctx != allowed) return verdict;
            calls.add("role");
            return verdict.withSuppressedAudioAndVisuals().withCooldownMultiplier(.5f);
        });
        WeaponCombatEvents.BEFORE_GUN_FIRE.register(WeaponCombatEvents.PHASE_SECURITY_GUARD, (ctx, verdict) -> {
            if (ctx != denied) return verdict;
            calls.add("guard");
            return FireVerdict.Cancel.fakePropDisarm();
        });
        var bus = WeaponCombatEvents.BEFORE_GUN_FIRE.invoker();
        var initial = FireVerdict.Proceed.defaults(null);
        assertEquals(FireVerdict.Cancel.fakePropDisarm(), bus.onBeforeGunFire(denied, initial));
        assertEquals(List.of("guard"), calls);
        var result = assertInstanceOf(FireVerdict.Proceed.class, bus.onBeforeGunFire(allowed, initial));
        assertTrue(result.suppressSound() && result.suppressTracer() && result.suppressMuzzleFlash());
        assertTrue(result.consumeAmmoOrDurability());
        assertEquals(.5f, result.cooldownMultiplier());
        assertEquals(List.of("guard", "role"), calls);
    }

    @Test
    void immediatePurchaseShortCircuitsDeliveryWithoutExecutingDuringQuotation() {
        var context = new ShopPurchaseContext(null, ResourceLocation.parse("probe:item"), 2, 17, null, 0, null, null);
        var calls = new ArrayList<String>();
        EconomyEvents.BEFORE_SHOP_PURCHASE.register(EconomyEvents.PHASE_MODIFIER, (ctx, current) ->
                ctx == context ? new ShopPurchaseVerdict.AllowInstantEffect(0, () -> calls.add("effect"), 40) : current);
        EconomyEvents.BEFORE_SHOP_PURCHASE.register((ctx, current) -> {
            if (ctx == context) fail("Instant purchase must not fall through to regular item delivery");
            return current;
        });
        var verdict = EconomyEvents.BEFORE_SHOP_PURCHASE.invoker().onBeforePurchase(context,
                new ShopPurchaseVerdict.AllowStandardItem(17, null, -1));
        assertTrue(calls.isEmpty());
        assertEquals(0, verdict.finalPrice());
        assertEquals(40, verdict.postPurchaseCooldownTicks());
        assertInstanceOf(ShopPurchaseVerdict.AllowInstantEffect.class, verdict).instantServerEffect().run();
        assertEquals(List.of("effect"), calls);
    }

    @ParameterizedTest
    @CsvSource({
            "io/wifi/starrailexpress/network/original/GunShootPayload$Receiver, receive",
            "io/wifi/starrailexpress/network/original/SniperShootPayload$Receiver, receive",
            "org/agmas/noellesroles/packet/BanditRevolverShootPayload, extracted",
            "org/agmas/noellesroles/content/item/ZeroOneFiveShootPayload$Receiver, receive",
            "org/agmas/noellesroles/content/item/ShortShotgunItem, releaseUsing",
            "org/agmas/noellesroles/game/roles/innocence/fool/FoolExecutionerGunShootC2SPacket$Receiver, receive"
    })
    void allShotHandlersValidateBeforeSoundDamageAndTelemetry(String owner, String handler) throws IOException {
        var node = read(owner);
        int begin = 0, finish = 0;
        for (var method : node.methods) if (method.name.equals(handler)) for (var instruction : method.instructions) {
            if (!(instruction instanceof MethodInsnNode call)) continue;
            if (call.owner.endsWith("/ServerWeaponPipeline") && call.name.equals("begin")) begin++;
            if (call.owner.endsWith("/ServerWeaponPipeline$Shot") && call.name.equals("finish")) finish++;
            if (call.name.equals("killPlayer") || call.name.equals("playSound") || call.name.equals("consumeAmmo")) {
                assertEquals(1, begin, owner);
            }
        }
        assertEquals(1, begin);
        assertTrue(finish >= 1);
    }

    @Test
    void typedRewardsAreIssuedOncePerBranchAndP0ClassesHaveNoReverseLinks() throws IOException {
        var base = "io/wifi/starrailexpress/";
        for (String type : List.of("network/original/GunShootPayload$Receiver", "network/original/SniperShootPayload$Receiver",
                "cca/SREPlayerShopComponent", "api/RoleMethodDispatcher")) {
            try (var stream = getClass().getResourceAsStream("/" + base + type + ".class")) {
                assertNotNull(stream);
                var constants = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
                assertFalse(constants.contains("org/agmas/noellesroles/"), type);
            }
        }
        for (var target : List.of("api/RoleMethodDispatcher", "game/modes/SREMurderGameMode")) {
            String name = target.startsWith("api") ? "callOnFinishQuest" : "tickServerGameLoop";
            int calls = 0;
            for (var method : read(base + target).methods) if (method.name.equals(name)) for (var op : method.instructions) {
                if (op instanceof MethodInsnNode call && call.owner.endsWith("/SREPlayerShopComponent")
                        && call.name.equals("award") && call.desc.equals("(ILio/wifi/starrailexpress/contract/economy/EconomyEvents$LedgerCategory;)V")) calls++;
            }
            assertEquals(2, calls, name);
        }
    }

    @Test
    void killerTaskIncomeIsGuardedByTheCompletersKillerRole() throws IOException {
        var dispatcher = read("io/wifi/starrailexpress/api/RoleMethodDispatcher");
        for (var method : dispatcher.methods) {
            if (!method.name.equals("callOnFinishQuest") && !method.name.equals("awardAliveKillersForMinigame")) continue;
            for (var op : method.instructions) {
                if (op instanceof MethodInsnNode call && call.owner.endsWith("/SRERole")
                        && call.name.equals("isKillerTeam")) {
                    fail(method.name + " must restrict +5 killer task payouts to pure killers (isKiller), not isKillerTeam");
                }
            }
        }
        for (var method : dispatcher.methods) {
            if (!method.name.equals("callOnFinishQuest")) continue;
            var code = method.instructions;
            for (var op : code) {
                if (!(op instanceof MethodInsnNode call) || !call.owner.endsWith("/SRERole")
                        || !call.name.equals("isKiller")) continue;
                var guard = assertInstanceOf(JumpInsnNode.class, call.getNext());
                assertEquals(Opcodes.IFEQ, guard.getOpcode());
                for (var step = guard.getNext(); step != null && step != guard.label; step = step.getNext()) {
                    if (step instanceof FieldInsnNode field && field.name.equals("killerTaskIncome")) return;
                }
            }
        }
        fail("Only a killer completing a task may trigger killerTaskIncome");
    }

    @Test
    void lotteryRegistersTheExpectedDebitBeforeSyncAndStingyRefund() throws IOException {
        String base = "io/wifi/starrailexpress/";
        var purchase = read(base + "cca/SREPlayerShopComponent").methods.stream()
                .filter(m -> m.name.equals("tryBuy")).findFirst().orElseThrow();
        var observations = new ArrayList<String>();
        for (var op : purchase.instructions) {
            if (!(op instanceof MethodInsnNode call)) continue;
            if (List.of("grantPurchase", "recordStoreBuy", "mutateBalance", "committed", "sync").contains(call.name)) {
                observations.add(call.name);
            }
        }
        assertEquals(List.of("grantPurchase", "recordStoreBuy", "mutateBalance", "committed", "sync"), observations);
        var replay = read(base + "api/replay/GameReplayManager");
        var legacyBuy = replay.methods.stream().filter(m -> m.name.equals("recordStoreBuy")
                && m.desc.equals("(Ljava/util/UUID;Lnet/minecraft/resources/ResourceLocation;II)V"))
                .findFirst().orElseThrow();
        int ledgerCalls = 0;
        for (var op : legacyBuy.instructions) {
            if (op instanceof MethodInsnNode call && call.name.equals("recordStoreBuy")
                    && call.desc.equals("(Ljava/util/UUID;Lnet/minecraft/resources/ResourceLocation;IIZ)V")) ledgerCalls++;
        }
        assertEquals(1, ledgerCalls);
    }

    @Test
    void tarotKeepsMeetingStateWithoutBlackoutOrBlindness() throws IOException {
        var manager = read("org/agmas/noellesroles/game/roles/innocence/fool/TarotAssemblyManager");
        var fields = new java.util.HashSet<String>();
        for (var method : manager.methods) for (var instruction : method.instructions) {
            if (instruction instanceof FieldInsnNode field) fields.add(field.name);
        }
        assertTrue(fields.containsAll(List.of("TAROT_ASSEMBLY", "NIGHT_VISION")));
        assertFalse(fields.contains("BLACK_MONITOR"));
        assertFalse(fields.contains("BLINDNESS"));
    }

    @Test
    void specialDamageBypassesOnlyPsychoArmor() throws IOException {
        var rules = read("io/wifi/starrailexpress/rules/ArmorRules");
        var reasons = new java.util.HashSet<String>();
        for (var method : rules.methods) {
            if (!method.name.equals("bypassesPsychoArmor")) continue;
            for (var instruction : method.instructions) {
                if (instruction instanceof FieldInsnNode field && field.owner.endsWith("/GameConstants$DeathReasons")) {
                    reasons.add(field.name);
                }
            }
        }
        assertEquals(java.util.Set.of("VOODOO", "BROKEN_HEART", "IGNITED"), reasons);
        var calls = new ArrayList<String>();
        for (var method : read("io/wifi/starrailexpress/api/GameMode").methods) {
            if (!method.name.equals("killPlayer")) continue;
            for (var instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call) calls.add(call.name);
            }
        }
        int guard = calls.indexOf("bypassesPsychoArmor");
        assertTrue(calls.contains("getPsychoTicks") && guard > calls.indexOf("getPsychoTicks"));
        assertTrue(guard < calls.indexOf("setArmour"));
    }

    private static ClassNode read(String name) throws IOException {
        try (var in = CombatEconomyContractTest.class.getResourceAsStream("/" + name + ".class")) {
            assertNotNull(in);
            var node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }
}
