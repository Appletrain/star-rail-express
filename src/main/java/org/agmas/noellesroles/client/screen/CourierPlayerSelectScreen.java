// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.TargetSelectionFilter;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.PlayerModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.packet.CourierMailSendC2SPacket;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class CourierPlayerSelectScreen extends Screen {
    private final InteractionHand hand;
    private final String message;
    private final int effect;
    private final int itemSlot;

    private final List<PlayerEntry> allCandidates = new ArrayList<>();
    private final List<PlayerEntry> filteredCandidates = new ArrayList<>();
    private float[] hoverProgress = new float[0];
    private long lastHoverFrameMs = -1L;

    private @Nullable EditBox searchWidget;
    private @Nullable String searchContent;
    private boolean searchNoMatch;
    private int focusedIndex = -1;
    private boolean transitionInitialized = false;

    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController playerScroll = new ScrollController();
    private @Nullable PlayerModalLayout layout;

    private record PlayerEntry(UUID uuid, String name, ResourceLocation skin) {
    }

    public CourierPlayerSelectScreen(InteractionHand hand, String message, int effect, int itemSlot) {
        super(Component.translatable("screen.noellesroles.courier.select_player"));
        this.hand = hand;
        this.message = message;
        this.effect = effect;
        this.itemSlot = itemSlot;
    }

    public ModalTransition modalTransition() {
        return modalTransition;
    }

    public void seekModalTransitionForAudit(float normalizedPhase, boolean exiting) {
        SleeperModalChrome.registerActiveTransition(modalTransition);
        modalTransition.seekForAudit(normalizedPhase, exiting);
    }

    private void requestClose() {
        if (searchWidget != null) {
            searchWidget.setFocused(false);
        }
        setFocused(null);
        if (SleeperModalChrome.isMotionDisabled()) {
            onClose();
            return;
        }
        if (modalTransition.isClosing()) {
            modalTransition.forceFinishClose();
            return;
        }
        modalTransition.beginClose(this::onClose, false);
    }

    @Override
    protected void init() {
        super.init();
        if (!transitionInitialized) {
            transitionInitialized = true;
            if (!modalTransition.isAuditFrozen()) {
                modalTransition.open(SleeperModalChrome.isLowMotion());
            }
        }
        SleeperModalChrome.registerActiveTransition(modalTransition);
        clearWidgets();
        searchWidget = null;
        allCandidates.clear();
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            onClose();
            return;
        }
        if (minecraft.getConnection() != null) {
            for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
                UUID id = info.getProfile().getId();
                if (TargetSelectionFilter.isClientUuidBlocked(id)) {
                    continue;
                }
                ResourceLocation skin = info.getSkin() != null
                        ? info.getSkin().texture()
                        : DefaultPlayerSkin.get(id).texture();
                String name = info.getProfile().getName() != null ? info.getProfile().getName() : "";
                allCandidates.add(new PlayerEntry(id, name, skin));
            }
        }
        allCandidates.sort(Comparator.comparing(e -> e.name, String.CASE_INSENSITIVE_ORDER));
        playerScroll.reset();
        focusedIndex = -1;
        refreshCandidates(searchContent);
    }

    private void onSearchChanged(String text) {
        searchContent = (text == null || text.isEmpty()) ? null : text;
        playerScroll.reset();
        focusedIndex = -1;
        refreshCandidates(searchContent);
    }

    private void refreshCandidates(@Nullable String query) {
        filteredCandidates.clear();
        if (query != null && !query.trim().isEmpty()) {
            for (PlayerEntry e : allCandidates) {
                if (PinYinUtils.matches(query, e.name)) {
                    filteredCandidates.add(e);
                }
            }
        } else {
            filteredCandidates.addAll(allCandidates);
        }

        hoverProgress = new float[filteredCandidates.size()];
        searchNoMatch = filteredCandidates.isEmpty() && !allCandidates.isEmpty()
                && query != null && !query.trim().isEmpty();

        int anchorCount = Math.max(1, Math.max(allCandidates.size(), filteredCandidates.size()));
        layout = SleeperModalChrome.solvePlayerModalLayout(width, height, anchorCount, false, false, false);
        if (!filteredCandidates.isEmpty() && filteredCandidates.size() <= 8) {
            PlayerModalLayout sub = SleeperModalChrome.solvePlayerModalLayout(
                    width, height, filteredCandidates.size(), false, false, false);
            if (sub.modal().w() <= layout.modal().w()) {
                int centeredStart = layout.viewport().x()
                        + Math.max(0, (layout.viewport().w() - sub.contentWidth()) / 2);
                layout = new PlayerModalLayout(
                        layout.modal(), layout.header(), layout.closeBtn(),
                        null, null, null,
                        layout.searchWell(), layout.searchEditBox(), layout.searchClearHit(),
                        layout.tray(), layout.viewport(), layout.progressRail(), layout.footer(),
                        sub.rows(), sub.visibleWholeCols(), false, sub.contentWidth(), centeredStart, layout.viewport().y()
                );
            }
        }

        if (searchWidget == null) {
            searchWidget = SleeperModalChrome.createSearchEditBox(
                    font, layout.searchEditBox(), Component.translatable("screen.noellesroles.search.placeholder"));
            if (searchContent != null && !searchContent.isEmpty()) {
                searchWidget.setValue(searchContent);
            }
            searchWidget.setResponder(this::onSearchChanged);
            addWidget(searchWidget);
        } else {
            searchWidget.setX(layout.searchEditBox().x());
            searchWidget.setY(layout.searchEditBox().y());
            searchWidget.setWidth(layout.searchEditBox().w());
            searchWidget.setHeight(layout.searchEditBox().h());
        }
        playerScroll.clampToMax(layout.maxScrollX());
    }

    private void sendTo(UUID target) {
        if (TargetSelectionFilter.isClientUuidBlocked(target)) {
            return;
        }
        byte[] msgBytes = message.getBytes(StandardCharsets.UTF_8);
        ClientPlayNetworking.send(new CourierMailSendC2SPacket(
                hand == InteractionHand.MAIN_HAND, target, msgBytes, effect, itemSlot));
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Util.getMillis();
        modalTransition.update(now, SleeperModalChrome.isLowMotion());
        if (modalTransition.isCloseCompleted()) {
            return;
        }
        SleeperModalChrome.drawBackdrop(g, width, height, modalTransition);
        if (layout == null) {
            return;
        }

        playerScroll.update(now, layout.maxScrollX(), SleeperModalChrome.isLowMotion(),
                SleeperModalChrome.PLAYER_CARD_W + SleeperModalChrome.PLAYER_GAP_X);
        float dt = lastHoverFrameMs < 0L ? 0.0f : Mth.clamp((now - lastHoverFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastHoverFrameMs = now;

        PlayerEntry hoveredEntry = null;
        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(g, font, layout.modal(), layout.closeBtn(), title, false, mouseX, mouseY);
            SleeperModalChrome.drawSearchWell(g, font, layout.searchWell(), layout.searchClearHit(),
                    searchWidget, searchNoMatch, mouseX, mouseY);
            if (searchWidget != null && modalTransition.alpha() >= 0.08f) {
                searchWidget.render(g, mouseX, mouseY, delta);
            }
            SleeperModalChrome.drawRecessedTray(g, layout.tray());

            SleeperModalChrome.Rect vp = layout.viewport();
            String recipientBadge = Component.translatable("screen.noellesroles.modal.badge.recipient").getString();

            SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y() - 3, vp.right(), vp.bottom() + 2);
            if (filteredCandidates.isEmpty()) {
                String empty = Component.translatable("screen.noellesroles.search.empty").getString();
                NocturnalUiMotion.drawSafeString(g, font, empty,
                        vp.x() + (vp.w() - font.width(empty)) / 2,
                        vp.y() + (vp.h() - 8) / 2, SleeperModalChrome.TEXT_MUTED, false);
            } else {
                int visOrder = 0;
                for (int i = 0; i < filteredCandidates.size(); i++) {
                    PlayerEntry e = filteredCandidates.get(i);
                    int x = layout.cardX(i, playerScroll.offset());
                    int y = layout.cardY(i);
                    if (x + SleeperModalChrome.PLAYER_CARD_W < vp.x() || x > vp.right()) {
                        continue;
                    }
                    boolean mouseHov = !modalTransition.isClosing()
                            && vp.contains(mouseX, mouseY)
                            && mouseX >= x && mouseX < x + SleeperModalChrome.PLAYER_CARD_W
                            && mouseY >= y && mouseY < y + SleeperModalChrome.PLAYER_CARD_H;
                    boolean activeHov = mouseHov || i == focusedIndex;
                    if (i < hoverProgress.length) {
                        hoverProgress[i] = SleeperModalChrome.isLowMotion()
                                ? (activeHov ? 1.0f : 0.0f)
                                : Mth.lerp(1.0f - (float) Math.exp(-20.0f * dt), hoverProgress[i], activeHov ? 1.0f : 0.0f);
                    }
                    float lift = (i < hoverProgress.length && !SleeperModalChrome.isLowMotion())
                            ? hoverProgress[i] * 2.0f : 0.0f;
                    int badgeColor = activeHov ? SleeperModalChrome.BRASS_HI : 0xFF7B859E;
                    boolean selected = i == focusedIndex;
                    SleeperModalChrome.renderStaggeredCard(g, modalTransition, visOrder++, () ->
                            SleeperModalChrome.drawPlayerCard(
                                    g, font, x, y, SleeperModalChrome.PLAYER_CARD_W, SleeperModalChrome.PLAYER_CARD_H,
                                    e.skin, e.name, recipientBadge, badgeColor, activeHov, selected, false, lift
                            )
                    );
                    if (mouseHov) {
                        hoveredEntry = e;
                    }
                }
            }
            g.disableScissor();

            if (layout.horizontalScroll()) {
                SleeperModalChrome.drawHorizontalScrollChrome(g, font, vp, layout.progressRail(),
                        playerScroll.offset(), layout.maxScrollX(), layout.contentWidth(), mouseX, mouseY);
            }
            SleeperModalChrome.drawFooterPreviewBar(g, font, layout.footer(), null, null,
                    Component.translatable("screen.noellesroles.modal.hint.player"));
        } finally {
            SleeperModalChrome.endModalContent(g);
        }

        if (!modalTransition.isClosing() && modalTransition.alpha() >= 0.85f
                && hoveredEntry != null && !hoveredEntry.name.isEmpty()) {
            g.renderTooltip(font, Component.literal(hoveredEntry.name), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (layout != null && layout.horizontalScroll()) {
            double delta = Math.abs(scrollX) > Math.abs(scrollY) ? scrollX : scrollY;
            float step = (SleeperModalChrome.PLAYER_CARD_W + SleeperModalChrome.PLAYER_GAP_X) * 1.8f;
            if (playerScroll.scrollBy(delta, step, layout.maxScrollX(), Util.getMillis())) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0 && layout != null) {
            if (layout.closeBtn().contains(mx, my)) {
                requestClose();
                return true;
            }
            if (modalTransition.isClosing()) {
                return true;
            }
            if (searchWidget != null && !searchWidget.getValue().isEmpty()
                    && layout.searchClearHit().contains(mx, my)) {
                searchWidget.setValue("");
                setFocused(searchWidget);
                return true;
            }
            if (layout.searchWell().contains(mx, my) && searchWidget != null) {
                setFocused(searchWidget);
                searchWidget.setFocused(true);
            }
            SleeperModalChrome.Rect vp = layout.viewport();
            if (layout.horizontalScroll()) {
                float step = (SleeperModalChrome.PLAYER_CARD_W + SleeperModalChrome.PLAYER_GAP_X) * 2.0f;
                if (playerScroll.offset() > 1.0f && mx >= vp.x() && mx <= vp.x() + 12
                        && my >= vp.y() && my <= vp.bottom()) {
                    playerScroll.scrollBy(1.0, step, layout.maxScrollX(), Util.getMillis());
                    return true;
                }
                if (playerScroll.offset() < layout.maxScrollX() - 1.0f
                        && mx >= vp.right() - 12 && mx <= vp.right()
                        && my >= vp.y() && my <= vp.bottom()) {
                    playerScroll.scrollBy(-1.0, step, layout.maxScrollX(), Util.getMillis());
                    return true;
                }
                if (playerScroll.mouseClickedTrack(mx, my, layout.progressRail(), true,
                        vp.w(), layout.contentWidth())) {
                    return true;
                }
            }
            if (vp.contains(mx, my)) {
                for (int i = 0; i < filteredCandidates.size(); i++) {
                    int x = layout.cardX(i, playerScroll.offset());
                    int y = layout.cardY(i);
                    if (mx >= x && mx < x + SleeperModalChrome.PLAYER_CARD_W
                            && my >= y && my < y + SleeperModalChrome.PLAYER_CARD_H) {
                        sendTo(filteredCandidates.get(i).uuid);
                        return true;
                    }
                }
            }
        }
        return !modalTransition.isClosing() && super.mouseClicked(mx, my, btn);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (layout != null && layout.horizontalScroll()
                && playerScroll.mouseDraggedTrack(mx, my, layout.progressRail(), true,
                layout.viewport().w(), layout.contentWidth())) {
            return true;
        }
        return super.mouseDragged(mx, my, btn, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int btn) {
        playerScroll.mouseReleased();
        return super.mouseReleased(mx, my, btn);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestClose();
            return true;
        }
        if (modalTransition.isClosing()) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (focusedIndex >= 0 && focusedIndex < filteredCandidates.size()) {
                sendTo(filteredCandidates.get(focusedIndex).uuid);
                return true;
            } else if (filteredCandidates.size() == 1) {
                sendTo(filteredCandidates.get(0).uuid);
                return true;
            }
        }
        boolean searchBlocksHoriz = searchWidget != null && searchWidget.isFocused() && !searchWidget.getValue().isEmpty()
                && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
                || keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END);
        if (!searchBlocksHoriz && layout != null && !filteredCandidates.isEmpty()) {
            int span = layout.horizontalScroll() ? layout.rows() : Math.max(1, layout.visibleWholeCols());
            int next = SleeperModalChrome.moveGridFocus(focusedIndex, filteredCandidates.size(), span,
                    keyCode, layout.horizontalScroll());
            if (next >= 0) {
                focusedIndex = next;
                if (layout.horizontalScroll()) {
                    int col = focusedIndex / layout.rows();
                    float x0 = col * (SleeperModalChrome.PLAYER_CARD_W + SleeperModalChrome.PLAYER_GAP_X);
                    playerScroll.ensureVisible(x0, x0 + SleeperModalChrome.PLAYER_CARD_W,
                            layout.viewport().w(), layout.maxScrollX());
                }
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_SLASH && searchWidget != null && !searchWidget.isFocused()) {
            setFocused(searchWidget);
            searchWidget.setFocused(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
