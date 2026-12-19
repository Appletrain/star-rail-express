package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import java.util.Collection;
import java.util.function.Predicate;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Adjust the final assignment after companions and civilian padding, before dealing roles. */
public final class RoleSelectionRules {
    private RoleSelectionRules() {}
    private static final List<Consumer<List<RoleInstance>>> RULES = new CopyOnWriteArrayList<>();

    /** Bound an already rolled round maximum by the currently active pack. */
    public static int roundMaximum(SRERole role) {
        if (role == null || !RolePacks.available(role.identifier())) return 0;
        var id = role.identifier();
        var spawn = RolePacks.spawn(id);
        if (spawn != null && spawn.weight() == 0) return 0;
        int limit = spawn == null ? role.defaultMaxCount : spawn.maxCount();
        int count = Harpymodloader.ROLE_MAX.getOrDefault(id, limit);
        return Math.max(0, limit < 0 ? count : Math.min(count, limit));
    }

    /** Draw an additional non-vanilla role while respecting the existing assignment plan. */
    public static @Nullable SRERole drawAdditional(Collection<SRERole> assigned, Predicate<SRERole> filter) {
        var pool = RoleAssignmentPool.create("Additional", role -> !role.isOtherModeRole()
                && !Harpymodloader.VANNILA_ROLES.contains(role) && filter.test(role));
        return pool.selectRole(candidate -> {
            int remaining = roundMaximum(candidate);
            for (var current : assigned) {
                if (current == null) continue;
                if (current.conflictsWith(candidate) || candidate.conflictsWith(current)) return false;
                if (current.identifier().equals(candidate.identifier())) remaining--;
            }
            return remaining > 0;
        });
    }

    public static void register(Consumer<List<RoleInstance>> rule) { RULES.add(rule); }
    public static void adjust(List<RoleInstance> roles) {
        for (var rule : RULES) rule.accept(roles);
    }
}
