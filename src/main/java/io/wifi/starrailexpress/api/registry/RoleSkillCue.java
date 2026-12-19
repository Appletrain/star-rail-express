package io.wifi.starrailexpress.api.registry;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Only the actor receives an activation confirmation. Sound selection stays in their resource pack. */
public record RoleSkillCue(ResourceLocation role) implements CustomPacketPayload {
    public static final Type<RoleSkillCue> TYPE = new Type<>(SreRoleRegistries.id("role_skill_cue"));
    static final StreamCodec<RegistryFriendlyByteBuf, RoleSkillCue> CODEC = StreamCodec.of(
            (buf, cue) -> buf.writeResourceLocation(cue.role), buf -> new RoleSkillCue(buf.readResourceLocation()));

    @Override public Type<RoleSkillCue> type() { return TYPE; }

    public static void send(ServerPlayer player, ResourceLocation role) {
        if (player instanceof FakePlayer || player.connection == null || !ServerPlayNetworking.canSend(player, TYPE)) return;
        ServerPlayNetworking.send(player, new RoleSkillCue(role));
    }
}
