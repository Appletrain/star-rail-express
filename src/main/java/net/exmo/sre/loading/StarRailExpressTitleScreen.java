// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.loading;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.wifi.ConfigCompact.ui.SettingMenuScreen;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.screen.RoleIntroScreenRegistry;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
@Environment(EnvType.CLIENT)
public class StarRailExpressTitleScreen extends Screen {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Component TITLE = Component.translatable("narrator.screen.title");
    public static final String QQ_GROUP_URL = "https://qm.qq.com/q/8XXqKRjT7q";
    public static final String DISCORD_URL = "https://discord.gg/T7R5NkMHt3";
    public static final String FEEDBACK_URL = "https://github.com/catmoon-train/StarRailExpress/issues";
    private static final int MENU_SPACING = 26;
    private static final int MENU_HEADER_H = 50;
    private static final int MENU_BOTTOM_PAD = 10;
    private static final int BOTTOM_RESERVE = 34;
    private static final int MENU_SB_W = 4;
    @Nullable
    private SplashRenderer splash;
    @Nullable
    private RealmsNotificationsScreen realmsNotificationsScreen;
    public final LogoRenderer logoRenderer;
    private static final float VIDEO_FPS = 20.0F;
    private void setScreenIgnoreMixins(Screen screen) {
        Minecraft client = this.minecraft;
        if (SharedConstants.IS_RUNNING_IN_IDE) { LOGGER.error("setScreen called from non-game thread"); }
        if (client.screen != null) {
            client.screen.removed();
        } else { client.setLastInputType(InputType.NONE); }
        {
            if (screen == null && client.level == null) {
                screen = new TitleScreen();
            } else if (screen == null && client.player.isDeadOrDying()) {
                if (client.player.shouldShowDeathScreen()) {
                    screen = new DeathScreen((Component) null, client.level.getLevelData().isHardcore());
                } else { client.player.respawn(); }
            }
            client.screen = screen;
            if (client.screen != null) { client.screen.added(); }
            BufferUploader.reset();
            if (screen != null) {
                client.mouseHandler.releaseMouse();
                KeyMapping.releaseAll();
                screen.init(client, client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
                client.noRender = false;
            } else {
                client.getSoundManager().resume();
                client.mouseHandler.grabMouse();
            }
            client.updateTitle();
        }
    }
    private long screenOpenTime;
    private float panoramaFade = 1.0F;
    protected static final AtomicBoolean waitingForContinue = new AtomicBoolean(true);
    private float continueAlpha = 0.0F;
    private float menuAnimProgress = 0.0F;
    private float fadeOutProgress = 0.0F;
    private boolean isTransitioning = false;
    private boolean changelogExpanded = true;
    private float changelogExpandAnim = 1.0F;
    private float changelogScrollOffset = 0.0F;
    private float changelogMaxScroll = 0.0F;
    private boolean changelogDragging = false;
    private List<ChangelogEntry> parsedChangelogLines;
    private float menuScrollOffset = 0.0F;
    private float menuMaxScroll = 0.0F;
    private boolean menuDragging = false;
    private int lPanelX;
    private int lPanelY;
    private int lPanelW;
    private int lPanelH;
    private int menuViewportTop;
    private int menuViewportBottom;
    private int menuBaseX;
    private int menuBaseY;
    private int cPanelX;
    private int cPanelW;
    private int cTextMaxW;
    protected boolean showChangelog;
    private final List<MenuEntry> menuEntries = new ArrayList<>();
    public StarRailExpressTitleScreen() { this(false); }
    public StarRailExpressTitleScreen(boolean fading) { this(fading, null); }
    public StarRailExpressTitleScreen(boolean fading, @Nullable LogoRenderer logoRenderer) {
        super(TITLE);
        this.logoRenderer = Objects.requireNonNullElseGet(logoRenderer, () -> new LogoRenderer(false));
    }
    private void computeLayout() {
        lPanelW = Mth.clamp((int) (this.width * 0.30f), 140, 230);
        lPanelX = Mth.clamp((int) (this.width * 0.04f), 8, 38);
        lPanelY = Mth.clamp((int) (this.height * 0.20f), 40, 78);
        lPanelH = this.height - lPanelY - BOTTOM_RESERVE;
        menuViewportTop = lPanelY + MENU_HEADER_H;
        menuViewportBottom = lPanelY + lPanelH - MENU_BOTTOM_PAD;
        menuBaseX = lPanelX + 32;
        menuBaseY = menuViewportTop + 4;
        cPanelW = Mth.clamp((int) (this.width * 0.32f), 160, 250);
        int rightMargin = Mth.clamp((int) (this.width * 0.04f), 8, 36);
        cPanelX = this.width - cPanelW - rightMargin;
        showChangelog = (cPanelX > lPanelX + lPanelW + 16);
        cTextMaxW = cPanelW - 30;
    }
    private List<String> loadChangelogLines() {
        ResourceLocation loc = SRE.id("texts/update_logs.md");
        try {
            Optional<Resource> res = this.minecraft.getResourceManager().getResource(loc);
            if (res.isPresent()) {
                try (InputStream is = res.get().open();
                        BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    return reader.lines().collect(Collectors.toList());
                }
            }
            LOGGER.warn("[SRE] update_logs.md not found in any resource pack.");
        } catch (Exception e) { LOGGER.error("[SRE] Failed to load update_logs.md", e); }
        return List.of("# Load logs error.", "Make sure assets/starrailexpress/texts/update_logs.md is existed!");
    }
    protected void customizeMenu(List<MenuEntry> entries) {}

    @Override protected void init() {
        this.screenOpenTime = Util.getMillis();
        this.menuEntries.clear();
        computeLayout();
        var lines = new ArrayList<String>(loadChangelogLines());
        if (SREClient.hasCustomSkinLoaderAndNeedToWarn) {
            lines.addFirst(
                    "§6检测到您安装了 §e§lCustomSkinLoader§6。\n§6由于众多玩家反馈，这个模组与本模组一起使用§c§l可能导致你的客户端崩溃§6！我们建议您删掉这个模组！\n§7而且根据我们测试，我们发现这个模组本身有很多bug，只是刚好我们模组会导致它们写的bug触发并导致崩溃。\n");
        }
        this.parsedChangelogLines = parseChangelogLines(lines);
        if (this.splash == null)
            this.splash = this.minecraft.getSplashManager().getSplash();
        if (this.realmsNotificationsScreen == null)
            this.realmsNotificationsScreen = new RealmsNotificationsScreen();
        if (realmsNotificationsEnabled())
            this.realmsNotificationsScreen.init(this.minecraft, this.width, this.height);
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.multiplayer"), () -> {
                    Screen next = this.minecraft.options.skipMultiplayerWarning
                            ? new JoinMultiplayerScreen(this)
                            : new SafetyScreen(this);
                    this.minecraft.setScreen(next);
                }));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.singleplayer"),
                () -> this.minecraft.setScreen(new SelectWorldScreen(this))));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.join_qq"),
                () -> Util.getPlatform().openUri(QQ_GROUP_URL)));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.join_discord"),
                () -> Util.getPlatform().openUri(DISCORD_URL)));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.feedback"),
                () -> Util.getPlatform().openUri(FEEDBACK_URL)));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.role_introduction"),
                () -> RoleIntroScreenRegistry.open(this.minecraft, this)));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.options"),
                () -> this.minecraft.setScreen(new OptionsScreen(this, this.minecraft.options))));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.train_options"),
                () -> this.minecraft.setScreen(new SettingMenuScreen(this))));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.mod_config"), () -> {
                    if (FabricLoader.getInstance().isModLoaded("modmenu"))
                        this.minecraft.setScreen(ModMenuApi.createModsScreen(this));
                }));
        this.menuEntries.add(new MenuEntry(Component.translatable("menu.sre.quit"), () -> this.minecraft.stop()));
        customizeMenu(this.menuEntries);
        for (int i = 0; i < this.menuEntries.size(); i++) {
            MenuEntry e = this.menuEntries.get(i);
            e.x = menuBaseX;
            e.y = menuBaseY + i * MENU_SPACING;
            e.index = i;
        }
        int totalMenuH = this.menuEntries.size() * MENU_SPACING;
        int viewportH = menuViewportBottom - menuViewportTop;
        this.menuMaxScroll = Math.max(0, totalMenuH - viewportH);
        this.menuScrollOffset = Mth.clamp(this.menuScrollOffset, 0, this.menuMaxScroll);
    }
    @Override public void tick() {
        if (realmsNotificationsEnabled())
            this.realmsNotificationsScreen.tick();
        long elapsed = Util.getMillis() - this.screenOpenTime;
        this.continueAlpha = Math.min(elapsed / 800.0F, 1.0F);
        if (!waitingForContinue.get())
            this.menuAnimProgress = Math.min(this.menuAnimProgress + 0.06F, 1.0F);
        if (this.isTransitioning) { this.fadeOutProgress = Math.min(this.fadeOutProgress + 0.025F, 1.0F); }
        if (!SREClientConfig.instance().disableTitleScreenSound
                && !SREClientConfig.instance().disableTitleScreenVideoBackground) {
            SoundManager soundManager = Minecraft.getInstance().getSoundManager();
            if (!waitingForContinue.get() && !soundManager.isActive(ambient_sound)) { soundManager.play(ambient_sound); }
        }
        float targetExpand = this.changelogExpanded ? 1.0F : 0.0F;
        this.changelogExpandAnim += (targetExpand - this.changelogExpandAnim) * 0.18F;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderPanorama(g, delta);
        renderModernOverlay(g);
        String version = "StarRailExpress 4.3.0 / " + SRE.modPacketVersion;
        if (Minecraft.checkModStatus().shouldReportAsModified())
            version += I18n.get("menu.modded");
        g.drawString(this.font, version, 8, this.height - 14, 0xC8B898, false);
        if (waitingForContinue.get())
            renderContinuePrompt(g, mouseX, mouseY, delta);
        else
            renderMainMenu(g, mouseX, mouseY, delta);
        if (this.isTransitioning && this.fadeOutProgress < 1.0F) {
            int fadeAlpha = (int) ((1.0F - this.fadeOutProgress) * 255.0F);
            g.fill(0, 0, this.width, this.height, (fadeAlpha << 24));
        }
        if (realmsNotificationsEnabled() && !waitingForContinue.get() && this.fadeOutProgress >= 1.0F) {
            RenderSystem.enableDepthTest();
            this.realmsNotificationsScreen.render(g, mouseX, mouseY, delta);
        }
    }
    private void renderModernOverlay(GuiGraphics g) {
        g.fillGradient(0, 0, this.width, this.height, 0x33000000, 0x88000010);
        g.fillGradient(0, this.height / 4 * 1, this.width, this.height, 0x00000000, 0x228B6914);
    }
    private void renderContinuePrompt(GuiGraphics g, int mouseX, int mouseY, float delta) {
        String title = I18n.get("changelog.continue.title");
        String sub = I18n.get("changelog.continue.subtitle");
        float pulse = 0.65F + 0.35F * (float) Math.sin((Util.getMillis() - this.screenOpenTime) / 180.0D);
        int alpha = (int) (this.continueAlpha * pulse * 255.0F);
        int cx = this.width / 2, cy = this.height / 2 + 40;
        g.drawString(this.font, title, cx - this.font.width(title) / 2, cy, (alpha << 24) | 0xF5E8C8, false);
        g.drawString(this.font, sub, cx - this.font.width(sub) / 2, cy + 16, ((int) (alpha * 0.6F) << 24) | 0xB8A080, false);
    }
    private void renderMainMenu(GuiGraphics g, int mouseX, int mouseY, float delta) {
        drawPanel(g, lPanelX, lPanelY, lPanelW, lPanelH, 0x5A1A1008, 0xAA8B6914);
        g.drawString(this.font, I18n.get("changelog.main_menu.title"), lPanelX + 18, lPanelY + 14, 0xE8D8B0, false);
        g.drawString(this.font, I18n.get("changelog.main_menu.subtitle"), lPanelX + 18, lPanelY + 28, 0x9E8B6E, false);
        enableScissor(lPanelX + 1, menuViewportTop, lPanelX + lPanelW - 1, menuViewportBottom);
        try {
            for (MenuEntry entry : this.menuEntries)
                renderMenuEntry(g, entry, mouseX, mouseY);
        } finally { RenderSystem.disableScissor(); }
        if (this.menuMaxScroll > 0) {
            int totalMenuH = this.menuEntries.size() * MENU_SPACING;
            int viewportH = menuViewportBottom - menuViewportTop;
            int sbX = lPanelX + lPanelW - MENU_SB_W - 3;
            int sbTop = menuViewportTop + 4;
            int sbBottom = menuViewportBottom - 4;
            int sbTrackH = sbBottom - sbTop;
            int thumbH = Math.max(16, (int) (sbTrackH * (viewportH / (float) totalMenuH)));
            float prog = this.menuScrollOffset / this.menuMaxScroll;
            int thumbY = sbTop + (int) (prog * (sbTrackH - thumbH));
            g.fill(sbX, sbTop, sbX + MENU_SB_W, sbBottom, 0x30FFE8C0);
            int alpha = this.menuDragging ? 0xAA : 0x66;
            g.fill(sbX, thumbY, sbX + MENU_SB_W, thumbY + thumbH, (alpha << 24) | 0x88C9A84C);
        }
        if (showChangelog)
            renderChangelog(g, mouseX, mouseY);
        g.drawString(this.font, I18n.get("changelog.copyright"), 8, this.height - 28, 0x9E8B6E, false);
    }
    private void renderMenuEntry(GuiGraphics g, MenuEntry entry, int mouseX, int mouseY) {
        float appearDelay = entry.index * 0.08F;
        float localProgress = Mth.clamp((this.menuAnimProgress - appearDelay) / 0.35F, 0, 1);
        float eased = easeOutCubic(localProgress);
        int drawX = (int) (entry.x - (1.0F - eased) * 22.0F);
        int drawY = entry.y - (int) this.menuScrollOffset;
        int textWidth = this.font.width(entry.text);
        boolean hovered = mouseX >= drawX && mouseX <= drawX + textWidth + 12 && mouseY >= drawY - 2 && mouseY <= drawY + 11
                && mouseY >= menuViewportTop && mouseY <= menuViewportBottom;
        entry.hoverAnim += ((hovered ? 1.0F : 0.0F) - entry.hoverAnim) * 0.22F;
        int baseColor = lerpColor(entry.hoverAnim, 0xE8D5A8, 0xFFF4DC);
        int accentColor = lerpColor(entry.hoverAnim, 0xC9A84C, 0xD4AF37);
        int lineAlpha = (int) (120 + entry.hoverAnim * 100);
        g.fill(drawX - 14, drawY + 2, drawX - 12, drawY + 12, (lineAlpha << 24) | (accentColor & 0xFFFFFF));
        int textOffset = (int) (entry.hoverAnim * 6.0F);
        g.drawString(this.font, entry.text, drawX + textOffset, drawY, baseColor, false);
        int underlineW = (int) ((textWidth + 4) * entry.hoverAnim);
        if (underlineW > 0)
            g.fill(drawX + textOffset, drawY + 12, drawX + textOffset + underlineW, drawY + 13, 0xCCD4AF37);
        entry.renderX = drawX;
        entry.renderY = drawY;
        entry.renderWidth = textWidth + 16;
        entry.renderHeight = 14;
    }
    private void renderChangelog(GuiGraphics g, int mouseX, int mouseY) {
        final int HEADER_H = 24;
        final int x = cPanelX;
        final int y = lPanelY;
        int maxBodyH = lPanelH - HEADER_H - 2;
        int currentBodyH = (int) (maxBodyH * this.changelogExpandAnim);
        drawPanel(g, x, y, cPanelW, HEADER_H, 0x7A1A1008, 0xCC8B6914);
        String foldLabel = this.changelogExpanded
                ? I18n.get("changelog.title") + "  [-]"
                : I18n.get("changelog.title") + "  [+]";
        g.drawString(this.font, foldLabel, x + 12, y + 8, 0xF0E8D0, false);
        if (currentBodyH <= 4)
            return;
        drawPanel(g, x, y + HEADER_H + 2, cPanelW, currentBodyH, 0x52120A04, 0xA020140A);
        int totalContentH = this.parsedChangelogLines.stream().mapToInt(e -> e.totalHeight).sum();
        int visibleH = currentBodyH - 16;
        this.changelogMaxScroll = Math.max(0, totalContentH - visibleH);
        this.changelogScrollOffset = Mth.clamp(this.changelogScrollOffset, 0, this.changelogMaxScroll);
        enableScissor(x + 1, y + HEADER_H + 2, x + cPanelW - 1, y + HEADER_H + 2 + currentBodyH);
        try {
            int baseTextY = y + HEADER_H + 8;
            int currentY = baseTextY - (int) this.changelogScrollOffset;
            int clipBottom = y + HEADER_H + 2 + currentBodyH;
            for (ChangelogEntry entry : this.parsedChangelogLines) {
                if (currentY + entry.totalHeight >= baseTextY - 80 && currentY <= clipBottom + 80) {
                    var lines = this.font.split(entry.text, cTextMaxW - entry.x);
                    int offsetY = 0;
                    for (var line : lines) {
                        g.drawString(this.font, line, x + entry.x, currentY + offsetY, entry.color, entry.shadow);
                        offsetY += entry.lineHeight;
                    }
                }
                currentY += entry.totalHeight;
            }
        } finally { RenderSystem.disableScissor(); }
        if (this.changelogMaxScroll > 0) {
            int sbW = 6;
            int sbX = x + cPanelW - sbW - 4;
            int sbTop = y + HEADER_H + 6;
            int sbBottom = y + HEADER_H + 2 + currentBodyH - 6;
            int sbTrackH = sbBottom - sbTop;
            int thumbH = Math.max(20, (int) (sbTrackH * (visibleH / (float) totalContentH)));
            float prog = this.changelogScrollOffset / this.changelogMaxScroll;
            int thumbY = sbTop + (int) (prog * (sbTrackH - thumbH));
            g.fill(sbX, sbTop, sbX + sbW, sbBottom, 0x40FFE8C0);
            int alpha = this.changelogDragging ? 0xAA : 0x66;
            g.fill(sbX, thumbY, sbX + sbW, thumbY + thumbH, (alpha << 24) | 0x88C9A84C);
        }
    }
    private List<ChangelogEntry> parseChangelogLines(List<String> rawLines) {
        List<ChangelogEntry> entries = new ArrayList<>();
        int baseX = 12;
        int maxW = Math.max(80, cTextMaxW - baseX);
        for (String line : rawLines) {
            if (line.isEmpty()) {
                entries.add(new ChangelogEntry(Component.literal(""), baseX, 8, 8, 0xC8B898, false));
                continue;
            }
            if (line.startsWith("###")) {
                Component cmp = Component.literal(line.substring(3).trim()).withStyle(s -> s.withBold(true));
                int rows = this.font.split(cmp, maxW).size();
                entries.add(new ChangelogEntry(cmp, baseX, 14, rows * 14, 0xE8D8B0, false));
            } else if (line.startsWith("##")) {
                Component cmp = Component.literal(line.substring(2).trim()).withStyle(s -> s.withBold(true));
                int rows = this.font.split(cmp, maxW).size();
                entries.add(new ChangelogEntry(cmp, baseX, 13, rows * 13, 0xF5E8C8, false));
            } else if (line.startsWith("#")) {
                Component cmp = Component.literal(line.substring(1).trim()).withStyle(s -> s.withBold(true));
                int rows = this.font.split(cmp, maxW).size();
                entries.add(new ChangelogEntry(cmp, baseX, 16, rows * 16, 0xFFF4DC, false));
            } else {
                Component cmp = Component.literal(line);
                int rows = this.font.split(cmp, maxW).size();
                entries.add(new ChangelogEntry(cmp, baseX, 12, rows * 12, 0xC8B898, false));
            }
        }
        return entries;
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waitingForContinue.get()) {
            startTransition();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE)
            return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    @Override public boolean charTyped(char codePoint, int modifiers) {
        if (waitingForContinue.get()) {
            startTransition();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (waitingForContinue.get())
            return false;
        if (this.menuMaxScroll > 0 && mouseX >= lPanelX && mouseX <= lPanelX + lPanelW
                && mouseY >= menuViewportTop && mouseY <= menuViewportBottom) {
            this.menuScrollOffset = Mth.clamp((float) (this.menuScrollOffset - verticalAmount * 12.0), 0, this.menuMaxScroll);
            return true;
        }
        if (showChangelog && this.changelogExpanded && this.changelogMaxScroll > 0) {
            final int HEADER_H = 24;
            int maxBodyH = lPanelH - HEADER_H - 2;
            int currentBodyH = (int) (maxBodyH * this.changelogExpandAnim);
            if (mouseX >= cPanelX && mouseX <= cPanelX + cPanelW && mouseY >= lPanelY + HEADER_H + 2
                    && mouseY <= lPanelY + HEADER_H + 2 + currentBodyH) {
                this.changelogScrollOffset = Mth.clamp((float) (this.changelogScrollOffset - verticalAmount * 16.0),
                        0, this.changelogMaxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0)
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        if (this.menuDragging && this.menuMaxScroll > 0) {
            int totalMenuH = this.menuEntries.size() * MENU_SPACING;
            int viewportH = menuViewportBottom - menuViewportTop;
            int sbTrackH = (menuViewportBottom - 4) - (menuViewportTop + 4);
            int thumbH = Math.max(16, (int) (sbTrackH * (viewportH / (float) totalMenuH)));
            float delta = (float) (dragY * (this.menuMaxScroll / (float) (sbTrackH - thumbH)));
            this.menuScrollOffset = Mth.clamp(this.menuScrollOffset + delta, 0, this.menuMaxScroll);
            return true;
        }
        if (this.changelogDragging && this.changelogMaxScroll > 0) {
            final int HEADER_H = 24;
            int maxBodyH = lPanelH - HEADER_H - 2;
            int currentBodyH = (int) (maxBodyH * this.changelogExpandAnim);
            int visibleH = currentBodyH - 16;
            int totalContentH = this.parsedChangelogLines.stream().mapToInt(e -> e.totalHeight).sum();
            int sbTrackH = (lPanelY + HEADER_H + 2 + currentBodyH - 6)
                    - (lPanelY + HEADER_H + 6);
            int thumbH = Math.max(20, (int) (sbTrackH * (visibleH / (float) totalContentH)));
            float delta = (float) (dragY * (this.changelogMaxScroll / (float) (sbTrackH - thumbH)));
            this.changelogScrollOffset = Mth.clamp(this.changelogScrollOffset + delta, 0, this.changelogMaxScroll);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (waitingForContinue.get()) {
            startTransition();
            return true;
        }
        if (showChangelog) {
            final int HEADER_H = 24;
            int x = cPanelX, y = lPanelY;
            if (mouseX >= x && mouseX <= x + cPanelW && mouseY >= y && mouseY <= y + HEADER_H) {
                this.changelogExpanded = !this.changelogExpanded;
                playClick();
                return true;
            }
            if (this.changelogExpanded && button == 0) {
                int maxBodyH = lPanelH - HEADER_H - 2;
                int currentBodyH = (int) (maxBodyH * this.changelogExpandAnim);
                int sbW = 6;
                int sbX = x + cPanelW - sbW - 4;
                int sbTop = y + HEADER_H + 6;
                int sbBot = y + HEADER_H + 2 + currentBodyH - 6;
                if (mouseX >= sbX && mouseX <= sbX + sbW && mouseY >= sbTop && mouseY <= sbBot) {
                    if (this.changelogMaxScroll > 0) {
                        int visibleH = currentBodyH - 16;
                        int totalContentH = this.parsedChangelogLines.stream().mapToInt(e -> e.totalHeight).sum();
                        int sbTrackH = sbBot - sbTop;
                        int thumbH = Math.max(20, (int) (sbTrackH * (visibleH / (float) totalContentH)));
                        float prog = this.changelogScrollOffset / this.changelogMaxScroll;
                        int thumbY = sbTop + (int) (prog * (sbTrackH - thumbH));
                        if (mouseY < thumbY || mouseY > thumbY + thumbH) {
                            float newProg = ((float) mouseY - sbTop - thumbH / 2.0F)
                                    / (float) (sbTrackH - thumbH);
                            this.changelogScrollOffset = Mth.clamp(
                                    newProg * this.changelogMaxScroll, 0, this.changelogMaxScroll);
                        }
                    }
                    this.changelogDragging = true;
                    return true;
                }
            }
        }
        if (button == 0 && this.menuMaxScroll > 0) {
            int totalMenuH = this.menuEntries.size() * MENU_SPACING;
            int viewportH = menuViewportBottom - menuViewportTop;
            int sbX = lPanelX + lPanelW - MENU_SB_W - 3;
            int sbTop = menuViewportTop + 4;
            int sbBot = menuViewportBottom - 4;
            int sbTrackH = sbBot - sbTop;
            int thumbH = Math.max(16, (int) (sbTrackH * (viewportH / (float) totalMenuH)));
            float prog = this.menuScrollOffset / this.menuMaxScroll;
            int thumbY = sbTop + (int) (prog * (sbTrackH - thumbH));
            if (mouseX >= sbX && mouseX <= sbX + MENU_SB_W && mouseY >= sbTop && mouseY <= sbBot) {
                if (mouseY < thumbY || mouseY > thumbY + thumbH) {
                    float newProg = ((float) mouseY - sbTop - thumbH / 2.0F)
                            / (float) (sbTrackH - thumbH);
                    this.menuScrollOffset = Mth.clamp(newProg * this.menuMaxScroll, 0, this.menuMaxScroll);
                }
                this.menuDragging = true;
                return true;
            }
        }
        for (MenuEntry entry : this.menuEntries) {
            if (mouseX >= entry.renderX && mouseX <= entry.renderX + entry.renderWidth
                    && mouseY >= entry.renderY - 2 && mouseY <= entry.renderY + entry.renderHeight
                    && mouseY >= menuViewportTop && mouseY <= menuViewportBottom) {
                playClick();
                entry.onPress.run();
                return true;
            }
        }
        if (super.mouseClicked(mouseX, mouseY, button))
            return true;
        return realmsNotificationsEnabled() && this.realmsNotificationsScreen.mouseClicked(mouseX, mouseY, button);
    }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.menuDragging = false;
            this.changelogDragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }
    @Override public void removed() {
        SoundManager soundManager = Minecraft.getInstance().getSoundManager();
        soundManager.stop(ambient_sound);
        if (this.realmsNotificationsScreen != null)
            this.realmsNotificationsScreen.removed();
    }
    @Override public void added() {
        super.added();
        if (this.realmsNotificationsScreen != null)
            this.realmsNotificationsScreen.added();
    }
    private boolean realmsNotificationsEnabled() { return this.realmsNotificationsScreen != null; }
    private void startTransition() {
        waitingForContinue.set(false);
        this.isTransitioning = true;
        this.fadeOutProgress = 0.0F;
        this.menuAnimProgress = 0.0F;
        playAmbientSoundWithFadeIn();
    }
    public static int voiceFadeInDuration = 0;
    public static SimpleSoundInstance ambient_sound = SimpleSoundInstance.forUI(TMMSounds.AMBIENT_TRAIN_OUTSIDE, 0.2f, 0.2F);
    private void playAmbientSoundWithFadeIn() {
        if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
            if (SREClientConfig.instance().disableTitleScreenSound
                    || SREClientConfig.instance().disableTitleScreenVideoBackground) { return; }
            SoundManager soundManager = this.minecraft.getSoundManager();
            soundManager.play(ambient_sound);
            voiceFadeInDuration = 40;
        }
    }
    private void playClick() {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
    private void enableScissor(int x0, int y0, int x1, int y1) {
        Window w = this.minecraft.getWindow();
        double scale = w.getGuiScale();
        RenderSystem.enableScissor((int) (x0 * scale), (int) (w.getScreenHeight() - y1 * scale), (int) ((x1 - x0) * scale),
                (int) ((y1 - y0) * scale));
    }
    private void drawPanel(GuiGraphics g, int x, int y, int w, int h, int bg, int border) {
        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
    }
    protected void renderPanorama(GuiGraphics g, float delta) {
        g.fill(0, 0, this.width, this.height, 0xFF0E1017);
    }
    private static float easeOutCubic(float t) {
        float f = 1.0F - t;
        return 1.0F - f * f * f;
    }
    private static int lerpColor(float t, int a, int b) {
        t = Mth.clamp(t, 0, 1);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) Mth.lerp(t, ar, br) << 16)
                | ((int) Mth.lerp(t, ag, bg) << 8)
                | (int) Mth.lerp(t, ab, bb);
    }
    private static class ChangelogEntry {
        final Component text;
        final int x;
        final int lineHeight;
        final int totalHeight;
        final int color;
        final boolean shadow;
        ChangelogEntry(Component text, int x, int lineHeight, int totalHeight, int color, boolean shadow) {
            this.text = text;
            this.x = x;
            this.lineHeight = lineHeight;
            this.totalHeight = totalHeight;
            this.color = color;
            this.shadow = shadow;
        }
    }
    public static final class MenuEntry {
        public final Component text;
        public final Runnable onPress;
        int x, y, index;
        float hoverAnim = 0.0F;
        int renderX, renderY, renderWidth, renderHeight;
        public MenuEntry(Component text, Runnable onPress) {
            this.text = text;
            this.onPress = onPress;
        }
    }
}
