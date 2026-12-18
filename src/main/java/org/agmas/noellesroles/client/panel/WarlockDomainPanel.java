// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.WarlockDomainWidget;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.Color;
import java.util.List;
import java.util.stream.Collectors;
final class WarlockDomainPanel extends BuiltinInventoryPanels.Panel {
    WarlockDomainPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> helper;
    private RoleScreenHelper<PlayerInfo> getHelper() {
        if (helper == null) {
            helper = new RoleScreenHelper<>(Minecraft.getInstance().player, ModRoles.WARLOCK,
                    this::createWidget, PAGINATION_TEXT, this::drawHint,
                    this::getEligibleVictims);
        }
        return helper;
    }
    private WarlockDomainWidget createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        WarlockDomainWidget widget = new WarlockDomainWidget(screen, x, y, playerEntity);
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.warlock.domain_selection");
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.RED.getRGB());
    }
    private List<PlayerInfo> getEligibleVictims() {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer self = client.player;
        if (client.level == null || self == null) { return List.of(); }
        WarlockPlayerComponent comp = WarlockPlayerComponent.KEY.getNullable(self);
        if (comp == null) { return List.of(); }
        long gameTime = client.level.getGameTime();
        return client.getConnection().getOnlinePlayers().stream().filter(info -> info.getGameMode() == GameType.ADVENTURE)
                .filter(info -> {
                    Long end = comp.cursedPlayers.get(info.getProfile().getId());
                    return end != null && end > gameTime;
                }).collect(Collectors.toList());
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getHelper().onRender(context, screen);
    }
    @Override
    public void beforeInit() {
        if (helper != null) {
            helper.getPaginationHelper()
                    .clearManagedWidgets(screen);
        }
        getHelper().onInit(screen);
    }
}
