// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.PartyKillerPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;
import java.util.List;
import java.util.stream.Collectors;
final class PartyKillerPanel extends BuiltinInventoryPanels.Panel {
    PartyKillerPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> roleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.PARTY_KILLER, this::createWidget,
                    PAGINATION_TEXT, null, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private PartyKillerPlayerWidget createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        PartyKillerPlayerWidget widget = new PartyKillerPlayerWidget(screen, x, y, playerEntity
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getListedOnlinePlayers().stream().filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()) )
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
