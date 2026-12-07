// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.client.general;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Entity.class)
public abstract class BackworldOutlineGlowMixin {
    private static final int NR$BACKWORLD_OUTLINE_COLOR = 0x7FE7E0;
    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void nr$backworldOutlineGlow(CallbackInfoReturnable<Boolean> cir) {
        if (nr$shouldOutline((Entity) (Object) this)) { cir.setReturnValue(true); }
    }
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void nr$backworldOutlineColor(CallbackInfoReturnable<Integer> cir) {
        if (nr$shouldOutline((Entity) (Object) this)) { cir.setReturnValue(NR$BACKWORLD_OUTLINE_COLOR); }
    }
    private static boolean nr$shouldOutline(Entity self) {
        if (!(self instanceof Player target)) { return false; }
        if (!self.level().isClientSide()) { return false; }
        Minecraft client = Minecraft.getInstance();
        Player viewer = client.player;
        if (viewer == null || viewer == target) { return false; }
        return viewer.hasEffect(ModEffects.BACKWORLD_OUTLINE) && target.hasEffect(ModEffects.BACKWORLD_OUTLINE);
    }
}
