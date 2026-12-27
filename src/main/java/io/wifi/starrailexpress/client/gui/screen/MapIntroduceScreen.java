// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.Rect;
import io.wifi.starrailexpress.client.gui.SleeperModalChrome.ScrollController;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.util.PinYinUtils;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import io.wifi.starrailexpress.network.MapIntroSyncPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 「星夜快车 · 航线勘察图鉴与车厢设施手册（Route Atlas & Carriage Field Guide）」。
 *
 * <p>与 {@link SleeperModalChrome}、{@link TrainHudChrome} 共享深午夜摩洛哥皮革与拉丝黄铜器物基因，
 * 采用通栏四章节顶置导航带 + 左栏内凹目录托盘 + 右栏异构结构化档案（风景明信片黄铜护角画框、
 * 核心规则速览铭牌阵、36×36 丝绒设施标本台、乘务通用规则手册）+ 底部一体化状态栏，彻底消除分类截断、
 * 脏暗褐直角底框、原生高斯模糊重影与双倍加载提示。</p>
 */
@Environment(EnvType.CLIENT)
public class MapIntroduceScreen extends Screen {

    // ==================== 1. 章节宝石色与器物令牌 ====================

    /** 地图路线：孔雀蓝 #4FA7C4 */
    public static final int COLOR_MAP_ROUTE = 0xFF4FA7C4;
    /** 场景方块：松石绿 #47B384 */
    public static final int COLOR_SCENE_BLOCK = 0xFF47B384;
    /** 任务点方块：琥珀金 #DFB15B */
    public static final int COLOR_QUEST_BLOCK = 0xFFDFB15B;
    /** 地图机制：暮梅紫 #A978D4 */
    public static final int COLOR_MECHANICS = 0xFFA978D4;

    private static final int SPEC_POSITIVE = 0xFF47B384;
    private static final int SPEC_RESTRICTED = 0xFFC95B66;
    private static final int SPEC_WARN = 0xFFDFB15B;
    private static final int SPEC_INFO = 0xFF4FA7C4;
    private static final int SPEC_NEUTRAL = 0xFF8C9BB8;

    private static final int MAX_MODAL_W = 656;
    private static final int MAX_MODAL_H = 416;
    private static final int CARD_GAP = 4;

    private static final String[] MECHANIC_IDS = {
            "tasks", "status_bar", "sabotage", "conduit_core", "game_currency", "train_target", "special_roles"
    };

    private static final Gson GSON = new Gson();

    private static final List<TabInfo> TABS = List.of(
            new TabInfo(Tab.MAP_PROPERTIES, "map_intro.tab.map_properties", COLOR_MAP_ROUTE),
            new TabInfo(Tab.SCENE_BLOCKS, "map_intro.tab.scene_blocks", COLOR_SCENE_BLOCK),
            new TabInfo(Tab.QUEST_BLOCKS, "map_intro.tab.quest_blocks", COLOR_QUEST_BLOCK),
            new TabInfo(Tab.MECHANICS, "map_intro.tab.mechanics", COLOR_MECHANICS)
    );

    // ==================== 2. L1 -> L2 零耦合档案扩展契约 ====================

    public record PreviewTexture(@NotNull ResourceLocation texture, int width, int height) {
    }

    public record MapProfileData(
            @Nullable String customDisplayName,
            @Nullable String description,
            @NotNull List<String> tags,
            int minPlayers,
            int maxPlayers,
            @Nullable PreviewTexture preview,
            boolean previewPending
    ) {
        public static final MapProfileData EMPTY = new MapProfileData(null, null, List.of(), -1, -1, null, false);

        public MapProfileData(
                @Nullable String customDisplayName,
                @Nullable String description,
                @NotNull List<String> tags,
                @Nullable PreviewTexture preview
        ) {
            this(customDisplayName, description, tags, -1, -1, preview, false);
        }
    }

    @FunctionalInterface
    public interface MapProfileProvider {
        @NotNull MapProfileData resolve(@NotNull String mapId);
    }

    private static volatile @Nullable MapProfileProvider profileProvider;
    private static volatile @Nullable Runnable syncRequester;

    public static void setProfileProvider(@Nullable MapProfileProvider provider) {
        profileProvider = provider;
    }

    public static @Nullable MapProfileProvider getProfileProvider() {
        return profileProvider;
    }

    public static void setSyncRequester(@Nullable Runnable requester) {
        syncRequester = requester;
    }

    private static @NotNull MapProfileData resolveProfile(@Nullable String mapId) {
        if (mapId == null || mapId.isBlank()) {
            return MapProfileData.EMPTY;
        }
        MapProfileProvider provider = profileProvider;
        if (provider == null) {
            return MapProfileData.EMPTY;
        }
        try {
            MapProfileData data = provider.resolve(mapId);
            return data != null ? data : MapProfileData.EMPTY;
        } catch (Throwable ignored) {
            return MapProfileData.EMPTY;
        }
    }

    // ==================== 3. 纯函数自适应几何求解器 ====================

    public record AtlasLayout(
            boolean compact,
            Rect modal,
            Rect header,
            Rect closeBtn,
            Rect ribbonArea,
            List<Rect> chapterTabs,
            Rect leftTray,
            Rect searchWell,
            Rect searchEditBox,
            Rect searchClearHit,
            Rect leftViewport,
            Rect leftScrollRail,
            Rect rightTray,
            Rect rightViewport,
            Rect rightScrollRail,
            Rect footer,
            Rect footerCloseBtn,
            int cardHeight
    ) {
    }

    /**
     * 求解全分辨率与全 GUI 缩放档位下的航线图鉴几何布局：
     * 严格避开顶部大厅 HUD 与底部快捷栏（底缘至少留出 28px 快捷栏 + 体力条安全净空），
     * 顶部四章节采用通栏等分横向排布，确保在 {@code 480×270} 紧凑视口下依然 100% 零截断展示完整中文标题。
     */
    public static AtlasLayout solveAtlasLayout(int screenW, int screenH) {
        boolean compact = screenH < 305 || screenW < 520;
        // 实机大厅 LobbyPlayersRenderer 固定绘制 y=10..18 与 y=25..33 两行提示；>=260 高度统一留足 35px 净空零叠压
        int topSafe = screenH < 260 ? 18 : (screenH < 400 ? 35 : 42);
        int bottomSafe = screenH < 290 ? 28 : (screenH < 400 ? 32 : 36);
        int sideMargin = compact ? 8 : 16;

        int modalW = Mth.clamp(screenW - sideMargin * 2, 320, MAX_MODAL_W);
        if (modalW > screenW - 8) {
            modalW = Math.max(260, screenW - 8);
        }
        int availH = Math.max(164, screenH - topSafe - bottomSafe);
        int modalH = Math.min(MAX_MODAL_H, availH);

        int modalX = (screenW - modalW) / 2;
        int freeExtraH = Math.max(0, availH - modalH);
        int modalY = topSafe + freeExtraH / 2;

        int headerH = compact ? 20 : SleeperModalChrome.HEADER_HEIGHT;
        int padX = compact ? 7 : 10;
        int innerX = modalX + padX;
        int innerW = modalW - padX * 2;

        Rect modal = new Rect(modalX, modalY, modalW, modalH);
        Rect header = new Rect(modalX, modalY, modalW, headerH);
        int closeSize = compact ? 14 : 16;
        Rect closeBtn = new Rect(modalX + modalW - closeSize - 6, modalY + (headerH - closeSize) / 2, closeSize, closeSize);

        // 通栏四章节顶置导航带
        int ribbonGapTop = compact ? 3 : 5;
        int ribbonH = compact ? 20 : 24;
        int ribbonY = modalY + headerH + ribbonGapTop;
        Rect ribbonArea = new Rect(innerX, ribbonY, innerW, ribbonH);
        int tabGap = compact ? 3 : 5;
        int tabCount = 4;
        int eachTabW = (innerW - tabGap * (tabCount - 1)) / tabCount;
        List<Rect> chapterTabs = new ArrayList<>(tabCount);
        for (int i = 0; i < tabCount; i++) {
            int tx = innerX + i * (eachTabW + tabGap);
            int tw = (i == tabCount - 1) ? (innerX + innerW - tx) : eachTabW;
            chapterTabs.add(new Rect(tx, ribbonY, tw, ribbonH));
        }

        // 底部内置一体化状态栏
        int footerH = compact ? 17 : 20;
        int bottomPad = compact ? 4 : 6;
        int footerY = modalY + modalH - bottomPad - footerH;
        Rect footer = new Rect(innerX, footerY, innerW, footerH);
        int footerBtnW = compact ? 42 : 48;
        Rect footerCloseBtn = new Rect(footer.right() - footerBtnW - 3, footer.y() + 2, footerBtnW, footerH - 4);

        // 中部左右双栏工作区
        int bodyY = ribbonY + ribbonH + (compact ? 3 : 5);
        int bodyBottom = footerY - (compact ? 3 : 5);
        int bodyH = Math.max(88, bodyBottom - bodyY);

        int colGap = compact ? 5 : 7;
        int leftW = Mth.clamp(Math.round(innerW * 0.31f), 124, 212);
        int rightW = Math.max(140, innerW - leftW - colGap);
        leftW = innerW - rightW - colGap;

        Rect leftTray = new Rect(innerX, bodyY, leftW, bodyH);
        Rect rightTray = new Rect(innerX + leftW + colGap, bodyY, rightW, bodyH);

        int searchPad = compact ? 4 : 5;
        Rect searchWell = new Rect(leftTray.x() + searchPad, leftTray.y() + searchPad,
                leftTray.w() - searchPad * 2, SleeperModalChrome.SEARCH_HEIGHT);
        Rect searchEditBox = new Rect(searchWell.x() + 17, searchWell.y() + 5,
                Math.max(32, searchWell.w() - 32), 10);
        Rect searchClearHit = new Rect(searchWell.right() - 15, searchWell.y() + 2, 13, 14);

        int listTop = searchWell.bottom() + (compact ? 4 : 5);
        int listBottom = leftTray.bottom() - searchPad;
        int listH = Math.max(40, listBottom - listTop);
        Rect leftViewport = new Rect(leftTray.x() + searchPad, listTop,
                leftTray.w() - searchPad * 2 - 5, listH);
        Rect leftScrollRail = new Rect(leftTray.right() - 5, listTop + 1, 3, Math.max(14, listH - 2));

        int rightPad = compact ? 5 : 7;
        Rect rightViewport = new Rect(rightTray.x() + rightPad, rightTray.y() + rightPad,
                rightTray.w() - rightPad * 2 - 6, Math.max(48, rightTray.h() - rightPad * 2));
        Rect rightScrollRail = new Rect(rightTray.right() - 6, rightViewport.y() + 1,
                3, Math.max(16, rightViewport.h() - 2));

        int cardH = compact ? 36 : 38;
        return new AtlasLayout(
                compact, modal, header, closeBtn, ribbonArea, List.copyOf(chapterTabs),
                leftTray, searchWell, searchEditBox, searchClearHit, leftViewport, leftScrollRail,
                rightTray, rightViewport, rightScrollRail, footer, footerCloseBtn, cardH
        );
    }

    // ==================== 4. 实例状态 ====================

    private final @Nullable Screen parent;
    private final List<MapEntry> maps = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, MapIntroSyncPayload.VoteMap> voteMaps = new HashMap<>();
    private final Set<String> bagMaps = new HashSet<>();
    private final Set<String> policeMaps = new HashSet<>();
    private final Set<String> underwaterMaps = new HashSet<>();
    private final Set<String> airMaps = new HashSet<>();
    private final Set<String> trapMaps = new HashSet<>();
    private final Set<String> horseMaps = new HashSet<>();

    private final int[] chapterMatchCounts = new int[TABS.size()];
    private final List<DetailNode> detailNodes = new ArrayList<>();

    private final ScrollController listScroll = new ScrollController();
    private final ScrollController detailScroll = new ScrollController();

    private @Nullable AtlasLayout layout;
    private @Nullable EditBox search;
    private String searchQuery = "";
    private boolean searchNoMatch = false;
    private boolean hasReceivedSync = false;
    private boolean initialSyncRequested = false;

    private Tab currentTab = Tab.MAP_PROPERTIES;
    private int selectedCategoryIndex = 0;
    private @Nullable Entry selected;

    private int listContentHeight = 0;
    private int detailContentHeight = 0;
    private @Nullable ProfileDigest activeMapProfileDigest;

    private float[] cardHoverT = new float[0];
    private final float[] tabHoverT = new float[TABS.size()];
    private @Nullable ItemStack hoveredTooltipStack = null;
    private @Nullable String currentPreviewMapId = null;
    private @Nullable ResourceLocation currentPreviewTex = null;
    private long previewLoadedAtMs = -1L;
    private long openedAtMs = -1L;
    private long lastFrameMs = -1L;
    private boolean suppressHoverForShowcase = false;

    private static @Nullable ItemStack cachedMapIcon;
    private static @Nullable ItemStack cachedSceneIcon;
    private static @Nullable ItemStack cachedQuestIcon;
    private static @Nullable ItemStack cachedMechIcon;

    public MapIntroduceScreen(@Nullable Screen parent) {
        super(Component.translatable("map_intro.title"));
        this.parent = parent;
    }

    // ==================== 5. 网络载荷与外部公开状态控制 ====================

    public boolean hasSyncedMapData() {
        return hasReceivedSync;
    }

    public int getMapCount() {
        return maps.size();
    }

    public void setSuppressHoverForShowcase(boolean suppress) {
        this.suppressHoverForShowcase = suppress;
    }

    /** 供实机自测重置为未收到服务端配置包的初始等待状态。 */
    public void resetToUnsyncedLoadingState() {
        this.hasReceivedSync = false;
        this.maps.clear();
        this.voteMaps.clear();
        this.bagMaps.clear();
        this.policeMaps.clear();
        this.underwaterMaps.clear();
        this.airMaps.clear();
        this.trapMaps.clear();
        this.horseMaps.clear();
        this.selected = null;
        this.selectedCategoryIndex = 0;
        this.currentTab = Tab.MAP_PROPERTIES;
        this.listScroll.reset();
        this.detailScroll.reset();
        rebuildEntries();
        rebuildDetail(false);
    }

    /** 当地图档案（自定义名称/标签/简介/预览图）在界面打开期间异步到达时实时刷新。 */
    public void refreshProfiles() {
        String prevSelectedId = selected != null ? selected.id : null;
        for (int i = 0; i < maps.size(); i++) {
            MapEntry old = maps.get(i);
            maps.set(i, new MapEntry(old.id, old.json, old.voteMap));
        }
        maps.sort(Comparator.comparing(m -> m.name.getString()));
        rebuildEntries();
        if (prevSelectedId != null) {
            for (Entry e : entries) {
                if (e.id.equals(prevSelectedId)) {
                    selected = e;
                    break;
                }
            }
        }
        if (selected == null && !entries.isEmpty()) {
            selected = entries.get(0);
        }
        rebuildDetail(true);
    }

    public void selectTab(int tabIndex) {
        int clamped = Mth.clamp(tabIndex, 0, TABS.size() - 1);
        if (selectedCategoryIndex != clamped) {
            selectedCategoryIndex = clamped;
            currentTab = TABS.get(clamped).tab;
            selected = null;
            listScroll.reset();
            detailScroll.reset();
            rebuildEntries();
            if (!entries.isEmpty()) {
                selected = entries.get(0);
            }
            rebuildDetail(false);
        }
    }

