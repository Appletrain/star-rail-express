// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.api.WorldInteractionRules;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public class ServerLevelAudienceMixin {
    // Both positional and entity sounds use this call. Keep the vanilla range and exclude the local emitter.
    @WrapOperation(method = {
            "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"
    }, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"),
            require = 2)
    private void sre$filterAudience(PlayerList list, Player excluded, double x, double y, double z, double range,
            ResourceKey<Level> dimension, Packet<?> packet, Operation<Void> original) {
        var level = (ServerLevel) (Object) this;
        Player source = packet instanceof ClientboundSoundEntityPacket attached
                && level.getEntity(attached.getId()) instanceof Player player ? player : excluded;
        if (source == null || !RoleInteractionHooks.privateAudio(source)) {
            original.call(list, excluded, x, y, z, range, dimension, packet);
            return;
        }
        for (var listener : level.players()) {
            if (listener != excluded && listener.distanceToSqr(x, y, z) < range * range
                    && RoleInteractionHooks.privateAudio(listener)) listener.connection.send(packet);
        }
    }
    @ModifyReturnValue(method = "players()Ljava/util/List;", at = @At("RETURN"))
    private List<ServerPlayer> sre$applyQueryScope(List<ServerPlayer> original) {
        return WorldInteractionRules.filterPlayers(original);
    }
    @ModifyReturnValue(method = "shouldDiscardEntity", at = @At("RETURN"))
    private boolean sre$keepProtectedRoleEntities(boolean original, Entity entity) {
        return original && !WorldInteractionRules.isProtectedRoleEntity(entity);
    }
}
