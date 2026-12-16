// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.morphling;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.MorphlingPlayerWidget;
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
public abstract class MorphlingScreenMixin extends LimitedHandledScreen<InventoryMenu> implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider MORPHLING_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
        @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
        @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
    };
    @Shadow @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<PlayerInfo> morphling$roleScreenHelper;
    public MorphlingScreenMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Unique
    private RoleScreenHelper<PlayerInfo> morphling$getRoleScreenHelper() {
        if (morphling$roleScreenHelper == null) {
            morphling$roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.MORPHLING, this::morphling$createWidget,
                    MORPHLING_TEXT_PROVIDER, this::morphling$drawSelectionHint, this::morphling$getEligiblePlayers
            );
        }
        return morphling$roleScreenHelper;
    }
    @Unique
    private MorphlingPlayerWidget morphling$createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        MorphlingPlayerWidget widget = new MorphlingPlayerWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity
        );
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void morphling$drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.morphling.player_selection");
        int color = Color.CYAN.getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    @Unique
    private List<PlayerInfo> morphling$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getListedOnlinePlayers().stream().filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID())
                && a.getGameMode() == net.minecraft.world.level.GameType.ADVENTURE)
                .collect(Collectors.toList());
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void morphling$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        morphling$getRoleScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void morphling$onInit(CallbackInfo ci) {
        if (morphling$roleScreenHelper != null) { morphling$roleScreenHelper.getPaginationHelper().clearManagedWidgets(this); }
        morphling$getRoleScreenHelper().onInit(this);
    }
}
