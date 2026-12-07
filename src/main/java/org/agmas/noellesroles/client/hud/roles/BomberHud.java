// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.content.item.BombItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
public class BomberHud {
    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.BOMBER_ID, (context, deltaTracker) -> {
            final Minecraft client = Minecraft.getInstance();
            final LocalPlayer player = client.player;
            ItemStack mainHandItem = player.getMainHandItem();
            int bombCount = SREItemUtils.countItem(client.player, ModItems.BOMB);
            if (client.player.getOffhandItem().is(ModItems.BOMB)) { bombCount += client.player.getOffhandItem().getCount(); }
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int x = screenWidth - 150;
            int y = screenHeight - 50;
            Font textRenderer = client.font;
            Component countText = Component.translatable("hud.noellesroles.bomber.count", bombCount);
            context.drawString(textRenderer, countText, x, y, 0xFFFFFF);
            Component costText = Component.translatable("hud.noellesroles.bomber.cost");
            context.drawString(textRenderer, costText, x, y + 12, 0xFFFF00);
            if (mainHandItem.is(ModItems.BOMB)) {
                if (!SREClient.gameComponent.isKillerTeam(player)) {
                    String text = "!!!BOMB!!!";
                    int width = client.getWindow().getGuiScaledWidth();
                    int height = client.getWindow().getGuiScaledHeight();
                    context.drawCenteredString(client.font, text, width / 2, height / 2 - 20, 0xFF0000);
                    return;
                }
                CustomData customData = mainHandItem.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
                CompoundTag tag = customData.copyTag();
                if (tag.contains(BombItem.TIMER_KEY)) {
                    int timer = tag.getInt(BombItem.TIMER_KEY);
                    String text = String.format("%.1fs", timer / 20.0f);
                    int width = client.getWindow().getGuiScaledWidth();
                    int height = client.getWindow().getGuiScaledHeight();
                    context.drawCenteredString(client.font, text, width / 2, height / 2 - 20, 0xFF0000);
                }
            }
        });
    }
}
