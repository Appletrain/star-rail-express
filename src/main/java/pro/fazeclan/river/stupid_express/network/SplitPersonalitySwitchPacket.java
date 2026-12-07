// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.network;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import java.util.UUID;
public class SplitPersonalitySwitchPacket implements CustomPacketPayload {
    public static final ResourceLocation SWITCH_PACKET_ID = StupidExpress.id("split_personality_switch");
    public static final Type<SplitPersonalitySwitchPacket> ID = new Type<>(SWITCH_PACKET_ID);
    public static final StreamCodec<FriendlyByteBuf, SplitPersonalitySwitchPacket> CODEC = StreamCodec.ofMember(
            SplitPersonalitySwitchPacket::write, SplitPersonalitySwitchPacket::read);
    public void write(FriendlyByteBuf buf) {
    }
    public static SplitPersonalitySwitchPacket read(FriendlyByteBuf buf) { return new SplitPersonalitySwitchPacket(); }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static void register() {
        PayloadTypeRegistry.playC2S().register(SplitPersonalitySwitchPacket.ID, SplitPersonalitySwitchPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SplitPersonalitySwitchPacket.ID, (payload, context) -> {
            context.server().submit(() -> {
                ServerPlayer player = context.player();
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable) { return; }
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
                if (!modifiers.isModifier(player, SEModifiers.SPLIT_PERSONALITY)) { return; }
                if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) { return; }
                if (player.hasEffect(ModEffects.SAFE_TIME)
                        || player.hasEffect(ModEffects.SKILL_BANED)
                        || player.hasEffect(ModEffects.SKILL_FREEZED)
                        || (player.hasEffect(ModEffects.TIME_STOP)
                            && !TimeStopEffect.canMovePlayers.contains(player.getUUID()))) {
                    return;
                }
                var component = SplitPersonalityComponent.KEY.getNullable(player);
                if (component == null) { return; }
                if (!component.canSwitch()
                        || component.getBaseTickCounter() - component.getLastSwitchTick() < 20
                        || !ServerPacketPreconditions.allowRateLimited(player.getUUID(), "split_personality_switch", 1000L)) {
                    player.displayClientMessage(net.minecraft.network.chat.Component
                                    .translatable("msg.stupid_express.split_personality.changefailed")
                                    .withStyle(ChatFormatting.RED), true);
                    return;
                }
                UUID mainU = component.getMainPersonality();
                UUID secondU = component.getSecondPersonality();
                if (mainU == null || secondU == null || mainU.equals(secondU)
                        || !player.getUUID().equals(component.getCurrentActivePerson())) {
                    return;
                }
                UUID otherU = player.getUUID().equals(mainU) ? secondU : mainU;
                var otherPlayer = player.serverLevel().getPlayerByUUID(otherU);
                if (!(otherPlayer instanceof ServerPlayer otherSp) || otherSp == player
                        || otherSp.level() != player.level()
                        || !modifiers.isModifier(otherSp, SEModifiers.SPLIT_PERSONALITY)) {
                    player.displayClientMessage(net.minecraft.network.chat.Component
                                    .translatable("msg.stupid_express.split_personality.changefailed")
                                    .withStyle(ChatFormatting.RED), true);
                    return;
                }
                var otherComponent = SplitPersonalityComponent.KEY.getNullable(otherSp);
                if (otherComponent == null || otherComponent.isDeath()
                        || otherComponent.getTemporaryRevivalStartTick() > 0) {
                    player.displayClientMessage(net.minecraft.network.chat.Component
                                    .translatable("msg.stupid_express.split_personality.changefailed")
                                    .withStyle(ChatFormatting.RED), true);
                    return;
                }
                component.switchPersonality();
                player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("msg.stupid_express.split_personality.havechanged")
                                .withStyle(ChatFormatting.YELLOW), true);
            });
        });
    }
}
