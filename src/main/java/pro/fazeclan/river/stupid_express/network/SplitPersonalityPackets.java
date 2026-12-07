// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.network;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import java.util.UUID;
public class SplitPersonalityPackets {
    public static final ResourceLocation CHOICE_PACKET_ID = StupidExpress.id("split_personality_choice");
    public static class SplitPersonalityChoicePayload implements CustomPacketPayload {
        public static final Type<SplitPersonalityChoicePayload> ID = new Type<>(CHOICE_PACKET_ID);
        public static final StreamCodec<FriendlyByteBuf, SplitPersonalityChoicePayload> CODEC =
                StreamCodec.ofMember(SplitPersonalityChoicePayload::write, SplitPersonalityChoicePayload::read
                );
        private final int choice;
        public SplitPersonalityChoicePayload(int choice) { this.choice = choice; }
        public void write(FriendlyByteBuf buf) { buf.writeInt(choice); }
        public static SplitPersonalityChoicePayload read(FriendlyByteBuf buf) {
            return new SplitPersonalityChoicePayload(buf.readInt());
        }
        public int getChoice() { return choice; }
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }
    public static void registerPackets() {
        PayloadTypeRegistry.playC2S().register(SplitPersonalityChoicePayload.ID, SplitPersonalityChoicePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SplitPersonalityChoicePayload.ID, (payload, context) -> {
            context.server().submit(() -> {
                ServerPlayer player = context.player();
                int rawChoice = payload.getChoice();
                if (rawChoice != 0 && rawChoice != 1) { return; }
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                if (gameWorld == null || !gameWorld.isRunning()) { return; }
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
                if (!modifiers.isModifier(player, SEModifiers.SPLIT_PERSONALITY) || !player.isAlive()) { return; }
                if (!ServerPacketPreconditions.allowRateLimited(player.getUUID(), "split_personality_choice", 200L)) {
                    return;
                }
                var component = SplitPersonalityComponent.KEY.getNullable(player);
                if (component == null || component.getMainPersonality() == null
                        || component.getSecondPersonality() == null || component.isDeath()
                        || component.getTemporaryRevivalStartTick() > 0) {
                    return;
                }
                if (!component.isMainPersonality() && !component.isSecondPersonality()) { return; }
                UUID mainU = component.getMainPersonality();
                UUID secondU = component.getSecondPersonality();
                if (mainU.equals(secondU)) { return; }
                var mainPlayer = player.serverLevel().getPlayerByUUID(mainU);
                var secondPlayer = player.serverLevel().getPlayerByUUID(secondU);
                if (!(mainPlayer instanceof ServerPlayer mainSp) || !(secondPlayer instanceof ServerPlayer secondSp)
                        || mainSp.level() != player.level() || secondSp.level() != player.level()) {
                    return;
                }
                if (!modifiers.isModifier(mainSp, SEModifiers.SPLIT_PERSONALITY)
                        || !modifiers.isModifier(secondSp, SEModifiers.SPLIT_PERSONALITY)) {
                    return;
                }
                var mainC = SplitPersonalityComponent.KEY.getNullable(mainSp);
                var secondC = SplitPersonalityComponent.KEY.getNullable(secondSp);
                if (mainC == null || secondC == null || mainC.isDeath() || secondC.isDeath()
                        || mainC.getTemporaryRevivalStartTick() > 0 || secondC.getTemporaryRevivalStartTick() > 0) {
                    return;
                }
                SplitPersonalityComponent.ChoiceType choice = (rawChoice == 0) ?
                    SplitPersonalityComponent.ChoiceType.SACRIFICE :
                    SplitPersonalityComponent.ChoiceType.BETRAY;
                if (component.isMainPersonality()) {
                    if (mainC.getMainPersonalityChoice() == choice && secondC.getMainPersonalityChoice() == choice) {
                        return;
                    }
                    mainC.setMainPersonalityChoice(choice);
                    secondC.setMainPersonalityChoice(choice);
                } else {
                    if (mainC.getSecondPersonalityChoice() == choice
                            && secondC.getSecondPersonalityChoice() == choice) {
                        return;
                    }
                    mainC.setSecondPersonalityChoice(choice);
                    secondC.setSecondPersonalityChoice(choice);
                }
            });
        });
    }
    public static void sendChoicePacket(int choice) {
    }
}
