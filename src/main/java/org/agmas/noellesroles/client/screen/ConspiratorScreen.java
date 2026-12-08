// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.widget.ConspiratorPlayerWidget;
import org.agmas.noellesroles.client.widget.ConspiratorRoleWidget;
import org.agmas.noellesroles.packet.ConspiratorC2SPacket;
import org.agmas.noellesroles.utils.RoleUtils;
import java.awt.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
@Environment(EnvType.CLIENT)
public class ConspiratorScreen extends Screen {
    private static final List<ResourceLocation> IGNORED_ROLE_IDS = Arrays.asList();
    private int phase = 0;
    private int totalPages = 0;
    private UUID selectedPlayer = null;
    private String selectedPlayerName = "";
    EditBox searchWidget = null;
    String searchContent = null;
    private List<AbstractClientPlayer> players = new ArrayList<>();
    private List<SRERole> roles = new ArrayList<>();
    private List<ConspiratorPlayerWidget> playerWidgets = new ArrayList<>();
    private List<ConspiratorRoleWidget> roleWidgets = new ArrayList<>();
    private static final int ROLES_PER_PAGE = 12;
    private int currentRolePage = 0;
    private Button prevPageButton;
    private Button nextPageButton;
    public ConspiratorScreen() { super(Component.translatable("screen.noellesroles.conspirator.title")); }
    @Override protected void init() {
        super.init();
        playerWidgets.clear();
        roleWidgets.clear();
        searchWidget = null;
        if (phase == 0) {
            initPlayerSelection();
        } else { initRoleSelection(); }
    }
    private void onRoleSearch(String text) {
        if (text == null || text.isEmpty()) {
            searchContent = null;
        } else { searchContent = text; }
        currentRolePage = 0;
        totalPages = 0;
        refreshRoleSelection();
    }
    private void onPlayerSearch(String text) {
        if (text == null || minecraft == null || minecraft.level == null || minecraft.player == null)
            return;
        refreshPlayerSelection(text);
    }
    private void refreshPlayerSelection(String searchText) {
        if (minecraft == null || minecraft.level == null || minecraft.player == null)
            return;
        players = new ArrayList<>(minecraft.level.players());
        players.removeIf(p -> p.getUUID().equals(minecraft.player.getUUID())
                || io.wifi.starrailexpress.api.TargetSelectionFilter.isClientUuidBlocked(p.getUUID()));
        if (players.isEmpty()) {
            onClose();
            return;
        }
        List<AbstractClientPlayer> filteredPlayers = new ArrayList<>();
        if (searchText != null && !searchText.trim().isEmpty()) {
            String lowerCaseSearch = searchText.toLowerCase();
            for (AbstractClientPlayer player : players) {
                if (player.isCreative() || player.isSpectator())
                    continue;
                String playerName = player.getName().getString();
                if (playerName.toLowerCase().contains(lowerCaseSearch)) { filteredPlayers.add(player); }
            }
        } else { filteredPlayers.addAll(players); }
        for (ConspiratorPlayerWidget widget : playerWidgets) { this.removeWidget(widget); }
        playerWidgets.clear();
        boolean isSearchEmpty = false;
        if (filteredPlayers.isEmpty()) {
            isSearchEmpty = true;
            filteredPlayers.addAll(players);
        }
        int columns = Math.min(filteredPlayers.size(), 8);
        int rows = (int) Math.ceil(filteredPlayers.size() / 8.0);
        int widgetSize = 32;
        int spacing = 8;
        int totalWidth = columns * (widgetSize + spacing) - spacing;
        int totalHeight = rows * (widgetSize + spacing) - spacing;
        int startX = (width - totalWidth) / 2;
        int startY = (height - totalHeight) / 2 + 20;
        if (searchWidget == null) {
            searchWidget = new EditBox(font, startX, startY - 40, totalWidth, 20, Component.nullToEmpty(""));
            searchWidget.setHint(Component.translatable("screen.noellesroles.search.placeholder")
                    .withStyle(ChatFormatting.GRAY));
            searchWidget.setEditable(true);
            searchWidget.setResponder((text) -> {
                onPlayerSearch(text);
            });
            addRenderableWidget(searchWidget);
        }
        if (isSearchEmpty) {
            searchWidget.setTextColor(Color.RED.getRGB());
        } else { searchWidget.setTextColor(Color.WHITE.getRGB()); }
        for (int i = 0; i < filteredPlayers.size(); i++) {
            int col = i % 8;
            int row = i / 8;
            int x = startX + col * (widgetSize + spacing);
            int y = startY + row * (widgetSize + spacing);
            ConspiratorPlayerWidget widget = new ConspiratorPlayerWidget(this, x, y, widgetSize, filteredPlayers.get(i), i);
            playerWidgets.add(widget);
            addRenderableWidget(widget);
        }
    }
    private void initPlayerSelection() {
        clearWidgets();
        this.searchWidget = null;
        refreshPlayerSelection(null);
    }
    private void initRoleSelection() {
        roles = Noellesroles.getAllRolesSorted(false);
        roles.removeIf(r -> r != null && r.identifier().equals(org.agmas.noellesroles.role.ModRoles.MERCENARY_ID));
        roles.removeIf(r -> r != null && (IGNORED_ROLE_IDS.contains(r.identifier())
                || io.wifi.starrailexpress.api.TargetSelectionFilter.isRoleProtected(r.identifier())));
        if (roles.isEmpty()) {
            onClose();
            return;
        }
        if (totalPages > 0) {
            if (currentRolePage >= totalPages) { currentRolePage = totalPages - 1; }
            if (currentRolePage < 0) { currentRolePage = 0; }
        }
        int startIndex = currentRolePage * ROLES_PER_PAGE;
        int endIndex = Math.min(startIndex + ROLES_PER_PAGE, roles.size());
        int rolesOnThisPage = endIndex - startIndex;
        int columns = Math.min(rolesOnThisPage, 4);
        int rows = (int) Math.ceil(rolesOnThisPage / 4.0);
        int widgetWidth = 90;
        int widgetHeight = 24;
        int spacingX = 10;
        int spacingY = 6;
        int totalWidth = columns * (widgetWidth + spacingX) - spacingX;
        int totalHeight = rows * (widgetHeight + spacingY) - spacingY;
        int startX = (width - totalWidth) / 2;
        int startY = (height - totalHeight) / 2 + 10;
        int count = 0;
        for (int i = 0; i < roles.size(); i++) {
            var role = roles.get(i);
            String roleid = "";
            if (role != null) { roleid = role.identifier().toString(); }
            String roleName = RoleUtils.getRoleName(role).getString();
            if (searchContent == null || roleName.contains(searchContent) || roleName.contains(roleid)
                    || PinYinUtils.contains(searchContent, roleName)) {
                if (count >= startIndex && count < endIndex) {
                    int indexOnPage = count - startIndex;
                    int col = indexOnPage % 4;
                    int row = indexOnPage / 4;
                    int x = startX + col * (widgetWidth + spacingX);
                    int y = startY + row * (widgetHeight + spacingY);
                    ConspiratorRoleWidget widget = new ConspiratorRoleWidget(
                            this, x, y, widgetWidth, widgetHeight, roles.get(i), i);
                    roleWidgets.add(widget);
                    addRenderableWidget(widget);
                }
                count++;
            }
        }
        totalPages = (int) Math.ceil(count / (double) ROLES_PER_PAGE);
        int buttonWidth = 60;
        int buttonHeight = 20;
        int buttonY = startY + totalHeight + 20;
        if (prevPageButton != null) {
        }
        prevPageButton = Button.builder(Component.translatable("screen.noellesroles.conspirator.prev_page"), button -> {
                    if (currentRolePage > 0) {
                        currentRolePage--;
                        refreshRoleSelection();
                    }
                }).bounds(width / 2 - buttonWidth - 30, buttonY, buttonWidth, buttonHeight).build();
        prevPageButton.active = currentRolePage > 0;
        addRenderableWidget(prevPageButton);
        nextPageButton = Button.builder(Component.translatable("screen.noellesroles.conspirator.next_page"), button -> {
                    if (currentRolePage < totalPages - 1) {
                        currentRolePage++;
                        refreshRoleSelection();
                    }
                }).bounds(width / 2 + 30, buttonY, buttonWidth, buttonHeight).build();
        nextPageButton.active = currentRolePage < totalPages - 1;
        addRenderableWidget(nextPageButton);
        if (searchWidget == null) {
            searchWidget = new EditBox(font, startX, startY - 40, totalWidth, 20, Component.nullToEmpty(""));
            searchWidget.setHint(Component.translatable("screen.noellesroles.search.placeholder")
                    .withStyle(ChatFormatting.GRAY));
            searchWidget.setEditable(true);
            searchWidget.setResponder((text) -> {
                onRoleSearch(text);
            });
            addRenderableWidget(searchWidget);
        }
        if (count <= 0) {
            searchWidget.setTextColor(Color.RED.getRGB());
        } else { searchWidget.setTextColor(Color.WHITE.getRGB()); }
    }
    private void refreshRoleSelection() {
        for (int i = 0; i < roleWidgets.size(); i++) { this.removeWidget(roleWidgets.get(i)); }
        this.removeWidget(prevPageButton);
        this.removeWidget(nextPageButton);
        roleWidgets.clear();
        initRoleSelection();
    }
    public void onPlayerSelected(UUID playerUuid, String playerName) {
        if (io.wifi.starrailexpress.api.TargetSelectionFilter.isClientUuidBlocked(playerUuid)) {
            return;
        }
        this.selectedPlayer = playerUuid;
        this.selectedPlayerName = playerName;
        this.phase = 1;
        this.currentRolePage = 0;
        this.searchWidget = null;
        clearWidgets();
        init();
    }
    @SuppressWarnings("unused")
    public void onRoleSelected(SRERole role) {
        if (selectedPlayer == null || (role != null && io.wifi.starrailexpress.api.TargetSelectionFilter.isRoleProtected(role.identifier())))
            return;
        if (minecraft == null || minecraft.player == null)
            return;
        ClientPlayNetworking.send(new ConspiratorC2SPacket(selectedPlayer, role.identifier().toString()));
        ItemStack mainHand = minecraft.player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack offHand = minecraft.player.getItemInHand(InteractionHand.OFF_HAND);
        onClose();
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        Component title;
        if (phase == 0) {
            title = Component.translatable("screen.noellesroles.conspirator.select_player")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        } else {
            title = Component.translatable("screen.noellesroles.conspirator.select_role", selectedPlayerName)
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        }
        context.drawCenteredString(font, title, width / 2, 30, 0xFFFFFF);
        if (phase == 1 && roles.size() > ROLES_PER_PAGE) {
            Component pageInfo = Component.translatable("screen.noellesroles.conspirator.page_info",
                    currentRolePage + 1, totalPages).withStyle(ChatFormatting.YELLOW);
            context.drawCenteredString(font, pageInfo, width / 2, 45, 0xFFFFFF);
        }
        Component hint = Component.translatable("screen.noellesroles.conspirator.hint").withStyle(ChatFormatting.GRAY);
        context.drawCenteredString(font, hint, width / 2, height - 30, 0x888888);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            if (phase == 1) {
                phase = 0;
                selectedPlayer = null;
                selectedPlayerName = "";
                currentRolePage = 0;
                clearWidgets();
                init();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
