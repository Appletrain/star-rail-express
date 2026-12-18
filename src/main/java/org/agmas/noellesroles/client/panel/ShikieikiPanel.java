// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.ShikieikiPlayerWidget;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import java.awt.*;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
@Environment(EnvType.CLIENT)
final class ShikieikiPanel extends BuiltinInventoryPanels.Panel {
    ShikieikiPanel(LimitedInventoryScreen screen) { super(screen); }
    private RoleScreenHelper<UUID> roleScreenHelper;
    private RoleScreenHelper<UUID> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<>(player, THMiscRoles.SHIKIEIKI, this::createWidget, PAGINATION_TEXT,
                this::drawTip, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private ShikieikiPlayerWidget createWidget(int x, int y, UUID playerUUID, int index) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null) { return null; }
        PlayerInfo playerListEntry = client.player.connection.getPlayerInfo(playerUUID);
        if (playerListEntry == null) { return null; }
        ShikieikiPlayerWidget widget = new ShikieikiPlayerWidget(screen,
            x, y, playerUUID, playerListEntry, player.level(),index
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawTip(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) { return; }
        Component text = Component.translatable("hud.shikieiki.tip");
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.RED.getRGB());
    }
    private List<UUID> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null
                || client.level == null || player == null) {
            return List.of();
        }
        SREAbilityPlayerComponent cca = SREAbilityPlayerComponent.KEY.getNullable(player);
        boolean includeDead = cca != null && cca.status == 1;
        return client.player.connection.getOnlinePlayerIds().stream()
                .filter(uuid -> !uuid.equals(player.getUUID()))
                .filter(uuid -> {
                    PlayerInfo entry = client.player.connection.getPlayerInfo(uuid);
                    if (entry == null) {
                        return false;
                    }
                    GameType mode = entry.getGameMode();
                    return mode == GameType.ADVENTURE || (includeDead && mode == GameType.SPECTATOR);
                }).collect(Collectors.toList());
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        getRoleScreenHelper().onRender(context, screen);
    }
    @Override
    public void beforeInit() { getRoleScreenHelper().onInit(screen); }
}
