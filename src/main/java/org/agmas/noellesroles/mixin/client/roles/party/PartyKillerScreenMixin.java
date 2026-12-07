// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.party;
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
import org.agmas.noellesroles.client.widget.PartyKillerPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;
import java.util.stream.Collectors;
@Mixin(LimitedInventoryScreen.class)
public abstract class PartyKillerScreenMixin extends LimitedHandledScreen<InventoryMenu> implements PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider PARTY_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
        @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
        @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
    };
    @Shadow @Final
    public LocalPlayer player;
    @Unique
    private RoleScreenHelper<PlayerInfo> partyKiller$roleScreenHelper;
    public PartyKillerScreenMixin(InventoryMenu handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }
    @Unique
    private RoleScreenHelper<PlayerInfo> partyKiller$getRoleScreenHelper() {
        if (partyKiller$roleScreenHelper == null) {
            partyKiller$roleScreenHelper = new RoleScreenHelper<PlayerInfo>(player, ModRoles.PARTY_KILLER, this::partyKiller$createWidget,
                    PARTY_TEXT_PROVIDER, null, this::partyKiller$getEligiblePlayers
            );
        }
        return partyKiller$roleScreenHelper;
    }
    @Unique
    private PartyKillerPlayerWidget partyKiller$createWidget(int x, int y, PlayerInfo playerEntity, int index) {
        PartyKillerPlayerWidget widget = new PartyKillerPlayerWidget((LimitedInventoryScreen) (Object) this, x, y, playerEntity
        );
        addDrawableChild(widget);
        return widget;
    }
    @Unique
    private List<PlayerInfo> partyKiller$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) { return List.of(); }
        return client.getConnection().getListedOnlinePlayers().stream().filter(a -> !java.util.Objects.equals(a.getProfile().getId(), player.getUUID()) )
                .collect(Collectors.toList());
    }
    @Inject(method = "render", at = @At("HEAD"))
    private void partyKiller$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        partyKiller$getRoleScreenHelper().onRender(context, this);
    }
    @Inject(method = "init", at = @At("HEAD"))
    private void partyKiller$onInit(CallbackInfo ci) {
        if (partyKiller$roleScreenHelper != null) { partyKiller$roleScreenHelper.getPaginationHelper().clearManagedWidgets(this); }
        partyKiller$getRoleScreenHelper().onInit(this);
    }
}
