// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.photographer;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import org.agmas.noellesroles.role.ModRoles;
import io.github.mortuusars.exposure.world.entity.CameraHolder;
import io.github.mortuusars.exposure.world.item.camera.CameraItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(CameraItem.class)
public class PhotographerMixin {
    @Inject(
            method = "takePhoto", at = @At("TAIL")
    )
    public void noe$take(CameraHolder holder, ServerPlayer executingPlayer, ItemStack stack, CallbackInfo ci) {
        if (holder.asHolderEntity() != executingPlayer || !GameUtils.isPlayerAliveAndSurvival(executingPlayer)) return;
        var game = SREGameWorldComponent.KEY.get(executingPlayer.level());
        if (!game.isRunning() || !game.isRole(executingPlayer, ModRoles.PHOTOGRAPHER)) return;
        for (var target : executingPlayer.serverLevel().players()) {
            if (target == executingPlayer || !isBoundTargetVisible(target, executingPlayer)) continue;
            target.sendSystemMessage(Component.translatable("message.noellesroles.photographer.blindness"), true);
            var role = game.getRole(target);
            if (role != null && (role.canUseKiller() || role.isNeutrals()) && target.hasEffect(MobEffects.INVISIBILITY)) {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, true, false, true));
            }
            target.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 60, 0, true, false, true));
        }
    }
    private boolean isBoundTargetVisible(Player boundTarget , Player player) {
        if (boundTarget == null)
            return false;
        if (!GameUtils.isPlayerAliveAndSurvival(boundTarget))
            return false;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookDir = player.getViewVector(1.0f);
        Vec3 targetPos = boundTarget.getEyePosition();
        double distance = eyePos.distanceTo(targetPos);
        if (distance > 12)
            return false;
        Vec3 toTarget = targetPos.subtract(eyePos).normalize();
        double dot = lookDir.dot(toTarget);
        if (dot < Math.cos(Math.toRadians(35)))
            return false;
        Level world = player.level();
        ClipContext context = new ClipContext(eyePos, targetPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        BlockHitResult hit = world.clip(context);
        return hit.getType() == HitResult.Type.MISS ;
    }
}
