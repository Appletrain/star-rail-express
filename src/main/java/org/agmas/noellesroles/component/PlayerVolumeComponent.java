// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.component;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.utils.ModSoundManager;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class PlayerVolumeComponent
        implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PlayerVolumeComponent> KEY = ModComponents.VOLUME;
    public final Player player;
    public boolean vtMode = false;
    public int left_time = -1;
    public float volume = -1;
    public int client_status = -1;
    public SoundEvent duringSound = null;
    public int duringSoundPlayInterval = -1;
    public PlayerVolumeComponent(Player player) { this.player = player; }
    @Override public void init() {
        boolean dirty = this.volume != -1 || this.left_time != -1 || this.vtMode || this.duringSound != null || this.duringSoundPlayInterval != -1;
        boolean needClientReset = this.client_status >= 0 || this.volume >= 0 || this.left_time > 0;
        this.volume = -1;
        this.left_time = -1;
        this.vtMode = false;
        this.duringSound = null;
        this.duringSoundPlayInterval = -1;
        this.client_status = -1;
        if (this.player != null && this.player.level().isClientSide()) {
            if (needClientReset && this.player.isLocalPlayer()) {
                this.clientSetVolume();
            }
        } else if (dirty) {
            this.sync();
        }
    }
    @Override public void clear() { this.init(); }
    public void setVolume(int ticks, float volume) {
        this.left_time = ticks;
        this.volume = volume;
        this.duringSound = null;
        this.duringSoundPlayInterval = -1;
        this.sync();
    }
    public void setVolume(int ticks, float volume, SoundEvent sound, int soundInterval) {
        this.left_time = ticks;
        this.volume = volume;
        this.duringSound = sound;
        this.duringSoundPlayInterval = soundInterval;
        this.sync();
    }
    public void sync() { KEY.sync(this.player); }
    @Override public void serverTick() {
        if (this.left_time > 0) {
            var gameWorld = SREGameWorldComponent.KEY.getNullable(this.player.level());
            boolean gameStopped = gameWorld != null && !gameWorld.isRunning();
            if (this.player.isSpectator() || this.player.isDeadOrDying() || gameStopped) {
                this.left_time = -1;
                this.volume = -1;
                this.duringSound = null;
                this.duringSoundPlayInterval = -1;
                this.sync();
                return;
            }
            this.left_time--;
            if (this.left_time <= 0) {
                this.left_time = -1;
                this.volume = -1;
                this.duringSound = null;
                this.duringSoundPlayInterval = -1;
                this.sync();
            } else if (this.left_time % 20 == 0) {
                this.sync();
            }
        }
    }
    @Override public void clientTick() {
        if (this.player == null || !this.player.isLocalPlayer()) {
            return;
        }
        if (this.left_time > 0 && (this.player.isSpectator() || this.player.isDeadOrDying())) {
            this.left_time = -1;
            this.volume = -1;
        }
        if (this.left_time >= 1) { this.left_time--; }
        if (this.left_time > 0 && this.volume >= 0) {
            this.clientSetVolume();
            if (this.duringSoundPlayInterval > 0) {
                if (this.left_time % this.duringSoundPlayInterval == 0 && this.duringSound != null) {
                    this.player.playSound(this.duringSound);
                }
            }
        }
        if (this.client_status >= 0 && (this.left_time <= 0 || this.volume < 0)) {
            this.client_status = -1;
            this.left_time = -1;
            this.volume = -1;
            this.clientSetVolume();
        }
    }
    public void clientSetVolume() {
        if (this.player == null || !this.player.level().isClientSide() || !this.player.isLocalPlayer()) {
            return;
        }
        if (this.volume < 0) {
            ModSoundManager.resetGameSoundLevel();
        } else { ModSoundManager.setGameSoundLevel(volume); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("left_time", this.left_time);
        tag.putFloat("volume", this.volume);
        tag.putInt("during_sound_interval", this.duringSoundPlayInterval);
        tag.putBoolean("vtMode", this.vtMode);
        if (duringSound != null) { tag.putString("during_sound", duringSound.getLocation().toString()); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.vtMode = tag.contains("vtMode") && tag.getBoolean("vtMode");
        this.left_time = tag.contains("left_time") ? tag.getInt("left_time") : -1;
        this.duringSoundPlayInterval = tag.contains("during_sound_interval") ? tag.getInt("during_sound_interval")
                : -1;
        String during_sound = tag.contains("during_sound") ? tag.getString("during_sound") : null;
        if (during_sound != null) {
            var soundLocation = ResourceLocation.tryParse(during_sound);
            if (soundLocation != null) { this.duringSound = BuiltInRegistries.SOUND_EVENT.get(soundLocation); }
        } else {
            this.duringSound = null;
        }
        this.volume = tag.contains("volume") ? tag.getFloat("volume") : -1;
        if (this.player != null && this.player.level().isClientSide()) {
            if (this.left_time > 0 && this.volume >= 0) {
                this.client_status = 1;
            } else if (this.client_status >= 0) {
                this.client_status = -1;
                this.left_time = -1;
                this.volume = -1;
                this.clientSetVolume();
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
