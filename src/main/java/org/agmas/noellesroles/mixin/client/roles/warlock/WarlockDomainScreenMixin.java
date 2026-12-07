// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.warlock;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.WarlockDomainWidget;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.awt.Color;
import java.util.List;
import java.util.stream.Collectors;
@Mixin(LimitedInventoryScreen.class)
public abstract class WarlockDomainScreenMixin {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider WARLOCK_TEXT_PROVIDER =
            new PlayerPaginationHelper.PaginationTextProvider() {
                @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
                @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
                @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
            };
    @Unique
    private RoleScreenHelper<PlayerInfo> warlock$helper;
    @Unique
    private RoleScreenHelper<PlayerInfo> warlock$getHelper() {
        if (warlock$helper == null) {
            warlock$helper = new RoleScreenHelper<>(Minecraft.getInstance().player, ModRoles.WARLOCK,
                    this::warlock$createWidget, WARLOCK_TEXT_PROVIDER, this::warlock$drawHint,
                    this::warlock$getEligibleVictims);
        }
        return warlock$helper;
    }
    @Unique
    private WarlockDomainWidget warlock$createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        WarlockDomainWidget widget = new WarlockDomainWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity);
        ((PlayerPaginationHelper.ScreenWithChildren) this).addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void warlock$drawHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.warlock.domain_selection");
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.RED.getRGB());
    }
    @Unique
    private List<PlayerInfo> warlock$getEligibleVictims() {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer self = client.player;
        if (client.level == null || self == null) { return List.of(); }
        WarlockPlayerComponent comp = WarlockPlayerComponent.KEY.getNullable(self);
        if (comp == null) { return List.of(); }
        long gameTime = client.level.getGameTime();
        return client.getConnection().getOnlinePlayers().stream().filter(info -> info.getGameMode() == GameType.ADVENTURE)
                .filter(info -> {
                    Long end = comp.cursedPlayers.get(info.getProfile().getId());
                    return end != null && end > gameTime;
                }).collect(Collectors.toList());
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void warlock$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        warlock$getHelper().onRender(context, (PlayerPaginationHelper.ScreenWithChildren) this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void warlock$onInit(CallbackInfo ci) {
        if (warlock$helper != null) {
            warlock$helper.getPaginationHelper()
                    .clearManagedWidgets((PlayerPaginationHelper.ScreenWithChildren) this);
        }
        warlock$getHelper().onInit((PlayerPaginationHelper.ScreenWithChildren) this);
    }
}
