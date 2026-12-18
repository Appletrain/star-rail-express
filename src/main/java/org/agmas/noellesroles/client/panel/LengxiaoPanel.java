// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.LengxiaoPlayerWidget;
import org.agmas.noellesroles.role.BounsRoles;
import java.awt.*;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
final class LengxiaoPanel extends BuiltinInventoryPanels.Panel {
    LengxiaoPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<UUID> roleScreenHelper;
    private RoleScreenHelper<UUID> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<>(player, BounsRoles.LENGXIAO, this::createWidget, PAGINATION_TEXT,
                this::drawTip, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private LengxiaoPlayerWidget createWidget(int x, int y, UUID playerUUID, int index) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) { return null; }
        PlayerInfo playerListEntry = client.player.connection.getPlayerInfo(playerUUID);
        if (playerListEntry == null) { return null; }
        LengxiaoPlayerWidget widget = new LengxiaoPlayerWidget(screen,
            x, y, playerUUID, playerListEntry, player.level(),index
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawTip(GuiGraphics context, java.awt.Point point) {
        ConfigWorldComponent configComponent = ConfigWorldComponent.KEY.get(player.level());
        if (!configComponent.naturalVoodoosAllowed) {
            Minecraft client = Minecraft.getInstance();
            Component text = Component.translatable("hud.lengxiao.tip");
            int textWidth = client.font.width(text);
            context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.RED.getRGB());
        }
    }
    private List<UUID> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) { return List.of(); }
        return client.player.connection.getOnlinePlayerIds().stream().filter(uuid -> !uuid.equals(player.getUUID()))
                .filter(uuid -> {
                    PlayerInfo entry = client.player.connection.getPlayerInfo(uuid);
                    return entry != null ;
                }).collect(Collectors.toList());
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getRoleScreenHelper().onRender(context, screen);
    }
    @Override
    public void beforeInit() { getRoleScreenHelper().onInit(screen); }
}
