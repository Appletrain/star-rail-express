package io.wifi.starrailexpress.contract.client;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.BiConsumer;

/** First matching override wins. The host supplies the shared activation gate and playback interval. */
public final class PsychoAmbience {
    private static final Map<SoundEvent, Predicate<Player>> OVERRIDES = new LinkedHashMap<>();
    private PsychoAmbience() {}

    public static void register(SoundEvent sound, Predicate<Player> active) {
        OVERRIDES.put(sound, active);
    }

    private static SoundEvent select(Player player, SoundEvent fallback) {
        for (var entry : OVERRIDES.entrySet()) if (entry.getValue().test(player)) return entry.getKey();
        return fallback;
    }

    public static void install(SoundEvent fallback, Predicate<Player> active,
                               BiConsumer<SoundEvent, Predicate<Player>> add) {
        add.accept(fallback, player -> active.test(player) && select(player, fallback) == fallback);
        for (var sound : OVERRIDES.keySet()) {
            add.accept(sound, player -> active.test(player) && select(player, fallback) == sound);
        }
    }
}
