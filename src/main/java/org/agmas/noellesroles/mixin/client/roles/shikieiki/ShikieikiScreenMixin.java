// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.shikieiki;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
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
import org.agmas.noellesroles.client.widget.ShikieikiPlayerWidget;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.awt.*;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
@Environment(EnvType.CLIENT)
@Mixin(LimitedInventoryScreen.class)
public abstract class ShikieikiScreenMixin extends LimitedHandledScreen<InventoryMenu> implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider SHIKIEIKI_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
        @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
        @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
    };
    @Shadow @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<UUID> shikieiki$roleScreenHelper;
    public ShikieikiScreenMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Unique
    private RoleScreenHelper<UUID> shikieiki$getRoleScreenHelper() {
        if (shikieiki$roleScreenHelper == null) {
            shikieiki$roleScreenHelper = new RoleScreenHelper<>(player, THMiscRoles.SHIKIEIKI, this::shikieiki$createWidget, SHIKIEIKI_TEXT_PROVIDER,
                this::shikieiki$drawTip, this::shikieiki$getEligiblePlayers
            );
        }
        return shikieiki$roleScreenHelper;
    }
    @Unique
    private ShikieikiPlayerWidget shikieiki$createWidget(int x, int y, UUID playerUUID, int index) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null) { return null; }
        PlayerInfo playerListEntry = client.player.connection.getPlayerInfo(playerUUID);
        if (playerListEntry == null) { return null; }
        ShikieikiPlayerWidget widget = new ShikieikiPlayerWidget((LimitedInventoryScreen) (Object) this,
            x, y, playerUUID, playerListEntry, player.level(),index
        );
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void shikieiki$drawTip(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.font == null) { return; }
        Component text = Component.translatable("hud.shikieiki.tip");
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, Color.RED.getRGB());
    }
    @Unique
    private List<UUID> shikieiki$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.player.connection == null
                || client.level == null || player == null) {
            return List.of();
        }
        SREAbilityPlayerComponent cca = SREAbilityPlayerComponent.KEY.getNullable(player);
        boolean includeDead = cca != null && cca.status == 1;
        return client.player.connection.getOnlinePlayerIds().stream()
                .filter(uuid -> !uuid.equals(player.getUUID()))
                .filter(uuid -> {
                    PlayerInfo entry = client.player.connection.getPlayerInfo(uuid);
                    if (entry == null) {
                        return false;
                    }
                    GameType mode = entry.getGameMode();
                    return mode == GameType.ADVENTURE || (includeDead && mode == GameType.SPECTATOR);
                }).collect(Collectors.toList());
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void shikieiki$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        shikieiki$getRoleScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void shikieiki$onInit(CallbackInfo ci) { shikieiki$getRoleScreenHelper().onInit(this); }
}
