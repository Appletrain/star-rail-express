// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import io.wifi.starrailexpress.api.SwallowEvents;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.client.RoleViewEvents;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import io.wifi.utils.client.betterrender.FakeHudRenderCallback;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import io.wifi.starrailexpress.contract.client.ClientWeaponEffectEvents;
import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import org.agmas.noellesroles.client.BuiltinRoleVisuals;
import io.wifi.starrailexpress.client.gui.ClientPresentation;
import static org.agmas.noellesroles.init.ModEventsRegister.canThrowItems;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.ClientSkincrawlerState;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.hud.MapStatusBarClientState;
import org.agmas.noellesroles.client.utils.InstinctManager;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem;
import org.agmas.noellesroles.init.SREFumoBlocks;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;
import org.spongepowered.include.com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.text2speech.Narrator;
import dev.doctor4t.ratatouille.client.util.OptionLocker;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import io.wifi.ConfigCompact.ClientConfigEvents;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.cca.SRETrainWorldComponent;
import io.wifi.starrailexpress.client.commandmacro.CommandMacroExecutor;
import io.wifi.starrailexpress.client.data.ClientPlayerDataCache;
import io.wifi.starrailexpress.client.gui.HudStoreRenderer;
import io.wifi.starrailexpress.client.gui.LobbyPlayersRenderer;
import io.wifi.starrailexpress.client.gui.MapDetailsRenderer;
import io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.gui.SecurityCameraHUD;
import io.wifi.starrailexpress.client.gui.StoreRenderer;
import io.wifi.starrailexpress.client.gui.TimeRenderer;
import io.wifi.starrailexpress.client.gui.screen.PlayerStatsScreen;
import io.wifi.starrailexpress.client.gui.screen.WaypointHUD;
import io.wifi.starrailexpress.client.model.GeneralModelLoadingPlugin;
import io.wifi.starrailexpress.client.model.TMMModelLayers;
import io.wifi.starrailexpress.client.render.block_entity.PlaneSmallDoorBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.block_entity.PlateBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.block_entity.SmallDoorBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.block_entity.UpSmallDoorBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.block_entity.WheelBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.block_entity.ZiplineBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.entity.FirecrackerEntityRenderer;
import io.wifi.starrailexpress.client.render.entity.HornBlockEntityRenderer;
import io.wifi.starrailexpress.client.render.entity.NoteEntityRenderer;
import io.wifi.starrailexpress.client.stats.ClientPlayerStatsCache;
import io.wifi.starrailexpress.client.util.ClientScheduler;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.client.util.MyBackgroundAmbience;
import io.wifi.starrailexpress.client.util.TMMItemTooltips;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.entity.FirecrackerEntity;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.GrenadeItem;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.vote.client.VoteClientReceiver;
import io.wifi.starrailexpress.event.AllowItemShowInHand;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import io.wifi.starrailexpress.event.ClientHeldItemSwitchEvent;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.event.client.OnGameStartedClient;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMBlockEntities;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMParticles;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.network.CloseUiPayload;
import io.wifi.starrailexpress.network.IsLobbyConfigPayload;
import io.wifi.starrailexpress.network.JoinSpecGroupPayload;
import io.wifi.starrailexpress.network.OnGameFinishedPayload;
import io.wifi.starrailexpress.network.OnGameStartedPayload;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import io.wifi.starrailexpress.network.PlayerDeathPayload;
import io.wifi.starrailexpress.network.PlayerStatsSyncPayload;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.network.SecurityCameraModePayload;
import io.wifi.starrailexpress.network.ShowSelectedMapUIPayload;
import io.wifi.starrailexpress.network.ShowStatsPayload;
import io.wifi.starrailexpress.network.StaminaSyncS2CPayload;
import io.wifi.starrailexpress.network.SyncMapConfigPayload;
import io.wifi.starrailexpress.network.TriggerScreenEdgeEffectPayload;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import io.wifi.starrailexpress.network.original.AnnounceEndingPayload;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.network.original.GunDropPayload;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import io.wifi.starrailexpress.network.original.SniperScopeStateS2CPayload;
import io.wifi.starrailexpress.network.original.TaskCompletePayload;
import io.wifi.starrailexpress.network.packet.CustomNarratorPacket;
import io.wifi.starrailexpress.network.packet.SyncRoomToPlayerPayload;
import io.wifi.starrailexpress.network.packet.SyncSpecificWaypointVisibilityPacket;
import io.wifi.starrailexpress.network.packet.SyncWaypointVisibilityPacket;
import io.wifi.starrailexpress.network.packet.SyncWaypointsPacket;
import io.wifi.starrailexpress.rules.ChatHudRules;
import io.wifi.starrailexpress.util.HPManager;
import io.wifi.starrailexpress.util.MatrixParticleManager;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import io.wifi.starrailexpress.util.PoisonComponentUtils;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.exmo.sre.EXSREClient;
import net.exmo.sre.mod_whitelist.client.ModWhitelistClient;
import net.exmo.sre.mod_whitelist.client.network.ModWhitelistClientNetworkHandler;
import net.exmo.sre.mod_whitelist.common.network.ModWhitelistConfigPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
public class SREClient implements ClientModInitializer {
    private static float soundLevel = 0f;
    public static boolean hasCustomSkinLoaderAndNeedToWarn = false;
    public static HPManager handParticleManager;
    public static Map<Player, Vec3> particleMap;
    public static Map<UUID, OptionalInt> cachedHighLightMap = new ConcurrentHashMap<>();
    private static boolean previousMyTurn = false;
    private static boolean prevGameRunning;
    public static SREGameWorldComponent gameComponent;
    public static WorldModifierComponent modifierComponent;
    public static AreasWorldComponent areaComponent;
    public static SRETrainWorldComponent trainComponent;
    public static SREPlayerMoodComponent moodComponent;
    public static int intervalTime = 0;
    public static boolean isInLobby = false;
    public static Player cached_player = null;
    public static Narrator narrator = Narrator.getNarrator();
    private static boolean cachedPlayerAliveAndInSurvival;
    private static boolean cachedPlayerSpectatingOrCreative;
    private static boolean cachedPlayerCreative;
    private static boolean cachedPlayerSpectator;
    private static boolean cachedKiller;
    private static boolean cachedUseTrainHud;
    private static boolean cachedCanRenderChatHud = true;
    private static boolean cachedShowDebugHud;
    private static boolean cachedRenderVanillaHud;
    private static boolean cachedRenderVanillaChrome;
    private static boolean cachedLooseEndPenalty = false;
    private static SRERole cachedPlayerRole;
    private static long roleViewRevision = -1;
    public static boolean hideLocalMainHandItemInLayer = false;
    public static boolean hideLocalOffHandItemInLayer = false;
    public static final Map<UUID, Boolean> PLAYER_PSYCHO_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> CLIENT_ROOM_TO_PLAYER = new ConcurrentHashMap<>();
    public static boolean localPlayerPsychoActive = false;

    public static @org.jetbrains.annotations.Nullable Integer getClientRoomNumber(
            @org.jetbrains.annotations.Nullable UUID playerUuid) {
        return playerUuid == null ? null : CLIENT_ROOM_TO_PLAYER.get(playerUuid);
    }

    public static Map<UUID, Integer> getClientRoomMap() {
        return java.util.Collections.unmodifiableMap(CLIENT_ROOM_TO_PLAYER);
    }

    public static void updateClientRoomMap(@org.jetbrains.annotations.Nullable Map<UUID, Integer> data) {
        CLIENT_ROOM_TO_PLAYER.clear();
        if (data != null && !data.isEmpty()) {
            CLIENT_ROOM_TO_PLAYER.putAll(data);
        }
    }

