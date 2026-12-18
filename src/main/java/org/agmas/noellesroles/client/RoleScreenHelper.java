// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import java.awt.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
@Environment(EnvType.CLIENT)
public class RoleScreenHelper<T> {
    @FunctionalInterface public interface ExtraHint {
        void draw(BiConsumer<GuiGraphics, Point> drawer, GuiGraphics context, Point point,
                  PlayerPaginationHelper.ScreenWithChildren screen);
    }
    private static ExtraHint hint = (drawer, graphics, point, screen) -> drawer.accept(graphics, point);
    public static void installHint(ExtraHint handler) { hint = java.util.Objects.requireNonNull(handler); }
    private final LocalPlayer player;
    private final PlayerPaginationHelper<T> paginationHelper;
    private final SRERole role;
    private final BiConsumer<GuiGraphics, Point> extraDrawer;
    private final Supplier<List<T>> entriesSupplier;
    public RoleScreenHelper(LocalPlayer player, SRERole role, PlayerPaginationHelper.PlayerWidgetCreator<T> widgetCreator,
                            PlayerPaginationHelper.PaginationTextProvider textProvider,
                            BiConsumer<GuiGraphics, Point> extraDrawer, Supplier<List<T>> entriesSupplier) {
        this.player = player;
        this.role = role;
        this.paginationHelper = new PlayerPaginationHelper<>(widgetCreator, textProvider);
        this.extraDrawer = extraDrawer;
        this.entriesSupplier = entriesSupplier;
    }
    public boolean isRoleActive() {
        if (player == null || player.level() == null) {
            return false;
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(player.level());
        return gameWorldComponent != null && gameWorldComponent.isRole(player, role);
    }
    public void onRender(GuiGraphics context, PlayerPaginationHelper.ScreenWithChildren screen) {
        if (!isRoleActive()) { return; }
        Screen screenAsScreen = (Screen) screen;
        int y = (screenAsScreen.height - 32) / 2;
        int x = screenAsScreen.width / 2;
        if (extraDrawer != null) { hint.draw(extraDrawer, context, new Point(x, y), screen); }
        paginationHelper.drawPagination(context, screenAsScreen, y);
    }
    public void onInit(PlayerPaginationHelper.ScreenWithChildren screen) {
        if (!isRoleActive()) { return; }
        paginationHelper.clearManagedWidgets(screen);
        List<T> entries = entriesSupplier != null ? entriesSupplier.get() : List.of();
        if (entries != null && !entries.isEmpty()) {
            List<T> filtered = new java.util.ArrayList<>(entries.size());
            for (T entry : entries) {
                if (!isBlockedEntry(entry)) {
                    filtered.add(entry);
                }
            }
            entries = filtered;
        }
        paginationHelper.setPlayerEntries(entries != null ? entries : List.of());
        paginationHelper.addPageWidgets((Screen) screen);
    }
    private static boolean isBlockedEntry(Object entry) {
        if (entry == null) {
            return false;
        }
        if (entry instanceof net.minecraft.world.entity.player.Player p) {
            return io.wifi.starrailexpress.api.TargetSelectionFilter.isClientUuidBlocked(p.getUUID());
        }
        if (entry instanceof java.util.UUID uuid) {
            return io.wifi.starrailexpress.api.TargetSelectionFilter.isClientUuidBlocked(uuid);
        }
        if (entry instanceof net.minecraft.client.multiplayer.PlayerInfo info) {
            return io.wifi.starrailexpress.api.TargetSelectionFilter.isClientUuidBlocked(info.getProfile().getId());
        }
        if (entry instanceof SRERole role) {
            return io.wifi.starrailexpress.api.TargetSelectionFilter.isRoleProtected(role.identifier());
        }
        return false;
    }
    public PlayerPaginationHelper<T> getPaginationHelper() { return paginationHelper; }
}
