// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.ingame;

import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.screen.BackpackScreen;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterViewScreen;
import io.wifi.starrailexpress.client.util.TaskInstinctManager;
import net.exmo.sre.record.client.MatchRecordsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import org.agmas.noellesroles.client.screen.GuessRoleScreen;
import org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry;

import java.util.ArrayList;
import java.util.function.Consumer;

public class GameMenuEntries {
    @FunctionalInterface
    public interface MenuAdapter {
        void populate(Minecraft client, Screen parent, Consumer<Boolean> toggle, ArrayList<MenuEntry> entries, boolean lobby);
    }

    private static final java.util.List<MenuAdapter> ADAPTERS = new ArrayList<>();

    public static void registerAdapter(MenuAdapter adapter) {
        ADAPTERS.add(java.util.Objects.requireNonNull(adapter));
    }

    public static final int menuButtonHeight = 19;
    public static final int menuButtonWidth = 108;
    public static final int MENU_EDGE_MARGIN = 4;
    public static final int MENU_ROW_GAP = 2;

    public record MenuEntry(Component label, Button.OnPress action) {
    }

    public static Button createQuickMenuToggleButton(int width, int height, Button.OnPress onPress) {
        int x = Math.max(MENU_EDGE_MARGIN, width - menuButtonWidth - MENU_EDGE_MARGIN);
        int y = Math.max(MENU_EDGE_MARGIN, height - menuButtonHeight - MENU_EDGE_MARGIN);
        return new SleeperButton(
                x, y, menuButtonWidth, menuButtonHeight,
                Component.translatable("screen.limited_inventory.button.menu"),
                true,
                onPress
        );
    }

    public static ArrayList<MenuEntry> entries(Minecraft minecraft, Screen parent, Consumer<Boolean> toggleViewMenu) {
        ArrayList<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.introduction"), btn -> {
            var role = (minecraft.level != null && minecraft.player != null)
                    ? SREGameWorldComponent.KEY.get(minecraft.level).getRole(minecraft.player)
                    : null;
            if (!RoleIntroScreenRegistry.openRoleInCurrentMode(minecraft, parent, role)) {
                RoleIntroScreenRegistry.open(minecraft, parent);
            }
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.map_introduction"), btn -> {
            minecraft.setScreen(new MapIntroduceScreen(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.task_instinct_choices"), btn ->
                TaskInstinctManager.showTaskInstinctChoices(parent)));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.role_guess"), btn -> {
            minecraft.setScreen(new GuessRoleScreen(parent));
            toggleViewMenu.accept(false);
        }));
        if (minecraft.player != null && minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.mod_settings"), btn -> {
                        minecraft.setScreen(new SettingMenuScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.game_menu"), btn -> {
                        minecraft.setScreen(new GameManagementScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        } else {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.mod_settings_client"), btn -> {
                        minecraft.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        }
        for (var adapter : ADAPTERS) adapter.populate(minecraft, parent, toggleViewMenu, entries, false);
        return entries;
    }

    public static ArrayList<MenuEntry> entries_hub(Minecraft minecraft, Screen parent, Consumer<Boolean> toggleViewMenu) {
        ArrayList<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.introduction"), btn -> {
            var role = (minecraft.level != null && minecraft.player != null)
                    ? SREGameWorldComponent.KEY.get(minecraft.level).getRole(minecraft.player)
                    : null;
            if (!RoleIntroScreenRegistry.openRoleInCurrentMode(minecraft, parent, role)) {
                RoleIntroScreenRegistry.open(minecraft, parent);
            }
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.map_introduction"), btn -> {
            minecraft.setScreen(new MapIntroduceScreen(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.records"), btn -> {
            minecraft.setScreen(MatchRecordsScreen.open(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.backpack"), btn -> {
            minecraft.setScreen(BackpackScreen.open(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.task_instinct_choices"), btn ->
                TaskInstinctManager.showTaskInstinctChoices(parent)));
        if (minecraft.player != null && minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.mod_settings"), btn -> {
                        minecraft.setScreen(new SettingMenuScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.game_menu"), btn -> {
                        minecraft.setScreen(new GameManagementScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.roster"), btn -> {
                        minecraft.setScreen(new RoleRosterEditScreen());
                        toggleViewMenu.accept(false);
                    }));
        } else {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.mod_settings_client"), btn -> {
                        minecraft.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.roster"), btn -> {
                        minecraft.setScreen(new RoleRosterViewScreen());
                        toggleViewMenu.accept(false);
                    }));
        }
        for (var adapter : ADAPTERS) adapter.populate(minecraft, parent, toggleViewMenu, entries, true);
        return entries;
    }

    public static ArrayList<Button> register(
            int width, int height, Minecraft minecraft, Screen parent, Consumer<Boolean> toggleViewMenu) {
        ArrayList<Button> menuSelections = new ArrayList<>();
        int x = Math.max(MENU_EDGE_MARGIN, width - menuButtonWidth - MENU_EDGE_MARGIN);
        int cursorY = height - menuButtonHeight - MENU_EDGE_MARGIN;
        for (MenuEntry entry : entries(minecraft, parent, toggleViewMenu)) {
            cursorY -= (menuButtonHeight + MENU_ROW_GAP);
            menuSelections.add(new SleeperButton(
                    x, Math.max(MENU_EDGE_MARGIN, cursorY),
                    menuButtonWidth, menuButtonHeight,
                    entry.label(), false, entry.action()));
        }
        return menuSelections;
    }
}