    public static void clearClientRoomMap() {
        CLIENT_ROOM_TO_PLAYER.clear();
    }
    private static ItemStack prevMainHandSnapshot = ItemStack.EMPTY;
    private static ItemStack prevOffHandSnapshot = ItemStack.EMPTY;
    private static int prevSelectedHotbarSlot = -1;
    public static KeyMapping instinctKeybind;
    public static KeyMapping statsKeybind;
    public static KeyMapping skinsKeybind;
    public static KeyMapping manageWaypointsKeybind;
    public static KeyMapping deleteLookedWaypointKeybind;
    private static final ClientKeyEdgeGuard.KeyLatch STATS_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch ROLE_DRAFT_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch MANAGE_WAYPOINTS_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch DELETE_WAYPOINT_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch INSTINCT_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    public static boolean isInstinctToggleEnabled = false;
    public static boolean prevInstinctKeyDown = false;
    private static volatile boolean prevInstinctEnabled = false;
    private static boolean temporaryInstinct;
    private static volatile boolean instinctSuspended;
    private static ResourceLocation lastInstinctRoleId = null;
    private static int lastInstinctModeBucket = -1;
    private static boolean spectatorInstinctHintShown = false;
    private static int spectatorInstinctHintDelay = -1;
    public static float prevInstinctLightLevel = InstinctPolicy.TRUE_DARKNESS_LIGHT_LEVEL;
    public static float instinctLightLevel = InstinctPolicy.TRUE_DARKNESS_LIGHT_LEVEL;
    public static boolean canSeeBarrier() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            if (client.player.isCreative() && NoellesrolesClient.isTaskInstinctEnabled) { return true; }
        }
        return false;
    }
    public static boolean shouldDisableHudAndDebug() {
        Minecraft client = Minecraft.getInstance();
        return (client == null || (client.player != null && !client.player.isCreative() && !client.player.isSpectator()));
    }
    public static boolean checkCustomSkinLoader() {
        final String customSkinLoaderClassName = "customskinloader.CustomSkinLoader";
        boolean result = isClassPresent(customSkinLoaderClassName);
        hasCustomSkinLoaderAndNeedToWarn = result;
        return result;
    }
    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, SRE.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) { return false; }
    }
    public static boolean isPlayerCreative() { return cachedPlayerCreative; }
    private static boolean blockedInventory(Screen screen) {
        return (screen instanceof InventoryScreen || screen instanceof LimitedInventoryScreen)
                && SwallowEvents.isSwallowed(Minecraft.getInstance().player);
    }

    @Override public void onInitializeClient() {
        RoleViewEvents.BLOCK_SCREEN.register(SREClient::blockedInventory);
        CarryEntityClientRuntime.install();
        io.wifi.starrailexpress.contract.client.BlackoutPresentation.install(
                io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting::setLightingPhaseAndHud,
                io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting::reset,
                () -> StatusBarHUD.getInstance().reservedHeight());
        RoleClientAssets.initialize();
        ClientTickEvents.END_CLIENT_TICK.register(client -> OptimizedTextRenderer.INSTANCE.markTickDirty());
        HudRenderCallback.EVENT.register((graphics, tick) -> {
            OptimizedTextRenderer.INSTANCE.beginFrame(graphics);
            try {
                if (FakeHudRenderCallback.EVENT.hasCallbacks() && !Minecraft.getInstance().options.hideGui)
                    FakeHudRenderCallback.EVENT.invoke(new FakeGuiGraphics(graphics), tick);
            } finally {
                OptimizedTextRenderer.INSTANCE.endFrame();
                if (FakeGuiGraphics.trackCount > 0) FakeGuiGraphics.trackCount--;
            }
        });
        io.wifi.starrailexpress.content.ClientItemActions.install(new BuiltinItemActions());
        ClientScheduler.init();
        ClientSkinCache.init();
        RoleAnnouncementTexts.initialize();
        io.wifi.starrailexpress.hat.HatEquipmentApi.registerDefaultOwnerResolvers();
        io.wifi.starrailexpress.contract.client.ClientCosmetics.install(new BuiltinCosmetics());
        io.wifi.starrailexpress.client.mirror.MirrorReflectionManager.init();
        ClientConfigEvents.register();
        new EXSREClient().onInitializeClient();
        ModWhitelistClient.onInitializeClient();
        checkCustomSkinLoader();
        handParticleManager = new HPManager();
        particleMap = new java.util.WeakHashMap<>();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            org.agmas.noellesroles.client.renderer.RenderPlayerCache.unload(entity);
            if (entity instanceof Player player) particleMap.remove(player);
            if (entity instanceof LocalPlayer) {
                SansRenderer.instance.clearPlayer();
                MyBackgroundAmbience.clearAll(Minecraft.getInstance().getSoundManager());
            }
        });
        ModelLoadingPlugin.register(new GeneralModelLoadingPlugin());
        TMMParticles.registerFactories();
        BuiltinItemRendererRegistry.INSTANCE.register(SREFumoBlocks.CUSTOM_PLAYER_PLUSH.asItem(),
                new io.wifi.starrailexpress.client.render.item.CustomPlayerPlushItemRenderer());
        EntityRendererRegistry.register(TMMEntities.SEAT, NoopRenderer::new);
        EntityRendererRegistry.register(TMMEntities.FIRECRACKER, FirecrackerEntityRenderer::new);
        EntityRendererRegistry.register(TMMEntities.GRENADE, io.wifi.starrailexpress.client.render.entity.GrenadeRenderer::new);
        EntityRendererRegistry.register(TMMEntities.STICKY_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(TMMEntities.TIMED_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(TMMEntities.NOTE, NoteEntityRenderer::new);
        EntityRendererRegistry.register(TMMEntities.ZIPLINE_RIDER, NoopRenderer::new);
        TMMModelLayers.initialize();
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(), TMMBlocks.STAINLESS_STEEL_VENT_HATCH,
                TMMBlocks.DARK_STEEL_VENT_HATCH, TMMBlocks.TARNISHED_GOLD_VENT_HATCH, TMMBlocks.METAL_SHEET_WALKWAY,
                TMMBlocks.STAINLESS_STEEL_LADDER, TMMBlocks.COCKPIT_DOOR, TMMBlocks.METAL_SHEET_DOOR,
                TMMBlocks.GOLDEN_GLASS_PANEL, TMMBlocks.CULLING_GLASS, TMMBlocks.STAINLESS_STEEL_WALKWAY,
                TMMBlocks.DARK_STEEL_WALKWAY, TMMBlocks.PANEL_STRIPES, TMMBlocks.RAIL_BEAM, TMMBlocks.TRIMMED_RAILING_POST,
                TMMBlocks.DIAGONAL_TRIMMED_RAILING, TMMBlocks.TRIMMED_RAILING, TMMBlocks.TRIMMED_EBONY_STAIRS,
                TMMBlocks.WHITE_LOUNGE_COUCH, TMMBlocks.WHITE_OTTOMAN, TMMBlocks.WHITE_TRIMMED_BED, TMMBlocks.BLUE_LOUNGE_COUCH,
                TMMBlocks.GREEN_LOUNGE_COUCH, TMMBlocks.BAR_STOOL, TMMBlocks.WALL_LAMP, TMMBlocks.SMALL_BUTTON,
                TMMBlocks.ELEVATOR_BUTTON, TMMBlocks.STAINLESS_STEEL_SPRINKLER, TMMBlocks.GOLD_SPRINKLER, TMMBlocks.GOLD_ORNAMENT,
                TMMBlocks.WHEEL, TMMBlocks.RUSTED_WHEEL, TMMBlocks.BARRIER_PANEL, TMMBlocks.FOOD_PLATTER, TMMBlocks.DRINK_TRAY,
                TMMBlocks.LIGHT_BARRIER, TMMBlocks.HORN);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.translucent(), TMMBlocks.RHOMBUS_GLASS, TMMBlocks.PRIVACY_GLASS_PANEL,
                TMMBlocks.CULLING_BLACK_HULL, TMMBlocks.CULLING_WHITE_HULL, TMMBlocks.HULL_GLASS, TMMBlocks.RHOMBUS_HULL_GLASS);
        CustomModelProvider customModelProvider = new CustomModelProvider();
        ModelLoadingPlugin.register(customModelProvider);
        BlockEntityRenderers.register(TMMBlockEntities.SMALL_GLASS_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/small_glass_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.SMALL_WOOD_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/small_wood_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.ANTHRACITE_STEEL_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/anthracite_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.KHAKI_STEEL_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/khaki_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.MAROON_STEEL_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/maroon_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.MUNTZ_STEEL_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/muntz_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.NAVY_STEEL_DOOR,
                ctx -> new SmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/navy_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.WHEEL,
                ctx -> new WheelBlockEntityRenderer(SRE.watheId("textures/entity/wheel.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.RUSTED_WHEEL,
                ctx -> new WheelBlockEntityRenderer(SRE.watheId("textures/entity/rusted_wheel.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.BEVERAGE_PLATE, PlateBlockEntityRenderer::new);
        BlockEntityRenderers.register(TMMBlockEntities.PLANE_GLASS_DOOR,
                ctx -> new PlaneSmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/small_glass_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.PLANE_WOOD_DOOR,
                ctx -> new PlaneSmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/small_wood_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.PLANE_STEEL_DOOR,
                ctx -> new PlaneSmallDoorBlockEntityRenderer(SRE.id("textures/item/doors/up_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.UP_GLASS_DOOR,
                ctx -> new UpSmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/small_glass_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.UP_WOOD_DOOR,
                ctx -> new UpSmallDoorBlockEntityRenderer(SRE.watheId("textures/entity/small_wood_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.UP_STEEL_DOOR,
                ctx -> new UpSmallDoorBlockEntityRenderer(SRE.id("textures/item/doors/up_steel_door.png"), ctx));
        BlockEntityRenderers.register(TMMBlockEntities.HORN, HornBlockEntityRenderer::new);
        BlockEntityRenderers.register(TMMBlockEntities.ZIPLINE, ZiplineBlockEntityRenderer::new);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client ->
                io.wifi.starrailexpress.contract.client.PsychoAmbience.install(TMMSounds.AMBIENT_PSYCHO_DRONE,
                        player -> gameComponent != null && (gameComponent.isPsychoActive()
                                || (gameComponent.isRunning() && GameUtils.isPlayerAliveAndSurvival(player)
                                    && gameComponent.hasAudioFlag(SREGameWorldComponent.AUDIO_FLAG_PHANTOM_DRONE))),
                        (sound, plays) -> AmbienceUtil.registerBackgroundAmbience(
                                new BackgroundAmbience(sound, player -> plays.test(player)
                                        && io.wifi.starrailexpress.api.role.RoleClient.allowAmbience(sound.getLocation()), 20))));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(TMMSounds.AMBIENT_TRAIN_INSIDE, SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && !SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("train"), 0.25f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(TMMSounds.AMBIENT_TRAIN_OUTSIDE, SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("train"), 0.6f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.WIND,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("wind"), 0.6f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.SAND_STORM,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("sand_storm"), 0.6f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.SNOW_STORM,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("snow_storm"), 0.6f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.CIRCUS_INDOOR,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && !SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("circus"), 0.25f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.CIRCUS_BACKGROUND,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("circus"), 0.6f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.FLOWER_OUTDOOR,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("flower_sea"), 0.6f, 20, 10));
        AmbienceUtil.registerBackgroundAmbience(new MyBackgroundAmbience(org.agmas.noellesroles.init.NRSounds.MUSIC_INDOOR,
                SoundSource.AMBIENT,
                (player) -> gameComponent != null && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                        && gameComponent.isOutsideSoundsAvailable() && isTrainMoving() && !SRE.isSkyVisible(player)
                        && gameComponent.getSceneOutsideSoundType().equals("indoor_music"), 0.25f, 20, 10));
        SRERoleWorldComponent.onClientResult(result -> {
            RoundTextRenderer.lastRole.clear();
            RoundTextRenderer.lastRole.putAll(result);
        });
        ClientTickEvents.START_WORLD_TICK.register(clientWorld -> {
            var view = SRERoleWorldComponent.KEY.get(clientWorld);
            if (view.incompatibleView()) {
                var connection = Minecraft.getInstance().getConnection();
                if (connection != null) connection.getConnection().disconnect(
                        Component.translatable("sre.disconnect.role_view_version", SRERoleWorldComponent.VIEW_VERSION));
                return;
            }
            if (gameComponent != SREGameWorldComponent.KEY.get(clientWorld)) roleViewRevision = -1;
            gameComponent = SREGameWorldComponent.KEY.get(clientWorld);
            if (roleViewRevision != view.viewRevision()) {
                roleViewRevision = view.viewRevision();
                cachedHighLightMap.clear();
            }
            modifierComponent = WorldModifierComponent.KEY.get(clientWorld);
            areaComponent = AreasWorldComponent.KEY.get(clientWorld);
            trainComponent = SRETrainWorldComponent.KEY.get(clientWorld);
            moodComponent = SREPlayerMoodComponent.KEY.get(Minecraft.getInstance().player);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((a, b) -> {
            gameComponent = null;
            modifierComponent = null;
            areaComponent = null;
            trainComponent = null;
            moodComponent = null;
            cached_player = null;
            cachedPlayerRole = null;
            roleViewRevision = -1;
            RoundTextRenderer.lastRole.clear();
            if (particleMap != null) particleMap.clear();
            cachedHighLightMap.clear();
            PLAYER_PSYCHO_CACHE.clear();
            clearClientRoomMap();
            resetInstinctState();
            SecurityMonitorBlock.resetClientState();
            io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting.reset();
        });
        OptionLocker.overrideOption("gamma", 0d);
        if (getLockedRenderDistance(SREConfig.isUltraPerfMode()) != null) {
            OptionLocker.overrideOption("renderDistance", getLockedRenderDistance(SREConfig.isUltraPerfMode()));
        }
        OptionLocker.overrideOption("showSubtitles", false);
        OptionLocker.overrideOption("autoJump", false);
        OptionLocker.overrideOption("renderClouds", CloudStatus.OFF);
        OptionLocker.overrideSoundCategoryVolume("music", 0.0);
        OptionLocker.overrideSoundCategoryVolume("record", 0.1);
        OptionLocker.overrideSoundCategoryVolume("weather", 1.0);
        OptionLocker.overrideSoundCategoryVolume("block", 1.0);
        OptionLocker.overrideSoundCategoryVolume("hostile", 1.0);
        OptionLocker.overrideSoundCategoryVolume("neutral", 1.0);
        OptionLocker.overrideSoundCategoryVolume("player", 1.0);
        OptionLocker.overrideSoundCategoryVolume("ambient", 1.0);
        OptionLocker.overrideSoundCategoryVolume("voice", 1.0);
        VoteClientReceiver.register();
        StreamingSpectatorClient.register();
        ClientPlayNetworking.registerGlobalReceiver(SecurityCameraModePayload.ID, new SecurityCameraModePayload.ClientReceiver());
        ClientPlayNetworking.registerGlobalReceiver(IsLobbyConfigPayload.ID, (payload, context) -> {
            SREClient.isInLobby = payload.isLobby();
            SRE.isLobby = payload.isLobby();
            if (payload.isLobby()) {
                context.client().execute(SREClient::clearClientRoomMap);
            }
            LoggerFactory.getLogger(this.getClass()).info("Is Lobby status: " + (SREClient.isInLobby ? "Yes" : "No"));
        });
        TMMItemTooltips.addTooltips();
        AllowOtherCameraType.EVENT.register((original, localPlayer) -> {
            if (SecurityMonitorBlock.isInSecurityMode()) { return AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK; }
            return AllowOtherCameraType.ReturnCameraType.NO_CHANGE;
        });
        ClientHeldItemSwitchEvent.EVENT.register((player, mainHand, offHand) -> {
            hideLocalMainHandItemInLayer = isHandHiddenByEvent(player, mainHand, true);
            hideLocalOffHandItemInLayer = isHandHiddenByEvent(player, offHand, false);
        });
        ItemTooltipCallback.EVENT.register((itemStack, tooltipContext, tooltipFlag, list) -> {
                    if (canThrowItems.contains(itemStack.getItem())) {
                        list.add(Component.translatable("starrailexpress.tip.can_thrown"));
                    }
                    if (TMMItems.INVISIBLE_ITEMS.contains(itemStack.getItem())) {
                        list.add(Component.translatable("starrailexpress.tip.invisible").withStyle(ChatFormatting.GRAY));
                    }
                });
        ClientTickEvents.START_WORLD_TICK.register(clientWorld -> {
            final var client = Minecraft.getInstance();
            if (client == null || client.player == null || SREClient.gameComponent == null) { return; }
            final LocalPlayer player = client.player;
            {
                if (SecurityMonitorBlock.isInSecurityMode()) {
                    boolean keycode = Minecraft.getInstance().options.keyShift.isDown();
                    if (client.screen != null || keycode) {
                        SecurityMonitorBlock.setSecurityMode(false);
                        Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                    }
                }
            }
            refreshPlayerInstinctStateCache(player);
            boolean gameRunningNow = gameComponent.isRunning();
            ResourceLocation currentRoleId = cachedPlayerRole != null ? cachedPlayerRole.identifier() : null;
            boolean spectatorForLight = isSpectatorForInstinctLight(player);
            boolean swallowed = gameRunningNow && SwallowEvents.isSwallowed(player);
            if (swallowed && blockedInventory(client.screen)) client.screen.onClose();
            if (swallowed != instinctSuspended) {
                instinctSuspended = swallowed;
                cachedHighLightMap.clear();
            }
            int currentModeBucket = InstinctPolicy.modeBucket(player.isCreative(), spectatorForLight, swallowed);
            boolean contextChanged = gameRunningNow != prevGameRunning
                    || !java.util.Objects.equals(currentRoleId, lastInstinctRoleId)
                    || currentModeBucket != lastInstinctModeBucket;
            if (contextChanged) {
                resetInstinctState(player);
                lastInstinctRoleId = currentRoleId;
                lastInstinctModeBucket = currentModeBucket;
                updateInstinctCache(client);
            }
            prevInstinctLightLevel = instinctLightLevel;
            boolean isKeyDown = instinctKeybind != null && instinctKeybind.isDown();
            boolean toggled;
            if (!client.isWindowActive()) {
                boolean keyHeld = instinctKeybind != null
                        && (instinctKeybind.isDown() || ClientKeyEdgeGuard.isPhysicallyDown(client, instinctKeybind));
                if (keyHeld) {
                    INSTINCT_KEY_LATCH.suppressUntilRelease(instinctKeybind);
                } else {
                    ClientKeyEdgeGuard.drainClicks(instinctKeybind);
                    INSTINCT_KEY_LATCH.reset();
                }
                isKeyDown = false;
                toggled = false;
            } else {
                toggled = INSTINCT_KEY_LATCH.consumeRisingEdge(client, instinctKeybind);
            }
            // Consume edges during captivity without changing the saved toggle or temporary grant.
            if (!swallowed) {
                boolean granted = gameRunningNow && isPlayerAliveAndInSurvival()
                        && RoleViewEvents.GRANT_INSTINCT.invoker().active(player);
                // A newly unlocked vision starts active. Subsequent key presses use the usual toggle.
                if (granted && !temporaryInstinct) isInstinctToggleEnabled = true;
                temporaryInstinct = granted;
            }
            boolean canUseInstinct = resolveCanUseInstinct(player);
            boolean aliveInSurvival = isPlayerAliveAndInSurvival();
            boolean spectatingOrCreative = isPlayerSpectatingOrCreative();
            boolean holdingSpecialItem = aliveInSurvival && !player.isSpectator() && !player.isCreative()
                    && isHoldSpecialItem.test(player);
            isInstinctToggleEnabled = InstinctPolicy.nextToggleState(
                    isInstinctToggleEnabled, toggled, canUseInstinct, aliveInSurvival, spectatingOrCreative,
                    holdingSpecialItem, swallowed);
            prevInstinctKeyDown = isKeyDown;
            boolean instinctEnabledNow = SREClient.isInstinctEnabled();
            if (toggled || instinctEnabledNow != prevInstinctEnabled) {
                updateInstinctCache(client);
            }
            prevInstinctEnabled = instinctEnabledNow;
            if (!gameRunningNow) {
                resetSpectatorInstinctHint();
            } else {
                boolean hintEligible = !SRE.isLobby
                        && currentModeBucket == 1
                        && !instinctEnabledNow
                        && instinctKeybind != null
                        && getDeathPenaltyType(player) == 0
                        && !HudVisibilityGate.suppressed(HudVisibilityGate.Layer.INSTINCT)
                        && BuiltinRoleVisuals.instinctOverride(player) == null;
                spectatorInstinctHintDelay = InstinctPolicy.stepSpectatorHintDelay(
                        spectatorInstinctHintDelay, hintEligible, spectatorInstinctHintShown);
                if (spectatorInstinctHintDelay == 0) {
                    spectatorInstinctHintShown = true;
                    spectatorInstinctHintDelay = -1;
                    player.displayClientMessage(
                            Component.translatable("message.starrailexpress.spectator.instinct_hint",
                                    instinctKeybind.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW))
                                    .withStyle(ChatFormatting.GRAY),
                            true);
                }
            }
            instinctLightLevel = InstinctPolicy.stepLightLevel(
                    instinctLightLevel,
                    instinctEnabledNow && SREClient.hasInstinctNightVision(),
                    spectatorForLight,
                    player.isCreative());
            if (gameComponent == null)
                return;
            if (!prevGameRunning && gameComponent.isRunning()) { Minecraft.getInstance().player.getInventory().selected = 8; }
            if (prevGameRunning && !gameComponent.isRunning()) { net.exmo.sre.camera.client.AdvancedCameraDirector.clear(); }
            prevGameRunning = gameComponent.isRunning();
            SREGameWorldComponent component = SREGameWorldComponent.KEY.get(clientWorld);
            if (component.getFade() > 0) {
                Minecraft.getInstance().getSoundManager().updateSourceVolume(SoundSource.MASTER,
                        Mth.map(component.getFade(), 0, GameConstants.FADE_TIME, soundLevel, 0));
            } else {
                Minecraft.getInstance().getSoundManager().updateSourceVolume(SoundSource.MASTER, soundLevel);
                soundLevel = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
            }
            if (player != null) {
                StoreRenderer.tick();
                HudStoreRenderer.tick();
                TimeRenderer.tick();
                StaminaRenderer.tick();
            }
        });
        intervalTime = new Random().nextInt(0, 200);
        ClientTickEvents.END_CLIENT_TICK.register((client) -> {
            io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting.onClientTick(client);
            if (client.level == null || gameComponent == null)
                return;
            LocalPlayer player = client.player;
            cached_player = player;
            if (player == null) {
                localPlayerPsychoActive = false;
                PLAYER_PSYCHO_CACHE.clear();
                prevMainHandSnapshot = ItemStack.EMPTY;
                prevOffHandSnapshot = ItemStack.EMPTY;
                prevSelectedHotbarSlot = -1;
                hideLocalMainHandItemInLayer = false;
                hideLocalOffHandItemInLayer = false;
            } else {
                int INTERVAL = 5;
                if (SREConfig.isUltraPerfMode())
                    INTERVAL = 20;
                if (client.level.getGameTime() % INTERVAL == 0) { updateInstinctCache(client); }
                updateHudApiCache(client);
                localPlayerPsychoActive = SREPlayerPsychoComponent.KEY.get(player).getPsychoTicks() > 0;
                PLAYER_PSYCHO_CACHE.put(player.getUUID(), localPlayerPsychoActive);
                if (client.level != null) {
                    for (Player levelPlayer : client.level.players()) {
                        PLAYER_PSYCHO_CACHE.put(levelPlayer.getUUID(),
                                SREPlayerPsychoComponent.KEY.get(levelPlayer).getPsychoTicks() > 0);
                    }
                }
                ItemStack mainHand = player.getMainHandItem();
                ItemStack offHand = player.getOffhandItem();
                int selectedHotbarSlot = player.getInventory().selected;
                boolean mainHandChanged = selectedHotbarSlot != prevSelectedHotbarSlot
                        || !ItemStack.isSameItemSameComponents(mainHand, prevMainHandSnapshot);
                boolean offHandChanged = !ItemStack.isSameItemSameComponents(offHand, prevOffHandSnapshot);
                if (mainHandChanged || offHandChanged) {
                    prevMainHandSnapshot = mainHand.copy();
                    prevOffHandSnapshot = offHand.copy();
                    prevSelectedHotbarSlot = selectedHotbarSlot;
                    ClientHeldItemSwitchEvent.EVENT.invoker().onSwitch(player, mainHand, offHand);
                }
            }
            if (gameComponent != null) {
                if (gameComponent.isRunning()) {
                    if (client != null && client.player != null) {
                        if (GameUtils.isPlayerSpectator(client.player)) {
                            intervalTime++;
                            if (intervalTime >= 30 * 10) {
                                if (TrainVoicePlugin.CLIENT_API != null) {
                                    if (!TrainVoicePlugin.CLIENT_API.isDisconnected()) {
                                        if (TrainVoicePlugin.CLIENT_API.getGroup() == null) {
                                            ClientPlayNetworking.send(new JoinSpecGroupPayload(true));
                                        }
                                    }
                                }
                                intervalTime = 0;
                            }
                        }
                    }
                }
            }
            SREClient.handParticleManager.tick();
            RoundTextRenderer.tick();
            net.exmo.sre.subtitle.client.SubtitleHUD.INSTANCE.tick();
        });
        SyncMapConfigPayload.registerReceiver();
        ClientPlayNetworking.registerGlobalReceiver(
                io.wifi.starrailexpress.shop.network.ShopPriceHandshakeS2CPayload.TYPE, (payload, context) -> {
                    String hash = payload.hash();
                    context.client().execute(() -> {
                        if (!io.wifi.starrailexpress.shop.client.ShopPriceClientCache.handleHandshake(hash)) {
                            ClientPlayNetworking.send(new io.wifi.starrailexpress.shop.network.ShopPriceRequestC2SPayload(hash));
                        }
                    });
                });
        ClientPlayNetworking.registerGlobalReceiver(
                io.wifi.starrailexpress.shop.network.ShopPriceDataS2CPayload.TYPE, (payload, context) -> {
                    String hash = payload.hash();
                    byte[] data = payload.data();
                    context.client().execute(
                            () -> io.wifi.starrailexpress.shop.client.ShopPriceClientCache.handleData(hash, data));
                });
        ClientPlayNetworking.registerGlobalReceiver(CustomNarratorPacket.ID, (payload, context) -> {
            Component content1 = payload.content();
            String content = content1.getString();
            boolean shouldInterrupt = payload.shouldInterrupt();
            if (narrator == null)
                return;
            if (!content.isBlank()) {
                narrator.say(content, shouldInterrupt);
            } else {
                if (narrator.active()) { narrator.clear(); }
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            clearClientRoomMap();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            net.exmo.sre.camera.client.AdvancedCameraDirector.clear();
            ClientSkincrawlerState.clearAll();
            net.exmo.sre.subtitle.client.SubtitleHUD.INSTANCE.clear();
            ClientPlayerStatsCache.clear();
            MyBackgroundAmbience.clearAll(client.getSoundManager());
            ClientPlayerDataCache.clear();
            ClientScheduler.clear();
            RoundTextRenderer.clearCache();
            net.exmo.sre.record.client.ClientMatchRecordCache.clear();
            net.exmo.sre.meeting.client.MeetingClientHandler.reset();
            org.agmas.noellesroles.voice.VoiceEffectsOpenALPlugin.cleanupAll();
            org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin.cleanupAll();
        }));
        TriggerScreenEdgeEffectPayload.registerReceiver();
        RemoveStatusBarPayload.registerReceiver();
        TriggerStatusBarPayload.registerReceiver();
        ClientPlayNetworking.registerGlobalReceiver(ShootMuzzleS2CPayload.ID, (payload, context) -> {
            Minecraft client = context.client();
            client.execute(() -> {
                if (client.level == null || client.player == null)
                    return;
                Entity entity = client.level.getEntity(payload.shooterId());
                if (!(entity instanceof Player shooter))
                    return;
                if (client.player != context.player()) return;
                ClientWeaponEffectEvents.SHOT.invoker().fired(shooter);
                if (shooter.getId() == client.player.getId() && client.options.getCameraType() == CameraType.FIRST_PERSON)
                    return;
                Vec3 muzzlePos = MatrixParticleManager.muzzlePosForPlayer$get(shooter);
                if (muzzlePos != null && !ClientWeaponEffectEvents.MUZZLE_EFFECT.invoker().handled(shooter, muzzlePos))
                    client.level.addParticle(TMMParticles.GUNSHOT, muzzlePos.x, muzzlePos.y, muzzlePos.z, 0, 0, 0);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SniperScopeStateS2CPayload.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                if (!payload.scopeAttached()) { ScopeOverlayRenderer.setInScopeView(false); }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PoisonComponentUtils.PoisonOverlayPayload.ID,
                new PoisonComponentUtils.PoisonOverlayPayload.Receiver());
        ClientPlayNetworking.registerGlobalReceiver(GunDropPayload.ID, new GunDropPayload.Receiver());
        ClientPlayNetworking.registerGlobalReceiver(AnnounceWelcomePayload.ID, (payload, context) -> {
            if (payload.role() == null)
                return;
            var res = ResourceLocation.tryParse(payload.role());
            RoleAnnouncementTexts.RoleAnnouncementText announcementText = null;
            if (res != null) {
                announcementText = RoleAnnouncementTexts.getFromId(res);
                if (announcementText == null) {
                    announcementText = RoleAnnouncementTexts.getFromName(res.getPath());
                }
                if (announcementText == null) {
                    announcementText = RoleAnnouncementTexts.getOrCreate(res);
                }
            } else {
                announcementText = RoleAnnouncementTexts.getFromName(payload.role());
            }
            if (announcementText == null) {
                LoggerFactory.getLogger(this.getClass())
                        .error("Unable to get announcement Text for '" + payload.role() + "' (" + res
                                + "). Available: ");
                return;
            }
            RoundTextRenderer.startWelcome(announcementText, payload.killers(), payload.targets());
        });
        ClientPlayNetworking.registerGlobalReceiver(AnnounceEndingPayload.ID, (payload, context) -> {
            RoundTextRenderer.startEnd();
        });
        ClientPlayNetworking.registerGlobalReceiver(TaskCompletePayload.ID, new TaskCompletePayload.Receiver());
        ClientPlayNetworking.registerGlobalReceiver(PlayerStatsSyncPayload.ID, (payload, context) -> context.client()
                .execute(() -> ClientPlayerStatsCache.update(payload.playerUuid(), payload.json())));
        ClientPlayNetworking.registerGlobalReceiver(PlayerDataPartSyncPayload.ID,
                (payload, context) -> context.client().execute(() -> ClientPlayerDataCache.update(payload.playerUuid(),
                        payload.part(), payload.json(), payload.updatedAt())));
        ClientPlayNetworking.registerGlobalReceiver(ShowStatsPayload.ID, (payload, context) -> {
            UUID targetPlayerUuid = payload.targetPlayerUuid();
            context.client().execute(() -> {
                if (SREClient.gameComponent.fade <= 0) {
                    context.client().execute(() -> {
                        context.client().setScreen(new PlayerStatsScreen(targetPlayerUuid));
                    });
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(StaminaSyncS2CPayload.ID, (payload, context) -> {
            var connection = context.client().getConnection();
            context.client().execute(() -> {
                if (connection == null || context.client().getConnection() != connection || !connection.getConnection().isConnected()) {
                    return;
                }
                if (context.client().player instanceof PlayerStaminaGetter staminaGetter) {
                    staminaGetter.starrailexpress$applySyncedStamina(payload.stamina(), payload.exhausted());
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OnGameFinishedPayload.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                resetInstinctState();
                clearClientRoomMap();
                if (context.client().player instanceof PlayerStaminaGetter staminaGetter) {
                    staminaGetter.starrailexpress$applySyncedStamina(-1f, false);
                }
            });
            MapStatusBarClientState.set(MapStatusBarType.NONE, 20, 20);
            OnGameFinishedClient.EVENT.invoker().gameFinished();
        });
        ClientPlayNetworking.registerGlobalReceiver(OnGameStartedPayload.TYPE, (payload, context) -> {
            context.client().execute(SREClient::resetInstinctState);
            context.client().execute(() -> {
                if (context.client().player instanceof PlayerStaminaGetter staminaGetter) {
                    staminaGetter.starrailexpress$setStaminaExhausted(false);
                }
            });
            MapStatusBarClientState.set(MapStatusBarType.NONE, 20, 20);
            OnGameStartedClient.EVENT.invoker().gameStarted();
        });
        ClientPlayNetworking.registerGlobalReceiver(SyncRoomToPlayerPayload.ID, (payload, context) -> {
            Map<UUID, Integer> data = payload.data();
            Map<UUID, Integer> snapshot = (data == null || data.isEmpty()) ? Map.of() : Map.copyOf(data);
            context.client().execute(() -> {
                updateClientRoomMap(snapshot);
                if (!Minecraft.getInstance().isSingleplayer()) {
                    SRE.LOGGER.info("Sync RoomToPlayer info from server.");
                    GameUtils.roomToPlayer.clear();
                    GameUtils.roomToPlayer.putAll(snapshot);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ModWhitelistConfigPayload.ID, (payload, context) -> {
            ModWhitelistClientNetworkHandler.handleModWhitelistConfigPayload(payload, context);
            ModWhitelistClientNetworkHandler.sendModWhitelistPayload();
        });
        net.exmo.sre.mod_whitelist.client.network.JarAuthClientHandler.register();
        net.exmo.sre.meeting.client.MeetingClientHandler.register();
        net.exmo.sre.meeting.client.MeetingHud.register();
        net.exmo.sre.meeting.client.MeetingReportClientHandler.register();
        ClientPlayNetworking.registerGlobalReceiver(ShowSelectedMapUIPayload.ID, (payload, context) -> {});
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.OpenBackpackScreenPayload.ID,
                (payload, context) -> context.client().execute(() -> context.client()
                        .setScreen(new io.wifi.starrailexpress.client.gui.screen.BackpackScreen((Screen) null))));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.RoleRosterSyncPayload.ID,
                (payload, context) -> io.wifi.starrailexpress.client.data.ClientRoleRosterCache.update(payload.json()));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.sponsor.SponsorListPayload.ID,
                (payload, context) -> io.wifi.starrailexpress.client.data.ClientSponsorCache.update(payload.names()));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.OpenRoleRosterScreenPayload.ID,
                (payload, context) -> context.client().execute(() -> context.client().setScreen(payload.admin()
                        ? new io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterEditScreen()
                        : new io.wifi.starrailexpress.client.gui.screen.roster.RoleRosterViewScreen())));
        ClientPlayNetworking.registerGlobalReceiver(CloseUiPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                io.wifi.starrailexpress.client.gui.screen.gamemode.ClientRoleDraftState.clear();
                context.client().setScreen(null);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(
                io.wifi.starrailexpress.network.gamemode.RoleDraftSyncS2CPayload.ID,
                (payload, context) -> context.client().execute(() ->
                        io.wifi.starrailexpress.client.gui.screen.gamemode.ClientRoleDraftState.handleSync(
                                context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(PlayerDeathPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                NoellesrolesClient.isTaskInstinctEnabled = false;
                resetInstinctState();
                if (context.client().player instanceof PlayerStaminaGetter staminaGetter) {
                    staminaGetter.starrailexpress$applySyncedStamina(-1f, false);
                }
            });
        });
        io.wifi.starrailexpress.client.network.EntityInteractionBlockClientNetwork.register();
        io.wifi.starrailexpress.client.network.MinigameQuestClientNetwork.register();
        io.wifi.starrailexpress.client.network.TicketOfficeClientNetwork.register();
        io.wifi.starrailexpress.client.network.EffectGeneratorClientNetwork.register();
        ClientPlayNetworking.registerGlobalReceiver(net.exmo.sre.client.chat.OpenChatDialoguePayload.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        net.exmo.sre.client.chat.ChatDialogueData data = net.exmo.sre.client.chat.ChatDialogueData.GSON.fromJson(
                                        payload.dialogueJson(), net.exmo.sre.client.chat.ChatDialogueData.class);
                        context.client().setScreen(new net.exmo.sre.client.chat.ChatDialogueScreen(
                                        data, payload.targetEntityId()));
                    });
                });
        ClientPlayNetworking.registerGlobalReceiver(net.exmo.sre.camera.AdvancedCameraPayload.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        if (payload.clear()) {
                            net.exmo.sre.camera.client.AdvancedCameraDirector.clear();
                        } else { net.exmo.sre.camera.client.AdvancedCameraDirector.play(payload.json()); }
                    });
                });
        ClientPlayNetworking.registerGlobalReceiver(net.exmo.sre.subtitle.SubtitleS2CPayload.ID, (payload, context) -> {
                    context.client().execute(() -> {
                        net.exmo.sre.subtitle.client.SubtitleHUD.INSTANCE.enqueueFromPacket(payload.mainText(), payload.subText(),
                                payload.durationTicks(), payload.color(), payload.typewriter(), payload.screenPosition(),
                                payload.showBackground());
                    });
                });
        instinctKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping("key." + SRE.MOD_ID + ".instinct",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "category." + SRE.MOD_ID + ".keybinds"));
        statsKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping("key." + SRE.MOD_ID + ".stats",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "category." + SRE.MOD_ID + ".keybinds"));
        skinsKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping("key." + SRE.MOD_ID + ".skins",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "category." + SRE.MOD_ID + ".keybinds"));
        manageWaypointsKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping("key." + SRE.MOD_ID + ".manage_waypoints",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "category." + SRE.MOD_ID + ".keybinds"));
        deleteLookedWaypointKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key." + SRE.MOD_ID + ".delete_looked_waypoint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN,
                "category." + SRE.MOD_ID + ".keybinds"));
        InputHandler.initialize();
        CommandMacroExecutor.initialize();
        HudRenderCallback.EVENT.register((guiGraphics, deltaTick) -> {
            SecurityCameraHUD.render(guiGraphics, Minecraft.getInstance().getWindow().getGuiScaledWidth(),
                    Minecraft.getInstance().getWindow().getGuiScaledHeight());
            SecurityCameraHUD.renderCameraFeed(guiGraphics, Minecraft.getInstance().getWindow().getGuiScaledWidth(),
                    Minecraft.getInstance().getWindow().getGuiScaledHeight());
            ScopeOverlayRenderer.renderScopeOverlay(guiGraphics, deltaTick);
            WaypointHUD.renderHUD(guiGraphics, deltaTick.getRealtimeDeltaTicks());
            AFKRenderer.renderAFKEffects(guiGraphics, deltaTick.getRealtimeDeltaTicks());
            net.exmo.sre.camera.client.AdvancedCameraDirector.renderOverlay(guiGraphics);
            net.exmo.sre.subtitle.client.SubtitleHUD.INSTANCE.render(guiGraphics, deltaTick.getGameTimeDeltaPartialTick(false));
            io.wifi.starrailexpress.client.hud.TimedGrenadeHUD.render(guiGraphics, deltaTick.getRealtimeDeltaTicks());
        });
        LobbyPlayersRenderer.registerPauseScreenCredits();
        ClientPlayNetworking.registerGlobalReceiver(SyncWaypointsPacket.ID, SyncWaypointsPacket::handle);
        ClientPlayNetworking.registerGlobalReceiver(SyncWaypointVisibilityPacket.ID, SyncWaypointVisibilityPacket::handle);
        ClientPlayNetworking.registerGlobalReceiver(SyncSpecificWaypointVisibilityPacket.ID,
                SyncSpecificWaypointVisibilityPacket::handle);
        ClientPlayNetworking.registerGlobalReceiver(BreakArmorPayload.ID, (payload, context) -> {
            LocalPlayer player = context.player();
            if (player != null && player.level() != null) {
                player.level().playLocalSound(payload.x(), payload.y(), payload.z(),
                        TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 5.0F, 1.0F, false);
            }
        });
        ClientTickEvents.END_WORLD_TICK.register((world) -> {
            SREClientWarningTickEvents.tick(world);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (gameComponent == null || client.level == null) {
                resetKeyLatches();
                return;
            }
            net.exmo.sre.camera.client.AdvancedCameraDirector.tick(client);
            if (SREClient.gameComponent == null) {
                resetKeyLatches();
                return;
            }
            if (!SREClient.gameComponent.isRunning()) {
                io.wifi.starrailexpress.client.gui.screen.gamemode.ClientRoleDraftState.clear();
            }
            if (io.wifi.starrailexpress.client.gui.screen.gamemode.ClientRoleDraftState.isDraftActive()) {
                if (ROLE_DRAFT_KEY_LATCH.consumeRisingEdge(client, skinsKeybind)) {
                    io.wifi.starrailexpress.client.gui.screen.gamemode.ClientRoleDraftState.tryReopenScreen(client);
                }
            } else {
                ROLE_DRAFT_KEY_LATCH.reset();
            }
            if (STATS_KEY_LATCH.consumeRisingEdge(client, statsKeybind)) {
                if (SREClient.gameComponent.fade <= 0) {
                    if (client.screen instanceof PlayerStatsScreen) {
                        STATS_KEY_LATCH.suppressUntilRelease(statsKeybind);
                        client.setScreen(null);
                    } else if (client.player != null) {
                        STATS_KEY_LATCH.suppressUntilRelease(statsKeybind);
                        client.setScreen(new PlayerStatsScreen(client.player.getUUID()));
                    }
                }
            }
            if (MANAGE_WAYPOINTS_KEY_LATCH.consumeRisingEdge(client, manageWaypointsKeybind)) {
                if (client.screen instanceof io.wifi.starrailexpress.client.gui.screen.WaypointManageScreen) {
                    client.setScreen(null);
                } else if (client.screen == null) {
                    client.setScreen(new io.wifi.starrailexpress.client.gui.screen.WaypointManageScreen());
                }
            }
            if (DELETE_WAYPOINT_KEY_LATCH.consumeRisingEdge(client, deleteLookedWaypointKeybind)) {
                io.wifi.starrailexpress.client.gui.screen.WaypointHUD.WaypointMarker marker = io.wifi.starrailexpress.client.gui.screen.WaypointHUD
                        .getLookedAtWaypoint();
                if (marker != null && client.player != null) {
                    ClientPlayNetworking.send(new io.wifi.starrailexpress.network.packet.WaypointDeleteC2SPayload(
                                    marker.path, marker.name, false));
                    io.wifi.starrailexpress.client.gui.screen.WaypointHUD.removeWaypoint(marker.path, marker.name);
                    client.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                    "已请求删除路径点: " + marker.path + "/" + marker.name), true);
                }
            }
        });
        SREClientEvents.registerClientEvents();
    }
    public static void suppressStatsKeyUntilRelease() {
        STATS_KEY_LATCH.suppressUntilRelease(statsKeybind);
    }
    private static void resetSpectatorInstinctHint() {
        spectatorInstinctHintShown = false;
        spectatorInstinctHintDelay = -1;
    }
    private static void resetInstinctState() {
        Minecraft client = Minecraft.getInstance();
        resetInstinctState(client != null ? client.player : null);
        resetSpectatorInstinctHint();
        lastInstinctRoleId = null;
        lastInstinctModeBucket = -1;
        instinctSuspended = false;
    }
    private static void resetInstinctState(Player player) {
        isInstinctToggleEnabled = false;
        prevInstinctKeyDown = false;
        prevInstinctEnabled = false;
        temporaryInstinct = false;
        Minecraft client = Minecraft.getInstance();
        boolean keyHeld = instinctKeybind != null
                && (instinctKeybind.isDown() || ClientKeyEdgeGuard.isPhysicallyDown(client, instinctKeybind));
        if (keyHeld) {
            INSTINCT_KEY_LATCH.suppressUntilRelease(instinctKeybind);
        } else {
            ClientKeyEdgeGuard.drainClicks(instinctKeybind);
            INSTINCT_KEY_LATCH.reset();
        }
        float baseLight = InstinctPolicy.baseLightLevel(isSpectatorForInstinctLight(player));
        prevInstinctLightLevel = baseLight;
        instinctLightLevel = baseLight;
    }
    private static boolean isSpectatorForInstinctLight(Player player) {
        if (player == null) { return false; }
        if (gameComponent != null && player.level() != null) {
            return GameUtils.isPlayerSpectator(player);
        }
        return player.isSpectator();
    }
    private static boolean resolveCanUseInstinct(Player player) {
        if (player == null) { return false; }
        if (SREClient.gameComponent != null) {
            var role = SREClient.gameComponent.getDisplayRole(player);
            return role != null && (role.canUseInstinct() || temporaryInstinct);
        }
        return isKiller();
    }
    private static void refreshPlayerInstinctStateCache(LocalPlayer player) {
        if (player == null) { return; }
        cachedPlayerAliveAndInSurvival = GameUtils.isPlayerAliveAndSurvival(player);
        cachedPlayerAliveAndInSurvivalIgnoreShitSplit = GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
        cachedPlayerSpectatingOrCreative = GameUtils.isPlayerSpectatingOrCreative(player);
        cachedPlayerCreative = player.isCreative();
        cachedPlayerSpectator = player.isSpectator();
        cachedPlayerRole = gameComponent != null ? gameComponent.getRole(player) : null;
        cachedKiller = gameComponent != null && gameComponent.canUseKillerFeatures(player);
    }
    public static float getInterpolatedInstinctLightLevel(float partialTick) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        boolean spectator = isSpectatorForInstinctLight(player);
        boolean creative = player != null && player.isCreative();
        float minLight = InstinctPolicy.baseLightLevel(spectator);
        float maxLight = InstinctPolicy.maxLightLevel(creative);
        return Mth.clamp(Mth.lerp(partialTick, prevInstinctLightLevel, instinctLightLevel), minLight, maxLight);
    }
    public static boolean hasActiveInstinctLight() {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        return InstinctPolicy.isLightAboveBaseline(
                prevInstinctLightLevel, instinctLightLevel, isSpectatorForInstinctLight(player));
    }
    public static float getInstinctIrisNightVisionScale(float partialTick) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        boolean spectator = isSpectatorForInstinctLight(player);
        boolean creative = player != null && player.isCreative();
        return InstinctPolicy.irisNightVisionScale(getInterpolatedInstinctLightLevel(partialTick), spectator, creative);
    }
    private static void resetKeyLatches() {
        STATS_KEY_LATCH.reset();
        ROLE_DRAFT_KEY_LATCH.reset();
        MANAGE_WAYPOINTS_KEY_LATCH.reset();
        DELETE_WAYPOINT_KEY_LATCH.reset();
        INSTINCT_KEY_LATCH.reset();
    }
    public static boolean hasInstinctNightVision() {
        if (isPlayerSpectatingOrCreative()) { return true; }
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client != null ? client.player : null;
        SRERole role = SREClient.gameComponent != null && player != null
                ? SREClient.gameComponent.getDisplayRole(player)
                : cachedPlayerRole;
        if (role != null) { return role.haveInstinctNightVision() || temporaryInstinct; }
        return false;
    }
    private static void updateInstinctCache(Minecraft client) {
        if (client == null || client.level == null) { return; }
        HashSet<UUID> toRemove = new HashSet<>();
        for (var entry : cachedHighLightMap.entrySet()) {
            Entity entity = client.level.getEntities().get(entry.getKey());
            if (entity == null) {
                toRemove.add(entry.getKey());
                continue;
            }
            OptionalInt highlight = getInstinctHighlight(entity);
            cachedHighLightMap.put(entity.getUUID(), highlight != null ? highlight : OptionalInt.empty());
        }
        for (var it : toRemove) { cachedHighLightMap.remove(it); }
    }
    public static SRETrainWorldComponent getTrainComponent() { return trainComponent; }
    public static float getTrainSpeed() { return trainComponent == null ? 0 : trainComponent.getSpeed(); }
    public static boolean isTrainMoving() {
        return gameComponent != null && gameComponent.isRunning() && trainComponent != null && trainComponent.getSpeed() > 0;
    }
    public static boolean needsChunkOffset() { return isTrainMoving(); }
    public static class CustomModelProvider implements ModelLoadingPlugin {
        private final Map<ResourceLocation, UnbakedModel> modelIdToBlock = new Object2ObjectOpenHashMap<>();
        private final Set<ResourceLocation> withInventoryVariant = new HashSet<>();
        public void register(Block block, UnbakedModel model) { this.register(BuiltInRegistries.BLOCK.getKey(block), model); }
        public void register(ResourceLocation id, UnbakedModel model) { this.modelIdToBlock.put(id, model); }
        public void markInventoryVariant(Block block) { this.markInventoryVariant(BuiltInRegistries.BLOCK.getKey(block)); }
        public void markInventoryVariant(ResourceLocation id) { this.withInventoryVariant.add(id); }
        @Override public void onInitializeModelLoader(Context ctx) {
            ctx.modifyModelOnLoad().register((model, context) -> {
                ModelResourceLocation topLevelId = context.topLevelId();
                if (topLevelId == null) { return model; }
                ResourceLocation id = topLevelId.id();
                if (topLevelId.getVariant().equals("inventory") && !this.withInventoryVariant.contains(id)) { return model; }
                if (this.modelIdToBlock.containsKey(id)) { return this.modelIdToBlock.get(id); }
                return model;
            });
        }
    }
    public static boolean isPlayerAliveAndInSurvivalIgnoreShitSplit() { return cachedPlayerAliveAndInSurvivalIgnoreShitSplit; }
    public static boolean isPlayerAliveAndInSurvival() { return cachedPlayerAliveAndInSurvival; }
    public static boolean isPlayerSpectatingOrCreative() {
        var player = Minecraft.getInstance().player;
        return cachedPlayerSpectatingOrCreative && (player == null || !io.wifi.starrailexpress.contract.match.PlayerRuleEvents.COUNTS_AS_ALIVE.invoker().test(player));
    }
    public static boolean isKiller() { return cachedKiller; }
    public static boolean isRole(SRERole role) {
        return cachedPlayerRole != null && role != null && cachedPlayerRole.identifier().equals(role.identifier());
    }
    public static SRERole getCachedPlayerRole() { return cachedPlayerRole; }
    public static boolean isPlayerSpectator() { return cachedPlayerSpectator; }
    public static boolean shouldUseTrainHud() { return cachedUseTrainHud; }
    public static boolean canRenderChatHud() { return cachedCanRenderChatHud && !HudVisibilityGate.suppressed(HudVisibilityGate.Layer.CHAT); }
    public static boolean shouldShowDebugHud() { return cachedShowDebugHud; }
    public static boolean shouldRenderVanillaHud() { return cachedRenderVanillaHud; }
    public static boolean shouldRenderVanillaChrome() { return cachedRenderVanillaChrome; }
    public static boolean getLooseEndPenalty() {
        return ClientPresentation.active().looseEndPenalty(cachedLooseEndPenalty);
    }
    public static OptionalInt getCachedInstinctHighlightReadOnly(Entity target) {
        if (instinctSuspended) return OptionalInt.empty();
        if (target == null) { return OptionalInt.empty(); }
        if (!(target instanceof ItemEntity || target instanceof Player || target instanceof NoteEntity
                || target instanceof PuppeteerBodyEntity
                || target instanceof FirecrackerEntity || target instanceof PlayerBodyEntity
                || target instanceof Display.BlockDisplay)) { return OptionalInt.empty(); }
        if (target instanceof Player && gameComponent != null
                && gameComponent.isInstinctHidden(target.getUUID(), prevInstinctEnabled)) {
            return OptionalInt.empty();
        }
        return cachedHighLightMap.getOrDefault(target.getUUID(), OptionalInt.empty());
    }
    public static OptionalInt getCachedInstinctHighlight(Entity target) {
        if (instinctSuspended) return OptionalInt.empty();
        OptionalInt color = resolveInstinctHighlight(target);
        if (target != null && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            color = applyInstinctEvents(target, color);
            ClientPresentation.active().recordHighlight(target, color);
        }
        return color;
    }

    private static OptionalInt resolveInstinctHighlight(Entity target) {
        if (target == null) { return OptionalInt.empty(); }
        OptionalInt override = ClientPresentation.active().highlight(target, true);
        if (override != null) return override;
        if (!(target instanceof ItemEntity || target instanceof Player || target instanceof NoteEntity
                || target instanceof PuppeteerBodyEntity
                || target instanceof FirecrackerEntity || target instanceof PlayerBodyEntity
                || target instanceof Display.BlockDisplay)) { return OptionalInt.empty(); }
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            return getCachedInstinctHighlightReadOnly(target);
        }
        if (!cachedHighLightMap.containsKey(target.getUUID())) {
            OptionalInt color = InstinctManager.getInstinctHighlight(target);
            if (color == null) { color = OptionalInt.empty(); }
            cachedHighLightMap.put(target.getUUID(), color);
            return color;
        }
        return cachedHighLightMap.getOrDefault(target.getUUID(), OptionalInt.empty());
    }
    public static int getDeathPenaltyType(Player self) {
        if (!self.isSpectator())
            return 0;
        var deathPenalty = org.agmas.noellesroles.component.ModComponents.DEATH_PENALTY.getNullable(self);
        if (deathPenalty != null && deathPenalty.hasPenalty()) {
            if (!deathPenalty.chatEnabled)
                return 2;
            return 1;
        }
        return 0;
    }
    private static OptionalInt applyInstinctEvents(Entity target, OptionalInt base) {
        // A color provider must never restore a target suppressed by the authoritative view.
        if (target instanceof Player && gameComponent != null
                && gameComponent.isInstinctHidden(target.getUUID(), isInstinctEnabled())) return OptionalInt.empty();
        return RoleViewEvents.INSTINCT.invoker().apply(target, base);
    }
    public static OptionalInt getInstinctHighlight(Entity target) {
        if (instinctSuspended) return OptionalInt.empty();
        return applyInstinctEvents(target, InstinctManager.getInstinctHighlight(target));
    }
    static Predicate<Player> isHoldSpecialItem = (player) -> {
        if (player == null)
            return false;
        var mainItem = player.getMainHandItem().getItem();
        if (mainItem instanceof KnifeItem)
            return true;
        if (mainItem instanceof GrenadeItem)
            return true;
        if (mainItem instanceof YinYangSwordItem)
            return true;
        return false;
    };
    private static boolean cachedPlayerAliveAndInSurvivalIgnoreShitSplit = false;
    public static boolean cachedCanSeeTime = false;
    public static float playerHUDScale = 0.6f;
    public static float bodyHUDScale = 0.6f;
    public static boolean isInstinctEnabled() {
        final var client = Minecraft.getInstance();
        final var player = client != null ? client.player : null;
        if (player == null) { return false; }
        if (instinctSuspended || HudVisibilityGate.suppressed(HudVisibilityGate.Layer.INSTINCT)) return false;
        Boolean override = BuiltinRoleVisuals.instinctOverride(player);
        if (override != null) return override;
        boolean canUseInstinct = resolveCanUseInstinct(player);
        boolean aliveInSurvival = isPlayerAliveAndInSurvival();
        boolean holdingSpecialItem = aliveInSurvival && !player.isSpectator() && !player.isCreative()
                && isHoldSpecialItem.test(player);
        return InstinctPolicy.isEnabled(isInstinctToggleEnabled, holdingSpecialItem, canUseInstinct,
                aliveInSurvival, isPlayerSpectatingOrCreative());
    }
    public static Object getLockedRenderDistance(boolean ultraPerfMode) { return null; }
    private static boolean isHandHiddenByEvent(LocalPlayer player, ItemStack stack, boolean isMainHand) {
        ItemStack eventRes = AllowItemShowInHand.EVENT.invoker().allowShowInHand(player, stack, isMainHand);
        return eventRes != null && eventRes.isEmpty();
    }
    private static void updateHudApiCache(Minecraft client) {
        if (gameComponent == null)
            return;
        if (client.level == null)
            return;
        playerHUDScale = SREClientConfig.instance().playerHudScale;
        bodyHUDScale = SREClientConfig.instance().bodyHudScale;
        if (playerHUDScale <= 0)
            playerHUDScale = 0.1f;
        if (bodyHUDScale <= 0)
            bodyHUDScale = 0.1f;
        cachedLooseEndPenalty = gameComponent.isRunning() && RefugeeComponent.KEY.get(client.level).isAnyRevivals
                && DeathPenaltyComponent.hasPenalty(client.player);
        LocalPlayer player = client.player;
        cachedPlayerAliveAndInSurvival = GameUtils.isPlayerAliveAndSurvival(player);
        cachedCanSeeTime = SREClient.gameComponent.getGameMode().canAllPeopleSeeTime();
        cachedPlayerAliveAndInSurvivalIgnoreShitSplit = GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
        cachedPlayerSpectatingOrCreative = GameUtils.isPlayerSpectatingOrCreative(player);
        cachedPlayerCreative = player != null && player.isCreative();
        cachedPlayerSpectator = player != null && player.isSpectator();
        cachedPlayerRole = gameComponent != null && player != null ? gameComponent.getRole(player) : null;
        cachedUseTrainHud = !isInLobby && trainComponent != null && trainComponent.hasHud();
        cachedKiller = gameComponent != null && player != null && gameComponent.canUseKillerFeatures(player);
        cachedShowDebugHud = isInLobby || (cachedPlayerCreative);
        cachedRenderVanillaHud = false;
        boolean canRender = true;
        if (isInLobby)
            canRender = true;
        if (gameComponent.isRunning()) { canRender = false; }
        if (player != null && !isInLobby && gameComponent.isRunning()) {
            if (ChatHudRules.matchesCantUseChatHud(player)) {
                canRender = false;
                cachedRenderVanillaHud = false;
            } else if (!cachedPlayerAliveAndInSurvival) {
                canRender = true;
                cachedRenderVanillaHud = true;
            } else {
                canRender = ChatHudRules.matchesCanUseChatHudPlayer(player)
                        || ChatHudRules.matchesCanUseChatHud(cachedPlayerRole);
            }
        }
        cachedCanRenderChatHud = canRender;
        cachedRenderVanillaHud = cachedRenderVanillaHud || isInLobby || (player != null && player.isCreative());
        cachedRenderVanillaChrome = isInLobby || cachedPlayerCreative || cachedPlayerSpectator;
    }
    public static void stalkerKnifeInventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean b) {
        Integer i1 = itemStack.get(SREDataComponentTypes.WEAPON_USED_TIME);
        if (!((LocalPlayer) entity).isCrouching() || (i1 == null || i1 != 3))
            return;
        Entity crosshairPickEntity = Minecraft.getInstance().crosshairPickEntity;
        if (crosshairPickEntity != null && entity.distanceToSqr(crosshairPickEntity) > 16) { return; }
        if (crosshairPickEntity instanceof Player && ((LocalPlayer) entity).getTicksUsingItem() > 3) {
            ((LocalPlayer) entity).releaseUsingItem();
        }
    }
    public static boolean isInLobby() {
        if (Minecraft.getInstance().player == null)
            return true;
        if (isInLobby)
            return true;
        return false;
    }
    public static SREAbilityPlayerComponent getAbilityComponent(Player player) {
        if (player == null)
            return null;
        return SREAbilityPlayerComponent.KEY.get(player);
    }
    public static SREAbilityPlayerComponent getAbilityComponent() {
        var player = Minecraft.getInstance().player;
        return getAbilityComponent(player);
    }
    public static boolean isGameRunning() {
        if (gameComponent != null)
            return gameComponent.isRunning();
        return false;
    }
}
