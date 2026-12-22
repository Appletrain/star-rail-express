// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.client.gui.widget.SplitPersonalityChoiceWidget;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;
final class SplitPersonalityPanel extends BuiltinInventoryPanels.Panel {
    static final int STANDARD_BUTTON_WIDTH = 100;
    static final int STANDARD_BUTTON_GAP = 10;
    static final int STANDARD_HIDE_WIDTH = 100;
    static final int BUTTON_HEIGHT = 20;
    static final int COMPACT_CHOICE_WIDTH = 68;
    static final int COMPACT_HIDE_WIDTH = 58;
    static final int COMPACT_GAP = 6;
    static final int BOTTOM_MARGIN = 6;
    static final int TOP_MARGIN = 8;
    static final int STANDARD_BLOCK_HEIGHT = 74;
    static final int COMPACT_BLOCK_HEIGHT = 32;

    record Layout(
            boolean compact,
            int centerX,
            int titleY,
            int hintY,
            int sacrificeX,
            int betrayX,
            int choiceButtonY,
            int choiceButtonWidth,
            int choiceTextY,
            int hideX,
            int hideY,
            int hideWidth,
            int bottomY
    ) {}

    static Layout solveLayout(int screenWidth, int screenHeight, int lowerContentBottomY) {
        int centerX = screenWidth / 2;
        int safeBottom = screenHeight - BOTTOM_MARGIN;
        int availableBelow = safeBottom - Math.max(0, lowerContentBottomY);
        if (availableBelow < STANDARD_BLOCK_HEIGHT + 4) {
            int top = Math.min(Math.max(TOP_MARGIN, lowerContentBottomY + 2),
                    Math.max(TOP_MARGIN, safeBottom - COMPACT_BLOCK_HEIGHT));
            int rowWidth = COMPACT_CHOICE_WIDTH * 2 + COMPACT_HIDE_WIDTH + COMPACT_GAP * 2;
            int rowStartX = centerX - rowWidth / 2;
            int buttonsY = top + 12;
            return new Layout(
                    true,
                    centerX,
                    top,
                    top,
                    rowStartX,
                    rowStartX + COMPACT_CHOICE_WIDTH + COMPACT_GAP,
                    buttonsY,
                    COMPACT_CHOICE_WIDTH,
                    top,
                    rowStartX + (COMPACT_CHOICE_WIDTH + COMPACT_GAP) * 2,
                    buttonsY,
                    COMPACT_HIDE_WIDTH,
                    buttonsY + BUTTON_HEIGHT
            );
        }
        int preferredTop = Math.max(screenHeight / 2 + 30, lowerContentBottomY + 4);
        int maxTop = Math.max(TOP_MARGIN, safeBottom - STANDARD_BLOCK_HEIGHT);
        int top = Math.min(preferredTop, maxTop);
        int rowWidth = STANDARD_BUTTON_WIDTH * 2 + STANDARD_BUTTON_GAP;
        int sacrificeX = centerX - rowWidth / 2;
        int betrayX = sacrificeX + STANDARD_BUTTON_WIDTH + STANDARD_BUTTON_GAP;
        int buttonsY = top + 21;
        int choiceTextY = buttonsY + BUTTON_HEIGHT + 2;
        int hideY = choiceTextY + 11;
        return new Layout(
                false,
                centerX,
                top,
                top + 10,
                sacrificeX,
                betrayX,
                buttonsY,
                STANDARD_BUTTON_WIDTH,
                choiceTextY,
                centerX - STANDARD_HIDE_WIDTH / 2,
                hideY,
                STANDARD_HIDE_WIDTH,
                hideY + BUTTON_HEIGHT
        );
    }

    static boolean shouldDisplay(
            boolean gameRunning,
            boolean resting,
            boolean hasMain,
            boolean hasSecond,
            boolean isDeath,
            int tempRevivalStartTick) {
        return gameRunning && !resting && hasMain && hasSecond && !isDeath && tempRevivalStartTick <= 0;
    }

