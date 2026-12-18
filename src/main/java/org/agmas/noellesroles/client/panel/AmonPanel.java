// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.AmonPlayerWidget;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
@Environment(EnvType.CLIENT)
final class AmonPanel extends BuiltinInventoryPanels.Panel {
    AmonPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> amonRoleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getAmonRoleScreenHelper() {
        if (amonRoleScreenHelper == null) {
            amonRoleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.AMON, this::createAmonWidget,
                    PAGINATION_TEXT, this::drawAmonSelectionHint, this::getAmonEligiblePlayers
            );
        }
        return amonRoleScreenHelper;
    }
    private AmonPlayerWidget createAmonWidget(int x, int y, PlayerInfo playerEntity, int index) {
        AmonPlayerWidget widget = new AmonPlayerWidget(screen, x, y, playerEntity
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawAmonSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) { return; }
        Component text = Component.translatable("hud.amon.player_selection");
        int color = new Color(170, 0, 170).getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    private List<PlayerInfo> getAmonEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || client.player == null || client.getConnection() == null || player == null) {
            return List.of();
        }
        AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(player);
        if (comp == null) { return List.of(); }
        java.util.Set<java.util.UUID> matured = comp.clientMaturedHosts;
        if (matured == null || matured.isEmpty()) { return List.of(); }
        return client.getConnection().getOnlinePlayers().stream().filter(a -> matured.contains(a.getProfile().getId())
                        && !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()) && a.getGameMode() == GameType.ADVENTURE)
                .collect(Collectors.toList());
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getAmonRoleScreenHelper().onRender(context, screen);
    }
    @Override
    public void beforeInit() {
        if (amonRoleScreenHelper != null) { amonRoleScreenHelper.getPaginationHelper().clearManagedWidgets(screen); }
        getAmonRoleScreenHelper().onInit(screen);
    }
}
