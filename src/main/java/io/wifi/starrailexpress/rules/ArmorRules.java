// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;
import io.wifi.starrailexpress.DeathInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
public class ArmorRules {
    public static List<Predicate<DeathInfo>> canStickArmor = new ArrayList<>();

    public static boolean matchesCanStickArmor(DeathInfo info) {
        List<Predicate<DeathInfo>> rules = canStickArmor;
        if (rules.isEmpty()) {
            return false;
        }
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<DeathInfo> p = rules.get(i);
            if (p != null && p.test(info)) {
                return true;
            }
        }
        return false;
    }
}
