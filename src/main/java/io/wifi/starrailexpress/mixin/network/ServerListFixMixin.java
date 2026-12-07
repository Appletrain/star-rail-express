// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.network;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.status.ClientStatusPacketListener;
import net.minecraft.network.protocol.status.ClientboundStatusResponsePacket;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(ClientboundStatusResponsePacket.class)
public abstract class ServerListFixMixin implements Packet<ClientStatusPacketListener> {
}
