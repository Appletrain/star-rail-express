// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import java.util.*;
import java.util.function.Predicate;

/**
 * Epoch-tracked HashMap/HashSet containers with lock-free copy-on-read snapshots
 * used by WorldModifierComponent and SRERoleWorldComponent.
 * Kept free of CCA static initializers so unit tests can exercise exact production logic outside Knot.
 */
public final class SRETrackedMaps {
    private SRETrackedMaps() {
    }

    public static final class ModifierStore<M> {
        private final class TrackedSet extends HashSet<M> {
            TrackedSet() {
                super();
            }

            TrackedSet(Collection<? extends M> initial) {
                super(initial);
            }

            @Override
            public boolean add(M modifier) {
                boolean changed = super.add(modifier);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public boolean addAll(Collection<? extends M> c) {
                boolean changed = super.addAll(c);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public boolean remove(Object o) {
                boolean changed = super.remove(o);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public boolean removeAll(Collection<?> c) {
                boolean changed = super.removeAll(c);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public boolean retainAll(Collection<?> c) {
                boolean changed = super.retainAll(c);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public boolean removeIf(Predicate<? super M> filter) {
                boolean changed = super.removeIf(filter);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public void clear() {
                if (!super.isEmpty()) {
                    super.clear();
                    markMutated();
                }
            }
        }

        public final class TrackedMap extends HashMap<UUID, HashSet<M>> {
            private HashSet<M> wrapSet(HashSet<M> set) {
                if (set == null || set instanceof ModifierStore<?>.TrackedSet) {
                    return set;
                }
                return new TrackedSet(set);
            }

            @Override
            public HashSet<M> put(UUID key, HashSet<M> value) {
                HashSet<M> wrapped = wrapSet(value);
                HashSet<M> prev = super.put(key, wrapped);
                if ((prev != null && !prev.isEmpty()) || (wrapped != null && !wrapped.isEmpty())) {
                    markMutated();
                }
                return prev;
            }

            @Override
            public HashSet<M> putIfAbsent(UUID key, HashSet<M> value) {
                HashSet<M> existing = super.get(key);
                if (existing != null) {
                    return existing;
                }
                HashSet<M> wrapped = wrapSet(value);
                super.put(key, wrapped);
                if (wrapped != null && !wrapped.isEmpty()) {
                    markMutated();
                }
                return null;
            }

            @Override
            public void putAll(Map<? extends UUID, ? extends HashSet<M>> m) {
                if (m.isEmpty()) {
                    return;
                }
                for (Entry<? extends UUID, ? extends HashSet<M>> e : m.entrySet()) {
                    super.put(e.getKey(), wrapSet(e.getValue()));
                }
                markMutated();
            }

            @Override
            public HashSet<M> remove(Object key) {
                HashSet<M> prev = super.remove(key);
                if (prev != null && !prev.isEmpty()) {
                    markMutated();
                }
                return prev;
            }

            @Override
            public boolean remove(Object key, Object value) {
                boolean changed = super.remove(key, value);
                if (changed) {
                    markMutated();
                }
                return changed;
            }

            @Override
            public void clear() {
                if (!super.isEmpty()) {
                    super.clear();
                    markMutated();
                }
            }
        }

        private final TrackedMap backingMap = new TrackedMap();
        private volatile Map<UUID, Set<M>> readSnapshot = Map.of();
        private volatile boolean snapshotDirty = false;

        public HashMap<UUID, HashSet<M>> map() {
            return this.backingMap;
        }

        public void markMutated() {
            this.snapshotDirty = true;
            CollisionRuntimeCache.bumpEpoch();
        }

        public Map<UUID, Set<M>> readSnapshot(HashMap<UUID, HashSet<M>> activeMap) {
            if (activeMap != this.backingMap) {
                synchronized (activeMap) {
                    return copyNonEmpty(activeMap);
                }
            }
            Map<UUID, Set<M>> snap = this.readSnapshot;
            if (!this.snapshotDirty && snap != null) {
                return snap;
            }
            synchronized (activeMap) {
                if (!this.snapshotDirty && this.readSnapshot != null) {
                    return this.readSnapshot;
                }
                this.readSnapshot = copyNonEmpty(activeMap);
                this.snapshotDirty = false;
                return this.readSnapshot;
            }
        }

        private Map<UUID, Set<M>> copyNonEmpty(HashMap<UUID, HashSet<M>> source) {
            if (source.isEmpty()) {
                return Map.of();
            }
            HashMap<UUID, Set<M>> copy = new HashMap<>(source.size());
            for (Map.Entry<UUID, HashSet<M>> entry : source.entrySet()) {
                HashSet<M> set = entry.getValue();
                if (set != null && !set.isEmpty()) {
                    copy.put(entry.getKey(), Set.copyOf(set));
                }
            }
            return copy.isEmpty() ? Map.of() : copy;
        }

        public boolean contains(HashMap<UUID, HashSet<M>> activeMap, UUID uuid, M modifier) {
            if (uuid == null || modifier == null) {
                return false;
            }
            Set<M> set = readSnapshot(activeMap).get(uuid);
            return set != null && set.contains(modifier);
        }

        public HashSet<M> getOrCreateMutableSet(HashMap<UUID, HashSet<M>> activeMap, UUID uuid) {
            synchronized (activeMap) {
                HashSet<M> existing = activeMap.get(uuid);
                if (existing == null) {
                    existing = new TrackedSet();
                    activeMap.put(uuid, existing);
                } else if (!(existing instanceof ModifierStore<?>.TrackedSet)) {
                    existing = new TrackedSet(existing);
                    activeMap.put(uuid, existing);
                }
                return existing;
            }
        }
    }

    public static final class TrackedRoleMap<R> extends HashMap<UUID, R> {
        // Local to the world. Never rewind on clear or an old callback can match a re-assignment.
        private long sequence;
        private final Map<UUID, Long> assignments = new HashMap<>();

        public long assignmentSequence(UUID player) {
            return get(player) == null ? 0L : assignments.getOrDefault(player, 0L);
        }

        private void assigned(UUID player, R role) {
            if (role == null) assignments.remove(player);
            else assignments.put(player, ++sequence);
        }

        @Override
        public R put(UUID key, R value) {
            R prev = super.put(key, value);
            assigned(key, value);
            if (prev != value) {
                CollisionRuntimeCache.bumpEpoch();
            }
            return prev;
        }

        @Override
        public R putIfAbsent(UUID key, R value) {
            R prev = super.putIfAbsent(key, value);
            if (prev == null && value != null) {
                assigned(key, value);
                CollisionRuntimeCache.bumpEpoch();
            }
            return prev;
        }

        @Override
        public void putAll(Map<? extends UUID, ? extends R> m) {
            if (!m.isEmpty()) {
                super.putAll(m);
                m.forEach(this::assigned);
                CollisionRuntimeCache.bumpEpoch();
            }
        }

        @Override
        public R remove(Object key) {
            R prev = super.remove(key);
            assignments.remove(key);
            if (prev != null) {
                CollisionRuntimeCache.bumpEpoch();
            }
            return prev;
        }

        @Override
        public boolean remove(Object key, Object value) {
            boolean removed = super.remove(key, value);
            if (removed) {
                assignments.remove(key);
                CollisionRuntimeCache.bumpEpoch();
            }
            return removed;
        }

        @Override
        public R replace(UUID key, R value) {
            R prev = super.replace(key, value);
            if (containsKey(key)) assigned(key, value);
            if (prev != value) {
                CollisionRuntimeCache.bumpEpoch();
            }
            return prev;
        }

        @Override
        public void clear() {
            assignments.clear();
            if (!super.isEmpty()) {
                super.clear();
                CollisionRuntimeCache.bumpEpoch();
            }
        }
    }
}
