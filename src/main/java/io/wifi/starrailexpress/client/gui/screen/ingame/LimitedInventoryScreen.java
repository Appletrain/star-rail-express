// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.ingame;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.StoreRenderer;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.network.original.StoreOfferBuyPayload;
import io.wifi.starrailexpress.shop.OfferKey;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
@Environment(EnvType.CLIENT)
public class LimitedInventoryScreen extends LimitedHandledScreen<InventoryMenu>
        implements org.agmas.noellesroles.client.PlayerPaginationHelper.ScreenWithChildren {
    public static final ResourceLocation BACKGROUND_TEXTURE = ResourceLocation.fromNamespaceAndPath("wathe", "textures/gui/container/limited_inventory.png");
    public static final ResourceLocation WAITED_INVENTORY_2_TEXTURE = ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/gui/waiting_inventory_2.png");
    private static final int SHOP_ITEM_SPACING_X = 38;
    private static final int SHOP_ITEM_SPACING_Y = 52;
    private int SHOP_MAX_ROWS_PER_PAGE = 1;
    private static final int SHOP_TOP_SAFE_Y = 20;
    public interface PanelAdapter {
        default void beforeInit() {}
        default void renderShopOverlay(GuiGraphics graphics, ShopEntry entry, int x, int y, float delta) {}
        default void afterInit() {}
        default void beforeRender(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
        default void afterRender(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
        default void updateMenuButtons(List<? extends Button> buttons) {}
        default void renderWaitingButton(GuiGraphics graphics, Button button) {}
    }

    private static final List<java.util.function.Function<LimitedInventoryScreen, PanelAdapter>> PANEL_FACTORIES =
            new ArrayList<>();
    private final List<PanelAdapter> panels = new ArrayList<>();
    private final List<org.agmas.noellesroles.client.PlayerPaginationHelper<?>> activePaginationHelpers = new ArrayList<>();

    public void registerPaginationHelper(org.agmas.noellesroles.client.PlayerPaginationHelper<?> helper) {
        if (helper != null && !activePaginationHelpers.contains(helper)) {
            activePaginationHelpers.add(helper);
        }
    }

    public void unregisterPaginationHelper(org.agmas.noellesroles.client.PlayerPaginationHelper<?> helper) {
        activePaginationHelpers.remove(helper);
    }

    public boolean hasFocusedPaginationSearch() {
        for (var helper : activePaginationHelpers) {
            if (helper.isSearchFocused()) {
                return true;
            }
        }
        return false;
    }

    protected void renderPaginationBackdrops(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (!isGameActive() || activePaginationHelpers.isEmpty()) {
            return;
        }
        for (var helper : List.copyOf(activePaginationHelpers)) {
            helper.renderBackdrop(context, mouseX, mouseY, delta);
        }
    }

    protected void renderPaginationForeground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (!isGameActive() || activePaginationHelpers.isEmpty()) {
            return;
        }
        for (var helper : List.copyOf(activePaginationHelpers)) {
            helper.renderForeground(context, mouseX, mouseY, delta);
        }
    }

    /** Register at client initialization. A new adapter is created for every screen and survives resizes. */
    public static void registerPanelAdapter(java.util.function.Function<LimitedInventoryScreen, PanelAdapter> factory) {
        PANEL_FACTORIES.add(java.util.Objects.requireNonNull(factory));
    }

    public <T> java.util.Optional<T> findPanel(Class<T> type) {
        return panels.stream().filter(type::isInstance).map(type::cast).findFirst();
    }

    public void rebuildPanels() {
        clearWidgets();
        init();
    }

    private static java.util.function.Function<LocalPlayer, LimitedInventoryScreen> factory = LimitedInventoryScreen::new;

    public static void setScreenFactory(java.util.function.Function<LocalPlayer, LimitedInventoryScreen> factory) {
        LimitedInventoryScreen.factory = java.util.Objects.requireNonNull(factory);
    }

    public static LimitedInventoryScreen create(LocalPlayer player) {
        return factory.apply(player);
    }

    public final LocalPlayer player;
    public LimitedInventoryScreen(@NotNull LocalPlayer player) {
        super(player.inventoryMenu, player.getInventory(), Component.empty());
        this.player = player;
        for (var factory : PANEL_FACTORIES) panels.add(factory.apply(this));
    }
    public Button menuButton = null;
    public static final int menuButtonHeight = 20;
    public static final int menuButtonWidth = 100;
    public ArrayList<Button> menuSelections = new ArrayList<>();
    public boolean isMenuOpen = false;
    protected final ArrayList<StoreItemWidget> shopWidgets = new ArrayList<>();
    protected int shopCurrentPage = 0;
    protected int shopTotalPages = 1;
    private int shopColumns = 1;
    private int shopRowsOnCurrentPage = 1;
    private int shopGridStartY = 0;
    protected int shopNavY = 0;
    protected Button shopPrevPageButton = null;
    protected Button shopNextPageButton = null;
    private static final float PANEL_SCALE = 1.25F;
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 176;
    private static final int HEAD_CX = 33, HEAD_CY = 38, HEAD_SIZE = 32;
    private static final int INFO_X = 66, INFO_NAME_Y = 24, INFO_STATUS_Y = 42;
    private static final int[] MENU_CELL_CX = { 27, 67, 108, 148 };
    private static final int MENU_CELL_CY = 110;
    private static final int MENU_BTN_W = 38, MENU_BTN_H = 46;
    private static final int MENU_PER_PAGE = MENU_CELL_CX.length;
    private static final String FOUR_CJK_CHARACTERS = "中中中中";
    private static final int HOTBAR_FIRST_X = 7, HOTBAR_Y = 141, HOTBAR_STEP = 18;
    private static final int NAV_Y = 70;
    protected final ArrayList<WaitingMenuCellButton> waitingMenuButtons = new ArrayList<>();
    protected Button waitingPrevPageButton = null;
    protected Button waitingNextPageButton = null;
    private int waitingMenuPage = 0;
    private int waitingMenuPages = 1;
    private FakeGuiGraphics fakeGraphics = null;
    protected Button participationButton = null;
    private static final int PARTICIPATION_BTN_W = 40;
    private static final int PARTICIPATION_BTN_H = 20;
    private static int scaled(int value) { return Math.round(value * PANEL_SCALE); }
    private int panelLeft() { return (this.width - scaled(PANEL_W)) / 2; }
    private int panelTop() { return (this.height - scaled(PANEL_H)) / 2; }
    protected boolean isGameActive() { return SREClient.gameComponent != null && SREClient.gameComponent.isRunning(); }
    public boolean isRoundInventoryActive() { return isGameActive(); }
    public int getLowerContentBottomY() { return this.y + this.backgroundHeight; }
    private boolean isParticipating() {
        if (this.player == null) { return true; }
        return ParticipationComponent.KEY.get(this.player.level()).isParticipating(this.player);
    }
    private Component participationButtonLabel() {
        return Component.translatable("screen.limited_inventory.button.participate.status",
                Component.translatable(!isParticipating()
                        ? "screen.limited_inventory.button.participate.leave"
                        : "screen.limited_inventory.button.participate.join"));
    }
    public void toggleViewMenu(boolean flag) {
        this.isMenuOpen = flag;
        if (menuButton != null) {
            menuButton.setMessage(
                    Component.translatable("screen.limited_inventory.button.menu." + (!isMenuOpen ? "show" : "hide")));
        }
        boolean gameActive = isGameActive();
        for (var ms : menuSelections) {
            ms.visible = this.isMenuOpen && gameActive;
            ms.active = this.isMenuOpen && gameActive;
        }
    }
    public static List<ShopEntry> getRoleShopEntries(SRERole role) {
        if (role == null)
            return List.of();
        final var shopEntries = ShopContent.getShopEntries(role.getIdentifier());
        if (shopEntries != null)
            return shopEntries;
        return List.of();
    }
    public List<ShopEntry> getShopEntries() {
        final var player = Minecraft.getInstance().player;
        var gameWorldComponent = SREClient.gameComponent;
        if (gameWorldComponent == null)
            return List.of();
        if (SREClient.gameComponent != null && SREClient.isPlayerAliveAndInSurvival()) {
            final var role = gameWorldComponent.getRole(player);
            if (role == null)
                return List.of();
            return getRoleShopEntries(role);
        }
        return List.of();
    }
    public static class ShopEntryDisplayItem extends ShopEntry {
        public ShopEntryDisplayItem(ItemStack stack, int price, Type type) { super(stack, price, type); }
        public ShopEntryDisplayItem(ShopEntry shopEntry, int index) {
            super(shopEntry.offerId(), shopEntry.stack(), shopEntry.price(), shopEntry.type(),
                    shopEntry.currency(), shopEntry.weight());
            this.index = index;
        }
        public static ArrayList<ShopEntryDisplayItem> transferArrayList(List<ShopEntry> shopEntries, Player player) {
            ArrayList<ShopEntryDisplayItem> displayAbleEntries = new ArrayList<>();
            int idx = 0;
            for (var entry : shopEntries) {
                if (entry.canDisplay(player)) { displayAbleEntries.add(new ShopEntryDisplayItem(entry, idx)); }
                idx++;
            }
            return displayAbleEntries;
        }
        public int index = 0;
    }
    private long shopRevision;
    private ResourceLocation shopRole;
    private ResourceLocation currentShopRole() {
        var game = SREClient.gameComponent;
        var role = game == null || player == null ? null : game.getRole(player);
        return role == null ? null : role.identifier();
    }
    @Override protected void init() {
        activePaginationHelpers.clear();
        for (var panel : panels) panel.beforeInit();
        super.init();
        initMenuSelections();
        shopWidgets.clear();
        shopCurrentPage = 0;
        shopRevision = RolePacks.revision();
        shopRole = currentShopRole();
        List<ShopEntry> entries = getShopEntries();
        List<ShopEntryDisplayItem> displayAbleEntries = ShopEntryDisplayItem.transferArrayList(entries, player);
        if (!displayAbleEntries.isEmpty()) {
            final var gameComponent = SREClient.gameComponent;
            if (gameComponent != null) {
                final var role = gameComponent.getRole(player);
                if (role != null && role.getAddChild() != null) { role.getAddChild().accept(this); }
            }
            for (var t : displayAbleEntries) {
                var widget = createShopWidget(t, t.index);
                shopWidgets.add(widget);
                this.addRenderableWidget(widget);
            }
        }
        shopPrevPageButton = this.addRenderableWidget(Button.builder(Component.literal("<"), (btn) -> changeShopPage(-1))
                        .bounds(0, -8, 20, 20).build());
        shopNextPageButton = this.addRenderableWidget(Button.builder(Component.literal(">"), (btn) -> changeShopPage(1))
                        .bounds(0, -8, 20, 20).build());
        participationButton = this.addRenderableWidget(Button.builder(participationButtonLabel(), b -> {
                    if (minecraft != null && minecraft.player != null) {
                        if (ClientPlayNetworking.canSend(io.wifi.starrailexpress.network.ToggleParticipationC2SPayload.ID)) {
                            ClientPlayNetworking.send(io.wifi.starrailexpress.network.ToggleParticipationC2SPayload.INSTANCE);
                        } else {
                            minecraft.player.connection.sendCommand("tmm:participate");
                        }
                    }
                }).tooltip(Tooltip.create(Component.translatable("screen.limited_inventory.button.participate.hover_text")))
                        .bounds(0, 0, PARTICIPATION_BTN_W, PARTICIPATION_BTN_H).build());
        refreshShopLayout();
        initWaitingMenu();
        updateWaitingMenuVisibility();
        for (var panel : panels) panel.afterInit();
    }
    protected StoreItemWidget createShopWidget(ShopEntry entry, int index) {
        return new StoreItemWidget(this, 0, 0, entry, index);
    }

    private void initWaitingMenu() {
        waitingMenuButtons.clear();
        waitingMenuPage = 0;
        for (var entry : GameMenuEntries.entries_hub(minecraft, this, this::toggleViewMenu)) {
            var btn = new WaitingMenuCellButton(entry.label(), entry.action());
            waitingMenuButtons.add(btn);
            this.addRenderableWidget(btn);
        }
        waitingPrevPageButton = this.addRenderableWidget(
                new WaitingNavButton(Component.literal("<"), (b) -> changeWaitingMenuPage(-1)));
        waitingNextPageButton = this.addRenderableWidget(
                new WaitingNavButton(Component.literal(">"), (b) -> changeWaitingMenuPage(1)));
        layoutWaitingMenu();
    }
    private void changeWaitingMenuPage(int delta) {
        int next = Math.max(0, Math.min(waitingMenuPages - 1, waitingMenuPage + delta));
        if (next != waitingMenuPage) {
            waitingMenuPage = next;
            layoutWaitingMenu();
        }
    }
    private void layoutWaitingMenu() {
        int px = panelLeft();
        int py = panelTop();
        int count = waitingMenuButtons.size();
        waitingMenuPages = Math.max(1, (count + MENU_PER_PAGE - 1) / MENU_PER_PAGE);
        waitingMenuPage = Math.max(0, Math.min(waitingMenuPage, waitingMenuPages - 1));
        int start = waitingMenuPage * MENU_PER_PAGE;
        for (int i = 0; i < count; i++) {
            int slot = i - start;
            var btn = waitingMenuButtons.get(i);
            if (slot >= 0 && slot < MENU_PER_PAGE) {
                int cx = px + scaled(MENU_CELL_CX[slot]);
                btn.setPosition(cx - scaled(MENU_BTN_W) / 2, py + scaled(MENU_CELL_CY) - scaled(MENU_BTN_H) / 2);
            }
        }
        if (waitingPrevPageButton != null && waitingNextPageButton != null) {
            int navCenterX = px + scaled(PANEL_W) / 2;
            int navY = py + scaled(NAV_Y);
            int btnW = scaled(12);
            int gap = scaled(4);
            Component pageText = Component.literal((waitingMenuPage + 1) + " / " + waitingMenuPages);
            int textW = Math.round(this.font.width(pageText) * PANEL_SCALE);
            waitingPrevPageButton.setPosition(navCenterX - textW / 2 - gap - btnW, navY);
            waitingNextPageButton.setPosition(navCenterX + textW / 2 + gap, navY);
        }
        if (participationButton != null) {
            int bw = scaled(PANEL_W - INFO_X - 20);
            int bh = scaled(16);
            participationButton.setWidth(bw);
            participationButton.setHeight(bh);
            participationButton.setPosition(px + scaled(INFO_X), py + scaled(INFO_STATUS_Y) - scaled(2));
        }
        updateWaitingMenuVisibility();
    }
    protected void updateWaitingMenuVisibility() {
        boolean show = !isGameActive();
        if (menuButton != null) {
            menuButton.visible = !show;
            menuButton.active = !show;
        }
        for (var ms : menuSelections) {
            ms.visible = this.isMenuOpen && !show;
            ms.active = this.isMenuOpen && !show;
        }
        if (participationButton != null) {
            participationButton.visible = show;
            participationButton.active = show;
            participationButton.setMessage(participationButtonLabel());
        }
        int start = waitingMenuPage * MENU_PER_PAGE;
        for (int i = 0; i < waitingMenuButtons.size(); i++) {
            boolean onPage = show && i >= start && i < start + MENU_PER_PAGE;
            var btn = waitingMenuButtons.get(i);
            btn.visible = onPage;
            btn.active = onPage;
        }
        boolean paging = show && waitingMenuPages > 1;
        if (waitingPrevPageButton != null) {
            waitingPrevPageButton.visible = paging;
            waitingPrevPageButton.active = paging && waitingMenuPage > 0;
        }
        if (waitingNextPageButton != null) {
            waitingNextPageButton.visible = paging;
            waitingNextPageButton.active = paging && waitingMenuPage < waitingMenuPages - 1;
        }
        updatePanelPermissions();
    }

    private void updatePanelPermissions() {
        for (var panel : panels) {
            panel.updateMenuButtons(menuSelections);
            panel.updateMenuButtons(waitingMenuButtons);
        }
    }

    public void initMenuSelections() {
        menuButton = GameMenuEntries.createQuickMenuToggleButton(
                width, height, btn -> toggleViewMenu(!this.isMenuOpen));
        this.addRenderableWidget(menuButton);
        menuSelections.clear();
        menuSelections.addAll(GameMenuEntries.register(width, height, minecraft, this, this::toggleViewMenu));
        for (var ms : menuSelections) { this.addRenderableWidget(ms); }
        toggleViewMenu(false);
    }
    private void changeShopPage(int delta) {
        int next = Math.max(0, Math.min(shopTotalPages - 1, shopCurrentPage + delta));
        if (next != shopCurrentPage) {
            shopCurrentPage = next;
            refreshShopLayout();
        }
    }
    protected void refreshShopLayout() {
        SHOP_MAX_ROWS_PER_PAGE = Math.max(1, Math.min((this.y - SHOP_TOP_SAFE_Y - 24) / SHOP_ITEM_SPACING_Y, 4));
        int count = shopWidgets.size();
        if (count <= 0) {
            shopTotalPages = 1;
            shopRowsOnCurrentPage = 1;
            if (shopPrevPageButton != null) {
                shopPrevPageButton.visible = false;
                shopPrevPageButton.active = false;
            }
            if (shopNextPageButton != null) {
                shopNextPageButton.visible = false;
                shopNextPageButton.active = false;
            }
            return;
        }
        int availableWidth = Math.max(1, (int) (this.width * 0.6f));
        shopColumns = Math.max(1, availableWidth / SHOP_ITEM_SPACING_X);
        int totalRows = (count + shopColumns - 1) / shopColumns;
        shopTotalPages = (totalRows + SHOP_MAX_ROWS_PER_PAGE - 1) / SHOP_MAX_ROWS_PER_PAGE;
        shopCurrentPage = Math.max(0, Math.min(shopCurrentPage, shopTotalPages - 1));
        int startRow = shopCurrentPage * SHOP_MAX_ROWS_PER_PAGE;
        int remainingRows = Math.max(0, totalRows - startRow);
        shopRowsOnCurrentPage = Math.max(1, Math.min(SHOP_MAX_ROWS_PER_PAGE, remainingRows));
        int baseY = this.y;
        if (remainingRows <= 0) { baseY += 6; }
        int offsetUp = (shopRowsOnCurrentPage) * SHOP_ITEM_SPACING_Y;
        shopGridStartY = Math.max(SHOP_TOP_SAFE_Y, baseY - offsetUp);
        for (int i = 0; i < count; i++) {
            var widget = shopWidgets.get(i);
            int globalRow = i / shopColumns;
            int col = i % shopColumns;
            boolean visible = globalRow >= startRow && globalRow < startRow + shopRowsOnCurrentPage;
            widget.visible = visible;
            widget.active = visible;
            if (!visible)
                continue;
            int localRow = globalRow - startRow;
            int itemsInThisRow = Math.min(shopColumns, count - globalRow * shopColumns);
            int rowStartX = this.width / 2 - ((itemsInThisRow) * SHOP_ITEM_SPACING_X) / 2 + 10;
            int x = rowStartX + col * SHOP_ITEM_SPACING_X;
            int y = shopGridStartY + localRow * SHOP_ITEM_SPACING_Y;
            widget.setPosition(x, y);
        }
        shopNavY = Math.min(this.height - 24, shopGridStartY + shopRowsOnCurrentPage * SHOP_ITEM_SPACING_Y - 16) - 8;
        boolean needPaging = shopTotalPages > 1;
        if (shopPrevPageButton != null && shopNextPageButton != null) {
            if (needPaging) {
                Component pageText = Component.literal((shopCurrentPage + 1) + " / " + shopTotalPages);
                int textW = this.font.width(pageText);
                int gap = 6;
                int btnW = 20;
                int centerX = this.width / 2;
                int prevX = centerX - (textW / 2) - gap - btnW;
                int nextX = centerX + (textW / 2) + gap;
                shopPrevPageButton.setPosition(prevX, shopNavY);
                shopNextPageButton.setPosition(nextX, shopNavY);
            }
            shopPrevPageButton.visible = needPaging;
            shopNextPageButton.visible = needPaging;
            shopPrevPageButton.active = needPaging && shopCurrentPage > 0;
            shopNextPageButton.active = needPaging && shopCurrentPage < shopTotalPages - 1;
        }
    }
    @Override protected void drawBackground(@NotNull GuiGraphics context, float delta, int mouseX, int mouseY) {
        if (isGameActive()) {
            context.blit(BACKGROUND_TEXTURE, this.x, this.y, 0, 0, this.backgroundWidth, this.backgroundHeight);
            renderPaginationBackdrops(context, mouseX, mouseY, delta);
        } else { renderWaitingPanel(context); }
    }
    private void renderWaitingPanel(GuiGraphics context) {
        int px = panelLeft();
        int py = panelTop();
        context.blit(WAITED_INVENTORY_2_TEXTURE, px, py, scaled(PANEL_W), scaled(PANEL_H), 0, 0, PANEL_W, PANEL_H, 256, 256);
        PlayerInfo info = ClientSkinCache.getCachedPlayerInfo(player.getUUID());
        if (info != null && info.getSkin().texture() != null) {
            PlayerFaceRenderer.draw(context, info.getSkin().texture(),
                    px + scaled(HEAD_CX - HEAD_SIZE / 2), py + scaled(HEAD_CY - HEAD_SIZE / 2), scaled(HEAD_SIZE));
        }
        drawPanelString(context, player.getName(), px + scaled(INFO_X), py + scaled(INFO_NAME_Y), 0xFFFFFFFF);
        if (waitingMenuPages > 1) {
            Component pageText = Component.literal((waitingMenuPage + 1) + " / " + waitingMenuPages);
            int textX = px + scaled(PANEL_W) / 2 - Math.round(this.font.width(pageText) * PANEL_SCALE / 2);
            int textY = py + scaled(NAV_Y) + (scaled(12) - Math.round(this.font.lineHeight * PANEL_SCALE)) / 2;
            drawPanelString(context, pageText, textX, textY, 0xFFFFFFFF);
        }
    }
    private void drawPanelString(GuiGraphics context, Component text, int x, int y, int color) {
        context.pose().pushPose();
        context.pose().translate(x, y, 0);
        context.pose().scale(PANEL_SCALE, PANEL_SCALE, 1.0F);
        context.drawString(this.font, text, 0, 0, color, false);
        context.pose().popPose();
    }
    @Override protected boolean shouldRenderHotbarSlots() { return true; }
    @Override protected int getSlotRenderX(Slot slot) {
        if (!isGameActive() && slot.index >= 36 && slot.index <= 44) {
            return panelLeft() + scaled(HOTBAR_FIRST_X + (slot.index - 36) * HOTBAR_STEP) - this.x;
        }
        return super.getSlotRenderX(slot);
    }
    @Override protected int getSlotRenderY(Slot slot) {
        if (!isGameActive() && slot.index >= 36 && slot.index <= 44) {
            int translatedScreenTop = this.y - getYOffset();
            return panelTop() + scaled(HOTBAR_Y) - translatedScreenTop;
        }
        return super.getSlotRenderY(slot);
    }
    @Override protected float getSlotRenderScale(Slot slot) {
        if (!isGameActive() && slot.index >= 36 && slot.index <= 44) { return PANEL_SCALE; }
        return super.getSlotRenderScale(slot);
    }
    @Override public void resize(@NotNull Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        refreshShopLayout();
        layoutWaitingMenu();
    }
    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        for (var panel : panels) panel.beforeRender(context, mouseX, mouseY, delta);
        renderContainer(context, mouseX, mouseY, delta);
        renderPaginationForeground(context, mouseX, mouseY, delta);
        renderOverlayMessageOnScreen(context, mouseX, mouseY, delta);
        if (shopTotalPages > 1 && showShopPageLabel()) {
            Component pageText = Component.literal((shopCurrentPage + 1) + " / " + shopTotalPages);
            int textX = this.width / 2 - this.font.width(pageText) / 2;
            int textY = shopNavY + (20 - this.font.lineHeight) / 2;
            context.drawString(this.font, pageText, textX, textY, 0xFFFFFF, false);
        }
        this.drawMouseoverTooltip(context, mouseX, mouseY);
        renderStoreHud(this.font, this.player, context, delta);
        if (SREClientConfig.instance().showInfoLinesInInventory && !isGameActive() && this.minecraft != null) {
            if (fakeGraphics == null || fakeGraphics.getDefaultGuiGraphics() != context) {
                fakeGraphics = new FakeGuiGraphics(context, true);
            }
            CommonClientHudRenderer.renderMessagesBelowMoney(this.minecraft, fakeGraphics, DeltaTracker.ONE, true);
        }
        for (var panel : panels) panel.afterRender(context, mouseX, mouseY, delta);
        updatePanelPermissions();
    }
    protected void renderContainer(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
    }
    protected boolean showShopPageLabel() { return true; }
    protected void renderStoreHud(Font font, LocalPlayer player, GuiGraphics graphics, float delta) {
        StoreRenderer.renderHud(font, player, graphics, delta);
    }
    private void renderOverlayMessageOnScreen(GuiGraphics context, int mouseX, int mouseY, float delta) {
        var message = minecraft.gui.overlayMessageString;
        int displaytime = minecraft.gui.overlayMessageTime;
        if (message == null || displaytime <= 0)
            return;
        float f = (float) displaytime - delta;
        int i = (int) (f * 255.0F / 20.0F);
        if (i > 255) { i = 255; }
        if (i > 8) {
            int j;
            if (minecraft.gui.animateOverlayMessageColor) {
                j = Mth.hsvToArgb(f / 50.0F, 0.7F, 0.6F, i);
            } else { j = ARGB32.color(i, -1); }
            int x = width;
            int y = 10;
            int twidth = font.width(message);
            {
                context.drawStringWithBackdrop(font, message, (x - twidth) / 2, y, twidth, j);
            }
        }
    }
    public class WaitingNavButton extends Button {
        public WaitingNavButton(@NotNull Component label, @NotNull OnPress onPress) {
            super(0, -scaled(12), scaled(12), scaled(12), label, onPress, DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
            if (!this.visible)
                return;
            Font font = LimitedInventoryScreen.this.font;
            boolean usable = this.active && this.isHovered();
            if (usable) { context.fill(getX(), getY(), getX() + this.width, getY() + this.height, 0x40FFFFFF); }
            int color = !this.active ? 0xFF707070 : (this.isHovered() ? 0xFFFFFFFF : 0xFFE0E0E0);
            int lineWidth = Math.round(font.width(this.getMessage()) * PANEL_SCALE);
            int lineHeight = Math.round(font.lineHeight * PANEL_SCALE);
            int textX = getX() + (this.width - lineWidth) / 2;
            int textY = getY() + (this.height - lineHeight) / 2;
            context.pose().pushPose();
            context.pose().translate(textX, textY, 0);
            context.pose().scale(PANEL_SCALE, PANEL_SCALE, 1.0F);
            context.drawString(font, this.getMessage(), 0, 0, color, false);
            context.pose().popPose();
        }
        @Override public void renderString(GuiGraphics context, Font textRenderer, int color) {
        }
    }
    public class WaitingMenuCellButton extends Button {
        public WaitingMenuCellButton(@NotNull Component label, @NotNull OnPress onPress) {
            super(0, -scaled(MENU_BTN_H), scaled(MENU_BTN_W), scaled(MENU_BTN_H), label, onPress, DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
            if (!this.visible)
                return;
            Font font = LimitedInventoryScreen.this.font;
            if (this.isHovered()) { context.fill(getX(), getY(), getX() + this.width, getY() + this.height, 0x40FFFFFF); }
            int logicalButtonWidth = Math.round((this.width - scaled(4)) / PANEL_SCALE);
            int maxLineWidth = Math.min(logicalButtonWidth, font.width(FOUR_CJK_CHARACTERS));
            List<FormattedCharSequence> lines = font.split(this.getMessage(), maxLineWidth);
            int totalHeight = Math.round(lines.size() * font.lineHeight * PANEL_SCALE);
            int textY = getY() + (this.height - totalHeight) / 2;
            int color = this.isHovered() ? 0xFFFFFFFF : 0xFFE0E0E0;
            for (FormattedCharSequence line : lines) {
                int lineWidth = Math.round(font.width(line) * PANEL_SCALE);
                int textX = getX() + (this.width - lineWidth) / 2;
                context.pose().pushPose();
                context.pose().translate(textX, textY, 0);
                context.pose().scale(PANEL_SCALE, PANEL_SCALE, 1.0F);
                context.drawString(font, line, 0, 0, color, false);
                context.pose().popPose();
                textY += Math.round(font.lineHeight * PANEL_SCALE);
            }
            for (var panel : panels) panel.renderWaitingButton(context, this);
        }
        @Override public void renderString(GuiGraphics context, Font textRenderer, int color) {
        }
    }
    @Override public void tick() {
        if (shopRevision != RolePacks.revision() || !Objects.equals(shopRole, currentShopRole())) {
            rebuildWidgets();
        }
        updateWaitingMenuVisibility();
        super.tick();
    }
    public static class StoreItemWidget extends Button {
        public final LimitedInventoryScreen screen;
        public final ShopEntry entry;
        public final int index;
        private final long revision;
        private final ResourceLocation role;
        private StoreOfferBuyPayload rendered;
        private java.util.UUID lastSubmittedToken;
        private long lastSubmittedAtMs;
        private static final long SAME_TOKEN_DEBOUNCE_MS = 500L;
        public StoreItemWidget(LimitedInventoryScreen screen, int x, int y, @NotNull ShopEntry entry, int index) {
            super(x, y, 16, 16, entry.stack().getHoverName(),
                    (button) -> ((StoreItemWidget) button).buyDisplayedOffer(), DEFAULT_NARRATION);
            this.screen = screen;
            this.entry = entry;
            this.index = index;
            this.revision = screen.shopRevision;
            this.role = screen.shopRole;
        }
        /** Both the classic and ticket renderers call this with the price that they draw. */
        public final void rememberDisplayedOffer(ShopEntry live, int price) {
            var player = Minecraft.getInstance().player;
            var shop = player == null ? null : SREPlayerShopComponent.KEY.getNullable(player);
            var token = shop == null ? null : shop.displayedToken();
            if (token == null || role == null || revision != RolePacks.revision() || entry.offerId() == null
                    || !entry.offerId().equals(live.offerId()) || !ItemStack.matches(entry.stack(), live.stack())) {
                rendered = null;
                return;
            }
            if (rendered == null || !token.equals(rendered.token()) || price != rendered.displayedPrice()) {
                rendered = new StoreOfferBuyPayload(new OfferKey(role, entry.offerId()), price, token);
            }
        }
        protected final boolean isOrderSubmitPending() {
            if (rendered == null || !rendered.token().equals(lastSubmittedToken)) {
                return false;
            }
            long elapsed = net.minecraft.Util.getMillis() - lastSubmittedAtMs;
            return elapsed >= 0L && elapsed < SAME_TOKEN_DEBOUNCE_MS;
        }
        protected final StoreOfferBuyPayload displayedOrder(boolean supported) {
            var player = Minecraft.getInstance().player;
            if (player == null) return null;
            if (!supported) {
                player.displayClientMessage(Component.translatable("message.tip.shop_version"), true);
                return null;
            }
            if (rendered == null || revision != RolePacks.revision() || !role.equals(screen.currentShopRole())) {
                player.displayClientMessage(Component.translatable("message.tip.shop_quote_changed"), true);
                return null;
            }
            if (isOrderSubmitPending()) {
                return null;
            }
            lastSubmittedToken = rendered.token();
            lastSubmittedAtMs = net.minecraft.Util.getMillis();
            return rendered;
        }
        private void buyDisplayedOffer() {
            var order = displayedOrder(ClientPlayNetworking.canSend(StoreOfferBuyPayload.ID));
            if (order != null) ClientPlayNetworking.send(order);
        }
        @Override protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
            super.renderWidget(context, mouseX, mouseY, delta);
            ShopEntry liveEntry = this.entry;
            List<ShopEntry> liveEntries = this.screen.getShopEntries();
            if (this.index >= 0 && this.index < liveEntries.size()) { liveEntry = liveEntries.get(this.index); }
            final var clientPlayer = Minecraft.getInstance().player;
            context.blitSprite(entry.type().getTexture(), this.getX() - 7, this.getY() - 7, 30, 30);
            context.renderItem(this.entry.stack(), this.getX(), this.getY());
            if (clientPlayer != null) {
                SREPlayerShopComponent shopComp = SREPlayerShopComponent.KEY.getNullable(clientPlayer);
                if (shopComp != null) {
                    float cdPct = shopComp.getShopCooldownPercent(liveEntry, delta);
                    if (cdPct > 0.001f) {
                        int cdH = Math.max(1, Math.round(16.0f * cdPct));
                        context.pose().pushPose();
                        context.pose().translate(0.0F, 0.0F, 200.0F);
                        context.fill(RenderType.guiOverlay(), this.getX(), this.getY() + (16 - cdH),
                                this.getX() + 16, this.getY() + 16, 0x99000000);
                        context.flush();
                        String remainingText = shopComp.getShopCooldownRemainingText(liveEntry);
                        if (!remainingText.isEmpty()) {
                            String secText = remainingText + "s";
                            int tw = this.screen.font.width(secText);
                            context.drawString(this.screen.font, secText,
                                    this.getX() + (16 - tw) / 2, this.getY() + 4, 0xFFFFFFFF, true);
                        }
                        context.pose().popPose();
                    }
                }
            }
            if (this.isHovered()) {
                this.screen.renderShopItemTooltip(context, liveEntry);
                drawShopSlotHighlight(context, this.getX(), this.getY(), 0);
            }
            int basePrice = liveEntry.price();
            basePrice = io.wifi.starrailexpress.shop.client.ShopPriceClientCache.overrideBasePrice(this.index,
                    liveEntry.stack(), basePrice);
            int effectivePrice = basePrice;
            if (clientPlayer != null) {
                effectivePrice = effectivePrice(clientPlayer, liveEntry, basePrice);
            }
            rememberDisplayedOffer(liveEntry, effectivePrice);
            MutableComponent price = Component.literal(effectivePrice + "\uE781");
            int displayX = this.getX() - 4 - this.screen.font.width(price) / 2;
            int displayY = this.getY() - 9;
            List<Component> renders = new ArrayList<>();
            if (effectivePrice < basePrice) {
                displayY -= 12;
                renders.add(Component.translatable("gui.starrailexpress.shop.discount",
                        100 - (int) ((double) effectivePrice / (double) basePrice * 100.0))
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            } else if (effectivePrice > basePrice) {
                displayY -= 12;
                renders.add(Component.translatable("gui.starrailexpress.shop.increase",
                        (int) ((double) effectivePrice / (double) basePrice * 100.0) - 100)
                        .withStyle(net.minecraft.ChatFormatting.RED));
            }
            renders.add(price);
            renderPrice(context, this.screen.font, renders, displayX, displayY);
            for (var panel : screen.panels) panel.renderShopOverlay(context, liveEntry, getX(), getY(), delta);
        }
        protected int effectivePrice(LocalPlayer player, ShopEntry entry, int base) {
            return DynamicShopComponent.KEY.get(player).effectivePrice(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entry.stack().getItem()), base);
        }
        protected void renderPrice(GuiGraphics graphics, Font font, List<Component> lines, int x, int y) {
            graphics.renderComponentTooltip(font, lines, x, y);
        }
        private void drawShopSlotHighlight(GuiGraphics context, int x, int y, int z) {
            int color = 0x90FFBF49;
            context.fillGradient(RenderType.guiOverlay(), x, y, x + 16, y + 14, color, color, z);
            context.fillGradient(RenderType.guiOverlay(), x, y + 14, x + 15, y + 15, color, color, z);
            context.fillGradient(RenderType.guiOverlay(), x, y + 15, x + 14, y + 16, color, color, z);
        }
        @Override public void renderString(GuiGraphics context, Font textRenderer, int color) {
        }
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isGameActive() && !activePaginationHelpers.isEmpty()) {
            for (var helper : List.copyOf(activePaginationHelpers)) {
                if (helper.handleMouseClicked(mouseX, mouseY, button)) {
                    for (var other : activePaginationHelpers) {
                        if (other != helper) {
                            other.blurSearch();
                        }
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (isGameActive() && !activePaginationHelpers.isEmpty()) {
            for (var helper : List.copyOf(activePaginationHelpers)) {
                if (helper.isSearchFocused() && helper.handleKeyPressed(this, keyCode, scanCode, modifiers)) {
                    return true;
                }
            }
            if (!isMenuOpen) {
                for (var helper : List.copyOf(activePaginationHelpers)) {
                    if (helper.handleKeyPressed(this, keyCode, scanCode, modifiers)) {
                        return true;
                    }
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean charTyped(char codePoint, int modifiers) {
        if (isGameActive() && !activePaginationHelpers.isEmpty()) {
            for (var helper : List.copyOf(activePaginationHelpers)) {
                if (helper.handleCharTyped(codePoint, modifiers)) {
                    return true;
                }
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override protected boolean isClickOutsideBounds(double mouseX, double mouseY, int left, int top, int button) {
        if (isGameActive() && !activePaginationHelpers.isEmpty()) {
            for (var helper : activePaginationHelpers) {
                if (helper.containsPoint(mouseX, mouseY)) {
                    return false;
                }
            }
        }
        return super.isClickOutsideBounds(mouseX, mouseY, left, top, button);
    }

    @Override public void removed() {
        for (var helper : List.copyOf(activePaginationHelpers)) {
            helper.onScreenRemoved();
        }
        activePaginationHelpers.clear();
        super.removed();
    }

    @Override public void addDrawableChild(Button button) { super.addRenderableWidget(button); }
    @Override public void removeDrawableChild(Button button) { super.removeWidget(button); }
    @Override public void clearChildren() {
        activePaginationHelpers.clear();
        super.clearWidgets();
    }
}
