// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.register;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.replay.EmptyGameReplayManager;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.PlayerMountainHandler;
import io.wifi.starrailexpress.game.ServerDisconnect;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.network.*;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.init.RoleShopHandler;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
public class SREEventRegister {
    public static void registerEventHandlers() {
        // Fabric dispatches attack callbacks before ServerPlayer.attack, including role-specific hit effects.
        var propGuard = SRE.id("prop_guard");
        AttackEntityCallback.EVENT.addPhaseOrdering(propGuard, Event.DEFAULT_PHASE);
        AttackEntityCallback.EVENT.register(propGuard, (player, world, hand, target, hit) ->
                player.getItemInHand(hand).getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem
                        ? InteractionResult.SUCCESS : InteractionResult.PASS);
        PlayerInteractionHandler.register();
        EntityInteractionHandler.register();
        AFKEventHandler.register();
        PlayerMountainHandler.register();
        OnGameEnd.EVENT.register((serverLevel, __cca) -> {
            RefugeeComponent.KEY.get(serverLevel).clear();
            io.wifi.starrailexpress.contract.match.MatchCheckpointApi.clearLevel(serverLevel);
            // During settlement the level's entity list may already be empty while the
            // player is still connected. Send once per online player in this dimension.
            for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
                if (!player.level().dimension().equals(serverLevel.dimension())) continue;
                SREGameWorldComponent.perPlayerDarknessTime.remove(player.getUUID());
                PacketTracker.sendToClient(player, new OnGameFinishedPayload());
            }
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                io.wifi.starrailexpress.game.MapContentVersion.markAreaBlockEdited(serverLevel, pos);
            }
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world instanceof net.minecraft.server.level.ServerLevel serverLevel
                    && player != null && player.isCreative() && !player.isSpectator() && hitResult != null) {
                if (!io.wifi.starrailexpress.game.MapContentVersion.markAreaBlockEdited(serverLevel, hitResult.getBlockPos())) {
                    io.wifi.starrailexpress.game.MapContentVersion.markAreaBlockEdited(
                            serverLevel, hitResult.getBlockPos().relative(hitResult.getDirection()));
                }
            }
            return InteractionResult.PASS;
        });
        OnGameStarted.EVENT.register(serverLevel -> {
            RefugeeComponent.KEY.get(serverLevel).clear();
            io.wifi.starrailexpress.contract.match.MatchCheckpointApi.clearLevel(serverLevel);
            for (ServerPlayer player : serverLevel.players()) {
                PacketTracker.sendToClient(player, new OnGameStartedPayload());
                if (player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE) {
                    net.exmo.sre.camera.AdvancedCameraCommand.sendIntro(player,
                            net.exmo.sre.camera.AdvancedCameraCommand.DEFAULT_INTRO_DURATION,
                            net.exmo.sre.camera.AdvancedCameraCommand.DEFAULT_INTRO_DISTANCE,
                            net.exmo.sre.camera.AdvancedCameraCommand.DEFAULT_INTRO_HEIGHT);
                }
            }
        });
    }
    public static void registerServerLifecycleEvents() {
        io.wifi.starrailexpress.sponsor.SponsorIntroEvents.register();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            SREConfig.HANDLER.syncToClient(handler.getPlayer());
            StupidExpressConfig.HANDLER.syncToClient(handler.getPlayer());
            io.wifi.starrailexpress.sponsor.SponsorManager.syncTo(handler.getPlayer());
            SRE.isLobby = SREConfig.instance().isLobby;
            sender.sendPacket(new IsLobbyConfigPayload(SRE.isLobby));
        });
        EntitySleepEvents.ALLOW_SLEEP_TIME.register((player, pos, isNight) ->
                SREGameWorldComponent.KEY.get(player.level()).isRunning() ? InteractionResult.SUCCESS : InteractionResult.PASS);
        GameUtils.registerEventForServerTickForDoingResetTasks();
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.flushPendingSaves();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.flushPendingSaves();
            }
            SRE.SERVER = null;
            SRE.GAME = null;
            SRE.isLobby = false;
            SRE.REPLAY_MANAGER = new EmptyGameReplayManager();
            GameReplayManager.playerNames.clear();
            ReplayBoardService.clearAnimations();
            GameUtils.resetServerState();
            SREGameWorldComponent.perPlayerDarknessTime.clear();
            org.agmas.noellesroles.scene.SceneTaskManager.clearAll();
            VoteManager.resetServerState();
            ServerMapConfig.reset();
            net.exmo.sre.client.chat.ChatDialogueManager.reset();
            ServerPacketPreconditions.clearAllRuntimeSessions();
            io.wifi.starrailexpress.game.ChunkSectionPaletteResetEngine.invalidateAll();
            io.wifi.starrailexpress.content.block_entity.EntityInteractionBlockEntity.clearTeleportRegistry();
            io.wifi.starrailexpress.content.block.SecurityMonitorBlock.clearServerSessions();
            org.agmas.noellesroles.content.item.ZeroOneFiveGunItem.clearRuntimeState();
            org.agmas.noellesroles.component.DeathPenaltyComponent.clearAllAdminHints();
            io.wifi.starrailexpress.contract.match.MatchCheckpointApi.clearAll();
            SREGameModes.GAME_MODES.values().forEach(mode -> mode.resetServerState());
        });
        VoteManager.registerEvents();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.LOAD.register((server, world) -> {
            var game = SREGameWorldComponent.KEY.get(world);
            if (game.interruptedSave() || !game.getRoles().isEmpty()) {
                game.clearRoleMap(false);
                io.wifi.starrailexpress.cca.SREGameRoundEndComponent.KEY.get(world).resetForNewGame();
                io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(world).reset();
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            io.wifi.starrailexpress.game.ProductionBalance.checkGunDropProvider();
            SRE.SERVER = server;
            SRE.isLobby = SREConfig.instance().isLobby;
            VoteManager.init(server);
            RoleShopHandler.shopRegister();
            SRE.initConstants();
            SRE.GAME = new SREMurderGameMode(SRE.id("murder"));
            ServerMapConfig.getInstance(server);
            net.exmo.sre.client.chat.ChatDialogueManager.getInstance(server);
            SRE.REPLAY_MANAGER = new GameReplayManager(server);
            SyncMapConfigPayload.sendToAllPlayers();
            io.wifi.starrailexpress.sponsor.SponsorManager.fetchAsync(server);
        });
        ServerTickEvents.START_SERVER_TICK.register(serv -> {
            io.wifi.starrailexpress.game.MatchCheckpointService.tick(serv);
        });
        ServerTickEvents.END_SERVER_TICK.register(serv -> {
            io.wifi.starrailexpress.game.MatchCheckpointService.tick(serv);
            VoteManager.onServerTick();
            ReplayBoardService.tick(serv);
        });
    }
    public static void registerServerPlayConnectionEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (handler.player.isDeadOrDying()) {
                ServerPlayer deadPlayer = handler.player;
                server.execute(() -> {
                    if (deadPlayer.connection != null && deadPlayer.isDeadOrDying()) {
                        deadPlayer.connection.player = server.getPlayerList().respawn(
                                deadPlayer, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
                    }
                });
            }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(handler.player.level());
            if (SRE.REPLAY_MANAGER != null && gameWorldComponent.getRole(handler.player) != null) {
                SRE.REPLAY_MANAGER.addEvent(GameReplayData.EventType.PLAYER_JOIN, handler.player.getUUID(), null, null, handler.player.getScoreboardName());
            }
            io.wifi.starrailexpress.util.WaypointSync.syncTo(handler.player);
            io.wifi.starrailexpress.shop.ShopPriceSyncServer.syncTo(handler.player);
        });
        ServerDisconnect.connection((handler, server) -> {
            var player = handler.player;
            ServerPacketPreconditions.clearPlayerSessions(player.getUUID());
            io.wifi.starrailexpress.content.block.SecurityMonitorBlock.clearServerSession(player.getUUID());
            org.agmas.noellesroles.scene.SceneTaskManager.clear(player.getUUID());
            org.agmas.noellesroles.component.DeathPenaltyComponent.clearAdminHint(player.getUUID());
        });
        ServerDisconnect.round((handler, server) -> {
            var player = handler.player;
            io.wifi.starrailexpress.api.RoleVisibilityService.get(player.serverLevel()).disconnect(player.getUUID());
            SREGameWorldComponent.perPlayerDarknessTime.remove(player.getUUID());
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            var psychocca = SREPlayerPsychoComponent.KEY.get(player);
            if (psychocca.psychoTicks > 0) {
                psychocca.stopPsychoAndRefreshPsychoCount(true);
                psychocca.sync();
            }
            var rfcca = RefugeeComponent.KEY.get(player.level());
            if (rfcca.isAnyRevivals) rfcca.players_stats.remove(player.getUUID());
            if (SRE.REPLAY_MANAGER != null && gameWorldComponent.getRole(player) != null) {
                SRE.REPLAY_MANAGER.addEvent(GameReplayData.EventType.PLAYER_LEAVE, player.getUUID(), null, null, player.getScoreboardName());
            }
        });
    }
    public static void registerPlayerCopyEvent() {
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> SyncMapConfigPayload.sendToPlayer(newPlayer));
    }
}
