package io.wifi.starrailexpress.contract.client;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Read-only model for target buttons displayed in the ticket inventory.
 * Supply the information available to this client. The original button still owns all input.
 */
public interface PlayerSeat {
    default @Nullable PlayerInfo seatInfo() { return null; }
    default @Nullable UUID seatId() { return null; }
    default @Nullable AbstractClientPlayer seatEntity() { return null; }
    default @Nullable Component seatLabel() { return null; }
    default @Nullable ItemStack seatIcon() { return null; }
}
