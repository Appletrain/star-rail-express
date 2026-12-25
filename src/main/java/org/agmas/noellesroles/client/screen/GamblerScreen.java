// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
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
import org.agmas.noellesroles.client.widget.custom_button.ModernButton;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.packet.GamblerSelectRoleC2SPacket;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 「赌徒命运押注选角台 (Gambler Fate Wager Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框 + 内凹拼音搜索槽 +
 * 穿孔黄铜筹码塔罗角色卡（消除亚像素浮点卡片缩放与原版灰石按钮），完整适配 {@code 480x270}。</p>
 */
@Environment(EnvType.CLIENT)
public class GamblerScreen extends Screen {
    private final GamblerPlayerComponent component;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();
    private final List<SRERole> availableRoles = new ArrayList<>();
    private final List<RoleCardWidget> roleCardWidgets = new ArrayList<>();

    private SRERole selectedRole;
    private int CARDS_PER_ROW = 5;
    private int ROWS_PER_PAGE = 1;
    private int CARDS_PER_PAGE = 5;
    private EditBox searchWidget = null;
    private String searchContent = null;
    private int totalPages = 0;
    private int CARD_WIDTH = 72;
    private int CARD_HEIGHT = 86;
    private int CARD_SPACING_X = 10;
    private int CARD_SPACING_Y = 10;
    private int currentRolePage = 0;
    private Button prevPageButton;
    private Button nextPageButton;
    private SelectedRoleIntroTextWidget selectedRoleIntroWidget;

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect searchWellRect;
    private Rect searchEditRect;
    private Rect searchClearRect;
    private boolean noSearchMatches = false;

    public GamblerScreen(Player player) {
        super(Component.translatable("gui.noellesroles.gambler.title"));
        this.component = player != null ? GamblerPlayerComponent.KEY.getNullable(player) : null;
        if (component == null) {
            return;
        }
        var catalog = io.wifi.starrailexpress.api.RoleCatalog.active();
        for (ResourceLocation roleId : component.availableRoles) {
            ResourceLocation canonicalId = catalog.canonicalizeRoleId(roleId);
            ResourceLocation lookupId = canonicalId != null ? canonicalId : roleId;
            SRERole resolved = io.wifi.starrailexpress.api.TMMRoles.getRole(lookupId);
            if (resolved == null) {
                for (SRERole candidate : Noellesroles.getAllRoles()) {
                    if (candidate.identifier().equals(lookupId)) {
                        resolved = candidate;
                        break;
                    }
                }
            }
            if (resolved != null) {
                resolved = catalog.resolveOrOriginal(resolved);
                if (!availableRoles.contains(resolved)) {
                    availableRoles.add(resolved);
                }
            }
        }
        if (component.selectedRole != null) {
            ResourceLocation canonicalSelected = catalog.canonicalizeRoleId(component.selectedRole);
            ResourceLocation targetSelected = canonicalSelected != null ? canonicalSelected : component.selectedRole;
            for (SRERole role : availableRoles) {
                if (role.identifier().equals(targetSelected) || role.identifier().equals(component.selectedRole)) {
                    selectedRole = role;
                    break;
                }
            }
        }
    }

    private void onRoleSearch(String text) {
        this.searchContent = (text == null || text.isEmpty()) ? null : text;
        this.currentRolePage = 0;
        this.totalPages = 0;
        refreshRoleSelection();
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int safeTop = compact ? 6 : 14;
        int safeBottom = Math.max(safeTop + 196, this.height - (compact ? 24 : 28));
        int panelW = Math.min(compact ? 428 : 496, Math.max(320, this.width - 16));
        int panelH = Math.min(compact ? 236 : 272, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);

        int searchW = Math.min(compact ? 228 : 280, panelW - 96);
        int searchX = panelX + 14;
        int searchY = panelY + SleeperModalChrome.HEADER_HEIGHT + (compact ? 5 : 7);
        this.searchWellRect = new Rect(searchX, searchY, searchW, SleeperModalChrome.SEARCH_HEIGHT);
        this.searchEditRect = new Rect(
                searchWellRect.x() + SleeperModalChrome.SEARCH_TEXT_LEFT_INSET,
                searchWellRect.y() + 5,
                Math.max(48, searchWellRect.w() - SleeperModalChrome.SEARCH_TEXT_LEFT_INSET - 18),
                10
        );
        this.searchClearRect = new Rect(searchWellRect.right() - 16, searchWellRect.y() + 2, 14, 14);
    }

    private void initRoleSelection() {
        if (availableRoles.isEmpty()) {
            onClose();
            return;
        }
        computeLayout();
        boolean compact = this.height <= 285 || this.width <= 500;

        if (selectedRoleIntroWidget != null) {
            this.removeWidget(selectedRoleIntroWidget);
            selectedRoleIntroWidget = null;
        }

        List<SRERole> filteredRoles = new ArrayList<>();
        for (SRERole role : availableRoles) {
            String roleName = RoleUtils.getRoleName(role).getString();
            String lowerSearch = searchContent != null ? searchContent.toLowerCase(Locale.ROOT) : null;
            if (lowerSearch == null
                    || roleName.toLowerCase(Locale.ROOT).contains(lowerSearch)
                    || role.identifier().toString().toLowerCase(Locale.ROOT).contains(lowerSearch)
                    || PinYinUtils.contains(searchContent, roleName)) {
                filteredRoles.add(role);
            }
        }
        this.noSearchMatches = filteredRoles.isEmpty() && searchContent != null && !searchContent.isEmpty();

        CARDS_PER_ROW = 5;
        ROWS_PER_PAGE = 1;
        CARDS_PER_PAGE = CARDS_PER_ROW * ROWS_PER_PAGE;
        CARD_SPACING_X = compact ? 8 : 10;
        CARD_SPACING_Y = 8;
        int availGridW = panelRect.w() - 28;
        CARD_WIDTH = Math.min(compact ? 72 : 84, (availGridW - (CARDS_PER_ROW - 1) * CARD_SPACING_X) / CARDS_PER_ROW);
        CARD_HEIGHT = compact ? 92 : 114;

        totalPages = (int) Math.ceil(filteredRoles.size() / (double) CARDS_PER_PAGE);
        currentRolePage = totalPages > 0 ? Mth.clamp(currentRolePage, 0, totalPages - 1) : 0;

        int startIndex = currentRolePage * CARDS_PER_PAGE;
        int endIndex = Math.min(startIndex + CARDS_PER_PAGE, filteredRoles.size());
        int totalCardsWidth = CARDS_PER_ROW * CARD_WIDTH + (CARDS_PER_ROW - 1) * CARD_SPACING_X;
        int startX = panelRect.x() + (panelRect.w() - totalCardsWidth) / 2;
        int startY = searchWellRect.bottom() + (compact ? 7 : 10);

        for (RoleCardWidget widget : roleCardWidgets) {
            this.removeWidget(widget);
        }
        roleCardWidgets.clear();
        for (int i = startIndex; i < endIndex; i++) {
            SRERole role = filteredRoles.get(i);
            int col = (i - startIndex) % CARDS_PER_ROW;
            int x = startX + col * (CARD_WIDTH + CARD_SPACING_X);
            RoleCardWidget card = new RoleCardWidget(x, startY, CARD_WIDTH, CARD_HEIGHT, role);
            roleCardWidgets.add(card);
            addRenderableWidget(card);
        }

        int btnW = compact ? 74 : 84;
        int btnH = compact ? 18 : 20;
        int btnY = startY + CARD_HEIGHT + (compact ? 6 : 9);
        if (prevPageButton != null) {
            this.removeWidget(prevPageButton);
        }
        if (nextPageButton != null) {
            this.removeWidget(nextPageButton);
        }
        prevPageButton = new SleeperButton(
                panelRect.x() + panelRect.w() / 2 - btnW - 14, btnY, btnW, btnH,
                Component.translatable("screen.noellesroles.gambler.prev_page"), false, button -> {
                    if (currentRolePage > 0) {
                        currentRolePage--;
                        refreshRoleSelection();
                    }
                });
        prevPageButton.active = currentRolePage > 0;
        addRenderableWidget(prevPageButton);

        nextPageButton = new SleeperButton(
                panelRect.x() + panelRect.w() / 2 + 14, btnY, btnW, btnH,
                Component.translatable("screen.noellesroles.gambler.next_page"), false, button -> {
                    if (currentRolePage < totalPages - 1) {
                        currentRolePage++;
                        refreshRoleSelection();
                    }
                });
        nextPageButton.active = currentRolePage < totalPages - 1;
        addRenderableWidget(nextPageButton);

        selectedRoleIntroWidget = createRoleIntroWidget(compact, btnY + btnH + (compact ? 4 : 6));
        addRenderableWidget(selectedRoleIntroWidget);

        if (searchWidget == null) {
            searchWidget = SleeperModalChrome.createSearchEditBox(
                    font,
                    searchEditRect,
                    Component.translatable("screen.noellesroles.search.placeholder")
            );
            searchWidget.setResponder(this::onRoleSearch);
            addRenderableWidget(searchWidget);
        } else {
            searchWidget.setPosition(searchEditRect.x(), searchEditRect.y());
            searchWidget.setWidth(searchEditRect.w());
            this.removeWidget(searchWidget);
            this.addRenderableWidget(searchWidget);
        }
        searchWidget.setTextColor(noSearchMatches
                ? SleeperModalChrome.TEXT_DANGER_SOFT
                : SleeperModalChrome.TEXT_CHAMPAGNE);
    }

    private void refreshRoleSelection() {
        roleCardWidgets.forEach(this::removeWidget);
        if (prevPageButton != null) {
            removeWidget(prevPageButton);
        }
        if (nextPageButton != null) {
            removeWidget(nextPageButton);
        }
        roleCardWidgets.clear();
        initRoleSelection();
    }

    public void onRoleSelected(SRERole role) {
        if (minecraft == null || minecraft.player == null || role == null) {
            return;
        }
        this.selectedRole = role;
        ClientPlayNetworking.send(new GamblerSelectRoleC2SPacket(this.selectedRole.identifier()));
        onClose();
    }

    @Override
    protected void init() {
        super.init();
        initRoleSelection();
    }

    private SelectedRoleIntroTextWidget createRoleIntroWidget(boolean compact, int topY) {
        var widget = new SelectedRoleIntroTextWidget(Component.nullToEmpty(""), font);
        if (selectedRole != null) {
            MutableComponent selectedText = Component.translatable("gui.noellesroles.gambler.selected",
                    RoleUtils.getRoleName(selectedRole).withColor(selectedRole.getColor())).withStyle(ChatFormatting.GOLD);
            MutableComponent introTip = Component.translatable("gui.noellesroles.gambler.selected.intro")
                    .withStyle(ChatFormatting.GRAY);
            selectedText = selectedText.append(" ").append(introTip);

            MutableComponent roleDescription = Component.translatable("screen.noellesroles.gambler.selected_desc",
                            RoleUtils.getRoleName(selectedRole).withColor(selectedRole.getColor()),
                            RoleUtils.getRoleDescription(selectedRole).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GOLD);
            widget.setTooltip(Tooltip.create(roleDescription));
            widget.setMessage(selectedText);
            widget.setCentered(true);
            widget.setHeight(font.lineHeight + 2);
            int maxW = panelRect.w() - 28;
            widget.setWidth(Math.min(maxW, Math.max(180, font.width(selectedText))));
            widget.setX(panelRect.x() + (panelRect.w() - widget.getWidth()) / 2);
            widget.setY(Math.min(topY, panelRect.bottom() - (compact ? 24 : 26)));
        }
        return widget;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        if (button == 0 && searchContent != null && !searchContent.isEmpty()
                && searchClearRect != null && searchClearRect.contains(mouseX, mouseY)) {
            if (searchWidget != null) {
                searchWidget.setValue("");
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (panelRect == null) {
            computeLayout();
        }
        long nowMs = Util.getMillis();
        modalTransition.update(nowMs, SleeperModalChrome.isLowMotion());
        SleeperModalChrome.drawBackdrop(g, this.width, this.height, modalTransition);
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(
                    g, this.font, panelRect, closeBtnRect, this.title, false, mouseX, mouseY
            );

            SleeperModalChrome.drawSearchWell(
                    g, this.font, searchWellRect, searchClearRect, searchWidget, noSearchMatches, mouseX, mouseY
            );

            if (totalPages > 0) {
                String pageInfo = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.noellesroles.gambler.page_info", currentRolePage + 1, totalPages));
                NocturnalUiMotion.drawSafeString(
                        g, font, pageInfo,
                        panelRect.right() - 14 - font.width(pageInfo),
                        searchWellRect.y() + 5,
                        SleeperModalChrome.BRASS_HI, false
                );
            }

            String hint = SleeperModalChrome.truncatePlain(
                    font,
                    TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.gambler.hint")),
                    panelRect.w() - 28
            );
            NocturnalUiMotion.drawSafeString(
                    g, font, hint,
                    panelRect.x() + (panelRect.w() - font.width(hint)) / 2,
                    panelRect.bottom() - 13,
                    SleeperModalChrome.TEXT_MUTED, false
            );

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private class RoleCardWidget extends AbstractWidget {
        private final SRERole role;
        private float hoverAnimation = 0.0f;

        public RoleCardWidget(int x, int y, int width, int height, SRERole role) {
            super(x, y, width, height, RoleUtils.getRoleName(role));
            this.role = role;
            Component tooltip = Component.translatable("screen.noellesroles.gambler.click_to_select",
                    RoleUtils.getRoleName(role).withColor(role.getColor()),
                    RoleUtils.getRoleDescription(role).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GOLD);
            this.setTooltip(Tooltip.create(tooltip));
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hovered = isMouseOver(mouseX, mouseY);
            boolean selected = role.equals(selectedRole);
            float target = hovered ? 1.0f : 0.0f;
            hoverAnimation = SleeperModalChrome.isLowMotion() ? target : Mth.lerp(0.24f, hoverAnimation, target);

            // Strict integer-pixel lift (zero fractional pose scaling!)
            int liftY = Math.round(hoverAnimation * 2.0f);
            int rx = getX();
            int ry = getY() - liftY;
            int rw = this.width;
            int rh = this.height;

            int accent = ModernButton.calibrateSemanticAccent(getRoleColor());
            int topBg = selected ? 0xF422355E : (hovered ? 0xF01C2C4F : 0xEC121C33);
            int botBg = selected ? 0xF813203C : (hovered ? 0xF4101A32 : 0xF2090F1E);
            int borderHi = selected ? SleeperModalChrome.BRASS_HI
                    : (hovered ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM);
            int borderLo = selected ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DARK;

            VectorBatch card = VectorBatch.begin(g);
            card.fillChamferGradientOctagon(rx, ry, rw, rh, 3.0f, topBg, botBg);
            card.strokeChamferOctagonRing(rx, ry, rw, rh, 3.0f, 1.0f, borderHi, borderHi, borderLo);
            card.rect(rx + 3, ry + 2, rx + rw - 3, ry + 5, accent);
            card.end();

            // Brass emblem medallion
            int iconSize = Math.min(rw - 18, rh / 3 + 4);
            int iconX = rx + (rw - iconSize) / 2;
            int iconY = ry + 11;
            VectorBatch medallion = VectorBatch.begin(g);
            medallion.fillChamferGradientOctagon(iconX, iconY, iconSize, iconSize, 3.0f,
                    (accent & 0x00FFFFFF) | 0x44000000, 0xCC060A14);
            medallion.strokeChamferOctagonRing(iconX, iconY, iconSize, iconSize, 3.0f, 1.0f,
                    accent, borderHi, SleeperModalChrome.BRASS_DARK);
            medallion.end();

            String rawName = TrainHudChrome.cleanPlainText(getMessage());
            String initial = rawName.isEmpty() ? "?" : rawName.substring(0, 1);
            NocturnalUiMotion.drawSafeString(
                    g, font, initial,
                    iconX + (iconSize - font.width(initial)) / 2,
                    iconY + (iconSize - font.lineHeight) / 2 + 1,
                    SleeperModalChrome.TEXT_CHAMPAGNE, true
            );

            // Lower velvet title plate
            int nameBarY = ry + rh - Math.max(26, rh / 3);
            g.fill(rx + 2, nameBarY, rx + rw - 2, ry + rh - 2, 0x99060A14);
            g.fill(rx + 4, nameBarY, rx + rw - 4, nameBarY + 1, 0x558A6A35);

            List<FormattedCharSequence> wrapped = font.split(Component.literal(rawName), rw - 10);
            int maxLines = Math.min(2, wrapped.size());
            int nameY = nameBarY + ((ry + rh - 2 - nameBarY) - maxLines * font.lineHeight) / 2;
            for (int i = 0; i < maxLines; i++) {
                FormattedCharSequence line = wrapped.get(i);
                g.drawString(font, line, rx + (rw - font.width(line)) / 2, nameY,
                        selected ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE, true);
                nameY += font.lineHeight;
            }

            if (selected) {
                TrainHudChrome.drawMicroDiamond(g, rx + rw - 8, ry + 10, SleeperModalChrome.BRASS_HI);
            }
        }

        private int getRoleColor() {
            if ("knight".equals(role.identifier().getPath())) {
                return 0xFF4A90E2;
            }
            return role.getColor();
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            GamblerScreen.this.onRoleSelected(role);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            narrationElementOutput.add(NarratedElementType.TITLE, getMessage());
            if (role.equals(selectedRole)) {
                narrationElementOutput.add(NarratedElementType.HINT,
                        Component.translatable("screen.noellesroles.gambler.narration.selected"));
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (this.active && this.visible && this.isValidClickButton(button) && this.clicked(mouseX, mouseY)) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                this.onClick(mouseX, mouseY);
                return true;
            }
            return false;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchWidget != null && searchWidget.isFocused()) {
            if (searchWidget.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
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
        if (roleCardWidgets.isEmpty()) {
            return;
        }
        int currentIndex = -1;
        for (int i = 0; i < roleCardWidgets.size(); i++) {
            if (roleCardWidgets.get(i).role.equals(selectedRole)) {
                currentIndex = i;
                break;
            }
        }
        int newIndex = currentIndex + delta;
        if (newIndex < 0) {
            if (prevPageButton != null && prevPageButton.isActive()) {
                prevPageButton.onClick(0, 0);
                newIndex = roleCardWidgets.size() - 1;
            } else {
                newIndex = 0;
            }
        }
        if (newIndex >= roleCardWidgets.size()) {
            if (nextPageButton != null && nextPageButton.isActive()) {
                newIndex = 0;
                nextPageButton.onClick(0, 0);
            } else {
                newIndex = roleCardWidgets.size() - 1;
            }
        }
        if (newIndex >= 0 && newIndex < roleCardWidgets.size()) {
            selectedRole = roleCardWidgets.get(newIndex).role;
        }
    }
}
