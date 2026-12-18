// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.panel;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.client.PlayerPaginationHelper;

/** Each inventory owns its pagination, role selection and modifier controls. */
public final class BuiltinInventoryPanels {
    private BuiltinInventoryPanels() {}

    public static void register() {
        LimitedInventoryScreen.registerPanelAdapter(AmonPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(BodymakerPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(ExamplerPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(ExecutionerShopPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(ManipulatorPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(MorphlingPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(PartyKillerPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(ShikieikiPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(SilencerPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(SwapperPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(LengxiaoPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(VoodooPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(WarlockDomainPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(WizardShieldPanel::new);
        LimitedInventoryScreen.registerPanelAdapter(InventoryIntroductionRenderer::new);
        LimitedInventoryScreen.registerPanelAdapter(SplitPersonalityPanel::new);
    }

    abstract static class Panel implements LimitedInventoryScreen.PanelAdapter {
        protected static final PlayerPaginationHelper.PaginationTextProvider PAGINATION_TEXT =
                new PlayerPaginationHelper.PaginationTextProvider() {
                    @Override public String getPageTranslationKey() { return "hud.pagination.page"; }
                    @Override public String getPrevTranslationKey() { return "hud.pagination.prev"; }
                    @Override public String getNextTranslationKey() { return "hud.pagination.next"; }
                };

        protected final LimitedInventoryScreen screen;
        protected final LocalPlayer player;

        Panel(LimitedInventoryScreen screen) {
            this.screen = screen;
            this.player = screen.player;
        }
    }
}
