package io.wifi.starrailexpress.contract.client;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Read-only model for target buttons displayed in the ticket inventory.
 * Supply the information available to this client. The original button still owns all input.
 */
public interface PlayerSeat {
    enum Kind {
        UNKNOWN, PLAYER, DEATH_REASON, EXECUTION_TARGET;

        public boolean hasDedicatedPrompt() { return this == DEATH_REASON || this == EXECUTION_TARGET; }
    }

    /** Ephemeral client observations, valid for this frame only. */
    sealed interface View permits Target, Plaque {}
    record Target(@Nullable PlayerInfo info, @Nullable Component label, boolean marked, boolean selected,
                  int cooldownSeconds, int coinDeficit, boolean dimmed, @Nullable Component reason) implements View {}
    record Plaque(@Nullable ResourceLocation skin, @Nullable ItemStack icon, String name,
                  @Nullable Component reason, boolean dimmed) implements View {}

    default @Nullable PlayerInfo seatInfo() { return null; }
    default @Nullable UUID seatId() { return null; }
    default @Nullable AbstractClientPlayer seatEntity() { return null; }
    default @Nullable Component seatLabel() { return null; }
    default @Nullable ItemStack seatIcon() { return null; }
}
