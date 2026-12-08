// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Upstream target and role-selection immunity SPI.
 * <p>
 * Allows L2+ core frameworks (such as {@code habitrain_core}'s {@code SkillTargetGuardApi})
 * and addons to veto targeted role skills, possessions, guesses, and client avatar/role
 * selection widgets without fragile per-screen bytecode Mixins.
 */
public final class TargetSelectionFilter {

    private static final List<BiPredicate<Player, UUID>> SERVER_TARGET_BLOCKERS = new CopyOnWriteArrayList<>();
    private static final List<Predicate<ResourceLocation>> PROTECTED_ROLE_PREDICATES = new CopyOnWriteArrayList<>();
    private static final List<Predicate<UUID>> CLIENT_UUID_BLOCKERS = new CopyOnWriteArrayList<>();

    private TargetSelectionFilter() {
    }

    public static void registerServerTargetBlocker(BiPredicate<Player, UUID> blocker) {
        if (blocker != null) {
            SERVER_TARGET_BLOCKERS.add(blocker);
        }
    }

    public static void registerProtectedRolePredicate(Predicate<ResourceLocation> predicate) {
        if (predicate != null) {
            PROTECTED_ROLE_PREDICATES.add(predicate);
        }
    }

    public static void registerClientUuidBlocker(Predicate<UUID> blocker) {
        if (blocker != null) {
            CLIENT_UUID_BLOCKERS.add(blocker);
        }
    }

    public static boolean isServerTargetBlocked(@Nullable Player caster, @Nullable UUID targetUuid) {
        if (targetUuid == null || SERVER_TARGET_BLOCKERS.isEmpty()) {
            return false;
        }
        for (int i = 0, n = SERVER_TARGET_BLOCKERS.size(); i < n; i++) {
            if (SERVER_TARGET_BLOCKERS.get(i).test(caster, targetUuid)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isRoleProtected(@Nullable ResourceLocation roleId) {
        if (roleId == null || PROTECTED_ROLE_PREDICATES.isEmpty()) {
            return false;
        }
        for (int i = 0, n = PROTECTED_ROLE_PREDICATES.size(); i < n; i++) {
            if (PROTECTED_ROLE_PREDICATES.get(i).test(roleId)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isClientUuidBlocked(@Nullable UUID targetUuid) {
        if (targetUuid == null || CLIENT_UUID_BLOCKERS.isEmpty()) {
            return false;
        }
        for (int i = 0, n = CLIENT_UUID_BLOCKERS.size(); i < n; i++) {
            if (CLIENT_UUID_BLOCKERS.get(i).test(targetUuid)) {
                return true;
            }
        }
        return false;
    }
}
