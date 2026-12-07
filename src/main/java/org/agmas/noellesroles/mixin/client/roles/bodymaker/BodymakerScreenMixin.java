// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.roles.bodymaker;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedHandledScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.PlayerPaginationHelper;
import org.agmas.noellesroles.client.RoleScreenHelper;
import org.agmas.noellesroles.client.widget.BodymakerDeathReasonWidget;
import org.agmas.noellesroles.client.widget.BodymakerPlayerWidget;
import org.agmas.noellesroles.client.widget.MorticianScreenCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.util.DeathReasonHelper;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
@Mixin(LimitedInventoryScreen.class)
public abstract class BodymakerScreenMixin extends LimitedHandledScreen<InventoryMenu>
        implements MorticianScreenCallback, PlayerPaginationHelper.ScreenWithChildren {
    @Unique
    private static final PlayerPaginationHelper.PaginationTextProvider BODYMAKER_TEXT_PROVIDER = new PlayerPaginationHelper.PaginationTextProvider() {
        @Override
        public String getPageTranslationKey() {
            return "hud.pagination.page";
        }

        @Override
        public String getPrevTranslationKey() {
            return "hud.pagination.prev";
        }

        @Override
        public String getNextTranslationKey() {
            return "hud.pagination.next";
        }
    };

    @Shadow
    @Final
    public LocalPlayer player;

    @Unique
    private int bodymaker$selectedLevel = 0;

    @Unique
    private UUID bodymaker$selectedPlayerUuid = null;

    @Unique
    private RoleScreenHelper<PlayerInfo> bodymaker$roleScreenHelper;

    public BodymakerScreenMixin(@NotNull InventoryMenu handler, @NotNull Inventory inventory, @NotNull Component title) {
        super(handler, inventory, title);
    }

    @Unique
    private RoleScreenHelper<PlayerInfo> bodymaker$getRoleScreenHelper() {
        if (bodymaker$roleScreenHelper == null) {
            bodymaker$roleScreenHelper = new RoleScreenHelper<>(player, ModRoles.MORTICIAN_BODYMAKER, this::bodymaker$createWidget,
                    BODYMAKER_TEXT_PROVIDER, this::bodymaker$drawSelectionHint, this::bodymaker$getEligiblePlayers
            );
        }
        return bodymaker$roleScreenHelper;
    }

    @Unique
    private Button bodymaker$createWidget(int x, int y, PlayerInfo playerInfo, int index) {
        BodymakerPlayerWidget widget = new BodymakerPlayerWidget((LimitedInventoryScreen) (Object) this,
                x, y, playerInfo.getProfile().getId(), playerInfo, this
        );
        addDrawableChild(widget);
        return widget;
    }

    @Unique
    private void bodymaker$drawSelectionHint(GuiGraphics context, java.awt.Point point) {
    }

    @Unique
    private List<PlayerInfo> bodymaker$getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) {
            return List.of();
        }
        List<PlayerInfo> list = new ArrayList<>();
        if (client.getConnection() != null) {
            for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                if (!info.getProfile().getId().equals(player.getUUID())) {
                    list.add(info);
                }
            }
        }
        return list;
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void bodymaker$onInit(CallbackInfo ci) {
        if (bodymaker$selectedLevel == 0) {
            if (bodymaker$roleScreenHelper != null) {
                bodymaker$roleScreenHelper.getPaginationHelper().clearManagedWidgets(this);
            }
            bodymaker$getRoleScreenHelper().onInit(this);
        } else if (bodymaker$selectedLevel == 1) {
            if (!bodymaker$getRoleScreenHelper().isRoleActive()) return;
            int apart = 36;
            int y = (this.height - 32) / 2 + 80;
            ItemStack[] deathReasons = DeathReasonHelper.getAvailableDeathReasons();
            int x = this.width / 2 - (deathReasons.length * apart) / 2 + 9;
            for (int i = 0; i < deathReasons.length; ++i) {
                String deathReasonId = DeathReasonHelper.getDeathReasonId(deathReasons[i]);
                BodymakerDeathReasonWidget widget = new BodymakerDeathReasonWidget((LimitedInventoryScreen) (Object) this,
                        x + apart * i, y, deathReasons[i], deathReasonId, bodymaker$selectedPlayerUuid
                );
                addRenderableWidget(widget);
            }
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bodymaker$onRender(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (bodymaker$selectedLevel == 0) {
            bodymaker$getRoleScreenHelper().onRender(context, this);
        }
    }

    @Override
    public void setSelectedPlayer(@NotNull UUID uuid) {
        this.bodymaker$selectedPlayerUuid = uuid;
        this.bodymaker$selectedLevel = 1;
        clearWidgets();
        init();
    }

    @Override
    public void setSelectedDeathReason(@NotNull String deathReason) {
    }
}
