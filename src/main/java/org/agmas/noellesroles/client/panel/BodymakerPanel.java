// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.BodymakerDeathReasonWidget;
import org.agmas.noellesroles.client.widget.BodymakerPlayerWidget;
import org.agmas.noellesroles.client.widget.MorticianScreenCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.util.DeathReasonHelper;
import org.jetbrains.annotations.NotNull;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
final class BodymakerPanel extends BuiltinInventoryPanels.Panel implements MorticianScreenCallback {
    BodymakerPanel(LimitedInventoryScreen screen) { super(screen); }
    private int selectedLevel = 0;
    private UUID selectedPlayerUuid = null;
    private RoleScreenHelper<PlayerInfo> roleScreenHelper;
    private RoleScreenHelper<PlayerInfo> getRoleScreenHelper() {
        if (roleScreenHelper == null) {
            roleScreenHelper = new RoleScreenHelper<>(player, ModRoles.MORTICIAN_BODYMAKER, this::createWidget,
                    PAGINATION_TEXT, this::drawSelectionHint, this::getEligiblePlayers
            );
        }
        return roleScreenHelper;
    }
    private Button createWidget(int x, int y, PlayerInfo playerInfo, int index) {
        BodymakerPlayerWidget widget = new BodymakerPlayerWidget(screen,
                x, y, playerInfo.getProfile().getId(), playerInfo, this
        );
        screen.addDrawableChild(widget);
        return widget;
    }
    private void drawSelectionHint(GuiGraphics context, java.awt.Point point) {
    }
    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) {
            return List.of();
        }
        List<PlayerInfo> list = new ArrayList<>();
        if (client.getConnection() != null) {
            for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                if (!info.getProfile().getId().equals(player.getUUID())) {
                    list.add(info);
                }
            }
        }
        return list;
    }
    @Override
    public void beforeInit() {
        if (selectedLevel == 0) {
            if (roleScreenHelper != null) {
                roleScreenHelper.getPaginationHelper().clearManagedWidgets(screen);
            }
            getRoleScreenHelper().onInit(screen);
        } else if (selectedLevel == 1) {
            if (!getRoleScreenHelper().isRoleActive()) return;
            int apart = 36;
            int y = (screen.height - 32) / 2 + 80;
            ItemStack[] deathReasons = DeathReasonHelper.getAvailableDeathReasons();
            int x = screen.width / 2 - (deathReasons.length * apart) / 2 + 9;
            for (int i = 0; i < deathReasons.length; ++i) {
                String deathReasonId = DeathReasonHelper.getDeathReasonId(deathReasons[i]);
                BodymakerDeathReasonWidget widget = new BodymakerDeathReasonWidget(screen,
                        x + apart * i, y, deathReasons[i], deathReasonId, selectedPlayerUuid
                );
                screen.addDrawableChild(widget);
            }
        }
    }
    @Override
    public void beforeRender(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (selectedLevel == 0) {
            getRoleScreenHelper().onRender(context, screen);
        }
    }

    @Override
    public void setSelectedPlayer(@NotNull UUID uuid) {
        this.selectedPlayerUuid = uuid;
        this.selectedLevel = 1;
        screen.rebuildPanels();
    }

    @Override
    public void setSelectedDeathReason(@NotNull String deathReason) {
    }
}