    static boolean isComponentEditable(@Nullable SplitPersonalityComponent component) {
        return component != null
                && shouldDisplay(true, false,
                        component.getMainPersonality() != null,
                        component.getSecondPersonality() != null,
                        component.isDeath(),
                        component.getTemporaryRevivalStartTick());
    }

    static boolean shouldDisplay(boolean gameRunning, boolean resting, @Nullable SplitPersonalityComponent component) {
        return gameRunning && !resting && isComponentEditable(component);
    }

    static String choiceTranslationKey(@Nullable ChoiceType choice) {
        if (choice == ChoiceType.SACRIFICE) {
            return "hud.stupid_express.split_personality.sacrifice";
        }
        if (choice == ChoiceType.BETRAY) {
            return "hud.stupid_express.split_personality.betray";
        }
        return "hud.stupid_express.split_personality.choice_none";
    }

    static ChatFormatting choiceFormatting(@Nullable ChoiceType choice) {
        if (choice == ChoiceType.SACRIFICE) {
            return ChatFormatting.DARK_GREEN;
        }
        if (choice == ChoiceType.BETRAY) {
            return ChatFormatting.DARK_RED;
        }
        return ChatFormatting.GRAY;
    }

    SplitPersonalityPanel(LimitedInventoryScreen screen) { super(screen); }

    private Button sacrificeButton;
    private Button betrayButton;
    private Button hiddenButton;
    private SplitPersonalityComponent component;
    private boolean hiddenText = false;
    private Layout lastLayout;

    private boolean isPanelActive(@Nullable Player player, @Nullable SplitPersonalityComponent comp) {
        boolean resting = player != null && PlayerEliminationEvents.IS_RESTING.invoker().matches(player);
        return shouldDisplay(screen.isRoundInventoryActive(), resting, comp);
    }

    private Layout computeCurrentLayout() {
        return solveLayout(screen.width, screen.height, screen.getLowerContentBottomY());
    }

    private void applyLayoutAndState(Layout layout, boolean visible, @Nullable ChoiceType currentChoice) {
        this.lastLayout = layout;
        if (this.sacrificeButton != null) {
            this.sacrificeButton.setPosition(layout.sacrificeX(), layout.choiceButtonY());
            this.sacrificeButton.setWidth(layout.choiceButtonWidth());
            this.sacrificeButton.visible = visible;
            this.sacrificeButton.active = visible && currentChoice != ChoiceType.SACRIFICE;
        }
        if (this.betrayButton != null) {
            this.betrayButton.setPosition(layout.betrayX(), layout.choiceButtonY());
            this.betrayButton.setWidth(layout.choiceButtonWidth());
            this.betrayButton.visible = visible;
            this.betrayButton.active = visible && currentChoice != ChoiceType.BETRAY;
        }
        if (this.hiddenButton != null) {
            this.hiddenButton.setPosition(layout.hideX(), layout.hideY());
            this.hiddenButton.setWidth(layout.hideWidth());
            this.hiddenButton.visible = visible;
            this.hiddenButton.active = visible;
        }
    }

    private void hideAllButtons() {
        if (this.sacrificeButton != null) {
            this.sacrificeButton.visible = false;
            this.sacrificeButton.active = false;
        }
        if (this.betrayButton != null) {
            this.betrayButton.visible = false;
            this.betrayButton.active = false;
        }
        if (this.hiddenButton != null) {
            this.hiddenButton.visible = false;
            this.hiddenButton.active = false;
        }
    }

