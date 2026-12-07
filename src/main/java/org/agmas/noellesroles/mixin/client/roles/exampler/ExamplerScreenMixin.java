// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.exampler;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.ExamplerPlayerWidget;
import org.agmas.noellesroles.client.widget.SwapperPlayerWidget;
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
public abstract class ExamplerScreenMixin extends LimitedHandledScreen<InventoryMenu>
        implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider EXAMPLER_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
        @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
        @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
    };
    @Shadow
    @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<PlayerInfo> exampler$roleScreenHelper;
    public ExamplerScreenMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Unique
    private RoleScreenHelper<PlayerInfo> exampler$getRoleScreenHelper() {
        if (exampler$roleScreenHelper == null) {
            exampler$roleScreenHelper = new RoleScreenHelper<>(player, ModRoles.EXAMPLER, this::exampler$createWidget, EXAMPLER_TEXT_PROVIDER,
                    this::exampler$drawSelectionHint, this::exampler$getEligiblePlayers);
        }
        return exampler$roleScreenHelper;
    }
    @Unique
    private ExamplerPlayerWidget exampler$createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        ExamplerPlayerWidget widget = new ExamplerPlayerWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity);
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void exampler$drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text;
        int color;
        text = Component.translatable("screen.exampler.select_player");
        color = Color.CYAN.getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    @Unique
    private List<PlayerInfo> exampler$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getListedOnlinePlayers().stream()
                .filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()) && a.getGameMode() == GameType.ADVENTURE)
                .collect(Collectors.toList());
    }
    @Unique
    private boolean exampler$isPlayerInAdventureMode(AbstractClientPlayer targetPlayer) {
        Minecraft client = Minecraft.getInstance();
        PlayerInfo entry = client.player.connection.getPlayerInfo(targetPlayer.getUUID());
        return entry != null && entry.getGameMode() == GameType.ADVENTURE;
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void exampler$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        exampler$getRoleScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void exampler$onInit(CallbackInfo ci) {
        SwapperPlayerWidget.playerChoiceOne = null;
        exampler$getRoleScreenHelper().onInit(this);
    }
}
