// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.ItemStack;

/**
 * Resolve a typed handler once during pack decoding. Hot paths read the compiled
 * component directly. A missing component never allocates a player's state.
 */
public final class RoleInteractionHooks {
    private RoleInteractionHooks() {}

    public interface Interaction {
        default boolean attack(Player actor, Entity target) { return false; }
        default boolean serverAttack(ServerPlayer actor, Entity target) { return false; }
        default boolean blockPickup(Player player) { return false; }
        default void pickedUp(Player player, ItemEntity item) {}
        default InteractionResult useNote(Player actor, LivingEntity target, ItemStack stack) {
            return InteractionResult.PASS;
        }
        default boolean allowPlacement(Player player, ItemStack stack) { return false; }
        default void frameCreated(Entity frame) {}
        default void photoTaken(ServerPlayer player) {}
    }

    public interface ProjectileRule {
        default boolean arrowHit(ServerPlayer shooter, ServerPlayer victim, Arrow arrow) { return false; }
        default boolean canUsePoisonArrow() { return false; }
        default void spectralImpact(ServerPlayer shooter, SpectralArrow arrow, BlockPos pos) {}
        default void prepareEquipment(ServerPlayer player) {}
        default boolean grantLoyalty() { return false; }
        default boolean grantRiptide() { return false; }
    }

    private static final Interaction PASS = new Interaction() {};
    private static final ProjectileRule DEFAULT = new ProjectileRule() {};
    private static DataComponentType<Interaction> interaction;
    private static DataComponentType<ProjectileRule> projectile;

    static void bootstrap(RoleBootstrap.Context context, Map<ResourceLocation, Interaction> interactions,
                          Map<ResourceLocation, ProjectileRule> projectiles) {
        interaction = context.registerComponentType(SreRoleRegistries.id("interaction_handler"), type(interactions));
        projectile = context.registerComponentType(SreRoleRegistries.id("projectile_modifier"), type(projectiles));
    }

    private static <T> DataComponentType<T> type(Map<ResourceLocation, T> supplied) {
        return DataComponentType.<T>builder().persistent(handlerCodec(supplied)).build();
    }

    static <T> Codec<T> handlerCodec(Map<ResourceLocation, T> supplied) {
        Map<ResourceLocation, T> handlers = Map.copyOf(supplied);
        Map<T, ResourceLocation> ids = new IdentityHashMap<>();
        handlers.forEach((id, handler) -> {
            if (ids.put(handler, id) != null) throw new IllegalArgumentException("Duplicate handler " + id);
        });
        return ResourceLocation.CODEC.fieldOf("handler").codec().flatXmap(id -> {
            T handler = handlers.get(id);
            return handler == null ? DataResult.error(() -> "Unknown role handler " + id) : DataResult.success(handler);
        }, handler -> {
            ResourceLocation id = ids.get(handler);
            return id == null ? DataResult.error(() -> "Unregistered role handler") : DataResult.success(id);
        });
    }

    static DataComponentMap components(Player player) {
        if (player == null) return DataComponentMap.EMPTY;
        var game = SREGameWorldComponent.KEY.getNullable(player.level());
        var role = game == null ? null : game.getRole(player);
        return role == null ? DataComponentMap.EMPTY : RolePacks.components(role.identifier());
    }

    public static Interaction of(Player player) {
        return interaction == null ? PASS : components(player).getOrDefault(interaction, PASS);
    }

    public static ProjectileRule projectile(Player player) {
        return projectile == null ? DEFAULT : components(player).getOrDefault(projectile, DEFAULT);
    }

    public static boolean privateAudio(Player player) {
        var rule = components(player).get(RoleComponents.AUDIO);
        return rule != null && rule.audibleToGhostsOnly();
    }
}
