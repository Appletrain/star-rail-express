// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.SilencerPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
final class SilencerPanel extends BuiltinInventoryPanels.Panel {
    SilencerPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> roleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.SILENCER, this::createWidget,
                    PAGINATION_TEXT, this::drawSelectionHint, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private SilencerPlayerWidget createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        SilencerPlayerWidget widget = new SilencerPlayerWidget(screen, x, y, playerEntity
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.silencer.player_selection");
        int color = Color.GRAY.getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getListedOnlinePlayers().stream().filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()))
                .collect(Collectors.toList());
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getRoleScreenHelper().onRender(context, screen);
    }
    @Override
    public void beforeInit() {
        if (roleScreenHelper != null) { roleScreenHelper.getPaginationHelper().clearManagedWidgets(screen); }
        getRoleScreenHelper().onInit(screen);
    }
}
