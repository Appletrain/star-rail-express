// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.audio;

import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.packet.SingerMusicS2CPacket;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Manages active client-side {@link SingerMusicSoundInstance} instances across match lifecycle
 * transitions and provides an extension predicate hook for downstream addons (e.g. rest areas).
 */
@Environment(EnvType.CLIENT)
public final class SingerMusicClientManager {
    private static final Map<UUID, SingerMusicSoundInstance> ACTIVE_SOUNDS = new HashMap<>();
    private static final CopyOnWriteArrayList<Predicate<LocalPlayer>> SUPPRESS_PREDICATES =
            new CopyOnWriteArrayList<>();

    private SingerMusicClientManager() {}

    /** Registers a client-side predicate that suppresses Singer music while returning {@code true}. */
    public static void addSuppressPredicate(Predicate<LocalPlayer> predicate) {
        if (predicate != null && !SUPPRESS_PREDICATES.contains(predicate)) {
            SUPPRESS_PREDICATES.add(predicate);
        }
    }

    public static boolean isSuppressedForLocalPlayer(@Nullable LocalPlayer player) {
        if (player == null) {
            return true;
        }
        for (Predicate<LocalPlayer> predicate : SUPPRESS_PREDICATES) {
            try {
                if (predicate.test(player)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public static void handlePacket(Minecraft client, SingerMusicS2CPacket packet) {
        if (client == null || packet == null) {
            return;
        }
        switch (packet.action()) {
            case SingerMusicS2CPacket.ACTION_START -> startMusic(client, packet);
            case SingerMusicS2CPacket.ACTION_STOP_SINGER -> stopSinger(client, packet.singerUuid());
            case SingerMusicS2CPacket.ACTION_STOP_ALL -> stopAll(client);
            default -> {}
        }
    }

    private static void startMusic(Minecraft client, SingerMusicS2CPacket packet) {
        ClientLevel level = client.level;
        LocalPlayer localPlayer = client.player;
        if (level == null || localPlayer == null || localPlayer.isRemoved()) {
            return;
        }
        if (SREClient.gameComponent == null
                || !SingerPlayerComponent.isMatchAcceptingMusic(SREClient.gameComponent.getGameStatus())
                || isSuppressedForLocalPlayer(localPlayer)) {
            return;
        }
        SoundEvent sound = SingerPlayerComponent.getMusicSound(packet.discId());
        if (sound == null) {
            return;
        }
        SoundManager soundManager = client.getSoundManager();
        if (soundManager == null) {
            return;
        }

        // Replace any previous song from the same Singer without overlap
        SingerMusicSoundInstance previous = ACTIVE_SOUNDS.remove(packet.singerUuid());
        if (previous != null) {
            previous.stopImmediate();
            soundManager.stop(previous);
        }

        int duration = packet.durationTicks() > 0 ? packet.durationTicks() : SingerPlayerComponent.MUSIC_DURATION;
        SingerMusicSoundInstance instance = new SingerMusicSoundInstance(
                packet.singerUuid(), level, sound, packet.discId(), duration, packet.x(), packet.y(), packet.z());
        ACTIVE_SOUNDS.put(packet.singerUuid(), instance);
        soundManager.play(instance);
    }

    public static void stopSinger(@Nullable Minecraft client, @Nullable UUID singerUuid) {
        if (singerUuid == null) {
            return;
        }
        SingerMusicSoundInstance existing = ACTIVE_SOUNDS.get(singerUuid);
        if (existing == null) {
            return;
        }
        boolean matchActive = SREClient.gameComponent != null
                && SingerPlayerComponent.isMatchAcceptingMusic(SREClient.gameComponent.getGameStatus());
        if (matchActive) {
            existing.requestFadeOut();
        } else {
            ACTIVE_SOUNDS.remove(singerUuid);
            existing.stopImmediate();
            if (client != null && client.getSoundManager() != null) {
                client.getSoundManager().stop(existing);
            }
        }
    }

    public static void stopAll(@Nullable Minecraft client) {
        if (client != null && !client.isSameThread()) {
            client.execute(() -> stopAll(client));
            return;
        }
        if (ACTIVE_SOUNDS.isEmpty()) {
            return;
        }
        SoundManager soundManager = client == null ? null : client.getSoundManager();
        for (SingerMusicSoundInstance instance : ACTIVE_SOUNDS.values()) {
            instance.stopImmediate();
            if (soundManager != null) {
                soundManager.stop(instance);
            }
        }
        ACTIVE_SOUNDS.clear();
    }

    public static void onClientTick(@Nullable Minecraft client) {
        if (ACTIVE_SOUNDS.isEmpty()) {
            return;
        }
        if (client == null || client.level == null || client.player == null
                || SREClient.gameComponent == null
                || !SingerPlayerComponent.isMatchAcceptingMusic(SREClient.gameComponent.getGameStatus())
                || isSuppressedForLocalPlayer(client.player)) {
            stopAll(client);
            return;
        }
        SoundManager soundManager = client.getSoundManager();
        Iterator<Map.Entry<UUID, SingerMusicSoundInstance>> it = ACTIVE_SOUNDS.entrySet().iterator();
        while (it.hasNext()) {
            SingerMusicSoundInstance instance = it.next().getValue();
            boolean forceStop = instance.advanceWatchdogAndCheckForceStop();
            if (forceStop || instance.isStopped() || (soundManager != null && !soundManager.isActive(instance))) {
                instance.stopImmediate();
                if (soundManager != null) {
                    soundManager.stop(instance);
                }
                it.remove();
            }
        }
    }
}
