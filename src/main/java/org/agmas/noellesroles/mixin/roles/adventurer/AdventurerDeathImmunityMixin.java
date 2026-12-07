// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.adventurer;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerPlayerComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameUtils.class)
public abstract class AdventurerDeathImmunityMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;Z"
            + "Lnet/minecraft/world/entity/player/Player;"
            + "Lnet/minecraft/resources/ResourceLocation;Z)V", at = @At("HEAD"), cancellable = true)
    private static void noellesroles$environmentalDeathImmunity(Player victim, boolean spawnBody, Player _killer,
            ResourceLocation deathReason, boolean forceDeath, CallbackInfo ci) {
        if (forceDeath) return;
        if (!AdventurerPlayerComponent.isEnvironmentalDeath(deathReason)) return;
        if (!(victim instanceof ServerPlayer sp)) return;
        var gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null) return;
        SRERole role = gameWorld.getRole(sp);
        if (role == null || !role.hasEnvironmentalImmunity()) return;
        if (AdventurerPlayerComponent.KEY.get(sp).blockEnvironmentalDeath(deathReason)) {
            ci.cancel();
        }
    }
}
