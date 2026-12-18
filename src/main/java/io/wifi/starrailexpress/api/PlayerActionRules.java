package io.wifi.starrailexpress.api;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Server input after packet handoff. Observers can opt out before expensive interaction dispatch. */
public final class PlayerActionRules {
    private PlayerActionRules() {}
    public interface Observer {
        default boolean active(ServerPlayer player) { return true; }
        default void release(ServerPlayer player) {}
        default void releaseCharged(ServerPlayer player) {}
        default void swing(ServerPlayer player, InteractionHand hand) {}
        default void select(ServerPlayer player, int slot) {}
        default void interact(ServerPlayer player, InteractionHand hand) {}
    }
    public interface Attack { boolean handle(ServerPlayer player, Entity target); }
    private static final List<java.util.function.Predicate<DamageSource>> ITEM_GUARDS = new CopyOnWriteArrayList<>();
    public static void protectItems(java.util.function.Predicate<DamageSource> guard) { ITEM_GUARDS.add(guard); }
    public static boolean protectsItem(DamageSource source) {
        for (var guard : ITEM_GUARDS) if (guard.test(source)) return true;
        return false;
    }
    public interface Damage { float apply(Player player, DamageSource source, float amount); }
    public interface Friction { float apply(Player player, float value); }
    private static final List<Observer> OBSERVERS = new CopyOnWriteArrayList<>();
    private static final List<Attack> ATTACKS = new CopyOnWriteArrayList<>();
    private static final List<Damage> DAMAGE = new CopyOnWriteArrayList<>();
    private static final List<Friction> FRICTION = new CopyOnWriteArrayList<>();
    public static void observe(Observer observer) { OBSERVERS.add(observer); }
    public static void registerAttack(Attack attack) { ATTACKS.add(attack); }
    public static void registerDamage(Damage damage) { DAMAGE.add(damage); }
    public static void registerFriction(Friction friction) { FRICTION.add(friction); }
    public static void notify(ServerPlayer player, java.util.function.Consumer<Observer> action) {
        for (var observer : OBSERVERS) if (observer.active(player)) action.accept(observer);
    }
    public static void interact(ServerPlayer actor, ServerboundInteractPacket packet) {
        PlayerActionRules.notify(actor, observer -> packet.dispatch(new ServerboundInteractPacket.Handler() {
            @Override public void onInteraction(InteractionHand hand) { observer.interact(actor, hand); }
            @Override public void onInteraction(InteractionHand hand, Vec3 pos) { observer.interact(actor, hand); }
            @Override public void onAttack() {}
        }));
    }
    public static boolean attack(ServerPlayer player, Entity target) {
        for (var rule : ATTACKS) if (rule.handle(player, target)) return true;
        return false;
    }
    public static float damage(Player player, DamageSource source, float amount) {
        for (var rule : DAMAGE) amount = rule.apply(player, source, amount);
        return amount;
    }
    public static float friction(Player player, float value) {
        for (var rule : FRICTION) value = rule.apply(player, value);
        return value;
    }
}
