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
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.widget.RecorderPlayerWidget;
import org.agmas.noellesroles.client.widget.RecorderRoleWidget;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.packet.RecorderC2SPacket;
import org.agmas.noellesroles.utils.RoleUtils;
import java.awt.*;
import java.util.*;
import java.util.List;
@Environment(EnvType.CLIENT)
public class RecorderScreen extends Screen {
    private static final List<ResourceLocation> IGNORED_ROLE_IDS = Arrays.asList();
    private int phase = 0;
    private UUID selectedPlayer = null;
    private String selectedPlayerName = "";
    EditBox searchWidget = null;
    String searchContent = null;
    private RecorderPlayerComponent recorderPlayerComponent = null;
    private List<SRERole> roles = new ArrayList<>();
    private List<RecorderPlayerWidget> playerWidgets = new ArrayList<>();
    private List<RecorderRoleWidget> roleWidgets = new ArrayList<>();
    private static final int ROLES_PER_PAGE = 12;
    private int currentRolePage = 0;
    private Button prevPageButton;
    private Button nextPageButton;
    private int totalPages = 0;
    public RecorderScreen(Player player) {
        super(Component.translatable("screen.noellesroles.recorder.title"));
        if (player != null) {
            var recorderC = RecorderPlayerComponent.KEY.get(player);
            if (recorderC != null) {
                recorderPlayerComponent = recorderC;
            } else {
            }
        }
    }
    @Override protected void init() {
        super.init();
        if (recorderPlayerComponent == null) {
            onClose();
            return;
        }
        playerWidgets.clear();
        roleWidgets.clear();
        if (phase == 0) {
            initPlayerSelection();
        } else { initRoleSelection(); }
    }
    private void initPlayerSelection() { refreshPlayerSelection(null); }
    private void onPlayerSearch(String text) {
        if (text == null || minecraft == null || minecraft.level == null || minecraft.player == null)
            return;
        refreshPlayerSelection(text);
    }
    private void refreshPlayerSelection(String searchText) {
        if (minecraft == null || minecraft.level == null || minecraft.player == null)
            return;
        RecorderPlayerComponent recorder = ModComponents.RECORDER.get(minecraft.player);
        Map<UUID, String> startPlayers = recorder.getStartPlayers();
        List<UUID> playerUuids = new ArrayList<>();
        Map<UUID, String> playerNames = new HashMap<>();
        if (!startPlayers.isEmpty()) {
            for (Map.Entry<UUID, String> entry : startPlayers.entrySet()) {
                playerUuids.add(entry.getKey());
                playerNames.put(entry.getKey(), entry.getValue());
            }
        } else {
            for (AbstractClientPlayer p : minecraft.level.players()) {
                if (!p.getUUID().equals(minecraft.player.getUUID())) {
                    playerUuids.add(p.getUUID());
                    playerNames.put(p.getUUID(), p.getName().getString());
                }
            }
        }
        playerUuids.removeIf(io.wifi.starrailexpress.api.TargetSelectionFilter::isClientUuidBlocked);
        if (playerUuids.isEmpty()) {
            onClose();
            return;
        }
        List<UUID> filteredPlayerUuids = new ArrayList<>();
        if (searchText != null && !searchText.trim().isEmpty()) {
            String lowerCaseSearch = searchText.toLowerCase();
            for (UUID uuid : playerUuids) {
                String playerName = playerNames.get(uuid);
                if (playerName.toLowerCase().contains(lowerCaseSearch)) { filteredPlayerUuids.add(uuid); }
            }
        } else { filteredPlayerUuids.addAll(playerUuids); }
        for (RecorderPlayerWidget widget : playerWidgets) { this.removeWidget(widget); }
        playerWidgets.clear();
        boolean isSearchEmpty = false;
        if (filteredPlayerUuids.isEmpty()) {
            isSearchEmpty = true;
            filteredPlayerUuids.addAll(playerUuids);
        }
        int columns = Math.min(filteredPlayerUuids.size(), 8);
        int rows = (int) Math.ceil(filteredPlayerUuids.size() / 8.0);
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
        }
        if (isSearchEmpty) {
            searchWidget.setTextColor(Color.RED.getRGB());
        } else { searchWidget.setTextColor(Color.WHITE.getRGB()); }
        addRenderableWidget(searchWidget);
        for (int i = 0; i < filteredPlayerUuids.size(); i++) {
            int col = i % 8;
            int row = i / 8;
            int x = startX + col * (widgetSize + spacing);
            int y = startY + row * (widgetSize + spacing);
            UUID uuid = filteredPlayerUuids.get(i);
            String name = playerNames.get(uuid);
            ResourceLocation skin = DefaultPlayerSkin.get(uuid).texture();
            if (minecraft.getConnection() != null) {
                PlayerInfo info = minecraft.getConnection().getPlayerInfo(uuid);
                if (info != null) { skin = info.getSkin().texture(); }
            }
            boolean hasGuessed = false;
            hasGuessed = recorderPlayerComponent.hasGuessed(uuid);
            RecorderPlayerWidget widget = new RecorderPlayerWidget(this, x, y, widgetSize, uuid, name, skin, i, hasGuessed);
            playerWidgets.add(widget);
            addRenderableWidget(widget);
        }
    }
    private void initRoleSelection() {
        searchWidget = null;
        clearWidgets();
        nextPageButton = null;
        prevPageButton = null;
        roleWidgets.clear();
        currentRolePage = 0;
        refreshRoleSelection(null);
    }
    private void onRoleSearch(String text) {
        if (text == null || minecraft == null || minecraft.level == null || minecraft.player == null)
            return;
        currentRolePage = 0;
        refreshRoleSelection(text);
    }
    private void refreshRoleSelection(String searchText) {
        for (int i = 0; i < roleWidgets.size(); i++) { this.removeWidget(roleWidgets.get(i)); }
        roleWidgets.clear();
        if (nextPageButton != null)
            this.removeWidget(nextPageButton);
        if (prevPageButton != null)
            this.removeWidget(prevPageButton);
        if (minecraft == null || minecraft.player == null)
            return;
        var availableRoleIds = Noellesroles.getAllRolesSorted(false);
        roles.clear();
        roles.addAll(availableRoleIds);
        roles.removeIf(r -> r != null && r.identifier().equals(org.agmas.noellesroles.role.ModRoles.MERCENARY_ID));
        roles.removeIf(r -> r != null && (IGNORED_ROLE_IDS.contains(r.identifier())
                || io.wifi.starrailexpress.api.TargetSelectionFilter.isRoleProtected(r.identifier())));
        if (roles.isEmpty()) { roles = Noellesroles.getAllRolesSorted(false); }
        if (roles.isEmpty()) {
            onClose();
            return;
        }
        if (totalPages != 0) {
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
        int totalRoles = 0;
        int k = 0;
        String lowerCasedSearchText = searchText;
        if (searchText != null) { lowerCasedSearchText = searchText.toLowerCase(); }
        for (SRERole role : roles) {
            String roleName = RoleUtils.getRoleName(role).getString();
            String roleId = "";
            if (role != null) { roleId = role.identifier().toString(); }
            if (roleName == null)
                continue;
            roleName = roleName.toLowerCase();
            if (searchText == null || searchText.isEmpty() || roleName.contains(lowerCasedSearchText)
                    || roleId.contains(lowerCasedSearchText) || PinYinUtils.contains(searchText, roleName)) {
                if (totalRoles >= startIndex && totalRoles < endIndex) {
                    int col = k % 4;
                    int row = k / 4;
                    int x = startX + col * (widgetWidth + spacingX);
                    int y = startY + row * (widgetHeight + spacingY);
                    RecorderRoleWidget widget = new RecorderRoleWidget(this, x, y, widgetWidth, widgetHeight, role, k);
                    roleWidgets.add(widget);
                    addRenderableWidget(widget);
                    k++;
                }
                totalRoles++;
            }
        }
        int buttonWidth = 60;
        int buttonHeight = 20;
        int buttonY = startY + totalHeight + 20;
        totalPages = (int) Math.ceil(totalRoles / (double) ROLES_PER_PAGE);
        prevPageButton = Button.builder(Component.translatable("screen.noellesroles.conspirator.prev_page"), button -> {
                    if (currentRolePage > 0) {
                        currentRolePage--;
                        refreshRoleSelection(searchText);
                    }
                }).bounds(width / 2 - buttonWidth - 30, buttonY, buttonWidth, buttonHeight).build();
        prevPageButton.active = currentRolePage > 0;
        addRenderableWidget(prevPageButton);
        nextPageButton = Button.builder(Component.translatable("screen.noellesroles.conspirator.next_page"), button -> {
                    if (currentRolePage < totalPages - 1) {
                        currentRolePage++;
                        refreshRoleSelection(searchText);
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
        if (totalRoles <= 0) {
            searchWidget.setTextColor(Color.RED.getRGB());
        } else { searchWidget.setTextColor(Color.WHITE.getRGB()); }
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
    public void onRoleSelected(SRERole role) {
        if (selectedPlayer == null)
            return;
        if (minecraft == null || minecraft.player == null)
            return;
        ClientPlayNetworking.send(new RecorderC2SPacket(selectedPlayer, role.identifier().toString()));
        onClose();
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        Component title;
        if (phase == 0) {
            title = Component.translatable("screen.noellesroles.recorder.select_player")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        } else {
            title = Component.translatable("screen.noellesroles.recorder.select_role", selectedPlayerName)
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        }
        context.drawCenteredString(font, title, width / 2, 30, 0xFFFFFF);
        if (phase == 1 && roles.size() > ROLES_PER_PAGE) {
            Component pageInfo = Component.translatable("screen.noellesroles.conspirator.page_info",
                    currentRolePage + 1, totalPages).withStyle(ChatFormatting.YELLOW);
            context.drawCenteredString(font, pageInfo, width / 2, 45, 0xFFFFFF);
        }
        Component hint = Component.translatable("screen.noellesroles.recorder.hint").withStyle(ChatFormatting.GRAY);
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
