package io.wifi.starrailexpress.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** Server rules supplied by the game-mode host. Defaults preserve standalone SRE. */
public interface RoundRules {
    static RoundRules active() { return Binding.current; }
    static void install(RoundRules rules) {
        synchronized (Binding.class) {
            if (Binding.current != Binding.DEFAULT) throw new IllegalStateException("Round rules already installed");
            Binding.current = java.util.Objects.requireNonNull(rules);
        }
    }
    final class Binding {
        private static final RoundRules DEFAULT = new RoundRules() {};
        private static volatile RoundRules current = DEFAULT;
        private Binding() {}
    }
    default void filterModifiers(CompoundTag tag, ServerPlayer recipient) {}
    record ModifierRound(UUID serverId, long roundId, String dimension) {}
    /** Null in the lobby or without a host. SRE then scopes grants to the world's cleanup cycle. */
    default ModifierRound modifierRound(ServerLevel level) { return null; }
    default boolean allowNunchuck(Player target) { return true; }
    default boolean hideBody(UUID body) { return false; }
    default boolean knifeDurability(boolean fallback) { return fallback; }
    default void prepareKnife(ItemStack stack) {}
    default int blackoutCooldown(int fallback) { return fallback; }
    default int blackoutEffect(int remaining, int fallback) { return fallback; }
    default boolean allowIntro(ServerPlayer player) { return true; }
    default void sentIntro(ServerPlayer player) {}
    default int invisibilityRefreshTicks() { return 0; }
}
