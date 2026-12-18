// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.component;

import io.wifi.starrailexpress.api.RoundRules.ModifierRound;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Server-only ownership. NBT and clients still see the effective modifier set. */
final class ModifierSources {
    record Key(ModifierRound round, UUID player, ResourceLocation modifier) {}
    record Grant(ResourceLocation provider, UUID id) {
        Grant {
            Objects.requireNonNull(provider);
            Objects.requireNonNull(id);
        }
    }

    // Each built-in origin has one slot per key. Role providers supply one id per assignment.
    static final Grant LEGACY = slot("legacy");
    static final Grant ADMIN = slot("admin");
    static final Grant RANDOM = slot("random");
    private static Grant slot(String name) {
        return new Grant(ResourceLocation.fromNamespaceAndPath("harpymodloader", name), new UUID(0, 0));
    }

    private final Map<Key, Set<Grant>> grants = new HashMap<>();

    private Set<Grant> existing(Key key, boolean effective) {
        return grants.computeIfAbsent(key, ignored -> {
            Set<Grant> result = new HashSet<>();
            // Pre-migration state, including NBT loaded without source information.
            if (effective) result.add(LEGACY);
            return result;
        });
    }

    /** True only when the effective set needs an insertion. */
    boolean claim(Key key, Grant grant, boolean effective) {
        existing(key, effective).add(grant);
        return !effective;
    }

    /** True only when the effective set needs a removal. */
    boolean release(Key key, Grant grant, boolean effective) {
        Set<Grant> owners = existing(key, effective);
        boolean removed = owners.remove(grant);
        if (!owners.isEmpty()) return false;
        grants.remove(key);
        return removed && effective;
    }

    boolean has(Key key, Grant grant) {
        Set<Grant> owners = grants.get(key);
        return owners != null && owners.contains(grant);
    }

    void clear(Key key) { grants.remove(key); }
    void clear() { grants.clear(); }

    /** Opening roll replaces only random slots. Never import an old round as a new grant. */
    boolean keepForAssignment(Key key) {
        if (!grants.containsKey(key)) return false;
        return !release(key, RANDOM, true);
    }

    void discardPreviousRounds(ModifierRound round) {
        grants.keySet().removeIf(key -> !key.round().equals(round));
    }
}
