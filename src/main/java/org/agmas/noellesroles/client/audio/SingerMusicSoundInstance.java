// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.audio;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.TwoDimensionalCameraClientHandle;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;

import java.util.UUID;

/**
 * Tickable, entity-following sound instance for Singer music discs.
 *
 * <p>Uses {@link Attenuation#NONE} with {@code relative = false} so OpenAL keeps 3D directional
 * panning for mono discs while delegating distance rolloff uniformly to {@link #computeDistanceVolume}
 * — ensuring stereo tracks ({@code broken_moon.ogg}, {@code lupinus.ogg}) attenuate identically
 * instead of playing at constant volume across the entire world and lobby.</p>
 */
@Environment(EnvType.CLIENT)
public final class SingerMusicSoundInstance extends AbstractTickableSoundInstance {
    /** Full volume inside the Singer's buff/debuff aura radius. */
    public static final double FULL_VOLUME_RANGE = SingerPlayerComponent.SPEED_EFFECT_RANGE;
    /** Smoothly reaches silence at this distance (blocks). */
    public static final double MAX_AUDIBLE_RANGE = 48.0;
    /** Short fade-out (ticks) on natural song end / Singer death to avoid clicks. */
    public static final int FADE_OUT_TICKS = 6;

    private final UUID singerUuid;
    private final ClientLevel originLevel;
    private int remainingTicks;
    private boolean fadeOutRequested;
    private int fadeOutRemaining = FADE_OUT_TICKS;
    private boolean immediateStopRequested;

    public SingerMusicSoundInstance(UUID singerUuid, ClientLevel originLevel, SoundEvent sound,
                                    int durationTicks, double x, double y, double z) {
        super(sound, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.singerUuid = singerUuid;
        this.originLevel = originLevel;
        this.remainingTicks = Math.max(1, durationTicks);
        this.x = x;
        this.y = y;
        this.z = z;
        this.looping = false;
        this.delay = 0;
        this.relative = false;
        this.attenuation = Attenuation.NONE;
        this.volume = computeInitialVolume(x, y, z);
    }

    public UUID getSingerUuid() {
        return this.singerUuid;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public boolean canPlaySound() {
        return !this.immediateStopRequested && !this.isStopped();
    }

    public void requestFadeOut() {
        this.fadeOutRequested = true;
    }

    public void stopImmediate() {
        this.immediateStopRequested = true;
        this.volume = 0.0F;
        this.stop();
    }

    @Override
    public void tick() {
        if (this.immediateStopRequested) {
            this.volume = 0.0F;
            this.stop();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer localPlayer = mc.player;
        if (level == null || level != this.originLevel || localPlayer == null || localPlayer.isRemoved()) {
            stopImmediate();
            return;
        }
        if (SREClient.gameComponent == null
                || !SingerPlayerComponent.isMatchAcceptingMusic(SREClient.gameComponent.getGameStatus())
                || SingerMusicClientManager.isSuppressedForLocalPlayer(localPlayer)) {
            stopImmediate();
            return;
        }

        Player singer = level.getPlayerByUUID(this.singerUuid);
        if (singer != null) {
            if (!singer.isAlive() || singer.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(singer)) {
                this.fadeOutRequested = true;
            } else {
                this.x = singer.getX();
                this.y = singer.getY();
                this.z = singer.getZ();
            }
        }

        if (--this.remainingTicks <= 0) {
            this.fadeOutRequested = true;
        }

        Vec3 listener = resolveListenerPosition(mc, localPlayer);
        double distance = listener.distanceTo(new Vec3(this.x, this.y, this.z));
        float targetVolume = computeDistanceVolume(distance);

        if (this.fadeOutRequested) {
            if (this.fadeOutRemaining <= 0) {
                this.volume = 0.0F;
                this.stop();
                return;
            }
            float fadeScale = (float) this.fadeOutRemaining / (float) FADE_OUT_TICKS;
            this.fadeOutRemaining--;
            this.volume = targetVolume * fadeScale;
            return;
        }

        this.volume = targetVolume;
    }

    public static float computeDistanceVolume(double distance) {
        if (Double.isNaN(distance) || distance < 0.0) {
            return 0.0F;
        }
        if (distance <= FULL_VOLUME_RANGE) {
            return 1.0F;
        }
        if (distance >= MAX_AUDIBLE_RANGE) {
            return 0.0F;
        }
        double t = 1.0 - (distance - FULL_VOLUME_RANGE) / (MAX_AUDIBLE_RANGE - FULL_VOLUME_RANGE);
        return Mth.clamp((float) (t * t), 0.0F, 1.0F);
    }

    private static float computeInitialVolume(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return 0.0F;
        }
        Vec3 listener = resolveListenerPosition(mc, mc.player);
        return computeDistanceVolume(listener.distanceTo(new Vec3(x, y, z)));
    }

    private static Vec3 resolveListenerPosition(Minecraft mc, LocalPlayer localPlayer) {
        Vec3 override = TwoDimensionalCameraClientHandle.listenerPosition();
        if (override != null) {
            return override;
        }
        if (mc.gameRenderer != null && mc.gameRenderer.getMainCamera() != null) {
            return mc.gameRenderer.getMainCamera().getPosition();
        }
        return localPlayer.position();
    }
}
