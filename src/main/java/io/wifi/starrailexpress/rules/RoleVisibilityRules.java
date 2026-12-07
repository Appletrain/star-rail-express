// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;
import io.wifi.starrailexpress.api.SRERole;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
public class RoleVisibilityRules {
    public static List<Predicate<SRERole>> canUseOtherPerson = new ArrayList<>();

    public static boolean canRoleUseOtherPerson(SRERole role) {
        if (role == null) {
            return false;
        }
        List<Predicate<SRERole>> rules = canUseOtherPerson;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<SRERole> p = rules.get(i);
            if (p != null && p.test(role)) {
                return true;
            }
        }
        return false;
    }
}
