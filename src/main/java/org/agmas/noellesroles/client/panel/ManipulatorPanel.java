// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.ManipulatorPlayerWidget;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
final class ManipulatorPanel extends BuiltinInventoryPanels.Panel {
    ManipulatorPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> roleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.MANIPULATOR, this::createWidget,
                    PAGINATION_TEXT, this::drawSelectionHint, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private ManipulatorPlayerWidget createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        ManipulatorPlayerWidget widget = new ManipulatorPlayerWidget(screen, x, y, playerEntity
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.manipulator.player_selection");
        int color = Color.RED.getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getOnlinePlayers().stream().filter(a -> isEligibleControlTarget(client, a))
                .collect(Collectors.toList());
    }
    private boolean isEligibleControlTarget(Minecraft client, PlayerInfo info) {
        if (info.getProfile().getId().equals(player.getUUID()) || info.getGameMode() != GameType.ADVENTURE) { return false; }
        if (client.level == null) { return false; }
        return client.level.getPlayerByUUID(info.getProfile().getId()) instanceof AbstractClientPlayer targetPlayer
                && player.distanceTo(targetPlayer) <= ManipulatorPlayerComponent.DIRECT_CONTROL_RANGE;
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
