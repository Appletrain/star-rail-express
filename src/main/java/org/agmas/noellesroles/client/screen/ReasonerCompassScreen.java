// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.game.GameConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.widget.ConspiratorRoleWidget;
import org.agmas.noellesroles.packet.ReasonerOpenScreenS2CPacket;
import org.agmas.noellesroles.packet.ReasonerSubmitC2SPacket;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「推演者星盘罗盘仪 (Reasoner Astrolabe Compass Console)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层 45° 拉丝黄铜切角外框 + 星盘罗盘刻度环，
 * 将全部原版灰石按钮替换为 {@link SleeperButton}，并做自适应紧凑布局以完美容纳于 {@code 480x270}。</p>
 */
public class ReasonerCompassScreen extends Screen {
    private static final int OPTION_PAGE_SIZE = 5;
    private static final int ROLE_COLS = 4;
    private static final int ROLE_ROWS = 3;
    private static final int ROLES_PER_PAGE = ROLE_COLS * ROLE_ROWS;
    private static final int ROLE_WIDGET_W = 88;
    private static final int ROLE_WIDGET_H = 24;
    private static final int ROLE_SPACING_X = 6;
    private static final int ROLE_SPACING_Y = 4;
    private static final Map<String, String> TASK_NAME_FIX = Map.of("RAED_BOOK", "READ_BOOK");

    private final ReasonerOpenScreenS2CPacket payload;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();

    private EditBox aliveCountInput;
    private EditBox killerCountInput;
    private String selectedRole = "";
    private String selectedDeathReason = "";
    private String selectedTask = "";
    private int selectionQuestion = 0;
    private int selectionPage = 0;

    private List<SRERole> allRoles = List.of();
    private List<String> allRoleIds = List.of();
    private List<String> allDeathReasonIds = allDeathReasonIds();
    private List<String> allTaskIds = allTaskIds();

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect trayRect;
    private boolean compactLayout;
    private int rowStep;

    public ReasonerCompassScreen(ReasonerOpenScreenS2CPacket payload) {
        super(Component.translatable("screen.noellesroles.reasoner.title"));
        this.payload = payload;
        this.allRoles = Noellesroles.getAllRolesSorted(true);
        this.allRoleIds = allRoles.stream().map(t -> t.identifier().toString()).toList();
    }

    private List<String> allDeathReasonIds() {
        List<String> reasons = new ArrayList<>(GameConstants.DeathReasons.getAllDeathReasonIds());
        reasons.sort(Comparator.naturalOrder());
        return reasons;
    }

    private List<String> allTaskIds() {
        List<String> tasks = new ArrayList<>();
        for (SREPlayerTaskComponent.Task task : SREPlayerTaskComponent.Task.values()) {
            if (task != SREPlayerTaskComponent.Task.CUSTOM && task != SREPlayerTaskComponent.Task.MANIC) {
                tasks.add(task.name());
            }
        }
        tasks.sort(Comparator.comparing(s -> s.toLowerCase(Locale.ROOT)));
        return tasks;
    }

    private void computeLayout() {
        this.compactLayout = this.height <= 285 || this.width <= 500;
        int safeTop = compactLayout ? 6 : 14;
        int safeBottom = Math.max(safeTop + 196, this.height - (compactLayout ? 24 : 28));
        int panelW = Math.min(compactLayout ? 412 : 432, Math.max(320, this.width - 16));
        int panelH = Math.min(compactLayout ? 236 : 268, safeBottom - safeTop);
        int panelX = (this.width - panelW) / 2;
        int panelY = safeTop + Math.max(0, (safeBottom - safeTop - panelH) / 2);

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = compactLayout ? 10 : 12;
        int trayTop = panelY + SleeperModalChrome.HEADER_HEIGHT + (compactLayout ? 16 : 20);
        int footerReserve = compactLayout ? 28 : 32;
        this.trayRect = new Rect(panelX + padX, trayTop, panelW - padX * 2,
                Math.max(110, panelH - (trayTop - panelY) - footerReserve));
        this.rowStep = compactLayout ? 24 : 28;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        rebuildMain();
    }

