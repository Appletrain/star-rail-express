// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;
import com.google.common.reflect.Reflection;
import io.wifi.ConfigCompact.ConfigEvents;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.api.RoundCleanup;
import io.wifi.starrailexpress.api.SkillExtensions;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.EmptyGameReplayManager;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.ReplayApiInitializer;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeModifiers;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.*;
import io.wifi.starrailexpress.network.NetworkStatistics;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.SyncRoomToPlayerPayload;
import io.wifi.starrailexpress.register.SRECommandRegister;
import io.wifi.starrailexpress.register.SREEventRegister;
import io.wifi.starrailexpress.register.SREPayloadRegister;
import io.wifi.starrailexpress.register.SREReceiverRegister;
import io.wifi.starrailexpress.roster.RoleRosterManager;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.CustomMotdManager;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.WaypointInitUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.client.utils.OpenScreenManager;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;
public class SRE extends StarRailExpressID implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static MinecraftServer SERVER;
    public static SREMurderGameMode GAME;
    public static GameReplayManager REPLAY_MANAGER = new EmptyGameReplayManager();
    public static final SRENetworking NETWORKING = new SRENetworking();
    public static boolean isLobby = false;
    public static final ResourceLocation COMMAND_ACCESS = id("commandaccess");
    public static @NotNull ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, name); }
    public static void SendRoomInfoToPlayer(ServerPlayer player) {
        ServerPlayNetworking.send(player, new SyncRoomToPlayerPayload(new java.util.HashMap<>(GameUtils.roomToPlayer)));
    }
    public static boolean canSeeBarrier() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT && SREClient.canSeeBarrier();
    }
    @Override public void onInitialize() {
        io.wifi.starrailexpress.contract.match.PlayerParticipation.install(
                io.wifi.starrailexpress.game.GameUtils::isPlayerAliveAndSurvival);
        io.wifi.starrailexpress.contract.match.PlayerParticipation.installExclusion(
                io.wifi.starrailexpress.api.PlayerParticipationFilter::isExcluded);
        io.wifi.starrailexpress.contract.match.PlayerMatchStats.installTotalGamesPlayed(
                PlayerStatsManager::getTotalGamesPlayed);
        io.wifi.starrailexpress.game.MatchCheckpointService.install(
                new io.wifi.starrailexpress.game.MatchCheckpointService.BodyAdapter() {
                    @Override
                    public net.minecraft.world.entity.EntityType<? extends Entity> entityType() {
                        return TMMEntities.PLAYER_BODY;
                    }

                    @Override
                    public java.util.UUID ownerOf(Entity entity) {
                        return entity instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity body
                                ? body.getPlayerUuid()
                                : null;
                    }
                });
        io.wifi.starrailexpress.register.PlayerConnectionHooks.register();
        RoundCleanup.require(ResourceLocation.parse("noellesroles:singer"));
        RoundCleanup.require(ResourceLocation.parse("harpymodloader:modifiers"));
        SkillExtensions.require(ResourceLocation.parse("noellesroles:skills"),
                ResourceLocation.parse("noellesroles:exampler"), ResourceLocation.parse("noellesroles:imitator"));
        CustomMotdManager.init();
        OpenScreenManager.init();
        initConfig();
        initConstants();
        io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent.installSafeSlots();
        WaypointInitUtil.initialize();
        ReplayApiInitializer.init();
        SREEventRegister.registerEventHandlers();
        PlayerJoinUtils.register();
        SREEventRegister.registerServerLifecycleEvents();
        initRegistries();
        NetworkStatistics.getInstance().initialize();
        SRECommandRegister.registerCommandArgumentTypes();
        SRECommandRegister.registerCommands();
        SREEventRegister.registerServerPlayConnectionEvents();
        PlayerStatsManager.registerEvents();
        BackpackManager.registerEvents();
        RoleRosterManager.registerEvents();
        SREPayloadRegister.registerPayloadTypes();
        SREReceiverRegister.registerGlobalReceivers();
        SREEventRegister.registerPlayerCopyEvent();
        Scheduler.init();
        initCCAAuto();
        SpecialGameModeRoles.init();
        SpecialGameModeModifiers.init();
        io.wifi.starrailexpress.api.registry.CarryEntityRuntime.install();
        io.wifi.starrailexpress.api.registry.RolePacks.installLifecycle();
        if (!io.wifi.starrailexpress.api.registry.RolePacks.hasExtensionHost()) {
            io.wifi.starrailexpress.api.registry.RolePacks.bootstrapExtensions(null);
        }
    }
    private void initCCAAuto() {
        TMMRoles.addRoleComponents(SREPlayerAFKComponent.KEY);
        TMMRoles.addRoleComponents(DynamicShopComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerPsychoComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerMoodComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerNoteComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerPoisonComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerShopComponent.KEY);
        TMMRoles.addRoleComponents(ExtraSlotComponent.KEY);
    }
    private void initConfig() {
        ConfigEvents.register();
        SREConfig.instance().init();
        HarpyModLoaderConfig.HANDLER.nothing();
        NoellesRolesConfig.HANDLER.nothing();
        SpawnInfoConfig.HANDLER.nothing();
        StupidExpressConfig.HANDLER.nothing();
    }
    public static void initConstants() { GameConstants.init(); }
    private void initRegistries() {
        Reflection.initialize(SREDataComponentTypes.class);
        TMMSounds.initialize();
        TMMEntities.initialize();
        TMMBlocks.initialize();
        TMMItems.initialize();
        TMMBlockEntities.initialize();
        TMMParticles.initialize();
        TMMDescItems.register();
    }
    public static boolean isSkyVisible(@NotNull Entity player) {
        return player.level().canSeeSky(BlockPos.containing(player.getEyePosition()));
    }
    public static boolean isSkyVisibleAdjacent(@NotNull Entity player) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        BlockPos playerPos = BlockPos.containing(player.getEyePosition());
        var chunkPos = player.chunkPosition();
        var chunk = player.level().getChunk(chunkPos.x, chunkPos.z);
        var hm = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING);
        for (int x = -1; x <= 1; x += 2) {
            for (int z = -1; z <= 1; z += 2) {
                mutable.set(playerPos.getX() + x, playerPos.getY(), playerPos.getZ() + z);
                int top = hm.getFirstAvailable(mutable.getX() & 15, mutable.getZ() & 15) - 1;
                if (top < player.getY() + 3) {
                    return !(player.level().getBlockState(playerPos).getBlock() instanceof DoorPartBlock);
                }
            }
        }
        return false;
    }
    public static boolean isExposedToWind(@NotNull Entity player) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        BlockPos playerPos = BlockPos.containing(player.getEyePosition());
        for (int x = 0; x <= 10; x++) {
            mutable.set(playerPos.getX() - x, player.getEyePosition().y(), playerPos.getZ());
            if (!player.level().canSeeSky(mutable)) return false;
        }
        return true;
    }
    public static boolean isPlayerInGame(Player player) { return GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player); }
    public static class SRENetworking {
        public void sendToAllPlayers(CustomPacketPayload packet) {
            if (SERVER != null) {
                for (ServerPlayer player : SERVER.getPlayerList().getPlayers()) { PacketTracker.sendToClient(player, packet); }
            }
        }
    }
}
