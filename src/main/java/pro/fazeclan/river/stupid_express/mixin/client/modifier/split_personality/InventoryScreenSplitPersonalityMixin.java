// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.mixin.client.modifier.split_personality;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.client.gui.widget.SplitPersonalityChoiceWidget;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
@Mixin(LimitedInventoryScreen.class)
public abstract class InventoryScreenSplitPersonalityMixin extends LimitedHandledScreen<InventoryMenu> {
    @Unique
    private Button sacrificeButton;
    @Unique
    private Button betrayButton;
    @Unique
    private Button hiddenButton;
    @Unique
    private SplitPersonalityComponent component;
    @Unique
    private boolean hiddenText = false;
    public InventoryScreenSplitPersonalityMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void stupid_express(CallbackInfo ci) {
        LimitedInventoryScreen self = (LimitedInventoryScreen) (Object) this;
        Player player = this.minecraft.player;
        this.component = player != null ? SplitPersonalityComponent.KEY.getNullable(player) : null;
        if (component != null && component.getMainPersonality() != null && component.getSecondPersonality() != null
                && !component.isDeath()) {
            SplitPersonalityChoiceWidget widgetFactory = new SplitPersonalityChoiceWidget(player);
            int buttonX = self.width / 2 - 110;
            int buttonY = self.height / 2 + 60;
            this.sacrificeButton = widgetFactory.createSacrificeButton(buttonX, buttonY);
            this.betrayButton = widgetFactory.createBetrayButton(buttonX + 110, buttonY);
            this.hiddenButton = Button.builder(Component.translatable("hud.stupid_express.split_personality.hidden"), (b) -> {
                        this.hiddenText = true;
                        this.betrayButton.visible = false;
                        this.sacrificeButton.visible = false;
                        this.hiddenButton.visible = false;
                    }).bounds(self.width / 2 - 50, buttonY + 44, 100, 20).build();
            self.addRenderableWidget(this.sacrificeButton);
            self.addRenderableWidget(this.betrayButton);
            self.addRenderableWidget(this.hiddenButton);
        }
    }
    @Inject(method = "render", at = @At("TAIL"))
    private void stupid_express$onRender(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.hiddenText)
            return;
        LimitedInventoryScreen self = (LimitedInventoryScreen) (Object) this;
        Player player = this.minecraft.player;
        if (component == null && player != null) { component = SplitPersonalityComponent.KEY.getNullable(player); }
        if (component != null && component.getMainPersonality() != null && !component.isDeath()) {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
            int centerX = self.width / 2;
            int centerY = self.height / 2;
            MutableComponent titleText = Component.translatable("screen.stupid_express.split_personality.inventory.choice.title")
                    .withStyle(ChatFormatting.GOLD);
            guiGraphics.drawCenteredString(client.font, titleText, centerX, centerY + 30, 0xFFFF00);
            MutableComponent hintText = Component.translatable("or_2_argu",
                    Component.translatable("hud.stupid_express.split_personality.sacrifice").withStyle(ChatFormatting.GREEN),
                    Component.translatable("hud.stupid_express.split_personality.betray").withStyle(ChatFormatting.GOLD))
                    .withStyle(ChatFormatting.GRAY);
            guiGraphics.drawCenteredString(client.font, hintText, centerX, centerY + 45, 0xAAAAAA);
            if (component.isMainPersonality()) {
                MutableComponent mainChoice = component
                        .getMainPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                                ? Component.translatable("hud.stupid_express.split_personality.choice_now", Component
                                                .translatable("hud.stupid_express.split_personality.sacrifice")
                                                .withStyle(ChatFormatting.DARK_GREEN)).withStyle(ChatFormatting.WHITE)
                                : Component.translatable("hud.stupid_express.split_personality.choice_now",
                                        Component.translatable("hud.stupid_express.split_personality.betray")
                                                .withStyle(ChatFormatting.DARK_RED)).withStyle(ChatFormatting.WHITE);
                guiGraphics.drawCenteredString(client.font, mainChoice, centerX, centerY + 85, 0xFFFFFF);
            } else {
                MutableComponent secondChoice = component
                        .getSecondPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                                ? Component.translatable("hud.stupid_express.split_personality.choice_now", Component
                                                .translatable("hud.stupid_express.split_personality.sacrifice")
                                                .withStyle(ChatFormatting.DARK_GREEN)).withStyle(ChatFormatting.WHITE)
                                : Component.translatable("hud.stupid_express.split_personality.choice_now",
                                        Component.translatable("hud.stupid_express.split_personality.betray")
                                                .withStyle(ChatFormatting.DARK_RED)).withStyle(ChatFormatting.WHITE);
                guiGraphics.drawCenteredString(client.font, secondChoice, centerX, centerY + 85, 0xFFFFFF);
            }
        }
    }
}
