// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.RoleModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.packet.MafiaActionC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GodfatherRecruitScreen extends Screen {
    private final List<SRERole> familyRoles = new ArrayList<>();
    private final List<SRERole> filteredRoles = new ArrayList<>();
    private float[] hoverProgress = new float[0];
    private long lastHoverFrameMs = -1L;

    private @Nullable EditBox searchWidget;
    private @Nullable String searchContent;
    private @Nullable SleeperButton cancelButton;
    private boolean searchNoMatch;
    private int focusedIndex = -1;
    private boolean transitionInitialized = false;

    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController roleScroll = new ScrollController();
    private @Nullable RoleModalLayout layout;

    public GodfatherRecruitScreen() {
        super(Component.translatable("screen.noellesroles.godfather.recruit"));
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
        cancelButton = null;
        familyRoles.clear();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role != null && role.isMafiaTeam() && !role.identifier().equals(ModRoles.GODFATHER.identifier())) {
                familyRoles.add(role);
            }
        }
        familyRoles.sort(Comparator.comparing(r -> r.identifier().getPath()));
        roleScroll.reset();
        focusedIndex = -1;
        refreshRoles(searchContent);
    }

    private void onSearchChanged(String text) {
        searchContent = (text == null || text.isEmpty()) ? null : text;
        roleScroll.reset();
        focusedIndex = -1;
        refreshRoles(searchContent);
    }

    private void refreshRoles(@Nullable String query) {
        filteredRoles.clear();
        for (SRERole role : familyRoles) {
            String roleName = RoleUtils.getRoleName(role).getString();
            String roleId = role.identifier().toString();
            if (PinYinUtils.matches(query, roleName, roleId)) {
                filteredRoles.add(role);
            }
        }
        hoverProgress = new float[filteredRoles.size()];
        searchNoMatch = filteredRoles.isEmpty() && !familyRoles.isEmpty();

        int prefCols = familyRoles.size() <= 4 ? 2 : 3;
        layout = SleeperModalChrome.solveRoleModalLayout(width, height,
                Math.max(familyRoles.size(), filteredRoles.size()), false, false, true, prefCols);

        if (searchWidget == null && layout.searchEditBox() != null) {
            searchWidget = SleeperModalChrome.createSearchEditBox(
                    font, layout.searchEditBox(), Component.translatable("screen.noellesroles.search.placeholder"));
            if (searchContent != null && !searchContent.isEmpty()) {
                searchWidget.setValue(searchContent);
            }
            searchWidget.setResponder(this::onSearchChanged);
            addWidget(searchWidget);
        } else if (searchWidget != null && layout.searchEditBox() != null) {
            searchWidget.setX(layout.searchEditBox().x());
            searchWidget.setY(layout.searchEditBox().y());
            searchWidget.setWidth(layout.searchEditBox().w());
            searchWidget.setHeight(layout.searchEditBox().h());
        }

        int btnW = Math.min(108, layout.footer().w() - 16);
        int btnX = layout.footer().x() + (layout.footer().w() - btnW) / 2;
        int btnY = layout.footer().bottom() - 17;
        if (cancelButton == null) {
            cancelButton = new SleeperButton(btnX, btnY, btnW, 17, CommonComponents.GUI_CANCEL, false, btn -> requestClose());
            addWidget(cancelButton);
        } else {
            cancelButton.setX(btnX);
            cancelButton.setY(btnY);
            cancelButton.setWidth(btnW);
        }
        roleScroll.clampToMax(layout.maxScrollY());
    }

    private void sendRecruit(String rolePath) {
        Minecraft client = Minecraft.getInstance();
        if (client.crosshairPickEntity instanceof Player target && client.player != null) {
            ClientPlayNetworking.send(new MafiaActionC2SPacket(
                    MafiaActionC2SPacket.RECRUIT_ROLE, target.getUUID(), rolePath));
        }
        onClose();
    }

    private static Component resolveRecruitLabel(SRERole role) {
        var id = role.identifier();
        String explicitKey = "announcement.star.role." + id.getNamespace() + "." + id.getPath();
        if (net.minecraft.locale.Language.getInstance().has(explicitKey)) {
            return Component.translatable(explicitKey);
        }
        return RoleUtils.getRoleName(role);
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

        roleScroll.update(now, layout.maxScrollY(), SleeperModalChrome.isLowMotion(), 0.0f);
        float dt = lastHoverFrameMs < 0L ? 0.0f : Mth.clamp((now - lastHoverFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastHoverFrameMs = now;

        Component headerTitle = title;
        if (minecraft != null && minecraft.crosshairPickEntity instanceof Player target) {
            headerTitle = Component.literal(title.getString() + " · " + target.getName().getString());
        }

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            SleeperModalChrome.drawModalFrame(g, font, layout.modal(), layout.closeBtn(), headerTitle, false, mouseX, mouseY);
            if (layout.searchWell() != null && layout.searchClearHit() != null) {
                SleeperModalChrome.drawSearchWell(g, font, layout.searchWell(), layout.searchClearHit(),
                        searchWidget, searchNoMatch, mouseX, mouseY);
            }
            if (searchWidget != null && modalTransition.alpha() >= 0.08f) {
                searchWidget.render(g, mouseX, mouseY, delta);
            }
            SleeperModalChrome.drawRecessedTray(g, layout.tray());

            SleeperModalChrome.Rect vp = layout.viewport();
            SRERole previewRole = null;
            SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y() - 2, vp.right(), vp.bottom() + 2);
            if (filteredRoles.isEmpty()) {
                String empty = Component.translatable("screen.noellesroles.search.empty").getString();
                NocturnalUiMotion.drawSafeString(g, font, empty,
                        vp.x() + (vp.w() - font.width(empty)) / 2,
                        vp.y() + (vp.h() - 8) / 2, SleeperModalChrome.TEXT_MUTED, false);
            } else {
                int visOrder = 0;
                for (int i = 0; i < filteredRoles.size(); i++) {
                    SRERole role = filteredRoles.get(i);
                    int x = layout.stubX(i);
                    int y = layout.stubY(i, roleScroll.offset());
                    if (y + SleeperModalChrome.ROLE_STUB_H < vp.y() - 2 || y > vp.bottom() + 2) {
                        continue;
                    }
                    boolean mouseHov = !modalTransition.isClosing()
                            && vp.contains(mouseX, mouseY)
                            && mouseX >= x && mouseX < x + SleeperModalChrome.ROLE_STUB_W
                            && mouseY >= y && mouseY < y + SleeperModalChrome.ROLE_STUB_H;
                    boolean activeHov = mouseHov || i == focusedIndex;
                    if (i < hoverProgress.length) {
                        hoverProgress[i] = SleeperModalChrome.isLowMotion()
                                ? (activeHov ? 1.0f : 0.0f)
                                : Mth.lerp(1.0f - (float) Math.exp(-20.0f * dt), hoverProgress[i], activeHov ? 1.0f : 0.0f);
                    }
                    float ht = i < hoverProgress.length ? hoverProgress[i] : 0.0f;
                    boolean selected = i == focusedIndex;
                    Component label = resolveRecruitLabel(role);
                    SleeperModalChrome.renderStaggeredCard(g, modalTransition, visOrder++, () ->
                            SleeperModalChrome.drawRoleStubCard(
                                    g, font, x, y, SleeperModalChrome.ROLE_STUB_W, SleeperModalChrome.ROLE_STUB_H,
                                    role, label, activeHov, selected, ht
                            )
                    );
                    if (mouseHov) {
                        previewRole = role;
                    }
                }
            }
            g.disableScissor();

            if (previewRole == null && focusedIndex >= 0 && focusedIndex < filteredRoles.size()) {
                previewRole = filteredRoles.get(focusedIndex);
            }
            SleeperModalChrome.drawVerticalScrollChrome(g, vp, layout.scrollbarRail(),
                    roleScroll.offset(), layout.maxScrollY(), layout.contentHeight(), mouseX, mouseY);

            SleeperModalChrome.Rect previewStrip = new SleeperModalChrome.Rect(
                    layout.footer().x(), layout.footer().y(), layout.footer().w(), 15);
            SleeperModalChrome.drawFooterPreviewBar(g, font, previewStrip, previewRole, null,
                    Component.translatable("screen.noellesroles.modal.hint.role_simple"));

            if (cancelButton != null) {
                cancelButton.render(g, mouseX, mouseY, delta);
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (modalTransition.isClosing()) {
            return true;
        }
        if (layout != null) {
            double delta = scrollY != 0.0 ? scrollY : scrollX;
            float step = (SleeperModalChrome.ROLE_STUB_H + SleeperModalChrome.ROLE_GAP_Y) * 1.6f;
            if (roleScroll.scrollBy(delta, step, layout.maxScrollY(), Util.getMillis())) {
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
            if (cancelButton != null && cancelButton.isMouseOver(mx, my)) {
                requestClose();
                return true;
            }
            if (modalTransition.isClosing()) {
                return true;
            }
            if (searchWidget != null && !searchWidget.getValue().isEmpty()
                    && layout.searchClearHit() != null && layout.searchClearHit().contains(mx, my)) {
                searchWidget.setValue("");
                setFocused(searchWidget);
                return true;
            }
            if (layout.searchWell() != null && layout.searchWell().contains(mx, my) && searchWidget != null) {
                setFocused(searchWidget);
                searchWidget.setFocused(true);
            }
            if (roleScroll.mouseClickedTrack(mx, my, layout.scrollbarRail(), false,
                    layout.viewport().h(), layout.contentHeight())) {
                return true;
            }
            if (layout.viewport().contains(mx, my)) {
                for (int i = 0; i < filteredRoles.size(); i++) {
                    int x = layout.stubX(i);
                    int y = layout.stubY(i, roleScroll.offset());
                    if (mx >= x && mx < x + SleeperModalChrome.ROLE_STUB_W
                            && my >= y && my < y + SleeperModalChrome.ROLE_STUB_H) {
                        sendRecruit(filteredRoles.get(i).identifier().toString());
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
        if (layout != null && roleScroll.mouseDraggedTrack(mx, my, layout.scrollbarRail(), false,
                layout.viewport().h(), layout.contentHeight())) {
            return true;
        }
        return super.mouseDragged(mx, my, btn, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int btn) {
        roleScroll.mouseReleased();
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
            if (focusedIndex >= 0 && focusedIndex < filteredRoles.size()) {
                sendRecruit(filteredRoles.get(focusedIndex).identifier().toString());
                return true;
            } else if (filteredRoles.size() == 1) {
                sendRecruit(filteredRoles.get(0).identifier().toString());
                return true;
            }
        }
        boolean searchBlocksHoriz = searchWidget != null && searchWidget.isFocused() && !searchWidget.getValue().isEmpty()
                && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
                || keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END);
        if (!searchBlocksHoriz && layout != null && !filteredRoles.isEmpty()) {
            int next = SleeperModalChrome.moveGridFocus(focusedIndex, filteredRoles.size(),
                    layout.columns(), keyCode, false);
            if (next >= 0) {
                focusedIndex = next;
                int row = focusedIndex / layout.columns();
                float y0 = row * (SleeperModalChrome.ROLE_STUB_H + SleeperModalChrome.ROLE_GAP_Y);
                roleScroll.ensureVisible(y0, y0 + SleeperModalChrome.ROLE_STUB_H,
                        layout.viewport().h(), layout.maxScrollY());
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
