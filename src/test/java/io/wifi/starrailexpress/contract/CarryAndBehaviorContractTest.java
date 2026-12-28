// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract;

import io.wifi.starrailexpress.api.registry.ClientRoleController;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.role.CarryEntityApi;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.rules.CollisionRules;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class CarryAndBehaviorContractTest {
    private final List<Predicate<Entity>> savedNotPushable = new ArrayList<>(CollisionRules.notPushable);
    private final List<Predicate<Entity>> savedNoPush = new ArrayList<>(CollisionRules.noPush);

    @AfterEach
    void restoreCollisionRules() {
        CollisionRules.notPushable.clear();
        CollisionRules.notPushable.addAll(savedNotPushable);
        CollisionRules.noPush.clear();
        CollisionRules.noPush.addAll(savedNoPush);
    }

    @Test
    void collisionNotPushableAndNoPushTrackEpochAndSeparateCacheableRules() {
        CollisionRules.notPushable.clear();
        CollisionRules.noPush.clear();
        assertFalse(CollisionRules.hasNotPushableRules());
        assertFalse(CollisionRules.hasNoPushRules());

        int epoch0 = CollisionRuntimeCache.currentEpoch();
        AtomicInteger cacheableCalls = new AtomicInteger();
        AtomicBoolean dynamicFlag = new AtomicBoolean(false);

        CollisionRules.notPushable.add(CollisionRules.cacheable(e -> {
            cacheableCalls.incrementAndGet();
            return false;
        }));
        assertTrue(CollisionRuntimeCache.currentEpoch() > epoch0);
        assertTrue(CollisionRules.hasNotPushableRules());

        CollisionRules.notPushable.add(e -> dynamicFlag.get());
        assertFalse(CollisionRules.evaluateCacheableNotPushable(null));
        assertEquals(1, cacheableCalls.get());
        assertFalse(CollisionRules.evaluateCustomNotPushable(null));

        dynamicFlag.set(true);
        assertTrue(CollisionRules.evaluateCustomNotPushable(null));
        assertTrue(CollisionRules.evaluateAllNotPushableUncached(null));

        int epoch1 = CollisionRuntimeCache.currentEpoch();
        AtomicBoolean noPushFlag = new AtomicBoolean(false);
        CollisionRules.noPush.add(e -> noPushFlag.get());
        assertTrue(CollisionRuntimeCache.currentEpoch() > epoch1);
        assertTrue(CollisionRules.hasNoPushRules());
        assertFalse(CollisionRules.evaluateAllNoPushUncached(null));
        noPushFlag.set(true);
        assertTrue(CollisionRules.evaluateAllNoPushUncached(null));
    }

    @Test
    void clientRoleControllerNullSafeBoundKeyHelpers() {
        assertFalse(ClientRoleController.matchesBoundKey(null, 81, 0));
        assertFalse(ClientRoleController.matchesBoundMouse(null, 0));
        assertFalse(ClientRoleController.isBoundKeyPressed(null, 81, 0, ClientRoleController.ACTION_PRESS));
        assertFalse(ClientRoleController.isBoundMousePressed(null, 0, ClientRoleController.ACTION_PRESS));
    }

    @Test
    void carryEntityApiProviderLifecycleAndReleaseDefaults() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("starrailexpress", "test_carry_provider");
        CarryEntityApi.unregisterProvider(id);
        AtomicBoolean firstProviderFired = new AtomicBoolean(false);
        CarryEntityApi.onFirstProvider(() -> firstProviderFired.set(true));

        CarryEntityApi.Provider provider = new CarryEntityApi.Provider() {
            @Override
            public CarryEntityApi.CarryLink carriedBy(Entity entity) {
                return null;
            }

            @Override
            public CarryEntityApi.CarryLink carrying(net.minecraft.world.entity.LivingEntity carrier) {
                return null;
            }
        };

        try {
            CarryEntityApi.registerProvider(id, provider);
            assertTrue(CarryEntityApi.hasProviders());
            assertTrue(firstProviderFired.get());
            assertThrows(IllegalArgumentException.class, () -> CarryEntityApi.registerProvider(id, provider));
            assertEquals(CarryEntityApi.ReleaseReason.ROUND_ENDED, CarryEntityApi.evaluateRelease(null, null, false));
            assertEquals(CarryEntityApi.ReleaseReason.CARRIER_MISSING, CarryEntityApi.evaluateRelease(null, null, true));
            CarryEntityApi.CarryProfile custom = CarryEntityApi.CarryProfile.builder()
                    .attachment(CarryEntityApi.Attachment.DEFAULT_OVER_SHOULDER)
                    .carrierPose(CarryEntityApi.CarryPose.OVER_SHOULDER)
                    .carriedCameraOffset(new Vec3(0, 0.25, 0))
                    .build();
            assertEquals(CarryEntityApi.CarryPose.OVER_SHOULDER, custom.carrierPose());
            assertEquals(new Vec3(0, 0.25, 0), custom.carriedCameraOffset());
        } finally {
            assertTrue(CarryEntityApi.unregisterProvider(id));
        }
    }

    @Test
    void newBehaviorAndPlayerRuleEventsExposeExpectedDefaults() {
        assertFalse(RoleBehaviorEvents.KEEP_NO_PHYSICS.invoker().matches(null));
        assertFalse(RoleBehaviorEvents.LOCK_TRAVEL.invoker().matches(null));
        assertTrue(RoleBehaviorEvents.CAN_OPEN_CONTAINER.invoker().allow(null, null));

        assertTrue(PlayerRuleEvents.ALLOW_USE_ITEM.invoker().allow(null, null, null));
        assertTrue(PlayerRuleEvents.ALLOW_USE_BLOCK.invoker().allow(null, null, null, null));
        assertTrue(PlayerRuleEvents.ALLOW_INTERACT_ENTITY.invoker().allow(null, null, null));
        assertTrue(PlayerRuleEvents.ALLOW_ATTACK_ENTITY.invoker().allow(null, null));
        assertFalse(PlayerRuleEvents.LOCK_MOVEMENT_INPUT.invoker().test(null));
        assertFalse(PlayerRuleEvents.LOCK_JUMP_INPUT.invoker().test(null));
        assertFalse(PlayerRuleEvents.LOCK_SNEAK_INPUT.invoker().test(null));
    }

    @Test
    void bytecodeVerifiesAllP0AndP1MixinHooksAndResyncs() throws Exception {
        // P0-1: PlayerModelPoseMixin invokes BEFORE_SETUP and AFTER_SETUP
        ClassNode poseMixin = readClass("io/wifi/starrailexpress/mixin/client/PlayerModelPoseMixin");
        Set<String> poseFields = collectFieldRefs(poseMixin);
        assertTrue(poseFields.contains("io/wifi/starrailexpress/contract/client/PlayerPoseRenderRegistry.BEFORE_SETUP"));
        assertTrue(poseFields.contains("io/wifi/starrailexpress/contract/client/PlayerPoseRenderRegistry.AFTER_SETUP"));

        // P0-2: PlayerEntityMixin invokes KEEP_NO_PHYSICS and LOCK_TRAVEL
        ClassNode playerMixin = readClass("io/wifi/starrailexpress/mixin/entity/player/PlayerEntityMixin");
        Set<String> playerFields = collectFieldRefs(playerMixin);
        assertTrue(playerFields.contains("io/wifi/starrailexpress/contract/role/RoleBehaviorEvents.KEEP_NO_PHYSICS"));
        assertTrue(playerFields.contains("io/wifi/starrailexpress/contract/role/RoleBehaviorEvents.LOCK_TRAVEL"));

        // P0-3 & P1-1: ServerPlayNetworkHandlerMixin covers creative slot, pick item, swap offhand, and sends carried+menu resyncs
        ClassNode netMixin = readClass("io/wifi/starrailexpress/mixin/network/ServerPlayNetworkHandlerMixin");
        Set<String> netMethods = new HashSet<>();
        for (MethodNode m : netMixin.methods) netMethods.add(m.name);
        assertTrue(netMethods.contains("sre$guardCreativeSlot"));
        assertTrue(netMethods.contains("sre$guardPickItem"));
        assertTrue(netMethods.contains("sre$resyncCarriedAndInventory"));
        Set<String> netFields = collectFieldRefs(netMixin);
        assertTrue(netFields.contains("net/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action.SWAP_ITEM_WITH_OFFHAND"));
        Set<String> netCalls = collectMethodCalls(netMixin);
        assertTrue(netCalls.contains("net/minecraft/network/protocol/game/ClientboundSetCarriedItemPacket.<init>"));
        assertTrue(netCalls.contains("net/minecraft/world/inventory/AbstractContainerMenu.sendAllDataToRemote"));

        // P0-4: EntityMixin & LivingEntityMixin wire notPushable & noPush
        ClassNode entityMixin = readClass("io/wifi/starrailexpress/mixin/entity/EntityMixin");
        Set<String> entityCalls = collectMethodCalls(entityMixin);
        assertTrue(entityCalls.contains("io/wifi/starrailexpress/util/CollisionRuntimeCache.isNotPushable"));
        assertTrue(entityCalls.contains("io/wifi/starrailexpress/util/CollisionRuntimeCache.blocksPush"));
        ClassNode livingMixin = readClass("io/wifi/starrailexpress/mixin/entity/living/LivingEntityMixin");
        Set<String> livingCalls = collectMethodCalls(livingMixin);
        assertTrue(livingCalls.contains("io/wifi/starrailexpress/util/CollisionRuntimeCache.isNotPushable"));
        assertTrue(livingCalls.contains("io/wifi/starrailexpress/util/CollisionRuntimeCache.isNoPush"));

        // P1-2: ServerPlayerEntityMixin wires CAN_OPEN_CONTAINER
        ClassNode serverPlayerMixin = readClass("io/wifi/starrailexpress/mixin/entity/player/ServerPlayerEntityMixin");
        Set<String> spFields = collectFieldRefs(serverPlayerMixin);
        assertTrue(spFields.contains("io/wifi/starrailexpress/contract/role/RoleBehaviorEvents.CAN_OPEN_CONTAINER"));
    }

    private static ClassNode readClass(String internalName) throws Exception {
        try (InputStream in = CarryAndBehaviorContractTest.class.getClassLoader()
                .getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, "Missing compiled class: " + internalName);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    private static Set<String> collectFieldRefs(ClassNode node) {
        Set<String> refs = new HashSet<>();
        for (MethodNode m : node.methods) {
            for (var insn : m.instructions) {
                if (insn instanceof FieldInsnNode f) refs.add(f.owner + "." + f.name);
            }
        }
        return refs;
    }

    private static Set<String> collectMethodCalls(ClassNode node) {
        Set<String> calls = new HashSet<>();
        for (MethodNode m : node.methods) {
            for (var insn : m.instructions) {
                if (insn instanceof MethodInsnNode call) calls.add(call.owner + "." + call.name);
            }
        }
        return calls;
    }
}
