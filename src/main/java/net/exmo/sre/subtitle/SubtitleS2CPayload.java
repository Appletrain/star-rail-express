// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.subtitle;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
public record SubtitleS2CPayload(Component mainText, Component subText, int durationTicks, int color, boolean typewriter,
        int screenPosition, boolean showBackground
) implements CustomPacketPayload {
    public static final int POS_CENTER = 0;
    public static final int POS_TOP    = 1;
    public static final int POS_BOTTOM = 2;
    public static final Type<SubtitleS2CPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "subtitle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SubtitleS2CPayload> CODEC =
            new StreamCodec<RegistryFriendlyByteBuf, SubtitleS2CPayload>() {
                @Override public SubtitleS2CPayload decode(RegistryFriendlyByteBuf buf) {
                    Component mainText = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
                    Component subText = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
                    int durationTicks = ByteBufCodecs.VAR_INT.decode(buf);
                    int color = ByteBufCodecs.INT.decode(buf);
                    boolean typewriter = ByteBufCodecs.BOOL.decode(buf);
                    int screenPosition = ByteBufCodecs.VAR_INT.decode(buf);
                    boolean showBackground = buf.readableBytes() > 0 ? ByteBufCodecs.BOOL.decode(buf) : true;
                    return new SubtitleS2CPayload(mainText, subText, durationTicks, color, typewriter, screenPosition, showBackground);
                }
                @Override public void encode(RegistryFriendlyByteBuf buf, SubtitleS2CPayload payload) {
                    ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, payload.mainText());
                    ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, payload.subText());
                    ByteBufCodecs.VAR_INT.encode(buf, payload.durationTicks());
                    ByteBufCodecs.INT.encode(buf, payload.color());
                    ByteBufCodecs.BOOL.encode(buf, payload.typewriter());
                    ByteBufCodecs.VAR_INT.encode(buf, payload.screenPosition());
                    ByteBufCodecs.BOOL.encode(buf, payload.showBackground());
                }
            };
    public SubtitleS2CPayload {
        if (subText == null) subText = Component.empty();
        durationTicks = Math.max(durationTicks, 20);
    }
    public SubtitleS2CPayload(Component mainText) {
        this(mainText, Component.empty(), 100, 0xFFFFFFFF, false, POS_CENTER, true);
    }
    public SubtitleS2CPayload(Component mainText, Component subText) {
        this(mainText, subText, 100, 0xFFFFFFFF, false, POS_CENTER, true);
    }
    public SubtitleS2CPayload(Component mainText, int durationTicks) {
        this(mainText, Component.empty(), durationTicks, 0xFFFFFFFF, false, POS_CENTER, true);
    }
    public SubtitleS2CPayload(Component mainText, int durationTicks, int color) {
        this(mainText, Component.empty(), durationTicks, color, false, POS_CENTER, true);
    }
    public SubtitleS2CPayload(Component mainText, int durationTicks, int color, boolean typewriter) {
        this(mainText, Component.empty(), durationTicks, color, typewriter, POS_CENTER, true);
    }
    public SubtitleS2CPayload(Component mainText, int durationTicks, int color, boolean typewriter, int screenPosition) {
        this(mainText, Component.empty(), durationTicks, color, typewriter, screenPosition, true);
    }
    public SubtitleS2CPayload(Component mainText, Component subText, int durationTicks,
                              int color, boolean typewriter, int screenPosition) {
        this(mainText, subText, durationTicks, color, typewriter, screenPosition, true);
    }
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
