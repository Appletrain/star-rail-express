// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.SwapperPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
@Environment(EnvType.CLIENT)
final class SwapperPanel extends BuiltinInventoryPanels.Panel {
    SwapperPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> roleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<>(player, ModRoles.SWAPPER, this::createWidget, PAGINATION_TEXT,
                    this::drawSelectionHint, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private SwapperPlayerWidget createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        SwapperPlayerWidget widget = new SwapperPlayerWidget(screen, x, y, playerEntity
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) { return; }
        Component text;
        int color;
        if (SwapperPlayerWidget.playerChoiceOne == null) {
            text = Component.translatable("hud.swapper.first_player_selection");
            color = Color.CYAN.getRGB();
        } else {
            text = Component.translatable("hud.swapper.second_player_selection");
            color = Color.RED.getRGB();
        }
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || client.player == null || client.getConnection() == null || player == null) {
            return List.of();
        }
        return client.getConnection().getListedOnlinePlayers().stream()
                .filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()) && a.getGameMode() == GameType.ADVENTURE)
                .collect(Collectors.toList());
    }
    private boolean isPlayerInAdventureMode(AbstractClientPlayer targetPlayer) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null || targetPlayer == null) {
            return false;
        }
        PlayerInfo entry = client.player.connection.getPlayerInfo(targetPlayer.getUUID());
        return entry != null && entry.getGameMode() == GameType.ADVENTURE;
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getRoleScreenHelper().onRender(context, screen);
    }
    @Override
    public void beforeInit() {
        SwapperPlayerWidget.playerChoiceOne = null;
        getRoleScreenHelper().onInit(screen);
    }
}