    private void rebuildMain() {
        clearWidgets();
        computeLayout();
        selectionQuestion = 0;
        aliveCountInput = null;
        killerCountInput = null;

        int btnH = compactLayout ? 18 : 20;
        int submitW = 58;
        int submitX = trayRect.right() - 8 - submitW;
        int choiceW = compactLayout ? 132 : 144;
        int choiceX = submitX - 6 - choiceW;
        int numW = 38;
        int numX = submitX - 6 - numW;
        int y = trayRect.y() + (compactLayout ? 6 : 8);

        if (!payload.solvedAliveCount()) {
            aliveCountInput = numberBox(numX, y + 1, numW, btnH - 2);
            addRenderableWidget(aliveCountInput);
            addRenderableWidget(submitBtn(submitX, y, submitW, btnH, () -> submitNumber(1, aliveCountInput.getValue())));
            y += rowStep;
        }
        if (!payload.solvedRole()) {
            addRenderableWidget(new SleeperButton(
                    choiceX, y, choiceW, btnH,
                    selectionLabel(selectedRole, "screen.noellesroles.reasoner.choose_role"),
                    false, button -> openSelection(2)));
            addRenderableWidget(submitBtn(submitX, y, submitW, btnH, () -> submitChoice(2, selectedRole)));
            y += rowStep;
        }
        if (!payload.solvedDeathReason()) {
            if (payload.deathReasonQuestionAvailable()) {
                addRenderableWidget(new SleeperButton(
                        choiceX, y, choiceW, btnH,
                        selectionLabel(selectedDeathReason, "screen.noellesroles.reasoner.choose_reason"),
                        false, button -> openSelection(3)));
                addRenderableWidget(submitBtn(submitX, y, submitW, btnH, () -> submitChoice(3, selectedDeathReason)));
            }
            y += rowStep;
        }
        if (!payload.solvedTask()) {
            addRenderableWidget(new SleeperButton(
                    choiceX, y, choiceW, btnH,
                    selectionLabel(selectedTask, "screen.noellesroles.reasoner.choose_task"),
                    false, button -> openSelection(4)));
            addRenderableWidget(submitBtn(submitX, y, submitW, btnH, () -> submitChoice(4, selectedTask)));
            y += rowStep;
        }
        if (!payload.solvedKillerCount()) {
            if (payload.killerQuestionAvailable()) {
                killerCountInput = numberBox(numX, y + 1, numW, btnH - 2);
                addRenderableWidget(killerCountInput);
                addRenderableWidget(submitBtn(submitX, y, submitW, btnH, () -> submitNumber(5, killerCountInput.getValue())));
            }
        }

        int footerY = panelRect.bottom() - btnH - (compactLayout ? 5 : 6);
        addRenderableWidget(new SleeperButton(
                panelRect.right() - (compactLayout ? 10 : 12) - 66,
                footerY, 66, btnH,
                Component.translatable("screen.noellesroles.reasoner.exit"),
                false, button -> onClose()));
    }

    private EditBox numberBox(int x, int y, int w, int h) {
        EditBox box = new EditBox(font, x, y, w, h, Component.literal("0"));
        box.setFilter(value -> value.matches("\\d*"));
        box.setMaxLength(3);
        box.setTextColor(SleeperModalChrome.TEXT_CHAMPAGNE);
        return box;
    }

    private Button submitBtn(int x, int y, int w, int h, Runnable action) {
        return new SleeperButton(
                x, y, w, h,
                Component.translatable("screen.noellesroles.reasoner.submit"),
                true, button -> action.run());
    }

    private Component selectionLabel(String selected, String fallbackKey) {
        if (selected == null || selected.isBlank()) {
            return Component.translatable(fallbackKey);
        }
        return displayFor(valueQuestion(selected), selected);
    }

    private int valueQuestion(String value) {
        if (allDeathReasonIds.contains(value)) {
            return 3;
        }
        if (allTaskIds.contains(value)) {
            return 4;
        }
        return 2;
    }

    private void openSelection(int question) {
        selectionQuestion = question;
        selectionPage = 0;
        if (question == 2) {
            drawRolePage();
        } else {
            rebuildSelection();
        }
    }

