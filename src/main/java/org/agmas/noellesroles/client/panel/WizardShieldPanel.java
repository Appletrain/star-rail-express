// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.WizardShieldWidget;
import org.agmas.noellesroles.game.roles.killer.wizard.WizardPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
final class WizardShieldPanel extends BuiltinInventoryPanels.Panel {
    WizardShieldPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<PlayerInfo> wizardScreenHelper;
    private RoleScreenHelper<PlayerInfo> getScreenHelper() {
        if (wizardScreenHelper == null) {
            wizardScreenHelper = new RoleScreenHelper<>(player, ModRoles.WIZARD, this::createWidget, PAGINATION_TEXT,
                    this::drawSelectionHint, this::getEligiblePlayers);
        }
        return wizardScreenHelper;
    }
    private net.minecraft.client.gui.components.Button createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        WizardShieldWidget widget = new WizardShieldWidget(screen, x, y, playerEntity);
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawSelectionHint(GuiGraphics context, Point point) {
        Minecraft client = Minecraft.getInstance();
        WizardPlayerComponent comp = WizardPlayerComponent.KEY.getNullable(client.player);
        if (comp == null || comp.selectedSpell != WizardPlayerComponent.Spell.ARMOR) { return; }
        Component text = Component.translatable("hud.wizard.player_selection");
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.CYAN.getRGB());
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        WizardPlayerComponent comp = WizardPlayerComponent.KEY.getNullable(player);
        if (comp == null || comp.selectedSpell != WizardPlayerComponent.Spell.ARMOR) { return List.of(); }
        return client.getConnection().getOnlinePlayers().stream().filter(a -> !a.getProfile().getId().equals(player.getUUID())
                        && a.getGameMode() == GameType.ADVENTURE).collect(Collectors.toList());
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getScreenHelper().onRender(context, screen);
    }
    @Override
    public void afterInit() {
        if (wizardScreenHelper != null) { wizardScreenHelper.getPaginationHelper().clearManagedWidgets(screen); }
        getScreenHelper().onInit(screen);
    }
}
