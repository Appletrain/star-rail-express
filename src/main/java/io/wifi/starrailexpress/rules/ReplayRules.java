// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
public class ReplayRules {
    public static List<Predicate<ServerPlayer>> cantSendReplay = new ArrayList<>();
    public static List<Predicate<ServerPlayer>> canSendReplay = new ArrayList<>();

    public static boolean matchesCantSendReplay(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        List<Predicate<ServerPlayer>> rules = cantSendReplay;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<ServerPlayer> p = rules.get(i);
            if (p != null && p.test(player)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesCanSendReplay(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        List<Predicate<ServerPlayer>> rules = canSendReplay;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<ServerPlayer> p = rules.get(i);
            if (p != null && p.test(player)) {
                return true;
            }
        }
        return false;
    }
}
