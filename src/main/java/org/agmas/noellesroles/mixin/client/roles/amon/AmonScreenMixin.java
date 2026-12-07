// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.amon;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
import org.agmas.noellesroles.client.widget.AmonPlayerWidget;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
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
@Environment(EnvType.CLIENT)
@Mixin(LimitedInventoryScreen.class)
public abstract class AmonScreenMixin extends LimitedHandledScreen<InventoryMenu> implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider AMON_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
        @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
        @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
    };
    @Shadow @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<PlayerInfo> amonRoleScreenHelper;
    public AmonScreenMixin(InventoryMenu handler, Inventory inventory, Component title) { super(handler, inventory, title); }
    @Unique
    private RoleScreenHelper<PlayerInfo> getAmonRoleScreenHelper() {
        if (amonRoleScreenHelper == null) {
            amonRoleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.AMON, this::createAmonWidget,
                    AMON_TEXT_PROVIDER, this::drawAmonSelectionHint, this::getAmonEligiblePlayers
            );
        }
        return amonRoleScreenHelper;
    }
    @Unique
    private AmonPlayerWidget createAmonWidget(int x, int y, PlayerInfo playerEntity, int index) {
        AmonPlayerWidget widget = new AmonPlayerWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity
        );
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void drawAmonSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) { return; }
        Component text = Component.translatable("hud.amon.player_selection");
        int color = new Color(170, 0, 170).getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    @Unique
    private List<PlayerInfo> getAmonEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || client.player == null || client.getConnection() == null || player == null) {
            return List.of();
        }
        AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(player);
        if (comp == null) { return List.of(); }
        java.util.Set<java.util.UUID> matured = comp.clientMaturedHosts;
        if (matured == null || matured.isEmpty()) { return List.of(); }
        return client.getConnection().getOnlinePlayers().stream().filter(a -> matured.contains(a.getProfile().getId())
                        && !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()) && a.getGameMode() == GameType.ADVENTURE)
                .collect(Collectors.toList());
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void amon$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        getAmonRoleScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void amon$onInit(CallbackInfo ci) {
        if (amonRoleScreenHelper != null) { amonRoleScreenHelper.getPaginationHelper().clearManagedWidgets(this); }
        getAmonRoleScreenHelper().onInit(this);
    }
}
