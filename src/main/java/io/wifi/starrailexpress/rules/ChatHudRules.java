// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.rules;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.world.entity.player.Player;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
public class ChatHudRules {
    public static List<Predicate<SRERole>> canUseChatHud = new ArrayList<>();
    public static List<Predicate<Player>> canUseChatHudPlayer = new ArrayList<>();
    public static List<Predicate<Player>> cantUseChatHud = new ArrayList<>();

    public static boolean matchesCanUseChatHud(SRERole role) {
        if (role == null) {
            return false;
        }
        List<Predicate<SRERole>> rules = canUseChatHud;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<SRERole> p = rules.get(i);
            if (p != null && p.test(role)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesCanUseChatHudPlayer(Player player) {
        if (player == null) {
            return false;
        }
        List<Predicate<Player>> rules = canUseChatHudPlayer;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<Player> p = rules.get(i);
            if (p != null && p.test(player)) {
                return true;
            }
        }
        return false;
    }

    public static boolean matchesCantUseChatHud(Player player) {
        if (player == null) {
            return false;
        }
        List<Predicate<Player>> rules = cantUseChatHud;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Predicate<Player> p = rules.get(i);
            if (p != null && p.test(player)) {
                return true;
            }
        }
        return false;
    }
}
