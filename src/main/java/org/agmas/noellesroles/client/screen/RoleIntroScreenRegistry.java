// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.jetbrains.annotations.Nullable;

/**
 * Pluggable client entry registry for the Role Introduction / Archive screen.
 *
 * <p>The legacy upstream {@code RoleIntroduceScreen} UI has been removed from
 * {@code starrailexpress}; downstream core/UI mods (such as {@code habitrain_core})
 * register their replacement screen provider here during client initialization.</p>
 */
@Environment(EnvType.CLIENT)
public final class RoleIntroScreenRegistry {

    /**
     * Immutable launch context passed to the registered screen provider.
     */
    public record Request(
            @Nullable Screen parent,
            @Nullable Player player,
            @Nullable SRERole initialRole,
            @Nullable SREModifier initialModifier,
            boolean preferCurrentMode) {
    }

    @FunctionalInterface
    public interface Provider {
        @Nullable Screen create(Request request);
    }

    private static volatile @Nullable Provider provider;
    private static volatile boolean suppressDefaultInventoryIntroOverlay;

    private RoleIntroScreenRegistry() {
    }

    /**
     * Suppresses or restores the legacy {@code LimitedInventoryScreen} black-box role/modifier intro overlay
     * when a downstream UI mod renders an integrated crew docket instead.
     */
    public static void setSuppressDefaultInventoryIntroOverlay(boolean suppress) {
        suppressDefaultInventoryIntroOverlay = suppress;
    }

    public static boolean isDefaultInventoryIntroOverlaySuppressed() {
        return suppressDefaultInventoryIntroOverlay;
    }

    /** Registers or clears the active Role Introduction screen provider. */
    public static void register(@Nullable Provider next) {
        provider = next;
    }

    /** Returns {@code true} if a downstream provider has registered a screen implementation. */
    public static boolean isRegistered() {
        return provider != null;
    }

    /** Creates the replacement screen for the given request, or {@code null} if unregistered. */
    public static @Nullable Screen create(Request request) {
        Provider active = provider;
        if (active == null || request == null) {
            return null;
        }
        return active.create(request);
    }

    public static boolean open(@Nullable Minecraft mc, @Nullable Screen parent) {
        return open(mc, new Request(parent, null, null, null, false));
    }

    public static boolean openRole(@Nullable Minecraft mc, @Nullable Screen parent, @Nullable SRERole role) {
        Player player = mc != null ? mc.player : null;
        return open(mc, new Request(parent, player, role, null, false));
    }

    public static boolean openRoleInCurrentMode(@Nullable Minecraft mc, @Nullable Screen parent, @Nullable SRERole role) {
        Player player = mc != null ? mc.player : null;
        return open(mc, new Request(parent, player, role, null, role != null));
    }

    public static boolean openModifier(@Nullable Minecraft mc, @Nullable Screen parent, @Nullable SREModifier modifier) {
        Player player = mc != null ? mc.player : null;
        return open(mc, new Request(parent, player, null, modifier, false));
    }

    public static boolean openForPlayer(@Nullable Minecraft mc, @Nullable Player player) {
        SRERole role = resolvePlayerRole(player);
        return open(mc, new Request(null, player, role, null, role != null));
    }

    public static boolean openForPlayer(@Nullable Minecraft mc, @Nullable Player player, @Nullable SRERole role) {
        return open(mc, new Request(null, player, role, null, true));
    }

    public static boolean open(@Nullable Minecraft mc, Request request) {
        if (mc == null) {
            return false;
        }
        Screen screen = create(request);
        if (screen == null) {
            return false;
        }
        mc.setScreen(screen);
        return true;
    }

    private static @Nullable SRERole resolvePlayerRole(@Nullable Player player) {
        if (player == null || SREClient.gameComponent == null) {
            return null;
        }
        return SREClient.gameComponent.getRole(player);
    }
}