    public boolean selectEntryById(@NotNull String targetId) {
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.id.equals(targetId) || e.id.endsWith(":" + targetId)) {
                selected = e;
                scrollEntryIntoView(i);
                rebuildDetail(false);
                return true;
            }
        }
        return false;
    }

    public static final net.fabricmc.fabric.api.event.Event<IntroUpdated> UPDATED =
            net.fabricmc.fabric.api.event.EventFactory.createArrayBacked(IntroUpdated.class,
                    listeners -> payload -> { for (var listener : listeners) listener.updated(payload); });
    private static java.util.function.UnaryOperator<MapIntroSyncPayload> filter = java.util.function.UnaryOperator.identity();
    private static java.util.function.Consumer<MapIntroduceScreen> beforeInit = screen -> {};
    public static void installCache(java.util.function.UnaryOperator<MapIntroSyncPayload> sanitize,
                                    java.util.function.Consumer<MapIntroduceScreen> initialize) {
        filter = sanitize;
        beforeInit = initialize;
    }
    public interface IntroUpdated { void updated(MapIntroSyncPayload payload); }
    public void updateFromPacket(MapIntroSyncPayload payload) {
        payload = filter.apply(payload);
        UPDATED.invoker().updated(payload);
        if (payload == null) {
            return;
        }
        hasReceivedSync = true;
        String prevSelectedId = selected != null ? selected.id : null;

        maps.clear();
        voteMaps.clear();
        bagMaps.clear();
        policeMaps.clear();
        underwaterMaps.clear();
        airMaps.clear();
        trapMaps.clear();
        horseMaps.clear();

        if (payload.bagMaps() != null) bagMaps.addAll(payload.bagMaps());
        if (payload.policeMaps() != null) policeMaps.addAll(payload.policeMaps());
        if (payload.underwaterMaps() != null) underwaterMaps.addAll(payload.underwaterMaps());
        if (payload.airMaps() != null) airMaps.addAll(payload.airMaps());
        if (payload.trapMaps() != null) trapMaps.addAll(payload.trapMaps());
        if (payload.horseMaps() != null) horseMaps.addAll(payload.horseMaps());

        if (payload.voteMaps() != null) {
            for (MapIntroSyncPayload.VoteMap map : payload.voteMaps()) {
                if (map != null && map.id() != null && !map.id().isBlank()) {
                    voteMaps.put(map.id(), map);
                }
            }
        }
        if (payload.maps() != null) {
            for (MapIntroSyncPayload.MapJson map : payload.maps()) {
                if (map == null || map.id() == null || map.id().isBlank()) {
                    continue;
                }
                try {
                    JsonObject root = JsonParser.parseString(map.json()).getAsJsonObject();
                    maps.add(new MapEntry(map.id(), root, voteMaps.get(map.id())));
                } catch (Exception ignored) {
                    maps.add(new MapEntry(map.id(), new JsonObject(), voteMaps.get(map.id())));
                }
            }
        }
        maps.sort(Comparator.comparing(m -> m.name.getString()));
        rebuildEntries();
        if (prevSelectedId != null) {
            for (Entry e : entries) {
                if (e.id.equals(prevSelectedId)) {
                    selected = e;
                    break;
                }
            }
        }
        if (selected == null && !entries.isEmpty()) {
            selected = entries.get(0);
        }
        rebuildDetail(false);
    }

    // ==================== 6. Screen 生命周期 ====================

    @Override
    protected void init() {
        beforeInit.accept(this);
        super.init();
        if (openedAtMs < 0L) {
            openedAtMs = Util.getMillis();
        }
        clearWidgets();
        layout = solveAtlasLayout(width, height);

        search = SleeperModalChrome.createSearchEditBox(
                font, layout.searchEditBox(), Component.translatable("map_intro.search"));
        search.setMaxLength(64);
        if (!searchQuery.isEmpty()) {
            search.setValue(searchQuery);
        }
        search.setResponder(this::onSearchTextChanged);
        addWidget(search);

        if (!initialSyncRequested) {
            initialSyncRequested = true;
            requestSyncFallbackIfNeeded();
        }

        rebuildEntries();
        if (selected == null && !entries.isEmpty()) {
            selected = entries.get(0);
        }
        rebuildDetail(true);
    }

    private void requestSyncFallbackIfNeeded() {
        Runnable requester = syncRequester;
        if (requester != null) {
            try {
                requester.run();
            } catch (Throwable ignored) {
            }
            return;
        }
        try {
            if (ClientPlayNetworking.canSend(MapIntroRequestPayload.ID)) {
                ClientPlayNetworking.send(new MapIntroRequestPayload());
            }
        } catch (Throwable ignored) {
        }
    }

    private void onSearchTextChanged(String text) {
        this.searchQuery = text == null ? "" : text;
        this.listScroll.reset();
        rebuildEntries();
        if (selected != null && entries.stream().noneMatch(e -> e.sameTarget(selected))) {
            selected = entries.isEmpty() ? null : entries.get(0);
        }
        if (selected == null && !entries.isEmpty()) {
            selected = entries.get(0);
        }
        rebuildDetail(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // 彻底禁用 Minecraft 1.21 原生全屏高斯模糊与菜单背景叠层
    }

    // ==================== 7. 目录构建与拼音/标签搜索 ====================

    private void rebuildEntries() {
        entries.clear();
        String q = searchQuery == null ? "" : searchQuery.trim();

        List<Item> sceneItems = sceneBlockItems();
        List<Item> questItems = questBlockItems();

        int mapHits = 0;
        for (MapEntry map : maps) {
            MapProfileData profile = resolveProfile(map.id);
            String tagsJoined = profile.tags().isEmpty() ? "" : String.join(" ", profile.tags());
            if (matchesQuery(q, map.id, map.name.getString(), tagsJoined)) {
                mapHits++;
                if (currentTab == Tab.MAP_PROPERTIES) {
                    entries.add(Entry.map(map, map.name));
                }
            }
        }

        int sceneHits = 0;
        for (Item item : sceneItems) {
            Component name = item.getDescription();
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (matchesQuery(q, id, name.getString(), "")) {
                sceneHits++;
                if (currentTab == Tab.SCENE_BLOCKS) {
                    entries.add(Entry.item(item, name));
                }
            }
        }

        int questHits = 0;
        for (Item item : questItems) {
            Component name = item.getDescription();
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (matchesQuery(q, id, name.getString(), "")) {
                questHits++;
                if (currentTab == Tab.QUEST_BLOCKS) {
                    entries.add(Entry.item(item, name));
                }
            }
        }

        int mechHits = 0;
        for (int i = 0; i < MECHANIC_IDS.length; i++) {
            String id = MECHANIC_IDS[i];
            Component name = Component.translatable("map_intro.mechanic." + id + ".title");
            if (matchesQuery(q, id, name.getString(), "")) {
                mechHits++;
                if (currentTab == Tab.MECHANICS) {
                    entries.add(Entry.mechanic(id, name, i + 1));
                }
            }
        }

        chapterMatchCounts[0] = mapHits;
        chapterMatchCounts[1] = sceneHits;
        chapterMatchCounts[2] = questHits;
        chapterMatchCounts[3] = mechHits;

        boolean chapterHasBaseData = switch (currentTab) {
            case MAP_PROPERTIES -> !maps.isEmpty();
            case SCENE_BLOCKS -> !sceneItems.isEmpty();
            case QUEST_BLOCKS -> !questItems.isEmpty();
            case MECHANICS -> true;
        };
        searchNoMatch = !q.isEmpty() && chapterHasBaseData && entries.isEmpty();

        if (selected != null) {
            Entry rebound = null;
            for (Entry candidate : entries) {
                if (candidate.sameTarget(selected)) {
                    rebound = candidate;
                    break;
                }
            }
            selected = rebound != null ? rebound : (entries.isEmpty() ? null : entries.get(0));
        }

        if (cardHoverT.length != entries.size()) {
            cardHoverT = new float[entries.size()];
        }
        updateListScrollBounds();
    }

    private static boolean matchesQuery(String query, String id, String name, String extra) {
        if (query == null || query.isBlank()) {
            return true;
        }
        return PinYinUtils.matches(query, name, id, extra);
    }

    private void updateListScrollBounds() {
        AtlasLayout l = this.layout;
        int cardH = l != null ? l.cardHeight() : 38;
        int viewportH = l != null ? l.leftViewport().h() : 160;
        listContentHeight = entries.isEmpty() ? 0 : (entries.size() * (cardH + CARD_GAP) - CARD_GAP);
        listScroll.clampToMax(Math.max(0, listContentHeight - viewportH));
    }

    private void scrollEntryIntoView(int index) {
        AtlasLayout l = this.layout;
        if (l == null || index < 0 || index >= entries.size()) {
            return;
        }
        int pitch = l.cardHeight() + CARD_GAP;
        float top = index * pitch;
        float bottom = top + l.cardHeight();
        float maxScroll = Math.max(0, listContentHeight - l.leftViewport().h());
        listScroll.ensureVisible(top, bottom, l.leftViewport().h(), maxScroll);
    }

    // ==================== 8. 右栏异构结构化详情排版构建 ====================

    private record ProfileDigest(
            @Nullable String customName,
            @Nullable String description,
            List<String> tags,
            int minPlayers,
            int maxPlayers,
            @Nullable ResourceLocation previewTex,
            boolean previewPending
    ) {
        static ProfileDigest of(MapProfileData d) {
            return new ProfileDigest(
                    d.customDisplayName(),
                    d.description(),
                    List.copyOf(d.tags()),
                    d.minPlayers(),
                    d.maxPlayers(),
                    d.preview() != null ? d.preview().texture() : null,
                    d.previewPending()
            );
        }
    }

    private void rebuildDetail(boolean preserveScroll) {
        detailNodes.clear();
        activeMapProfileDigest = null;
        if (!preserveScroll) {
            detailScroll.reset();
        }
        AtlasLayout l = this.layout;
        if (l == null || font == null) {
            detailContentHeight = 0;
            return;
        }
        if (selected == null) {
            // 统一交由右栏空态/加载态罗盘铭牌单点渲染，绝不向滚动流塞重复文本
            detailContentHeight = 0;
            detailScroll.reset();
            return;
        }

        int contentW = Math.max(120, l.rightViewport().w());
        if (selected.map != null) {
            MapProfileData profile = resolveProfile(selected.map.id);
            activeMapProfileDigest = ProfileDigest.of(profile);
            buildMapDossierNodes(selected.map, profile, contentW, l.rightViewport().h(), l.compact());
        } else if (selected.item != null) {
            buildBlockSpecimenNodes(selected.item, contentW, l.compact());
        } else {
            buildMechanicManualNodes(selected.id, selected.chapterNumber, contentW, l.compact());
        }

        int yCursor = 0;
        for (int i = 0; i < detailNodes.size(); i++) {
            DetailNode node = detailNodes.get(i);
            yCursor += node.height();
            if (i + 1 < detailNodes.size()) {
                yCursor += node.gapAfter();
            }
        }
        detailContentHeight = yCursor;
        detailScroll.clampToMax(Math.max(0, detailContentHeight - l.rightViewport().h()));
    }

    private void buildMapDossierNodes(MapEntry map, MapProfileData profile, int contentW, int viewportH, boolean compact) {
        // 1) 顶部地图风景明信片黄铜相框（或无预览图时的深蓝黄铜航线横幅铭牌）
        List<String> cleanTags = new ArrayList<>();
        for (String tag : profile.tags()) {
            if (tag != null && !tag.isBlank()) {
                cleanTags.add(StringUtil.stripColor(tag.trim()));
            }
        }
        String voteBadge = map.voteMap != null
                ? Component.translatable(map.voteMap.canSelect() ? "map_intro.badge.vote_on" : "map_intro.badge.vote_off").getString()
                : null;
        boolean voteActive = map.voteMap != null && map.voteMap.canSelect();

        if (profile.preview() != null || profile.previewPending()) {
            ResourceLocation nextTex = profile.preview() != null ? profile.preview().texture() : null;
            if (!Objects.equals(map.id, currentPreviewMapId)) {
                currentPreviewMapId = map.id;
                currentPreviewTex = nextTex;
                previewLoadedAtMs = nextTex != null ? (previewLoadedAtMs < 0L ? openedAtMs : Util.getMillis()) : -1L;
            } else if (nextTex != null && !Objects.equals(nextTex, currentPreviewTex)) {
                currentPreviewTex = nextTex;
                previewLoadedAtMs = Util.getMillis();
            }
            int tagRows = measureCapsuleRows(font, cleanTags, Math.max(80, contentW - 22));
            int minHeroH = (compact ? 68 : 96) + (tagRows >= 2 ? 12 : 0);
            int heroH = Mth.clamp(Math.round(Math.min(contentW * 0.36f, viewportH * 0.56f)),
                    minHeroH, 142);
            detailNodes.add(new MapHeroPostcardNode(
                    map.name.getString(), map.id, voteBadge, voteActive, cleanTags,
                    profile.preview(), previewLoadedAtMs, heroH, compact ? 6 : 8));
        } else {
            currentPreviewMapId = map.id;
            currentPreviewTex = null;
            previewLoadedAtMs = -1L;
            int tagRows = measureCapsuleRows(font, cleanTags, Math.max(80, contentW - 52));
            int bannerH = (compact ? 42 : 46) + (tagRows > 0 ? (tagRows * 14 + 3) : 0);
            detailNodes.add(new MapBannerPlaqueNode(
                    map.name.getString(), map.id, voteBadge, voteActive, cleanTags, bannerH, compact ? 6 : 8));
        }

        // 2) 核心规则速览铭牌阵（2~3 列紧凑勘察参数徽签卡）
        ResolvedMapSpecs specs = extractMapSpecs(map, profile);
        detailNodes.add(new SectionHeaderNode(
                Component.translatable("map_intro.section.spec_overview").getString(), COLOR_MAP_ROUTE, 4));
        int cols = (!compact && contentW >= 305) ? 3 : 2;
        detailNodes.add(new SpecChipsGridNode(specs.chips(), cols, compact ? 25 : 27, compact ? 6 : 8));

        // 3) 地图简介（来自 ClientMapIntroCache 档案）
        String desc = profile.description();
        if (desc != null && !desc.isBlank()) {
            detailNodes.add(new SectionHeaderNode(
                    Component.translatable("map_intro.section.brief").getString(), COLOR_MAP_ROUTE, 4));
            List<FormattedCharSequence> lines = splitParagraphs(font, desc, contentW - 18, SleeperModalChrome.TEXT_CHAMPAGNE);
            if (!lines.isEmpty()) {
                detailNodes.add(new CalloutParagraphCardNode(lines, COLOR_MAP_ROUTE, compact ? 11 : 12, compact ? 6 : 8));
            }
        }

        // 4) 特定地图刷新的专属职业机制
        detailNodes.add(new SectionHeaderNode(
                Component.translatable("map_intro.section.special_roles").getString(), COLOR_MECHANICS, 4));
        List<Component> specialLines = MapSpecialRoleLines.build(
                map.id, bagMaps, policeMaps, underwaterMaps, airMaps, trapMaps, horseMaps, map.json);
        if (specialLines.isEmpty()) {
            List<FormattedCharSequence> emptyLine = font.split(
                    Component.translatable("map_intro.special.none").withStyle(s -> s.withColor(SleeperModalChrome.TEXT_MUTED)),
                    contentW - 18);
            detailNodes.add(new BulletCardNode(List.of(new BulletParagraph(emptyLine, SleeperModalChrome.BRASS_DIM)),
                    compact ? 11 : 12, compact ? 6 : 8));
        } else {
            List<BulletParagraph> bullets = new ArrayList<>();
            for (Component sp : specialLines) {
                String clean = TrainHudChrome.cleanPlainText(sp);
                List<FormattedCharSequence> wrapped = font.split(
                        Component.literal(clean).withStyle(s -> s.withColor(SleeperModalChrome.TEXT_CHAMPAGNE)),
                        Math.max(60, contentW - 24));
                bullets.add(new BulletParagraph(wrapped, COLOR_MECHANICS));
            }
            detailNodes.add(new BulletCardNode(bullets, compact ? 11 : 12, compact ? 6 : 8));
        }

        // 5) 任务与职业编成（启用场景任务 / 禁用常规任务 / 禁用职业）
        if (!specs.sceneTasks().isEmpty() || !specs.disabledTasks().isEmpty() || !specs.disabledRoles().isEmpty()) {
            detailNodes.add(new SectionHeaderNode(
                    Component.translatable("map_intro.section.rules_filter").getString(), SleeperModalChrome.BRASS, 4));
            List<RuleGroupRow> groups = new ArrayList<>();
            if (!specs.sceneTasks().isEmpty()) {
                groups.add(new RuleGroupRow(
                        Component.translatable("map_intro.rule.scene_tasks").getString(),
                        specs.sceneTasks(), SPEC_POSITIVE, font, contentW));
            }
            if (!specs.disabledTasks().isEmpty()) {
                groups.add(new RuleGroupRow(
                        Component.translatable("map_intro.rule.disabled_tasks").getString(),
                        specs.disabledTasks(), SPEC_RESTRICTED, font, contentW));
            }
            if (!specs.disabledRoles().isEmpty()) {
                groups.add(new RuleGroupRow(
                        Component.translatable("map_intro.rule.disabled_roles").getString(),
                        specs.disabledRoles(), SPEC_RESTRICTED, font, contentW));
            }
            detailNodes.add(new RuleGroupsCardNode(groups, compact ? 6 : 8));
        }

        // 6) 开局配发物品（ItemStack 胶囊）与全局环境药水效果
        if (!specs.initialItems().isEmpty() || !specs.effects().isEmpty()) {
            detailNodes.add(new SectionHeaderNode(
                    Component.translatable("map_intro.section.loadout_effects").getString(), COLOR_QUEST_BLOCK, 4));
            detailNodes.add(new LoadoutAndEffectsNode(
                    specs.initialItems(), specs.effects(), font, contentW, compact ? 4 : 6));
        }
    }

    private void buildBlockSpecimenNodes(Item item, int contentW, boolean compact) {
        boolean isQuest = currentTab == Tab.QUEST_BLOCKS;
        int accent = isQuest ? COLOR_QUEST_BLOCK : COLOR_SCENE_BLOCK;
        String categoryLabel = Component.translatable(
                isQuest ? "map_intro.badge.quest_facility" : "map_intro.badge.scene_facility").getString();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);

        // 顶部 36×36 深靛丝绒黄铜设施标本台
        detailNodes.add(new BlockSpecimenPedestalNode(
                new ItemStack(item),
                TrainHudChrome.cleanPlainText(item.getDescription()),
                id.toString(),
                categoryLabel,
                accent,
                compact ? 48 : 52,
                compact ? 6 : 8
        ));

        // 设施勘察说明正文
        detailNodes.add(new SectionHeaderNode(
                Component.translatable("map_intro.section.facility_notes").getString(), accent, 5));

        String descKey = "map_intro.block." + id.getNamespace() + "." + id.getPath() + ".desc";
        String desc = Language.getInstance().getOrDefault(descKey);
        if (!desc.equals(descKey) && !desc.isBlank()) {
            List<BulletParagraph> paragraphs = new ArrayList<>();
            for (String rawPart : desc.split("\\\\n|\\r?\\n")) {
                String part = rawPart.trim();
                if (part.isEmpty()) continue;
                List<FormattedCharSequence> wrapped = font.split(
                         formatKeyedManualParagraph(part, SleeperModalChrome.BRASS_HI, SleeperModalChrome.TEXT_CHAMPAGNE),
                        Math.max(60, contentW - 24));
                paragraphs.add(new BulletParagraph(wrapped, accent));
            }
            if (!paragraphs.isEmpty()) {
                detailNodes.add(new BulletCardNode(paragraphs, compact ? 12 : 14, 4));
                return;
            }
        }
        List<FormattedCharSequence> fallback = font.split(
                Component.translatable("map_intro.block.no_desc")
                        .withStyle(s -> s.withColor(SleeperModalChrome.TEXT_MUTED)),
                Math.max(60, contentW - 20));
        detailNodes.add(new CalloutParagraphCardNode(fallback, SleeperModalChrome.BRASS_DIM, 12, 4));
    }

    private void buildMechanicManualNodes(String id, int chapterNum, int contentW, boolean compact) {
        String titleText = TrainHudChrome.cleanPlainText(Component.translatable("map_intro.mechanic." + id + ".title"));
        String subText = Component.translatable("map_intro.mechanic.subtitle").getString();

        detailNodes.add(new MechanicChapterBannerNode(
                chapterNum, titleText, subText, id, compact ? 40 : 44, compact ? 6 : 8));

        String bodyKey = "map_intro.mechanic." + id + ".body";
        String body = Language.getInstance().getOrDefault(bodyKey);
        List<BulletParagraph> paragraphs = new ArrayList<>();
        if (!body.equals(bodyKey) && !body.isBlank()) {
            for (String rawPart : body.split("\\\\n|\\r?\\n")) {
                String part = rawPart.trim();
                if (part.isEmpty()) continue;
                Component styled = formatKeyedManualParagraph(part, SleeperModalChrome.BRASS_HI, SleeperModalChrome.TEXT_CHAMPAGNE);
                List<FormattedCharSequence> wrapped = font.split(styled, Math.max(60, contentW - 24));
                paragraphs.add(new BulletParagraph(wrapped, COLOR_MECHANICS));
            }
        }
        if (!paragraphs.isEmpty()) {
            detailNodes.add(new BulletCardNode(paragraphs, compact ? 12 : 13, 4));
        }
    }

    /** 将形如 {@code 保暖值：当玩家...} 的规则段落自动高亮前导术语为亮黄铜金。 */
    private static Component formatKeyedManualParagraph(String text, int keyColor, int bodyColor) {
        int colonIdx = text.indexOf('：');
        if (colonIdx < 0 || colonIdx > 16) {
            int asciiColon = text.indexOf(':');
            if (asciiColon > 0 && asciiColon <= 16) {
                colonIdx = asciiColon;
            }
        }
        if (colonIdx > 0 && colonIdx <= 16 && colonIdx + 1 < text.length()) {
            String head = text.substring(0, colonIdx + 1);
            String tail = text.substring(colonIdx + 1);
            return Component.literal(head).withStyle(Style.EMPTY.withColor(keyColor).withBold(true))
                    .append(Component.literal(tail).withStyle(Style.EMPTY.withColor(bodyColor).withBold(false)));
        }
        return Component.literal(text).withStyle(Style.EMPTY.withColor(bodyColor));
    }

    private static List<FormattedCharSequence> splitParagraphs(Font font, String text, int wrapW, int color) {
        List<FormattedCharSequence> result = new ArrayList<>();
        int safeW = Math.max(60, wrapW);
        for (String rawLine : text.split("\\\\n|\\r?\\n")) {
            String trimmed = StringUtil.stripColor(rawLine).trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            result.addAll(font.split(Component.literal(trimmed).withStyle(Style.EMPTY.withColor(color)), safeW));
        }
        return result;
    }

    // ==================== 9. 主渲染管线 ====================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (layout == null) {
            layout = solveAtlasLayout(width, height);
        }
        AtlasLayout l = layout;
        int effMx = suppressHoverForShowcase ? -10000 : mouseX;
        int effMy = suppressHoverForShowcase ? -10000 : mouseY;

        // 若当前选中地图的异步预览 PNG 在渲染线程刚刚完成解码，立即无感重算高度
        if (selected != null && selected.map != null) {
            ProfileDigest liveDigest = ProfileDigest.of(resolveProfile(selected.map.id));
            if (!Objects.equals(liveDigest, activeMapProfileDigest)) {
                rebuildDetail(true);
            }
        }

        long now = Util.getMillis();
        float dt = lastFrameMs < 0L ? 0.0f : Mth.clamp((now - lastFrameMs) / 1000.0f, 0.0f, 0.1f);
        lastFrameMs = now;

        boolean lowMotion = SleeperModalChrome.isLowMotion();
        float maxListScroll = Math.max(0, listContentHeight - l.leftViewport().h());
        float maxDetailScroll = Math.max(0, detailContentHeight - l.rightViewport().h());
        listScroll.update(now, maxListScroll, lowMotion, 0.0f);
        detailScroll.update(now, maxDetailScroll, lowMotion, 0.0f);

        // 1) 35% 纯黑轻度中性压暗遮罩（0x59000000，无原生高斯模糊）
        drawNeutralBackdrop(g, width, height, openedAtMs, lowMotion);

        // 2) 深午夜蓝 45° 切角主匣 + 双层拉丝黄铜细线 + 四角铆钉 + 顶栏「--+||◆ 航线图鉴 · ROUTE ATLAS ◆||+--」
        drawAtlasCasket(g, l, effMx, effMy);

        // 3) 顶栏下方全宽四章节导航带（零截断）
        renderChapterRibbon(g, l, effMx, effMy, dt, lowMotion);

        // 4) 左栏：内凹深靛目录托盘 + 自绘无黑框搜索槽 + 切角条目卡
        SleeperModalChrome.drawRecessedTray(g, l.leftTray());
        SleeperModalChrome.drawSearchWell(g, font, l.searchWell(), l.searchClearHit(),
                search, searchNoMatch, effMx, effMy);
        if (search != null) {
            search.render(g, effMx, effMy, delta);
        }
        renderLeftDirectory(g, l, effMx, effMy, dt, lowMotion, maxListScroll);

        // 5) 右栏：异构结构化详情视口（或唯一罗盘空态/加载态卡）
        hoveredTooltipStack = null;
        SleeperModalChrome.drawRecessedTray(g, l.rightTray());
        renderRightDossier(g, l, effMx, effMy, now, lowMotion, maxDetailScroll);

        // 6) 底部内置状态栏（零快捷栏叠压）
        renderIntegratedFooter(g, l, effMx, effMy);

        // 7) 标本/初始配装悬停原生物品提示卡（展示截图自测模式下自动抑制）
        if (!suppressHoverForShowcase && hoveredTooltipStack != null && !hoveredTooltipStack.isEmpty()) {
            g.renderTooltip(font, hoveredTooltipStack, mouseX, mouseY);
        }
    }

    private static void drawNeutralBackdrop(GuiGraphics g, int screenW, int screenH, long openedAtMs, boolean lowMotion) {
        float fade = 1.0f;
        if (!SleeperModalChrome.isMotionDisabled() && openedAtMs > 0L) {
            float t = Mth.clamp((Util.getMillis() - openedAtMs) / 115.0f, 0.0f, 1.0f);
            float inv = 1.0f - t;
            fade = 1.0f - inv * inv * inv;
        }
        int alpha = Math.round(((SleeperModalChrome.BACKDROP_DIM >>> 24) & 0xFF) * fade);
        if (alpha > 0) {
            g.fill(0, 0, screenW, screenH, (alpha << 24));
        }
    }

    private void drawAtlasCasket(GuiGraphics g, AtlasLayout l, int mouseX, int mouseY) {
        Rect modal = l.modal();
        Rect header = l.header();
        Rect closeBtn = l.closeBtn();
        float x = modal.x();
        float y = modal.y();
        float w = modal.w();
        float h = modal.h();
        float c = SleeperModalChrome.MAIN_CHAMFER;
        float hh = header.h();

        AtlasBatch geo = AtlasBatch.begin(g);
        // 柔和底缘投影
        for (int i = 4; i >= 1; i--) {
            float sp = i * 2.0f;
            int sa = Math.round(32.0f * (5 - i) / 4.0f);
            geo.chamferOctagonV(x - sp * 0.45f, y + sp * 0.6f + 1.0f, w + sp * 0.9f, h + sp * 0.55f,
                    c + sp * 0.35f, (sa << 24), (sa << 24));
        }

        // 主底板：高不透明度深午夜蓝 / 萨菲尔墨蓝主匣 (0xF4121C32 -> 0xF8090F1D)
        geo.chamferOctagonV(x, y, w, h, c, SleeperModalChrome.LEATHER_TOP, SleeperModalChrome.LEATHER_BOTTOM);

        // 顶栏深曜黑铭牌横梁
        geo.topCrownOctagonV(x + 1.0f, y + 1.0f, w - 2.0f, hh - 1.0f, Math.max(1.0f, c - 0.8f),
                SleeperModalChrome.HEADER_BG, 0xFF0A1020);
        geo.rectV(x + 2.0f, y + hh, x + w - 2.0f, y + hh + 12.0f, SleeperModalChrome.LEATHER_SHEEN, 0x00121C32);

        // 顶栏底沿双层拉丝黄铜分割线与中心菱形铆钉
        float hy = y + hh;
        geo.rect(x + 3.0f, hy - 0.5f, x + w - 3.0f, hy + 0.5f, 0xBBD0A658);
        geo.rect(x + 3.0f, hy + 0.5f, x + w - 3.0f, hy + 1.4f, 0x66000000);
        geo.rect(x + 6.0f, hy + 1.4f, x + w - 6.0f, hy + 2.0f, 0x558A6A35);
        float cx = x + w * 0.5f;
        geo.diamond(cx, hy + 0.4f, 2.5f, 2.5f, SleeperModalChrome.BRASS_HI);

        // 45° 八角切角双层拉丝黄铜外框
        geo.chamferOutline(x, y, w, h, c, 1.15f,
                SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);
        geo.chamferOutline(x + 2.5f, y + 2.5f, w - 5.0f, h - 5.0f, Math.max(1.5f, c - 1.5f), 0.7f,
                SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER);

        // 四角拉丝黄铜铆钉与阶梯角花
        drawCornerRivetFlourish(geo, x + 5.5f, y + 5.5f, 1.0f, 1.0f);
        drawCornerRivetFlourish(geo, x + w - 5.5f, y + 5.5f, -1.0f, 1.0f);
        drawCornerRivetFlourish(geo, x + 5.5f, y + h - 5.5f, 1.0f, -1.0f);
        drawCornerRivetFlourish(geo, x + w - 5.5f, y + h - 5.5f, -1.0f, -1.0f);

        // 顶栏铭文两侧「--+||◆ ... ◆||+--」程序化拉丝黄铜纹章翼
        String crestCore = Component.translatable("map_intro.header_crest").getString();
        int crestW = font.width(crestCore);
        float cy = y + hh * 0.5f;
        float wingStart = crestW * 0.5f + 8.0f;
        float maxWing = Math.max(0.0f, (w * 0.5f - closeBtn.w() - 16.0f) - wingStart);
        if (maxWing >= 16.0f) {
            drawRouteCrestWings(geo, cx, cy, wingStart, Math.min(54.0f, maxWing));
        }

        // 右上关闭/返回切角微钮
        boolean closeHov = closeBtn.contains(mouseX, mouseY);
        int cbBg = closeHov ? 0xCC293B62 : 0x880B1222;
        int cbBdr = closeHov ? SleeperModalChrome.BRASS_HI : 0x888A6A35;
        geo.chamferOctagonV(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.2f, cbBg, cbBg);
        geo.chamferOutline(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.2f, 0.85f, cbBdr, cbBdr, cbBdr);
        geo.end();

        // 顶栏核心香槟金标题
        g.drawString(font, crestCore, Math.round(cx - crestW * 0.5f),
                modal.y() + (header.h() - 8) / 2, SleeperModalChrome.TEXT_CHAMPAGNE, true);

        String glyph = parent != null ? "\u21A9" : "\u00D7";
        g.drawString(font, glyph,
                closeBtn.x() + (closeBtn.w() - font.width(glyph)) / 2,
                closeBtn.y() + (closeBtn.h() - 8) / 2,
                closeHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY, false);
    }

    private static void drawCornerRivetFlourish(AtlasBatch geo, float ox, float oy, float dx, float dy) {
        geo.line(ox, oy + dy * 3.0f, ox, oy + dy * 10.0f, 0.8f, 0x88A88344);
        geo.line(ox + dx * 3.0f, oy, ox + dx * 10.0f, oy, 0.8f, 0x88A88344);
        geo.line(ox + dx * 2.2f, oy + dy * 4.4f, ox + dx * 2.2f, oy + dy * 7.8f, 0.65f, SleeperModalChrome.BRASS_INNER);
        geo.line(ox + dx * 4.4f, oy + dy * 2.2f, ox + dx * 7.8f, oy + dy * 2.2f, 0.65f, SleeperModalChrome.BRASS_INNER);
        // 四角黄铜铆钉（外暗环 + 内亮金芯）
        geo.diamond(ox + dx * 2.3f, oy + dy * 2.3f, 2.0f, 2.0f, SleeperModalChrome.BRASS_DARK);
        geo.diamond(ox + dx * 2.3f, oy + dy * 2.3f, 1.35f, 1.35f, SleeperModalChrome.BRASS_HI);
    }

    /** 绘制顶栏 {@code --+||◆ 航线图鉴 · ROUTE ATLAS ◆||+--} 精密拉丝黄铜纹章翼。 */
    private static void drawRouteCrestWings(AtlasBatch geo, float cx, float cy, float innerGap, float span) {
        for (int side = -1; side <= 1; side += 2) {
            float dX = cx + side * innerGap;
            // ◆ 双层嵌套黄铜宝石菱形
            geo.diamond(dX, cy, 3.1f, 3.1f, SleeperModalChrome.BRASS_DARK);
            geo.diamond(dX, cy, 2.4f, 2.4f, SleeperModalChrome.BRASS_HI);
            geo.diamond(dX, cy, 1.1f, 1.1f, 0xFFFFF6DF);
            // || 双竖拉丝铜杠
            float b1 = dX + side * 4.8f;
            float b2 = dX + side * 7.2f;
            geo.line(b1, cy - 3.4f, b1, cy + 3.4f, 0.95f, SleeperModalChrome.BRASS_HI);
            geo.line(b2, cy - 2.6f, b2, cy + 2.6f, 0.85f, SleeperModalChrome.BRASS);
            // + 十字星扣
            float pX = dX + side * 11.0f;
            geo.line(pX, cy - 2.3f, pX, cy + 2.3f, 0.85f, SleeperModalChrome.BRASS_HI);
            geo.diamond(pX, cy, 1.25f, 1.25f, SleeperModalChrome.BRASS_HI);
            // -- 渐隐拉丝长横线与伴行副线
            float lineStart = dX + side * 8.6f;
            float lineEnd = dX + side * span;
            geo.quad(lineStart, cy - 0.5f, 0xDDD0A658, lineEnd, cy - 0.5f, 0x00D0A658,
                    lineEnd, cy + 0.5f, 0x00D0A658, lineStart, cy + 0.5f, 0xDDD0A658);
            float subEnd = dX + side * Math.max(12.0f, span * 0.62f);
            geo.quad(dX + side * 13.0f, cy - 1.9f, 0x558A6A35, subEnd, cy - 1.9f, 0x008A6A35,
                    subEnd, cy - 1.3f, 0x008A6A35, dX + side * 13.0f, cy - 1.3f, 0x558A6A35);
            geo.quad(dX + side * 13.0f, cy + 1.3f, 0x558A6A35, subEnd, cy + 1.3f, 0x008A6A35,
                    subEnd, cy + 1.9f, 0x008A6A35, dX + side * 13.0f, cy + 1.9f, 0x558A6A35);
        }
    }

    // ==================== 10. 通栏四章节顶置导航带 ====================

    private void renderChapterRibbon(
            GuiGraphics g,
            AtlasLayout l,
            int mouseX,
            int mouseY,
            float dt,
            boolean lowMotion
    ) {
        List<Rect> tabs = l.chapterTabs();
        boolean queryActive = searchQuery != null && !searchQuery.isBlank();

        AtlasBatch geo = AtlasBatch.begin(g);
        for (int i = 0; i < tabs.size(); i++) {
            Rect r = tabs.get(i);
            TabInfo info = TABS.get(i);
            boolean active = i == selectedCategoryIndex;
            boolean hov = !active && r.contains(mouseX, mouseY);
            float targetT = (active || hov) ? 1.0f : 0.0f;
            tabHoverT[i] = lowMotion
                    ? targetT
                    : Mth.lerp(1.0f - (float) Math.exp(-20.0f * dt), tabHoverT[i], targetT);
            float ht = tabHoverT[i];
            int jewel = info.color;

            int topBg;
            int botBg;
            int topBdr;
            int sideBdr;
            int botBdr;
            if (active) {
                topBg = TrainHudChrome.lerpColor(0xF418284C, jewel | 0xFF000000, 0.27f);
                botBg = TrainHudChrome.lerpColor(0xF80C152B, jewel | 0xFF000000, 0.15f);
                topBdr = SleeperModalChrome.BRASS_HI;
                sideBdr = SleeperModalChrome.BRASS;
                botBdr = SleeperModalChrome.BRASS_HI;
            } else {
                int idleTop = 0xB8091020;
                int hovTop = TrainHudChrome.lerpColor(0xE415223F, jewel | 0xFF000000, 0.15f);
                topBg = TrainHudChrome.lerpColor(idleTop, hovTop, ht);
                botBg = TrainHudChrome.lerpColor(0xCC060A15, 0xEC0C1427, ht);
                topBdr = TrainHudChrome.lerpColor(0x588A6A35, SleeperModalChrome.BRASS, ht);
                sideBdr = TrainHudChrome.lerpColor(0x488A6A35, 0xAA8A6A35, ht);
                botBdr = TrainHudChrome.lerpColor(0x408A6A35, SleeperModalChrome.BRASS_DIM, ht);
            }

            geo.chamferOctagonV(r.x(), r.y(), r.w(), r.h(), 3.0f, topBg, botBg);
            if (active) {
                // 选中态：上沿亮黄铜细高光 + 下沿章节低饱和宝石主题色指示条 + 底部中心小金隼锁扣
                geo.rect(r.x() + 4.0f, r.y() + 1.0f, r.right() - 4.0f, r.y() + 2.0f, 0x72F4D894);
                geo.rect(r.x() + 3.5f, r.bottom() - 2.6f, r.right() - 3.5f, r.bottom() - 1.0f, jewel | 0xFF000000);
                float tcx = r.x() + r.w() * 0.5f;
                geo.diamond(tcx, r.bottom() + 0.3f, 2.1f, 1.8f, SleeperModalChrome.BRASS_HI);
            } else {
                // 未选中态：下沿微弱宝石暗线呼应章节属性
                int barAlpha = Math.round(Mth.lerp(ht, 0x38, 0x92));
                geo.rect(r.x() + 3.5f, r.bottom() - 1.8f, r.right() - 3.5f, r.bottom() - 1.0f,
                        TrainHudChrome.withFixedAlpha(jewel, barAlpha));
            }
            geo.chamferOutline(r.x(), r.y(), r.w(), r.h(), 3.0f, active ? 1.08f : 0.8f, sideBdr, topBdr, botBdr);
        }
        geo.end();

        // 绘制复古小图标 + 100% 完整无截断中文名 + 条目数微标
        for (int i = 0; i < tabs.size(); i++) {
            Rect r = tabs.get(i);
            TabInfo info = TABS.get(i);
            boolean active = i == selectedCategoryIndex;
            boolean hov = !active && r.contains(mouseX, mouseY);
            int jewel = info.color;

            String label = Component.translatable(info.labelKey).getString();
            int count = chapterMatchCounts[i];
            String countStr = (info.tab == Tab.MAP_PROPERTIES && !hasReceivedSync && maps.isEmpty())
                    ? ".."
                    : String.valueOf(count);

            int labelW = font.width(label);
            int pillW = font.width(countStr) + 8;
            int iconSpan = 14;
            int gap1 = 4;
            int gap2 = 4;

            boolean showPill = (iconSpan + gap1 + labelW + gap2 + pillW + 8) <= r.w();
            boolean showIcon = (iconSpan + gap1 + labelW + 6) <= r.w();
            int contentW = (showIcon ? iconSpan + gap1 : 0) + labelW + (showPill ? gap2 + pillW : 0);
            int startX = r.x() + Math.max(3, (r.w() - contentW) / 2);
            int cursorX = startX;

            if (showIcon) {
                renderScaledItem(g, tabIconStack(info.tab), cursorX, r.y() + (r.h() - 13) / 2, 0.8125f);
                cursorX += iconSpan + gap1;
            }

            int textColor = active
                    ? SleeperModalChrome.TEXT_CHAMPAGNE
                    : (hov ? 0xFFEAE0C8 : SleeperModalChrome.TEXT_SECONDARY);
            g.drawString(font, label, cursorX, r.y() + (r.h() - 8) / 2, textColor, active);
            cursorX += labelW;

            if (showPill) {
                int px = cursorX + gap2;
                int py = r.y() + (r.h() - 11) / 2;
                int pillBg = active
                        ? TrainHudChrome.withFixedAlpha(jewel, 0x4A)
                        : 0x77050912;
                int pillBdr = active
                        ? TrainHudChrome.withFixedAlpha(jewel, 0xCC)
                        : 0x448A6A35;
                AtlasBatch pGeo = AtlasBatch.begin(g);
                pGeo.chamferOctagonV(px, py, pillW, 11, 2.0f, pillBg, pillBg);
                pGeo.chamferOutline(px, py, pillW, 11, 2.0f, 0.7f, pillBdr, pillBdr, pillBdr);
                pGeo.end();

                int countColor = (queryActive && count == 0)
                        ? SleeperModalChrome.TEXT_MUTED
                        : (active ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_SECONDARY);
                g.drawString(font, countStr, px + (pillW - font.width(countStr)) / 2, py + 2, countColor, false);
            }
        }
    }

    private static ItemStack tabIconStack(Tab tab) {
        return switch (tab) {
            case MAP_PROPERTIES -> {
                if (cachedMapIcon == null) cachedMapIcon = new ItemStack(Items.FILLED_MAP);
                yield cachedMapIcon;
            }
            case SCENE_BLOCKS -> {
                if (cachedSceneIcon == null) cachedSceneIcon = new ItemStack(TMMBlocks.TRIMMED_LANTERN.asItem());
                yield cachedSceneIcon;
            }
            case QUEST_BLOCKS -> {
                if (cachedQuestIcon == null) cachedQuestIcon = new ItemStack(Items.COMPASS);
                yield cachedQuestIcon;
            }
            case MECHANICS -> {
                if (cachedMechIcon == null) cachedMechIcon = new ItemStack(Items.WRITABLE_BOOK);
                yield cachedMechIcon;
            }
        };
    }

    // ==================== 11. 左栏：切角条目目录卡片 ====================

    private void renderLeftDirectory(
            GuiGraphics g,
            AtlasLayout l,
            int mouseX,
            int mouseY,
            float dt,
            boolean lowMotion,
            float maxListScroll
    ) {
        Rect vp = l.leftViewport();
        if (entries.isEmpty()) {
            Component msg = (currentTab == Tab.MAP_PROPERTIES && !hasReceivedSync && maps.isEmpty())
                    ? Component.translatable("map_intro.list.waiting")
                    : (searchNoMatch
                    ? Component.translatable("map_intro.empty.search")
                    : Component.translatable("map_intro.list.empty"));
            String shown = SleeperModalChrome.truncatePlain(font, msg.getString(), vp.w() - 6);
            g.drawString(font, shown, vp.x() + (vp.w() - font.width(shown)) / 2,
                    vp.y() + (vp.h() - 8) / 2, SleeperModalChrome.TEXT_MUTED, false);
            return;
        }

        int cardH = l.cardHeight();
        int pitch = cardH + CARD_GAP;
        float scrollY = listScroll.offset();

        g.enableScissor(vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            for (int i = 0; i < entries.size(); i++) {
                int cy = Math.round(vp.y() + i * pitch - scrollY);
                if (cy + cardH < vp.y() - 1 || cy > vp.bottom() + 1) {
                    continue;
                }
                Entry entry = entries.get(i);
                boolean active = selected != null && entry.sameTarget(selected);
                boolean hov = vp.contains(mouseX, mouseY)
                        && mouseX >= vp.x() && mouseX < vp.right()
                        && mouseY >= cy && mouseY < cy + cardH;
                if (i < cardHoverT.length) {
                    float target = (active || hov) ? 1.0f : 0.0f;
                    cardHoverT[i] = lowMotion
                            ? target
                            : Mth.lerp(1.0f - (float) Math.exp(-20.0f * dt), cardHoverT[i], target);
                }
                float ht = i < cardHoverT.length ? cardHoverT[i] : 0.0f;
                renderDirectoryCard(g, entry, vp.x(), cy, vp.w(), cardH, active, hov, ht);
            }
            g.flush();
        } finally {
            g.disableScissor();
        }

        // 无滚动溢出时自动隐藏轨道，仅在 maxListScroll > 0 时绘制 2.5px 拉丝黄铜细轨
        SleeperModalChrome.drawVerticalScrollChrome(
                g, vp, l.leftScrollRail(), scrollY, maxListScroll, listContentHeight, mouseX, mouseY);
    }

    private void renderDirectoryCard(
            GuiGraphics g,
            Entry entry,
            int x,
            int y,
            int w,
            int h,
            boolean active,
            boolean hovered,
            float hoverT
    ) {
        int jewel = getEntryColor(entry);
        int topBg = active
                ? TrainHudChrome.lerpColor(0xF41E3058, jewel | 0xFF000000, 0.20f)
                : TrainHudChrome.lerpColor(0xE8101A30, 0xF019294B, hoverT);
        int botBg = active
                ? TrainHudChrome.lerpColor(0xF8111D38, jewel | 0xFF000000, 0.10f)
                : TrainHudChrome.lerpColor(0xEE090F1E, 0xF4101A32, hoverT);
        int border = active
                ? SleeperModalChrome.BRASS_HI
                : TrainHudChrome.lerpColor(0x5A8A6A35, SleeperModalChrome.BRASS, hoverT);

        int badgeSize = 22;
        int badgeX = x + 7;
        int badgeY = y + (h - badgeSize) / 2;

        AtlasBatch geo = AtlasBatch.begin(g);
        geo.chamferOctagonV(x, y, w, h, 3.0f, topBg, botBg);
        // 左侧 3px 章节宝石主题色细条
        geo.leftSpine(x + 1.0f, y + 1.0f, 3.0f, h - 2.0f, 2.0f,
                jewel | 0xFF000000, TrainHudChrome.lerpColor(jewel | 0xFF000000, 0xFF000000, 0.30f));

        // 左侧 22×22 深靛暗框徽章底座
        int wellBg = active ? 0xDD070D1B : 0xCC050913;
        int wellBdr = active ? SleeperModalChrome.BRASS : TrainHudChrome.withFixedAlpha(jewel, 0x77);
        geo.chamferOctagonV(badgeX, badgeY, badgeSize, badgeSize, 2.0f, wellBg, wellBg);
        geo.chamferOutline(badgeX, badgeY, badgeSize, badgeSize, 2.0f, 0.75f, wellBdr, wellBdr, wellBdr);

        if (entry.map == null && entry.item == null) {
            // 地图机制：黄铜菱形书签微章底座
            float mcx = badgeX + badgeSize * 0.5f;
            float mcy = badgeY + badgeSize * 0.5f;
            geo.diamond(mcx, mcy, 8.2f, 8.2f, TrainHudChrome.withFixedAlpha(COLOR_MECHANICS, active ? 0x55 : 0x30));
        }

        // 选中态：右侧指向右栏的小金三角（▸ 矢量箭头）
        if (active) {
            float tx = x + w - 4.2f;
            float ty = y + h * 0.5f;
            geo.tri(tx - 3.6f, ty - 3.4f, SleeperModalChrome.BRASS_HI,
                    tx, ty, SleeperModalChrome.BRASS_HI,
                    tx - 3.6f, ty + 3.4f, SleeperModalChrome.BRASS);
        }

        geo.chamferOutline(x, y, w, h, 3.0f, active ? 1.05f : 0.8f, border, border, border);
        geo.end();

        // 绘制左侧徽章内容
        MapProfileData mapProfile = entry.map != null ? resolveProfile(entry.map.id) : MapProfileData.EMPTY;
        if (entry.map != null) {
            PreviewTexture preview = mapProfile.preview();
            if (preview != null) {
                drawTextureCover(g, preview.texture(), badgeX + 2, badgeY + 2,
                        badgeSize - 4, badgeSize - 4, preview.width(), preview.height(), 1.0f);
                AtlasBatch thumbRim = AtlasBatch.begin(g);
                thumbRim.rectOutline(badgeX + 2.0f, badgeY + 2.0f, badgeSize - 4.0f, badgeSize - 4.0f,
                        0.6f, active ? 0x99F4D894 : 0x558A6A35);
                thumbRim.end();
            } else {
                g.renderItem(tabIconStack(Tab.MAP_PROPERTIES), badgeX + 3, badgeY + 3);
            }
        } else if (entry.itemStack != null) {
            g.renderItem(entry.itemStack, badgeX + 3, badgeY + 3);
        } else {
            String numStr = String.format(Locale.ROOT, "%02d", Math.max(1, entry.chapterNumber));
            g.drawString(font, numStr, badgeX + (badgeSize - font.width(numStr)) / 2,
                    badgeY + (badgeSize - 8) / 2,
                    active ? SleeperModalChrome.BRASS_HI : COLOR_MECHANICS, false);
        }

        // 主标题 + 差异化简洁副标
        int textX = badgeX + badgeSize + 6;
        int rightReserve = active ? 10 : 5;
        int textMaxW = Math.max(28, x + w - textX - rightReserve);

        String titleStr = SleeperModalChrome.truncatePlain(font, TrainHudChrome.cleanPlainText(entry.name), textMaxW);
        String subStr = SleeperModalChrome.truncatePlain(font, buildCardSubtitle(entry, mapProfile, textMaxW), textMaxW);

        int titleY = y + (h - 19) / 2;
        int subY = titleY + 11;
        int titleColor = active
                ? SleeperModalChrome.BRASS_HI
                : (hovered ? SleeperModalChrome.TEXT_CHAMPAGNE : 0xFFE6DEC8);
        int subColor = active ? SleeperModalChrome.TEXT_SECONDARY : SleeperModalChrome.TEXT_MUTED;

        g.drawString(font, titleStr, textX, titleY, titleColor, active);
        g.drawString(font, subStr, textX, subY, subColor, false);
    }

    private String buildCardSubtitle(Entry entry, MapProfileData profile, int maxWidthPx) {
        if (entry.map != null) {
            String players = formatPlayersRange(entry.map.voteMap, profile);
            if (!profile.tags().isEmpty()) {
                String firstTag = StringUtil.stripColor(profile.tags().get(0)).trim();
                if (!firstTag.isEmpty()) {
                    return players + " · " + firstTag;
                }
            }
            return players + " · " + entry.map.id;
        }
        if (entry.item != null) {
            return formatRegistrySubtitle(font, entry.id, maxWidthPx);
        }
        return "CH." + String.format(Locale.ROOT, "%02d", Math.max(1, entry.chapterNumber)) + " · " + entry.id;
    }

    public static String formatRegistrySubtitle(Font font, String fullId, int maxWidthPx) {
        if (font != null && font.width(fullId) <= maxWidthPx) {
            return fullId;
        }
        return abbreviateRegistryId(fullId);
    }

    public static String abbreviateRegistryId(String fullId) {
        if (fullId == null) {
            return "";
        }
        int colon = fullId.indexOf(':');
        if (colon <= 0 || colon + 1 >= fullId.length()) {
            return fullId;
        }
        String ns = fullId.substring(0, colon);
        String path = fullId.substring(colon + 1);
        String shortNs = switch (ns) {
            case "trainmurdermystery" -> "tmm";
            case "starrailexpress" -> "sre";
            case "noellesroles" -> "nr";
            case "habitrain_core" -> "habi";
            case "minecraft" -> "mc";
            default -> ns;
        };
        return shortNs + ":" + path;
    }

    private int getEntryColor(Entry entry) {
        if (entry.map != null) {
            return COLOR_MAP_ROUTE;
        }
        if (entry.item != null) {
            return currentTab == Tab.QUEST_BLOCKS ? COLOR_QUEST_BLOCK : COLOR_SCENE_BLOCK;
        }
        return COLOR_MECHANICS;
    }

    // ==================== 12. 右栏：唯一罗盘空态 / 异构档案渲染 ====================

    private void renderRightDossier(
            GuiGraphics g,
            AtlasLayout l,
            int mouseX,
            int mouseY,
            long nowMs,
            boolean lowMotion,
            float maxDetailScroll
    ) {
        Rect vp = l.rightViewport();
        if (selected == null) {
            renderUnifiedEmptyOrLoadingCard(g, vp, mouseX, mouseY, nowMs, lowMotion);
            return;
        }

        float scrollY = detailScroll.offset();
        DetailRenderCtx renderCtx = new DetailRenderCtx(
                mouseX, mouseY, vp, nowMs, lowMotion, stack -> this.hoveredTooltipStack = stack);
        g.enableScissor(vp.x(), vp.y(), vp.right(), vp.bottom());
        try {
            int cursorY = Math.round(vp.y() - scrollY);
            for (int i = 0; i < detailNodes.size(); i++) {
                DetailNode node = detailNodes.get(i);
                int nh = node.height();
                if (cursorY + nh >= vp.y() - 2 && cursorY <= vp.bottom() + 2) {
                    node.render(g, font, vp.x(), cursorY, vp.w(), renderCtx);
                }
                cursorY += nh + node.gapAfter();
            }
            g.flush();
        } finally {
            g.disableScissor();
        }

        SleeperModalChrome.drawVerticalScrollChrome(
                g, vp, l.rightScrollRail(), scrollY, maxDetailScroll, detailContentHeight, mouseX, mouseY);
    }

    /**
     * 唯一空态/加载态渲染器（彻底根除旧版左上一行 + 中央一行双倍重复 {@code map_intro.loading}）。
     */
    private void renderUnifiedEmptyOrLoadingCard(
            GuiGraphics g,
            Rect vp,
            int mouseX,
            int mouseY,
            long nowMs,
            boolean lowMotion
    ) {
        boolean isWaitingSync = currentTab == Tab.MAP_PROPERTIES && !hasReceivedSync && maps.isEmpty();
        boolean isSearchEmpty = searchNoMatch;

        int cardW = Math.min(268, Math.max(150, vp.w() - 16));
        int cardH = isSearchEmpty ? 92 : 84;
        int cx = vp.x() + vp.w() / 2;
        int cy = vp.y() + vp.h() / 2;
        int x = cx - cardW / 2;
        int y = cy - cardH / 2;

        float compassCx = cx;
        float compassCy = y + 23.0f;
        float needleAngle = (!isWaitingSync || lowMotion)
                ? (Mth.PI * 0.22f)
                : (Mth.PI * 0.22f + Mth.sin(nowMs * 0.0024f) * 0.42f);
        float pulse = (!isWaitingSync || lowMotion)
                ? 1.0f
                : (0.78f + 0.22f * Mth.sin(nowMs * 0.0042f));

        AtlasBatch geo = AtlasBatch.begin(g);
        geo.chamferOctagonV(x, y, cardW, cardH, 4.0f, 0xE6111B33, 0xEE090F1E);
        geo.chamferOutline(x, y, cardW, cardH, 4.0f, 0.9f,
                0x888A6A35, SleeperModalChrome.BRASS, 0x668A6A35);
        geo.chamferOutline(x + 2.2f, y + 2.2f, cardW - 4.4f, cardH - 4.4f, 2.8f, 0.65f,
                SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER);

        // 复古列车航线罗盘徽标
        int ringCol = TrainHudChrome.withFixedAlpha(SleeperModalChrome.BRASS, Math.round(210 * pulse));
        geo.ring(compassCx, compassCy, 10.2f, 11.4f, 20, ringCol);
        geo.ring(compassCx, compassCy, 7.2f, 7.9f, 16, 0x558A6A35);
        // 东西南北四向刻度
        geo.diamond(compassCx, compassCy - 11.0f, 1.5f, 2.2f, SleeperModalChrome.BRASS_HI);
        geo.diamond(compassCx, compassCy + 11.0f, 1.3f, 1.8f, SleeperModalChrome.BRASS_DIM);
        geo.diamond(compassCx - 11.0f, compassCy, 1.8f, 1.3f, SleeperModalChrome.BRASS_DIM);
        geo.diamond(compassCx + 11.0f, compassCy, 1.8f, 1.3f, SleeperModalChrome.BRASS_DIM);
        // 罗盘指针（北向亮香槟金 / 南向孔雀蓝）
        float dx = Mth.cos(needleAngle);
        float dy = Mth.sin(needleAngle);
        float px = -dy * 2.1f;
        float py = dx * 2.1f;
        geo.tri(compassCx + dx * 8.2f, compassCy + dy * 8.2f, SleeperModalChrome.BRASS_HI,
                compassCx + px, compassCy + py, SleeperModalChrome.BRASS,
                compassCx - px, compassCy - py, SleeperModalChrome.BRASS);
        geo.tri(compassCx - dx * 7.2f, compassCy - dy * 7.2f, COLOR_MAP_ROUTE,
                compassCx - px, compassCy - py, 0xFF2E6B82,
                compassCx + px, compassCy + py, 0xFF2E6B82);
        geo.diamond(compassCx, compassCy, 1.6f, 1.6f, SleeperModalChrome.TEXT_CHAMPAGNE);
        geo.end();

        String mainText = isWaitingSync
                ? Component.translatable("map_intro.loading").getString()
                : (isSearchEmpty
                ? Component.translatable("map_intro.empty.search").getString()
                : Component.translatable("map_intro.empty.maps").getString());
        String subText = isWaitingSync
                ? Component.translatable("map_intro.loading.sub").getString()
                : (isSearchEmpty
                ? ("\"" + SleeperModalChrome.truncatePlain(font, searchQuery.trim(), 90) + "\"")
                : Component.translatable("map_intro.empty.maps.sub").getString());

        String mainFit = SleeperModalChrome.truncatePlain(font, mainText, cardW - 16);
        String subFit = SleeperModalChrome.truncatePlain(font, subText, cardW - 16);
        g.drawString(font, mainFit, cx - font.width(mainFit) / 2, y + 43, SleeperModalChrome.TEXT_CHAMPAGNE, true);
        g.drawString(font, subFit, cx - font.width(subFit) / 2, y + 56, SleeperModalChrome.TEXT_SECONDARY, false);

        if (isSearchEmpty) {
            Rect clearBtn = getEmptyStateClearButtonRect(vp);
            boolean hov = clearBtn.contains(mouseX, mouseY);
            AtlasBatch bGeo = AtlasBatch.begin(g);
            bGeo.chamferOctagonV(clearBtn.x(), clearBtn.y(), clearBtn.w(), clearBtn.h(), 2.2f,
                    hov ? 0xEE22365E : 0xD8152340, hov ? 0xF4152340 : 0xE40D162B);
            int bdr = hov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS;
            bGeo.chamferOutline(clearBtn.x(), clearBtn.y(), clearBtn.w(), clearBtn.h(), 2.2f, 0.8f, bdr, bdr, bdr);
            bGeo.end();
            String btnLabel = Component.translatable("map_intro.empty.search.clear").getString();
            g.drawString(font, btnLabel,
                    clearBtn.x() + (clearBtn.w() - font.width(btnLabel)) / 2,
                    clearBtn.y() + (clearBtn.h() - 8) / 2,
                    hov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE, false);
        }
    }

    private Rect getEmptyStateClearButtonRect(Rect vp) {
        String btnLabel = Component.translatable("map_intro.empty.search.clear").getString();
        int bw = Math.max(68, font.width(btnLabel) + 18);
        int cx = vp.x() + vp.w() / 2;
        int cy = vp.y() + vp.h() / 2;
        int cardY = cy - 92 / 2;
        return new Rect(cx - bw / 2, cardY + 71, bw, 14);
    }

    // ==================== 13. 底部内置一体化状态栏 ====================

    private void renderIntegratedFooter(GuiGraphics g, AtlasLayout l, int mouseX, int mouseY) {
        Rect footer = l.footer();
        Rect closeBtn = l.footerCloseBtn();
        boolean closeHov = closeBtn.contains(mouseX, mouseY);

        AtlasBatch geo = AtlasBatch.begin(g);
        geo.chamferOctagonV(footer.x(), footer.y(), footer.w(), footer.h(), 2.5f,
                SleeperModalChrome.STATUS_BAR_BG, 0xD004070E);
        geo.chamferOutline(footer.x(), footer.y(), footer.w(), footer.h(), 2.5f, 0.75f,
                0x448A6A35, 0x448A6A35, 0x448A6A35);

        int btnTop = closeHov ? 0xEE233760 : 0xD8131E36;
        int btnBot = closeHov ? 0xF4152340 : 0xE60B1222;
        int btnBdr = closeHov ? SleeperModalChrome.BRASS_HI : 0x888A6A35;
        geo.chamferOctagonV(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.0f, btnTop, btnBot);
        geo.chamferOutline(closeBtn.x(), closeBtn.y(), closeBtn.w(), closeBtn.h(), 2.0f, 0.8f, btnBdr, btnBdr, btnBdr);
        geo.end();

        int ty = footer.y() + (footer.h() - 8) / 2;
        String closeLabel = Component.translatable("map_intro.footer.close").getString();
        g.drawString(font, closeLabel,
                closeBtn.x() + (closeBtn.w() - font.width(closeLabel)) / 2,
                closeBtn.y() + (closeBtn.h() - 8) / 2,
                closeHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE, false);

        // 右侧航线同步状态指示
        boolean synced = hasReceivedSync || !maps.isEmpty();
        String syncText = synced
                ? Component.translatable("map_intro.footer.synced", maps.size()).getString()
                : Component.translatable("map_intro.footer.syncing").getString();
        int syncDotColor = synced ? SPEC_POSITIVE : SPEC_WARN;
        int syncTextW = font.width(syncText);
        int syncRight = closeBtn.x() - 8;
        int syncStartX = syncRight - syncTextW - 7;

        int maxHintW = Math.max(40, syncStartX - (footer.x() + 14));
        if (syncStartX > footer.x() + 70) {
            TrainHudChrome.drawMicroDiamond(g, syncStartX + 2, footer.y() + footer.h() / 2, syncDotColor);
            g.drawString(font, syncText, syncStartX + 7, ty,
                    synced ? SleeperModalChrome.TEXT_SECONDARY : SPEC_WARN, false);
        } else {
            maxHintW = Math.max(40, closeBtn.x() - (footer.x() + 14));
        }

        // 左侧快捷键提示
        TrainHudChrome.drawMicroDiamond(g, footer.x() + 6, footer.y() + footer.h() / 2, SleeperModalChrome.BRASS_DIM);
        String hintRaw = Component.translatable("map_intro.footer.shortcuts").getString();
        String hintShown = SleeperModalChrome.truncatePlain(font, hintRaw, maxHintW);
        g.drawString(font, hintShown, footer.x() + 12, ty, SleeperModalChrome.TEXT_MUTED, false);
    }

    // ==================== 14. 鼠标与键盘无障碍交互（滚轮严格隔离 + 滑轨拖拽 + F6） ====================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        AtlasLayout l = this.layout;
        if (button == 0 && l != null) {
            // 1) 顶栏关闭钮 / 底栏返回钮
            if (l.closeBtn().contains(mx, my) || l.footerCloseBtn().contains(mx, my)) {
                playClickSound();
                onClose();
                return true;
            }

            // 2) 通栏四章节导航带
            List<Rect> tabs = l.chapterTabs();
            for (int i = 0; i < tabs.size(); i++) {
                if (tabs.get(i).contains(mx, my)) {
                    if (selectedCategoryIndex != i) {
                        playClickSound();
                        selectTab(i);
                    }
                    return true;
                }
            }

            // 3) 搜索清空按钮 & 搜索框聚焦管理
            if (search != null && !search.getValue().isEmpty() && l.searchClearHit().contains(mx, my)) {
                playClickSound();
                search.setValue("");
                setFocused(search);
                search.setFocused(true);
                return true;
            }
            if (search != null && l.searchWell().contains(mx, my)) {
                setFocused(search);
                search.setFocused(true);
                search.mouseClicked(mx, my, button);
                return true;
            }
            if (search != null && search.isFocused()) {
                search.setFocused(false);
                if (getFocused() == search) {
                    setFocused(null);
                }
            }

            // 4) 空搜索态「清空搜索条件」快捷按钮
            if (selected == null && searchNoMatch && search != null) {
                Rect clearBtn = getEmptyStateClearButtonRect(l.rightViewport());
                if (clearBtn.contains(mx, my)) {
                    playClickSound();
                    search.setValue("");
                    return true;
                }
            }

            // 5) 左右滚动条拖拽命中
            if (listScroll.mouseClickedTrack(mx, my, l.leftScrollRail(), false,
                    l.leftViewport().h(), listContentHeight)) {
                return true;
            }
            if (detailScroll.mouseClickedTrack(mx, my, l.rightScrollRail(), false,
                    l.rightViewport().h(), detailContentHeight)) {
                return true;
            }

            // 6) 左栏条目卡片点击选择
            Rect vp = l.leftViewport();
            if (vp.contains(mx, my) && !entries.isEmpty()) {
                int pitch = l.cardHeight() + CARD_GAP;
                float relY = (float) (my - vp.y()) + listScroll.offset();
                int idx = (int) Math.floor(relY / pitch);
                float inCardY = relY - idx * pitch;
                if (idx >= 0 && idx < entries.size() && inCardY <= l.cardHeight()) {
                    Entry clicked = entries.get(idx);
                    if (!clicked.sameTarget(selected)) {
                        selected = clicked;
                        playClickSound();
                        rebuildDetail(false);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dragX, double dragY) {
        AtlasLayout l = this.layout;
        if (button == 0 && l != null) {
            if (listScroll.mouseDraggedTrack(mx, my, l.leftScrollRail(), false,
                    l.leftViewport().h(), listContentHeight)) {
                return true;
            }
            if (detailScroll.mouseDraggedTrack(mx, my, l.rightScrollRail(), false,
                    l.rightViewport().h(), detailContentHeight)) {
                return true;
            }
        }
        return super.mouseDragged(mx, my, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        listScroll.mouseReleased();
        detailScroll.mouseReleased();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        AtlasLayout l = this.layout;
        if (l == null) {
            return super.mouseScrolled(mx, my, scrollX, scrollY);
        }
        double delta = scrollY != 0.0 ? scrollY : scrollX;
        long now = Util.getMillis();

        // 严格滚轮区域隔离：左栏托盘滚目录列表，右栏托盘滚详情长卷
        if (l.leftTray().contains(mx, my)) {
            float maxList = Math.max(0, listContentHeight - l.leftViewport().h());
            float step = (l.cardHeight() + CARD_GAP) * 1.35f;
            listScroll.scrollBy(delta, step, maxList, now);
            return true;
        }
        if (l.rightTray().contains(mx, my)) {
            float maxDetail = Math.max(0, detailContentHeight - l.rightViewport().h());
            float step = 36.0f;
            detailScroll.scrollBy(delta, step, maxDetail, now);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (SleeperModalChrome.handleGlobalHotkeys(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }

        boolean searchFocused = search != null && search.isFocused();
        boolean searchCapturingHArrows = searchFocused && !search.getValue().isEmpty();
        if (!searchCapturingHArrows) {
            if (keyCode == GLFW.GLFW_KEY_LEFT && selectedCategoryIndex > 0) {
                playClickSound();
                selectTab(selectedCategoryIndex - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT && selectedCategoryIndex + 1 < TABS.size()) {
                playClickSound();
                selectTab(selectedCategoryIndex + 1);
                return true;
            }
        }
        if (!searchFocused && keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_4) {
            int targetTab = keyCode - GLFW.GLFW_KEY_1;
            if (targetTab != selectedCategoryIndex) {
                playClickSound();
                selectTab(targetTab);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            int dir = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
            int nextTab = Math.floorMod(selectedCategoryIndex + dir, TABS.size());
            playClickSound();
            selectTab(nextTab);
            return true;
        }

        if ((keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN) && !entries.isEmpty()) {
            int curIdx = findSelectedIndex();
            int nextIdx = keyCode == GLFW.GLFW_KEY_UP
                    ? (curIdx <= 0 ? 0 : curIdx - 1)
                    : (curIdx < 0 ? 0 : Math.min(entries.size() - 1, curIdx + 1));
            if (nextIdx != curIdx) {
                selected = entries.get(nextIdx);
                scrollEntryIntoView(nextIdx);
                playClickSound();
                rebuildDetail(false);
            }
            return true;
        }

        if (!searchFocused && (keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END) && !entries.isEmpty()) {
            int nextIdx = keyCode == GLFW.GLFW_KEY_HOME ? 0 : (entries.size() - 1);
            if (nextIdx != findSelectedIndex()) {
                selected = entries.get(nextIdx);
                scrollEntryIntoView(nextIdx);
                playClickSound();
                rebuildDetail(false);
            }
            return true;
        }

        if (layout != null && (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN)) {
            float maxDetail = Math.max(0, detailContentHeight - layout.rightViewport().h());
            double dir = keyCode == GLFW.GLFW_KEY_PAGE_UP ? 1.0 : -1.0;
            detailScroll.scrollBy(dir, layout.rightViewport().h() * 0.75f, maxDetail, Util.getMillis());
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private int findSelectedIndex() {
        if (selected == null) {
            return -1;
        }
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).sameTarget(selected)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private void playClickSound() {
        if (this.minecraft != null && this.minecraft.getSoundManager() != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        }
    }

    // ==================== 15. 结构化详情节点定义 ====================

    private record DetailRenderCtx(
            int mouseX,
            int mouseY,
            Rect viewport,
            long nowMs,
            boolean lowMotion,
            java.util.function.Consumer<ItemStack> hoverItemSink
    ) {
        boolean isHovered(int rx, int ry, int rw, int rh) {
            return viewport.contains(mouseX, mouseY)
                    && mouseX >= rx && mouseX < rx + rw
                    && mouseY >= ry && mouseY < ry + rh;
        }
    }

    private interface DetailNode {
        int height();

        int gapAfter();

        void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx);
    }

    /** 菱形小标题 + 渐隐拉丝黄铜分隔线 */
    private record SectionHeaderNode(String title, int accentColor, int gapAfter) implements DetailNode {
        @Override
        public int height() {
            return 14;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            float cy = y + 7.0f;
            int tw = font.width(title);
            float lineX = x + 9.0f + tw + 6.0f;
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.diamond(x + 3.5f, cy, 3.3f, 3.3f, TrainHudChrome.withFixedAlpha(accentColor, 0x30));
            geo.diamond(x + 3.5f, cy, 2.3f, 2.3f, accentColor | 0xFF000000);
            if (lineX < x + w - 4) {
                geo.quad(lineX, cy - 0.45f, 0x99D0A658, x + w - 2.0f, cy - 0.45f, 0x08D0A658,
                        x + w - 2.0f, cy + 0.45f, 0x08D0A658, lineX, cy + 0.45f, 0x99D0A658);
            }
            geo.end();
            g.drawString(font, title, x + 9, y + 3, SleeperModalChrome.BRASS_HI, true);
        }
    }

    /** 类型 A1（有图）：双层黄铜明信片相框 + 四角相片护角 + cover 等比裁切 + 柔和深蓝底部遮罩 + 标题/ID/标签胶囊 */
    private record MapHeroPostcardNode(
            String mapTitle,
            String mapId,
            @Nullable String voteBadge,
            boolean voteActive,
            List<String> tags,
            @Nullable PreviewTexture preview,
            long previewLoadedAtMs,
            int height,
            int gapAfter
    ) implements DetailNode {
        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            int pad = 3;
            int imgX = x + pad;
            int imgY = y + pad;
            int imgW = Math.max(20, w - pad * 2);
            int imgH = Math.max(20, height - pad * 2);

            // 底衬暗金相纸框与显影占位纹理
            AtlasBatch baseGeo = AtlasBatch.begin(g);
            baseGeo.chamferOctagonV(x, y, w, height, 4.0f, 0xFF101B34, 0xFF070C18);
            for (int gx = imgX + 18; gx < imgX + imgW - 8; gx += 24) {
                baseGeo.line(gx, imgY + 2.0f, gx, imgY + imgH - 2.0f, 0.5f, 0x124FA7C4);
            }
            baseGeo.end();

            // 等比 cover 裁切绘制风景预览 PNG（异步解码完成时平滑显影过渡，零布局抖动）
            if (preview != null) {
                float fadeAlpha = 1.0f;
                if (!ctx.lowMotion() && previewLoadedAtMs > 0L) {
                    long elapsed = ctx.nowMs() - previewLoadedAtMs;
                    if (elapsed >= 0L && elapsed < 180L) {
                        fadeAlpha = Mth.clamp(elapsed / 180.0f, 0.08f, 1.0f);
                    }
                }
                drawTextureCover(g, preview.texture(), imgX, imgY, imgW, imgH,
                        preview.width(), preview.height(), fadeAlpha);
            }

            // 先解算左下标题与标签胶囊所需高度，仅对底部铭文区施加渐变压暗，完整保留上半幅彩色风景发色
            int contentLeft = imgX + 8;
            int contentMaxW = Math.max(60, imgW - 16);
            int tagRows = measureCapsuleRows(font, tags, contentMaxW);
            int tagsHeight = tagRows > 0 ? (tagRows * 13 + 3) : 0;
            int titleRowY = imgY + imgH - 6 - tagsHeight - 10;

            // 四边柔和过渡暗角 + 紧贴底部铭文区的深午夜蓝渐变遮罩 + 双层黄铜相框 + 四角相片护角
            AtlasBatch overlay = AtlasBatch.begin(g);
            int vig = 6;
            overlay.rectV(imgX, imgY, imgX + imgW, imgY + vig, 0x44040812, 0x00040812);
            overlay.rectH(imgX, imgY, imgX + vig, imgY + imgH, 0x3E040812, 0x00040812);
            overlay.rectH(imgX + imgW - vig, imgY, imgX + imgW, imgY + imgH, 0x00040812, 0x3E040812);

            float scrimTop = Math.max(imgY + imgH * 0.44f, titleRowY - 13.0f);
            float scrimMid = Mth.lerp(0.52f, scrimTop, (float) (imgY + imgH));
            overlay.rectV(imgX, scrimTop, imgX + imgW, scrimMid, 0x00060B16, 0x8A060C18);
            overlay.rectV(imgX, scrimMid, imgX + imgW, imgY + imgH, 0x8A060C18, 0xEC050914);

            // 双层拉丝黄铜画框
            overlay.chamferOutline(x, y, w, height, 4.0f, 1.05f,
                    SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);
            overlay.rectOutline(imgX - 0.5f, imgY - 0.5f, imgW + 1.0f, imgH + 1.0f, 0.7f, 0x888A6A35);

            // 四角相片黄铜护角（Art Deco 三角卡扣 + 微铆钉）
            drawPhotoCornerMount(overlay, imgX, imgY, 1.0f, 1.0f);
            drawPhotoCornerMount(overlay, imgX + imgW, imgY, -1.0f, 1.0f);
            drawPhotoCornerMount(overlay, imgX, imgY + imgH, 1.0f, -1.0f);
            drawPhotoCornerMount(overlay, imgX + imgW, imgY + imgH, -1.0f, -1.0f);
            overlay.end();

            // 右上投票池状态铭牌（若紧凑高度下标题行接近顶栏徽标，则自动扣除右侧净空避免碰撞）
            int votePillW = 0;
            if (voteBadge != null) {
                votePillW = drawVoteStatusPill(g, font, imgX + imgW - 6, imgY + 6, voteBadge, voteActive, true);
            }

            int bottomCursorY = imgY + imgH - 6;
            if (!tags.isEmpty()) {
                bottomCursorY = renderTagCapsulesFromBottom(g, font, contentLeft, bottomCursorY, contentMaxW, tags) - 4;
            }

            int resolvedTitleY = bottomCursorY - 10;
            int titleAvailW = (votePillW > 0 && resolvedTitleY < imgY + 20)
                    ? Math.max(50, contentMaxW - votePillW - 6)
                    : contentMaxW;
            drawTitleAndIdRow(g, font, contentLeft, resolvedTitleY, titleAvailW, mapTitle, mapId);
        }
    }

    /** 类型 A1（无图退化）：精致深蓝黄铜航线横幅铭牌（含程序化航线坐标底纹 + 标题 + ID 铭牌 + 标签胶囊） */
    private record MapBannerPlaqueNode(
            String mapTitle,
            String mapId,
            @Nullable String voteBadge,
            boolean voteActive,
            List<String> tags,
            int height,
            int gapAfter
    ) implements DetailNode {
        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, height, 4.0f, 0xF0152444, 0xF60A1224);
            // 极克制的铁道航线经纬暗纹与折线航迹水印
            for (int gx = x + 44; gx < x + w - 12; gx += 26) {
                geo.line(gx, y + 3.0f, gx, y + height - 3.0f, 0.5f, 0x104FA7C4);
            }
            float rx0 = x + w * 0.48f;
            float rx1 = x + w * 0.64f;
            float rx2 = x + w - 16.0f;
            float ry0 = y + height - 10.0f;
            float ry1 = y + 12.0f;
            if (w > 180) {
                geo.line(rx0, ry0, rx1, ry1, 0.9f, 0x22D0A658);
                geo.line(rx1, ry1, rx2, ry1, 0.9f, 0x22D0A658);
                geo.diamond(rx0, ry0, 1.8f, 1.8f, 0x44F4D894);
                geo.diamond(rx1, ry1, 1.8f, 1.8f, 0x44F4D894);
                geo.diamond(rx2, ry1, 2.0f, 2.0f, 0x554FA7C4);
            }

            // 左侧 28×28 黄铜地图徽章框
            int medX = x + 8;
            int medY = y + 9;
            geo.chamferOctagonV(medX, medY, 28, 28, 3.0f, 0xDD060B16, 0xEE040710);
            geo.diamond(medX + 14.0f, medY + 14.0f, 10.5f, 10.5f, 0x224FA7C4);
            geo.chamferOutline(medX, medY, 28, 28, 3.0f, 0.85f,
                    COLOR_MAP_ROUTE, SleeperModalChrome.BRASS_HI, 0x884FA7C4);

            geo.chamferOutline(x, y, w, height, 4.0f, 1.0f,
                    SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);
            geo.chamferOutline(x + 2.2f, y + 2.2f, w - 4.4f, height - 4.4f, 2.8f, 0.65f,
                    SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER, SleeperModalChrome.BRASS_INNER);
            geo.end();

            g.renderItem(tabIconStack(Tab.MAP_PROPERTIES), x + 14, y + 15);

            int rightLimit = x + w - 8;
            if (voteBadge != null) {
                int pillW = drawVoteStatusPill(g, font, rightLimit, y + 8, voteBadge, voteActive, true);
                rightLimit -= (pillW + 6);
            }

            int textX = x + 44;
            int firstRowMaxW = Math.max(50, rightLimit - textX);
            drawTitleAndIdRow(g, font, textX, y + 10, firstRowMaxW, mapTitle, mapId);

            if (!tags.isEmpty()) {
                renderTagCapsulesTopDown(g, font, textX, y + 26, Math.max(60, x + w - 10 - textX), tags);
            } else {
                String sub = Component.translatable("map_intro.map.id", mapId).getString();
                g.drawString(font, SleeperModalChrome.truncatePlain(font, sub, Math.max(60, x + w - 10 - textX)),
                        textX, y + 25, SleeperModalChrome.TEXT_SECONDARY, false);
            }
        }
    }

    private static void drawPhotoCornerMount(AtlasBatch geo, float cx, float cy, float dx, float dy) {
        float arm = 10.5f;
        float thick = 2.6f;
        // 三角黄铜护角口袋
        geo.tri(cx, cy, SleeperModalChrome.BRASS_HI,
                cx + dx * arm, cy, SleeperModalChrome.BRASS,
                cx, cy + dy * arm, SleeperModalChrome.BRASS_DIM);
        // 内切暗缝与亮边修饰
        geo.line(cx + dx * arm, cy, cx, cy + dy * arm, 0.85f, SleeperModalChrome.BRASS_DARK);
        geo.line(cx + dx * (arm - 1.1f), cy + dy * 0.6f, cx + dx * 0.6f, cy + dy * (arm - 1.1f),
                0.7f, 0xCCF4D894);
        geo.diamond(cx + dx * thick, cy + dy * thick, 1.0f, 1.0f, 0xFF47371F);
    }

    private static int drawVoteStatusPill(
            GuiGraphics g, Font font, int anchorX, int y, String label, boolean active, boolean alignRight) {
        int pw = font.width(label) + 14;
        int px = alignRight ? (anchorX - pw) : anchorX;
        int accent = active ? SPEC_POSITIVE : SleeperModalChrome.TEXT_MUTED;
        int bg = active ? 0xD80C221E : 0xD8111624;
        int bdr = active ? 0xAA47B384 : 0x668A6A35;

        AtlasBatch geo = AtlasBatch.begin(g);
        geo.chamferOctagonV(px, y, pw, 12, 2.0f, bg, bg);
        geo.chamferOutline(px, y, pw, 12, 2.0f, 0.75f, bdr, bdr, bdr);
        geo.diamond(px + 5.0f, y + 6.0f, 1.7f, 1.7f, accent);
        geo.end();
        g.drawString(font, label, px + 9, y + 2, active ? 0xFFC8F2DF : SleeperModalChrome.TEXT_SECONDARY, false);
        return pw;
    }

    private static void drawTitleAndIdRow(
            GuiGraphics g, Font font, int x, int y, int maxW, String rawTitle, String mapId) {
        String idBadge = "ID · " + mapId;
        int idPillW = font.width(idBadge) + 10;
        boolean showIdPill = maxW >= idPillW + 56;
        int titleBudget = showIdPill ? (maxW - idPillW - 6) : maxW;

        Component boldTitle = Component.literal(
                SleeperModalChrome.truncatePlain(font, StringUtil.stripColor(rawTitle), titleBudget))
                .withStyle(Style.EMPTY.withBold(true).withColor(0xFFF8F0DC));
        g.drawString(font, boldTitle, x, y + 1, 0xFFF8F0DC, true);

        if (showIdPill) {
            int px = x + font.width(boldTitle) + 6;
            int py = y;
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(px, py, idPillW, 11, 2.0f, 0xCC080E1C, 0xDC050912);
            geo.chamferOutline(px, py, idPillW, 11, 2.0f, 0.7f, 0x778A6A35, 0x778A6A35, 0x778A6A35);
            geo.end();
            g.drawString(font, idBadge, px + 5, py + 2, SleeperModalChrome.BRASS, false);
        }
    }

    private static int measureCapsuleRows(Font font, List<String> tags, int maxW) {
        if (tags == null || tags.isEmpty()) {
            return 0;
        }
        int rows = 1;
        int curX = 0;
        for (String tag : tags) {
            int pw = Math.min(maxW, font.width(tag) + 14);
            if (curX > 0 && curX + pw > maxW) {
                rows++;
                curX = 0;
                if (rows >= 2) break;
            }
            curX += pw + 4;
        }
        return rows;
    }

    private static void renderTagCapsulesTopDown(GuiGraphics g, Font font, int startX, int startY, int maxW, List<String> tags) {
        int curX = startX;
        int curY = startY;
        int rowCount = 1;
        for (String raw : tags) {
            String t = SleeperModalChrome.truncatePlain(font, raw, Math.max(24, maxW - 16));
            int pw = font.width(t) + 13;
            if (curX > startX && curX + pw > startX + maxW) {
                if (rowCount >= 2) break;
                rowCount++;
                curX = startX;
                curY += 14;
            }
            drawSingleTagCapsule(g, font, curX, curY, pw, t);
            curX += pw + 4;
        }
    }

    private static int renderTagCapsulesFromBottom(
            GuiGraphics g, Font font, int startX, int bottomY, int maxW, List<String> tags) {
        List<List<String>> rows = new ArrayList<>();
        List<String> curRow = new ArrayList<>();
        int curW = 0;
        for (String raw : tags) {
            String t = SleeperModalChrome.truncatePlain(font, raw, Math.max(24, maxW - 16));
            int pw = font.width(t) + 13;
            if (!curRow.isEmpty() && curW + pw > maxW) {
                rows.add(curRow);
                if (rows.size() >= 2) {
                    curRow = new ArrayList<>();
                    break;
                }
                curRow = new ArrayList<>();
                curW = 0;
            }
            curRow.add(t);
            curW += pw + 4;
        }
        if (!curRow.isEmpty() && rows.size() < 2) {
            rows.add(curRow);
        }
        int topY = bottomY - rows.size() * 13 + 1;
        int ry = topY;
        for (List<String> row : rows) {
            int rx = startX;
            for (String t : row) {
                int pw = font.width(t) + 13;
                drawSingleTagCapsule(g, font, rx, ry, pw, t);
                rx += pw + 4;
            }
            ry += 13;
        }
        return topY;
    }

    private static void drawSingleTagCapsule(GuiGraphics g, Font font, int x, int y, int w, String label) {
        AtlasBatch geo = AtlasBatch.begin(g);
        geo.chamferOctagonV(x, y, w, 11, 2.0f, 0xD810223A, 0xE60A1628);
        geo.chamferOutline(x, y, w, 11, 2.0f, 0.7f, 0xAA4FA7C4, 0xCC75C4DE, 0x884FA7C4);
        geo.diamond(x + 4.5f, y + 5.5f, 1.4f, 1.4f, COLOR_MAP_ROUTE);
        geo.end();
        g.drawString(font, label, x + 8, y + 2, 0xFFDDF3FA, false);
    }

    /** 类型 A2：核心规则速览铭牌阵（2–3 列紧凑勘察参数徽签卡） */
    private record SpecChip(String label, String value, int accentColor, boolean highlighted) {
    }

    private record SpecChipsGridNode(List<SpecChip> chips, int cols, int chipH, int gapAfter) implements DetailNode {
        private static final int GAP_X = 4;
        private static final int GAP_Y = 4;

        @Override
        public int height() {
            if (chips.isEmpty()) return 0;
            int rows = (chips.size() + cols - 1) / cols;
            return rows * chipH + (rows - 1) * GAP_Y;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            if (chips.isEmpty()) return;

            AtlasBatch geo = AtlasBatch.begin(g);
            for (int i = 0; i < chips.size(); i++) {
                SpecChip chip = chips.get(i);
                int row = i / cols;
                int rowStart = row * cols;
                int colsInRow = Math.min(cols, chips.size() - rowStart);
                int col = i - rowStart;
                int rowEachW = (w - GAP_X * (colsInRow - 1)) / colsInRow;
                int cx = x + col * (rowEachW + GAP_X);
                int cw = (col == colsInRow - 1) ? (x + w - cx) : rowEachW;
                int cy = y + row * (chipH + GAP_Y);

                int topBg = chip.highlighted()
                        ? TrainHudChrome.lerpColor(0xE00F1B33, chip.accentColor() | 0xFF000000, 0.14f)
                        : 0xD40A1224;
                int botBg = 0xE2070D1A;
                int bdr = chip.highlighted()
                        ? TrainHudChrome.withFixedAlpha(chip.accentColor(), 0x88)
                        : 0x4C8A6A35;
                geo.chamferOctagonV(cx, cy, cw, chipH, 2.5f, topBg, botBg);
                geo.leftSpine(cx + 1.0f, cy + 1.0f, 2.4f, chipH - 2.0f, 1.5f,
                        chip.accentColor() | 0xFF000000,
                        TrainHudChrome.lerpColor(chip.accentColor() | 0xFF000000, 0xFF000000, 0.35f));
                if (chip.highlighted()) {
                    geo.diamond(cx + cw - 5.5f, cy + 6.5f, 2.7f, 2.7f,
                            TrainHudChrome.withFixedAlpha(chip.accentColor(), 0x2E));
                }
                geo.diamond(cx + cw - 5.5f, cy + 6.5f, 1.6f, 1.6f, chip.accentColor() | 0xFF000000);
                geo.chamferOutline(cx, cy, cw, chipH, 2.5f, 0.75f, bdr, bdr, bdr);
            }
            geo.end();

            for (int i = 0; i < chips.size(); i++) {
                SpecChip chip = chips.get(i);
                int row = i / cols;
                int rowStart = row * cols;
                int colsInRow = Math.min(cols, chips.size() - rowStart);
                int col = i - rowStart;
                int rowEachW = (w - GAP_X * (colsInRow - 1)) / colsInRow;
                int cx = x + col * (rowEachW + GAP_X);
                int cw = (col == colsInRow - 1) ? (x + w - cx) : rowEachW;
                int cy = y + row * (chipH + GAP_Y);

                String lbl = SleeperModalChrome.truncatePlain(font, chip.label(), Math.max(20, cw - 14));
                String val = SleeperModalChrome.truncatePlain(font, chip.value(), Math.max(20, cw - 10));
                int valColor = chip.highlighted()
                        ? TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_CHAMPAGNE, chip.accentColor() | 0xFF000000, 0.32f)
                        : SleeperModalChrome.TEXT_CHAMPAGNE;
                g.drawString(font, lbl, cx + 6, cy + 3, SleeperModalChrome.TEXT_MUTED, false);
                g.drawString(font, val, cx + 6, cy + chipH - 11, valColor, false);
            }
        }
    }

    /** 简介左镶边说明卡片 */
    private record CalloutParagraphCardNode(
            List<FormattedCharSequence> lines,
            int spineColor,
            int linePitch,
            int gapAfter
    ) implements DetailNode {
        @Override
        public int height() {
            return lines.size() * linePitch + 10;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            int h = height();
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, h, 3.0f, 0xCC0D172E, 0xDC080F1E);
            geo.leftSpine(x + 1.0f, y + 1.0f, 2.8f, h - 2.0f, 1.8f,
                    spineColor | 0xFF000000, TrainHudChrome.lerpColor(spineColor | 0xFF000000, 0xFF000000, 0.3f));
            geo.chamferOutline(x, y, w, h, 3.0f, 0.75f, 0x488A6A35, 0x488A6A35, 0x488A6A35);
            geo.end();

            for (int i = 0; i < lines.size(); i++) {
                g.drawString(font, lines.get(i), x + 9, y + 6 + i * linePitch, SleeperModalChrome.TEXT_CHAMPAGNE, false);
            }
        }
    }

    /** 带黄铜/主题菱形引导点与舒适段距的正文卡片（服务于专属职业、设施说明与机制手册） */
    private record BulletParagraph(List<FormattedCharSequence> lines, int bulletColor) {
    }

    private record BulletCardNode(List<BulletParagraph> paragraphs, int linePitch, int gapAfter) implements DetailNode {
        private static final int PARA_GAP = 5;

        @Override
        public int height() {
            int h = 10;
            for (int i = 0; i < paragraphs.size(); i++) {
                h += Math.max(1, paragraphs.get(i).lines().size()) * linePitch;
                if (i + 1 < paragraphs.size()) {
                    h += PARA_GAP;
                }
            }
            return h;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            int h = height();
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, h, 3.0f, 0xC80C152A, 0xD8070D1B);
            geo.chamferOutline(x, y, w, h, 3.0f, 0.75f, 0x488A6A35, 0x488A6A35, 0x488A6A35);

            int dotY = y + 6;
            for (int i = 0; i < paragraphs.size(); i++) {
                BulletParagraph p = paragraphs.get(i);
                geo.diamond(x + 8.0f, dotY + 4.0f, 2.8f, 2.8f, TrainHudChrome.withFixedAlpha(p.bulletColor(), 0x26));
                geo.diamond(x + 8.0f, dotY + 4.0f, 1.95f, 1.95f, p.bulletColor() | 0xFF000000);
                dotY += Math.max(1, p.lines().size()) * linePitch + PARA_GAP;
            }
            geo.end();

            int curY = y + 6;
            for (BulletParagraph p : paragraphs) {
                for (FormattedCharSequence line : p.lines()) {
                    g.drawString(font, line, x + 14, curY, SleeperModalChrome.TEXT_CHAMPAGNE, false);
                    curY += linePitch;
                }
                curY += PARA_GAP;
            }
        }
    }

    /** 任务与职业规则分组卡 */
    private static final class RuleGroupRow {
        final String label;
        final int accent;
        final List<FormattedCharSequence> wrappedValues;

        RuleGroupRow(String label, List<String> items, int accent, Font font, int totalW) {
            this.label = label;
            this.accent = accent;
            String joined = String.join(" · ", items);
            this.wrappedValues = font.split(
                    Component.literal(joined).withStyle(Style.EMPTY.withColor(SleeperModalChrome.TEXT_CHAMPAGNE)),
                    Math.max(60, totalW - 18));
        }

        int height() {
            return 13 + wrappedValues.size() * 11 + 4;
        }
    }

    private record RuleGroupsCardNode(List<RuleGroupRow> groups, int gapAfter) implements DetailNode {
        @Override
        public int height() {
            int h = 8;
            for (int i = 0; i < groups.size(); i++) {
                h += groups.get(i).height();
                if (i + 1 < groups.size()) h += 4;
            }
            return h;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            int h = height();
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, h, 3.0f, 0xCC0C152A, 0xDC080D1B);
            geo.chamferOutline(x, y, w, h, 3.0f, 0.75f, 0x488A6A35, 0x488A6A35, 0x488A6A35);
            geo.end();

            int curY = y + 5;
            for (int i = 0; i < groups.size(); i++) {
                RuleGroupRow grp = groups.get(i);
                int badgeW = font.width(grp.label) + 12;
                AtlasBatch bGeo = AtlasBatch.begin(g);
                bGeo.chamferOctagonV(x + 7, curY, badgeW, 11, 2.0f,
                        TrainHudChrome.withFixedAlpha(grp.accent, 0x2E),
                        TrainHudChrome.withFixedAlpha(grp.accent, 0x20));
                int bdr = TrainHudChrome.withFixedAlpha(grp.accent, 0x99);
                bGeo.chamferOutline(x + 7, curY, badgeW, 11, 2.0f, 0.7f, bdr, bdr, bdr);
                bGeo.diamond(x + 11.5f, curY + 5.5f, 1.5f, 1.5f, grp.accent | 0xFF000000);
                if (i + 1 < groups.size()) {
                    float divY = curY + grp.height() + 1.5f;
                    bGeo.rect(x + 8.0f, divY, x + w - 8.0f, divY + 0.6f, 0x288A6A35);
                }
                bGeo.end();

                g.drawString(font, grp.label, x + 15, curY + 2,
                        TrainHudChrome.lerpColor(SleeperModalChrome.TEXT_CHAMPAGNE, grp.accent | 0xFF000000, 0.45f), false);
                int lineY = curY + 13;
                for (FormattedCharSequence seq : grp.wrappedValues) {
                    g.drawString(font, seq, x + 9, lineY, SleeperModalChrome.TEXT_CHAMPAGNE, false);
                    lineY += 11;
                }
                curY += grp.height() + 4;
            }
        }
    }

    /** 开局物品（ItemStack 立体图标 + 名称胶囊）与全局环境效果胶囊卡 */
    private record StartingItemSpec(ItemStack stack, String label) {
    }

    private static final class LoadoutAndEffectsNode implements DetailNode {
        private final List<StartingItemSpec> items;
        private final List<String> effects;
        private final int gapAfter;
        private final int computedHeight;

        LoadoutAndEffectsNode(List<StartingItemSpec> items, List<String> effects, Font font, int w, int gapAfter) {
            this.items = items;
            this.effects = effects;
            this.gapAfter = gapAfter;

            int innerW = Math.max(80, w - 16);
            int h = 10;
            if (!items.isEmpty()) {
                h += 12 + measureItemRows(font, items, innerW) * 24;
            }
            if (!items.isEmpty() && !effects.isEmpty()) {
                h += 6;
            }
            if (!effects.isEmpty()) {
                h += 12 + measureEffectRows(font, effects, innerW) * 16;
            }
            this.computedHeight = h;
        }

        private static int measureItemRows(Font font, List<StartingItemSpec> list, int maxW) {
            int rows = 1;
            int curX = 0;
            for (StartingItemSpec it : list) {
                int pw = Math.min(maxW, 24 + font.width(it.label()) + 8);
                if (curX > 0 && curX + pw > maxW) {
                    rows++;
                    curX = 0;
                }
                curX += pw + 4;
            }
            return rows;
        }

        private static int measureEffectRows(Font font, List<String> list, int maxW) {
            int rows = 1;
            int curX = 0;
            for (String ef : list) {
                int pw = Math.min(maxW, font.width(ef) + 14);
                if (curX > 0 && curX + pw > maxW) {
                    rows++;
                    curX = 0;
                }
                curX += pw + 4;
            }
            return rows;
        }

        @Override
        public int height() {
            return computedHeight;
        }

        @Override
        public int gapAfter() {
            return gapAfter;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, computedHeight, 3.0f, 0xCC0C152A, 0xDC080D1B);
            geo.chamferOutline(x, y, w, computedHeight, 3.0f, 0.75f, 0x488A6A35, 0x488A6A35, 0x488A6A35);
            geo.end();

            int innerX = x + 8;
            int innerW = Math.max(80, w - 16);
            int curY = y + 6;

            if (!items.isEmpty()) {
                String itemHeader = Component.translatable("map_intro.rule.initial_items").getString();
                g.drawString(font, itemHeader, innerX, curY, SleeperModalChrome.TEXT_SECONDARY, false);
                curY += 12;

                int rx = innerX;
                for (StartingItemSpec it : items) {
                    String shown = SleeperModalChrome.truncatePlain(font, it.label(), Math.max(24, innerW - 32));
                    int pw = 24 + font.width(shown) + 8;
                    if (rx > innerX && rx + pw > innerX + innerW) {
                        rx = innerX;
                        curY += 24;
                    }
                    boolean hov = ctx.isHovered(rx, curY, pw, 20);
                    if (hov) {
                        ctx.hoverItemSink().accept(it.stack());
                    }
                    AtlasBatch iGeo = AtlasBatch.begin(g);
                    iGeo.chamferOctagonV(rx, curY, pw, 20, 2.5f,
                            hov ? 0xF01C2E52 : 0xE614223E,
                            hov ? 0xF4101C34 : 0xEE0B1426);
                    int bdrSide = hov ? SleeperModalChrome.BRASS_HI : 0x88D0A658;
                    int bdrTop = hov ? SleeperModalChrome.BRASS_HI : 0xAAD0A658;
                    int bdrBot = hov ? SleeperModalChrome.BRASS : 0x668A6A35;
                    iGeo.chamferOutline(rx, curY, pw, 20, 2.5f, hov ? 0.9f : 0.75f, bdrSide, bdrTop, bdrBot);
                    iGeo.end();

                    g.renderItem(it.stack(), rx + 4, curY + 2);
                    g.drawString(font, shown, rx + 23, curY + 6,
                            hov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.TEXT_CHAMPAGNE, false);
                    rx += pw + 4;
                }
                curY += 24;
            }

            if (!items.isEmpty() && !effects.isEmpty()) {
                curY += 2;
            }

            if (!effects.isEmpty()) {
                String efHeader = Component.translatable("map_intro.rule.effects").getString();
                g.drawString(font, efHeader, innerX, curY, SleeperModalChrome.TEXT_SECONDARY, false);
                curY += 12;

                int rx = innerX;
                for (String efRaw : effects) {
                    String shown = SleeperModalChrome.truncatePlain(font, efRaw, Math.max(24, innerW - 16));
                    int pw = font.width(shown) + 14;
                    if (rx > innerX && rx + pw > innerX + innerW) {
                        rx = innerX;
                        curY += 16;
                    }
                    AtlasBatch eGeo = AtlasBatch.begin(g);
                    eGeo.chamferOctagonV(rx, curY, pw, 13, 2.0f, 0xD81B1433, 0xE6110C24);
                    eGeo.chamferOutline(rx, curY, pw, 13, 2.0f, 0.75f, 0x99A978D4, 0xBBA978D4, 0x77A978D4);
                    eGeo.diamond(rx + 5.0f, curY + 6.5f, 1.5f, 1.5f, COLOR_MECHANICS);
                    eGeo.end();

                    g.drawString(font, shown, rx + 9, curY + 3, 0xFFEADCF8, false);
                    rx += pw + 4;
                }
            }
        }
    }

    /** 类型 B：36×36 深靛丝绒黄铜「设施标本台」+ 大标题 + 暗铜注册 ID + 分类徽标 */
    private record BlockSpecimenPedestalNode(
            ItemStack specimen,
            String blockTitle,
            String registryId,
            String categoryLabel,
            int accentColor,
            int height,
            int gapAfter
    ) implements DetailNode {
        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            int boxSize = 36;
            int boxX = x + 8;
            int boxY = y + (height - boxSize) / 2;
            boolean boxHov = ctx.isHovered(boxX, boxY, boxSize, boxSize);
            if (boxHov) {
                ctx.hoverItemSink().accept(specimen);
            }

            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, height, 4.0f,
                    TrainHudChrome.lerpColor(0xF014223E, accentColor | 0xFF000000, 0.14f), 0xF60A1223);
            geo.chamferOutline(x, y, w, height, 4.0f, 0.95f,
                    SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);

            // 左侧 36×36 深靛丝绒黄铜标本框 + 博物馆展柜柔和宝石背光与铜托线（提亮深色 3D 方块立体轮廓）
            geo.chamferOctagonV(boxX, boxY, boxSize, boxSize, 3.0f, 0xF2060C1B, 0xF80B152D);
            float vcx = boxX + boxSize * 0.5f;
            float vcy = boxY + boxSize * 0.5f;
            geo.diamond(vcx, vcy, 14.0f, 14.0f, TrainHudChrome.withFixedAlpha(accentColor, boxHov ? 0x3C : 0x2A));
            geo.diamond(vcx, vcy, 9.2f, 9.2f, boxHov ? 0x34F4D894 : 0x24F4D894);
            geo.rect(boxX + 6.5f, boxY + boxSize - 5.0f, boxX + boxSize - 6.5f, boxY + boxSize - 4.1f, 0x7AD0A658);
            geo.rect(boxX + 3.0f, boxY + 1.0f, boxX + boxSize - 3.0f, boxY + 2.6f, 0x55000000);
            geo.chamferOutline(boxX, boxY, boxSize, boxSize, 3.0f, boxHov ? 1.1f : 0.95f,
                    boxHov ? SleeperModalChrome.BRASS_HI : SleeperModalChrome.BRASS,
                    SleeperModalChrome.BRASS_HI,
                    SleeperModalChrome.BRASS_DIM);
            int innerTrim = TrainHudChrome.withFixedAlpha(accentColor, boxHov ? 0xBB : 0x88);
            geo.chamferOutline(boxX + 2.0f, boxY + 2.0f, boxSize - 4.0f, boxSize - 4.0f, 2.0f, 0.65f,
                    innerTrim, innerTrim, innerTrim);
            // 标本台四角微铆钉
            geo.diamond(boxX + 3.8f, boxY + 3.8f, 1.1f, 1.1f, SleeperModalChrome.BRASS_HI);
            geo.diamond(boxX + boxSize - 3.8f, boxY + 3.8f, 1.1f, 1.1f, SleeperModalChrome.BRASS_HI);
            geo.diamond(boxX + 3.8f, boxY + boxSize - 3.8f, 1.1f, 1.1f, SleeperModalChrome.BRASS);
            geo.diamond(boxX + boxSize - 3.8f, boxY + boxSize - 3.8f, 1.1f, 1.1f, SleeperModalChrome.BRASS);
            geo.end();

            // 放大渲染清晰等比 3D 方块物品标本（1.75x = 28×28，四周留 4px 丝绒净空）
            renderScaledItem(g, specimen, boxX + 4, boxY + 4, 1.75f);

            // 右上分类宝石徽标
            int catW = font.width(categoryLabel) + 14;
            int catX = x + w - catW - 8;
            int catY = boxY + 2;
            AtlasBatch cGeo = AtlasBatch.begin(g);
            cGeo.chamferOctagonV(catX, catY, catW, 12, 2.0f,
                    TrainHudChrome.withFixedAlpha(accentColor, 0x36),
                    TrainHudChrome.withFixedAlpha(accentColor, 0x22));
            int catBdr = TrainHudChrome.withFixedAlpha(accentColor, 0xBB);
            cGeo.chamferOutline(catX, catY, catW, 12, 2.0f, 0.75f, catBdr, catBdr, catBdr);
            cGeo.diamond(catX + 5.0f, catY + 6.0f, 1.6f, 1.6f, accentColor | 0xFF000000);
            cGeo.end();
            g.drawString(font, categoryLabel, catX + 9, catY + 2, SleeperModalChrome.TEXT_CHAMPAGNE, false);

            // 方块大标题 + 暗铜色注册 ID 铭牌
            int textX = boxX + boxSize + 9;
            int titleMaxW = Math.max(40, catX - textX - 6);
            Component boldName = Component.literal(SleeperModalChrome.truncatePlain(font, blockTitle, titleMaxW))
                    .withStyle(Style.EMPTY.withBold(true).withColor(SleeperModalChrome.TEXT_CHAMPAGNE));
            g.drawString(font, boldName, textX, boxY + 4, SleeperModalChrome.TEXT_CHAMPAGNE, true);

            int idMaxW = Math.max(50, x + w - 10 - textX - 10);
            String idText = SleeperModalChrome.truncatePlain(font, registryId, idMaxW);
            int idPillW = font.width(idText) + 10;
            int idY = boxY + 20;
            AtlasBatch idGeo = AtlasBatch.begin(g);
            idGeo.chamferOctagonV(textX, idY, idPillW, 12, 2.0f, 0xCC060A14, 0xDC050811);
            idGeo.chamferOutline(textX, idY, idPillW, 12, 2.0f, 0.7f, 0x668A6A35, 0x668A6A35, 0x668A6A35);
            idGeo.end();
            g.drawString(font, idText, textX + 5, idY + 2, 0xFFC5A46D, false);
        }
    }

    /** 类型 C：地图机制深蓝暮梅黄铜章节铭牌 */
    private record MechanicChapterBannerNode(
            int chapterNumber,
            String title,
            String subtitle,
            String mechanicId,
            int height,
            int gapAfter
    ) implements DetailNode {
        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, DetailRenderCtx ctx) {
            int crestSize = 28;
            int crestX = x + 8;
            int crestY = y + (height - crestSize) / 2;

            AtlasBatch geo = AtlasBatch.begin(g);
            geo.chamferOctagonV(x, y, w, height, 4.0f,
                    TrainHudChrome.lerpColor(0xF0152240, COLOR_MECHANICS, 0.16f), 0xF60A1122);
            geo.chamferOutline(x, y, w, height, 4.0f, 0.95f,
                    SleeperModalChrome.BRASS, SleeperModalChrome.BRASS_HI, SleeperModalChrome.BRASS_DIM);

            geo.chamferOctagonV(crestX, crestY, crestSize, crestSize, 3.0f, 0xE6070B16, 0xF0050811);
            geo.chamferOutline(crestX, crestY, crestSize, crestSize, 3.0f, 0.85f,
                    COLOR_MECHANICS, SleeperModalChrome.BRASS_HI, 0x99A978D4);
            geo.diamond(crestX + crestSize * 0.5f, crestY + crestSize * 0.5f, 10.0f, 10.0f, 0x2AA978D4);
            geo.end();

            String numStr = String.format(Locale.ROOT, "%02d", Math.max(1, chapterNumber));
            g.drawString(font, numStr, crestX + (crestSize - font.width(numStr)) / 2,
                    crestY + (crestSize - 8) / 2, SleeperModalChrome.BRASS_HI, true);

            int rightReserve = 10;
            if (w >= 210) {
                String chapTag = String.format(Locale.ROOT, "CH.%02d / %02d",
                        Math.max(1, chapterNumber), MECHANIC_IDS.length);
                int cw = font.width(chapTag) + 14;
                int cx = x + w - cw - 8;
                int cy = crestY + 1;
                AtlasBatch cGeo = AtlasBatch.begin(g);
                cGeo.chamferOctagonV(cx, cy, cw, 12, 2.0f, 0x33A978D4, 0x20A978D4);
                cGeo.chamferOutline(cx, cy, cw, 12, 2.0f, 0.75f, 0xAAA978D4, 0xCCA978D4, 0x88A978D4);
                cGeo.diamond(cx + 5.0f, cy + 6.0f, 1.5f, 1.5f, COLOR_MECHANICS);
                cGeo.end();
                g.drawString(font, chapTag, cx + 9, cy + 2, 0xFFEDE0FA, false);
                rightReserve = cw + 14;
            }

            int textX = crestX + crestSize + 9;
            int titleMaxW = Math.max(50, x + w - rightReserve - textX);
            int subMaxW = Math.max(50, x + w - 10 - textX);
            Component boldTitle = Component.literal(SleeperModalChrome.truncatePlain(font, title, titleMaxW))
                    .withStyle(Style.EMPTY.withBold(true).withColor(SleeperModalChrome.TEXT_CHAMPAGNE));
            g.drawString(font, boldTitle, textX, crestY + 3, SleeperModalChrome.TEXT_CHAMPAGNE, true);

            String subFull = subtitle + " · " + mechanicId.toUpperCase(Locale.ROOT);
            g.drawString(font, SleeperModalChrome.truncatePlain(font, subFull, subMaxW),
                    textX, crestY + 16, SleeperModalChrome.TEXT_SECONDARY, false);
        }
    }

    // ==================== 16. 地图 JSON 与 AreasSettings 规则提取 ====================

    private record ResolvedMapSpecs(
            List<SpecChip> chips,
            List<String> sceneTasks,
            List<String> disabledTasks,
            List<String> disabledRoles,
            List<StartingItemSpec> initialItems,
            List<String> effects
    ) {
    }

    private ResolvedMapSpecs extractMapSpecs(MapEntry map, MapProfileData profile) {
        JsonObject json = map.json != null ? map.json : new JsonObject();
        AreasSettings settings = null;
        JsonObject settingsObj = null;
        if (json.has("settings") && json.get("settings").isJsonObject()) {
            settingsObj = json.getAsJsonObject("settings");
            try {
                settings = GSON.fromJson(settingsObj, AreasSettings.class);
            } catch (Exception ignored) {
            }
        }

        List<SpecChip> chips = new ArrayList<>();

        // 1) 人数要求（优先使用实时配置/档案覆盖的人数上下限）
        boolean hasPlayerSpec = map.voteMap != null || profile.minPlayers() > 0 || profile.maxPlayers() > 0;
        String playersVal = formatPlayersRange(map.voteMap, profile);
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.players").getString(),
                playersVal, SPEC_INFO, hasPlayerSpec));

        // 2) 适用模式
        String modesVal = map.voteMap != null
                ? gameModesCompactText(map.voteMap.gameModes())
                : Component.translatable("map_intro.spec.modes.all").getString();
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.modes").getString(),
                modesVal, SPEC_INFO, false));

        // 3) 房间数量
        int roomCount = intValue(json, "roomCount", 1);
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.rooms").getString(),
                Component.translatable("map_intro.spec.rooms.val", roomCount).getString(),
                SleeperModalChrome.BRASS, false));

        // 4) 游泳与溺水规则
        boolean canSwim = settings != null
                ? (settings.canSimpleSwim && settings.canUnderWater && settings.allowInDeepWater
                && (settings.canJump || settings.canSwim))
                : boolValue(json, "canSwim", false);
        boolean oxygenDrown = (settings != null && settings.enableOxygenDrowning)
                || boolValue(json, "enableOxygenDrowning", false);
        String swimVal = canSwim
                ? Component.translatable(oxygenDrown ? "map_intro.spec.swim.yes_drown" : "map_intro.spec.swim.yes").getString()
                : Component.translatable("map_intro.spec.swim.no").getString();
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.swim").getString(),
                swimVal, canSwim ? (oxygenDrown ? SPEC_WARN : SPEC_POSITIVE) : SPEC_RESTRICTED, true));

        // 5) 跳跃规则
        boolean canJump = (settings != null && settings.canJump) || boolValue(json, "canJump", false);
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.jump").getString(),
                Component.translatable(canJump ? "map_intro.spec.jump.yes" : "map_intro.spec.jump.no").getString(),
                canJump ? SPEC_POSITIVE : SPEC_RESTRICTED, true));

        // 6) 会议机制
        boolean meetingOn = meetingBoolValue(json, "meetingEnabled", false)
                || (settings != null && settings.meetingEnabled);
        boolean meetingVote = meetingBoolValue(json, "meetingVoteEnabled", false)
                || (settings != null && settings.meetingVoteEnabled);
        boolean bellMeeting = meetingBoolValue(json, "bellMeetingEnabled", false)
                || (settings != null && settings.bellMeetingEnabled);
        String meetingKey;
        int meetingAccent;
        if (meetingOn || bellMeeting) {
            if (bellMeeting && meetingVote) {
                meetingKey = "map_intro.spec.meeting.bell_vote";
            } else if (bellMeeting) {
                meetingKey = "map_intro.spec.meeting.bell_only";
            } else if (meetingVote) {
                meetingKey = "map_intro.spec.meeting.vote";
            } else {
                meetingKey = "map_intro.spec.meeting.discuss";
            }
            meetingAccent = SPEC_POSITIVE;
        } else {
            meetingKey = "map_intro.spec.meeting.off";
            meetingAccent = SPEC_NEUTRAL;
        }
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.meeting").getString(),
                Component.translatable(meetingKey).getString(),
                meetingAccent, meetingOn || bellMeeting));

        // 7) 天气与昼夜
        long time = (settingsObj != null && settingsObj.has("time") && settings != null)
                ? settings.time
                : longValue(json, "time", 18000L);
        boolean dayCycle = (settings != null && settings.daylightCycle) || boolValue(json, "daylightCycle", false);
        boolean snow = (settings != null && settings.snowEnabled) || boolValue(json, "snowEnabled", false);
        boolean sand = (settings != null && settings.sandEnabled) || boolValue(json, "sandEnabled", false);
        String rawWeather = (settingsObj != null && settingsObj.has("weather") && settings != null && settings.weather != null)
                ? settings.weather.name()
                : stringValue(json, "weather", "clear");
        boolean weatherCycle = (settings != null && settings.weatherCycle) || boolValue(json, "weatherCycle", false);

        String timeText = Component.translatable(timeName(time)).getString()
                + (dayCycle ? Component.translatable("map_intro.spec.cycle_suffix").getString() : "");
        String weatherText;
        if (sand) {
            weatherText = Component.translatable("map_intro.spec.weather.sand").getString();
        } else if (snow) {
            weatherText = Component.translatable("map_intro.spec.weather.snow").getString();
        } else if ("clear".equalsIgnoreCase(rawWeather)) {
            weatherText = Component.translatable("map_intro.spec.weather.clear").getString();
        } else {
            weatherText = weatherName(rawWeather).getString();
        }
        if (weatherCycle) {
            weatherText += Component.translatable("map_intro.spec.cycle_suffix").getString();
        }
        boolean specialEnv = snow || sand || !"clear".equalsIgnoreCase(rawWeather) || dayCycle || weatherCycle || time != 18000L;
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.env").getString(),
                timeText + " · " + weatherText,
                specialEnv ? SPEC_INFO : SPEC_NEUTRAL, specialEnv));

        // 8) 雾效距离
        boolean fogEnabled = (settingsObj != null && settingsObj.has("fogEnabled") && settings != null)
                ? settings.fogEnabled
                : boolValue(json, "fogEnabled", true);
        double fogEnd = (settingsObj != null && settingsObj.has("fogEnd") && settings != null)
                ? settings.fogEnd
                : doubleValue(json, "fogEnd", 200.0D);
        String fogVal = !fogEnabled
                ? Component.translatable("map_intro.spec.fog.none").getString()
                : Component.translatable("map_intro.spec.fog.blocks", trimNumber(fogEnd)).getString();
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.fog").getString(),
                fogVal, (!fogEnabled || fogEnd < 80.0D) ? SPEC_WARN : SPEC_NEUTRAL, !fogEnabled || fogEnd < 80.0D));

        // 9) 生存状态栏
        String status = stringValue(json, "mapStatusBar", "NONE");
        if (("NONE".equalsIgnoreCase(status) || status.isBlank())
                && settings != null && settings.mapStatusBar != null) {
            status = settings.mapStatusBar.name();
        }
        boolean hasStatus = status != null && !status.isBlank() && !"NONE".equalsIgnoreCase(status);
        chips.add(new SpecChip(
                Component.translatable("map_intro.spec.status").getString(),
                hasStatus ? statusName(status) : Component.translatable("map_intro.spec.status.none").getString(),
                hasStatus ? SPEC_WARN : SPEC_NEUTRAL, hasStatus));

        // 10) 可选动态参数：小游戏任务 / 非默认重力
        boolean minigameOn = (settings != null && settings.minigameQuestEnabled)
                || boolValue(json, "minigameQuestEnabled", false);
        if (minigameOn) {
            chips.add(new SpecChip(
                    Component.translatable("map_intro.spec.minigame").getString(),
                    Component.translatable("map_intro.spec.minigame.on").getString(),
                    SPEC_POSITIVE, true));
        }

        Double nonDefaultGravity = resolveNonDefaultGravity(json, settingsObj);
        if (nonDefaultGravity != null) {
            boolean low = nonDefaultGravity < 0.08D;
            chips.add(new SpecChip(
                    Component.translatable("map_intro.spec.gravity").getString(),
                    Component.translatable(low ? "map_intro.spec.gravity.low" : "map_intro.spec.gravity.high").getString(),
                    SPEC_WARN, true));
        }

        // 任务与职业集合
        List<String> sceneTasks = extractMappedNames(json, "enableSceneTask", raw -> taskName(raw, true));
        List<String> disabledTasks = extractMappedNames(json, "disabledTasks", raw -> taskName(raw, false));
        List<String> disabledRoles = extractMappedNames(json, "disabledRoles", this::roleName);

        // 开局物品（合并顶层 initialItems 与 settings.initialItems，去重保序）
        List<StartingItemSpec> startingItems = new ArrayList<>();
        Set<String> seenItems = new HashSet<>();
        collectStartingItems(rawStringArray(json, "initialItems"), startingItems, seenItems);
        if (settings != null && settings.initialItems != null) {
            collectStartingItems(settings.initialItems, startingItems, seenItems);
        }

        // 全局环境效果（合并顶层 effect 与 settings.mobEffects，去重保序）
        List<String> effects = new ArrayList<>();
        Set<String> seenEffects = new HashSet<>();
        collectEffects(rawStringArray(json, "effect"), effects, seenEffects);
        if (settings != null && settings.mobEffects != null) {
            collectEffects(settings.mobEffects, effects, seenEffects);
        }

        return new ResolvedMapSpecs(chips, sceneTasks, disabledTasks, disabledRoles, startingItems, effects);
    }

    private static @Nullable Double resolveNonDefaultGravity(JsonObject json, @Nullable JsonObject settingsObj) {
        if (json.has("gravity")) {
            double g = doubleValue(json, "gravity", 0.08D);
            if (Math.abs(g - 0.08D) > 0.0001D) {
                return g;
            }
        }
        if (settingsObj != null && settingsObj.has("gravityModifier")) {
            double gm = doubleValue(settingsObj, "gravityModifier", 0.0D);
            if (Math.abs(gm) > 0.0001D && Math.abs(gm - 0.08D) > 0.0001D) {
                return gm;
            }
        }
        return null;
    }

    private static List<String> rawStringArray(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonArray()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonElement el : json.getAsJsonArray(key)) {
            if (el != null && el.isJsonPrimitive()) {
                out.add(el.getAsString());
            }
        }
        return out;
    }

    private static void collectStartingItems(
            List<String> rawList, List<StartingItemSpec> out, Set<String> seen) {
        for (String raw : rawList) {
            if (raw == null || raw.isBlank() || !seen.add(raw.trim())) continue;
            String[] split = raw.trim().split("[;,]", 2);
            ResourceLocation id = ResourceLocation.tryParse(split[0].trim());
            if (id == null) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) continue;
            int count = split.length > 1 ? Math.max(1, parseInt(split[1], 1)) : 1;
            ItemStack stack = new ItemStack(item, Math.min(99, count));
            String name = TrainHudChrome.cleanPlainText(item.getDescription());
            String label = count > 1
                    ? Component.translatable("map_intro.item.entry", name, count).getString()
                    : name;
            out.add(new StartingItemSpec(stack, label));
        }
    }

    private static void collectEffects(List<String> rawList, List<String> out, Set<String> seen) {
        for (String raw : rawList) {
            if (raw == null || raw.isBlank() || !seen.add(raw.trim())) continue;
            String[] split = raw.trim().split(",", 2);
            ResourceLocation id = ResourceLocation.tryParse(split[0].trim());
            int level = split.length > 1 ? parseInt(split[1], 1) : 1;
            String name = split[0].trim();
            if (id != null) {
                var holder = BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
                if (holder != null) {
                    name = Component.translatable(holder.value().getDescriptionId()).getString();
                }
            }
            out.add(Component.translatable("map_intro.effect.entry", name, level).getString());
        }
    }

    private interface StringMapper {
        String map(String id);
    }

    private static List<String> extractMappedNames(JsonObject json, String key, StringMapper mapper) {
        if (!json.has(key) || !json.get(key).isJsonArray() || json.getAsJsonArray(key).isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray(key)) {
            if (element != null && element.isJsonPrimitive()) {
                names.add(mapper.map(element.getAsString()));
            }
        }
        return names;
    }

    private static String formatPlayersRange(@Nullable MapIntroSyncPayload.VoteMap vm, @NotNull MapProfileData profile) {
        int min = profile.minPlayers() > 0 ? profile.minPlayers() : (vm != null ? vm.minCount() : -1);
        int max = profile.maxPlayers() > 0 ? profile.maxPlayers() : (vm != null ? vm.maxCount() : -1);
        if (vm == null && min <= 0 && max <= 0) {
            return Component.translatable("map_intro.spec.players.unset").getString();
        }
        if (min > 0 && max > 0) {
            return Component.translatable("map_intro.spec.players.range", min, max).getString();
        }
        if (min > 0) {
            return Component.translatable("map_intro.spec.players.min", min).getString();
        }
        if (max > 0) {
            return Component.translatable("map_intro.spec.players.max", max).getString();
        }
        return Component.translatable("map_intro.spec.players.any").getString();
    }

    private static String gameModesCompactText(@Nullable List<String> values) {
        if (values == null || values.isEmpty() || values.stream().allMatch(v -> v == null || v.isBlank())) {
            return Component.translatable("map_intro.spec.modes.all").getString();
        }
        List<String> names = new ArrayList<>();
        for (String value : values) {
            if (value == null || value.isBlank()) continue;
            String path = value.contains(":") ? value.substring(value.indexOf(':') + 1) : value;
            names.add(Component.translatableWithFallback("game_mode.noellesroles." + path,
                    Component.translatableWithFallback("game_mode.starrailexpress." + path, value).getString()).getString());
        }
        if (names.isEmpty()) {
            return Component.translatable("map_intro.spec.modes.all").getString();
        }
        return String.join("/", names);
    }

    // ==================== 17. 绘制工具与静态条目源 ====================

    private static void renderScaledItem(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        g.pose().pushPose();
        try {
            float half = 8.0f * scale;
            // 三轴等比缩放保证 3D 方块法线光照无畸变，反向补偿 Z 偏移确保正交裁剪面安全
            g.pose().translate(x + half, y + half, 0.0f);
            g.pose().scale(scale, scale, scale);
            float zComp = (150.0f / scale) - 150.0f;
            g.pose().translate(-8.0f, -8.0f, zComp);
            g.renderItem(stack, 0, 0);
            g.flush();
        } finally {
            g.pose().popPose();
        }
    }

    private static void drawTextureCover(
            GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int texW, int texH, float alpha) {
        if (w <= 0 || h <= 0 || texW <= 0 || texH <= 0 || alpha <= 0.001f) {
            return;
        }
        float scale = Math.max(w / (float) texW, h / (float) texH);
        int srcW = Math.min(texW, Math.max(1, Math.round(w / scale)));
        int srcH = Math.min(texH, Math.max(1, Math.round(h / scale)));
        int srcX = Math.max(0, (texW - srcW) / 2);
        int srcY = Math.max(0, (texH - srcH) / 2);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1.0f, 1.0f, 1.0f, Mth.clamp(alpha, 0.0f, 1.0f));
        g.blit(tex, x, y, w, h, srcX, srcY, srcW, srcH, texW, texH);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private enum Tab {
        MAP_PROPERTIES, SCENE_BLOCKS, QUEST_BLOCKS, MECHANICS
    }

    private record TabInfo(Tab tab, String labelKey, int color) {
    }

    private static final class MapEntry {
        final String id;
        final JsonObject json;
        final Component name;
        final @Nullable MapIntroSyncPayload.VoteMap voteMap;

        MapEntry(String id, JsonObject json, @Nullable MapIntroSyncPayload.VoteMap voteMap) {
            this.id = id;
            this.json = json;
            this.voteMap = voteMap;
            this.name = mapDisplayName(id, voteMap);
        }
    }

    private static final class Entry {
        final String id;
        final Component name;
        final @Nullable MapEntry map;
        final @Nullable Item item;
        final @Nullable ItemStack itemStack;
        final int chapterNumber;

        private Entry(String id, Component name, @Nullable MapEntry map, @Nullable Item item, int chapterNumber) {
            this.id = id;
            this.name = name;
            this.map = map;
            this.item = item;
            this.itemStack = item != null ? new ItemStack(item) : null;
            this.chapterNumber = chapterNumber;
        }

        static Entry map(MapEntry map, Component name) {
            return new Entry(map.id, name, map, null, 0);
        }

        static Entry item(Item item, Component name) {
            return new Entry(BuiltInRegistries.ITEM.getKey(item).toString(), name, null, item, 0);
        }

        static Entry mechanic(String id, Component name, int chapterNumber) {
            return new Entry(id, name, null, null, chapterNumber);
        }

        boolean sameTarget(@Nullable Entry other) {
            if (other == null || !id.equals(other.id)) {
                return false;
            }
            if ((map != null) != (other.map != null)) {
                return false;
            }
            return Objects.equals(item, other.item);
        }
    }

    private static List<Item> sceneBlockItems() {
        return List.of(
                TMMBlocks.TRIMMED_LANTERN.asItem(),
                TMMBlocks.WALL_LAMP.asItem(),
                TMMBlocks.NEON_PILLAR.asItem(),
                TMMBlocks.NEON_TUBE.asItem()
        );
    }

    private static List<Item> questBlockItems() {
        return List.of(
                Items.BLACK_CONCRETE,
                Items.NOTE_BLOCK,
                Items.LECTERN,
                TMMBlocks.LIGHT_TOILET.asItem(),
                TMMBlocks.DARK_TOILET.asItem(),
                TMMBlocks.WHITE_TRIMMED_BED.asItem(),
                TMMBlocks.RED_TRIMMED_BED.asItem(),
                TMMBlocks.STAINLESS_STEEL_SPRINKLER.asItem(),
                TMMBlocks.GOLD_SPRINKLER.asItem(),
                TMMBlocks.FOOD_PLATTER.asItem(),
                TMMBlocks.DRINK_TRAY.asItem(),
                TMMBlocks.CAMERA.asItem(),
                TMMBlocks.SECURITY_MONITOR.asItem()
        );
    }

    private static Component mapDisplayName(String id, @Nullable MapIntroSyncPayload.VoteMap voteMap) {
        MapProfileData profile = resolveProfile(id);
        if (profile.customDisplayName() != null && !profile.customDisplayName().isBlank()) {
            return translateConfiguredText(profile.customDisplayName());
        }
        if (voteMap != null && voteMap.displayName() != null && !voteMap.displayName().isBlank()) {
            return translateConfiguredText(voteMap.displayName());
        }
        return Component.translatableWithFallback("map." + id + ".name", id);
    }

    private static Component translateConfiguredText(String value) {
        String trimmed = value.trim();
        List<String> candidates = new ArrayList<>();
        candidates.add(trimmed);
        if (trimmed.startsWith("gui.tmm.map_selector.")) {
            candidates.add("gui.sre.map_selector." + trimmed.substring("gui.tmm.map_selector.".length()));
        } else if (trimmed.startsWith("gui.sre.map_selector.")) {
            candidates.add("gui.tmm.map_selector." + trimmed.substring("gui.sre.map_selector.".length()));
        }
        Language language = Language.getInstance();
        for (String key : candidates) {
            String translated = language.getOrDefault(key);
            if (!translated.equals(key)) {
                return Component.literal(translated);
            }
        }
        return Component.literal(trimmed);
    }

    private static String statusName(String value) {
        return switch (value.toUpperCase(Locale.ROOT)) {
            case "COLD", "WARM", "WARMTH" -> Component.translatable("map_intro.status.warmth").getString();
            case "THIRST" -> Component.translatable("map_intro.status.thirst").getString();
            case "HUNGER" -> Component.translatable("map_intro.status.hunger").getString();
            case "POLLUTION" -> Component.translatable("map_intro.status.pollution").getString();
            default -> value;
        };
    }

    private static Component weatherName(String value) {
        return Component.translatableWithFallback("map_intro.weather." + value.toLowerCase(Locale.ROOT), value);
    }

    private static String timeName(long time) {
        long t = Math.floorMod(time, 24000L);
        long[] points = {6000L, 12000L, 18000L, 23000L};
        String[] keys = {"map_intro.time.noon", "map_intro.time.dusk", "map_intro.time.midnight", "map_intro.time.dawn"};
        int best = 0;
        long bestDist = Long.MAX_VALUE;
        for (int i = 0; i < points.length; i++) {
            long dist = Math.min(Math.abs(t - points[i]), 24000L - Math.abs(t - points[i]));
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        return keys[best];
    }

    private static int intValue(JsonObject json, String key, int fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : fallback;
    }

    private static long longValue(JsonObject json, String key, long fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsLong() : fallback;
    }

    private static double doubleValue(JsonObject json, String key, double fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsDouble() : fallback;
    }

    private static boolean boolValue(JsonObject json, String key, boolean fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsBoolean() : fallback;
    }

    private static String stringValue(JsonObject json, String key, String fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
    }

    private static boolean meetingBoolValue(JsonObject json, String key, boolean fallback) {
        if (json.has(key) && json.get(key).isJsonPrimitive()) {
            return json.get(key).getAsBoolean();
        }
        if (json.has("settings") && json.get("settings").isJsonObject()) {
            JsonObject settings = json.getAsJsonObject("settings");
            if (settings.has(key) && settings.get(key).isJsonPrimitive()) {
                return settings.get(key).getAsBoolean();
            }
        }
        return fallback;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static String trimNumber(double value) {
        return Math.abs(value - Math.rint(value)) < 0.0001D
                ? String.valueOf((int) Math.rint(value))
                : String.format(Locale.ROOT, "%.2f", value);
    }

    private String taskName(String id, boolean scene) {
        String normalized = id.toLowerCase(Locale.ROOT);
        if (scene) {
            return Component.translatableWithFallback("scene_task.noellesroles." + normalized,
                    Component.translatableWithFallback("task." + normalized, id).getString()).getString();
        }
        if ("raed_book".equals(normalized)) {
            normalized = "read_book";
        }
        return Component.translatableWithFallback("task." + normalized, id).getString();
    }

    private String roleName(String id) {
        SRERole role = null;
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location != null) {
            role = TMMRoles.getRole(location);
        }
        if (role == null) {
            String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
            for (SRERole candidate : TMMRoles.ROLES.values()) {
                if (candidate.identifier().getPath().equals(path)) {
                    role = candidate;
                    break;
                }
            }
        }
        return role == null ? id : TrainHudChrome.cleanPlainText(role.getName());
    }

    // ==================== 18. 单批次立即模式 2D 矢量四边形提交器 ====================

    private static final class AtlasBatch {
        private final Matrix4f pose;
        private float[] pos = new float[256];
        private int[] col = new int[128];
        private int count;

        private AtlasBatch(GuiGraphics g) {
            g.flush();
            this.pose = new Matrix4f(g.pose().last().pose());
        }

        static AtlasBatch begin(GuiGraphics g) {
            return new AtlasBatch(g);
        }

        void end() {
            if (count == 0) {
                return;
            }
            BufferBuilder builder = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < count; i++) {
                builder.addVertex(pose, pos[i * 2], pos[i * 2 + 1], 0.0f).setColor(col[i]);
            }
            MeshData mesh = builder.build();
            if (mesh == null) {
                return;
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            try {
                BufferUploader.drawWithShader(mesh);
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                RenderSystem.enableCull();
                RenderSystem.disableDepthTest();
                RenderSystem.disableBlend();
            }
        }

        private void v(float x, float y, int argb) {
            if (count == col.length) {
                col = java.util.Arrays.copyOf(col, col.length * 2);
                pos = java.util.Arrays.copyOf(pos, pos.length * 2);
            }
            pos[count * 2] = x;
            pos[count * 2 + 1] = y;
            col[count++] = argb;
        }

        void quad(float x0, float y0, int c0, float x1, float y1, int c1,
                  float x2, float y2, int c2, float x3, float y3, int c3) {
            v(x0, y0, c0);
            v(x1, y1, c1);
            v(x2, y2, c2);
            v(x3, y3, c3);
        }

        void tri(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2) {
            quad(x0, y0, c0, x1, y1, c1, x2, y2, c2, x2, y2, c2);
        }

        void rect(float x0, float y0, float x1, float y1, int c) {
            quad(x0, y0, c, x1, y0, c, x1, y1, c, x0, y1, c);
        }

        void rectV(float x0, float y0, float x1, float y1, int top, int bot) {
            quad(x0, y0, top, x1, y0, top, x1, y1, bot, x0, y1, bot);
        }

        void rectH(float x0, float y0, float x1, float y1, int left, int right) {
            quad(x0, y0, left, x1, y0, right, x1, y1, right, x0, y1, left);
        }

        void rectOutline(float x, float y, float w, float h, float t, int c) {
            line(x, y, x + w, y, t, c);
            line(x + w, y, x + w, y + h, t, c);
            line(x + w, y + h, x, y + h, t, c);
            line(x, y + h, x, y, t, c);
        }

        void line(float x0, float y0, float x1, float y1, float width, int c) {
            float dx = x1 - x0;
            float dy = y1 - y0;
            float len = Mth.sqrt(dx * dx + dy * dy);
            if (len < 1.0e-4f) {
                return;
            }
            float nx = -dy / len * (width * 0.5f);
            float ny = dx / len * (width * 0.5f);
            quad(x0 + nx, y0 + ny, c, x1 + nx, y1 + ny, c, x1 - nx, y1 - ny, c, x0 - nx, y0 - ny, c);
        }

        void diamond(float cx, float cy, float rx, float ry, int c) {
            quad(cx, cy - ry, c, cx + rx, cy, c, cx, cy + ry, c, cx - rx, cy, c);
        }

        void ring(float cx, float cy, float rIn, float rOut, int segs, int c) {
            for (int i = 0; i < segs; i++) {
                float a0 = i * Mth.TWO_PI / segs;
                float a1 = (i + 1) * Mth.TWO_PI / segs;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(cx + c0 * rOut, cy + s0 * rOut, c,
                        cx + c1 * rOut, cy + s1 * rOut, c,
                        cx + c1 * rIn, cy + s1 * rIn, c,
                        cx + c0 * rIn, cy + s0 * rIn, c);
            }
        }

        void chamferOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.min(c, Math.min(w, h) * 0.48f);
            if (k <= 0.1f) {
                rectV(x, y, x + w, y + h, top, bot);
                return;
            }
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w - k, y + h, bot, x + k, y + h, bot);
        }

        void topCrownOctagonV(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.min(c, Math.min(w * 0.45f, h * 0.85f));
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            quad(x + k, y, top, x + w - k, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h, bot, x, y + h, bot);
        }

        void leftSpine(float x, float y, float w, float h, float c, int top, int bot) {
            float k = Math.min(c, Math.min(w, h * 0.45f));
            int upper = TrainHudChrome.lerpColor(top, bot, k / Math.max(1.0f, h));
            int lower = TrainHudChrome.lerpColor(top, bot, (h - k) / Math.max(1.0f, h));
            quad(x + k, y, top, x + w, y, top, x + w, y + k, upper, x, y + k, upper);
            quad(x, y + k, upper, x + w, y + k, upper, x + w, y + h - k, lower, x, y + h - k, lower);
            quad(x, y + h - k, lower, x + w, y + h - k, lower, x + w, y + h, bot, x + k, y + h, bot);
        }

        void chamferOutline(float x, float y, float w, float h, float c, float thickness,
                            int sideColor, int topColor, int botColor) {
            float k = Math.min(c, Math.min(w, h) * 0.48f);
            line(x + k, y, x + w - k, y, thickness, topColor);
            line(x + w - k, y, x + w, y + k, thickness, topColor);
            line(x + w, y + k, x + w, y + h - k, thickness, sideColor);
            line(x + w, y + h - k, x + w - k, y + h, thickness, botColor);
            line(x + w - k, y + h, x + k, y + h, thickness, botColor);
            line(x + k, y + h, x, y + h - k, thickness, botColor);
            line(x, y + h - k, x, y + k, thickness, sideColor);
            line(x, y + k, x + k, y, thickness, topColor);
        }
    }
}

