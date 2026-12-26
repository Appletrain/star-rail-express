// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import io.wifi.starrailexpress.api.WorldInteractionRules;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.*;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.item.RadioItem;
import org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHandler;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import java.util.UUID;
public class NoellesrolesVoiceChatPlugin implements VoicechatPlugin {
  private static VoicechatServerApi SERVER_API;
  @Override public String getPluginId() { return Noellesroles.MOD_ID; }
  @Override public void initialize(VoicechatApi api) { VoicechatPlugin.super.initialize(api); }
  public static boolean isAlive(Player player) { return GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player); }
  public static boolean shouldBanVoice(VoicechatConnection senderConnection, VoicechatConnection receiverConnection) {
        if (senderConnection != null && receiverConnection != null && senderConnection.getPlayer() != null
                && receiverConnection.getPlayer() != null && senderConnection.getPlayer().getPlayer() instanceof ServerPlayer from
                && receiverConnection.getPlayer().getPlayer() instanceof ServerPlayer to) {
            Boolean rule = WorldInteractionRules.blockVoice(from, to);
            if (rule != null) return rule;
        }
    if (senderConnection == null || receiverConnection == null)
      return false;
    if (!(senderConnection.getPlayer().getPlayer() instanceof Player senderPlayer))
      return false;
    if (!(receiverConnection.getPlayer().getPlayer() instanceof Player receiverPlayer))
      return false;
    if (PelicanManager.shouldCancelVoice(senderPlayer.getUUID(), receiverPlayer.getUUID())) { return true; }
    if (RefugeeComponent.KEY.get(senderPlayer.level()).isAnyRevivals) {
      if (RoleUtils.isPlayerTheJob(senderPlayer, TMMRoles.LOOSE_END)
          && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(senderPlayer)) { return true; }
      if (RoleUtils.isPlayerTheJob(receiverPlayer, TMMRoles.LOOSE_END)
          && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(receiverPlayer)) { return true; }
    }
    if (senderPlayer.getEffect(ModEffects.TIME_STOP) != null) {
      if (!TimeStopEffect.canMovePlayers.contains(senderPlayer.getUUID())) { return true; }
    }
    if (receiverPlayer.getEffect(ModEffects.TIME_STOP) != null) {
      if (!TimeStopEffect.canMovePlayers.contains(receiverPlayer.getUUID())) { return true; }
    }
    if (receiverPlayer.hasEffect(ModEffects.PLAYER_ISOLATION) || senderPlayer.hasEffect(ModEffects.PLAYER_ISOLATION)) {
      return true;
    }
    if (SREGameWorldComponent.KEY.get(senderPlayer.level()).isRole(senderPlayer, ModRoles.WRAITH_ASSASSIN)) {
      var wraith = ModComponents.WRAITH_ASSASSIN.getNullable(senderPlayer);
      if (wraith != null && !wraith.isManifested() && !org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent
              .canPerceiveWraith(receiverPlayer)) { return true; }
    }
    var deathPenalty = ModComponents.DEATH_PENALTY.getNullable(receiverPlayer);
    if (deathPenalty != null && deathPenalty.hasPenalty()) {
      if (PelicanManager.isStashed(senderPlayer) || PelicanManager.isStashed(receiverPlayer)) { return false; }
      if (deathPenalty.limitCameraUUID != null) { return true; }
      if (deathPenalty.limitPos != null) { return true; }
    }
    var pvc = PlayerVolumeComponent.KEY.get(receiverPlayer);
    if (receiverPlayer.isSpectator() && pvc.vtMode) {
      if (senderPlayer.isSpectator() && SREGameWorldComponent.KEY.get(senderPlayer.level()).isRunning()) { return true; }
    }
    return false;
  }
  public void soundEvent_Static(StaticSoundPacketEvent event) {
    VoicechatConnection senderConnection = event.getSenderConnection();
    VoicechatConnection receiverConnection = event.getReceiverConnection();
    if (shouldBanVoice(senderConnection, receiverConnection)) {
      event.cancel();
      return;
    }
  }
  public void soundEvent_Entity(EntitySoundPacketEvent event) {
    VoicechatConnection senderConnection = event.getSenderConnection();
    VoicechatConnection receiverConnection = event.getReceiverConnection();
    if (shouldBanVoice(senderConnection, receiverConnection)) {
      event.cancel();
      return;
    }
  }
  public void soundEvent_Locational(LocationalSoundPacketEvent event) {
    VoicechatConnection senderConnection = event.getSenderConnection();
    VoicechatConnection receiverConnection = event.getReceiverConnection();
    if (shouldBanVoice(senderConnection, receiverConnection)) {
      event.cancel();
      return;
    }
  }
  public void paranoidEvent(MicrophonePacketEvent event) {
        var senderConnection = event.getSenderConnection();
        if (senderConnection != null && senderConnection.getPlayer() != null
                && senderConnection.getPlayer().getPlayer() instanceof ServerPlayer sender) {
            var partnerId = WorldInteractionRules.voicePartner(sender);
            if (partnerId != null) {
                event.cancel();
                var partner = sender.getServer() == null ? null : sender.getServer().getPlayerList().getPlayer(partnerId);
                if (partner == null || sender.level() != partner.level() || !GameUtils.isGameRunning(sender.level())) return;
                var voice = event.getVoicechat();
                var recipient = voice.getConnectionOf(partnerId);
                if (recipient != null && recipient.isInstalled() && recipient.isConnected()) {
                    voice.sendLocationalSoundPacketTo(recipient, event.getPacket().locationalSoundPacketBuilder()
                            .position(voice.createPosition(partner.getX(), partner.getY(), partner.getZ()))
                            .distance((float) voice.getVoiceChatDistance()).build());
                }
                return;
            }
        }
    VoicechatServerApi api = event.getVoicechat();
    var connection = event.getSenderConnection();
    if (connection != null && connection.isInstalled() && connection.isConnected()) {
      var vcplayer = connection.getPlayer();
      if (vcplayer != null) {
        var vctplayer = vcplayer.getPlayer();
        if (vctplayer != null) {
          var player = (ServerPlayer) vctplayer;
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (gameWorldComponent != null) {
            if (player != null && (player.hasEffect(ModEffects.VOICE_SILENCE)
                    || WorldInteractionRules.isMicrophoneMuted(player.getUUID()))) {
              event.cancel();
              return;
            }
            if (gameWorldComponent.getGameStatus().equals(GameStatus.STOPPING)
                || gameWorldComponent.getGameStatus().equals(GameStatus.STARTING)) {
              event.cancel();
              return;
            }
            if (PelicanManager.isStashed(player)) {
              var bellyReceivers = PelicanManager.getBellyReceivers(player.getUUID());
              if (!bellyReceivers.isEmpty()) {
                event.cancel();
                for (UUID rUuid : bellyReceivers) {
                  ServerPlayer rp = player.serverLevel().getServer().getPlayerList().getPlayer(rUuid);
                  if (rp != null) {
                    VoicechatConnection con = api.getConnectionOf(rp.getUUID());
                    if (con != null && con.isInstalled() && con.isConnected()) {
                      api.sendLocationalSoundPacketTo(con, event.getPacket().locationalSoundPacketBuilder()
                          .position(api.createPosition(rp.getX(), rp.getY(), rp.getZ()))
                          .distance((float) api.getVoiceChatDistance()).build());
                    }
                  }
                }
                return;
              }
            }
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
              float voiceRangeMultiplier = ModEffects.getVoiceRangeMultiplier(player);
              if (voiceRangeMultiplier > 1.0f) {
                event.cancel();
                double maxDistance = api.getVoiceChatDistance() * voiceRangeMultiplier;
                var players = player.level().players();
                if (players == null) { return; }
                players.forEach((p) -> {
                  if (!p.getUUID().equals(player.getUUID()) && player.distanceTo(p) <= maxDistance) {
                    VoicechatConnection con = api.getConnectionOf(p.getUUID());
                    if (con != null && con.isInstalled() && con.isConnected()) {
                      api.sendLocationalSoundPacketTo(con, event.getPacket().locationalSoundPacketBuilder()
                          .position(api.createPosition(player.getX(), player.getY(), player.getZ()))
                          .distance((float) maxDistance).build());
                    }
                  }
                });
                return;
              }
              if (gameWorldComponent.isRole(player, ModRoles.NOISEMAKER)) {
                event.cancel();
                var players = player.level().players();
                if (players == null) { return; }
                players.forEach((p) -> {
                  if (!p.getUUID().equals(player.getUUID())) {
                    double rangeMultiplier = 2;
                    if (player.hasEffect(MobEffects.LUCK)) { rangeMultiplier = 8; }
                    if (player.distanceTo(p) <= api.getVoiceChatDistance() * rangeMultiplier) {
                      VoicechatConnection con = api.getConnectionOf(p.getUUID());
                      if (con != null && con.isInstalled() && con.isConnected()) {
                        api.sendLocationalSoundPacketTo(con, event.getPacket().locationalSoundPacketBuilder()
                            .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
                            .distance((float) api.getVoiceChatDistance()).build());
                      }
                    }
                  }
                });
              } else {
                CommanderHandler.vcparanoidEvent(gameWorldComponent, player, event);
                if (event.isCancelled()) { return; }
              }
              RadioItem.vcparanoidEvent(gameWorldComponent, player, event);
              {
                var bellyReceivers = PelicanManager.getBellyReceivers(player.getUUID());
                if (!bellyReceivers.isEmpty()) {
                  boolean isStashed = PelicanManager.isStashed(player);
                  if (isStashed) { event.cancel(); }
                  for (UUID rUuid : bellyReceivers) {
                    ServerPlayer rp = player.serverLevel().getServer().getPlayerList().getPlayer(rUuid);
                    if (rp != null) {
                      VoicechatConnection con = api.getConnectionOf(rp.getUUID());
                      if (con != null && con.isInstalled() && con.isConnected()) {
                        api.sendLocationalSoundPacketTo(con, event.getPacket().locationalSoundPacketBuilder()
                            .position(api.createPosition(rp.getX(), rp.getY(), rp.getZ()))
                            .distance((float) api.getVoiceChatDistance()).build());
                      }
                    }
                  }
                  if (isStashed) { return; }
                }
              }
            }
          }
        }
      }
    }
  }
  public static float getEmbalmerVoicePitch(Player player) {
    if (player == null)
      return 1.0F;
    return EmbalmerPlayerComponent.getVoicePitch(player);
  }
  public static void onPelicanStash(UUID targetId, UUID pelicanId) {
    if (SERVER_API == null)
      return;
    VoicechatConnection con = SERVER_API.getConnectionOf(targetId);
    if (con != null) { con.setGroup(null); }
  }
  public static void onPelicanRelease(UUID targetId) {
    if (SERVER_API == null)
      return;
    VoicechatConnection con = SERVER_API.getConnectionOf(targetId);
    if (con != null) { con.setGroup(null); }
  }
  @Override public void registerEvents(EventRegistration registration) {
    registration.registerEvent(VoicechatServerStartedEvent.class, event -> {
      SERVER_API = event.getVoicechat();
    });
    registration.registerEvent(MicrophonePacketEvent.class, this::paranoidEvent);
    registration.registerEvent(LocationalSoundPacketEvent.class, this::soundEvent_Locational);
    registration.registerEvent(StaticSoundPacketEvent.class, this::soundEvent_Static);
    registration.registerEvent(EntitySoundPacketEvent.class, this::soundEvent_Entity);
    VoicechatPlugin.super.registerEvents(registration);
  }
}