    private void drawRolePage() {
        clearWidgets();
        computeLayout();
        int btnH = compactLayout ? 18 : 20;
        int pageY = panelRect.bottom() - btnH - (compactLayout ? 5 : 6);
        List<SRERole> roles = allRoles;
        if (roles.isEmpty()) {
            addRenderableWidget(backBtn(panelRect.right() - 78, pageY, btnH));
            return;
        }
        int totalPages = (roles.size() + ROLES_PER_PAGE - 1) / ROLES_PER_PAGE;
        int roleW = Math.min(ROLE_WIDGET_W, (trayRect.w() - 16 - (ROLE_COLS - 1) * ROLE_SPACING_X) / ROLE_COLS);
        int roleH = compactLayout ? 22 : ROLE_WIDGET_H;
        int totalGridW = ROLE_COLS * (roleW + ROLE_SPACING_X) - ROLE_SPACING_X;
        int startX = trayRect.x() + (trayRect.w() - totalGridW) / 2;
        int startY = trayRect.y() + (compactLayout ? 8 : 12);
        int startIdx = selectionPage * ROLES_PER_PAGE;

        for (int i = 0; i < ROLES_PER_PAGE; i++) {
            int idx = startIdx + i;
            if (idx >= roles.size()) {
                break;
            }
            SRERole role = roles.get(idx);
            int col = i % ROLE_COLS;
            int row = i / ROLE_COLS;
            int wx = startX + col * (roleW + ROLE_SPACING_X);
            int wy = startY + row * (roleH + ROLE_SPACING_Y);
            addRenderableWidget(new ConspiratorRoleWidget(null, wx, wy, roleW, roleH, role, idx) {
                @Override
                public void onPress() {
                    if (role != null) {
                        selectedRole = role.identifier().toString();
                    }
                    rebuildMain();
                }
            });
        }
        drawPageNav(trayRect.x(), pageY, btnH, totalPages, this::drawRolePage);
        addRenderableWidget(backBtn(panelRect.right() - (compactLayout ? 10 : 12) - 64, pageY, btnH));
    }

    private void rebuildSelection() {
        clearWidgets();
        computeLayout();
        List<String> options = optionsFor(selectionQuestion);
        int btnH = compactLayout ? 18 : 20;
        int rowPitch = compactLayout ? 22 : 24;
        int start = selectionPage * OPTION_PAGE_SIZE;
        int end = Math.min(start + OPTION_PAGE_SIZE, options.size());
        for (int i = start; i < end; i++) {
            String option = options.get(i);
            int wy = trayRect.y() + (compactLayout ? 6 : 10) + (i - start) * rowPitch;
            addRenderableWidget(new SleeperButton(
                    trayRect.x() + 18, wy, trayRect.w() - 36, btnH,
                    displayFor(selectionQuestion, option),
                    false, button -> {
                        setSelected(selectionQuestion, option);
                        rebuildMain();
                    }));
        }
        int pageY = panelRect.bottom() - btnH - (compactLayout ? 5 : 6);
        int totalPages = Math.max(1, (options.size() + OPTION_PAGE_SIZE - 1) / OPTION_PAGE_SIZE);
        drawPageNav(trayRect.x(), pageY, btnH, totalPages, this::rebuildSelection);
        addRenderableWidget(backBtn(panelRect.right() - (compactLayout ? 10 : 12) - 64, pageY, btnH));
    }

    private void drawPageNav(int left, int py, int btnH, int totalPages, Runnable refresh) {
        if (selectionPage > 0) {
            addRenderableWidget(new SleeperButton(left, py, 32, btnH, Component.literal("<"), false, button -> {
                selectionPage--;
                refresh.run();
            }));
        }
        if (selectionPage < totalPages - 1) {
            addRenderableWidget(new SleeperButton(left + 38, py, 32, btnH, Component.literal(">"), false, button -> {
                selectionPage++;
                refresh.run();
            }));
        }
    }

    private Button backBtn(int x, int y, int btnH) {
        return new SleeperButton(x, y, 64, btnH, Component.translatable("gui.back"), false, button -> rebuildMain());
    }

    private List<String> optionsFor(int question) {
        return switch (question) {
            case 3 -> allDeathReasonIds;
            case 4 -> allTaskIds;
            default -> allRoleIds;
        };
    }

    private void setSelected(int question, String value) {
        switch (question) {
            case 2 -> selectedRole = value;
            case 3 -> selectedDeathReason = value;
            case 4 -> selectedTask = value;
        }
    }

