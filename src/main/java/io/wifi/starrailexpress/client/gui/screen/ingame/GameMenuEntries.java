// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.ingame;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.screen.BackpackScreen;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen;
import io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterViewScreen;
import io.wifi.starrailexpress.client.util.TaskInstinctManager;
import net.exmo.sre.record.client.MatchRecordsScreen;
import net.minecraft.ChatFormatting;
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
    public static final int menuButtonHeight = 20;
    public static final int menuButtonWidth = 100;
    public record MenuEntry(Component label, Button.OnPress action) {
    }
    public static ArrayList<MenuEntry> entries(Minecraft minecraft, Screen parent, Consumer<Boolean> toggleViewMenu) {
        ArrayList<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.introduction"), (btn) -> {
            var role = SREGameWorldComponent.KEY.get(minecraft.level).getRole(minecraft.player);
            RoleIntroScreenRegistry.openRoleInCurrentMode(minecraft, parent, role);
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.map_introduction"), (btn) -> {
            minecraft.setScreen(new MapIntroduceScreen(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.task_instinct_choices"), (btn)->{
            TaskInstinctManager.showTaskInstinctChoices(parent);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.role_guess"), (btn) -> {
            minecraft.setScreen(new GuessRoleScreen(parent));
            toggleViewMenu.accept(false);
        }));
        if (minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.mod_settings").withStyle(ChatFormatting.RED), (btn) -> {
                        minecraft.setScreen(new SettingMenuScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        } else {
            entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.mod_settings_client")
                            .withStyle(ChatFormatting.WHITE), (btn) -> {
                        minecraft.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        }
        if (minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.game_menu").withStyle(ChatFormatting.RED), (btn) -> {
                        minecraft.setScreen(new GameManagementScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        }
        return entries;
    }
    public static ArrayList<MenuEntry> entries_hub(Minecraft minecraft, Screen parent, Consumer<Boolean> toggleViewMenu) {
        ArrayList<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.introduction"), (btn) -> {
            var role = SREGameWorldComponent.KEY.get(minecraft.level).getRole(minecraft.player);
            RoleIntroScreenRegistry.openRoleInCurrentMode(minecraft, parent, role);
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.map_introduction"), (btn) -> {
            minecraft.setScreen(new MapIntroduceScreen(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.records"), (btn) -> {
            minecraft.setScreen(new MatchRecordsScreen(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.backpack"), (btn) -> {
            minecraft.setScreen(new BackpackScreen(parent));
            toggleViewMenu.accept(false);
        }));
        entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.task_instinct_choices"), (btn)->{
            TaskInstinctManager.showTaskInstinctChoices(parent);
        }));
        if (minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.mod_settings").withStyle(ChatFormatting.RED), (btn) -> {
                        minecraft.setScreen(new SettingMenuScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        } else {
            entries.add(new MenuEntry(Component.translatable("screen.limited_inventory.menu.mod_settings_client")
                            .withStyle(ChatFormatting.WHITE), (btn) -> {
                        minecraft.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        }
        if (minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.game_menu").withStyle(ChatFormatting.RED), (btn) -> {
                        minecraft.setScreen(new GameManagementScreen(parent));
                        toggleViewMenu.accept(false);
                    }));
        }
        if (minecraft.player.hasPermissions(2)) {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.roster").withStyle(ChatFormatting.RED), (btn) -> {
                        minecraft.setScreen(new RoleRosterEditScreen());
                        toggleViewMenu.accept(false);
                    }));
        }else {
            entries.add(new MenuEntry(
                    Component.translatable("screen.limited_inventory.menu.roster").withStyle(ChatFormatting.WHITE), (btn) -> {
                        minecraft.setScreen(new RoleRosterViewScreen());
                        toggleViewMenu.accept(false);
                    }));
        }
        return entries;
    }
    public static ArrayList<Button> register(int width, int height, Minecraft minecraft, Screen parent,
            Consumer<Boolean> toggleViewMenu) {
        ArrayList<Button> menuSelections = new ArrayList<>();
        int startY = height - menuButtonHeight;
        for (MenuEntry entry : entries(minecraft, parent, toggleViewMenu)) {
            startY -= menuButtonHeight;
            menuSelections.add(Button.builder(entry.label(), entry.action())
                    .bounds(width - menuButtonWidth, startY, menuButtonWidth, menuButtonHeight).build());
        }
        return menuSelections;
    }
}
