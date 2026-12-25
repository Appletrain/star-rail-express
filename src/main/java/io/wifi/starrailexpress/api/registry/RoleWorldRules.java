// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/** Rules affecting other players and world objects in addition to the acting role. */
public interface RoleWorldRules {
    static RoleWorldRules get() { return BuiltinRoleBootstrap.worldRules(); }

    default boolean blockContainer(AbstractContainerMenu menu, Player player) { return false; }
    default Boolean invisibleTo(Player entity, Player viewer) { return null; }
    default boolean invisible(Player player) { return false; }
    default boolean seeInvisible(Player viewer) { return false; }
    default boolean hideSteps(Player player) { return false; }
    default void consumed(Player player, ItemStack stack) {}
    default void playerTick(ServerPlayer player) {}
    default boolean interceptDeath(Player player) { return false; }
    default boolean blockAttack(ServerPlayer actor, Entity target) { return false; }
    default boolean swimming(Player player) { return false; }
    default boolean swapHands(Player player) { return false; }
    default boolean frozen(ServerPlayer player) { return false; }
    default void onFrozenMovePacket(ServerPlayer player, net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet) {}
    default boolean arrowHit(AbstractArrow arrow, EntityHitResult hit) { return false; }
    default void arrowLanded(AbstractArrow arrow, BlockHitResult hit) {}
    default boolean allowProjectileAmmo(Player player, ItemStack weaponStack, ItemStack ammoStack) { return true; }
    default ItemStack findAllowedProjectileAmmo(Player player, ItemStack weaponStack) { return ItemStack.EMPTY; }
    default boolean blockRestrictedWeaponUse(ServerPlayer player, ItemStack weaponStack) { return false; }
    default void checkBarriers(Projectile projectile) {}
    default void snowballHit(ServerPlayer player) {}
    default void saveFrame(Entity frame, CompoundTag tag) {}
    default void loadFrame(Entity frame, CompoundTag tag) {}
}
