// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.modded_murder;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import org.agmas.harpymodloader.Harpymodloader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
public class RoleAssignmentManager {
    public static ArrayList<SRERole> getCompanionRoles(SRERole role) { return Harpymodloader.getOccupationRoles(role); }
    public static boolean hasCompanionRole(SRERole role) { return Harpymodloader.hasOccupationRole(role); }
    public static boolean tryRemoveARole(SRERole companion, List<RoleInstance> expandedRoles, List<SRERole> companionRoles,
            List<SRERole> companedRoles, int tryLevel) {
        if (expandedRoles == null || expandedRoles.isEmpty()) { return false; }
        final int companionNormalType = PlayerRoleWeightManager.getRoleType(companion);
        final int companionIgnoreNeutralType = PlayerRoleWeightManager.getRoleType_IgnoreNeutralType(companion);
        final int companionOnlyDistinctKillerType = PlayerRoleWeightManager.getRoleType_OnlyDistinctKiller(companion);
        final Set<Object> excludedIdentifiers = new HashSet<>();
        for (SRERole r : companionRoles) { excludedIdentifiers.add(r.getIdentifier()); }
        for (SRERole r : companedRoles) { excludedIdentifiers.add(r.getIdentifier()); }
        final Iterator<RoleInstance> iterator = expandedRoles.iterator();
        while (iterator.hasNext()) {
            final RoleInstance instance = iterator.next();
            final SRERole role = instance.role();
            if (role == null) {
                iterator.remove();
                return true;
            }
            if (excludedIdentifiers.contains(role.getIdentifier())) { continue; }
            final boolean conditionMet = switch (tryLevel) {
                case 0 -> PlayerRoleWeightManager.getRoleType(role) == companionNormalType;
                case 1 -> PlayerRoleWeightManager.getRoleType_IgnoreNeutralType(role) == companionIgnoreNeutralType;
                case 2 ->
                    PlayerRoleWeightManager.getRoleType_OnlyDistinctKiller(role) == companionOnlyDistinctKillerType;
                default -> true;
            };
            if (conditionMet) {
                iterator.remove();
                return true;
            }
        }
        return false;
    }
    public static List<RoleInstance> expandWithCompanionRoles(List<RoleInstance> roles) {
        List<RoleInstance> oldRoles = new ArrayList<>(roles);
        List<RoleInstance> expandedRoles = new ArrayList<>(roles);
        List<SRERole> companionRoles = new ArrayList<>();
        List<SRERole> companedRoles = new ArrayList<>();
        for (var role : oldRoles) {
            ArrayList<SRERole> companions = getCompanionRoles(role.role());
            if (!expandedRoles.contains(role)) { continue; }
            if (!companions.isEmpty()) { companedRoles.add(role.role()); }
            for (var companion : companions) {
                if (companion != null && RolePacks.available(companion.identifier())
                        && expandedRoles.stream().noneMatch(existing -> companion.conflictsWith(existing.role()))
                        && companionRoles.stream().noneMatch(companion::conflictsWith)) {
                    {
                        if (!tryRemoveARole(companion, expandedRoles, companionRoles, companedRoles, 0)) {
                            if (!tryRemoveARole(companion, expandedRoles, companionRoles, companedRoles, 1)) {
                                if (!tryRemoveARole(companion, expandedRoles, companionRoles, companedRoles, 2)) {
                                    if (!tryRemoveARole(companion, expandedRoles, companionRoles, companedRoles, 3)) {
                                        Harpymodloader.LOGGER.error("Unable to remove a role to make room for linked role {}!",
                                                        role.role().identifier().toString());
                                        Harpymodloader.LOGGER.info("{} {} {} {}", companion.toString(), logArray(expandedRoles),
                                                logArray(companionRoles), logArray(companedRoles));
                                    }
                                }
                            }
                        }
                    }
                    companionRoles.add(companion);
                }
            }
        }
        expandedRoles.addAll(companionRoles.stream().map(r -> new RoleInstance(UUID.randomUUID(), r)).toList());
        return expandedRoles;
    }
    private static <T> String logArray(List<T> arr) {
        return "[" + arr.stream().map(t -> t.toString()).collect(Collectors.joining(", ")) + "]";
    }
    public static void addOccupationRole(SRERole mainRole, SRERole companionRole) {
        Harpymodloader.addOccupationRole(mainRole, companionRole);
    }
    public static List<RoleInstance> removeOpposingJobs(List<RoleInstance> roles, RoleAssignmentPool killerPool,
            RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles, int maxDepth) {
        int neutrals = 0, civilian = 0, killer = 0, neturals_for_killer = 0, vigilante = 0;
        List<SRERole> all_roles = new ArrayList<>();
        for (var rolei : roles) { all_roles.add(rolei.role()); }
        List<SRERole> new_all_roles = new ArrayList<>(all_roles);
        for (var role : all_roles) {
            if (!new_all_roles.contains(role))
                continue;
            for (var oprole : all_roles) {
                if (new_all_roles.contains(oprole) && role.conflictsWith(oprole)) {
                    int roleType = oprole.getRoleType();
                    while (new_all_roles.remove(oprole)) {
                        switch (roleType) {
                            case 1: {
                                civilian++;
                                break;
                            }
                            case 2: {
                                neutrals++;
                                break;
                            }
                            case 3: {
                                neturals_for_killer++;
                                break;
                            }
                            case 4: {
                                killer++;
                                break;
                            }
                            case 5: {
                                vigilante++;
                                break;
                            }
                            default:
                                civilian++;
                        }
                    }
                }
            }
        }
        List<RoleInstance> all_role_instances = new ArrayList<>();
        for (var r : new_all_roles) { all_role_instances.add(new RoleInstance(UUID.randomUUID(), r)); }
        if (maxDepth <= 0) { return all_role_instances; }
        int all = killer + civilian + neutrals + neturals_for_killer + vigilante;
        if (all == 0)
            return all_role_instances;
        var replacements = SREMurderGameMode.getAllRoles(killer, vigilante, neutrals + neturals_for_killer, all,
                0, killerPool, neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, maxDepth - 1);
        // Replacement draws run recursively with their own lists. Check against the survivors as well.
        for (var replacement : replacements) {
            if (all_role_instances.stream().noneMatch(existing -> existing.role().conflictsWith(replacement.role())
                    || replacement.role().conflictsWith(existing.role()))) {
                all_role_instances.add(replacement);
            }
        }
        return all_role_instances;
    }
}
