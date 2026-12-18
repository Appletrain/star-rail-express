// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.modded_murder;
import io.wifi.starrailexpress.api.RoleCatalog;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.WeightedUtil;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
public class RoleAssignmentPool {
    private final WeightedUtil<SRERole> roleWeights;
    private final Map<ResourceLocation, Integer> roleCountMap;
    private final String poolName;
    private final boolean allowUnlimitedRepeats;
    public boolean ignoreeRoleOccupiedCount = false;
    private RoleAssignmentPool(String poolName, WeightedUtil<SRERole> roleWeights, Map<ResourceLocation, Integer> roleCountMap,
            boolean allowUnlimitedRepeats) {
        this.poolName = poolName;
        this.roleWeights = roleWeights;
        this.roleCountMap = roleCountMap;
        this.allowUnlimitedRepeats = allowUnlimitedRepeats;
    }
    public static RoleAssignmentPool create(String poolName, Predicate<SRERole> filter) {
        return createInternal(poolName, filter, false);
    }
    public static RoleAssignmentPool createUnlimited(String poolName, Predicate<SRERole> filter) {
        return createInternal(poolName, filter, true);
    }
    private static RoleAssignmentPool createInternal(String poolName, Predicate<SRERole> filter, boolean allowUnlimitedRepeats) {
        ArrayList<SRERole> availableRoles = new ArrayList<>(RoleCatalog.active().visible(TMMRoles.ROLES.values()));
        availableRoles.removeIf(role -> {
            if (role.identifier().equals(TMMRoles.DISCOVERY_CIVILIAN.identifier())
                    || role.identifier().equals(TMMRoles.LOOSE_END.identifier()) || !filter.test(role)) { return true; }
            return SREDisableManager.isRoleDisabled(role);
        });
        HashMap<SRERole, Float> roleWeights = new HashMap<>();
        for (SRERole role : availableRoles) {
            float weight = 1f;
            if (HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights) {
                weight = ModdedWeights.getRoleWeight(role);
                if (weight <= 0)
                    continue;
            }
            roleWeights.put(role, weight);
        }
        Map<ResourceLocation, Integer> countMap = new HashMap<>();
        for (SRERole role : availableRoles) {
            if (allowUnlimitedRepeats) {
                countMap.put(role.identifier(), Integer.MAX_VALUE);
            } else { countMap.put(role.identifier(), Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1)); }
        }
        return new RoleAssignmentPool(poolName, new WeightedUtil<>(roleWeights), countMap, allowUnlimitedRepeats);
    }
    public SRERole selectRole() { return selectRole((r) -> true); }
    public SRERole selectRole(Predicate<SRERole> condition) { return RoleCatalog.active().selected(selectRoleWithCountCheck(condition)); }
    public List<SRERole> selectRoles(int count) { return selectRoles(count, (r) -> true); }
    public List<SRERole> selectRoles(int count, Predicate<SRERole> condition) {
        final int maxTrial = 3;
        int needCount = count;
        List<SRERole> selected = new ArrayList<>();
        for (int i = 0; i < needCount; i++) {
            for (int j = 0; j < maxTrial; j++) {
                SRERole role = selectRole(condition);
                if (role != null) {
                    int roleOccupiedCount = role.getOccupiedRoleCount();
                    if (roleOccupiedCount <= 0) {
                        selected.add(role);
                        break;
                    }
                    if (ignoreeRoleOccupiedCount)
                        roleOccupiedCount = 1;
                    if (i + roleOccupiedCount <= needCount) {
                        selected.add(role);
                        needCount = needCount - (roleOccupiedCount - 1);
                        break;
                    } else {
                        if (selected.size() > roleOccupiedCount - 1) {
                            for (int k = 0; k < roleOccupiedCount - 1; k++) { selected.remove(0); }
                            selected.add(role);
                            break;
                        }
                    }
                }
            }
        }
        return RoleCatalog.active().selectedRoles(selected);
    }
    public boolean isEmpty() { return roleWeights.isEmpty(); }
    public int getRemainingCount() { return roleCountMap.values().stream().mapToInt(Integer::intValue).sum(); }
    public String getPoolName() { return poolName; }
    private SRERole selectRoleWithCountCheck(Predicate<SRERole> condition) {
        if (isEmpty()) { return null; }
        var roleWeights2 = roleWeights.filter(condition);
        SRERole selectedRole = roleWeights2.selectRandomKeyBasedOnWeights();
        if (selectedRole == null) { return null; }
        int remainingCount = roleCountMap.getOrDefault(selectedRole.identifier(), 1);
        if (remainingCount > 0) {
            if (!allowUnlimitedRepeats) {
                roleCountMap.put(selectedRole.identifier(), remainingCount - 1);
                if (remainingCount - 1 <= 0) { roleWeights.removeKey(selectedRole); }
            }
            return selectedRole;
        } else {
            roleWeights.removeKey(selectedRole);
            return RoleCatalog.active().selected(selectRoleWithCountCheck(condition));
        }
    }
    public void setIgnoreRoleOccupiedCount(boolean b) { this.ignoreeRoleOccupiedCount = b; }
}
