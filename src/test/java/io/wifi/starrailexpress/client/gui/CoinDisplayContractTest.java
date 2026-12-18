package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.contract.client.BalanceDisplayMaskApi;
import io.wifi.starrailexpress.api.CoinDisplayApi;
import io.wifi.starrailexpress.client.gui.screen.TicketOfficeShopScreen;
import org.agmas.noellesroles.client.screen.VendingMachinesGui;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class CoinDisplayContractTest {
    @Test
    void debtSurvivesAFrameButClearsOnMaskAndNeverRollsBackIn() {
        var model = new TrainHudChrome.RollingBalanceModel();
        model.setTarget(783);
        model.snapAllDigitsNow();
        model.setTarget(-9999);
        model.update();
        assertEquals(-9999L, model.getTargetLong());
        model.hideDigits();
        assertEquals(0, model.getTargetLong());
        assertEquals(0f, model.digitInterpolatedValue(0, 1f));
        model.setTarget(7);
        assertEquals(1, model.activeDigitCount());
    }

    @Test
    void maskClearsEveryRollingDigitImmediatelyEvenDuringADebitToZero() {
        var model = new TrainHudChrome.RollingBalanceModel();
        model.setTarget(738);
        model.snapAllDigitsNow();
        assertEquals(3, model.activeDigitCount());
        model.setTarget(0);
        model.hideDigits();
        assertEquals(1, model.activeDigitCount());
        assertEquals(0f, model.digitInterpolatedValue(0, 0f));
        assertEquals(0f, model.digitInterpolatedValue(0, 1f));
        model.setTarget(51);
        assertEquals(51, model.getTargetLong());
    }

    @Test
    void maskingIsLiveAndAnyRuleCanHideTheWallet() {
        var first = new AtomicBoolean();
        var second = new AtomicBoolean(true);
        CoinDisplayApi.registerMask(player -> first.get());
        BalanceDisplayMaskApi.registerMask(player -> second.get());
        try {
            assertTrue(CoinDisplayApi.getDisplayedBalance(null).isEmpty());
            first.set(true);
            second.set(false);
            assertTrue(CoinDisplayApi.isMasked(null));
            assertTrue(BalanceDisplayMaskApi.isMasked(null));
            first.set(false);
            assertFalse(CoinDisplayApi.isMasked(null));
        } finally {
            first.set(false);
            second.set(false);
        }
    }

    @Test
    void walletsCannotBypassDisplayRulesRegardlessOfRenderMethodNames() throws IOException {
        for (Class<?> screen : List.of(HudStoreRenderer.class, StoreRenderer.class,
                TicketOfficeShopScreen.class, VendingMachinesGui.class)) {
            var node = new ClassNode();
            try (var in = screen.getResourceAsStream(screen.getSimpleName() + ".class")) {
                assertNotNull(in);
                new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
            }
            boolean wallet = false;
            for (var method : node.methods) {
                for (var insn : method.instructions) {
                    if (insn instanceof FieldInsnNode f && f.owner.endsWith("/SREPlayerShopComponent")) {
                        assertNotEquals("balance", f.name, screen.getName());
                    }
                    if (insn instanceof MethodInsnNode call && call.owner.endsWith("/TrainHudChrome")
                            && call.name.equals("walletBalance")) wallet = true;
                }
            }
            assertTrue(wallet, screen.getName());
        }
    }
}
