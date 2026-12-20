package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.game.ServerDisconnect;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;

/** Send the validated server data only. Clients never consult local server packs after joining. */
public record RoleCatalogSync(String data) implements CustomPacketPayload {
    public static final Type<RoleCatalogSync> TYPE = new Type<>(SreRoleRegistries.id("role_catalog_v3"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RoleCatalogSync> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUtf(payload.data, 1000000), buf -> new RoleCatalogSync(buf.readUtf(1000000)));

    @Override public Type<RoleCatalogSync> type() { return TYPE; }
    private static final Map<net.minecraft.server.network.ServerGamePacketListenerImpl, Long> SENT = new WeakHashMap<>();
    private static long cachedRevision = -1;
    private static RoleCatalogSync cached;

    static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
        PayloadTypeRegistry.playS2C().register(RoleSkillCue.TYPE, RoleSkillCue.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!RolePacks.pairedSync()) send(handler.player, snapshot());
        });
        ServerDisconnect.handler((handler, server) -> SENT.remove(handler));
    }
    private static RoleCatalogSync snapshot() {
        long revision = RolePacks.revision();
        if (cachedRevision == revision && cached != null) return cached;
        var json = new JsonObject();
        RolePacks.active().entries().forEach((id, entry) -> {
            if (entry.definition() != null) json.add(id.toString(), entry.data());
        });
        cached = new RoleCatalogSync(json.toString());
        cachedRevision = revision;
        return cached;
    }

    /** Vanilla bundles deliver both existing payloads in order in a single client tick. */
    static void sendPaired(ServerPlayer player, CustomPacketPayload projection) {
        long revision = RolePacks.revision();
        if (Objects.equals(SENT.get(player.connection), revision) || !ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, projection);
            return;
        }
        player.connection.send(new ClientboundBundlePacket(List.of(
                ServerPlayNetworking.createS2CPacket(snapshot()), ServerPlayNetworking.createS2CPacket(projection))));
        SENT.put(player.connection, revision);
    }
    static void broadcast(MinecraftServer server) {
        if (server == null || server.getPlayerList() == null || server.getPlayerCount() == 0) return;
        var payload = snapshot();
        for (var player : server.getPlayerList().getPlayers()) send(player, payload);
    }
    private static void send(ServerPlayer player, RoleCatalogSync payload) {
        if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, payload);
    }

    public void apply() {
        Map<ResourceLocation, RoleDataPackReloadListener.Entry> entries = new TreeMap<>();
        JsonParser.parseString(data).getAsJsonObject().entrySet().forEach(e -> {
            var id = ResourceLocation.parse(e.getKey());
            var source = List.of("server");
            try {
                entries.put(id, RoleDataPackReloadListener.parse(id, e.getValue().getAsJsonObject(), source));
            } catch (RuntimeException failure) {
                entries.put(id, RoleDataPackReloadListener.invalid(id, source, failure));
            }
        });
        RolePacks.receive(entries);
    }
}
