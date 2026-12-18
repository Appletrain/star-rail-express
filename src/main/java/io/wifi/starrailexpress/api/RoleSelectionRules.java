package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.game.utils.RoleInstance;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Adjust the final assignment after companions and civilian padding, before dealing roles. */
public final class RoleSelectionRules {
    private RoleSelectionRules() {}
    private static final List<Consumer<List<RoleInstance>>> RULES = new CopyOnWriteArrayList<>();

    public static void register(Consumer<List<RoleInstance>> rule) { RULES.add(rule); }
    public static void adjust(List<RoleInstance> roles) {
        for (var rule : RULES) rule.accept(roles);
    }
}
