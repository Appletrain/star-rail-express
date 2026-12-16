// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.gui.screen.ingame.GameMenuEntries;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

@Environment(EnvType.CLIENT)
@Mixin(InventoryScreen.class)
public abstract class SpectatorQuickGameMenu extends Screen {
    protected SpectatorQuickGameMenu(Component component) {
        super(component);
    }

    @Unique
    private Button sre$menuButton = null;
    @Unique
    private final ArrayList<Button> sre$menuSelections = new ArrayList<>();
    @Unique
    private boolean sre$isMenuOpen = false;

    @Unique
    private void sre$toggleViewMenu(boolean flag) {
        this.sre$isMenuOpen = flag;
        if (sre$menuButton != null) {
            sre$menuButton.setMessage(Component.translatable(
                    "screen.limited_inventory.button.menu." + (!sre$isMenuOpen ? "show" : "hide")));
        }
        for (var ms : sre$menuSelections) {
            ms.visible = this.sre$isMenuOpen;
            ms.active = this.sre$isMenuOpen;
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void sre$initMenu(CallbackInfo ci) {
        sre$initMenuSelections();
    }

    @Unique
    private void sre$initMenuSelections() {
        sre$menuSelections.clear();
        sre$menuButton = GameMenuEntries.createQuickMenuToggleButton(
                width, height, btn -> sre$toggleViewMenu(!this.sre$isMenuOpen));
        this.addRenderableWidget(sre$menuButton);
        sre$menuSelections.addAll(GameMenuEntries.register(width, height, minecraft, this, this::sre$toggleViewMenu));
        for (var ms : sre$menuSelections) {
            this.addRenderableWidget(ms);
        }
        sre$isMenuOpen = false;
        sre$toggleViewMenu(false);
    }
}
