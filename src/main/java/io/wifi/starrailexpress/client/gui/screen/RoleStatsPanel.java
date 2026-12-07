// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.replay.ReplayDisplayUtils;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.Noellesroles;
import java.util.*;
import java.util.function.BiConsumer;
public class RoleStatsPanel extends AbstractWidget {
    private final PlayerStats stats;
    private ScrollableRoleListComponent roleListComponent;
    private RoleDetailsComponent roleDetailsComponent;
    private F___M_J___EditBox searchBox;
    private final List<GuiEventListener> children = new ArrayList<>();
    private final List<Renderable> renderables = new ArrayList<>();
    public RoleStatsPanel(int x, int y, int width, int height, PlayerStats stats) {
        super(x, y, width, height, Component.empty());
        this.stats = stats;
        setupComponents();
    }
    private void setupComponents() {
        int px = getX();
        int py = getY();
        int pw = getWidth();
        int ph = getHeight();
        int searchX = px + 10;
        int searchY = py + 30;
        int searchW = pw - 20;
        searchBox = new F___M_J___EditBox(Minecraft.getInstance().font, searchX, searchY, searchW, 20,
                Component.translatable("screen." + SRE.MOD_ID + ".player_stats.search_role"));
        searchBox.setHint(Component.translatable("screen." + SRE.MOD_ID + ".player_stats.search_role")
                .withStyle(s -> s.withColor(0xFF888888)));
        searchBox.setMaxLength(50);
        searchBox.setResponder(this::onSearchTextChanged);
        addChild(searchBox);
        int listY = searchY + 25;
        int listH = (ph - (listY - py)) / 2 - 5;
        roleListComponent = new ScrollableRoleListComponent(px + 10, listY, pw - 20, listH, this::onRoleSelected);
        addChild(roleListComponent);
        int detailY = listY + listH + 10;
        int detailH = ph - (detailY - py) - 10;
        roleDetailsComponent = new RoleDetailsComponent(px + 10, detailY, pw - 20, detailH);
        addChild(roleDetailsComponent);
        List<SRERole> roles = new ArrayList<>();
        Map<ResourceLocation, PlayerStats.RoleStats> roleStatsMap = stats.getRoleStats();
        for (SRERole role : Noellesroles.getAllRolesSorted()) {
            if (roleStatsMap.containsKey(role.identifier()))
                roles.add(role);
        }
        roleListComponent.setRoles(roles, roleStatsMap);
        if (!roles.isEmpty())
            onRoleSelected(roles.get(0), roleStatsMap.get(roles.get(0).identifier()));
    }
    private void addChild(Object o) {
        if (o instanceof Renderable r)
            renderables.add(r);
        if (o instanceof GuiEventListener g)
            children.add(g);
    }
    private void onSearchTextChanged(String s) { roleListComponent.filterRoles(s); }
    private void onRoleSelected(SRERole r, PlayerStats.RoleStats rs) { roleDetailsComponent.setRole(r, rs); }
    @Override public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
        drawPanelBg(g, getX(), getY(), getWidth(), getHeight());
        g.drawString(Minecraft.getInstance().font, Component.translatable("screen." + SRE.MOD_ID + ".player_stats.role_stats")
                        .withStyle(s -> s.withBold(true)), getX() + 10, getY() + 10, 0xFFFFFFFF);
        for (Renderable r : renderables)
            r.render(g, mx, my, delta);
    }
    private void drawPanelBg(GuiGraphics g, int x, int y, int w, int h) {
        g.fillGradient(x, y, x + w, y + h, 0xD80C1020, 0xD8101828);
        g.renderOutline(x, y, w, h, 0xFF1E3060);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x22FFFFFF);
    }
    public void setVisible(boolean v) { super.visible = (v); }
    @Override public boolean keyPressed(int k, int s, int m) {
        if (!isVisible())
            return false;
        for (GuiEventListener c : children)
            if (c.keyPressed(k, s, m))
                return true;
        return false;
    }
    @Override public boolean charTyped(char c, int m) {
        if (!isVisible())
            return false;
        if (this.searchBox.isFocused()) { this.searchBox.charTyped(c, m); }
        return false;
    }
    @Override public boolean mouseClicked(double mx, double my, int b) {
        if (!isVisible() || !isMouseOver(mx, my))
            return false;
        for (GuiEventListener c : children)
            if (c.mouseClicked(mx, my, b))
                return true;
        return false;
    }
    @Override public boolean mouseReleased(double mx, double my, int b) {
        if (!isVisible())
            return false;
        for (GuiEventListener c : children)
            if (c.mouseReleased(mx, my, b))
                return true;
        return false;
    }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!isVisible())
            return false;
        for (GuiEventListener c : children)
            if (c.mouseScrolled(mx, my, sx, sy))
                return true;
        return false;
    }
    @Override public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (!isVisible())
            return false;
        for (GuiEventListener c : children)
            if (c.mouseDragged(mx, my, b, dx, dy)) { return true; }
        return true;
    }
    @Override public boolean isMouseOver(double mx, double my) {
        return isVisible() && mx >= getX() && mx <= getX() + getWidth() && my >= getY() && my <= getY() + getHeight();
    }
    @Override public boolean isFocused() { return searchBox != null && searchBox.isFocused(); }
    @Override public void setFocused(boolean f) {
        if (searchBox != null)
            searchBox.setFocused(f);
    }
    @Override public NarrationPriority narrationPriority() { return NarrationPriority.NONE; }
    @Override protected void updateWidgetNarration(NarrationElementOutput o) {
    }
    private static class ScrollableRoleListComponent extends AbstractWidget {
        private final BiConsumer<SRERole, PlayerStats.RoleStats> onSelect;
        private List<SRERole> allRoles = new ArrayList<>();
        private Map<ResourceLocation, PlayerStats.RoleStats> roleStatsMap = new HashMap<>();
        private List<SRERole> filteredRoles = new ArrayList<>();
        private double scrollAmount = 0.0;
        private static final int SCROLLBAR_W = 6;
        private static final int ITEM_H = 40;
        private SRERole selectedRole;
        private boolean draggingScroll = false;
        private double dragStartY = 0;
        private double dragStartScroll = 0;
        public ScrollableRoleListComponent(int x, int y, int w, int h, BiConsumer<SRERole, PlayerStats.RoleStats> cb) {
            super(x, y, w, h, Component.empty());
            this.onSelect = cb;
        }
        public void setRoles(List<SRERole> roles, Map<ResourceLocation, PlayerStats.RoleStats> map) {
            allRoles = roles;
            roleStatsMap = map;
            filteredRoles = new ArrayList<>(roles);
            selectedRole = filteredRoles.isEmpty() ? null : filteredRoles.get(0);
        }
        public void filterRoles(String search) {
            if (search == null || search.isEmpty()) {
                filteredRoles = new ArrayList<>(allRoles);
            } else {
                String lower = search.toLowerCase(Locale.ROOT);
                filteredRoles = allRoles.stream().filter(r -> ReplayDisplayUtils.getRoleDisplayName(r.identifier().toString())
                                .getString().toLowerCase(Locale.ROOT).contains(lower)).toList();
            }
            scrollAmount = 0;
            if (!filteredRoles.isEmpty() && (selectedRole == null || !filteredRoles.contains(selectedRole))) {
                selectedRole = filteredRoles.get(0);
                onSelect.accept(selectedRole, roleStatsMap.get(selectedRole.identifier()));
            } else if (filteredRoles.isEmpty()) {
                selectedRole = null;
                onSelect.accept(null, null);
            }
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            g.enableScissor(getX(), getY(), getX() + getWidth(), getY() + getHeight());
            int scroll = (int) scrollAmount;
            int startIdx = scroll / ITEM_H;
            int endIdx = Math.min(startIdx + (getHeight() / ITEM_H) + 2, filteredRoles.size());
            for (int i = startIdx; i < endIdx; i++) {
                SRERole role = filteredRoles.get(i);
                PlayerStats.RoleStats rs = roleStatsMap.get(role.identifier());
                int itemY = getY() + i * ITEM_H - scroll;
                boolean selected = role.equals(selectedRole);
                boolean inBounds = itemY + ITEM_H > getY() && itemY < getY() + getHeight();
                boolean hovered = !selected && inBounds && mx >= getX() && mx <= getX() + getWidth() - SCROLLBAR_W - 2
                        && my >= Math.max(itemY, getY()) && my <= Math.min(itemY + ITEM_H, getY() + getHeight());
                drawRoleCard(g, role, rs, getX(), itemY, getWidth() - SCROLLBAR_W - 4, ITEM_H, hovered, selected);
            }
            g.disableScissor();
            int totalH = filteredRoles.size() * ITEM_H;
            if (totalH > getHeight()) {
                int maxScroll = totalH - getHeight();
                int sbX = getX() + getWidth() - SCROLLBAR_W;
                int sbH = getHeight();
                float ratio = (float) sbH / totalH;
                int thumbH = Math.max(20, (int) (sbH * ratio));
                int thumbY = getY() + (int) (scrollAmount / maxScroll * (sbH - thumbH));
                boolean hl = draggingScroll || (mx >= sbX && mx <= sbX + SCROLLBAR_W && my >= thumbY && my <= thumbY + thumbH);
                drawScrollbar(g, sbX, getY(), sbH, thumbY, thumbH, hl);
            }
        }
        private void drawScrollbar(GuiGraphics g, int x, int y, int h, int thumbY, int thumbH, boolean highlighted) {
            g.fill(x, y, x + SCROLLBAR_W, y + h, 0xFF111828);
            g.fill(x + 1, y + 1, x + SCROLLBAR_W - 1, y + h - 1, 0x55334466);
            g.fill(x, thumbY, x + SCROLLBAR_W, thumbY + thumbH, highlighted ? 0xFF8899CC : 0xFF556699);
            g.fill(x + 1, thumbY + 1, x + SCROLLBAR_W - 1, thumbY + thumbH - 1, highlighted ? 0xFFAABBEE : 0xFF7788BB);
        }
        private void drawRoleCard(GuiGraphics g, SRERole role, PlayerStats.RoleStats rs,
                int x, int y, int w, int h, boolean hover, boolean selected) {
            int color = role.getColor() | 0xFF000000;
            int bg = selected ? 0xFF2A3A5A
                    : hover ? blendColors(0xFF1A1F2E, color, 0.3f) : 0xFF1A1F2E;
            g.fill(x, y, x + w, y + h, bg);
            g.renderOutline(x, y, w, h, selected ? color : (hover ? blendColors(color, 0xFFFFFFFF, 0.3f) : 0xFF2A2F3F));
            ResourceLocation icon = getTypeIcon(role);
            if (icon != null) {
                RenderSystem.enableBlend();
                g.blit(icon, x + 5, y + 5, 0, 0, 30, 30, 30, 30);
                RenderSystem.disableBlend();
            } else { g.fill(x + 5, y + 5, x + 35, y + 35, 0xFF333333); }
            Component name = ReplayDisplayUtils.getRoleDisplayName(role.identifier().toString());
            g.drawString(Minecraft.getInstance().font, name, x + 40, y + 6, role.getColor());
            g.drawString(Minecraft.getInstance().font, getRoleTypeDisplay(role), x + 40, y + 18, 0xFFAAAAAA);
            if (rs != null) {
                String brief = "场次: " + rs.getTimesPlayed() + "  胜场: " + rs.getWinsAsRole();
                g.drawString(Minecraft.getInstance().font, brief, x + 40, y + 28, 0xFFCCCCCC);
            }
        }
        private Component getRoleTypeDisplay(SRERole r) {
            return switch (PlayerRoleWeightManager.getRoleType(r)) {
                case 0, 1 -> Component.translatable("display.type.role.innocent").withStyle(s -> s.withColor(0xFF44BB66));
                case 2 -> Component.translatable("display.type.role.neutral").withStyle(s -> s.withColor(0xFFCCAA22));
                case 3 -> Component.translatable("display.type.role.neutral_for_killer").withStyle(s -> s.withColor(0xFFAA44CC));
                case 4 -> Component.translatable("display.type.role.killer").withStyle(s -> s.withColor(0xFFCC2233));
                case 5 -> Component.translatable("display.type.role.vigilante").withStyle(s -> s.withColor(0xFF22BBCC));
                default -> Component.literal("Unknown");
            };
        }
        private ResourceLocation getTypeIcon(SRERole role) {
            return switch (PlayerRoleWeightManager.getRoleType(role)) {
                case 0, 1 -> ResourceLocation.tryParse("wathe:textures/gui/sprites/hud/mood_happy.png");
                case 2 -> ResourceLocation.tryParse("noellesroles:textures/gui/sprites/hud/mood_neu.png");
                case 3 -> ResourceLocation.tryParse("noellesroles:textures/gui/sprites/hud/mood_jester.png");
                case 4 -> ResourceLocation.tryParse("wathe:textures/gui/sprites/hud/mood_killer.png");
                case 5 -> ResourceLocation.tryParse("noellesroles:textures/gui/sprites/hud/mood_vig.png");
                default -> null;
            };
        }
        @Override public boolean mouseClicked(double mx, double my, int btn) {
            if (!isMouseOver(mx, my))
                return false;
            int sbX = getX() + getWidth() - SCROLLBAR_W;
            if (mx >= sbX && mx <= sbX + SCROLLBAR_W && my >= getY() && my <= getY() + getHeight()) {
                draggingScroll = true;
                dragStartY = my;
                dragStartScroll = scrollAmount;
                return true;
            }
            int idx = (int) ((my - getY() + scrollAmount) / ITEM_H);
            if (idx >= 0 && idx < filteredRoles.size()) {
                selectedRole = filteredRoles.get(idx);
                onSelect.accept(selectedRole, roleStatsMap.get(selectedRole.identifier()));
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                return true;
            }
            return false;
        }
        @Override public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) {
            if (!draggingScroll)
                return false;
            int totalH = filteredRoles.size() * ITEM_H;
            int maxScroll = Math.max(0, totalH - getHeight());
            if (maxScroll > 0) {
                float ratio = (float) getHeight() / totalH;
                int thumbH = Math.max(20, (int) (getHeight() * ratio));
                double trackH = getHeight() - thumbH;
                if (trackH > 0) {
                    scrollAmount = Mth.clamp(dragStartScroll + (my - dragStartY) / trackH * maxScroll, 0, maxScroll);
                }
            }
            return true;
        }
        @Override public boolean mouseReleased(double mx, double my, int btn) {
            draggingScroll = false;
            return false;
        }
        @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            if (!isMouseOver(mx, my))
                return false;
            int maxScroll = Math.max(0, filteredRoles.size() * ITEM_H - getHeight());
            scrollAmount = Mth.clamp(scrollAmount - sy * ITEM_H / 2.0, 0, maxScroll);
            return true;
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput o) {
        }
    }
    private static class RoleDetailsComponent extends AbstractWidget {
        private SRERole role;
        private PlayerStats.RoleStats roleStats;
        private int scrollY = 0;
        private int maxScroll = 0;
        private boolean draggingScroll = false;
        private double dragStartY;
        private double dragStartScroll;
        private static final int SCROLLBAR_W = 6;
        public RoleDetailsComponent(int x, int y, int w, int h) { super(x, y, w, h, Component.empty()); }
        public void setRole(SRERole r, PlayerStats.RoleStats rs) {
            role = r;
            roleStats = rs;
            scrollY = 0;
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            Font font = Minecraft.getInstance().font;
            int lineH = font.lineHeight + 2;
            drawPanelBg(g, getX(), getY(), getWidth(), getHeight());
            if (role == null || roleStats == null) {
                g.drawCenteredString(font, Component.translatable("screen.starrailexpress.select_hint"),
                        getX() + getWidth() / 2, getY() + getHeight() / 2, 0x888888);
                return;
            }
            g.enableScissor(getX() + 1, getY() + 1, getX() + getWidth() - SCROLLBAR_W - 2, getY() + getHeight() - 1);
            int contentX = getX() + 10;
            int contentY = getY() + 10;
            Component name = ReplayDisplayUtils.getRoleDisplayName(role.identifier().toString()).copy()
                    .withStyle(s -> s.withBold(true));
            g.drawString(font, name, contentX, contentY - scrollY, role.getColor());
            contentY += lineH + 4;
            drawStatLine(g, font, contentX, contentY - scrollY, "screen." + SRE.MOD_ID + ".player_stats.times_played",
                    roleStats.getTimesPlayed());
            contentY += lineH;
            drawStatLine(g, font, contentX, contentY - scrollY, "screen." + SRE.MOD_ID + ".player_stats.wins_short",
                    roleStats.getWinsAsRole());
            contentY += lineH;
            drawStatLine(g, font, contentX, contentY - scrollY, "screen." + SRE.MOD_ID + ".player_stats.kills",
                    roleStats.getKillsAsRole());
            contentY += lineH;
            drawStatLine(g, font, contentX, contentY - scrollY, "screen." + SRE.MOD_ID + ".player_stats.team_kills",
                    roleStats.getTeamKillsAsRole());
            contentY += lineH;
            drawStatLine(g, font, contentX, contentY - scrollY, "screen." + SRE.MOD_ID + ".player_stats.deaths",
                    roleStats.getDeathsAsRole());
            contentY += lineH;
            double winRate = roleStats.getTimesPlayed() > 0
                    ? (double) roleStats.getWinsAsRole() / roleStats.getTimesPlayed() * 100
                    : 0;
            drawStatLine(g, font, contentX, contentY - scrollY, "screen." + SRE.MOD_ID + ".player_stats.win_rate_short",
                    String.format("%.2f%%", winRate));
            contentY += lineH;
            g.disableScissor();
            int totalH = contentY - getY() - 10;
            if (totalH > getHeight()) {
                maxScroll = totalH - getHeight();
                scrollY = Mth.clamp(scrollY, 0, maxScroll);
                drawScrollbar(g, mx, my);
            } else {
                maxScroll = 0;
                scrollY = 0;
            }
        }
        private void drawScrollbar(GuiGraphics g, int mx, int my) {
            int sbX = getX() + getWidth() - SCROLLBAR_W - 4;
            int sbH = getHeight();
            int totalH = getHeight() + maxScroll;
            float ratio = (float) sbH / totalH;
            int thumbH = Math.max(20, (int) (sbH * ratio));
            int thumbY = getY() + (int) ((float) scrollY / maxScroll * (sbH - thumbH));
            boolean hl = draggingScroll || (mx >= sbX && mx <= sbX + SCROLLBAR_W && my >= thumbY && my <= thumbY + thumbH);
            g.fill(sbX, getY(), sbX + SCROLLBAR_W, getY() + sbH, 0xFF111828);
            g.fill(sbX + 1, getY() + 1, sbX + SCROLLBAR_W - 1, getY() + sbH - 1, 0x55334466);
            g.fill(sbX, thumbY, sbX + SCROLLBAR_W, thumbY + thumbH, hl ? 0xFF8899CC : 0xFF556699);
            g.fill(sbX + 1, thumbY + 1, sbX + SCROLLBAR_W - 1, thumbY + thumbH - 1, hl ? 0xFFAABBEE : 0xFF7788BB);
        }
        private void drawStatLine(GuiGraphics g, Font font, int x, int y, String key, Object val) {
            g.drawString(font, Component.translatable(key), x, y, 0xFFAAAAAA);
            g.drawString(font, Component.literal(String.valueOf(val)), x + 120, y, 0xFFFFDD88);
        }
        private void drawPanelBg(GuiGraphics g, int x, int y, int w, int h) {
            g.fillGradient(x, y, x + w, y + h, 0xD80C1020, 0xD8101828);
            g.renderOutline(x, y, w, h, 0xFF1E3060);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x22FFFFFF);
        }
        @Override public boolean mouseClicked(double mx, double my, int btn) {
            if (btn != 0 || !isMouseOver(mx, my) || maxScroll <= 0)
                return false;
            int sbX = getX() + getWidth() - SCROLLBAR_W - 4;
            if (mx >= sbX && mx <= sbX + SCROLLBAR_W) {
                draggingScroll = true;
                dragStartY = my;
                dragStartScroll = scrollY;
                return true;
            }
            return false;
        }
        @Override public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) {
            if (!draggingScroll || maxScroll <= 0)
                return false;
            int sbH = getHeight();
            int totalH = getHeight() + maxScroll;
            int thumbH = Math.max(20, (int) (sbH * (float) sbH / totalH));
            double trackH = sbH - thumbH;
            if (trackH > 0) {
                scrollY = Mth.clamp((int) (dragStartScroll + (my - dragStartY) / trackH * maxScroll), 0, maxScroll);
            }
            return true;
        }
        @Override public boolean mouseReleased(double mx, double my, int btn) {
            draggingScroll = false;
            return false;
        }
        @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            if (!isMouseOver(mx, my) || maxScroll <= 0)
                return false;
            scrollY = Mth.clamp(scrollY - (int) (sy * 20), 0, maxScroll);
            return true;
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput o) {
        }
    }
    private static int blendColors(int c1, int c2, float t) {
        if (t <= 0)
            return c1;
        if (t >= 1)
            return c2;
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int gr = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }
    public boolean isVisible() { return super.visible; }
}