    @Override
    public void beforeInit() {
        this.sacrificeButton = null;
        this.betrayButton = null;
        this.hiddenButton = null;
        this.lastLayout = null;
        Player player = screen.player;
        this.component = player != null ? SplitPersonalityComponent.KEY.getNullable(player) : null;
        if (!isPanelActive(player, this.component)) {
            return;
        }
        Layout layout = computeCurrentLayout();
        SplitPersonalityChoiceWidget widgetFactory = new SplitPersonalityChoiceWidget(player);
        this.sacrificeButton = widgetFactory.createSacrificeButton(
                layout.sacrificeX(), layout.choiceButtonY(), layout.choiceButtonWidth(), BUTTON_HEIGHT);
        this.betrayButton = widgetFactory.createBetrayButton(
                layout.betrayX(), layout.choiceButtonY(), layout.choiceButtonWidth(), BUTTON_HEIGHT);
        this.hiddenButton = Button.builder(Component.translatable("hud.stupid_express.split_personality.hidden"), b -> {
            this.hiddenText = true;
            hideAllButtons();
        }).bounds(layout.hideX(), layout.hideY(), layout.hideWidth(), BUTTON_HEIGHT).build();
        applyLayoutAndState(layout, !this.hiddenText, SplitPersonalityChoiceWidget.getOwnChoice(this.component));
        screen.addDrawableChild(this.sacrificeButton);
        screen.addDrawableChild(this.betrayButton);
        screen.addDrawableChild(this.hiddenButton);
    }

    @Override
    public void afterInit() {
        if (this.sacrificeButton == null && this.betrayButton == null && this.hiddenButton == null) {
            return;
        }
        Player player = screen.player;
        this.component = player != null ? SplitPersonalityComponent.KEY.getNullable(player) : null;
        boolean show = isPanelActive(player, this.component) && !this.hiddenText;
        applyLayoutAndState(computeCurrentLayout(), show, SplitPersonalityChoiceWidget.getOwnChoice(this.component));
    }

    private void syncButtons() {
        Player player = screen.player;
        this.component = player != null ? SplitPersonalityComponent.KEY.getNullable(player) : null;
        if (!isPanelActive(player, this.component) || this.hiddenText) {
            hideAllButtons();
            return;
        }
        applyLayoutAndState(computeCurrentLayout(), true, SplitPersonalityChoiceWidget.getOwnChoice(this.component));
    }

    @Override
    public void beforeRender(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        syncButtons();
    }

    @Override
    public void afterRender(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        Player player = screen.player;
        this.component = player != null ? SplitPersonalityComponent.KEY.getNullable(player) : null;
        if (!isPanelActive(player, this.component)) {
            hideAllButtons();
            return;
        }
        if (this.hiddenText) {
            hideAllButtons();
            return;
        }
        ChoiceType currentChoice = SplitPersonalityChoiceWidget.getOwnChoice(this.component);
        Layout layout = this.lastLayout != null ? this.lastLayout : computeCurrentLayout();
        MutableComponent choiceText = Component.translatable("hud.stupid_express.split_personality.choice_now",
                Component.translatable(choiceTranslationKey(currentChoice)).withStyle(choiceFormatting(currentChoice)))
                .withStyle(ChatFormatting.WHITE);
        Minecraft client = Minecraft.getInstance();
        if (layout.compact()) {
            guiGraphics.drawCenteredString(client.font, choiceText, layout.centerX(), layout.choiceTextY(), 0xFFFFFF);
            return;
        }
        MutableComponent titleText = Component.translatable("screen.stupid_express.split_personality.inventory.choice.title")
                .withStyle(ChatFormatting.GOLD);
        guiGraphics.drawCenteredString(client.font, titleText, layout.centerX(), layout.titleY(), 0xFFFF00);
        MutableComponent hintText = Component.translatable("or_2_argu",
                Component.translatable("hud.stupid_express.split_personality.sacrifice").withStyle(ChatFormatting.GREEN),
                Component.translatable("hud.stupid_express.split_personality.betray").withStyle(ChatFormatting.GOLD))
                .withStyle(ChatFormatting.GRAY);
        guiGraphics.drawCenteredString(client.font, hintText, layout.centerX(), layout.hintY(), 0xAAAAAA);
        guiGraphics.drawCenteredString(client.font, choiceText, layout.centerX(), layout.choiceTextY(), 0xFFFFFF);
    }
}
