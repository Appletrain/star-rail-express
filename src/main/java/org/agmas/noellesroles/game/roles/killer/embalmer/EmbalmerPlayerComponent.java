// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.embalmer;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class EmbalmerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<EmbalmerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "embalmer"), EmbalmerPlayerComponent.class, EmbalmerPlayerComponent::new);
    public static final int MASQUERADE_COOLDOWN = 150 * 20;
    public static final int MASQUERADE_INITIAL_COOLDOWN = 150 * 20;
    public static final int MASQUERADE_DURATION = 30 * 20;
    public static final int PITCH_MIN = 70;
    public static final int PITCH_MAX = 130;
    static {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            EmbalmerPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null && comp.masqueradeActive) {
                comp.clear();
            }
        });
    }
    private final Player player;
    public int masqueradeCooldown;
    public volatile boolean masqueradeActive;
    public int masqueradeTicksLeft;
    public Map<UUID, UUID> skinSwaps = new HashMap<>();
    public volatile Map<UUID, Float> voicePitches = new ConcurrentHashMap<>();
    private boolean prevMasqueradeActive = false;
    public EmbalmerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        masqueradeCooldown = MASQUERADE_INITIAL_COOLDOWN;
        masqueradeActive = false;
        masqueradeTicksLeft = 0;
        skinSwaps.clear();
        voicePitches = new ConcurrentHashMap<>();
        prevMasqueradeActive = false;
        sync();
    }
    private void broadcastClearIfActive() {
        if (masqueradeActive && player instanceof ServerPlayer sp && sp.serverLevel() != null) {
            var clearPacket = org.agmas.noellesroles.packet.EmbalmerSkinSwapS2CPacket.clear();
            for (ServerPlayer p : sp.serverLevel().players()) {
                ServerPlayNetworking.send(p, clearPacket);
            }
        }
    }
    @Override public void clear() {
        broadcastClearIfActive();
        init();
    }
    public void sync() { KEY.sync(player); }
    public boolean isActive() {
        if (player == null || player.level().isClientSide())
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning() && gameWorld.isRole(player, ModRoles.EMBALMER);
    }
    @Override public void serverTick() {
        if (!isActive() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (masqueradeActive) {
                clear();
            }
            return;
        }
        if (masqueradeActive && !(voicePitches instanceof ConcurrentHashMap)) {
            voicePitches = new ConcurrentHashMap<>(voicePitches);
        }
        boolean changed = false;
        if (masqueradeCooldown > 0) {
            masqueradeCooldown--;
            if (masqueradeCooldown == 0)
                changed = true;
        }
        if (masqueradeActive && masqueradeTicksLeft > 0) {
            masqueradeTicksLeft--;
            if (masqueradeTicksLeft <= 0) {
                broadcastClearIfActive();
                masqueradeActive = false;
                skinSwaps.clear();
                voicePitches = new ConcurrentHashMap<>();
                changed = true;
            }
        }
        if (masqueradeActive != prevMasqueradeActive)
            changed = true;
        if (changed)
            sync();
        prevMasqueradeActive = masqueradeActive;
    }
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        buf.writeVarInt(masqueradeCooldown);
        buf.writeBoolean(masqueradeActive);
        buf.writeVarInt(masqueradeTicksLeft);
    }
    @Override public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        masqueradeCooldown = buf.readVarInt();
        masqueradeActive = buf.readBoolean();
        masqueradeTicksLeft = buf.readVarInt();
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
    }
    public static float getVoicePitch(Player player) {
        if (player == null || player.level().isClientSide()) return 1.0F;
        var server = player.getServer();
        if (server == null) return 1.0F;
        for (ServerPlayer candidate : server.getPlayerList().getPlayers()) {
            var comp = KEY.getNullable(candidate);
            if (comp != null && comp.masqueradeActive) {
                Map<UUID, Float> pitches = comp.voicePitches;
                Float pitch = pitches != null ? pitches.get(player.getUUID()) : null;
                if (pitch != null) return pitch;
            }
        }
        return 1.0F;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void clientTick() {
        if (masqueradeCooldown > 0) { masqueradeCooldown--; }
        if (masqueradeActive && masqueradeTicksLeft > 0) { masqueradeTicksLeft--; }
    }
}
