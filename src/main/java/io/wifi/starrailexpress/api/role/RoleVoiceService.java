package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import de.maxhenkel.voicechat.api.Group;
import net.minecraft.resources.ResourceLocation;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.UUID;

/** Keep Simple Voice Chat handles inside the engine. Read the current server on each operation. */
public final class RoleVoiceService {
    private static final String QUIET_GROUP = "SRE Quiet";
    private static final Map<ResourceLocation, UUID> CHANNELS = new ConcurrentHashMap<>();
    private static volatile boolean spatialReplay;

    private RoleVoiceService() {}

    public static void registerLifecycle() {
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayer) leaveIsolated(player.getUUID());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> leaveIsolated(handler.player.getUUID()));
        OnGameEnd.EVENT.register((level, game) -> level.players().forEach(player -> leaveIsolated(player.getUUID())));
    }

    public static boolean available() {
        return TrainVoicePlugin.SERVER_API != null;
    }

    /** Hidden channels are allocated per server and expire when their last listener leaves. */
    public static void joinIsolated(UUID id, ResourceLocation key, boolean muteSpectators) {
        var api = TrainVoicePlugin.SERVER_API;
        if (api == null) return;
        var connection = api.getConnectionOf(id);
        if (connection == null) return;
        var channelId = CHANNELS.computeIfAbsent(key, ignored -> UUID.randomUUID());
        var group = api.getGroup(channelId);
        String name = muteSpectators ? QUIET_GROUP : "SRE Voice";
        if (group == null) {
            group = api.groupBuilder().setId(channelId).setName(name)
                    .setHidden(true).setPersistent(false).setType(Group.Type.ISOLATED).build();
        }
        if (group == null || group.getType() != Group.Type.ISOLATED || !name.equals(group.getName()))
            throw new IllegalStateException("Incompatible role voice channel " + key);
        connection.setGroup(group);
    }

    public static void leaveIsolated(UUID id) {
        var api = TrainVoicePlugin.SERVER_API;
        if (api == null || CHANNELS.isEmpty()) return;
        var connection = api.getConnectionOf(id);
        var group = connection == null ? null : connection.getGroup();
        if (group != null && CHANNELS.containsValue(group.getId())) connection.setGroup(null);
    }

    public static void resetChannels() { CHANNELS.clear(); }

    public static void joinSpectators(UUID id) {
        TrainVoicePlugin.addPlayer(id);
    }

    /** Leave the spectator channel without dropping an unrelated private group. */
    public static void leaveSpectators(UUID id) {
        var api = TrainVoicePlugin.SERVER_API;
        var spectators = TrainVoicePlugin.GROUP;
        if (api == null || spectators == null) return;
        var connection = api.getConnectionOf(id);
        var group = connection == null ? null : connection.getGroup();
        if (group != null && spectators.getId().equals(group.getId())) connection.setGroup(null);
    }

    /** Record living players spatially and suppress spectator speech in Replay Voice Chat. */
    public static void enableSpatialReplay() { spatialReplay = true; }
    public static boolean spatialReplayEnabled() { return spatialReplay; }

    public static boolean muteSpectatorsInReplay() {
        if (spatialReplay) return true;
        var client = TrainVoicePlugin.CLIENT_API;
        var group = client == null ? null : client.getGroup();
        return group != null && group.isHidden() && group.getType() == Group.Type.ISOLATED
                && QUIET_GROUP.equals(group.getName());
    }
}
