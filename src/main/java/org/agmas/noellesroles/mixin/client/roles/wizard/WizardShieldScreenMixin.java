// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.wizard;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.WizardShieldWidget;
import org.agmas.noellesroles.game.roles.killer.wizard.WizardPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;
@Mixin(LimitedInventoryScreen.class)
public abstract class WizardShieldScreenMixin extends LimitedHandledScreen<InventoryMenu>
        implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider WIZARD_TEXT_PROVIDER =
            new PlayerPaginationHelper.PaginationTextProvider() {
                @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
                @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
                @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
            };
    @Shadow
    @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<PlayerInfo> wizardScreenHelper;
    public WizardShieldScreenMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Unique
    private RoleScreenHelper<PlayerInfo> wizard$getScreenHelper() {
        if (wizardScreenHelper == null) {
            wizardScreenHelper = new RoleScreenHelper<>(player, ModRoles.WIZARD, this::wizard$createWidget, WIZARD_TEXT_PROVIDER,
                    this::wizard$drawSelectionHint, this::wizard$getEligiblePlayers);
        }
        return wizardScreenHelper;
    }
    @Unique
    private net.minecraft.client.gui.components.Button wizard$createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        WizardShieldWidget widget = new WizardShieldWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity);
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void wizard$drawSelectionHint(GuiGraphics context, Point point) {
        Minecraft client = Minecraft.getInstance();
        WizardPlayerComponent comp = WizardPlayerComponent.KEY.getNullable(client.player);
        if (comp == null || comp.selectedSpell != WizardPlayerComponent.Spell.ARMOR) { return; }
        Component text = Component.translatable("hud.wizard.player_selection");
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.CYAN.getRGB());
    }
    @Unique
    private List<PlayerInfo> wizard$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        WizardPlayerComponent comp = WizardPlayerComponent.KEY.getNullable(player);
        if (comp == null || comp.selectedSpell != WizardPlayerComponent.Spell.ARMOR) { return List.of(); }
        return client.getConnection().getOnlinePlayers().stream().filter(a -> !a.getProfile().getId().equals(player.getUUID())
                        && a.getGameMode() == GameType.ADVENTURE).collect(Collectors.toList());
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void wizard$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        wizard$getScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("TAIL"))
    private void wizard$onInit(CallbackInfo ci) {
        if (wizardScreenHelper != null) { wizardScreenHelper.getPaginationHelper().clearManagedWidgets(this); }
        wizard$getScreenHelper().onInit(this);
    }
}
