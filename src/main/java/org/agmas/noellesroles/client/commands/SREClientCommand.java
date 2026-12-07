// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.commands;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.ConfigCompact.ui.TestScreen;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.gui.screen.NewspaperScreen;
import io.wifi.starrailexpress.client.util.ClientScheduler;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
public class SREClientCommand {
  public static void register() {
    ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
          dispatcher.register(ClientCommandManager.literal("sre:client").then(ClientCommandManager.literal("resource")
                      .then(ClientCommandManager.literal("reload").executes((ctx) -> {
                            ctx.getSource().getClient().reloadResourcePacks();
                            return 1;
                          }))).then(ClientCommandManager.literal("chat").then(ClientCommandManager.literal("clear")
                          .executes((ctx) -> {
                            ctx.getSource().getClient().gui.getChat().clearMessages(false);
                            return 1;
                          }))).then(ClientCommandManager.literal("chat").then(ClientCommandManager.literal("clear")
                          .executes((ctx) -> {
                            ctx.getSource().getClient().gui.getChat().clearMessages(false);
                            return 1;
                          }))));
        });
  }
}
