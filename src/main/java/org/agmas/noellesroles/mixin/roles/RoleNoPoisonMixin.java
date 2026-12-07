// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;
@Mixin(SREPlayerPoisonComponent.class)
public abstract class RoleNoPoisonMixin {
    @Shadow
    private Player player;
    @Shadow
    public int poisonTicks;
    @Shadow
    public UUID poisoner;
    @Shadow
    public boolean fakePoison;
    @Inject(method = "setPoisonTicks", at = @At("HEAD"), cancellable = true)
    private void noPoisonSet(int ticks, UUID poisoner, CallbackInfo ci) {
        if (!canBePoisoned()) { ci.cancel(); }
    }
    @Inject(method = "setFakePoisonTicks", at = @At("HEAD"), cancellable = true)
    private void noPoisonSetFake(int ticks, UUID poisoner, CallbackInfo ci) {
        if (!canBePoisoned()) { ci.cancel(); }
    }
    @Inject(method = "serverTick", at = @At("HEAD"))
    private void noPoisonServerTick(CallbackInfo ci) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld != null) {
            SRERole role = gameWorld.getRole(this.player);
            if (role != null && !role.canBePoisoned()) {
                if (this.poisonTicks > 0) {
                    this.poisonTicks = -1;
                    this.poisoner = null;
                    this.fakePoison = false;
                }
            }
        }
    }
    private boolean canBePoisoned() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld == null) { return true; }
        SRERole role = gameWorld.getRole(this.player);
        return role == null || role.canBePoisoned();
    }
}
