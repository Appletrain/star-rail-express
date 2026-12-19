package io.wifi.starrailexpress.mixin.client.vc;

import io.wifi.starrailexpress.api.role.RoleVoiceService;

import de.maxhenkel.replayvoicechat.ReplayVoicechatPlugin;
import de.maxhenkel.replayvoicechat.net.LocationalSoundPacket;
import de.maxhenkel.replayvoicechat.net.StaticSoundPacket;
import de.maxhenkel.replayvoicechat.recording.VoicechatRecorder;
import de.maxhenkel.voicechat.api.Position;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Replay Mod 回放语音按游戏模式过滤。
 *
 * <p>旁观者的语音不写入回放；非旁观玩家（生存/冒险/创造）的语音改为带坐标的
 * {@link LocationalSoundPacket} 写入，回放时由 Simple Voice Chat 的
 * LocationSoundPacket 分支按距离衰减播放，不依赖说话人实体是否仍在回放世界中。
 */
@Mixin(value = VoicechatRecorder.class, remap = false)
public abstract class ReplayRecordingMixin {

    private static Player sre$findPlayer(UUID id) {
        if (id == null) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return null;
        }
        for (Player player : mc.level.players()) {
            if (id.equals(player.getUUID())) {
                return player;
            }
        }
        return null;
    }

    @Inject(method = "onEntitySound", at = @At("HEAD"), cancellable = true)
    private static void sre$onEntitySound(ClientReceiveSoundEvent.EntitySound event, CallbackInfo ci) {
        if (!RoleVoiceService.muteSpectatorsInReplay()) return;
        Player speaker = sre$findPlayer(event.getEntityId());
        if (speaker != null && speaker.isSpectator()) {
            ci.cancel();
            return;
        }
        if (!RoleVoiceService.spatialReplayEnabled()) return;
        Position position = null;
        if (speaker != null) {
            position = ReplayVoicechatPlugin.CLIENT_API.createPosition(
                    speaker.getX(), speaker.getY(), speaker.getZ());
        }
        if (position == null) {
            VoicechatRecorder.send(new StaticSoundPacket(event.getId(), event.getRawAudio()));
        } else {
            VoicechatRecorder.send(new LocationalSoundPacket(
                    event.getId(), event.getRawAudio(), position, event.getDistance()));
        }
        ci.cancel();
    }

    @Inject(method = "onLocationalSound", at = @At("HEAD"), cancellable = true)
    private static void sre$onLocationalSound(ClientReceiveSoundEvent.LocationalSound event, CallbackInfo ci) {
        if (!RoleVoiceService.muteSpectatorsInReplay()) return;
        Player speaker = sre$findPlayer(event.getId());
        if (speaker != null && speaker.isSpectator()) {
            ci.cancel();
        }
    }

    @Inject(method = "onStaticSound", at = @At("HEAD"), cancellable = true)
    private static void sre$onStaticSound(ClientReceiveSoundEvent.StaticSound event, CallbackInfo ci) {
        if (!RoleVoiceService.muteSpectatorsInReplay()) return;
        Player speaker = sre$findPlayer(event.getId());
        if (speaker != null && speaker.isSpectator()) {
            ci.cancel();
        }
    }
}
