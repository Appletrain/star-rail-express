// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.shop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShopPurchaseCooldownTest {

    @Test
    void trackerCountsDownAndExpiresIndependently() {
        ShopPurchaseCooldownTracker tracker = new ShopPurchaseCooldownTracker();
        ResourceLocation knife = ResourceLocation.fromNamespaceAndPath("starrailexpress", "knife");
        ResourceLocation lockpick = ResourceLocation.fromNamespaceAndPath("starrailexpress", "lockpick");

        assertFalse(tracker.isOnCooldown(knife));
        assertEquals(0, tracker.getRemainingSeconds(knife));
        assertEquals(0.0f, tracker.getCooldownPercent(knife, 0.0f), 1e-5f);

        assertTrue(tracker.addCooldown(knife, 40)); // 2s
        assertTrue(tracker.addCooldown(lockpick, 21)); // 1.05s -> ceil 2s

        assertTrue(tracker.isOnCooldown(knife));
        assertEquals(40, tracker.getRemainingTicks(knife));
        assertEquals(2, tracker.getRemainingSeconds(knife));
        assertEquals(2, tracker.getRemainingSeconds(lockpick));
        assertEquals(1.0f, tracker.getCooldownPercent(knife, 0.0f), 1e-5f);

        tracker.tick();
        assertEquals(39, tracker.getRemainingTicks(knife));
        assertEquals(20, tracker.getRemainingTicks(lockpick));
        assertEquals(1, tracker.getRemainingSeconds(lockpick));
        assertEquals(38.5f / 40.0f, tracker.getCooldownPercent(knife, 0.5f), 1e-4f);

        for (int i = 0; i < 20; i++) {
            tracker.tick();
        }
        assertFalse(tracker.isOnCooldown(lockpick));
        assertTrue(tracker.isOnCooldown(knife));
        assertEquals(19, tracker.getRemainingTicks(knife));
        assertEquals(1, tracker.getRemainingSeconds(knife));

        for (int i = 0; i < 19; i++) {
            tracker.tick();
        }
        assertFalse(tracker.isOnCooldown(knife));
        assertTrue(tracker.isEmpty());
    }

    @Test
    void nbtSyncIsImmuneToClientServerTickOffsetAndClearsOnEmpty() {
        ShopPurchaseCooldownTracker server = new ShopPurchaseCooldownTracker();
        ResourceLocation revolver = ResourceLocation.fromNamespaceAndPath("starrailexpress", "revolver");

        // Advance server clock far ahead of client
        for (int i = 0; i < 500; i++) {
            server.tick();
        }
        server.addCooldown(revolver, 300); // 15s
        for (int i = 0; i < 100; i++) {
            server.tick();
        }
        // Remaining = 200 / 300 = 2/3
        CompoundTag syncTag = new CompoundTag();
        server.writeToNbt(syncTag, "PurchaseCooldowns");

        ShopPurchaseCooldownTracker client = new ShopPurchaseCooldownTracker();
        client.tick();
        client.tick();
        client.readFromNbt(syncTag, "PurchaseCooldowns");

        assertTrue(client.isOnCooldown(revolver));
        assertEquals(200, client.getRemainingTicks(revolver));
        assertEquals(10, client.getRemainingSeconds(revolver));
        assertEquals(200.0f / 300.0f, client.getCooldownPercent(revolver, 0.0f), 1e-4f);

        // Empty sync clears client state (e.g. round reset)
        client.readFromNbt(new CompoundTag(), "PurchaseCooldowns");
        assertTrue(client.isEmpty());
        assertFalse(client.isOnCooldown(revolver));
    }

    @Test
    void nbtReadEnforcesWireBoundsAndDropsInvalidEntries() {
        CompoundTag root = new CompoundTag();
        CompoundTag inner = new CompoundTag();
        inner.putIntArray("NOT A VALID ID!!!", new int[]{100, 100});
        inner.putIntArray("starrailexpress:short_array", new int[]{100});
        inner.putIntArray("starrailexpress:zero_rem", new int[]{0, 100});
        inner.putIntArray("starrailexpress:huge", new int[]{999_999, 999_999});
        for (int i = 0; i < 200; i++) {
            inner.putIntArray("starrailexpress:item_" + i, new int[]{40, 80});
        }
        root.put("PurchaseCooldowns", inner);

        ShopPurchaseCooldownTracker tracker = new ShopPurchaseCooldownTracker();
        tracker.readFromNbt(root, "PurchaseCooldowns");

        assertTrue(tracker.size() <= ShopPurchaseCooldownTracker.MAX_SYNC_ENTRIES);
        ResourceLocation huge = ResourceLocation.fromNamespaceAndPath("starrailexpress", "huge");
        if (tracker.isOnCooldown(huge)) {
            assertEquals(ShopPurchaseCooldownTracker.MAX_COOLDOWN_TICKS, tracker.getRemainingTicks(huge));
        }
    }

    @Test
    void durationResolutionFollowsPrecedenceAndDefaultConfig() throws Exception {
        boolean[] hasDefaultShopCooldownField = {false};
        int[] defaultShopCooldownInitValue = {-1};
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("io/wifi/starrailexpress/SREConfig.class")) {
            assertNotNull(in, "SREConfig.class must exist on test classpath");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    if ("defaultShopPurchaseCooldown".equals(name) && "I".equals(descriptor)) {
                        hasDefaultShopCooldownField[0] = true;
                    }
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    if (!"<init>".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        private int lastInt = -1;

                        @Override
                        public void visitIntInsn(int opcode, int operand) {
                            if (opcode == Opcodes.BIPUSH || opcode == Opcodes.SIPUSH) {
                                lastInt = operand;
                            }
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if (opcode == Opcodes.PUTFIELD && "defaultShopPurchaseCooldown".equals(fName)) {
                                defaultShopCooldownInitValue[0] = lastInt;
                            }
                        }
                    };
                }
            }, 0);
        }
        assertTrue(hasDefaultShopCooldownField[0], "SREConfig must declare int defaultShopPurchaseCooldown");
        assertEquals(30, defaultShopCooldownInitValue[0], "SREConfig.defaultShopPurchaseCooldown must default to 30 seconds");

        // 1. Explicit entry override wins (including 0 to disable)
        assertEquals(0, ShopPurchaseCooldownTracker.resolveDurationTicks(0, 600, 3600, 30));
        assertEquals(2400, ShopPurchaseCooldownTracker.resolveDurationTicks(2400, 600, 3600, 30));

        // 2. Dedicated item config (e.g., grenadePurchaseCooldown = 30s) overrides table (grenadeCooldown = 300s)
        assertEquals(600, ShopPurchaseCooldownTracker.resolveDurationTicks(-1, 600, 6000, 30));

        // 3. Item cooldown table applies when no override/dedicated config
        assertEquals(3600, ShopPurchaseCooldownTracker.resolveDurationTicks(-1, -1, 3600, 30));

        // 4. Default shop purchase cooldown fallback (30s = 600 ticks, 0 disables)
        assertEquals(600, ShopPurchaseCooldownTracker.resolveDurationTicks(-1, -1, 0, 30));
        assertEquals(0, ShopPurchaseCooldownTracker.resolveDurationTicks(-1, -1, 0, 0));
    }

    @Test
    void srePlayerShopComponentTryBuyDecouplesItemCooldownsAndPreservesMixinAnchors() throws Exception {
        List<String> tryBuyCalls = new ArrayList<>();
        List<String> tryBuyPutFields = new ArrayList<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(
                "io/wifi/starrailexpress/cca/SREPlayerShopComponent.class")) {
            assertNotNull(in, "SREPlayerShopComponent.class must exist on test classpath");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    if (!"tryBuy".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isItf) {
                            tryBuyCalls.add(owner + "." + mName);
                        }

                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                            if (opcode == Opcodes.PUTFIELD) {
                                tryBuyPutFields.add(owner + "." + fName);
                            }
                        }
                    };
                }
            }, 0);
        }

        assertFalse(tryBuyCalls.stream().anyMatch(c -> c.endsWith("/ItemCooldowns.isOnCooldown")),
                "tryBuy must not directly check vanilla ItemCooldowns.isOnCooldown; calls=" + tryBuyCalls);
        assertTrue(tryBuyCalls.contains("io/wifi/starrailexpress/cca/SREPlayerShopComponent.isShopOnCooldown"),
                "tryBuy must delegate to isShopOnCooldown");
        assertTrue(tryBuyCalls.contains("io/wifi/starrailexpress/cca/SREPlayerShopComponent.applyPurchaseCooldownOnBuy"),
                "tryBuy must record independent purchase cooldown on buy");

        // Downstream Mixin anchors (TemperanceShopMixin, RoleShopHookMixin, StingyPurchaseMixin)
        assertTrue(tryBuyCalls.contains("io/wifi/starrailexpress/cca/DynamicShopComponent.effectivePrice"),
                "TemperanceShopMixin anchor DynamicShopComponent.effectivePrice must remain intact");
        assertTrue(tryBuyCalls.contains("io/wifi/starrailexpress/util/ShopEntry.canBuy"),
                "RoleShopHookMixin anchor ShopEntry.canBuy must remain intact");
        assertTrue(tryBuyPutFields.contains("io/wifi/starrailexpress/cca/SREPlayerShopComponent.total_cost"),
                "RoleShopHookMixin anchor PUTFIELD total_cost must remain intact");
        assertTrue(tryBuyCalls.contains("io/wifi/starrailexpress/api/replay/GameReplayManager.recordStoreBuy"),
                "StingyPurchaseMixin anchor GameReplayManager.recordStoreBuy must remain intact");
    }
}
