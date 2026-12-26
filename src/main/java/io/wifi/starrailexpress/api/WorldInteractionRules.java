// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;

import java.util.function.BiConsumer;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Server and common rules. Register once at startup. Query scopes must be thread-local. */
public final class WorldInteractionRules {
    /**
     * Tag marking role-summoned entities (such as mounts or party chicks) that must survive
     * dedicated-server {@code spawn-animals=false} discarding and map wildcard entity clears.
     */
    public static final String PROTECTED_ROLE_ENTITY_TAG = "sre.protected_role_entity";

    private WorldInteractionRules() {}

    public static void protectRoleEntity(Entity entity) {
        if (entity != null) entity.addTag(PROTECTED_ROLE_ENTITY_TAG);
    }

    public static boolean isProtectedRoleEntity(Entity entity) {
        return entity != null && entity.getTags().contains(PROTECTED_ROLE_ENTITY_TAG);
    }

    private static Predicate<Entity> untargetable = entity -> false;
    private static BiPredicate<Entity, ServerPlayer> hiddenMarker = (entity, viewer) -> false;
    private static BiPredicate<ServerPlayer, DamageSource> externalDeath = (player, source) -> false;
    private static final List<BiPredicate<Entity, Player>> hiddenDrops = new ArrayList<>();
    private static final List<QueryFilter> filters = new ArrayList<>();
    private record QueryFilter(BooleanSupplier active, Predicate<Entity> allowed) {}

    public static void registerQueryFilter(BooleanSupplier active, Predicate<Entity> allowed) {
        filters.add(new QueryFilter(active, allowed));
    }
    /** Avoid copying the vanilla list unless the active scope actually excludes a player. */
    public static <T extends Entity> List<T> filterPlayers(List<T> original) {
        if (original == null || original.isEmpty()) return original;
        List<T> result = original;
        for (var filter : filters) {
            if (!filter.active.getAsBoolean()) continue;
            ArrayList<T> kept = null;
            int index = 0;
            for (T target : result) {
                if (target instanceof Player && !filter.allowed.test(target)) {
                    if (kept == null) kept = new ArrayList<>(result.subList(0, index));
                } else if (kept != null) kept.add(target);
                index++;
            }
            if (kept != null) result = kept;
        }
        return result;
    }
    public static void registerUntargetable(Predicate<Entity> rule) { untargetable = untargetable.or(rule); }
    public static boolean untargetable(Entity entity) { return untargetable.test(entity); }
    public static void registerHiddenMarker(BiPredicate<Entity, ServerPlayer> rule) { hiddenMarker = hiddenMarker.or(rule); }
    public static boolean hideMarker(Entity entity, ServerPlayer viewer) { return hiddenMarker.test(entity, viewer); }
    public static void registerDropVisibility(BiPredicate<Entity, Player> rule) { hiddenDrops.add(rule); }
    public static boolean hideDrop(Entity entity, Player viewer) {
        for (var rule : hiddenDrops) if (rule.test(entity, viewer)) return true;
        return false;
    }
    public static void registerExternalDeath(BiPredicate<ServerPlayer, DamageSource> handler) {
        externalDeath = externalDeath.or(handler);
    }
    public static boolean handleExternalDeath(ServerPlayer player, DamageSource source) {
        return externalDeath.test(player, source);
    }

    private static volatile Predicate<java.util.UUID> microphoneMute = id -> false;

    /**
     * Register once at startup. Runs on the voice thread after private-channel routing,
     * alongside VOICE_SILENCE. Read thread-safe state only. A false result never unmutes
     * another provider's restriction.
     */
    public static void registerMicrophoneMute(Predicate<java.util.UUID> rule) {
        microphoneMute = microphoneMute.or(rule);
    }

    public static boolean isMicrophoneMuted(java.util.UUID sender) {
        return microphoneMute.test(sender);
    }

    private static final List<java.util.function.BiFunction<ServerPlayer, ServerPlayer, Boolean>> voiceRules = new ArrayList<>();
    private static final List<java.util.function.Function<ServerPlayer, java.util.UUID>> privateChannels = new ArrayList<>();
    /** A null verdict allows other providers and normal voice routing to decide. */
    public static void registerPrivateVoice(java.util.function.Function<ServerPlayer, java.util.UUID> partner,
            java.util.function.BiFunction<ServerPlayer, ServerPlayer, Boolean> block) {
        privateChannels.add(partner);
        voiceRules.add(block);
    }
    public static Boolean blockVoice(ServerPlayer sender, ServerPlayer receiver) {
        for (var rule : voiceRules) {
            var result = rule.apply(sender, receiver);
            if (result != null) return result;
        }
        return null;
    }
    public static java.util.UUID voicePartner(ServerPlayer sender) {
        for (var channel : privateChannels) {
            var id = channel.apply(sender);
            if (id != null) return id;
        }
        return null;
    }

    private static BiConsumer<ServerPlayer, ItemStack> eating = (player, stack) -> {};
    private static Predicate<java.util.UUID> optOut = id -> false;
    private static final List<java.util.function.BiFunction<Player, Float, Float>> speeds = new ArrayList<>();
    private static final List<java.util.function.Function<Entity, Player>> proxies = new ArrayList<>();

    public static void registerEating(BiConsumer<ServerPlayer, ItemStack> handler) { eating = eating.andThen(handler); }
    public static void onEat(ServerPlayer player, ItemStack stack) { eating.accept(player, stack); }
    public static void registerDeathChannelOptOut(Predicate<java.util.UUID> rule) { optOut = optOut.or(rule); }
    public static boolean skipDeathChannel(java.util.UUID id) { return optOut.test(id); }
    public static void registerSpeed(java.util.function.BiFunction<Player, Float, Float> rule) { speeds.add(rule); }
    public static float movementSpeed(Player player, float speed) {
        for (var rule : speeds) speed = rule.apply(player, speed);
        return speed;
    }
    public static void registerBlastOwner(java.util.function.Function<Entity, Player> rule) { proxies.add(rule); }
    public static Player blastOwner(Entity body, Player fallback) {
        for (var rule : proxies) {
            var owner = rule.apply(body);
            if (owner != null) return owner;
        }
        return fallback;
    }

    /** Notify only after a validated action has committed its actual cooldown. */
    private static BiConsumer<ServerPlayer, ItemStack> knifeUsed = (actor, stack) -> {};
    public static void registerKnifeUse(BiConsumer<ServerPlayer, ItemStack> handler) { knifeUsed = knifeUsed.andThen(handler); }
    public static void knifeUsed(ServerPlayer actor, ItemStack stack) { knifeUsed.accept(actor, stack); }
}
