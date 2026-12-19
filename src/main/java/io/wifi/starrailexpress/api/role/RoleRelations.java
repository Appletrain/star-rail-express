// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Direct Java links of one native role. Pack incompatibilities are deliberately
 * excluded, otherwise a reload would turn a temporary pack rule into a permanent link.
 * Only the read operations are part of the role extension contract.
 */
public final class RoleRelations {
    private final SRERole owner;
    private final List<SRERole> occupation, occupiedBy, opposing, related;
    private final boolean opposingTwoWay;

    private RoleRelations(SRERole role) {
        owner = Objects.requireNonNull(role);
        occupation = copy(role.occupationRoles);
        occupiedBy = copy(role.occupationedRoles);
        opposing = copy(role.opposingRoles);
        related = copy(role.relatedRoles);
        opposingTwoWay = opposing.stream().filter(Objects::nonNull)
                .allMatch(other -> other.opposingRoles != null && other.opposingRoles.contains(role));
    }

    private static List<SRERole> copy(@Nullable Collection<SRERole> roles) {
        return roles == null || roles.isEmpty() ? List.of() : roles.stream().toList();
    }

    public static RoleRelations capture(SRERole role) { return new RoleRelations(role); }
    public List<SRERole> occupation() { return occupation; }
    public List<SRERole> occupiedBy() { return occupiedBy; }
    public List<SRERole> opposing() { return opposing; }
    public List<SRERole> related() { return related; }
    public boolean opposingTwoWay() { return opposingTwoWay; }
    public boolean hasOutgoing() { return !occupation.isEmpty() || !opposing.isEmpty() || !related.isEmpty(); }

    /** Host graph rollback restores each endpoint separately, without running reverse-link setters. */
    public void restore() {
        restore(occupation);
    }

    /** Baseline activation has always kept only the first non-null occurrence of each occupation. */
    public void restoreBaseline() {
        var unique = new LinkedHashSet<>(occupation);
        unique.remove(null);
        restore(unique);
    }

    private void restore(Collection<SRERole> occupations) {
        owner.occupationRoles.clear();
        owner.occupationRoles.addAll(occupations);
        owner.occupationedRoles.clear();
        owner.occupationedRoles.addAll(occupiedBy);
        owner.opposingRoles.clear();
        owner.opposingRoles.addAll(opposing);
        owner.relatedRoles.clear();
        owner.relatedRoles.addAll(related);
    }

    // An unresolved id has no live counterpart. Only remove the stale forward reference.
    private static void unlink(Collection<SRERole> outgoing, ResourceLocation id, @Nullable SRERole other) {
        if (other == null) outgoing.removeIf(r -> r != null && id.equals(r.identifier()));
        else outgoing.remove(other);
    }

    public static void unlinkOccupation(SRERole role, ResourceLocation id, @Nullable SRERole other) {
        unlink(role.occupationRoles, id, other);
        if (other != null) other.occupationedRoles.remove(role);
    }

    public static void unlinkOpposition(SRERole role, ResourceLocation id, @Nullable SRERole other) {
        unlink(role.opposingRoles, id, other);
        if (other != null) other.opposingRoles.remove(role);
    }

    public static void unlinkRelated(SRERole role, ResourceLocation id, @Nullable SRERole other) {
        unlink(role.relatedRoles, id, other);
        if (other != null) other.relatedRoles.remove(role);
    }
}
