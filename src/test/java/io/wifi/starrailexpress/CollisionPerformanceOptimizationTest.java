// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.rules.*;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SRECollisionCacheHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.*;

class CollisionPerformanceOptimizationTest {

    private final List<Predicate<Player>> savedCantCollide = new ArrayList<>(CollisionRules.cantCollide);
    private final List<Predicate<Entity>> savedCantPushableBy = new ArrayList<>(CollisionRules.cantPushableBy);
    private final List<Predicate<Entity>> savedCanCollideEntity = new ArrayList<>(CollisionRules.canCollideEntity);
    private final List<Predicate<Entity>> savedNotPushable = new ArrayList<>(CollisionRules.notPushable);
    private final List<Predicate<Entity>> savedNoPush = new ArrayList<>(CollisionRules.noPush);

    @AfterEach
    void restoreRules() {
        CollisionRules.cantCollide.clear();
        CollisionRules.cantCollide.addAll(savedCantCollide);
        CollisionRules.cantPushableBy.clear();
        CollisionRules.cantPushableBy.addAll(savedCantPushableBy);
        CollisionRules.canCollideEntity.clear();
        CollisionRules.canCollideEntity.addAll(savedCanCollideEntity);
        CollisionRules.notPushable.clear();
        CollisionRules.notPushable.addAll(savedNotPushable);
        CollisionRules.noPush.clear();
        CollisionRules.noPush.addAll(savedNoPush);
    }

