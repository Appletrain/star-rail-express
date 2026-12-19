// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.projectile;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownTrident.class)
public class TridentImpactMixin {
    @Unique private ServerPlayer sre$lastHitPlayer;
    @Inject(method = "onHitEntity", at = @At("TAIL"))
    private void sre$onHitEntity(EntityHitResult entityHitResult, CallbackInfo ci) {
        if (SRE.isLobby) return;
        if (!(entityHitResult.getEntity() instanceof ServerPlayer player)) return;
        ThrownTrident trident = (ThrownTrident) (Object) this;
        if (!(trident.getOwner() instanceof ServerPlayer thrower)) return;
        if (sre$lastHitPlayer == player) return;
        SRERole role = SREGameWorldComponent.KEY.get(thrower.level()).getRole(thrower);
        if (role == null || !role.canKillWithTrident()) return;
        sre$lastHitPlayer = player;
        if (!thrower.isSpectator()) { GameUtils.killPlayer(player, true, thrower, SRE.id("trident")); }
        thrower.getCooldowns().addCooldown(Items.TRIDENT, GameConstants.ITEM_COOLDOWNS.getOrDefault(Items.TRIDENT,
                        GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0)));
    }
    @Inject(method = "onHitEntity", at = @At("HEAD"))
    private void sre$onHitPlayerBody(EntityHitResult entityHitResult, CallbackInfo ci) {
        if (SRE.isLobby) return;
        if (entityHitResult.getEntity() instanceof PlayerBodyEntity) {
            ThrownTrident trident = (ThrownTrident) (Object) this;
            if (trident.getOwner() instanceof ServerPlayer killer) {
                killer.getCooldowns().addCooldown(Items.TRIDENT, GameConstants.ITEM_COOLDOWNS.getOrDefault(Items.TRIDENT,
                                GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0)));
            }
            trident.discard();
        }
    }
}
