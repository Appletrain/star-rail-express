// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.MorphlingPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
final class MorphlingPanel extends BuiltinInventoryPanels.Panel {
    MorphlingPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> roleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.MORPHLING, this::createWidget,
                    PAGINATION_TEXT, this::drawSelectionHint, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private MorphlingPlayerWidget createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        MorphlingPlayerWidget widget = new MorphlingPlayerWidget(screen, x, y, playerEntity
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.morphling.player_selection");
        int color = Color.CYAN.getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getListedOnlinePlayers().stream().filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID())
                && a.getGameMode() == net.minecraft.world.level.GameType.ADVENTURE)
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
