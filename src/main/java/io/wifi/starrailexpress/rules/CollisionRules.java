// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;

import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public class CollisionRules {
    @FunctionalInterface
    public interface CacheableRulePredicate<T> extends Predicate<T> {
    }

    public static <T> Predicate<T> cacheable(Predicate<T> predicate) {
        if (predicate instanceof CacheableRulePredicate<T>) {
            return predicate;
        }
        return (CacheableRulePredicate<T>) predicate::test;
    }

    @SuppressWarnings("unchecked")
    public static final class TrackedRuleList<T> extends ArrayList<Predicate<T>> {
        private static final Predicate<?>[] EMPTY = new Predicate<?>[0];

        private volatile Predicate<T>[] allSnapshot = (Predicate<T>[]) EMPTY;
        private volatile Predicate<T>[] cacheableSnapshot = (Predicate<T>[]) EMPTY;
        private volatile Predicate<T>[] customSnapshot = (Predicate<T>[]) EMPTY;

        private void rebuildSnapshots() {
            int n = super.size();
            if (n == 0) {
                Predicate<T>[] empty = (Predicate<T>[]) EMPTY;
                this.allSnapshot = empty;
                this.cacheableSnapshot = empty;
                this.customSnapshot = empty;
            } else {
                Predicate<T>[] all = new Predicate[n];
                int cacheableCount = 0;
                for (int i = 0; i < n; i++) {
                    Predicate<T> p = super.get(i);
                    all[i] = p;
                    if (p instanceof CacheableRulePredicate<?>) {
                        cacheableCount++;
                    }
                }
                if (cacheableCount == n) {
                    this.allSnapshot = all;
                    this.cacheableSnapshot = all;
                    this.customSnapshot = (Predicate<T>[]) EMPTY;
                } else if (cacheableCount == 0) {
                    this.allSnapshot = all;
                    this.cacheableSnapshot = (Predicate<T>[]) EMPTY;
                    this.customSnapshot = all;
                } else {
                    Predicate<T>[] cacheable = new Predicate[cacheableCount];
                    Predicate<T>[] custom = new Predicate[n - cacheableCount];
                    int ci = 0;
                    int xi = 0;
                    for (int i = 0; i < n; i++) {
                        Predicate<T> p = all[i];
                        if (p instanceof CacheableRulePredicate<?>) {
                            cacheable[ci++] = p;
                        } else {
                            custom[xi++] = p;
                        }
                    }
                    this.allSnapshot = all;
                    this.cacheableSnapshot = cacheable;
                    this.customSnapshot = custom;
                }
            }
            CollisionRuntimeCache.bumpEpoch();
        }

        boolean hasAny() {
            return this.allSnapshot.length != 0;
        }

        boolean matchesCacheable(T target) {
            Predicate<T>[] arr = this.cacheableSnapshot;
            for (int i = 0, n = arr.length; i < n; i++) {
                Predicate<T> p = arr[i];
                if (p != null && p.test(target)) {
                    return true;
                }
            }
            return false;
        }

        boolean matchesCustom(T target) {
            Predicate<T>[] arr = this.customSnapshot;
            for (int i = 0, n = arr.length; i < n; i++) {
                Predicate<T> p = arr[i];
                if (p != null && p.test(target)) {
                    return true;
                }
            }
            return false;
        }

        boolean matchesAllUncached(T target) {
            Predicate<T>[] arr = this.allSnapshot;
            for (int i = 0, n = arr.length; i < n; i++) {
                Predicate<T> p = arr[i];
                if (p != null && p.test(target)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean add(Predicate<T> e) {
            boolean changed = super.add(e);
            rebuildSnapshots();
            return changed;
        }

        @Override
        public void add(int index, Predicate<T> element) {
            super.add(index, element);
            rebuildSnapshots();
        }

        @Override
        public boolean addAll(Collection<? extends Predicate<T>> c) {
            boolean changed = super.addAll(c);
            if (changed) {
                rebuildSnapshots();
            }
            return changed;
        }

        @Override
        public boolean addAll(int index, Collection<? extends Predicate<T>> c) {
            boolean changed = super.addAll(index, c);
            if (changed) {
                rebuildSnapshots();
            }
            return changed;
        }

        @Override
        public Predicate<T> set(int index, Predicate<T> element) {
            Predicate<T> prev = super.set(index, element);
            rebuildSnapshots();
            return prev;
        }

        @Override
        public Predicate<T> remove(int index) {
            Predicate<T> removed = super.remove(index);
            rebuildSnapshots();
            return removed;
        }

        @Override
        public boolean remove(Object o) {
            boolean changed = super.remove(o);
            if (changed) {
                rebuildSnapshots();
            }
            return changed;
        }

        @Override
        public boolean removeAll(Collection<?> c) {
            boolean changed = super.removeAll(c);
            if (changed) {
                rebuildSnapshots();
            }
            return changed;
        }

        @Override
        public boolean retainAll(Collection<?> c) {
            boolean changed = super.retainAll(c);
            if (changed) {
                rebuildSnapshots();
            }
            return changed;
        }

        @Override
        public boolean removeIf(Predicate<? super Predicate<T>> filter) {
            boolean changed = super.removeIf(filter);
            if (changed) {
                rebuildSnapshots();
            }
            return changed;
        }

        @Override
        public void replaceAll(UnaryOperator<Predicate<T>> operator) {
            super.replaceAll(operator);
            rebuildSnapshots();
        }

        @Override
        public void clear() {
            if (!super.isEmpty()) {
                super.clear();
                rebuildSnapshots();
            }
        }
    }

    private static final TrackedRuleList<Player> CANT_COLLIDE_TRACKED = new TrackedRuleList<>();
    private static final TrackedRuleList<Entity> CANT_PUSHABLE_BY_TRACKED = new TrackedRuleList<>();
    private static final TrackedRuleList<Entity> CAN_COLLIDE_ENTITY_TRACKED = new TrackedRuleList<>();

    public static List<Predicate<Player>> cantCollide = CANT_COLLIDE_TRACKED;
    public static List<Predicate<Entity>> cantPushableBy = CANT_PUSHABLE_BY_TRACKED;
    public static List<Predicate<Entity>> canCollideEntity = CAN_COLLIDE_ENTITY_TRACKED;

    public static boolean hasCantPushableByRules() {
        return cantPushableBy == CANT_PUSHABLE_BY_TRACKED
                ? CANT_PUSHABLE_BY_TRACKED.hasAny()
                : !cantPushableBy.isEmpty();
    }

    public static boolean hasCanCollideEntityRules() {
        return canCollideEntity == CAN_COLLIDE_ENTITY_TRACKED
                ? CAN_COLLIDE_ENTITY_TRACKED.hasAny()
                : !canCollideEntity.isEmpty();
    }

    public static boolean hasCantCollideRules() {
        return cantCollide == CANT_COLLIDE_TRACKED
                ? CANT_COLLIDE_TRACKED.hasAny()
                : !cantCollide.isEmpty();
    }

    public static boolean evaluateCacheableCantPushableBy(Entity entity) {
        return cantPushableBy == CANT_PUSHABLE_BY_TRACKED && CANT_PUSHABLE_BY_TRACKED.matchesCacheable(entity);
    }

    public static boolean evaluateCustomCantPushableBy(Entity entity) {
        if (cantPushableBy == CANT_PUSHABLE_BY_TRACKED) {
            return CANT_PUSHABLE_BY_TRACKED.matchesCustom(entity);
        }
        return matchesListIndexed(cantPushableBy, entity);
    }

    public static boolean evaluateAllCantPushableByUncached(Entity entity) {
        if (cantPushableBy == CANT_PUSHABLE_BY_TRACKED) {
            return CANT_PUSHABLE_BY_TRACKED.matchesAllUncached(entity);
        }
        return matchesListIndexed(cantPushableBy, entity);
    }

    public static boolean evaluateCacheableCanCollideEntity(Entity entity) {
        return canCollideEntity == CAN_COLLIDE_ENTITY_TRACKED && CAN_COLLIDE_ENTITY_TRACKED.matchesCacheable(entity);
    }

    public static boolean evaluateCustomCanCollideEntity(Entity entity) {
        if (canCollideEntity == CAN_COLLIDE_ENTITY_TRACKED) {
            return CAN_COLLIDE_ENTITY_TRACKED.matchesCustom(entity);
        }
        return matchesListIndexed(canCollideEntity, entity);
    }

    public static boolean evaluateAllCanCollideEntityUncached(Entity entity) {
        if (canCollideEntity == CAN_COLLIDE_ENTITY_TRACKED) {
            return CAN_COLLIDE_ENTITY_TRACKED.matchesAllUncached(entity);
        }
        return matchesListIndexed(canCollideEntity, entity);
    }

    public static boolean evaluateCacheableCantCollide(Player player) {
        return cantCollide == CANT_COLLIDE_TRACKED && CANT_COLLIDE_TRACKED.matchesCacheable(player);
    }

    public static boolean evaluateCustomCantCollide(Player player) {
        if (cantCollide == CANT_COLLIDE_TRACKED) {
            return CANT_COLLIDE_TRACKED.matchesCustom(player);
        }
        return matchesListIndexed(cantCollide, player);
    }

    public static boolean evaluateAllCantCollideUncached(Player player) {
        if (cantCollide == CANT_COLLIDE_TRACKED) {
            return CANT_COLLIDE_TRACKED.matchesAllUncached(player);
        }
        return matchesListIndexed(cantCollide, player);
    }

    private static <T> boolean matchesListIndexed(List<Predicate<T>> rules, T target) {
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<T> p = rules.get(i);
            if (p != null && p.test(target)) {
                return true;
            }
        }
        return false;
    }
}

