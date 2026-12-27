// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.TargetSelectionFilter;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.PlayerModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.widget.MercenaryContractPlayerWidget;
import org.agmas.noellesroles.packet.MercenaryContractSignC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class MercenaryContractScreen extends Screen {
    private final List<MercenaryContractPlayerWidget> playerWidgets = new ArrayList<>();
    private @Nullable EditBox searchWidget;
    private @Nullable String searchContent;
    private boolean searchNoMatch;
    private int focusedIndex = -1;
    private boolean transitionInitialized = false;

    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController playerScroll = new ScrollController();
    private @Nullable PlayerModalLayout layout;

    public MercenaryContractScreen() {
        super(Component.translatable("screen.noellesroles.mercenary_contract.title"));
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
        playerWidgets.clear();
        searchWidget = null;
        focusedIndex = -1;
        playerScroll.reset();
        refreshPlayers(searchContent);
    }

    private void onSearchChanged(String text) {
        searchContent = (text == null || text.isEmpty()) ? null : text;
        playerScroll.reset();
        focusedIndex = -1;
        refreshPlayers(searchContent);
    }

    private void refreshPlayers(@Nullable String searchText) {
        for (var w : playerWidgets) {
            removeWidget(w);
        }
        playerWidgets.clear();
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            onClose();
            return;
        }
        List<PlayerInfo> allEligible = new ArrayList<>();
        if (minecraft.getConnection() != null) {
            allEligible.addAll(minecraft.getConnection().getOnlinePlayers());
        }
        allEligible.sort(Comparator.comparing(info -> info.getProfile().getName(), String.CASE_INSENSITIVE_ORDER));
        allEligible.removeIf(info -> info.getProfile().getId().equals(minecraft.player.getUUID())
                || TargetSelectionFilter.isClientUuidBlocked(info.getProfile().getId()));
        if (SREClient.gameComponent != null && minecraft.level != null) {
            allEligible.removeIf(info -> {
                var levelPlayer = minecraft.level.getPlayerByUUID(info.getProfile().getId());
                return levelPlayer != null && SREClient.gameComponent.isRole(levelPlayer, ModRoles.MERCENARY);
            });
        }

        List<PlayerInfo> candidates = new ArrayList<>();
        if (searchText != null && !searchText.isBlank()) {
            for (PlayerInfo info : allEligible) {
                if (PinYinUtils.matches(searchText, info.getProfile().getName())) {
                    candidates.add(info);
                }
            }
        } else {
            candidates.addAll(allEligible);
        }

        searchNoMatch = candidates.isEmpty() && !allEligible.isEmpty() && searchText != null && !searchText.isBlank();
        int anchorCount = Math.max(1, Math.max(allEligible.size(), candidates.size()));
        layout = SleeperModalChrome.solvePlayerModalLayout(width, height, anchorCount, false, true, false);
        if (!candidates.isEmpty() && candidates.size() <= 8) {
            PlayerModalLayout sub = SleeperModalChrome.solvePlayerModalLayout(width, height, candidates.size(), false, true, false);
            if (sub.modal().w() <= layout.modal().w()) {
                int centeredStart = layout.viewport().x()
                        + Math.max(0, (layout.viewport().w() - sub.contentWidth()) / 2);
                layout = new PlayerModalLayout(
                        layout.modal(), layout.header(), layout.closeBtn(),
                        null, null, layout.subtitle(),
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

        for (int i = 0; i < candidates.size(); i++) {
            int x = layout.cardX(i, playerScroll.offset());
            int y = layout.cardY(i);
            PlayerInfo playerInfo = candidates.get(i);
            UUID uuid = playerInfo.getProfile().getId();
            String name = playerInfo.getProfile().getName();
            ResourceLocation skin = DefaultPlayerSkin.get(uuid).texture();
            if (playerInfo.getSkin() != null) {
                skin = playerInfo.getSkin().texture();
            }
            var widget = new MercenaryContractPlayerWidget(
                    this, x, y, SleeperModalChrome.PLAYER_CARD_W, SleeperModalChrome.PLAYER_CARD_H, uuid, name, skin);
            widget.setClipBounds(layout.viewport());
            playerWidgets.add(widget);
            addWidget(widget);
        }
        playerScroll.clampToMax(layout.maxScrollX());
    }

    public void onPlayerSelected(UUID targetUuid, String targetName) {
        if (Minecraft.getInstance().player == null
                || TargetSelectionFilter.isClientUuidBlocked(targetUuid)) {
            return;
        }
        ClientPlayNetworking.send(new MercenaryContractSignC2SPacket(targetUuid));
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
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

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(g, font, layout.modal(), layout.closeBtn(),
                    Component.translatable("screen.noellesroles.mercenary_contract.title"), false, mouseX, mouseY);
            if (layout.subtitle() != null) {
                String sub = SleeperModalChrome.truncatePlain(
                        font,
                        TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.mercenary_contract.subtitle")),
                        layout.subtitle().w() - 4);
                NocturnalUiMotion.drawSafeString(g, font, sub,
                        layout.subtitle().x() + (layout.subtitle().w() - font.width(sub)) / 2,
                        layout.subtitle().y() + 2, SleeperModalChrome.TEXT_SECONDARY, false);
            }

            SleeperModalChrome.drawSearchWell(g, font, layout.searchWell(), layout.searchClearHit(),
                    searchWidget, searchNoMatch, mouseX, mouseY);
            if (searchWidget != null && modalTransition.alpha() >= 0.08f) {
                searchWidget.render(g, mouseX, mouseY, partialTick);
            }
            SleeperModalChrome.drawRecessedTray(g, layout.tray());

            SleeperModalChrome.Rect vp = layout.viewport();
            SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y() - 3, vp.right(), vp.bottom() + 2);
            if (playerWidgets.isEmpty()) {
                String empty = Component.translatable("screen.noellesroles.search.empty").getString();
                NocturnalUiMotion.drawSafeString(g, font, empty,
                        vp.x() + (vp.w() - font.width(empty)) / 2,
                        vp.y() + (vp.h() - 8) / 2, SleeperModalChrome.TEXT_MUTED, false);
            } else {
                int visOrder = 0;
                for (int i = 0; i < playerWidgets.size(); i++) {
                    MercenaryContractPlayerWidget w = playerWidgets.get(i);
                    w.setX(layout.cardX(i, playerScroll.offset()));
                    w.setY(layout.cardY(i));
                    w.setKeyboardFocused(i == focusedIndex);
                    if (w.getX() + w.getWidth() >= vp.x() && w.getX() <= vp.right()) {
                        SleeperModalChrome.renderStaggeredCard(g, modalTransition, visOrder++,
                                () -> w.render(g, mouseX, mouseY, partialTick));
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

        if (!modalTransition.isClosing() && modalTransition.alpha() >= 0.85f) {
            for (MercenaryContractPlayerWidget w : playerWidgets) {
                w.renderHoverTooltip(g, font, mouseX, mouseY);
            }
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
            if (layout.horizontalScroll()) {
                SleeperModalChrome.Rect vp = layout.viewport();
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
            if (focusedIndex >= 0 && focusedIndex < playerWidgets.size()) {
                playerWidgets.get(focusedIndex).onPress();
                return true;
            } else if (playerWidgets.size() == 1) {
                playerWidgets.get(0).onPress();
                return true;
            }
        }
        boolean searchBlocksHoriz = searchWidget != null && searchWidget.isFocused() && !searchWidget.getValue().isEmpty()
                && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
                || keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END);
        if (!searchBlocksHoriz && layout != null && !playerWidgets.isEmpty()) {
            int span = layout.horizontalScroll() ? layout.rows() : Math.max(1, layout.visibleWholeCols());
            int next = SleeperModalChrome.moveGridFocus(focusedIndex, playerWidgets.size(), span,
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
