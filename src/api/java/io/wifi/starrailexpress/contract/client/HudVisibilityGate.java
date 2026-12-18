package io.wifi.starrailexpress.contract.client;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/** Suppression is additive. Entries read live client state, never a cached world. */
public final class HudVisibilityGate {
    public enum Layer {
        HOTBAR, CROSSHAIR, EFFECTS, SKILLS, INFO_LINES, TIMER, COINS, MOOD, MINIGAME, CHAT,
        LOBBY, WELCOME, FADE, INTRO_CAMERA, AMBIENCE, INSTINCT, LOW_SANITY
    }

    private static final CopyOnWriteArrayList<Predicate<Layer>> RULES = new CopyOnWriteArrayList<>();

    private HudVisibilityGate() {}

    public static void register(Predicate<Layer> suppressor) {
        RULES.addIfAbsent(Objects.requireNonNull(suppressor));
    }

    public static boolean suppressed(Layer layer) {
        for (var rule : RULES) {
            if (rule.test(layer)) return true;
        }
        return false;
    }
}
