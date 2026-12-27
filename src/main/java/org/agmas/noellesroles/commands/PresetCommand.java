// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.commands;
import io.wifi.starrailexpress.content.command.SharedCommands;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.presets.Preset;
import java.util.List;
import java.util.Map;
public class PresetCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            var presetCommand = Commands.literal("noellesroles").requires(source -> source.hasPermission(2))
                    .then(Commands.literal("preset").then(registerApplySubcommand()).then(registerListSubcommand())
                            .then(registerCreateSubcommand()).then(registerDeleteSubcommand()).then(registerSaveSubcommand()));
            SharedCommands.register(dispatcher, presetCommand);
        });
    }
    private static ArgumentBuilder<CommandSourceStack, ?> registerApplySubcommand() {
        return Commands.literal("apply").then(Commands.argument("name", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            for (String name : Preset.PresetManager.getAllPresetNames()) { builder.suggest(name); }
                            return builder.buildFuture();
                        }).executes(context -> {
                            String presetName = StringArgumentType.getString(context, "name");
                            return applyPreset(context, presetName);
                        }));
    }
    private static ArgumentBuilder<CommandSourceStack, ?> registerListSubcommand() {
        return Commands.literal("list").executes(context -> {
                    return listPresets(context);
                });
    }
    private static ArgumentBuilder<CommandSourceStack, ?> registerCreateSubcommand() {
        return Commands.literal("create").then(Commands.argument("name", StringArgumentType.string())
                        .then(Commands.argument("description", StringArgumentType.greedyString()).executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    String description = StringArgumentType.getString(context, "description");
                                    return createPreset(context, name, description);
                                })));
    }
    private static ArgumentBuilder<CommandSourceStack, ?> registerDeleteSubcommand() {
        return Commands.literal("delete").then(Commands.argument("name", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            for (String name : Preset.PresetManager.getAllPresetNames()) {
                                if (!Preset.PresetManager.isDefaultPreset(name)) { builder.suggest(name); }
                            }
                            return builder.buildFuture();
                        }).executes(context -> {
                            String name = StringArgumentType.getString(context, "name");
                            return deletePreset(context, name);
                        }));
    }
    private static ArgumentBuilder<CommandSourceStack, ?> registerSaveSubcommand() {
        return Commands.literal("save").then(Commands.argument("name", StringArgumentType.string())
                        .then(Commands.argument("description", StringArgumentType.greedyString()).executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    String description = StringArgumentType.getString(context, "description");
                                    return savePreset(context, name, description);
                                })));
    }
    private static int applyPreset(CommandContext<CommandSourceStack> context, String presetName) {
        Preset preset = Preset.PresetManager.getPreset(presetName);
        if (preset == null) {
            context.getSource().sendFailure(Component.literal("预设 '" + presetName + "' 不存在"));
            return 0;
        }
        Preset.RoleSettings roleSettings = preset.getRoles();
        Preset.ModifierSettings modifierSettings = preset.getModifiers();
        int rolesApplied = applyRoles(roleSettings);
        int modifiersApplied = applyModifiers(modifierSettings);
        context.getSource().sendSuccess(() -> Component.literal("成功应用预设: " + presetName), true);
        context.getSource().sendSuccess(() -> Component.literal("  - 启用了 " + rolesApplied + " 个职业"), false);
        context.getSource().sendSuccess(() -> Component.literal("  - 禁用了 " + roleSettings.getDisabled().size() + " 个职业"), false);
        context.getSource().sendSuccess(() -> Component.literal("  - 启用了 " + modifiersApplied + " 个修饰符"), false);
        context.getSource().sendSuccess(() -> Component.literal("  - 禁用了 " + modifierSettings.getDisabled().size() + " 个修饰符"), false);
        if (preset.getDescription() != null && !preset.getDescription().isEmpty()) {
            context.getSource().sendSuccess(() -> Component.literal("  描述: " + preset.getDescription()), false);
        }
        return 1;
    }
    public static boolean applyPresetByName(String presetName) {
        Preset preset = Preset.PresetManager.getPreset(presetName);
        if (preset == null) { return false; }
        applyRoles(preset.getRoles());
        applyModifiers(preset.getModifiers());
        return true;
    }
    private static int applyRoles(Preset.RoleSettings roleSettings) {
        int applied = 0;
        List<String> enabled = roleSettings.getEnabled();
        List<String> disabled = roleSettings.getDisabled();
        org.agmas.harpymodloader.config.HarpyModLoaderConfig config =
            org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.instance();
        config.getDisabled().clear();
        for (String roleId : disabled) {
            config.getDisabled().add(roleId);
            applied++;
        }
        for (String roleId : enabled) {
            if (config.getDisabled().contains(roleId)) { config.getDisabled().remove(roleId); }
            applied++;
        }
        org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
        return applied;
    }
    private static int applyModifiers(Preset.ModifierSettings modifierSettings) {
        int applied = 0;
        List<String> enabled = modifierSettings.getEnabled();
        List<String> disabled = modifierSettings.getDisabled();
        org.agmas.harpymodloader.config.HarpyModLoaderConfig config =
            org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.instance();
        config.disabledModifiers.clear();
        for (String modifierId : disabled) {
            config.disabledModifiers.add(modifierId);
            applied++;
        }
        for (String modifierId : enabled) {
            if (config.disabledModifiers.contains(modifierId)) { config.disabledModifiers.remove(modifierId); }
            applied++;
        }
        org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
        return applied;
    }
    private static int listPresets(CommandContext<CommandSourceStack> context) {
        Map<String, String> descriptions = Preset.PresetManager.getAllPresetDescriptions();
        if (descriptions.isEmpty()) {
            context.getSource().sendFailure(Component.literal("没有可用的预设"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("可用的预设:"), false);
        for (Map.Entry<String, String> entry : descriptions.entrySet()) {
            final String key = entry.getKey();
            final String value = entry.getValue();
            String line = "  " + key;
            if (value != null && !value.isEmpty()) { line += " - " + value; }
            final String finalLine = line;
            context.getSource().sendSuccess(() -> Component.literal(finalLine), false);
        }
        return 1;
    }
    private static int createPreset(CommandContext<CommandSourceStack> context, String name, String description) {
        if (Preset.PresetManager.isDefaultPreset(name)) {
            context.getSource().sendFailure(Component.literal("不能覆盖默认预设 '" + name + "'"));
            return 0;
        }
        Preset preset = new Preset(description);
        Preset.PresetManager.addCustomPreset(name, preset);
        context.getSource().sendSuccess(() -> Component.literal("成功创建自定义预设: " + name), true);
        context.getSource().sendSuccess(() -> Component.literal("  描述: " + description), false);
        context.getSource().sendSuccess(() -> Component.literal("  提示: 使用 /noellesroles preset apply " + name + " 应用此预设"), false);
        return 1;
    }
    private static int deletePreset(CommandContext<CommandSourceStack> context, String name) {
        if (Preset.PresetManager.isDefaultPreset(name)) {
            context.getSource().sendFailure(Component.literal("不能删除默认预设 '" + name + "'"));
            return 0;
        }
        if (Preset.PresetManager.getPreset(name) == null) {
            context.getSource().sendFailure(Component.literal("预设 '" + name + "' 不存在"));
            return 0;
        }
        Preset.PresetManager.removeCustomPreset(name);
        context.getSource().sendSuccess(() -> Component.literal("成功删除自定义预设: " + name), true);
        return 1;
    }
    private static int savePreset(CommandContext<CommandSourceStack> context, String name, String description) {
        if (Preset.PresetManager.isDefaultPreset(name)) {
            context.getSource().sendFailure(Component.literal("不能覆盖默认预设 '" + name + "'"));
            return 0;
        }
        org.agmas.harpymodloader.config.HarpyModLoaderConfig config =
            org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.instance();
        Preset.RoleSettings roleSettings = new Preset.RoleSettings();
        java.util.List<String> enabledRoles = new java.util.ArrayList<>();
        java.util.List<String> disabledRoles = new java.util.ArrayList<>();
        for (Object roleObj : io.wifi.starrailexpress.api.TMMRoles.ROLES.values()) {
            try {
                java.lang.reflect.Method identifierMethod = roleObj.getClass().getMethod("identifier");
                Object identifierObj = identifierMethod.invoke(roleObj);
                String roleId = identifierObj.toString();
                if (config.getDisabled().contains(roleId)) {
                    disabledRoles.add(roleId);
                } else { enabledRoles.add(roleId); }
            } catch (Exception e) { e.printStackTrace(); }
        }
        roleSettings.setEnabled(enabledRoles);
        roleSettings.setDisabled(disabledRoles);
        Preset.ModifierSettings modifierSettings = new Preset.ModifierSettings();
        java.util.List<String> enabledModifiers = new java.util.ArrayList<>();
        java.util.List<String> disabledModifiers = new java.util.ArrayList<>();
        for (Object modifierObj : org.agmas.harpymodloader.modifiers.HMLModifiers.MODIFIERS) {
            try {
                java.lang.reflect.Method identifierMethod = modifierObj.getClass().getMethod("identifier");
                Object identifierObj = identifierMethod.invoke(modifierObj);
                String modifierId = identifierObj.toString();
                if (config.disabledModifiers.contains(modifierId)) {
                    disabledModifiers.add(modifierId);
                } else { enabledModifiers.add(modifierId); }
            } catch (Exception e) { e.printStackTrace(); }
        }
        modifierSettings.setEnabled(enabledModifiers);
        modifierSettings.setDisabled(disabledModifiers);
        Preset preset = new Preset(description);
        preset.setRoles(roleSettings);
        preset.setModifiers(modifierSettings);
        Preset.PresetManager.addCustomPreset(name, preset);
        context.getSource().sendSuccess(() -> Component.literal("成功保存当前状态为预设: " + name), true);
        context.getSource().sendSuccess(() -> Component.literal("  - 启用的职业: " + enabledRoles.size()), false);
        context.getSource().sendSuccess(() -> Component.literal("  - 禁用的职业: " + disabledRoles.size()), false);
        context.getSource().sendSuccess(() -> Component.literal("  - 启用的修饰符: " + enabledModifiers.size()), false);
        context.getSource().sendSuccess(() -> Component.literal("  - 禁用的修饰符: " + disabledModifiers.size()), false);
        context.getSource().sendSuccess(() -> Component.literal("  描述: " + description), false);
        context.getSource().sendSuccess(() -> Component.literal("  提示: 使用 /noellesroles preset apply " + name + " 应用此预设"), false);
        return 1;
    }
}
