// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.gamemode;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.network.gamemode.RoleDraftSelectC2SPayload;
import io.wifi.starrailexpress.network.gamemode.RoleDraftSyncS2CPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.utils.RoleUtils;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public class RoleDraftScreen extends Screen {
    private static final int CARD_W = 86;
    private static final int CARD_H = 30;
    private static final int CARD_GAP = 6;

    private RoleDraftSyncS2CPayload state;
    private EditBox searchBox;
    private String searchQuery = "";
    private final List<CardEntry> filteredCards = new ArrayList<>();
    private float roleScroll = 0f;
    private float playerScroll = 0f;
    private CardEntry hoveredCard = null;
    private boolean showIntroOverlay = false;
    private CardEntry inspectedCard = null;

    private record CardEntry(String roleId, Component label, int accentColor, boolean isRandom) {
    }

    public RoleDraftScreen(RoleDraftSyncS2CPayload initialState) {
        super(resolveTitle(initialState));
        this.state = initialState;
    }

    private static Component resolveTitle(RoleDraftSyncS2CPayload s) {
        if (s != null && "role_pick".equals(s.modePath())) {
            return Component.translatable("gui.sre.gamemode.custom.title");
        }
        return Component.translatable("gui.sre.role_rotation.title");
    }

    public void applySync(RoleDraftSyncS2CPayload updated) {
        this.state = updated;
        rebuildCards();
    }

    private boolean isRotationMode() {
        return state != null && "role_rotation".equals(state.modePath());
    }

    private boolean canLocalPlayerSelectNow() {
        if (state == null || state.adjustPhase()) {
            return false;
        }
        if (isRotationMode()) {
            return state.localPlayerIndex() >= 0 && state.localPlayerIndex() == state.currentTurnIndex();
        }
        return true;
    }

    @Override
    protected void init() {
        super.init();
        int panelW = Math.min(480, this.width - 24);
        int panelX = (this.width - panelW) / 2;
        int gridLeft = isRotationMode() ? panelX + 136 : panelX + 14;
        int gridW = isRotationMode() ? (panelW - 150) : (panelW - 28);

        this.searchBox = new EditBox(this.font, gridLeft, 50, Math.min(180, gridW), 16, Component.literal("Search"));
        this.searchBox.setMaxLength(48);
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setHint(Component.literal("搜索职业 / 拼音...").withStyle(ChatFormatting.DARK_GRAY));
        this.searchBox.setResponder(text -> {
            this.searchQuery = text == null ? "" : text.trim();
            this.roleScroll = 0f;
            rebuildCards();
        });
        this.addRenderableWidget(this.searchBox);
        rebuildCards();
    }

    private void rebuildCards() {
        filteredCards.clear();
        if (state == null) {
            return;
        }
        String q = searchQuery.toLowerCase(Locale.ROOT);
        if (state.allowRandom() && (q.isEmpty() || "random".contains(q) || "随机".contains(q))) {
            filteredCards.add(new CardEntry("random",
                    Component.translatable("gui.sre.role_rotation.random"),
                    0xFFD8AA3E,
                    true));
        }
        for (String idStr : state.candidateRoleIds()) {
            ResourceLocation id = ResourceLocation.tryParse(idStr);
            if (id == null) {
                continue;
            }
            SRERole role = TMMRoles.ROLES.get(id);
            Component name = role != null ? RoleUtils.getRoleName(role) : Component.literal(id.getPath());
            String plain = name.getString();
            if (!q.isEmpty()) {
                boolean match = plain.toLowerCase(Locale.ROOT).contains(q)
                        || idStr.toLowerCase(Locale.ROOT).contains(q)
                        || PinYinUtils.contains(q, plain);
                if (!match) {
                    continue;
                }
            }
            int color = role != null ? (0xFF000000 | (role.color() & 0xFFFFFF)) : 0xFF8899AA;
            filteredCards.add(new CardEntry(idStr, name, color, false));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xB8090D16);
        if (state == null) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        int panelW = Math.min(480, this.width - 24);
        int panelH = Math.min(310, this.height - 20);
        int panelX = (this.width - panelW) / 2;
        int panelY = 12;

        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE121826);
        g.renderOutline(panelX, panelY, panelW, panelH, 0xFF344563);

        // Header
        Component title = resolveTitle(state).copy().withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD);
        g.drawString(this.font, title, panelX + 14, panelY + 10, 0xFFFFFFFF);

        Component timerText = isRotationMode()
                ? Component.translatable("gui.sre.role_rotation.current_turn",
                        state.currentTurnIndex() + 1, Math.max(1, state.players().size()))
                        .append(Component.literal("  (" + state.remainingSeconds() + "s)").withStyle(ChatFormatting.AQUA))
                : Component.translatable("gui.sre.gamemode.custom.subtitle", state.remainingSeconds());
        g.drawString(this.font, timerText,
                panelX + panelW - 14 - this.font.width(timerText), panelY + 10, 0xFFE6EDF7);

        String ownSelectionId = "";
        if (state.localPlayerIndex() >= 0 && state.localPlayerIndex() < state.players().size()) {
            ownSelectionId = state.players().get(state.localPlayerIndex()).visibleRoleId();
        }
        Component subStatus;
        if (!ownSelectionId.isEmpty()) {
            ResourceLocation parsed = ResourceLocation.tryParse(ownSelectionId);
            Component pickedName = parsed != null ? RoleUtils.getRoleName(parsed) : Component.literal(ownSelectionId);
            subStatus = Component.translatable("gui.sre.role_rotation.you_selected", pickedName)
                    .withStyle(ChatFormatting.GREEN);
        } else if (canLocalPlayerSelectNow()) {
            subStatus = Component.translatable("gui.sre.role_rotation.select_title").withStyle(ChatFormatting.YELLOW);
        } else {
            subStatus = Component.translatable("gui.sre.role_rotation.waiting").withStyle(ChatFormatting.GRAY);
        }
        g.drawString(this.font, subStatus, panelX + 14, panelY + 24, 0xFFFFFFFF);

        // Left player order column for Role Rotation
        if (isRotationMode()) {
            int listX = panelX + 12;
            int listY = panelY + 42;
            int listW = 114;
            int listH = panelH - 64;
            g.fill(listX, listY, listX + listW, listY + listH, 0xCC0C101A);
            g.renderOutline(listX, listY, listW, listH, 0xFF28344A);
            g.drawString(this.font, Component.translatable("gui.sre.role_rotation.player_list"),
                    listX + 6, listY + 5, 0xFFAAB8D0);

            int rowStart = listY + 20;
            int maxRows = Math.max(1, (listH - 24) / 18);
            int startIdx = Mth.clamp((int) playerScroll, 0, Math.max(0, state.players().size() - maxRows));
            for (int i = 0; i < maxRows && (startIdx + i) < state.players().size(); i++) {
                int idx = startIdx + i;
                RoleDraftSyncS2CPayload.PlayerSlot slot = state.players().get(idx);
                int ry = rowStart + i * 18;
                boolean isCurrent = idx == state.currentTurnIndex();
                boolean isMe = idx == state.localPlayerIndex();
                int bg = isCurrent ? 0x883A527A : (isMe ? 0x5522364F : 0x33161D2B);
                g.fill(listX + 4, ry, listX + listW - 4, ry + 16, bg);
                String prefix = "#" + (idx + 1) + " ";
                String statusMark = slot.hasSelected() ? " ✓" : (isCurrent ? " ◀" : "");
                String display = this.font.plainSubstrByWidth(prefix + slot.name(), listW - 24) + statusMark;
                int textCol = slot.hasSelected() ? 0xFF7BE08A : (isCurrent ? 0xFFFFD966 : 0xFFD0D8E8);
                g.drawString(this.font, display, listX + 7, ry + 4, textCol, false);
            }
        }

        // Right / Main role card grid
        int gridLeft = isRotationMode() ? panelX + 136 : panelX + 14;
        int gridTop = panelY + 60;
        int gridW = isRotationMode() ? (panelW - 150) : (panelW - 28);
        int gridH = panelH - 82;
        if (this.searchBox != null) {
            this.searchBox.setX(gridLeft);
            this.searchBox.setY(panelY + 38);
            this.searchBox.setWidth(Math.min(180, gridW));
        }

        int cols = Math.max(1, (gridW + CARD_GAP) / (CARD_W + CARD_GAP));
        int totalRows = (filteredCards.size() + cols - 1) / cols;
        int visibleRows = Math.max(1, gridH / (CARD_H + CARD_GAP));
        int startRow = Mth.clamp((int) roleScroll, 0, Math.max(0, totalRows - visibleRows));

        hoveredCard = null;
        boolean interactive = canLocalPlayerSelectNow() && !showIntroOverlay;

        g.enableScissor(gridLeft, gridTop, gridLeft + gridW, gridTop + gridH);
        for (int r = 0; r < visibleRows + 1; r++) {
            int row = startRow + r;
            if (row >= totalRows) {
                break;
            }
            for (int c = 0; c < cols; c++) {
                int index = row * cols + c;
                if (index >= filteredCards.size()) {
                    break;
                }
                CardEntry card = filteredCards.get(index);
                int cx = gridLeft + c * (CARD_W + CARD_GAP);
                int cy = gridTop + r * (CARD_H + CARD_GAP);
                if (cy + CARD_H > gridTop + gridH + CARD_H) {
                    continue;
                }
                boolean hovered = mouseX >= cx && mouseX < cx + CARD_W
                        && mouseY >= Math.max(gridTop, cy) && mouseY < Math.min(gridTop + gridH, cy + CARD_H);
                if (hovered) {
                    hoveredCard = card;
                }
                int bg = hovered && interactive ? 0xEE26354F : 0xCC182233;
                g.fill(cx, cy, cx + CARD_W, cy + CARD_H, bg);
                g.fill(cx, cy, cx + 3, cy + CARD_H, card.accentColor());
                g.renderOutline(cx, cy, CARD_W, CARD_H, hovered ? card.accentColor() : 0xFF2D3B54);

                String truncated = this.font.plainSubstrByWidth(card.label().getString(), CARD_W - 10);
                g.drawString(this.font, truncated, cx + 7, cy + 6, card.accentColor(), false);

                Component hint = Component.translatable(card.isRandom()
                        ? "gui.sre.role_rotation.click_to_random"
                        : "gui.sre.role_rotation.click_to_select");
                String hintStr = this.font.plainSubstrByWidth(hint.getString(), CARD_W - 10);
                g.drawString(this.font, hintStr, cx + 7, cy + 18, interactive ? 0xFFAEC0DA : 0xFF647084, false);
            }
        }
        g.disableScissor();

        // Footer hints
        Component footer = Component.translatable("gui.sre.role_rotation.press_u_hint")
                .append(Component.literal("  ·  "))
                .append(Component.translatable("gui.sre.role_rotation.intro"));
        g.drawString(this.font, footer, panelX + 14, panelY + panelH - 15, 0xFF8FA1BC, false);

        super.render(g, mouseX, mouseY, partialTick);

        if (showIntroOverlay && inspectedCard != null && !inspectedCard.isRandom()) {
            renderIntroModal(g, panelX, panelY, panelW, panelH, inspectedCard);
        }
    }

    private void renderIntroModal(GuiGraphics g, int panelX, int panelY, int panelW, int panelH, CardEntry card) {
        int mw = Math.min(320, panelW - 32);
        int mh = Math.min(180, panelH - 40);
        int mx = panelX + (panelW - mw) / 2;
        int my = panelY + (panelH - mh) / 2;
        g.fill(mx, my, mx + mw, my + mh, 0xF6101622);
        g.renderOutline(mx, my, mw, mh, card.accentColor());
        g.drawString(this.font, card.label().copy().withStyle(ChatFormatting.BOLD), mx + 10, my + 10, card.accentColor());
        Component desc = RoleUtils.getRoleDescription(card.roleId());
        List<FormattedCharSequence> lines = this.font.split(desc, mw - 20);
        int maxLines = Math.max(1, (mh - 42) / 11);
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            g.drawString(this.font, lines.get(i), mx + 10, my + 26 + i * 11, 0xFFDCE4F2, false);
        }
        g.drawString(this.font, Component.literal("[U / ESC 关闭]"), mx + 10, my + mh - 14, 0xFF8899B0, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (showIntroOverlay) {
            showIntroOverlay = false;
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && hoveredCard != null && canLocalPlayerSelectNow() && state != null) {
            ClientPlayNetworking.send(new RoleDraftSelectC2SPayload(state.modePath(), hoveredCard.roleId()));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (state == null) {
            return false;
        }
        int panelW = Math.min(480, this.width - 24);
        int panelX = (this.width - panelW) / 2;
        if (isRotationMode() && mouseX < panelX + 132) {
            playerScroll = Math.max(0f, playerScroll - (float) scrollY);
            return true;
        }
        roleScroll = Math.max(0f, roleScroll - (float) scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (showIntroOverlay && (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_U)) {
            showIntroOverlay = false;
            return true;
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.searchBox.setFocused(false);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_U && hoveredCard != null && !hoveredCard.isRandom()) {
            inspectedCard = hoveredCard;
            showIntroOverlay = true;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
