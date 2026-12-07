// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class HeliumBuzzPlayerComponent implements AutoSyncedComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<HeliumBuzzPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            Noellesroles.id("helium_buzz"), HeliumBuzzPlayerComponent.class, HeliumBuzzPlayerComponent::new);
    private final Player player;
    private int ticksRemaining = 0;
    private byte amplifier = 0;
    public HeliumBuzzPlayerComponent(Player player) { this.player = player; }
    public void apply(int ticks, int amplifier) {
        this.ticksRemaining = Math.max(0, ticks);
        this.amplifier = (byte) Math.max(0, Math.min(127, amplifier));
        KEY.sync(this.player);
    }
    public void clear() {
        if (this.ticksRemaining == 0 && this.amplifier == 0) { return; }
        this.ticksRemaining = 0;
        this.amplifier = 0;
        KEY.sync(this.player);
    }
    public boolean isActive() { return (this.ticksRemaining > 0); }
    public int getAmplifier() { return this.amplifier & 0xFF; }
    public int getTicksRemaining() { return this.ticksRemaining; }
    @Override public void serverTick() {
        if (this.ticksRemaining > 0) {
            this.ticksRemaining--;
            if (this.ticksRemaining == 0) {
                this.amplifier = 0;
                KEY.sync(this.player);
            }
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer recipient) { return true; }
    @Override public void writeSyncPacket(@NotNull net.minecraft.network.RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        buf.writeInt(this.ticksRemaining);
        buf.writeByte(this.amplifier);
    }
    @Override public void applySyncPacket(@NotNull net.minecraft.network.RegistryFriendlyByteBuf buf) {
        this.ticksRemaining = buf.readInt();
        this.amplifier = buf.readByte();
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("t", this.ticksRemaining);
        tag.putByte("a", this.amplifier);
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.ticksRemaining = tag.contains("t") ? tag.getInt("t") : 0;
        this.amplifier = tag.contains("a") ? tag.getByte("a") : 0;
    }
}
