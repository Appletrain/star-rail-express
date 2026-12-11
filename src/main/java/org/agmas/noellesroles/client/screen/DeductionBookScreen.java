// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.innocence.great_detective.DetectiveClue;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.packet.GreatDetectiveRevealC2SPacket;
import java.util.List;
import java.util.UUID;
public class DeductionBookScreen extends Screen {
    private static final ResourceLocation BOOK_TEXTURE = ResourceLocation.parse("noellesroles:textures/gui/deduction_book.png");
    private static final int ORIG_IMG_WIDTH = 300;
    private static final int ORIG_IMG_HEIGHT = 200;
    private static final int CONTENT_REL_X = 30;
    private static final int CONTENT_REL_Y = 55;
    private static final int CONTENT_REL_WIDTH = 240;
    private static final int CONTENT_REL_HEIGHT = 110;
    private static final int TITLE_REL_Y = 20;
    private static final int SUSPECT_REL_Y = 40;
    private static final int PAGE_BTN_REL_X = 248;
    private static final int PAGE_BTN_REL_Y = 174;
    private static final int FOOTER_REL_Y = 172;
    private static final int SCREEN_MARGIN = 20;
    private int page = 0;
    private boolean targetBtnVisible = false;
    private int targetBtnX;
    private int targetBtnY;
    private int targetBtnW;
    private int targetBtnH;
    private UUID currentKiller = null;
    private int bookX, bookY, bookWidth, bookHeight;
    private int contentX, contentY, contentWidth, contentHeight;
    private int titleY, suspectY, footerY;
    private float scale;
    private PageButton backButton;
    private PageButton forwardButton;
    public DeductionBookScreen() { super(GameNarrator.NO_TITLE); }
    private GreatDetectivePlayerComponent component() {
        if (minecraft == null || minecraft.player == null) { return null; }
        return GreatDetectivePlayerComponent.KEY.getNullable(minecraft.player);
    }
    @Override protected void init() {
        super.init();
        calculateBookSize();
        createButtons();
        clampPage();
    }
    @Override public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        calculateBookSize();
        this.clearWidgets();
        createButtons();
        clampPage();
    }
    private void calculateBookSize() {
        int availW = width - 2 * SCREEN_MARGIN;
        int availH = height - 2 * SCREEN_MARGIN;
        double ratio = (double) ORIG_IMG_WIDTH / ORIG_IMG_HEIGHT;
        int w, h;
        if (availW / (double) availH > ratio) {
            h = availH;
            w = (int) (h * ratio);
        } else {
            w = availW;
            h = (int) (w / ratio);
        }
        bookWidth = w;
        bookHeight = h;
        bookX = (width - w +15) / 2;
        bookY = (height - h) / 2;
        scale = (float) bookWidth / ORIG_IMG_WIDTH;
        contentX = (int) (bookX + CONTENT_REL_X * scale);
        contentY = (int) (bookY + CONTENT_REL_Y * scale);
        contentWidth = (int) (CONTENT_REL_WIDTH * scale);
        contentHeight = (int) (CONTENT_REL_HEIGHT * scale);
        titleY = (int) (bookY + TITLE_REL_Y * scale);
        suspectY = (int) (bookY + SUSPECT_REL_Y * scale);
        footerY = (int) (bookY + FOOTER_REL_Y * scale);
    }
    private void createButtons() {
        int btnX = (int) (bookX + PAGE_BTN_REL_X * scale);
        int btnY = (int) (bookY + PAGE_BTN_REL_Y * scale);
        int leftX = btnX - 28;
        int rightX = btnX;
        this.backButton = this.addRenderableWidget(new PageButton(leftX, btnY, false, b -> pageBack(), true));
        this.forwardButton = this.addRenderableWidget(new PageButton(rightX, btnY, true, b -> pageForward(), true));
        updateButtonVisibility();
    }
    private void updateButtonVisibility() {
        List<UUID> killers = getKillerList();
        if (backButton != null)
            backButton.visible = page > 0;
        if (forwardButton != null)
            forwardButton.visible = page < killers.size() - 1;
    }
    private void clampPage() {
        List<UUID> killers = getKillerList();
        if (killers.isEmpty()) {
            page = 0;
        } else {
            if (page < 0)
                page = 0;
            if (page >= killers.size())
                page = killers.size() - 1;
        }
    }
    private List<UUID> getKillerList() {
        GreatDetectivePlayerComponent comp = component();
        return comp == null ? List.of() : comp.getKillerOrder();
    }
    private void pageForward() {
        List<UUID> killers = getKillerList();
        if (page < killers.size() - 1) {
            page++;
            updateButtonVisibility();
        }
    }
    private void pageBack() {
        if (page > 0) {
            page--;
            updateButtonVisibility();
        }
    }
    @Override public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.blit(BOOK_TEXTURE, bookX, bookY, bookWidth, bookHeight, 0, 0, ORIG_IMG_WIDTH, ORIG_IMG_HEIGHT,
                ORIG_IMG_WIDTH, ORIG_IMG_HEIGHT);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        targetBtnVisible = false;
        currentKiller = null;
        Component titleComp = Component.translatable("screen.noellesroles.great_detective.title");
        drawScaledCentered(g, titleComp, titleY, 1.3f, 0xFFD4A344);
        GreatDetectivePlayerComponent comp = component();
        List<UUID> killers = getKillerList();
        if (killers.isEmpty()) {
            Component emptyText = Component.translatable("screen.noellesroles.great_detective.empty")
                    .withStyle(ChatFormatting.GRAY);
            drawScaledCentered(g, emptyText, suspectY + (int) (16 * scale), 1.0f, 0xFF888888);
            return;
        }
        clampPage();
        UUID killer = killers.get(page);
        currentKiller = killer;
        Component suspectLabel = Component.translatable("screen.noellesroles.great_detective.suspect", page + 1, killers.size());
        drawScaledCentered(g, suspectLabel, suspectY, 1.0f, 0xFFEEDDAA);
        List<DetectiveClue> clues = comp.getClues(killer);
        int lineY = contentY;
        int lineHeight = (int) (9 * scale);
        for (DetectiveClue clue : clues) {
            Component line = Component.literal("\u276F ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(DeductionClueText.render(clue));
            drawContentLine(g, line, lineY, 0xFFCCBB99);
            lineY += lineHeight;
        }
        if (clues.size() >= 3) {
            if (comp.hasRevealedDistance(killer)) {
                int dist = comp.getRevealedDistance(killer);
                Component distText;
                int distColor;
                if (dist < 0) {
                    distText = Component.translatable("screen.noellesroles.great_detective.distance_unknown");
                    distColor = 0xFFCC4444;
                } else {
                    distText = Component.translatable("screen.noellesroles.great_detective.distance", dist);
                    distColor = 0xFF44CCCC;
                }
                drawScaledCentered(g, distText, footerY, 0.9f, distColor);
            } else {
                Component btn = Component.translatable("screen.noellesroles.great_detective.target_situation");
                int btnW = font.width(btn);
                float btnScale = 0.95f;
                int scaledW = (int) (btnW * btnScale);
                int scaledFH = (int) (font.lineHeight * btnScale);
                targetBtnX = (int) (bookX + bookWidth / 2.0f - scaledW / 2.0f);
                targetBtnY = (int) (footerY - scaledFH / 2.0f);
                targetBtnW = scaledW;
                targetBtnH = scaledFH;
                targetBtnVisible = true;
                boolean hover = mouseX >= targetBtnX && mouseX <= targetBtnX + scaledW
                        && mouseY >= targetBtnY && mouseY <= targetBtnY + scaledFH;
                g.pose().pushPose();
                g.pose().translate(bookX + bookWidth / 2.0f, footerY, 0);
                g.pose().scale(btnScale, btnScale, 1.0f);
                int color = hover ? 0xFF66FF66 : 0xFFCCDDAA;
                g.drawCenteredString(font, btn, 0, 0, color);
                g.pose().popPose();
            }
        } else {
            Component needMore = Component.translatable("screen.noellesroles.great_detective.need_more", 3 - clues.size());
            drawScaledCentered(g, needMore, footerY, 0.85f, 0xFF997766);
        }
    }
    private void drawContentLine(GuiGraphics g, Component text, int screenY, int color) {
        if (text.getString().isEmpty())
            return;
        g.pose().pushPose();
        g.pose().translate(contentX, screenY, 0);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }
    private void drawScaledCentered(GuiGraphics g, Component text, int screenY, float relScale, int color) {
        String raw = text.getString();
        if (raw.isEmpty())
            return;
        g.pose().pushPose();
        g.pose().translate(bookX + bookWidth / 2.0f, screenY, 0);
        g.pose().scale(scale * relScale, scale * relScale, 1.0f);
        g.drawCenteredString(font, text, 0, 0, color);
        g.pose().popPose();
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button))
            return true;
        if (button == 0 && targetBtnVisible && currentKiller != null && mouseX >= targetBtnX && mouseX <= targetBtnX + targetBtnW
                && mouseY >= targetBtnY && mouseY <= targetBtnY + targetBtnH) {
            ClientPlayNetworking.send(new GreatDetectiveRevealC2SPacket(currentKiller));
            return true;
        }
        return false;
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers))
            return true;
        if (keyCode == 263 || keyCode == 266) {
            pageBack();
            return true;
        }
        if (keyCode == 262 || keyCode == 267) {
            pageForward();
            return true;
        }
        return false;
    }
}
