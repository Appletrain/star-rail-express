// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import io.wifi.starrailexpress.contract.client.AbilityKeyEvents;
import com.google.common.collect.Maps;
import com.mojang.blaze3d.platform.InputConstants;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.ConfigCompact.ui.RoleManageConfigUI;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.StatusInit;
import io.wifi.starrailexpress.client.data.ClientRoleRosterCache;
import io.wifi.starrailexpress.client.gui.screen.NewspaperScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.client.util.TMMItemTooltips;
import io.wifi.starrailexpress.client.util.TaskInstinctManager;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.event.AllowNameRender;
import io.wifi.starrailexpress.event.OnRoundStartWelcomeTimmer;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.network.packet.EnableTaskHighlightPacket;
import io.wifi.starrailexpress.network.packet.ShowCustomNewspaperPacket;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.blood.BloodMain;
import org.agmas.noellesroles.client.blood.particle.BloodParticle;
import org.agmas.noellesroles.client.commands.SREClientCommand;
import org.agmas.noellesroles.client.event.MutableComponentResult;
import org.agmas.noellesroles.client.event.OnMessageBelowMoneyRenderer;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.agmas.noellesroles.client.renderer.BreakingBridgeBlockEntityRenderer;
import org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer;
import org.agmas.noellesroles.client.renderer.VendingMachinesBlockEntityRenderer;
import org.agmas.noellesroles.client.screen.*;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.content.block_entity.SupplyCrateBlockEntity;
import org.agmas.noellesroles.content.block_entity.VendingMachinesBlockEntity;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.content.entity.WheelchairEntityModel;
import org.agmas.noellesroles.content.entity.WheelchairEntityRenderer;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.awt.*;
import java.util.*;
import java.util.List;
import static org.agmas.noellesroles.client.RicesRoleRhapsodyClient.*;
import static org.agmas.noellesroles.content.effects.TimeStopEffect.clientPositions;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.isPlayerBodyEntity;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.playerBodyEntities;
@Environment(EnvType.CLIENT)
public class NoellesrolesClient implements ClientModInitializer {
    public static boolean hasInitStatusBar = false;
    public static int insanityTime = 0;
    @SuppressWarnings("unused")
    private static BlockPos repairHeldSearchTarget = null;
    private static boolean prevGameRunningForHighlight = false;
    private static boolean prevGhostEyeScanActive = false;
    private static boolean prevHasEerieDomain = false;
    private static boolean prevLocalPelicanStashed = false;
    private static long prevPelicanStashedSignature = 0L;
    public static KeyMapping roleIntroClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".role_intro",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, "category.starrailexpress.keybinds"));
    public static KeyMapping mapIntroClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".map_intro",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, "category.starrailexpress.keybinds"));
    public static KeyMapping roleGuessNoteClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".guess_role_note",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "category.starrailexpress.keybinds"));
    public static KeyMapping abilityBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".ability",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.starrailexpress.keybinds"));
    public static KeyMapping taskInstinctOptionBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".task_instinct_option",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "category.starrailexpress.keybinds"));
    public static KeyMapping nextAbilityBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key." + Noellesroles.MOD_ID + ".next_ability",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "category.starrailexpress.keybinds"));
    public static KeyMapping taskInstinctBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.taskinstinct",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.starrailexpress.keybinds"));
    public static KeyMapping showHelpDisplay = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.show_help_display",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.starrailexpress.keybinds"));
    public static KeyMapping foolPrayerBind = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.noellesroles.fool_prayer",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.starrailexpress.keybinds"));
    private static final ClientKeyEdgeGuard.KeyLatch ROLE_INTRO_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch MAP_INTRO_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch ROLE_GUESS_NOTE_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch ABILITY_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch TASK_INSTINCT_OPTION_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch NEXT_ABILITY_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch TASK_INSTINCT_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch SHOW_HELP_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch FOOL_PRAYER_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    public static boolean isTaskInstinctEnabled = false;
    public static Set<BlockPos> enabledTaskMarkerPositions = new HashSet<>();
    public static boolean isShowHelpDisplay = true;
    /** Set by downstream UI mods (e.g. habitrain_core) to replace the legacy inventory role/modifier black boxes. */
    public static volatile boolean suppressDefaultInventoryIntroOverlay = false;
    private static boolean foolMeetingPauseHandled = false;
    public static Map<UUID, UUID> SHUFFLED_PLAYER_ENTRIES_CACHE = Maps.newHashMap();
    public static Map<UUID, UUID> JEB_SHUFFLED_PLAYER_ENTRIES_CACHE = Maps.newHashMap();
    public static int jebShuffleTime = 0;
    public static final int JEB_SHUFFLE_INTERVAL_TICKS = 20 * 5;
    public static ArrayList<BroadcastMessageInfo> currentBroadcastMessage = new ArrayList<>();
    public static BloodMain bloodMain = new BloodMain();
    public static Map<UUID, AbstractClientPlayer> lastTimeStopRenderPlayer = new HashMap<>();
    public static long lastClientTickTime = 0;
    public static final long CLIENT_TICK_INTERVAL_MS = 50;
    private static List<UUID> collectOnlineJebCandidates() {
        java.util.LinkedHashSet<UUID> candidates = new java.util.LinkedHashSet<>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getConnection() != null) {
            for (var info : client.getConnection().getOnlinePlayers()) {
                if (info != null && info.getProfile() != null && info.getProfile().getId() != null) {
                    UUID id = info.getProfile().getId();
                    candidates.add(id);
                    ClientSkinCache.PLAYER_ENTRIES_CACHE.putIfAbsent(id, info);
                }
            }
        }
        return new ArrayList<>(candidates);
    }

    private static void assignJebEntry(UUID playerId, List<UUID> allCandidates, net.minecraft.util.RandomSource random) {
        JebBuiltInSkins.rotate(playerId, random);
        List<UUID> others = new ArrayList<>(allCandidates.size());
        for (UUID candidate : allCandidates) {
            if (candidate != null && !candidate.equals(playerId)) {
                others.add(candidate);
            }
        }
        if (others.isEmpty()) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.remove(playerId);
            return;
        }
        UUID target = others.get(random.nextInt(others.size()));
        JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.put(playerId, target);
    }

    private static void refreshJebShuffledCache(LocalPlayer localPlayer) {
        if (localPlayer == null || localPlayer.level() == null || SRE.isLobby || SREClient.isInLobby) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            JebBuiltInSkins.clear();
            return;
        }
        var worldModifiers = WorldModifierComponent.KEY.getNullable(localPlayer.level());
        if (worldModifiers == null) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            JebBuiltInSkins.clear();
            return;
        }
        List<UUID> candidates = collectOnlineJebCandidates();
        Set<UUID> activeJebPlayers = new HashSet<>();
        for (var player : localPlayer.level().players()) {
            if (!worldModifiers.isModifier(player, SEModifiers.JEB_)) { continue; }
            UUID playerId = player.getUUID();
            activeJebPlayers.add(playerId);
            assignJebEntry(playerId, candidates, localPlayer.getRandom());
        }
        JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.keySet().removeIf(id -> !activeJebPlayers.contains(id));
        JebBuiltInSkins.retainOnly(activeJebPlayers);
    }

    private static void syncImmediateJebEntries(LocalPlayer localPlayer) {
        if (localPlayer == null || localPlayer.level() == null || SRE.isLobby || SREClient.isInLobby) {
            if (!JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.isEmpty()) {
                JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            }
            JebBuiltInSkins.clear();
            return;
        }
        var worldModifiers = WorldModifierComponent.KEY.getNullable(localPlayer.level());
        if (worldModifiers == null) {
            return;
        }
        Set<UUID> activeJebPlayers = new HashSet<>();
        List<UUID> candidates = null;
        for (var player : localPlayer.level().players()) {
            if (!worldModifiers.isModifier(player, SEModifiers.JEB_)) { continue; }
            UUID playerId = player.getUUID();
            activeJebPlayers.add(playerId);
            if (!JebBuiltInSkins.hasEntry(playerId)) {
                if (candidates == null) {
                    candidates = collectOnlineJebCandidates();
                }
                assignJebEntry(playerId, candidates, localPlayer.getRandom());
            }
        }
        JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.keySet().removeIf(id -> !activeJebPlayers.contains(id));
        JebBuiltInSkins.retainOnly(activeJebPlayers);
    }
    public static HashMap<BlockPos, Integer> taskBlocks = new HashMap<>();
    public static int scanTaskPointsCountDown = -1;
    public static String myRoomNumber = null;
    public static Player targetPlayer;
    public static PlayerBodyEntity targetBody;
    @Override public void onInitializeClient() {
        io.wifi.starrailexpress.internal.BuiltinRoleClientHooks.install(new RoleClientEffects());
        io.wifi.starrailexpress.internal.BuiltinSeatHooks.install(new NativeRoleSeats());
        org.agmas.noellesroles.client.panel.BuiltinInventoryPanels.register();
        NoellesrolesClientAmbientSounds.register();
        org.agmas.noellesroles.game.roles.killer.dream.client.DreamClientHandler.register();
        org.agmas.noellesroles.client.map.AreaMapManager.register();
        org.agmas.noellesroles.client.map.AreaMapHud.register();
        org.agmas.noellesroles.client.event.CommonHudRenderCallback.EVENT.register((g, dt) -> {
            if (org.agmas.noellesroles.client.ClientAmonState.finaleActive) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x33707078);
            }
        });
        {
            NewspaperItem.runner = (stack, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (!hand.equals(InteractionHand.MAIN_HAND))
                    return false;
                minecraft.setScreen(new NewspaperScreen(stack, hand));
                return true;
            };
        }
        {
            CourierMailItem.openSendScreen = (player, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (SREClient.gameComponent != null && minecraft.level != null
                        && !SREClient.gameComponent.isRole(player, ModRoles.COURIER)) { return; }
                minecraft.setScreen(new CourierScreen(hand));
            };
            CourierMailItem.openReceiveScreen = (player, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new CourierMailReceiveScreen(hand));
            };
        }
        io.wifi.starrailexpress.event.client.OnGameFinishedClient.EVENT.register(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            Runnable finishCleanup = () -> {
                ClientSessionCleanup.resetAll();
                if (minecraft != null && minecraft.screen instanceof ReasonerCompassScreen) {
                    minecraft.screen.onClose();
                }
            };
            if (minecraft != null && !minecraft.isSameThread()) {
                minecraft.execute(finishCleanup);
            } else {
                finishCleanup.run();
            }
        });
        LimitedInventoryScreen.NotAllowItemTakePredicates.add(stack -> stack.is(ModItems.BOMB));
        BlockEntityRenderers.register(ModSceneBlocks.BREAKING_BRIDGE_ENTITY, BreakingBridgeBlockEntityRenderer::new);
        BlockEntityRenderers.register(ModBlocks.VENDING_MACHINES_BLOCK_ENTITY, VendingMachinesBlockEntityRenderer::new);
        BlockEntityRenderers.register(SREFumoBlocks.PLUSH_BLOCK_ENTITY, SREPlushBlockEntityRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.VENDING_MACHINES_BLOCK, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(org.agmas.noellesroles.init.ModSceneBlocks.POISON_ZONE, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(org.agmas.noellesroles.init.ModSceneBlocks.FOG_ZONE, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(org.agmas.noellesroles.init.ModSceneBlocks.BUSH, RenderType.cutoutMipped());
        BlockRenderLayerMap.INSTANCE.putBlock(org.agmas.noellesroles.init.ModSceneBlocks.WATER_VALVE, RenderType.cutout());
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
                        registrationHelper.register(new C4BackFeatureRenderer(pr));
                    }
                });
        MercenaryContractItem.openGuiRunner = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> {
                client.setScreen(new MercenaryContractScreen());
            });
        };
        ProblemSetItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> {
                client.setScreen(new MathSolverScreen());
            });
        };
        PanItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new ChefStartGameScreen());
        };
        org.agmas.noellesroles.content.block.scene.ReactorBlock.openReactorScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.ReactorMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen.Mode.REACTOR_TEMPERATURE));
        };
        org.agmas.noellesroles.content.block.scene.WaterValveBlock.openWaterValveScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.WaterValveMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen.Mode.WATER_VALVE));
        };
        org.agmas.noellesroles.content.block.scene.DebrisPileBlock.openDebrisPileScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.DebrisPileMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen.Kind.EXTINGUISH));
        };
        org.agmas.noellesroles.content.block.scene.MovingPlatformBlock.openMovingPlatformConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.MovingPlatformBlockEntity mbe) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.MovingPlatformConfigScreen(
                        pos, mbe.getDistance(), mbe.getSpeed(), mbe.getCollisionSize()));
            }
        };
        org.agmas.noellesroles.content.block.scene.HurricaneDeviceBlock.openHurricaneDeviceConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.HurricaneDeviceBlockEntity hbe) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.HurricaneDeviceConfigScreen(pos, hbe.getRadius(),
                        hbe.getHeight(), hbe.isPersistent(), hbe.getSpawnIntervalSeconds(), hbe.getDurationSeconds()));
            }
        };
        org.agmas.noellesroles.content.block.scene.TrashCanBlock.openTrashCanConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.TrashCanBlockEntity trashCan) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.TrashCanConfigScreen(pos, trashCan.isWhitelistEnabled(),
                        trashCan.getWhitelist(), trashCan.isBlacklistEnabled(), trashCan.getBlacklist()));
            }
        };
        EntityRendererRegistry.register(ModEntities.WHEELCHAIR, WheelchairEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROLLING_STONE,
                org.agmas.noellesroles.client.render.RollingStoneRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROLLING_LOG, org.agmas.noellesroles.client.render.RollingLogRenderer::new);
        EntityRendererRegistry.register(ModEntities.PIGEON, org.agmas.noellesroles.client.render.PigeonRenderer::new);
        EntityRendererRegistry.register(ModEntities.MOVING_PLATFORM,
                org.agmas.noellesroles.client.render.MovingPlatformRenderer::new);
        EntityRendererRegistry.register(ModEntities.HURRICANE, org.agmas.noellesroles.client.render.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MUMMY, net.minecraft.client.renderer.entity.HuskRenderer::new);
        EntityRendererRegistry.register(ModEntities.UNDEAD, org.agmas.noellesroles.client.renderer.UndeadEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MORPHLING_KNIFE_DUMMY,
                org.agmas.noellesroles.client.renderer.MorphlingKnifeDummyRenderer::new);
        EntityRendererRegistry.register(ModEntities.YOULU_ANCHOR,
                org.agmas.noellesroles.client.renderer.YouluAnchorRenderer::new);
        EntityRendererRegistry.register(ModEntities.YOULU_SMOKE_BALL,
                org.agmas.noellesroles.client.renderer.YouluSmokeBallRenderer::new);
        EntityRendererRegistry.register(ModEntities.YOULU_SMOKE_WAVE,
                org.agmas.noellesroles.client.renderer.YouluSmokeWaveRenderer::new);
        EntityRendererRegistry.register(ModEntities.DOOMED_SINNER_BODY,
                context -> new io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer<>(context, false));
        EntityRendererRegistry.register(ModEntities.SALTED_FISH_BODY,
                context -> new io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer<>(context, false));
        EntityRendererRegistry.register(ModEntities.RAINBOW_HORSE,
                org.agmas.noellesroles.client.renderer.RainbowHorseRenderer::new);
        EntityRendererRegistry.register(ModEntities.CANYUESA_HORSE,
                org.agmas.noellesroles.client.renderer.CanyuesaHorseRenderer::new);
        EntityRendererRegistry.register(ModEntities.SUPER_PIG_HORSE,
                org.agmas.noellesroles.client.renderer.SuperPigHorseRenderer::new);
        EntityModelLayerRegistry.registerModelLayer(WheelchairEntityModel.LAYER_LOCATION, WheelchairEntityModel::createBodyLayer);
        AllowNameRender.EVENT.register((target) -> {
            if (target == null || target.level() == null) { return true; }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(target.level());
            if (gameWorldComponent != null && gameWorldComponent.isRunning()) {
                var insaneComponent = InsaneKillerPlayerComponent.KEY.getNullable(target);
                if (insaneComponent != null && (insaneComponent.isActive || insaneComponent.inNearDeath())) {
                    return false;
                }
            }
            return true;
        });
        ClientEmbalmerState.register();
        ClientSkincrawlerState.register();
        ClientDisguiseSkinSync.register();
        SaltedFishClientHandle.register();
        TwoDimensionalCameraClientHandle.register();
        PointerClientHandle.register();
        HakoniwaVisionClientHandle.register();
        org.agmas.noellesroles.client.ClientAmonState.register();
        CommonClientHudRenderer.registerRenderersEvent();
        WorldRenderEvents.START.register(renderContext -> TaskBlockOverlayRenderer.beginFrame());
        WorldRenderEvents.AFTER_TRANSLUCENT.register((renderContext) -> {
            TaskBlockOverlayRenderer.render(renderContext);
            TwoDimensionalTaskArrowRenderer.render(renderContext);
            PointerGuidanceRenderer.render(renderContext);
            org.agmas.noellesroles.gunfx.GunTracerRenderer.render(renderContext);
        });
        WorldRenderEvents.END.register(TaskBlockOverlayRenderer::flushFallbackOverlays);
        RoleInstinctRegister.registerInstinctEvents();
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.PelicanStateS2CPacket.ID,
                (payload, context) -> {
                    var self = context.player();
                    PelicanManager.syncClientCaptive(self.getUUID(), payload.stashed() ? payload.pelicanId() : null);
                });
        ClientPlayNetworking.registerGlobalReceiver(OpenScreenPayload.ID, (payload, context) -> {
            ClientOpenScreenManager.openScreen(payload, context);
        });
        ClientPlayNetworking.registerGlobalReceiver(ReasonerOpenScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client().setScreen(new ReasonerCompassScreen(payload)));
        });
        ClientPlayNetworking.registerGlobalReceiver(DoomedSinnerFateRevealS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client().setScreen(new DoomedSinnerFateScreen(payload)));
        });
        ClientPlayNetworking.registerGlobalReceiver(ShowCustomNewspaperPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().player != null) {
                    context.client().setScreen(new NewspaperScreen(payload.pages(),
                            (payload.title().orElse(Component.literal(""))), (payload.author().orElse(Component.literal("")))));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(CreateClientSmokeAreaPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().level != null) {
                    ClientSmokeAreaManager.createSmokeArea(context.client().level, payload.position(), payload.radius(),
                            payload.durationTicks());
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.gunfx.GunTracerS2CPacket.ID, (payload, context) -> context.client()
                        .execute(() -> org.agmas.noellesroles.gunfx.GunTracerRenderer.onPacket(payload)));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BuilderWallS2CPacket.ID, (payload, context) ->
                context.client().execute(() ->
                        ClientWallManager.createWall(payload.wallId(), payload.brickPositions(), payload.cobwebPositions(),
                                payload.durationTicks())));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BuilderRemoveWallS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        ClientWallManager.removeWall(payload.wallId())));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.HurricaneS2CPacket.ID,
                (payload, context) -> {
                    var level = context.player().level();
                    payload.burst().dust((x, y, z) -> level.addParticle(
                            org.agmas.noellesroles.content.entity.HurricaneEntity.PARTICLE, x, y, z, 0, 0, 0));
                });
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SingerMusicS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.audio.SingerMusicClientManager.handlePacket(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(CreateCreeperBombAreaPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                final var p = client.player;
                final var level = client.level;
                if (p == null || level == null)
                    return;
                Vec3 pos = payload.position();
                double dist = p.distanceToSqr(pos);
                if (dist > 4096)
                    return;
                for (int i = 0; i < 300; i++) {
                    double offsetX = (level.random.nextDouble() - 0.5) * 2;
                    double offsetY = level.random.nextDouble() * 2;
                    double offsetZ = (level.random.nextDouble() - 0.5) * 2;
                    double x = pos.x + offsetX;
                    double y = pos.y + offsetY;
                    double z = pos.z + offsetZ;
                    double speed = 0.3;
                    double vx = (level.random.nextDouble() - 0.5) * speed;
                    double vy = level.random.nextDouble() * speed;
                    double vz = (level.random.nextDouble() - 0.5) * speed;
                    float startHue = level.random.nextFloat();
                    float endHue = (startHue + 0.3f) % 1.0f;
                    java.awt.Color startRgb = new java.awt.Color(java.awt.Color.HSBtoRGB(startHue, 1.0f, 1.0f));
                    java.awt.Color endRgb = new java.awt.Color(java.awt.Color.HSBtoRGB(endHue, 1.0f, 1.0f));
                    Vector3f startColor = new Vector3f((startRgb.getRed() * 1f) / 255.0f, (startRgb.getGreen() * 1f) / 255.0f,
                            (startRgb.getBlue() * 1f) / 255.0f);
                    Vector3f endColor = new Vector3f((endRgb.getRed() * 1f) / 255.0f, (endRgb.getGreen() * 1f) / 255.0f,
                            (endRgb.getBlue() * 1f) / 255.0f);
                    level.addParticle(new DustColorTransitionOptions(startColor, endColor, 1.0f), true, x, y, z, vx, vy, vz);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.ID, (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        if (client.player == null) { return; }
                        client.setScreen(new org.agmas.noellesroles.client.screen.FoolTarotVoteScreen(
                                payload.candidates(), payload.durationSeconds()));
                    });
                });
        ClientTickEvents.END_WORLD_TICK.register((level) -> {
            if (level == null)
                return;
            if (SREClient.gameComponent == null)
                return;
            ClientSmokeAreaManager.tick();
            ClientWallManager.tick();
        });
        ClientTickEvents.END_CLIENT_TICK.register(YouluFreeCamClient::tick);
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.YouluFreeCamS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (payload.active()) {
                        YouluFreeCamClient.enter(context.client());
                    } else { YouluFreeCamClient.exit(); }
                }));
        ClientPlayNetworking.registerGlobalReceiver(MinigameChallenge.ID, (challenge, context) -> {
            MinigameTrace.receive(challenge);
            switch (challenge.kind()) {
                case EXAM -> ProblemSetItem.openScreenCallback.run();
                case COOK -> PanItem.openScreenCallback.run();
                case REACTOR -> org.agmas.noellesroles.content.block.scene.ReactorBlock.openReactorScreenCallback.accept(challenge.pos());
                case VALVE -> org.agmas.noellesroles.content.block.scene.WaterValveBlock.openWaterValveScreenCallback.accept(challenge.pos());
                case DEBRIS -> org.agmas.noellesroles.content.block.scene.DebrisPileBlock.openDebrisPileScreenCallback.accept(challenge.pos());
                default -> {} // Followed by the existing opening packet containing the rest of the UI data.
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ProblemScreenOpenC2SPacket.ID, (payload, context) -> {
            var client = context.client();
            client.execute(() -> {
                if (client.screen != null && !(client.screen instanceof MathSolverScreen)) { client.screen.onClose(); }
                client.setScreen(new MathSolverScreen(payload.forced(), payload.maxTrial()));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ScanAllTaskPointsPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                Noellesroles.LOGGER.info("Recieved Tasks Points!");
                NoellesrolesClient.taskBlocks.clear();
                var tempArr = payload.taskBlocks();
                TaskBlockOverlayRenderer.RoomDoorPositions.clear();
                for (var set : tempArr.entrySet()) {
                    if (set.getValue() == 7) {
                        TaskBlockOverlayRenderer.RoomDoorPositions.add(set.getKey());
                    } else { NoellesrolesClient.taskBlocks.put(set.getKey(), set.getValue()); }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(EnableTaskHighlightPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (payload.enable()) {
                    if (!NoellesrolesClient.isTaskInstinctEnabled) {
                        NoellesrolesClient.isTaskInstinctEnabled = true;
                        if (client.player != null) {
                            client.player.displayClientMessage(net.minecraft.network.chat.Component
                                            .translatable("message.tip.taskpoint_instinct_enable")
                                            .withStyle(net.minecraft.ChatFormatting.GREEN), true);
                        }
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BroadcastMessageS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) { showBroadcastMessage(payload.content()); }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(VendingBuyMessageCallBackS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (client.screen instanceof VendingMachinesGui vendingMachinesGui) {
                        vendingMachinesGui.addPurchaseMessage(payload.componentKey());
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenIntroPayload.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    boolean isIntroItem = client.player.getMainHandItem().getItem() == ModItems.LETTER_ITEM
                            || client.player.getMainHandItem()
                                    .has(io.wifi.starrailexpress.index.SREDataComponentTypes.SPONSOR_INTRO);
                    if (isIntroItem && SREClient.gameComponent != null) {
                        SRERole role = SREClient.gameComponent.getRole(client.player);
                        if (role != null) {
                            RoleIntroScreenRegistry.openForPlayer(client, client.player, role);
                        } else { RoleIntroScreenRegistry.openForPlayer(client, client.player); }
                    } else { RoleIntroScreenRegistry.openForPlayer(client, client.player); }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.MapIntroSyncPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (context.client().screen instanceof io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen screen) {
                        screen.updateFromPacket(payload);
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.MapRotationSyncPayload.ID, (payload, context) -> {});
        ClientPlayNetworking.registerGlobalReceiver(BreakArmorPayload.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && client.level != null) {
                    StaminaRenderer.triggerScreenEdgeEffect(Color.ORANGE.getRGB());
                    client.player.displayClientMessage(
                            Component.translatable("message.bartender.armor_broke").withStyle(ChatFormatting.RED), true);
                    client.level.playLocalSound(payload.x(), payload.y(), payload.z(), TMMSounds.ITEM_PSYCHO_ARMOUR,
                            SoundSource.MASTER, 1.0F, 1.0F, false);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PlayerResetS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    client.player.getActiveEffects().clear();
                    if (client.player.containerMenu != null) {
                        client.player.containerMenu.setCarried(ItemStack.EMPTY);
                    }
                }
                ClientSessionCleanup.resetAll();
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BloodConfigS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                bloodMain.enabled = payload.enabled();
                LoggerFactory.getLogger(this.getClass())
                        .info("Blood Particle status: " + (bloodMain.enabled ? "Enabled" : "Disabled"));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ClearBloodParticlesS2CPacket.ID, (payload, context) -> {
            context.client().execute(
                    () -> BloodParticle.clearParticlesInRange(payload.x(), payload.y(), payload.z(), payload.range()));
        });
        ClientPlayNetworking.registerGlobalReceiver(MapStatusBarSyncS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> org.agmas.noellesroles.client.hud.MapStatusBarClientState
                    .set(payload.barType(), payload.value(), payload.maxValue()));
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenLockGuiS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && client.level != null) {
                    if (!isPlayerInAdventureMode(client.player))
                        return;
                    BlockPos pos = payload.pos();
                    int x = pos.getX();
                    int lockLength = payload.lockLength();
                    int y = pos.getY();
                    int z = pos.getZ();
                    UUID entityId = payload.lockId();
                    AABB areas = new AABB(x - 5, y - 5, z - 5, x + 5, y + 5, z + 5);
                    var entities = client.level.getEntities(client.player, areas, (entity) -> entity instanceof LockEntity);
                    Entity lockEntity = null;
                    for (var entity : entities) {
                        if (entity.getUUID().equals(entityId)) { lockEntity = entity; }
                    }
                    if (lockEntity instanceof LockEntity lock) {
                        lock.setLength(lockLength);
                        client.setScreen(new LockGameScreen(pos, lock));
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenKeyForgeGuiS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (!isPlayerInAdventureMode(client.player))
                        return;
                    client.setScreen(new KeyForgeGameScreen(payload.inspirationPoints()));
                }
            });
        });
        OnRoundStartWelcomeTimmer.EVENT.register((player, timer) -> {
            if (timer == 1 && player != null && player.level() != null) {
                if (SREClientConfig.HANDLER.instance().welcome_voice) {
                    player.level().playLocalSound(player, NRSounds.HARPY_WELCOME, SoundSource.AMBIENT, 1f, 1f);
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenVendingMachinesScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                ClientLevel level = context.client().level;
                if (level == null) return;
                BlockEntity blockEntity = level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof VendingMachinesBlockEntity vendingMachinesBlockEntity) {
                    context.client().setScreen(new VendingMachinesGui(vendingMachinesBlockEntity.getShops())
                            .setBlockPos(payload.blockPos()));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenSupplyCrateScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                ClientLevel level = context.client().level;
                if (level == null) return;
                BlockEntity blockEntity = level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof SupplyCrateBlockEntity crate) {
                    context.client().setScreen(new SupplyCrateGui(payload.blockPos(), crate));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ToggleInsaneSkillC2SPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (payload.toggle()) {
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                } else {
                    var abstractClientPlayer = client.player;
                    var clientLevel = client.level;
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                    if (abstractClientPlayer != null) {
                        UUID playerUuid = abstractClientPlayer.getUUID();
                        if (isPlayerBodyEntity.getOrDefault(playerUuid, false)) {
                            isPlayerBodyEntity.remove(playerUuid);
                            PlayerBodyEntity body = playerBodyEntities.remove(playerUuid);
                            if (body != null) {
                                if (clientLevel != null) {
                                    clientLevel.removeEntity(body.getId(), Entity.RemovalReason.DISCARDED);
                                }
                                body.discard();
                            }
                        }
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(CanMoveInTimeStopS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                clientPositions.clear();
                lastTimeStopRenderPlayer.clear();
                if (payload.times() <= 0) {
                    TimeStopEffect.freezeStatedTime = 0;
                    TimeStopEffect.freezeMaxTime = 0;
                    TimeStopEffect.effectStatedTime = 0;
                    if (client.getSingleplayerServer() == null || TimeStopEffect.freezeTime <= 0) {
                        TimeStopEffect.canMovePlayers.clear();
                    }
                    return;
                }
                LocalPlayer player = client.player;
                ClientLevel clientLevel = client.level;
                if (player == null || clientLevel == null) {
                    return;
                }
                TimeStopEffect.canMovePlayers.clear();
                TimeStopEffect.canMovePlayers.addAll(payload.uuids());
                SREGameTimeComponent timeComp = SREGameTimeComponent.KEY.getNullable(clientLevel);
                TimeStopEffect.freezeStatedTime = timeComp != null ? timeComp.time : 0;
                TimeStopEffect.freezeMaxTime = payload.times();
                TimeStopEffect.effectStatedTime = payload.times();
                clientLevel.players().forEach(p -> {
                    captureFrozenPlayerSnapshotIfAbsent(clientLevel, p);
                    if (!TimeStopEffect.canMovePlayers.contains(p.getUUID())) {
                        p.setDeltaMovement(Vec3.ZERO);
                    }
                });
                if (!TimeStopEffect.canMovePlayers.contains(player.getUUID())) {
                    player.setSprinting(false);
                    player.setDeltaMovement(Vec3.ZERO);
                }
                player.stopUsingItem();
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(DisplayItemS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && !payload.itemStack().isEmpty()) {
                    client.setScreen(new DisplayItemScreen(payload.itemStack()));
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.GamblerMiracleS2CPacket.ID, (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        net.minecraft.client.multiplayer.ClientLevel level = client.level;
                        net.minecraft.client.player.LocalPlayer player = client.player;
                        if (level == null || player == null)
                            return;
                        net.minecraft.world.phys.Vec3 pos = payload.victimPos();
                        net.minecraft.util.RandomSource rng = level.getRandom();
                        level.playLocalSound(pos.x(), pos.y(), pos.z(), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                                SoundSource.PLAYERS, 2.0F, 1.4F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(), net.minecraft.sounds.SoundEvents.ENDER_DRAGON_DEATH,
                                SoundSource.PLAYERS, 1.5F, 0.8F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(), net.minecraft.sounds.SoundEvents.WITHER_DEATH,
                                SoundSource.PLAYERS, 1.5F, 0.9F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(), net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                                SoundSource.PLAYERS, 1.5F, 0.7F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(), org.agmas.noellesroles.init.NRSounds.GAMBER_DEATH,
                                SoundSource.PLAYERS, 1.0F, 0.5F, false);
                        for (int i = 0; i < 100; i++) {
                            double ox = (rng.nextDouble() - 0.5) * 20;
                            double oy = rng.nextDouble() * 15;
                            double oz = (rng.nextDouble() - 0.5) * 20;
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.05);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.05);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.03);
                            if (i % 3 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.02);
                            }
                            if (i % 2 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.08);
                            }
                            if (i % 4 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.03);
                            }
                            if (i % 5 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.02);
                            }
                            if (i % 6 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.01);
                            }
                        }
                        for (int ring = 0; ring < 5; ring++) {
                            double radius = 3.0 + ring * 3;
                            int count = 40 + ring * 15;
                            for (int i = 0; i < count; i++) {
                                double angle = (2 * Math.PI * i) / count;
                                double px = pos.x() + Math.cos(angle) * radius;
                                double pz = pos.z() + Math.sin(angle) * radius;
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                                        px, pos.y() + 0.5, pz, 0, 0.05, 0);
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                                        px, pos.y() + 0.3, pz, 0, 0, 0);
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                                        px, pos.y() + 0.1, pz, 0, 0, 0);
                            }
                        }
                        for (int i = 0; i < 100; i++) {
                            double angle = (i / 100.0) * Math.PI * 8;
                            double height = (i / 100.0) * 15;
                            double r = 0.5 + (i / 100.0) * 5;
                            double px = pos.x() + Math.cos(angle) * r;
                            double pz = pos.z() + Math.sin(angle) * r;
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.GLOW_SQUID_INK,
                                    px, pos.y() + height, pz, 0.05, 0.05, 0.01);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                                    px, pos.y() + height, pz, 0.05, 0.05, 0.01);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
                                    px, pos.y() + height, pz, 0.03, 0.03, 0.005);
                        }
                        for (int dx = -3; dx <= 3; dx++) {
                            for (int dz = -3; dz <= 3; dz++) {
                                if (Math.abs(dx) + Math.abs(dz) <= 4) {
                                    net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(
                                            pos.x() + dx, pos.y() - 1, pos.z() + dz);
                                    net.minecraft.world.level.block.state.BlockState bs = level.getBlockState(bp);
                                    level.addParticle(new net.minecraft.core.particles.BlockParticleOption(
                                                    net.minecraft.core.particles.ParticleTypes.BLOCK, bs),
                                            pos.x() + dx + 0.5, pos.y() - 0.5, pos.z() + dz + 0.5, 0.1, 0.05, 0.1);
                                }
                            }
                        }
                        for (int i = 0; i < 50; i++) {
                            double angle = (i / 50.0) * Math.PI * 2;
                            double r = 1.0 + (i / 50.0) * 2;
                            double px = pos.x() + Math.cos(angle) * r;
                            double pz = pos.z() + Math.sin(angle) * r;
                            for (int h = 0; h < 10; h++) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                                        px, pos.y() + h * 0.8, pz, 0.05, 0.05, 0.01);
                            }
                        }
                    });
                });
        AgentListenStepHandler.registerEvents();
        InvisbleHandItem.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientSessionCleanup.onPlayJoin());
        ClientTickEvents.START_CLIENT_TICK.register(ClientSessionCleanup::checkVoteConnection);
        ClientPlayConnectionEvents.DISCONNECT.register((a, client) -> {
            ClientSessionCleanup.onDisconnect();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            org.agmas.noellesroles.client.audio.SingerMusicClientManager.onClientTick(client);
            tickHighlightInvalidation(client);
        });
        ClientTickEvents.END_WORLD_TICK.register((client) -> {
            ClientVoteCache.clientTick();
            if (SREClient.gameComponent == null)
                return;
            if (!hasInitStatusBar) {
                hasInitStatusBar = true;
                StatusInit.statusBars.put("AmonFinale", new StatusInit.StatusBar("AmonFinale",
                        Component.translatable("hud.noellesroles.amon.finale_bar").getString(),
                        () -> org.agmas.noellesroles.client.ClientAmonState.finaleProgress()));
                StatusInit.statusBars.put("Time_Stop", new StatusInit.StatusBar("Time_Stop",
                        Component.translatable("mob_effect.noellesroles.time_stop").getString(), () -> {
                            LocalPlayer player = Minecraft.getInstance().player;
                            if (player != null) {
                                if (player.getEffect(ModEffects.TIME_STOP) != null) {
                                    return 1f
                                            - (player.getEffect(ModEffects.TIME_STOP).getDuration()
                                                    / (float) TimeStopEffect.freezeMaxTime);
                                }
                            }
                            return 1f;
                        }));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client == null || client.player == null || SREClient.gameComponent == null)
                return;
            if (client.level != null && client.player.hasEffect(ModEffects.TIME_STOP)) {
                client.level.players().forEach(player -> {
                    if (!TimeStopEffect.canMovePlayers.contains(player.getUUID())) {
                        captureFrozenPlayerSnapshotIfAbsent(client.level, player);
                        Vec3 frozenPos = clientPositions.get(player.getUUID());
                        if (frozenPos != null) {
                            player.setPos(frozenPos);
                        }
                        player.setDeltaMovement(Vec3.ZERO);
                        if (player == client.player) {
                            player.setSprinting(false);
                        }
                    }
                });
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client == null || client.player == null) {
                resetKeyLatches();
                return;
            }
            if (TASK_INSTINCT_OPTION_KEY_LATCH.consumeRisingEdge(client, taskInstinctOptionBind)) {
                client.execute(() -> {
                    TaskInstinctManager.showTaskInstinctChoices(null);
                });
            }
            if (TASK_INSTINCT_KEY_LATCH.consumeRisingEdge(client, taskInstinctBind)) {
                isTaskInstinctEnabled = !isTaskInstinctEnabled;
                if (isTaskInstinctEnabled) {
                    client.player.displayClientMessage(Component.translatable("message.tip.taskpoint_instinct_enable")
                            .withStyle(ChatFormatting.GREEN), true);
                } else {
                    client.player.displayClientMessage(Component.translatable("message.tip.taskpoint_instinct_disable")
                            .withStyle(ChatFormatting.RED), true);
                }
            }
            if (SHOW_HELP_KEY_LATCH.consumeRisingEdge(client, showHelpDisplay)) { showHelpDisplayClicked(client); }
            jebShuffleTime++;
            if (jebShuffleTime >= JEB_SHUFFLE_INTERVAL_TICKS) {
                jebShuffleTime = 0;
                refreshJebShuffledCache(client.player);
            } else {
                syncImmediateJebEntries(client.player);
            }
            if (ROLE_GUESS_NOTE_KEY_LATCH.consumeRisingEdge(client, roleGuessNoteClientBind)) {
                client.execute(() -> {
                    client.setScreen(new GuessRoleScreen());
                });
            }
            if (ROLE_INTRO_KEY_LATCH.consumeRisingEdge(client, roleIntroClientBind)) {
                client.execute(() -> {
                    if (client.player != null) {
                        RoleIntroScreenRegistry.openForPlayer(client, client.player);
                    }
                });
            }
            if (MAP_INTRO_KEY_LATCH.consumeRisingEdge(client, mapIntroClientBind)) {
                client.execute(() -> {
                    io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen screen = new io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen(
                            (Screen) null);
                    client.setScreen(screen);
                    ClientPlayNetworking.send(new io.wifi.starrailexpress.network.MapIntroRequestPayload());
                });
            }
            boolean abilityPressed = ABILITY_KEY_LATCH.consumeRisingEdge(client, abilityBind)
                    && !AbilityKeyEvents.PRESSED.invoker().consume(client.player);
            boolean foolPrayerPressed = FOOL_PRAYER_KEY_LATCH.consumeRisingEdge(client, foolPrayerBind);
            if (NEXT_ABILITY_KEY_LATCH.consumeRisingEdge(client, nextAbilityBind)) { ClientAbilityHandler.selectNextSkill(client); }
            ClientAbilityHandler.tickContinuousInput(client);
            if (client.player.isCreative()) {
                if (foolPrayerPressed) {
                    ClientPlayNetworking.send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket());
                }
                if (abilityPressed) {
                    if (SREClient.gameComponent != null && SREClient.gameComponent.isRole(client.player, ModRoles.ATTENDANT)) {
                        ClientPlayNetworking.send(new AbilityC2SPacket());
                    }
                }
                return;
            }
            boolean inTarotAssembly = client.player.hasEffect(ModEffects.TAROT_ASSEMBLY);
            if (foolPrayerPressed) {
                ClientPlayNetworking.send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket());
            }
            if (abilityPressed) { ClientAbilityHandler.handler(client); }
            if (inTarotAssembly) {
                if (client.options.keyUse.consumeClick()) {
                    ClientPlayNetworking.send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket());
                }
                boolean pauseOpen = client.screen instanceof net.minecraft.client.gui.screens.PauseScreen;
                if (pauseOpen && !foolMeetingPauseHandled) {
                    if (SREClient.gameComponent != null && SREClient.gameComponent.isRole(client.player, ModRoles.THE_FOOL)) {
                        foolMeetingPauseHandled = true;
                    } else {
                        ClientPlayNetworking
                                .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket());
                        client.setScreen(null);
                    }
                }
                if (!pauseOpen) { foolMeetingPauseHandled = false; }
            } else { foolMeetingPauseHandled = false; }
            if (!isPlayerInAdventureMode(client.player))
                return;
            insanityTime++;
            if (insanityTime >= 20 * 6) {
                insanityTime = 0;
                List<UUID> keys = new ArrayList<UUID>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
                List<UUID> originalkeys = new ArrayList<UUID>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
                Collections.shuffle(keys);
                int i = 0;
                for (UUID o : originalkeys) {
                    SHUFFLED_PLAYER_ENTRIES_CACHE.put(o, keys.get(i));
                    i++;
                }
            }
            handleStalkerContinuousInput(client);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null)
                return;
            if (SREClient.gameComponent == null)
                return;
            boolean otherworldActive = OtherworldShader.isAnyOtherworldActive();
            if (otherworldActive && !OtherworldSceneManager.INSTANCE.isActive()) {
                OtherworldSceneManager.INSTANCE.activate();
            } else if (!otherworldActive && OtherworldSceneManager.INSTANCE.isActive()) {
                OtherworldSceneManager.INSTANCE.deactivate();
            }
            OtherworldSceneManager.INSTANCE.tick();
            for (var p : client.level.players()) {
                if (p.hasEffect(ModEffects.GHOST_CURSE)) {
                    double px = p.getX() + (Math.random() - 0.5) * 0.8;
                    double py = p.getY() + Math.random() * 1.8;
                    double pz = p.getZ() + (Math.random() - 0.5) * 0.8;
                    client.level.addParticle(net.minecraft.core.particles.ParticleTypes.CRIMSON_SPORE, px, py, pz, 0, 0.02, 0);
                    if (Math.random() < 0.4) {
                        double px2 = p.getX() + (Math.random() - 0.5) * 1.0;
                        double py2 = p.getY() + 0.5 + Math.random() * 1.0;
                        double pz2 = p.getZ() + (Math.random() - 0.5) * 1.0;
                        client.level.addParticle(net.minecraft.core.particles.ParticleTypes.DUST_PLUME,
                                px2, py2, pz2, 0, -0.01, 0);
                    }
                }
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null || SREClient.gameComponent == null) {
                MonokumaSceneManager.INSTANCE.forceRestore();
                return;
            }
            boolean monokumaActive = client.player.hasEffect(ModEffects.MONOKUMA_FRENZY);
            if (monokumaActive && !MonokumaSceneManager.INSTANCE.isActive()) {
                MonokumaSceneManager.INSTANCE.activate();
            } else if (!monokumaActive && MonokumaSceneManager.INSTANCE.isActive()) {
                MonokumaSceneManager.INSTANCE.deactivate();
            }
            MonokumaSceneManager.INSTANCE.tick();
        });
        ItemTooltipCallback.EVENT.register(((itemStack, tooltipContext, tooltipType, list) -> {
            tooltipHelper(TMMItems.DEFENSE_VIAL, itemStack, list);
            tooltipHelper(ModItems.DELUSION_VIAL, itemStack, list);
            if (!io.wifi.starrailexpress.game.modes.SREGamblerGameMode.isStarterRevolver(itemStack)) {
                tooltipHelper(ModItems.ONCE_REVOLVER, itemStack, list);
            }
            tooltipHelper(FunnyItems.PROBLEM_SET, itemStack, list);
            tooltipHelper(FunnyItems.SHISIYE, itemStack, list);
            tooltipHelper(FunnyItems.BOWEN_BADGE, itemStack, list);
            tooltipHelper(ModItems.SIGNATURE_PAPER, itemStack, list);
            tooltipHelper(ModItems.REINFORCEMENT, itemStack, list);
            tooltipHelper(ModItems.SCREWDRIVER, itemStack, list);
            tooltipHelper(ModItems.LIFE_AND_DEATH_SHAPE, itemStack, list);
            tooltipHelper(ModItems.SIGNED_PAPER, itemStack, list);
            tooltipHelper(ModItems.MERCENARY_CONTRACT, itemStack, list);
            tooltipHelper(ModItems.THROWING_KNIFE, itemStack, list);
            tooltipHelper(ModItems.THROWING_AXE, itemStack, list);
        }));
        registerClientEvents();
        setupItemCallbacks();
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.ANTIDOTE,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("cooldown"),
                (stack, world, entity, seed) -> (entity instanceof Player p && p.getCooldowns().isOnCooldown(ModItems.ANTIDOTE)) ? 1.0F : 0.0F);
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.BOMB, Noellesroles.id("visible"),
                (stack, world, entity, seed) -> {
                    if (entity instanceof Player player && player.level() != null) {
                        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(player.level());
                        if (gameWorldComponent != null && gameWorldComponent.isRole(player, ModRoles.BOMBER)) { return 1.0F; }
                    }
                    @SuppressWarnings("unused")
                    net.minecraft.world.item.component.CustomData customData = stack.getOrDefault(
                            net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                            net.minecraft.world.item.component.CustomData.EMPTY);
                    return 0.0F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("charging"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) { return 0.0F; }
                    var component = org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent.KEY
                            .maybePeek(player).orElse(null);
                    if (component == null) { return 0.0F; }
                    return component.aoeChargeTimer > 0 ? 1.0F : 0.0F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("charge"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) { return 0.0F; }
                    var component = org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent.KEY
                            .maybePeek(player).orElse(null);
                    if (component == null || component.aoeChargeTimer <= 0) { return 0.0F; }
                    return 1.0F - ((float) component.aoeChargeTimer
                            / org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem.CHARGE_TIME);
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("dash"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) { return 0.0F; }
                    var component = org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent.KEY
                            .maybePeek(player).orElse(null);
                    if (component == null || component.dashAnimTimer <= 0) { return 0.0F; }
                    return 1.0F;
                });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning() && SREClient.gameComponent.gameMode != null) {
                    return new MutableComponentResult(Component
                                    .translatable("message.tip.game_mode", SREClient.gameComponent.gameMode.getName())
                                    .withStyle(ChatFormatting.WHITE));
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && SREClient.areaComponent != null && minecraft != null
                    && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning() && SREClient.areaComponent.mapDisplayName != null) {
                    if (SREClient.areaComponent.mapDisplayName.isBlank()) { return null; }
                    return new MutableComponentResult(Component.translatable("message.tip.map_name", Component
                                            .translatable(SREClient.areaComponent.mapDisplayName))
                                    .withStyle(ChatFormatting.WHITE));
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (minecraft.player.isSpectator()) {
                        DeathPenaltyComponent dpcca = DeathPenaltyComponent.KEY.getNullable(minecraft.player);
                        if (dpcca != null && dpcca.hasPenalty()) {
                            long remainingTicks = dpcca.getDisplayPenaltyRemainingTicks();
                            if (remainingTicks > 0L) {
                                return new MutableComponentResult(Component
                                                .translatable("message.tip.death_penalty_with_timeout",
                                                        (remainingTicks + 19L) / 20L)
                                                .withStyle(ChatFormatting.YELLOW));
                            } else {
                                return new MutableComponentResult(Component.translatable("message.tip.death_penalty_inf")
                                                .withStyle(ChatFormatting.YELLOW));
                            }
                        }
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (GameUtils.isPlayerAliveAndSurvival(minecraft.player)) {
                        if (!SREClient.gameComponent.isSkillAvailable) {
                            return new MutableComponentResult(Component.translatable("message.tip.skill_disabled")
                                            .withStyle(ChatFormatting.RED));
                        }
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && !taskBlocks.isEmpty() && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    boolean canDisplay = false;
                    if (SREClient.isPlayerAliveAndInSurvival()) {
                        var playerMood = SREPlayerMoodComponent.KEY.getNullable(minecraft.player);
                        if (playerMood != null) { canDisplay = !playerMood.getTasks().isEmpty(); }
                    } else { canDisplay = true; }
                    if (canDisplay) {
                        return new MutableComponentResult(Component.translatable("message.tip.for_taskpoint",
                                                Component.keybind("key.noellesroles.taskinstinct"))
                                        .withStyle(ChatFormatting.WHITE));
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    var role = SREClient.gameComponent.getRole(minecraft.player);
                    if (role != null) {
                        if (role.canUseKiller() || role.canUseInstinct()) {
                            return new MutableComponentResult(Component.translatable("message.tip.for_killer",
                                                    Component.keybind("key." + SRE.MOD_ID + ".instinct"))
                                            .withStyle(ChatFormatting.WHITE));
                        } else if (GameUtils.isPlayerEliminated(minecraft.player)) {
                            return new MutableComponentResult(Component.translatable("message.tip.for_killer",
                                                    Component.keybind("key." + SRE.MOD_ID + ".instinct"))
                                            .withStyle(ChatFormatting.WHITE));
                        }
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    return new MutableComponentResult(Component.translatable("message.tip.voice_setting",
                                            Component.keybind("key.voice_chat")).withStyle(ChatFormatting.WHITE));
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (minecraft.player != null && (minecraft.player.hasEffect(ModEffects.SKILL_BANED)
                            || minecraft.player.hasEffect(ModEffects.SKILL_FREEZED))) {
                        return new MutableComponentResult(Component.translatable("message.tip.cant_use_skill")
                                        .withStyle(ChatFormatting.RED));
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && !taskBlocks.isEmpty()) {
                if (SREClient.gameComponent.isRunning()) {
                    boolean canDisplay = false;
                    canDisplay = NoellesrolesClient.isTaskInstinctEnabled;
                    if (canDisplay) {
                        return new MutableComponentResult(Component.translatable("message.tip.is_taskpoint_able")
                                        .withStyle(ChatFormatting.AQUA));
                    }
                }
            }
            return null;
        });
        registerEntityRenderers();
        registerScreens();
        bloodMain.init();
        registerCommands();
    }
    public static void suppressShowHelpUntilRelease() {
        SHOW_HELP_KEY_LATCH.suppressUntilRelease(showHelpDisplay);
    }

    private static void resetKeyLatches() {
        ROLE_INTRO_KEY_LATCH.reset();
        MAP_INTRO_KEY_LATCH.reset();
        ROLE_GUESS_NOTE_KEY_LATCH.reset();
        ABILITY_KEY_LATCH.reset();
        TASK_INSTINCT_OPTION_KEY_LATCH.reset();
        NEXT_ABILITY_KEY_LATCH.reset();
        TASK_INSTINCT_KEY_LATCH.reset();
        SHOW_HELP_KEY_LATCH.reset();
        FOOL_PRAYER_KEY_LATCH.reset();
    }

    public static void showHelpDisplayClicked(Minecraft client) {
        if (client == null || client.player == null)
            return;
        isShowHelpDisplay = !isShowHelpDisplay;
        io.wifi.utils.client.betterrender.OptimizedTextRenderer.INSTANCE.markTickDirty();
        if (isShowHelpDisplay) {
            client.player.displayClientMessage(Component.translatable("message.tip.show_help_display_enable")
                    .withStyle(ChatFormatting.GREEN), true);
        } else {
            client.player.displayClientMessage(Component.translatable("message.tip.show_help_display_disable")
                    .withStyle(ChatFormatting.RED), true);
        }
    }
    private void registerCommands() { SREClientCommand.register(); }
    public static void showBroadcastMessage(Component message) {
        var client = Minecraft.getInstance();
        if (client == null || client.level == null || message == null)
            return;
        long timer = client.level.getGameTime();
        currentBroadcastMessage.add(new BroadcastMessageInfo(message, timer + GameConstants.getInTicks(0,
                        SREClientConfig.HANDLER.instance().broadcasterMessageDuration)));
    }
    public void tooltipHelper(Item item, ItemStack itemStack, List<Component> list) {
        if (itemStack.is(item)) {
            list.addAll(TextUtils.getTooltipForItem(item, Style.EMPTY.withColor(TMMItemTooltips.REGULAR_TOOLTIP_COLOR)));
        }
    }
    public static boolean isPlayerInAdventureMode(AbstractClientPlayer targetPlayer) {
        if (targetPlayer == null) { return false; }
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.player != null && client.player.connection != null) {
            PlayerInfo entry = client.player.connection.getPlayerInfo(targetPlayer.getUUID());
            return entry != null && entry.getGameMode() == GameType.ADVENTURE;
        }
        return false;
    }
    public static AbstractClientPlayer captureFrozenPlayerSnapshotIfAbsent(ClientLevel clientLevel, AbstractClientPlayer p) {
        if (clientLevel == null || p == null) {
            return null;
        }
        UUID uuid = p.getUUID();
        clientPositions.putIfAbsent(uuid, p.position());
        return lastTimeStopRenderPlayer.computeIfAbsent(uuid, id -> {
            RemotePlayer value = new RemotePlayer(clientLevel, p.getGameProfile());
            value.setPos(p.position());
            value.setYRot(p.getYRot());
            value.setXRot(p.getXRot());
            value.setYBodyRot(p.yBodyRot);
            value.setYHeadRot(p.getYHeadRot());
            value.setItemInHand(InteractionHand.MAIN_HAND, p.getItemInHand(InteractionHand.MAIN_HAND));
            value.setPose(p.getPose());
            return value;
        });
    }
    static void resetTransientState() {
        currentBroadcastMessage.clear();
        lastTimeStopRenderPlayer.clear();
        targetPlayer = null;
        targetBody = null;
        JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
        JebBuiltInSkins.clear();
        SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
        enabledTaskMarkerPositions.clear();
        isTaskInstinctEnabled = false;
        insanityTime = 0;
        jebShuffleTime = 0;
        foolMeetingPauseHandled = false;
        repairHeldSearchTarget = null;
        prevGameRunningForHighlight = false;
        prevGhostEyeScanActive = false;
        prevHasEerieDomain = false;
        prevLocalPelicanStashed = false;
        prevPelicanStashedSignature = 0L;
        resetKeyLatches();
    }
    static void resetConnectionState() {
        taskBlocks.clear();
        TaskBlockOverlayRenderer.RoomDoorPositions.clear();
        myRoomNumber = null;
    }
    private static void tickHighlightInvalidation(Minecraft client) {
        if (client == null || client.player == null || client.level == null || SREClient.gameComponent == null) {
            if (prevGameRunningForHighlight || prevGhostEyeScanActive || prevHasEerieDomain
                    || prevLocalPelicanStashed || prevPelicanStashedSignature != 0L) {
                SREClient.cachedHighLightMap.clear();
                prevGameRunningForHighlight = false;
                prevGhostEyeScanActive = false;
                prevHasEerieDomain = false;
                prevLocalPelicanStashed = false;
                prevPelicanStashedSignature = 0L;
            }
            return;
        }
        boolean running = SREClient.gameComponent.isRunning();
        LocalPlayer self = client.player;
        SRERole selfRole = SREClient.gameComponent.getRole(self);
        boolean isGhostEye = selfRole != null && selfRole.identifier().equals(ModRoles.GHOST_EYE_ID);
        boolean ghostEyeScan = false;
        if (running && isGhostEye) {
            var geComp = org.agmas.noellesroles.game.roles.vigilante.ghost_eye.GhostEyePlayerComponent.KEY
                    .maybePeek(self).orElse(null);
            if (geComp != null && geComp.revealTicks > 0) {
                ghostEyeScan = true;
            } else {
                int intervalTicks = GameConstants.getInTicks(0,
                        org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().ghostEyeScanInterval);
                if (intervalTicks > 0) {
                    ghostEyeScan = client.level.getGameTime() % intervalTicks
                            < org.agmas.noellesroles.game.roles.vigilante.ghost_eye.GhostEyePlayerComponent.REVEAL_TICKS;
                }
            }
        }
        boolean hasEerieDomain = self.hasEffect(ModEffects.EERIE_DOMAIN);
        boolean localStashed = PelicanManager.isStashed(self);
        long stashedSig = 0L;
        int stashedCount = 0;
        for (Player p : client.level.players()) {
            if (PelicanManager.isStashed(p)) {
                UUID id = p.getUUID();
                stashedSig += id.getMostSignificantBits() ^ (id.getLeastSignificantBits() * 31L);
                stashedCount++;
            }
        }
        stashedSig ^= ((long) stashedCount << 48);
        if (prevGameRunningForHighlight != running
                || prevGhostEyeScanActive != ghostEyeScan
                || prevHasEerieDomain != hasEerieDomain
                || prevLocalPelicanStashed != localStashed
                || prevPelicanStashedSignature != stashedSig) {
            SREClient.cachedHighLightMap.clear();
            prevGameRunningForHighlight = running;
            prevGhostEyeScanActive = ghostEyeScan;
            prevHasEerieDomain = hasEerieDomain;
            prevLocalPelicanStashed = localStashed;
            prevPelicanStashedSignature = stashedSig;
        }
    }
}
