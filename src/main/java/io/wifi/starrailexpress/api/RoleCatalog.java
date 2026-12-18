package io.wifi.starrailexpress.api;
import net.minecraft.server.level.ServerPlayer;
import java.util.Optional;

import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * SRE-native portion of the catalog bridge. Passing the role object preserves the identity
 * of live MODIFY overlays, including roles whose registry ID was replaced during a round.
 * Null overrides defer to the base implementation, an empty list deliberately replaces it.
 */
public interface RoleCatalog extends RoleCatalogBridgeSpi.RoleCatalogBridge {
    RoleCatalog VANILLA = new RoleCatalog() {
        @Override public Component displayName(SRERole role) {
            var bridge = RoleCatalogBridgeSpi.bridge();
            return bridge == null ? null : bridge.resolveDisplayName(role.identifier(), null).orElse(null);
        }
        @Override public Component description(SRERole role, Component base, boolean simple) {
            var bridge = RoleCatalogBridgeSpi.bridge();
            return bridge == null || simple ? base : bridge.resolveDescription(role.identifier()).orElse(base);
        }
        @Override public List<ItemStack> initialItems(SRERole role, Player player) {
            var bridge = RoleCatalogBridgeSpi.bridge();
            return bridge == null ? null : bridge.resolveInitialItems(role.identifier(),
                    player instanceof ServerPlayer serverPlayer ? serverPlayer : null);
        }
        @Override public ResourceLocation skin(SRERole role, Player player, boolean psycho, boolean slim) {
            var bridge = RoleCatalogBridgeSpi.bridge();
            return bridge == null ? null : bridge.resolveRoleSkinOverride(role.identifier(), player).orElse(null);
        }
    };

    static RoleCatalog active() {
        return RoleCatalogBridgeSpi.bridge() instanceof RoleCatalog catalog ? catalog : VANILLA;
    }

    @Override default Optional<Component> resolveDisplayName(ResourceLocation roleId, Player viewer) {
        var role = TMMRoles.getRole(canonicalizeRoleId(roleId));
        return role == null ? Optional.empty() : Optional.ofNullable(displayName(role));
    }
    @Override default Optional<Component> resolveDescription(ResourceLocation roleId) {
        return Optional.ofNullable(TMMRoles.getRole(canonicalizeRoleId(roleId))).map(SRERole::getDescription);
    }
    @Override default List<ItemStack> resolveInitialItems(ResourceLocation roleId, ServerPlayer player) {
        var role = TMMRoles.getRole(canonicalizeRoleId(roleId));
        return role == null ? null : initialItems(role, player);
    }
    @Override default Optional<ResourceLocation> resolveRoleSkinOverride(ResourceLocation roleId, Player target) {
        var role = TMMRoles.getRole(canonicalizeRoleId(roleId));
        return role == null ? Optional.empty() : Optional.ofNullable(skin(role, target, false, false));
    }

    default @Nullable Component displayName(SRERole role) { return null; }
    default Component description(SRERole role, Component base, boolean simple) { return base; }
    default boolean hasSimpleDescription(SRERole role) { return false; }
    default @Nullable List<ItemStack> initialItems(SRERole role, @Nullable Player player) { return null; }
    default @Nullable List<ShopEntry> shop(SRERole role) { return null; }
    default List<ShopEntry> resolvedShop(ResourceLocation role, List<ShopEntry> base) { return base; }
    default @Nullable ResourceLocation skin(SRERole role, Player player, boolean psycho, boolean slim) { return null; }
    default List<SRERole> visible(Collection<SRERole> roles) { return new ArrayList<>(roles); }
    default SRERole selected(SRERole role) { return role; }
    default List<SRERole> selectedRoles(List<SRERole> roles) { return roles; }
    default SRERole resolveOrOriginal(SRERole role) { return role; }
    default int vigilanteCount(int players, int vanilla) { return vanilla; }
}
