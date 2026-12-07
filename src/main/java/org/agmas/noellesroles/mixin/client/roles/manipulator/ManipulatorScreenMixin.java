// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.manipulator;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
import org.agmas.noellesroles.client.widget.ManipulatorPlayerWidget;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket;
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
public abstract class ManipulatorScreenMixin extends LimitedHandledScreen<InventoryMenu> implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider MANIPULATOR_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
        @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
        @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
    };
    @Shadow @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<PlayerInfo> manipulator$roleScreenHelper;
    public ManipulatorScreenMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Unique
    private RoleScreenHelper<PlayerInfo> manipulator$getRoleScreenHelper() {
        if (manipulator$roleScreenHelper == null) {
            manipulator$roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.MANIPULATOR, this::manipulator$createWidget,
                    MANIPULATOR_TEXT_PROVIDER, this::manipulator$drawSelectionHint, this::manipulator$getEligiblePlayers
            );
        }
        return manipulator$roleScreenHelper;
    }
    @Unique
    private ManipulatorPlayerWidget manipulator$createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        ManipulatorPlayerWidget widget = new ManipulatorPlayerWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity
        );
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private void manipulator$drawSelectionHint(GuiGraphics context, java.awt.Point point) {
        Minecraft client = Minecraft.getInstance();
        Component text = Component.translatable("hud.manipulator.player_selection");
        int color = Color.RED.getRGB();
        int textWidth = client.font.width(text);
        context.drawString(client.font, text, point.x - textWidth / 2, point.y + 40, color);
    }
    @Unique
    private List<PlayerInfo> manipulator$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getOnlinePlayers().stream().filter(a -> manipulator$isEligibleControlTarget(client, a))
                .collect(Collectors.toList());
    }
    @Unique
    private boolean manipulator$isEligibleControlTarget(Minecraft client, PlayerInfo info) {
        if (info.getProfile().getId().equals(player.getUUID()) || info.getGameMode() != GameType.ADVENTURE) { return false; }
        if (client.level == null) { return false; }
        return client.level.getPlayerByUUID(info.getProfile().getId()) instanceof AbstractClientPlayer targetPlayer
                && player.distanceTo(targetPlayer) <= ManipulatorPlayerComponent.DIRECT_CONTROL_RANGE;
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void manipulator$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        manipulator$getRoleScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void manipulator$onInit(CallbackInfo ci) {
        if (player != null && ModRoles.MANIPULATOR != null) {
            ManipulatorPlayerComponent comp = ManipulatorPlayerComponent.KEY.getNullable(player);
            if (comp != null && comp.isControlling) { ClientPlayNetworking.send(new ManipulatorControlInputC2SPacket(0, 0f, 0f, true)); }
        }
        if (manipulator$roleScreenHelper != null) { manipulator$roleScreenHelper.getPaginationHelper().clearManagedWidgets(this); }
        manipulator$getRoleScreenHelper().onInit(this);
    }
}