    private Component displayFor(int question, String value) {
        if (question == 2) {
            ResourceLocation id = ResourceLocation.tryParse(value);
            return id == null ? Component.literal(value)
                    : Component.translatable("announcement.star.role." + id.getPath());
        }
        if (question == 3) {
            return Component.translatable("death_reason." + value.replace(':', '.'));
        }
        if (question == 4) {
            String fixed = TASK_NAME_FIX.getOrDefault(value, value);
            return Component.translatable("task." + fixed.toLowerCase(Locale.ROOT));
        }
        return Component.literal(value);
    }

    private void submitNumber(int question, String answer) {
        if (!answer.isBlank()) {
            ClientPlayNetworking.send(new ReasonerSubmitC2SPacket(question, answer));
            onClose();
        }
    }

    private void submitChoice(int question, String answer) {
        if (answer != null && !answer.isBlank()) {
            ClientPlayNetworking.send(new ReasonerSubmitC2SPacket(question, answer));
            onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && closeBtnRect != null && closeBtnRect.contains(mouseX, mouseY)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double verticalAmount) {
        if (selectionQuestion != 0) {
            if (selectionQuestion == 2) {
                int totalPages = (allRoles.size() + ROLES_PER_PAGE - 1) / ROLES_PER_PAGE;
                if (verticalAmount < 0 && selectionPage < totalPages - 1) {
                    selectionPage++;
                    drawRolePage();
                    return true;
                }
                if (verticalAmount > 0 && selectionPage > 0) {
                    selectionPage--;
                    drawRolePage();
                    return true;
                }
            } else {
                int totalPages = Math.max(1, (optionsFor(selectionQuestion).size() + OPTION_PAGE_SIZE - 1) / OPTION_PAGE_SIZE);
                if (verticalAmount < 0 && selectionPage < totalPages - 1) {
                    selectionPage++;
                    rebuildSelection();
                    return true;
                }
                if (verticalAmount > 0 && selectionPage > 0) {
                    selectionPage--;
                    rebuildSelection();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, h, verticalAmount);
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
            drawAstrolabeTray(g);
            if (selectionQuestion == 0) {
                drawSubtitleAndQuestionLabels(g);
            } else if (selectionQuestion == 2) {
                drawRoleSelectionTitle(g);
            } else {
                drawSelectionTitle(g);
            }
            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    private void drawAstrolabeTray(GuiGraphics g) {
        Rect t = trayRect;
        float cx = t.x() + t.w() * 0.5f;
        float cy = t.y() + t.h() * 0.5f;
        float rOuter = Math.min(t.w(), t.h()) * 0.40f;
        float rInner = rOuter * 0.68f;

        VectorBatch geo = VectorBatch.begin(g);
        geo.fillChamferGradientOctagon(t.x(), t.y(), t.w(), t.h(), 3.0f, 0xCC050912, 0xDC081020);
        geo.strokeChamferOctagonRing(t.x(), t.y(), t.w(), t.h(), 3.0f, 1.0f,
                0x778A6A35, 0x558A6A35, SleeperModalChrome.BRASS_DARK);
        geo.ring(cx, cy, Math.max(1.0f, rOuter - 1.0f), rOuter, 24, 0x28D0A658);
        geo.ring(cx, cy, Math.max(1.0f, rInner - 0.85f), rInner, 16, 0x22F4D894);
        geo.rect(cx - rOuter - 6.0f, cy - 0.5f, cx + rOuter + 6.0f, cy + 0.5f, 0x1CD0A658);
        geo.rect(cx - 0.5f, cy - rOuter - 6.0f, cx + 0.5f, cy + rOuter + 6.0f, 0x1CD0A658);
        geo.end();
    }

    private void drawSubtitleAndQuestionLabels(GuiGraphics g) {
        String sub = SleeperModalChrome.truncatePlain(
                font,
                TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.reasoner.subtitle")),
                panelRect.w() - 28
        );
        NocturnalUiMotion.drawSafeString(
                g, font, sub,
                panelRect.x() + (panelRect.w() - font.width(sub)) / 2,
                panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + (compactLayout ? 4 : 6),
                SleeperModalChrome.TEXT_SECONDARY, false
        );

        int textX = trayRect.x() + 12;
        int maxLabelW = Math.max(96, trayRect.w() - (compactLayout ? 216 : 228));
        int y = trayRect.y() + (compactLayout ? 11 : 13);

        if (!payload.solvedAliveCount()) {
            drawQuestionRowLabel(g, Component.translatable("screen.noellesroles.reasoner.q1"), textX, y, maxLabelW, true);
            y += rowStep;
        }
        if (!payload.solvedRole()) {
            drawQuestionRowLabel(g,
                    Component.translatable("screen.noellesroles.reasoner.q2", payload.roleTargetName()),
                    textX, y, maxLabelW, true);
            y += rowStep;
        }
        if (!payload.solvedDeathReason()) {
            Component q3Text = payload.deathReasonQuestionAvailable()
                    ? Component.translatable("screen.noellesroles.reasoner.q3", payload.bodyTargetName())
                    : Component.translatable("screen.noellesroles.reasoner.hidden").copy().withStyle(ChatFormatting.GRAY);
            drawQuestionRowLabel(g, q3Text, textX, y, maxLabelW, payload.deathReasonQuestionAvailable());
            y += rowStep;
        }
        if (!payload.solvedTask()) {
            drawQuestionRowLabel(g,
                    Component.translatable("screen.noellesroles.reasoner.q4", payload.taskTargetName()),
                    textX, y, maxLabelW, true);
            y += rowStep;
        }
        if (!payload.solvedKillerCount()) {
            Component q5Text = payload.killerQuestionAvailable()
                    ? Component.translatable("screen.noellesroles.reasoner.q5")
                    : Component.translatable("screen.noellesroles.reasoner.hidden").copy().withStyle(ChatFormatting.GRAY);
            drawQuestionRowLabel(g, q5Text, textX, y, maxLabelW, payload.killerQuestionAvailable());
        }
    }

    private void drawQuestionRowLabel(GuiGraphics g, Component comp, int x, int y, int maxW, boolean active) {
        int col = active ? SleeperModalChrome.TEXT_CHAMPAGNE : SleeperModalChrome.TEXT_MUTED;
        TrainHudChrome.drawMicroDiamond(g, x - 5, y + 4, active ? SleeperModalChrome.BRASS : SleeperModalChrome.BRASS_DIM);
        String str = SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(comp), maxW);
        NocturnalUiMotion.drawSafeString(g, font, str, x, y, col, false);
    }

    private void drawSelectionTitle(GuiGraphics g) {
        Component label = switch (selectionQuestion) {
            case 3 -> Component.translatable("screen.noellesroles.reasoner.select_reason");
            case 4 -> Component.translatable("screen.noellesroles.reasoner.select_task");
            default -> Component.translatable("screen.noellesroles.reasoner.select_role");
        };
        String str = TrainHudChrome.cleanPlainText(label);
        NocturnalUiMotion.drawSafeString(
                g, font, str,
                panelRect.x() + (panelRect.w() - font.width(str)) / 2,
                panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + (compactLayout ? 4 : 6),
                SleeperModalChrome.BRASS_HI, false
        );
        int totalPages = Math.max(1, (optionsFor(selectionQuestion).size() + OPTION_PAGE_SIZE - 1) / OPTION_PAGE_SIZE);
        String pageStr = (selectionPage + 1) + " / " + totalPages;
        NocturnalUiMotion.drawSafeString(
                g, font, pageStr,
                trayRect.x() + 82,
                panelRect.bottom() - (compactLayout ? 18 : 20),
                SleeperModalChrome.TEXT_SECONDARY, false
        );
    }

    private void drawRoleSelectionTitle(GuiGraphics g) {
        String str = TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.reasoner.select_role"));
        NocturnalUiMotion.drawSafeString(
                g, font, str,
                panelRect.x() + (panelRect.w() - font.width(str)) / 2,
                panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + (compactLayout ? 4 : 6),
                SleeperModalChrome.BRASS_HI, false
        );
        int totalPages = Math.max(1, (allRoles.size() + ROLES_PER_PAGE - 1) / ROLES_PER_PAGE);
        String pageStr = (selectionPage + 1) + " / " + totalPages;
        NocturnalUiMotion.drawSafeString(
                g, font, pageStr,
                trayRect.x() + 82,
                panelRect.bottom() - (compactLayout ? 18 : 20),
                SleeperModalChrome.TEXT_SECONDARY, false
        );
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }
}
