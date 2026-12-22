// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.register;

import io.wifi.starrailexpress.api.RoundRules;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.content.vote.network.VoteCastC2SPacket;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.*;
import io.wifi.starrailexpress.network.original.*;
import io.wifi.starrailexpress.network.packet.ModVersionPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
public class SREReceiverRegister {
    public static void registerGlobalReceivers() {
        net.exmo.sre.meeting.MeetingManager.register();
        net.exmo.sre.meeting.MeetingReportServerHandler.register();
        org.agmas.noellesroles.game.roles.neutral.pelican.PelicanMeetingHandler.register();
        org.agmas.noellesroles.role.ModMeetingRoles.init();
        org.agmas.noellesroles.role.ModMeetingRoleEvents.register();
        ServerPlayNetworking.registerGlobalReceiver(net.exmo.sre.meeting.network.MeetingSpeakC2SPayload.ID,
                (payload, context) -> context.server().execute(() -> net.exmo.sre.meeting.MeetingManager.setManualSpeaking(context.player(), payload.speaking())));
        ServerPlayNetworking.registerGlobalReceiver(net.exmo.sre.meeting.network.MeetingSkipC2SPayload.ID,
                (payload, context) -> context.server().execute(() -> net.exmo.sre.meeting.MeetingManager.setSkipVote(context.player(), payload.skip())));
        UpdateNameTagSelectedPayload.registerReceiver();
        ServerPlayNetworking.registerGlobalReceiver(VoteCastC2SPacket.TYPE,
                (packet, context) -> VoteManager.handleVoteCast(context.player(), packet.optionIndices()));
        ServerPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.packet.WaypointDeleteC2SPayload.ID,
                new io.wifi.starrailexpress.network.packet.WaypointDeleteC2SPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(KnifeStabPayload.ID, new KnifeStabPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(ModVersionPacket.ID, new ModVersionPacket.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(net.exmo.sre.record.network.RecordListRequestC2SPayload.ID,
                (payload, context) -> net.exmo.sre.record.MatchRecordService.openListWindow(context.player(), payload.offset(), payload.limit()));
        ServerPlayNetworking.registerGlobalReceiver(net.exmo.sre.record.network.RecordReplayRequestC2SPayload.ID,
                (payload, context) -> net.exmo.sre.record.MatchRecordService.openReplayFor(context.player(), payload.matchId()));
        ServerPlayNetworking.registerGlobalReceiver(GunShootPayload.ID, new GunShootPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(SniperShootPayload.TYPE, new SniperShootPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(StoreBuyPayload.ID, new StoreBuyPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(StoreOfferBuyPayload.ID, StoreOfferBuyPayload::receive);
        io.wifi.starrailexpress.cca.SREPlayerShopComponent.registerReconnect();
        ServerPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.shop.network.ShopPriceRequestC2SPayload.TYPE,
                (payload, context) -> context.server().execute(() -> io.wifi.starrailexpress.shop.ShopPriceSyncServer.handleRequest(context.player(), payload.hash())));
        ServerPlayNetworking.registerGlobalReceiver(NoteEditPayload.ID, new NoteEditPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(RequestOpenClueArchivePayload.ID, new RequestOpenClueArchivePayload.Receiver());
        EntityInteractionBlockServerNetwork.register();
        MinigameQuestServerNetwork.register();
        TicketOfficeServerNetwork.register();
        EffectGeneratorServerNetwork.register();
        DrawingBoardServerNetwork.register();
        ServerPlayNetworking.registerGlobalReceiver(SecurityCameraExitRequestPayload.ID, new SecurityCameraExitRequestPayload.ServerReceiver());
        ServerPlayNetworking.registerGlobalReceiver(ToggleParticipationC2SPayload.ID, new ToggleParticipationC2SPayload.ServerReceiver());
        ServerPlayNetworking.registerGlobalReceiver(JoinSpecGroupPayload.ID, SREReceiverRegister::joinVoice);
        ServerPlayNetworking.registerGlobalReceiver(NunchuckHitPayload.ID, new NunchuckHitPayload.Receiver());
        ServerPlayNetworking.registerGlobalReceiver(RoleRosterUpdatePayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!player.hasPermissions(2)) {
                    player.displayClientMessage(Component.translatable("sre.command.permission_denied").withStyle(ChatFormatting.RED), true);
                    return;
                }
                if (!SREConfig.instance().enableRoster) {
                    player.displayClientMessage(Component.translatable("sre.command.not_enabled").withStyle(ChatFormatting.RED), true);
                    return;
                }
                switch (payload.action()) {
                    case "set" -> io.wifi.starrailexpress.roster.RoleRosterManager.setFromJson(payload.json());
                    case "enable" -> io.wifi.starrailexpress.roster.RoleRosterManager.setEnabled(true);
                    case "disable" -> io.wifi.starrailexpress.roster.RoleRosterManager.setEnabled(false);
                    case "clear" -> io.wifi.starrailexpress.roster.RoleRosterManager.clear();
                    default -> {}
                }
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(MapIntroRequestPayload.ID,
                (payload, context) -> context.server().execute(() -> sendMapIntro(context.player())));
        ServerPlayNetworking.registerGlobalReceiver(
                io.wifi.starrailexpress.network.gamemode.RoleDraftSelectC2SPayload.ID,
                (payload, context) -> {
                    ServerPlayer player = context.player();
                    context.server().execute(() -> {
                        if (player == null || !(player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
                            return;
                        }
                        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(serverLevel);
                        if (!gameWorld.isRunning()) {
                            return;
                        }
                        String roleId = payload.roleId();
                        if (roleId == null || roleId.isBlank() || roleId.length() > 128) {
                            return;
                        }
                        var activeMode = gameWorld.getModeRuntime();
                        if (activeMode instanceof io.wifi.starrailexpress.game.modes.SRERoleRotationGameMode rotationMode
                                && "role_rotation".equals(payload.modePath())) {
                            rotationMode.handleSelectPacket(player, roleId);
                        } else if (activeMode instanceof io.wifi.starrailexpress.game.modes.SRERolePickGameMode pickMode
                                && "role_pick".equals(payload.modePath())) {
                            pickMode.handleSelectPacket(player, roleId);
                        }
                    });
                });
        ServerPlayNetworking.registerGlobalReceiver(MapRotationTogglePayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!player.hasPermissions(2)) {
                    player.displayClientMessage(Component.translatable("sre.command.permission_denied").withStyle(ChatFormatting.RED), true);
                    return;
                }
                var mapConfig = io.wifi.starrailexpress.game.data.ServerMapConfig.getInstance(player.server);
                var entry = mapConfig.getMapById(payload.mapId());
                if (entry == null) return;
                entry.canSelect = payload.enabled();
                mapConfig.saveConfig(player.server);
                broadcastMapRotation(player.server);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(net.exmo.sre.client.chat.ChatDialogueAdvancePayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            var mgr = net.exmo.sre.client.chat.ChatDialogueManager.getInstance(player.getServer());
            var data = mgr.get(payload.dialogueId());
            if (data == null) return;
            int idx = payload.lineIndex();
            if (idx < 0 || idx >= data.lines.size()) return;
            if (!ServerPacketPreconditions.validateAndConsumeDialogueStep(player, payload.dialogueId(), idx, 64.0)) { return; }
            var line = data.lines.get(idx);
            if (payload.choiceIndex() >= 0) {
                if (!line.hasChoices()) return;
                int choiceIndex = payload.choiceIndex();
                if (choiceIndex < 0 || choiceIndex >= line.choices.size()) return;
                var choice = line.choices.get(choiceIndex);
                executeDialogueCommand(context, choice.command, choice.runsOnServer());
                if (choice.opensDialogue()) {
                    var nextDialogue = mgr.get(choice.nextDialogue);
                    if (nextDialogue != null) {
                        net.exmo.sre.client.chat.OpenChatDialoguePayload.sendToPlayer(player, nextDialogue, payload.focusEntityId());
                    }
                }
                return;
            }
            executeDialogueCommand(context, line.command, line.runsOnServer());
        });
    }
    private static void broadcastMapRotation(net.minecraft.server.MinecraftServer server) {
        var mapConfig = io.wifi.starrailexpress.game.data.ServerMapConfig.getInstance(server);
        if (mapConfig.getMaps() == null) return;
        List<MapRotationSyncPayload.Entry> entries = new ArrayList<>();
        for (var entry : mapConfig.getMaps()) {
            if (entry != null && entry.id != null && !entry.id.isBlank()) {
                entries.add(new MapRotationSyncPayload.Entry(entry.id, entry.canSelect));
            }
        }
        MapRotationSyncPayload payload = new MapRotationSyncPayload(entries);
        for (ServerPlayer online : server.getPlayerList().getPlayers()) ServerPlayNetworking.send(online, payload);
    }
    private static void sendMapIntro(ServerPlayer player) {
        if (!RoundRules.active().allowIntro(player)) return;
        ArrayList<MapIntroSyncPayload.MapJson> maps = new ArrayList<>();
        ArrayList<MapIntroSyncPayload.VoteMap> voteMaps = new ArrayList<>();
        Path mapsDir = player.server.getWorldPath(LevelResource.ROOT).resolve("train_maps").toAbsolutePath().normalize();
        for (String mapId : io.wifi.starrailexpress.game.MapManager.getAvailableMaps(player.serverLevel(), false)) {
            try {
                Path path = mapsDir.resolve(mapId + ".json").normalize();
                if (!path.startsWith(mapsDir) || !Files.isRegularFile(path)) continue;
                maps.add(new MapIntroSyncPayload.MapJson(mapId, Files.readString(path, StandardCharsets.UTF_8)));
            } catch (Exception e) {
                SRE.LOGGER.warn("Failed to read map intro json for {}", mapId, e);
            }
        }
        var mapConfig = io.wifi.starrailexpress.game.data.ServerMapConfig.getInstance(player.server);
        if (mapConfig.getMaps() != null) {
            for (var entry : mapConfig.getMaps()) {
                if (entry == null || entry.id == null || entry.id.isBlank()) continue;
                voteMaps.add(new MapIntroSyncPayload.VoteMap(
                        entry.id, entry.displayName, entry.minCount, entry.maxCount, entry.canSelect,
                        entry.gameModes == null ? List.of() : entry.gameModes));
            }
        }
        var config = org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance();
        ServerPlayNetworking.send(player, new MapIntroSyncPayload(maps, voteMaps, config.maChenXuMaps, config.swastMaps,
                config.underwaterRolesMaps, config.airRolesMaps, config.trapRolesMaps, config.horseRolesMaps));
        RoundRules.active().sentIntro(player);
    }
    private static void executeDialogueCommand(ServerPlayNetworking.Context context, String command, boolean runOnServer) {
        if (!runOnServer || command == null || command.isBlank()) return;
        context.player().getServer().getCommands().performPrefixedCommand(
                context.player().createCommandSourceStack().withPermission(2).withSuppressedOutput(), command);
    }
    private static void joinVoice(JoinSpecGroupPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer sp = context.player();
        if (payload.isJoin()) {
            if (GameUtils.isPlayerSpectator(sp)) TrainVoicePlugin.addPlayer(sp.getUUID());
        } else { TrainVoicePlugin.resetPlayer(sp.getUUID()); }
    }
}
