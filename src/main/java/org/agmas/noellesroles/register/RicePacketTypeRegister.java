// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.register;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.agmas.noellesroles.packet.*;
public class RicePacketTypeRegister {
    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playC2S().register(ConspiratorC2SPacket.ID, ConspiratorC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TelegrapherC2SPacket.ID, TelegrapherC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PostmanC2SPacket.ID, PostmanC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DetectiveC2SPacket.ID, DetectiveC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(GreatDetectiveRevealC2SPacket.ID, GreatDetectiveRevealC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BoxerAbilityC2SPacket.ID, BoxerAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(StalkerGazeC2SPacket.ID, StalkerGazeC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(StalkerDashC2SPacket.ID, StalkerDashC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(AthleteAbilityC2SPacket.ID, AthleteAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(AdmirerGazeC2SPacket.ID, AdmirerGazeC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TrapperC2SPacket.ID, TrapperC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TrapperSwitchC2SPacket.ID, TrapperSwitchC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(StarAbilityC2SPacket.ID, StarAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SingerAbilityC2SPacket.ID, SingerAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(VeteranDashC2SPacket.ID, VeteranDashC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PsychologistC2SPacket.ID, PsychologistC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PuppeteerC2SPacket.ID, PuppeteerC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(CreeperAbilityC2SPacket.ID, CreeperAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SwapperFrontSwapC2SPacket.ID, SwapperFrontSwapC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ShadowFalconAbilityC2SPacket.ID, ShadowFalconAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PilotRemoveJetpackC2SPacket.ID, PilotRemoveJetpackC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BuilderAbilityC2SPacket.ID, BuilderAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(BuilderWallS2CPacket.ID, BuilderWallS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(BuilderRemoveWallS2CPacket.ID, BuilderRemoveWallS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(HurricaneS2CPacket.ID, HurricaneS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SingerMusicS2CPacket.ID, SingerMusicS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(LockGameC2Packet.ID, LockGameC2Packet.CODEC);
        PayloadTypeRegistry.playC2S().register(KeyForgeGameC2Packet.ID, KeyForgeGameC2Packet.CODEC);
    }
}