    @Test
    void hotCollisionAndRuleClassesContainZeroStreamAnyMatchBytecode() throws IOException {
        List<String> hotClasses = List.of(
                "io/wifi/starrailexpress/mixin/util/EntitySelectorMixin.class",
                "io/wifi/starrailexpress/mixin/entity/EntityMixin.class",
                "io/wifi/starrailexpress/mixin/entity/living/LivingEntityMixin.class",
                "io/wifi/starrailexpress/game/PlayerMountainHandler.class",
                "io/wifi/starrailexpress/rules/CollisionRules.class",
                "io/wifi/starrailexpress/rules/CollisionRules$TrackedRuleList.class",
                "io/wifi/starrailexpress/util/CollisionRuntimeCache.class",
                "io/wifi/starrailexpress/rules/RoleVisibilityRules.class",
                "io/wifi/starrailexpress/rules/ChatHudRules.class",
                "io/wifi/starrailexpress/rules/DropRules.class",
                "io/wifi/starrailexpress/rules/ReplayRules.class",
                "io/wifi/starrailexpress/rules/ArmorRules.class",
                "io/wifi/starrailexpress/mixin/client/restrictions/GameOptionsMixin.class",
                "io/wifi/starrailexpress/client/BuiltinKeyRestrictions.class",
                "org/agmas/noellesroles/game/roles/killer/insane_killer/InsaneKillerPlayerComponent.class",
                "org/agmas/noellesroles/client/NoellesrolesClientAmbientSounds.class",
                "org/agmas/noellesroles/client/RoleClientEffects.class",
                "io/wifi/starrailexpress/client/BuiltinItemActions.class",
                "io/wifi/starrailexpress/content/entity/NoteEntity.class"
        );

        List<String> violations = new ArrayList<>();
        for (String resourcePath : hotClasses) {
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
                assertNotNull(in, "Compiled class missing from classpath: " + resourcePath);
                ClassReader reader = new ClassReader(in);
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String methodName, String descriptor, String signature, String[] exceptions) {
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
                                if ("java/util/stream/Stream".equals(owner)
                                        && ("anyMatch".equals(name) || "noneMatch".equals(name) || "allMatch".equals(name))) {
                                    violations.add(resourcePath + "#" + methodName + " -> Stream." + name);
                                }
                                if ("stream".equals(name) && desc.endsWith("Ljava/util/stream/Stream;")) {
                                    violations.add(resourcePath + "#" + methodName + " -> " + owner + ".stream()");
                                }
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG);
            }
        }
        assertTrue(violations.isEmpty(), "Hot collision/rule classes must not invoke Stream pipelines: " + violations);
    }

    @Test
    void corpseEntitiesDisablePushableAndPushEntitiesInBytecode() throws IOException {
        for (String cls : List.of(
                "io/wifi/starrailexpress/content/entity/PlayerBodyEntity.class",
                "org/agmas/noellesroles/content/entity/PuppeteerBodyEntity.class")) {
            Set<String> methods = new HashSet<>();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(cls)) {
                assertNotNull(in, "Missing class: " + cls);
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                        methods.add(name + descriptor);
                        return null;
                    }
                }, ClassReader.SKIP_CODE);
            }
            assertTrue(methods.contains("isPushable()Z"), cls + " must override isPushable()Z");
            assertTrue(methods.contains("pushEntities()V"), cls + " must override pushEntities()V as no-op");
        }
    }

    @Test
    void trackedRuleListBumpsEpochAndSeparatesCacheableAndCustomPredicates() {
        CollisionRules.cantPushableBy.clear();
        assertFalse(CollisionRules.hasCantPushableByRules());

        int epoch0 = CollisionRuntimeCache.currentEpoch();
        AtomicInteger cacheableCalls = new AtomicInteger();
        AtomicBoolean dynamicFlag = new AtomicBoolean(false);

        CollisionRules.cantPushableBy.add(CollisionRules.cacheable(e -> {
            cacheableCalls.incrementAndGet();
            return false;
        }));
        int epoch1 = CollisionRuntimeCache.currentEpoch();
        assertTrue(epoch1 > epoch0, "Adding a rule must bump epoch");
        assertTrue(CollisionRules.hasCantPushableByRules());

        CollisionRules.cantPushableBy.add(e -> dynamicFlag.get());
        int epoch2 = CollisionRuntimeCache.currentEpoch();
        assertTrue(epoch2 > epoch1, "Adding a custom rule must bump epoch");

        assertFalse(CollisionRules.evaluateCacheableCantPushableBy(null));
        assertEquals(1, cacheableCalls.get());
        assertFalse(CollisionRules.evaluateCustomCantPushableBy(null));

        dynamicFlag.set(true);
        assertTrue(CollisionRules.evaluateCustomCantPushableBy(null),
                "Non-cacheable custom predicates must reflect dynamic state immediately");
        assertTrue(CollisionRules.evaluateAllCantPushableByUncached(null));

        CollisionRules.cantPushableBy.clear();
        assertTrue(CollisionRuntimeCache.currentEpoch() > epoch2, "Clearing rules must bump epoch");
        assertFalse(CollisionRules.hasCantPushableByRules());
    }

    @Test
    void worldModifierAndRoleStoresStayCoherentWithoutReadTimeMapPollution() {
        io.wifi.starrailexpress.util.SRETrackedMaps.ModifierStore<SREModifier> store =
                new io.wifi.starrailexpress.util.SRETrackedMaps.ModifierStore<>();
        HashMap<UUID, HashSet<SREModifier>> modifiersMap = store.map();
        SREModifier testMod = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("starrailexpress", "test_feather"),
                0xFFFFFF, null, null, false, false);
        UUID playerUuid = UUID.randomUUID();

        // Read miss must NOT pollute the underlying modifiers map with empty HashSets
        assertFalse(store.contains(modifiersMap, playerUuid, testMod));
        assertFalse(modifiersMap.containsKey(playerUuid),
                "Read-only modifier lookup must not allocate/insert empty HashSet on miss");

        int epochBeforeAdd = CollisionRuntimeCache.currentEpoch();
        store.getOrCreateMutableSet(modifiersMap, playerUuid).add(testMod);
        assertTrue(store.contains(modifiersMap, playerUuid, testMod));
        assertTrue(CollisionRuntimeCache.currentEpoch() > epochBeforeAdd);

        // Direct set mutation via getOrCreateMutableSet(uuid).remove(...) must invalidate snapshot & bump epoch
        int epochBeforeDirectRemove = CollisionRuntimeCache.currentEpoch();
        store.getOrCreateMutableSet(modifiersMap, playerUuid).remove(testMod);
        assertFalse(store.contains(modifiersMap, playerUuid, testMod));
        assertTrue(CollisionRuntimeCache.currentEpoch() > epochBeforeDirectRemove);

        // Direct map clear (used in GameUtils & SREMurderGameMode) must also invalidate snapshot & bump epoch
        store.getOrCreateMutableSet(modifiersMap, playerUuid).add(testMod);
        assertTrue(store.contains(modifiersMap, playerUuid, testMod));
        int epochBeforeClear = CollisionRuntimeCache.currentEpoch();
        modifiersMap.clear();
        assertFalse(store.contains(modifiersMap, playerUuid, testMod));
        assertTrue(CollisionRuntimeCache.currentEpoch() > epochBeforeClear);

        // Role map mutations must also bump epoch
        io.wifi.starrailexpress.util.SRETrackedMaps.TrackedRoleMap<String> roles =
                new io.wifi.starrailexpress.util.SRETrackedMaps.TrackedRoleMap<>();
        int roleEpoch0 = CollisionRuntimeCache.currentEpoch();
        roles.put(playerUuid, "civilian");
        assertTrue(CollisionRuntimeCache.currentEpoch() > roleEpoch0);
        int roleEpoch1 = CollisionRuntimeCache.currentEpoch();
        roles.remove(playerUuid);
        assertTrue(CollisionRuntimeCache.currentEpoch() > roleEpoch1);
        assertNull(roles.get(playerUuid));
    }

    @Test
    void spatialIntersectionMatchesVanillaAabbSemantics() {
        AABB origin = new AABB(10.0, 64.0, 10.0, 10.6, 65.8, 10.6);
        AABB overlapping = new AABB(10.3, 64.0, 10.2, 10.9, 65.8, 10.8);
        AABB touchingEdge = new AABB(10.6, 64.0, 10.0, 11.2, 65.8, 10.6);
        AABB aboveFloor = new AABB(10.0, 66.0, 10.0, 10.6, 67.8, 10.6);
        AABB farZ = new AABB(10.0, 64.0, 19000.0, 10.6, 65.8, 19000.6);

        assertEquals(origin.intersects(overlapping), CollisionRuntimeCache.intersectsXZThenY(origin, overlapping));
        assertEquals(origin.intersects(touchingEdge), CollisionRuntimeCache.intersectsXZThenY(origin, touchingEdge));
        assertEquals(origin.intersects(aboveFloor), CollisionRuntimeCache.intersectsXZThenY(origin, aboveFloor));
        assertEquals(origin.intersects(farZ), CollisionRuntimeCache.intersectsXZThenY(origin, farZ));
    }

    @Test
    void fortyPlayerCollisionAndPushBenchmarkDemonstratesOrderOfMagnitudeSpeedup() {
        final int playerCount = 40;
        final int ticks = 1500;

        UUID[] uuids = new UUID[playerCount];
        AABB[] boxes = new AABB[playerCount];
        MockCacheSlot[] slots = new MockCacheSlot[playerCount];

        HashMap<UUID, HashSet<String>> legacyModifiers = new HashMap<>();
        HashMap<UUID, String> legacyRoles = new HashMap<>();
        Set<UUID> potionSafeOrInvisible = new HashSet<>();

        for (int i = 0; i < playerCount; i++) {
            uuids[i] = UUID.randomUUID();
            // Cluster 8 groups of 5 overlapping players across the train cars
            int car = i / 5;
            double x = car * 12.0 + (i % 5) * 0.15;
            boxes[i] = new AABB(x, 64.0, 0.0, x + 0.6, 65.8, 0.6);
            slots[i] = new MockCacheSlot();
            legacyRoles.put(uuids[i], (i % 13 == 0) ? "nostalgist" : (i % 7 == 0 ? "killer" : "civilian"));
            if (i % 9 == 0) {
                HashSet<String> mods = new HashSet<>();
                mods.add("feather");
                legacyModifiers.put(uuids[i], mods);
            }
            if (i % 11 == 0) {
                potionSafeOrInvisible.add(uuids[i]);
            }
        }

        List<Predicate<Integer>> legacyCantPush = List.of(
                idx -> false,
                idx -> {
                    if (potionSafeOrInvisible.contains(uuids[idx])) return true;
                    synchronized (legacyModifiers) {
                        HashSet<String> m = legacyModifiers.computeIfAbsent(uuids[idx], k -> new HashSet<>());
                        if (m.contains("feather")) return true;
                    }
                    String role = legacyRoles.get(uuids[idx]);
                    return "nostalgist".equals(role) || "salted_fish_active".equals(role) || "insane_active".equals(role);
                },
                idx -> false
        );
        List<Predicate<Integer>> legacyCantCollide = List.of(
                idx -> {
                    synchronized (legacyModifiers) {
                        HashSet<String> m = legacyModifiers.computeIfAbsent(uuids[idx], k -> new HashSet<>());
                        return m.contains("feather");
                    }
                },
                idx -> {
                    String role = legacyRoles.get(uuids[idx]);
                    return "salted_fish_active".equals(role) || "insane_active".equals(role);
                },
                idx -> potionSafeOrInvisible.contains(uuids[idx])
        );

        // Warmup both paths
        int warmLegacy = runLegacySimulation(playerCount, 200, boxes, legacyCantPush, legacyCantCollide);
        int warmOpt = runOptimizedSimulation(playerCount, 200, boxes, slots, legacyCantPush, legacyCantCollide);
        assertEquals(warmLegacy, warmOpt, "Optimized 40-player collision/push truth count must match legacy 100%");

        var crammed = compare(
                () -> runLegacySimulation(playerCount, ticks, boxes, legacyCantPush, legacyCantCollide),
                () -> runOptimizedSimulation(playerCount, ticks, boxes, slots, legacyCantPush, legacyCantCollide));
        long legacyNanos = crammed.legacy, optNanos = crammed.optimized;
        double speedup = (double) legacyNanos / Math.max(1L, optNanos);
        System.out.printf(Locale.ROOT,
                "[SRE-40P-BENCH-CRAMMED] ticks=%d pairs_per_tick=%d legacy=%.2f ms (%.1f us/tick) optimized=%.2f ms (%.1f us/tick) speedup=%.2fx%n",
                ticks, playerCount * (playerCount - 1),
                legacyNanos / 1_000_000.0, legacyNanos / 1000.0 / ticks,
                optNanos / 1_000_000.0, optNanos / 1000.0 / ticks,
                speedup);
        if (!"true".equalsIgnoreCase(System.getenv("CI"))) {
            assertTrue(speedup > 2.5, "Expected significant speedup on 40-player hot path, got " + speedup + "x");
        }

        // Also benchmark 40 players distributed across SRE playArea cabins (with 25 non-pushable corpses/notes)
        // grouped into 16-block chunk sections just like EntitySectionStorage.
        AABB[] spreadBoxes = new AABB[65];
        boolean[] isPushable = new boolean[65];
        int[] sectionX = new int[65];
        Map<Integer, List<Integer>> sectionBuckets = new HashMap<>();
        for (int i = 0; i < 40; i++) {
            double x = (i / 2) * 8.0 + (i % 2 == 0 ? 0.0 : 1.5);
            spreadBoxes[i] = new AABB(x, 64.0, 0.0, x + 0.6, 65.8, 0.6);
            isPushable[i] = true;
            sectionX[i] = ((int) Math.floor(x)) >> 4;
            sectionBuckets.computeIfAbsent(sectionX[i], k -> new ArrayList<>()).add(i);
        }
        for (int i = 40; i < 65; i++) {
            // Corpses (PlayerBodyEntity) and NoteEntity overlapping players in cabins
            double x = ((i - 40) % 20) * 8.0;
            spreadBoxes[i] = new AABB(x, 64.0, 0.0, x + 0.6, 65.8, 0.6);
            isPushable[i] = false;
            sectionX[i] = ((int) Math.floor(x)) >> 4;
            sectionBuckets.computeIfAbsent(sectionX[i], k -> new ArrayList<>()).add(i);
        }

        // Warmup spread simulation
        int warmSpreadLeg = runLegacySpreadPushScan(40, 65, 200, spreadBoxes, isPushable, sectionX, sectionBuckets, legacyCantPush);
        int warmSpreadOpt = runOptimizedSpreadPushScan(40, 200, spreadBoxes, isPushable, sectionX, sectionBuckets, slots, legacyCantPush, legacyCantCollide);
        assertEquals(warmSpreadLeg, warmSpreadOpt, "Warmup spread area pushable count must match 100%");

        var spread = compare(
                () -> runLegacySpreadPushScan(40, 65, ticks, spreadBoxes, isPushable, sectionX, sectionBuckets, legacyCantPush),
                () -> runOptimizedSpreadPushScan(40, ticks, spreadBoxes, isPushable, sectionX, sectionBuckets, slots, legacyCantPush, legacyCantCollide));
        long legacySpreadNs = spread.legacy, optSpreadNs = spread.optimized;
        double spreadSpeedup = (double) legacySpreadNs / Math.max(1L, optSpreadNs);
        System.out.printf(Locale.ROOT,
                "[SRE-40P-BENCH-AREA] ticks=%d entities=65 legacy=%.2f ms (%.1f us/tick) optimized=%.2f ms (%.1f us/tick) speedup=%.2fx%n",
                ticks,
                legacySpreadNs / 1_000_000.0, legacySpreadNs / 1000.0 / ticks,
                optSpreadNs / 1_000_000.0, optSpreadNs / 1000.0 / ticks,
                spreadSpeedup);
        if (!"true".equalsIgnoreCase(System.getenv("CI"))) {
            assertTrue(spreadSpeedup > 1.5, "Expected spatial + cache speedup, got " + spreadSpeedup + "x");
        }
    }

    private record Pair(long legacy, long optimized) {}

    // Compare the median paired speedup. Alternate order to reduce warmup and scheduling bias.
    private static Pair compare(IntSupplier legacy, IntSupplier optimized) {
        var pairs = new ArrayList<Pair>();
        for (int round = -2; round < 7; round++) {
            boolean reverse = (round & 1) != 0;
            long start = System.nanoTime();
            int first = (reverse ? optimized : legacy).getAsInt();
            long mid = System.nanoTime();
            int second = (reverse ? legacy : optimized).getAsInt();
            long end = System.nanoTime();
            assertEquals(first, second, "Collision counts must match in every paired trial");
            if (round >= 0) pairs.add(reverse ? new Pair(end - mid, mid - start) : new Pair(mid - start, end - mid));
        }
        pairs.sort(Comparator.comparingDouble(pair -> (double) pair.legacy / Math.max(1L, pair.optimized)));
        return pairs.get(pairs.size() / 2);
    }

    private static int runLegacySpreadPushScan(
            int players,
            int totalEntities,
            int ticks,
            AABB[] boxes,
            boolean[] isPushable,
            int[] sectionX,
            Map<Integer, List<Integer>> sectionBuckets,
            List<Predicate<Integer>> cantPush
    ) {
        int hits = 0;
        for (int tick = 0; tick < ticks; tick++) {
            // Legacy: all 40 players + 15 PlayerBodyEntity corpses called pushEntities(),
            // broke Lithium's EntityPushablePredicate, and ran stream().anyMatch(p -> p.test(e) || p.test(self))
            for (int i = 0; i < players + 15; i++) {
                final int self = i;
                Predicate<Integer> pred = e -> {
                    boolean blocked = cantPush.stream().anyMatch(p ->
                            (e < players && p.test(e)) || (self < players && p.test(self)) || e >= players);
                    return isPushable[e] && !blocked;
                };
                int sx = sectionX[i];
                for (int dx = -1; dx <= 1; dx++) {
                    List<Integer> bucket = sectionBuckets.get(sx + dx);
                    if (bucket == null) continue;
                    for (int idx = 0, sz = bucket.size(); idx < sz; idx++) {
                        int j = bucket.get(idx);
                        if (i != j && boxes[i].intersects(boxes[j]) && pred.test(j)) {
                            if (self < players) {
                                hits++;
                            }
                        }
                    }
                }
            }
        }
        return hits;
    }

    private static int runOptimizedSpreadPushScan(
            int players,
            int ticks,
            AABB[] boxes,
            boolean[] isPushable,
            int[] sectionX,
            Map<Integer, List<Integer>> sectionBuckets,
            MockCacheSlot[] slots,
            List<Predicate<Integer>> cantPush,
            List<Predicate<Integer>> cantCollide
    ) {
        int hits = 0;
        int epoch = 1;
        for (int tick = 0; tick < ticks; tick++) {
            long key = ((long) tick << 24) ^ epoch;
            // Corpses have pushEntities() overridden to no-op and isPushable() == false
            for (int i = 0; i < players; i++) {
                int selfFlags = getOrFillMockFlags(i, key, slots[i], cantPush, cantCollide);
                if ((selfFlags & SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY) != 0) {
                    continue;
                }
                AABB selfBox = boxes[i];
                int sx = sectionX[i];
                for (int dx = -1; dx <= 1; dx++) {
                    List<Integer> bucket = sectionBuckets.get(sx + dx);
                    if (bucket == null) continue;
                    for (int idx = 0, sz = bucket.size(); idx < sz; idx++) {
                        int j = bucket.get(idx);
                        if (i == j || !isPushable[j]) {
                            continue;
                        }
                        if (!CollisionRuntimeCache.intersectsXZThenY(selfBox, boxes[j])) {
                            continue;
                        }
                        int otherFlags = getOrFillMockFlags(j, key, slots[j], cantPush, cantCollide);
                        if ((otherFlags & SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY) == 0) {
                            hits++;
                        }
                    }
                }
            }
        }
        return hits;
    }

    private static int runLegacySimulation(
            int n,
            int ticks,
            AABB[] boxes,
            List<Predicate<Integer>> cantPush,
            List<Predicate<Integer>> cantCollide
    ) {
        int acc = 0;
        for (int tick = 0; tick < ticks; tick++) {
            for (int i = 0; i < n; i++) {
                final int self = i;
                for (int j = 0; j < n; j++) {
                    if (i == j) continue;
                    final int other = j;
                    if (boxes[self].intersects(boxes[other])) {
                        boolean pushable = !cantPush.stream().anyMatch(p -> p.test(other) || p.test(self));
                        boolean collidable = cantCollide.stream().noneMatch(p -> p.test(self) || p.test(other));
                        if (pushable) acc++;
                        if (collidable) acc += 2;
                    }
                }
            }
        }
        return acc;
    }

    private static int runOptimizedSimulation(
            int n,
            int ticks,
            AABB[] boxes,
            MockCacheSlot[] slots,
            List<Predicate<Integer>> cantPush,
            List<Predicate<Integer>> cantCollide
    ) {
        int acc = 0;
        int epoch = 1;
        for (int tick = 0; tick < ticks; tick++) {
            long key = ((long) tick << 24) ^ epoch;
            for (int i = 0; i < n; i++) {
                AABB selfBox = boxes[i];
                int selfFlags = getOrFillMockFlags(i, key, slots[i], cantPush, cantCollide);
                boolean selfCantPush = (selfFlags & SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY) != 0;
                boolean selfCantCollide = (selfFlags & SRECollisionCacheHolder.FLAG_CANT_COLLIDE_PLAYER) != 0;

                for (int j = 0; j < n; j++) {
                    if (i == j) continue;
                    if (!CollisionRuntimeCache.intersectsXZThenY(selfBox, boxes[j])) {
                        continue;
                    }
                    int otherFlags = getOrFillMockFlags(j, key, slots[j], cantPush, cantCollide);
                    if (!selfCantPush && (otherFlags & SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY) == 0) {
                        acc++;
                    }
                    if (!selfCantCollide && (otherFlags & SRECollisionCacheHolder.FLAG_CANT_COLLIDE_PLAYER) == 0) {
                        acc += 2;
                    }
                }
            }
        }
        return acc;
    }

    private static int getOrFillMockFlags(
            int idx,
            long key,
            MockCacheSlot slot,
            List<Predicate<Integer>> cantPush,
            List<Predicate<Integer>> cantCollide
    ) {
        if (slot.key == key) {
            return slot.flags;
        }
        int f = 0;
        for (int k = 0, sz = cantPush.size(); k < sz; k++) {
            if (cantPush.get(k).test(idx)) {
                f |= SRECollisionCacheHolder.FLAG_CANT_PUSHABLE_BY;
                break;
            }
        }
        for (int k = 0, sz = cantCollide.size(); k < sz; k++) {
            if (cantCollide.get(k).test(idx)) {
                f |= SRECollisionCacheHolder.FLAG_CANT_COLLIDE_PLAYER;
                break;
            }
        }
        slot.flags = f;
        slot.key = key;
        return f;
    }

    private static final class MockCacheSlot {
        long key = Long.MIN_VALUE;
        int flags;
    }
}
