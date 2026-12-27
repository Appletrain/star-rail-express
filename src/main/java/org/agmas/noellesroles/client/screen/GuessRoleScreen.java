// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TargetSelectionFilter;
import io.wifi.starrailexpress.client.gui.CrewTitleHelper;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.RoleFactionFilter;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.RoleModalLayout;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.TitledPlayerModalLayout;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.widget.ConspiratorRoleWidget;
import org.agmas.noellesroles.client.widget.GuessPlayerWidget;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class GuessRoleScreen extends Screen {
    private static final List<ResourceLocation> IGNORED_ROLE_IDS = Arrays.asList();

    public @Nullable Screen parent = null;
    public static Map<UUID, String> guessedRoles = new HashMap<>();
    public static ArrayList<PlayerInfo> allPlayers = new ArrayList<>();

    public static void clearData() {
        guessedRoles.clear();
        allPlayers.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getConnection() != null) {
            allPlayers.addAll(mc.getConnection().getListedOnlinePlayers());
        }
    }

    private int phase = 0;
    private @Nullable UUID selectedPlayer = null;
    private String selectedPlayerName = "";
    @Nullable EditBox searchWidget = null;
    @Nullable String searchContent = null;

    private List<PlayerInfo> players = new ArrayList<>();
    private List<SRERole> roles = new ArrayList<>();
    private final List<GuessPlayerWidget> playerWidgets = new ArrayList<>();
    private final List<ConspiratorRoleWidget> roleWidgets = new ArrayList<>();

    private RoleFactionFilter activeFaction = RoleFactionFilter.ALL;
    private final int[] factionCounts = new int[4];
    private boolean searchNoMatch = false;
    private int focusedIndex = -1;
    private boolean transitionInitialized = false;

    private final ModalTransition modalTransition = new ModalTransition();
    private final ScrollController playerScroll = new ScrollController();
    private final ScrollController roleScroll = new ScrollController();
    private @Nullable TitledPlayerModalLayout playerLayout;
    private @Nullable RoleModalLayout roleLayout;

    public GuessRoleScreen() {
        super(Component.translatable("screen.noellesroles.guess_role.title"));
    }

    public GuessRoleScreen(@Nullable Screen parent) {
        this();
        this.parent = parent;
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
        roleWidgets.clear();
        searchWidget = null;
        focusedIndex = -1;
        if (phase == 0) {
            playerScroll.reset();
            initPlayerSelection();
        } else {
            roleScroll.reset();
            initRoleSelection();
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    private void initPlayerSelection() {
        refreshPlayerSelection(searchContent);
    }

    private void onPlayerSearch(String text) {
        searchContent = (text == null || text.isEmpty()) ? null : text;
        playerScroll.reset();
        focusedIndex = -1;
        refreshPlayerSelection(searchContent);
    }

    private void refreshPlayerSelection(@Nullable String searchText) {
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            return;
        }
        if (minecraft.getConnection() != null) {
            var online = new ArrayList<>(minecraft.getConnection().getListedOnlinePlayers());
            for (PlayerInfo p : online) {
                boolean exists = false;
                for (PlayerInfo existing : allPlayers) {
                    if (existing.getProfile().getId().equals(p.getProfile().getId())) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    allPlayers.add(p);
                }
            }
        }
        players = new ArrayList<>(allPlayers);
        players.removeIf(p -> p.getProfile().getId().equals(minecraft.player.getUUID())
                || TargetSelectionFilter.isClientUuidBlocked(p.getProfile().getId()));
        players.sort(Comparator.comparing(p -> p.getProfile().getName(), String.CASE_INSENSITIVE_ORDER));

        List<PlayerInfo> filtered = new ArrayList<>();
        if (searchText != null && !searchText.trim().isEmpty()) {
            for (PlayerInfo p : players) {
                String pName = p.getProfile().getName();
                String titlePlain = CrewTitleHelper.extractPlainText(
                        CrewTitleHelper.resolveTeamTitle(p, p.getProfile().getId(), pName));
                String note = guessedRoles.get(p.getProfile().getId());
                if (PinYinUtils.matches(searchText, pName, titlePlain, note)) {
                    filtered.add(p);
                }
            }
        } else {
            filtered.addAll(players);
        }

        for (GuessPlayerWidget w : playerWidgets) {
            removeWidget(w);
        }
        playerWidgets.clear();

        searchNoMatch = filtered.isEmpty() && !players.isEmpty() && searchText != null && !searchText.trim().isEmpty();
        int anchorCount = Math.max(1, Math.max(players.size(), filtered.size()));
        playerLayout = SleeperModalChrome.solveTitledPlayerModalLayout(width, height, anchorCount, true, false, false);
        if (!filtered.isEmpty() && filtered.size() <= 8) {
            TitledPlayerModalLayout sub = SleeperModalChrome.solveTitledPlayerModalLayout(
                    width, height, filtered.size(), true, false, false);
            if (!sub.horizontalScroll()
                    && sub.modal().w() <= playerLayout.modal().w()
                    && sub.rows() <= playerLayout.rows()) {
                playerLayout = playerLayout.withCenteredSubset(sub);
            }
        }

        ensureSearchBox(playerLayout.searchEditBox(), this::onPlayerSearch);

        for (int i = 0; i < filtered.size(); i++) {
            int x = playerLayout.cardX(i, playerScroll.offset());
            int y = playerLayout.cardY(i);
            PlayerInfo p = filtered.get(i);
            String note = guessedRoles.get(p.getProfile().getId());
            GuessPlayerWidget widget = new GuessPlayerWidget(
                    this, x, y, playerLayout.cardW(), playerLayout.cardH(), p, note);
            widget.setClipBounds(playerLayout.viewport());
            playerWidgets.add(widget);
            addWidget(widget);
        }
        playerScroll.clampToMax(playerLayout.maxScrollX());
    }

    private void initRoleSelection() {
        roles = new ArrayList<>(Noellesroles.getAllRolesSorted(true));
        roles.add(0, null);
        roles.removeIf(r -> r != null && (IGNORED_ROLE_IDS.contains(r.identifier())
                || TargetSelectionFilter.isRoleProtected(r.identifier())));
        if (roles.isEmpty()) {
            returnToPhaseZero();
            return;
        }
        refreshRoleSelection();
    }

    private void onRoleSearch(String text) {
        searchContent = (text == null || text.isEmpty()) ? null : text;
        roleScroll.reset();
        focusedIndex = -1;
        refreshRoleSelection();
    }

    private void refreshRoleSelection() {
        for (ConspiratorRoleWidget w : roleWidgets) {
            removeWidget(w);
        }
        roleWidgets.clear();

        Arrays.fill(factionCounts, 0);
        List<@Nullable SRERole> filtered = new ArrayList<>();
        String currentGuess = selectedPlayer != null ? guessedRoles.get(selectedPlayer) : null;

        for (SRERole role : roles) {
            if (role == null) {
                boolean queryEmpty = searchContent == null || searchContent.trim().isEmpty();
                String clearName = Component.translatable("screen.noellesroles.modal.role_clear").getString();
                if (queryEmpty || PinYinUtils.matches(searchContent, clearName)) {
                    factionCounts[0]++;
                    if (activeFaction == RoleFactionFilter.ALL) {
                        filtered.add(null);
                    }
                }
                continue;
            }
            String roleName = RoleUtils.getRoleName(role).getString();
            String roleId = role.identifier() != null ? role.identifier().toString() : "";
            if (!PinYinUtils.matches(searchContent, roleName, roleId)) {
                continue;
            }
            factionCounts[0]++;
            RoleFactionFilter cat = SleeperModalChrome.classifyRole(role);
            factionCounts[cat.ordinal()]++;
            if (SleeperModalChrome.matchesFaction(role, activeFaction)) {
                filtered.add(role);
            }
        }

        searchNoMatch = filtered.isEmpty();
        roleLayout = SleeperModalChrome.solveRoleModalLayout(width, height, filtered.size(), true, true, false, 4);
        ensureSearchBox(roleLayout.searchEditBox(), this::onRoleSearch);

        for (int i = 0; i < filtered.size(); i++) {
            int x = roleLayout.stubX(i);
            int y = roleLayout.stubY(i, roleScroll.offset());
            SRERole r = filtered.get(i);
            ConspiratorRoleWidget widget = new ConspiratorRoleWidget(
                    null, x, y, SleeperModalChrome.ROLE_STUB_W, SleeperModalChrome.ROLE_STUB_H, r, i) {
                @Override
                public void onPress() {
                    onRoleSelected(r);
                }
            };
            boolean isCurrent = (r == null && (currentGuess == null || currentGuess.isBlank()))
                    || (r != null && currentGuess != null && currentGuess.equals(RoleUtils.getRoleName(r).getString()));
            widget.setSelectedMark(isCurrent);
            widget.setClipBounds(roleLayout.viewport());
            roleWidgets.add(widget);
            addWidget(widget);
        }
        roleScroll.clampToMax(roleLayout.maxScrollY());
    }

    private void ensureSearchBox(SleeperModalChrome.Rect bounds, java.util.function.Consumer<String> responder) {
        if (searchWidget == null) {
            searchWidget = SleeperModalChrome.createSearchEditBox(
                    font, bounds, Component.translatable("screen.noellesroles.search.placeholder"));
            if (searchContent != null && !searchContent.isEmpty()) {
                searchWidget.setValue(searchContent);
            }
            searchWidget.setResponder(responder);
            addWidget(searchWidget);
        } else {
            searchWidget.setX(bounds.x());
            searchWidget.setY(bounds.y());
            searchWidget.setWidth(bounds.w());
            searchWidget.setHeight(bounds.h());
        }
    }

    private void returnToPhaseZero() {
        phase = 0;
        selectedPlayer = null;
        selectedPlayerName = "";
        searchContent = null;
        activeFaction = RoleFactionFilter.ALL;
        modalTransition.retriggerStagger(SleeperModalChrome.isLowMotion());
        init();
    }

    public void onPlayerSelected(UUID playerUuid, String playerName) {
        if (TargetSelectionFilter.isClientUuidBlocked(playerUuid)) {
            return;
        }
        this.selectedPlayer = playerUuid;
        this.selectedPlayerName = playerName;
        this.phase = 1;
        this.searchContent = null;
        this.activeFaction = RoleFactionFilter.ALL;
        modalTransition.retriggerStagger(SleeperModalChrome.isLowMotion());
        init();
    }

    public void onRoleSelected(@Nullable SRERole role) {
        if (selectedPlayer == null) {
            return;
        }
        if (role != null) {
            String roleName = RoleUtils.getRoleName(role).getString();
            guessedRoles.put(selectedPlayer, roleName);
        } else {
            guessedRoles.remove(selectedPlayer);
        }
        returnToPhaseZero();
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

        SleeperModalChrome.beginModalContent(g, modalTransition);
        try {
            if (phase == 0 && playerLayout != null) {
                playerScroll.update(now, playerLayout.maxScrollX(), SleeperModalChrome.isLowMotion(),
                        playerLayout.cardW() + SleeperModalChrome.PLAYER_GAP_X);
                Component titleComp = Component.translatable("screen.noellesroles.guess_role.title");
                SleeperModalChrome.drawModalFrame(g, font, playerLayout.modal(), playerLayout.closeBtn(),
                        titleComp, false, mouseX, mouseY);
                if (playerLayout.breadcrumb() != null) {
                    SleeperModalChrome.drawPhaseBreadcrumb(g, font, playerLayout.breadcrumb(), 0,
                            Component.translatable("screen.noellesroles.modal.step.lock_crew"),
                            Component.translatable("screen.noellesroles.modal.step.note_role"),
                            mouseX, mouseY);
                }
                SleeperModalChrome.drawSearchWell(g, font, playerLayout.searchWell(), playerLayout.searchClearHit(),
                        searchWidget, searchNoMatch, mouseX, mouseY);
                if (searchWidget != null && modalTransition.alpha() >= 0.08f) {
                    searchWidget.render(g, mouseX, mouseY, delta);
                }
                SleeperModalChrome.drawRecessedTray(g, playerLayout.tray());

                SleeperModalChrome.Rect vp = playerLayout.viewport();
                GuessPlayerWidget previewWidget = null;
                SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y() - 3, vp.right(), vp.bottom() + 2);
                if (playerWidgets.isEmpty()) {
                    String empty = Component.translatable("screen.noellesroles.search.empty").getString();
                    NocturnalUiMotion.drawSafeString(g, font, empty,
                            vp.x() + (vp.w() - font.width(empty)) / 2,
                            vp.y() + (vp.h() - 8) / 2, SleeperModalChrome.TEXT_MUTED, false);
                } else {
                    int visOrder = 0;
                    for (int i = 0; i < playerWidgets.size(); i++) {
                        GuessPlayerWidget w = playerWidgets.get(i);
                        w.setX(playerLayout.cardX(i, playerScroll.offset()));
                        w.setY(playerLayout.cardY(i));
                        w.setKeyboardFocused(i == focusedIndex);
                        if (w.getX() + w.getWidth() >= vp.x() && w.getX() <= vp.right()) {
                            SleeperModalChrome.renderStaggeredCard(g, modalTransition, visOrder++,
                                    () -> w.render(g, mouseX, mouseY, delta));
                            if (!modalTransition.isClosing()
                                    && w.isInsideClip(mouseX, mouseY) && w.isMouseOver(mouseX, mouseY)) {
                                previewWidget = w;
                            }
                        }
                    }
                }
                g.disableScissor();

                if (previewWidget == null && focusedIndex >= 0 && focusedIndex < playerWidgets.size()) {
                    previewWidget = playerWidgets.get(focusedIndex);
                }
                if (playerLayout.horizontalScroll()) {
                    SleeperModalChrome.drawHorizontalScrollChrome(g, font, vp, playerLayout.progressRail(),
                            playerScroll.offset(), playerLayout.maxScrollX(), playerLayout.contentWidth(), mouseX, mouseY);
                }
                Component previewComp = previewWidget != null ? previewWidget.buildFooterPreview() : null;
                int previewAccent = (previewWidget != null && previewWidget.rawGuessedRole() != null)
                        ? SleeperModalChrome.BRASS_HI
                        : SleeperModalChrome.BRASS_DIM;
                SleeperModalChrome.drawFooterComponentPreviewBar(g, font, playerLayout.footer(),
                        previewComp, previewAccent,
                        Component.translatable("screen.noellesroles.modal.hint.player"));
            } else if (phase == 1 && roleLayout != null) {
                roleScroll.update(now, roleLayout.maxScrollY(), SleeperModalChrome.isLowMotion(), 0.0f);
                String lockedTitlePlain = CrewTitleHelper.extractPlainText(
                        CrewTitleHelper.resolveTeamTitle(null, selectedPlayer, selectedPlayerName));
                String headerTarget = CrewTitleHelper.joinPlainTitleAndName(lockedTitlePlain, selectedPlayerName);
                Component titleComp = Component.translatable("screen.noellesroles.conspirator.select_role", headerTarget);
                if (!lockedTitlePlain.isEmpty() && font.width(titleComp) > roleLayout.modal().w() - 68) {
                    titleComp = Component.translatable("screen.noellesroles.conspirator.select_role", selectedPlayerName);
                }
                SleeperModalChrome.drawModalFrame(g, font, roleLayout.modal(), roleLayout.closeBtn(),
                        titleComp, true, mouseX, mouseY);
                if (roleLayout.breadcrumb() != null) {
                    SleeperModalChrome.drawPhaseBreadcrumb(g, font, roleLayout.breadcrumb(), 1,
                            Component.translatable("screen.noellesroles.modal.step.locked_crew", selectedPlayerName),
                            Component.translatable("screen.noellesroles.modal.step.note_role"),
                            mouseX, mouseY);
                }
                if (roleLayout.searchWell() != null && roleLayout.searchClearHit() != null) {
                    SleeperModalChrome.drawSearchWell(g, font, roleLayout.searchWell(), roleLayout.searchClearHit(),
                            searchWidget, searchNoMatch, mouseX, mouseY);
                }
                if (searchWidget != null && modalTransition.alpha() >= 0.08f) {
                    searchWidget.render(g, mouseX, mouseY, delta);
                }
                SleeperModalChrome.drawFactionCapsules(g, font, roleLayout.factionCapsules(),
                        activeFaction, factionCounts, mouseX, mouseY);
                SleeperModalChrome.drawRecessedTray(g, roleLayout.tray());

                SleeperModalChrome.Rect vp = roleLayout.viewport();
                SRERole previewRole = null;
                boolean hoveringClearStub = false;
                SleeperModalChrome.enableModalScissor(g, vp.x(), vp.y() - 2, vp.right(), vp.bottom() + 2);
                if (roleWidgets.isEmpty()) {
                    String empty = Component.translatable("screen.noellesroles.search.empty").getString();
                    NocturnalUiMotion.drawSafeString(g, font, empty,
                            vp.x() + (vp.w() - font.width(empty)) / 2,
                            vp.y() + (vp.h() - 8) / 2, SleeperModalChrome.TEXT_MUTED, false);
                } else {
                    int visOrder = 0;
                    for (int i = 0; i < roleWidgets.size(); i++) {
                        ConspiratorRoleWidget w = roleWidgets.get(i);
                        w.setX(roleLayout.stubX(i));
                        w.setY(roleLayout.stubY(i, roleScroll.offset()));
                        w.setKeyboardFocused(i == focusedIndex);
                        if (w.getY() + w.getHeight() >= vp.y() - 2 && w.getY() <= vp.bottom() + 2) {
                            SleeperModalChrome.renderStaggeredCard(g, modalTransition, visOrder++,
                                    () -> w.render(g, mouseX, mouseY, delta));
                            if (!modalTransition.isClosing()
                                    && w.isInsideClip(mouseX, mouseY) && w.isMouseOver(mouseX, mouseY)) {
                                previewRole = w.role;
                                hoveringClearStub = (w.role == null);
                            }
                        }
                    }
                }
                g.disableScissor();

                if (previewRole == null && !hoveringClearStub && focusedIndex >= 0 && focusedIndex < roleWidgets.size()) {
                    previewRole = roleWidgets.get(focusedIndex).role;
                    hoveringClearStub = (previewRole == null);
                }
                String clearDesc = hoveringClearStub
                        ? Component.translatable("screen.noellesroles.modal.role_clear_desc").getString()
                        : null;
                SleeperModalChrome.drawVerticalScrollChrome(g, vp, roleLayout.scrollbarRail(),
                        roleScroll.offset(), roleLayout.maxScrollY(), roleLayout.contentHeight(), mouseX, mouseY);
                SleeperModalChrome.drawFooterPreviewBar(g, font, roleLayout.footer(), previewRole, clearDesc,
                        Component.translatable("screen.noellesroles.modal.hint.role"));
            }
        } finally {
            SleeperModalChrome.endModalContent(g);
        }

        if (phase == 0 && !modalTransition.isClosing() && modalTransition.alpha() >= 0.85f) {
            for (GuessPlayerWidget w : playerWidgets) {
                w.renderHoverTooltip(g, font, mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (modalTransition.isClosing()) {
            return true;
        }
        long now = Util.getMillis();
        if (phase == 0 && playerLayout != null && playerLayout.horizontalScroll()) {
            double delta = Math.abs(scrollX) > Math.abs(scrollY) ? scrollX : scrollY;
            float step = (playerLayout.cardW() + SleeperModalChrome.PLAYER_GAP_X) * 1.8f;
            if (playerScroll.scrollBy(delta, step, playerLayout.maxScrollX(), now)) {
                return true;
            }
        } else if (phase == 1 && roleLayout != null) {
            double delta = scrollY != 0.0 ? scrollY : scrollX;
            float step = (SleeperModalChrome.ROLE_STUB_H + SleeperModalChrome.ROLE_GAP_Y) * 1.6f;
            if (roleScroll.scrollBy(delta, step, roleLayout.maxScrollY(), now)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (btn == 0) {
            if (phase == 0 && playerLayout != null) {
                if (playerLayout.closeBtn().contains(mx, my)) {
                    requestClose();
                    return true;
                }
                if (modalTransition.isClosing()) {
                    return true;
                }
                if (searchWidget != null && !searchWidget.getValue().isEmpty()
                        && playerLayout.searchClearHit().contains(mx, my)) {
                    searchWidget.setValue("");
                    setFocused(searchWidget);
                    return true;
                }
                if (playerLayout.searchWell().contains(mx, my) && searchWidget != null) {
                    setFocused(searchWidget);
                    searchWidget.setFocused(true);
                }
                if (playerLayout.horizontalScroll()) {
                    SleeperModalChrome.Rect vp = playerLayout.viewport();
                    float step = (playerLayout.cardW() + SleeperModalChrome.PLAYER_GAP_X) * 2.0f;
                    if (playerScroll.offset() > 1.0f && mx >= vp.x() && mx <= vp.x() + 12
                            && my >= vp.y() && my <= vp.bottom()) {
                        playerScroll.scrollBy(1.0, step, playerLayout.maxScrollX(), Util.getMillis());
                        return true;
                    }
                    if (playerScroll.offset() < playerLayout.maxScrollX() - 1.0f
                            && mx >= vp.right() - 12 && mx <= vp.right()
                            && my >= vp.y() && my <= vp.bottom()) {
                        playerScroll.scrollBy(-1.0, step, playerLayout.maxScrollX(), Util.getMillis());
                        return true;
                    }
                    if (playerScroll.mouseClickedTrack(mx, my, playerLayout.progressRail(), true,
                            vp.w(), playerLayout.contentWidth())) {
                        return true;
                    }
                }
            } else if (phase == 1 && roleLayout != null) {
                if (modalTransition.isClosing()) {
                    return true;
                }
                if (roleLayout.closeBtn().contains(mx, my)) {
                    returnToPhaseZero();
                    return true;
                }
                if (roleLayout.stepOneHit() != null && roleLayout.stepOneHit().contains(mx, my)) {
                    returnToPhaseZero();
                    return true;
                }
                if (searchWidget != null && !searchWidget.getValue().isEmpty()
                        && roleLayout.searchClearHit() != null && roleLayout.searchClearHit().contains(mx, my)) {
                    searchWidget.setValue("");
                    setFocused(searchWidget);
                    return true;
                }
                if (roleLayout.searchWell() != null && roleLayout.searchWell().contains(mx, my) && searchWidget != null) {
                    setFocused(searchWidget);
                    searchWidget.setFocused(true);
                }
                RoleFactionFilter[] filters = RoleFactionFilter.values();
                for (int i = 0; i < Math.min(filters.length, roleLayout.factionCapsules().size()); i++) {
                    if (roleLayout.factionCapsules().get(i).contains(mx, my)) {
                        if (activeFaction != filters[i]) {
                            activeFaction = filters[i];
                            roleScroll.reset();
                            focusedIndex = -1;
                            refreshRoleSelection();
                        }
                        return true;
                    }
                }
                if (roleScroll.mouseClickedTrack(mx, my, roleLayout.scrollbarRail(), false,
                        roleLayout.viewport().h(), roleLayout.contentHeight())) {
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
        if (phase == 0 && playerLayout != null && playerLayout.horizontalScroll()) {
            if (playerScroll.mouseDraggedTrack(mx, my, playerLayout.progressRail(), true,
                    playerLayout.viewport().w(), playerLayout.contentWidth())) {
                return true;
            }
        } else if (phase == 1 && roleLayout != null) {
            if (roleScroll.mouseDraggedTrack(mx, my, roleLayout.scrollbarRail(), false,
                    roleLayout.viewport().h(), roleLayout.contentHeight())) {
                return true;
            }
        }
        return super.mouseDragged(mx, my, btn, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int btn) {
        playerScroll.mouseReleased();
        roleScroll.mouseReleased();
        return super.mouseReleased(mx, my, btn);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (phase == 1 && !modalTransition.isClosing()) {
                returnToPhaseZero();
                return true;
            }
            requestClose();
            return true;
        }
        if (modalTransition.isClosing()) {
            return true;
        }
        if (phase == 1 && keyCode == GLFW.GLFW_KEY_TAB) {
            activeFaction = activeFaction.next();
            roleScroll.reset();
            focusedIndex = -1;
            refreshRoleSelection();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (phase == 0) {
                if (focusedIndex >= 0 && focusedIndex < playerWidgets.size()) {
                    playerWidgets.get(focusedIndex).onPress();
                    return true;
                } else if (playerWidgets.size() == 1) {
                    playerWidgets.get(0).onPress();
                    return true;
                }
            } else {
                if (focusedIndex >= 0 && focusedIndex < roleWidgets.size()) {
                    roleWidgets.get(focusedIndex).onPress();
                    return true;
                } else if (roleWidgets.size() == 1) {
                    roleWidgets.get(0).onPress();
                    return true;
                }
            }
        }
        boolean searchBlocksHoriz = searchWidget != null && searchWidget.isFocused() && !searchWidget.getValue().isEmpty()
                && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
                || keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END);
        if (!searchBlocksHoriz) {
            if (phase == 0 && playerLayout != null && !playerWidgets.isEmpty()) {
                int span = playerLayout.horizontalScroll() ? playerLayout.rows() : Math.max(1, playerLayout.visibleWholeCols());
                int next = SleeperModalChrome.moveGridFocus(focusedIndex, playerWidgets.size(), span,
                        keyCode, playerLayout.horizontalScroll());
                if (next >= 0) {
                    focusedIndex = next;
                    if (playerLayout.horizontalScroll()) {
                        int col = focusedIndex / playerLayout.rows();
                        float x0 = col * (playerLayout.cardW() + SleeperModalChrome.PLAYER_GAP_X);
                        playerScroll.ensureVisible(x0, x0 + playerLayout.cardW(),
                                playerLayout.viewport().w(), playerLayout.maxScrollX());
                    }
                    return true;
                }
            } else if (phase == 1 && roleLayout != null && !roleWidgets.isEmpty()) {
                int next = SleeperModalChrome.moveGridFocus(focusedIndex, roleWidgets.size(),
                        roleLayout.columns(), keyCode, false);
                if (next >= 0) {
                    focusedIndex = next;
                    int row = focusedIndex / roleLayout.columns();
                    float y0 = row * (SleeperModalChrome.ROLE_STUB_H + SleeperModalChrome.ROLE_GAP_Y);
                    roleScroll.ensureVisible(y0, y0 + SleeperModalChrome.ROLE_STUB_H,
                            roleLayout.viewport().h(), roleLayout.maxScrollY());
                    return true;
                }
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
