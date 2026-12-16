// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.ModalTransition;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion.VectorBatch;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.SleeperButton;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent;
import org.agmas.noellesroles.packet.DoomedSinnerFateRevealS2CPacket;

import java.util.List;

/**
 * 「宿命罪人审判卷宗 (Doomed Sinner Fate Decree)」
 *
 * <p>升级至 {@link SleeperModalChrome} 午夜摩洛哥深蓝皮革 + 双层黄铜切角外框 + 火漆紫红命运卷宗行与
 * {@link SleeperButton}，零原版灰石按钮，零 1.21 二次模糊。</p>
 */
public class DoomedSinnerFateScreen extends Screen {
    private static final int ROW_HEIGHT = 22;

    private final String targetName;
    private final List<String> killMethods;
    private final ModalTransition modalTransition = SleeperModalChrome.newModalTransition();

    private Rect panelRect;
    private Rect closeBtnRect;
    private Rect trayRect;

    public DoomedSinnerFateScreen(DoomedSinnerFateRevealS2CPacket payload) {
        super(Component.translatable("screen.noellesroles.doomed_sinner.title"));
        this.targetName = payload.targetName();
        this.killMethods = payload.killMethods();
    }

    private void computeLayout() {
        boolean compact = this.height <= 285 || this.width <= 500;
        int panelW = Math.min(compact ? 276 : 296, Math.max(240, this.width - 24));
        int panelH = Math.min(compact ? 184 : 198, Math.max(162, this.height - 34));
        int panelX = (this.width - panelW) / 2;
        int panelY = (this.height - panelH) / 2;

        this.panelRect = new Rect(panelX, panelY, panelW, panelH);
        this.closeBtnRect = new Rect(panelX + panelW - 22, panelY + 5, 16, 16);
        int padX = 12;
        int trayTop = panelY + SleeperModalChrome.HEADER_HEIGHT + 22;
        this.trayRect = new Rect(panelX + padX, trayTop, panelW - padX * 2, Math.max(68, panelH - (trayTop - panelY) - 32));
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        computeLayout();
        addRenderableWidget(new SleeperButton(
                panelRect.x() + panelRect.w() / 2 - 50,
                panelRect.bottom() - 25,
                100, 19,
                Component.translatable("gui.done"),
                true,
                b -> onClose()
        ));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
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

            String targetStr = SleeperModalChrome.truncatePlain(
                    this.font,
                    TrainHudChrome.cleanPlainText(
                            Component.translatable("screen.noellesroles.doomed_sinner.target", targetName)),
                    panelRect.w() - 24
            );
            NocturnalUiMotion.drawSafeString(
                    g, this.font, targetStr,
                    panelRect.x() + (panelRect.w() - this.font.width(targetStr)) / 2,
                    panelRect.y() + SleeperModalChrome.HEADER_HEIGHT + 7,
                    SleeperModalChrome.BRASS_HI, true
            );

            Rect t = trayRect;
            VectorBatch geo = VectorBatch.begin(g);
            geo.fillChamferGradientOctagon(t.x(), t.y(), t.w(), t.h(), 3.0f, 0xD8070B16, 0xE60A1120);
            geo.strokeChamferOctagonRing(t.x(), t.y(), t.w(), t.h(), 3.0f, 1.0f,
                    0x889B5A8E, 0x668A6A35, SleeperModalChrome.BRASS_DARK);
            geo.end();

            if (killMethods.isEmpty()) {
                String emptyStr = TrainHudChrome.cleanPlainText(
                        Component.translatable("screen.noellesroles.doomed_sinner.no_kills"));
                NocturnalUiMotion.drawSafeString(
                        g, this.font, emptyStr,
                        t.x() + (t.w() - this.font.width(emptyStr)) / 2,
                        t.y() + (t.h() - 8) / 2,
                        SleeperModalChrome.TEXT_MUTED, false
                );
            } else {
                int y = t.y() + 8;
                for (int i = 0; i < killMethods.size(); i++) {
                    if (y + ROW_HEIGHT - 2 > t.bottom() - 4) {
                        break;
                    }
                    ResourceLocation reason = ResourceLocation.tryParse(killMethods.get(i));
                    Component reasonText = reason == null
                            ? Component.literal(killMethods.get(i))
                            : Component.translatable(DoomedSinnerPlayerComponent.deathReasonKey(reason));

                    g.fill(t.x() + 6, y, t.right() - 6, y + 18, 0x55181E34);
                    g.fill(t.x() + 6, y, t.x() + 9, y + 18, 0xFFC0659A);
                    String entryStr = SleeperModalChrome.truncatePlain(
                            this.font,
                            TrainHudChrome.cleanPlainText(Component.translatable(
                                    "screen.noellesroles.doomed_sinner.kill_entry", i + 1, reasonText)),
                            t.w() - 24
                    );
                    NocturnalUiMotion.drawSafeString(
                            g, this.font, entryStr,
                            t.x() + 14, y + 5,
                            SleeperModalChrome.TEXT_CHAMPAGNE, false
                    );
                    y += ROW_HEIGHT;
                }
            }

            super.render(g, mouseX, mouseY, partialTick);
        } finally {
            SleeperModalChrome.endModalContent(g);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
