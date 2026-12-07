// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.warlock;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Set;
@Mixin(GameUtils.class)
public abstract class WarlockDomainDeathImmunityMixin {
    private static final Set<ResourceLocation> DOMAIN_IMMUNE = Set.of(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.CANNOT_SWIM, GameConstants.DeathReasons.LAVA,
            GameConstants.DeathReasons.DEATH_IN_DARKNESS);
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;Z"
            + "Lnet/minecraft/world/entity/player/Player;"
            + "Lnet/minecraft/resources/ResourceLocation;Z)V", at = @At("HEAD"), cancellable = true)
    private static void noellesroles$warlockDomainEnvironmentImmunity(Player victim, boolean spawnBody, Player killer,
            ResourceLocation deathReason, boolean forceDeath, CallbackInfo ci) {
        if (forceDeath) { return; }
        if (deathReason == null || victim == null) { return; }
        if (!DOMAIN_IMMUNE.contains(deathReason)) { return; }
        if (WarlockDomainManager.isInDomain(victim.getUUID())) { ci.cancel(); }
    }
}
