// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;

import net.fabricmc.fabric.api.networking.v1.FabricServerConfigurationNetworkHandler;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.jetbrains.annotations.ApiStatus;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/** Vanilla keeps polling the configuration connection, including keepalives, while this task waits. */
@ApiStatus.Internal
public record WorldAdmissionTask(MinecraftServer server, Connection connection,
                                 ServerConfigurationPacketListenerImpl listener) implements ConfigurationTask {
    private static final Type TYPE = new Type("starrailexpress:world_admission");

    @Override public Type type() { return TYPE; }

    @Override public void start(Consumer<Packet<?>> sender) {
        LoginAdmission.submit(server, this::connected, this::resume);
    }

    private boolean connected() {
        return connection.getPacketListener() == listener && listener.isAcceptingMessages();
    }

    private void resume() {
        try {
            ((FabricServerConfigurationNetworkHandler) listener).completeTask(TYPE);
        } catch (RuntimeException failure) {
            // A delayed task no longer has the inbound packet handler's exception boundary.
            LoggerFactory.getLogger(WorldAdmissionTask.class).error("Could not finish player configuration", failure);
            if (connected()) connection.disconnect(Component.translatable("multiplayer.disconnect.invalid_player_data"));
        }
    }
}
