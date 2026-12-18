// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.agmas.noellesroles.client.widget.ExecutionerPlayerWidget;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import java.util.ArrayList;
import java.util.List;
final class ExecutionerShopPanel extends BuiltinInventoryPanels.Panel {
    ExecutionerShopPanel(LimitedInventoryScreen screen) { super(screen); }
    @Override
    public void afterInit() {
        if (!NoellesRolesConfig.HANDLER.instance().executionerCanSelectTarget) { return; }
        SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent.isRole(player, ModRoles.EXECUTIONER)) {
            ExecutionerPlayerComponent executionerComponent = ExecutionerPlayerComponent.KEY.getNullable(player);
            if (executionerComponent != null && !executionerComponent.targetSelected) {
                var clientLevel = Minecraft.getInstance().level;
                if (clientLevel == null) { return; }
                List<AbstractClientPlayer> entries = new ArrayList<>(clientLevel.players());
                entries.removeIf((e) -> {
                    if (e.getUUID().equals(player.getUUID()))
                        return true;
                    if (!GameUtils.isPlayerAliveAndSurvival(e))
                        return true;
                    return ExecutionerPlayerComponent.judgeRole(player.level(), gameWorldComponent.getRole(e));
                });
                int apart = 36;
                int x = screen.width / 2 - (entries.size()) * apart / 2 + 9;
                int shouldBeY = (screen.height - 32) / 2;
                int y = shouldBeY + 80;
                for (int i = 0; i < entries.size(); ++i) {
                    ExecutionerPlayerWidget child = new ExecutionerPlayerWidget(x + apart * i, y, entries.get(i), i);
                    screen.addDrawableChild(child);
                }
            }
        }
    }
}
