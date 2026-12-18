// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.map_dev;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.map_dev.modules.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.agmas.noellesroles.client.widget.custom_button.ModernButton;
import org.agmas.noellesroles.client.widget.custom_button.ModernButton.AccentSide;
import java.util.*;
import java.util.function.Consumer;
public class MapBuildHelperScreen extends Screen implements ModuleContext {
    private ArrayList<Runnable> onCloseEvents = new ArrayList<>();
    @Override public void registerCloseHook(Runnable runner) {
        if (runner != null)
            onCloseEvents.add(runner);
    }
    private AreasWorldComponent shownAreas;
    private String shownMap;
    private long shownRevision;
    private int shownRooms;
    private AreasSettings shownSettings;

    @Override public void tick() {
        var areas = SREClient.areaComponent;
        if (areas != shownAreas || areas != null && (areas.getMapRevision() != shownRevision
                || !Objects.equals(areas.mapName, shownMap))) {
            scrollOffset = 0;
            requestModuleRefresh();
        } else if (areas != null) {
            var module = modules.get(activeTab);
            if (module instanceof RoomsModule && areas.getRoomCount() != shownRooms) {
                requestModuleRefresh();
            } else if (shownSettings != areas.areasSettings) {
                if (module instanceof AllSettingsModule || module instanceof MeetingModule) {
                    requestModuleRefresh();
                } else if (module instanceof MapModule map && (shownSettings == null || areas.areasSettings == null
                        || !Objects.equals(shownSettings.initialItems, areas.areasSettings.initialItems))) {
                    // Keep a pending Save As target and import filename intact.
                    map.syncInitialItems(areas);
                }
                shownSettings = areas.areasSettings;
            }
        }
    }
    @Override public void requestModuleRefresh() {
        if (activeTab == null || !modules.containsKey(activeTab))
            return;
        shownAreas = SREClient.areaComponent;
        shownMap = shownAreas == null ? null : shownAreas.mapName;
        shownRevision = shownAreas == null ? 0 : shownAreas.getMapRevision();
        shownRooms = shownAreas == null ? 0 : shownAreas.getRoomCount();
        shownSettings = shownAreas == null ? null : shownAreas.areasSettings;
        for (WidgetPlacement p : currentTabPlacements) { removeWidget(p.widget); }
        currentTabPlacements.clear();
        TabModule module = modules.get(activeTab);
        if (module != null) {
            module.init(layoutCtx, this, currentTabPlacements);
            contentHeight = module.getContentHeight();
            currentTabPlacements.forEach(p -> addRenderableWidget(p.widget));
            int visibleH = visibleContentHeight();
            if (contentHeight > visibleH) {
                scrollOffset = Math.max(0, Math.min(scrollOffset, contentHeight - visibleH));
            } else { scrollOffset = 0; }
            positionWidgets();
        }
    }
    private static double offsetX = 0.5;
    private static double offsetY = 1;
    private static double offsetZ = 0.5;
    private final BlockPos position;
    private String activeTab = "";
    private EditBox dxBox, dyBox, dzBox;
    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private final Map<String, TabModule> modules = new LinkedHashMap<>();
    private final List<WidgetPlacement> currentTabPlacements = new ArrayList<>();
    private int panelWidth, panelHeight;
    private static final int MAX_PANEL_WIDTH = 500;
    private static final int MIN_PANEL_WIDTH = 340;
    private static final int MIN_PANEL_HEIGHT = 200;
    private int panelLeftX, panelTopY;
    private int scrollOffset = 0;
    private int contentHeight = 0;
    private boolean isDraggingScroll = false;
    private int dragStartY = 0;
    private int dragStartScroll = 0;
    private LayoutContext layoutCtx;
    public MapBuildHelperScreen(BlockPos position) { this(position, 0); }
    public MapBuildHelperScreen(BlockPos position, int initialTab) {
        super(Component.translatable("sre.map_helper.title"));
        this.position = position;
        registerModules();
        this.activeTab = modules.keySet().stream().findFirst().orElse("");
    }
    private void registerModules() {
        modules.put("spawn_offset", new PositionsModule());
        modules.put("aabb_areas", new AreasModule());
        modules.put("rooms_config", new RoomsModule());
        modules.put("all", new AllSettingsModule());
        modules.put("meeting", new MeetingModule());
        modules.put("map", new MapModule());
    }
    @Override public double ax() { return position.getX() + offsetX; }
    @Override public double ay() { return position.getY() + offsetY; }
    @Override public double az() { return position.getZ() + offsetZ; }
    @Override public float playerYaw() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getYRot() : 0f;
    }
    @Override public float playerPitch() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getXRot() : 0f;
    }
    @Override public void sendOnly(String cmd) {
        if (Minecraft.getInstance().player != null)
            Minecraft.getInstance().player.connection.sendCommand(cmd);
    }
    @Override public void sendAndClose(String cmd) {
        sendOnly(cmd);
        onClose();
    }
    @Override public double getOffsetX() { return offsetX; }
    @Override public double getOffsetY() { return offsetY; }
    @Override public double getOffsetZ() { return offsetZ; }
    @Override public void setOffsetX(double v) { offsetX = v; }
    @Override public void setOffsetY(double v) { offsetY = v; }
    @Override public void setOffsetZ(double v) { offsetZ = v; }
    @Override public void resetOffsets() {
        offsetX = 0.5;
        offsetY = 1;
        offsetZ = 0.5;
        dxBox.setValue("0.5");
        dyBox.setValue("1");
        dzBox.setValue("0.5");
    }
    @Override public void refreshScreen() { init(minecraft, width, height); }
    @Override public String quoteCommandArgument(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
    @Override protected void init() {
        panelWidth = Math.min(Math.max((int) (width * 0.7f), MIN_PANEL_WIDTH), MAX_PANEL_WIDTH);
        panelHeight = Math.min(454, height - 40);
        panelHeight = Math.max(panelHeight, MIN_PANEL_HEIGHT);
        panelLeftX = (width - panelWidth) / 2;
        panelTopY = (height - panelHeight) / 2;
        int titleHeight = 40;
        int offsetRowHeight = 42;
        int tabBarHeight = 30;
        int headerGap = 10;
        int bottomStatusHeight = 8;
        int contentStartY = panelTopY + titleHeight + offsetRowHeight + tabBarHeight + headerGap;
        int contentEndY = panelTopY + panelHeight - bottomStatusHeight;
        layoutCtx = new LayoutContext(panelLeftX, panelTopY, panelWidth, panelHeight, contentStartY, contentEndY, 6, font);
        clearWidgets();
        fixedWidgets.clear();
        currentTabPlacements.clear();
        buildOffsetRow();
        buildTabBar();
        fixedWidgets.forEach(this::addRenderableWidget);
        scrollOffset = 0;
        isDraggingScroll = false;
        requestModuleRefresh();
    }
    private void buildOffsetRow() {
        final int oy = panelTopY + 68;
        final int fh = 18, labelW = 14, fieldW = 60, smallGap = 4, bigGap = 8, resetW = 48;
        int groupW = labelW + smallGap + fieldW;
        int totalW = groupW * 3 + bigGap * 2 + resetW;
        int startX = panelLeftX + (panelWidth - totalW) / 2;
        dxBox = makeField(startX + labelW + smallGap, oy, fieldW, fh, "0", v -> {
            try {
                setOffsetX(Double.parseDouble(v));
            } catch (Exception ignored) {
            }
        });
        dxBox.setValue(fmtDouble(offsetX));
        fixedWidgets.add(dxBox);
        int yStart = startX + groupW + bigGap;
        dyBox = makeField(yStart + labelW + smallGap, oy, fieldW, fh, "1", v -> {
            try {
                setOffsetY(Double.parseDouble(v));
            } catch (Exception ignored) {
            }
        });
        dyBox.setValue(fmtDouble(offsetY));
        fixedWidgets.add(dyBox);
        int zStart = yStart + groupW + bigGap;
        dzBox = makeField(zStart + labelW + smallGap, oy, fieldW, fh, "0", v -> {
            try {
                setOffsetZ(Double.parseDouble(v));
            } catch (Exception ignored) {
            }
        });
        dzBox.setValue(fmtDouble(offsetZ));
        fixedWidgets.add(dzBox);
        int resetX = zStart + groupW + bigGap;
        fixedWidgets.add(ModernButton.builder(Component.translatable("sre.map_helper.reset"), b -> resetOffsets())
                .bounds(resetX, oy, resetW, fh).accentBar(AccentSide.BOTTOM).build());
    }
    private void buildTabBar() {
        int tabCount = modules.size();
        int tabY = panelTopY + 90, tabH = 22, tabGap = 4;
        int tabW = Math.min(42, (panelWidth - 12 - (tabCount - 1) * tabGap) / tabCount);
        int totalTabW = tabW * tabCount + tabGap * (tabCount - 1);
        int startX = panelLeftX + (panelWidth - totalTabW) / 2;
        int i = 0;
        for (final var entry : modules.entrySet()) {
            final String idx = entry.getKey();
            TabModule mod = entry.getValue();
            Component title = mod != null ? mod.getTabTitle() : Component.literal("?");
            var builder = ModernButton.builder(title, b -> {
                activeTab = idx;
                refreshScreen();
            }).bounds(startX + i * (tabW + tabGap), tabY, tabW, tabH);
            if (activeTab == idx)
                builder.accentBar(AccentSide.BOTTOM);
            else
                builder.accentBar();
            fixedWidgets.add(builder.build());
            i++;
        }
    }
    private EditBox makeField(int x, int y, int w, int h, String defaultVal, Consumer<String> responder) {
        EditBox box = new EditBox(font, x, y, w, h, Component.empty());
        box.setValue(defaultVal);
        box.setMaxLength(20);
        box.setResponder(responder);
        return box;
    }
    private static String fmtDouble(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v) && Math.abs(v) < 1e9)
            return String.valueOf((long) v);
        String s = String.format("%.4f", v);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }
    private int visibleContentHeight() { return layoutCtx.contentEndY - layoutCtx.contentStartY; }
    private void positionWidgets() {
        for (WidgetPlacement p : currentTabPlacements) {
            var widget = p.widget;
            int y = layoutCtx.contentStartY + p.relativeY - scrollOffset;
            widget.setY(y);
            widget.visible = y < layoutCtx.contentEndY && y + widget.getHeight() > layoutCtx.contentStartY;
            if (!widget.visible && getFocused() == widget) setFocused(null);
        }
    }
    private boolean insideContent(double x, double y) {
        return x >= panelLeftX && x < panelLeftX + panelWidth
                && y >= layoutCtx.contentStartY && y < layoutCtx.contentEndY;
    }
    @Override public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        if (contentHeight > visibleContentHeight()) {
            scrollOffset = Math.max(0, Math.min(scrollOffset - (int) Math.round(vert * 20), contentHeight - visibleContentHeight()));
            positionWidgets();
            return true;
        }
        return super.mouseScrolled(mx, my, horiz, vert);
    }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (contentHeight > visibleContentHeight()) {
            int barX = panelLeftX + panelWidth - 8, barY = layoutCtx.contentStartY, barH = visibleContentHeight();
            if (mx >= barX && mx <= barX + 4 && my >= barY && my <= barY + barH) {
                isDraggingScroll = true;
                dragStartY = (int) my;
                dragStartScroll = scrollOffset;
                return true;
            }
        }
        if (insideContent(mx, my)) return super.mouseClicked(mx, my, button);
        // A partially clipped row can overlap the header. Only dispatch to fixed controls here.
        for (var widget : fixedWidgets) {
            if (widget.mouseClicked(mx, my, button)) {
                if (fixedWidgets.contains(widget)) setFocused(widget);
                if (button == 0) setDragging(true);
                return true;
            }
        }
        return false;
    }
    @Override public boolean mouseReleased(double mx, double my, int button) {
        isDraggingScroll = false;
        return super.mouseReleased(mx, my, button);
    }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (isDraggingScroll && contentHeight > visibleContentHeight()) {
            int delta = (int) (my - dragStartY);
            scrollOffset = Math.max(0, Math.min(
                    dragStartScroll + delta * (contentHeight - visibleContentHeight()) / visibleContentHeight(),
                    contentHeight - visibleContentHeight()));
            positionWidgets();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    @Override public boolean charTyped(char codePoint, int modifiers) { return super.charTyped(codePoint, modifiers); }
    @Override public void renderBackground(GuiGraphics g, int i, int j, float f) {
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(panelLeftX - 6, panelTopY - 3, panelLeftX + panelWidth + 6, panelTopY + panelHeight + 3,
                0xF018120A, 0xF0061018);
        g.renderOutline(panelLeftX - 6, panelTopY - 3, panelWidth + 12, panelHeight + 6, 0xFF8B6914);
        g.fill(panelLeftX - 5, panelTopY - 2, panelLeftX + panelWidth + 5, panelTopY - 1, 0x33FFE8C0);
        for (AbstractWidget w : fixedWidgets) { w.render(g, mouseX, mouseY, partial); }
        boolean hoveringContent = insideContent(mouseX, mouseY);
        g.enableScissor(layoutCtx.panelLeftX, layoutCtx.contentStartY,
                layoutCtx.panelLeftX + layoutCtx.panelWidth, layoutCtx.contentEndY);
        for (WidgetPlacement p : currentTabPlacements) { p.widget.render(g, hoveringContent ? mouseX : -1, hoveringContent ? mouseY : -1, partial); }
        g.disableScissor();
        drawFixedOverlays(g);
        TabModule mod = modules.get(activeTab);
        if (mod != null)
            mod.renderOverlay(g, mouseX, mouseY, partial);
        drawScrollbar(g);
    }
    private void drawFixedOverlays(GuiGraphics g) {
        int cx = panelLeftX + panelWidth / 2;
        g.drawCenteredString(font,
                Component.translatable("sre.map_helper.title").withStyle(s -> s.withColor(0xD4AF37).withBold(true)),
                cx, panelTopY + 10, 0xFFFFFF);
        g.drawCenteredString(font,
                Component.translatable("sre.map_helper.source_pos", position.getX(), position.getY(), position.getZ())
                        .withStyle(s -> s.withColor(0x9E8B6E)), cx, panelTopY + 22, 0xFFFFFF);
        boolean hasOffset = offsetX != 0 || offsetY != 0 || offsetZ != 0;
        g.drawCenteredString(font, Component.translatable("sre.map_helper.applied_pos", ax(), ay(), az())
                .withStyle(s -> s.withColor(hasOffset ? 0x72C17B : 0x5A4530)), cx, panelTopY + 32, 0xFFFFFF);
        final int oy = panelTopY + 68;
        int labelW = 14, fieldW = 60, smallGap = 4, bigGap = 8, resetW = 48;
        int groupW = labelW + smallGap + fieldW;
        int totalW = groupW * 3 + bigGap * 2 + resetW;
        int startX = panelLeftX + (panelWidth - totalW) / 2;
        g.drawString(font, Component.translatable("sre.map_helper.dx"), startX, oy + 4, 0xC8B898, false);
        g.drawString(font, Component.translatable("sre.map_helper.dy"), startX + groupW + bigGap, oy + 4, 0xC8B898, false);
        g.drawString(font, Component.translatable("sre.map_helper.dz"), startX + (groupW + bigGap) * 2, oy + 4, 0xC8B898, false);
        g.fill(panelLeftX, panelTopY + 86, panelLeftX + panelWidth, panelTopY + 87, 0x20FFFFFF);
        g.fill(panelLeftX, panelTopY + 110, panelLeftX + panelWidth, panelTopY + 111, 0x20FFFFFF);
        g.drawString(font, modules.get(activeTab).getTabFullTitle().copy()
                        .withStyle(Style.EMPTY.withColor(0xD4AF37).withBold(true)),
                panelLeftX + 6, panelTopY + 94, 0xFFFFFF, false);
    }
    private void drawScrollbar(GuiGraphics g) {
        int visibleH = visibleContentHeight();
        if (contentHeight > visibleH) {
            int barX = panelLeftX + panelWidth - 8, barY = layoutCtx.contentStartY, barH = visibleH;
            int thumbH = Math.max(20, (int) ((float) visibleH / contentHeight * barH));
            int thumbY = barY + (int) ((float) scrollOffset / (contentHeight - visibleH) * (barH - thumbH));
            g.fill(barX, barY, barX + 4, barY + barH, 0x22FFFFFF);
            g.fill(barX, thumbY, barX + 4, thumbY + thumbH, 0xFFD4AF37);
        }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        for (Runnable event : onCloseEvents) {
            if (event != null)
                event.run();
        }
        super.onClose();
    }
    @Override public Screen screen() { return this; }
}
