// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.widget.SelectedRoleIntroTextWidget;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.packet.GamblerSelectRoleC2SPacket;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.ArrayList;
import java.util.List;
@Environment(EnvType.CLIENT)
public class GamblerScreen extends Screen {
    private final GamblerPlayerComponent component;
    private final List<SRERole> availableRoles = new ArrayList<>();
    private SRERole selectedRole;
    private int CARDS_PER_ROW = 5;
    private int ROWS_PER_PAGE = 1;
    private int CARDS_PER_PAGE = 5;
    private EditBox searchWidget = null;
    private String searchContent = null;
    private int totalPages = 0;
    private static final int marginBottomY = 32;
    private List<RoleCardWidget> roleCardWidgets = new ArrayList<>();
    private int CARD_WIDTH = 60;
    private int CARD_HEIGHT = 80;
    private int CARD_SPACING_X = 15;
    private int CARD_SPACING_Y = 15;
    private int currentRolePage = 0;
    private Button prevPageButton;
    private Button nextPageButton;
    private SelectedRoleIntroTextWidget selectedRoleIntroWidget;
    private void onRoleSearch(String text) {
        if (text.isEmpty()) {
            searchContent = null;
        } else { searchContent = text; }
        currentRolePage = 0;
        totalPages = 0;
        refreshRoleSelection();
    }
    public GamblerScreen(Player player) {
        super(Component.translatable("gui.noellesroles.gambler.title"));
        this.component = GamblerPlayerComponent.KEY.getNullable(player);
        if (component == null) { return; }
        for (ResourceLocation roleId : component.availableRoles) {
            for (SRERole role : Noellesroles.getAllRoles()) {
                if (role.identifier().equals(roleId)) {
                    availableRoles.add(role);
                    break;
                }
            }
        }
        if (component.selectedRole != null) {
            for (SRERole role : availableRoles) {
                if (role.identifier().equals(component.selectedRole)) {
                    selectedRole = role;
                    break;
                }
            }
        }
    }
    private void initRoleSelection() {
        if (availableRoles.isEmpty()) {
            onClose();
            return;
        }
        if (selectedRoleIntroWidget != null) {
            this.removeWidget(selectedRoleIntroWidget);
            selectedRoleIntroWidget = null;
        }
        List<SRERole> filteredRoles = new ArrayList<>();
        for (SRERole role : availableRoles) {
            String roleName = RoleUtils.getRoleName(role).getString();
            if (searchContent == null || roleName.toLowerCase().contains(searchContent.toLowerCase())
                    || role.identifier().toString().contains(searchContent.toLowerCase()) || PinYinUtils.contains(searchContent, roleName)) {
                filteredRoles.add(role);
            }
        }
        CARDS_PER_ROW = 5;
        ROWS_PER_PAGE = 1;
        CARDS_PER_PAGE = CARDS_PER_ROW * ROWS_PER_PAGE;
        CARD_WIDTH = 100;
        CARD_HEIGHT = 120;
        CARD_SPACING_X = 15;
        CARD_SPACING_Y = 15;
        boolean isSmallUI = false;
        if (this.height <= 400)
            isSmallUI = true;
        if (isSmallUI) {
            CARD_WIDTH = 60;
            CARD_HEIGHT = 60;
        }
        totalPages = (int) Math.ceil(filteredRoles.size() / (double) CARDS_PER_PAGE);
        if (totalPages > 0) {
            currentRolePage = Mth.clamp(currentRolePage, 0, totalPages - 1);
        } else { currentRolePage = 0; }
        int startIndex = currentRolePage * CARDS_PER_PAGE;
        int endIndex = Math.min(startIndex + CARDS_PER_PAGE, filteredRoles.size());
        int totalCardsWidth = CARDS_PER_ROW * CARD_WIDTH + (CARDS_PER_ROW - 1) * CARD_SPACING_X;
        int totalCardsHeight = ROWS_PER_PAGE * CARD_HEIGHT + (ROWS_PER_PAGE - 1) * CARD_SPACING_Y;
        int startX = (width - totalCardsWidth) / 2;
        int startY = (height - totalCardsHeight) / 2 - (isSmallUI ? 20 : 30);
        for (RoleCardWidget widget : roleCardWidgets) { this.removeWidget(widget); }
        roleCardWidgets.clear();
        for (int i = startIndex; i < endIndex; i++) {
            SRERole role = filteredRoles.get(i);
            int indexOnPage = i - startIndex;
            int col = indexOnPage % CARDS_PER_ROW;
            int row = indexOnPage / CARDS_PER_ROW;
            int x = startX + col * (CARD_WIDTH + CARD_SPACING_X);
            int y = startY + row * (CARD_HEIGHT + CARD_SPACING_Y);
            RoleCardWidget card = new RoleCardWidget(x, y, CARD_WIDTH, CARD_HEIGHT, role, i);
            roleCardWidgets.add(card);
            addRenderableWidget(card);
        }
        int buttonWidth = 80;
        int buttonHeight = 25;
        int buttonY = startY + totalCardsHeight + (isSmallUI ? 10 : 20);
        if (prevPageButton != null) { this.removeWidget(prevPageButton); }
        if (nextPageButton != null) { this.removeWidget(nextPageButton); }
        prevPageButton = Button.builder(Component.translatable("screen.noellesroles.gambler.prev_page"), button -> {
                    if (currentRolePage > 0) {
                        currentRolePage--;
                        refreshRoleSelection();
                    }
                }).bounds(width / 2 - buttonWidth - 30, buttonY, buttonWidth, buttonHeight).build();
        prevPageButton.active = currentRolePage > 0;
        addRenderableWidget(prevPageButton);
        nextPageButton = Button.builder(Component.translatable("screen.noellesroles.gambler.next_page"), button -> {
                    if (currentRolePage < totalPages - 1) {
                        currentRolePage++;
                        refreshRoleSelection();
                    }
                }).bounds(width / 2 + 30, buttonY, buttonWidth, buttonHeight).build();
        nextPageButton.active = currentRolePage < totalPages - 1;
        addRenderableWidget(nextPageButton);
        if (selectedRoleIntroWidget == null) {
            selectedRoleIntroWidget = createRoleIntroWidget(isSmallUI);
            addRenderableWidget(selectedRoleIntroWidget);
        }
        int searchWidth = isSmallUI ? 200 : 400;
        int searchX = (width - searchWidth) / 2;
        int searchY = startY - (isSmallUI ? 30 : 50);
        if (searchWidget == null) {
            searchWidget = new EditBox(font, searchX, searchY, searchWidth, 20, Component.nullToEmpty(""));
            searchWidget.setHint(Component.translatable("screen.noellesroles.search.placeholder")
                    .withStyle(ChatFormatting.GRAY));
            searchWidget.setEditable(true);
            searchWidget.setResponder(this::onRoleSearch);
            addRenderableWidget(searchWidget);
        } else {
            searchWidget.setPosition(searchX, searchY);
            searchWidget.setWidth(searchWidth);
            this.removeWidget(searchWidget);
            this.addRenderableWidget(searchWidget);
        }
        if (filteredRoles.isEmpty() && searchContent != null && !searchContent.isEmpty()) {
            searchWidget.setTextColor(0xFFAA0000);
        } else { searchWidget.setTextColor(0xFFFFFFFF); }
    }
    private void refreshRoleSelection() {
        roleCardWidgets.forEach(this::removeWidget);
        if (prevPageButton != null)
            removeWidget(prevPageButton);
        if (nextPageButton != null)
            removeWidget(nextPageButton);
        roleCardWidgets.clear();
        initRoleSelection();
    }
    public void onRoleSelected(SRERole role) {
        if (minecraft == null || minecraft.player == null)
            return;
        this.selectedRole = role;
        if (this.selectedRole == null)
            return;
        ClientPlayNetworking.send(new GamblerSelectRoleC2SPacket(this.selectedRole.identifier()));
        onClose();
    }
    @Override protected void init() {
        super.init();
        initRoleSelection();
    }
    private SelectedRoleIntroTextWidget createRoleIntroWidget(boolean isSmallUI) {
        var widget = new SelectedRoleIntroTextWidget(Component.nullToEmpty(""), font);
        if (selectedRole != null) {
            MutableComponent selectedText = Component.translatable("gui.noellesroles.gambler.selected",
                    RoleUtils.getRoleName(selectedRole).withColor(selectedRole.getColor())).withStyle(ChatFormatting.GREEN);
            MutableComponent introTip = Component.translatable("gui.noellesroles.gambler.selected.intro")
                    .withStyle(ChatFormatting.GRAY);
            int widgetWidthSelText = font.width(selectedText);
            int widgetWidthIntroTip = font.width(introTip);
            int widgetWidth = 0;
            if (!isSmallUI) {
                selectedText = selectedText.append("\n");
                widgetWidth = Math.max(widgetWidthSelText, widgetWidthIntroTip);
            } else {
                selectedText = selectedText.append(" ");
                widgetWidth = (widgetWidthSelText + widgetWidthIntroTip) + font.width(Component.literal(" "));
            }
            selectedText = selectedText.append(introTip);
            MutableComponent roleDescription = Component.translatable("screen.noellesroles.gambler.selected_desc",
                            RoleUtils.getRoleName(selectedRole).withColor(selectedRole.getColor()),
                            RoleUtils.getRoleDescription(selectedRole).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GOLD);
            widget.setTooltip(Tooltip.create(roleDescription));
            widget.setMessage(selectedText);
            widget.setCentered(true);
            widget.setHeight(font.lineHeight * 2);
            widget.setWidth(Math.max(200, widgetWidth));
            widget.setX(width / 2 - widget.getWidth() / 2);
            widget.setY(height - font.lineHeight - marginBottomY - widget.getHeight() - 10);
        }
        return widget;
    }
    @Override public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, this.title, width / 2, 30, 0xFFFFFF);
        if (totalPages > 0) {
            Component pageInfo = Component.translatable("screen.noellesroles.gambler.page_info", currentRolePage + 1, totalPages)
                    .withStyle(ChatFormatting.YELLOW);
            guiGraphics.drawCenteredString(font, pageInfo, width / 2, 60, 0xFFFFFF);
        }
        Component hint = Component.translatable("screen.noellesroles.gambler.hint").withStyle(ChatFormatting.GRAY);
        guiGraphics.drawCenteredString(font, hint, width / 2, height - 30, 0x888888);
    }
    @Override public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int topColor = 0xFF1A1A2E;
        int bottomColor = 0xFF16213E;
        guiGraphics.fillGradient(0, 0, width, height, topColor, bottomColor);
        if (minecraft != null && minecraft.level != null) {
            long time = minecraft.level.getGameTime();
            for (int i = 0; i < 20; i++) {
                float x = (float) ((time * 0.5 + i * 50) % width);
                float y = (float) ((Math.sin(time * 0.02 + i) * 20 + height / 2 + i * 10) % height);
                float size = 2 + (float) Math.sin(time * 0.1 + i) * 1;
                int alpha = Mth.clamp((int) (100 + 155 * Math.sin(time * 0.05 + i)), 0, 255);
                int starColor = (alpha << 24) | 0xFFFFFF;
                guiGraphics.fill((int) x, (int) y, (int) (x + size), (int) (y + size), starColor);
            }
        }
        int titleBgY = 20;
        int titleBgHeight = 40;
        guiGraphics.fillGradient(0, titleBgY, width, titleBgY + titleBgHeight, 0x80000000, 0x00000000);
    }
    private class RoleCardWidget extends AbstractWidget {
        private final SRERole role;
        private boolean hovered;
        private float hoverAnimation = 0f;
        public RoleCardWidget(int x, int y, int width, int height, SRERole role, int index) {
            super(x, y, width, height, RoleUtils.getRoleName(role));
            this.role = role;
            Component tooltip = Component.translatable("screen.noellesroles.gambler.click_to_select",
                            RoleUtils.getRoleName(role).withColor(role.getColor()),
                            RoleUtils.getRoleDescription(role).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GOLD);
            this.setTooltip(Tooltip.create(tooltip));
        }
        @Override public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            this.hovered = isMouseOver(mouseX, mouseY);
            float targetHover = hovered ? 1f : 0f;
            hoverAnimation = Mth.lerp(0.2f, hoverAnimation, targetHover);
            int renderX = getX();
            int renderY = getY();
            int renderWidth = width;
            int renderHeight = height;
            if (hoverAnimation > 0) {
                float scale = 1 + hoverAnimation * 0.1f;
                renderWidth = (int) (width * scale);
                renderHeight = (int) (height * scale);
                renderX = getX() - (renderWidth - width) / 2;
                renderY = getY() - (renderHeight - height) / 2;
            }
            drawCardBackground(guiGraphics, renderX, renderY, renderWidth, renderHeight);
            drawRoleIcon(guiGraphics, renderX, renderY, renderWidth, renderHeight);
            drawRoleName(guiGraphics, renderX, renderY, renderWidth, renderHeight);
            drawCardEffects(guiGraphics, renderX, renderY, renderWidth, renderHeight);
        }
        private void drawCardBackground(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            int topColor = 0xFF2D3047;
            int bottomColor = 0xFF1C1E2E;
            if (hoverAnimation > 0) {
                topColor = blendColors(topColor, 0xFF3D4077, hoverAnimation);
                bottomColor = blendColors(bottomColor, 0xFF2C2E5E, hoverAnimation);
            }
            guiGraphics.fill(x, y, x + width, y + height, 0xFF000000);
            guiGraphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, topColor);
            int gradientHeight = height / 3;
            for (int i = 0; i < gradientHeight; i++) {
                float progress = (float) i / gradientHeight;
                int color = blendColors(topColor, bottomColor, progress);
                guiGraphics.fill(x + 1, y + height - gradientHeight + i - 1,
                        x + width - 1, y + height - gradientHeight + i, color);
            }
        }
        private void drawRoleIcon(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            int iconSize = Math.min(width, height) / 2;
            int iconX = x + (width - iconSize) / 2;
            int iconY = y + height / 4 - iconSize / 4;
            guiGraphics.fill(iconX - 2, iconY - 2, iconX + iconSize + 2, iconY + iconSize + 2, 0x80000000);
            int iconColor = getRoleColor();
            guiGraphics.fill(iconX, iconY, iconX + iconSize, iconY + iconSize, iconColor);
            guiGraphics.renderOutline(iconX, iconY, iconSize, iconSize, 0xFFFFFFFF);
            String rawName = getMessage().getString();
            String initial = rawName.isEmpty() ? "?" : rawName.substring(0, 1);
            int textX = iconX + iconSize / 2 - font.width(initial) / 2;
            int textY = iconY + iconSize / 2 - font.lineHeight / 2;
            guiGraphics.drawString(font, initial, textX, textY, 0xFFFFFF, true);
        }
        private void drawRoleName(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            int nameBarY = y + height * 2 / 3;
            int nameBarHeight = height / 3;
            guiGraphics.fill(x, nameBarY, x + width, y + height, 0x80000000);
            Component name = getMessage();
            List<FormattedCharSequence> wrappedName = font.split(name, width - 10);
            int nameY = nameBarY + (nameBarHeight - wrappedName.size() * font.lineHeight) / 2;
            for (FormattedCharSequence line : wrappedName) {
                int lineWidth = font.width(line);
                int lineX = x + (width - lineWidth) / 2;
                guiGraphics.drawString(font, line, lineX, nameY, 0xFFFFFF, true);
                nameY += font.lineHeight;
            }
            if (role.equals(selectedRole)) {
                int checkSize = 8;
                int checkX = x + width - checkSize - 5;
                int checkY = nameBarY + 5;
                guiGraphics.fill(checkX, checkY, checkX + checkSize, checkY + checkSize, 0xFF00FF00);
                guiGraphics.drawCenteredString(font, "✓", checkX + checkSize / 2, checkY - 1, 0x000000);
            }
        }
        private void drawCardEffects(GuiGraphics guiGraphics, int x, int y, int width, int height) {
            int borderColor = 0xFF444488;
            if (hoverAnimation > 0) { borderColor = blendColors(borderColor, 0xFF8888FF, hoverAnimation); }
            guiGraphics.renderOutline(x, y, width, height, borderColor);
            if (hoverAnimation > 0) {
                int glowColor = (int) (hoverAnimation * 100) << 24 | 0x8888FF;
                for (int i = 1; i <= 3; i++) {
                    guiGraphics.renderOutline(x - i, y - i, width + i * 2, height + i * 2, glowColor);
                }
            }
            int topBarHeight = 5;
            guiGraphics.fill(x + 1, y + 1, x + width - 1, y + topBarHeight, getRoleColor());
        }
        private int getRoleColor() {
            switch (role.identifier().getPath()) {
                case "knight":
                    return 0xFF4A90E2;
                default:
                    return role.getColor();
            }
        }
        private int blendColors(int color1, int color2, float ratio) {
            int r1 = (color1 >> 16) & 0xFF;
            int g1 = (color1 >> 8) & 0xFF;
            int b1 = color1 & 0xFF;
            int r2 = (color2 >> 16) & 0xFF;
            int g2 = (color2 >> 8) & 0xFF;
            int b2 = color2 & 0xFF;
            int r = (int) (r1 + (r2 - r1) * ratio);
            int g = (int) (g1 + (g2 - g1) * ratio);
            int b = (int) (b1 + (b2 - b1) * ratio);
            return (0xFF << 24) | (r << 16) | (g << 8) | b;
        }
        @Override public void onClick(double mouseX, double mouseY) { GamblerScreen.this.onRoleSelected(role); }
        @Override protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            narrationElementOutput.add(NarratedElementType.TITLE, getMessage());
            if (role.equals(selectedRole)) {
                narrationElementOutput.add(NarratedElementType.HINT,
                        Component.translatable("screen.noellesroles.gambler.narration.selected"));
            }
        }
        @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (this.active && this.visible && this.isValidClickButton(button) && this.clicked(mouseX, mouseY)) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                this.onClick(mouseX, mouseY);
                return true;
            }
            return false;
        }
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 265) {
            navigateCards(-CARDS_PER_ROW);
            return true;
        } else if (keyCode == 264) {
            navigateCards(CARDS_PER_ROW);
            return true;
        } else if (keyCode == 263) {
            navigateCards(-1);
            return true;
        } else if (keyCode == 262) {
            navigateCards(1);
            return true;
        } else if (keyCode == 257 || keyCode == 335) {
            if (selectedRole != null && roleCardWidgets.stream().anyMatch(card -> card.role.equals(selectedRole))) {
                onRoleSelected(selectedRole);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    private void navigateCards(int delta) {
        if (roleCardWidgets.isEmpty())
            return;
        int currentIndex = -1;
        for (int i = 0; i < roleCardWidgets.size(); i++) {
            if (roleCardWidgets.get(i).role.equals(selectedRole)) {
                currentIndex = i;
                break;
            }
        }
        int newIndex = currentIndex + delta;
        if (newIndex < 0) {
            if (prevPageButton.isActive()) {
                prevPageButton.onClick(0, 0);
                newIndex = roleCardWidgets.size() - 1;
            } else { newIndex = 0; }
        }
        if (newIndex >= roleCardWidgets.size()) {
            if (nextPageButton.isActive()) {
                newIndex = 0;
                nextPageButton.onClick(0, 0);
            } else { newIndex = roleCardWidgets.size() - 1; }
        }
        if (newIndex >= 0 && newIndex < roleCardWidgets.size()) { selectedRole = roleCardWidgets.get(newIndex).role; }
    }
}
